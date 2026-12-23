package com.car.kitkatlauncher;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.LuminanceSource;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;

import org.junit.Assert;
import org.junit.Test;

public class QrCodeGeneratorTest {

    @Test
    public void testAllVersionsDecodeCleanlyWithZxing() throws Exception {
        String[] payloads = new String[]{
                "http://1.2.3.4",                                                                               // V1
                "http://10.0.2.15:8080",                                                                        // V2
                "http://192.168.1.50:8080",                                                                     // V2
                "WIFI:T:WPA;S:CarPlay_Xe;P:12345678;;",                                                         // V3 Wi-Fi QR
                "ckl://pair?r=ABCD234567&k=0123456789abcdef0123456789abcdef&b=emqx",                            // V4 4G Pair QR
                "http://192.168.100.254:8888/?remote=carplay&device=ac8227_head_unit_0123456789",              // V5
                "http://192.168.100.254:8888/?remote=carplay&device=android_kitkat_headunit_car_launcher_98765", // V6
                "https://example.github.io/car/#r=ABCD234567&k=0123456789abcdef0123456789abcdef&b=emqx&v=1",    // V7 (multi-center align + version info)
                "https://example.github.io/car-remote/index.html#r=ABCD234567&k=0123456789abcdef0123456789abcdef&b=hivemq&mode=4g_relay_fast", // V8 (unequal RS groups)
                "https://example.github.io/car-remote/app.html#r=ABCD234567&k=0123456789abcdef0123456789abcdef&b=emqx&car=kitkat_headunit_2026_1234567890", // V9
                "https://example.github.io/car-remote/viewer/v10.html#r=ABCD234567&k=0123456789abcdef0123456789abcdef&b=emqx&extra=" + repeatChar('x', 80), // V10 (16-bit byte len)
                "https://example.github.io/car-remote/viewer/v12.html#r=ABCD234567&k=0123456789abcdef0123456789abcdef&b=emqx&extra=" + repeatChar('y', 145) // V12
        };
        QRCodeReader reader = new QRCodeReader();
        for (String text : payloads) {
            boolean[][] m = QrCodeGenerator.encode(text);
            Assert.assertNotNull("encode failed for " + text, m);
            int n = m.length;
            int quiet = 4;
            int scale = 8;
            int side = (n + quiet * 2) * scale;
            int[] pixels = new int[side * side];
            java.util.Arrays.fill(pixels, 0xFFFFFFFF);
            for (int r = 0; r < n; r++) {
                for (int c = 0; c < n; c++) {
                    if (m[r][c]) {
                        int y0 = (r + quiet) * scale;
                        int x0 = (c + quiet) * scale;
                        for (int dy = 0; dy < scale; dy++) {
                            for (int dx = 0; dx < scale; dx++) {
                                pixels[(y0 + dy) * side + (x0 + dx)] = 0xFF000000;
                            }
                        }
                    }
                }
            }
            LuminanceSource src = new RGBLuminanceSource(side, side, pixels);
            BinaryBitmap bmp = new BinaryBitmap(new HybridBinarizer(src));
            Result decoded = reader.decode(bmp);
            Assert.assertEquals("Decoded mismatch for " + text, text, decoded.getText());
        }
    }

    private static String repeatChar(char ch, int count) {
        char[] arr = new char[count];
        java.util.Arrays.fill(arr, ch);
        return new String(arr);
    }
}
