package com.car.kitkatlauncher;

import android.content.Context;
import android.os.Looper;

import org.conscrypt.Conscrypt;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URL;
import java.security.KeyStore;
import java.security.Security;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.TrustAnchor;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

import okhttp3.ConnectionPool;
import okhttp3.ConnectionSpec;
import okhttp3.Dns;
import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.TlsVersion;

/**
 * Configures TLS 1.2/1.3 (via Conscrypt when available, with Android 4.x fallback)
 * and augments the legacy system trust store with modern public Root CAs.
 */
public final class TlsHelper {

    private static volatile boolean initialized = false;
    private static volatile boolean conscryptLoaded = false;
    private static CompositeX509TrustManager compositeTrustManager;
    private static SSLSocketFactory tlsSocketFactory;
    /** Một client dùng chung cho cả app: chung kết nối, chung luồng, chỉ dựng TLS một lần. */
    private static volatile OkHttpClient sharedClient;
    /** Như trên nhưng giữ kết nối riêng cho YouTube, để khi YouTube phải mở lại kết nối thì bản đồ không bị ảnh hưởng. */
    private static volatile OkHttpClient sharedYouTubeClient;
    private static volatile TrustedDns trustedDns;

    /*
     * Khi bắt tay TLS lỗi, OkHttp thử lại bằng cấu hình kế tiếp trong danh sách. Mặc định của OkHttp là
     * lùi về TLS 1.0, mà máy chủ Google từ chối TLS 1.0, nên một lần rớt sóng 4G lúc bắt tay lại hiện
     * thành "lỗi bảo mật". Ở đây lần thử thứ hai dùng TLS 1.2 để thật sự có cơ hội thành công.
     */
    private static final ConnectionSpec TLS_13_12 = new ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
            .tlsVersions(TlsVersion.TLS_1_3, TlsVersion.TLS_1_2)
            .build();
    private static final ConnectionSpec TLS_12_ONLY = new ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
            .tlsVersions(TlsVersion.TLS_1_2)
            .build();

    /*
     * Hiệu chỉnh giờ cho TLS: đầu xe hay bị reset giờ về năm build ROM (2016) khi mất nguồn,
     * khiến mọi chứng chỉ HTTPS bị coi là chưa có hiệu lực ("Lỗi TLS").
     * Giờ chuẩn lấy từ header Date của một request HTTP thường, hoặc từ GPS.
     */
    /** Mốc tối thiểu hợp lý cho giờ hệ thống (19/12/2026 12:00 UTC). Giờ máy trước mốc này chắc chắn là sai. */
    static final long MIN_PLAUSIBLE_TIME_MS = 1797681600000L;
    private static final String[] TIME_SYNC_URLS = new String[]{
            "http://connectivitycheck.gstatic.com/generate_204",
            "http://www.youtube.com/generate_204",
            "http://www.google.com/generate_204",
            "http://clients3.google.com/generate_204",
            "http://www.msftconnecttest.com/connecttest.txt"
    };
    private static volatile boolean networkTimeKnown = false;
    private static volatile long networkTimeOffsetMs = 0L;
    private static volatile boolean gpsTimeKnown = false;
    private static volatile long gpsTimeOffsetMs = 0L;
    private static volatile long lastBlockingSyncAttemptMs = 0L;
    private static volatile boolean timeSyncRunning = false;
    private static volatile Set<TrustAnchor> cachedAnchors;

    private TlsHelper() {
    }

    public static synchronized void install(Context context) {
        if (initialized) {
            return;
        }
        try {
            Security.insertProviderAt(Conscrypt.newProvider(), 1);
            conscryptLoaded = true;
        } catch (Throwable ignored) {
            conscryptLoaded = false;
        }

        try {
            X509TrustManager systemTm = createDefaultTrustManager(null);
            X509TrustManager extraTm = createExtraRootsTrustManager(context);
            compositeTrustManager = new CompositeX509TrustManager(systemTm, extraTm);

            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, new TrustManager[]{compositeTrustManager}, null);

            tlsSocketFactory = new Tls12SocketFactory(sslContext.getSocketFactory());
            SSLContext.setDefault(sslContext);
            HttpsURLConnection.setDefaultSSLSocketFactory(tlsSocketFactory);
        } catch (Throwable ignored) {
        }
        initialized = tlsSocketFactory != null;
        // Giờ máy hợp lý thì không cần hỏi giờ mạng lúc khởi động; nếu chứng chỉ vẫn lỗi vì giờ
        // thì resolveTrustedNowForTls() sẽ hỏi ngay lúc đó.
        if (System.currentTimeMillis() < MIN_PLAUSIBLE_TIME_MS) {
            syncNetworkTimeAsync();
        }
    }

    // ---------------------------------------------------------------------------------------
    // Giờ chuẩn cho TLS
    // ---------------------------------------------------------------------------------------

    /** Giờ dùng để kiểm tra chứng chỉ: giờ mạng > giờ GPS > giờ máy (không sớm hơn mốc tối thiểu). */
    public static long correctedNowMs() {
        long now = System.currentTimeMillis();
        if (networkTimeKnown) return now + networkTimeOffsetMs;
        if (gpsTimeKnown) return now + gpsTimeOffsetMs;
        return Math.max(now, MIN_PLAUSIBLE_TIME_MS);
    }

    /** true nếu giờ hệ thống của xe lệch hơn 1 ngày so với giờ chuẩn (hoặc rõ ràng bị reset). */
    public static boolean isSystemClockSuspicious() {
        return Math.abs(correctedNowMs() - System.currentTimeMillis()) >= ClockSkewTrust.ONE_DAY_MS;
    }

    /** Ghi nhận giờ từ GPS (vệ tinh). Bỏ qua nếu giá trị vô lý (một số đầu xe trả về giờ hệ thống). */
    public static void noteGpsTimeMs(long gpsUtcMs) {
        if (gpsUtcMs < MIN_PLAUSIBLE_TIME_MS) return;
        gpsTimeOffsetMs = gpsUtcMs - System.currentTimeMillis();
        gpsTimeKnown = true;
    }

    /** Ghi nhận giờ chuẩn từ phản hồi HTTP/HTTPS bất kỳ để tránh chờ sync lại. */
    static void noteNetworkTimeMs(long serverUtcMs, long rttMidpointMs) {
        if (serverUtcMs < MIN_PLAUSIBLE_TIME_MS) return;
        networkTimeOffsetMs = serverUtcMs - rttMidpointMs;
        networkTimeKnown = true;
    }

    /** Lấy giờ chuẩn từ mạng ở luồng nền (không ảnh hưởng giao diện). */
    public static void syncNetworkTimeAsync() {
        if (timeSyncRunning) return;
        timeSyncRunning = true;
        CarThreads.start("tls-time-sync", CarThreads.WAITED_FOR, () -> {
            try {
                syncNetworkTimeBlocking(4000);
            } finally {
                timeSyncRunning = false;
            }
        });
    }

    /** Đọc header Date qua HTTP thường (không cần TLS nên không bị ảnh hưởng bởi giờ sai). */
    static boolean syncNetworkTimeBlocking(int timeoutMs) {
        for (String u : TIME_SYNC_URLS) {
            HttpURLConnection conn = null;
            try {
                long before = System.currentTimeMillis();
                conn = (HttpURLConnection) new URL(u).openConnection();
                conn.setConnectTimeout(timeoutMs);
                conn.setReadTimeout(timeoutMs);
                conn.setInstanceFollowRedirects(false);
                conn.setUseCaches(false);
                conn.setRequestProperty("Connection", "close");
                conn.getResponseCode();
                long serverDate = conn.getHeaderFieldDate("Date", 0L);
                long after = System.currentTimeMillis();
                if (serverDate >= MIN_PLAUSIBLE_TIME_MS) {
                    // Header Date chỉ chính xác đến giây; lấy giữa thời gian request.
                    noteNetworkTimeMs(serverDate, (before + after) / 2L);
                    return true;
                }
            } catch (Throwable ignored) {
            } finally {
                if (conn != null) {
                    try {
                        conn.disconnect();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        return false;
    }

    /**
     * Được gọi khi kiểm tra chứng chỉ thất bại vì thời gian: nếu chưa có giờ mạng thì thử lấy ngay
     * (đang ở luồng mạng của OkHttp nên được phép chờ), tối đa 1 lần mỗi 8 giây.
     */
    private static long resolveTrustedNowForTls() {
        if (!networkTimeKnown) {
            long now = System.currentTimeMillis();
            boolean onMainThread = Looper.myLooper() != null && Looper.myLooper() == Looper.getMainLooper();
            if (!onMainThread && Math.abs(now - lastBlockingSyncAttemptMs) > 8_000L) {
                lastBlockingSyncAttemptMs = now;
                syncNetworkTimeBlocking(3000);
            }
        }
        return correctedNowMs();
    }

    private static Set<TrustAnchor> trustAnchors() {
        Set<TrustAnchor> anchors = cachedAnchors;
        if (anchors == null && compositeTrustManager != null) {
            anchors = ClockSkewTrust.buildAnchors(compositeTrustManager.loadAllIssuers());
            cachedAnchors = anchors;
        }
        return anchors;
    }

    public static boolean isConscryptLoaded() {
        return conscryptLoaded;
    }

    /** false nếu lần dựng TLS vừa rồi hỏng (thường do thiếu RAM lúc máy vừa bật); gọi lại sau sẽ thử dựng lại. */
    public static boolean isReady() {
        return initialized;
    }

    /**
     * Client HTTP dùng chung. Lần gọi đầu tốn thời gian (nạp Conscrypt, đọc chứng chỉ gốc) nên phải gọi
     * ở luồng nền; các lần sau trả về ngay.
     */
    public static OkHttpClient createOkHttpClient(Context context) {
        OkHttpClient ready = sharedClient;
        if (ready != null) {
            return ready;
        }
        synchronized (TlsHelper.class) {
            if (sharedClient == null) {
                OkHttpClient built = buildOkHttpClient(context);
                if (tlsSocketFactory == null) {
                    return built; // TLS chưa dựng được (ví dụ thiếu RAM): không giữ lại, lần gọi sau thử lại
                }
                sharedClient = built;
            }
            return sharedClient;
        }
    }

    /** Client cho mọi việc của YouTube: lấy link, tải nhạc, ảnh bìa. Gọi ở luồng nền như {@link #createOkHttpClient}. */
    public static OkHttpClient createYouTubeClient(Context context) {
        OkHttpClient ready = sharedYouTubeClient;
        if (ready != null) {
            return ready;
        }
        OkHttpClient base = createOkHttpClient(context);
        synchronized (TlsHelper.class) {
            if (sharedYouTubeClient != null) {
                return sharedYouTubeClient;
            }
            OkHttpClient built = base.newBuilder()
                    .connectionPool(new ConnectionPool(5, 4, TimeUnit.MINUTES))
                    // Kết nối giữ sẵn qua 4G có thể chết mà máy không biết; hỏi thăm định kỳ để kịp bỏ nó đi
                    // thay vì phát hiện đúng lúc người lái bấm bài và phải chờ hết giờ.
                    .pingInterval(15, TimeUnit.SECONDS)
                    .build();
            if (base == sharedClient) {
                sharedYouTubeClient = built;
            }
            return built;
        }
    }

    /** Xe chuyển sang mạng khác: bỏ kết nối và địa chỉ của mạng cũ. Phải gọi ở luồng nền vì có đóng socket. */
    static void onNetworkChanged() {
        TrustedDns dns = trustedDns;
        if (dns != null) dns.onNetworkChanged();
        for (OkHttpClient client : new OkHttpClient[]{sharedClient, sharedYouTubeClient}) {
            if (client != null) client.connectionPool().evictAll();
        }
    }

    private static OkHttpClient buildOkHttpClient(Context context) {
        install(context);
        final TrustedDns.DirectSource publicDns = new TrustedDns.DirectSource();
        final TrustedDns.EncryptedSource httpsDns = new TrustedDns.EncryptedSource();
        final TrustedDns dns = new TrustedDns(
                new ResilientDns(Dns.SYSTEM, 1000L, publicDns), publicDns, httpsDns);
        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .connectionPool(new ConnectionPool(8, 4, TimeUnit.MINUTES))
                .dns(dns)
                .followRedirects(true)
                .followSslRedirects(true)
                .addInterceptor(new Interceptor() {
                    @Override
                    public Response intercept(Chain chain) throws IOException {
                        long t0 = System.currentTimeMillis();
                        Response resp = chain.proceed(chain.request());
                        Date d = resp.headers().getDate("Date");
                        if (d != null) {
                            long t1 = System.currentTimeMillis();
                            noteNetworkTimeMs(d.getTime(), (t0 + t1) / 2L);
                        }
                        return resp;
                    }
                })
                .addInterceptor(new ImpostorGuard(dns))
                .connectionSpecs(Arrays.asList(
                        TLS_13_12,
                        TLS_12_ONLY,
                        ConnectionSpec.CLEARTEXT
                ));

        if (tlsSocketFactory != null && compositeTrustManager != null) {
            builder.sslSocketFactory(tlsSocketFactory, compositeTrustManager);
        }
        OkHttpClient built = builder.build();

        OkHttpClient.Builder dnsClient = built.newBuilder()
                .dns(TrustedDns.EncryptedSource.FIXED_ADDRESSES)
                .connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(3, TimeUnit.SECONDS)
                .callTimeout(5, TimeUnit.SECONDS);
        dnsClient.interceptors().clear();
        httpsDns.setClient(dnsClient.build());
        trustedDns = dns;
        return built;
    }

    /**
     * Máy chủ YouTube đưa ra chứng chỉ không hợp lệ thì gần như chắc chắn DNS của mạng đã trỏ tên miền sang máy chủ
     * khác. Tra lại địa chỉ qua HTTPS rồi gọi lại đúng một lần. Chứng chỉ giả thì không bao giờ được chấp nhận.
     */
    static final class ImpostorGuard implements Interceptor {
        private final TrustedDns dns;

        ImpostorGuard(TrustedDns dns) {
            this.dns = dns;
        }

        @Override
        public Response intercept(Chain chain) throws IOException {
            Request request = chain.request();
            String host = request.url().host();
            boolean alreadyKnown = dns.isHijacked(host);
            try {
                return chain.proceed(request);
            } catch (IOException e) {
                if (alreadyKnown || !AudioErrorText.isCertificateFailure(e) || !dns.distrust(host)) throw e;
                NetTrace.add("Gặp máy chủ giả ở " + host + ", đang tìm máy chủ thật");
                return chain.proceed(request);
            }
        }
    }

    private static X509TrustManager createDefaultTrustManager(KeyStore keyStore) throws Exception {
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(keyStore);
        for (TrustManager tm : tmf.getTrustManagers()) {
            if (tm instanceof X509TrustManager) {
                return (X509TrustManager) tm;
            }
        }
        throw new IllegalStateException("No X509TrustManager found");
    }

    private static X509TrustManager createExtraRootsTrustManager(Context context) {
        if (context == null) {
            return null;
        }
        try (InputStream is = context.getResources().openRawResource(R.raw.modern_roots)) {
            CertificateFactory cf = CertificateFactory.getInstance("X.509");
            Collection<? extends Certificate> certs = cf.generateCertificates(is);

            KeyStore ks = KeyStore.getInstance(KeyStore.getDefaultType());
            ks.load(null, null);
            int idx = 0;
            for (Certificate cert : certs) {
                ks.setCertificateEntry("root_" + idx++, cert);
            }
            return createDefaultTrustManager(ks);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Tên nơi cấp chứng chỉ của máy chủ (phần CN), ví dụ "WE2". */
    static String issuerName(X509Certificate[] chain) {
        if (chain == null || chain.length == 0 || chain[0] == null) return "không rõ";
        String full = chain[0].getIssuerX500Principal().getName();
        for (String part : full.split(",")) {
            String p = part.trim();
            if (p.toUpperCase(Locale.ROOT).startsWith("CN=")) return p.substring(3);
        }
        return full;
    }

    private static final class CompositeX509TrustManager implements X509TrustManager {
        private final X509TrustManager systemTm;
        private final X509TrustManager extraTm;

        CompositeX509TrustManager(X509TrustManager systemTm, X509TrustManager extraTm) {
            this.systemTm = systemTm;
            this.extraTm = extraTm;
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            systemTm.checkClientTrusted(chain, authType);
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            try {
                checkNormally(chain, authType);
            } catch (CertificateException e) {
                // Giờ trên xe sai (thường bị reset về 2016): kiểm tra lại cả chuỗi theo giờ chuẩn.
                long systemNow = System.currentTimeMillis();
                long trustedNow = resolveTrustedNowForTls();
                if (!ClockSkewTrust.shouldRetryWithCorrectedTime(chain, systemNow, trustedNow)) {
                    throw rejected(chain, e);
                }
                try {
                    ClockSkewTrust.validateChainAt(chain, trustAnchors(), new Date(trustedNow));
                } catch (CertificateException stillInvalid) {
                    throw rejected(chain, stillInvalid);
                }
            }
        }

        /** Ghi lại ai đã cấp chứng chỉ bị từ chối: biết tên là biết mạng nào đang chen vào giữa. */
        private static CertificateException rejected(X509Certificate[] chain, CertificateException cause) {
            String issuer = issuerName(chain);
            NetTrace.add("Từ chối chứng chỉ do \"" + issuer + "\" cấp");
            return new CertificateException("do \"" + issuer + "\" cấp: " + cause.getMessage(), cause);
        }

        private void checkNormally(X509Certificate[] chain, String authType) throws CertificateException {
            if (extraTm != null) {
                try {
                    extraTm.checkServerTrusted(chain, authType);
                    return;
                } catch (CertificateException | RuntimeException notInOurList) {
                    // Hỏi tiếp kho chứng chỉ của máy.
                }
            }
            try {
                systemTm.checkServerTrusted(chain, authType);
            } catch (RuntimeException brokenStore) {
                throw new CertificateException(brokenStore);
            }
        }

        /**
         * Phía máy khách không dùng danh sách này để kiểm tra máy chủ. Trả về đầy đủ sẽ bắt Android 4.x đọc
         * và phân tích khoảng 140 chứng chỉ hệ thống mỗi lần dựng client, mất hơn một giây trên đầu xe.
         */
        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }

        /** Toàn bộ chứng chỉ gốc (hệ thống + đi kèm app), chỉ dùng khi phải kiểm tra lại theo giờ chuẩn. */
        X509Certificate[] loadAllIssuers() {
            List<X509Certificate> all = new ArrayList<>();
            for (X509TrustManager tm : new X509TrustManager[]{systemTm, extraTm}) {
                X509Certificate[] issuers = tm != null ? tm.getAcceptedIssuers() : null;
                if (issuers != null) {
                    all.addAll(Arrays.asList(issuers));
                }
            }
            return all.toArray(new X509Certificate[0]);
        }
    }

    private static final class Tls12SocketFactory extends SSLSocketFactory {
        private static final String[] PREFERRED_PROTOCOLS = new String[]{
                "TLSv1.3", "TLSv1.2", "TLSv1.1", "TLSv1"
        };
        private final SSLSocketFactory delegate;

        Tls12SocketFactory(SSLSocketFactory delegate) {
            this.delegate = delegate;
        }

        @Override
        public String[] getDefaultCipherSuites() {
            return delegate.getDefaultCipherSuites();
        }

        @Override
        public String[] getSupportedCipherSuites() {
            return delegate.getSupportedCipherSuites();
        }

        @Override
        public Socket createSocket() throws IOException {
            return patch(delegate.createSocket());
        }

        @Override
        public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws IOException {
            return patch(delegate.createSocket(s, host, port, autoClose));
        }

        @Override
        public Socket createSocket(String host, int port) throws IOException {
            return patch(delegate.createSocket(host, port));
        }

        @Override
        public Socket createSocket(String host, int port, InetAddress localHost, int localPort) throws IOException {
            return patch(delegate.createSocket(host, port, localHost, localPort));
        }

        @Override
        public Socket createSocket(InetAddress host, int port) throws IOException {
            return patch(delegate.createSocket(host, port));
        }

        @Override
        public Socket createSocket(InetAddress address, int port, InetAddress localAddress, int localPort) throws IOException {
            return patch(delegate.createSocket(address, port, localAddress, localPort));
        }

        private static Socket patch(Socket socket) {
            if (socket instanceof SSLSocket) {
                SSLSocket sslSocket = (SSLSocket) socket;
                String[] supported = sslSocket.getSupportedProtocols();
                if (supported != null) {
                    List<String> supportedList = Arrays.asList(supported);
                    List<String> enabled = new ArrayList<>();
                    for (String p : PREFERRED_PROTOCOLS) {
                        if (supportedList.contains(p)) {
                            enabled.add(p);
                        }
                    }
                    if (!enabled.isEmpty()) {
                        sslSocket.setEnabledProtocols(enabled.toArray(new String[0]));
                    }
                }
                enableSessionResumption(sslSocket);
            }
            return socket;
        }

        /** Nối lại phiên TLS cũ khi tới cùng máy chủ: khỏi kiểm tra lại chuỗi chứng chỉ, đỡ hẳn CPU của đầu xe. */
        private static void enableSessionResumption(SSLSocket socket) {
            if (!conscryptLoaded) return;
            try {
                if (Conscrypt.isConscrypt(socket)) {
                    Conscrypt.setUseSessionTickets(socket, true);
                }
            } catch (Throwable ignored) {
                // Không bật được thì mỗi lần kết nối vẫn bắt tay đầy đủ như trước.
            }
        }
    }
}
