package com.car.kitkatlauncher;

import android.os.Process;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Luồng nền có tên và mức ưu tiên rõ ràng. Đầu xe chỉ có 4 nhân yếu: nếu việc nền chạy ngang hàng với giao diện
 * thì lúc nhiều việc cùng chạy, bấm nút sẽ phải chờ.
 */
final class CarThreads {

    /** Người lái đang chờ kết quả (bài vừa bấm, lộ trình vừa tìm): chỉ nhường giao diện. */
    static final int WAITED_FOR = 4;
    /** Có thì tốt, chậm vài giây cũng được: danh sách gợi ý, ảnh bìa, tải nhạc về USB. */
    static final int CAN_WAIT = 8;
    /**
     * Không ai chờ: quét USB, lập chỉ mục. Android chỉ cho nhóm này dùng phần CPU còn thừa, nên việc ở mức này không
     * được giữ khóa mà luồng khác cần.
     */
    static final int WHEN_IDLE = Process.THREAD_PRIORITY_BACKGROUND;

    private CarThreads() {
    }

    static Thread start(String name, int priority, Runnable task) {
        Thread t = newThread(name, priority, task);
        t.start();
        return t;
    }

    static ExecutorService pool(String name, int threads, int priority) {
        ThreadFactory factory = task -> newThread(name, priority, task);
        return threads == 1 ? Executors.newSingleThreadExecutor(factory)
                : Executors.newFixedThreadPool(threads, factory);
    }

    /** Thêm luồng khi cần rồi trả lại sau một phút rảnh, dành cho các yêu cầu mạng không được phép đợi nhau. */
    static ExecutorService growingPool(String name, int priority) {
        return Executors.newCachedThreadPool(task -> newThread(name, priority, task));
    }

    /** Việc giao sau cùng được làm trước, dành cho thứ mà yêu cầu cũ mất giá trị rất nhanh như ô bản đồ. */
    static ExecutorService newestFirstPool(String name, int threads, int priority) {
        ThreadPoolExecutor pool = new ThreadPoolExecutor(threads, threads, 30L, TimeUnit.SECONDS,
                new NewestFirstQueue(), task -> newThread(name, priority, task));
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }

    private static final class NewestFirstQueue extends LinkedBlockingDeque<Runnable> {
        private static final long serialVersionUID = 1L;

        @Override
        public boolean offer(Runnable task) {
            return offerFirst(task);
        }
    }

    static Thread newThread(String name, final int priority, final Runnable task) {
        Thread t = new Thread(() -> {
            try {
                Process.setThreadPriority(priority);
            } catch (Throwable notAllowed) {
                // Vài ROM không cho đổi; chạy ở mức thường cũng được.
            }
            task.run();
        }, name);
        t.setDaemon(true);
        return t;
    }
}
