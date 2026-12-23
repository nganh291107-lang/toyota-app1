package com.car.kitkatlauncher;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UnsupportedEncodingException;

/** Viết và đọc protobuf ở mức tối thiểu mà {@link SabrAudio} cần: số nguyên, chuỗi byte và tin nhắn lồng nhau. */
final class Proto {

    private static final int WIRE_NUMBER = 0;
    private static final int WIRE_64_BIT = 1;
    private static final int WIRE_BYTES = 2;
    private static final int WIRE_32_BIT = 5;

    private Proto() {
    }

    static final class Writer {
        private final ByteArrayOutputStream out = new ByteArrayOutputStream(256);

        Writer number(int field, long value) {
            varint(((long) field << 3) | WIRE_NUMBER);
            varint(value);
            return this;
        }

        Writer bytes(int field, byte[] value) {
            varint(((long) field << 3) | WIRE_BYTES);
            varint(value.length);
            out.write(value, 0, value.length);
            return this;
        }

        Writer text(int field, String value) {
            return bytes(field, utf8(value));
        }

        Writer message(int field, Writer nested) {
            return bytes(field, nested.toByteArray());
        }

        byte[] toByteArray() {
            return out.toByteArray();
        }

        private void varint(long value) {
            while ((value & ~0x7FL) != 0L) {
                out.write((int) (value & 0x7F) | 0x80);
                value >>>= 7;
            }
            out.write((int) value);
        }
    }

    /** Đọc lần lượt từng trường: gọi {@link #next()} rồi xem field, number hoặc bytes(). */
    static final class Reader {
        private final byte[] data;
        private final int end;
        private int at;
        private int bytesFrom;
        private int bytesLength;
        int field;
        long number;

        Reader(byte[] data) {
            this(data, 0, data.length);
        }

        Reader(byte[] data, int from, int length) {
            this.data = data;
            this.at = from;
            this.end = from + length;
        }

        boolean next() throws IOException {
            if (at >= end) return false;
            long key = varint();
            field = (int) (key >>> 3);
            number = 0L;
            bytesLength = 0;
            switch ((int) (key & 7)) {
                case WIRE_NUMBER:
                    number = varint();
                    return true;
                case WIRE_BYTES:
                    skipTo(varint());
                    return true;
                case WIRE_64_BIT:
                    skipTo(8);
                    return true;
                case WIRE_32_BIT:
                    skipTo(4);
                    return true;
                default:
                    throw new IOException("protobuf hỏng");
            }
        }

        byte[] bytes() {
            byte[] copy = new byte[bytesLength];
            System.arraycopy(data, bytesFrom, copy, 0, bytesLength);
            return copy;
        }

        String text() {
            try {
                return new String(data, bytesFrom, bytesLength, "UTF-8");
            } catch (UnsupportedEncodingException impossible) {
                throw new IllegalStateException(impossible);
            }
        }

        Reader message() {
            return new Reader(data, bytesFrom, bytesLength);
        }

        private void skipTo(long length) throws IOException {
            if (length < 0L || length > end - at) throw new IOException("protobuf bị cụt");
            bytesFrom = at;
            bytesLength = (int) length;
            at += (int) length;
        }

        private long varint() throws IOException {
            long value = 0L;
            for (int shift = 0; shift < 64; shift += 7) {
                if (at >= end) throw new IOException("protobuf bị cụt");
                byte b = data[at++];
                value |= (long) (b & 0x7F) << shift;
                if (b >= 0) return value;
            }
            throw new IOException("protobuf hỏng");
        }
    }

    static byte[] utf8(String text) {
        try {
            return text.getBytes("UTF-8");
        } catch (UnsupportedEncodingException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
