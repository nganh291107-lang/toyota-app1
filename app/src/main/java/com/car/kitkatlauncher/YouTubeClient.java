package com.car.kitkatlauncher;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Một ứng dụng chính thức của YouTube mà app đóng vai khi xin link nhạc. YouTube siết luật với từng ứng dụng vào những
 * lúc khác nhau, nên giữ sẵn vài vai độc lập: vai này bị siết thì còn vai khác.
 *
 * Đo ngày 23/12/2026 với 30 bài (nhạc trẻ, bolero, thiếu nhi, kinh Phật, truyện đêm khuya): ANDROID 30, IOS 30,
 * VISIONOS 25 vì YouTube không cho ứng dụng này mở nhạc dành cho trẻ em.
 */
final class YouTubeClient {

    /**
     * Tham số đi kèm yêu cầu của ANDROID và IOS. Thiếu nó thì YouTube vẫn đưa link nhưng chỉ cho tải khoảng 1 MB đầu,
     * tức là nghe được chừng một phút.
     */
    private static final String FULL_LENGTH = "2AMB";

    static final YouTubeClient ANDROID = new YouTubeClient("ANDROID", 3, "21.50.524",
            "com.google.android.youtube/%s (Linux; U; Android 11) gzip", FULL_LENGTH, false,
            "androidSdkVersion", 30, "osName", "Android", "osVersion", "11");

    static final YouTubeClient IOS = new YouTubeClient("IOS", 5, "21.51.1",
            "com.google.ios.youtube/%s (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)", FULL_LENGTH, false,
            "deviceMake", "Apple", "deviceModel", "iPhone16,2", "osName", "iPhone", "osVersion", "18.3.2.22D82");

    static final YouTubeClient VISIONOS = new YouTubeClient("VISIONOS", 101, "1.04",
            "com.google.visionos.youtube/%s(RealityDevice17,1; U; CPU visionOS 26_6_0 like Mac OS X; VN)", "", true,
            "deviceMake", "Apple", "deviceModel", "RealityDevice17,1", "osName", "visionOS",
            "osVersion", "26.6.0.23O770");

    final String name;
    /** Số hiệu của ứng dụng trong giao thức của YouTube. */
    final int id;
    final String version;
    final String userAgent;
    /** Rỗng nếu không cần gửi. */
    final String params;
    /** Phải xin "mã khách" trước, xem {@link VisitorMemory}. */
    final boolean needsVisitor;
    private final String userAgentPattern;
    private final Object[] device;

    /** @param device các cặp tên, giá trị mô tả thiết bị */
    private YouTubeClient(String name, int id, String version, String userAgentPattern, String params,
            boolean needsVisitor, Object... device) {
        this.name = name;
        this.id = id;
        this.version = version;
        this.userAgentPattern = userAgentPattern;
        this.userAgent = userAgentPattern.replace("%s", version);
        this.params = params;
        this.needsVisitor = needsVisitor;
        this.device = device;
    }

    YouTubeClient withVersion(String newer) {
        return new YouTubeClient(name, id, newer, userAgentPattern, params, needsVisitor, device);
    }

    /** @param visitor mã khách, hoặc null */
    JSONObject context(String visitor) throws JSONException {
        JSONObject client = new JSONObject()
                .put("clientName", name)
                .put("clientVersion", version)
                .put("hl", "vi")
                .put("gl", "VN");
        for (int i = 0; i < device.length; i += 2) client.put((String) device[i], device[i + 1]);
        if (visitor != null && !visitor.isEmpty()) client.put("visitorData", visitor);
        return new JSONObject().put("client", client);
    }

    String deviceField(String key) {
        for (int i = 0; i < device.length; i += 2) {
            if (key.equals(device[i])) return String.valueOf(device[i + 1]);
        }
        return "";
    }
}
