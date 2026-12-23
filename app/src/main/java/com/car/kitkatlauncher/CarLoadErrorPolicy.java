package com.car.kitkatlauncher;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.upstream.DefaultLoadErrorHandlingPolicy;
import com.google.android.exoplayer2.upstream.HttpDataSource;

/**
 * Cách ExoPlayer xử lý lỗi tải nhạc khi xe chạy qua chỗ sóng yếu: tự tải lại nhiều lần trong lúc bộ đệm vẫn
 * đang phát, nhưng bỏ ngay khi link bị từ chối vì tải lại link đó cũng vô ích.
 */
final class CarLoadErrorPolicy extends DefaultLoadErrorHandlingPolicy {

    /** Tính cả thời gian chờ giữa các lần thì khoảng 25 giây rồi mới báo lỗi. */
    private static final int MIN_RETRY_COUNT = 7;

    CarLoadErrorPolicy() {
        super(MIN_RETRY_COUNT);
    }

    @Override
    public long getRetryDelayMsFor(LoadErrorInfo loadErrorInfo) {
        if (loadErrorInfo.exception instanceof HttpDataSource.InvalidResponseCodeException
                && isLinkRejected(((HttpDataSource.InvalidResponseCodeException) loadErrorInfo.exception).responseCode)) {
            return C.TIME_UNSET;
        }
        if (super.getRetryDelayMsFor(loadErrorInfo) == C.TIME_UNSET) {
            return C.TIME_UNSET;
        }
        return retryDelayMs(loadErrorInfo.errorCount);
    }

    static boolean isLinkRejected(int httpCode) {
        return httpCode == 403 || httpCode == 404 || httpCode == 410 || httpCode == 416;
    }

    static long retryDelayMs(int errorCount) {
        return Math.min(5_000L, 500L << Math.max(0, Math.min(4, errorCount - 1)));
    }
}
