package com.car.kitkatlauncher;

import org.junit.Assert;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class OneSideKeyboardHelperTest {

    @Test
    public void testModeNormalizationDefaultsAndBounds() {
        Assert.assertEquals(OneSideKeyboardHelper.MODE_RIGHT,
                OneSideKeyboardHelper.normalizeMode(OneSideKeyboardHelper.MODE_RIGHT));
        Assert.assertEquals(OneSideKeyboardHelper.MODE_LEFT,
                OneSideKeyboardHelper.normalizeMode(OneSideKeyboardHelper.MODE_LEFT));
        Assert.assertEquals("bản cũ lưu 2 = bàn phím hệ thống, lựa chọn đó đã bỏ",
                OneSideKeyboardHelper.MODE_RIGHT, OneSideKeyboardHelper.normalizeMode(2));
        Assert.assertEquals(OneSideKeyboardHelper.MODE_RIGHT,
                OneSideKeyboardHelper.normalizeMode(-1));
        Assert.assertEquals(OneSideKeyboardHelper.MODE_RIGHT,
                OneSideKeyboardHelper.normalizeMode(99));

        Assert.assertEquals(0.62f, OneSideKeyboardHelper.computeKeyboardPaneRatio(720), 0.001f);
        Assert.assertEquals(0.56f, OneSideKeyboardHelper.computeKeyboardPaneRatio(1024), 0.001f);
    }

    @Test
    public void testCursorReplaceAndDeleteRanges() {
        // Unfocused / invalid selection inserts at end or deletes trailing char
        Assert.assertArrayEquals(new int[]{5, 5}, OneSideKeyboardHelper.computeReplaceBounds(5, -1, -1));
        Assert.assertArrayEquals(new int[]{4, 5}, OneSideKeyboardHelper.computeDeleteRange(5, -1, -1));

        // Middle insertion & selection replacement
        Assert.assertArrayEquals(new int[]{2, 4}, OneSideKeyboardHelper.computeReplaceBounds(8, 4, 2));
        Assert.assertArrayEquals(new int[]{2, 4}, OneSideKeyboardHelper.computeDeleteRange(8, 4, 2));

        // Cursor at index 3 deletes index 2..3; cursor at 0 deletes nothing
        Assert.assertArrayEquals(new int[]{2, 3}, OneSideKeyboardHelper.computeDeleteRange(5, 3, 3));
        Assert.assertArrayEquals(new int[]{0, 0}, OneSideKeyboardHelper.computeDeleteRange(5, 0, 0));
        Assert.assertArrayEquals(new int[]{0, 0}, OneSideKeyboardHelper.computeDeleteRange(0, 0, 0));
    }

    @Test
    public void everyKeyOfAPasswordCanBeTyped() {
        String keys = OneSideKeyboardHelper.typeableCharacters(true);
        for (char c = ' '; c <= '~'; c++) {
            Assert.assertTrue("thiếu phím " + c, keys.indexOf(c) >= 0);
        }
        String searchKeys = OneSideKeyboardHelper.typeableCharacters(false);
        for (String shortcut : new String[]{"https://", ".com", "0", "/", "?", "="}) {
            Assert.assertTrue("ô tìm kiếm thiếu " + shortcut, searchKeys.contains(shortcut));
        }
        Assert.assertEquals("mọi trang có cùng số hàng", OneSideKeyboardHelper.symbolRows(true).length,
                OneSideKeyboardHelper.symbolRows(false).length);
    }

    @Test
    public void typingDialogFitsTheCarScreen() {
        Assert.assertArrayEquals("1024x600, 160 dpi",
                new int[]{1008, 480}, TypingDialog.windowSize(1024, 600, 1f));
        int[] car = TypingDialog.windowSize(1024, 600, 1.33f);
        Assert.assertTrue(car[0] < 1024 && car[0] > 990);
        Assert.assertTrue("phải nằm gọn trong 600 điểm", car[1] < 600 && car[1] > 560);
        Assert.assertArrayEquals("màn lớn thì không phình ra quá",
                new int[]{1620, 720}, TypingDialog.windowSize(1920, 1080, 1.5f));
    }

    /**
     * Bàn phím của màn hình xe hay lỗi nên không được bật lên ở bất cứ đâu trong app. Android không có cách nào thử
     * điều này ngoài máy thật, nên đọc thẳng mã nguồn: không nơi nào gọi bàn phím hệ thống, và mọi nơi có ô nhập
     * đều đi qua bàn phím của app.
     */
    @Test
    public void noScreenOpensTheSystemKeyboard() throws Exception {
        File[] sources = new File("src/main/java/com/car/kitkatlauncher").listFiles();
        Assert.assertNotNull("chạy test từ thư mục app", sources);
        int inputs = 0;
        for (File source : sources) {
            if (!source.getName().endsWith(".java")) continue;
            String code = new String(Files.readAllBytes(source.toPath()), StandardCharsets.UTF_8);
            for (String banned : new String[]{"showSoftInput(", "toggleSoftInput",
                    "clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM"}) {
                Assert.assertFalse(source.getName() + " bật bàn phím hệ thống: " + banned, code.contains(banned));
            }
            if (source.getName().equals("TypingDialog.java")) continue;
            int made = count(code, "new EditText(") + count(code, "TypingDialog.makeInput(")
                    + count(code, "card.addInput(");
            int wired = count(code, "dialog.addInput(") + count(code, "dlg.addInput(");
            Assert.assertEquals(source.getName() + " có ô nhập chưa nối với bàn phím của app", made, wired);
            inputs += made;
        }
        Assert.assertEquals("3 ô tìm đường, tên danh sách/kênh, khóa API, tên và mật khẩu Wi-Fi", 7, inputs);
    }

    private static int count(String text, String part) {
        int n = 0;
        for (int at = text.indexOf(part); at >= 0; at = text.indexOf(part, at + part.length())) n++;
        return n;
    }
}
