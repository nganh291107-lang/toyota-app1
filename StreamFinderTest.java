package com.car.kitkatlauncher;

import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import okhttp3.OkHttpClient;

import static com.car.kitkatlauncher.FakeYouTube.Mood;
import static com.car.kitkatlauncher.FakeYouTube.SONG;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** Thử mọi kiểu YouTube và mạng có thể trục trặc khi bấm phát một bài. */
public class StreamFinderTest {

    private final FakeYouTube yt = new FakeYouTube();
    private final FakeYouTube.Memory savedVisitor = new FakeYouTube.Memory();
    private final FakeYouTube.Memory savedWay = new FakeYouTube.Memory();
    private final FakeYouTube.Memory savedVersion = new FakeYouTube.Memory();
    private long now = 1_000L;
    private StreamFinder finder;

    @Before
    public void start() {
        finder = restartedApp();
    }

    private StreamFinder restartedApp() {
        OkHttpClient http = yt.client();
        return new StreamFinder(http, http, http, new VisitorMemory(savedVisitor), new WayMemory(savedWay),
                new NewestAppVersion(savedVersion, () -> YouTubeResolver.fetch(http,
                        new okhttp3.Request.Builder().url(NewestAppVersion.LOOKUP_URL).build(),
                        response -> response.body().string())),
                () -> now);
    }

    private YouTubeResolver.StreamResult find() throws Exception {
        return finder.find(SONG, () -> false);
    }

    private String refusal() throws Exception {
        try {
            find();
            throw new AssertionError("phải báo YouTube từ chối");
        } catch (StreamFinder.StreamRefusedException e) {
            assertTrue("phải chờ rồi thử lại chứ không bỏ bài: " + e.getMessage(),
                    AudioErrorText.isWorthWaiting(AudioErrorText.describe(e)));
            return e.getMessage();
        }
    }

    private String songProblem() throws Exception {
        try {
            find();
            throw new AssertionError("phải báo bài không nghe được");
        } catch (StreamFinder.SongUnavailableException e) {
            assertFalse("lỗi của bài thì chuyển bài, không ngồi chờ: " + e.getMessage(),
                    AudioErrorText.isWorthWaiting(e.getMessage()));
            return e.getMessage();
        }
    }

    // ---- mọi thứ bình thường

    @Test
    public void normalSongNeedsTwoRequestsAndIsPlayableToTheEnd() throws Exception {
        YouTubeResolver.StreamResult song = find();
        assertEquals(Arrays.asList("hỏi ANDROID", "đọc ANDROID 140 từ " + (yt.file.length - 2)), yt.log);
        assertEquals("Bài thử", song.title);
        assertEquals(SONG, song.videoId);
        assertEquals(WayMemory.Way.ANDROID, song.way);
        assertTrue(song.audioUrl, song.audioUrl.contains("itag=140"));
        assertTrue(song.confirmed);
        assertFalse(song.isHls);
        assertTrue("link giữ được vài tiếng", song.lifetimeMs >= 4L * 3_600_000L);
    }

    // ---- YouTube siết từng cách

    @Test
    public void switchesToAnotherAppWhenOnlyTheFirstMinuteIsAllowedAndRemembersIt() throws Exception {
        yt.with("ANDROID", Mood.CUT_SHORT);
        assertEquals(WayMemory.Way.IOS, find().way);
        yt.log.clear();
        assertEquals(WayMemory.Way.IOS, find().way);
        assertEquals("bài sau dùng luôn cách đang được", 2, yt.log.size());

        finder = restartedApp();
        yt.log.clear();
        assertEquals("tắt máy mở lại vẫn nhớ", WayMemory.Way.IOS, find().way);
        assertEquals(2, yt.log.size());
    }

    @Test
    public void everyRefusalOfTwoAppsStillPlaysThroughTheThird() throws Exception {
        for (Mood mood : new Mood[]{Mood.CUT_SHORT, Mood.ASKS_IF_ROBOT, Mood.PLEASE_SIGN_IN, Mood.RELOAD_PAGE,
                Mood.APP_NO_LONGER_SUPPORTED, Mood.NOT_FOR_THIS_APP, Mood.HTTP_400, Mood.HTTP_403, Mood.HTTP_404, Mood.HTTP_500, Mood.WEB_PAGE}) {
            yt.everyone(mood).with("VISIONOS", Mood.GOOD);
            finder = restartedApp();
            savedWay.value = null;
            YouTubeResolver.StreamResult song = find();
            assertEquals(mood.name(), WayMemory.Way.VISIONOS, song.way);
            assertTrue(mood.name(), song.confirmed);
        }
    }

    /** Không ứng dụng nào được trả lời thì là YouTube từ chối, dù từ chối kiểu gì: chờ rồi thử lại, không nhảy hết danh sách. */
    @Test
    public void whenEveryAppIsRefusedTheSongIsKeptAndRetried() throws Exception {
        for (Mood mood : new Mood[]{Mood.CUT_SHORT, Mood.ASKS_IF_ROBOT, Mood.RELOAD_PAGE, Mood.APP_NO_LONGER_SUPPORTED,
                Mood.HTTP_400, Mood.HTTP_403, Mood.HTTP_404, Mood.HTTP_500, Mood.WEB_PAGE}) {
            yt.everyone(mood);
            yt.segmentsAllowed = false;
            savedVersion.value = null;
            finder = restartedApp();
            String said = refusal();
            assertTrue(mood + ": " + said, AudioErrorText.isYouTubeRefusing(said));
        }
    }

    @Test
    public void childrenSongsPlayEvenWhenTheCurrentAppCannotOpenThem() throws Exception {
        savedWay.value = "VISIONOS";
        finder = restartedApp();
        yt.with("VISIONOS", Mood.NOT_FOR_THIS_APP);
        assertEquals(WayMemory.Way.ANDROID, find().way);
    }

    @Test
    public void changesVisitorWhenTheFirstOneIsLimited() throws Exception {
        yt.everyone(Mood.ASKS_IF_ROBOT).with("VISIONOS", Mood.GOOD);
        yt.segmentsAllowed = false;
        yt.visitorsToHand.clear();
        yt.visitorsToHand.addAll(Arrays.asList("bad1", "good2"));
        YouTubeResolver.StreamResult song = find();
        assertEquals(WayMemory.Way.VISIONOS, song.way);
        yt.log.clear();
        find();
        assertEquals("bài sau dùng lại mã tốt, không xin mã mới",
                Arrays.asList("hỏi VISIONOS good2", "đọc VISIONOS 140 từ " + (yt.file.length - 2)), yt.log);
    }

    @Test
    public void fallsBackToSegmentsWhenDirectLinksAreGone() throws Exception {
        for (Mood mood : new Mood[]{Mood.SEGMENTS_ONLY, Mood.CUT_SHORT}) {
            yt.everyone(mood);
            savedWay.value = null;
            finder = restartedApp();
            yt.log.clear();
            YouTubeResolver.StreamResult song = find();
            assertEquals(WayMemory.Way.ANDROID_SEGMENTS, song.way);
            assertEquals("dùng lại câu trả lời đã có, không hỏi ANDROID lần nữa", 1, yt.count("hỏi ANDROID"));
            assertArrayEquals("ghép lại đúng từng byte của tệp gốc", yt.file, readAll(song.segments, 0L));

            yt.log.clear();
            assertEquals(WayMemory.Way.ANDROID_SEGMENTS, find().way);
            assertEquals("bài sau vào thẳng cách này", 1, yt.count("hỏi"));
        }
    }

    @Test
    public void whenEverythingIsRefusedItGivesUpQuicklyAndAsksToWait() throws Exception {
        yt.segmentsAllowed = false;
        for (Mood mood : new Mood[]{Mood.CUT_SHORT, Mood.SEGMENTS_ONLY, Mood.ASKS_IF_ROBOT, Mood.RELOAD_PAGE,
                Mood.WEB_PAGE, Mood.HTTP_403, Mood.HTTP_500}) {
            yt.everyone(mood);
            finder = restartedApp();
            yt.log.clear();
            String reason = refusal();
            assertTrue(mood + " → " + yt.log, yt.log.size() <= 30);
            assertFalse(mood + ": " + reason, reason.isEmpty());
        }
        yt.everyone(Mood.GOOD);
        assertNotNull("hết bị hạn chế là phát được ngay", find());
    }

    @Test
    public void stopsAskingWhenYouTubeSaysTooManyRequests() throws Exception {
        yt.everyone(Mood.HTTP_429);
        assertTrue(refusal().contains("429"));
        assertEquals("hỏi dồn thêm chỉ bị chặn lâu hơn", 2, yt.log.size());
    }

    // ---- phiên bản cũ

    @Test
    public void asksTheAppStoreForANewVersionWhenYouTubeSaysTooOld() throws Exception {
        yt.with("VISIONOS", Mood.ASKS_IF_ROBOT);
        yt.oldestVersionAccepted = "23";
        yt.appStoreVersion = "23.48.2";
        assertEquals(WayMemory.Way.ANDROID, find().way);
        assertEquals(1, yt.count("hỏi App Store"));
        assertEquals("23.48.2", savedVersion.value);

        finder = restartedApp();
        yt.log.clear();
        assertEquals(WayMemory.Way.ANDROID, find().way);
        assertEquals("lần sau mở app dùng luôn số đã lưu", 2, yt.log.size());
    }

    @Test
    public void doesNotAskTheAppStoreAgainAndAgain() throws Exception {
        yt.with("VISIONOS", Mood.ASKS_IF_ROBOT);
        yt.oldestVersionAccepted = "99";
        refusal();
        refusal();
        assertEquals(1, yt.count("hỏi App Store"));
        now += NewestAppVersion.ASK_AGAIN_AFTER_MS + 1L;
        refusal();
        assertEquals(2, yt.count("hỏi App Store"));
    }

    @Test
    public void stillWorksIfYouTubeStopsSupportingTheFieldFilter() throws Exception {
        yt.fieldFilterSupported = false;
        assertEquals(WayMemory.Way.ANDROID, find().way);
        yt.log.clear();
        find();
        assertEquals("lần sau không thử lọc nữa", 1, yt.count("hỏi"));
    }

    // ---- lỗi của riêng bài

    @Test
    public void brokenSongIsReportedAfterTwoAppsAgree() throws Exception {
        Object[][] cases = {
                {Mood.GONE, "xóa"}, {Mood.PRIVATE, "riêng tư"}, {Mood.AGE, "tuổi"}, {Mood.COUNTRY, "Việt Nam"},
                {Mood.NOT_STARTED, "chưa bắt đầu"}};
        for (Object[] c : cases) {
            yt.everyone((Mood) c[0]);
            finder = restartedApp();
            yt.log.clear();
            String reason = songProblem();
            assertTrue(reason, reason.contains((String) c[1]));
            assertEquals("chỉ hỏi hai ứng dụng rồi chuyển bài: " + yt.log, 2, yt.log.size());
        }
    }

    @Test
    public void brokenSongDoesNotSpoilTheNextOne() throws Exception {
        yt.everyone(Mood.GONE);
        songProblem();
        yt.everyone(Mood.GOOD);
        yt.log.clear();
        assertEquals(WayMemory.Way.ANDROID, find().way);
        assertEquals(2, yt.log.size());
    }

    @Test
    public void vagueReasonsFromAllAppsCountAsABrokenSong() throws Exception {
        yt.everyone(Mood.NOT_FOR_THIS_APP);
        songProblem();
        assertEquals(3, yt.count("hỏi"));
    }

    // ---- mạng

    @Test
    public void survivesDroppedConnections() throws Exception {
        yt.dropFirst = 2;
        assertEquals(WayMemory.Way.ANDROID, find().way);
        assertEquals("rớt www.youtube.com", yt.log.get(0));
        assertEquals(2, yt.count("rớt"));
    }

    @Test
    public void networkLossIsReportedAsNetworkLossNotAsABadSong() throws Exception {
        yt.dropFirst = 99;
        try {
            find();
            fail("phải báo lỗi mạng");
        } catch (Exception e) {
            assertTrue(e.toString(), AudioErrorText.isConnectionDrop(e));
            assertTrue(AudioErrorText.isNetworkProblem(AudioErrorText.describe(e)));
        }
        assertEquals("thử đủ ba lần, lần cuối qua máy chủ khác",
                Arrays.asList("rớt www.youtube.com", "rớt www.youtube.com", "rớt youtubei.googleapis.com"), yt.log);
    }

    @Test
    public void usesTheSecondMusicServerWhenTheFirstIsUnreachable() throws Exception {
        yt.deadHosts.add("rr1---sn-a.googlevideo.com");
        YouTubeResolver.StreamResult song = find();
        assertTrue(song.audioUrl, song.audioUrl.startsWith("https://rr4---sn-b.googlevideo.com/song?itag=140"));
        assertTrue(song.confirmed);
    }

    @Test
    public void handsTheLinkToThePlayerWhenBothMusicServersAreUnreachable() throws Exception {
        yt.deadHosts.addAll(Arrays.asList("rr1---sn-a.googlevideo.com", "rr4---sn-b.googlevideo.com"));
        YouTubeResolver.StreamResult song = find();
        assertFalse(song.confirmed);
        assertTrue(song.audioUrl.startsWith("https://rr1---sn-a.googlevideo.com/"));
        assertNull("chưa chắc nghe được nên chưa nhớ cách này", savedWay.value);
    }

    @Test
    public void stopsAsSoonAsTheDriverPicksAnotherSong() throws Exception {
        yt.everyone(Mood.CUT_SHORT);
        final List<String> log = yt.log;
        try {
            finder.find(SONG, () -> log.size() >= 2);
            fail("phải dừng");
        } catch (StreamFinder.StreamRefusedException expected) {
            assertEquals(2, log.size());
        }
    }

    // ---- đang phát thì bị cắt

    @Test
    public void afterALinkIsRejectedMidSongAnotherWayIsUsed() throws Exception {
        YouTubeResolver.StreamResult first = find();
        finder.onStreamRejected(first.way);
        YouTubeResolver.StreamResult second = find();
        assertEquals(WayMemory.Way.IOS, second.way);
        finder.onStreamRejected(second.way);
        assertEquals(WayMemory.Way.VISIONOS, find().way);
    }

    @Test
    public void aNewNetworkForgetsOldRefusals() throws Exception {
        finder.onStreamRejected(find().way);
        finder.onNetworkChanged();
        yt.log.clear();
        assertEquals(WayMemory.Way.ANDROID, find().way);
    }

    // ---- bảng "Chẩn đoán"

    @Test
    public void theDiagnosticsTryEveryWayWithoutChangingTheOneInUse() throws Exception {
        yt.with("ANDROID", Mood.CUT_SHORT).with("VISIONOS", Mood.HTTP_403);
        find();
        assertEquals("IOS", savedWay.value);
        String report = finder.describeWays(SONG);
        assertEquals("IOS", savedWay.value);
        assertTrue(report, report.contains("đang dùng cách iPhone"));
        assertTrue(report, report.contains("\n    Android: KHÔNG ĐƯỢC, YouTube chỉ cho nghe phút đầu của bài, "));
        assertTrue(report, report.contains("\n    iPhone: nghe được trọn bài, "));
        assertTrue(report, report.contains("\n    Vision: KHÔNG ĐƯỢC, YouTube từ chối, HTTP 403, "));
        assertTrue(report, report.contains("\n    Android từng đoạn: nghe được trọn bài, "));
        yt.dropFirst = Integer.MAX_VALUE;
        assertTrue(finder.describeWays(SONG).contains("\n    Android: lỗi, Lỗi mạng "));
    }

    // ---- phát trực tiếp

    @Test
    public void liveStreamUsesTheLightestPlaylistWithSound() throws Exception {
        yt.everyone(Mood.LIVE);
        YouTubeResolver.StreamResult live = find();
        assertTrue(live.isLive);
        assertTrue(live.isHls);
        assertNull(live.audioUrl);
        assertEquals("https://manifest.googlevideo.com/144p", live.videoUrl);
        assertEquals("không giữ lại để dùng sau", 0L, live.lifetimeMs);
        assertEquals("không tải thử luồng riêng vì nó chỉ dài vài giây", 0, yt.count("đọc"));
    }

    private static byte[] readAll(SabrAudio audio, long from) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[7_001];
        long at = from;
        for (int n = audio.read(at, buffer, 0, buffer.length); n > 0; n = audio.read(at, buffer, 0, buffer.length)) {
            out.write(buffer, 0, n);
            at += n;
        }
        return out.toByteArray();
    }
}
