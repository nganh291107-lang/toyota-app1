package com.car.kitkatlauncher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;

/**
 * Pure-Java offline QR Code encoder (ISO/IEC 18004 Byte-mode, Versions 1..12, ECC Level M).
 * Zero external dependencies, fast (~1-2ms) on low-RAM Android 4.x head units.
 */
public final class QrCodeGenerator {

    // ISO/IEC 18004 Level M tables for Versions 1..12
    private static final int[] TOTAL_CODEWORDS = {0, 26, 44, 70, 100, 134, 172, 196, 242, 292, 346, 404, 466};
    private static final int[] DATA_CODEWORDS  = {0, 16, 28, 44, 64,  86,  108, 124, 154, 182, 216, 254, 290};
    private static final int[] EC_PER_BLOCK    = {0, 10, 16, 26, 18,  24,  16,  18,  22,  22,  26,  30,  22};
    private static final int[] G1_BLOCKS       = {0, 1,  1,  1,  2,   2,   4,   4,   2,   3,   4,   1,   6};
    private static final int[] G1_DATA_CW      = {0, 16, 28, 44, 32,  43,  27,  31,  38,  36,  43,  50,  36};
    private static final int[] G2_BLOCKS       = {0, 0,  0,  0,  0,   0,   0,   0,   2,   2,   1,   4,   2};
    private static final int[] G2_DATA_CW      = {0, 0,  0,  0,  0,   0,   0,   0,   39,  37,  44,  51,  37};

    private static final int[][] ALIGN_CENTERS = {
            {},
            {},
            {6, 18},
            {6, 22},
            {6, 26},
            {6, 30},
            {6, 34},
            {6, 22, 38},
            {6, 24, 42},
            {6, 26, 46},
            {6, 28, 50},
            {6, 30, 54},
            {6, 32, 58}
    };

    private static final int[] GF_EXP = new int[512];
    private static final int[] GF_LOG = new int[256];

    static {
        int x = 1;
        for (int i = 0; i < 255; i++) {
            GF_EXP[i] = x;
            GF_LOG[x] = i;
            x <<= 1;
            if ((x & 0x100) != 0) {
                x ^= 0x11D;
            }
        }
        for (int i = 255; i < 512; i++) {
            GF_EXP[i] = GF_EXP[i - 255];
        }
    }

    private QrCodeGenerator() {
    }

    /**
     * Encodes UTF-8 text into a boolean module matrix ([row][col], true = dark module)
     * or returns null if text exceeds V12-M capacity (287 bytes).
     */
    public static boolean[][] encode(String text) {
        if (text == null || text.isEmpty()) return null;
        byte[] payload;
        try {
            payload = text.getBytes("UTF-8");
        } catch (Exception e) {
            payload = text.getBytes();
        }
        int dataLen = payload.length;

        int version = -1;
        for (int v = 1; v <= 12; v++) {
            int headerBits = 4 + (v <= 9 ? 8 : 16);
            int capBytes = ((DATA_CODEWORDS[v] * 8) - headerBits) / 8;
            if (dataLen <= capBytes) {
                version = v;
                break;
            }
        }
        if (version < 0) return null;

        int totalDataCw = DATA_CODEWORDS[version];
        byte[] dataCw = buildDataCodewords(payload, totalDataCw, version);
        byte[] finalStream = buildInterleavedCodewords(dataCw, version);

        int size = 17 + version * 4;
        boolean[][] bestMatrix = null;
        int bestPenalty = Integer.MAX_VALUE;

        for (int mask = 0; mask < 8; mask++) {
            boolean[][] isFunc = new boolean[size][size];
            boolean[][] modules = new boolean[size][size];
            drawFunctionPatterns(modules, isFunc, version, size);
            placeDataBits(modules, isFunc, finalStream, size);
            applyMask(modules, isFunc, size, mask);
            drawFormatBits(modules, size, mask);
            if (version >= 7) {
                drawVersionBits(modules, version, size);
            }

            int penalty = scorePenalty(modules, size);
            if (penalty < bestPenalty) {
                bestPenalty = penalty;
                bestMatrix = modules;
            }
        }
        return bestMatrix;
    }

    /**
     * Renders a crisp high-contrast QR Bitmap (pure black/white with 4-module quiet zone).
     */
    public static Bitmap createQrBitmap(String content, int targetPx) {
        boolean[][] matrix = encode(content);
        if (matrix == null) return null;
        int n = matrix.length;
        int quiet = 4;
        int totalModules = n + quiet * 2;
        int minTarget = Math.max(360, targetPx);
        int scale = Math.max(4, minTarget / totalModules);
        int imgPx = totalModules * scale;

        Bitmap bmp = Bitmap.createBitmap(imgPx, imgPx, Bitmap.Config.RGB_565);
        Canvas canvas = new Canvas(bmp);
        canvas.drawColor(Color.WHITE);

        Paint paint = new Paint();
        paint.setColor(Color.BLACK);
        paint.setAntiAlias(false);
        paint.setStyle(Paint.Style.FILL);

        for (int r = 0; r < n; r++) {
            int top = (r + quiet) * scale;
            for (int c = 0; c < n; c++) {
                if (matrix[r][c]) {
                    int left = (c + quiet) * scale;
                    canvas.drawRect(left, top, left + scale, top + scale, paint);
                }
            }
        }
        return bmp;
    }

    private static byte[] buildDataCodewords(byte[] payload, int dataCapCw, int version) {
        int totalBits = dataCapCw * 8;
        int bitPos = 0;
        byte[] out = new byte[dataCapCw];

        // Byte mode indicator: 0100 (4 bits) + character count (8 bits for V1..V9, 16 bits for V10..V26)
        bitPos = appendBits(out, bitPos, 0b0100, 4);
        bitPos = appendBits(out, bitPos, payload.length, version <= 9 ? 8 : 16);
        for (byte b : payload) {
            bitPos = appendBits(out, bitPos, b & 0xFF, 8);
        }
        int termLen = Math.min(4, totalBits - bitPos);
        bitPos += termLen;
        int mod8 = bitPos & 7;
        if (mod8 != 0) {
            bitPos += 8 - mod8;
        }
        int byteIdx = bitPos / 8;
        boolean alt = true;
        while (byteIdx < dataCapCw) {
            out[byteIdx++] = (byte) (alt ? 0xEC : 0x11);
            alt = !alt;
        }
        return out;
    }

    private static int appendBits(byte[] buf, int bitPos, int value, int numBits) {
        for (int i = numBits - 1; i >= 0; i--) {
            if (((value >> i) & 1) != 0) {
                buf[bitPos >>> 3] |= (byte) (1 << (7 - (bitPos & 7)));
            }
            bitPos++;
        }
        return bitPos;
    }

    private static byte[] buildInterleavedCodewords(byte[] dataCw, int version) {
        int g1 = G1_BLOCKS[version];
        int g1Len = G1_DATA_CW[version];
        int g2 = G2_BLOCKS[version];
        int g2Len = G2_DATA_CW[version];
        int totalBlocks = g1 + g2;
        int ecPerBlock = EC_PER_BLOCK[version];
        int totalCw = TOTAL_CODEWORDS[version];
        int[] poly = rsGeneratorPoly(ecPerBlock);

        byte[][] dataBlocks = new byte[totalBlocks][];
        byte[][] ecBlocks = new byte[totalBlocks][ecPerBlock];
        int offset = 0;
        for (int b = 0; b < totalBlocks; b++) {
            int len = b < g1 ? g1Len : g2Len;
            dataBlocks[b] = new byte[len];
            System.arraycopy(dataCw, offset, dataBlocks[b], 0, len);
            offset += len;
            ecBlocks[b] = rsComputeRemainder(dataBlocks[b], poly, ecPerBlock);
        }

        byte[] out = new byte[totalCw];
        int k = 0;
        int maxDataLen = Math.max(g1Len, g2Len);
        for (int i = 0; i < maxDataLen; i++) {
            for (int b = 0; b < totalBlocks; b++) {
                if (i < dataBlocks[b].length) {
                    out[k++] = dataBlocks[b][i];
                }
            }
        }
        for (int i = 0; i < ecPerBlock; i++) {
            for (int b = 0; b < totalBlocks; b++) {
                out[k++] = ecBlocks[b][i];
            }
        }
        return out;
    }

    private static int gfMul(int a, int b) {
        if (a == 0 || b == 0) return 0;
        return GF_EXP[GF_LOG[a] + GF_LOG[b]];
    }

    private static int[] rsGeneratorPoly(int degree) {
        int[] poly = new int[]{1};
        for (int i = 0; i < degree; i++) {
            int[] next = new int[poly.length + 1];
            int factor = GF_EXP[i];
            for (int j = 0; j < poly.length; j++) {
                next[j] ^= poly[j];
                next[j + 1] ^= gfMul(poly[j], factor);
            }
            poly = next;
        }
        return poly;
    }

    private static byte[] rsComputeRemainder(byte[] data, int[] gen, int ecLen) {
        int[] rem = new int[ecLen];
        for (byte b : data) {
            int factor = (b & 0xFF) ^ rem[0];
            System.arraycopy(rem, 1, rem, 0, ecLen - 1);
            rem[ecLen - 1] = 0;
            for (int j = 0; j < ecLen; j++) {
                rem[j] ^= gfMul(gen[j + 1], factor);
            }
        }
        byte[] res = new byte[ecLen];
        for (int i = 0; i < ecLen; i++) {
            res[i] = (byte) rem[i];
        }
        return res;
    }

    private static void drawFunctionPatterns(boolean[][] m, boolean[][] isFunc, int version, int size) {
        for (int i = 0; i < size; i++) {
            boolean dark = (i & 1) == 0;
            setFunc(m, isFunc, 6, i, dark);
            setFunc(m, isFunc, i, 6, dark);
        }

        drawFinder(m, isFunc, 3, 3, size);
        drawFinder(m, isFunc, 3, size - 4, size);
        drawFinder(m, isFunc, size - 4, 3, size);

        int[] centers = ALIGN_CENTERS[version];
        if (centers.length > 0) {
            for (int r : centers) {
                for (int c : centers) {
                    if (overlapsFinder(r, c, size)) continue;
                    for (int dr = -2; dr <= 2; dr++) {
                        for (int dc = -2; dc <= 2; dc++) {
                            int dist = Math.max(Math.abs(dr), Math.abs(dc));
                            setFunc(m, isFunc, r + dr, c + dc, dist != 1);
                        }
                    }
                }
            }
        }

        for (int i = 0; i <= 8; i++) {
            if (i != 6) {
                isFunc[8][i] = true;
                isFunc[i][8] = true;
            }
        }
        for (int i = 0; i < 8; i++) {
            isFunc[8][size - 1 - i] = true;
            if (i < 7) {
                isFunc[size - 1 - i][8] = true;
            }
        }
        if (version >= 7) {
            for (int i = 0; i < 6; i++) {
                for (int j = 0; j < 3; j++) {
                    isFunc[i][size - 11 + j] = true;
                    isFunc[size - 11 + j][i] = true;
                }
            }
        }
        setFunc(m, isFunc, size - 8, 8, true);
    }

    private static boolean overlapsFinder(int r, int c, int size) {
        if (r <= 8 && c <= 8) return true;
        if (r <= 8 && c >= size - 9) return true;
        return r >= size - 9 && c <= 8;
    }

    private static void drawFinder(boolean[][] m, boolean[][] isFunc, int cr, int cc, int size) {
        for (int dr = -4; dr <= 4; dr++) {
            int r = cr + dr;
            if (r < 0 || r >= size) continue;
            for (int dc = -4; dc <= 4; dc++) {
                int c = cc + dc;
                if (c < 0 || c >= size) continue;
                int dist = Math.max(Math.abs(dr), Math.abs(dc));
                setFunc(m, isFunc, r, c, dist != 2 && dist != 4);
            }
        }
    }

    private static void setFunc(boolean[][] m, boolean[][] isFunc, int r, int c, boolean val) {
        m[r][c] = val;
        isFunc[r][c] = true;
    }

    private static void placeDataBits(boolean[][] m, boolean[][] isFunc, byte[] data, int size) {
        int bitIdx = 0;
        int totalBits = data.length * 8;
        int right = size - 1;
        boolean upward = true;
        while (right >= 1) {
            if (right == 6) {
                right--;
                continue;
            }
            for (int step = 0; step < size; step++) {
                int r = upward ? (size - 1 - step) : step;
                for (int lr = 0; lr < 2; lr++) {
                    int c = right - lr;
                    if (!isFunc[r][c]) {
                        boolean bit = false;
                        if (bitIdx < totalBits) {
                            bit = ((data[bitIdx >>> 3] >>> (7 - (bitIdx & 7))) & 1) != 0;
                            bitIdx++;
                        }
                        m[r][c] = bit;
                    }
                }
            }
            upward = !upward;
            right -= 2;
        }
    }

    private static void applyMask(boolean[][] m, boolean[][] isFunc, int size, int mask) {
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                if (isFunc[r][c]) continue;
                boolean inv;
                switch (mask) {
                    case 0: inv = ((r + c) & 1) == 0; break;
                    case 1: inv = (r & 1) == 0; break;
                    case 2: inv = (c % 3) == 0; break;
                    case 3: inv = ((r + c) % 3) == 0; break;
                    case 4: inv = (((r / 2) + (c / 3)) & 1) == 0; break;
                    case 5: inv = ((r * c) % 2 + (r * c) % 3) == 0; break;
                    case 6: inv = ((((r * c) % 2) + ((r * c) % 3)) & 1) == 0; break;
                    default: inv = ((((r + c) & 1) + ((r * c) % 3)) & 1) == 0; break;
                }
                if (inv) m[r][c] = !m[r][c];
            }
        }
    }

    private static void drawFormatBits(boolean[][] m, int size, int mask) {
        int rem = mask;
        for (int i = 0; i < 10; i++) {
            rem = (rem << 1) ^ (((rem >>> 9) & 1) * 0x537);
        }
        int bits = ((mask << 10) | rem) ^ 0x5412;

        for (int i = 0; i <= 5; i++) {
            m[8][i] = ((bits >>> (14 - i)) & 1) != 0;
        }
        m[8][7] = ((bits >>> 8) & 1) != 0;
        m[8][8] = ((bits >>> 7) & 1) != 0;
        m[7][8] = ((bits >>> 6) & 1) != 0;
        for (int i = 0; i <= 5; i++) {
            m[i][8] = ((bits >>> i) & 1) != 0;
        }

        for (int i = 0; i <= 6; i++) {
            m[size - 1 - i][8] = ((bits >>> (14 - i)) & 1) != 0;
        }
        for (int i = 0; i <= 7; i++) {
            m[8][size - 8 + i] = ((bits >>> (7 - i)) & 1) != 0;
        }
    }

    private static void drawVersionBits(boolean[][] m, int version, int size) {
        int rem = version;
        for (int i = 0; i < 12; i++) {
            rem = (rem << 1) ^ (((rem >>> 11) & 1) * 0x1F25);
        }
        int bits = (version << 12) | rem;
        for (int i = 0; i < 18; i++) {
            boolean bit = ((bits >>> i) & 1) != 0;
            int a = size - 11 + (i % 3);
            int b = i / 3;
            m[a][b] = bit;
            m[b][a] = bit;
        }
    }

    private static int scorePenalty(boolean[][] m, int size) {
        int penalty = 0;
        for (int r = 0; r < size; r++) {
            int runLen = 1;
            int bits = m[r][0] ? 1 : 0;
            for (int c = 1; c < size; c++) {
                if (m[r][c] == m[r][c - 1]) {
                    runLen++;
                    if (runLen == 5) penalty += 3;
                    else if (runLen > 5) penalty += 1;
                } else {
                    runLen = 1;
                }
                bits = ((bits << 1) | (m[r][c] ? 1 : 0)) & 0x7FF;
                if (c >= 10 && (bits == 0x5D0 || bits == 0x05D)) penalty += 40;
            }
        }
        for (int c = 0; c < size; c++) {
            int runLen = 1;
            int bits = m[0][c] ? 1 : 0;
            for (int r = 1; r < size; r++) {
                if (m[r][c] == m[r - 1][c]) {
                    runLen++;
                    if (runLen == 5) penalty += 3;
                    else if (runLen > 5) penalty += 1;
                } else {
                    runLen = 1;
                }
                bits = ((bits << 1) | (m[r][c] ? 1 : 0)) & 0x7FF;
                if (r >= 10 && (bits == 0x5D0 || bits == 0x05D)) penalty += 40;
            }
        }
        for (int r = 0; r < size - 1; r++) {
            for (int c = 0; c < size - 1; c++) {
                boolean v = m[r][c];
                if (v == m[r][c + 1] && v == m[r + 1][c] && v == m[r + 1][c + 1]) {
                    penalty += 3;
                }
            }
        }
        int dark = 0;
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                if (m[r][c]) dark++;
            }
        }
        int k = Math.abs(dark * 20 - size * size * 10) / (size * size);
        penalty += k * 10;
        return penalty;
    }
}
