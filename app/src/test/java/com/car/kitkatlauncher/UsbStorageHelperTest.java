package com.car.kitkatlauncher;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class UsbStorageHelperTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void parseProcMountsFindsAndroid42AndModernUsbMountsWhileIgnoringSystemPaths() {
        String sampleMounts =
                "rootfs / rootfs ro,relatime 0 0\n"
                        + "tmpfs /mnt/secure tmpfs rw 0 0\n"
                        + "/dev/block/vold/8:1 /mnt/usb_storage/USB_DISK0/udisk0 vfat rw,dirsync 0 0\n"
                        + "/dev/block/vold/8:17 /mnt/usbhost1 exfat rw 0 0\n"
                        + "/dev/fuse /storage/emulated/0 fuse rw 0 0\n"
                        + "/dev/block/vold/public:8,1 /storage/7A3C-19F2 vfat rw 0 0\n"
                        + "/dev/fuse /mnt/media_rw/7A3C-19F2 fuse rw 0 0\n"
                        + "none /storage/self tmpfs ro 0 0\n";

        List<String> mounts = UsbStorageHelper.parseProcMounts(sampleMounts);
        assertEquals(3, mounts.size());
        assertTrue(mounts.contains("/mnt/usb_storage/USB_DISK0/udisk0"));
        assertTrue(mounts.contains("/mnt/usbhost1"));
        assertTrue(mounts.contains("/storage/7A3C-19F2"));
        assertFalse(mounts.contains("/storage/emulated/0"));
        assertFalse(mounts.contains("/mnt/media_rw/7A3C-19F2"));
        assertFalse(mounts.contains("/storage/self"));
    }

    @Test
    public void parseProcMountsHandlesSpacesAndEmptyInput() {
        assertTrue(UsbStorageHelper.parseProcMounts(null).isEmpty());
        assertTrue(UsbStorageHelper.parseProcMounts("   ").isEmpty());

        String escapedSpace = "/dev/block/sda1 /storage/MY\\040USB ntfs rw 0 0\n";
        List<String> mounts = UsbStorageHelper.parseProcMounts(escapedSpace);
        assertEquals(1, mounts.size());
        assertEquals("/storage/MY USB", mounts.get(0));
    }

    @Test
    public void sanitizeDownloadFilenameStripsIllegalCharsAndDefaultsCleanly() {
        String name = UsbStorageHelper.sanitizeDownloadFilename(
                "[Audio] Sơn Tùng / M-TP: Chúng Ta? * <>|", "Sơn Tùng", "m4a");
        assertEquals("Sơn Tùng M-TP Chúng Ta.m4a", name);

        String fallback = UsbStorageHelper.sanitizeDownloadFilename("...", "", ".mp4");
        assertEquals("YouTube_Nhac.mp4", fallback);
    }

    @Test
    public void findWritableSubdirInMountsAndUniqueTargetWork() throws Exception {
        File usbRoot = tempFolder.newFolder("USB_XE");
        UsbStorageHelper.SaveLocation loc = UsbStorageHelper.findWritableSubdirInMounts(
                Collections.singletonList(usbRoot), UsbStorageHelper.USB_MUSIC_FOLDER);
        assertNotNull(loc);
        assertTrue(loc.isRemovableUsb);
        assertEquals(new File(usbRoot, UsbStorageHelper.USB_MUSIC_FOLDER), loc.directory);

        File first = UsbStorageHelper.resolveUniqueTargetFile(loc.directory, "Bai_Hat.m4a");
        assertEquals("Bai_Hat.m4a", first.getName());
        byte[] dummy = new byte[40 * 1024];
        try (FileOutputStream fos = new FileOutputStream(first)) {
            fos.write(dummy);
        }
        File second = UsbStorageHelper.resolveUniqueTargetFile(loc.directory, "Bai_Hat.m4a");
        assertEquals("Bai_Hat (2).m4a", second.getName());
    }
}
