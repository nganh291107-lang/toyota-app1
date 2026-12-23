package com.car.kitkatlauncher;

import android.content.SharedPreferences;

import org.junit.Assert;
import org.junit.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class YouTubeLibraryStoreTest {

    private static final class InMemoryPrefs implements SharedPreferences {
        final Map<String, Object> data = new HashMap<>();

        @Override public Map<String, ?> getAll() { return data; }
        @Override public String getString(String key, String defValue) {
            Object v = data.get(key);
            return v instanceof String ? (String) v : defValue;
        }
        @Override @SuppressWarnings("unchecked") public Set<String> getStringSet(String key, Set<String> defValues) {
            Object v = data.get(key);
            return v instanceof Set ? (Set<String>) v : defValues;
        }
        @Override public int getInt(String key, int defValue) {
            Object v = data.get(key);
            return v instanceof Integer ? (Integer) v : defValue;
        }
        @Override public long getLong(String key, long defValue) {
            Object v = data.get(key);
            return v instanceof Long ? (Long) v : defValue;
        }
        @Override public float getFloat(String key, float defValue) {
            Object v = data.get(key);
            return v instanceof Float ? (Float) v : defValue;
        }
        @Override public boolean getBoolean(String key, boolean defValue) {
            Object v = data.get(key);
            return v instanceof Boolean ? (Boolean) v : defValue;
        }
        @Override public boolean contains(String key) { return data.containsKey(key); }
        @Override public Editor edit() {
            return new Editor() {
                final Map<String, Object> pending = new HashMap<>();
                boolean clearAll = false;
                @Override public Editor putString(String key, String value) { pending.put(key, value); return this; }
                @Override public Editor putStringSet(String key, Set<String> values) { pending.put(key, values); return this; }
                @Override public Editor putInt(String key, int value) { pending.put(key, value); return this; }
                @Override public Editor putLong(String key, long value) { pending.put(key, value); return this; }
                @Override public Editor putFloat(String key, float value) { pending.put(key, value); return this; }
                @Override public Editor putBoolean(String key, boolean value) { pending.put(key, value); return this; }
                @Override public Editor remove(String key) { pending.put(key, null); return this; }
                @Override public Editor clear() { clearAll = true; return this; }
                @Override public boolean commit() { apply(); return true; }
                @Override public void apply() {
                    if (clearAll) data.clear();
                    for (Map.Entry<String, Object> e : pending.entrySet()) {
                        if (e.getValue() == null) data.remove(e.getKey());
                        else data.put(e.getKey(), e.getValue());
                    }
                }
            };
        }
        @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {}
        @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {}
    }

    @Test
    public void testFavoritesToggleAndPersistence() {
        InMemoryPrefs prefs = new InMemoryPrefs();
        YouTubeLibraryStore store = new YouTubeLibraryStore(prefs);
        YouTubeResolver.SearchItem video = new YouTubeResolver.SearchItem(
                "dQw4w9WgXcQ", "Test Track", "Channel One", "3:32", "1 ngày", "UC1234567890");

        Assert.assertFalse(store.isFavorite("dQw4w9WgXcQ"));
        Assert.assertTrue(store.toggleFavorite(video));
        Assert.assertTrue(store.isFavorite("dQw4w9WgXcQ"));

        YouTubeLibraryStore reloaded = new YouTubeLibraryStore(prefs);
        Assert.assertTrue(reloaded.isFavorite("dQw4w9WgXcQ"));
        Assert.assertEquals(1, reloaded.getFavorites().size());
        Assert.assertEquals("UC1234567890", reloaded.getFavorites().get(0).channelId);

        Assert.assertFalse(reloaded.toggleFavorite(video));
        Assert.assertTrue(reloaded.getFavorites().isEmpty());
    }

    @Test
    public void testPlaylistsCreateAddRemoveAndChannelsFollow() {
        InMemoryPrefs prefs = new InMemoryPrefs();
        YouTubeLibraryStore store = new YouTubeLibraryStore(prefs);

        // Seeded default playlists on fresh store
        Assert.assertTrue(store.getPlaylists().size() >= 2);
        YouTubeLibraryStore.Playlist custom = store.createPlaylist("Bolero Đường Dài");
        Assert.assertNotNull(custom);

        YouTubeResolver.SearchItem v1 = new YouTubeResolver.SearchItem(
                "abcdefghijk", "Cứ Đi Rồi Sẽ Đến", "Phương Phương Thảo Official", "3:28", "2 ngày", "UCppt123456");
        Assert.assertTrue(store.addToPlaylist(custom.id, v1));
        Assert.assertEquals(1, store.findPlaylistById(custom.id).items.size());

        Assert.assertTrue(store.removeFromPlaylist(custom.id, "abcdefghijk"));
        Assert.assertTrue(store.findPlaylistById(custom.id).items.isEmpty());

        Assert.assertTrue(store.toggleFollowChannel("UCppt123456", "Phương Phương Thảo Official", "abcdefghijk"));
        Assert.assertTrue(store.isChannelFollowed("UCppt123456", "Phương Phương Thảo Official"));

        List<YouTubeLibraryStore.ChannelEntry> merged = store.getChannelsWithFallback(Collections.singletonList(v1));
        Assert.assertEquals(1, merged.size());
        Assert.assertTrue(merged.get(0).followed);
        Assert.assertEquals("", YouTubeLibraryStore.sanitizeChannelName("YouTube Mix"));
    }

    @Test
    public void testHomeCacheSaveAndReload() {
        InMemoryPrefs prefs = new InMemoryPrefs();
        YouTubeLibraryStore store = new YouTubeLibraryStore(prefs);
        YouTubeResolver.SearchItem homeItem = new YouTubeResolver.SearchItem(
                "12345678901", "Nhạc Trẻ Hay", "Ca Sĩ A", "4:10", "Mới", "UCabc123456");
        store.saveHomeCache(Collections.singletonList(homeItem));

        YouTubeLibraryStore reloaded = new YouTubeLibraryStore(prefs);
        Assert.assertEquals(1, reloaded.getHomeCache().size());
        Assert.assertEquals("12345678901", reloaded.getHomeCache().get(0).videoId);
    }

    @Test
    public void testLockupDurationAndAuthorParsing() throws Exception {
        org.json.JSONObject lvm = new org.json.JSONObject("{"
                + "\"contentImage\":{\"thumbnailViewModel\":{\"overlays\":[{\"thumbnailBottomOverlayViewModel\":"
                + "{\"badges\":[{\"thumbnailBadgeViewModel\":{\"text\":\"2:53\"}}]}}]}}"
                + "}");
        Assert.assertEquals("2:53", YouTubeResolver.readLockupDuration(lvm));

        org.json.JSONObject searchMeta = new org.json.JSONObject("{"
                + "\"metadata\":{\"contentMetadataViewModel\":{\"metadataRows\":["
                + "{\"metadataParts\":[{\"text\":{\"content\":\"Sơn Tùng M-TP Official\"}},{\"text\":{\"content\":\"9,8 Tr\"}},{\"text\":{\"content\":\"9 ngày trước\"}}]}"
                + "]}}"
                + "}");
        String[] res = YouTubeResolver.readLockupMeta(searchMeta);
        Assert.assertEquals("Sơn Tùng M-TP Official", res[0]);
        Assert.assertTrue(res[1].contains("9,8 Tr"));

        org.json.JSONObject channelMeta = new org.json.JSONObject("{"
                + "\"metadata\":{\"contentMetadataViewModel\":{\"metadataRows\":["
                + "{\"metadataParts\":[{\"text\":{\"content\":\"148 N lượt xem\"}},{\"text\":{\"content\":\"2 ngày trước\"}}]}"
                + "]}}"
                + "}");
        String[] chRes = YouTubeResolver.readLockupMeta(channelMeta);
        Assert.assertEquals("YouTube", chRes[0]);
        Assert.assertTrue(chRes[1].contains("148 N lượt xem"));
    }

    @Test
    public void testPersonalizedHomeSeedsAndInterleaving() {
        YouTubeResolver.SearchItem p1 = new YouTubeResolver.SearchItem(
                "aaaaaaaaaaa", "Track One", "Ca Si A", "3:10", "Đã nghe");
        YouTubeResolver.SearchItem p2 = new YouTubeResolver.SearchItem(
                "bbbbbbbbbbb", "Track Two", "Ca Si B", "4:05", "Đã nghe");
        List<YouTubeResolver.SearchItem> played = java.util.Arrays.asList(p1, p2);
        List<String> searches = java.util.Arrays.asList("son tung mtp", "https://youtu.be/aaaaaaaaaaa", "bolero remix");

        YouTubeResolver.SearchItem seed = YouTubeResolver.pickLatestPlayableSeed(played, Collections.<YouTubeResolver.SearchItem>emptyList());
        Assert.assertNotNull(seed);
        Assert.assertEquals("bbbbbbbbbbb", seed.videoId);

        List<String> queries = YouTubeResolver.extractDistinctPersonalizedQueries(
                played, searches, Collections.<YouTubeResolver.SearchItem>emptyList());
        // Ignores direct URL and keeps search queries + author/track fallback up to 3
        Assert.assertEquals(3, queries.size());
        Assert.assertEquals("son tung mtp", queries.get(0));
        Assert.assertEquals("bolero remix", queries.get(1));
        Assert.assertEquals("Ca Si B", queries.get(2));

        YouTubeResolver.SearchItem b0_1 = new YouTubeResolver.SearchItem("ccccccccccc", "Rel 1", "A", "3:00", "");
        YouTubeResolver.SearchItem b0_2 = new YouTubeResolver.SearchItem("ddddddddddd", "Rel 2", "A", "3:00", "");
        YouTubeResolver.SearchItem b1_1 = new YouTubeResolver.SearchItem("ccccccccccc", "Dup Rel 1", "A", "3:00", "");
        YouTubeResolver.SearchItem b1_2 = new YouTubeResolver.SearchItem("eeeeeeeeeee", "Search 2", "B", "4:00", "");

        List<YouTubeResolver.SearchItem> merged = YouTubeResolver.interleavePersonalizedBuckets(
                java.util.Arrays.asList(
                        java.util.Arrays.asList(b0_1, b0_2),
                        java.util.Arrays.asList(b1_1, b1_2)
                ),
                10);
        Assert.assertEquals(3, merged.size());
        Assert.assertEquals("ccccccccccc", merged.get(0).videoId);
        Assert.assertEquals("ddddddddddd", merged.get(1).videoId);
        Assert.assertEquals("eeeeeeeeeee", merged.get(2).videoId);
    }
}
