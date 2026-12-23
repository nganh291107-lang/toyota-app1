package com.car.kitkatlauncher;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Hộp thoại có ô nhập, đi kèm bàn phím của app ở một bên, giống màn hình chính.
 *
 * Bàn phím của màn hình xe bị chặn trong app ({@link SystemKeyboardGuard}), nên ô nhập nào nằm trong hộp thoại cũng
 * phải đưa qua {@link #addInput}, nếu không người lái sẽ không gõ được vào đó.
 */
final class TypingDialog extends Dialog {

    interface KeyboardListener {
        void onKeyboardShown(boolean shown);
    }

    private static final class Field {
        final EditText input;
        final OneSideKeyboardHelper.Purpose purpose;
        final Runnable onSubmit;

        Field(EditText input, OneSideKeyboardHelper.Purpose purpose, Runnable onSubmit) {
            this.input = input;
            this.purpose = purpose;
            this.onSubmit = onSubmit;
        }
    }

    static final int CARD_COLOR = 0xFF121622;
    private static final int CARD_STROKE = 0x33FFFFFF;
    /** Bàn phím rộng ngang với lúc nằm ở màn hình chính, để phím không nhỏ đi. */
    private static final float KEYBOARD_SHARE = 0.56f;
    private static final int CARD_GAP_DP = 8;
    private static final int SCREEN_MARGIN_DP = 8;
    private static final int MAX_WIDTH_DP = 1080;
    private static final int MAX_HEIGHT_DP = 480;

    /** Bàn phím của hộp thoại vừa đóng, giữ lại để lần sau mở ra ngay chứ không dựng lại hơn 50 phím. */
    private static OneSideKeyboardHelper spareKeyboard;

    private final LinearLayout frame;
    private final View content;
    private final LinearLayout keyboardCard;
    private final OneSideKeyboardHelper keyboard;
    private final List<Field> fields = new ArrayList<>();
    private Field typing;
    private KeyboardListener keyboardListener;

    /**
     * @param content     phần bên cạnh bàn phím, tự có nền
     * @param fillsHeight true: nội dung cao bằng bàn phím; false: chỉ cao vừa đủ và nằm giữa
     */
    TypingDialog(Context context, View content, boolean fillsHeight) {
        super(context);
        this.content = content;
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setCanceledOnTouchOutside(true);

        frame = new LinearLayout(context);
        frame.setOrientation(LinearLayout.HORIZONTAL);
        frame.setBaselineAligned(false);
        LinearLayout.LayoutParams contentLp = new LinearLayout.LayoutParams(0,
                fillsHeight ? ViewGroup.LayoutParams.MATCH_PARENT : ViewGroup.LayoutParams.WRAP_CONTENT,
                1f - KEYBOARD_SHARE);
        contentLp.gravity = Gravity.CENTER_VERTICAL;
        frame.addView(content, contentLp);

        keyboardCard = new LinearLayout(context);
        keyboardCard.setOrientation(LinearLayout.VERTICAL);
        keyboardCard.setBackgroundDrawable(cardBackground(context));
        keyboardCard.setPadding(dp(context, 4), dp(context, 4), dp(context, 4), dp(context, 4));
        keyboardCard.setVisibility(View.GONE);
        frame.addView(keyboardCard, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, KEYBOARD_SHARE));

        keyboard = takeKeyboard(context);
        keyboard.serve(new OneSideKeyboardHelper.HostCallback() {
            @Override
            public void onSubmit() {
                if (typing != null) typing.onSubmit.run();
            }

            @Override
            public void onCloseRequested() {
                hideKeyboard();
            }

            @Override
            public void onSwitchSide(int nextMode) {
                OneSideKeyboardHelper.saveSide(getContext(), nextMode);
                if (typing != null) typeInto(typing.input);
            }
        });

        DisplayMetrics screen = context.getResources().getDisplayMetrics();
        int[] size = windowSize(screen.widthPixels, screen.heightPixels, screen.density);
        setContentView(frame, new ViewGroup.LayoutParams(size[0], size[1]));
        Window window = getWindow();
        if (window != null) {
            SystemKeyboardGuard.block(window);
            // Toàn màn hình như cửa sổ chính, nếu không phần trên bị cắt mất một dải bằng thanh trạng thái.
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(size[0], size[1]);
        }
    }

    private static OneSideKeyboardHelper takeKeyboard(Context context) {
        OneSideKeyboardHelper spare = spareKeyboard;
        spareKeyboard = null;
        return spare != null && spare.belongsTo(context) ? spare : new OneSideKeyboardHelper(context, null);
    }

    static void forgetSpareKeyboard() {
        spareKeyboard = null;
    }

    /** Gần kín màn hình xe (1024x600), không quá to trên màn hình lớn. */
    static int[] windowSize(int screenWidthPx, int screenHeightPx, float density) {
        int margin = Math.round(2 * SCREEN_MARGIN_DP * density);
        return new int[]{
                Math.min(screenWidthPx - margin, Math.round(MAX_WIDTH_DP * density)),
                Math.min(screenHeightPx - margin, Math.round(MAX_HEIGHT_DP * density))
        };
    }

    void setKeyboardListener(KeyboardListener listener) {
        keyboardListener = listener;
    }

    /** @param onSubmit việc làm khi bấm phím cuối hàng dưới của bàn phím, hoặc phím Enter cứng */
    void addInput(EditText input, OneSideKeyboardHelper.Purpose purpose, Runnable onSubmit) {
        fields.add(new Field(input, purpose, onSubmit));
        SystemKeyboardGuard.block(input);
        input.setOnTouchListener((v, event) -> {
            // Chạm lần đầu chỉ lấy tiêu điểm chứ không thành "click", nên bắt lúc nhấc tay.
            if (event.getActionMasked() == MotionEvent.ACTION_UP) v.post(() -> typeInto(input));
            return false;
        });
        input.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus && isKeyboardShown()) typeInto(input);
        });
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (!isSubmit(actionId, event)) return false;
            onSubmit.run();
            return true;
        });
    }

    /** Phím Enter cứng gửi {@code IME_NULL} kèm sự kiện phím; bàn phím mềm (nếu có) gửi mã hành động. */
    static boolean isSubmit(int actionId, KeyEvent event) {
        if (event != null) {
            return event.getAction() == KeyEvent.ACTION_DOWN
                    && event.getRepeatCount() == 0
                    && event.getKeyCode() == KeyEvent.KEYCODE_ENTER;
        }
        return actionId == EditorInfo.IME_ACTION_SEARCH
                || actionId == EditorInfo.IME_ACTION_DONE
                || actionId == EditorInfo.IME_ACTION_NEXT;
    }

    boolean isKeyboardShown() {
        return keyboardCard.getVisibility() == View.VISIBLE;
    }

    /** Hiện bàn phím (nếu đang ẩn) và gõ vào ô này. */
    void typeInto(EditText input) {
        Field field = null;
        for (Field f : fields) {
            if (f.input == input) field = f;
        }
        if (field == null) return;
        typing = field;
        int side = OneSideKeyboardHelper.savedSide(getContext());
        placeKeyboard(side);
        keyboard.attach(keyboardCard, input, side, field.purpose);
        if (!isKeyboardShown()) {
            keyboardCard.setVisibility(View.VISIBLE);
            if (keyboardListener != null) keyboardListener.onKeyboardShown(true);
        }
        if (!input.hasFocus()) input.requestFocus();
    }

    void hideKeyboard() {
        keyboard.stopRepeatDelete();
        if (!isKeyboardShown()) return;
        keyboardCard.setVisibility(View.GONE);
        if (keyboardListener != null) keyboardListener.onKeyboardShown(false);
    }

    private void placeKeyboard(int side) {
        boolean left = side == OneSideKeyboardHelper.MODE_LEFT;
        // Dời thẻ bàn phím chứ không dời nội dung: dời nội dung thì ô đang gõ mất tiêu điểm.
        if (frame.indexOfChild(keyboardCard) != (left ? 0 : 1)) {
            frame.removeView(keyboardCard);
            frame.addView(keyboardCard, left ? 0 : 1);
        }
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) keyboardCard.getLayoutParams();
        int gap = dp(getContext(), CARD_GAP_DP);
        lp.leftMargin = left ? 0 : gap;
        lp.rightMargin = left ? gap : 0;
        keyboardCard.setLayoutParams(lp);
    }

    @Override
    protected void onStop() {
        keyboard.detach();
        spareKeyboard = keyboard;
        super.onStop();
    }

    static GradientDrawable cardBackground(Context context) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD_COLOR);
        bg.setCornerRadius(dp(context, 16));
        bg.setStroke(dp(context, 1), CARD_STROKE);
        return bg;
    }

    /** Ô nhập nền tối dùng chung cho các hộp thoại. */
    static EditText makeInput(Context context, String hint) {
        EditText ed = new EditText(context);
        ed.setHint(hint);
        ed.setHintTextColor(0xFF8E8E93);
        ed.setTextColor(0xFFFFFFFF);
        ed.setTextSize(13f);
        ed.setSingleLine(true);
        int padH = dp(context, 10);
        int padV = dp(context, 8);
        ed.setPadding(padH, padV, padH, padV);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF1F2536);
        bg.setCornerRadius(dp(context, 10));
        bg.setStroke(dp(context, 1), 0x33FFFFFF);
        ed.setBackgroundDrawable(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(context, 6);
        ed.setLayoutParams(lp);
        return ed;
    }

    /** Thẻ nhập ngắn: tiêu đề, lời nhắc, vài ô nhập và một hàng nút. */
    static final class Card {
        private final Context context;
        private final ScrollView view;
        private final LinearLayout column;
        private LinearLayout buttonRow;

        Card(Context context, String title, String note) {
            this.context = context;
            column = new LinearLayout(context);
            column.setOrientation(LinearLayout.VERTICAL);
            int pad = dp(context, 14);
            column.setPadding(pad, pad, pad, pad);
            view = new ScrollView(context);
            view.setBackgroundDrawable(cardBackground(context));
            view.addView(column, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            TextView tvTitle = new TextView(context);
            tvTitle.setText(title);
            tvTitle.setTextColor(0xFFFFFFFF);
            tvTitle.setTextSize(16f);
            tvTitle.setTypeface(tvTitle.getTypeface(), Typeface.BOLD);
            column.addView(tvTitle);
            if (note != null) {
                TextView tvNote = new TextView(context);
                tvNote.setText(note);
                tvNote.setTextColor(0xFF98A2B3);
                tvNote.setTextSize(12f);
                tvNote.setPadding(0, dp(context, 4), 0, 0);
                column.addView(tvNote);
            }
        }

        View view() {
            return view;
        }

        EditText addInput(String hint, String value) {
            EditText input = makeInput(context, hint);
            input.setTextSize(15f);
            ((LinearLayout.LayoutParams) input.getLayoutParams()).topMargin = dp(context, 10);
            if (value != null && !value.isEmpty()) {
                input.setText(value);
                input.setSelection(input.getText().length());
            }
            column.addView(input);
            return input;
        }

        /** Nút rộng hết thẻ, nằm riêng một hàng phía trên hàng nút chính. */
        void addWideButton(String label, Runnable onClick) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 40));
            lp.topMargin = dp(context, 12);
            column.addView(makeButton(label, false, onClick), lp);
        }

        void addButton(String label, boolean primary, Runnable onClick) {
            boolean first = buttonRow == null;
            if (first) {
                buttonRow = new LinearLayout(context);
                buttonRow.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rowLp.topMargin = dp(context, 12);
                column.addView(buttonRow, rowLp);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(context, 42), primary ? 1.4f : 1f);
            if (!first) lp.leftMargin = dp(context, 8);
            buttonRow.addView(makeButton(label, primary, onClick), lp);
        }

        private Button makeButton(String label, boolean primary, Runnable onClick) {
            Button button = new Button(context);
            button.setAllCaps(false);
            button.setSingleLine(true);
            button.setText(label);
            button.setTextSize(14f);
            button.setTextColor(primary ? 0xFFFFFFFF : 0xFFE5E5EA);
            button.setBackgroundResource(primary
                    ? R.drawable.bg_carplay_btn_blue : R.drawable.bg_carplay_btn_secondary);
            button.setPadding(dp(context, 8), 0, dp(context, 8), 0);
            button.setOnClickListener(v -> onClick.run());
            return button;
        }
    }

    private static int dp(Context context, int value) {
        return CarPlayIcons.dp(context, value);
    }
}
