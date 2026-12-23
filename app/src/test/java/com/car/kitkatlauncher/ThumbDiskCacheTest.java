package com.car.kitkatlauncher;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ThumbDiskCacheTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void keepsImagesBetweenLaunches() throws Exception {
        byte[] jpeg = {1, 2, 3, 4, 5};
        new ThumbDiskCache(folder.getRoot()).write("abcDEF_-123", jpeg);
        ThumbDiskCache reopened = new ThumbDiskCache(folder.getRoot());
        assertArrayEquals(jpeg, reopened.read("abcDEF_-123"));
        assertNull(reopened.read("abcDEF_-124"));
        reopened.remove("abcDEF_-123");
        assertNull(reopened.read("abcDEF_-123"));
    }

    @Test
    public void ignoresNamesThatAreNotVideoIds() throws Exception {
        ThumbDiskCache cache = new ThumbDiskCache(folder.getRoot());
        for (String bad : new String[]{null, "", "../../x.jpg", "abc", "abcdefghijkl"}) {
            cache.write(bad, new byte[]{1});
            assertNull(cache.read(bad));
        }
        assertNull(folder.getRoot().listFiles().length == 0 ? null : folder.getRoot().listFiles()[0]);
    }

    @Test
    public void pruneKeepsTheNewestImages() throws Exception {
        ThumbDiskCache cache = new ThumbDiskCache(folder.getRoot());
        int total = ThumbDiskCache.MAX_FILES + 30;
        File dir = new File(folder.getRoot(), "yt_thumbs");
        for (int i = 0; i < total; i++) {
            String id = String.format("video%06d", i);
            cache.write(id, new byte[]{(byte) i, 1});
            assertTrue(new File(dir, id + ".jpg").setLastModified(1_000_000_000_000L + i * 10_000L));
        }
        cache.prune();
        assertEquals(ThumbDiskCache.MAX_FILES, dir.listFiles().length);
        assertNull(cache.read("video000029"));
        assertNotNull(cache.read("video000030"));
        assertNotNull(cache.read(String.format("video%06d", total - 1)));
    }
}
