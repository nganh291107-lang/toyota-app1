package com.car.kitkatlauncher;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import okhttp3.Dns;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okio.ByteString;

/**
 * Tìm địa chỉ thật của các máy chủ YouTube/Google bằng cách hỏi thẳng 8.8.8.8 và 1.1.1.1, không qua DNS của
 * mạng đang dùng.
 *
 * Xe vào mạng qua điểm phát của điện thoại nên dùng luôn DNS của điện thoại. Hồ sơ DNS cài trên điện thoại (loại
 * LocketGold, chặn quảng cáo...) có thể trả youtubei.googleapis.com về một máy chủ đứng giữa, dùng chứng chỉ do họ
 * tự cấp. App từ chối chứng chỉ đó, đúng như phải thế, nên trước đây không phát được nhạc. Lớp này chỉ tìm cho
 * đúng máy chủ; việc kiểm tra chứng chỉ vẫn giữ nguyên.
 */
final class TrustedDns implements Dns {

    /** Một cách tra; trả về null nếu không hỏi được. */
    interface Source {
        DnsWire.Answer lookup(String host);
    }

    private static final String[] PROTECTED_ZONES = {
            "youtube.com", "googlevideo.com", "googleapis.com", "ytimg.com", "ggpht.com", "googleusercontent.com"
    };
    private static final int MAX_CACHED_HOSTS = 64;
    private static final long MIN_CACHE_MS = 60_000L;
    private static final long MAX_CACHE_MS = 30L * 60_000L;
    /** Mạng chặn cổng DNS thì đừng bắt mỗi máy chủ mới phải chờ hết giờ thêm một lần nữa. */
    private static final long DIRECT_REST_MS = 3L * 60_000L;

    private static final class Cached {
        final List<InetAddress> addresses;
        final long untilMs;

        Cached(List<InetAddress> addresses, long untilMs) {
            this.addresses = addresses;
            this.untilMs = untilMs;
        }
    }

    private final Dns network;
    private final Source direct;
    private final Source encrypted;
    private final Map<String, Cached> cache = new LinkedHashMap<String, Cached>(32, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Cached> eldest) {
            return size() > MAX_CACHED_HOSTS;
        }
    };
    /** Vùng tên miền đã gặp chứng chỉ giả dù đã hỏi thẳng: từ đó chỉ tin câu trả lời lấy qua HTTPS. */
    private final Set<String> hijackedZones = new HashSet<>();
    private long directRestUntilMs;

    /**
     * @param network   DNS của mạng đang dùng, cho các tên miền khác và khi hai cách kia không hỏi được
     * @param direct    hỏi thẳng máy chủ DNS công cộng: nhanh, nhưng mạng vẫn có thể sửa câu trả lời
     * @param encrypted hỏi qua HTTPS: chậm hơn lần đầu nhưng không ai sửa được câu trả lời
     */
    TrustedDns(Dns network, Source direct, Source encrypted) {
        this.network = network;
        this.direct = direct;
        this.encrypted = encrypted;
    }

    @Override
    public List<InetAddress> lookup(String hostname) throws UnknownHostException {
        String zone = zoneOf(hostname);
        if (zone == null) return network.lookup(hostname);
        boolean onlyEncrypted;
        boolean directAllowed;
        synchronized (cache) {
            Cached known = cache.get(hostname);
            if (known != null && nowMs() < known.untilMs) return known.addresses;
            onlyEncrypted = hijackedZones.contains(zone);
            directAllowed = nowMs() >= directRestUntilMs;
        }
        DnsWire.Answer answer = onlyEncrypted ? encrypted.lookup(hostname) : null;
        if (answer == null && directAllowed) {
            answer = direct.lookup(hostname);
            if (answer == null) {
                synchronized (cache) {
                    directRestUntilMs = nowMs() + DIRECT_REST_MS;
                }
            }
        }
        if (answer == null) {
            NetTrace.add("DNS công cộng không trả lời, dùng DNS của mạng: " + hostname);
            return network.lookup(hostname);
        }
        List<InetAddress> usable = ResilientDns.preferIpv4(answer.addresses);
        long keepMs = Math.max(MIN_CACHE_MS, Math.min(MAX_CACHE_MS, answer.ttlSec * 1000L));
        synchronized (cache) {
            cache.put(hostname, new Cached(usable, nowMs() + keepMs));
        }
        return usable;
    }

    boolean isHijacked(String hostname) {
        String zone = zoneOf(hostname);
        synchronized (cache) {
            return zone != null && hijackedZones.contains(zone);
        }
    }

    /**
     * Máy chủ vừa nối tới đưa ra chứng chỉ không hợp lệ: bỏ mọi địa chỉ đã nhớ của vùng tên miền này.
     *
     * @return false nếu không phải máy chủ YouTube/Google, nghĩa là không có cách tra nào khác để thử
     */
    boolean distrust(String hostname) {
        String zone = zoneOf(hostname);
        if (zone == null) return false;
        synchronized (cache) {
            hijackedZones.add(zone);
            for (String host : new ArrayList<>(cache.keySet())) {
                if (zone.equals(zoneOf(host))) cache.remove(host);
            }
        }
        return true;
    }

    /** Đổi sang mạng khác: những gì biết về mạng cũ không còn đúng. */
    void onNetworkChanged() {
        synchronized (cache) {
            cache.clear();
            hijackedZones.clear();
            directRestUntilMs = 0L;
        }
    }

    /** @return tên miền gốc nếu là máy chủ YouTube/Google cần tra cẩn thận, ngược lại null */
    static String zoneOf(String hostname) {
        if (hostname == null) return null;
        String host = hostname.toLowerCase(Locale.ROOT);
        for (String zone : PROTECTED_ZONES) {
            if (host.equals(zone) || host.endsWith("." + zone)) return zone;
        }
        return null;
    }

    private static long nowMs() {
        return System.nanoTime() / 1_000_000L;
    }

    /** Gửi câu hỏi cho cả hai máy chủ cùng lúc, ai trả lời trước thì lấy. */
    static final class DirectSource implements Source {
        private static final int WAIT_MS = 900;
        private static final int RESEND_AFTER_MS = 350;
        private static final byte[][] SERVERS = {{8, 8, 8, 8}, {1, 1, 1, 1}};
        private final Random random = new Random();

        @Override
        public DnsWire.Answer lookup(String host) {
            DatagramSocket socket = null; // Android 4.x: lớp này chưa phải Closeable nên phải tự đóng
            try {
                socket = new DatagramSocket();
                int id = random.nextInt(0x10000);
                byte[] question = DnsWire.query(id, host);
                sendToAll(socket, question);
                boolean resent = false;
                long deadline = nowMs() + WAIT_MS;
                byte[] buffer = new byte[1500];
                for (long left = WAIT_MS; left > 0L; left = deadline - nowMs()) {
                    DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                    socket.setSoTimeout((int) Math.min(left, resent ? left : RESEND_AFTER_MS));
                    try {
                        socket.receive(packet);
                    } catch (SocketTimeoutException lost) {
                        if (!resent) sendToAll(socket, question); // gói UDP dễ rơi khi sóng yếu
                        resent = true;
                        continue;
                    }
                    if (!isOneOfOurServers(packet.getAddress())) continue;
                    DnsWire.Answer answer = DnsWire.parse(buffer, packet.getLength(), id, host);
                    if (answer != null) return answer;
                }
            } catch (IOException | RuntimeException noRoute) {
                // Mạng chặn cổng DNS hoặc chưa có đường ra: dùng cách khác.
            } finally {
                if (socket != null) socket.close();
            }
            return null;
        }

        private static void sendToAll(DatagramSocket socket, byte[] question) throws IOException {
            IOException failure = null;
            int sent = 0;
            for (byte[] server : SERVERS) {
                try {
                    socket.send(new DatagramPacket(question, question.length, InetAddress.getByAddress(server), 53));
                    sent++;
                } catch (IOException e) {
                    failure = e;
                }
            }
            if (sent == 0 && failure != null) throw failure;
        }

        private static boolean isOneOfOurServers(InetAddress from) {
            for (byte[] server : SERVERS) {
                if (from != null && Arrays.equals(server, from.getAddress())) return true;
            }
            return false;
        }
    }

    /** DNS qua HTTPS (RFC 8484). Địa chỉ của hai máy chủ này viết sẵn nên không cần tra DNS trước. */
    static final class EncryptedSource implements Source {
        private static final String[] ENDPOINTS = {
                "https://dns.google/dns-query?dns=", "https://cloudflare-dns.com/dns-query?dns="
        };
        private volatile OkHttpClient http;

        void setClient(OkHttpClient http) {
            this.http = http;
        }

        @Override
        public DnsWire.Answer lookup(String host) {
            OkHttpClient client = http;
            if (client == null) return null;
            byte[] question = DnsWire.query(0, host);
            String encoded = ByteString.of(question).base64Url().replace("=", "");
            for (String endpoint : ENDPOINTS) {
                Request request = new Request.Builder()
                        .url(endpoint + encoded)
                        .header("Accept", "application/dns-message")
                        .build();
                try (Response response = client.newCall(request).execute()) {
                    if (!response.isSuccessful() || response.body() == null) continue;
                    byte[] message = response.body().bytes();
                    DnsWire.Answer answer = DnsWire.parse(message, message.length, 0, host);
                    if (answer != null) return answer;
                } catch (IOException | RuntimeException next) {
                    // Thử máy chủ còn lại.
                }
            }
            NetTrace.add("DNS qua HTTPS không trả lời: " + host);
            return null;
        }

        /** Địa chỉ viết sẵn của hai máy chủ DNS, để hỏi được cả khi DNS của mạng bị sửa. */
        static final Dns FIXED_ADDRESSES = hostname -> {
            byte[][] ips = "dns.google".equals(hostname)
                    ? new byte[][]{{8, 8, 8, 8}, {8, 8, 4, 4}}
                    : new byte[][]{{1, 1, 1, 1}, {1, 0, 0, 1}};
            List<InetAddress> out = new ArrayList<>(ips.length);
            for (byte[] ip : ips) out.add(InetAddress.getByAddress(hostname, ip));
            return Collections.unmodifiableList(out);
        };
    }
}
