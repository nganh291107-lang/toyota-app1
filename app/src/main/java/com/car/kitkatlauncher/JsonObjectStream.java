package com.car.kitkatlauncher;

import java.io.EOFException;
import java.io.IOException;
import java.io.Reader;

/**
 * Lấy lần lượt từng phần tử {...} của một mảng trong tệp JSON lớn. Đọc cả vài MB vào RAM rồi mới phân tích thì trên đầu
 * xe 1 GB máy phải dừng liên tục để dọn bộ nhớ.
 */
final class JsonObjectStream {

    private final Reader in;
    private final char[] buffer = new char[8192];
    private int at = 0;
    private int limit = 0;
    private boolean ended = false;

    private JsonObjectStream(Reader in) {
        this.in = in;
    }

    /** @throws EOFException nếu trong tệp không có mảng tên này */
    static JsonObjectStream ofArray(Reader in, String arrayName) throws IOException {
        JsonObjectStream stream = new JsonObjectStream(in);
        StringBuilder text = new StringBuilder();
        while (true) {
            if (stream.read() != '"') continue;
            text.setLength(0);
            stream.readStringInto(text);
            if (!arrayName.contentEquals(text)) continue;
            if (stream.readPastSpaces() == ':' && stream.readPastSpaces() == '[') return stream;
            stream.at--; // ký tự vừa đọc có thể mở đầu một chuỗi khác
        }
    }

    /**
     * @return phần tử kế tiếp dưới dạng chữ, hoặc null khi hết mảng
     * @throws EOFException nếu tệp bị đứt giữa chừng
     */
    String next() throws IOException {
        if (ended) return null;
        int c = readPastSpaces();
        while (c != '{') {
            if (c == ']') {
                ended = true;
                return null;
            }
            c = read();
        }
        StringBuilder out = new StringBuilder(512);
        out.append('{');
        int depth = 1;
        while (depth > 0) {
            c = read();
            out.append((char) c);
            if (c == '"') {
                readStringInto(out);
                out.append('"');
            } else if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
            }
        }
        return out.toString();
    }

    /** Chép phần còn lại của chuỗi, không gồm dấu nháy đóng. */
    private void readStringInto(StringBuilder out) throws IOException {
        for (int c = read(); c != '"'; c = read()) {
            out.append((char) c);
            if (c == '\\') out.append((char) read());
        }
    }

    private int readPastSpaces() throws IOException {
        int c = read();
        while (c == ' ' || c == '\n' || c == '\r' || c == '\t') c = read();
        return c;
    }

    private int read() throws IOException {
        if (at == limit) {
            limit = in.read(buffer, 0, buffer.length);
            at = 0;
            if (limit <= 0) {
                limit = 0;
                throw new EOFException("JSON bị đứt giữa chừng");
            }
        }
        return buffer[at++];
    }
}
