package com.car.kitkatlauncher;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;

/**
 * Ảnh bìa YouTube lưu trên máy: mở lại app là có ảnh ngay, kể cả khi chưa có mạng, và không tốn 4G tải lại.
 * Gọi từ luồng nền. Java thuần để chạy được unit test.
 */
final class ThumbDiskCache {

    /** Mỗi ảnh khoảng 12 KB, tổng cộng chừng 3 MB. */
    static final int MAX_FILES = 240;
    private static final int MAX_IMAGE_BYTES = 200 * 1024;

    private final File dir;

    ThumbDiskCache(File cacheDir) {
        this.dir = new File(cacheDir, "yt_thumbs");
    }

    /** @return nội dung ảnh, hoặc null nếu chưa lưu */
    byte[] read(String videoId) {
        File f = fileFor(videoId);
        long length = f != null ? f.length() : 0L;
        if (length <= 0L || length > MAX_IMAGE_BYTES) return null;
        byte[] out = new byte[(int) length];
        try (FileInputStream in = new FileInputStream(f)) {
            int at = 0;
            while (at < out.length) {
                int n = in.read(out, at, out.length - at);
                if (n < 0) return null;
                at += n;
            }
            return out;
        } catch (IOException e) {
            return null;
        }
    }

    void write(String videoId, byte[] image) {
        File f = fileFor(videoId);
        if (f == null || image == null || image.length == 0 || image.length > MAX_IMAGE_BYTES) return;
        if (!dir.isDirectory() && !dir.mkdirs()) return;
        File tmp = new File(dir, f.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(image);
        } catch (IOException e) {
            delete(tmp);
            return;
        }
        if (!tmp.renameTo(f)) delete(tmp);
    }

    void remove(String videoId) {
        File f = fileFor(videoId);
        if (f != null) delete(f);
    }

    /** Giữ lại các ảnh mới nhất, xóa phần còn lại. */
    void prune() {
        File[] files = dir.listFiles();
        if (files == null || files.length <= MAX_FILES) return;
        // Đọc ngày sửa một lần trước khi sắp xếp: giá trị đổi giữa chừng sẽ làm hỏng việc so sánh.
        long[] times = new long[files.length];
        for (int i = 0; i < files.length; i++) times[i] = files[i].lastModified();
        long[] sorted = times.clone();
        Arrays.sort(sorted);
        long cutoff = sorted[files.length - MAX_FILES];
        for (int i = 0; i < files.length; i++) {
            if (times[i] < cutoff) delete(files[i]);
        }
    }

    private File fileFor(String videoId) {
        if (videoId == null || !videoId.matches("[a-zA-Z0-9_-]{11}")) return null;
        return new File(dir, videoId + ".jpg");
    }

    private static void delete(File f) {
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
