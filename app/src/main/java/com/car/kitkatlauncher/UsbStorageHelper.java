package com.car.kitkatlauncher;

import android.content.Context;
import android.os.Build;
import android.os.Environment;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Discovers removable USB flash drives & SD card mounts across Android 4.1..14 car head units
 * (including KitKat 4.2 /mnt/usb_storage, /mnt/udisk*, /mnt/usbhost*, /storage/*, and /proc/mounts).
 */
public final class UsbStorageHelper {

    public static final String USB_MUSIC_FOLDER = "Nhac_YouTube";
    public static final String INTERNAL_MUSIC_FOLDER = "YouTube_Xe";

    private static final Pattern INVALID_FILENAME_CHARS = Pattern.compile("[\\\\/:*?\"<>|\\r\\n\\t\\u0000]+");
    private static final Pattern MULTI_WHITESPACE = Pattern.compile("\\s+");

    public static final class SaveLocation {
        public final File directory;
        public final boolean isRemovableUsb;
        public final String displayLabel;

        public SaveLocation(File directory, boolean isRemovableUsb, String displayLabel) {
            this.directory = directory;
            this.isRemovableUsb = isRemovableUsb;
            this.displayLabel = displayLabel;
        }
    }

    private static final String[] KNOWN_USB_PARENTS = {
            "/storage",
            "/mnt",
            "/mnt/usb_storage",
            "/mnt/usbhost",
            "/mnt/usb",
            "/Removable"
    };

    private static final String[] DIRECT_USB_CANDIDATES = {
            "/mnt/usb_storage",
            "/mnt/usb_storage/USB_DISK0",
            "/mnt/usb_storage/USB_DISK1",
            "/mnt/usb_storage/USB_DISK0/udisk0",
            "/mnt/udisk",
            "/mnt/udisk0",
            "/mnt/udisk1",
            "/mnt/usb",
            "/mnt/usb0",
            "/mnt/usb1",
            "/mnt/usbhost",
            "/mnt/usbhost0",
            "/mnt/usbhost1",
            "/mnt/extsd",
            "/mnt/external_sd",
            "/storage/udisk",
            "/storage/usbotg",
            "/storage/usb0",
            "/storage/extsd"
    };

    private UsbStorageHelper() {
    }

    /**
     * Collects distinct, readable mounted USB / SD directories (excluding internal emulated storage).
     */
    public static List<File> collectExternalMountRoots() {
        Map<String, File> unique = new LinkedHashMap<>();
        File extPrimary = null;
        String extCanon = "";
        try {
            extPrimary = Environment.getExternalStorageDirectory();
            if (extPrimary != null) {
                extCanon = extPrimary.getCanonicalPath();
            }
        } catch (Throwable ignored) {
        }

        // 1. Parse /proc/mounts first so real mounted USB partitions (vfat/exfat/ntfs/fuse) are found
        for (String procPath : parseProcMounts(readProcMountsSafe())) {
            addIfValidMount(unique, new File(procPath), extCanon);
        }

        // 2. Direct Android 4.2 / car head unit USB mount paths
        for (String path : DIRECT_USB_CANDIDATES) {
            addIfValidMount(unique, new File(path), extCanon);
        }

        // 3. Children (up to 2 levels under /storage, /mnt/usb_storage, etc.)
        for (String parentPath : KNOWN_USB_PARENTS) {
            File parent = new File(parentPath);
            scanMountParent(unique, parent, extCanon, 0);
        }

        return new ArrayList<>(unique.values());
    }

    /**
     * Parses raw /proc/mounts text and extracts candidate removable USB / SD mount directories.
     */
    public static List<String> parseProcMounts(String procMountsContent) {
        List<String> out = new ArrayList<>();
        if (procMountsContent == null || procMountsContent.trim().isEmpty()) {
            return out;
        }
        String[] lines = procMountsContent.split("\\r?\\n");
        for (String line : lines) {
            if (line == null) continue;
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            String[] parts = trimmed.split("\\s+");
            if (parts.length < 3) continue;

            String mountPoint = parts[1].replace("\\040", " ");
            String fsType = parts[2].toLowerCase(Locale.ROOT);
            if (!isCandidateMountPath(mountPoint)) continue;
            if (!isUserStorageFs(fsType)) continue;
            if (!out.contains(mountPoint)) {
                out.add(mountPoint);
            }
        }
        return out;
    }

    public static String describeDetectedUsbRoots() {
        List<File> mounts = collectExternalMountRoots();
        if (mounts.isEmpty()) {
            return "Chưa thấy USB/thẻ nhớ rời đang gắn";
        }
        List<String> names = new ArrayList<>();
        for (File f : mounts) {
            names.add(f.getName().isEmpty() ? f.getAbsolutePath() : f.getAbsolutePath());
        }
        return "Đã nhận " + mounts.size() + " ổ rời: " + joinPaths(names);
    }

    /**
     * Resolves a writable destination folder on an attached removable USB / SD drive,
     * preferring <usbRoot>/Nhac_YouTube on Android 4.2-4.4/open units and falling back
     * to app-owned USB Music storage on Scoped/Android 5-14 devices when direct root is read-only.
     */
    public static SaveLocation findWritableUsbSaveLocation(Context context) {
        List<File> usbMounts = collectExternalMountRoots();
        SaveLocation rootMatch = findWritableSubdirInMounts(usbMounts, USB_MUSIC_FOLDER);
        if (rootMatch != null) {
            return rootMatch;
        }
        if (context != null && Build.VERSION.SDK_INT >= 19) {
            String internalCanon = getInternalExternalCanonicalPath();
            try {
                File[] extMusicDirs = context.getExternalFilesDirs(Environment.DIRECTORY_MUSIC);
                if (extMusicDirs != null) {
                    for (File dir : extMusicDirs) {
                        if (dir == null) continue;
                        if (isUnderCanonicalBase(dir, internalCanon)) continue;
                        if (prepareWritableDir(dir)) {
                            String driveName = extractUsbMountName(usbMounts, dir);
                            String label = driveName.isEmpty()
                                    ? "USB (Thư mục App/Music)"
                                    : ("USB " + driveName + " (Thư mục App/Music)");
                            return new SaveLocation(dir, true, label);
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /**
     * Package-visible pure helper to pick the first writable <mount>/<subFolder> for unit tests and runtime.
     */
    static SaveLocation findWritableSubdirInMounts(List<File> mounts, String subFolder) {
        if (mounts == null || mounts.isEmpty()) return null;
        for (File mount : mounts) {
            if (mount == null || !mount.isDirectory()) continue;
            File sub = (subFolder == null || subFolder.isEmpty()) ? mount : new File(mount, subFolder);
            if (prepareWritableDir(sub)) {
                String mountName = mount.getName();
                String label = (mountName == null || mountName.isEmpty())
                        ? ("USB/" + sub.getName())
                        : ("USB " + mountName + "/" + sub.getName());
                return new SaveLocation(sub, true, label);
            }
            if (sub != mount && prepareWritableDir(mount)) {
                String mountName = mount.getName();
                return new SaveLocation(mount, true, (mountName == null || mountName.isEmpty()) ? "USB" : ("USB " + mountName));
            }
        }
        return null;
    }

    /**
     * Finds a writable fallback folder in internal car storage when no USB flash drive is plugged in.
     */
    public static SaveLocation findInternalMusicSaveLocation(Context context) {
        try {
            File musicPub = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC);
            if (musicPub != null) {
                File sub = new File(musicPub, INTERNAL_MUSIC_FOLDER);
                if (prepareWritableDir(sub)) {
                    return new SaveLocation(sub, false, "Bộ nhớ xe (Music/" + INTERNAL_MUSIC_FOLDER + ")");
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            File dlPub = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (dlPub != null) {
                File sub = new File(dlPub, INTERNAL_MUSIC_FOLDER);
                if (prepareWritableDir(sub)) {
                    return new SaveLocation(sub, false, "Bộ nhớ xe (Download/" + INTERNAL_MUSIC_FOLDER + ")");
                }
            }
        } catch (Throwable ignored) {
        }
        if (context != null) {
            try {
                File appMusic = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC);
                if (prepareWritableDir(appMusic)) {
                    return new SaveLocation(appMusic, false, "Bộ nhớ xe (App/Music)");
                }
            } catch (Throwable ignored) {
            }
            try {
                File filesMusic = new File(context.getFilesDir(), INTERNAL_MUSIC_FOLDER);
                if (prepareWritableDir(filesMusic)) {
                    return new SaveLocation(filesMusic, false, "Bộ nhớ ứng dụng");
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    public static List<File> collectAppExternalMediaDirs(Context context) {
        List<File> out = new ArrayList<>();
        if (context == null) return out;
        try {
            if (Build.VERSION.SDK_INT >= 19) {
                String[] types = new String[]{Environment.DIRECTORY_MUSIC, Environment.DIRECTORY_MOVIES};
                for (String type : types) {
                    File[] dirs = context.getExternalFilesDirs(type);
                    if (dirs == null) continue;
                    for (File d : dirs) {
                        if (d != null && d.isDirectory()) {
                            out.add(d);
                        }
                    }
                }
            } else {
                File m = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC);
                if (m != null && m.isDirectory()) out.add(m);
                File v = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES);
                if (v != null && v.isDirectory()) out.add(v);
            }
            File appSub = new File(context.getFilesDir(), INTERNAL_MUSIC_FOLDER);
            if (appSub.isDirectory()) out.add(appSub);
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static boolean prepareWritableDir(File dir) {
        if (dir == null) return false;
        try {
            if (!dir.exists() && !dir.mkdirs()) {
                return false;
            }
            if (!dir.isDirectory()) return false;
            File probe = new File(dir, ".ckl_write_" + System.nanoTime() + ".tmp");
            boolean created = probe.createNewFile();
            if (created) {
                //noinspection ResultOfMethodCallIgnored
                probe.delete();
                return true;
            }
            return dir.canWrite();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static String sanitizeDownloadFilename(String rawTitle, String rawAuthor, String extension) {
        String ext = extension == null ? ".m4a" : extension.trim().toLowerCase(Locale.ROOT);
        if (ext.isEmpty()) {
            ext = ".m4a";
        } else if (!ext.startsWith(".")) {
            ext = "." + ext;
        }
        String base = rawTitle != null ? rawTitle.trim() : "";
        if (base.isEmpty() || base.startsWith("[Audio] ")) {
            base = base.startsWith("[Audio] ") ? base.substring(8).trim() : base;
        }
        if (base.isEmpty() && rawAuthor != null) {
            base = rawAuthor.trim();
        }
        base = INVALID_FILENAME_CHARS.matcher(base).replaceAll(" ");
        base = MULTI_WHITESPACE.matcher(base).replaceAll(" ").trim();
        while (base.endsWith(".") || base.endsWith(" ")) {
            base = base.substring(0, base.length() - 1);
        }
        if (base.length() > 75) {
            base = base.substring(0, 75).trim();
            while (base.endsWith(".") || base.endsWith(" ")) {
                base = base.substring(0, base.length() - 1);
            }
        }
        if (base.isEmpty()) {
            base = "YouTube_Nhac";
        }
        return base + ext;
    }

    public static File resolveUniqueTargetFile(File dir, String fileName) {
        if (dir == null) return null;
        String safeName = (fileName == null || fileName.trim().isEmpty()) ? "YouTube_Nhac.m4a" : fileName.trim();
        File candidate = new File(dir, safeName);
        if (!candidate.exists() || candidate.length() < 32 * 1024L) {
            return candidate;
        }
        int dot = safeName.lastIndexOf('.');
        String stem = dot > 0 ? safeName.substring(0, dot) : safeName;
        String ext = dot > 0 ? safeName.substring(dot) : "";
        for (int i = 2; i <= 99; i++) {
            File alt = new File(dir, stem + " (" + i + ")" + ext);
            if (!alt.exists() || alt.length() < 32 * 1024L) {
                return alt;
            }
        }
        return new File(dir, stem + "_" + System.currentTimeMillis() + ext);
    }

    private static String getInternalExternalCanonicalPath() {
        try {
            File extPrimary = Environment.getExternalStorageDirectory();
            return extPrimary != null ? extPrimary.getCanonicalPath() : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static boolean isUnderCanonicalBase(File candidate, String canonicalBase) {
        if (candidate == null || canonicalBase == null || canonicalBase.isEmpty()) return false;
        try {
            String cand = candidate.getCanonicalPath();
            return cand.equals(canonicalBase) || cand.startsWith(canonicalBase + File.separator);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String extractUsbMountName(List<File> usbMounts, File appSubDir) {
        if (usbMounts == null || appSubDir == null) return "";
        try {
            String subCanon = appSubDir.getCanonicalPath();
            for (File mount : usbMounts) {
                if (mount == null) continue;
                String mCanon = mount.getCanonicalPath();
                if (subCanon.startsWith(mCanon + File.separator)) {
                    return mount.getName();
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String joinPaths(List<String> items) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(items.get(i));
        }
        return sb.toString();
    }

    private static boolean isCandidateMountPath(String mountPoint) {
        if (mountPoint == null || mountPoint.length() < 5) return false;
        String low = mountPoint.toLowerCase(Locale.ROOT);
        if (!low.startsWith("/storage/") && !low.startsWith("/mnt/") && !low.startsWith("/removable/")) {
            return false;
        }
        if (low.contains("/emulated") || low.equals("/storage/self")
                || low.contains("/asec") || low.contains("/obb")
                || low.contains("/secure") || low.contains("/media_rw")
                || low.contains("/runtime/") || low.contains("/shell")
                || low.equals("/mnt/sdcard")) {
            return false;
        }
        return true;
    }

    private static boolean isUserStorageFs(String fsType) {
        return "vfat".equals(fsType)
                || "exfat".equals(fsType)
                || "ntfs".equals(fsType)
                || "texfat".equals(fsType)
                || "sdfat".equals(fsType)
                || "fuse".equals(fsType)
                || "sdcardfs".equals(fsType)
                || "fuseblk".equals(fsType)
                || "ext4".equals(fsType)
                || "fat32".equals(fsType);
    }

    private static void scanMountParent(
            Map<String, File> out, File parent, String extCanon, int depth) {
        if (parent == null || !parent.isDirectory() || depth > 1) return;
        File[] children;
        try {
            children = parent.listFiles();
        } catch (Throwable ignored) {
            return;
        }
        if (children == null) return;
        for (File child : children) {
            if (child == null || !child.isDirectory()) continue;
            String low = child.getName().toLowerCase(Locale.ROOT);
            if ("self".equals(low) || "emulated".equals(low) || "asec".equals(low)
                    || "obb".equals(low) || "secure".equals(low) || "sdcard".equals(low)
                    || "shell".equals(low) || "runtime".equals(low) || "media_rw".equals(low)
                    || "user".equals(low) || "expand".equals(low) || "knox-emulated".equals(low)) {
                continue;
            }
            if (parent.getAbsolutePath().equals("/mnt")
                    && !low.contains("usb") && !low.contains("udisk")
                    && !low.contains("extsd") && !low.contains("external")
                    && !low.contains("sd") && !low.contains("disk")) {
                continue;
            }
            addIfValidMount(out, child, extCanon);
            if (depth == 0 && (low.contains("usb") || low.contains("udisk"))) {
                scanMountParent(out, child, extCanon, 1);
            }
        }
    }

    private static void addIfValidMount(Map<String, File> out, File dir, String extCanon) {
        if (dir == null || !dir.isDirectory()) return;
        try {
            String canon = dir.getCanonicalPath();
            if (canon.equals(extCanon)) return;
            File[] items = dir.listFiles();
            // Empty unmounted stub folders in /mnt/usbhost return null or have 0 capacity + 0 entries
            if (items == null) return;
            if (items.length == 0 && dir.getTotalSpace() <= 0L) return;
            if (!out.containsKey(canon)) {
                out.put(canon, dir);
            }
        } catch (Throwable ignored) {
        }
    }

    private static String readProcMountsSafe() {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new FileReader("/proc/mounts"))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
        } catch (Throwable ignored) {
        }
        return sb.toString();
    }
}
