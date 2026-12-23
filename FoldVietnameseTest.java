package com.car.kitkatlauncher;

import org.junit.Test;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Random;

import static org.junit.Assert.assertEquals;

public class FoldVietnameseTest {

    /** Cách viết gốc, đúng nhưng chậm: bản mới phải cho kết quả y hệt. */
    private static String reference(String input) {
        String s = input.trim().replace('đ', 'd').replace('Đ', 'D');
        return Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "").toLowerCase(Locale.ROOT);
    }

    @Test
    public void vietnameseNames() {
        assertEquals("duong luong ngoc quyen", RouteResolver.foldVietnamese("  Đường Lương Ngọc Quyến "));
        assertEquals("tp. ho chi minh", RouteResolver.foldVietnamese("TP. Hồ Chí Minh"));
        assertEquals("ha noi", RouteResolver.foldVietnamese(Normalizer.normalize("Hà Nội", Normalizer.Form.NFD)));
        assertEquals("", RouteResolver.foldVietnamese(null));
    }

    @Test
    public void everyCharacterMatchesTheReference() {
        for (int c = 0; c < 0xD800; c++) {
            String text = "a" + (char) c + "B";
            assertEquals("U+" + Integer.toHexString(c), reference(text), RouteResolver.foldVietnamese(text));
        }
    }

    @Test
    public void mixedTextMatchesTheReference() {
        String letters = "ĂÂĐÊÔƠƯăâđêôơưáàảãạắằẳẵặấầẩẫậéèẻẽẹếềểễệíìỉĩịóòỏõọốồổỗộớờởỡợúùủũụứừửữựýỳỷỹỵ"
                + "ABCxyz0123 .,-/()\u0301\u0309\u0323ßİŒΣбあ";
        Random random = new Random(4);
        for (int i = 0; i < 20_000; i++) {
            StringBuilder text = new StringBuilder();
            for (int k = random.nextInt(24); k > 0; k--) text.append(letters.charAt(random.nextInt(letters.length())));
            assertEquals(reference(text.toString()), RouteResolver.foldVietnamese(text.toString()));
        }
    }
}
