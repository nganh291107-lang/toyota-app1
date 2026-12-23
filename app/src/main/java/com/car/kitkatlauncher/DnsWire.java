package com.car.kitkatlauncher;

import java.io.ByteArrayOutputStream;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Đóng gói câu hỏi và đọc câu trả lời DNS (chỉ địa chỉ IPv4). Java thuần để chạy được unit test. */
final class DnsWire {

    private static final Charset ASCII = Charset.forName("US-ASCII");
    private static final int TYPE_A = 1;
    private static final int CLASS_IN = 1;

    static final class Answer {
        final List<InetAddress> addresses;
        final long ttlSec;

        Answer(List<InetAddress> addresses, long ttlSec) {
            this.addresses = addresses;
            this.ttlSec = ttlSec;
        }
    }

    private DnsWire() {
    }

    static byte[] query(int id, String host) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(host.length() + 18);
        write16(out, id);
        write16(out, 0x0100); // nhờ máy chủ tra hộ tới cùng
        write16(out, 1);
        write16(out, 0);
        write16(out, 0);
        write16(out, 0);
        for (String label : host.split("\\.")) {
            byte[] b = label.getBytes(ASCII);
            out.write(b.length);
            out.write(b, 0, b.length);
        }
        out.write(0);
        write16(out, TYPE_A);
        write16(out, CLASS_IN);
        return out.toByteArray();
    }

    /** @return null nếu gói tin không phải câu trả lời dùng được cho câu hỏi mang số id này */
    static Answer parse(byte[] msg, int length, int id, String host) {
        if (msg == null || length < 12 || length > msg.length || u16(msg, 0) != (id & 0xFFFF)) return null;
        boolean isResponse = (msg[2] & 0x80) != 0;
        int errorCode = msg[3] & 0x0F;
        if (!isResponse || errorCode != 0) return null;
        int questions = u16(msg, 4);
        int answers = u16(msg, 6);
        int pos = 12;
        for (int i = 0; i < questions; i++) {
            pos = skipName(msg, pos, length);
            if (pos < 0 || pos + 4 > length) return null;
            pos += 4;
        }
        List<InetAddress> found = new ArrayList<>(4);
        long ttl = Long.MAX_VALUE;
        for (int i = 0; i < answers; i++) {
            pos = skipName(msg, pos, length);
            if (pos < 0 || pos + 10 > length) break;
            int type = u16(msg, pos);
            int cls = u16(msg, pos + 2);
            long recordTtl = ((long) u16(msg, pos + 4) << 16) | u16(msg, pos + 6);
            int dataLength = u16(msg, pos + 8);
            pos += 10;
            if (pos + dataLength > length) break;
            if (type == TYPE_A && cls == CLASS_IN && dataLength == 4) {
                try {
                    found.add(InetAddress.getByAddress(host, Arrays.copyOfRange(msg, pos, pos + 4)));
                    ttl = Math.min(ttl, recordTtl);
                } catch (UnknownHostException ignored) {
                    // Không xảy ra: địa chỉ luôn đủ 4 byte.
                }
            }
            pos += dataLength;
        }
        return found.isEmpty() ? null : new Answer(found, ttl);
    }

    private static int skipName(byte[] msg, int pos, int length) {
        while (pos >= 0 && pos < length) {
            int n = msg[pos] & 0xFF;
            if (n == 0) return pos + 1;
            if ((n & 0xC0) == 0xC0) return pos + 2; // con trỏ tới tên đã viết ở trên
            pos += n + 1;
        }
        return -1;
    }

    private static int u16(byte[] b, int at) {
        return ((b[at] & 0xFF) << 8) | (b[at + 1] & 0xFF);
    }

    private static void write16(ByteArrayOutputStream out, int v) {
        out.write((v >> 8) & 0xFF);
        out.write(v & 0xFF);
    }
}
