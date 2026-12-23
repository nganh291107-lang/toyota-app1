package com.car.kitkatlauncher;

import java.io.IOException;

/** Bảng "sidx" ở đầu tệp m4a của YouTube: đoạn nhạc nào nằm ở đâu trong tệp và bắt đầu vào giây thứ mấy. */
final class SegmentIndex {

    private static final int SIDX = 0x73696478;

    /** Vị trí bắt đầu của từng đoạn, thêm một số cuối là vị trí kết thúc của đoạn cuối. */
    private final long[] offsets;
    private final long[] startsMs;

    private SegmentIndex(long[] offsets, long[] startsMs) {
        this.offsets = offsets;
        this.startsMs = startsMs;
    }

    /** @param header phần đầu của tệp, kết thúc ngay trước đoạn nhạc đầu tiên */
    static SegmentIndex fromHeader(byte[] header) throws IOException {
        int box = 0;
        while (box + 8 <= header.length) {
            long size = number(header, box, 4);
            if (size < 8L || size > header.length - box) break;
            if (number(header, box + 4, 4) == SIDX) return read(header, box, box + (int) size);
            box += (int) size;
        }
        throw new IOException("Tệp nhạc không có bảng vị trí");
    }

    private static SegmentIndex read(byte[] data, int box, int end) throws IOException {
        boolean wide = data[box + 8] != 0;
        int at = box + 16; // qua độ dài, tên, phiên bản và số hiệu luồng
        long timescale = number(data, at, 4);
        at += 4;
        int width = wide ? 8 : 4;
        long ticks = number(data, at, width);
        long offset = end + number(data, at + width, width);
        at += 2 * width + 2;
        int count = (int) number(data, at, 2);
        at += 2;
        if (timescale <= 0L || count <= 0 || at + 12L * count > end) throw new IOException("Bảng vị trí hỏng");
        long[] offsets = new long[count + 1];
        long[] startsMs = new long[count + 1];
        for (int i = 0; i < count; i++, at += 12) {
            offsets[i] = offset;
            startsMs[i] = ticks * 1000L / timescale;
            offset += number(data, at, 4) & 0x7FFFFFFFL;
            ticks += number(data, at + 4, 4);
        }
        offsets[count] = offset;
        startsMs[count] = ticks * 1000L / timescale;
        return new SegmentIndex(offsets, startsMs);
    }

    int count() {
        return offsets.length - 1;
    }

    /** @return đoạn chứa vị trí này trong tệp */
    int at(long position) {
        int low = 0;
        int high = count() - 1;
        while (low < high) {
            int middle = (low + high + 1) >>> 1;
            if (offsets[middle] <= position) low = middle;
            else high = middle - 1;
        }
        return low;
    }

    long offset(int segment) {
        return offsets[segment];
    }

    long size(int segment) {
        return offsets[segment + 1] - offsets[segment];
    }

    long middleMs(int segment) {
        return (startsMs[segment] + startsMs[segment + 1]) / 2L;
    }

    private static long number(byte[] data, int at, int bytes) throws IOException {
        if (at + bytes > data.length) throw new IOException("Bảng vị trí bị cụt");
        long value = 0L;
        for (int i = 0; i < bytes; i++) value = value << 8 | (data[at + i] & 0xFF);
        return value;
    }
}
