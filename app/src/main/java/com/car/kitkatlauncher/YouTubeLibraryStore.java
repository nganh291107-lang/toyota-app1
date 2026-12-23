package com.car.kitkatlauncher;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Manages persisted YouTube Favorites, custom Playlists, Followed/Recent Channels,
 * and cached Home feed items in SharedPreferences for offline & car resilience.
 */
public final class YouTubeLibraryStore {

    public static final String KEY_FAVORITES = "yt_lib_favorites_v1";
    public static final String KEY_PLAYLISTS = "yt_lib_playlists_v1";
    public static final String KEY_PLAYLISTS_SEEDED = "yt_lib_playlists_seeded_v1";
    public static final String KEY_CHANNELS = "yt_lib_channels_v1";
    public static final String KEY_HOME_CACHE = "yt_lib_home_cache_v1";

    private static final int MAX_FAVORITES = 80;
    private static final int MAX_CHANNELS = 40;
    private static final int MAX_HOME_CACHE = 30;
    private static final int MAX_PLAYLIST_ITEMS = 60;

    public static final class Playlist {
        public final String id;
        public String name;
        public final List<YouTubeResolver.SearchItem> items;

        public Playlist(String id, String name, List<YouTubeResolver.SearchItem> items) {
            this.id = id;
            this.name = name;
            this.items = items != null ? items : new ArrayList<YouTubeResolver.SearchItem>();
        }
    }

    public static final class ChannelEntry {
        public final String channelId;
        public final String name;
        public final String thumbVideoId;
        public final boolean followed;

        public ChannelEntry(String channelId, String name, String thumbVideoId, boolean followed) {
            this.channelId = channelId != null ? channelId : "";
            this.name = name != null ? name : "";
            this.thumbVideoId = thumbVideoId != null ? thumbVideoId : "";
            this.followed = followed;
        }
    }

    private final SharedPreferences prefs;
    private final List<YouTubeResolver.SearchItem> favorites = new ArrayList<>();
    private final List<Playlist> playlists = new ArrayList<>();
    private final List<ChannelEntry> channels = new ArrayList<>();
    private final List<YouTubeResolver.SearchItem> homeCache = new ArrayList<>();

    public YouTubeLibraryStore(SharedPreferences prefs) {
        this.prefs = prefs;
        reload();
    }

    public void reload() {
        favorites.clear();
        playlists.clear();
        channels.clear();
        homeCache.clear();
        if (prefs == null) return;

        parseItemList(prefs.getString(KEY_FAVORITES, "[]"), favorites, MAX_FAVORITES);
        parseItemList(prefs.getString(KEY_HOME_CACHE, "[]"), homeCache, MAX_HOME_CACHE);

        try {
            JSONArray pArr = new JSONArray(prefs.getString(KEY_PLAYLISTS, "[]"));
            for (int i = 0; i < pArr.length(); i++) {
                JSONObject po = pArr.optJSONObject(i);
                if (po == null) continue;
                String id = po.optString("id", "").trim();
                String name = po.optString("name", "").trim();
                if (id.isEmpty() || name.isEmpty()) continue;
                List<YouTubeResolver.SearchItem> items = new ArrayList<>();
                JSONArray rawItems = po.optJSONArray("items");
                if (rawItems != null) {
                    parseItemArray(rawItems, items, MAX_PLAYLIST_ITEMS);
                }
                playlists.add(new Playlist(id, name, items));
            }
        } catch (Exception ignored) {
        }

        if (playlists.isEmpty() && !prefs.getBoolean(KEY_PLAYLISTS_SEEDED, false)) {
            playlists.add(new Playlist("pl_drive_fav", "Nhạc Lái Xe", new ArrayList<YouTubeResolver.SearchItem>()));
            playlists.add(new Playlist("pl_chill_trip", "Đường Dài Thư Giãn", new ArrayList<YouTubeResolver.SearchItem>()));
            prefs.edit().putBoolean(KEY_PLAYLISTS_SEEDED, true).apply();
            savePlaylists();
        }

        try {
            JSONArray cArr = new JSONArray(prefs.getString(KEY_CHANNELS, "[]"));
            for (int i = 0; i < cArr.length() && channels.size() < MAX_CHANNELS; i++) {
                JSONObject co = cArr.optJSONObject(i);
                if (co == null) continue;
                String cid = co.optString("cid", "").trim();
                String name = co.optString("name", "").trim();
                String vid = co.optString("vid", "").trim();
                boolean followed = co.optBoolean("followed", false);
                if (!name.isEmpty()) {
                    channels.add(new ChannelEntry(cid, name, vid, followed));
                }
            }
        } catch (Exception ignored) {
        }
    }

    public List<YouTubeResolver.SearchItem> getFavorites() {
        return new ArrayList<>(favorites);
    }

    public boolean isFavorite(String videoId) {
        String vid = YouTubeResolver.extractVideoId(videoId);
        if (vid == null) return false;
        for (YouTubeResolver.SearchItem it : favorites) {
            if (vid.equals(it.videoId)) return true;
        }
        return false;
    }

    public boolean toggleFavorite(YouTubeResolver.SearchItem item) {
        if (item == null) return false;
        String vid = YouTubeResolver.extractVideoId(item.videoId);
        if (vid == null || vid.isEmpty()) return false;
        for (int i = favorites.size() - 1; i >= 0; i--) {
            if (vid.equals(favorites.get(i).videoId)) {
                favorites.remove(i);
                saveFavorites();
                return false;
            }
        }
        favorites.add(0, new YouTubeResolver.SearchItem(
                vid,
                nonEmpty(item.title, "YouTube • " + vid),
                nonEmpty(item.author, "YouTube"),
                nonEmpty(item.durationText, ""),
                "Đã thích",
                item.channelId
        ));
        while (favorites.size() > MAX_FAVORITES) {
            favorites.remove(favorites.size() - 1);
        }
        saveFavorites();
        return true;
    }

    public List<Playlist> getPlaylists() {
        return playlists;
    }

    public Playlist findPlaylistById(String id) {
        if (id == null) return null;
        for (Playlist pl : playlists) {
            if (id.equals(pl.id)) return pl;
        }
        return null;
    }

    public Playlist createPlaylist(String name) {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty()) return null;
        for (Playlist existing : playlists) {
            if (existing.name.equalsIgnoreCase(clean)) {
                return existing;
            }
        }
        Playlist created = new Playlist("pl_" + System.currentTimeMillis(), clean, new ArrayList<YouTubeResolver.SearchItem>());
        playlists.add(0, created);
        savePlaylists();
        return created;
    }

    public boolean deletePlaylist(String playlistId) {
        if (playlistId == null) return false;
        for (int i = 0; i < playlists.size(); i++) {
            if (playlistId.equals(playlists.get(i).id)) {
                playlists.remove(i);
                savePlaylists();
                return true;
            }
        }
        return false;
    }

    public boolean addToPlaylist(String playlistId, YouTubeResolver.SearchItem item) {
        Playlist pl = findPlaylistById(playlistId);
        if (pl == null || item == null) return false;
        String vid = YouTubeResolver.extractVideoId(item.videoId);
        if (vid == null || vid.isEmpty()) return false;
        for (int i = pl.items.size() - 1; i >= 0; i--) {
            if (vid.equals(pl.items.get(i).videoId)) {
                pl.items.remove(i);
            }
        }
        pl.items.add(0, new YouTubeResolver.SearchItem(
                vid,
                nonEmpty(item.title, "YouTube • " + vid),
                nonEmpty(item.author, "YouTube"),
                nonEmpty(item.durationText, ""),
                pl.name,
                item.channelId
        ));
        while (pl.items.size() > MAX_PLAYLIST_ITEMS) {
            pl.items.remove(pl.items.size() - 1);
        }
        savePlaylists();
        return true;
    }

    public boolean removeFromPlaylist(String playlistId, String videoId) {
        Playlist pl = findPlaylistById(playlistId);
        String vid = YouTubeResolver.extractVideoId(videoId);
        if (pl == null || vid == null) return false;
        for (int i = pl.items.size() - 1; i >= 0; i--) {
            if (vid.equals(pl.items.get(i).videoId)) {
                pl.items.remove(i);
                savePlaylists();
                return true;
            }
        }
        return false;
    }

    public boolean isChannelFollowed(String channelId, String channelName) {
        ChannelEntry found = findChannelEntry(channelId, channelName);
        return found != null && found.followed;
    }

    public boolean toggleFollowChannel(String channelId, String channelName, String thumbVideoId) {
        String cleanName = sanitizeChannelName(channelName);
        if (cleanName.isEmpty()) return false;
        String cleanCid = channelId != null ? channelId.trim() : "";
        String cleanVid = thumbVideoId != null ? thumbVideoId.trim() : "";

        for (int i = 0; i < channels.size(); i++) {
            ChannelEntry cur = channels.get(i);
            if (matchesChannel(cur, cleanCid, cleanName)) {
                boolean nextFollow = !cur.followed;
                String bestCid = !cleanCid.isEmpty() ? cleanCid : cur.channelId;
                String bestVid = !cleanVid.isEmpty() ? cleanVid : cur.thumbVideoId;
                channels.remove(i);
                channels.add(0, new ChannelEntry(bestCid, cur.name, bestVid, nextFollow));
                saveChannels();
                return nextFollow;
            }
        }
        channels.add(0, new ChannelEntry(cleanCid, cleanName, cleanVid, true));
        while (channels.size() > MAX_CHANNELS) {
            channels.remove(channels.size() - 1);
        }
        saveChannels();
        return true;
    }

    public void recordRecentChannel(String channelId, String channelName, String videoId) {
        String cleanName = sanitizeChannelName(channelName);
        if (cleanName.isEmpty()) return;
        String cleanCid = channelId != null ? channelId.trim() : "";
        String cleanVid = videoId != null ? videoId.trim() : "";
        for (int i = 0; i < channels.size(); i++) {
            ChannelEntry cur = channels.get(i);
            if (matchesChannel(cur, cleanCid, cleanName)) {
                String bestCid = !cleanCid.isEmpty() ? cleanCid : cur.channelId;
                String bestVid = !cleanVid.isEmpty() ? cleanVid : cur.thumbVideoId;
                if (!bestCid.equals(cur.channelId) || !bestVid.equals(cur.thumbVideoId)) {
                    channels.set(i, new ChannelEntry(bestCid, cur.name, bestVid, cur.followed));
                    saveChannels();
                }
                return;
            }
        }
        channels.add(0, new ChannelEntry(cleanCid, cleanName, cleanVid, false));
        while (channels.size() > MAX_CHANNELS) {
            channels.remove(channels.size() - 1);
        }
        saveChannels();
    }

    public List<ChannelEntry> getChannelsWithFallback(List<YouTubeResolver.SearchItem> history) {
        List<ChannelEntry> followed = new ArrayList<>();
        List<ChannelEntry> recent = new ArrayList<>();
        for (ChannelEntry ch : channels) {
            if (ch.followed) followed.add(ch);
            else recent.add(ch);
        }
        if (history != null) {
            for (int i = history.size() - 1; i >= 0; i--) {
                YouTubeResolver.SearchItem it = history.get(i);
                String name = sanitizeChannelName(it.author);
                if (name.isEmpty()) continue;
                if (!containsChannel(followed, it.channelId, name) && !containsChannel(recent, it.channelId, name)) {
                    recent.add(new ChannelEntry(it.channelId, name, it.videoId, false));
                }
            }
        }
        for (YouTubeResolver.SearchItem fav : favorites) {
            String name = sanitizeChannelName(fav.author);
            if (name.isEmpty()) continue;
            if (!containsChannel(followed, fav.channelId, name) && !containsChannel(recent, fav.channelId, name)) {
                recent.add(new ChannelEntry(fav.channelId, name, fav.videoId, false));
            }
        }
        followed.addAll(recent);
        return followed;
    }

    public List<YouTubeResolver.SearchItem> getHomeCache() {
        return new ArrayList<>(homeCache);
    }

    public void saveHomeCache(List<YouTubeResolver.SearchItem> items) {
        homeCache.clear();
        if (items != null) {
            for (YouTubeResolver.SearchItem it : items) {
                if (homeCache.size() >= MAX_HOME_CACHE) break;
                if (it != null && it.videoId != null && !it.videoId.isEmpty()) {
                    homeCache.add(it);
                }
            }
        }
        if (prefs == null) return;
        prefs.edit().putString(KEY_HOME_CACHE, encodeItemList(homeCache).toString()).apply();
    }

    private ChannelEntry findChannelEntry(String cid, String name) {
        String cleanName = sanitizeChannelName(name);
        for (ChannelEntry ch : channels) {
            if (matchesChannel(ch, cid, cleanName)) return ch;
        }
        return null;
    }

    private static boolean containsChannel(List<ChannelEntry> list, String cid, String name) {
        for (ChannelEntry ch : list) {
            if (matchesChannel(ch, cid, name)) return true;
        }
        return false;
    }

    private static boolean matchesChannel(ChannelEntry ch, String cid, String name) {
        if (ch == null) return false;
        if (cid != null && !cid.isEmpty() && cid.equals(ch.channelId)) return true;
        return name != null && !name.isEmpty()
                && ch.name.toLowerCase(Locale.ROOT).equals(name.toLowerCase(Locale.ROOT));
    }

    public static String sanitizeChannelName(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        if (t.isEmpty()) return "";
        String low = t.toLowerCase(Locale.ROOT);
        if ("youtube".equals(low) || "youtube direct".equals(low)
                || "youtube music".equals(low) || "youtube mix".equals(low)
                || low.startsWith("gợi ý nghe nhanh") || low.startsWith("từ khóa đã tìm")) {
            return "";
        }
        return t;
    }

    private void saveFavorites() {
        if (prefs == null) return;
        prefs.edit().putString(KEY_FAVORITES, encodeItemList(favorites).toString()).apply();
    }

    private void savePlaylists() {
        if (prefs == null) return;
        JSONArray arr = new JSONArray();
        try {
            for (Playlist pl : playlists) {
                JSONObject po = new JSONObject();
                po.put("id", pl.id);
                po.put("name", pl.name);
                po.put("items", encodeItemList(pl.items));
                arr.put(po);
            }
        } catch (Exception ignored) {
        }
        prefs.edit().putString(KEY_PLAYLISTS, arr.toString()).apply();
    }

    private void saveChannels() {
        if (prefs == null) return;
        JSONArray arr = new JSONArray();
        try {
            for (ChannelEntry ch : channels) {
                JSONObject co = new JSONObject();
                co.put("cid", ch.channelId);
                co.put("name", ch.name);
                co.put("vid", ch.thumbVideoId);
                co.put("followed", ch.followed);
                arr.put(co);
            }
        } catch (Exception ignored) {
        }
        prefs.edit().putString(KEY_CHANNELS, arr.toString()).apply();
    }

    private static JSONArray encodeItemList(List<YouTubeResolver.SearchItem> items) {
        JSONArray arr = new JSONArray();
        try {
            for (YouTubeResolver.SearchItem it : items) {
                JSONObject o = new JSONObject();
                o.put("vid", it.videoId);
                o.put("title", it.title);
                o.put("author", it.author);
                o.put("duration", it.durationText);
                o.put("pub", it.publishedText);
                o.put("cid", it.channelId);
                arr.put(o);
            }
        } catch (Exception ignored) {
        }
        return arr;
    }

    private static void parseItemList(String json, List<YouTubeResolver.SearchItem> out, int limit) {
        try {
            parseItemArray(new JSONArray(json), out, limit);
        } catch (Exception ignored) {
        }
    }

    private static void parseItemArray(JSONArray arr, List<YouTubeResolver.SearchItem> out, int limit) {
        if (arr == null) return;
        for (int i = 0; i < arr.length() && out.size() < limit; i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String vid = o.optString("vid", "").trim();
            String title = o.optString("title", "").trim();
            if (vid.isEmpty() || title.isEmpty()) continue;
            out.add(new YouTubeResolver.SearchItem(
                    vid,
                    title,
                    o.optString("author", "YouTube"),
                    o.optString("duration", ""),
                    o.optString("pub", ""),
                    o.optString("cid", "")
            ));
        }
    }

    private static String nonEmpty(String s, String fallback) {
        return (s != null && !s.trim().isEmpty()) ? s.trim() : fallback;
    }
}
