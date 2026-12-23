package com.car.kitkatlauncher;

import org.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class YouTubeSoundCloudUiTest {

    @Test
    public void testWaveformSoundCloudEnvelopeAndTouchMapping() {
        int count = 64;
        float min = 1f;
        float max = 0f;
        Set<Integer> quantized = new HashSet<>();
        for (int i = 0; i < count; i++) {
            float v = OvertoneWaveformView.computeSoundCloudBarNorm(i, count, 0x12345678);
            assertTrue("Bar amplitude below floor: " + v, v >= 0.18f);
            assertTrue("Bar amplitude above ceiling: " + v, v <= 1.0f);
            if (v < min) min = v;
            if (v > max) max = v;
            quantized.add(Math.round(v * 100f));
        }
        assertTrue("Expected dynamic range across waveform bars", (max - min) >= 0.25f);
        assertTrue("Expected varied bar heights", quantized.size() >= 10);

        float vA = OvertoneWaveformView.computeSoundCloudBarNorm(12, count, "Track A".hashCode());
        float vB = OvertoneWaveformView.computeSoundCloudBarNorm(12, count, "Track B".hashCode());
        assertNotEquals(vA, vB, 0.0001f);

        assertEquals(0, OvertoneWaveformView.mapTouchXToPermille(-10f, 8, 200));
        assertEquals(500, OvertoneWaveformView.mapTouchXToPermille(108f, 8, 200));
        assertEquals(1000, OvertoneWaveformView.mapTouchXToPermille(250f, 8, 200));
        assertEquals(0, OvertoneWaveformView.mapTouchXToPermille(10f, 0, 0));
    }

    @Test
    public void testNewCarPlayGlyphIdsAndNullSafety() {
        int[] newGlyphs = new int[]{
                CarPlayIcons.GLYPH_PLAY_NEXT,
                CarPlayIcons.GLYPH_QUEUE_ADD,
                CarPlayIcons.GLYPH_PLAY_STAT,
                CarPlayIcons.GLYPH_SWAP_PANES,
                CarPlayIcons.GLYPH_DRAG_GRIP
        };
        Set<Integer> ids = new HashSet<>();
        for (int g : newGlyphs) {
            assertTrue("New glyph must not collide with core 1..26: " + g, g > CarPlayIcons.GLYPH_MORE);
            assertTrue("Duplicate glyph id: " + g, ids.add(g));
        }
        assertNull(CarPlayIcons.createCenterSquareRoundedBitmap(null, 6f));
    }

    @Test
    public void testViewCountNormalizationAndVideoRendererExtraction() throws Exception {
        assertEquals("25K", YouTubeResolver.normalizeViewCountText("25 N lượt xem"));
        assertEquals("9.8M", YouTubeResolver.normalizeViewCountText("9,8 Tr lượt xem"));
        assertEquals("25.1K", YouTubeResolver.normalizeViewCountText("25.1K views"));
        assertEquals("5,823", YouTubeResolver.normalizeViewCountText("5,823 views"));
        assertEquals("", YouTubeResolver.normalizeViewCountText("3 ngày trước"));

        assertEquals("582", YouTubeResolver.formatCompactViewCount(582));
        assertEquals("5,823", YouTubeResolver.formatCompactViewCount(5823));
        assertEquals("25.1K", YouTubeResolver.formatCompactViewCount(25100));
        assertEquals("1.2M", YouTubeResolver.formatCompactViewCount(1_200_000));

        String[] split = YouTubeResolver.splitLockupViewsAndDate("148 N lượt xem • 2 ngày trước");
        assertEquals("148K", split[0]);
        assertEquals("2 ngày trước", split[1]);

        JSONObject vrNode = new JSONObject("{\"videoRenderer\":{"
                + "\"videoId\":\"abcdefghijk\","
                + "\"title\":{\"simpleText\":\"LIVE MIX - DI BAR ONLINE VOL 4\"},"
                + "\"ownerText\":{\"runs\":[{\"text\":\"DJ TRIEU MUZIK\",\"navigationEndpoint\":{\"browseEndpoint\":{\"browseId\":\"UC1234567890\"}}}]},"
                + "\"lengthText\":{\"simpleText\":\"58:56\"},"
                + "\"publishedTimeText\":{\"simpleText\":\"3 ngày trước\"},"
                + "\"shortViewCountText\":{\"simpleText\":\"25 N lượt xem\"}"
                + "}}");
        List<YouTubeResolver.SearchItem> out = new ArrayList<>();
        YouTubeResolver.collectVideoRenderers(vrNode, out, new ArrayList<>(), 10);
        assertEquals(1, out.size());
        assertEquals("58:56", out.get(0).durationText);
        assertEquals("3 ngày trước", out.get(0).publishedText);
        assertEquals("25K", out.get(0).viewCountText);
        assertEquals("DJ TRIEU MUZIK", out.get(0).author);

        JSONObject lockupNode = new JSONObject("{\"lockupViewModel\":{"
                + "\"contentId\":\"lmnopqrstuv\","
                + "\"contentImage\":{\"thumbnailViewModel\":{\"overlays\":[{\"thumbnailBottomOverlayViewModel\":"
                + "{\"badges\":[{\"thumbnailBadgeViewModel\":{\"text\":\"50:42\"}}]}}]}},"
                + "\"metadata\":{\"lockupMetadataViewModel\":{"
                + "\"title\":{\"content\":\"NONSTOP FULL SET\"},"
                + "\"metadata\":{\"contentMetadataViewModel\":{\"metadataRows\":["
                + "{\"metadataParts\":[{\"text\":{\"content\":\"DJ TRIEU MUZIK\"}},{\"text\":{\"content\":\"9,8 Tr\"}},{\"text\":{\"content\":\"1 tháng trước\"}}]}"
                + "]}}"
                + "}}"
                + "}}");
        List<YouTubeResolver.SearchItem> lockupOut = new ArrayList<>();
        YouTubeResolver.collectVideoRenderers(lockupNode, lockupOut, new ArrayList<>(), 10);
        assertEquals(1, lockupOut.size());
        assertEquals("50:42", lockupOut.get(0).durationText);
        assertEquals("9.8M", lockupOut.get(0).viewCountText);
        assertEquals("1 tháng trước", lockupOut.get(0).publishedText);
    }

    @Test
    public void testCardDisplayMetaAcrossAllYouTubeScreens() {
        // 1. Online track with views & date
        YouTubeResolver.SearchItem online = new YouTubeResolver.SearchItem(
                "abcdefghijk", "Live Mix", "DJ Triệu", "58:56", "3 ngày trước", "UC1", "5,823");
        YouTubeCardAdapter.CardDisplayMeta onlineMeta = YouTubeCardAdapter.resolveCardMeta(online, false);
        assertEquals("DJ Triệu", onlineMeta.channelLabel);
        assertEquals("3 ngày trước", onlineMeta.dateLabel);
        assertEquals("58:56", onlineMeta.durationBadge);
        assertEquals("5,823", onlineMeta.statsLabel);
        assertTrue(onlineMeta.showPlayStatIcon);

        // 2. Cached lockup string without explicit viewCountText
        YouTubeResolver.SearchItem cached = new YouTubeResolver.SearchItem(
                "abcdefghijk", "Track", "Channel", "04:12", "148 N lượt xem • 2 ngày trước", "UC1");
        YouTubeCardAdapter.CardDisplayMeta cachedMeta = YouTubeCardAdapter.resolveCardMeta(cached, false);
        assertEquals("2 ngày trước", cachedMeta.dateLabel);
        assertEquals("148K", cachedMeta.statsLabel);
        assertTrue(cachedMeta.showPlayStatIcon);

        // 3. History row ("Đã nghe • Chạm để phát lại") when playing
        YouTubeResolver.SearchItem hist = new YouTubeResolver.SearchItem(
                "abcdefghijk", "Track", "YouTube", "", "Đã nghe • Chạm để phát lại", "");
        YouTubeCardAdapter.CardDisplayMeta histPlaying = YouTubeCardAdapter.resolveCardMeta(hist, true);
        assertEquals("Đã nghe", histPlaying.dateLabel);
        assertEquals("Đang phát", histPlaying.durationBadge);
        assertEquals("Đang phát", histPlaying.statsLabel);
        assertTrue(histPlaying.showPlayStatIcon);

        // 4. Local offline video & audio ("Trên xe" / "Nhạc xe")
        YouTubeResolver.SearchItem localVid = new YouTubeResolver.SearchItem(
                "content://media/external/video/1", "Clip Xe", "USB", "12:30", "VIDEO • Offline");
        YouTubeCardAdapter.CardDisplayMeta localMeta = YouTubeCardAdapter.resolveCardMeta(localVid, false);
        assertEquals("Trên xe", localMeta.dateLabel);
        assertEquals("12:30", localMeta.durationBadge);
        assertEquals("Video xe", localMeta.statsLabel);
        assertFalse(localMeta.showPlayStatIcon);

        // 5. Keyword search history row ("Đã tìm")
        YouTubeResolver.SearchItem kw = new YouTubeResolver.SearchItem(
                "", "Nhạc trẻ remix", "Từ khóa đã tìm", "", "Chạm để tìm lại");
        YouTubeCardAdapter.CardDisplayMeta kwMeta = YouTubeCardAdapter.resolveCardMeta(kw, false);
        assertEquals("Từ khóa đã tìm", kwMeta.channelLabel);
        assertEquals("Chạm để tìm", kwMeta.dateLabel);
        assertEquals("", kwMeta.statsLabel);

        // 6. Followed channel card ("Kênh")
        YouTubeResolver.SearchItem ch = new YouTubeResolver.SearchItem(
                "abcdefghijk", "Sơn Tùng", "Sơn Tùng", "✓ Theo dõi", YouTubeCardAdapter.CHANNEL_CARD_PREFIX + "followed", "UC1");
        YouTubeCardAdapter.CardDisplayMeta chMeta = YouTubeCardAdapter.resolveCardMeta(ch, false);
        assertEquals("✓ Đang theo dõi", chMeta.statsLabel);
        assertFalse(chMeta.showPlayStatIcon);
    }
}
