package com.car.kitkatlauncher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.view.KeyEvent;

/**
 * Receives hardware Steering Wheel Controls (SWC) & Bluetooth AVRCP media button broadcasts
 * (Android 4.1+ registerMediaButtonEventReceiver and Android 5.0+ MediaSession).
 */
public class MediaButtonReceiver extends BroadcastReceiver {

    public interface MediaKeyHandler {
        void onMediaKey(int keyCode);
    }

    private static volatile MediaKeyHandler activeHandler;

    public static void setActiveHandler(MediaKeyHandler handler) {
        activeHandler = handler;
    }

    public static void dispatchKeyCode(int keyCode) {
        MediaKeyHandler handler = activeHandler;
        if (handler != null && isHandledMediaKey(keyCode)) {
            handler.onMediaKey(keyCode);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_MEDIA_BUTTON.equals(intent.getAction())) {
            return;
        }
        KeyEvent ev = intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
        if (ev == null || ev.getAction() != KeyEvent.ACTION_DOWN || ev.getRepeatCount() != 0) {
            return;
        }
        MediaKeyHandler handler = activeHandler;
        int keyCode = ev.getKeyCode();
        if (handler != null && isHandledMediaKey(keyCode)) {
            handler.onMediaKey(keyCode);
            if (isOrderedBroadcast()) {
                abortBroadcast();
            }
        }
    }

    public static boolean isHandledMediaKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_MEDIA_NEXT
                || keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS
                || keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                || keyCode == KeyEvent.KEYCODE_MEDIA_PLAY
                || keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE
                || keyCode == KeyEvent.KEYCODE_MEDIA_STOP
                || keyCode == KeyEvent.KEYCODE_HEADSETHOOK
                || keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD
                || keyCode == KeyEvent.KEYCODE_MEDIA_REWIND;
    }
}
