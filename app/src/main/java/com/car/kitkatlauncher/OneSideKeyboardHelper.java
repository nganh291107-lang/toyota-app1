package com.car.kitkatlauncher;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Bàn phím của app, nằm gọn ở một bên màn hình. Đây là bàn phím duy nhất trong app: bàn phím của màn hình xe bị
 * {@link SystemKeyboardGuard} chặn. Màn hình chính dùng trực tiếp, hộp thoại dùng qua {@link TypingDialog}.
 */
public final class OneSideKeyboardHelper {

    public static final String KEY_SIDE_KB_MODE = "one_side_keyboard_mode_v1";
    public static final int MODE_RIGHT = 0;
    public static final int MODE_LEFT = 1;

    public interface HostCallback {
        /** Phím cuối hàng dưới: "Tìm", "Đường", "Lưu"... */
        void onSubmit();
        void onCloseRequested();
        void onSwitchSide(int nextMode);
    }

    /** Đang gõ để làm gì: quyết định lời nhắc, phím cuối hàng dưới và bộ ký hiệu. */
    static final class Purpose {
        static final Purpose MUSIC = new Purpose("Nhập tên bài hát, ca sĩ...", "Tìm", 0xFFFA2D48, 0xFFC81B33, false);
        static final Purpose MAP = new Purpose("Nhập điểm đến...", "Đường", 0xFF0A84FF, 0xFF0060CC, false);

        final String hint;
        final String submitLabel;
        final int submitColor;
        final int submitPressedColor;
        /** true: cần gõ được mọi ký hiệu (mật khẩu, khóa API, tên) thay cho phím tắt ".com", "https://". */
        final boolean everySymbol;

        private Purpose(String hint, String submitLabel, int submitColor, int submitPressedColor, boolean everySymbol) {
            this.hint = hint;
            this.submitLabel = submitLabel;
            this.submitColor = submitColor;
            this.submitPressedColor = submitPressedColor;
            this.everySymbol = everySymbol;
        }

        static Purpose map(String hint) {
            return new Purpose(hint, MAP.submitLabel, MAP.submitColor, MAP.submitPressedColor, false);
        }

        static Purpose text(String hint, String submitLabel) {
            return new Purpose(hint, submitLabel, 0xFF0A84FF, 0xFF0060CC, true);
        }
    }

    private static final String[] ROW_NUMS = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"};
    private static final String[] ROW_Q = {"q", "w", "e", "r", "t", "y", "u", "i", "o", "p"};
    private static final String[] ROW_A = {"a", "s", "d", "f", "g", "h", "j", "k", "l"};
    private static final String[] ROW_Z = {"z", "x", "c", "v", "b", "n", "m"};

    private static final String[] SYM_ROW2 = {"-", "/", ":", ";", "(", ")", "$", "&", "@", "\""};
    private static final String[] SYM_ROW3 = {".", ",", "?", "!", "'", "+", "=", "_", "%"};
    private static final String[] SYM_TOKENS = {"https://", "youtu.be/", ".com"};
    /** Các ký hiệu còn lại, thay cho hàng số và hàng phím tắt khi {@link Purpose#everySymbol}. */
    private static final String[] SYM_EXTRA_ROW = {"#", "*", "<", ">", "[", "]", "{", "}", "\\", "|"};
    private static final String[] SYM_EXTRA_LAST = {"^", "~", "`"};

    private final Context context;
    private HostCallback callback;
    private final Handler repeatHandler = new Handler(Looper.getMainLooper());
    /** Dựng một lần rồi dùng lại: tạo hơn 50 phím mỗi lần mở làm màn hình xe khựng lại. */
    private LinearLayout root;
    private EditText targetInput;
    private TextView previewText;
    private Button switchSideBtn;
    private Button submitKeyBtn;
    private Button symbolToggleBtn;
    private LinearLayout keyMatrix;
    private View keysLettersBox;
    private View keysSymbolsBox;
    private boolean symbolsBuiltForEverySymbol;
    private Button shiftKeyBtn;
    private final java.util.List<Button> letterButtons = new java.util.ArrayList<>();

    private boolean shiftUpper = false;
    private boolean symbolPage = false;
    private Purpose purpose = Purpose.MUSIC;
    private int currentSideMode = MODE_RIGHT;
    private Runnable activeRepeatRunnable;
    private final TextWatcher previewWatcher = new TextWatcher() {
        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
        }

        @Override
        public void afterTextChanged(Editable s) {
            syncPreview();
        }
    };

    public OneSideKeyboardHelper(Context context, HostCallback callback) {
        this.context = context;
        this.callback = callback;
    }

    /** Dùng lại bàn phím đã dựng cho chỗ mới. */
    void serve(HostCallback newCallback) {
        callback = newCallback;
    }

    boolean belongsTo(Context screen) {
        return context == screen;
    }

    /** Rời khỏi khung và ô nhập đang gõ, để hộp thoại vừa đóng được giải phóng. */
    void detach() {
        setTarget(null, purpose);
        if (root != null && root.getParent() instanceof ViewGroup) ((ViewGroup) root.getParent()).removeView(root);
        callback = null;
    }

    /** Bản cũ còn lưu số 2 = "bàn phím hệ thống"; lựa chọn đó đã bỏ nên quay về bên phải. */
    public static int normalizeMode(int mode) {
        return mode == MODE_LEFT ? MODE_LEFT : MODE_RIGHT;
    }

    static int savedSide(Context context) {
        return normalizeMode(context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_SIDE_KB_MODE, MODE_RIGHT));
    }

    static void saveSide(Context context, int mode) {
        context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_SIDE_KB_MODE, normalizeMode(mode))
                .apply();
    }

    /** Allocates a generous width ratio for the one-side keyboard on small car head units. */
    public static float computeKeyboardPaneRatio(int contentWidthDp) {
        if (contentWidthDp <= 0 || contentWidthDp < 820) {
            return 0.62f;
        }
        return 0.56f;
    }

    public static int[] computeReplaceBounds(int length, int start, int end) {
        int safeLen = Math.max(0, length);
        if (start < 0 || end < 0) {
            return new int[]{safeLen, safeLen};
        }
        int lo = Math.max(0, Math.min(safeLen, Math.min(start, end)));
        int hi = Math.max(0, Math.min(safeLen, Math.max(start, end)));
        return new int[]{lo, hi};
    }

    public static int[] computeDeleteRange(int length, int start, int end) {
        int safeLen = Math.max(0, length);
        if (safeLen == 0) return new int[]{0, 0};
        if (start < 0 || end < 0) {
            return new int[]{safeLen - 1, safeLen};
        }
        int lo = Math.max(0, Math.min(safeLen, Math.min(start, end)));
        int hi = Math.max(0, Math.min(safeLen, Math.max(start, end)));
        if (lo != hi) {
            return new int[]{lo, hi};
        }
        if (lo > 0) {
            return new int[]{lo - 1, lo};
        }
        return new int[]{0, 0};
    }

    public static void insertTextAtSelection(Editable editable, String text) {
        if (editable == null || text == null || text.isEmpty()) return;
        int start = android.text.Selection.getSelectionStart(editable);
        int end = android.text.Selection.getSelectionEnd(editable);
        int[] b = computeReplaceBounds(editable.length(), start, end);
        editable.replace(b[0], b[1], text);
    }

    public static void deleteBeforeSelection(Editable editable) {
        if (editable == null || editable.length() == 0) return;
        int start = android.text.Selection.getSelectionStart(editable);
        int end = android.text.Selection.getSelectionEnd(editable);
        int[] r = computeDeleteRange(editable.length(), start, end);
        if (r[1] > r[0]) {
            editable.delete(r[0], r[1]);
        }
    }

    /** Đặt bàn phím vào khung {@code host} và gõ vào ô {@code input}. */
    void attach(LinearLayout host, EditText input, int sideMode, Purpose newPurpose) {
        if (host == null) return;
        currentSideMode = normalizeMode(sideMode);
        if (root == null) root = buildKeyboard();
        if (root.getParent() != host) {
            if (root.getParent() instanceof ViewGroup) ((ViewGroup) root.getParent()).removeView(root);
            host.removeAllViews();
            host.addView(root, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        switchSideBtn.setText(currentSideMode == MODE_RIGHT ? "⇄ Trái" : "⇄ Phải");
        setTarget(input, newPurpose);
    }

    /** Chuyển sang gõ vào ô khác, bàn phím giữ nguyên chỗ. */
    void setTarget(EditText input, Purpose newPurpose) {
        stopRepeatDelete();
        if (input != targetInput) {
            if (targetInput != null) targetInput.removeTextChangedListener(previewWatcher);
            if (input != null) input.addTextChangedListener(previewWatcher);
            targetInput = input;
            symbolPage = false; // ô mới thì bắt đầu lại từ trang chữ thường
            if (shiftUpper) {
                shiftUpper = false;
                refreshLetterCase();
            }
        }
        setPurpose(newPurpose);
    }

    void setPurpose(Purpose newPurpose) {
        purpose = newPurpose;
        if (root == null) return;
        showKeyPage();
        syncPreview();
        submitKeyBtn.setText(purpose.submitLabel);
        submitKeyBtn.setBackgroundDrawable(makeKeyBackground(
                purpose.submitColor, purpose.submitPressedColor, 0x40FFFFFF));
    }

    private LinearLayout buildKeyboard() {
        int padH = dp(3);
        int padV = dp(4);
        LinearLayout board = new LinearLayout(context);
        board.setOrientation(LinearLayout.VERTICAL);
        board.setPadding(padH, padV, padH, padV);

        // 1. Tên, đổi bên, đóng
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(38));
        hLp.bottomMargin = dp(4);
        header.setLayoutParams(hLp);

        TextView title = new TextView(context);
        title.setText("Bàn phím 1 bên");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(13f);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.leftMargin = dp(6);
        header.addView(title, titleLp);

        switchSideBtn = buildHeaderPill("⇄ Trái", 0xFF64D2FF, 0x260A84FF);
        switchSideBtn.setOnClickListener(v -> {
            int next = (currentSideMode == MODE_RIGHT) ? MODE_LEFT : MODE_RIGHT;
            if (callback != null) callback.onSwitchSide(next);
        });
        header.addView(switchSideBtn);

        Button closeBtn = buildHeaderPill("✕", 0xFFFF6B81, 0x26FF453A);
        LinearLayout.LayoutParams clsLp = (LinearLayout.LayoutParams) closeBtn.getLayoutParams();
        clsLp.leftMargin = dp(5);
        closeBtn.setOnClickListener(v -> {
            if (callback != null) callback.onCloseRequested();
        });
        header.addView(closeBtn);
        board.addView(header);

        // 2. Dải xem trước chữ đang gõ, kèm nút xóa hết
        LinearLayout echoBar = new LinearLayout(context);
        echoBar.setOrientation(LinearLayout.HORIZONTAL);
        echoBar.setGravity(Gravity.CENTER_VERTICAL);
        echoBar.setPadding(dp(10), 0, dp(5), 0);
        GradientDrawable echoBg = new GradientDrawable();
        echoBg.setColor(0xFF0D111C);
        echoBg.setCornerRadius(dp(9));
        echoBg.setStroke(dp(1), 0x24FFFFFF);
        echoBar.setBackgroundDrawable(echoBg);
        LinearLayout.LayoutParams echoLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(40));
        echoLp.bottomMargin = dp(5);
        echoBar.setLayoutParams(echoLp);

        previewText = new TextView(context);
        previewText.setSingleLine(true);
        previewText.setEllipsize(TextUtils.TruncateAt.START);
        previewText.setTextSize(14.5f);
        echoBar.addView(previewText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button clearBtn = buildHeaderPill("Xóa", 0xFFAEAEB2, 0x1AFFFFFF);
        clearBtn.setOnClickListener(v -> {
            v.playSoundEffect(SoundEffectConstants.CLICK);
            if (targetInput != null && targetInput.getText() != null) targetInput.getText().clear();
        });
        echoBar.addView(clearBtn);
        board.addView(echoBar);

        // 3. Các phím chiếm hết phần còn lại để to và dễ bấm khi lái
        keyMatrix = new LinearLayout(context);
        keyMatrix.setOrientation(LinearLayout.VERTICAL);
        board.addView(keyMatrix, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        letterButtons.clear();
        keysLettersBox = buildLetterPages();
        keyMatrix.addView(keysLettersBox, keyPageParams());
        keyMatrix.addView(buildBottomRow(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.05f));
        return board;
    }

    private static LinearLayout.LayoutParams keyPageParams() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 4.1f);
    }

    /** Trang ký hiệu ít dùng nên chỉ dựng khi bấm tới. */
    private void showKeyPage() {
        if (keysSymbolsBox != null && symbolsBuiltForEverySymbol != purpose.everySymbol) {
            keyMatrix.removeView(keysSymbolsBox);
            keysSymbolsBox = null;
        }
        if (symbolPage && keysSymbolsBox == null) {
            symbolsBuiltForEverySymbol = purpose.everySymbol;
            keysSymbolsBox = buildSymbolPages();
            keyMatrix.addView(keysSymbolsBox, 0, keyPageParams());
        }
        keysLettersBox.setVisibility(symbolPage ? View.GONE : View.VISIBLE);
        if (keysSymbolsBox != null) keysSymbolsBox.setVisibility(symbolPage ? View.VISIBLE : View.GONE);
        symbolToggleBtn.setText(symbolPage ? "ABC" : "@#");
    }

    private void syncPreview() {
        if (previewText == null) return;
        String txt = (targetInput != null && targetInput.getText() != null)
                ? targetInput.getText().toString() : "";
        if (txt.isEmpty()) {
            previewText.setText(purpose.hint);
            previewText.setTextColor(0xFF7D8590);
        } else {
            previewText.setText(txt + "|");
            previewText.setTextColor(0xFFFFFFFF);
        }
    }

    private LinearLayout buildLetterPages() {
        LinearLayout page = new LinearLayout(context);
        page.setOrientation(LinearLayout.VERTICAL);

        page.addView(buildUniformCharRow(ROW_NUMS, false, false), rowParams());
        page.addView(buildUniformCharRow(ROW_Q, true, false), rowParams());
        page.addView(buildUniformCharRow(ROW_A, true, true), rowParams());

        LinearLayout rowZ = new LinearLayout(context);
        rowZ.setOrientation(LinearLayout.HORIZONTAL);
        rowZ.setGravity(Gravity.CENTER_VERTICAL);
        shiftKeyBtn = buildActionKey("⇧", 1.15f, 0xFF232836, 0xFF394156);
        shiftKeyBtn.setOnClickListener(v -> {
            v.playSoundEffect(SoundEffectConstants.CLICK);
            shiftUpper = !shiftUpper;
            refreshLetterCase();
        });
        rowZ.addView(shiftKeyBtn);
        for (String ch : ROW_Z) {
            Button b = buildCharKey(ch, true);
            letterButtons.add(b);
            rowZ.addView(b);
        }
        Button delBtn = buildBackspaceKey(1.22f);
        rowZ.addView(delBtn);
        page.addView(rowZ, rowParams());
        return page;
    }

    /** Các hàng phím của trang ký hiệu, chưa kể phím xóa ở cuối hàng dưới cùng. */
    static String[][] symbolRows(boolean everySymbol) {
        return everySymbol
                ? new String[][]{SYM_EXTRA_ROW, SYM_ROW2, SYM_ROW3, SYM_EXTRA_LAST}
                : new String[][]{ROW_NUMS, SYM_ROW2, SYM_ROW3, SYM_TOKENS};
    }

    /** Mọi chữ, số và ký hiệu gõ được, để bài test kiểm tra không thiếu ký tự nào. */
    static String typeableCharacters(boolean everySymbol) {
        StringBuilder all = new StringBuilder(" ");
        for (String[] row : new String[][]{ROW_NUMS, ROW_Q, ROW_A, ROW_Z}) {
            for (String key : row) all.append(key).append(key.toUpperCase(java.util.Locale.ROOT));
        }
        for (String[] row : symbolRows(everySymbol)) {
            for (String key : row) all.append(key);
        }
        return all.toString();
    }

    private LinearLayout buildSymbolPages() {
        LinearLayout page = new LinearLayout(context);
        page.setOrientation(LinearLayout.VERTICAL);

        String[][] rows = symbolRows(purpose.everySymbol);
        page.addView(buildUniformCharRow(rows[0], false, false), rowParams());
        page.addView(buildUniformCharRow(rows[1], false, false), rowParams());
        page.addView(buildUniformCharRow(rows[2], false, true), rowParams());

        LinearLayout row4 = new LinearLayout(context);
        row4.setOrientation(LinearLayout.HORIZONTAL);
        row4.setGravity(Gravity.CENTER_VERTICAL);
        for (final String token : rows[3]) {
            Button tokBtn = buildActionKey(token, 2.0f, 0xFF252B3B, 0xFF3B455E);
            tokBtn.setTextSize(token.length() > 1 ? 12.5f : 23f);
            tokBtn.setOnClickListener(v -> {
                v.playSoundEffect(SoundEffectConstants.CLICK);
                insertIntoTarget(token);
            });
            row4.addView(tokBtn);
        }
        row4.addView(buildBackspaceKey(1.45f));
        page.addView(row4, rowParams());
        return page;
    }

    private LinearLayout buildBottomRow() {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        symbolToggleBtn = buildActionKey("@#", 1.45f, 0xFF232836, 0xFF394156);
        symbolToggleBtn.setTextSize(17.5f);
        symbolToggleBtn.setOnClickListener(v -> {
            v.playSoundEffect(SoundEffectConstants.CLICK);
            symbolPage = !symbolPage;
            showKeyPage();
        });
        row.addView(symbolToggleBtn);

        Button space = buildActionKey("Khoảng trắng", 4.2f, 0xFF2D3344, 0xFF454E68);
        space.setTextSize(18f);
        space.setOnClickListener(v -> {
            v.playSoundEffect(SoundEffectConstants.CLICK);
            insertIntoTarget(" ");
        });
        row.addView(space);

        submitKeyBtn = buildActionKey(purpose.submitLabel, 2.35f, purpose.submitColor, purpose.submitPressedColor);
        submitKeyBtn.setTextSize(18.5f);
        submitKeyBtn.setOnClickListener(v -> {
            v.playSoundEffect(SoundEffectConstants.CLICK);
            if (callback != null) callback.onSubmit();
        });
        row.addView(submitKeyBtn);
        return row;
    }

    private LinearLayout buildUniformCharRow(String[] chars, boolean isLetters, boolean staggered) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (staggered) {
            row.addView(new View(context), new LinearLayout.LayoutParams(0, 1, 0.08f));
        }
        for (String ch : chars) {
            Button b = buildCharKey(ch, isLetters);
            if (isLetters) letterButtons.add(b);
            row.addView(b);
        }
        if (staggered) {
            row.addView(new View(context), new LinearLayout.LayoutParams(0, 1, 0.08f));
        }
        return row;
    }

    private LinearLayout.LayoutParams rowParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        lp.topMargin = dp(3);
        return lp;
    }

    private Button buildCharKey(final String baseChar, final boolean letter) {
        Button b = new Button(context);
        b.setAllCaps(false);
        b.setSingleLine(true);
        b.setIncludeFontPadding(false);
        b.setMinWidth(0);
        b.setMinHeight(0);
        b.setPadding(0, 0, 0, 0);
        b.setText(letter && shiftUpper ? baseChar.toUpperCase(java.util.Locale.ROOT) : baseChar);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(23f);
        b.setTypeface(b.getTypeface(), Typeface.BOLD);
        b.setTag(baseChar);
        b.setBackgroundDrawable(makeKeyBackground(0xFF2B3142, 0xFF4B5570, 0x22FFFFFF));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        int gap = dp(1);
        lp.leftMargin = gap;
        lp.rightMargin = gap;
        b.setLayoutParams(lp);

        b.setOnClickListener(v -> {
            v.playSoundEffect(SoundEffectConstants.CLICK);
            String val = (letter && shiftUpper) ? baseChar.toUpperCase(java.util.Locale.ROOT) : baseChar;
            insertIntoTarget(val);
            if (letter && shiftUpper) {
                shiftUpper = false;
                refreshLetterCase();
            }
        });
        return b;
    }

    private Button buildActionKey(String label, float weight, int normalColor, int pressedColor) {
        Button b = new Button(context);
        b.setAllCaps(false);
        b.setSingleLine(true);
        b.setIncludeFontPadding(false);
        b.setMinWidth(0);
        b.setMinHeight(0);
        b.setPadding(dp(4), 0, dp(4), 0);
        b.setText(label);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(20f);
        b.setTypeface(b.getTypeface(), Typeface.BOLD);
        b.setBackgroundDrawable(makeKeyBackground(normalColor, pressedColor, 0x26FFFFFF));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        int gap = dp(1);
        lp.leftMargin = gap;
        lp.rightMargin = gap;
        b.setLayoutParams(lp);
        return b;
    }

    private Button buildBackspaceKey(float weight) {
        Button del = buildActionKey("⌫", weight, 0xFF232836, 0xFF474E63);
        del.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.setPressed(true);
                    v.playSoundEffect(SoundEffectConstants.CLICK);
                    deleteOneChar();
                    stopRepeatDelete();
                    activeRepeatRunnable = new Runnable() {
                        @Override
                        public void run() {
                            deleteOneChar();
                            repeatHandler.postDelayed(this, 65L);
                        }
                    };
                    repeatHandler.postDelayed(activeRepeatRunnable, 340L);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    stopRepeatDelete();
                    return true;
                default:
                    return false;
            }
        });
        return del;
    }

    public void stopRepeatDelete() {
        if (activeRepeatRunnable != null) {
            repeatHandler.removeCallbacks(activeRepeatRunnable);
            activeRepeatRunnable = null;
        }
    }

    private void insertIntoTarget(String ch) {
        if (targetInput == null || targetInput.getText() == null) return;
        insertTextAtSelection(targetInput.getText(), ch);
    }

    private void deleteOneChar() {
        if (targetInput == null || targetInput.getText() == null) return;
        deleteBeforeSelection(targetInput.getText());
    }

    private void refreshLetterCase() {
        for (Button b : letterButtons) {
            Object tag = b.getTag();
            if (tag instanceof String) {
                String s = (String) tag;
                b.setText(shiftUpper ? s.toUpperCase(java.util.Locale.ROOT) : s);
            }
        }
        if (shiftKeyBtn != null) {
            shiftKeyBtn.setBackgroundDrawable(makeKeyBackground(
                    shiftUpper ? 0xFF0A84FF : 0xFF232836,
                    0xFF394156,
                    0x26FFFFFF));
        }
    }

    private Button buildHeaderPill(String label, int textColor, int bgColor) {
        Button btn = new Button(context);
        btn.setAllCaps(false);
        btn.setSingleLine(true);
        btn.setMinWidth(0);
        btn.setMinHeight(0);
        btn.setPadding(dp(11), 0, dp(11), 0);
        btn.setText(label);
        btn.setTextColor(textColor);
        btn.setTextSize(12f);
        btn.setTypeface(btn.getTypeface(), Typeface.BOLD);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(14));
        btn.setBackgroundDrawable(bg);
        btn.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)));
        return btn;
    }

    private StateListDrawable makeKeyBackground(int normal, int pressed, int stroke) {
        GradientDrawable def = new GradientDrawable();
        def.setColor(normal);
        def.setCornerRadius(dp(8));
        def.setStroke(dp(1), stroke);

        GradientDrawable prs = new GradientDrawable();
        prs.setColor(pressed);
        prs.setCornerRadius(dp(8));
        prs.setStroke(dp(1), 0x55FFFFFF);

        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[]{android.R.attr.state_pressed}, prs);
        sld.addState(new int[]{}, def);
        return sld;
    }

    private int dp(int v) {
        return CarPlayIcons.dp(context, v);
    }
}
