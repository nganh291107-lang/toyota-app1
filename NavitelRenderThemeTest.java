package com.car.kitkatlauncher;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import javax.xml.parsers.DocumentBuilderFactory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class NavitelRenderThemeTest {

    private static File resolveAsset(String name) {
        File direct = new File("src/main/assets/" + name);
        if (direct.isFile()) return direct;
        return new File("app/src/main/assets/" + name);
    }

    private static Document parseAndValidateTheme(String name, String expectedBg) throws Exception {
        File file = resolveAsset(name);
        assertTrue("Missing render theme asset: " + file.getPath(), file.isFile());

        String raw = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        assertFalse("Theme must not rely on external jar pattern resources", raw.contains("jar:"));
        assertFalse("Theme must avoid heavy pitch-black casings", raw.contains("#000000"));

        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        Document doc = factory.newDocumentBuilder().parse(file);
        Element root = doc.getDocumentElement();
        assertEquals("rendertheme", root.getLocalName());
        assertEquals("5", root.getAttribute("version"));
        assertEquals(expectedBg, root.getAttribute("map-background"));
        assertTrue("Expected highway styling rules in " + name,
                doc.getElementsByTagNameNS("*", "rule").getLength() >= 20);
        return doc;
    }

    @Test
    public void navitelDayAndNightThemesAreValidAndSelfContained() throws Exception {
        Document day = parseAndValidateTheme("navitel_day.xml", "#CED2D9");
        Document night = parseAndValidateTheme("navitel_night.xml", "#171E2C");

        NodeList dayLines = day.getElementsByTagNameNS("*", "line");
        NodeList nightLines = night.getElementsByTagNameNS("*", "line");
        assertTrue(dayLines.getLength() >= 15);
        assertTrue(nightLines.getLength() >= 15);
    }
}
