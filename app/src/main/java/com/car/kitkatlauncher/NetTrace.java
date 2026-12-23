package com.car.kitkatlauncher;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * Nhật ký ngắn trong bộ nhớ về các bước gọi YouTube và các lần giao diện bị khựng. Trên xe không cắm được máy
 * tính để đọc log, nên bảng "Chẩn đoán" hiện nhật ký này: chụp một ảnh là biết hỏng ở bước nào.
 */
final class NetTrace {

    private static final int MAX_LINES = 60;
    private static final ArrayDeque<Entry> LINES = new ArrayDeque<>(MAX_LINES);

    private static final class Entry {
        final long atMs = System.currentTimeMillis();
        final String text;

        Entry(String text) {
            this.text = text;
        }
    }

    private NetTrace() {
    }

    static void add(String text) {
        synchronized (LINES) {
            if (LINES.size() >= MAX_LINES) LINES.removeFirst();
            LINES.addLast(new Entry(text));
        }
    }

    /** Các dòng mới nhất, mới nhất đứng đầu. */
    static List<String> latest(int count) {
        SimpleDateFormat time = new SimpleDateFormat("HH:mm:ss", Locale.US);
        List<String> out = new ArrayList<>();
        synchronized (LINES) {
            Iterator<Entry> newestFirst = LINES.descendingIterator();
            while (newestFirst.hasNext() && out.size() < count) {
                Entry e = newestFirst.next();
                out.add(time.format(new Date(e.atMs)) + " " + e.text);
            }
        }
        return out;
    }

    static void clear() {
        synchronized (LINES) {
            LINES.clear();
        }
    }
}
