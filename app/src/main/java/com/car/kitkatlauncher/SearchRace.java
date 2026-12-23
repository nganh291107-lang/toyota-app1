package com.car.kitkatlauncher;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Cho nhiều nguồn tìm đường (hoặc tìm địa điểm) chạy cùng lúc. Nguồn nào có kết quả trước thì báo trước để người lái xem
 * ngay, nguồn chậm hơn bổ sung sau. Trước đây phải chờ đủ mọi máy chủ trả lời, nên một máy chủ chậm là cả màn hình đứng đợi.
 */
final class SearchRace<T> {

    /** Nơi một nguồn đưa kết quả ra, có thể nhiều lần. */
    interface Sink<T> {
        void add(List<T> results);

        /** @return false khi không còn ai chờ, nên dừng sớm */
        boolean isWanted();
    }

    interface Source<T> {
        void find(Sink<T> out) throws Exception;
    }

    interface Listener<T> {
        /**
         * @param all      mọi kết quả tới lúc này, theo thứ tự tìm thấy
         * @param finished không còn nguồn nào đang chạy
         * @return false nếu đã đủ, không cần tìm thêm
         */
        boolean onFound(List<T> all, boolean finished);
    }

    interface Need<T> {
        boolean isNeeded(List<T> found);
    }

    private static final int PRIMARY = 0;
    /** Chỉ chạy khi quá lâu mà chưa có gì, hoặc các nguồn chính đều hỏng. Nguồn chính có kết quả là thôi nguồn này. */
    private static final int BACKUP = 1;
    /** Chỉ chạy sau khi nguồn chính đã xong và có kết quả, từng nguồn một, để có thêm lựa chọn. */
    private static final int EXTRA = 2;

    private static final class Entry<T> {
        final int kind;
        final long delayMs;
        final Need<T> need;
        final Source<T> source;

        Entry(int kind, long delayMs, Need<T> need, Source<T> source) {
            this.kind = kind;
            this.delayMs = delayMs;
            this.need = need;
            this.source = source;
        }
    }

    private static final class Event<T> {
        final boolean fromBackup;
        final List<T> results;
        final boolean sourceDone;
        final Exception error;

        Event(boolean fromBackup, List<T> results, boolean sourceDone, Exception error) {
            this.fromBackup = fromBackup;
            this.results = results;
            this.sourceDone = sourceDone;
            this.error = error;
        }
    }

    private final Executor executor;
    private final long graceMs;
    private final List<Entry<T>> waiting = new ArrayList<>();
    private final LinkedBlockingQueue<Event<T>> events = new LinkedBlockingQueue<>();
    private volatile boolean stopped = false;
    private volatile boolean primaryFound = false;
    private Exception firstError;

    /** @param graceMs có kết quả đầu tiên rồi thì chờ thêm chừng này, để nguồn khác kịp về và xếp hạng chung */
    SearchRace(Executor executor, long graceMs) {
        this.executor = executor;
        this.graceMs = graceMs;
    }

    SearchRace<T> primary(Source<T> source) {
        waiting.add(new Entry<>(PRIMARY, 0L, null, source));
        return this;
    }

    SearchRace<T> backup(long afterMs, Source<T> source) {
        waiting.add(new Entry<>(BACKUP, afterMs, null, source));
        return this;
    }

    SearchRace<T> extra(Need<T> need, Source<T> source) {
        waiting.add(new Entry<>(EXTRA, 0L, need, source));
        return this;
    }

    /** Dừng từ luồng khác; {@link #run} trả về ngay. */
    void cancel() {
        stopped = true;
        events.offer(new Event<T>(false, null, false, null));
    }

    Exception firstError() {
        return firstError;
    }

    /** Chạy tới khi mọi nguồn xong, người nghe bảo đủ, hoặc bị {@link #cancel}. */
    List<T> run(Listener<T> listener) throws InterruptedException {
        List<T> found = new ArrayList<>();
        try {
            search(found, listener);
        } finally {
            stopped = true;
        }
        return found;
    }

    private void search(List<T> found, Listener<T> listener) throws InterruptedException {
        long startedAt = now();
        long firstFoundAt = 0L;
        int active = 0;
        int activeBackups = 0;
        int reported = 0;
        boolean extrasRunning = false;
        for (Iterator<Entry<T>> it = waiting.iterator(); it.hasNext(); ) {
            Entry<T> entry = it.next();
            if (entry.kind != PRIMARY) continue;
            it.remove();
            active++;
            launch(entry.source, false);
        }

        while (!stopped) {
            long elapsed = now() - startedAt;
            long nextBackupMs = Long.MAX_VALUE;
            for (Entry<T> entry : waiting) {
                if (entry.kind == BACKUP) nextBackupMs = Math.min(nextBackupMs, entry.delayMs);
            }
            boolean allFailed = active + activeBackups == 0 && found.isEmpty();
            for (Iterator<Entry<T>> it = waiting.iterator(); it.hasNext(); ) {
                Entry<T> entry = it.next();
                if (entry.kind == BACKUP) {
                    if (!found.isEmpty()) {
                        it.remove();
                        continue;
                    }
                    boolean itsTurn = allFailed && entry.delayMs == nextBackupMs;
                    if (!itsTurn && elapsed < entry.delayMs) continue;
                    activeBackups++;
                } else {
                    if (active + activeBackups > 0) continue;
                    if (!primaryFound || !entry.need.isNeeded(found)) {
                        it.remove();
                        continue;
                    }
                    active++;
                    extrasRunning = true;
                }
                it.remove();
                launch(entry.source, entry.kind == BACKUP);
            }

            boolean finished = active + activeBackups == 0;
            if (found.size() > reported) {
                boolean waitedEnough = reported > 0 || extrasRunning || now() - firstFoundAt >= graceMs;
                if (finished || waitedEnough) {
                    reported = found.size();
                    if (!listener.onFound(new ArrayList<>(found), finished) || finished) return;
                    continue; // người nghe có thể mất một lúc, tính lại thời gian
                }
            } else if (finished) {
                if (reported > 0) listener.onFound(new ArrayList<>(found), true);
                return;
            }

            long waitMs = 60_000L;
            if (found.size() > reported) waitMs = Math.max(1L, graceMs - (now() - firstFoundAt));
            for (Entry<T> entry : waiting) {
                if (entry.kind == BACKUP) waitMs = Math.min(waitMs, Math.max(1L, entry.delayMs - (now() - startedAt)));
            }
            for (Event<T> event = events.poll(waitMs, TimeUnit.MILLISECONDS); event != null; event = events.poll()) {
                if (event.fromBackup && primaryFound) continue;
                if (event.results != null && !event.results.isEmpty()) {
                    if (found.isEmpty()) firstFoundAt = now();
                    found.addAll(event.results);
                    if (!event.fromBackup) {
                        primaryFound = true;
                        activeBackups = 0;
                    }
                }
                if (event.error != null && firstError == null) firstError = event.error;
                if (event.sourceDone) {
                    if (event.fromBackup) activeBackups--;
                    else active--;
                }
            }
        }
    }

    private void launch(final Source<T> source, final boolean backup) {
        executor.execute(() -> {
            Exception error = null;
            try {
                source.find(new Sink<T>() {
                    @Override
                    public void add(List<T> results) {
                        events.offer(new Event<>(backup, results, false, null));
                    }

                    @Override
                    public boolean isWanted() {
                        return !stopped && !(backup && primaryFound);
                    }
                });
            } catch (Exception e) {
                error = e;
            } catch (Throwable fatal) { // hết RAM giữa chừng: coi như nguồn này không có kết quả
                error = new Exception("Máy thiếu bộ nhớ", fatal);
            }
            events.offer(new Event<T>(backup, null, true, error));
        });
    }

    private static long now() {
        return System.nanoTime() / 1_000_000L;
    }
}
