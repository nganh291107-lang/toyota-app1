package com.car.kitkatlauncher;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;

/**
 * Chọn luồng nhẹ nhất để nghe một buổi phát trực tiếp. Danh sách tổng của YouTube liệt kê nhiều cỡ hình; chỉ cần tiếng
 * nên lấy cỡ nhỏ nhất có kèm tiếng, nếu tiếng nằm riêng thì lấy đúng luồng tiếng.
 */
final class LivePlaylist {

    private static final Pattern BANDWIDTH = Pattern.compile("[:,]BANDWIDTH=(\\d+)");
    private static final Pattern URI = Pattern.compile("[:,]URI=\"([^\"]+)\"");

    private LivePlaylist() {
    }

    /** @return địa chỉ danh sách nên phát; chính masterUrl nếu đó đã là danh sách của một luồng */
    static String lightestWithSound(String master, String masterUrl) {
        String mixed = null;
        long mixedBandwidth = Long.MAX_VALUE;
        String soundOnly = null;
        String[] lines = master.split("\r?\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.startsWith("#EXT-X-MEDIA:") && line.contains("TYPE=AUDIO")) {
                Matcher uri = URI.matcher(line);
                if (uri.find()) soundOnly = uri.group(1); // luồng ghi sau có chất lượng cao hơn
            } else if (line.startsWith("#EXT-X-STREAM-INF:") && !line.contains(",AUDIO=") && i + 1 < lines.length) {
                Matcher bandwidth = BANDWIDTH.matcher(line);
                long bits = bandwidth.find() ? Long.parseLong(bandwidth.group(1)) : Long.MAX_VALUE - 1L;
                if (bits < mixedBandwidth) {
                    mixedBandwidth = bits;
                    mixed = lines[i + 1].trim();
                }
            }
        }
        String chosen = mixed != null ? mixed : soundOnly;
        if (chosen == null) return masterUrl;
        HttpUrl base = HttpUrl.parse(masterUrl);
        HttpUrl full = base != null ? base.resolve(chosen) : null;
        return full != null ? full.toString() : masterUrl;
    }
}
