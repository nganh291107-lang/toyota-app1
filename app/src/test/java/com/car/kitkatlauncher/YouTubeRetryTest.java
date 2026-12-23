package com.car.kitkatlauncher;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** Chạy với máy chủ thật trên máy: cố tình ngắt kết nối vài lần đầu như khi xe đi qua chỗ sóng yếu. */
public class YouTubeRetryTest {

    private static final long[] FAST_DELAYS = {0L, 5L, 10L};

    private interface Task {
        void run(OkHttpClient http, String url, AtomicInteger accepted) throws Exception;
    }

    private static void withFlakyServer(final int dropFirst, final int httpCode, Task task) throws Exception {
        final AtomicInteger accepted = new AtomicInteger();
        try (ServerSocket server = new ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))) {
            Thread t = new Thread(() -> {
                while (!server.isClosed()) {
                    try (Socket s = server.accept()) {
                        int n = accepted.incrementAndGet();
                        BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), "US-ASCII"));
                        String line;
                        while ((line = r.readLine()) != null && !line.isEmpty()) {
                            // đọc hết phần đầu của yêu cầu
                        }
                        if (n <= dropFirst) continue; // đóng luôn, không trả lời
                        OutputStream out = s.getOutputStream();
                        out.write(("HTTP/1.1 " + httpCode + " X\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok")
                                .getBytes("US-ASCII"));
                        out.flush();
                    } catch (IOException ignored) {
                    }
                }
            });
            t.setDaemon(true);
            t.start();
            OkHttpClient http = new OkHttpClient.Builder()
                    .retryOnConnectionFailure(false)
                    .connectTimeout(2, TimeUnit.SECONDS).readTimeout(2, TimeUnit.SECONDS).build();
            task.run(http, "http://127.0.0.1:" + server.getLocalPort() + "/", accepted);
        }
    }

    private static String get(OkHttpClient http, String url) throws Exception {
        try (Response r = http.newCall(new Request.Builder().url(url).build()).execute()) {
            if (!r.isSuccessful()) throw new Exception("HTTP " + r.code());
            return r.body().string();
        }
    }

    @Test
    public void recoversWhenTheFirstTwoConnectionsAreDropped() throws Exception {
        withFlakyServer(2, 200, (http, url, accepted) -> {
            assertEquals("ok", YouTubeResolver.retryOnConnectionDrop(
                    http, FAST_DELAYS, 10_000L, () -> false, attempt -> get(http, url)));
            assertEquals(3, accepted.get());
        });
    }

    @Test
    public void reportsANetworkErrorWhenEveryAttemptIsDropped() throws Exception {
        withFlakyServer(99, 200, (http, url, accepted) -> {
            try {
                YouTubeResolver.retryOnConnectionDrop(
                        http, FAST_DELAYS, 10_000L, () -> false, attempt -> get(http, url));
                fail("phải báo lỗi");
            } catch (IOException e) {
                assertTrue(AudioErrorText.describe(e), AudioErrorText.isConnectionDrop(e));
            }
            assertEquals(3, accepted.get());
        });
    }

    @Test
    public void serverRefusalIsNotRetried() throws Exception {
        withFlakyServer(0, 403, (http, url, accepted) -> {
            try {
                YouTubeResolver.retryOnConnectionDrop(
                        http, FAST_DELAYS, 10_000L, () -> false, attempt -> get(http, url));
                fail("phải báo lỗi");
            } catch (Exception e) {
                assertEquals("HTTP 403", e.getMessage());
            }
            assertEquals(1, accepted.get());
        });
    }

    @Test
    public void stopsWhenTheDeviceGoesOfflineOrTimeRunsOut() throws Exception {
        final int[] calls = new int[1];
        YouTubeResolver.YouTubeCall<String> alwaysDropped = attempt -> {
            calls[0]++;
            throw new java.net.SocketTimeoutException();
        };
        OkHttpClient http = new OkHttpClient();
        for (boolean offline : new boolean[]{true, false}) {
            calls[0] = 0;
            try {
                YouTubeResolver.retryOnConnectionDrop(
                        http, FAST_DELAYS, offline ? 10_000L : 1L, () -> offline, alwaysDropped);
                fail("phải báo lỗi");
            } catch (java.net.SocketTimeoutException expected) {
                assertEquals(1, calls[0]);
            }
        }
    }
}
