package com.car.mamayxe;

import java.util.ArrayList;
import java.util.List;

/** Đọc các chuỗi chữ nằm trong tệp chương trình (dex, odex) và tệp tài nguyên (resources.arsc) của một app. */
final class Strings {

    private Strings() {
    }

    private static int u8(byte[] b, int at) {
        return b[at] & 0xFF;
    }

    private static int u16(byte[] b, int at) {
        return u8(b, at) | u8(b, at + 1) << 8;
    }

    private static int u32(byte[] b, int at) {
        return u16(b, at) | u16(b, at + 2) << 16;
    }

    /** @return mọi chuỗi trong tệp dex hoặc odex; tệp lạ hay hỏng thì trả danh sách rỗng */
    static List<String> ofDex(byte[] b) {
        List<String> out = new ArrayList<>();
        try {
            int base = 0;
            if (b.length > 40 && b[0] == 'd' && b[1] == 'e' && b[2] == 'y') base = u32(b, 8); // odex bọc một dex bên trong
            if (b.length < base + 0x70 || b[base] != 'd' || b[base + 1] != 'e' || b[base + 2] != 'x') return out;
            int count = u32(b, base + 0x38);
            int ids = base + u32(b, base + 0x3C);
            for (int i = 0; i < count; i++) {
                int at = base + u32(b, ids + 4 * i);
                while ((b[at++] & 0x80) != 0) {
                    // bỏ qua độ dài ghi ở đầu
                }
                int end = at;
                while (b[end] != 0) end++;
                out.add(new String(b, at, end - at, "UTF-8"));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    static List<String> ofResources(byte[] b) {
        List<String> out = new ArrayList<>();
        try {
            if (b.length < 40 || u16(b, 0) != 0x0002) return out;
            int pool = u16(b, 2);
            if (u16(b, pool) != 0x0001) return out;
            int count = u32(b, pool + 8);
            boolean utf8 = (u32(b, pool + 16) & 0x100) != 0;
            int offsets = pool + u16(b, pool + 2);
            int data = pool + u32(b, pool + 20);
            for (int i = 0; i < count; i++) {
                int at = data + u32(b, offsets + 4 * i);
                if (utf8) {
                    at += (u8(b, at) & 0x80) != 0 ? 2 : 1;
                    int length = u8(b, at++);
                    if ((length & 0x80) != 0) length = (length & 0x7F) << 8 | u8(b, at++);
                    out.add(new String(b, at, length, "UTF-8"));
                } else {
                    int length = u16(b, at);
                    at += 2;
                    if ((length & 0x8000) != 0) {
                        length = (length & 0x7FFF) << 16 | u16(b, at);
                        at += 2;
                    }
                    out.add(new String(b, at, length * 2, "UTF-16LE"));
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** Chuỗi trông như một mã gõ trên bàn phím số: 3 đến 8 chữ số, bỏ các số tròn và năm quá quen. */
    static boolean looksLikeCode(String s) {
        int n = s.length();
        if (n < 3 || n > 8) return false;
        for (int i = 0; i < n; i++) {
            if (s.charAt(i) < '0' || s.charAt(i) > '9') return false;
        }
        if (s.matches("[1-9]0{2,}") || s.matches("(19|20)\\d\\d")) return false;
        // Hằng số của lập trình viên (65536, 1800000...), không ai đặt làm mã.
        long value = Long.parseLong(s);
        if (s.charAt(0) != '0' && n >= 5 && s.endsWith("000")) return false;
        return s.charAt(0) == '0' || value < 256 || (value & (value - 1)) != 0;
    }
}
