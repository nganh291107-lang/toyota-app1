package com.car.kitkatlauncher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AppUpdaterTest {
    @Test
    public void comparesVersionsNumberByNumber() {
        assertTrue(AppUpdater.isNewer("2.15", "2.14"));
        assertTrue(AppUpdater.isNewer("v2.10", "2.9"));
        assertTrue(AppUpdater.isNewer("2.14.1", "2.14"));
        assertFalse(AppUpdater.isNewer("2.14", "2.14"));
        assertFalse(AppUpdater.isNewer("2.14.0", "2.14"));
        assertFalse(AppUpdater.isNewer("2.9", "2.14"));
        assertFalse(AppUpdater.isNewer("ban-moi", "2.14"));
    }

    @Test
    public void takesTheReleaseApkAndNeverATestBuild() throws Exception {
        AppUpdater.Release r = AppUpdater.parse("{\"tag_name\":\"v2.15\",\"assets\":["
                + "{\"name\":\"ma-nguon.zip\",\"browser_download_url\":\"https://x/z\",\"size\":1},"
                + "{\"name\":\"CarKitKatLauncher-2.16-TU-THU.apk\",\"browser_download_url\":\"https://x/t\",\"size\":2},"
                + "{\"name\":\"CarKitKatLauncher-2.15.apk\",\"browser_download_url\":\"https://x/a\",\"size\":3}]}");
        assertEquals("2.15", r.version);
        assertEquals("https://x/a", r.url);
        assertEquals(3L, r.size);
    }

    @Test
    public void usesTheTagWhenTheFileNameHasNoNumberAndIgnoresPlainHttp() throws Exception {
        assertEquals("2.15", AppUpdater.parse("{\"tag_name\":\"v2.15\",\"assets\":[{\"name\":\"app.apk\",\"browser_download_url\":\"https://x/a\"}]}").version);
        assertNull(AppUpdater.parse("{\"tag_name\":\"v2.15\",\"assets\":[{\"name\":\"app.apk\",\"browser_download_url\":\"http://x/a\"}]}"));
        assertNull(AppUpdater.parse("{\"tag_name\":\"v2.15\",\"assets\":[]}"));
    }
}
