package com.car.kitkatlauncher;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Số phiên bản mới nhất của ứng dụng YouTube, hỏi App Store của Apple.
 *
 * YouTube ngừng trả lời các phiên bản cũ hơn khoảng hai năm (đo ngày 23/12/2026: bản 19 bị từ chối, từ bản 20 trở lên
 * vẫn được). Khi bị chê quá cũ, app hỏi số mới nhất rồi dùng số đó, nên không phải cài lại app chỉ vì lý do này.
 */
final class NewestAppVersion {

    interface Store {
        /** @return số phiên bản đã lưu, hoặc null */
        String load();

        void save(String version);
    }

    interface Source {
        /** @return nội dung trang tra cứu của App Store */
        String read() throws Exception;
    }

    static final String LOOKUP_URL = "https://itunes.apple.com/lookup?bundleId=com.google.ios.youtube";
    static final long ASK_AGAIN_AFTER_MS = 6L * 60L * 60_000L;
    private static final Pattern PLAUSIBLE = Pattern.compile("(\\d{2})\\.(\\d{2})\\.(\\d{1,3})");

    private final Store store;
    private final Source source;
    private String known;
    private boolean asked;
    private long askedAtMs;

    NewestAppVersion(Store store, Source source) {
        this.store = store;
        this.source = source;
    }

    /** @return số lấy được từ App Store nếu mới hơn số ghi sẵn trong app, ngược lại là chính số ghi sẵn */
    synchronized String newerThan(String builtIn) {
        if (known == null) {
            String saved = store.load();
            known = saved != null ? saved : "";
        }
        return rank(known) > rank(builtIn) ? known : builtIn;
    }

    /** @return true nếu vừa có số mới hơn số đang dùng */
    synchronized boolean refresh(long nowMs) {
        if (asked && nowMs - askedAtMs < ASK_AGAIN_AFTER_MS) return false;
        asked = true;
        askedAtMs = nowMs;
        String fresh;
        try {
            fresh = read(source.read());
        } catch (Exception unreachable) {
            NetTrace.add("Chưa hỏi được phiên bản YouTube mới: " + AudioErrorText.describe(unreachable));
            return false;
        }
        if (rank(fresh) <= rank(newerThan(YouTubeClient.IOS.version))) return false;
        NetTrace.add("YouTube đã có bản " + fresh);
        known = fresh;
        store.save(fresh);
        return true;
    }

    /** @return "" nếu không đọc được số phiên bản đúng dạng */
    static String read(String json) throws JSONException {
        JSONArray results = new JSONObject(json).optJSONArray("results");
        JSONObject app = results != null ? results.optJSONObject(0) : null;
        String version = app != null ? app.optString("version", "") : "";
        return PLAUSIBLE.matcher(version).matches() ? version : "";
    }

    /** Đổi "21.51.1" thành số để so sánh; 0 nếu không đúng dạng. */
    private static long rank(String version) {
        Matcher m = PLAUSIBLE.matcher(version);
        return m.matches()
                ? Long.parseLong(m.group(1)) * 100_000L + Long.parseLong(m.group(2)) * 1_000L + Long.parseLong(m.group(3))
                : 0L;
    }
}
