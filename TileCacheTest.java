package com.car.kitkatlauncher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

public class TileCacheTest {

    @Test
    public void everyTileHasItsOwnNumber() {
        Set<Long> seen = new HashSet<>();
        int[] xs = {0, 1, 51999, (1 << 19) - 1, (1 << 21) - 1};
        for (int style = 0; style < 8; style++) {
            for (int zoom = 3; zoom <= 21; zoom++) {
                for (int x : xs) {
                    for (int y : xs) assertTrue(seen.add(TileCache.key(style, zoom, x, y)));
                }
            }
        }
    }

    @Test
    public void theTileUnusedForLongestGoesFirst() {
        TileCache<String> cache = new TileCache<>(3);
        cache.put(1, "a");
        cache.put(2, "b");
        cache.put(3, "c");
        assertEquals("a", cache.get(1));
        cache.put(4, "d");
        assertNull(cache.get(2));
        assertEquals("a", cache.get(1));
        cache.put(1, "a2");
        assertEquals(3, cache.size());
        assertEquals("a2", cache.get(1));
        cache.trimTo(1);
        assertEquals("a2", cache.get(1));
        assertNull(cache.get(3));
        cache.trimTo(0);
        assertEquals(0, cache.size());
    }

    @Test
    public void limitCanShrinkOnSmallDevices() {
        TileCache<Integer> cache = new TileCache<>(96);
        for (int i = 0; i < 96; i++) cache.put(i, i);
        cache.setLimit(48);
        assertEquals(48, cache.size());
        assertNull(cache.get(47));
        assertNotNull(cache.get(48));
        cache.put(200, 200);
        assertEquals(48, cache.size());
        cache.setLimit(500);
        assertEquals(96, cache.limit());
    }

    @Test
    public void everyMapStyleKnowsWhereToDownloadItsTiles() {
        int[] types = {MapDisplaySettings.MAP_TYPE_STANDARD, MapDisplaySettings.MAP_TYPE_DARK,
                MapDisplaySettings.MAP_TYPE_SATELLITE, MapDisplaySettings.MAP_TYPE_TRAFFIC};
        Set<Integer> styles = new HashSet<>();
        for (int type : types) {
            for (int labels = 0; labels < 2; labels++) {
                int style = TileSources.styleOf(type, labels == 1);
                assertTrue(styles.add(style));
                for (int offline = 0; offline < 2; offline++) {
                    String[] urls = TileSources.urlPatterns(style, offline == 1);
                    assertTrue(urls.length >= 2);
                    for (String pattern : urls) {
                        String url = String.format(java.util.Locale.US, pattern, 52001, 28777, 16);
                        assertTrue(url, url.contains("52001") && url.contains("28777") && url.contains("16"));
                        assertTrue(url, !url.contains("%d") && !url.contains("$"));
                        if (url.contains("arcgisonline")) assertTrue(url, url.endsWith("/tile/16/28777/52001"));
                        if (url.contains("openstreetmap")) assertTrue(url, url.endsWith("/16/52001/28777.png"));
                        if (url.contains("google")) assertTrue(url, url.contains("&x=52001&y=28777&z=16"));
                        assertEquals(url, labels == 1 && type != MapDisplaySettings.MAP_TYPE_SATELLITE
                                && url.contains("google"), url.contains("apistyle=s.e%3Al%7Cp.v%3Aoff"));
                    }
                }
            }
        }
    }
}
