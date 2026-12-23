package com.car.kitkatlauncher;

import org.junit.Assert;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import okhttp3.OkHttpClient;

public class YouTubeStreamProbeTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private interface RangeResponder {
        void handle(String path, String rangeHeader, OutputStream out) throws Exception;
    }

    private static void writeHttpResponse(OutputStream out, int code, String status, String extraHeaders, byte[] body) throws Exception {
        String hdr = "HTTP/1.1 " + code + " " + status + "\r\n"
                + "Content-Length: " + body.length + "\r\n"
                + "Connection: close\r\n"
                + (extraHeaders != null ? extraHeaders : "")
                + "\r\n";
        out.write(hdr.getBytes(StandardCharsets.US_ASCII));
        out.write(body);
        out.flush();
    }

    private String withLocalHttpServer(final int expectedRequests, final RangeResponder responder, CheckedTask task) throws Exception {
        try (ServerSocket server = new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))) {
            Thread t = new Thread(() -> {
                for (int i = 0; i < expectedRequests; i++) {
                    try (Socket sock = server.accept()) {
                        BufferedReader br = new BufferedReader(new InputStreamReader(sock.getInputStream(), StandardCharsets.US_ASCII));
                        String reqLine = br.readLine();
                        String path = "/";
                        if (reqLine != null) {
                            String[] parts = reqLine.split(" ");
                            if (parts.length >= 2) path = parts[1];
                        }
                        String rangeHdr = "";
                        String line;
                        while ((line = br.readLine()) != null && !line.isEmpty()) {
                            if (line.toLowerCase(Locale.US).startsWith("range:")) {
                                rangeHdr = line.substring(6).trim().toLowerCase(Locale.US);
                            }
                        }
                        responder.handle(path, rangeHdr, sock.getOutputStream());
                    } catch (Exception ignored) {
                    }
                }
            });
            t.start();
            String baseUrl = "http://127.0.0.1:" + server.getLocalPort();
            task.run(baseUrl);
            t.join(3000L);
            return baseUrl;
        }
    }

    private interface CheckedTask {
        void run(String baseUrl) throws Exception;
    }

    private static final String PART = "Partial Content";

    private static boolean playable(OkHttpClient http, String url, long length) {
        return StreamProbe.end(http, url, length).finalUrl != null;
    }

    @Test
    public void whenTheLengthIsKnownOnlyTheEndIsRead() throws Exception {
        final OkHttpClient http = new OkHttpClient();
        withLocalHttpServer(1, (path, rng, out) -> {
            boolean end = "bytes=4999998-4999999".equals(rng);
            writeHttpResponse(out, end ? 206 : 403, PART, "Content-Range: bytes 4999998-4999999/5000000\r\n", new byte[]{1, 2});
        }, baseUrl -> Assert.assertTrue(playable(http, baseUrl + "/ok", 5_000_000L)));

        withLocalHttpServer(1, (path, rng, out) -> writeHttpResponse(out, 403, "Forbidden", "", new byte[0]),
                baseUrl -> Assert.assertFalse("chỉ cho nghe phút đầu", playable(http, baseUrl + "/cut", 5_000_000L)));
    }

    @Test
    public void whenTheLengthIsUnknownOrWrongTheStartAndTheOneMegabyteMarkAreRead() throws Exception {
        final OkHttpClient http = new OkHttpClient();
        RangeResponder healthy = (path, rng, out) -> {
            if ("bytes=0-".equals(rng)) {
                writeHttpResponse(out, 206, PART, "Content-Range: bytes 0-63/3000000\r\n", new byte[]{1, 2, 3, 4});
            } else if (rng.startsWith("bytes=1048576")) {
                writeHttpResponse(out, 206, PART, "Content-Range: bytes 1048576-1048577/3000000\r\n", new byte[]{5, 6});
            } else {
                writeHttpResponse(out, 416, "Range Not Satisfiable", "", new byte[0]);
            }
        };
        withLocalHttpServer(2, healthy, baseUrl -> Assert.assertTrue(playable(http, baseUrl + "/unknown", 0L)));
        withLocalHttpServer(3, healthy, baseUrl -> Assert.assertTrue(
                "độ dài YouTube báo sai thì thử theo cách không cần độ dài", playable(http, baseUrl + "/wrong", 9_000_000L)));

        withLocalHttpServer(2, (path, rng, out) -> {
            boolean start = "bytes=0-".equals(rng);
            writeHttpResponse(out, start ? 206 : 403, PART,
                    start ? "Content-Range: bytes 0-99/5000000\r\n" : "", new byte[]{1, 2, 3, 4});
        }, baseUrl -> Assert.assertFalse("bị cắt ở mốc 1 MB", playable(http, baseUrl + "/mid403", 0L)));

        withLocalHttpServer(1, (path, rng, out) -> writeHttpResponse(
                out, 206, PART, "Content-Range: bytes 0-99/120000\r\n", new byte[]{1, 2}),
                baseUrl -> Assert.assertTrue("bài ngắn hơn 1 MB thì mở được đầu bài là đủ",
                        playable(http, baseUrl + "/short", 0L)));
    }

    @Test
    public void redirectsAreFollowedOnceAndNetworkTroubleIsNotARefusal() throws Exception {
        final OkHttpClient http = new OkHttpClient();
        withLocalHttpServer(2, (path, rng, out) -> {
            if ("/redir".equals(path)) {
                writeHttpResponse(out, 302, "Found", "Location: /edge-final\r\n", new byte[0]);
            } else {
                writeHttpResponse(out, 206, PART, "Content-Range: bytes 98-99/100\r\n", new byte[]{1, 2});
            }
        }, baseUrl -> Assert.assertEquals(
                baseUrl + "/edge-final", StreamProbe.end(http, baseUrl + "/redir", 100L).finalUrl));

        ServerSocket closed = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
        String nobody = "http://127.0.0.1:" + closed.getLocalPort() + "/x";
        closed.close();
        StreamProbe.Outcome outcome = StreamProbe.end(http, nobody, 100L);
        Assert.assertNull(outcome.finalUrl);
        Assert.assertTrue(outcome.networkFailed);
    }

    @Test
    public void findsTheSecondServerWrittenInTheLink() {
        String link = "https://rr12---sn-42u-i5olk.googlevideo.com/videoplayback?expire=1&mn=sn-42u-i5olk%2Csn-ojhoai-5b&fvip=5&sig=a%3D%3D";
        Assert.assertEquals("https://rr5---sn-ojhoai-5b.googlevideo.com/videoplayback?expire=1"
                + "&mn=sn-42u-i5olk%2Csn-ojhoai-5b&fvip=5&sig=a%3D%3D", StreamProbe.otherHost(link));
        Assert.assertNull(StreamProbe.otherHost("https://rr5---sn-b.googlevideo.com/v?mn=sn-a%2Csn-b&fvip=5"));
        Assert.assertNull(StreamProbe.otherHost("https://rr5---sn-a.googlevideo.com/v?mn=sn-a&fvip=5"));
        Assert.assertNull(StreamProbe.otherHost("https://rr5---sn-a.googlevideo.com/v?mn=sn-a%2Cevil.com%2F&fvip=5"));
        Assert.assertNull(StreamProbe.otherHost("https://example.com/nhac.mp3"));
        Assert.assertNull(StreamProbe.otherHost("không phải link"));
    }

    @Test
    public void testPickProgressiveDownloadCandidatePrefersAacAndRejectsHlsOnly() {
        YouTubeResolver.StreamResult aacResult = new YouTubeResolver.StreamResult(
                "Nhạc Chill",
                "https://rr1.googlevideo.com/videoplayback?itag=18&mime=video%2Fmp4",
                "https://rr1.googlevideo.com/videoplayback?itag=140&mime=audio%2Fmp4",
                false);
        YouTubeResolver.DownloadCandidate aacCand = YouTubeResolver.pickProgressiveDownloadCandidate(aacResult);
        Assert.assertNotNull(aacCand);
        Assert.assertEquals(".m4a", aacCand.extension);
        Assert.assertTrue(aacCand.url.contains("itag=140"));

        YouTubeResolver.StreamResult muxedOnly = new YouTubeResolver.StreamResult(
                "Live Audio",
                "https://rr1.googlevideo.com/videoplayback?itag=18",
                null,
                false);
        YouTubeResolver.DownloadCandidate muxedCand = YouTubeResolver.pickProgressiveDownloadCandidate(muxedOnly);
        Assert.assertNotNull(muxedCand);
        Assert.assertEquals(".mp4", muxedCand.extension);

        YouTubeResolver.StreamResult hlsOnly = new YouTubeResolver.StreamResult(
                "HLS Only",
                "https://manifest.googlevideo.com/api/manifest/hls_playlist/index.m3u8",
                null,
                true);
        Assert.assertNull(YouTubeResolver.pickProgressiveDownloadCandidate(hlsOnly));
    }

    @Test
    public void testDownloadUrlWithResumeRecoversFromMidStreamCut() throws Exception {
        final OkHttpClient http = new OkHttpClient();
        final byte[] fullPayload = new byte[120];
        for (int i = 0; i < fullPayload.length; i++) {
            fullPayload[i] = (byte) (i & 0x7F);
        }
        File outDir = tempFolder.newFolder("usb_dl");
        File partFile = new File(outDir, ".track.m4a.part");

        withLocalHttpServer(2, (path, rng, out) -> {
            if (rng.isEmpty()) {
                // Advertise Content-Length: 120 yet drop socket after writing first 50 bytes
                String hdr = "HTTP/1.1 200 OK\r\nContent-Length: 120\r\nConnection: close\r\n\r\n";
                out.write(hdr.getBytes(StandardCharsets.US_ASCII));
                out.write(fullPayload, 0, 50);
                out.flush();
            } else if ("bytes=50-".equals(rng)) {
                byte[] rest = new byte[70];
                System.arraycopy(fullPayload, 50, rest, 0, 70);
                writeHttpResponse(out, 206, "Partial Content",
                        "Content-Range: bytes 50-119/120\r\n", rest);
            } else {
                writeHttpResponse(out, 416, "Range Not Satisfiable", "", new byte[0]);
            }
        }, baseUrl -> {
            final int[] maxPct = new int[]{0};
            YouTubeResolver.downloadUrlWithResume(http, null, baseUrl + "/audio.m4a", partFile,
                    new YouTubeResolver.DownloadCallback() {
                        @Override public void onStarted(String title) {}
                        @Override public void onProgress(int percent, long d, long t) {
                            if (percent > maxPct[0]) maxPct[0] = percent;
                        }
                        @Override public void onSuccess(File f, String t, UsbStorageHelper.SaveLocation l) {}
                        @Override public void onError(String message) {}
                    });
            Assert.assertEquals(100, maxPct[0]);
        });

        Assert.assertTrue(partFile.exists());
        Assert.assertEquals(120L, partFile.length());
        ByteArrayOutputStream actual = new ByteArrayOutputStream();
        try (FileInputStream fis = new FileInputStream(partFile)) {
            byte[] buf = new byte[64];
            int n;
            while ((n = fis.read(buf)) != -1) actual.write(buf, 0, n);
        }
        Assert.assertArrayEquals(fullPayload, actual.toByteArray());
    }

    /** Sóng chập chờn làm đứt nhiều lần liền, lần nào cũng tải thêm được một ít: phải tải cho xong chứ không bỏ cuộc. */
    @Test
    public void testDownloadSurvivesManyCuts() throws Exception {
        final byte[] song = new byte[120];
        for (int i = 0; i < song.length; i++) song[i] = (byte) i;
        final File partFile = new File(tempFolder.newFolder("usb_cuts"), ".song.part");
        withLocalHttpServer(5, (path, rng, out) -> {
            int from = rng.isEmpty() ? 0 : Integer.parseInt(rng.substring(6, rng.indexOf('-')));
            String header = rng.isEmpty() ? "HTTP/1.1 200 OK\r\n"
                    : "HTTP/1.1 206 Partial Content\r\nContent-Range: bytes " + from + "-119/120\r\n";
            out.write((header + "Content-Length: " + (120 - from) + "\r\nConnection: close\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
            out.write(song, from, Math.min(25, 120 - from));
            out.flush();
        }, baseUrl -> YouTubeResolver.downloadUrlWithResume(new OkHttpClient(), null, baseUrl + "/a.m4a", partFile, null));
        byte[] saved = new byte[120];
        try (java.io.DataInputStream in = new java.io.DataInputStream(new FileInputStream(partFile))) {
            in.readFully(saved);
        }
        Assert.assertEquals(120L, partFile.length());
        Assert.assertArrayEquals(song, saved);
    }

    @Test
    public void testStorageProblemsAreNotTreatedAsWeakNetwork() {
        Assert.assertTrue(YouTubeResolver.isStorageProblem(
                new java.io.IOException("write failed: ENOSPC (No space left on device)")));
        Assert.assertTrue(YouTubeResolver.isStorageProblem(new java.io.FileNotFoundException("/mnt/usb/.a.part")));
        Assert.assertFalse(YouTubeResolver.isStorageProblem(new java.net.SocketTimeoutException("timeout")));
        Assert.assertFalse(YouTubeResolver.isStorageProblem(new java.io.IOException()));
    }
}
