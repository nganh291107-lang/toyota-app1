package com.car.kitkatlauncher;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.PixelFormat;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.Toast;

/**
 * Floating draggable Speed Bubble overlay shown across all apps (Google Maps, Radio, Home, etc.).
 * Uses TYPE_APPLICATION_OVERLAY on Android 8+ and TYPE_PHONE on Android 4.1..7.1 (including AC8227 API 17).
 */
public class SpeedBubbleService extends Service {

    public static final String ACTION_START_OR_SYNC = "com.car.kitkatlauncher.SPEED_SYNC";
    public static final String ACTION_STOP = "com.car.kitkatlauncher.SPEED_STOP";
    public static final String EXTRA_VISIBLE = "visible";

    private static final String CHANNEL_ID = "car_speed_bubble_channel";
    private static final int NOTIF_ID = 1042;
    private static final String PREF_X = "overlay_bubble_x";
    private static final String PREF_Y = "overlay_bubble_y";

    private static volatile SpeedBubbleService activeInstance;
    private static volatile int sharedSpeedKmh = 0;

    private WindowManager windowManager;
    private WindowManager.LayoutParams layoutParams;
    private SpeedBubbleView bubbleView;
    private LocationManager locationManager;
    private final GpsStabilizer gpsStabilizer = new GpsStabilizer();
    private boolean bubbleAttached = false;
    private boolean overlayVisible = true;
    private int touchSlop = 12;

    private final LocationListener serviceGpsListener = new LocationListener() {
        @Override
        public void onLocationChanged(Location location) {
            if (!gpsStabilizer.acceptLiveFix(location)) return;
            int offset = getSharedPreferences(MainActivity.PREFS_NAME, MODE_PRIVATE)
                    .getInt(MainActivity.KEY_GPS_SPEED_OFFSET, 0);
            sharedSpeedKmh = TripTelemetryTracker.adjustSpeedWithOffset(gpsStabilizer.speedKmh, offset);
            refreshBubbleUi();
        }

        @Override
        public void onStatusChanged(String provider, int status, Bundle extras) {
        }

        @Override
        public void onProviderEnabled(String provider) {
        }

        @Override
        public void onProviderDisabled(String provider) {
        }
    };

    public static boolean canDrawSystemOverlay(Context ctx) {
        if (Build.VERSION.SDK_INT < 23) return true;
        return Settings.canDrawOverlays(ctx);
    }

    public static boolean isServiceRunning() {
        return activeInstance != null;
    }

    public static void pushSpeed(int speedKmh) {
        sharedSpeedKmh = Math.max(0, speedKmh);
        SpeedBubbleService svc = activeInstance;
        if (svc != null && svc.bubbleView != null) {
            svc.bubbleView.post(svc::refreshBubbleUi);
        }
    }

    public static void syncOverlay(Context ctx, boolean visible, int speedKmh) {
        sharedSpeedKmh = Math.max(0, speedKmh);
        if (!canDrawSystemOverlay(ctx)) return;
        Intent intent = new Intent(ctx, SpeedBubbleService.class);
        intent.setAction(ACTION_START_OR_SYNC);
        intent.putExtra(EXTRA_VISIBLE, visible);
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
        try {
            ctx.stopService(new Intent(ctx, SpeedBubbleService.class));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        activeInstance = this;
        touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        ensureForegroundIfNeeded();
        attachOverlayWindow();
        startServiceGpsIfPermitted();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        ensureForegroundIfNeeded();
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        overlayVisible = intent == null || intent.getBooleanExtra(EXTRA_VISIBLE, true);
        if (!canDrawSystemOverlay(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        attachOverlayWindow();
        refreshBubbleUi();
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        activeInstance = null;
        stopServiceGps();
        detachOverlayWindow();
        super.onDestroy();
    }

    private void ensureForegroundIfNeeded() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    "Bong bóng tốc độ",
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
        PendingIntent pi = PendingIntent.getActivity(this, 0, openApp, piFlags);

        Notification notif = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Toyota • Tốc độ nổi")
                .setContentText("Chạm để mở lại Toyota")
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
        startForeground(NOTIF_ID, notif);
    }

    private void attachOverlayWindow() {
        if (!canDrawSystemOverlay(this)) return;
        if (bubbleAttached && bubbleView != null) {
            bubbleView.setVisibility(overlayVisible ? View.VISIBLE : View.GONE);
            return;
        }
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (windowManager == null) return;

        int sizePx = CarPlayIcons.dp(this, 68);
        SharedPreferences prefs = getSharedPreferences(MainActivity.PREFS_NAME, MODE_PRIVATE);
        int savedX = prefs.getInt(PREF_X, CarPlayIcons.dp(this, 18));
        int savedY = prefs.getInt(PREF_Y, CarPlayIcons.dp(this, 96));

        int winType = Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        layoutParams = new WindowManager.LayoutParams(
                sizePx,
                sizePx,
                winType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        layoutParams.gravity = Gravity.TOP | Gravity.END;
        layoutParams.x = savedX;
        layoutParams.y = savedY;

        bubbleView = new SpeedBubbleView(this);
        bubbleView.setSpeedData(sharedSpeedKmh, true);
        bubbleView.setVisibility(overlayVisible ? View.VISIBLE : View.GONE);
        setupBubbleTouch(bubbleView);

        try {
            windowManager.addView(bubbleView, layoutParams);
            bubbleAttached = true;
        } catch (Exception e) {
            bubbleAttached = false;
        }
    }

    private void setupBubbleTouch(final SpeedBubbleView view) {
        view.setOnTouchListener(new View.OnTouchListener() {
            private int startX;
            private int startY;
            private float downRawX;
            private float downRawY;
            private boolean dragged;
            private long downTime;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = layoutParams.x;
                        startY = layoutParams.y;
                        downRawX = event.getRawX();
                        downRawY = event.getRawY();
                        downTime = System.currentTimeMillis();
                        dragged = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = event.getRawX() - downRawX;
                        float dy = event.getRawY() - downRawY;
                        if (!dragged && (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop)) {
                            dragged = true;
                        }
                        if (dragged && windowManager != null && bubbleAttached) {
                            // Gravity TOP|END: x is distance from right edge
                            layoutParams.x = Math.max(0, Math.round(startX - dx));
                            layoutParams.y = Math.max(0, Math.round(startY + dy));
                            try {
                                windowManager.updateViewLayout(bubbleView, layoutParams);
                            } catch (Exception ignored) {
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (dragged) {
                            getSharedPreferences(MainActivity.PREFS_NAME, MODE_PRIVATE)
                                    .edit()
                                    .putInt(PREF_X, layoutParams.x)
                                    .putInt(PREF_Y, layoutParams.y)
                                    .apply();
                        } else if (System.currentTimeMillis() - downTime > 750L) {
                            getSharedPreferences(MainActivity.PREFS_NAME, MODE_PRIVATE)
                                    .edit()
                                    .putBoolean(MainActivity.KEY_SYS_SPEED_BUBBLE, false)
                                    .apply();
                            Toast.makeText(SpeedBubbleService.this,
                                    "Đã tắt bong bóng tốc độ nổi", Toast.LENGTH_SHORT).show();
                            stopSelf();
                        } else {
                            Intent back = new Intent(SpeedBubbleService.this, MainActivity.class);
                            back.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                            try {
                                startActivity(back);
                            } catch (Exception ignored) {
                            }
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
    }

    private void detachOverlayWindow() {
        if (windowManager != null && bubbleView != null && bubbleAttached) {
            try {
                windowManager.removeView(bubbleView);
            } catch (Exception ignored) {
            }
        }
        bubbleAttached = false;
        bubbleView = null;
    }

    private void refreshBubbleUi() {
        if (bubbleView == null) return;
        bubbleView.setSpeedData(sharedSpeedKmh, true);
        bubbleView.setVisibility(overlayVisible ? View.VISIBLE : View.GONE);
    }

    private void startServiceGpsIfPermitted() {
        try {
            if (Build.VERSION.SDK_INT >= 23
                    && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
            if (locationManager != null && locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER, 1000L, 0f, serviceGpsListener);
            }
        } catch (Exception ignored) {
        }
    }

    private void stopServiceGps() {
        try {
            if (locationManager != null) {
                locationManager.removeUpdates(serviceGpsListener);
            }
        } catch (Exception ignored) {
        }
    }
}
