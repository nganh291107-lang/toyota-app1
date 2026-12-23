package com.car.kitkatlauncher;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.ByteString;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class SabrAudioTest {

    /** Phần đầu câu trả lời thật của YouTube cho bài kJQP7kiw5Fk, lấy ngày 23/12/2026. */
    private static final String REAL_ANSWER = "M5ALCgwI8gEQsfHvu/PFiwMKDAiMAxDFg++S0MWLAwoMCI4DEKfUjrz2xYsDCgwI8wEQ0Y2DgYPGiwMKDAiNAxC/ioGX6MWLAwoMCIoDEOz7"
            + "0ouGxosDCgwIiwMQu43E+s/FiwMKDAiPAxDxjt3e6cWLAwoMCIcBEIqj5LvOxYsDCgwIlgIQ7NnUk/bFiwMKDAiIARCvx9q1zsWLAwoMCJQG"
            + "EKCcp6nqxYsDCgwIiwYQ+9zags7FiwMKDAiGARCHgIj0ysWLAwoMCPQBEJjZuLTyxYsDCgwIhQEQs6vY7srFiwMKDAigARDMi6upzMWLAwoM"
            + "CIkBEPz+gYTlxYsDCgwIjAYQieHWrs/FiwMKDAj3ARCTmtSF88WLAxIMCIsBENqYgqXDxYsDEgwIjAEQjcGUucLFiwMSDAj5ARCfgozgwcWL"
            + "AxIMCPsBEMPSpaLCxYsDIg4KDAjyARCx8e+788WLAyIOCgwIjAMQxYPvktDFiwMiDgoMCI4DEKfUjrz2xYsDIg4KDAjzARDRjYOBg8aLAyIO"
            + "CgwIjQMQv4qBl+jFiwMiDgoMCIoDEOz70ouGxosDIg4KDAiLAxC7jcT6z8WLAyIOCgwIjwMQ8Y7d3unFiwMiDgoMCIcBEIqj5LvOxYsDIg4K"
            + "DAiWAhDs2dST9sWLAyIOCgwIiAEQr8fatc7FiwMiDgoMCJQGEKCcp6nqxYsDIg4KDAiLBhD73NqCzsWLAyIOCgwIhgEQh4CI9MrFiwMiDgoM"
            + "CPQBEJjZuLTyxYsDIg4KDAiFARCzq9juysWLAyIOCgwIoAEQzIurqczFiwMiDgoMCIkBEPz+gYTlxYsDIg4KDAiMBhCJ4dauz8WLAyIOCgwI"
            + "9wEQk5rUhfPFiwMqDgoMCIsBENqYgqXDxYsDKg4KDAiMARCNwZS5wsWLAyoOCgwI+QEQn4KM4MHFiwMqDgoMCPsBEMPSpaLCxYsDLzQKBwiA"
            + "/gEQ6AcKBwi3iQEQ3AsKBwiPiQEQ0A8KBwjmiAEQxBMKBQgAELgXEgMQiCcgoJwBOgIIATQICgZDQUVvQVEqWAoLa0pRUDdraXc1RmsSDAiM"
            + "ARCNwZS5wsWLAxjelxEgHSodYXVkaW8vbXA0OyBjb2RlY3M9Im1wNGEuNDAuMiIyBQgAENIFOgYI0wUQzghIgPD1BVDE2AIjHQjAzyQQkE4Y"
            + "4NQDOhAQAEIMCIwBEI3BlLnCxYsDMQBEAggEFDMIABILa0pRUDdraXc1RmsYjAEgjcGUucLFiwMwAEABUIB/agwIjAEQjcGUucLFiwNwzwgV"
            + "kBEAAAAAGGZ0eXBkYXNoAAAAAGlzbzZtcDQxAAACu21vb3YAAABsbXZoZAAAAADj1iNH49YjRwAArEQAvXgAAAEAAAEAAAAAAAAAAAAAAAAB"
            + "AAAAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAIAAAAobXZleAAAACB0cmV4AAAA"
            + "AAAAAAEAAAABAAAAAAAAAAAAAAAAAAABxHRyYWsAAABcdGtoZAAAAAPj1iNH49YjRwAAAAEAAAAAAL14AAAAAAAAAAAAAAAAAAEAAAAAAQAA"
            + "AAAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAAWBtZGlhAAAAIG1kaGQAAAAA49YjR+PWI0cAAKxEAL14ABXHAAAA"
            + "AABHaGRscgAAAAAAAAAAc291bgAAAAAAAAAAAAAAAElTTyBNZWRpYSBmaWxlIHByb2R1Y2VkIGJ5IEdvb2dsZSBJbmMuAAAAAPFtaW5mAAAA"
            + "JGRpbmYAAAAcZHJlZgAAAAAAAAABAAAADHVybCAAAAABAAAAtXN0YmwAAABpc3RzZAAAAAAAAAABAAAAWW1wNGEAAAAAAAAAAQAAAAAAAAAA"
            + "AAIAEAAAAACsRAAAAAAANWVzZHMAAAAAAycAAQAEH0AVAAAAAAAAAAAAAAAFEBIQAAAAAAAAAAAAAAAAAAAGAQIAAAAQc3R0cwAAAAAAAAAA"
            + "AAAAEHN0c2MAAAAAAAAAAAAAABBzdGNvAAAAAAAAAAAAAAAUc3RzegAAAAAAAAAAAAAAAAAAABBzbWhkAAAAAAAAAAAAAABbdWR0YQAAAFNt"
            + "ZXRhAAAAAAAAACFoZGxyAAAAAAAAAABtZGlyYXBwbAAAAAAAAAAAAAAAACZpbHN0AAAAHql0b28AAAAWZGF0YQAAAAEAAAAAR29vZ2xlAAAB"
            + "fHNpZHgAAAAAAAAAAQAArEQAAAAAAAAAAAAAAB0AAnheAAa4AJAAAAAAAndRAAa4AJAAAAAAAnktAAa4AJAAAAAAAnYRAAa4AJAAAAAAAnaj"
            + "AAa4AJAAAAAAAnd3AAa4AJAAAAAAAncnAAa4AJAAAAAAAnbqAAa4AJAAAAAAAnbMAAa4AJAAAAAAAneiAAa4AJAAAAAAAnbCAAa4AJAAAAAA"
            + "AndWAAa4AJAAAAAAAnbzAAa4AJAAAAAAAneEAAa4AJAAAAAAAnf6AAa4AJAAAAAAAnZNAAa4AJAAAAAAAnbsAAa4AJAAAAAAAnbqAAa4AJAA"
            + "AAAAAndwAAa4AJAAAAAAAndkAAa4AJAAAAAAAnc8AAa4AJAAAAAAAndAAAa4AJAAAAAAAna5AAa4AJAAAAAAAndBAAa4AJAAAAAAAneQAAa4"
            + "AJAAAAAAAnaRAAa4AJAAAAAAAnblAAa4AJAAAAAAAnYCAAa4AJAAAAAAAH6OAAFYAJAAAAAWAQA=";

    /** Trả lần lượt các câu trả lời soạn sẵn. */
    private static final class Script implements Interceptor {
        final List<Object> answers = new ArrayList<>();
        final List<Request> asked = new ArrayList<>();

        Script then(Object bytesOrHttpCode) {
            answers.add(bytesOrHttpCode);
            return this;
        }

        @Override
        public Response intercept(Chain chain) throws IOException {
            asked.add(chain.request());
            Object next = answers.remove(0);
            if (next instanceof IOException) throw (IOException) next;
            int code = next instanceof Integer ? (Integer) next : 200;
            byte[] body = next instanceof byte[] ? (byte[]) next : new byte[0];
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("x")
                    .body(ResponseBody.create(MediaType.parse("application/vnd.yt-ump"), body)).build();
        }
    }

    private static final byte[] FILE = FakeYouTube.makeSongFile(new int[]{40_000, 50_000, 60_000});
    private static final byte[] HEAD = FakeYouTube.head(FILE);

    private static SabrAudio audio(Interceptor server, long length, int headerLength) {
        return new SabrAudio(new OkHttpClient.Builder().addInterceptor(server).build(), new SabrAudio.Song(
                YouTubeClient.ANDROID, "https://rr1.googlevideo.com/segments?x=1", new byte[]{1, 2}, 140,
                1739617030447245L, "", length, headerLength));
    }

    private static SabrAudio audio(Interceptor server) {
        return audio(server, FILE.length, HEAD.length);
    }

    private static byte[] segment(int number) throws IOException {
        SegmentIndex index = SegmentIndex.fromHeader(HEAD);
        return Arrays.copyOfRange(FILE, (int) index.offset(number), (int) (index.offset(number) + index.size(number)));
    }

    private static FakeYouTube.Ump answer(int... segments) throws IOException {
        FakeYouTube.Ump ump = new FakeYouTube.Ump().media(0, true, 0, 0, HEAD);
        SegmentIndex index = SegmentIndex.fromHeader(HEAD);
        int id = 1;
        for (int s : segments) ump.media(id++, false, s + 1, index.offset(s), segment(s));
        return ump;
    }

    private static byte[] read(SabrAudio audio, long from, int length) throws IOException {
        byte[] out = new byte[length];
        int done = 0;
        while (done < length) {
            int n = audio.read(from + done, out, done, length - done);
            if (n < 0) return Arrays.copyOf(out, done);
            done += n;
        }
        return out;
    }

    @Test
    public void readsTheHeaderOfARealYouTubeAnswer() throws IOException {
        byte[] real = ByteString.decodeBase64(REAL_ANSWER).toByteArray();
        SabrAudio audio = audio(new Script().then(real), 4_557_665L, 1_103);
        byte[] head = read(audio, 0L, 1_103);
        assertEquals("ftyp", new String(head, 4, 4, "US-ASCII"));
        SegmentIndex index = SegmentIndex.fromHeader(head);
        assertEquals(29, index.count());
        assertEquals("đoạn đầu nằm ngay sau phần đầu tệp", 1_103L, index.offset(0));
        assertEquals(161_886L, index.size(0));
        assertEquals("cộng hết các đoạn đúng bằng độ dài tệp YouTube báo",
                4_557_665L, index.offset(28) + index.size(28));
        assertEquals("đoạn thứ bảy bắt đầu ở byte 971094 như máy chủ thật trả lời", 971_094L, index.offset(6));
        assertEquals(6, index.at(971_094L + 5L));
        assertEquals(64_900L, index.middleMs(6), 60L);
        assertEquals(28, index.at(4_557_664L));
    }

    @Test
    public void readsFromAnyPositionAndKeepsExtraSegments() throws IOException {
        Script server = new Script().then(answer(0, 1).bytes()).then(answer(2).bytes());
        SabrAudio audio = audio(server);
        assertArrayEquals(FILE, read(audio, 0L, FILE.length));
        assertEquals("đoạn thứ hai gửi kèm nên khỏi hỏi lại", 2, server.asked.size());
        assertEquals("hết tệp", -1, audio.read(FILE.length, new byte[10], 0, 10));

        server = new Script().then(answer(0).bytes()).then(answer(2).bytes());
        int middleOfLast = FILE.length - 100;
        assertArrayEquals("tua thẳng tới gần cuối",
                Arrays.copyOfRange(FILE, middleOfLast, FILE.length), read(audio(server), middleOfLast, 100));
        assertEquals(2, server.asked.size());
    }

    @Test
    public void followsRedirectsAndWaitsWhenAsked() throws IOException {
        byte[] redirect = new FakeYouTube.Ump()
                .part(43, new Proto.Writer().text(1, "https://rr9.googlevideo.com/segments?y=2")).bytes();
        byte[] wait = new FakeYouTube.Ump().part(35, new Proto.Writer().number(4, 1).bytes(7, new byte[]{9})).bytes();
        Script server = new Script().then(redirect).then(wait).then(answer(0).bytes());
        assertArrayEquals(HEAD, read(audio(server), 0L, HEAD.length));
        assertEquals("rr9.googlevideo.com", server.asked.get(1).url().host());
        assertEquals("số thứ tự tăng dần", "3", server.asked.get(2).url().queryParameter("rn"));
    }

    @Test
    public void refusalsAreToldApartFromNetworkTrouble() throws IOException {
        byte[] error = new FakeYouTube.Ump().part(44, new Proto.Writer().text(1, "sabr.no_audio")).bytes();
        byte[] reload = new FakeYouTube.Ump().part(46, new byte[0]).bytes();
        for (Object refusal : new Object[]{403, 404, error, reload}) {
            try {
                read(audio(new Script().then(refusal)), 0L, 10);
                fail("phải báo bị từ chối");
            } catch (SabrAudio.RejectedException expected) {
                // đúng
            }
        }
        byte[] cut = Arrays.copyOf(answer(0).bytes(), 20_000);
        for (Object trouble : new Object[]{503, new java.net.SocketTimeoutException("timeout"), cut}) {
            try {
                read(audio(new Script().then(trouble)), 0L, 10);
                fail("phải báo lỗi mạng");
            } catch (SabrAudio.RejectedException wrong) {
                throw new AssertionError("đây là lỗi mạng, phải để trình phát thử lại: " + trouble, wrong);
            } catch (IOException expected) {
                assertTrue(expected.toString(), AudioErrorText.isConnectionDrop(expected));
            }
        }
    }

    @Test
    public void afterATroubleTheSamePositionCanBeReadAgain() throws IOException {
        Script server = new Script().then(answer(0).bytes()).then(new java.net.SocketTimeoutException("timeout"))
                .then(answer(1).bytes()).then(answer(2).bytes());
        SabrAudio audio = audio(server);
        read(audio, 0L, HEAD.length + 40_000);
        long next = HEAD.length + 40_000L;
        try {
            read(audio, next, 10);
            fail("phải báo rớt mạng");
        } catch (java.net.SocketTimeoutException expected) {
            // đúng
        }
        assertArrayEquals(Arrays.copyOfRange(FILE, (int) next, FILE.length),
                read(audio, next, (int) (FILE.length - next)));
    }

    @Test
    public void protobufSurvivesARoundTrip() throws IOException {
        byte[] data = new Proto.Writer().number(1, 0L).number(16, 1739617030447245L).text(3, "tiếng Việt")
                .message(4, new Proto.Writer().number(1, 127L).number(2, 128L)).toByteArray();
        Proto.Reader r = new Proto.Reader(data);
        assertTrue(r.next());
        assertEquals(1, r.field);
        assertEquals(0L, r.number);
        assertTrue(r.next());
        assertEquals(16, r.field);
        assertEquals(1739617030447245L, r.number);
        assertTrue(r.next());
        assertEquals("tiếng Việt", r.text());
        assertTrue(r.next());
        Proto.Reader inner = r.message();
        assertTrue(inner.next());
        assertEquals(127L, inner.number);
        assertTrue(inner.next());
        assertEquals(128L, inner.number);
        assertTrue(!inner.next() && !r.next());
        try {
            Proto.Reader broken = new Proto.Reader(new byte[]{0x12, 0x50, 1});
            broken.next();
            fail("dữ liệu cụt phải báo lỗi");
        } catch (IOException expected) {
            // đúng
        }
    }
}
