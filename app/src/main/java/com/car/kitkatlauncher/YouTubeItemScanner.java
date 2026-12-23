package com.car.kitkatlauncher;

import java.io.IOException;
import java.io.Reader;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Nhặt từng mục video trong phản hồi của YouTube theo kiểu đọc tới đâu xử lý tới đó.
 *
 * Một trang tìm kiếm dài 0,7-1,7 triệu ký tự; nạp cả trang vào String rồi dựng cây JSON làm đầu xe RAM 1GB
 * dọn bộ nhớ liên tục và khựng vài giây. Ở đây chỉ giữ lại đúng mục đang đọc, bỏ các nhánh lớn không dùng.
 * Java thuần để chạy được unit test.
 */
final class YouTubeItemScanner {

    interface Sink {
        /** @return false để dừng đọc sớm vì đã đủ kết quả. */
        boolean onItem(String kind, String json);
    }

    private static final Set<String> ITEM_KEYS = new HashSet<>(Arrays.asList(
            "videoRenderer", "compactVideoRenderer", "gridVideoRenderer", "lockupViewModel"));

    /** Các nhánh chiếm phần lớn dung lượng mỗi mục mà app không dùng tới. */
    private static final Set<String> SKIPPED_KEYS = new HashSet<>(Arrays.asList(
            "expandableMetadata", "menu", "menuButton", "thumbnailOverlays", "inlinePlaybackEndpoint",
            "richThumbnail", "channelThumbnailSupportedRenderers", "avatar", "themedPalette",
            "trackingParams", "clickTrackingParams", "loggingContext", "loggingDirectives"));

    private static final int MAX_KEY_LENGTH = 40;

    private final Reader in;
    private final char[] buf = new char[8192];
    private int pos;
    private int limit;

    private YouTubeItemScanner(Reader in) {
        this.in = in;
    }

    /**
     * @param startMarker với trang HTML: tên biến JavaScript chứa dữ liệu, chỉ đọc từ dấu '{' ngay sau nó vì
     *                    mã phía trước có dấu nháy lẻ làm lệch việc đọc; null nếu phản hồi là JSON thuần.
     */
    static void scan(Reader in, String startMarker, Sink sink) throws IOException {
        YouTubeItemScanner s = new YouTubeItemScanner(in);
        if (startMarker != null && !(s.skipPast(startMarker) && s.skipPast("{"))) {
            return;
        }
        s.run(sink);
    }

    private void run(Sink sink) throws IOException {
        while (skipToQuote()) {
            String key = readShortString();
            if (peekNonSpace() != ':') continue;
            pos++;
            if (key == null || !ITEM_KEYS.contains(key) || peekNonSpace() != '{') continue;
            String json = readObject();
            if (json == null || !sink.onItem(key, json)) return;
        }
    }

    private boolean fill() throws IOException {
        int n;
        do {
            n = in.read(buf, 0, buf.length);
        } while (n == 0);
        pos = 0;
        limit = Math.max(0, n);
        return n > 0;
    }

    private int next() throws IOException {
        if (pos >= limit && !fill()) return -1;
        return buf[pos++];
    }

    private int peekNonSpace() throws IOException {
        while (true) {
            if (pos >= limit && !fill()) return -1;
            char c = buf[pos];
            if (c != ' ' && c != '\n' && c != '\r' && c != '\t') return c;
            pos++;
        }
    }

    private boolean skipPast(String marker) throws IOException {
        int matched = 0;
        int c;
        while ((c = next()) != -1) {
            if (c == marker.charAt(matched)) {
                if (++matched == marker.length()) return true;
            } else {
                matched = c == marker.charAt(0) ? 1 : 0;
            }
        }
        return false;
    }

    /** Đi tới ngay sau dấu nháy kép kế tiếp. */
    private boolean skipToQuote() throws IOException {
        while (true) {
            int i = pos;
            while (i < limit) {
                if (buf[i++] == '"') {
                    pos = i;
                    return true;
                }
            }
            pos = limit;
            if (!fill()) return false;
        }
    }

    /** Đọc hết chuỗi đang mở; trả về nội dung nếu đủ ngắn để là tên khóa, ngược lại null. */
    private String readShortString() throws IOException {
        StringBuilder sb = new StringBuilder(MAX_KEY_LENGTH);
        boolean plain = true;
        int c;
        while ((c = next()) != -1) {
            if (c == '"') return plain ? sb.toString() : null;
            if (c == '\\') {
                plain = false;
                next();
            } else if (plain) {
                if (sb.length() >= MAX_KEY_LENGTH) {
                    plain = false;
                } else {
                    sb.append((char) c);
                }
            }
            if (!plain) {
                skipStringRest();
                return null;
            }
        }
        return null;
    }

    private void skipStringRest() throws IOException {
        while (true) {
            int i = pos;
            while (i < limit) {
                char c = buf[i++];
                if (c == '"') {
                    pos = i;
                    return;
                }
                if (c == '\\') {
                    pos = i;
                    next();
                    i = pos;
                }
            }
            pos = limit;
            if (!fill()) return;
        }
    }

    /** Chép trọn một object kể từ dấu '{' hiện tại, thay các nhánh không dùng bằng null. */
    private String readObject() throws IOException {
        StringBuilder sb = new StringBuilder(4096);
        int depth = 0;
        int c;
        while ((c = next()) != -1) {
            sb.append((char) c);
            if (c == '"') {
                int start = sb.length();
                if (!copyStringRest(sb)) return null;
                int end = sb.length() - 1;
                if (peekNonSpace() == ':') {
                    pos++;
                    sb.append(':');
                    if (end - start <= MAX_KEY_LENGTH && SKIPPED_KEYS.contains(sb.substring(start, end))) {
                        skipValue();
                        sb.append("null");
                    }
                }
            } else if (c == '{') {
                depth++;
            } else if (c == '}' && --depth == 0) {
                return sb.toString();
            }
        }
        return null;
    }

    private boolean copyStringRest(StringBuilder sb) throws IOException {
        int c;
        while ((c = next()) != -1) {
            sb.append((char) c);
            if (c == '"') return true;
            if (c == '\\') {
                int escaped = next();
                if (escaped == -1) return false;
                sb.append((char) escaped);
            }
        }
        return false;
    }

    private void skipValue() throws IOException {
        int first = peekNonSpace();
        if (first == '"') {
            pos++;
            skipStringRest();
            return;
        }
        if (first != '{' && first != '[') {
            while (true) {
                int c = peekNonSpace();
                if (c == -1 || c == ',' || c == '}' || c == ']') return;
                pos++;
            }
        }
        int depth = 0;
        int c;
        while ((c = next()) != -1) {
            if (c == '"') {
                skipStringRest();
            } else if (c == '{' || c == '[') {
                depth++;
            } else if ((c == '}' || c == ']') && --depth == 0) {
                return;
            }
        }
    }
}
