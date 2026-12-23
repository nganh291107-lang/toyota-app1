package com.car.kitkatlauncher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class NewestAppVersionTest {

    private final FakeYouTube.Memory store = new FakeYouTube.Memory();
    private String page = "";
    private final NewestAppVersion versions = new NewestAppVersion(store, () -> {
        if (page.isEmpty()) throw new java.net.SocketTimeoutException();
        return page;
    });

    private static String appStore(String version) {
        return "{\"resultCount\":1,\"results\":[{\"trackId\":544007664,\"version\":\"" + version + "\"}]}";
    }

    @Test
    public void readsOnlyPlausibleNumbers() throws Exception {
        assertEquals("23.05.1", NewestAppVersion.read(appStore("23.05.1")));
        for (String odd : new String[]{"", "23", "23.5.1", "23.05", "23.05.1; rm", "9.05.1", "123.05.1"}) {
            assertEquals(odd, "", NewestAppVersion.read(appStore(odd)));
        }
        assertEquals("", NewestAppVersion.read("{\"resultCount\":0,\"results\":[]}"));
        assertEquals("", NewestAppVersion.read("{}"));
    }

    @Test
    public void onlyANewerNumberReplacesTheBuiltInOne() {
        page = appStore("20.01.1");
        assertFalse("số cũ hơn thì bỏ qua", versions.refresh(0L));
        assertEquals("21.50.524", versions.newerThan("21.50.524"));
        page = appStore("23.05.1");
        assertFalse("vừa hỏi xong thì chưa hỏi lại", versions.refresh(1_000L));
        assertTrue(versions.refresh(NewestAppVersion.ASK_AGAIN_AFTER_MS));
        assertEquals("23.05.1", versions.newerThan("21.50.524"));
        assertEquals("bản app sau này ghi sẵn số mới hơn thì dùng số đó", "24.01.7", versions.newerThan("24.01.7"));
        assertEquals("23.05.1", new NewestAppVersion(store, () -> "").newerThan("21.50.524"));
    }

    @Test
    public void troubleReachingTheAppStoreChangesNothing() {
        assertFalse(versions.refresh(0L));
        page = "<html>";
        assertFalse(versions.refresh(NewestAppVersion.ASK_AGAIN_AFTER_MS));
        assertEquals("21.50.524", versions.newerThan("21.50.524"));
        store.value = "hỏng";
        assertEquals("21.50.524", new NewestAppVersion(store, () -> "").newerThan("21.50.524"));
    }
}
