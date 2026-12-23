package com.car.kitkatlauncher;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure helper for CarPlay App Grid icon sizing and persistent custom position ordering.
 */
public final class AppGridOrderHelper {

    public static final String KEY_GRID_ORDER = "carplay_grid_tile_order_v1";
    public static final String KEY_GRID_ICON_DP = "carplay_grid_icon_dp_v1";

    public static final int DEFAULT_GRID_ICON_DP = 80;
    public static final int MIN_GRID_ICON_DP = 58;
    public static final int MAX_GRID_ICON_DP = 104;

    public interface KeyedItem {
        String getGridKey();
    }

    private AppGridOrderHelper() {
    }

    public static int clampGridIconDp(int dp) {
        return Math.max(MIN_GRID_ICON_DP, Math.min(MAX_GRID_ICON_DP, dp));
    }

    /**
     * Computes a crisp icon size in dp that honors preferredDp while ensuring both rows + labels
     * fit comfortably inside the available grid stage without clipping on small 480p screens.
     */
    public static int computeEffectiveGridIconDp(
            int preferredDp, int stageHeightPx, float density, int rows) {
        int clamped = clampGridIconDp(preferredDp);
        if (stageHeightPx <= 0 || density <= 0f || rows <= 0) {
            return clamped;
        }
        float stageHeightDp = stageHeightPx / density;
        float perRowDp = stageHeightDp / rows;
        // Reserve ~40dp per row for top/bottom cell padding + 1-line bold label + spacing
        int maxSafeForRow = Math.max(44, Math.round(perRowDp - 42f));
        return Math.min(clamped, maxSafeForRow);
    }

    public static float computeLabelTextSp(int iconDp) {
        if (iconDp >= 90) return 14.5f;
        if (iconDp >= 74) return 13.5f;
        return 12.2f;
    }

    public static List<String> parseOrderKeys(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) return out;
        String[] parts = raw.split("\\|");
        for (String p : parts) {
            String key = p != null ? p.trim() : "";
            if (!key.isEmpty() && !out.contains(key)) {
                out.add(key);
            }
        }
        return out;
    }

    public static String serializeOrderKeys(List<String> keys) {
        if (keys == null || keys.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String k : keys) {
            if (k == null || k.trim().isEmpty()) continue;
            if (sb.length() > 0) sb.append('|');
            sb.append(k.trim());
        }
        return sb.toString();
    }

    public static <T extends KeyedItem> List<T> applySavedOrder(
            List<T> builtItems, List<String> savedKeys) {
        List<T> result = new ArrayList<>();
        if (builtItems == null || builtItems.isEmpty()) return result;
        if (savedKeys == null || savedKeys.isEmpty()) {
            result.addAll(builtItems);
            return result;
        }

        Map<String, T> byKey = new LinkedHashMap<>();
        List<T> keyless = new ArrayList<>();
        for (T item : builtItems) {
            if (item == null) continue;
            String k = item.getGridKey();
            if (k == null || k.isEmpty()) {
                keyless.add(item);
            } else if (!byKey.containsKey(k)) {
                byKey.put(k, item);
            } else {
                keyless.add(item);
            }
        }

        for (String savedKey : savedKeys) {
            T match = byKey.remove(savedKey);
            if (match != null) {
                result.add(match);
            }
        }
        result.addAll(byKey.values());
        result.addAll(keyless);
        return result;
    }

    public static <T> boolean swapPositions(List<T> items, int idxA, int idxB) {
        if (items == null || idxA == idxB) return false;
        if (idxA < 0 || idxA >= items.size() || idxB < 0 || idxB >= items.size()) return false;
        T tmp = items.get(idxA);
        items.set(idxA, items.get(idxB));
        items.set(idxB, tmp);
        return true;
    }

    public static <T> int moveByOffset(List<T> items, int idx, int delta) {
        if (items == null || idx < 0 || idx >= items.size()) return -1;
        int target = Math.max(0, Math.min(items.size() - 1, idx + delta));
        if (target == idx) return -1;
        T moved = items.remove(idx);
        items.add(target, moved);
        return target;
    }
}
