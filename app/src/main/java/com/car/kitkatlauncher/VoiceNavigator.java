package com.car.kitkatlauncher;

import android.annotation.TargetApi;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Self-contained Vietnamese navigation voice engine (API 16+).
 * Fetches & caches Google Vietnamese female MP3 prompts via OkHttp + plays via MediaPlayer
 * with smooth music ducking, falling back to on-device Vietnamese TextToSpeech or soft chime
 * so stripped ROMs (AC8227 Android 4.2.2, BlueStacks) always speak clearly.
 */
public final class VoiceNavigator {

    public interface DuckListener {
        void onVoiceSpeakingChanged(boolean speaking);
    }

    public static final int VOICE_PROFILE_NORTH_FEMALE = 0;
    public static final int VOICE_PROFILE_SOUTH_FEMALE = 2;
    public static final int DEFAULT_VOICE_PROFILE = VOICE_PROFILE_NORTH_FEMALE;

    public static final String ASSET_DIR_NORTH_FEMALE = "voice_vi_bac_nu";
    public static final String ASSET_DIR_SOUTH_FEMALE = "voice_vi_nam_nu";
    public static final String ASSET_DIR_DEFAULT = ASSET_DIR_NORTH_FEMALE;
    public static final String CACHE_PACK_PREFIX = "pack_v4_";
    public static final int MAX_PENDING_QUEUE = 4;
    private static final String ALERT_CHIME_CLIP = "alert_chime.mp3";
    private static final String CHIME_PREFIX = "\u0001CHIME:";

    private static final int MAX_CACHED_CLIPS = 360;
    private static final String TTS_URL_PRIMARY =
            "https://translate.google.com/translate_tts?ie=UTF-8&client=tw-ob&tl=vi&q=";
    private static final String TTS_URL_FALLBACK =
            "https://translate.googleapis.com/translate_tts?ie=UTF-8&client=gtx&tl=vi&q=";

    private static final Pattern PAT_QL = Pattern.compile("(?<![\\p{L}\\p{N}])QL\\.?\\s*(\\d+[A-Za-z]?)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern PAT_DT = Pattern.compile("(?<![\\p{L}\\p{N}])ĐT\\.?\\s*(\\d+[A-Za-z]?)\\b", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern PAT_TL = Pattern.compile("(?<![\\p{L}\\p{N}])TL\\.?\\s*(\\d+[A-Za-z]?)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern PAT_CT = Pattern.compile("(?<![\\p{L}\\p{N}])CT\\.?\\s*(\\d+)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern PAT_ROUNDABOUT_EXIT = Pattern.compile("lối(?: ra)? thứ\\s+(\\d+)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern PAT_METERS = Pattern.compile("(\\d+)\\s*mét", Pattern.CASE_INSENSITIVE);
    private static final Pattern PAT_KM_TENTH = Pattern.compile("(\\d+)\\s*phẩy\\s*(\\d+)\\s*ki lô mét", Pattern.CASE_INSENSITIVE);
    private static final Pattern PAT_KM = Pattern.compile("(\\d+)\\s*ki lô mét", Pattern.CASE_INSENSITIVE);
    private static final Pattern PAT_SPEED_LIMIT =
            Pattern.compile("(?:tốc độ giới hạn|giới hạn tốc độ)\\s*:?\\s*(\\d+)",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final int[] BUNDLED_METER_STEPS = new int[]{
            10, 20, 30, 40, 50, 60, 70, 80, 90, 100, 120, 150, 200, 250, 300, 350, 400, 500, 600, 700, 800, 900
    };
    private static final int[] BUNDLED_SPEED_LIMIT_STEPS = new int[]{
            30, 40, 50, 60, 70, 80, 90, 100, 120
    };

    private final Context appContext;
    private final OkHttpClient httpClient;
    private final OkHttpClient fastTtsClient;
    private final DuckListener duckListener;
    /**
     * Trình phát và giọng đọc của máy chỉ được đụng tới trên luồng này. Mỗi lần mở một đoạn tiếng, hệ thống giữ luồng gọi
     * tới vài chục mili giây; làm trên luồng giao diện thì cứ bắt đầu đọc là màn hình khựng.
     */
    private final HandlerThread voiceThread = new HandlerThread("voice-play");
    private final Handler voiceHandler;
    private final ExecutorService voiceExecutor = CarThreads.pool("voice", 1, CarThreads.WAITED_FOR);
    private final File cacheDir;
    private final AudioManager audioManager;
    private Object navFocusRequestObj;
    private volatile boolean navDuckFocusHeld = false;
    private final AudioManager.OnAudioFocusChangeListener navFocusListener = focusChange -> {};

    private MediaPlayer activePlayer;
    private volatile TextToSpeech localTts;
    private volatile boolean localTtsReady = false;
    private volatile boolean localTtsSupportsVi = false;
    private final Object speakLock = new Object();
    private volatile int voiceProfile = DEFAULT_VOICE_PROFILE;
    private volatile boolean isSpeaking = false;
    private final LinkedList<String> pendingQueue = new LinkedList<>();
    private volatile long speakSeq = 0L;
    private volatile boolean shuttingDown = false;
    private final AtomicInteger prefetchId = new AtomicInteger();

    public VoiceNavigator(Context context, OkHttpClient client, DuckListener duckListener) {
        this(context, client, DEFAULT_VOICE_PROFILE, duckListener);
    }

    public VoiceNavigator(
            Context context, OkHttpClient client, int initialProfile, DuckListener duckListener) {
        this.appContext = context.getApplicationContext();
        voiceThread.start();
        voiceHandler = new Handler(voiceThread.getLooper());
        this.httpClient = client;
        this.fastTtsClient = client != null ? NetHealthChecker.deriveFastClient(client, 1800L, 2600L) : null;
        this.duckListener = duckListener;
        this.voiceProfile = clampVoiceProfile(initialProfile);
        this.audioManager = (AudioManager) this.appContext.getSystemService(Context.AUDIO_SERVICE);
        this.cacheDir = new File(appContext.getCacheDir(), "voice_vi");
        if (!cacheDir.exists()) {
            cacheDir.mkdirs();
        }
    }

    public static int clampVoiceProfile(int profile) {
        return (profile == VOICE_PROFILE_SOUTH_FEMALE)
                ? VOICE_PROFILE_SOUTH_FEMALE
                : DEFAULT_VOICE_PROFILE;
    }

    public static String getAssetDirForProfile(int profile) {
        return (clampVoiceProfile(profile) == VOICE_PROFILE_SOUTH_FEMALE)
                ? ASSET_DIR_SOUTH_FEMALE
                : ASSET_DIR_NORTH_FEMALE;
    }

    public static String getVoiceProfileDisplayLabel(int profile) {
        return (clampVoiceProfile(profile) == VOICE_PROFILE_SOUTH_FEMALE)
                ? "Miền Nam (Thục Đoan)"
                : "Miền Bắc (Google Nữ)";
    }

    public static boolean isSouthVoiceProfile(int profile) {
        return clampVoiceProfile(profile) == VOICE_PROFILE_SOUTH_FEMALE;
    }

    public int getVoiceProfile() {
        return voiceProfile;
    }

    public void setVoiceProfile(int profile) {
        int next = clampVoiceProfile(profile);
        if (this.voiceProfile == next) return;
        this.voiceProfile = next;
        voiceHandler.post(() -> {
            if (!shuttingDown && localTtsReady && localTts != null && localTtsSupportsVi) {
                selectBestLocalVietnameseVoice(localTts, next);
            }
        });
    }

    public void prewarm() {
        voiceHandler.post(this::ensureLocalTtsInitialized);
    }

    /**
     * Pre-downloads MP3 turn prompts for the active route while online so crisp female voice
     * still works seamlessly if the vehicle enters dead-zone offline areas mid-trip.
     */
    public void prefetchRoutePrompts(final RouteResolver.RouteData route) {
        if (shuttingDown || route == null || route.steps == null || route.steps.isEmpty()) return;
        if (voiceProfile != DEFAULT_VOICE_PROFILE) return;
        if (httpClient == null || !NetHealthChecker.shouldAttemptOnline(appContext)) return;

        final Set<String> uniquePhrases = new LinkedHashSet<>();
        for (int i = 0; i < route.steps.size() && uniquePhrases.size() < 16; i++) {
            RouteResolver.RouteStep st = route.steps.get(i);
            if (!isActionableVoiceStep(st)) continue;
            RouteResolver.RouteStep follow = (i + 1 < route.steps.size()) ? route.steps.get(i + 1) : null;
            String imm = normalizeVietnameseSpeech(buildDecisiveTurnPrompt(st, follow, 0.0, true, route.destName));
            if (!imm.isEmpty()) uniquePhrases.add(imm);
            String warn = normalizeVietnameseSpeech(buildDecisiveTurnPrompt(st, follow, 250.0, false, route.destName));
            if (!warn.isEmpty() && uniquePhrases.size() < 16) uniquePhrases.add(warn);
        }
        if (uniquePhrases.isEmpty()) return;

        // Tải trên luồng riêng, để câu cần đọc ngay không phải xếp hàng sau cả chục câu đang tải.
        final int id = prefetchId.incrementAndGet();
        CarThreads.start("voice-prefetch", CarThreads.CAN_WAIT, () -> {
            for (String p : uniquePhrases) {
                if (shuttingDown || id != prefetchId.get() || voiceProfile != DEFAULT_VOICE_PROFILE
                        || !NetHealthChecker.shouldAttemptOnline(appContext)) break;
                resolveCachedOrDownloadMp3(p, DEFAULT_VOICE_PROFILE);
            }
        });
    }

    public void speak(String rawVietnameseText) {
        if (shuttingDown || rawVietnameseText == null || rawVietnameseText.trim().isEmpty()) return;
        final String clean = normalizeVietnameseSpeech(rawVietnameseText);
        if (clean.isEmpty()) return;
        speakNormalized(clean, false, false);
    }

    public void speakImmediate(String rawVietnameseText) {
        if (shuttingDown || rawVietnameseText == null || rawVietnameseText.trim().isEmpty()) return;
        final String clean = normalizeVietnameseSpeech(rawVietnameseText);
        if (clean.isEmpty()) return;
        speakNormalized(clean, true, false);
    }

    /**
     * Plays the camera preview sample directly in the active voice profile without chime.
     */
    public void speakCameraPreviewSample() {
        if (shuttingDown) return;
        speakImmediate("Phía trước có camera phạt nguội.");
    }

    /**
     * Plays the VietMap alert chime followed by the regional offline clip(s) for rawText.
     */
    public void speakAlertWithChime(String rawText) {
        if (shuttingDown || rawText == null || rawText.trim().isEmpty()) return;
        final String clean = normalizeVietnameseSpeech(rawText);
        if (clean.isEmpty()) return;
        speakNormalized(clean, false, true);
    }

    public void speakVoiceSample() {
        if (shuttingDown) return;
        speakImmediate("Phía trước có camera phạt nguội.");
        speak("Bạn đã vượt quá giới hạn tốc độ.");
    }

    public static boolean enqueuePendingPhrase(LinkedList<String> queue, String phrase, int maxCapacity) {
        if (queue == null || phrase == null || phrase.trim().isEmpty() || maxCapacity <= 0) {
            return false;
        }
        if (!queue.isEmpty() && phrase.equals(queue.peekLast())) {
            return false;
        }
        while (queue.size() >= maxCapacity) {
            queue.pollFirst();
        }
        queue.addLast(phrase);
        return true;
    }

    private void speakNormalized(final String clean, boolean interruptCurrent, boolean withChime) {
        final String queuedItem = withChime ? (CHIME_PREFIX + clean) : clean;
        final long seq;
        final int profileSnapshot;
        synchronized (speakLock) {
            if (shuttingDown) return;
            if (interruptCurrent) {
                pendingQueue.clear();
            } else if (isSpeaking) {
                enqueuePendingPhrase(pendingQueue, queuedItem, MAX_PENDING_QUEUE);
                return;
            }
            isSpeaking = true;
            seq = ++speakSeq;
            profileSnapshot = voiceProfile;
        }
        dispatchSpeechAsync(queuedItem, seq, profileSnapshot, interruptCurrent);
    }

    private void dispatchSpeechAsync(
            final String queuedItem, final long seq, final int profileSnapshot, boolean interruptCurrent) {
        if (interruptCurrent) {
            voiceHandler.post(this::stopPlaybackOnly);
        }

        final boolean withChime = queuedItem != null && queuedItem.startsWith(CHIME_PREFIX);
        final String clean = withChime ? queuedItem.substring(CHIME_PREFIX.length()) : queuedItem;
        final String targetAssetDir = getAssetDirForProfile(profileSnapshot);

        voiceExecutor.execute(() -> {
            if (shuttingDown || seq != speakSeq) return;
            final List<String> offlineClips = buildOfflineAssetClipSequence(clean);
            final boolean preferRichOnlineStreetTts =
                    (profileSnapshot == DEFAULT_VOICE_PROFILE) && hasRichUnclippedDetails(clean);
            if (!offlineClips.isEmpty() && !preferRichOnlineStreetTts) {
                String packDir = resolveAvailableAssetDir(targetAssetDir, offlineClips.get(0));
                if (packDir != null) {
                    List<String> clipsToPlay = prependChimeIfAvailable(packDir, offlineClips, withChime);
                    Log.i("CarVoiceNav", "Play regional voice pack [" + packDir + "] "
                            + clipsToPlay + ": " + clean);
                    voiceHandler.post(() -> playAssetClipChain(packDir, clipsToPlay, 0, clean, seq));
                    return;
                }
            }

            if (preferRichOnlineStreetTts || offlineClips.isEmpty()) {
                boolean allowOnlineMp3 = (profileSnapshot == DEFAULT_VOICE_PROFILE)
                        || !isLocalRegionalVoiceAvailable(profileSnapshot);
                if (allowOnlineMp3) {
                    File mp3 = resolveCachedOrDownloadMp3(clean, profileSnapshot);
                    if (shuttingDown || seq != speakSeq) return;
                    if (isValidMpegFile(mp3)) {
                        Log.i("CarVoiceNav", "Play cached/net MP3 [p" + profileSnapshot + "]: " + clean);
                        voiceHandler.post(() -> playMp3File(mp3, clean, profileSnapshot, seq));
                        return;
                    }
                }
            }

            if (!offlineClips.isEmpty()) {
                String packDir = resolveAvailableAssetDir(targetAssetDir, offlineClips.get(0));
                if (packDir != null) {
                    List<String> clipsToPlay = prependChimeIfAvailable(packDir, offlineClips, withChime);
                    Log.i("CarVoiceNav", "Play offline voice pack [" + packDir + "] "
                            + clipsToPlay + ": " + clean);
                    voiceHandler.post(() -> playAssetClipChain(packDir, clipsToPlay, 0, clean, seq));
                    return;
                }
            }

            Log.i("CarVoiceNav", "Play local TTS fallback [p" + profileSnapshot + "]: " + clean);
            voiceHandler.post(() -> speakViaFallback(clean, seq));
        });
    }

    private List<String> prependChimeIfAvailable(
            String packDir, List<String> offlineClips, boolean withChime) {
        if (!withChime || offlineClips == null || offlineClips.isEmpty()) {
            return offlineClips;
        }
        boolean hasChime = assetExistsInPack(packDir, ALERT_CHIME_CLIP)
                || (!ASSET_DIR_DEFAULT.equals(packDir) && assetExistsInPack(ASSET_DIR_DEFAULT, ALERT_CHIME_CLIP));
        if (!hasChime) {
            return offlineClips;
        }
        List<String> combined = new ArrayList<>(offlineClips.size() + 1);
        combined.add(ALERT_CHIME_CLIP);
        combined.addAll(offlineClips);
        return combined;
    }

    private void onUtteranceFinished(long seq) {
        final String next;
        final long nextSeq;
        final int profileSnapshot;
        synchronized (speakLock) {
            if (seq != speakSeq) return;
            next = !shuttingDown ? pendingQueue.pollFirst() : null;
            if (next != null) {
                isSpeaking = true;
                nextSeq = ++speakSeq;
                profileSnapshot = voiceProfile;
            } else {
                isSpeaking = false;
                nextSeq = 0L;
                profileSnapshot = 0;
            }
        }
        if (next != null) {
            dispatchSpeechAsync(next, nextSeq, profileSnapshot, false);
        } else {
            notifyDuck(false);
        }
    }

    public void stop() {
        synchronized (speakLock) {
            ++speakSeq;
            pendingQueue.clear();
            isSpeaking = false;
        }
        voiceHandler.post(() -> {
            stopPlaybackOnly();
            notifyDuck(false);
        });
    }

    public void shutdown() {
        synchronized (speakLock) {
            shuttingDown = true;
            ++speakSeq;
            pendingQueue.clear();
            isSpeaking = false;
        }
        voiceExecutor.shutdownNow();
        voiceHandler.post(() -> {
            stopMediaPlayerOnly();
            if (localTts != null) {
                try {
                    if (localTtsReady) {
                        localTts.stop();
                    }
                    localTts.shutdown();
                } catch (Exception ignored) {
                }
                localTts = null;
                localTtsReady = false;
            }
            notifyDuck(false);
            voiceThread.quit();
        });
    }

    public static boolean isValidMpegAudioBytes(byte[] bytes) {
        if (bytes == null || bytes.length <= 512) return false;
        return hasValidMpegHeader(bytes, bytes.length);
    }

    private static boolean isValidMpegFile(File file) {
        if (file == null || !file.isFile() || file.length() <= 512L) return false;
        byte[] hdr = new byte[4];
        try (InputStream is = new FileInputStream(file)) {
            int read = 0;
            while (read < hdr.length) {
                int n = is.read(hdr, read, hdr.length - read);
                if (n < 0) break;
                read += n;
            }
            return hasValidMpegHeader(hdr, read);
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean hasValidMpegHeader(byte[] bytes, int len) {
        if (bytes == null || len < 3) return false;
        // ID3v2 header ("ID3")
        if (bytes[0] == 0x49 && bytes[1] == 0x44 && bytes[2] == 0x33) {
            return true;
        }
        // Raw MPEG audio frame sync: 11 set bits (0xFF + 0xE0) with valid version/layer
        int b0 = bytes[0] & 0xFF;
        int b1 = bytes[1] & 0xFF;
        if (b0 == 0xFF && (b1 & 0xE0) == 0xE0) {
            int mpegVersion = (b1 >> 3) & 0x03;
            int layer = (b1 >> 1) & 0x03;
            return mpegVersion != 0x01 && layer != 0x00;
        }
        return false;
    }

    private File resolveCachedOrDownloadMp3(String phrase, int profile) {
        String key = (profile == DEFAULT_VOICE_PROFILE)
                ? sha1Hex(phrase)
                : ("p" + profile + "_" + sha1Hex(phrase));
        File target = new File(cacheDir, key + ".mp3");
        if (target.exists()) {
            if (isValidMpegFile(target)) {
                target.setLastModified(System.currentTimeMillis());
                return target;
            }
            target.delete();
        }
        OkHttpClient netClient = fastTtsClient != null ? fastTtsClient : httpClient;
        if (netClient == null || !NetHealthChecker.shouldAttemptOnline(appContext)) return null;

        String[] bases = new String[]{TTS_URL_PRIMARY, TTS_URL_FALLBACK};
        for (String base : bases) {
            try {
                String encoded = URLEncoder.encode(phrase, "UTF-8");
                Request req = new Request.Builder()
                        .url(base + encoded)
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 9) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36")
                        .header("Referer", "https://translate.google.com/")
                        .build();
                try (Response resp = netClient.newCall(req).execute()) {
                    if (!resp.isSuccessful()) continue;
                    ResponseBody body = resp.body();
                    if (body == null) continue;
                    byte[] bytes = body.bytes();
                    if (!isValidMpegAudioBytes(bytes)) continue;

                    File tmp = File.createTempFile(key, ".tmp", cacheDir);
                    try (FileOutputStream fos = new FileOutputStream(tmp)) {
                        fos.write(bytes);
                        fos.flush();
                    }
                    if (target.exists()) target.delete();
                    if (tmp.renameTo(target)) {
                        NetHealthChecker.markOnlineSuccess();
                        trimCacheIfNeeded();
                        return target;
                    }
                    if (tmp.exists()) tmp.delete();
                }
            } catch (Exception e) {
                if (NetHealthChecker.isLikelyConnectivityFailure(e)) {
                    NetHealthChecker.markOnlineFailure(e);
                    break;
                }
            }
        }
        return null;
    }

    private void trimCacheIfNeeded() {
        File[] files = cacheDir.listFiles();
        if (files == null || files.length <= MAX_CACHED_CLIPS) return;
        Arrays.sort(files, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return Long.compare(a.lastModified(), b.lastModified());
            }
        });
        int toDelete = files.length - MAX_CACHED_CLIPS;
        for (int i = 0; i < toDelete; i++) {
            files[i].delete();
        }
    }

    private void playMp3File(final File mp3, final String phrase, final int profileSnapshot, final long seq) {
        if (shuttingDown || seq != speakSeq) return;
        stopMediaPlayerOnly();
        final Runnable onErrorFallback = () -> {
            try {
                if (mp3 != null && mp3.exists()) mp3.delete();
            } catch (Exception ignored) {
            }
            fallbackToAssetOrTts(phrase, profileSnapshot, seq);
        };
        try {
            final MediaPlayer mp = new MediaPlayer();
            configureMediaStreamAttributes(mp);
            mp.setDataSource(mp3.getAbsolutePath());
            startPreparedPlayer(mp, phrase, seq, () -> onUtteranceFinished(seq), onErrorFallback);
        } catch (Exception e) {
            stopMediaPlayerOnly();
            onErrorFallback.run();
        }
    }

    private void fallbackToAssetOrTts(String phrase, int profileSnapshot, long seq) {
        if (shuttingDown || seq != speakSeq) return;
        List<String> offlineClips = buildOfflineAssetClipSequence(phrase);
        if (!offlineClips.isEmpty()) {
            String packDir = resolveAvailableAssetDir(
                    getAssetDirForProfile(profileSnapshot), offlineClips.get(0));
            if (packDir != null) {
                Log.i("CarVoiceNav", "MP3 playback failed; fallback to asset pack ["
                        + packDir + "] " + offlineClips + ": " + phrase);
                playAssetClipChain(packDir, offlineClips, 0, phrase, seq);
                return;
            }
        }
        speakViaFallback(phrase, seq);
    }

    private static boolean hasRichUnclippedDetails(String normalizedPhrase) {
        if (normalizedPhrase == null || normalizedPhrase.trim().isEmpty()) return false;
        String low = normalizedPhrase.toLowerCase(Locale.ROOT).trim();
        if (low.contains("vượt quá giới hạn tốc độ")
                || low.contains("camera phạt nguội")
                || low.contains("camera giám sát tốc độ")
                || low.contains("tốc độ giới hạn")) {
            return false;
        }
        if (low.contains("đã đến ") && !low.contains("đã đến điểm đích")) return true;
        String withoutRoundabout = low.replace("vào vòng xuyến", "");
        return withoutRoundabout.contains(" vào ");
    }

    private boolean assetExistsInPack(String assetDir, String clipName) {
        if (assetDir == null || assetDir.isEmpty() || clipName == null || clipName.isEmpty()) return false;
        try (InputStream is = appContext.getAssets().open(assetDir + "/" + clipName)) {
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private String resolveAvailableAssetDir(String requestedDir, String firstClipName) {
        String dir = (requestedDir != null && !requestedDir.isEmpty()) ? requestedDir : ASSET_DIR_DEFAULT;
        if (assetExistsInPack(dir, firstClipName)) {
            return dir;
        }
        if (!ASSET_DIR_DEFAULT.equals(dir) && assetExistsInPack(ASSET_DIR_DEFAULT, firstClipName)) {
            return ASSET_DIR_DEFAULT;
        }
        return null;
    }

    private void playAssetClipChain(
            final String assetDir, final List<String> clips, final int clipIdx,
            final String phrase, final long seq) {
        if (shuttingDown || seq != speakSeq) return;
        if (clipIdx >= clips.size()) {
            onUtteranceFinished(seq);
            return;
        }
        stopMediaPlayerOnly();
        String clipName = clips.get(clipIdx);
        try {
            final MediaPlayer mp = new MediaPlayer();
            configureMediaStreamAttributes(mp);
            File extracted = ensureAssetExtractedToCache(assetDir, clipName);
            if (extracted != null && extracted.isFile()) {
                mp.setDataSource(extracted.getAbsolutePath());
            } else {
                AssetFileDescriptor afd = openAssetFdWithFallback(assetDir, clipName);
                try {
                    mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                } finally {
                    try {
                        afd.close();
                    } catch (Exception ignored) {
                    }
                }
            }
            startPreparedPlayer(
                    mp,
                    phrase + " [" + assetDir + "/" + clipName + "]",
                    seq,
                    () -> {
                        if (clipIdx + 1 < clips.size() && seq == speakSeq && !shuttingDown) {
                            playAssetClipChain(assetDir, clips, clipIdx + 1, phrase, seq);
                        } else {
                            onUtteranceFinished(seq);
                        }
                    },
                    () -> speakViaFallback(phrase, seq));
        } catch (Exception e) {
            stopMediaPlayerOnly();
            speakViaFallback(phrase, seq);
        }
    }

    private AssetFileDescriptor openAssetFdWithFallback(String assetDir, String clipName) throws Exception {
        String dir = (assetDir != null && !assetDir.isEmpty()) ? assetDir : ASSET_DIR_DEFAULT;
        try {
            return appContext.getAssets().openFd(dir + "/" + clipName);
        } catch (Exception e) {
            if (!ASSET_DIR_DEFAULT.equals(dir)) {
                return appContext.getAssets().openFd(ASSET_DIR_DEFAULT + "/" + clipName);
            }
            throw e;
        }
    }

    public static String buildAssetCacheFileName(String assetDir, String clipName) {
        String safeDir = sanitizeAssetDir(assetDir);
        String safeClip = (clipName != null) ? clipName.trim() : "";
        return CACHE_PACK_PREFIX + safeDir + "_" + safeClip;
    }

    private static String sanitizeAssetDir(String assetDir) {
        return (assetDir != null && !assetDir.trim().isEmpty())
                ? assetDir.trim().replaceAll("[^a-zA-Z0-9_]", "_")
                : ASSET_DIR_DEFAULT;
    }

    private File ensureAssetExtractedToCache(String assetDir, String clipName) {
        String safeDir = sanitizeAssetDir(assetDir);
        String fileName = buildAssetCacheFileName(safeDir, clipName);
        File out = new File(cacheDir, fileName);
        if (isValidMpegFile(out)) {
            out.setLastModified(System.currentTimeMillis());
            return out;
        }
        if (out.exists()) {
            out.delete();
        }
        File tmp = new File(cacheDir, fileName + ".tmp");
        try {
            try (InputStream is = appContext.getAssets().open(safeDir + "/" + clipName);
                 FileOutputStream fos = new FileOutputStream(tmp)) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = is.read(buf)) != -1) fos.write(buf, 0, n);
                fos.flush();
            }
            if (isValidMpegFile(tmp)) {
                if (out.exists()) out.delete();
                if (tmp.renameTo(out)) {
                    return out;
                }
            }
            if (tmp.exists()) tmp.delete();
            return null;
        } catch (Exception ignored) {
            if (tmp.exists()) tmp.delete();
            if (out.exists()) out.delete();
            if (!ASSET_DIR_DEFAULT.equals(safeDir)) {
                return ensureAssetExtractedToCache(ASSET_DIR_DEFAULT, clipName);
            }
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    private static void configureMediaStreamAttributes(MediaPlayer mp) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
        } else {
            mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
        }
    }

    private void startPreparedPlayer(
            final MediaPlayer mp,
            final String logLabel,
            final long seq,
            final Runnable onCompleted,
            final Runnable onErrorFallback) {
        activePlayer = mp;
        mp.setVolume(1.0f, 1.0f);
        mp.setOnPreparedListener(player -> {
            if (shuttingDown || seq != speakSeq) {
                releasePlayerSafely(player);
                return;
            }
            notifyDuck(true);
            try {
                Log.i("CarVoiceNav", "Speaking audio: " + logLabel);
                if (!player.isPlaying()) {
                    player.start();
                }
            } catch (Exception e) {
                releasePlayerSafely(player);
                if (activePlayer == player) activePlayer = null;
                onCompleted.run();
            }
        });
        mp.setOnCompletionListener(player -> {
            releasePlayerSafely(player);
            if (activePlayer == player) activePlayer = null;
            onCompleted.run();
        });
        mp.setOnErrorListener((player, what, extra) -> {
            Log.w("CarVoiceNav", "MediaPlayer error " + what + "/" + extra);
            releasePlayerSafely(player);
            if (activePlayer == player) activePlayer = null;
            onErrorFallback.run();
            return true;
        });
        mp.prepareAsync();
    }

    private void speakViaFallback(String phrase, long seq) {
        if (shuttingDown || seq != speakSeq) return;
        ensureLocalTtsInitialized();
        if (localTtsReady && localTts != null && localTtsSupportsVi) {
            notifyDuck(true);
            String uttId = "nav_" + seq;
            try {
                if (Build.VERSION.SDK_INT >= 21) {
                    Bundle params = new Bundle();
                    params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f);
                    localTts.speak(phrase, TextToSpeech.QUEUE_FLUSH, params, uttId);
                } else {
                    HashMap<String, String> params = new HashMap<>();
                    params.put(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, uttId);
                    localTts.speak(phrase, TextToSpeech.QUEUE_FLUSH, params);
                }
            } catch (Exception ignored) {
            }
            voiceHandler.postDelayed(() -> {
                if (seq == speakSeq && isSpeaking) {
                    onUtteranceFinished(seq);
                }
            }, 6200L);
            return;
        }
        // Device offline + lacks Vietnamese TTS pack: soft alert chime so turn is still audible
        try {
            ToneGenerator tg = new ToneGenerator(AudioManager.STREAM_MUSIC, 80);
            tg.startTone(ToneGenerator.TONE_PROP_ACK, 180);
            voiceHandler.postDelayed(tg::release, 350L);
        } catch (Exception ignored) {
        }
        onUtteranceFinished(seq);
    }

    private void handleLocalTtsEnded(String utteranceId) {
        if (utteranceId == null || !utteranceId.startsWith("nav_")) return;
        try {
            final long seq = Long.parseLong(utteranceId.substring(4));
            voiceHandler.post(() -> onUtteranceFinished(seq));
        } catch (NumberFormatException ignored) {
        }
    }

    private void ensureLocalTtsInitialized() {
        if (localTts != null) return;
        try {
            // Android trả lời trên luồng giao diện, chuyển về luồng giọng đọc rồi mới dùng.
            localTts = new TextToSpeech(appContext, status -> voiceHandler.post(() -> onLocalTtsReady(status)));
        } catch (Exception ignored) {
        }
    }

    private void onLocalTtsReady(int status) {
        localTtsReady = (status == TextToSpeech.SUCCESS);
        if (localTtsReady && localTts != null) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    localTts.setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build());
                }
                int res = localTts.setLanguage(new Locale("vi", "VN"));
                localTtsSupportsVi = (res != TextToSpeech.LANG_MISSING_DATA
                        && res != TextToSpeech.LANG_NOT_SUPPORTED);
                if (localTtsSupportsVi) {
                    selectBestLocalVietnameseVoice(localTts, voiceProfile);
                    localTts.setSpeechRate(1.0f);
                    localTts.setPitch(1.0f);
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.ICE_CREAM_SANDWICH_MR1) {
                    localTts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        @Override public void onStart(String utteranceId) {}
                        @Override public void onDone(String utteranceId) {
                            handleLocalTtsEnded(utteranceId);
                        }
                        @Override public void onError(String utteranceId) {
                            handleLocalTtsEnded(utteranceId);
                        }
                    });
                }
            } catch (Exception ignored) {
                localTtsSupportsVi = false;
            }
        }
    }

    @TargetApi(Build.VERSION_CODES.LOLLIPOP)
    private boolean isLocalRegionalVoiceAvailable(int profile) {
        if (!localTtsReady || localTts == null || !localTtsSupportsVi) return false;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return false;
        try {
            Set<Voice> voices = localTts.getVoices();
            if (voices == null || voices.isEmpty()) return false;
            boolean wantSouth = isSouthVoiceProfile(profile);
            for (Voice v : voices) {
                if (scoreLocalVietnameseVoice(v, wantSouth) >= 150) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    @TargetApi(Build.VERSION_CODES.LOLLIPOP)
    private static int scoreLocalVietnameseVoice(Voice v, boolean wantSouth) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP || v == null || v.getLocale() == null) {
            return -1;
        }
        String lang = v.getLocale().getLanguage();
        if (!"vi".equalsIgnoreCase(lang) && !"vie".equalsIgnoreCase(lang)) return -1;
        int score = v.getQuality();
        if (!v.isNetworkConnectionRequired()) {
            score += 100;
        }
        String name = v.getName() != null ? v.getName().toLowerCase(Locale.US) : "";
        boolean looksFemale = name.contains("female") || name.contains("_nu") || name.contains("-nu");
        if (looksFemale) score += 120;
        if (wantSouth && (name.contains("south") || name.contains("hcm")
                || name.contains("saigon") || name.contains("sg"))) {
            score += 80;
        } else if (!wantSouth && (name.contains("north") || name.contains("hanoi")
                || name.contains("hn") || name.contains("bac"))) {
            score += 80;
        }
        return score;
    }

    private static void selectBestLocalVietnameseVoice(TextToSpeech tts, int profile) {
        if (tts == null) return;
        try {
            tts.setPitch(1.0f);
        } catch (Throwable ignored) {
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return;
        try {
            Set<Voice> voices = tts.getVoices();
            if (voices == null || voices.isEmpty()) return;
            boolean wantSouth = isSouthVoiceProfile(profile);
            Voice chosen = null;
            int bestScore = Integer.MIN_VALUE;
            for (Voice v : voices) {
                int s = scoreLocalVietnameseVoice(v, wantSouth);
                if (s > bestScore) {
                    bestScore = s;
                    chosen = v;
                }
            }
            if (chosen != null) {
                tts.setVoice(chosen);
            }
        } catch (Throwable ignored) {
        }
    }

    private void stopPlaybackOnly() {
        stopMediaPlayerOnly();
        if (localTtsReady && localTts != null) {
            try {
                localTts.stop();
            } catch (Exception ignored) {
            }
        }
    }

    private void stopMediaPlayerOnly() {
        if (activePlayer != null) {
            releasePlayerSafely(activePlayer);
            activePlayer = null;
        }
    }

    private void releasePlayerSafely(MediaPlayer mp) {
        if (mp == null) return;
        try {
            if (mp.isPlaying()) mp.stop();
        } catch (Exception ignored) {
        }
        try {
            mp.reset();
        } catch (Exception ignored) {
        }
        try {
            mp.release();
        } catch (Exception ignored) {
        }
    }

    private void notifyDuck(boolean duck) {
        if (duck) {
            acquireNavDuckAudioFocus();
        } else {
            abandonNavDuckAudioFocus();
        }
        if (duckListener != null) {
            duckListener.onVoiceSpeakingChanged(duck);
        }
    }

    @SuppressWarnings("deprecation")
    private void acquireNavDuckAudioFocus() {
        if (audioManager == null || navDuckFocusHeld) return;
        try {
            int res;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                AudioAttributes navAttrs = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build();
                AudioFocusRequest req = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                        .setAudioAttributes(navAttrs)
                        .setWillPauseWhenDucked(false)
                        .setAcceptsDelayedFocusGain(false)
                        .setOnAudioFocusChangeListener(navFocusListener, voiceHandler)
                        .build();
                navFocusRequestObj = req;
                res = audioManager.requestAudioFocus(req);
            } else {
                res = audioManager.requestAudioFocus(
                        navFocusListener,
                        AudioManager.STREAM_MUSIC,
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
            }
            navDuckFocusHeld = (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
        } catch (Exception ignored) {
        }
    }

    @SuppressWarnings("deprecation")
    private void abandonNavDuckAudioFocus() {
        if (audioManager == null || !navDuckFocusHeld) return;
        navDuckFocusHeld = false;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && navFocusRequestObj instanceof AudioFocusRequest) {
                audioManager.abandonAudioFocusRequest((AudioFocusRequest) navFocusRequestObj);
                navFocusRequestObj = null;
            } else {
                audioManager.abandonAudioFocus(navFocusListener);
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * Filters out non-maneuver prompts ("Xuất phát", "Đi thẳng", generic pass-throughs)
     * so voice guidance only speaks meaningful turns, roundabouts, merges, and arrivals.
     */
    public static boolean isActionableVoiceStep(RouteResolver.RouteStep step) {
        if (step == null) return false;
        if (step.instructionVi != null && step.instructionVi.startsWith("Đi qua:")) return false;
        String t = step.maneuverType != null ? step.maneuverType.toLowerCase(Locale.US) : "";
        String m = step.modifier != null ? step.modifier.toLowerCase(Locale.US) : "";
        if ("depart".equals(t)) return false;
        if ("arrive".equals(t) || "roundabout".equals(t) || "rotary".equals(t) || "uturn".equals(m)) {
            return true;
        }
        if ("continue".equals(t) && (m.isEmpty() || "straight".equals(m))) {
            return false;
        }
        if ("turn".equals(t) || "fork".equals(t) || "off ramp".equals(t) || "merge".equals(t) || "end of road".equals(t)) {
            if (m.isEmpty() || "straight".equals(m)) {
                return false;
            }
            return true;
        }
        String low = step.instructionVi != null ? step.instructionVi.toLowerCase(Locale.ROOT) : "";
        return !low.isEmpty() && !low.startsWith("đi thẳng") && !low.startsWith("xuất phát");
    }

    public static int findNextActionableStepIndex(List<RouteResolver.RouteStep> steps, int fromIdx) {
        if (steps == null || steps.isEmpty()) return -1;
        int start = Math.max(0, fromIdx);
        for (int i = start; i < steps.size(); i++) {
            if (isActionableVoiceStep(steps.get(i))) {
                return i;
            }
        }
        return -1;
    }

    public static String formatVoiceDistance(double meters) {
        if (meters >= 10000.0) {
            return Math.round(meters / 1000.0) + " ki lô mét";
        }
        if (meters >= 1000.0) {
            long tenths = Math.round(meters / 100.0);
            long whole = tenths / 10L;
            long dec = tenths % 10L;
            return dec == 0L ? (whole + " ki lô mét") : (whole + " phẩy " + dec + " ki lô mét");
        }
        if (meters >= 150.0) {
            int rounded = ((int) Math.round(meters / 50.0)) * 50;
            return rounded + " mét";
        }
        int m = Math.max(10, ((int) Math.round(meters / 10.0)) * 10);
        return m + " mét";
    }

    public static String buildDecisiveTurnPrompt(
            RouteResolver.RouteStep step,
            RouteResolver.RouteStep followStep,
            double distToStepM,
            boolean immediatePhase,
            String destName) {
        if (step == null) return "";
        String t = step.maneuverType != null ? step.maneuverType.toLowerCase(Locale.US) : "";
        String m = step.modifier != null ? step.modifier.toLowerCase(Locale.US) : "";
        if ("arrive".equals(t)) {
            String shortDest = (destName != null) ? destName.trim() : "";
            boolean goodDest = !shortDest.isEmpty() && shortDest.length() <= 28
                    && !shortDest.equalsIgnoreCase("Đích")
                    && !shortDest.equalsIgnoreCase("Điểm đến")
                    && !shortDest.equalsIgnoreCase("Điểm ghim Google Maps")
                    && !shortDest.equalsIgnoreCase("Điểm ghim Apple Maps");
            if (immediatePhase || distToStepM <= 45.0) {
                return goodDest ? ("Đã đến " + shortDest + "!") : "Đã đến điểm đích!";
            }
            return "Phía trước " + formatVoiceDistance(distToStepM) + ", sắp đến nơi.";
        }

        String street = step.streetName != null ? expandVietnameseRoadAbbreviations(step.streetName.trim()) : "";
        if ("roundabout".equals(t) || "rotary".equals(t)) {
            String exitClause = extractRoundaboutExitClause(step.instructionVi);
            String streetClause = !street.isEmpty() ? (" vào " + street) : "";
            if (immediatePhase) {
                return "Vào vòng xuyến"
                        + (exitClause.isEmpty() ? "" : ", " + exitClause)
                        + streetClause + ".";
            }
            return "Phía trước " + formatVoiceDistance(distToStepM)
                    + ", vào vòng xuyến"
                    + (exitClause.isEmpty() ? "" : ", " + exitClause)
                    + streetClause + ".";
        }

        String verb = extractCrispTurnVerb(t, m);
        String streetClause = (!street.isEmpty() && !"uturn".equals(m)) ? ("vào " + street) : "";
        if (immediatePhase) {
            StringBuilder sb = new StringBuilder();
            sb.append(capitalizeFirst(verb));
            if (!streetClause.isEmpty()) {
                sb.append(" ").append(streetClause);
            }
            if (followStep != null && step.distanceMeters > 1.0 && step.distanceMeters <= 95.0
                    && isActionableVoiceStep(followStep)
                    && !"arrive".equalsIgnoreCase(followStep.maneuverType)) {
                String nextVerb = extractCrispTurnVerb(
                        followStep.maneuverType != null ? followStep.maneuverType.toLowerCase(Locale.US) : "",
                        followStep.modifier != null ? followStep.modifier.toLowerCase(Locale.US) : "");
                sb.append(", rồi ").append(nextVerb);
            }
            sb.append(".");
            return sb.toString();
        }
        StringBuilder sb = new StringBuilder("Phía trước ")
                .append(formatVoiceDistance(distToStepM))
                .append(", ")
                .append(verb);
        if (!streetClause.isEmpty()) {
            sb.append(" ").append(streetClause);
        }
        sb.append(".");
        return sb.toString();
    }

    private static String extractRoundaboutExitClause(String instr) {
        if (instr == null || instr.isEmpty()) return "";
        java.util.regex.Matcher mat = PAT_ROUNDABOUT_EXIT.matcher(instr);
        if (mat.find()) {
            return "ra lối thứ " + mat.group(1);
        }
        return "";
    }

    private static String extractCrispTurnVerb(String typeLow, String modLow) {
        if ("uturn".equals(modLow)) return "quay đầu";
        if ("roundabout".equals(typeLow) || "rotary".equals(typeLow)) return "vào vòng xuyến";
        if ("off ramp".equals(typeLow) || "fork".equals(typeLow)) {
            if ("left".equals(modLow)) return "rẽ nhánh trái";
            if ("right".equals(modLow)) return "rẽ nhánh phải";
            if ("slight left".equals(modLow)) return "chếch làn trái";
            if ("slight right".equals(modLow)) return "chếch làn phải";
        }
        if ("merge".equals(typeLow)) {
            if (modLow.contains("right")) return "nhập làn phải";
            if (modLow.contains("left")) return "nhập làn trái";
            return "nhập làn";
        }
        if ("sharp right".equals(modLow)) return "quặt phải";
        if ("right".equals(modLow)) return "rẽ phải";
        if ("slight right".equals(modLow)) return "chếch phải";
        if ("sharp left".equals(modLow)) return "quặt trái";
        if ("left".equals(modLow)) return "rẽ trái";
        if ("slight left".equals(modLow)) return "chếch trái";
        return "đi thẳng";
    }

    private static String capitalizeFirst(String s) {
        if (s == null || s.isEmpty()) return "";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /**
     * Decomposes normalized Vietnamese navigation phrases into our bundled offline MP3 voice packs
     * inside assets/voice_vi_bac_nu/ and assets/voice_vi_nam_nu/ so stripped ROMs
     * (Android 4.2.2, BlueStacks) always speak clearly offline.
     */
    public static List<String> buildOfflineAssetClipSequence(String normalizedPhrase) {
        List<String> clips = new ArrayList<>();
        if (normalizedPhrase == null || normalizedPhrase.trim().isEmpty()) return clips;
        String low = normalizedPhrase.toLowerCase(Locale.ROOT).trim();

        if (low.contains("vượt quá giới hạn tốc độ")) {
            clips.add("overspeed.mp3");
            return clips;
        }
        if (low.contains("camera phạt nguội") || low.contains("camera giám sát tốc độ")) {
            clips.add("camera_ahead.mp3");
            return clips;
        }
        Matcher limitMat = PAT_SPEED_LIMIT.matcher(low);
        if (limitMat.find()) {
            try {
                int kmh = Integer.parseInt(limitMat.group(1));
                clips.add(matchSpeedLimitAssetClip(kmh));
                return clips;
            } catch (NumberFormatException ignored) {
            }
        }

        if (low.startsWith("bắt đầu dẫn đường")) {
            clips.add("start.mp3");
        } else if (low.startsWith("đã bật chỉ dẫn")) {
            clips.add("enabled.mp3");
        } else if (low.contains("đang tính lại đường")) {
            clips.add("rerouting.mp3");
            return clips;
        } else if (low.startsWith("đã chuyển lộ trình")) {
            clips.add("rerouted.mp3");
        }

        if (low.contains("đã đến ")) {
            clips.add("arrived.mp3");
            return clips;
        }

        boolean hasPreWarning = low.contains("phía trước ");
        if (hasPreWarning) {
            clips.add("ahead.mp3");
            String distClip = matchDistanceAssetClip(low);
            if (distClip != null) clips.add(distClip);
        }

        if (low.contains("sắp đến nơi")) {
            clips.add("arrive_soon.mp3");
            return clips;
        }

        String actionClip = matchOfflineActionClip(low);
        if (actionClip != null) {
            clips.add(actionClip);
        }

        Matcher exMat = PAT_ROUNDABOUT_EXIT.matcher(low);
        if (exMat.find()) {
            try {
                int exitNum = Integer.parseInt(exMat.group(1));
                if (exitNum >= 1 && exitNum <= 5) {
                    clips.add("exit_" + exitNum + ".mp3");
                }
            } catch (NumberFormatException ignored) {
            }
        }

        if (low.contains("rồi rẽ trái")) clips.add("then_left.mp3");
        else if (low.contains("rồi rẽ phải")) clips.add("then_right.mp3");
        else if (low.contains("rồi quay đầu")) clips.add("then_uturn.mp3");

        return clips;
    }

    private static String matchOfflineActionClip(String low) {
        if (low.contains("vào vòng xuyến")) return "roundabout.mp3";
        if (low.contains("quay đầu")) return "uturn.mp3";
        if (low.contains("rẽ nhánh trái")) return "fork_left.mp3";
        if (low.contains("rẽ nhánh phải")) return "fork_right.mp3";
        if (low.contains("nhập làn trái")) return "merge_left.mp3";
        if (low.contains("nhập làn phải")) return "merge_right.mp3";
        if (low.contains("nhập làn")) return "merge.mp3";
        if (low.contains("quặt trái")) return "sharp_left.mp3";
        if (low.contains("quặt phải")) return "sharp_right.mp3";
        if (low.contains("chếch trái")) return "slight_left.mp3";
        if (low.contains("chếch phải")) return "slight_right.mp3";
        if (low.contains("rẽ trái")) return "turn_left.mp3";
        if (low.contains("rẽ phải")) return "turn_right.mp3";
        return null;
    }

    private static String matchSpeedLimitAssetClip(int kmh) {
        int best = BUNDLED_SPEED_LIMIT_STEPS[0];
        int bestDiff = Math.abs(kmh - best);
        for (int val : BUNDLED_SPEED_LIMIT_STEPS) {
            int diff = Math.abs(kmh - val);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = val;
            }
        }
        return "limit_" + best + ".mp3";
    }

    private static String matchDistanceAssetClip(String low) {
        Matcher kmTenth = PAT_KM_TENTH.matcher(low);
        if (kmTenth.find()) {
            try {
                int whole = Integer.parseInt(kmTenth.group(1));
                if (whole <= 1) return "d_1_5km.mp3";
                if (whole == 2) return "d_2km.mp3";
                return "d_3km.mp3";
            } catch (NumberFormatException ignored) {
                return "d_1_5km.mp3";
            }
        }
        Matcher kmMat = PAT_KM.matcher(low);
        if (kmMat.find()) {
            try {
                int km = Integer.parseInt(kmMat.group(1));
                if (km <= 1) return "d_1km.mp3";
                if (km == 2) return "d_2km.mp3";
                return "d_3km.mp3";
            } catch (NumberFormatException ignored) {
            }
        }
        Matcher mMat = PAT_METERS.matcher(low);
        if (mMat.find()) {
            try {
                int meters = Integer.parseInt(mMat.group(1));
                int best = BUNDLED_METER_STEPS[0];
                int bestDiff = Math.abs(meters - best);
                for (int val : BUNDLED_METER_STEPS) {
                    int diff = Math.abs(meters - val);
                    if (diff < bestDiff) {
                        bestDiff = diff;
                        best = val;
                    }
                }
                return "d_" + best + "m.mp3";
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    public static String expandVietnameseRoadAbbreviations(String text) {
        if (text == null || text.isEmpty()) return "";
        String s = text;
        s = PAT_QL.matcher(s).replaceAll("Quốc lộ $1");
        s = PAT_DT.matcher(s).replaceAll("Đường tỉnh $1");
        s = PAT_TL.matcher(s).replaceAll("Tỉnh lộ $1");
        s = PAT_CT.matcher(s).replaceAll("Cao tốc $1");
        s = s.replaceAll("\\bTP\\.\\s*", "Thành phố ");
        s = s.replaceAll("\\bTX\\.\\s*", "Thị xã ");
        s = s.replaceAll("\\bTT\\.\\s*", "Thị trấn ");
        s = s.replaceAll("(?<![\\p{L}\\p{N}])P\\.\\s+(?=\\p{Lu})", "Phường ");
        s = s.replaceAll("(?<![\\p{L}\\p{N}])Q\\.\\s+(?=[\\p{Lu}\\d])", "Quận ");
        s = s.replaceAll("(?<![\\p{L}\\p{N}])Đ\\.\\s+(?=\\p{Lu})", "Đường ");
        return s.replaceAll("\\s+", " ").trim();
    }

    static String normalizeVietnameseSpeech(String text) {
        if (text == null) return "";
        String s = text.replace(" • ", ", ")
                .replace("•", ", ")
                .replace("↑", "")
                .replace("↱", "")
                .replace("↰", "")
                .replace("↗", "")
                .replace("↖", "")
                .replace("↩", "")
                .replace("⟲", "")
                .trim();
        s = expandVietnameseRoadAbbreviations(s);
        s = s.replaceAll("(\\d+(?:[.,]\\d+)?)\\s*km/h\\b", "$1 ki lô mét trên giờ");
        s = s.replaceAll("(\\d+(?:[.,]\\d+)?)\\s*km\\b", "$1 ki lô mét");
        s = s.replaceAll("(\\d+)\\s*m\\b", "$1 mét");
        s = s.replaceAll("\\s+", " ").trim();
        if (s.length() > 160) {
            s = s.substring(0, 160);
        }
        return s;
    }

    private static String sha1Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] digest = md.digest(input.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format(Locale.US, "%02x", b & 0xFF));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(Math.abs(input.hashCode()));
        }
    }
}
