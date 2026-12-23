package com.car.kitkatlauncher;

import android.graphics.Bitmap;
import android.graphics.Canvas;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Một nhãn trên bản đồ đã vẽ sẵn thành ảnh nhỏ. Chữ có viền, ô bo góc, biểu tượng vẽ bằng CPU rất chậm mà hầu như không
 * đổi, nên vẽ một lần rồi mỗi khung hình chỉ dán ảnh vào chỗ mới.
 */
final class MapSprite {

    final Bitmap image;
    /** Góc trên bên trái của ảnh, tính từ điểm gắn trên bản đồ. */
    final int left;
    final int top;

    MapSprite(Bitmap image, int left, int top) {
        this.image = image;
        this.left = left;
        this.top = top;
    }

    /** Vẽ nội dung với gốc tọa độ đặt đúng ở điểm gắn. */
    interface Painter {
        void paint(Canvas canvas);
    }

    /** @return null nếu máy không còn đủ bộ nhớ */
    static MapSprite render(float left, float top, float right, float bottom, Painter painter) {
        int l = (int) Math.floor(left);
        int t = (int) Math.floor(top);
        int w = Math.max(1, (int) Math.ceil(right) - l);
        int h = Math.max(1, (int) Math.ceil(bottom) - t);
        try {
            Bitmap image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(image);
            canvas.translate(-l, -t);
            painter.paint(canvas);
            return new MapSprite(image, l, t);
        } catch (OutOfMemoryError lowMemory) {
            return null;
        }
    }

    void draw(Canvas canvas, float x, float y) {
        canvas.drawBitmap(image, Math.round(x) + left, Math.round(y) + top, null);
    }

    /** Những nhãn mới dùng gần đây; nhãn lâu không thấy thì bỏ. Chỉ một luồng được dùng. */
    static final class Cache {
        private final Map<String, MapSprite> sprites;

        Cache(final int max) {
            sprites = new LinkedHashMap<String, MapSprite>(max, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, MapSprite> eldest) {
                    return size() > max;
                }
            };
        }

        MapSprite get(String key) {
            return sprites.get(key);
        }

        MapSprite put(String key, MapSprite sprite) {
            if (sprite != null) sprites.put(key, sprite);
            return sprite;
        }

        void clear() {
            sprites.clear();
        }
    }
}
