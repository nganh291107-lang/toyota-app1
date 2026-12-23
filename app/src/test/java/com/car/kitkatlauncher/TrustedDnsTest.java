package com.car.kitkatlauncher;

import org.junit.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.security.cert.CertificateException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLHandshakeException;

import okhttp3.Call;
import okhttp3.Connection;
import okhttp3.Dns;
import okhttp3.Interceptor;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class TrustedDnsTest {

    private static final String REAL = "142.251.157.4";
    private static final String FAKE = "103.1.2.3";

    /** Câu trả lời thật của dns.google cho rr1---sn-42u-i5ol6.googlevideo.com: một CNAME rồi mới tới địa chỉ. */
    private static final String GOOGLEVIDEO_REPLY =
            "000081800001000200000000127272312d2d2d736e2d3432752d69356f6c360b676f6f676c65766964656f03636f6d00"
                    + "00010001c00c0005000100004bd20013037272310c736e2d3432752d69356f6c36c01fc040000100010000012f"
                    + "00042a750a0c";
    /** Câu trả lời thật cho www.youtube.com, cắt lấy hai địa chỉ đầu. */
    private static final String YOUTUBE_REPLY =
            "0000818000010002000000000377777707796f757475626503636f6d0000010001c00c00010001000000a800048efb9d04"
                    + "c00c00010001000000a800048efb9704";

    private static byte[] hex(String s) {
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) out[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
        return out;
    }

    private static List<InetAddress> ip(String... addresses) throws UnknownHostException {
        List<InetAddress> out = new ArrayList<>();
        for (String a : addresses) out.add(InetAddress.getByName(a));
        return out;
    }

    @Test
    public void readsRealAnswers() throws Exception {
        byte[] reply = hex(YOUTUBE_REPLY);
        DnsWire.Answer youtube = DnsWire.parse(reply, reply.length, 0, "www.youtube.com");
        assertEquals(2, youtube.addresses.size());
        assertEquals("142.251.157.4", youtube.addresses.get(0).getHostAddress());
        assertEquals("www.youtube.com", youtube.addresses.get(0).getHostName());
        assertEquals(168L, youtube.ttlSec);

        reply = hex(GOOGLEVIDEO_REPLY);
        DnsWire.Answer music = DnsWire.parse(reply, reply.length, 0, "rr1---sn-42u-i5ol6.googlevideo.com");
        assertEquals(Collections.singletonList(InetAddress.getByName("42.117.10.12")), music.addresses);
        assertEquals(303L, music.ttlSec);
    }

    @Test
    public void ignoresAnswersThatAreNotForUs() {
        byte[] reply = hex(YOUTUBE_REPLY);
        assertNull("khác số câu hỏi", DnsWire.parse(reply, reply.length, 7, "www.youtube.com"));
        assertNull("gói bị cắt cụt", DnsWire.parse(reply, 20, 0, "www.youtube.com"));
        byte[] question = DnsWire.query(5, "www.youtube.com");
        assertNull("câu hỏi chứ không phải câu trả lời", DnsWire.parse(question, question.length, 5, "www.youtube.com"));
        byte[] refused = reply.clone();
        refused[3] |= 3; // tên miền không tồn tại
        assertNull(DnsWire.parse(refused, refused.length, 0, "www.youtube.com"));
        for (int len = 0; len < reply.length; len++) {
            DnsWire.parse(reply, len, 0, "www.youtube.com"); // không được văng lỗi ở bất kỳ độ dài nào
        }
    }

    @Test
    public void questionCarriesTheHostName() {
        byte[] q = DnsWire.query(0x1234, "dns.google");
        assertEquals("123401000001000000000000" + "03646e7306676f6f676c6500" + "00010001", toHex(q));
    }

    private static String toHex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x & 0xFF));
        return sb.toString();
    }

    private static final class FakeSource implements TrustedDns.Source {
        String answer;
        int asked;

        FakeSource(String answer) {
            this.answer = answer;
        }

        @Override
        public DnsWire.Answer lookup(String host) {
            asked++;
            try {
                return answer == null ? null : new DnsWire.Answer(ip(answer), 300L);
            } catch (UnknownHostException e) {
                throw new AssertionError(e);
            }
        }
    }

    @Test
    public void asksPublicDnsForYouTubeOnly() throws Exception {
        FakeSource direct = new FakeSource(REAL);
        FakeSource encrypted = new FakeSource(REAL);
        Dns phone = host -> ip(FAKE);
        TrustedDns dns = new TrustedDns(phone, direct, encrypted);
        assertEquals("DNS của điện thoại trả địa chỉ giả thì không dùng",
                ip(REAL), dns.lookup("youtubei.googleapis.com"));
        assertEquals(ip(REAL), dns.lookup("youtubei.googleapis.com"));
        assertEquals("lần sau dùng lại, không hỏi nữa", 1, direct.asked);
        assertEquals("tên miền khác vẫn dùng DNS của mạng", ip(FAKE), dns.lookup("photon.komoot.io"));
        assertEquals("tên giống đuôi nhưng không phải YouTube", ip(FAKE), dns.lookup("notyoutube.com"));
        assertEquals(0, encrypted.asked);
    }

    @Test
    public void switchesToEncryptedDnsAfterAFakeCertificate() throws Exception {
        FakeSource direct = new FakeSource(FAKE); // mạng sửa cả câu trả lời của 8.8.8.8
        FakeSource encrypted = new FakeSource(REAL);
        TrustedDns dns = new TrustedDns(host -> ip(FAKE), direct, encrypted);
        assertEquals(ip(FAKE), dns.lookup("rr1.googlevideo.com"));
        assertFalse(dns.isHijacked("rr1.googlevideo.com"));
        assertTrue(dns.distrust("rr1.googlevideo.com"));
        assertEquals(ip(REAL), dns.lookup("rr1.googlevideo.com"));
        assertEquals("máy chủ khác cùng vùng cũng tránh luôn", ip(REAL), dns.lookup("rr9.googlevideo.com"));
        assertEquals("vùng khác thì chưa", ip(FAKE), dns.lookup("www.youtube.com"));
        assertFalse("bản đồ không có cách tra khác", dns.distrust("photon.komoot.io"));

        encrypted.answer = null; // DNS qua HTTPS cũng bị chặn: vẫn phải có câu trả lời
        dns.distrust("rr1.googlevideo.com");
        assertEquals(ip(FAKE), dns.lookup("rr1.googlevideo.com"));

        dns.onNetworkChanged();
        assertFalse(dns.isHijacked("rr1.googlevideo.com"));
    }

    @Test
    public void fallsBackToTheNetworkDnsWhenPublicDnsIsBlocked() throws Exception {
        FakeSource direct = new FakeSource(null);
        TrustedDns dns = new TrustedDns(host -> ip(REAL), direct, new FakeSource(null));
        assertEquals(ip(REAL), dns.lookup("www.youtube.com"));
        assertEquals(ip(REAL), dns.lookup("i.ytimg.com"));
        assertEquals("cổng DNS bị chặn thì nghỉ một lúc, không bắt mỗi máy chủ chờ thêm", 1, direct.asked);
    }

    @Test
    public void slowNetworkDnsGetsHelpFromPublicDns() throws Exception {
        Dns broken = host -> {
            throw new UnknownHostException(host);
        };
        FakeSource backup = new FakeSource(REAL);
        ResilientDns dns = new ResilientDns(broken, 50L, backup);
        assertEquals(ip(REAL), dns.lookup("photon.komoot.io"));
        backup.answer = null;
        assertEquals("nhớ địa chỉ đã tra được", ip(REAL), dns.lookup("photon.komoot.io"));
        try {
            dns.lookup("khong-co.example");
            fail("phải báo không tra được");
        } catch (UnknownHostException expected) {
            // đúng
        }
    }

    /** Máy chủ giả ở lần gọi đầu, máy chủ thật ở lần sau. */
    private static final class ScriptedChain implements Interceptor.Chain {
        final Request request;
        final IOException[] failures;
        int calls;

        ScriptedChain(String url, IOException... failures) {
            this.request = new Request.Builder().url(url).build();
            this.failures = failures;
        }

        @Override
        public Request request() {
            return request;
        }

        @Override
        public Response proceed(Request r) throws IOException {
            int i = calls++;
            if (i < failures.length && failures[i] != null) throw failures[i];
            return new Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body(ResponseBody.create(null, "ok")).build();
        }

        @Override
        public Connection connection() {
            return null;
        }

        @Override
        public Call call() {
            return null;
        }

        @Override
        public int connectTimeoutMillis() {
            return 0;
        }

        @Override
        public Interceptor.Chain withConnectTimeout(int timeout, TimeUnit unit) {
            return this;
        }

        @Override
        public int readTimeoutMillis() {
            return 0;
        }

        @Override
        public Interceptor.Chain withReadTimeout(int timeout, TimeUnit unit) {
            return this;
        }

        @Override
        public int writeTimeoutMillis() {
            return 0;
        }

        @Override
        public Interceptor.Chain withWriteTimeout(int timeout, TimeUnit unit) {
            return this;
        }
    }

    private static IOException fakeCertificate() {
        SSLHandshakeException e = new SSLHandshakeException("Trust anchor for certification path not found.");
        e.initCause(new CertificateException("do \"LocketGold Custom Root CA\" cấp"));
        return e;
    }

    @Test
    public void guardLooksForTheRealServerExactlyOnce() throws Exception {
        TrustedDns dns = new TrustedDns(host -> ip(FAKE), new FakeSource(FAKE), new FakeSource(REAL));
        TlsHelper.ImpostorGuard guard = new TlsHelper.ImpostorGuard(dns);

        ScriptedChain once = new ScriptedChain("https://youtubei.googleapis.com/a", fakeCertificate());
        assertEquals(200, guard.intercept(once).code());
        assertEquals(2, once.calls);
        assertTrue(dns.isHijacked("youtubei.googleapis.com"));

        // Đã dùng DNS qua HTTPS mà vẫn gặp chứng chỉ giả: báo lỗi, không bao giờ chấp nhận.
        ScriptedChain always = new ScriptedChain("https://youtubei.googleapis.com/a", fakeCertificate(), fakeCertificate());
        try {
            guard.intercept(always);
            fail("không được chấp nhận chứng chỉ giả");
        } catch (IOException e) {
            assertTrue(AudioErrorText.isCertificateFailure(e));
        }
        assertEquals(1, always.calls);

        ScriptedChain dropped = new ScriptedChain("https://www.youtube.com/a", new java.net.SocketTimeoutException());
        try {
            guard.intercept(dropped);
            fail("rớt mạng thì để lớp ngoài thử lại");
        } catch (java.net.SocketTimeoutException expected) {
            assertEquals(1, dropped.calls);
        }
        assertFalse(dns.isHijacked("www.youtube.com"));

        ScriptedChain other = new ScriptedChain("https://photon.komoot.io/a", fakeCertificate());
        try {
            guard.intercept(other);
            fail("máy chủ khác: báo lỗi như thường");
        } catch (IOException e) {
            assertNotNull(e.getCause());
            assertEquals(1, other.calls);
        }
    }
}
