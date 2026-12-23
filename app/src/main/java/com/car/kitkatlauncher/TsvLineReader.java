package com.car.kitkatlauncher;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.Arrays;

/** Đọc tệp TSV rất lớn theo từng dòng byte, không tạo chuỗi cho mỗi ô để khỏi sinh rác bộ nhớ. */
final class TsvLineReader {

    private static final Charset UTF_8 = Charset.forName("UTF-8");
    private static final int MAX_FIELDS = 7;
    private static final double[] POW10 = {
            1e0, 1e1, 1e2, 1e3, 1e4, 1e5, 1e6, 1e7, 1e8, 1e9, 1e10, 1e11, 1e12, 1e13, 1e14, 1e15};

    private final InputStream in;
    private final byte[] buf = new byte[32 * 1024];
    private int pos;
    private int limit;

    /** Nội dung dòng hiện tại; ô thứ i nằm trong [start[i], end[i]), đã bỏ khoảng trắng hai đầu. */
    byte[] bytes = new byte[512];
    final int[] start = new int[MAX_FIELDS];
    final int[] end = new int[MAX_FIELDS];
    int fieldCount;

    TsvLineReader(InputStream in) {
        this.in = in;
    }

    /** Sang dòng dữ liệu kế tiếp, bỏ qua dòng trống và dòng chú thích bắt đầu bằng '#'. */
    boolean next() throws IOException {
        int length;
        while ((length = readLine()) >= 0) {
            if (length > 0 && bytes[0] != '#') {
                split(length);
                return true;
            }
        }
        return false;
    }

    private int readLine() throws IOException {
        int length = 0;
        while (true) {
            if (pos >= limit) {
                limit = in.read(buf, 0, buf.length);
                pos = 0;
                if (limit <= 0) {
                    limit = 0;
                    return length > 0 ? length : -1;
                }
            }
            int i = pos;
            while (i < limit && buf[i] != '\n') i++;
            int n = i - pos;
            if (length + n > bytes.length) {
                bytes = Arrays.copyOf(bytes, Math.max(bytes.length * 2, length + n));
            }
            System.arraycopy(buf, pos, bytes, length, n);
            length += n;
            pos = i;
            if (i < limit) {
                pos++;
                return length;
            }
        }
    }

    private void split(int length) {
        fieldCount = 0;
        int from = 0;
        for (int i = 0; i <= length && fieldCount < MAX_FIELDS; i++) {
            if (i == length || bytes[i] == '\t') {
                int a = from;
                int b = i;
                while (a < b && isBlank(bytes[a])) a++;
                while (b > a && isBlank(bytes[b - 1])) b--;
                start[fieldCount] = a;
                end[fieldCount] = b;
                fieldCount++;
                from = i + 1;
            }
        }
    }

    private static boolean isBlank(byte b) {
        return (b & 0xFF) <= ' ';
    }

    boolean isEmpty(int field) {
        return start[field] >= end[field];
    }

    boolean isSingleChar(int field, char c) {
        return end[field] - start[field] == 1 && bytes[start[field]] == c;
    }

    String text(int field) {
        return new String(bytes, start[field], end[field] - start[field], UTF_8);
    }

    /** Cùng kết quả với Double.parseDouble; số thập phân thông thường được tính trực tiếp. */
    double parseDouble(int field) {
        int i = start[field];
        final int to = end[field];
        final boolean negative = i < to && bytes[i] == '-';
        if (negative) i++;
        long mantissa = 0L;
        int digits = 0;
        int decimals = -1;
        for (; i < to; i++) {
            byte c = bytes[i];
            if (c >= '0' && c <= '9') {
                mantissa = mantissa * 10L + (c - '0');
                digits++;
                if (decimals >= 0) decimals++;
            } else if (c == '.' && decimals < 0) {
                decimals = 0;
            } else {
                return Double.parseDouble(text(field));
            }
            if (digits > 15) return Double.parseDouble(text(field));
        }
        if (digits == 0) return Double.parseDouble(text(field));
        // Tối đa 15 chữ số thì cả hai vế đều biểu diễn đúng bằng double nên phép chia làm tròn chính xác.
        double value = decimals > 0 ? mantissa / POW10[decimals] : mantissa;
        return negative ? -value : value;
    }

    int parseInt(int field) {
        int i = start[field];
        final int to = end[field];
        final boolean negative = i < to && bytes[i] == '-';
        if (negative) i++;
        if (i >= to || to - i > 9) return Integer.parseInt(text(field));
        int value = 0;
        for (; i < to; i++) {
            byte c = bytes[i];
            if (c < '0' || c > '9') return Integer.parseInt(text(field));
            value = value * 10 + (c - '0');
        }
        return negative ? -value : value;
    }

    /** Đánh số các tên khác nhau theo thứ tự xuất hiện; số 0 là tên rỗng. */
    static final class NameTable {
        private int[] slots = new int[32768]; // số thứ tự + 1, 0 là ô trống
        private byte[][] names = new byte[8192][];
        private int[] hashes = new int[8192];
        private int size;

        NameTable() {
            idOf(new byte[0], 0, 0);
        }

        int idOf(byte[] src, int from, int to) {
            int h = 1;
            for (int i = from; i < to; i++) h = 31 * h + src[i];
            h ^= h >>> 15;
            int slot = h & (slots.length - 1);
            while (slots[slot] != 0) {
                int id = slots[slot] - 1;
                if (hashes[id] == h && sameBytes(names[id], src, from, to)) return id;
                slot = (slot + 1) & (slots.length - 1);
            }
            if (size == names.length) {
                names = Arrays.copyOf(names, size * 2);
                hashes = Arrays.copyOf(hashes, size * 2);
            }
            names[size] = Arrays.copyOfRange(src, from, to);
            hashes[size] = h;
            slots[slot] = ++size;
            if (size * 2 > slots.length) grow();
            return size - 1;
        }

        private void grow() {
            int[] bigger = new int[slots.length * 2];
            for (int id = 0; id < size; id++) {
                int slot = hashes[id] & (bigger.length - 1);
                while (bigger[slot] != 0) slot = (slot + 1) & (bigger.length - 1);
                bigger[slot] = id + 1;
            }
            slots = bigger;
        }

        private static boolean sameBytes(byte[] name, byte[] src, int from, int to) {
            if (name.length != to - from) return false;
            for (int i = 0; i < name.length; i++) {
                if (name[i] != src[from + i]) return false;
            }
            return true;
        }

        String[] toArray() {
            String[] out = new String[size];
            for (int i = 0; i < size; i++) out[i] = new String(names[i], UTF_8);
            return out;
        }
    }

    /** Đánh số các khóa long khác nhau theo thứ tự xuất hiện, không tạo đối tượng Long. */
    static final class LongIdTable {
        private int[] slots = new int[32768];
        private long[] keys = new long[8192];
        private int size;

        int idOf(long key) {
            int slot = slotFor(slots, key);
            if (slots[slot] != 0) return slots[slot] - 1;
            if (size == keys.length) keys = Arrays.copyOf(keys, size * 2);
            keys[size] = key;
            slots[slot] = ++size;
            if (size * 2 > slots.length) {
                int[] bigger = new int[slots.length * 2];
                for (int id = 0; id < size; id++) bigger[slotFor(bigger, keys[id])] = id + 1;
                slots = bigger;
            }
            return size - 1;
        }

        private int slotFor(int[] table, long key) {
            int h = (int) (key ^ (key >>> 32)) * 0x9E3779B1;
            int slot = (h ^ (h >>> 16)) & (table.length - 1);
            while (table[slot] != 0 && keys[table[slot] - 1] != key) {
                slot = (slot + 1) & (table.length - 1);
            }
            return slot;
        }

        int size() {
            return size;
        }

        long[] keys() {
            return Arrays.copyOf(keys, size);
        }
    }
}
