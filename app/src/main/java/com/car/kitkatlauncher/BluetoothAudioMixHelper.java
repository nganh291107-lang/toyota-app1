package com.car.kitkatlauncher;

import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHeadset;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.util.List;

/**
 * Coordinates parallel Bluetooth + app playback without exclusive audio-focus fights,
 * detects Bluetooth HFP/SCO, A2DP Sink, external voice/nav prompts, and built-in map TTS,
 * then smoothly attenuates app volume ("duck") and gradually swells it back to normal.
 */
public final class BluetoothAudioMixHelper {

    public static final int REASON_VOICE_NAV = 1;
    public static final int REASON_FOCUS_TRANSIENT = 1 << 1;
    public static final int REASON_BT_SCO_HFP = 1 << 2;
    public static final int REASON_BT_A2DP_SINK = 1 << 3;
    public static final int REASON_EXTERNAL_VOICE = 1 << 4;

    public static final String ACTION_A2DP_SINK_PLAYING_CHANGED =
            "android.bluetooth.a2dp-sink.profile.action.PLAYING_STATE_CHANGED";
    public static final String ACTION_HFP_CLIENT_AUDIO_STATE_CHANGED =
            "android.bluetooth.headsetclient.profile.action.AUDIO_STATE_CHANGED";
    public static final String EXTRA_PROFILE_STATE = "android.bluetooth.profile.extra.STATE";
    public static final int A2DP_SINK_STATE_PLAYING = 10;
    public static final int HFP_CLIENT_STATE_AUDIO_CONNECTING = 1;
    public static final int HFP_CLIENT_STATE_AUDIO_CONNECTED = 2;

    public interface VolumeSink {
        void onMixedVolumeChanged(float volume, boolean ducking);
    }

    /**
     * Pure-Java smooth fade-down / tail-hold / gradual fade-up state machine (unit-testable on JVM).
     */
    public static final class DuckMixController {

        public static final float NORMAL_VOLUME = 1.0f;
        public static final float DUCK_VOLUME = 0.16f;
        public static final long TAIL_HOLD_MS = 500L;
        public static final long FADE_DOWN_MS = 260L;
        public static final long FADE_UP_MS = 1200L;
        public static final long UNKNOWN_FOCUS_LOSS_MAX_HOLD_MS = 6500L;
        public static final long TRANSIENT_FOCUS_MAX_HOLD_MS = 15000L;

        private int activeMask = 0;
        private long lastReasonClearedAtMs = 0L;
        private long focusDuckDeadlineMs = 0L;
        private float currentVolume = NORMAL_VOLUME;
        private float startVolume = NORMAL_VOLUME;
        private float targetVolume = NORMAL_VOLUME;
        private long animStartMs = 0L;
        private long animDurationMs = 0L;
        private boolean awaitingTailHold = false;

        public synchronized void setReasonActive(int reasonBit, boolean active, long nowMs) {
            if (active) {
                boolean wasClear = (activeMask == 0);
                activeMask |= reasonBit;
                awaitingTailHold = false;
                if (wasClear || Math.abs(targetVolume - DUCK_VOLUME) > 0.001f) {
                    beginRamp(DUCK_VOLUME, FADE_DOWN_MS, nowMs);
                }
            } else {
                if ((reasonBit & REASON_FOCUS_TRANSIENT) != 0) {
                    focusDuckDeadlineMs = 0L;
                }
                activeMask &= ~reasonBit;
                if (activeMask == 0 && (currentVolume < NORMAL_VOLUME - 0.002f || targetVolume < NORMAL_VOLUME - 0.002f)) {
                    awaitingTailHold = true;
                    lastReasonClearedAtMs = nowMs;
                    targetVolume = currentVolume;
                    animDurationMs = 0L;
                }
            }
        }

        public synchronized void triggerTransientFocusDuck(long maxHoldMs, long nowMs) {
            long deadline = maxHoldMs > 0L ? (nowMs + maxHoldMs) : 0L;
            if (deadline > focusDuckDeadlineMs) {
                focusDuckDeadlineMs = deadline;
            }
            setReasonActive(REASON_FOCUS_TRANSIENT, true, nowMs);
        }

        public synchronized boolean step(long nowMs) {
            if ((activeMask & REASON_FOCUS_TRANSIENT) != 0
                    && focusDuckDeadlineMs > 0L
                    && nowMs >= focusDuckDeadlineMs) {
                setReasonActive(REASON_FOCUS_TRANSIENT, false, nowMs);
            }

            if (activeMask == 0 && awaitingTailHold) {
                if (nowMs - lastReasonClearedAtMs >= TAIL_HOLD_MS) {
                    awaitingTailHold = false;
                    beginRamp(NORMAL_VOLUME, FADE_UP_MS, nowMs);
                } else {
                    return true;
                }
            }

            if (Math.abs(currentVolume - targetVolume) <= 0.002f || animDurationMs <= 0L) {
                currentVolume = targetVolume;
                return awaitingTailHold;
            }

            long elapsed = Math.max(0L, nowMs - animStartMs);
            float t = Math.min(1f, elapsed / (float) animDurationMs);
            float eased;
            if (targetVolume < startVolume) {
                // Quick ease-out fade down so spoken alert words are immediately clear.
                eased = 1f - (1f - t) * (1f - t);
            } else {
                // Smooth cubic swell back up to full music volume.
                eased = t < 0.5f
                        ? 4f * t * t * t
                        : 1f - (float) Math.pow(-2f * t + 2f, 3f) / 2f;
            }
            currentVolume = clampVolume(startVolume + (targetVolume - startVolume) * eased);
            if (t >= 1f) {
                currentVolume = targetVolume;
                animDurationMs = 0L;
                return awaitingTailHold;
            }
            return true;
        }

        private void beginRamp(float newTarget, long durationMs, long nowMs) {
            targetVolume = clampVolume(newTarget);
            if (Math.abs(currentVolume - targetVolume) <= 0.002f) {
                currentVolume = targetVolume;
                startVolume = targetVolume;
                animDurationMs = 0L;
                return;
            }
            startVolume = currentVolume;
            animStartMs = nowMs;
            animDurationMs = Math.max(1L, durationMs);
        }

        private static float clampVolume(float v) {
            return Math.max(DUCK_VOLUME, Math.min(NORMAL_VOLUME, v));
        }

        public synchronized float getCurrentVolume() {
            return currentVolume;
        }

        public synchronized int getActiveMask() {
            return activeMask;
        }

        public synchronized boolean isDucking() {
            return activeMask != 0 || awaitingTailHold || currentVolume < NORMAL_VOLUME - 0.005f;
        }

        public synchronized void reset() {
            activeMask = 0;
            lastReasonClearedAtMs = 0L;
            focusDuckDeadlineMs = 0L;
            currentVolume = NORMAL_VOLUME;
            startVolume = NORMAL_VOLUME;
            targetVolume = NORMAL_VOLUME;
            animStartMs = 0L;
            animDurationMs = 0L;
            awaitingTailHold = false;
        }
    }

    public static boolean shouldPauseOnPermanentFocusLoss(boolean btParallelEnabled) {
        return !btParallelEnabled;
    }

    public static boolean shouldClaimExclusiveAudioFocus(boolean btParallelEnabled) {
        return !btParallelEnabled;
    }

    private final Context appContext;
    private final AudioManager audioManager;
    private final Handler mainHandler;
    private final VolumeSink volumeSink;
    private final DuckMixController duckController = new DuckMixController();

    private boolean registered = false;
    private float lastAppliedVolume = DuckMixController.NORMAL_VOLUME;
    private boolean lastReportedDucking = false;
    private Object playbackCallbackObj;

    private final Runnable animTickTask = new Runnable() {
        @Override
        public void run() {
            long now = SystemClock.uptimeMillis();
            boolean more = duckController.step(now);
            dispatchVolumeIfChanged();
            if (more) {
                mainHandler.postDelayed(this, 33L);
            }
        }
    };

    private final Runnable pollScoSafetyTask = new Runnable() {
        @Override
        public void run() {
            if (!registered) return;
            syncAudioManagerCallOrScoState();
            if (duckController.isDucking()) {
                mainHandler.postDelayed(this, 650L);
            }
        }
    };

    private final BroadcastReceiver btAudioReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;
            String action = intent.getAction();
            if (AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED.equals(action)) {
                int state = intent.getIntExtra(
                        AudioManager.EXTRA_SCO_AUDIO_STATE,
                        AudioManager.SCO_AUDIO_STATE_DISCONNECTED);
                boolean active = (state == AudioManager.SCO_AUDIO_STATE_CONNECTED
                        || state == AudioManager.SCO_AUDIO_STATE_CONNECTING);
                setDuckReason(REASON_BT_SCO_HFP, active);
            } else if (BluetoothHeadset.ACTION_AUDIO_STATE_CHANGED.equals(action)) {
                int state = intent.getIntExtra(
                        BluetoothHeadset.EXTRA_STATE,
                        BluetoothHeadset.STATE_AUDIO_DISCONNECTED);
                boolean active = (state == BluetoothHeadset.STATE_AUDIO_CONNECTED
                        || state == BluetoothHeadset.STATE_AUDIO_CONNECTING);
                setDuckReason(REASON_BT_SCO_HFP, active);
            } else if (ACTION_HFP_CLIENT_AUDIO_STATE_CHANGED.equals(action)) {
                int state = intent.getIntExtra(EXTRA_PROFILE_STATE, 0);
                boolean active = (state == HFP_CLIENT_STATE_AUDIO_CONNECTED
                        || state == HFP_CLIENT_STATE_AUDIO_CONNECTING);
                setDuckReason(REASON_BT_SCO_HFP, active);
            } else if (ACTION_A2DP_SINK_PLAYING_CHANGED.equals(action)) {
                int state = intent.getIntExtra(EXTRA_PROFILE_STATE, 11);
                setDuckReason(REASON_BT_A2DP_SINK, state == A2DP_SINK_STATE_PLAYING);
            } else if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(action)) {
                int state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_OFF);
                if (state == BluetoothAdapter.STATE_OFF || state == BluetoothAdapter.STATE_TURNING_OFF) {
                    setDuckReason(REASON_BT_SCO_HFP, false);
                    setDuckReason(REASON_BT_A2DP_SINK, false);
                }
            }
        }
    };

    public BluetoothAudioMixHelper(Context context, AudioManager audioManager, VolumeSink volumeSink) {
        this.appContext = context.getApplicationContext();
        this.audioManager = audioManager;
        this.mainHandler = new Handler(Looper.getMainLooper());
        this.volumeSink = volumeSink;
    }

    public void start() {
        if (registered) return;
        registered = true;
        IntentFilter filter = new IntentFilter();
        filter.addAction(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED);
        filter.addAction(BluetoothHeadset.ACTION_AUDIO_STATE_CHANGED);
        filter.addAction(ACTION_HFP_CLIENT_AUDIO_STATE_CHANGED);
        filter.addAction(ACTION_A2DP_SINK_PLAYING_CHANGED);
        filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        try {
            appContext.registerReceiver(btAudioReceiver, filter);
        } catch (Throwable ignored) {
        }
        registerExternalPlaybackMonitor();
        syncAudioManagerCallOrScoState();
    }

    public void stop() {
        if (!registered) return;
        registered = false;
        mainHandler.removeCallbacks(animTickTask);
        mainHandler.removeCallbacks(pollScoSafetyTask);
        try {
            appContext.unregisterReceiver(btAudioReceiver);
        } catch (Throwable ignored) {
        }
        unregisterExternalPlaybackMonitor();
        duckController.reset();
        lastAppliedVolume = DuckMixController.NORMAL_VOLUME;
        lastReportedDucking = false;
    }

    public void setVoiceNavDucking(boolean speaking) {
        setDuckReason(REASON_VOICE_NAV, speaking);
    }

    public void onAudioFocusChange(int focusChange, boolean btParallelEnabled) {
        if (focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK
                || focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            long now = SystemClock.uptimeMillis();
            duckController.triggerTransientFocusDuck(DuckMixController.TRANSIENT_FOCUS_MAX_HOLD_MS, now);
            syncAudioManagerCallOrScoState();
            scheduleAnimation();
        } else if (focusChange == AudioManager.AUDIOFOCUS_LOSS) {
            if (btParallelEnabled) {
                // Keep playing in parallel; softly duck briefly for any sudden alert and recover automatically.
                long now = SystemClock.uptimeMillis();
                duckController.triggerTransientFocusDuck(DuckMixController.UNKNOWN_FOCUS_LOSS_MAX_HOLD_MS, now);
                syncAudioManagerCallOrScoState();
                scheduleAnimation();
            }
        } else if (focusChange == AudioManager.AUDIOFOCUS_GAIN) {
            setDuckReason(REASON_FOCUS_TRANSIENT, false);
        }
    }

    public void setDuckReason(int reasonBit, boolean active) {
        long now = SystemClock.uptimeMillis();
        duckController.setReasonActive(reasonBit, active, now);
        scheduleAnimation();
    }

    public float getCurrentMixedVolume() {
        return duckController.getCurrentVolume();
    }

    public boolean isDuckingActive() {
        return duckController.isDucking();
    }

    private void scheduleAnimation() {
        mainHandler.removeCallbacks(animTickTask);
        mainHandler.post(animTickTask);
        mainHandler.removeCallbacks(pollScoSafetyTask);
        if (duckController.isDucking()) {
            mainHandler.postDelayed(pollScoSafetyTask, 650L);
        }
    }

    private void dispatchVolumeIfChanged() {
        float vol = duckController.getCurrentVolume();
        boolean ducking = duckController.isDucking();
        if (Math.abs(vol - lastAppliedVolume) >= 0.005f || ducking != lastReportedDucking) {
            lastAppliedVolume = vol;
            lastReportedDucking = ducking;
            if (volumeSink != null) {
                volumeSink.onMixedVolumeChanged(vol, ducking);
            }
        }
    }

    private void syncAudioManagerCallOrScoState() {
        if (audioManager == null) return;
        boolean scoOrCallActive = false;
        try {
            int mode = audioManager.getMode();
            scoOrCallActive = audioManager.isBluetoothScoOn()
                    || mode == AudioManager.MODE_IN_CALL
                    || mode == AudioManager.MODE_IN_COMMUNICATION
                    || mode == AudioManager.MODE_RINGTONE;
        } catch (Throwable ignored) {
        }
        int mask = duckController.getActiveMask();
        boolean hadSco = (mask & REASON_BT_SCO_HFP) != 0;
        if (scoOrCallActive != hadSco) {
            setDuckReason(REASON_BT_SCO_HFP, scoOrCallActive);
        }
    }

    private void registerExternalPlaybackMonitor() {
        if (Build.VERSION.SDK_INT < 26 || audioManager == null) return;
        try {
            AudioManager.AudioPlaybackCallback cb = new AudioManager.AudioPlaybackCallback() {
                @Override
                public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> configs) {
                    boolean externalPrompt = hasExternalPromptPlayback(configs);
                    setDuckReason(REASON_EXTERNAL_VOICE, externalPrompt);
                }
            };
            playbackCallbackObj = cb;
            audioManager.registerAudioPlaybackCallback(cb, mainHandler);
        } catch (Throwable ignored) {
            playbackCallbackObj = null;
        }
    }

    private void unregisterExternalPlaybackMonitor() {
        if (Build.VERSION.SDK_INT < 26 || audioManager == null || playbackCallbackObj == null) return;
        try {
            audioManager.unregisterAudioPlaybackCallback((AudioManager.AudioPlaybackCallback) playbackCallbackObj);
        } catch (Throwable ignored) {
        }
        playbackCallbackObj = null;
    }

    private static boolean hasExternalPromptPlayback(List<AudioPlaybackConfiguration> configs) {
        if (Build.VERSION.SDK_INT < 26 || configs == null || configs.isEmpty()) return false;
        for (AudioPlaybackConfiguration cfg : configs) {
            if (cfg == null) continue;
            AudioAttributes attrs = cfg.getAudioAttributes();
            if (attrs == null) continue;
            int usage = attrs.getUsage();
            if (usage == AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE
                    || usage == AudioAttributes.USAGE_VOICE_COMMUNICATION
                    || usage == AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING
                    || usage == AudioAttributes.USAGE_ASSISTANT
                    || usage == AudioAttributes.USAGE_ALARM
                    || usage == AudioAttributes.USAGE_NOTIFICATION_RINGTONE) {
                return true;
            }
        }
        return false;
    }

    /**
     * Connects car head-unit receiving profiles (A2DP_SINK=11, HEADSET_CLIENT=16) as well as
     * classic A2DP/HEADSET/PAN so phone calls and traffic-sign alerts over Bluetooth stay ready.
     */
    public static void connectHeadUnitBluetoothProfiles(
            final Context context,
            final BluetoothAdapter adapter,
            final BluetoothDevice device,
            final Runnable onSecurityOrConnectError) {
        if (context == null || adapter == null || device == null) return;
        CarHotspotHelper.connectBluetoothPan(context, device);
        int[] profiles = new int[]{
                11, // BluetoothProfile.A2DP_SINK (head unit receives A2DP audio from phone)
                16, // BluetoothProfile.HEADSET_CLIENT (head unit receives HFP voice/alerts from phone)
                BluetoothProfile.A2DP,
                BluetoothProfile.HEADSET
        };
        final Context appCtx = context.getApplicationContext();
        for (final int profileType : profiles) {
            try {
                adapter.getProfileProxy(appCtx, new BluetoothProfile.ServiceListener() {
                    @Override
                    public void onServiceConnected(int profile, BluetoothProfile proxy) {
                        try {
                            java.lang.reflect.Method connectMethod =
                                    proxy.getClass().getMethod("connect", BluetoothDevice.class);
                            connectMethod.setAccessible(true);
                            connectMethod.invoke(proxy, device);
                        } catch (SecurityException ignored) {
                        } catch (Exception ignored) {
                        }
                        try {
                            adapter.closeProfileProxy(profile, proxy);
                        } catch (SecurityException ignored) {
                        } catch (Exception ignored) {
                        }
                    }

                    @Override
                    public void onServiceDisconnected(int profile) {
                    }
                }, profileType);
            } catch (SecurityException e) {
                if (profileType == BluetoothProfile.A2DP && onSecurityOrConnectError != null) {
                    onSecurityOrConnectError.run();
                }
            } catch (Exception e) {
                if (profileType == BluetoothProfile.A2DP && onSecurityOrConnectError != null) {
                    onSecurityOrConnectError.run();
                }
            }
        }
    }

    public static void showTrafficAlertBtGuideDialog(Context context) {
        if (context == null) return;
        String msg = "• App đã BẬT chế độ Song song Bluetooth (Mix BT):\n"
                + "  - Không cướp AudioFocus của Bluetooth hay app khác.\n"
                + "  - Khi mở Bluetooth hoặc rời màn hình launcher, nhạc nền vẫn phát liên tục qua Dịch vụ nền.\n"
                + "  - Khi nhận giọng báo qua Bluetooth HFP / Android BT / Chỉ đường, nhạc app sẽ tự nhỏ mượt xuống 16% và to dần lại bình thường.\n\n"
                + "• Mẹo quan trọng cho app cảnh báo biển báo trên điện thoại (Vietmap, GSpeed, Radarbot...):\n"
                + "  1. Trong cài đặt âm thanh của app cảnh báo trên điện thoại, hãy bật mục 'Phát âm thanh qua Bluetooth HFP / Cuộc gọi điện thoại' để giọng cảnh báo chen vào loa xe ngay cả khi đang mở nhạc trên đầu xe.\n"
                + "  2. Lưu ý phần cứng đầu xe: một số đầu Android có App Bluetooth gốc đóng chip BT khi bấm thoát khỏi App BT. Nếu đầu xe bạn bị đóng kênh nhạc BT A2DP khi thoát App BT, hãy dùng kênh HFP trên điện thoại hoặc cài app cảnh báo trực tiếp lên đầu xe (dùng Hotspot từ ĐT) để Android trộn tiếng 100%.";
        try {
            new AlertDialog.Builder(context)
                    .setTitle("Nghe nhạc + Cảnh báo Bluetooth song song")
                    .setMessage(msg)
                    .setPositiveButton("Đã hiểu", null)
                    .show();
        } catch (Throwable ignored) {
        }
    }
}
