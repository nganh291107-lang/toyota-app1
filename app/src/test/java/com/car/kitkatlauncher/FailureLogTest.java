package com.car.kitkatlauncher;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.Date;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class FailureLogTest {

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void keepsOnlyTheLatestFailuresNewestFirst() throws Exception {
        File dir = folder.getRoot();
        assertTrue(FailureLog.read(dir).isEmpty());
        for (int i = 1; i <= 15; i++) FailureLog.add(dir, new Date(0L), "lỗi " + i + "\nxuống dòng");
        List<String> lines = FailureLog.read(dir);
        assertEquals(12, lines.size());
        assertTrue(lines.get(0), lines.get(0).endsWith("lỗi 15 xuống dòng"));
        assertTrue(lines.get(11), lines.get(11).endsWith("lỗi 4 xuống dòng"));
    }

    @Test
    public void theSameFailureRepeatedDoesNotPushOutTheOthers() throws Exception {
        File dir = folder.getRoot();
        FailureLog.add(dir, new Date(0L), "\"Bài A\": HTTP 403");
        for (int minute = 1; minute <= 40; minute++) {
            FailureLog.add(dir, new Date(minute * 60_000L), "\"Bài B\": Lỗi mạng timeout");
        }
        List<String> lines = FailureLog.read(dir);
        assertEquals(lines.toString(), 2, lines.size());
        assertTrue("giữ lần mới nhất: " + lines.get(0), lines.get(0).contains(":40 \"Bài B\""));
        assertTrue(lines.get(1).contains("Bài A"));
    }
}
