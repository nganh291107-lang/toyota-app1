package com.car.kitkatlauncher;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Vài lần không phát được nhạc gần nhất, ghi ra tệp nên tắt máy rồi mở lại vẫn xem được trong bảng "Chẩn đoán":
 * lỗi trên đường thường chỉ được xem lại khi xe đã về nhà.
 */
final class FailureLog {

    private static final int MAX_LINES = 12;
    private static final String FILE_NAME = "failures.txt";

    private FailureLog() {
    }

    static void addAsync(final File dir, final String text) {
        final Date now = new Date();
        CarThreads.start("failure-log", CarThreads.CAN_WAIT, () -> {
            try {
                add(dir, now, text);
            } catch (IOException storageFull) {
                // Chỉ là nhật ký, mất một dòng cũng không sao.
            }
        });
    }

    static synchronized void add(File dir, Date when, String text) throws IOException {
        String what = " " + text.replace('\n', ' ');
        List<String> lines = read(dir);
        // Cùng một lỗi lặp lại lúc đang tự nối lại thì chỉ giữ lần mới nhất, để không đẩy mất các lỗi khác.
        for (int i = lines.size() - 1; i >= 0; i--) {
            if (lines.get(i).endsWith(what)) lines.remove(i);
        }
        lines.add(0, new SimpleDateFormat("dd/MM HH:mm", Locale.US).format(when) + what);
        try (Writer out = new OutputStreamWriter(new FileOutputStream(new File(dir, FILE_NAME)), "UTF-8")) {
            for (String line : lines.subList(0, Math.min(MAX_LINES, lines.size()))) out.write(line + "\n");
        }
    }

    /** Mới nhất đứng đầu. */
    static synchronized List<String> read(File dir) {
        List<String> lines = new ArrayList<>();
        File file = new File(dir, FILE_NAME);
        if (!file.isFile()) return lines;
        try (BufferedReader in = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"))) {
            for (String line = in.readLine(); line != null && lines.size() < MAX_LINES; line = in.readLine()) {
                if (!line.isEmpty()) lines.add(line);
            }
        } catch (IOException unreadable) {
            lines.clear();
        }
        return lines;
    }
}
