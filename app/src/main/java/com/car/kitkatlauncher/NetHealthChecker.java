package com.car.kitkatlauncher;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Build;

import java.io.IOException;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.NoRouteToHostException;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.OkHttpClient;

/**
 * Tracks real internet reachability (distinguishing connected Wi-Fi/hotspot without WAN data
 * from usable internet) so map tiles and routing fall back instantaneously to offline .map/.rd5.
 */
public final class NetHealthChecker {

    public static final long OFFLINE_COOLDOWN_MS = 15_000L;
    private static final long PROBE_INTERVAL_MS = 4_000L;
    private static final long ONLINE_TRUST_MS = 20_000L;
    /** Vừa tải được thứ gì đó cách đây chừng này thì một yêu cầu hỏng là do máy chủ kia, không phải do mạng. */
    private static final long JUST_WORKED_MS = 3_000L;
    private static final long TRANSPORT_MEMO_MS = 1_000L;
    private static final int PROBE_CONNECT_MS = 2_500;

    interface Reachability {
        boolean isInternetReachable();
    }

    private static volatile long offlineCooldownUntilMs = 0L;
    private static volatile long lastOnlineSuccessAtMs = 0L;
    private static volatile long lastProbeAtMs = 0L;
    private static final AtomicBoolean probeInFlight = new AtomicBoolean(false);
    private static final ExecutorService PROBE_EXECUTOR = CarThreads.pool("net-probe", 1, CarThreads.WAITED_FOR);
    private static volatile Reachability reachability = NetHealthChecker::connectsToInternet;
    private static volatile long transportCheckedAtMs = 0L;
    private static volatile boolean transportConnected = true;

    private NetHealthChecker() {
    }

    private static long nowMs() {
        return System.nanoTime() / 1_000_000L;
    }

    public static void resetStateForTest() {
        offlineCooldownUntilMs = 0L;
        lastOnlineSuccessAtMs = 0L;
        lastProbeAtMs = 0L;
        transportCheckedAtMs = 0L;
        probeInFlight.set(false);
        reachability = NetHealthChecker::connectsToInternet;
    }

    static void setReachabilityForTest(Reachability fake) {
        reachability = fake;
    }

    public static boolean isTransportConnected(Context ctx) {
        if (ctx == null) return true;
        try {
            ConnectivityManager cm =
                    (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Network active = cm.getActiveNetwork();
                if (active == null) return false;
                NetworkCapabilities caps = cm.getNetworkCapabilities(active);
                if (caps != null) {
                    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
                }
            }
            @SuppressWarnings("deprecation")
            NetworkInfo ni = cm.getActiveNetworkInfo();
            return ni != null && ni.isConnected();
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static boolean isSystemValidated(Context ctx) {
        if (ctx == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true;
        try {
            ConnectivityManager cm =
                    (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            Network active = cm.getActiveNetwork();
            if (active == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(active);
            return caps == null || caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static boolean shouldAttemptOnline(Context ctx) {
        long now = nowMs();
        // Bản đồ hỏi câu này cho từng ô, nên chỉ hỏi lại hệ thống mỗi giây một lần.
        if (transportCheckedAtMs == 0L || now - transportCheckedAtMs > TRANSPORT_MEMO_MS) {
            transportConnected = isTransportConnected(ctx);
            transportCheckedAtMs = now;
        }
        if (!transportConnected) {
            return false;
        }
        if (now < offlineCooldownUntilMs) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !isSystemValidated(ctx)) {
            if (!wasRecentlyOnlineOk(now)) {
                probeAsync(ctx, null);
                return false;
            }
        }
        return true;
    }

    public static boolean wasRecentlyOnlineOk() {
        return wasRecentlyOnlineOk(nowMs());
    }

    private static boolean wasRecentlyOnlineOk(long now) {
        long okAt = lastOnlineSuccessAtMs;
        return okAt > 0L && (now - okAt) < ONLINE_TRUST_MS;
    }

    public static void markOnlineSuccess() {
        offlineCooldownUntilMs = 0L;
        lastOnlineSuccessAtMs = nowMs();
    }

    private static void markOfflineTemporarily() {
        offlineCooldownUntilMs = nowMs() + OFFLINE_COOLDOWN_MS;
        lastOnlineSuccessAtMs = 0L;
    }

    /**
     * Một yêu cầu vừa hỏng. Một máy chủ trả lời chậm chưa có nghĩa là mất mạng, nên thử nối ra ngoài lần nữa rồi mới
     * chuyển cả app sang dữ liệu trên máy. Trước đây chỉ một ô bản đồ tải chậm là 15 giây sau đó không tìm được đường
     * qua mạng.
     */
    public static void markOnlineFailure(Throwable err) {
        if (!isLikelyConnectivityFailure(err)) return;
        long now = nowMs();
        long okAt = lastOnlineSuccessAtMs;
        if (okAt > 0L && now - okAt < JUST_WORKED_MS) return;
        if (now < offlineCooldownUntilMs || !probeInFlight.compareAndSet(false, true)) return;
        lastProbeAtMs = now;
        PROBE_EXECUTOR.execute(() -> {
            try {
                probeReachabilityBlocking();
            } finally {
                probeInFlight.set(false);
            }
        });
    }

    public static boolean isLikelyConnectivityFailure(Throwable err) {
        Throwable cur = err;
        for (int depth = 0; depth < 5 && cur != null; depth++) {
            if (cur instanceof UnknownHostException
                    || cur instanceof ConnectException
                    || cur instanceof SocketTimeoutException
                    || cur instanceof NoRouteToHostException
                    || cur instanceof SocketException) {
                return true;
            }
            if (cur instanceof IOException) {
                String msg = cur.getMessage();
                if (msg != null) {
                    String lower = msg.toLowerCase(java.util.Locale.ROOT);
                    if (lower.contains("timeout")
                            || lower.contains("unable to resolve")
                            || lower.contains("unreachable")
                            || lower.contains("failed to connect")
                            || lower.contains("connection reset")
                            || lower.contains("software caused connection abort")) {
                        return true;
                    }
                }
            }
            cur = cur.getCause();
        }
        return false;
    }

    public static OkHttpClient deriveFastClient(OkHttpClient base, long connectMs, long readMs) {
        if (base == null) return null;
        return base.newBuilder()
                .connectTimeout(connectMs, TimeUnit.MILLISECONDS)
                .readTimeout(readMs, TimeUnit.MILLISECONDS)
                .writeTimeout(connectMs, TimeUnit.MILLISECONDS)
                .build();
    }

    private static boolean probeReachabilityBlocking() {
        long startedAt = nowMs();
        if (reachability.isInternetReachable()) {
            markOnlineSuccess();
            return true;
        }
        if (lastOnlineSuccessAtMs >= startedAt) return true; // trong lúc thử thì có yêu cầu khác chạy được
        markOfflineTemporarily();
        return false;
    }

    private static boolean connectsToInternet() {
        for (String host : new String[]{"1.1.1.1", "8.8.8.8"}) {
            Socket socket = new Socket();
            try {
                socket.connect(new InetSocketAddress(host, 443), PROBE_CONNECT_MS);
                return true;
            } catch (Throwable tryNext) {
                // hết danh sách thì coi như không ra được Internet
            } finally {
                try {
                    socket.close();
                } catch (IOException ignored) {
                }
            }
        }
        return false;
    }

    public static void probeAsync(final Context ctx, final Runnable onStateChanged) {
        long now = nowMs();
        if (!isTransportConnected(ctx)) {
            boolean wasOnline = wasRecentlyOnlineOk(now) || now >= offlineCooldownUntilMs;
            markOfflineTemporarily();
            if (wasOnline && onStateChanged != null) {
                onStateChanged.run();
            }
            return;
        }
        if ((now - lastProbeAtMs) < PROBE_INTERVAL_MS || !probeInFlight.compareAndSet(false, true)) {
            return;
        }
        lastProbeAtMs = now;
        final boolean beforeOnline = shouldConsiderOnlineNow(ctx, now);
        PROBE_EXECUTOR.execute(() -> {
            try {
                boolean afterOnline = probeReachabilityBlocking();
                if (onStateChanged != null && afterOnline != beforeOnline) {
                    onStateChanged.run();
                }
            } finally {
                probeInFlight.set(false);
            }
        });
    }

    public static void onConnectivityBroadcast(final Context ctx, final Runnable onStateChanged) {
        offlineCooldownUntilMs = 0L;
        lastProbeAtMs = 0L;
        transportCheckedAtMs = 0L;
        if (!isTransportConnected(ctx)) {
            markOfflineTemporarily();
            if (onStateChanged != null) {
                onStateChanged.run();
            }
            return;
        }
        probeAsync(ctx, onStateChanged);
    }

    private static boolean shouldConsiderOnlineNow(Context ctx, long now) {
        if (now < offlineCooldownUntilMs) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !isSystemValidated(ctx)) {
            return wasRecentlyOnlineOk(now);
        }
        return true;
    }
}
