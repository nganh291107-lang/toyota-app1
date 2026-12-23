package com.car.kitkatlauncher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** Hai danh sách chép theo đúng câu trả lời thật ngày 23/12/2026, chỉ rút ngắn địa chỉ. */
public class LivePlaylistTest {

    private static final String MASTER = "https://manifest.googlevideo.com/api/manifest/hls_variant/id/1/file/index.m3u8";

    @Test
    public void androidAnswerGivesTheSmallestPictureWithSound() {
        String list = "#EXTM3U\n#EXT-X-INDEPENDENT-SEGMENTS\n"
                + "#EXT-X-STREAM-INF:BANDWIDTH=1209862,CODECS=\"mp4a.40.2,avc1.4D401E\",RESOLUTION=640x360,FRAME-RATE=30\n"
                + "https://manifest.googlevideo.com/360\n"
                + "#EXT-X-STREAM-INF:BANDWIDTH=290288,CODECS=\"mp4a.40.5,avc1.42C00B\",RESOLUTION=256x144,FRAME-RATE=15\n"
                + "https://manifest.googlevideo.com/144\n"
                + "#EXT-X-STREAM-INF:BANDWIDTH=546239,CODECS=\"mp4a.40.5,avc1.4D4015\",RESOLUTION=426x240,FRAME-RATE=30\n"
                + "https://manifest.googlevideo.com/240\n";
        assertEquals("https://manifest.googlevideo.com/144", LivePlaylist.lightestWithSound(list, MASTER));
        assertEquals("xuống dòng kiểu Windows cũng đọc được", "https://manifest.googlevideo.com/144",
                LivePlaylist.lightestWithSound(list.replace("\n", "\r\n"), MASTER));
    }

    @Test
    public void iosAnswerKeepsSoundApartSoTheSoundListIsUsed() {
        String list = "#EXTM3U\n#EXT-X-INDEPENDENT-SEGMENTS\n"
                + "#EXT-X-MEDIA:URI=\"https://manifest.googlevideo.com/233\",TYPE=AUDIO,GROUP-ID=\"233\",NAME=\"Default\"\n"
                + "#EXT-X-MEDIA:URI=\"https://manifest.googlevideo.com/234\",TYPE=AUDIO,GROUP-ID=\"234\",NAME=\"Default\"\n"
                + "#EXT-X-STREAM-INF:BANDWIDTH=290288,CODECS=\"avc1.42C00B,mp4a.40.5\",RESOLUTION=256x144,AUDIO=\"233\"\n"
                + "https://manifest.googlevideo.com/video-only\n";
        assertEquals("https://manifest.googlevideo.com/234", LivePlaylist.lightestWithSound(list, MASTER));
    }

    @Test
    public void unusualListsAreHandedOverAsTheyAre() {
        String segmentsAlready = "#EXTM3U\n#EXT-X-TARGETDURATION:5\n#EXTINF:5.0,\nhttps://rr1.googlevideo.com/a.ts\n";
        assertEquals(MASTER, LivePlaylist.lightestWithSound(segmentsAlready, MASTER));
        assertEquals(MASTER, LivePlaylist.lightestWithSound("", MASTER));
        String relative = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nsmall.m3u8\n";
        assertEquals("https://manifest.googlevideo.com/api/manifest/hls_variant/id/1/file/small.m3u8",
                LivePlaylist.lightestWithSound(relative, MASTER));
    }
}
