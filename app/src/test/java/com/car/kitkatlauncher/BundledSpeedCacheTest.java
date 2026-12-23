package com.car.kitkatlauncher;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** Gói giới hạn tốc độ: app đọc chỉ mục dựng sẵn, gói dạng chữ là bản gốc và bản dự phòng. */
public class BundledSpeedCacheTest {

    private static TrafficAlertStore.BundledVnSpeedIndex parse(String tsv) throws Exception {
        return TrafficAlertStore.loadBundledVnIndexFromTsvStream(new ByteArrayInputStream(tsv.getBytes("UTF-8")));
    }

    private static void assertSameAnswers(
            TrafficAlertStore.BundledVnSpeedIndex a, TrafficAlertStore.BundledVnSpeedIndex b, double[][] points) {
        assertEquals(a.size(), b.size());
        assertEquals(a.getCellCount(), b.getCellCount());
        assertEquals(a.getUniqueRoadNameCount(), b.getUniqueRoadNameCount());
        assertEquals(a.getBundledCameraCount(), b.getBundledCameraCount());
        for (double[] p : points) {
            TrafficAlertStore.BundledVnSpeedIndex.MatchResult x = a.queryMatch(p[0], p[1], "", 60.0, 600.0);
            TrafficAlertStore.BundledVnSpeedIndex.MatchResult y = b.queryMatch(p[0], p[1], "", 60.0, 600.0);
            assertEquals(x.limitKmh, y.limitKmh);
            assertEquals(x.roadName, y.roadName);
            assertEquals(x.cameraLimitKmh, y.cameraLimitKmh);
            assertEquals(x.nearestCameraDistM, y.nearestCameraDistM, 0.0);
        }
    }

    private static File inApp(String path) {
        File file = new File(path);
        return file.isFile() ? file : new File("app/" + path);
    }

    static File textPackFile() {
        return inApp("speed-data/offline_vn_speed_limits.tsv.gz");
    }

    private static TrafficAlertStore.BundledVnSpeedIndex textPack() throws Exception {
        try (FileInputStream in = new FileInputStream(textPackFile())) {
            return TrafficAlertStore.loadBundledVnIndexFromAutoStream(in);
        }
    }

    private static TrafficAlertStore.BundledVnSpeedIndex open(byte[] bytes) {
        return TrafficAlertStore.BundledVnSpeedIndex.open(ByteBuffer.wrap(bytes));
    }

    /**
     * Sửa gói dạng chữ thì phải dựng lại chỉ mục: test này sẽ báo lỗi và để sẵn tệp mới trong thư mục build, chép đè lên
     * tệp trong assets là xong.
     */
    @Test
    public void prebuiltIndexIsUpToDateWithTheTextPack() throws Exception {
        TrafficAlertStore.BundledVnSpeedIndex original = textPack();
        assertTrue(original.size() > 300_000);
        byte[] expected = original.toBytes();
        File prebuilt = inApp("src/main/assets/" + TrafficAlertStore.BUNDLED_VN_INDEX_ASSET);
        byte[] shipped = prebuilt.isFile() ? Files.readAllBytes(prebuilt.toPath()) : new byte[0];
        if (!Arrays.equals(expected, shipped)) {
            File fresh = new File("build", TrafficAlertStore.BUNDLED_VN_INDEX_ASSET);
            //noinspection ResultOfMethodCallIgnored
            fresh.getParentFile().mkdirs();
            Files.write(fresh.toPath(), expected);
            fail("Chỉ mục dựng sẵn đã cũ: chép " + fresh.getAbsolutePath() + " đè lên " + prebuilt);
        }
        // Ánh xạ tệp như trên xe, kể cả khi dữ liệu nằm giữa một tệp khác.
        TrafficAlertStore.BundledVnSpeedIndex restored;
        try (FileChannel channel = new FileInputStream(prebuilt).getChannel()) {
            restored = TrafficAlertStore.BundledVnSpeedIndex.open(
                    channel.map(FileChannel.MapMode.READ_ONLY, 0, channel.size()));
        }
        assertNotNull(restored);
        assertTrue(restored.readsBackCorrectly());
        assertSameAnswers(original, restored, new double[][]{
                {21.0286, 105.7783}, {21.0293, 105.8294}, {20.9806, 105.8414}, {16.0544, 108.2022},
                {10.7769, 106.7009}, {8.66821, 106.59620}, {10.0452, 105.7469}, {0.0, 0.0}});
    }

    @Test
    public void damagedIndexIsRejected() throws Exception {
        TrafficAlertStore.BundledVnSpeedIndex idx = parse(
                "21.00\t105.80\tS\t50\tĐường Láng\t90\n21.01\t105.81\tC\t60\t\t-1\n10.50\t106.60\tS\t80\tQuốc lộ 1\n");
        byte[] good = idx.toBytes();
        assertSameAnswers(idx, open(good), new double[][]{{21.0, 105.8}, {10.5, 106.6}});
        for (int cut = good.length - 1; cut >= 0; cut -= 7) {
            assertNull("chỉ còn " + cut + "/" + good.length + " byte", open(Arrays.copyOf(good, cut)));
        }
        byte[] shiftedPoints = good.clone();
        shiftedPoints[24 + 2 * 8 + 4 * 4 + 3] ^= 0x01; // vĩ độ của điểm đầu tiên nhảy sang ô khác
        assertFalse(open(shiftedPoints).readsBackCorrectly());
        byte[] wrongCount = good.clone();
        wrongCount[7] = (byte) 0xFF; // số điểm thành số âm
        assertNull(open(wrongCount));
    }

    @Test
    public void parserAcceptsBothColumnLayoutsAndSkipsBadLines() throws Exception {
        TrafficAlertStore.BundledVnSpeedIndex idx = parse("# ghi chú\n\n"
                + "21.00\t105.80\tS\t50\t Đường Láng \t360\r\n"   // dạng mới, thừa khoảng trắng
                + "1\t21.00\t105.80\t50\tĐường Láng\n"            // dạng cũ
                + "21.00\t105.80\tC\t999\n"                        // camera, tốc độ vô lý thành 0
                + "abc\t105.80\tS\t50\tx\n"                        // tọa độ hỏng
                + "21.00\t105.80\tS\t10\tquá chậm\n"               // ngoài khoảng 20-160
                + "0\t0\tS\t50\tgốc tọa độ\n"
                + "21.00\t105.80\n"
                + "10.50\t106.60\tS\t80\tQuốc lộ 1");               // dòng cuối không xuống dòng
        assertEquals(4, idx.size());
        assertEquals(1, idx.getBundledCameraCount());
        assertEquals("rỗng, Đường Láng, Quốc lộ 1", 3, idx.getUniqueRoadNameCount());
        TrafficAlertStore.BundledVnSpeedIndex.MatchResult m = idx.queryMatch(21.0, 105.8, "", 60.0, 600.0);
        assertEquals(50, m.limitKmh);
        assertEquals("Đường Láng", m.roadName);
    }
}
