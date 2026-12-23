package com.car.kitkatlauncher;

import android.content.Context;
import android.os.Build;
import android.os.ResultReceiver;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

import java.lang.reflect.Field;

/**
 * Giữ cho bàn phím của màn hình xe không bao giờ bật lên khi đang ở trong app; mọi ô nhập dùng bàn phím của app
 * ({@link OneSideKeyboardHelper}, {@link TypingDialog}).
 *
 * Chặn ở mức cửa sổ mới chắc: {@code EditText.setShowSoftInputOnFocus} chỉ có từ Android 5, trong khi đầu xe chạy
 * Android 4.2, nên trước đây chạm vào ô tìm kiếm là bàn phím của màn hình vẫn nhảy ra.
 */
final class SystemKeyboardGuard {

    private SystemKeyboardGuard() {
    }

    /**
     * Cửa sổ vẫn nhận chạm và phím cứng như thường, nhưng hệ thống không coi nó là nơi cần bàn phím.
     * Phải gọi cho từng cửa sổ (màn hình chính, từng hộp thoại), tốt nhất là trước khi cửa sổ hiện ra.
     */
    static void block(Window window) {
        if (window == null) return;
        window.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
    }

    /**
     * Quay về app từ một app khác đang mở bàn phím (gõ dở trong Google Maps rồi bấm Home): Android cũ chỉ tự cất bàn
     * phím khi cửa sổ mới là nơi nhận bàn phím, mà cửa sổ của app thì không, nên bàn phím kia có thể nằm lại đè lên
     * màn hình. Nhờ thẳng dịch vụ bàn phím cất nó đi. Gọi khi cửa sổ chính vừa được chọn.
     */
    static void putAwayLeftover(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) return; // hệ thống mới tự lo, và cấm cách gọi này
        try {
            Object manager = context.getSystemService(Context.INPUT_METHOD_SERVICE);
            Class.forName("com.android.internal.view.IInputMethodManager")
                    .getMethod("hideSoftInput", Class.forName("com.android.internal.view.IInputMethodClient"),
                            int.class, ResultReceiver.class)
                    .invoke(hiddenField(manager, "mService"), hiddenField(manager, "mClient"), 0, null);
        } catch (Exception | LinkageError notThisRom) {
            // Hãng làm đầu xe sửa mất chỗ này thì thôi, người lái tự cất bàn phím.
        }
    }

    private static Object hiddenField(Object owner, String name) throws Exception {
        Field field = InputMethodManager.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    /** Lớp chặn thứ hai, cho máy có bàn phím tự ý bật theo ô nhập. */
    static void block(EditText input) {
        if (input == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            input.setShowSoftInputOnFocus(false);
            return;
        }
        // Android 4.x có sẵn hàm này nhưng để ẩn, và 4.1 đặt tên khác. Không gọi được cũng không sao: đã chặn ở cửa sổ.
        for (String name : new String[]{"setShowSoftInputOnFocus", "setSoftInputShownOnFocus"}) {
            try {
                EditText.class.getMethod(name, boolean.class).invoke(input, false);
                return;
            } catch (Exception | LinkageError tryNext) {
                // Thử tên còn lại.
            }
        }
    }
}
