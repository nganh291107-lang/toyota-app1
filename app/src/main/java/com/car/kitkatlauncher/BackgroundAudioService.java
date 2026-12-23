package com.car.kitkatlauncher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.view.KeyEvent;

/**
 * Foreground Media Service that keeps music/YouTube playback and ExoPlayer/WebView alive
 * when the driver switches out of CarKitKatLauncher to Bluetooth, Maps, or other apps.
 */
public class BackgroundAudioService extends Service {

    public static final String ACTION_SYNC = "com.car.kitkatlauncher.BG_AUDIO_SYNC";
    public static final String ACTION_STOP = "com.car.kitkatlauncher.BG_AUDIO_STOP";
    public static final String ACTION_MEDIA_CMD = "com.car.kitkatlauncher.BG_AUDIO_CMD";

    public static final String EXTRA_PLAYING = "playing";
    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_SUB = "sub";
    public static final String EXTRA_BT_PARALLEL = "bt_parallel";
    public static final String EXTRA_KEY_CODE = "key_code";

    private static final String CHANNEL_ID = "car_bg_audio_channel";
    private static final int NOTIF_ID = 1043;

    private static volatile boolean serviceRunning = false;
    private static volatile String lastTitle = "YouTube CarPlay";
    private static volatile String lastSub = "Đang phát nền";
    private static volatile boolean lastPlaying = false;
    private static volatile boolean lastBtParallel = true;

    public static boolean isRunning() {
        return serviceRunning;
    }

    public static void syncPlayback(
            Context ctx,
            boolean shouldRunForeground,
            boolean isPlaying,
            String title,
            String sub,
            boolean btParallelEnabled) {
        if (ctx == null) return;
        lastTitle = (title != null && !title.trim().isEmpty()) ? title.trim() : "YouTube CarPlay";
        lastSub = (sub != null && !sub.trim().isEmpty()) ? sub.trim() : "Âm thanh xe";
        lastPlaying = isPlaying;
        lastBtParallel = btParallelEnabled;

        if (!shouldRunForeground) {
            if (serviceRunning) {
                stopService(ctx);
            }
            return;
        }
        Intent intent = new Intent(ctx.getApplicationContext(), BackgroundAudioService.class);
        intent.setAction(ACTION_SYNC);
        intent.putExtra(EXTRA_PLAYING, isPlaying);
        intent.putExtra(EXTRA_TITLE, lastTitle);
        intent.putExtra(EXTRA_SUB, lastSub);
        intent.putExtra(EXTRA_BT_PARALLEL, btParallelEnabled);
        try {
            if (Build.VERSION.SDK_INT >= 26 && !serviceRunning) {
                ctx.getApplicationContext().startForegroundService(intent);
            } else {
                ctx.getApplicationContext().startService(intent);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void stopService(Context ctx) {
        if (ctx == null) return;
        try {
            ctx.getApplicationContext().stopService(
                    new Intent(ctx.getApplicationContext(), BackgroundAudioService.class));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        serviceRunning = true;
        updateForegroundNotification();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();
            if (ACTION_STOP.equals(action)) {
                stopForegroundCompat();
                stopSelf();
                return START_NOT_STICKY;
            }
            if (ACTION_MEDIA_CMD.equals(action)) {
                int keyCode = intent.getIntExtra(EXTRA_KEY_CODE, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
                MediaButtonReceiver.dispatchKeyCode(keyCode);
                return START_STICKY;
            }
            if (intent.hasExtra(EXTRA_TITLE)) {
                lastTitle = intent.getStringExtra(EXTRA_TITLE);
            }
            if (intent.hasExtra(EXTRA_SUB)) {
                lastSub = intent.getStringExtra(EXTRA_SUB);
            }
            lastPlaying = intent.getBooleanExtra(EXTRA_PLAYING, lastPlaying);
            lastBtParallel = intent.getBooleanExtra(EXTRA_BT_PARALLEL, lastBtParallel);
        }
        updateForegroundNotification();
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        serviceRunning = false;
        stopForegroundCompat();
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    private void stopForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= 24) {
                stopForeground(STOP_FOREGROUND_REMOVE);
            } else {
                stopForeground(true);
            }
        } catch (Throwable ignored) {
        }
    }

    @SuppressWarnings("deprecation")
    private void updateForegroundNotification() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL_ID,
                        "Phát nhạc nền & Bluetooth song song",
                        NotificationManager.IMPORTANCE_LOW
                );
                ch.setShowBadge(false);
                ch.setSound(null, null);
                nm.createNotificationChannel(ch);
            }
        }

        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            piFlags |= PendingIntent.FLAG_IMMUTABLE;
        }
        Intent openApp = new Intent(this, MainActivity.class);
        openApp.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent contentPi = PendingIntent.getActivity(this, 0, openApp, piFlags);

        String modeLabel = lastBtParallel
                ? "Phát nền • Song song Bluetooth"
                : "Phát nền • Chạm để mở";
        String body = (lastSub != null && !lastSub.isEmpty())
                ? (lastSub + " • " + modeLabel)
                : modeLabel;

        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        builder.setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(lastTitle != null ? lastTitle : "YouTube CarPlay")
                .setContentText(body)
                .setContentIntent(contentPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true);

        PendingIntent prevPi = makeCmdIntent(10, KeyEvent.KEYCODE_MEDIA_PREVIOUS, piFlags);
        PendingIntent togglePi = makeCmdIntent(11, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, piFlags);
        PendingIntent nextPi = makeCmdIntent(12, KeyEvent.KEYCODE_MEDIA_NEXT, piFlags);
        builder.addAction(android.R.drawable.ic_media_previous, "Trước", prevPi);
        builder.addAction(
                lastPlaying ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                lastPlaying ? "Dừng" : "Phát",
                togglePi);
        builder.addAction(android.R.drawable.ic_media_next, "Tiếp", nextPi);

        try {
            startForeground(NOTIF_ID, builder.build());
        } catch (Throwable ignored) {
        }
    }

    private PendingIntent makeCmdIntent(int requestCode, int keyCode, int piFlags) {
        Intent i = new Intent(this, BackgroundAudioService.class);
        i.setAction(ACTION_MEDIA_CMD);
        i.putExtra(EXTRA_KEY_CODE, keyCode);
        return PendingIntent.getService(this, requestCode, i, piFlags);
    }
}
