package com.car.kitkatlauncher;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** Tìm bài: các câu trả lời chép theo YouTube thật ngày 23/12/2026, đã rút ngắn. */
public class YouTubeSearchTest {

    private static final String ITEM = "{\"videoRenderer\":{\"videoId\":\"K0RnqWuKXJI\",\"title\":{\"runs\":[{\"text\":"
            + "\"Nhạc Vàng\"}]},\"ownerText\":{\"runs\":[{\"text\":\"Kênh A\",\"navigationEndpoint\":{\"browseEndpoint\":"
            + "{\"browseId\":\"UCrp_ulK1x748E5K8y7vBEfA\"}}}]},\"lengthText\":{\"simpleText\":\"1:46:30\"},"
            + "\"publishedTimeText\":{\"simpleText\":\"1 tháng trước\"},\"viewCountText\":{\"simpleText\":\"422.067 lượt xem\"},"
            + "\"navigationEndpoint\":{\"commandMetadata\":{\"webCommandMetadata\":{\"url\":\"/watch?v=K0RnqWuKXJI\"}}}}}";
    private static final String LIVE_ITEM = "{\"videoRenderer\":{\"videoId\":\"DnoTqKe04Rc\",\"title\":{\"runs\":[{\"text\":"
            + "\"Radio 24/7\"}]},\"badges\":[{\"metadataBadgeRenderer\":{\"style\":\"BADGE_STYLE_TYPE_LIVE_NOW\"}}]}}";
    private static final String ANSWER = "{\"contents\":{\"x\":[" + ITEM + "," + LIVE_ITEM + "]}}";

    private interface Behaviour {
        /** @return mã HTTP rồi tới nội dung, cách nhau dấu cách */
        String answer(boolean filtered, boolean page);
    }

    private final List<String> log = new ArrayList<>();

    private YouTubeResolver resolver(final Behaviour behaviour) {
        Interceptor server = chain -> {
            Request r = chain.request();
            boolean page = r.url().encodedPath().equals("/results");
            boolean filtered = r.url().queryParameter("$fields") != null;
            log.add(page ? "trang" : filtered ? "rút gọn" : "đầy đủ");
            String answer = behaviour.answer(filtered, page);
            int space = answer.indexOf(' ');
            return new Response.Builder().request(r).protocol(Protocol.HTTP_1_1).message("x")
                    .code(Integer.parseInt(answer.substring(0, space)))
                    .body(ResponseBody.create(MediaType.parse("text/plain"), answer.substring(space + 1))).build();
        };
        return new YouTubeResolver(null, new OkHttpClient.Builder().addInterceptor(server).build(), null, () -> 0L);
    }

    @Test
    public void readsTheShortAnswer() throws Exception {
        List<YouTubeResolver.SearchItem> found = resolver((filtered, page) -> "200 " + ANSWER)
                .searchBlocking("nhạc vàng", false);
        assertEquals(java.util.Collections.singletonList("rút gọn"), log);
        assertEquals(2, found.size());
        assertEquals("Nhạc Vàng", found.get(0).title);
        assertEquals("Kênh A", found.get(0).author);
        assertEquals("1:46:30", found.get(0).durationText);
        assertEquals("UCrp_ulK1x748E5K8y7vBEfA", found.get(0).channelId);
        assertEquals("Trực tiếp", found.get(1).durationText);
    }

    @Test
    public void asksForTheFullAnswerAndThenThePageWhenTheShortOneIsEmpty() throws Exception {
        assertEquals(2, resolver((filtered, page) -> filtered ? "200 {}" : "200 " + ANSWER)
                .searchBlocking("a", false).size());
        assertEquals("[rút gọn, đầy đủ]", log.toString());
        log.clear();
        assertEquals(2, resolver((filtered, page) -> page
                ? "200 <html><script>var ytInitialData = " + ANSWER + ";</script></html>" : "400 {}")
                .searchBlocking("a", false).size());
        assertEquals("[rút gọn, đầy đủ, trang]", log.toString());
    }

    @Test
    public void tooManyRequestsStopsAtOnceAndIsWorthWaiting() {
        try {
            resolver((filtered, page) -> "429 {}").searchBlocking("a", false);
            fail("phải báo lỗi");
        } catch (Exception e) {
            assertEquals("[rút gọn]", log.toString());
            assertTrue(e.getMessage(), AudioErrorText.isWorthWaiting(e.getMessage()));
        }
    }

    @Test
    public void elevenSmallLettersAreAKeywordNotAVideo() {
        assertTrue(YouTubeResolver.looksLikeAWord("nhactre2026"));
        assertTrue(YouTubeResolver.looksLikeAWord(" remixtiktok "));
        assertTrue(!YouTubeResolver.looksLikeAWord("kJQP7kiw5Fk"));
        assertTrue(!YouTubeResolver.looksLikeAWord("https://youtu.be/kJQP7kiw5Fk"));
        assertTrue(!YouTubeResolver.looksLikeAWord("nhạc trẻ"));
    }

    @Test
    public void relatedSongsFallBackToASearch() throws Exception {
        List<YouTubeResolver.SearchItem> related = resolver((filtered, page) ->
                log.size() <= 2 ? "200 {}" : "200 " + ANSWER).fetchRelatedTracksBlocking("kJQP7kiw5Fk", "Bài đang nghe");
        assertEquals(2, related.size());
        assertEquals("[rút gọn, đầy đủ, rút gọn]", log.toString());
    }
}
