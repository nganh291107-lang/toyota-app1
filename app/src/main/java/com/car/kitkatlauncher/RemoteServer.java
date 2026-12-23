package com.car.kitkatlauncher;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Web server nội bộ nhẹ cho phép Safari trên iPhone kết nối qua Wi-Fi / Hotspot
 * để tìm bài hát, dán link và gửi lộ trình lên màn hình xe (không cần cài app ngoài).
 */
public final class RemoteServer {

    public static final class StatusSnapshot {
        public String title = "Chưa phát video";
        public boolean isPlaying = false;
        public long positionMs = 0L;
        public long durationMs = 0L;
        public int speedKmh = 0;
        public boolean isFullscreen = false;
        public int volumePercent = 50;
        public boolean backgroundAudio = true;
        public boolean gpsLocked = false;
        public boolean routeActive = false;
        public String routeDest = "";
        public String routeNextTurn = "";
        public String routeNextDist = "";
        public String routeSummary = "";
        public int routeIndex = 0;
        public int routeCount = 0;
    }

    public interface Listener {
        StatusSnapshot getStatus();
        List<YouTubeResolver.SearchItem> searchYouTube(String query, boolean newestFirst) throws Exception;
        void playFromRemote(String inputOrVideoId, String title);
        void performAction(String action);
        void seekFromRemote(long positionMs);
        String getYouTubeHistoryJson();
        String getLocalMediaJson();
        void playLocalMediaFromRemote(String uriOrTitle);
        String searchPlacesJson(String query) throws Exception;
        String getRoutePresetsJson();
        String saveRoutePresetJson(String slot, String name, String subtitle, double lat, double lon) throws Exception;
        String startRouteJson(String originQuery, String viaQuery, double destLat, double destLon, String destName, String destQuery) throws Exception;
        String selectRouteJson(int index) throws Exception;
        void onServerReady(int port);
    }

    private static final Charset UTF8 = Charset.forName("UTF-8");
    private final Listener listener;
    private final int preferredPort;
    private ExecutorService pool;
    private Thread acceptThread;
    private volatile boolean running = false;
    private ServerSocket serverSocket;
    private int boundPort = 8080;
    private CountDownLatch readyLatch = new CountDownLatch(1);
    private static volatile List<String> cachedIps = new ArrayList<>();
    private static volatile List<EndpointInfo> cachedEndpoints = new ArrayList<>();
    private static volatile long lastIpScanNanos = 0L;
    private static final java.util.concurrent.atomic.AtomicBoolean ipScanRunning =
            new java.util.concurrent.atomic.AtomicBoolean();
    private volatile long lastRequestNanos = 0L;

    public static final class EndpointInfo {
        public final String ip;
        public final String ifaceName;
        public final String label;

        public EndpointInfo(String ip, String ifaceName, String label) {
            this.ip = ip;
            this.ifaceName = ifaceName;
            this.label = label;
        }
    }

    public RemoteServer(Listener listener) {
        this(listener, -1);
    }

    public RemoteServer(Listener listener, int preferredPort) {
        this.listener = listener;
        this.preferredPort = preferredPort;
    }

    private static ExecutorService createWorkerPool() {
        ThreadPoolExecutor exec = new ThreadPoolExecutor(
                4, 16, 30L, TimeUnit.SECONDS, new LinkedBlockingQueue<Runnable>(32),
                task -> CarThreads.newThread("remote-worker", CarThreads.WAITED_FOR, task));
        exec.allowCoreThreadTimeOut(true);
        return exec;
    }

    public synchronized void start() {
        if (running) return;
        running = true;
        readyLatch = new CountDownLatch(1);
        final ExecutorService workerPool = createWorkerPool();
        this.pool = workerPool;
        acceptThread = new Thread(new Runnable() {
            @Override
            public void run() {
                int[] ports = preferredPort >= 0
                        ? new int[]{preferredPort}
                        : new int[]{8080, 8081, 8082, 8888};
                for (int p : ports) {
                    try {
                        ServerSocket ss = new ServerSocket(p);
                        serverSocket = ss;
                        boundPort = ss.getLocalPort();
                        break;
                    } catch (IOException ignored) {
                    }
                }
                readyLatch.countDown();
                if (serverSocket == null) {
                    running = false;
                    return;
                }
                if (listener != null) {
                    listener.onServerReady(boundPort);
                }
                while (running && serverSocket != null && !serverSocket.isClosed()) {
                    try {
                        final Socket client = serverSocket.accept();
                        try {
                            workerPool.execute(new Runnable() {
                                @Override
                                public void run() {
                                    handleClient(client);
                                }
                            });
                        } catch (Throwable rejected) {
                            sendBusyAndClose(client);
                        }
                    } catch (IOException ignored) {
                        if (!running) break;
                    }
                }
            }
        }, "remote-accept");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    private static void sendBusyAndClose(Socket client) {
        try {
            OutputStream out = client.getOutputStream();
            sendResponse(out, 503, "application/json; charset=utf-8",
                    makeErrorJson("Đầu xe đang bận, vui lòng thử lại"));
        } catch (Throwable ignored) {
        } finally {
            try {
                client.close();
            } catch (IOException ignored) {
            }
        }
    }

    public int waitUntilReadyPort(long timeoutMs) {
        try {
            readyLatch.await(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException ignored) {
        }
        return boundPort;
    }

    public synchronized void stop() {
        running = false;
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
            serverSocket = null;
        }
        if (acceptThread != null) {
            acceptThread.interrupt();
            acceptThread = null;
        }
        if (pool != null) {
            pool.shutdownNow();
            pool = null;
        }
    }

    public int getPort() {
        return boundPort;
    }

    public static List<String> getLocalIpv4Addresses() {
        List<EndpointInfo> eps = scanEndpointsInternal();
        List<String> out = new ArrayList<>(eps.size());
        for (EndpointInfo e : eps) {
            out.add(e.ip);
        }
        return out;
    }

    public static List<EndpointInfo> scanEndpointsInternal() {
        List<EndpointInfo> preferred = new ArrayList<>();
        List<EndpointInfo> others = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface iface = ifaces.nextElement();
                if (!iface.isUp() || iface.isLoopback()) continue;
                String name = iface.getName() == null ? "" : iface.getName().toLowerCase(Locale.ROOT);
                // Loại bỏ card mạng di động 4G/VPN không thể truy cập trực tiếp từ LAN/BT
                if (name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("pdp")
                        || name.startsWith("tun") || name.startsWith("ppp") || name.startsWith("sit")
                        || name.startsWith("dummy") || name.startsWith("ip6tnl") || name.startsWith("v4-")) {
                    continue;
                }
                Enumeration<InetAddress> addrs = iface.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        String ip = addr.getHostAddress();
                        if (ip == null || ip.startsWith("169.254.") || ip.startsWith("127.")) continue;
                        String label = classifyInterfaceLabel(name, ip);
                        EndpointInfo ep = new EndpointInfo(ip, name, label);
                        if (ip.startsWith("192.168.") || ip.startsWith("172.20.10.") || name.contains("bt-pan")) {
                            preferred.add(0, ep);
                        } else if (name.contains("wlan") || name.contains("ap") || name.contains("wifi")) {
                            preferred.add(ep);
                        } else if (ip.startsWith("10.") || ip.startsWith("172.")) {
                            others.add(ep);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        preferred.addAll(others);
        List<String> ips = new ArrayList<>(preferred.size());
        for (EndpointInfo ep : preferred) ips.add(ep.ip);
        cachedEndpoints = preferred;
        cachedIps = ips;
        lastIpScanNanos = System.nanoTime();
        return preferred;
    }

    private static String classifyInterfaceLabel(String ifName, String ip) {
        if (ifName.contains("bt-pan") || ifName.contains("bnep") || ip.startsWith("192.168.44.")) {
            return "Bluetooth PAN (Không cần Wi-Fi)";
        }
        if (ifName.contains("rndis") || ifName.contains("usb") || ip.startsWith("192.168.42.")) {
            return "Cáp USB (Tethering)";
        }
        if (ifName.contains("ap") || ifName.contains("softap") || ifName.contains("swlan")
                || ip.startsWith("192.168.43.") || ip.startsWith("192.168.49.")) {
            return "Wi-Fi Phát trực tiếp (Hotspot)";
        }
        if (ip.startsWith("172.20.10.")) {
            return "Hotspot iPhone / Bluetooth PAN";
        }
        return "Wi-Fi LAN";
    }

    /** Địa chỉ dò được gần nhất. Trả lời ngay; nếu đã cũ thì dò lại ở luồng nền cho lần hỏi sau. */
    public static List<String> getCachedIpv4Addresses() {
        rescanIfStale();
        return cachedIps;
    }

    public static List<EndpointInfo> getCachedEndpoints() {
        rescanIfStale();
        return cachedEndpoints;
    }

    /** Đọc danh sách card mạng mất hàng chục mili giây trên đầu xe, không được làm trên luồng giao diện. */
    private static void rescanIfStale() {
        long ttlMs = cachedIps.isEmpty() ? 1500L : 10000L;
        long scannedAt = lastIpScanNanos;
        if (scannedAt != 0L && System.nanoTime() - scannedAt <= ttlMs * 1_000_000L) return;
        if (!ipScanRunning.compareAndSet(false, true)) return;
        CarThreads.start("ip-scan", CarThreads.CAN_WAIT, () -> {
            try {
                scanEndpointsInternal();
            } finally {
                ipScanRunning.set(false);
            }
        });
    }

    /** Có điện thoại vừa hỏi trạng thái trong nửa phút qua. */
    boolean isPhoneWatching() {
        long last = lastRequestNanos;
        return last != 0L && System.nanoTime() - last < 30_000_000_000L;
    }

    public String getPrimaryUrl() {
        List<String> ips = getCachedIpv4Addresses();
        if (ips.isEmpty()) {
            return "";
        }
        return "http://" + ips.get(0) + ":" + boundPort;
    }

    public static String pickHotspotUrl(List<EndpointInfo> endpoints, int port) {
        if (endpoints != null) {
            for (EndpointInfo ep : endpoints) {
                if (ep == null || ep.ip == null) continue;
                String iface = ep.ifaceName != null ? ep.ifaceName.toLowerCase(Locale.ROOT) : "";
                if (iface.contains("ap") || iface.contains("softap") || iface.contains("swlan")
                        || ep.ip.startsWith("192.168.43.") || ep.ip.startsWith("192.168.49.")) {
                    return "http://" + ep.ip + ":" + port;
                }
            }
            for (EndpointInfo ep : endpoints) {
                if (ep == null || ep.ip == null) continue;
                String iface = ep.ifaceName != null ? ep.ifaceName.toLowerCase(Locale.ROOT) : "";
                if (iface.contains("p2p") || iface.contains("wlan1")) {
                    return "http://" + ep.ip + ":" + port;
                }
            }
        }
        return "http://192.168.43.1:" + port;
    }

    private void handleClient(Socket socket) {
        lastRequestNanos = System.nanoTime();
        OutputStream out = null;
        boolean responseSent = false;
        try {
            socket.setSoTimeout(8000);
            InputStream rawIn = new BufferedInputStream(socket.getInputStream());
            out = socket.getOutputStream();

            String requestLine = readLine(rawIn);
            if (requestLine == null || requestLine.isEmpty()) {
                return;
            }

            String[] parts = requestLine.split(" ");
            if (parts.length < 2) {
                sendResponse(out, 400, "application/json; charset=utf-8", makeErrorJson("Yêu cầu HTTP không hợp lệ"));
                responseSent = true;
                return;
            }
            String method = parts[0].toUpperCase(Locale.ROOT);
            String fullPath = parts[1];

            int contentLength = 0;
            String headerLine;
            while ((headerLine = readLine(rawIn)) != null && !headerLine.isEmpty()) {
                int colon = headerLine.indexOf(':');
                if (colon > 0) {
                    String k = headerLine.substring(0, colon).trim().toLowerCase(Locale.ROOT);
                    String v = headerLine.substring(colon + 1).trim();
                    if ("content-length".equals(k)) {
                        try {
                            contentLength = Integer.parseInt(v);
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }

            if ("OPTIONS".equals(method)) {
                sendResponse(out, 200, "text/plain; charset=utf-8", "");
                responseSent = true;
                return;
            }

            String bodyStr = "";
            if (contentLength > 0 && contentLength <= 65536) {
                byte[] buf = new byte[contentLength];
                int readTotal = 0;
                while (readTotal < contentLength) {
                    int n = rawIn.read(buf, readTotal, contentLength - readTotal);
                    if (n < 0) break;
                    readTotal += n;
                }
                bodyStr = new String(buf, 0, readTotal, UTF8);
            }

            String path = fullPath;
            String queryStr = "";
            int qIdx = fullPath.indexOf('?');
            if (qIdx >= 0) {
                path = fullPath.substring(0, qIdx);
                queryStr = fullPath.substring(qIdx + 1);
            }
            Map<String, String> query = parseQuery(queryStr);

            if ("/".equals(path) || "/index.html".equals(path)) {
                sendResponse(out, 200, "text/html; charset=utf-8", buildMobileHtml());
                responseSent = true;
            } else if ("/api/ping".equals(path)) {
                JSONObject ping = new JSONObject();
                ping.put("ok", true);
                ping.put("app", "CarKitKatLauncher");
                ping.put("version", "1.85");
                ping.put("port", boundPort);
                sendResponse(out, 200, "application/json; charset=utf-8", ping.toString());
                responseSent = true;
            } else if ("/yt-embed".equals(path)) {
                String vid = query.containsKey("v") ? query.get("v") : "";
                String safeVid = vid != null ? vid.replaceAll("[^a-zA-Z0-9_-]", "") : "";
                sendResponse(out, 200, "text/html; charset=utf-8", buildYtEmbedHtml(safeVid));
                responseSent = true;
            } else if (listener == null) {
                sendResponse(out, 500, "application/json; charset=utf-8", makeErrorJson("Đầu xe chưa sẵn sàng"));
                responseSent = true;
            } else if ("/api/status".equals(path)) {
                StatusSnapshot st = listener.getStatus();
                if (st == null) st = new StatusSnapshot();
                JSONObject obj = new JSONObject();
                obj.put("title", st.title != null ? st.title : "");
                obj.put("playing", st.isPlaying);
                obj.put("positionMs", st.positionMs);
                obj.put("durationMs", st.durationMs);
                obj.put("speedKmh", st.speedKmh);
                obj.put("fullscreen", st.isFullscreen);
                obj.put("volume", st.volumePercent);
                obj.put("bgAudio", st.backgroundAudio);
                obj.put("gpsLocked", st.gpsLocked);
                obj.put("routeActive", st.routeActive);
                obj.put("routeDest", st.routeDest != null ? st.routeDest : "");
                obj.put("routeNextTurn", st.routeNextTurn != null ? st.routeNextTurn : "");
                obj.put("routeNextDist", st.routeNextDist != null ? st.routeNextDist : "");
                obj.put("routeSummary", st.routeSummary != null ? st.routeSummary : "");
                obj.put("routeIndex", st.routeIndex);
                obj.put("routeCount", st.routeCount);
                sendResponse(out, 200, "application/json; charset=utf-8", obj.toString());
                responseSent = true;
            } else if ("/api/route/search".equals(path)) {
                String q = query.containsKey("q") ? query.get("q") : "";
                try {
                    sendResponse(out, 200, "application/json; charset=utf-8", listener.searchPlacesJson(q));
                } catch (Exception e) {
                    sendResponse(out, 200, "application/json; charset=utf-8", makeErrorJson(e.getMessage()));
                }
                responseSent = true;
            } else if ("/api/route/presets".equals(path)) {
                try {
                    sendResponse(out, 200, "application/json; charset=utf-8", listener.getRoutePresetsJson());
                } catch (Exception e) {
                    sendResponse(out, 200, "application/json; charset=utf-8", makeErrorJson(e.getMessage()));
                }
                responseSent = true;
            } else if ("/api/route/preset".equals(path) && "POST".equals(method)) {
                JSONObject reqJson = parseBodyJsonOrNull(bodyStr);
                if (reqJson == null) {
                    sendResponse(out, 400, "application/json; charset=utf-8", makeErrorJson("Dữ liệu yêu cầu không hợp lệ"));
                    responseSent = true;
                    return;
                }
                String slot = reqJson.optString("slot", "");
                String name = reqJson.optString("name", "");
                String sub = reqJson.optString("subtitle", "");
                double lat = reqJson.optDouble("lat", Double.NaN);
                double lon = reqJson.optDouble("lon", Double.NaN);
                try {
                    sendResponse(out, 200, "application/json; charset=utf-8",
                            listener.saveRoutePresetJson(slot, name, sub, lat, lon));
                } catch (Exception e) {
                    sendResponse(out, 200, "application/json; charset=utf-8", makeErrorJson(e.getMessage()));
                }
                responseSent = true;
            } else if ("/api/route/go".equals(path) && "POST".equals(method)) {
                JSONObject reqJson = parseBodyJsonOrNull(bodyStr);
                if (reqJson == null) {
                    sendResponse(out, 400, "application/json; charset=utf-8", makeErrorJson("Dữ liệu yêu cầu không hợp lệ"));
                    responseSent = true;
                    return;
                }
                String originQ = reqJson.optString("originQuery", "");
                String viaQ = reqJson.optString("viaQuery", "");
                double dLat = reqJson.optDouble("destLat", Double.NaN);
                double dLon = reqJson.optDouble("destLon", Double.NaN);
                String dName = reqJson.optString("destName", "");
                String dQuery = reqJson.optString("destQuery", "");
                try {
                    sendResponse(out, 200, "application/json; charset=utf-8",
                            listener.startRouteJson(originQ, viaQ, dLat, dLon, dName, dQuery));
                } catch (Exception e) {
                    sendResponse(out, 200, "application/json; charset=utf-8", makeErrorJson(e.getMessage()));
                }
                responseSent = true;
            } else if ("/api/route/select".equals(path) && "POST".equals(method)) {
                JSONObject reqJson = parseBodyJsonOrNull(bodyStr);
                if (reqJson == null) {
                    sendResponse(out, 400, "application/json; charset=utf-8", makeErrorJson("Dữ liệu yêu cầu không hợp lệ"));
                    responseSent = true;
                    return;
                }
                int idx = reqJson.optInt("index", 0);
                try {
                    sendResponse(out, 200, "application/json; charset=utf-8", listener.selectRouteJson(idx));
                } catch (Exception e) {
                    sendResponse(out, 200, "application/json; charset=utf-8", makeErrorJson(e.getMessage()));
                }
                responseSent = true;
            } else if ("/api/route/clear".equals(path) && "POST".equals(method)) {
                listener.performAction("route_clear");
                sendResponse(out, 200, "application/json; charset=utf-8", "{\"ok\":true}");
                responseSent = true;
            } else if ("/api/search".equals(path)) {
                String q = query.containsKey("q") ? query.get("q") : "";
                boolean newest = "1".equals(query.get("newest"));
                try {
                    List<YouTubeResolver.SearchItem> items = listener.searchYouTube(q, newest);
                    JSONArray arr = new JSONArray();
                    for (YouTubeResolver.SearchItem it : items) {
                        JSONObject o = new JSONObject();
                        o.put("videoId", it.videoId);
                        o.put("title", it.title);
                        o.put("author", it.author);
                        o.put("duration", it.durationText);
                        o.put("published", it.publishedText);
                        arr.put(o);
                    }
                    JSONObject res = new JSONObject();
                    res.put("ok", true);
                    res.put("items", arr);
                    sendResponse(out, 200, "application/json; charset=utf-8", res.toString());
                } catch (Exception e) {
                    JSONObject res = new JSONObject();
                    res.put("ok", false);
                    res.put("error", e.getMessage() != null ? e.getMessage() : "Lỗi tìm kiếm");
                    sendResponse(out, 200, "application/json; charset=utf-8", res.toString());
                }
                responseSent = true;
            } else if ("/api/yt/history".equals(path)) {
                try {
                    sendResponse(out, 200, "application/json; charset=utf-8", listener.getYouTubeHistoryJson());
                } catch (Exception e) {
                    sendResponse(out, 200, "application/json; charset=utf-8", makeErrorJson(e.getMessage()));
                }
                responseSent = true;
            } else if ("/api/local/list".equals(path)) {
                try {
                    sendResponse(out, 200, "application/json; charset=utf-8", listener.getLocalMediaJson());
                } catch (Exception e) {
                    sendResponse(out, 200, "application/json; charset=utf-8", makeErrorJson(e.getMessage()));
                }
                responseSent = true;
            } else if ("/api/local/play".equals(path) && "POST".equals(method)) {
                JSONObject reqJson = parseBodyJsonOrNull(bodyStr);
                if (reqJson == null) {
                    sendResponse(out, 400, "application/json; charset=utf-8", makeErrorJson("Dữ liệu yêu cầu không hợp lệ"));
                    responseSent = true;
                    return;
                }
                String input = reqJson.optString("input", reqJson.optString("uri", ""));
                if (!input.trim().isEmpty()) {
                    listener.playLocalMediaFromRemote(input.trim());
                }
                sendResponse(out, 200, "application/json; charset=utf-8", "{\"ok\":true}");
                responseSent = true;
            } else if ("/api/play".equals(path) && "POST".equals(method)) {
                JSONObject reqJson = parseBodyJsonOrNull(bodyStr);
                if (reqJson == null) {
                    sendResponse(out, 400, "application/json; charset=utf-8", makeErrorJson("Dữ liệu yêu cầu không hợp lệ"));
                    responseSent = true;
                    return;
                }
                String input = reqJson.optString("input", "");
                String title = reqJson.optString("title", "");
                if (!input.trim().isEmpty()) {
                    listener.playFromRemote(input.trim(), title);
                }
                sendResponse(out, 200, "application/json; charset=utf-8", "{\"ok\":true}");
                responseSent = true;
            } else if ("/api/control".equals(path) && "POST".equals(method)) {
                JSONObject reqJson = parseBodyJsonOrNull(bodyStr);
                if (reqJson == null) {
                    sendResponse(out, 400, "application/json; charset=utf-8", makeErrorJson("Dữ liệu yêu cầu không hợp lệ"));
                    responseSent = true;
                    return;
                }
                String action = reqJson.optString("action", "");
                if ("seek".equals(action)) {
                    long posMs = reqJson.optLong("positionMs", -1L);
                    if (posMs >= 0L) {
                        listener.seekFromRemote(posMs);
                    }
                } else if (!action.isEmpty()) {
                    listener.performAction(action);
                }
                sendResponse(out, 200, "application/json; charset=utf-8", "{\"ok\":true}");
                responseSent = true;
            } else {
                sendResponse(out, 404, "text/plain; charset=utf-8", "Not found");
                responseSent = true;
            }
        } catch (Throwable t) {
            if (!responseSent && out != null) {
                try {
                    sendResponse(out, 500, "application/json; charset=utf-8", makeErrorJson(t.getMessage()));
                } catch (IOException ignored) {
                }
            }
        } finally {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    private static JSONObject parseBodyJsonOrNull(String bodyStr) {
        if (bodyStr == null || bodyStr.trim().isEmpty()) {
            return new JSONObject();
        }
        try {
            return new JSONObject(bodyStr);
        } catch (Exception e) {
            return null;
        }
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') break;
            if (b != '\r') baos.write(b);
            if (baos.size() > 16384) break;
        }
        if (b == -1 && baos.size() == 0) return null;
        return new String(baos.toByteArray(), UTF8);
    }

    private static Map<String, String> parseQuery(String qs) {
        Map<String, String> map = new HashMap<>();
        if (qs == null || qs.isEmpty()) return map;
        String[] pairs = qs.split("&");
        for (String pair : pairs) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                try {
                    String k = URLDecoder.decode(pair.substring(0, eq), "UTF-8");
                    String v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8");
                    map.put(k, v);
                } catch (Exception ignored) {
                    map.put(pair.substring(0, eq), pair.substring(eq + 1));
                }
            }
        }
        return map;
    }

    private static void sendResponse(OutputStream out, int code, String contentType, String body) throws IOException {
        byte[] bytes = (body != null ? body : "").getBytes(UTF8);
        String status;
        if (code == 200) status = "200 OK";
        else if (code == 400) status = "400 Bad Request";
        else if (code == 500) status = "500 Internal Server Error";
        else if (code == 503) status = "503 Service Unavailable";
        else status = "404 Not Found";
        String headers = "HTTP/1.1 " + status + "\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Content-Length: " + bytes.length + "\r\n"
                + "Access-Control-Allow-Origin: *\r\n"
                + "Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n"
                + "Access-Control-Allow-Headers: Content-Type\r\n"
                + "Cache-Control: no-store\r\n"
                + "Connection: close\r\n\r\n";
        out.write(headers.getBytes(UTF8));
        out.write(bytes);
        out.flush();
    }

    private static String makeErrorJson(String message) {
        try {
            JSONObject obj = new JSONObject();
            obj.put("ok", false);
            obj.put("error", message != null && !message.isEmpty() ? message : "Lỗi xử lý");
            return obj.toString();
        } catch (Exception ignored) {
            return "{\"ok\":false,\"error\":\"Lỗi xử lý\"}";
        }
    }

    static String buildMobileHtml() {
        return "<!doctype html><html lang='vi'><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no,viewport-fit=cover'>"
                + "<meta name='apple-mobile-web-app-capable' content='yes'>"
                + "<meta name='apple-mobile-web-app-status-bar-style' content='black-translucent'>"
                + "<meta name='apple-mobile-web-app-title' content='CarPlay'>"
                + "<meta name='theme-color' content='#000000' media='(prefers-color-scheme: dark)'>"
                + "<meta name='theme-color' content='#F2F2F7' media='(prefers-color-scheme: light)'>"
                + "<link rel='apple-touch-icon' href=\"data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 180 180'%3E%3Cdefs%3E%3ClinearGradient id='g' x1='0' y1='0' x2='1' y2='1'%3E%3Cstop offset='0' stop-color='%230A84FF'/%3E%3Cstop offset='1' stop-color='%235E5CE6'/%3E%3C/linearGradient%3E%3C/defs%3E%3Crect width='180' height='180' rx='40' fill='url(%23g)'/%3E%3Cpath d='M54 114c0-18 14-32 36-32s36 14 36 32v14H54v-14zm14-26l9-20c3-6 8-9 13-9s10 3 13 9l9 20' fill='none' stroke='%23fff' stroke-width='10' stroke-linecap='round' stroke-linejoin='round'/%3E%3Ccircle cx='70' cy='116' r='6' fill='%230A84FF'/%3E%3Ccircle cx='110' cy='116' r='6' fill='%230A84FF'/%3E%3C/svg%3E\">"
                + "<title>CarPlay iOS Remote</title>"
                + "<style>"
                + ":root{"
                + "  --bg:#000000;--card:#1C1C1E;--card2:#2C2C2E;--fill:rgba(118,118,128,.26);--fill2:rgba(118,118,128,.18);"
                + "  --sep:rgba(84,84,88,.48);--glass:rgba(28,28,30,.78);--txt:#FFFFFF;--sub:#8E8E93;--muted:#636366;"
                + "  --blue:#0A84FF;--green:#30D158;--red:#FF453A;--orange:#FF9F0A;--pink:#FF375F;--seg-on:#636366;--shadow:0 8px 24px rgba(0,0,0,.45)"
                + "}"
                + "@media(prefers-color-scheme:light){:root{"
                + "  --bg:#F2F2F7;--card:#FFFFFF;--card2:#F2F2F7;--fill:rgba(118,118,128,.12);--fill2:rgba(118,118,128,.08);"
                + "  --sep:rgba(60,60,67,.18);--glass:rgba(249,249,249,.84);--txt:#000000;--sub:#6C6C70;--muted:#AEAEB2;"
                + "  --blue:#007AFF;--green:#34C759;--red:#FF3B30;--orange:#FF9500;--pink:#FA243C;--seg-on:#FFFFFF;--shadow:0 4px 18px rgba(0,0,0,.07)"
                + "}}"
                + "*{box-sizing:border-box;font-family:-apple-system,BlinkMacSystemFont,'SF Pro Display','SF Pro Text','Helvetica Neue',sans-serif;-webkit-tap-highlight-color:transparent}"
                + "html,body{margin:0;padding:0;width:100%;max-width:100%;overflow-x:hidden;background:var(--bg);color:var(--txt);-webkit-font-smoothing:antialiased}"
                + "body{padding-bottom:calc(84px + env(safe-area-inset-bottom))}"
                + ".shell{max-width:540px;width:100%;margin:0 auto;overflow-x:hidden}"
                + ".nav-header{position:sticky;top:0;z-index:40;width:100%;background:var(--glass);backdrop-filter:saturate(180%) blur(22px);-webkit-backdrop-filter:saturate(180%) blur(22px);border-bottom:0.5px solid var(--sep);padding:calc(10px + env(safe-area-inset-top)) 16px 10px}"
                + ".nav-row{max-width:540px;width:100%;margin:0 auto;display:flex;align-items:center;justify-content:space-between;gap:8px}"
                + ".nav-title{font-size:26px;font-weight:700;letter-spacing:-0.6px;line-height:1.12;margin:0;white-space:nowrap}"
                + ".nav-pills{display:flex;align-items:center;gap:6px;flex-shrink:0}"
                + ".pill-status{display:inline-flex;align-items:center;gap:5px;padding:4px 9px;border-radius:999px;background:var(--fill);font-size:11.5px;font-weight:600;color:var(--txt);font-variant-numeric:tabular-nums;white-space:nowrap}"
                + ".dot-live{width:7px;height:7px;border-radius:50%;background:var(--green)}"
                + ".dot-gps{width:7px;height:7px;border-radius:50%;background:var(--orange)}"
                + ".content{padding:14px 16px 18px;width:100%;max-width:100%;min-width:0;overflow-x:hidden}"
                + ".ios-card{background:var(--card);border-radius:20px;padding:15px;margin-bottom:14px;box-shadow:var(--shadow);width:100%;max-width:100%;min-width:0}"
                + ".ios-group{background:var(--card);border-radius:16px;overflow:hidden;margin-bottom:14px;box-shadow:var(--shadow);width:100%;max-width:100%;min-width:0}"
                + ".sec-lbl{font-size:12.5px;font-weight:600;color:var(--sub);text-transform:uppercase;letter-spacing:.35px;margin:6px 4px 8px;display:flex;align-items:center;justify-content:space-between}"
                + ".btn-reset{border:0;background:none;color:var(--blue);font-size:14px;font-weight:500;padding:4px 2px;cursor:pointer}"
                + "button{font-family:inherit;border:0;cursor:pointer;transition:transform .12s ease,opacity .15s ease}"
                + "button:active{transform:scale(.96);opacity:.8}"
                /* Apple Music Hero Card */
                + ".np-top{display:flex;align-items:center;gap:12px;margin-bottom:12px}"
                + ".np-art{width:52px;height:52px;border-radius:13px;background:linear-gradient(135deg,#FA243C,#FF375F 55%,#5E5CE6);display:flex;align-items:center;justify-content:center;color:#fff;flex-shrink:0;box-shadow:0 6px 16px rgba(250,36,60,.3)}"
                + ".np-meta{flex:1;min-width:0}"
                + ".np-title{font-size:16.5px;font-weight:700;letter-spacing:-0.2px;line-height:1.28;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden}"
                + ".np-sub{font-size:12.5px;color:var(--sub);margin-top:3px}"
                + ".seek-wrap{margin:8px 0 4px}"
                + ".seek{width:100%;height:5px;-webkit-appearance:none;appearance:none;border-radius:99px;background:var(--fill);outline:none}"
                + ".seek::-webkit-slider-thumb{-webkit-appearance:none;appearance:none;width:16px;height:16px;border-radius:50%;background:#FFFFFF;box-shadow:0 1px 6px rgba(0,0,0,.35)}"
                + ".time-row{display:flex;justify-content:space-between;font-size:11.5px;color:var(--sub);font-variant-numeric:tabular-nums;margin-bottom:12px}"
                + ".transport{display:flex;align-items:center;justify-content:space-between;padding:2px 4px 12px}"
                + ".t-btn{width:46px;height:46px;border-radius:50%;background:transparent;color:var(--txt);display:flex;align-items:center;justify-content:center}"
                + ".t-play{width:62px;height:62px;border-radius:50%;background:var(--txt);color:var(--bg);display:flex;align-items:center;justify-content:center;box-shadow:0 6px 18px rgba(0,0,0,.22)}"
                + ".quick-strip{display:grid;grid-template-columns:1fr 1.1fr 1.1fr;gap:8px;padding-top:11px;border-top:0.5px solid var(--sep)}"
                + ".q-pill{background:var(--fill2);color:var(--txt);border-radius:12px;padding:9px 6px;font-size:12px;font-weight:600;display:flex;align-items:center;justify-content:center;gap:4px;white-space:nowrap}"
                + ".q-pill.on{background:rgba(10,132,255,.18);color:var(--blue)}"
                /* iOS Search Bar */
                + ".ios-search-row{display:flex;align-items:center;gap:8px;width:100%;min-width:0}"
                + ".ios-search{flex:1;min-width:0;display:flex;align-items:center;gap:8px;background:var(--fill);border-radius:12px;padding:8px 11px}"
                + ".ios-search input{width:100%;min-width:0;border:0;background:transparent;color:var(--txt);font-size:16px;outline:none;padding:2px 0}"
                + ".ios-search input::placeholder{color:var(--sub)}"
                + ".x-btn{width:20px;height:20px;border-radius:50%;background:var(--muted);color:var(--card);font-size:11px;font-weight:700;display:none;align-items:center;justify-content:center;flex-shrink:0}"
                + ".btn-text-blue{background:transparent;color:var(--blue);font-size:16px;font-weight:600;padding:8px 4px;white-space:nowrap;flex-shrink:0}"
                + ".chips-scroll{display:flex;gap:7px;width:100%;max-width:100%;min-width:0;overflow-x:auto;-webkit-overflow-scrolling:touch;padding:11px 0 2px;scrollbar-width:none}"
                + ".chips-scroll::-webkit-scrollbar{display:none}"
                + ".ios-chip{padding:7px 13px;border-radius:999px;background:var(--fill2);color:var(--txt);font-size:13px;font-weight:500;white-space:nowrap;flex-shrink:0}"
                + ".ios-chip.accent{background:rgba(48,209,88,.15);color:var(--green);font-weight:600}"
                /* iOS Segmented Control */
                + ".seg-ctrl{display:grid;grid-template-columns:repeat(3,1fr);background:var(--fill);border-radius:10px;padding:2px;margin-bottom:10px}"
                + ".seg-btn{padding:6px 4px;border-radius:8px;background:transparent;color:var(--txt);font-size:13px;font-weight:500;white-space:nowrap}"
                + ".seg-btn.on{background:var(--seg-on);font-weight:600;box-shadow:0 2px 6px rgba(0,0,0,.14)}"
                /* Inset Grouped List Rows */
                + ".ios-row{display:flex;align-items:center;gap:12px;padding:11px 14px;cursor:pointer;position:relative;background:var(--card)}"
                + ".ios-row+.ios-row::before{content:'';position:absolute;top:0;left:56px;right:0;height:0.5px;background:var(--sep)}"
                + ".ios-row:active{background:var(--fill2)}"
                + ".ico-circle{width:34px;height:34px;border-radius:10px;display:flex;align-items:center;justify-content:center;color:#fff;flex-shrink:0}"
                + ".ico-round{width:34px;height:34px;border-radius:50%;display:flex;align-items:center;justify-content:center;flex-shrink:0}"
                + ".row-body{flex:1;min-width:0}"
                + ".row-title{font-size:15px;font-weight:500;line-height:1.3;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden}"
                + ".row-sub{font-size:12.5px;color:var(--sub);margin-top:2px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}"
                + ".chev{color:var(--muted);flex-shrink:0}"
                + ".empty-msg{padding:18px 14px;font-size:14px;color:var(--sub);text-align:center}"
                /* Apple Maps Route Card */
                + ".amap-box{display:flex;align-items:center;gap:10px}"
                + ".amap-dots{width:18px;display:flex;flex-direction:column;align-items:center;gap:5px;flex-shrink:0}"
                + ".dot-orig{width:11px;height:11px;border-radius:50%;background:var(--blue);box-shadow:0 0 0 3px rgba(10,132,255,.22)}"
                + ".dot-line{width:2px;height:20px;border-radius:1px;background:var(--sep)}"
                + ".dot-dest{width:11px;height:11px;border-radius:3px;background:var(--red)}"
                + ".amap-inputs{flex:1;min-width:0;background:var(--fill2);border-radius:14px;padding:2px 12px}"
                + ".amap-field{display:flex;align-items:center;gap:6px;height:42px}"
                + ".amap-field+.amap-field{border-top:0.5px solid var(--sep)}"
                + ".amap-field input{width:100%;border:0;background:transparent;color:var(--txt);font-size:15px;outline:none}"
                + ".amap-field input::placeholder{color:var(--sub)}"
                + ".swap-btn{width:36px;height:36px;border-radius:50%;background:var(--fill);color:var(--blue);display:flex;align-items:center;justify-content:center;flex-shrink:0}"
                + ".fav-grid{display:grid;grid-template-columns:repeat(3,1fr);gap:8px;margin-top:12px;padding-top:12px;border-top:0.5px solid var(--sep)}"
                + ".fav-item{background:var(--fill2);border-radius:14px;padding:10px 8px;display:flex;flex-direction:column;align-items:center;text-align:center;position:relative;cursor:pointer}"
                + ".fav-item:active{opacity:.75}"
                + ".fav-badge{width:36px;height:36px;border-radius:50%;display:flex;align-items:center;justify-content:center;margin-bottom:6px;color:#fff}"
                + ".fav-name{font-size:13px;font-weight:600;width:100%;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}"
                + ".fav-sub{font-size:11px;color:var(--sub);width:100%;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;margin-top:1px}"
                + ".fav-edit{position:absolute;top:6px;right:6px;width:22px;height:22px;border-radius:50%;background:var(--card);color:var(--blue);display:none;align-items:center;justify-content:center;font-size:11px;box-shadow:0 1px 4px rgba(0,0,0,.2)}"
                + ".btn-ios-primary{width:100%;margin-top:12px;padding:13px 16px;border-radius:14px;background:var(--blue);color:#FFFFFF;font-size:16px;font-weight:600;display:flex;align-items:center;justify-content:center;gap:7px}"
                + ".btn-ios-secondary{padding:12px 12px;border-radius:14px;background:var(--fill);color:var(--blue);font-size:14.5px;font-weight:600}"
                + ".btn-ios-green{padding:12px 12px;border-radius:14px;background:var(--green);color:#FFFFFF;font-size:14.5px;font-weight:600}"
                + ".btn-ios-red{padding:12px 14px;border-radius:14px;background:rgba(255,69,58,.15);color:var(--red);font-size:14.5px;font-weight:600}"
                + ".route-turn-hero{font-size:19px;font-weight:700;color:var(--blue);margin:4px 0 8px;line-height:1.28}"
                + ".route-pill{width:100%;text-align:left;padding:11px 13px;border-radius:13px;background:var(--fill2);color:var(--txt);font-size:13.5px;font-weight:500}"
                + ".route-pill.on{background:rgba(10,132,255,.18);color:var(--blue);font-weight:600;border:1px solid rgba(10,132,255,.45)}"
                /* Control Center Car Tab */
                + ".cc-grid{display:grid;grid-template-columns:1fr 1fr;gap:12px;margin-bottom:14px}"
                + ".cc-tile{background:var(--card);border-radius:20px;padding:15px;box-shadow:var(--shadow)}"
                + ".cc-num{font-size:38px;font-weight:700;letter-spacing:-1px;font-variant-numeric:tabular-nums;line-height:1.05;margin-top:6px}"
                + ".cc-unit{font-size:13px;color:var(--sub);font-weight:600}"
                + ".ios-switch{width:48px;height:28px;border-radius:999px;background:var(--fill);position:relative;transition:background .2s ease;flex-shrink:0}"
                + ".ios-switch::after{content:'';position:absolute;top:2px;left:2px;width:24px;height:24px;border-radius:50%;background:#fff;box-shadow:0 2px 5px rgba(0,0,0,.25);transition:transform .2s ease}"
                + ".ios-switch.on{background:var(--green)}"
                + ".ios-switch.on::after{transform:translateX(20px)}"
                + ".vol-row{display:grid;grid-template-columns:1fr auto 1fr;align-items:center;gap:10px;margin-top:10px}"
                + ".vol-btn{padding:11px;border-radius:13px;background:var(--fill);color:var(--txt);font-size:15px;font-weight:600}"
                /* Fixed iOS Bottom Tab Bar */
                + ".tabbar{position:fixed;left:0;right:0;bottom:0;z-index:50;background:var(--glass);backdrop-filter:saturate(180%) blur(24px);-webkit-backdrop-filter:saturate(180%) blur(24px);border-top:0.5px solid var(--sep);padding:6px 8px calc(6px + env(safe-area-inset-bottom))}"
                + ".tabbar-inner{max-width:540px;margin:0 auto;display:grid;grid-template-columns:repeat(3,1fr);gap:4px}"
                + ".tbar-btn{background:transparent;color:var(--sub);display:flex;flex-direction:column;align-items:center;justify-content:center;gap:3px;padding:3px 4px;font-size:10.5px;font-weight:600}"
                + ".tbar-btn.on{color:var(--blue)}"
                + "#tabMusicBtn.on{color:var(--pink)}"
                + "</style></head><body>"
                /* Top Frosted Navigation Bar */
                + "<header class='nav-header'>"
                + "  <div class='nav-row'>"
                + "    <h1 class='nav-title' id='navMainTitle'>Nghe nhạc</h1>"
                + "    <div class='nav-pills'>"
                + "      <div class='pill-status'><span class='dot-live'></span><span id='spd'>0 km/h</span></div>"
                + "      <div class='pill-status'><span class='dot-gps' id='gpsDotTop'></span><span id='gpsTopTxt'>GPS</span></div>"
                + "    </div>"
                + "  </div>"
                + "</header>"
                + "<div class='shell'>"
                /* TAB 1: APPLE MUSIC STYLE */
                + "<main id='paneMusic' class='content'>"
                + "  <section class='ios-card'>"
                + "    <div class='np-top'>"
                + "      <div class='np-art'><svg width='26' height='26' viewBox='0 0 24 24' fill='none' stroke='currentColor' stroke-width='2.1' stroke-linecap='round' stroke-linejoin='round'><path d='M9 18V5l12-2v13'/><circle cx='6' cy='18' r='3'/><circle cx='18' cy='16' r='3'/></svg></div>"
                + "      <div class='np-meta'>"
                + "        <div class='np-title' id='nowTitle'>Đang đồng bộ...</div>"
                + "        <div class='np-sub' id='nowStateSub'>CarPlay Audio • Trên màn hình xe</div>"
                + "      </div>"
                + "    </div>"
                + "    <div class='seek-wrap'><input type='range' id='seekBar' class='seek' min='0' max='1000' value='0'></div>"
                + "    <div class='time-row'><span id='curT'>00:00</span><span id='durT'>00:00</span></div>"
                + "    <div class='transport'>"
                + "      <button class='t-btn' aria-label='Bài trước' onclick=\"cmd('prev')\"><svg width='22' height='22' viewBox='0 0 24 24' fill='currentColor'><path d='M6 5h2v14H6zm3.5 7l9.5 6V6z'/></svg></button>"
                + "      <button class='t-btn' aria-label='Tua lại 15 giây' onclick=\"cmd('rew')\"><svg width='23' height='23' viewBox='0 0 24 24' fill='none' stroke='currentColor' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'><path d='M3 12a9 9 0 1 0 3-6.7L3 8'/><path d='M3 3v5h5'/><text x='12' y='15.5' font-size='7.5' font-weight='700' text-anchor='middle' fill='currentColor' stroke='none'>15</text></svg></button>"
                + "      <button class='t-play' id='btnToggle' aria-label='Phát hoặc tạm dừng' onclick=\"cmd('toggle')\"><svg width='26' height='26' viewBox='0 0 24 24' fill='currentColor'><path d='M8 5v14l11-7z'/></svg></button>"
                + "      <button class='t-btn' aria-label='Tua tới 15 giây' onclick=\"cmd('fwd')\"><svg width='23' height='23' viewBox='0 0 24 24' fill='none' stroke='currentColor' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'><path d='M21 12a9 9 0 1 1-3-6.7L21 8'/><path d='M21 3v5h-5'/><text x='12' y='15.5' font-size='7.5' font-weight='700' text-anchor='middle' fill='currentColor' stroke='none'>15</text></svg></button>"
                + "      <button class='t-btn' aria-label='Bài tiếp theo' onclick=\"cmd('next')\"><svg width='22' height='22' viewBox='0 0 24 24' fill='currentColor'><path d='M16 5h2v14h-2zM5 18l9.5-6L5 6z'/></svg></button>"
                + "    </div>"
                + "    <div class='quick-strip'>"
                + "      <button class='q-pill' onclick=\"cmd('vol_down')\"><span>Âm −</span></button>"
                + "      <button class='q-pill' onclick=\"cmd('vol_up')\"><span>Âm + (<span id='vol'>50</span>%)</span></button>"
                + "      <button class='q-pill on' id='btnBgAudio' onclick=\"cmd('bg_audio')\">Nền: BẬT</button>"
                + "    </div>"
                + "  </section>"
                + "  <section class='ios-card'>"
                + "    <div class='ios-search-row'>"
                + "      <div class='ios-search'>"
                + "        <svg width='16' height='16' viewBox='0 0 24 24' fill='none' stroke='var(--sub)' stroke-width='2.3' stroke-linecap='round'><circle cx='11' cy='11' r='7'/><path d='M20 20l-3.5-3.5'/></svg>"
                + "        <input id='q' placeholder='Tìm bài hát hoặc dán link YouTube' oninput='toggleClearQ()' onkeydown=\"if(event.key==='Enter'||event.keyCode===13)doSearch(false)\">"
                + "        <button id='btnClearQ' class='x-btn' onclick='clearQ()'>✕</button>"
                + "      </div>"
                + "      <button class='btn-text-blue' onclick='doSearch(false)'>Tìm</button>"
                + "    </div>"
                + "    <div class='chips-scroll'>"
                + "      <button class='ios-chip' onclick=\"quick('nhac tre moi nhat 2026')\">V-Pop Mới</button>"
                + "      <button class='ios-chip' onclick=\"quick('nhac remix tiktok moi nhat')\">Remix TikTok</button>"
                + "      <button class='ios-chip' onclick=\"quick('nhac chill lofi viet')\">Chill Lofi</button>"
                + "      <button class='ios-chip' onclick=\"quick('nhac bolero hay nhat')\">Bolero</button>"
                + "      <button class='ios-chip accent' onclick='playDirect()'>Phát thẳng link</button>"
                + "    </div>"
                + "    <div class='chips-scroll' id='recentSearchWrap' style='display:none'></div>"
                + "  </section>"
                + "  <div class='seg-ctrl'>"
                + "    <button class='seg-btn on' id='ytTabRes' onclick=\"setYtTab('results')\">Kết quả (<span id='cntRes'>0</span>)</button>"
                + "    <button class='seg-btn' id='ytTabPlayed' onclick=\"setYtTab('played')\">Đã nghe (<span id='cntPlayed'>0</span>)</button>"
                + "    <button class='seg-btn' id='ytTabSearch' onclick=\"setYtTab('searches')\">Đã tìm (<span id='cntSearch'>0</span>)</button>"
                + "  </div>"
                + "  <div class='ios-group' id='resList'></div>"
                + "</main>"
                /* TAB 2: APPLE MAPS STYLE */
                + "<main id='paneNav' class='content' style='display:none'>"
                + "  <section class='ios-card'>"
                + "    <div class='sec-lbl' style='margin-top:0'><span>Chỉ đường lên xe</span><button class='btn-reset' onclick='resetNavForm()'>Làm mới</button></div>"
                + "    <div class='amap-box'>"
                + "      <div class='amap-dots'><div class='dot-orig'></div><div class='dot-line'></div><div class='dot-dest'></div></div>"
                + "      <div class='amap-inputs'>"
                + "        <div class='amap-field'><input id='navOrigin' placeholder='Vị trí của bạn (GPS đầu xe)'></div>"
                + "        <div class='amap-field'>"
                + "          <input id='navDest' placeholder='Tìm địa điểm đến (gõ không dấu)' oninput='onDestTyped()' onkeydown=\"if(event.key==='Enter'||event.keyCode===13)onDestSubmit()\">"
                + "          <button id='btnClearDest' class='x-btn' onclick='clearNavDest()'>✕</button>"
                + "        </div>"
                + "      </div>"
                + "      <button class='swap-btn' aria-label='Đổi chiều' onclick='swapOriginDest()'><svg width='18' height='18' viewBox='0 0 24 24' fill='none' stroke='currentColor' stroke-width='2.2' stroke-linecap='round' stroke-linejoin='round'><path d='M7 16V4m0 0L3 8m4-4l4 4'/><path d='M17 8v12m0 0l4-4m-4 4l-4-4'/></svg></button>"
                + "    </div>"
                + "    <div id='viaWrap' style='display:none;margin-top:10px'>"
                + "      <div class='ios-search'>"
                + "        <input id='navVia' placeholder='Điểm đi qua / Cầu / Đường' oninput='updateViaBadge()'>"
                + "        <button class='x-btn' style='display:flex' onclick='clearVia()'>✕</button>"
                + "      </div>"
                + "    </div>"
                + "    <div class='fav-grid'>"
                + "      <div class='fav-item' onclick=\"onPresetTap('home')\">"
                + "        <div class='fav-badge' style='background:var(--blue)'><svg width='18' height='18' viewBox='0 0 24 24' fill='currentColor'><path d='M12 3l9 8h-3v9h-5v-6H11v6H6v-9H3z'/></svg></div>"
                + "        <div class='fav-name'>Nhà riêng</div><div class='fav-sub' id='homeSub'>Đặt địa điểm</div>"
                + "        <button class='fav-edit' id='homeEditBtn' onclick=\"event.stopPropagation();startAssignPreset('home')\">✎</button>"
                + "      </div>"
                + "      <div class='fav-item' onclick=\"onPresetTap('work')\">"
                + "        <div class='fav-badge' style='background:var(--orange)'><svg width='17' height='17' viewBox='0 0 24 24' fill='currentColor'><path d='M9 4V3h6v1h5v16H4V4h5zm2 0h2V3h-2v1z'/></svg></div>"
                + "        <div class='fav-name'>Cơ quan</div><div class='fav-sub' id='workSub'>Đặt địa điểm</div>"
                + "        <button class='fav-edit' id='workEditBtn' onclick=\"event.stopPropagation();startAssignPreset('work')\">✎</button>"
                + "      </div>"
                + "      <div class='fav-item' onclick='toggleViaRow()'>"
                + "        <div class='fav-badge' style='background:var(--muted)'><svg width='18' height='18' viewBox='0 0 24 24' fill='none' stroke='#fff' stroke-width='2.4' stroke-linecap='round'><path d='M12 5v14M5 12h14'/></svg></div>"
                + "        <div class='fav-name'>Điểm qua</div><div class='fav-sub' id='viaSub'>Thêm đường</div>"
                + "      </div>"
                + "    </div>"
                + "    <button class='btn-ios-primary' onclick='onDestSubmit()'><svg width='18' height='18' viewBox='0 0 24 24' fill='currentColor'><path d='M21 3L3 10.5l7.5 3L13.5 21z'/></svg> Chỉ đường lên xe</button>"
                + "  </section>"
                + "  <section class='ios-card'>"
                + "    <div class='sec-lbl' style='margin-top:0;flex-wrap:wrap;gap:3px 10px'><span style='white-space:nowrap'>Dán link Maps / Tọa độ</span><span id='linkHint' style='color:var(--blue);text-transform:none'>Apple / Google Maps</span></div>"
                + "    <div class='ios-search'>"
                + "      <svg width='15' height='15' viewBox='0 0 24 24' fill='none' stroke='var(--sub)' stroke-width='2.1' stroke-linecap='round'><path d='M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71'/><path d='M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71'/></svg>"
                + "      <input id='navLink' placeholder='Dán link chia sẻ vị trí hoặc tọa độ...' oninput='onLinkChanged()' onkeydown=\"if(event.key==='Enter'||event.keyCode===13)resolveMapLink(false)\">"
                + "      <button id='btnClearLink' class='x-btn' onclick='clearMapLink()'>✕</button>"
                + "    </div>"
                + "    <div style='display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-top:10px'>"
                + "      <button class='btn-ios-secondary' onclick='resolveMapLink(false)'>Lấy điểm từ link</button>"
                + "      <button class='btn-ios-green' onclick='resolveMapLink(true)'>Dẫn đường ngay</button>"
                + "    </div>"
                + "  </section>"
                + "  <div class='ios-card' id='activeRouteCard' style='display:none'>"
                + "    <div class='sec-lbl' style='margin-top:0'><span id='routeDestTitle'>Đang dẫn đường</span><span style='color:var(--green);text-transform:none' id='routeSumTxt'></span></div>"
                + "    <div class='route-turn-hero' id='routeTurnTxt'>Đang tính lộ trình...</div>"
                + "    <div id='routeChoicesBox' style='margin:8px 0;display:flex;flex-direction:column;gap:7px'></div>"
                + "    <div style='display:grid;grid-template-columns:1fr auto;gap:8px;margin:10px 0'>"
                + "      <button class='btn-ios-secondary' onclick=\"cmd('route_expand')\">Mở bản đồ trên xe</button>"
                + "      <button class='btn-ios-red' onclick='clearRoute()'>Kết thúc</button>"
                + "    </div>"
                + "    <div class='ios-group' id='stepsList' style='box-shadow:none;border:0.5px solid var(--sep);margin-bottom:0'></div>"
                + "  </div>"
                + "  <div class='sec-lbl' id='placeCard'><span id='placeHeader'>Gần đây</span><button id='btnCancelAssign' class='btn-reset' style='display:none;color:var(--orange)' onclick='cancelAssignPreset()'>Hủy</button></div>"
                + "  <div class='ios-group' id='placeList'><div class='empty-msg'>Đang tải gợi ý...</div></div>"
                + "</main>"
                /* TAB 3: CONTROL CENTER ON CAR */
                + "<main id='paneCar' class='content' style='display:none'>"
                + "  <div class='cc-grid'>"
                + "    <div class='cc-tile'>"
                + "      <div class='sec-lbl' style='margin:0'>Tốc độ xe</div>"
                + "      <div class='cc-num' id='ccSpd'>0</div><div class='cc-unit'>km/h</div>"
                + "    </div>"
                + "    <div class='cc-tile'>"
                + "      <div class='sec-lbl' style='margin:0'>Định vị GPS</div>"
                + "      <div style='font-size:17px;font-weight:700;margin-top:12px' id='gpsInfo'>Đang kiểm tra...</div>"
                + "      <div class='row-sub' id='ccRouteBadge'>Chưa có lộ trình</div>"
                + "    </div>"
                + "  </div>"
                + "  <div class='ios-card'>"
                + "    <div class='sec-lbl' style='margin-top:0'><span>Âm lượng trên đầu xe</span><span id='ccVolTxt' style='color:var(--blue)'>50%</span></div>"
                + "    <div class='vol-row'>"
                + "      <button class='vol-btn' onclick=\"cmd('vol_down')\">Giảm âm</button>"
                + "      <div style='display:flex;align-items:center;justify-content:center;padding:0 6px'><svg width='18' height='18' viewBox='0 0 24 24' fill='none' stroke='var(--blue)' stroke-width='2.1' stroke-linecap='round' stroke-linejoin='round'><polygon points='11 5 6 9 2 9 2 15 6 15 11 19 11 5'/><path d='M15.54 8.46a5 5 0 0 1 0 7.07'/><path d='M19.07 4.93a10 10 0 0 1 0 14.14'/></svg></div>"
                + "      <button class='vol-btn' onclick=\"cmd('vol_up')\">Tăng âm</button>"
                + "    </div>"
                + "  </div>"
                + "  <div class='sec-lbl'>Cài đặt nhanh trên xe</div>"
                + "  <div class='ios-group'>"
                + "    <div class='ios-row' onclick=\"cmd('bg_audio')\">"
                + "      <div class='ico-circle' style='background:var(--pink)'><svg width='18' height='18' viewBox='0 0 24 24' fill='currentColor'><path d='M12 3v10.55A4 4 0 1 0 14 17V7h4V3h-6z'/></svg></div>"
                + "      <div class='row-body'><div class='row-title'>Phát nhạc chạy nền</div><div class='row-sub'>Giữ tiếng khi mở bản đồ toàn màn hình</div></div>"
                + "      <div class='ios-switch on' id='swBgAudio'></div>"
                + "    </div>"
                + "    <div class='ios-row' onclick=\"cmd('fullscreen')\">"
                + "      <div class='ico-circle' style='background:var(--blue)'><svg width='18' height='18' viewBox='0 0 24 24' fill='none' stroke='currentColor' stroke-width='2.2'><path d='M15 3h6v6M9 21H3v-6M21 3l-7 7M3 21l7-7'/></svg></div>"
                + "      <div class='row-body'><div class='row-title'>Phóng to / Thu nhỏ video</div><div class='row-sub'>Chuyển khung hình YouTube trên màn xe</div></div>"
                + "      <svg class='chev' width='16' height='16' viewBox='0 0 24 24' fill='none' stroke='currentColor' stroke-width='2.5' stroke-linecap='round'><path d='M9 18l6-6-6-6'/></svg>"
                + "    </div>"
                + "    <div class='ios-row' onclick=\"cmd('route_expand')\">"
                + "      <div class='ico-circle' style='background:var(--green)'><svg width='18' height='18' viewBox='0 0 24 24' fill='currentColor'><path d='M21 3L3 10.5l7.5 3L13.5 21z'/></svg></div>"
                + "      <div class='row-body'><div class='row-title'>Mở Bản đồ 3D trên xe</div><div class='row-sub'>Phóng to bản đồ chỉ đường CarPlay</div></div>"
                + "      <svg class='chev' width='16' height='16' viewBox='0 0 24 24' fill='none' stroke='currentColor' stroke-width='2.5' stroke-linecap='round'><path d='M9 18l6-6-6-6'/></svg>"
                + "    </div>"
                + "  </div>"
                + "</main>"
                + "</div>"
                /* Fixed iOS Bottom Tab Bar */
                + "<nav class='tabbar'>"
                + "  <div class='tabbar-inner'>"
                + "    <button class='tbar-btn on' id='tabMusicBtn' onclick=\"showTab('music')\"><svg width='24' height='24' viewBox='0 0 24 24' fill='currentColor'><path d='M12 3v10.55A4 4 0 1 0 14 17V7h4V3h-6z'/></svg><span>Nghe nhạc</span></button>"
                + "    <button class='tbar-btn' id='tabNavBtn' onclick=\"showTab('nav')\"><svg width='24' height='24' viewBox='0 0 24 24' fill='currentColor'><path d='M21 3L3 10.5l7.5 3L13.5 21z'/></svg><span>Bản đồ</span></button>"
                + "    <button class='tbar-btn' id='tabCarBtn' onclick=\"showTab('car')\"><svg width='24' height='24' viewBox='0 0 24 24' fill='currentColor'><path d='M5 11l1.5-4.5A2 2 0 0 1 8.4 5h7.2a2 2 0 0 1 1.9 1.5L19 11v7a1 1 0 0 1-1 1h-1a1 1 0 0 1-1-1v-1H8v1a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1v-7zm2.2-1h9.6l-.9-2.7a.5.5 0 0 0-.47-.3H8.57a.5.5 0 0 0-.47.3L7.2 10zM7.5 14.5A1.25 1.25 0 1 0 7.5 12a1.25 1.25 0 0 0 0 2.5zm9 0A1.25 1.25 0 1 0 16.5 12a1.25 1.25 0 0 0 0 2.5z'/></svg><span>Trên xe</span></button>"
                + "  </div>"
                + "</nav>"
                + "<script>"
                + "var ytTab='results',ytHist={results:[],played:[],searches:[]},curDurMs=0,isSeeking=false,seekLockUntil=0,lastPlayState=null;"
                + "var navPresets={home:null,work:null,recent:[],suggested:[]},shownPlaces=[],assignSlot='';"
                + "var placeTimer=null,placeReqSeq=0,linkTimer=null,linkReqSeq=0;"
                + "var resolvedLinkPlace=null,linkRowsShown=false,routeReqInFlight=false,routeReqSeq=0,routeAbortCtrl=null,routeTimeoutTimer=null,routeCardSticky=false;"
                + "var SVG_PLAY=\"<svg width='26' height='26' viewBox='0 0 24 24' fill='currentColor'><path d='M8 5v14l11-7z'/></svg>\";"
                + "var SVG_PAUSE=\"<svg width='24' height='24' viewBox='0 0 24 24' fill='currentColor'><path d='M6 5h4v14H6zm8 0h4v14h-4z'/></svg>\";"
                + "var SVG_CHEV=\"<svg class='chev' width='16' height='16' viewBox='0 0 24 24' fill='none' stroke='currentColor' stroke-width='2.5' stroke-linecap='round'><path d='M9 18l6-6-6-6'/></svg>\";"
                + "var SVG_NOTE=\"<svg width='16' height='16' viewBox='0 0 24 24' fill='#fff'><path d='M12 3v10.55A4 4 0 1 0 14 17V7h4V3h-6z'/></svg>\";"
                + "var SVG_PIN=\"<svg width='17' height='17' viewBox='0 0 24 24' fill='currentColor'><path d='M12 2a7 7 0 0 0-7 7c0 5.25 7 13 7 13s7-7.75 7-13a7 7 0 0 0-7-7zm0 9.5a2.5 2.5 0 1 1 0-5 2.5 2.5 0 0 1 0 5z'/></svg>\";"
                + "var SVG_CLOCK=\"<svg width='17' height='17' viewBox='0 0 24 24' fill='none' stroke='currentColor' stroke-width='2.1'><circle cx='12' cy='12' r='9'/><path d='M12 7v5l3 2'/></svg>\";"
                + "function esc(s){return String(s||'').replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');}"
                + "function fmt(ms){var s=Math.max(0,Math.floor(ms/1000));var m=Math.floor(s/60);s=s%60;return (m<10?'0':'')+m+':'+(s<10?'0':'')+s;}"
                + "function paintSeek(pct){var sb=document.getElementById('seekBar');if(!sb)return;sb.style.background='linear-gradient(90deg,var(--pink) '+pct+'%,var(--fill) '+pct+'%)';}"
                + "function initSeekBar(){"
                + "  var sb=document.getElementById('seekBar');if(!sb)return;"
                + "  sb.oninput=function(){isSeeking=true;var v=parseInt(sb.value,10)||0;paintSeek(v/10);if(curDurMs>0)document.getElementById('curT').innerText=fmt(Math.floor(curDurMs*v/1000));};"
                + "  sb.onchange=function(){var v=parseInt(sb.value,10)||0;isSeeking=false;seekLockUntil=Date.now()+900;if(curDurMs>0){var pos=Math.floor(curDurMs*v/1000);document.getElementById('curT').innerText=fmt(pos);fetch('/api/control',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({action:'seek',positionMs:pos})}).then(refresh);}};"
                + "  sb.ontouchstart=function(){isSeeking=true;};sb.onmousedown=function(){isSeeking=true;};"
                + "  sb.ontouchend=function(){isSeeking=false;};sb.onmouseup=function(){isSeeking=false;};"
                + "}"
                + "function showTab(t){"
                + "  document.getElementById('paneMusic').style.display=(t==='music'?'block':'none');"
                + "  document.getElementById('paneNav').style.display=(t==='nav'?'block':'none');"
                + "  document.getElementById('paneCar').style.display=(t==='car'?'block':'none');"
                + "  document.getElementById('tabMusicBtn').className='tbar-btn'+(t==='music'?' on':'');"
                + "  document.getElementById('tabNavBtn').className='tbar-btn'+(t==='nav'?' on':'');"
                + "  document.getElementById('tabCarBtn').className='tbar-btn'+(t==='car'?' on':'');"
                + "  document.getElementById('navMainTitle').innerText=(t==='nav'?'Bản đồ':(t==='car'?'Trên xe':'Nghe nhạc'));"
                + "  window.scrollTo(0,0);"
                + "  if(t==='nav')loadRoutePresets();else if(t==='music')loadYtHistory();"
                + "}"
                + "function cmd(a){fetch('/api/control',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({action:a})}).then(refresh);}"
                + "function playItem(id,t){fetch('/api/play',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({input:id,title:t||''})}).then(function(){setTimeout(loadYtHistory,500);refresh();});}"
                + "function toggleClearQ(){var q=document.getElementById('q').value;document.getElementById('btnClearQ').style.display=q.length?'flex':'none';}"
                + "function clearQ(){var el=document.getElementById('q');el.value='';toggleClearQ();el.focus();}"
                + "function playDirect(){var v=document.getElementById('q').value.trim();if(v)playItem(v,'');}"
                + "function quick(k){document.getElementById('q').value=k;toggleClearQ();doSearch(true);}"
                + "function doSearch(autoPlay){"
                + "  var v=document.getElementById('q').value.trim();if(!v)return;"
                + "  if(v.indexOf('http://')===0||v.indexOf('https://')===0){playItem(v,'');return;}"
                + "  ytTab='results';renderYtSubtabs();var list=document.getElementById('resList');"
                + "  list.innerHTML='<div class=\"empty-msg\">Đang tìm trên YouTube...</div>';"
                + "  fetch('/api/search?q='+encodeURIComponent(v)+'&newest=0')"
                + "  .then(function(r){return r.json();})"
                + "  .then(function(d){"
                + "    if(!d.ok){list.innerHTML='<div class=\"empty-msg\" style=\"color:var(--red)\">'+esc(d.error||'Lỗi tìm')+'</div>';return;}"
                + "    var items=d.items||[];ytHist.results=items;"
                + "    if(ytHist.searches.indexOf(v)<0)ytHist.searches.unshift(v);"
                + "    renderYtList();renderRecentSearchChips();"
                + "    if(autoPlay&&items.length){playItem(items[0].videoId,items[0].title);}"
                + "  }).catch(function(){list.innerHTML='<div class=\"empty-msg\" style=\"color:var(--red)\">Mất kết nối tới đầu xe</div>';});"
                + "}"
                + "function loadYtHistory(){"
                + "  fetch('/api/yt/history').then(function(r){return r.json();}).then(function(d){"
                + "    if(!d||!d.ok)return;"
                + "    ytHist={results:d.results||[],played:d.played||[],searches:d.searches||[]};"
                + "    renderYtList();renderRecentSearchChips();"
                + "  }).catch(function(){});"
                + "}"
                + "function setYtTab(t){ytTab=t;renderYtSubtabs();renderYtList();}"
                + "function renderYtSubtabs(){"
                + "  document.getElementById('ytTabRes').className='seg-btn'+(ytTab==='results'?' on':'');"
                + "  document.getElementById('ytTabPlayed').className='seg-btn'+(ytTab==='played'?' on':'');"
                + "  document.getElementById('ytTabSearch').className='seg-btn'+(ytTab==='searches'?' on':'');"
                + "}"
                + "function renderRecentSearchChips(){"
                + "  var w=document.getElementById('recentSearchWrap'),s=ytHist.searches||[];"
                + "  if(!s.length){w.style.display='none';w.innerHTML='';return;}"
                + "  w.style.display='flex';var h='';var n=Math.min(6,s.length);"
                + "  for(var i=0;i<n;i++)h+='<button class=\"ios-chip\" onclick=\"pickSearchHist('+i+')\">'+esc(s[i])+'</button>';"
                + "  w.innerHTML=h;"
                + "}"
                + "function renderYtList(){"
                + "  document.getElementById('cntRes').innerText=(ytHist.results||[]).length;"
                + "  document.getElementById('cntPlayed').innerText=(ytHist.played||[]).length;"
                + "  document.getElementById('cntSearch').innerText=(ytHist.searches||[]).length;"
                + "  renderYtSubtabs();"
                + "  var list=document.getElementById('resList'),h='';"
                + "  if(ytTab==='searches'){"
                + "    var ks=ytHist.searches||[];if(!ks.length){list.innerHTML='<div class=\"empty-msg\">Chưa có lịch sử tìm kiếm</div>';return;}"
                + "    for(var i=0;i<ks.length;i++)h+='<div class=\"ios-row\" onclick=\"pickSearchHist('+i+')\"><div class=\"ico-round\" style=\"background:var(--fill);color:var(--blue)\">'+SVG_CLOCK+'</div><div class=\"row-body\"><div class=\"row-title\">'+esc(ks[i])+'</div><div class=\"row-sub\">Chạm để tìm lại</div></div>'+SVG_CHEV+'</div>';"
                + "    list.innerHTML=h;return;"
                + "  }"
                + "  var arr=(ytTab==='played')?(ytHist.played||[]):(ytHist.results||[]);"
                + "  if(!arr.length){list.innerHTML='<div class=\"empty-msg\">'+(ytTab==='played'?'Chưa có lịch sử đã nghe':'Nhập tên bài hát để tìm')+'</div>';return;}"
                + "  for(var j=0;j<arr.length;j++){var it=arr[j];"
                + "    h+='<div class=\"ios-row\" onclick=\"playHistItem(\\''+ytTab+'\\','+j+')\"><div class=\"ico-circle\" style=\"background:linear-gradient(135deg,var(--pink),#5E5CE6)\">'+SVG_NOTE+'</div><div class=\"row-body\"><div class=\"row-title\">'+esc(it.title)+'</div><div class=\"row-sub\">'+esc(it.author||'YouTube')+(it.duration?' • '+esc(it.duration):'')+'</div></div>'+SVG_CHEV+'</div>';"
                + "  }list.innerHTML=h;"
                + "}"
                + "function playHistItem(tab,i){var arr=(tab==='played')?ytHist.played:ytHist.results;var it=arr&&arr[i];if(it)playItem(it.videoId,it.title);}"
                + "function pickSearchHist(i){var kw=ytHist.searches&&ytHist.searches[i];if(!kw)return;document.getElementById('q').value=kw;toggleClearQ();doSearch(false);}"
                + "function swapOriginDest(){"
                + "  var o=document.getElementById('navOrigin'),d=document.getElementById('navDest');"
                + "  var ov=o.value,dv=d.value;o.value=dv;d.value=ov;onDestTyped();"
                + "}"
                + "function clearNavDest(){var d=document.getElementById('navDest');d.value='';document.getElementById('btnClearDest').style.display='none';renderDefaultPlaces();d.focus();}"
                + "function toggleViaRow(){"
                + "  var w=document.getElementById('viaWrap');"
                + "  var show=(w.style.display==='none'||!w.style.display);"
                + "  w.style.display=show?'block':'none';"
                + "  if(show)document.getElementById('navVia').focus();"
                + "}"
                + "function clearVia(){document.getElementById('navVia').value='';document.getElementById('viaWrap').style.display='none';updateViaBadge();}"
                + "function updateViaBadge(){var v=document.getElementById('navVia').value.trim();document.getElementById('viaSub').innerText=v?v:'Thêm đường';}"
                + "function resetNavForm(){assignSlot='';resolvedLinkPlace=null;routeCardSticky=false;document.getElementById('navDest').value='';document.getElementById('btnClearDest').style.display='none';document.getElementById('navLink').value='';document.getElementById('btnClearLink').style.display='none';setLinkHint('Apple / Google Maps','var(--blue)');document.getElementById('btnCancelAssign').style.display='none';renderDefaultPlaces();}"
                + "function loadRoutePresets(){"
                + "  fetch('/api/route/presets').then(function(r){return r.json();}).then(function(d){"
                + "    if(!d||!d.ok)return;"
                + "    navPresets={home:d.home||null,work:d.work||null,recent:d.recent||[],suggested:d.suggested||[]};"
                + "    renderPresetBar();"
                + "    if(!document.getElementById('navDest').value.trim())renderDefaultPlaces();"
                + "  }).catch(function(){});"
                + "}"
                + "function renderPresetBar(){"
                + "  var h=navPresets.home,w=navPresets.work;"
                + "  document.getElementById('homeSub').innerText=h&&h.name?h.name:'Đặt địa điểm';"
                + "  document.getElementById('homeEditBtn').style.display=(h&&h.name)?'flex':'none';"
                + "  document.getElementById('workSub').innerText=w&&w.name?w.name:'Đặt địa điểm';"
                + "  document.getElementById('workEditBtn').style.display=(w&&w.name)?'flex':'none';"
                + "}"
                + "function onPresetTap(slot){"
                + "  var p=navPresets[slot];"
                + "  if(p&&p.name&&!isNaN(p.lat)&&!isNaN(p.lon)){startRoute({destLat:p.lat,destLon:p.lon,destName:p.name});return;}"
                + "  startAssignPreset(slot);"
                + "}"
                + "function startAssignPreset(slot){"
                + "  assignSlot=slot;"
                + "  var lbl=(slot==='home'?'Nhà riêng':'Cơ quan');"
                + "  document.getElementById('placeHeader').innerText='Chọn vị trí cho '+lbl;"
                + "  document.getElementById('btnCancelAssign').style.display='inline-block';"
                + "  var nd=document.getElementById('navDest');nd.focus();"
                + "}"
                + "function cancelAssignPreset(){"
                + "  assignSlot='';document.getElementById('btnCancelAssign').style.display='none';"
                + "  var v=document.getElementById('navDest').value.trim();if(!v)renderDefaultPlaces();else document.getElementById('placeHeader').innerText='Gợi ý điểm đến';"
                + "}"
                + "function savePreset(slot,p){"
                + "  fetch('/api/route/preset',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({slot:slot,name:p.name,subtitle:p.subtitle||'',lat:p.lat,lon:p.lon})})"
                + "  .then(function(r){return r.json();}).then(function(d){"
                + "    cancelAssignPreset();document.getElementById('navDest').value='';document.getElementById('btnClearDest').style.display='none';loadRoutePresets();"
                + "  }).catch(function(){cancelAssignPreset();});"
                + "}"
                + "function renderDefaultPlaces(){"
                + "  var out=[],seen={},rec=navPresets.recent||[],sug=navPresets.suggested||[];"
                + "  for(var i=0;i<rec.length;i++){var r=rec[i];r._rec=true;seen[(r.name||'').toLowerCase()]=true;out.push(r);}"
                + "  for(var j=0;j<sug.length;j++){var s=sug[j];if(!seen[(s.name||'').toLowerCase()]){s._rec=false;out.push(s);}}"
                + "  if(!assignSlot)document.getElementById('placeHeader').innerText=rec.length?'Tìm kiếm gần đây':'Địa điểm gợi ý';"
                + "  renderPlaceRows(out);"
                + "}"
                + "function renderPlaceRows(arr){"
                + "  shownPlaces=arr||[];var l=document.getElementById('placeList'),h='';"
                + "  if(!shownPlaces.length){l.innerHTML='<div class=\"empty-msg\">Không có gợi ý phù hợp</div>';return;}"
                + "  for(var i=0;i<shownPlaces.length;i++){var p=shownPlaces[i];var isRec=!!p._rec;"
                + "    var ico='<div class=\"ico-round\" style=\"background:'+(isRec?'var(--fill);color:var(--sub)':'rgba(10,132,255,.16);color:var(--blue)')+'\">'+(isRec?SVG_CLOCK:SVG_PIN)+'</div>';"
                + "    h+='<div class=\"ios-row\" onclick=\"pickPlace('+i+')\">'+ico+'<div class=\"row-body\"><div class=\"row-title\">'+esc(p.name)+'</div><div class=\"row-sub\">'+esc((p.dist?'Cách xe '+p.dist+' • ':'')+(p.subtitle||''))+'</div></div>'+SVG_CHEV+'</div>';"
                + "  }l.innerHTML=h;"
                + "}"
                + "function onDestTyped(){"
                + "  if(placeTimer)clearTimeout(placeTimer);"
                + "  var v=document.getElementById('navDest').value.trim();"
                + "  document.getElementById('btnClearDest').style.display=v.length?'flex':'none';"
                + "  if(!v){renderDefaultPlaces();return;}"
                + "  if(v.indexOf('http://')===0||v.indexOf('https://')===0)return;"
                + "  if(v.length<2)return;"
                + "  if(!assignSlot)document.getElementById('placeHeader').innerText='Đang tìm địa điểm...';"
                + "  var seq=++placeReqSeq;"
                + "  placeTimer=setTimeout(function(){fetchPlaceSuggestions(v,seq);},320);"
                + "}"
                + "function fetchPlaceSuggestions(v,seq){"
                + "  fetch('/api/route/search?q='+encodeURIComponent(v)).then(function(r){return r.json();}).then(function(d){"
                + "    if(seq!==placeReqSeq)return;"
                + "    var l=document.getElementById('placeList');"
                + "    if(!d.ok){l.innerHTML='<div class=\"empty-msg\" style=\"color:var(--red)\">'+esc(d.error||'Không tìm thấy')+'</div>';return;}"
                + "    var ps=d.places||[];if(!assignSlot)document.getElementById('placeHeader').innerText='Kết quả cho \"'+v+'\"';"
                + "    renderPlaceRows(ps);"
                + "  }).catch(function(){});"
                + "}"
                + "function setLinkHint(txt,col){var lh=document.getElementById('linkHint');if(!lh)return;lh.innerText=txt||'';if(col)lh.style.color=col;}"
                + "function dropLinkResult(){"
                + "  var nd=document.getElementById('navDest');"
                + "  if(resolvedLinkPlace&&nd.value===resolvedLinkPlace.name){nd.value='';document.getElementById('btnClearDest').style.display='none';}"
                + "  resolvedLinkPlace=null;"
                + "  if(linkRowsShown){linkRowsShown=false;if(!nd.value.trim())renderDefaultPlaces();}"
                + "}"
                + "function clearMapLink(){"
                + "  if(linkTimer){clearTimeout(linkTimer);linkTimer=null;}"
                + "  linkReqSeq++;dropLinkResult();"
                + "  var el=document.getElementById('navLink');el.value='';"
                + "  document.getElementById('btnClearLink').style.display='none';"
                + "  setLinkHint('Apple / Google Maps','var(--blue)');"
                + "  if(!document.getElementById('navDest').value.trim())renderDefaultPlaces();"
                + "}"
                + "function looksLikeMapInput(v){"
                + "  if(!v)return false;"
                + "  if(v.indexOf('http://')>=0||v.indexOf('https://')>=0)return true;"
                + "  if(/^\\s*(?:loc\\s*:\\s*)?[+-]?\\d{1,2}\\.\\d+\\s*,\\s*[+-]?\\d{1,3}\\.\\d+\\s*$/i.test(v))return true;"
                + "  if(v.indexOf('°')>=0&&/[NSEW]/i.test(v))return true;"
                + "  if(/^[23456789CFGHJMPQRVWX]{4,8}\\+[23456789CFGHJMPQRVWX]{0,4}(?:[\\s,].*)?$/i.test(v))return true;"
                + "  return false;"
                + "}"
                + "function onLinkChanged(){"
                + "  if(linkTimer){clearTimeout(linkTimer);linkTimer=null;}"
                + "  dropLinkResult();"
                + "  var v=document.getElementById('navLink').value.trim();"
                + "  document.getElementById('btnClearLink').style.display=v.length?'flex':'none';"
                + "  if(!v){clearMapLink();return;}"
                + "  if(looksLikeMapInput(v)){"
                + "    linkTimer=setTimeout(function(){resolveMapLink(false);},260);"
                + "  }"
                + "}"
                + "function fetchJsonWithTimeout(url,opts,timeoutMs,onOk,onErr){"
                + "  var done=false,timedOut=false,ctrl=null,timer=null;"
                + "  if(typeof AbortController!=='undefined'){try{ctrl=new AbortController();opts.signal=ctrl.signal;}catch(e){ctrl=null;}}"
                + "  timer=setTimeout(function(){if(done)return;done=true;timedOut=true;if(ctrl){try{ctrl.abort();}catch(e){}}onErr(true);},timeoutMs);"
                + "  fetch(url,opts).then(function(r){"
                + "    return r.text().then(function(txt){"
                + "      var parsed=null;try{parsed=txt?JSON.parse(txt):null;}catch(e){parsed=null;}"
                + "      if(!r.ok&&(!parsed||!parsed.error)){throw new Error('HTTP '+r.status);}"
                + "      return parsed||{ok:false,error:'Phản hồi không hợp lệ'};"
                + "    });"
                + "  }).then(function(d){"
                + "    if(done)return;done=true;clearTimeout(timer);onOk(d);"
                + "  }).catch(function(){if(done)return;done=true;clearTimeout(timer);onErr(timedOut);});"
                + "  return ctrl;"
                + "}"
                + "function resolveMapLink(autoGo){"
                + "  var v=document.getElementById('navLink').value.trim();"
                + "  if(!v){setLinkHint('Hãy dán link hoặc tọa độ vào ô bên dưới','var(--orange)');document.getElementById('navLink').focus();return;}"
                + "  if(linkTimer){clearTimeout(linkTimer);linkTimer=null;}"
                + "  var seq=++linkReqSeq;"
                + "  if(autoGo){"
                + "    setLinkHint('Đang gửi lên xe...','var(--blue)');"
                + "    if(resolvedLinkPlace&&resolvedLinkPlace.raw===v&&!isNaN(resolvedLinkPlace.lat)&&!isNaN(resolvedLinkPlace.lon)){"
                + "      startRoute({destLat:resolvedLinkPlace.lat,destLon:resolvedLinkPlace.lon,destName:resolvedLinkPlace.name},'link');"
                + "    }else{"
                + "      startRoute({destQuery:v},'link');"
                + "    }"
                + "    return;"
                + "  }"
                + "  setLinkHint('Đang giải mã link...','var(--blue)');"
                + "  fetchJsonWithTimeout('/api/route/search?q='+encodeURIComponent(v),{method:'GET'},20000,function(d){"
                + "    if(seq!==linkReqSeq)return;"
                + "    dropLinkResult();"
                + "    if(!d||!d.ok){setLinkHint((d&&d.error)?d.error:'Không đọc được link','var(--red)');return;}"
                + "    var ps=d.places||[];"
                + "    if(!ps.length){setLinkHint('Không tìm thấy tọa độ trong link','var(--orange)');return;}"
                + "    linkRowsShown=true;"
                + "    if(ps.length>1){"
                + "      setLinkHint('Có '+ps.length+' nơi trùng tên, hãy chọn bên dưới','var(--orange)');"
                + "      document.getElementById('placeHeader').innerText='Chọn đúng địa điểm trong link';renderPlaceRows(ps);return;"
                + "    }"
                + "    resolvedLinkPlace={raw:v,lat:ps[0].lat,lon:ps[0].lon,name:ps[0].name};"
                + "    setLinkHint('Đã lấy: '+ps[0].name,'var(--green)');"
                + "    document.getElementById('navDest').value=ps[0].name;document.getElementById('btnClearDest').style.display='flex';"
                + "    document.getElementById('placeHeader').innerText='Điểm lấy từ link';"
                + "    renderPlaceRows(ps);"
                + "  },function(timedOut){"
                + "    if(seq!==linkReqSeq)return;"
                + "    dropLinkResult();"
                + "    setLinkHint(timedOut?'Quá thời gian giải mã link':'Mất kết nối tới đầu xe','var(--red)');"
                + "  });"
                + "}"
                + "function onDestSubmit(){"
                + "  var v=document.getElementById('navDest').value.trim();if(!v)return;"
                + "  if(v.indexOf('http://')===0||v.indexOf('https://')===0){startRoute({destQuery:v},'dest');return;}"
                + "  if(assignSlot){placeReqSeq++;fetchPlaceSuggestions(v,placeReqSeq);return;}"
                + "  if(resolvedLinkPlace&&resolvedLinkPlace.name===v){startRoute({destLat:resolvedLinkPlace.lat,destLon:resolvedLinkPlace.lon,destName:v},'dest');return;}"
                + "  startRoute({destQuery:v},'dest');"
                + "}"
                + "function pickPlace(i){"
                + "  var p=shownPlaces[i];if(!p)return;"
                + "  if(assignSlot){savePreset(assignSlot,p);return;}"
                + "  startRoute({destLat:p.lat,destLon:p.lon,destName:p.name},'pick');"
                + "}"
                + "function startRoute(payload,source){"
                + "  payload.originQuery=document.getElementById('navOrigin').value.trim();"
                + "  payload.viaQuery=document.getElementById('navVia').value.trim();"
                + "  if(routeAbortCtrl){try{routeAbortCtrl.abort();}catch(e){}routeAbortCtrl=null;}"
                + "  if(routeTimeoutTimer){clearTimeout(routeTimeoutTimer);routeTimeoutTimer=null;}"
                + "  var rSeq=++routeReqSeq,linkSeqSnap=linkReqSeq;"
                + "  routeReqInFlight=true;routeCardSticky=true;"
                + "  var card=document.getElementById('activeRouteCard'),sl=document.getElementById('stepsList'),tt=document.getElementById('routeTurnTxt');"
                + "  card.style.display='block';tt.style.color='var(--blue)';tt.innerText='Đang tính lộ trình...';sl.innerHTML='';document.getElementById('routeChoicesBox').innerHTML='';"
                + "  routeAbortCtrl=fetchJsonWithTimeout('/api/route/go',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(payload)},25000,function(d){"
                + "    if(rSeq!==routeReqSeq)return;"
                + "    routeReqInFlight=false;routeAbortCtrl=null;"
                + "    renderRouteResp(d,source,linkSeqSnap);"
                + "    if(d&&d.ok)loadRoutePresets();"
                + "  },function(timedOut){"
                + "    if(rSeq!==routeReqSeq)return;"
                + "    routeReqInFlight=false;routeAbortCtrl=null;routeCardSticky=true;"
                + "    var msg=timedOut?'Quá thời gian phản hồi từ đầu xe':'Mất kết nối tới đầu xe';"
                + "    tt.style.color='var(--red)';tt.innerText=msg;"
                + "    var lh=document.getElementById('linkHint');"
                + "    if((source==='link'&&linkSeqSnap===linkReqSeq)||(lh&&lh.innerText==='Đang gửi lên xe...'))setLinkHint(msg,'var(--red)');"
                + "  });"
                + "}"
                + "function selectRoute(idx){"
                + "  fetchJsonWithTimeout('/api/route/select',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({index:idx})},12000,function(d){renderRouteResp(d,'select',linkReqSeq);},function(){});"
                + "}"
                + "function renderRouteResp(d,source,linkSeqSnap){"
                + "  var sl=document.getElementById('stepsList'),box=document.getElementById('routeChoicesBox'),tt=document.getElementById('routeTurnTxt'),card=document.getElementById('activeRouteCard');"
                + "  var lh=document.getElementById('linkHint'),isLinkSrc=((source==='link'&&linkSeqSnap===linkReqSeq)||(lh&&lh.innerText==='Đang gửi lên xe...'));"
                + "  if(!d||!d.ok){"
                + "    routeCardSticky=true;"
                + "    var errMsg=(d&&d.error)?d.error:'Không tính được đường';"
                + "    tt.style.color='var(--red)';tt.innerText=errMsg;"
                + "    if(isLinkSrc)setLinkHint(errMsg,'var(--red)');"
                + "    return;"
                + "  }"
                + "  routeCardSticky=false;"
                + "  document.getElementById('routeDestTitle').innerText='Đích: '+(d.dest||'');"
                + "  document.getElementById('routeSumTxt').innerText=d.summary||'';"
                + "  var rts=d.routes||[],bh='';"
                + "  if(rts.length>1){"
                + "    for(var j=0;j<rts.length;j++){var rt=rts[j];var act=rt.active;"
                + "      bh+='<button class=\"route-pill'+(act?' on':'')+'\" onclick=\"selectRoute('+rt.index+')\">'"
                + "        +(act?'✓ ':'')+'Tuyến '+(rt.index+1)+': '+esc(rt.summary)+(rt.roads?' ('+esc(rt.roads)+')':'')+'</button>';"
                + "    }"
                + "  }"
                + "  box.innerHTML=bh;"
                + "  var sts=d.steps||[],h='';for(var i=0;i<sts.length;i++){var s=sts[i];"
                + "    h+='<div class=\"ios-row\" style=\"cursor:default\"><div class=\"row-body\"><div class=\"row-title\">'+esc(s.arrow+' '+s.text)+'</div><div class=\"row-sub\">'+esc(s.dist)+'</div></div></div>';"
                + "  }sl.innerHTML=h;"
                + "  tt.style.color='var(--blue)';"
                + "  tt.innerText=(sts.length?(sts[0].arrow+' '+sts[0].text):'Đã gửi lộ trình lên xe');"
                + "  if(isLinkSrc)setLinkHint('Đã gửi lên xe: '+(d.dest||'Thành công'),'var(--green)');"
                + "  try{if(card&&card.scrollIntoView)card.scrollIntoView({behavior:'smooth',block:'nearest'});}catch(e){try{card.scrollIntoView(false);}catch(e2){}}"
                + "  refresh();"
                + "}"
                + "function clearRoute(){routeCardSticky=false;routeReqInFlight=false;fetch('/api/route/clear',{method:'POST'}).then(function(){document.getElementById('activeRouteCard').style.display='none';refresh();});}"
                + "function refresh(){"
                + "  fetch('/api/status').then(function(r){return r.json();}).then(function(s){"
                + "    document.getElementById('nowTitle').innerText=s.title||'CarPlay — Sẵn sàng';"
                + "    document.getElementById('nowStateSub').innerText=(s.playing?'Đang phát trên đầu xe':'Tạm dừng')+(s.bgAudio?' • Chạy nền':'');"
                + "    var sp=(s.speedKmh||0);document.getElementById('spd').innerText=sp+' km/h';document.getElementById('ccSpd').innerText=sp;"
                + "    var v=(s.volume||0);document.getElementById('vol').innerText=v;document.getElementById('ccVolTxt').innerText=v+'%';"
                + "    var isPlay=!!s.playing;if(lastPlayState!==isPlay){lastPlayState=isPlay;document.getElementById('btnToggle').innerHTML=isPlay?SVG_PAUSE:SVG_PLAY;}"
                + "    var bgOn=!!s.bgAudio;"
                + "    var bga=document.getElementById('btnBgAudio');bga.innerText='Nền: '+(bgOn?'BẬT':'TẮT');bga.className='q-pill'+(bgOn?' on':'');"
                + "    var sw=document.getElementById('swBgAudio');if(sw)sw.className='ios-switch'+(bgOn?' on':'');"
                + "    curDurMs=s.durationMs||0;document.getElementById('durT').innerText=fmt(curDurMs);"
                + "    if(!isSeeking&&Date.now()>seekLockUntil){"
                + "      var pos=s.positionMs||0;document.getElementById('curT').innerText=fmt(pos);"
                + "      var perm=(curDurMs>0)?Math.min(1000,Math.floor(pos*1000/curDurMs)):0;"
                + "      var sb=document.getElementById('seekBar');if(sb){sb.value=perm;paintSeek(perm/10);}"
                + "    }"
                + "    var gl=!!s.gpsLocked;"
                + "    document.getElementById('gpsDotTop').style.background=gl?'var(--green)':'var(--orange)';"
                + "    document.getElementById('gpsTopTxt').innerText=gl?'GPS OK':'Chờ GPS';"
                + "    var g=document.getElementById('gpsInfo');g.innerText=gl?'Đã khóa tín hiệu':'Đang dò vị trí xe';g.style.color=gl?'var(--green)':'var(--orange)';"
                + "    document.getElementById('ccRouteBadge').innerText=s.routeActive?('Đang tới: '+(s.routeDest||'')):'Chưa có lộ trình';"
                + "    var rc=document.getElementById('activeRouteCard');"
                + "    if(s.routeActive){routeCardSticky=false;rc.style.display='block';document.getElementById('routeDestTitle').innerText='Đích: '+(s.routeDest||'');"
                + "      document.getElementById('routeSumTxt').innerText=s.routeSummary||'';"
                + "      var tt=document.getElementById('routeTurnTxt');tt.style.color='var(--blue)';tt.innerText=(s.routeNextTurn||'')+(s.routeNextDist?' • '+s.routeNextDist:'');}"
                + "    else if(!routeReqInFlight&&!routeCardSticky){rc.style.display='none';}"
                + "  }).catch(function(){});"
                + "}"
                + "function syncTabHash(){var h=location.hash;if(h==='#nav')showTab('nav');else if(h==='#car')showTab('car');else if(h==='#music')showTab('music');}"
                + "window.addEventListener('hashchange',syncTabHash);"
                + "initSeekBar();syncTabHash();refresh();loadYtHistory();loadRoutePresets();setInterval(refresh,1500);setInterval(loadYtHistory,5000);"
                + "</script></body></html>";
    }

    private static String buildYtEmbedHtml(String videoId) {
        return "<!doctype html><html><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no'>"
                + "<style>"
                + "html,body,#player{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden;}"
                + "</style></head><body><div id='player'></div>"
                + "<script>"
                + "var initVid='" + videoId + "';"
                + "var ytPlayer=null;var ytReady=false;var pendingVid='';"
                + "var tag=document.createElement('script');tag.src='https://www.youtube.com/iframe_api';"
                + "document.head.appendChild(tag);"
                + "function onYouTubeIframeAPIReady(){"
                + "  ytPlayer=new YT.Player('player',{"
                + "    width:'100%',height:'100%',videoId:initVid,"
                + "    playerVars:{autoplay:1,playsinline:1,controls:1,rel:0,fs:1,hl:'vi',modestbranding:1,iv_load_policy:3,origin:window.location.origin},"
                + "    events:{"
                + "      onReady:function(e){"
                + "        ytReady=true;"
                + "        if(pendingVid){ytPlayer.loadVideoById(pendingVid);pendingVid='';}"
                + "        else{try{e.target.playVideo();}catch(err){}}"
                + "        var vd=ytPlayer.getVideoData?ytPlayer.getVideoData():{};"
                + "        var dur=ytPlayer.getDuration?ytPlayer.getDuration():0;"
                + "        try{if(window.AndroidYtBridge)window.AndroidYtBridge.onYtReady(String(vd.title||''),Math.round((dur||0)*1000));}catch(err){}"
                + "      },"
                + "      onStateChange:function(e){"
                + "        var cur=ytPlayer.getCurrentTime?ytPlayer.getCurrentTime():0;"
                + "        var dur=ytPlayer.getDuration?ytPlayer.getDuration():0;"
                + "        var vd=ytPlayer.getVideoData?ytPlayer.getVideoData():{};"
                + "        try{if(window.AndroidYtBridge)window.AndroidYtBridge.onYtState(Number(e.data),Math.round(cur*1000),Math.round(dur*1000),String(vd.title||''));}catch(err){}"
                + "      },"
                + "      onPlaybackRateChange:function(e){"
                + "        try{if(window.AndroidYtBridge)window.AndroidYtBridge.onYtRate(String(e.data));}catch(err){}"
                + "      },"
                + "      onError:function(e){"
                + "        try{if(window.AndroidYtBridge)window.AndroidYtBridge.onYtError(Number(e.data));}catch(err){}"
                + "      }"
                + "    }"
                + "  });"
                + "}"
                + "function ytLoad(id){if(!id)return;if(ytReady&&ytPlayer&&ytPlayer.loadVideoById){ytPlayer.loadVideoById(id);}else{pendingVid=id;}}"
                + "function ytToggle(){if(!ytPlayer)return;var st=ytPlayer.getPlayerState();if(st===1){ytPlayer.pauseVideo();}else{ytPlayer.playVideo();}}"
                + "function ytPlay(){if(ytPlayer&&ytPlayer.playVideo)ytPlayer.playVideo();}"
                + "function ytPause(){if(ytPlayer&&ytPlayer.pauseVideo)ytPlayer.pauseVideo();}"
                + "function ytSeekBy(sec){if(!ytPlayer)return;var t=(ytPlayer.getCurrentTime?ytPlayer.getCurrentTime():0)+sec;ytPlayer.seekTo(Math.max(0,t),true);}"
                + "function ytSetRate(r){if(ytPlayer&&ytPlayer.setPlaybackRate)ytPlayer.setPlaybackRate(r);}"
                + "function ytSetQuality(q){if(ytPlayer&&ytPlayer.setPlaybackQuality)ytPlayer.setPlaybackQuality(q);}"
                + "function ytPoll(){if(!ytReady||!ytPlayer)return;try{"
                + "  var st=ytPlayer.getPlayerState?ytPlayer.getPlayerState():-1;"
                + "  var cur=ytPlayer.getCurrentTime?ytPlayer.getCurrentTime():0;"
                + "  var dur=ytPlayer.getDuration?ytPlayer.getDuration():0;"
                + "  var vd=ytPlayer.getVideoData?ytPlayer.getVideoData():{};"
                + "  if(window.AndroidYtBridge)window.AndroidYtBridge.onYtState(Number(st),Math.round(cur*1000),Math.round(dur*1000),String(vd.title||''));"
                + "}catch(e){}}"
                + "setInterval(ytPoll,1000);"
                + "</script></body></html>";
    }
}
