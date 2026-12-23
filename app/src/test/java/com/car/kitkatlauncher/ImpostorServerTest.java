package com.car.kitkatlauncher;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.Closeable;
import java.io.IOException;
import java.net.InetAddress;
import java.net.Proxy;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

import okhttp3.Dns;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Dựng lại đúng hoàn cảnh trên xe: điện thoại phát mạng trả youtubei.googleapis.com về một máy chủ đứng giữa, máy chủ
 * đó dùng chứng chỉ tự cấp. Hai máy chủ HTTPS thật chạy trong máy, app phải tới được máy chủ thật và không bao giờ gửi
 * yêu cầu nào cho máy chủ giả.
 */
public class ImpostorServerTest {

    private static final String HOST = "youtubei.googleapis.com";
    private static final char[] PASSWORD = "matkhau".toCharArray();
    /** Chứng chỉ chỉ dùng cho bài test này; cả hai đều ghi tên youtubei.googleapis.com, app chỉ tin cái đầu. */
    private static final String TRUSTED_P12 =
            "MIIEdgIBAzCCBCAGCSqGSIb3DQEHAaCCBBEEggQNMIIECTCCASAGCSqGSIb3DQEHAaCCAREEggENMIIBCTCCAQUGCyqGSIb3DQEM"
                    + "CgECoIG9MIG6MGYGCSqGSIb3DQEFDTBZMDgGCSqGSIb3DQEFDDArBBQrl2gBZ8prXG4Yq0ByxUZ24rgNRgICJxACASAwDAYIKoZI"
                    + "hvcNAgkFADAdBglghkgBZQMEASoEEK1BLFqaSpkERf4Q+3k0FhYEUFgh9vNqunqOLdaNFBNHUXWqx9nttRAt6PSD6PT4Qg2GOOVM"
                    + "WvILUY7jNaFFGDCADPrWqRnyRKqaYBzHy+/woE35ssyuELdu640ggKUqhBvkMTYwEQYJKoZIhvcNAQkUMQQeAgBzMCEGCSqGSIb3"
                    + "DQEJFTEUBBJUaW1lIDE3OTgwMDAyMTM2MTcwggLhBgkqhkiG9w0BBwagggLSMIICzgIBADCCAscGCSqGSIb3DQEHATBmBgkqhkiG"
                    + "9w0BBQ0wWTA4BgkqhkiG9w0BBQwwKwQU9PqJR4BeZds5E+edIaNEmMpOI14CAicQAgEgMAwGCCqGSIb3DQIJBQAwHQYJYIZIAWUD"
                    + "BAEqBBAs0uxEC63pgNQkouREEgOxgIICUAoiTq78o0fgosWd+L9YGTBYH2fyXJgNJMrizRIySm019LBXhgsQg5rLoUmSK/6O3fuw"
                    + "vLIzft05DNo7JXafnJcMvNaxVTPWSMatPOYbuMeVGHs5cUcjLDgTV/qqlPOnxPJFsXRDYWxUR/wyFsFykIOkk8/6DtBx7Luniml2"
                    + "QpkCff+Vy+EbD6QaV7AWJtYvq3UgolyQHUa5ieH1eOyKLX6HBYcrn1m8NCL7v0K7wfhdv3r2NxSRUdzGIjuE2a9gt3Ob4W50OVf8"
                    + "4vxJD4XISO0u2oLXsI5GdN1XAJH2KwwqxzCj5sZG54R/ryLeqS74dH9PKvJpNKQx5qVHX1Xw8wwui9Bro2SUt93Ik/WJudDi8AiM"
                    + "cQmklP5260NTjEz0JnbIU4bu68wv16nhulskc8t+lOLFOAJkWwA4U9f06Rv1aTTb5caZdh1YcWqxhzV5+iZqLNo3JwUVO6cH53gE"
                    + "BB8hkIXpIh9NSJZYJ1Ct06EQw5zsp697gqEibcL0W2Z6u85twjFBajh9g39y+j3zL/yadeeqV64u4z3wYqySH+U/K6PKYuGYIVWt"
                    + "HQhOdnY0GXFGR0yFMc7OG0RuT3FqshRQ4PCq+tAw/0K4CzCJBrLsW0R0LiawELbV5sudqWBGEN0NJkrI9EcjtKbG+K2Z3GNXzm5U"
                    + "rWB85YghfdxMxFzOqmCiENjiqs0GynUIVsi55bFpcFrUffxShReljKLF63HWVHqrqLMOqcWC/y55CwdfGyjMgyPIyfDyOxqhd8z7"
                    + "KfSdt6HE1W4PY4qpGhbiKScwTTAxMA0GCWCGSAFlAwQCAQUABCCjCg5RoujLgUBYyw4VxNiqXLRdYW65bhGpqOoAgquI3QQUjR74"
                    + "/KcDaRcHFiLQXhc84SxHv1UCAicQ";
    private static final String SELF_MADE_P12 =
            "MIIEdgIBAzCCBCAGCSqGSIb3DQEHAaCCBBEEggQNMIIECTCCASAGCSqGSIb3DQEHAaCCAREEggENMIIBCTCCAQUGCyqGSIb3DQEM"
                    + "CgECoIG9MIG6MGYGCSqGSIb3DQEFDTBZMDgGCSqGSIb3DQEFDDArBBQU+gz7A2zwA5nVpAjhZTjCvUEj7AICJxACASAwDAYIKoZI"
                    + "hvcNAgkFADAdBglghkgBZQMEASoEEMS7KamFCqXxX73nvUrQyUMEUL9PpHShn8Un8nuyWshsOvXT4QahGEym6hQ23LqFbfM+H0M+"
                    + "SvijOCTYG7G+0I5lcA3FlQnPRbZmexwr89WXlE7SmC8QX2bHwrsMnhgZa06KMTYwEQYJKoZIhvcNAQkUMQQeAgBzMCEGCSqGSIb3"
                    + "DQEJFTEUBBJUaW1lIDE3OTgwMDAyMTQ2MzAwggLhBgkqhkiG9w0BBwagggLSMIICzgIBADCCAscGCSqGSIb3DQEHATBmBgkqhkiG"
                    + "9w0BBQ0wWTA4BgkqhkiG9w0BBQwwKwQUbos9ueEn0hQuHZGVNCprthyrYvwCAicQAgEgMAwGCCqGSIb3DQIJBQAwHQYJYIZIAWUD"
                    + "BAEqBBDCXLkL0Qw/BZ9j/gNrde3kgIICUNudKuYIZWJZ8zBxd4pjdI36HZZGLoZVz7ajoD52n+CMN1EQJWvJJlcM967v3ZCaS2f0"
                    + "vFPaZyJrKYHEi590U+vPLpQvM4mjyv3fnS88WX/RH5dJradqKM62YeLaMiRXTN4FGSDpIioSK0H1/Wyt3IEutm5avOkVmS+kxqTx"
                    + "uiw4C0+Ceasm3uBC6DGv9U1ArQ1mOis/PDYhu8dzP2vPUQ2rjukk/vfNKPJ18MEFyFFkXr/aInJTkTzlDMfOseESZSlXT0RQm1i0"
                    + "tBHGhsS8mnh0MeUni1nRbhbQohhVS+BKPnC9PgdgA1ZLW4xn1xriUWIfBMNB/JlLqjdNt4ux3tJ2k1JxhmaaJUEai/oyr+YM5MGV"
                    + "EDPBZUyfC58aMnIgPvJOozeBQz0yOXoWVN+ctIYAladUzCW4noWfMX/jqwkzVgvnEMW+NxFCaPmz5nJOYcImlBGz4STemlnZvu0b"
                    + "iGo4n/+SRpYlEX6O+FBL/iigvh5W+UFRvZysT7FDqK5ImofzV9pByBjwEJMapMnUsJUGAs494Wc2xEa9MLjwY8JiLyDOZDh4KBPj"
                    + "drjeuPymZgkMiW9pJPe6GjlpXu9+IWgncOAnsnGTtOCwEGekaFGQvqVAiAIY8WDxt3NxagpyY6xOoP+Hq68N2ewq6B2ot9fdHzsF"
                    + "QiF3sxR0hMW8OeudOgZg8QryV/oQ4hoPGc8QaOFGVnwwHa7nse3NbiDvI7BujjS5vrwUT1julIUkeJNc6OIorWBFckvO9WZ0EuY/"
                    + "6eXTIxiw4dP8CL4iZEC/R7IwTTAxMA0GCWCGSAFlAwQCAQUABCCfEope2mj8s0Lny2tEWhM1gTeSstbo5NW/wfKRSjlSQAQUE3Li"
                    + "fsZgF0D6GaP0O5uXrvl6/xkCAicQ";

    private Server real;
    private Server impostor;

    @Before
    public void startServers() throws Exception {
        impostor = new Server("127.0.0.1", 0, SELF_MADE_P12, "giả");
        real = new Server("127.0.0.2", impostor.port, TRUSTED_P12, "thật");
    }

    @After
    public void stopServers() throws IOException {
        real.close();
        impostor.close();
    }

    @Test
    public void phoneThatRedirectsYouTubeIsNeverAsked() throws Exception {
        // Đúng trường hợp của xe: DNS của điện thoại sai, 8.8.8.8 trả lời đúng.
        OkHttpClient client = client(impostor, real, real);
        assertEquals("thật", get(client));
        assertEquals("không hề nối tới máy chủ giả", 0, impostor.connections.get());
    }

    @Test
    public void networkThatAlsoRewritesPublicDnsIsNoticedAndAvoided() throws Exception {
        OkHttpClient client = client(impostor, impostor, real);
        assertEquals("thật", get(client));
        assertTrue("đã gặp máy chủ giả một lần", impostor.connections.get() >= 1);
        assertEquals("nhưng không gửi gì cho nó", 0, impostor.requests.get());
        int met = impostor.connections.get();
        assertEquals("lần sau đi thẳng", "thật", get(client));
        assertEquals(met, impostor.connections.get());
    }

    @Test
    public void nothingIsSentWhenEveryRouteLeadsToTheImpostor() throws Exception {
        OkHttpClient client = client(impostor, impostor, impostor);
        try {
            get(client);
            fail("không được chấp nhận chứng chỉ giả");
        } catch (IOException e) {
            assertTrue(AudioErrorText.isCertificateFailure(e));
        }
        assertEquals(0, impostor.requests.get());
    }

    private String get(OkHttpClient client) throws IOException {
        Request request = new Request.Builder().url("https://" + HOST + ":" + real.port + "/youtubei/v1/player").build();
        try (Response response = client.newCall(request).execute()) {
            return response.body().string();
        }
    }

    /** Ba nơi hỏi địa chỉ: điện thoại phát mạng, hỏi thẳng 8.8.8.8, hỏi qua HTTPS. */
    private static OkHttpClient client(Server phone, Server publicDns, Server httpsDns) throws Exception {
        Dns fromPhone = host -> phone.address();
        TrustedDns dns = new TrustedDns(fromPhone, answering(publicDns), answering(httpsDns));
        KeyStore trusted = keyStore(TRUSTED_P12);
        KeyStore onlyTheRealOne = KeyStore.getInstance("PKCS12");
        onlyTheRealOne.load(null, null);
        onlyTheRealOne.setCertificateEntry("that", trusted.getCertificate("s"));
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(onlyTheRealOne);
        X509TrustManager trust = (X509TrustManager) tmf.getTrustManagers()[0];
        SSLContext tls = SSLContext.getInstance("TLS");
        tls.init(null, new TrustManager[]{trust}, null);
        return new OkHttpClient.Builder()
                .proxy(Proxy.NO_PROXY)
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .dns(dns)
                .addInterceptor(new TlsHelper.ImpostorGuard(dns))
                .sslSocketFactory(tls.getSocketFactory(), trust)
                .build();
    }

    private static TrustedDns.Source answering(Server server) {
        return host -> {
            try {
                return new DnsWire.Answer(server.address(), 300L);
            } catch (UnknownHostException e) {
                throw new AssertionError(e);
            }
        };
    }

    private static KeyStore keyStore(String p12) throws Exception {
        KeyStore ks = KeyStore.getInstance("PKCS12");
        ks.load(new ByteArrayInputStream(java.util.Base64.getDecoder().decode(p12)), PASSWORD);
        return ks;
    }

    private static final class Server implements Closeable {
        final int port;
        final AtomicInteger connections = new AtomicInteger();
        final AtomicInteger requests = new AtomicInteger();
        private final String ip;
        private final String name;
        private final SSLServerSocket socket;

        Server(String ip, int port, String p12, String name) throws Exception {
            this.ip = ip;
            this.name = name;
            KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            kmf.init(keyStore(p12), PASSWORD);
            SSLContext tls = SSLContext.getInstance("TLS");
            tls.init(kmf.getKeyManagers(), null, null);
            socket = (SSLServerSocket) tls.getServerSocketFactory()
                    .createServerSocket(port, 10, InetAddress.getByName(ip));
            this.port = socket.getLocalPort();
            Thread thread = new Thread(this::serve, "may-chu-" + ip);
            thread.setDaemon(true);
            thread.start();
        }

        List<InetAddress> address() throws UnknownHostException {
            return Collections.singletonList(InetAddress.getByName(ip));
        }

        private void serve() {
            while (!socket.isClosed()) {
                try (SSLSocket client = (SSLSocket) socket.accept()) {
                    connections.incrementAndGet();
                    client.setSoTimeout(5000);
                    StringBuilder head = new StringBuilder();
                    while (head.indexOf("\r\n\r\n") < 0) {
                        int c = client.getInputStream().read();
                        if (c < 0) break;
                        head.append((char) c);
                    }
                    if (head.indexOf("\r\n\r\n") < 0) continue;
                    requests.incrementAndGet();
                    byte[] body = name.getBytes(StandardCharsets.UTF_8);
                    client.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: text/plain; charset=utf-8\r\n"
                            + "Content-Length: " + body.length + "\r\nConnection: close\r\n\r\n")
                            .getBytes(StandardCharsets.US_ASCII));
                    client.getOutputStream().write(body);
                    client.getOutputStream().flush();
                } catch (IOException refusedOrClosed) {
                    // App từ chối chứng chỉ giả thì bắt tay hỏng ở đây: đúng như mong đợi.
                }
            }
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }
}
