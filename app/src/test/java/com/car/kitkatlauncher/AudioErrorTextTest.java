package com.car.kitkatlauncher;

import org.junit.Test;

import java.io.EOFException;
import java.io.IOException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.security.cert.CertificateException;

import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AudioErrorTextTest {

    @Test
    public void tlsErrorsAreConnectionProblems() {
        String exo = "ERROR_CODE_IO_UNSPECIFIED | javax.net.ssl.SSLHandshakeException: "
                + "java.security.cert.CertPathValidatorException: Trust anchor for certification path not found.";
        assertTrue(AudioErrorText.isTlsProblem(exo));
        assertTrue(AudioErrorText.isConnectionProblem(exo));
        assertTrue(AudioErrorText.isTlsProblem("Lỗi lấy luồng YouTube: SSL handshake aborted: ssl=0x5e3a"));
    }

    @Test
    public void networkErrorsAreConnectionProblems() {
        assertTrue(AudioErrorText.isNetworkProblem(
                "Lỗi lấy luồng YouTube: Unable to resolve host \"www.youtube.com\": No address associated with hostname"));
        assertTrue(AudioErrorText.isNetworkProblem("ERROR_CODE_IO_NETWORK_CONNECTION_FAILED"));
        assertTrue(AudioErrorText.isNetworkProblem("ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT"));
        assertTrue(AudioErrorText.isNetworkProblem("Lỗi mạng"));
    }

    @Test
    public void perTrackErrorsAllowSkippingToNextSong() {
        assertFalse(AudioErrorText.isConnectionProblem("Lỗi lấy luồng YouTube: HTTP 403"));
        assertFalse(AudioErrorText.isConnectionProblem("ERROR_CODE_DECODING_FAILED"));
        assertFalse(AudioErrorText.isWorthWaiting("Trình phát đứng im"));
        assertFalse(AudioErrorText.isWorthWaiting("Bài này cứ bị ngắt giữa chừng"));
        assertFalse(AudioErrorText.isConnectionProblem(null));
    }

    @Test
    public void wrongClockMessageMentionsTheDate() {
        String msg = AudioErrorText.friendlyMessage("javax.net.ssl.SSLHandshakeException", true, 1472644800000L);
        assertTrue(msg.startsWith("Giờ trên xe đang sai ("));
        assertTrue(msg.contains("2016"));
        String normal = AudioErrorText.friendlyMessage("javax.net.ssl.SSLHandshakeException", false, 1472644800000L);
        assertFalse(normal.contains("Giờ trên xe"));
    }

    /** Lỗi thật trên xe ngày 22/12: sóng yếu làm đứt kết nối lúc bắt tay TLS nhưng app lại báo "lỗi bảo mật". */
    @Test
    public void droppedConnectionDuringHandshakeIsANetworkProblem() {
        SSLHandshakeException closed = new SSLHandshakeException("connection closed");
        closed.initCause(new EOFException("connection closed"));
        IOException reset = new SSLException(
                "Read error: ssl=0x5e3a: I/O error during system call, Connection reset by peer");
        for (IOException e : new IOException[]{closed, reset}) {
            String reason = AudioErrorText.describe(new AudioErrorText.HostException("www.youtube.com", e));
            assertTrue(reason, AudioErrorText.isConnectionDrop(e));
            assertTrue(reason, AudioErrorText.isNetworkProblem(reason));
            assertFalse(reason, AudioErrorText.isTlsProblem(reason));
            assertEquals("drop-yt", AudioErrorText.shortCode(reason));
            assertFalse(AudioErrorText.friendlyMessage(reason, false, 0L).contains("bảo mật"));
        }
        String exo = "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED | com.x.HttpDataSourceException: "
                + "javax.net.ssl.SSLHandshakeException: connection closed @rr1---sn-42u.googlevideo.com "
                + "| javax.net.ssl.SSLHandshakeException: connection closed";
        assertTrue(AudioErrorText.isNetworkProblem(exo));
        assertEquals("drop-gv", AudioErrorText.shortCode(exo));
    }

    /** Android 4.x trả về lỗi hết giờ không có nội dung; vẫn phải nhận ra là mạng yếu. */
    @Test
    public void errorsWithoutMessageAreClassifiedByType() {
        String timeout = AudioErrorText.describe(
                new AudioErrorText.HostException("youtubei.googleapis.com", new SocketTimeoutException()));
        assertTrue(timeout, AudioErrorText.isNetworkProblem(timeout));
        assertEquals("timeout-api", AudioErrorText.shortCode(timeout));

        String dns = AudioErrorText.describe(new AudioErrorText.HostException(
                "www.youtube.com", new UnknownHostException("www.youtube.com")));
        assertEquals("dns-yt", AudioErrorText.shortCode(dns));
        assertTrue(AudioErrorText.isConnectionDrop(new SocketException()));
        assertFalse(AudioErrorText.isConnectionDrop(null));
        assertFalse(AudioErrorText.isConnectionDrop(new Exception("HTTP 403")));
    }

    @Test
    public void badCertificateIsNotRetriedAsANetworkDrop() {
        SSLHandshakeException e = new SSLHandshakeException("Handshake failed");
        e.initCause(new CertificateException("Trust anchor for certification path not found."));
        String reason = AudioErrorText.describe(new AudioErrorText.HostException("www.youtube.com", e));
        assertTrue(AudioErrorText.isCertificateProblem(reason));
        assertTrue(AudioErrorText.isTlsProblem(reason));
        assertFalse(AudioErrorText.isConnectionDrop(e));
        assertFalse(AudioErrorText.isWorthRetrying(e));
        assertEquals("cert-yt", AudioErrorText.shortCode(reason));
        assertTrue(AudioErrorText.friendlyMessage(reason, false, 0L).startsWith("Mạng đang chặn YouTube (mã cert-yt)"));
    }

    @Test
    public void protocolErrorIsRetriedButNamedAsTls() {
        SSLException e = new SSLException("Unexpected message");
        assertTrue(AudioErrorText.isWorthRetrying(e));
        assertFalse(AudioErrorText.isConnectionDrop(e));
        String reason = AudioErrorText.describe(new AudioErrorText.HostException("rr1.googlevideo.com", e));
        assertEquals("tls-gv", AudioErrorText.shortCode(reason));
        String exo = "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED | javax.net.ssl.SSLException: Unexpected message";
        assertTrue(AudioErrorText.isTlsProblem(exo));
        assertTrue(AudioErrorText.isConnectionProblem(exo));
    }

    @Test
    public void reconnectMessageSaysWhatTheAppIsDoing() {
        String timeout = "Lỗi mạng youtubei.googleapis.com: SocketTimeoutException";
        assertEquals("Mạng yếu (timeout-api), nối lại lần 2",
                AudioErrorText.reconnectMessage(timeout, false, 2, "nối lại"));
        assertEquals("Mất mạng, có mạng sẽ tự tìm lại",
                AudioErrorText.reconnectMessage(timeout, true, 5, "tìm lại"));
        String fake = "Lỗi chứng chỉ youtubei.googleapis.com: CertificateException";
        String shown = AudioErrorText.reconnectMessage(fake, false, 2, "nối lại");
        assertTrue(shown, shown.contains("cert-api"));
        assertTrue("dòng trạng thái trên xe chỉ đủ chỗ cho khoảng 40 chữ: " + shown, shown.length() <= 41);
    }

    /** YouTube hạn chế theo máy chứ không theo bài: phải chờ rồi thử lại bài đó, không được nhảy qua hết danh sách. */
    @Test
    public void refusalByYouTubeIsRetriedOnTheSameSong() {
        String[][] cases = {
                {"YouTube chỉ cho nghe phút đầu của bài", "limit"},
                {"Lỗi lấy luồng YouTube: YouTube từ chối, HTTP 429", "http429"},
                {"Lỗi lấy luồng YouTube: YouTube từ chối, HTTP 400", "http400"},
                {"Lỗi lấy luồng YouTube: YouTube từ chối cấp mã khách, HTTP 404", "http404"},
                {"Hãy đăng nhập để xác nhận rằng bạn không phải là rô-bốt", "login"},
                {"Sign in to confirm you\u2019re not a bot", "login"},
                {"ERROR_CODE_IO_BAD_HTTP_STATUS | com.x.InvalidResponseCodeException: Response code: 403 "
                        + "@rr1---sn-42u.googlevideo.com", "http403"},
        };
        for (String[] c : cases) {
            assertTrue(c[0], AudioErrorText.isYouTubeRefusing(c[0]));
            assertTrue(c[0], AudioErrorText.isWorthWaiting(c[0]));
            assertFalse(c[0], AudioErrorText.isConnectionProblem(c[0]));
            assertEquals(c[1], AudioErrorText.shortCode(c[0]));
            assertEquals("YouTube bận (" + c[1] + "), nối lại lần 2",
                    AudioErrorText.reconnectMessage(c[0], false, 2, "nối lại"));
        }
    }

    @Test
    public void brokenPlayerShowsItsCodeInsteadOfAnEmptyApology() {
        String reason = "ERROR_CODE_DECODER_INIT_FAILED | com.x.DecoderInitializationException: OMX.google.aac";
        assertFalse(AudioErrorText.isWorthWaiting(reason));
        assertEquals("Không phát được bài này (mã decoder-init). Bấm chuyển bài hoặc chọn bài khác",
                AudioErrorText.friendlyMessage(reason, false, 0L));
        assertFalse(AudioErrorText.isWorthWaiting("Video này không khả dụng"));
        assertFalse(AudioErrorText.isWorthWaiting("Video riêng tư. Hãy đăng nhập nếu bạn được cấp quyền"));
        assertFalse(AudioErrorText.isWorthWaiting(null));
        assertEquals("", AudioErrorText.shortCode("Video này không khả dụng"));
    }
}
