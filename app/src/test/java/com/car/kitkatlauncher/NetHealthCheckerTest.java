package com.car.kitkatlauncher;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

import okhttp3.OkHttpClient;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class NetHealthCheckerTest {

    @Before
    public void setUp() {
        NetHealthChecker.resetStateForTest();
    }

    @After
    public void tearDown() {
        NetHealthChecker.resetStateForTest();
    }

    private static void waitUntilOnlineIs(boolean expected) throws InterruptedException {
        for (int i = 0; i < 300 && NetHealthChecker.shouldAttemptOnline(null) != expected; i++) Thread.sleep(10);
        assertEquals(expected, NetHealthChecker.shouldAttemptOnline(null));
    }

    @Test
    public void goesOfflineOnlyWhenTheInternetIsReallyUnreachable() throws Exception {
        NetHealthChecker.setReachabilityForTest(() -> false);
        assertTrue(NetHealthChecker.shouldAttemptOnline(null));

        NetHealthChecker.markOnlineFailure(new UnknownHostException("mt1.google.com"));
        waitUntilOnlineIs(false);

        NetHealthChecker.markOnlineSuccess();
        assertTrue(NetHealthChecker.shouldAttemptOnline(null));
        assertTrue(NetHealthChecker.wasRecentlyOnlineOk());
    }

    @Test
    public void oneSlowServerDoesNotTakeTheWholeAppOffline() throws Exception {
        java.util.concurrent.atomic.AtomicInteger probes = new java.util.concurrent.atomic.AtomicInteger();
        NetHealthChecker.setReachabilityForTest(() -> {
            probes.incrementAndGet();
            return true;
        });
        NetHealthChecker.markOnlineFailure(new SocketTimeoutException("overpass is slow"));
        for (int i = 0; i < 300 && probes.get() == 0; i++) Thread.sleep(10);
        Thread.sleep(50);
        assertEquals(1, probes.get());
        assertTrue(NetHealthChecker.shouldAttemptOnline(null));

        // Vừa có thứ tải được: khỏi cần thử mạng.
        NetHealthChecker.markOnlineSuccess();
        NetHealthChecker.markOnlineFailure(new SocketTimeoutException("photon is slow"));
        Thread.sleep(50);
        assertEquals(1, probes.get());
        assertTrue(NetHealthChecker.shouldAttemptOnline(null));
    }

    @Test
    public void connectivityFailureDetectionUnwrapsNestedCauses() {
        Exception wrapped = new RuntimeException("outer",
                new IOException("middle", new SocketTimeoutException("connect timed out")));
        assertTrue(NetHealthChecker.isLikelyConnectivityFailure(wrapped));
        assertTrue(NetHealthChecker.isLikelyConnectivityFailure(
                new IOException("Unable to resolve host router.project-osrm.org")));
        assertFalse(NetHealthChecker.isLikelyConnectivityFailure(
                new IllegalArgumentException("bad JSON payload")));
    }

    @Test
    public void deriveFastClientAppliesBoundedTimeouts() {
        OkHttpClient base = new OkHttpClient();
        OkHttpClient fast = NetHealthChecker.deriveFastClient(base, 2200L, 3500L);
        assertNotNull(fast);
        assertEquals(2200, fast.connectTimeoutMillis());
        assertEquals(3500, fast.readTimeoutMillis());
    }
}
