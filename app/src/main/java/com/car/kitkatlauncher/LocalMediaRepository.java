package com.car.kitkatlauncher;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Scans downloaded offline audio & video files stored on the car head unit
 * via both MediaStore and common storage / USB / SD directories (API 16+).
 */
public final class LocalMediaRepository {

    public static final class LocalMediaItem {
        public final String uriString;
        public final String title;
        public final String subtitle;
        public final String durationText;
        public final boolean isVideo;
        public final long dateAddedSec;

        public LocalMediaItem(
                String uriString,
                String title,
                String subtitle,
                String durationText,
                boolean isVideo,
                long dateAddedSec) {
            this.uriString = uriString;
            this.title = title;
            this.subtitle = subtitle;
            this.durationText = durationText;
            this.isVideo = isVideo;
            this.dateAddedSec = dateAddedSec;
        }
    }

    private LocalMediaRepository() {
    }

    public static boolean isLocalMediaUri(String input) {
        if (input == null) return false;
        return input.startsWith("content://")
                || input.startsWith("file://")
                || input.startsWith("/");
    }

    public static List<LocalMediaItem> scanDownloadedMedia(Context context) {
        List<LocalMediaItem> out = new ArrayList<>();
        if (context == null) return out;
        Set<String> seenKeys = new HashSet<>();

        ContentResolver cr = context.getContentResolver();
        queryMediaStore(cr, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, false, out, seenKeys);
        queryMediaStore(cr, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, out, seenKeys);

        scanFallbackDirectories(context, out, seenKeys);
        return out;
    }

    public static void notifyMediaFileSaved(Context context, File file) {
        if (context == null || file == null) return;
        try {
            MediaScannerConnection.scanFile(
                    context.getApplicationContext(),
                    new String[]{file.getAbsolutePath()},
                    null,
                    null);
        } catch (Throwable ignored) {
        }
    }

    private static void queryMediaStore(
            ContentResolver cr,
            Uri collectionUri,
            boolean isVideo,
            List<LocalMediaItem> out,
            Set<String> seenKeys) {
        if (cr == null) return;
        String[] proj = isVideo
                ? new String[]{
                        MediaStore.Video.Media._ID,
                        MediaStore.Video.Media.TITLE,
                        MediaStore.Video.Media.DISPLAY_NAME,
                        MediaStore.Video.Media.DURATION,
                        MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
                        MediaStore.Video.Media.DATE_ADDED,
                        MediaStore.Video.Media.DATA
                }
                : new String[]{
                        MediaStore.Audio.Media._ID,
                        MediaStore.Audio.Media.TITLE,
                        MediaStore.Audio.Media.DISPLAY_NAME,
                        MediaStore.Audio.Media.DURATION,
                        MediaStore.Audio.Media.ARTIST,
                        MediaStore.Audio.Media.DATE_ADDED,
                        MediaStore.Audio.Media.DATA
                };
        String sortOrder = (isVideo ? MediaStore.Video.Media.DATE_ADDED : MediaStore.Audio.Media.DATE_ADDED) + " DESC";
        Cursor cursor = null;
        try {
            cursor = cr.query(collectionUri, proj, null, null, sortOrder);
            if (cursor == null) return;
            int idxId = cursor.getColumnIndex(MediaStore.MediaColumns._ID);
            int idxTitle = cursor.getColumnIndex(MediaStore.MediaColumns.TITLE);
            int idxDisp = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME);
            int idxDur = cursor.getColumnIndex(isVideo ? MediaStore.Video.Media.DURATION : MediaStore.Audio.Media.DURATION);
            int idxSub = cursor.getColumnIndex(isVideo ? MediaStore.Video.Media.BUCKET_DISPLAY_NAME : MediaStore.Audio.Media.ARTIST);
            int idxAdded = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED);
            int idxData = cursor.getColumnIndex(MediaStore.MediaColumns.DATA);

            while (cursor.moveToNext() && out.size() < 250) {
                long id = idxId >= 0 ? cursor.getLong(idxId) : -1L;
                if (id < 0L) continue;
                long durMs = idxDur >= 0 ? cursor.getLong(idxDur) : 0L;
                // Skip tiny system UI clicks / ringtones < 2s unless duration metadata absent
                if (durMs > 0L && durMs < 2000L) continue;

                String dispName = idxDisp >= 0 ? safeTrim(cursor.getString(idxDisp)) : "";
                String title = idxTitle >= 0 ? safeTrim(cursor.getString(idxTitle)) : "";
                if (title.isEmpty()) {
                    title = stripExtension(dispName);
                }
                if (title.isEmpty()) continue;

                String subRaw = idxSub >= 0 ? safeTrim(cursor.getString(idxSub)) : "";
                if ("<unknown>".equalsIgnoreCase(subRaw) || subRaw.isEmpty()) {
                    subRaw = isVideo ? "Video trên xe" : "Nhạc trên xe";
                }
                String pathData = idxData >= 0 ? safeTrim(cursor.getString(idxData)) : "";
                if (pathData.toLowerCase(Locale.ROOT).contains("/notifications")
                        || pathData.toLowerCase(Locale.ROOT).contains("/ringtones")
                        || pathData.toLowerCase(Locale.ROOT).contains("/alarms")) {
                    continue;
                }

                String key = (isVideo ? "v:" : "a:") + (!dispName.isEmpty() ? dispName.toLowerCase(Locale.ROOT) : title.toLowerCase(Locale.ROOT));
                if (!seenKeys.add(key)) continue;

                Uri itemUri = ContentUris.withAppendedId(collectionUri, id);
                long added = idxAdded >= 0 ? cursor.getLong(idxAdded) : 0L;
                out.add(new LocalMediaItem(
                        itemUri.toString(),
                        title,
                        subRaw,
                        formatDurationMs(durMs),
                        isVideo,
                        added));
            }
        } catch (Throwable ignored) {
        } finally {
            if (cursor != null) {
                try {
                    cursor.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static void scanFallbackDirectories(Context context, List<LocalMediaItem> out, Set<String> seenKeys) {
        List<File> roots = new ArrayList<>();
        try {
            List<File> usbMounts = UsbStorageHelper.collectExternalMountRoots();
            for (File usbRoot : usbMounts) {
                File ytUsbDir = new File(usbRoot, UsbStorageHelper.USB_MUSIC_FOLDER);
                if (ytUsbDir.isDirectory()) {
                    roots.add(ytUsbDir);
                }
            }
            roots.addAll(usbMounts);
            roots.addAll(UsbStorageHelper.collectAppExternalMediaDirs(context));
            File ext = Environment.getExternalStorageDirectory();
            if (ext != null && ext.exists()) {
                roots.add(new File(ext, "Music"));
                roots.add(new File(ext, "Download"));
                roots.add(new File(ext, "Downloads"));
                roots.add(new File(ext, "Movies"));
                roots.add(new File(ext, "Video"));
                roots.add(new File(ext, "Videos"));
                roots.add(new File(ext, "Audio"));
            }
        } catch (Throwable ignored) {
        }

        for (File dir : roots) {
            if (out.size() >= 400) break;
            scanDirRecursive(dir, 0, out, seenKeys);
        }
    }

    private static void scanDirRecursive(File dir, int depth, List<LocalMediaItem> out, Set<String> seenKeys) {
        if (dir == null || depth > 3 || !dir.isDirectory() || out.size() >= 400) return;
        File[] children;
        try {
            children = dir.listFiles();
        } catch (Throwable ignored) {
            return;
        }
        if (children == null) return;
        for (File f : children) {
            if (out.size() >= 400) break;
            if (f == null) continue;
            String name = f.getName();
            if (name.startsWith(".")) continue;
            if (f.isDirectory()) {
                String low = name.toLowerCase(Locale.ROOT);
                if ("android".equals(low) || "notifications".equals(low) || "ringtones".equals(low)) {
                    continue;
                }
                scanDirRecursive(f, depth + 1, out, seenKeys);
                continue;
            }
            if (f.length() < 32 * 1024L) continue;
            String low = name.toLowerCase(Locale.ROOT);
            boolean isVideo = low.endsWith(".mp4") || low.endsWith(".mkv") || low.endsWith(".avi")
                    || low.endsWith(".3gp") || low.endsWith(".mov") || low.endsWith(".webm");
            boolean isAudio = !isVideo && (low.endsWith(".mp3") || low.endsWith(".m4a")
                    || low.endsWith(".flac") || low.endsWith(".wav") || low.endsWith(".aac")
                    || low.endsWith(".ogg") || low.endsWith(".wma"));
            if (!isVideo && !isAudio) continue;

            String key = (isVideo ? "v:" : "a:") + low;
            if (!seenKeys.add(key)) continue;

            String title = stripExtension(name);
            String folder = dir.getName();
            out.add(new LocalMediaItem(
                    Uri.fromFile(f).toString(),
                    title,
                    (isVideo ? "Video" : "Nhạc") + " • " + folder,
                    "",
                    isVideo,
                    f.lastModified() / 1000L));
        }
    }

    private static String stripExtension(String filename) {
        if (filename == null) return "";
        int dot = filename.lastIndexOf('.');
        return dot > 0 ? filename.substring(0, dot).trim() : filename.trim();
    }

    private static String formatDurationMs(long ms) {
        if (ms <= 0L) return "";
        long sec = ms / 1000L;
        long h = sec / 3600L;
        long m = (sec % 3600L) / 60L;
        long s = sec % 60L;
        if (h > 0L) {
            return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        }
        return String.format(Locale.US, "%d:%02d", m, s);
    }

    private static String safeTrim(String s) {
        return s == null ? "" : s.trim();
    }
}
