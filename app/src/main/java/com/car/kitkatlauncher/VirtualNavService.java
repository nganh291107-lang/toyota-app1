package com.car.kitkatlauncher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.Toast;

/**
 * Floating left-edge Virtual Navigation overlay (Back, Home, Recents, Volume+, Volume-, Collapse)
 * rendered across all applications for car head units lacking physical hardware navigation keys.
 * Uses TYPE_APPLICATION_OVERLAY on Android 8+ and TYPE_PHONE on Android 4.1..7.1.
 */
public class VirtualNavService extends Service {

    public static final String ACTION_START_OR_SYNC = "com.car.kitkatlauncher.VNAV_SYNC";
    public static final String ACTION_STOP = "com.car.kitkatlauncher.VNAV_STOP";
    private static final String CHANNEL_ID = "car_virtual_nav_channel";
    private static final int NOTIF_ID = 1043;
    private static final String PREF_Y = "virtual_nav_y_px";

    private static volatile VirtualNavService activeInstance;

    private WindowManager windowManager;
    private WindowManager.LayoutParams layoutParams;
    private VirtualNavBarView navBarView;
    private AudioManager audioManager;
    private boolean attached = false;
    private int touchSlop = 12;

    public static void syncOverlay(Context ctx, boolean enabled) {
        if (ctx == null) return;
        if (!enabled || !SpeedBubbleService.canDrawSystemOverlay(ctx)) {
            stopOverlay(ctx);
            return;
        }
        Intent intent = new Intent(ctx, VirtualNavService.class);
        intent.setAction(ACTION_START_OR_SYNC);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                ctx.startForegroundService(intent);
            } else {
                ctx.startService(intent);
            }
        } catch (Exception ignored) {
        }
    }

    public static void stopOverlay(Context ctx) {
        if (ctx == null) return;
        try {
            ctx.stopService(new Intent(ctx, VirtualNavService.class));
        } catch (Exception ignored) {
        }
    }

    public static boolean isRunning() {
        return activeInstance != null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        activeInstance = this;
        touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        ensureForegroundIfNeeded();
        attachOverlayWindow();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        ensureForegroundIfNeeded();
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!SpeedBubbleService.canDrawSystemOverlay(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        attachOverlayWindow();
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        activeInstance = null;
        detachOverlayWindow();
        super.onDestroy();
    }

    private void ensureForegroundIfNeeded() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    "Phím ảo bên trái màn hình",
                    NotificationManager.IMPORTANCE_LOW
            );
            ch.setShowBadge(false);
            ch.setSound(null, null);
            nm.createNotificationChannel(ch);
        }
        Intent openApp = new Intent(this, MainActivity.class);
        openApp.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            piFlags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getActivity(this, 1, openApp, piFlags);

        Notification notif = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Toyota • Phím ảo mép trái")
                .setContentText("Vuốt hoặc chạm mép trái để mở thanh phím")
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
        startForeground(NOTIF_ID, notif);
    }

    private void attachOverlayWindow() {
        if (!SpeedBubbleService.canDrawSystemOverlay(this)) return;
        if (attached && navBarView != null) {
            return;
        }
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (windowManager == null) return;

        navBarView = new VirtualNavBarView(this);
        SharedPreferences prefs = getSharedPreferences(MainActivity.PREFS_NAME, MODE_PRIVATE);
        int defaultY = Math.max(CarPlayIcons.dp(this, 48),
                getResources().getDisplayMetrics().heightPixels / 2 - navBarView.getCollapsedHeightPx() / 2);
        int savedY = prefs.getInt(PREF_Y, defaultY);

        int winType = Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        layoutParams = new WindowManager.LayoutParams(
                navBarView.getCollapsedWidthPx(),
                navBarView.getCollapsedHeightPx(),
                winType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        layoutParams.gravity = Gravity.TOP | Gravity.START;
        layoutParams.x = 0;
        layoutParams.y = clampY(savedY, navBarView.getCollapsedHeightPx());

        setupTouchHandling(navBarView);
        try {
            windowManager.addView(navBarView, layoutParams);
            attached = true;
        } catch (Exception e) {
            attached = false;
        }
    }

    private void setupTouchHandling(final VirtualNavBarView bar) {
        bar.setOnTouchListener(new View.OnTouchListener() {
            private float downRawX;
            private float downRawY;
            private int startY;
            private boolean draggingY;
            private int activeSlot = -1;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downRawX = event.getRawX();
                        downRawY = event.getRawY();
                        startY = layoutParams.y;
                        draggingY = false;
                        if (bar.isExpanded()) {
                            activeSlot = bar.hitTestSlot(event.getY());
                            bar.setPressedSlot(activeSlot);
                        } else {
                            activeSlot = -1;
                        }
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = event.getRawX() - downRawX;
                        float dy = event.getRawY() - downRawY;
                        if (!bar.isExpanded()) {
                            if (dx > touchSlop * 1.4f && Math.abs(dx) > Math.abs(dy)) {
                                setBarExpanded(true);
                                return true;
                            }
                            if (!draggingY && Math.abs(dy) > touchSlop) {
                                draggingY = true;
                            }
                            if (draggingY && attached && windowManager != null) {
                                layoutParams.y = clampY(Math.round(startY + dy), bar.getCollapsedHeightPx());
                                try {
                                    windowManager.updateViewLayout(bar, layoutParams);
                                } catch (Exception ignored) {
                                }
                            }
                        } else {
                            int slotNow = bar.hitTestSlot(event.getY());
                            if (Math.abs(dy) > touchSlop || slotNow != activeSlot) {
                                bar.setPressedSlot(slotNow);
                            }
                            if (dx < -touchSlop * 2f) {
                                setBarExpanded(false);
                                activeSlot = -1;
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!bar.isExpanded()) {
                            if (draggingY) {
                                getSharedPreferences(MainActivity.PREFS_NAME, MODE_PRIVATE)
                                        .edit()
                                        .putInt(PREF_Y, layoutParams.y)
                                        .apply();
                            } else {
                                setBarExpanded(true);
                            }
                        } else {
                            int upSlot = bar.hitTestSlot(event.getY());
                            bar.setPressedSlot(-1);
                            if (upSlot >= 0 && upSlot == activeSlot) {
                                dispatchSlotAction(upSlot);
                            }
                        }
                        activeSlot = -1;
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        bar.setPressedSlot(-1);
                        activeSlot = -1;
                        return true;
                    default:
                        return false;
                }
            }
        });
    }

    private void setBarExpanded(boolean expand) {
        if (navBarView == null || layoutParams == null || windowManager == null || !attached) return;
        int oldH = navBarView.isExpanded() ? navBarView.getExpandedHeightPx() : navBarView.getCollapsedHeightPx();
        navBarView.setExpanded(expand);
        int newW = expand ? navBarView.getExpandedWidthPx() : navBarView.getCollapsedWidthPx();
        int newH = expand ? navBarView.getExpandedHeightPx() : navBarView.getCollapsedHeightPx();
        int centerY = layoutParams.y + oldH / 2;
        layoutParams.width = newW;
        layoutParams.height = newH;
        layoutParams.y = clampY(centerY - newH / 2, newH);
        try {
            windowManager.updateViewLayout(navBarView, layoutParams);
        } catch (Exception ignored) {
        }
    }

    private int clampY(int targetY, int viewHeight) {
        int screenH = getResources().getDisplayMetrics().heightPixels;
        int maxY = Math.max(0, screenH - viewHeight);
        return Math.max(0, Math.min(maxY, targetY));
    }

    private void dispatchSlotAction(int slot) {
        switch (slot) {
            case VirtualNavBarView.SLOT_BACK:
                if (CarNavAccessibilityService.performBack()) {
                    return;
                }
                if (MainActivity.tryDispatchVirtualBack()) {
                    return;
                }
                Toast.makeText(this,
                        "Hãy bật Trợ năng 'Toyota' để phím Quay lại hoạt động trên mọi app",
                        Toast.LENGTH_LONG).show();
                openAccessibilityPrompt();
                break;
            case VirtualNavBarView.SLOT_HOME:
                if (!CarNavAccessibilityService.performHome()) {
                    Intent home = new Intent(this, MainActivity.class);
                    home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    try {
                        startActivity(home);
                    } catch (Exception ignored) {
                    }
                }
                break;
            case VirtualNavBarView.SLOT_RECENTS:
                if (!CarNavAccessibilityService.performRecents()) {
                    Intent gridIntent = new Intent(this, MainActivity.class);
                    gridIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    gridIntent.putExtra(MainActivity.EXTRA_OPEN_APP_GRID, true);
                    try {
                        startActivity(gridIntent);
                    } catch (Exception ignored) {
                    }
                }
                break;
            case VirtualNavBarView.SLOT_VOL_UP:
                if (audioManager != null) {
                    try {
                        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                                AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
                    } catch (Exception ignored) {
                    }
                }
                break;
            case VirtualNavBarView.SLOT_VOL_DOWN:
                if (audioManager != null) {
                    try {
                        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                                AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
                    } catch (Exception ignored) {
                    }
                }
                break;
            case VirtualNavBarView.SLOT_COLLAPSE:
                setBarExpanded(false);
                break;
        }
    }

    private void openAccessibilityPrompt() {
        try {
            Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception ignored) {
        }
    }

    private void detachOverlayWindow() {
        if (windowManager != null && navBarView != null && attached) {
            try {
                windowManager.removeView(navBarView);
            } catch (Exception ignored) {
            }
        }
        attached = false;
        navBarView = null;
    }
}
