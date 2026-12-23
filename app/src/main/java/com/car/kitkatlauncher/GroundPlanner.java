package com.car.kitkatlauncher;

/**
 * Quyết định khi nào phải vẽ lại bức nền bản đồ ({@link MapScene}). Mỗi lần vẽ làm đầu xe bận hơn 100 ms, nên chỉ vẽ khi
 * người lái thấy khác: sắp hở mép, phóng to thu nhỏ nhiều, có dữ liệu mới, hoặc bản đồ vừa đứng yên và cần nét lại.
 *
 * Java thuần nên unit test mô phỏng được cả chuyến đi và đếm số lần vẽ.
 */
final class GroundPlanner {

    static final int SIZE = 0;
    static final int EDGE = 1;
    static final int ZOOM = 2;
    static final int CONTENT = 3;
    static final int TRAIL = 4;
    static final int SETTLE = 5;
    static final int RETRY = 6;
    /** Vì sao phải vẽ lại, để hiện trong bảng đo máy. */
    static final String[] REASONS = {"đổi cỡ", "sắp hở mép", "phóng to nhỏ", "dữ liệu mới", "đường đã qua", "làm nét", "thiếu ô"};
    static final long NEVER = Long.MAX_VALUE;
    /** Bản đồ đổi độ phóng nhanh dần đều với hằng số thời gian này. */
    static final double ZOOM_EASE_MS = 260.0;

    /** Lúc mới mở, ô ảnh về dồn dập từng ô một: gom lại, đừng vẽ theo từng ô. */
    private static final long CONTENT_GAP_MS = 140L;
    private static final long TRAIL_GAP_MS = 1_500L;
    /** Xe đang chạy hay khựng một nhịp giữa hai lần có GPS; đứng hẳn mới đáng vẽ lại cho nét. */
    private static final long SETTLE_FOLLOWING_MS = 700L;
    private static final long SETTLE_TOUCHED_MS = 90L;
    private static final long RETRY_MISSING_TILES_MS = 3_000L;
    private static final float SHARP_ZOOM_RANGE = 0.3f;
    private static final int MAX_MARGIN_PX = 140;

    /** Lý do của lần hẹn gần nhất. */
    int reason;

    private long requestedMs;
    private long finishedMs;
    private long costMs = 60L;
    private long lastMoveMs;
    private int retries;
    private float lastSpare;
    private long lastSpareMs;
    /** Mép thừa đang bị ăn mất bao nhiêu điểm ảnh mỗi mili giây. */
    private float eatenPerMs;
    private final double[] world = new double[2];
    private final float[] point = new float[2];

    /**
     * Bức nền rộng hơn màn hình chừng này về mỗi phía. Xe rẽ thì hai bên hở trước nên bề ngang cần rộng hơn; rộng quá
     * nữa thì mỗi lần vẽ lại lâu hơn mà chẳng bớt được mấy lần (GroundPlannerTest đếm giúp).
     */
    static int marginX(int width) {
        return Math.max(40, Math.min(MAX_MARGIN_PX, Math.round(width * 0.20f)));
    }

    static int marginY(int height) {
        return Math.max(40, Math.min(MAX_MARGIN_PX, Math.round(height * 0.16f)));
    }

    /**
     * @param shown       góc nhìn đang hiện
     * @param moving      xe đang trôi, đang phóng, hoặc ngón tay đang kéo
     * @param byHand      người lái tự kéo bản đồ (không bám theo xe)
     * @param trailBehind xe đã qua thêm một đoạn mà phần đường đã qua chưa được tô nhạt
     * @param redrawAll   không kéo giãn bức nền: cứ nhìn khác đi là vẽ lại
     * @return lúc phải bắt đầu vẽ, hoặc {@link #NEVER}
     */
    long due(MapScene scene, MapProjection shown, int width, int height, long contentVersion,
             boolean moving, boolean byHand, boolean trailBehind, boolean redrawAll, long now) {
        long soon = finishedMs + costMs / 3L; // chừa cho các luồng khác một chút CPU
        if (moving) lastMoveMs = now;
        if (scene == null || scene.request.width != width || scene.request.height != height) {
            reason = SIZE;
            return soon;
        }
        MapScene.Request q = scene.request;
        boolean differs = !q.view.looksLike(shown);
        if (differs && Math.abs(q.view.zoom - shown.zoom) > SHARP_ZOOM_RANGE) {
            reason = ZOOM;
            return soon;
        }
        if (differs && (redrawAll || runsOut(scene, shown, width, height, now))) {
            reason = EDGE;
            return soon;
        }
        long calm = finishedMs + costMs;
        long best = NEVER;
        if (q.contentVersion != contentVersion) {
            best = Math.max(requestedMs + CONTENT_GAP_MS, calm);
            reason = CONTENT;
        }
        if (trailBehind) best = earlier(best, Math.max(requestedMs + TRAIL_GAP_MS, calm), TRAIL);
        if (differs || q.moving) {
            best = earlier(best, Math.max(lastMoveMs + (byHand ? SETTLE_TOUCHED_MS : SETTLE_FOLLOWING_MS), calm), SETTLE);
        }
        if (scene.missingInView) {
            best = earlier(best, finishedMs + (RETRY_MISSING_TILES_MS << Math.max(0, Math.min(3, retries - 1))), RETRY);
        }
        return best;
    }

    private long earlier(long best, long candidate, int why) {
        if (candidate >= best) return best;
        reason = why;
        return candidate;
    }

    /** Mép thừa còn lại chỉ vừa đủ cho tới lúc vẽ xong bức mới. */
    private boolean runsOut(MapScene scene, MapProjection shown, int width, int height, long now) {
        float spare = scene.spareEdge(shown, width, height, world, point);
        if (lastSpareMs > 0L && now > lastSpareMs) {
            float perMs = Math.max(0f, (lastSpare - spare) / (now - lastSpareMs));
            eatenPerMs = Math.max(perMs, eatenPerMs * 0.8f); // nhanh lên thì theo ngay, chậm lại thì từ từ
        }
        lastSpare = spare;
        lastSpareMs = now;
        float margin = Math.min(scene.request.marginX, scene.request.marginY);
        float needed = eatenPerMs * (costMs + 110L) * 1.2f;
        return spare < Math.max(margin * 0.1f, Math.min(margin * 0.6f, needed));
    }

    void started(long now) {
        requestedMs = now;
    }

    /** @param scene bức nền mới, hoặc null nếu lần vẽ này hỏng */
    void finished(MapScene scene, long tookMs, long now) {
        costMs = Math.min(400L, tookMs);
        finishedMs = scene != null ? now : now + 1_000L; // hỏng thì nghỉ một nhịp, đừng thử lại liên tục
        lastSpareMs = 0L;
        if (scene != null) retries = scene.missingInView ? retries + 1 : 0;
    }

    /**
     * Bản đồ đang tự phóng to hoặc thu nhỏ: vẽ sẵn cho độ phóng sắp tới. Phóng to thì chỉ đi trước một chút, vì bức nền
     * phóng to hơn màn hình sẽ hở mép; thu nhỏ thì bức nền rộng hơn màn hình nên đi trước xa hơn được.
     */
    static float zoomToDraw(float zoom, float target, long aheadMs) {
        float then = zoom + (target - zoom) * (1f - (float) Math.exp(-aheadMs / ZOOM_EASE_MS));
        return target > zoom ? Math.min(target, then + 0.2f) : Math.max(target, then - 0.6f);
    }

    /** Tự thu nhỏ thì chỉ thu tới mức bức nền đang có còn phủ gần kín màn hình; phần còn lại chờ bức kế tiếp. */
    static float holdZoom(float zoom, MapScene scene) {
        return scene != null ? Math.max(zoom, scene.request.view.zoom - 0.22f) : zoom;
    }

    /** Lần vẽ kế tiếp dự kiến hiện ra sau chừng này. */
    long untilVisible() {
        return costMs + 60L;
    }
}
