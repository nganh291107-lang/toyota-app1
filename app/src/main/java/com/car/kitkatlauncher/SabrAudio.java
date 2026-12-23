package com.car.kitkatlauncher;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import okhttp3.Call;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Nhận nhạc theo SABR, cách truyền mà YouTube đang chuyển dần mọi ứng dụng sang. Không có link tải thẳng; app gửi yêu
 * cầu cho từng đoạn chừng mười giây. Mỗi đoạn máy chủ trả về có ghi vị trí của nó trong tệp gốc, nên lớp này ghép lại
 * thành đúng tệp m4a đó để trình phát đọc và tua như thường.
 *
 * Đây là cách dự phòng, dùng khi YouTube không còn cho tải thẳng.
 */
final class SabrAudio {

    /** Những gì câu trả lời của YouTube cho biết về luồng nhạc, đủ để xin từng đoạn. */
    static final class Song {
        final YouTubeClient client;
        final String url;
        final byte[] config;
        final int itag;
        final long lastModified;
        final String xtags;
        /** Độ dài cả tệp nhạc. */
        final long length;
        /** Phần đầu tệp, gồm thông tin bài và bảng vị trí các đoạn. */
        final int headerLength;

        Song(YouTubeClient client, String url, byte[] config, int itag, long lastModified, String xtags, long length,
                int headerLength) {
            this.client = client;
            this.url = url;
            this.config = config;
            this.itag = itag;
            this.lastModified = lastModified;
            this.xtags = xtags;
            this.length = length;
            this.headerLength = headerLength;
        }
    }

    /** Máy chủ không cho nhận nhạc theo địa chỉ này nữa: phải xin YouTube câu trả lời mới, hoặc dùng cách khác. */
    static final class RejectedException extends IOException {
        RejectedException(String message) {
            super(message);
        }
    }

    // Các loại phần trong câu trả lời, theo cách đánh số của YouTube.
    private static final int PART_MEDIA_HEADER = 20;
    private static final int PART_MEDIA = 21;
    private static final int PART_MEDIA_END = 22;
    private static final int PART_NEXT_REQUEST_POLICY = 35;
    private static final int PART_REDIRECT = 43;
    private static final int PART_ERROR = 44;
    private static final int PART_RELOAD_PLAYER = 46;
    private static final int PART_PROTECTION = 58;
    /** Mức bảo vệ của luồng: 1 là cho nghe thoải mái, từ 2 trở lên là chỉ cho nghe phần đầu. */
    private static final long PROTECTION_NONE = 1L;

    private static final MediaType PROTOBUF = MediaType.parse("application/x-protobuf");
    private static final int MAX_EMPTY_ANSWERS = 4;
    private static final long MAX_BACKOFF_MS = 3_000L;
    /** Giữ vài đoạn gần nhất, đủ cho trình phát đọc lại chỗ vừa đọc dở. */
    private static final int KEPT_SEGMENTS = 3;

    private final Call.Factory http;
    private final Song song;
    private String url;
    private byte[] playbackCookie;
    private int requestNumber;
    private long backoffMs;
    private boolean redirected;
    private boolean restricted;
    private byte[] header;
    private SegmentIndex index;
    private final Map<Integer, byte[]> segments = new LinkedHashMap<Integer, byte[]>(8, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, byte[]> eldest) {
            return size() > KEPT_SEGMENTS;
        }
    };

    SabrAudio(Call.Factory http, Song song) {
        this.http = http;
        this.song = song;
        this.url = song.url;
    }

    long length() {
        return song.length;
    }

    /**
     * Đọc tệp nhạc từ một vị trí bất kỳ.
     *
     * @return số byte đọc được, hoặc -1 nếu đã hết tệp
     */
    synchronized int read(long position, byte[] target, int offset, int length) throws IOException {
        if (position >= song.length) return -1;
        loadHeader();
        byte[] from = header;
        int at = (int) position;
        if (position >= header.length) {
            int number = index.at(position);
            from = segment(number);
            at = (int) (position - index.offset(number));
        }
        int count = Math.min(length, from.length - at);
        if (count <= 0) return -1; // phần thừa ở cuối tệp, không thuộc đoạn nhạc nào
        System.arraycopy(from, at, target, offset, count);
        return count;
    }

    /** Nhận được cả đoạn cuối cùng thì chắc chắn nghe được trọn bài: bài bị hạn chế chỉ cho nhận khoảng một phút đầu. */
    synchronized void checkWholeSong() throws IOException {
        loadHeader();
        segment(index.count() - 1);
    }

    private void loadHeader() throws IOException {
        if (header != null) return;
        for (int i = 0; header == null; i++) {
            if (i >= MAX_EMPTY_ANSWERS) throw new RejectedException("YouTube từ chối gửi phần đầu của bài");
            if (i > 0) waitBeforeAskingAgain();
            ask(0L, false);
        }
    }

    private byte[] segment(int number) throws IOException {
        for (int i = 0; ; i++) {
            byte[] data = segments.get(number);
            if (data != null) return data;
            if (i >= MAX_EMPTY_ANSWERS || (i > 0 && restricted)) throw new RejectedException("YouTube từ chối gửi đoạn " + (number + 1));
            if (i > 0) waitBeforeAskingAgain();
            ask(index.middleMs(number), true);
        }
    }

    private void waitBeforeAskingAgain() throws IOException {
        if (redirected) return; // máy chủ vừa chỉ sang địa chỉ khác: hỏi ở đó ngay
        try {
            Thread.sleep(Math.max(300L, Math.min(MAX_BACKOFF_MS, backoffMs)));
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException();
        }
    }

    /** @param haveHeader true thì máy chủ khỏi gửi lại phần đầu tệp */
    private void ask(long timeMs, boolean haveHeader) throws IOException {
        Request request = new Request.Builder()
                .url(url + (url.indexOf('?') < 0 ? "?" : "&") + "rn=" + ++requestNumber)
                .header("User-Agent", song.client.userAgent)
                .header("Accept", "application/vnd.yt-ump")
                .header("Accept-Encoding", "identity")
                .post(RequestBody.create(PROTOBUF, requestBody(timeMs, haveHeader)))
                .build();
        redirected = false;
        backoffMs = 0L;
        try (Response response = http.newCall(request).execute()) {
            if (response.code() >= 500) throw new IOException("Lỗi mạng: máy chủ nhạc trả lời " + response.code());
            if (!response.isSuccessful() || response.body() == null) {
                throw new RejectedException("YouTube từ chối gửi nhạc, HTTP " + response.code());
            }
            readAnswer(response.body().bytes());
        }
    }

    private byte[] requestBody(long timeMs, boolean haveHeader) {
        Proto.Writer format = new Proto.Writer().number(1, song.itag).number(2, song.lastModified);
        if (!song.xtags.isEmpty()) format.text(3, song.xtags);
        Proto.Writer player = new Proto.Writer()
                .number(23, 2_000_000L) // tốc độ mạng ước tính, byte mỗi giây
                .number(28, timeMs)
                .number(34, 1L)         // đang hiện trên màn hình
                .number(40, 1L);        // chỉ lấy tiếng, không lấy hình
        Proto.Writer client = new Proto.Writer()
                .number(16, song.client.id)
                .text(17, song.client.version)
                .text(18, song.client.deviceField("osName"))
                .text(19, song.client.deviceField("osVersion"));
        Proto.Writer context = new Proto.Writer().message(1, client);
        if (playbackCookie != null) context.bytes(3, playbackCookie);
        Proto.Writer body = new Proto.Writer().message(1, player);
        if (haveHeader) body.message(2, format);
        return body.number(4, timeMs)
                .bytes(5, song.config)
                .message(16, format)
                .message(19, context)
                .toByteArray();
    }

    /** Một mẩu dữ liệu đang nhận dở: phần đầu tệp hoặc một đoạn nhạc. */
    private static final class Incoming {
        boolean wanted;
        boolean isHeader;
        long start;
        final ByteArrayOutputStream data = new ByteArrayOutputStream(16 * 1024);
    }

    private void readAnswer(byte[] answer) throws IOException {
        Map<Integer, Incoming> incoming = new HashMap<>();
        Parts parts = new Parts(answer);
        while (parts.next()) {
            switch (parts.type) {
                case PART_MEDIA_HEADER:
                    readMediaHeader(parts.message(), incoming);
                    break;
                case PART_MEDIA: {
                    int id = (int) parts.varint();
                    Incoming piece = incoming.get(id);
                    if (piece != null && piece.wanted) piece.data.write(answer, parts.at, parts.end - parts.at);
                    break;
                }
                case PART_MEDIA_END: {
                    Incoming piece = incoming.remove((int) parts.varint());
                    if (piece != null && piece.wanted) keep(piece);
                    break;
                }
                case PART_NEXT_REQUEST_POLICY: {
                    Proto.Reader policy = parts.message();
                    while (policy.next()) {
                        if (policy.field == 4) backoffMs = policy.number;
                        if (policy.field == 7) playbackCookie = policy.bytes();
                    }
                    break;
                }
                case PART_PROTECTION: {
                    Proto.Reader protection = parts.message();
                    while (protection.next()) {
                        if (protection.field == 1) restricted = protection.number > PROTECTION_NONE;
                    }
                    break;
                }
                case PART_REDIRECT: {
                    Proto.Reader redirect = parts.message();
                    while (redirect.next()) {
                        if (redirect.field == 1 && redirect.text().startsWith("https://")) {
                            url = redirect.text();
                            redirected = true;
                        }
                    }
                    break;
                }
                case PART_ERROR: {
                    Proto.Reader error = parts.message();
                    String what = "";
                    while (error.next()) {
                        if (error.field == 1) what = error.text();
                    }
                    throw new RejectedException("YouTube từ chối gửi nhạc: " + what);
                }
                case PART_RELOAD_PLAYER:
                    throw new RejectedException("YouTube từ chối, đòi xin lại bài này");
                default:
                    // Quảng cáo, thống kê...: không cần.
            }
        }
    }

    private void readMediaHeader(Proto.Reader fields, Map<Integer, Incoming> incoming) throws IOException {
        Incoming piece = new Incoming();
        int id = 0;
        while (fields.next()) {
            if (fields.field == 1) id = (int) fields.number;
            else if (fields.field == 3) piece.wanted = fields.number == song.itag;
            else if (fields.field == 6) piece.start = fields.number;
            else if (fields.field == 8) piece.isHeader = fields.number != 0L;
        }
        incoming.put(id, piece);
    }

    private void keep(Incoming piece) throws IOException {
        byte[] data = piece.data.toByteArray();
        if (piece.isHeader) {
            if (header != null) return;
            if (data.length != song.headerLength) throw new IOException("Phần đầu của bài không đúng độ dài");
            index = SegmentIndex.fromHeader(data);
            header = data;
            return;
        }
        if (index == null) return;
        int number = index.at(piece.start);
        // Đoạn bị cụt hoặc lệch chỗ thì bỏ, vòng ngoài sẽ hỏi lại.
        if (index.offset(number) == piece.start && index.size(number) == data.length) segments.put(number, data);
    }

    /** Tách câu trả lời thành từng phần: mỗi phần gồm loại, độ dài rồi tới nội dung. */
    private static final class Parts {
        private final byte[] data;
        private int nextAt;
        int type;
        int at;
        int end;

        Parts(byte[] data) {
            this.data = data;
            this.end = data.length;
        }

        boolean next() throws IOException {
            at = nextAt;
            end = data.length;
            if (at >= data.length) return false;
            type = (int) varint();
            long length = varint();
            if (length > data.length - at) throw new IOException("Đứt kết nối giữa chừng");
            end = at + (int) length;
            nextAt = end;
            return true;
        }

        Proto.Reader message() {
            return new Proto.Reader(data, at, end - at);
        }

        /** Số nguyên kiểu UMP: số bit 1 ở đầu byte thứ nhất cho biết còn mấy byte theo sau. */
        long varint() throws IOException {
            int first = one();
            if (first < 0x80) return first;
            if (first < 0xC0) return (first & 0x3F) + ((long) one() << 6);
            if (first < 0xE0) return (first & 0x1F) + (little(2) << 5);
            if (first < 0xF0) return (first & 0x0F) + (little(3) << 4);
            return little(4);
        }

        private long little(int bytes) throws IOException {
            long value = 0L;
            for (int i = 0; i < bytes; i++) value |= (long) one() << (8 * i);
            return value;
        }

        private int one() throws IOException {
            if (at >= end) throw new IOException("Đứt kết nối giữa chừng");
            return data[at++] & 0xFF;
        }
    }
}
