package com.car.kitkatlauncher;

import org.junit.Assert;
import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;

public class RouteNavigationDirectionTest {

    private static final double BASE_LAT = 21.0000;
    private static final double BASE_LON = 105.8500;

    private static double dLat(double northMeters) {
        return northMeters / 111195.0;
    }

    private static double dLon(double eastMeters) {
        return eastMeters / (111195.0 * Math.cos(Math.toRadians(BASE_LAT)));
    }

    @Test
    public void testPickActiveStepDoesNotSkipBeforeLeftTurnCorner() {
        // North 100m -> Left (West) 30m -> Right (North) 80m
        double[] lats = new double[]{
                BASE_LAT,
                BASE_LAT + dLat(100.0),
                BASE_LAT + dLat(100.0),
                BASE_LAT + dLat(180.0)
        };
        double[] lons = new double[]{
                BASE_LON,
                BASE_LON,
                BASE_LON + dLon(-30.0),
                BASE_LON + dLon(-30.0)
        };

        List<RouteResolver.RouteStep> steps = Arrays.asList(
                new RouteResolver.RouteStep("Xuất phát", "Đường A", 100.0, lats[0], lons[0], "depart", "", 0),
                new RouteResolver.RouteStep("Rẽ trái • Đường B", "Đường B", 30.0, lats[1], lons[1], "turn", "left", 1),
                new RouteResolver.RouteStep("Rẽ phải • Đường C", "Đường C", 80.0, lats[2], lons[2], "turn", "right", 2),
                new RouteResolver.RouteStep("Đến: Đích", "", 0.0, lats[3], lons[3], "arrive", "", 3)
        );

        // At start (0m): depart step 0 advances cleanly to first upcoming turn (step 1: Rẽ trái)
        int stepAtStart = RouteResolver.pickActiveStepIndex(
                steps, lats, lons, 0, lats[0], lons[0], lats[0], lons[0], 0);
        Assert.assertEquals(1, stepAtStart);

        // 20m BEFORE left-turn corner (under old <35m bug this jumped prematurely to "Rẽ phải")
        double car20mBeforeLat = BASE_LAT + dLat(80.0);
        RouteResolver.PolylineProjection projBefore =
                RouteResolver.projectOntoPolyline(car20mBeforeLat, BASE_LON, lats, lons, 0, lats.length - 1);
        int stepBeforeCorner = RouteResolver.pickActiveStepIndex(
                steps, lats, lons, projBefore.segIndex, projBefore.projLat, projBefore.projLon,
                car20mBeforeLat, BASE_LON, 1);
        Assert.assertEquals("Must stay on Rẽ trái 20m before corner", 1, stepBeforeCorner);

        // 4m PAST left-turn corner (< 10m clear threshold) -> still on step 1
        double car4mPastLon = BASE_LON + dLon(-4.0);
        RouteResolver.PolylineProjection proj4mPast =
                RouteResolver.projectOntoPolyline(lats[1], car4mPastLon, lats, lons, 0, lats.length - 1);
        int step4mPast = RouteResolver.pickActiveStepIndex(
                steps, lats, lons, proj4mPast.segIndex, proj4mPast.projLat, proj4mPast.projLon,
                lats[1], car4mPastLon, 1);
        Assert.assertEquals("Must stay on step 1 right after vertex (<10m)", 1, step4mPast);

        // 12m PAST left-turn corner (>= 10m along route) -> advances to step 2 (Rẽ phải)
        double car12mPastLon = BASE_LON + dLon(-12.0);
        RouteResolver.PolylineProjection proj12mPast =
                RouteResolver.projectOntoPolyline(lats[1], car12mPastLon, lats, lons, 0, lats.length - 1);
        int step12mPast = RouteResolver.pickActiveStepIndex(
                steps, lats, lons, proj12mPast.segIndex, proj12mPast.projLat, proj12mPast.projLon,
                lats[1], car12mPastLon, 1);
        Assert.assertEquals("Must advance to Rẽ phải after clearing Rẽ trái >= 10m", 2, step12mPast);
    }

    @Test
    public void testPickActiveStepLegacyStepWithoutPolyIdx() {
        double[] lats = new double[]{
                BASE_LAT,
                BASE_LAT + dLat(60.0),
                BASE_LAT + dLat(60.0)
        };
        double[] lons = new double[]{
                BASE_LON,
                BASE_LON,
                BASE_LON + dLon(60.0)
        };

        List<RouteResolver.RouteStep> legacySteps = Arrays.asList(
                new RouteResolver.RouteStep("Rẽ phải", "Đường X", 60.0, lats[1], lons[1], "turn", "right"),
                new RouteResolver.RouteStep("Đến đích", "", 0.0, lats[2], lons[2], "arrive", "")
        );

        double dBefore = RouteResolver.distanceAlongRouteToStep(
                legacySteps.get(0), lats, lons, 0,
                BASE_LAT + dLat(45.0), BASE_LON,
                BASE_LAT + dLat(45.0), BASE_LON, true);
        Assert.assertTrue("Expected ~15m to legacy step, got " + dBefore,
                dBefore > 13.0 && dBefore < 17.0);

        int pickedBefore = RouteResolver.pickActiveStepIndex(
                legacySteps, lats, lons, 0,
                BASE_LAT + dLat(45.0), BASE_LON,
                BASE_LAT + dLat(45.0), BASE_LON, 0);
        Assert.assertEquals(0, pickedBefore);
    }

    @Test
    public void testAlignModifierWithGeometryFlipsWrongLeftRightAndPreservesSpecialTypes() {
        // Left bend (-90 deg): North 50m -> West 50m
        double[] leftLats = new double[]{BASE_LAT, BASE_LAT + dLat(50.0), BASE_LAT + dLat(50.0)};
        double[] leftLons = new double[]{BASE_LON, BASE_LON, BASE_LON + dLon(-50.0)};
        Assert.assertEquals("left", RouteResolver.alignModifierWithGeometry("turn", "right", leftLats, leftLons, 1));
        Assert.assertEquals("slight left", RouteResolver.alignModifierWithGeometry("off ramp", "slight right", leftLats, leftLons, 1));

        // Right bend (+90 deg): North 50m -> East 50m
        double[] rightLats = new double[]{BASE_LAT, BASE_LAT + dLat(50.0), BASE_LAT + dLat(50.0)};
        double[] rightLons = new double[]{BASE_LON, BASE_LON, BASE_LON + dLon(50.0)};
        Assert.assertEquals("right", RouteResolver.alignModifierWithGeometry("turn", "left", rightLats, rightLons, 1));
        Assert.assertEquals("right", RouteResolver.alignModifierWithGeometry("fork", "", rightLats, rightLons, 1));

        // Gentle slight curve (~15 deg right) must never flip an explicit modifier
        double[] slightLats = new double[]{BASE_LAT, BASE_LAT + dLat(50.0), BASE_LAT + dLat(100.0)};
        double[] slightLons = new double[]{BASE_LON, BASE_LON, BASE_LON + dLon(13.0)};
        Assert.assertEquals("slight left", RouteResolver.alignModifierWithGeometry("fork", "slight left", slightLats, slightLons, 1));

        // Special types (roundabout & uturn) must stay untouched
        Assert.assertEquals("right", RouteResolver.alignModifierWithGeometry("roundabout", "right", leftLats, leftLons, 1));
        Assert.assertEquals("uturn", RouteResolver.alignModifierWithGeometry("turn", "uturn", leftLats, leftLons, 1));

        // Sweeping curve where +/-18m bends ~20 deg right and +/-38m bends ~65 deg right
        double[] sweepLats = new double[]{
                BASE_LAT,
                BASE_LAT + dLat(25.0),
                BASE_LAT + dLat(45.0),
                BASE_LAT + dLat(60.0),
                BASE_LAT + dLat(62.0)
        };
        double[] sweepLons = new double[]{
                BASE_LON,
                BASE_LON,
                BASE_LON + dLon(6.0),
                BASE_LON + dLon(18.0),
                BASE_LON + dLon(48.0)
        };
        Assert.assertEquals("right", RouteResolver.alignModifierWithGeometry("continue", "left", sweepLats, sweepLons, 2));
        float aheadBrg = RouteResolver.polylineBearingAheadDeg(sweepLats, sweepLons, 0, 20.0);
        Assert.assertTrue("Expected forward north-ish bearing (~0 deg), got " + aheadBrg,
                aheadBrg < 25.0f || aheadBrg > 335.0f);
    }

    @Test
    public void testValhallaManeuverMappingsCoverRampsExitsForksAndMerges() {
        Assert.assertEquals("off ramp", RouteResolver.mapValhallaManeuverType(18));
        Assert.assertEquals("slight right", RouteResolver.mapValhallaManeuverModifier(18));
        Assert.assertEquals("↗", RouteResolver.maneuverArrow("off ramp", RouteResolver.mapValhallaManeuverModifier(18)));

        Assert.assertEquals("off ramp", RouteResolver.mapValhallaManeuverType(19));
        Assert.assertEquals("slight left", RouteResolver.mapValhallaManeuverModifier(19));
        Assert.assertEquals("↖", RouteResolver.maneuverArrow("off ramp", RouteResolver.mapValhallaManeuverModifier(19)));

        Assert.assertEquals("off ramp", RouteResolver.mapValhallaManeuverType(20));
        Assert.assertEquals("right", RouteResolver.mapValhallaManeuverModifier(20));
        Assert.assertEquals("↱", RouteResolver.maneuverArrow("off ramp", RouteResolver.mapValhallaManeuverModifier(20)));

        Assert.assertEquals("off ramp", RouteResolver.mapValhallaManeuverType(21));
        Assert.assertEquals("left", RouteResolver.mapValhallaManeuverModifier(21));
        Assert.assertEquals("↰", RouteResolver.maneuverArrow("off ramp", RouteResolver.mapValhallaManeuverModifier(21)));

        Assert.assertEquals("fork", RouteResolver.mapValhallaManeuverType(23));
        Assert.assertEquals("slight right", RouteResolver.mapValhallaManeuverModifier(23));

        Assert.assertEquals("fork", RouteResolver.mapValhallaManeuverType(24));
        Assert.assertEquals("slight left", RouteResolver.mapValhallaManeuverModifier(24));

        Assert.assertEquals("merge", RouteResolver.mapValhallaManeuverType(25));
        Assert.assertEquals("slight right", RouteResolver.mapValhallaManeuverModifier(37));
        Assert.assertEquals("slight left", RouteResolver.mapValhallaManeuverModifier(38));
    }

    @Test
    public void testDistanceAlongRouteToStepTracksPolylineDistance() {
        // L-shape before turn: 100m North -> 100m East -> step at index 2 (North)
        double[] lats = new double[]{
                BASE_LAT,
                BASE_LAT + dLat(100.0),
                BASE_LAT + dLat(100.0),
                BASE_LAT + dLat(160.0)
        };
        double[] lons = new double[]{
                BASE_LON,
                BASE_LON,
                BASE_LON + dLon(100.0),
                BASE_LON + dLon(100.0)
        };
        RouteResolver.RouteStep turnStep = new RouteResolver.RouteStep(
                "Rẽ trái", "Đường D", 60.0, lats[2], lons[2], "turn", "left", 2);

        // Car at 50m North along first leg: straight-line to v2 is ~112m, along route is 50 + 100 = 150m
        double carLat = BASE_LAT + dLat(50.0);
        double alongDist = RouteResolver.distanceAlongRouteToStep(
                turnStep, lats, lons, 0, carLat, BASE_LON, carLat, BASE_LON, true);
        Assert.assertTrue("Expected ~150m along route, got " + alongDist,
                alongDist > 145.0 && alongDist < 155.0);

        // When car has passed vertex 2 by 5m (before advancing), remaining distance to turn is 0m
        double pastLat = BASE_LAT + dLat(105.0);
        double pastDist = RouteResolver.distanceAlongRouteToStep(
                turnStep, lats, lons, 2, pastLat, BASE_LON + dLon(100.0), pastLat, BASE_LON + dLon(100.0), true);
        Assert.assertEquals(0.0, pastDist, 0.01);
    }

    @Test
    public void testCleanStepsPrunesStraightNoiseAndAccumulatesDistance() {
        double[] lats = new double[]{
                BASE_LAT,
                BASE_LAT + dLat(80.0),
                BASE_LAT + dLat(165.0),
                BASE_LAT + dLat(260.0),
                BASE_LAT + dLat(260.0)
        };
        double[] lons = new double[]{
                BASE_LON,
                BASE_LON,
                BASE_LON + dLon(12.0), // ~8 deg gentle bend (sub-25 deg)
                BASE_LON + dLon(22.0),
                BASE_LON + dLon(120.0)
        };
        List<RouteResolver.RouteStep> raw = Arrays.asList(
                new RouteResolver.RouteStep("Xuất phát • Đường Z115", "Đường Z115", 80.0, lats[0], lons[0], "depart", "", 0),
                new RouteResolver.RouteStep("Đi thẳng", "", 85.0, lats[1], lons[1], "continue", "", 1),
                new RouteResolver.RouteStep("Chếch phải • Đường Z115", "Đường Z115", 95.0, lats[2], lons[2], "turn", "slight right", 2),
                new RouteResolver.RouteStep("Rẽ phải • Lương Ngọc Quyến", "Lương Ngọc Quyến", 98.0, lats[3], lons[3], "turn", "right", 3),
                new RouteResolver.RouteStep("Đến: Đích", "", 0.0, lats[4], lons[4], "arrive", "", 4)
        );
        List<RouteResolver.RouteStep> cleaned = RouteResolver.cleanSteps(raw, lats, lons);
        Assert.assertEquals(3, cleaned.size());
        Assert.assertEquals("depart", cleaned.get(0).maneuverType);
        Assert.assertEquals(260.0, cleaned.get(0).distanceMeters, 0.5);
        Assert.assertEquals("right", cleaned.get(1).modifier);
        Assert.assertEquals("Lương Ngọc Quyến", cleaned.get(1).streetName);
        Assert.assertEquals("arrive", cleaned.get(2).maneuverType);
    }

    @Test
    public void testVoiceNavigatorFiltersNoiseAndBuildsDecisivePrompts() {
        RouteResolver.RouteStep depart = new RouteResolver.RouteStep(
                "Xuất phát", "Đường Z115", 100.0, BASE_LAT, BASE_LON, "depart", "", 0);
        RouteResolver.RouteStep straight = new RouteResolver.RouteStep(
                "Đi thẳng", "", 90.0, BASE_LAT, BASE_LON, "continue", "", 1);
        RouteResolver.RouteStep leftTurn = new RouteResolver.RouteStep(
                "Rẽ trái • QL.3", "QL.3", 70.0, BASE_LAT, BASE_LON, "turn", "left", 2);
        RouteResolver.RouteStep rightFollow = new RouteResolver.RouteStep(
                "Rẽ phải • Đường Z115", "Đường Z115", 120.0, BASE_LAT, BASE_LON, "turn", "right", 3);
        RouteResolver.RouteStep roundabout = new RouteResolver.RouteStep(
                "Vào vòng xuyến, ra lối thứ 2", "Phan Đình Phùng", 150.0, BASE_LAT, BASE_LON, "roundabout", "", 4);
        RouteResolver.RouteStep arrive = new RouteResolver.RouteStep(
                "Đến: Chợ Thái", "", 0.0, BASE_LAT, BASE_LON, "arrive", "", 5);

        Assert.assertFalse(VoiceNavigator.isActionableVoiceStep(depart));
        Assert.assertFalse(VoiceNavigator.isActionableVoiceStep(straight));
        Assert.assertTrue(VoiceNavigator.isActionableVoiceStep(leftTurn));
        Assert.assertTrue(VoiceNavigator.isActionableVoiceStep(roundabout));
        Assert.assertTrue(VoiceNavigator.isActionableVoiceStep(arrive));

        Assert.assertEquals("250 mét", VoiceNavigator.formatVoiceDistance(244.0));
        Assert.assertEquals("1 phẩy 5 ki lô mét", VoiceNavigator.formatVoiceDistance(1520.0));
        Assert.assertEquals("Quốc lộ 3", VoiceNavigator.expandVietnameseRoadAbbreviations("QL.3"));
        Assert.assertEquals("Đường tỉnh 261", VoiceNavigator.expandVietnameseRoadAbbreviations("ĐT261"));
        Assert.assertEquals("Đường Lương Ngọc Quyến", VoiceNavigator.expandVietnameseRoadAbbreviations("Đ. Lương Ngọc Quyến"));

        String preWarn = VoiceNavigator.buildDecisiveTurnPrompt(leftTurn, rightFollow, 240.0, false, "Chợ Thái");
        Assert.assertEquals("Phía trước 250 mét, rẽ trái vào Quốc lộ 3.", preWarn);

        String immCompound = VoiceNavigator.buildDecisiveTurnPrompt(leftTurn, rightFollow, 30.0, true, "Chợ Thái");
        Assert.assertEquals("Rẽ trái vào Quốc lộ 3, rồi rẽ phải.", immCompound);

        String rbImm = VoiceNavigator.buildDecisiveTurnPrompt(roundabout, null, 25.0, true, "Chợ Thái");
        Assert.assertEquals("Vào vòng xuyến, ra lối thứ 2 vào Phan Đình Phùng.", rbImm);

        String arrImm = VoiceNavigator.buildDecisiveTurnPrompt(arrive, null, 20.0, true, "Chợ Thái");
        Assert.assertEquals("Đã đến Chợ Thái!", arrImm);
    }

    @Test
    public void testOfflineVoiceClipSequenceAndCorridorSummary() {
        List<String> preWarnClips = VoiceNavigator.buildOfflineAssetClipSequence(
                "Phía trước 250 mét, rẽ trái vào Quốc lộ 3.");
        Assert.assertEquals(Arrays.asList("ahead.mp3", "d_250m.mp3", "turn_left.mp3"), preWarnClips);

        List<String> immCompoundClips = VoiceNavigator.buildOfflineAssetClipSequence(
                "Rẽ trái vào Quốc lộ 3, rồi rẽ phải.");
        Assert.assertEquals(Arrays.asList("turn_left.mp3", "then_right.mp3"), immCompoundClips);

        List<String> rbClips = VoiceNavigator.buildOfflineAssetClipSequence(
                "Vào vòng xuyến, ra lối thứ 2 vào Phan Đình Phùng.");
        Assert.assertEquals(Arrays.asList("roundabout.mp3", "exit_2.mp3"), rbClips);

        Assert.assertEquals(Collections.singletonList("rerouting.mp3"),
                VoiceNavigator.buildOfflineAssetClipSequence("Đang tính lại đường mới."));
        Assert.assertEquals(Collections.singletonList("arrived.mp3"),
                VoiceNavigator.buildOfflineAssetClipSequence("Đã đến điểm đích!"));
        Assert.assertEquals(Collections.singletonList("overspeed.mp3"),
                VoiceNavigator.buildOfflineAssetClipSequence("Bạn đã vượt quá giới hạn tốc độ."));
        Assert.assertEquals(Collections.singletonList("overspeed.mp3"),
                VoiceNavigator.buildOfflineAssetClipSequence(
                        VoiceNavigator.normalizeVietnameseSpeech("Bạn đã vượt quá giới hạn tốc độ.")));
        Assert.assertEquals(Collections.singletonList("enabled.mp3"),
                VoiceNavigator.buildOfflineAssetClipSequence("Đã bật chỉ dẫn giọng nói."));
        Assert.assertEquals(Collections.singletonList("camera_ahead.mp3"),
                VoiceNavigator.buildOfflineAssetClipSequence("Phía trước có camera phạt nguội."));
        Assert.assertEquals(Collections.singletonList("camera_ahead.mp3"),
                VoiceNavigator.buildOfflineAssetClipSequence("Camera giám sát tốc độ."));

        int[] supportedLimits = new int[]{30, 40, 50, 60, 70, 80, 90, 100, 120};
        for (int limit : supportedLimits) {
            String phrase = VoiceNavigator.normalizeVietnameseSpeech(
                    "Tốc độ giới hạn " + limit + " km/h.");
            Assert.assertEquals(Collections.singletonList("limit_" + limit + ".mp3"),
                    VoiceNavigator.buildOfflineAssetClipSequence(phrase));
        }
        Assert.assertEquals(Collections.singletonList("limit_60.mp3"),
                VoiceNavigator.buildOfflineAssetClipSequence("Tốc độ giới hạn 60 ki lô mét trên giờ."));
        Assert.assertEquals(Collections.singletonList("limit_30.mp3"),
                VoiceNavigator.buildOfflineAssetClipSequence("Tốc độ giới hạn 25 ki lô mét trên giờ."));
        Assert.assertEquals(Collections.singletonList("limit_120.mp3"),
                VoiceNavigator.buildOfflineAssetClipSequence("Tốc độ giới hạn 115 ki lô mét trên giờ."));

        Assert.assertEquals("Bạn đã vượt quá giới hạn tốc độ.",
                VoiceNavigator.normalizeVietnameseSpeech("Bạn đã vượt quá giới hạn tốc độ."));
        Assert.assertTrue(VoiceNavigator.normalizeVietnameseSpeech("Bạn đã vượt quá giới hạn tốc độ (65 / 50 km/h)")
                .contains("Bạn đã vượt quá giới hạn tốc độ"));

        String northF = VoiceNavigator.getAssetDirForProfile(VoiceNavigator.VOICE_PROFILE_NORTH_FEMALE);
        String southF = VoiceNavigator.getAssetDirForProfile(VoiceNavigator.VOICE_PROFILE_SOUTH_FEMALE);
        Assert.assertEquals("voice_vi_bac_nu", northF);
        Assert.assertEquals("voice_vi_nam_nu", southF);
        Assert.assertEquals("voice_vi_bac_nu", VoiceNavigator.ASSET_DIR_DEFAULT);
        Assert.assertNotEquals(northF, southF);
        Assert.assertEquals(VoiceNavigator.DEFAULT_VOICE_PROFILE, VoiceNavigator.clampVoiceProfile(-1));
        Assert.assertEquals(VoiceNavigator.DEFAULT_VOICE_PROFILE, VoiceNavigator.clampVoiceProfile(1));
        Assert.assertEquals(VoiceNavigator.VOICE_PROFILE_SOUTH_FEMALE,
                VoiceNavigator.clampVoiceProfile(VoiceNavigator.VOICE_PROFILE_SOUTH_FEMALE));
        Assert.assertEquals(VoiceNavigator.DEFAULT_VOICE_PROFILE, VoiceNavigator.clampVoiceProfile(3));
        Assert.assertEquals(VoiceNavigator.DEFAULT_VOICE_PROFILE, VoiceNavigator.clampVoiceProfile(4));
        Assert.assertEquals(VoiceNavigator.DEFAULT_VOICE_PROFILE, VoiceNavigator.clampVoiceProfile(5));
        Assert.assertEquals(VoiceNavigator.DEFAULT_VOICE_PROFILE, VoiceNavigator.clampVoiceProfile(99));
        Assert.assertEquals(VoiceNavigator.VOICE_PROFILE_NORTH_FEMALE,
                VoiceNavigator.clampVoiceProfile(VoiceNavigator.VOICE_PROFILE_NORTH_FEMALE));
        Assert.assertEquals("Miền Bắc (Google Nữ)",
                VoiceNavigator.getVoiceProfileDisplayLabel(VoiceNavigator.VOICE_PROFILE_NORTH_FEMALE));
        Assert.assertEquals("Miền Nam (Thục Đoan)",
                VoiceNavigator.getVoiceProfileDisplayLabel(VoiceNavigator.VOICE_PROFILE_SOUTH_FEMALE));
        Assert.assertTrue(VoiceNavigator.isSouthVoiceProfile(VoiceNavigator.VOICE_PROFILE_SOUTH_FEMALE));
        Assert.assertFalse(VoiceNavigator.isSouthVoiceProfile(VoiceNavigator.VOICE_PROFILE_NORTH_FEMALE));
        Assert.assertEquals(northF, VoiceNavigator.getAssetDirForProfile(99));

        List<RouteResolver.RouteStep> noisySteps = Arrays.asList(
                new RouteResolver.RouteStep("Xuất phát • Đường Z115", "Đường Z115", 800.0, BASE_LAT, BASE_LON, "depart", "", 0),
                new RouteResolver.RouteStep("Nhập làn • Làn khẩn cấp", "Làn khẩn cấp", 2500.0, BASE_LAT, BASE_LON, "merge", "right", 1),
                new RouteResolver.RouteStep("Vào CT.07", "CT.07", 5000.0, BASE_LAT, BASE_LON, "turn", "left", 2),
                new RouteResolver.RouteStep("Vào QL.1", "QL.1", 4000.0, BASE_LAT, BASE_LON, "turn", "right", 3)
        );
        String summary = RouteResolver.summarizeMajorCorridorStreets(noisySteps);
        Assert.assertFalse("Must exclude Làn khẩn cấp from corridor summary", summary.contains("Làn khẩn cấp"));
        Assert.assertTrue(summary.contains("CT.07"));
        Assert.assertTrue(summary.contains("QL.1"));
    }

    @Test
    public void testSelectCarExpresswayRoutesPrioritizesExpresswayAndRerouteAlternates() {
        double[] pts = new double[]{BASE_LAT, BASE_LAT + 0.2};
        double[] lons = new double[]{BASE_LON, BASE_LON + 0.2};

        RouteResolver.RouteData expresswayRoute = new RouteResolver.RouteData(
                "Vị trí xe", "An Lâu", "", "CT.07, QL.1, CT.04",
                BASE_LAT, BASE_LON, Double.NaN, Double.NaN, false, BASE_LAT + 0.5, BASE_LON + 0.5,
                124200.0, 5100.0, pts, lons,
                Collections.singletonList(new RouteResolver.RouteStep(
                        "Vào CT.07", "CT.07", 85000.0, BASE_LAT, BASE_LON, "turn", "left", 0)));

        RouteResolver.RouteData slowExpresswayRoute = new RouteResolver.RouteData(
                "Vị trí xe", "An Lâu", "", "CT.07, QL.1",
                BASE_LAT, BASE_LON, Double.NaN, Double.NaN, false, BASE_LAT + 0.5, BASE_LON + 0.5,
                124200.0, 12600.0, pts, lons,
                Collections.singletonList(new RouteResolver.RouteStep(
                        "Vào CT.07", "CT.07", 85000.0, BASE_LAT, BASE_LON, "turn", "left", 0)));

        RouteResolver.RouteData localAlt = new RouteResolver.RouteData(
                "Vị trí xe", "An Lâu", "", "ĐT.270, Đường Tố Hữu",
                BASE_LAT, BASE_LON, Double.NaN, Double.NaN, false, BASE_LAT + 0.5, BASE_LON + 0.5,
                114700.0, 7980.0, pts, lons,
                Collections.singletonList(new RouteResolver.RouteStep(
                        "Đi theo ĐT.270", "ĐT.270", 70000.0, BASE_LAT, BASE_LON, "turn", "right", 0)));

        RouteResolver.RouteData innerCity = new RouteResolver.RouteData(
                "Vị trí xe", "Chợ Thái", "", "Đường Lương Ngọc Quyến",
                BASE_LAT, BASE_LON, Double.NaN, Double.NaN, false, BASE_LAT + 0.02, BASE_LON + 0.02,
                5000.0, 540.0, pts, lons,
                Collections.singletonList(new RouteResolver.RouteStep(
                        "Rẽ trái", "Lương Ngọc Quyến", 4000.0, BASE_LAT, BASE_LON, "turn", "left", 0)));

        // Normal routing: always stick strictly to expressway corridor(s), hide non-highway alternatives
        List<RouteResolver.RouteData> expresswayOnly = RouteResolver.selectCarExpresswayRoutes(
                Arrays.asList(expresswayRoute, localAlt), false);
        Assert.assertEquals(1, expresswayOnly.size());
        Assert.assertEquals("CT.07, QL.1, CT.04", expresswayOnly.get(0).roadSummary);

        // Even slower expressway remains strictly expressway-first without traffic check overriding it
        List<RouteResolver.RouteData> slowStillExpressway = RouteResolver.selectCarExpresswayRoutes(
                Arrays.asList(slowExpresswayRoute, localAlt), false);
        Assert.assertEquals(1, slowStillExpressway.size());
        Assert.assertEquals("CT.07, QL.1", slowStillExpressway.get(0).roadSummary);

        // Reroute / direction change: reveal expressway + alternative routes
        List<RouteResolver.RouteData> rerouteAll = RouteResolver.selectCarExpresswayRoutes(
                Arrays.asList(expresswayRoute, localAlt), true);
        Assert.assertEquals(2, rerouteAll.size());

        // Short city route with no expressways at all: keep city candidates normally
        List<RouteResolver.RouteData> cityAll = RouteResolver.selectCarExpresswayRoutes(
                Arrays.asList(innerCity, localAlt), false);
        Assert.assertEquals(2, cityAll.size());
    }

    @Test
    public void testMultiStrategySelectionKeepsCityAndShortestAlternativesWithoutExpresswayDetour() {
        // Two routes between A -> B:
        // 1) Long 22 km expressway detour (15 min)
        // 2) Direct 11 km city/local route (14 min)
        double[] expLats = new double[]{BASE_LAT, BASE_LAT + 0.05, BASE_LAT + 0.12, BASE_LAT + 0.15};
        double[] expLons = new double[]{BASE_LON, BASE_LON + 0.10, BASE_LON + 0.12, BASE_LON + 0.05};
        double[] cityLats = new double[]{BASE_LAT, BASE_LAT + 0.04, BASE_LAT + 0.08, BASE_LAT + 0.15};
        double[] cityLons = new double[]{BASE_LON, BASE_LON + 0.01, BASE_LON + 0.03, BASE_LON + 0.05};

        RouteResolver.RouteData expDetour = new RouteResolver.RouteData(
                "A", "B", "", "CT.07",
                BASE_LAT, BASE_LON, Double.NaN, Double.NaN, false, BASE_LAT + 0.15, BASE_LON + 0.05,
                22000.0, 900.0, expLats, expLons,
                Collections.singletonList(new RouteResolver.RouteStep(
                        "Vào CT.07", "CT.07", 18000.0, BASE_LAT, BASE_LON, "turn", "left", 0)));

        RouteResolver.RouteData directCity = new RouteResolver.RouteData(
                "A", "B", "", "Đường Lương Ngọc Quyến",
                BASE_LAT, BASE_LON, Double.NaN, Double.NaN, false, BASE_LAT + 0.15, BASE_LON + 0.05,
                11000.0, 840.0, cityLats, cityLons,
                Collections.singletonList(new RouteResolver.RouteStep(
                        "Đi thẳng • Đường Lương Ngọc Quyến", "Đường Lương Ngọc Quyến", 9000.0, BASE_LAT, BASE_LON, "continue", "", 0)));

        // BALANCED: directCity wins (#0) AND expDetour remains available as alternative (#1)
        RouteResolver.RouteOptions balanced = new RouteResolver.RouteOptions(
                MapDisplaySettings.ROUTE_PREF_BALANCED, false, "", false);
        List<RouteResolver.RouteData> balList = pickAndTag(
                Arrays.asList(expDetour, directCity), balanced);
        Assert.assertEquals(2, balList.size());
        Assert.assertEquals("Đường Lương Ngọc Quyến", balList.get(0).roadSummary);
        Assert.assertFalse(balList.get(0).hasExpressway);
        Assert.assertTrue(balList.get(1).hasExpressway);

        // Even if a short expressway detour is 60s faster (780s vs 840s) but 2x longer, BALANCED ranks directCity first
        RouteResolver.RouteData slightlyFasterExp = new RouteResolver.RouteData(
                "A", "B", "", "CT.07",
                BASE_LAT, BASE_LON, Double.NaN, Double.NaN, false, BASE_LAT + 0.15, BASE_LON + 0.05,
                22000.0, 780.0, expLats, expLons, expDetour.steps);
        List<RouteResolver.RouteData> noDetourList = pickAndTag(
                Arrays.asList(slightlyFasterExp, directCity), balanced);
        Assert.assertEquals(2, noDetourList.size());
        Assert.assertEquals("Đường Lương Ngọc Quyến", noDetourList.get(0).roadSummary);

        // AVOID_EXPRESSWAY: strictly removes expressways when local exists
        RouteResolver.RouteOptions avoidExp = balanced.withPreference(MapDisplaySettings.ROUTE_PREF_AVOID_EXPRESSWAY);
        List<RouteResolver.RouteData> noExpList = pickAndTag(
                Arrays.asList(slightlyFasterExp, directCity), avoidExp);
        Assert.assertEquals(1, noExpList.size());
        Assert.assertFalse(noExpList.get(0).hasExpressway);
        Assert.assertTrue(noExpList.get(0).strategyTag.contains("Tránh"));

        // SHORTEST: ranks shortest distance first and tags "Ngắn nhất"
        RouteResolver.RouteOptions shortest = balanced.withPreference(MapDisplaySettings.ROUTE_PREF_SHORTEST);
        List<RouteResolver.RouteData> shortList = pickAndTag(
                Arrays.asList(slightlyFasterExp, directCity), shortest);
        Assert.assertEquals(2, shortList.size());
        Assert.assertEquals("Ngắn nhất", shortList.get(0).strategyTag);
        Assert.assertEquals(11000.0, shortList.get(0).totalDistanceMeters, 0.1);
    }

    private static List<RouteResolver.RouteData> pickAndTag(
            List<RouteResolver.RouteData> found, RouteResolver.RouteOptions options) {
        return RouteResolver.assignStrategyTags(RouteResolver.rankRoutes(found, options, false), options);
    }

    @Test
    public void testParallelCityCorridorsRemainDistinctAndGoogleRoutesApiParsing() throws Exception {
        // Two ~5.4km parallel city streets ~320m apart must NOT be collapsed by isSameCorridorRoute
        double[] latsA = new double[]{21.580, 21.570, 21.560, 21.550};
        double[] lonsA = new double[]{105.820, 105.820, 105.820, 105.820};
        double[] latsB = new double[]{21.580, 21.570, 21.560, 21.550};
        double[] lonsB = new double[]{105.820, 105.8232, 105.8232, 105.820}; // ~330m east

        RouteResolver.RouteData routeA = new RouteResolver.RouteData(
                "Start", "End", "", "QL37", 21.580, 105.820, Double.NaN, Double.NaN, false, 21.550, 105.820,
                5400.0, 780.0, latsA, lonsA, Collections.emptyList());
        RouteResolver.RouteData routeB = new RouteResolver.RouteData(
                "Start", "End", "", "Đường CMT8", 21.580, 105.820, Double.NaN, Double.NaN, false, 21.550, 105.820,
                5500.0, 840.0, latsB, lonsB, Collections.emptyList());
        Assert.assertFalse("Parallel corridors 330m apart should remain distinct",
                RouteResolver.isSameCorridorRoute(routeA, routeB));

        // 1e5 Google polyline decoding check
        double[][] decoded5 = RouteResolver.decodePolyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@", 1e5);
        Assert.assertArrayEquals(new double[]{38.5, 40.7, 43.252}, decoded5[0], 1e-9);
        Assert.assertArrayEquals(new double[]{-120.2, -120.95, -126.453}, decoded5[1], 1e-9);

        // Google Routes API v2 JSON parsing check
        org.json.JSONObject gRoot = new org.json.JSONObject("{"
                + "\"routes\":[{"
                + "  \"distanceMeters\": 5400,"
                + "  \"duration\": \"780s\","
                + "  \"description\": \"QL37\","
                + "  \"routeLabels\": [\"DEFAULT_ROUTE\", \"FUEL_EFFICIENT\"],"
                + "  \"travelAdvisory\": {\"tollInfo\": {\"estimatedPrice\": [{\"currencyCode\":\"VND\",\"units\":\"35000\"}]}},"
                + "  \"polyline\": {\"encodedPolyline\": \"_p~iF~ps|U_ulLnnqC_mqNvxq`@\"},"
                + "  \"legs\":[{"
                + "    \"steps\":["
                + "      {\"distanceMeters\":2200,\"startLocation\":{\"latLng\":{\"latitude\":38.5,\"longitude\":-120.2}},"
                + "       \"navigationInstruction\":{\"maneuver\":\"DEPART\",\"instructions\":\"Đi về hướng nam trên Đường A\"}},"
                + "      {\"distanceMeters\":3200,\"startLocation\":{\"latLng\":{\"latitude\":40.7,\"longitude\":-120.95}},"
                + "       \"navigationInstruction\":{\"maneuver\":\"TURN_LEFT\",\"instructions\":\"Rẽ trái vào QL37\"}}"
                + "    ]"
                + "  }]"
                + "}]}");
        RouteResolver.RouteQuery gQuery = new RouteResolver.RouteQuery(38.5, -120.2, "Vị trí xe",
                Double.NaN, Double.NaN, "", 43.252, -126.453, "Trường Phú Xá", RouteResolver.RouteOptions.DEFAULT);
        List<RouteResolver.RouteData> parsedGoogle = RouteResolver.parseGoogleRoutes(gRoot, gQuery, false);
        Assert.assertEquals(1, parsedGoogle.size());
        RouteResolver.RouteData gr = parsedGoogle.get(0);
        Assert.assertEquals(5400.0, gr.totalDistanceMeters, 0.1);
        Assert.assertEquals(780.0, gr.totalDurationSec, 0.1);
        Assert.assertEquals("Google", gr.providerTag);
        Assert.assertEquals("Tiết kiệm", gr.strategyTag);
        Assert.assertTrue(gr.hasToll);
        Assert.assertEquals("QL37", gr.roadSummary);
        Assert.assertTrue(gr.steps.size() >= 3);
        Assert.assertEquals("left", gr.steps.get(1).modifier);
    }

    @Test
    public void testBrouterMultiStrategyAssetProfilesExistAndDefineAvoidance() throws Exception {
        File brouterDir = new File(resolveAssetsRoot(), "brouter");
        String[] profiles = new String[]{"car-fast.brf", "car-eco.brf", "car-city.brf", "car-short.brf"};
        for (String name : profiles) {
            File f = new File(brouterDir, name);
            Assert.assertTrue("Missing BRouter profile: " + f, f.isFile());
            String content = readUtf8File(f);
            Assert.assertTrue(name + " must expose avoid_motorways", content.contains("avoid_motorways"));
            Assert.assertTrue(name + " must expose avoid_toll", content.contains("avoid_toll"));
            if ("car-city.brf".equals(name)) {
                Assert.assertTrue(content.contains("assign avoid_motorways     = true"));
                Assert.assertTrue(content.contains("assign avoid_toll          = true"));
            }
            if ("car-short.brf".equals(name)) {
                Assert.assertTrue(content.contains("assign maxspeed_explicit = 60"));
            }
        }
    }

    private static String readUtf8File(File f) throws Exception {
        byte[] data = new byte[(int) f.length()];
        try (FileInputStream fis = new FileInputStream(f)) {
            int off = 0;
            while (off < data.length) {
                int n = fis.read(data, off, data.length - off);
                if (n < 0) break;
                off += n;
            }
        }
        return new String(data, StandardCharsets.UTF_8);
    }

    @Test
    public void testVoicePendingQueueFifoCapAndCachePrefixSeparation() {
        LinkedList<String> queue = new LinkedList<>();
        Assert.assertTrue(VoiceNavigator.enqueuePendingPhrase(
                queue, "Phía trước 250 mét, rẽ trái vào Quốc lộ 3.", VoiceNavigator.MAX_PENDING_QUEUE));
        Assert.assertTrue(VoiceNavigator.enqueuePendingPhrase(
                queue, "Bạn đã vượt quá giới hạn tốc độ.", VoiceNavigator.MAX_PENDING_QUEUE));
        // Consecutive duplicate must not spam the queue
        Assert.assertFalse(VoiceNavigator.enqueuePendingPhrase(
                queue, "Bạn đã vượt quá giới hạn tốc độ.", VoiceNavigator.MAX_PENDING_QUEUE));
        Assert.assertEquals(2, queue.size());
        Assert.assertEquals("Phía trước 250 mét, rẽ trái vào Quốc lộ 3.", queue.pollFirst());
        Assert.assertEquals("Bạn đã vượt quá giới hạn tốc độ.", queue.pollFirst());

        // Capping at MAX_PENDING_QUEUE (4) retains the 4 newest alerts in FIFO order
        for (int i = 1; i <= 5; i++) {
            VoiceNavigator.enqueuePendingPhrase(queue, "Cảnh báo " + i, VoiceNavigator.MAX_PENDING_QUEUE);
        }
        Assert.assertEquals(VoiceNavigator.MAX_PENDING_QUEUE, queue.size());
        Assert.assertEquals("Cảnh báo 2", queue.pollFirst());
        Assert.assertEquals("Cảnh báo 3", queue.pollFirst());
        Assert.assertEquals("Cảnh báo 4", queue.pollFirst());
        Assert.assertEquals("Cảnh báo 5", queue.pollFirst());

        // Regional cache file names use versioned pack_v4_ prefix and stay isolated per dialect
        String bacNu = VoiceNavigator.buildAssetCacheFileName(
                VoiceNavigator.ASSET_DIR_NORTH_FEMALE, "slight_left.mp3");
        String namNu = VoiceNavigator.buildAssetCacheFileName(
                VoiceNavigator.ASSET_DIR_SOUTH_FEMALE, "slight_left.mp3");
        Assert.assertTrue(bacNu.startsWith("pack_v4_"));
        Assert.assertTrue(namNu.startsWith("pack_v4_"));
        Assert.assertNotEquals(bacNu, namNu);
        Assert.assertEquals("pack_v4_voice_vi_bac_nu_overspeed.mp3",
                VoiceNavigator.buildAssetCacheFileName(null, "overspeed.mp3"));

        // MPEG/ID3 validation rejects HTML error pages > 512B and short payloads
        byte[] htmlError = new byte[1024];
        byte[] doctype = "<!DOCTYPE html><html>429 Too Many Requests</html>".getBytes(StandardCharsets.UTF_8);
        System.arraycopy(doctype, 0, htmlError, 0, doctype.length);
        Assert.assertFalse(VoiceNavigator.isValidMpegAudioBytes(htmlError));
        Assert.assertFalse(VoiceNavigator.isValidMpegAudioBytes(new byte[]{0x49, 0x44, 0x33, 0x03}));

        byte[] validId3 = new byte[600];
        validId3[0] = 0x49;
        validId3[1] = 0x44;
        validId3[2] = 0x33;
        Assert.assertTrue(VoiceNavigator.isValidMpegAudioBytes(validId3));

        byte[] validMpeg1 = new byte[600];
        validMpeg1[0] = (byte) 0xFF;
        validMpeg1[1] = (byte) 0xFB;
        Assert.assertTrue(VoiceNavigator.isValidMpegAudioBytes(validMpeg1));
    }

    @Test
    public void testAllOfflineVoiceClipsMatchingAndValidMpeg1Id3Frames() throws Exception {
        Assert.assertEquals(Arrays.asList("ahead.mp3", "d_150m.mp3", "slight_left.mp3"),
                VoiceNavigator.buildOfflineAssetClipSequence("Phía trước 150 mét, chếch trái."));
        Assert.assertEquals(Arrays.asList("ahead.mp3", "d_300m.mp3", "slight_right.mp3"),
                VoiceNavigator.buildOfflineAssetClipSequence("Phía trước 300 mét, chếch phải."));
        Assert.assertEquals(Collections.singletonList("sharp_left.mp3"),
                VoiceNavigator.buildOfflineAssetClipSequence("Quặt trái."));
        Assert.assertEquals(Collections.singletonList("sharp_right.mp3"),
                VoiceNavigator.buildOfflineAssetClipSequence("Quặt phải."));
        Assert.assertEquals(Collections.singletonList("uturn.mp3"),
                VoiceNavigator.buildOfflineAssetClipSequence("Quay đầu."));
        Assert.assertEquals(Collections.singletonList("fork_left.mp3"),
                VoiceNavigator.buildOfflineAssetClipSequence("Rẽ nhánh trái."));
        Assert.assertEquals(Collections.singletonList("merge_right.mp3"),
                VoiceNavigator.buildOfflineAssetClipSequence("Nhập làn phải."));

        File assetsRoot = resolveAssetsRoot();
        String[] regionalDirs = new String[]{
                VoiceNavigator.ASSET_DIR_NORTH_FEMALE,
                VoiceNavigator.ASSET_DIR_SOUTH_FEMALE
        };
        String[] expectedClips = new String[]{
                "ahead.mp3", "arrive_soon.mp3", "arrived.mp3", "camera_ahead.mp3",
                "d_10m.mp3", "d_20m.mp3", "d_30m.mp3", "d_40m.mp3", "d_50m.mp3",
                "d_60m.mp3", "d_70m.mp3", "d_80m.mp3", "d_90m.mp3", "d_100m.mp3",
                "d_120m.mp3", "d_150m.mp3", "d_200m.mp3", "d_250m.mp3", "d_300m.mp3",
                "d_350m.mp3", "d_400m.mp3", "d_500m.mp3", "d_600m.mp3", "d_700m.mp3",
                "d_800m.mp3", "d_900m.mp3", "d_1km.mp3", "d_1_5km.mp3", "d_2km.mp3", "d_3km.mp3",
                "enabled.mp3", "exit_1.mp3", "exit_2.mp3", "exit_3.mp3", "exit_4.mp3", "exit_5.mp3",
                "fork_left.mp3", "fork_right.mp3",
                "limit_30.mp3", "limit_40.mp3", "limit_50.mp3", "limit_60.mp3",
                "limit_70.mp3", "limit_80.mp3", "limit_90.mp3", "limit_100.mp3", "limit_120.mp3",
                "merge.mp3", "merge_left.mp3", "merge_right.mp3",
                "overspeed.mp3", "rerouted.mp3", "rerouting.mp3", "roundabout.mp3",
                "sharp_left.mp3", "sharp_right.mp3", "slight_left.mp3", "slight_right.mp3",
                "start.mp3", "then_left.mp3", "then_right.mp3", "then_uturn.mp3",
                "turn_left.mp3", "turn_right.mp3", "uturn.mp3"
        };
        for (String dirName : regionalDirs) {
            File dir = new File(assetsRoot, dirName);
            Assert.assertTrue("Missing voice pack dir: " + dir, dir.isDirectory());
            for (String clip : expectedClips) {
                File mp3 = new File(dir, clip);
                assertValidMpeg1Id3Clip(mp3);
            }
        }
        assertValidMpeg1Id3Clip(new File(new File(assetsRoot, VoiceNavigator.ASSET_DIR_DEFAULT), "overspeed.mp3"));
        assertValidMpeg1Id3Clip(new File(new File(assetsRoot, VoiceNavigator.ASSET_DIR_DEFAULT), "camera_ahead.mp3"));
        assertValidMpeg1Id3Clip(new File(new File(assetsRoot, VoiceNavigator.ASSET_DIR_DEFAULT), "limit_60.mp3"));
    }

    private static File resolveAssetsRoot() {
        File direct = new File("src/main/assets");
        if (direct.isDirectory()) return direct;
        File fromRoot = new File("app/src/main/assets");
        if (fromRoot.isDirectory()) return fromRoot;
        Assert.fail("Cannot locate app/src/main/assets from " + new File(".").getAbsolutePath());
        return direct;
    }

    private static void assertValidMpeg1Id3Clip(File mp3) throws Exception {
        Assert.assertTrue("Missing MP3 clip: " + mp3, mp3.isFile());
        byte[] data = new byte[(int) mp3.length()];
        try (FileInputStream fis = new FileInputStream(mp3)) {
            int off = 0;
            while (off < data.length) {
                int n = fis.read(data, off, data.length - off);
                if (n < 0) break;
                off += n;
            }
        }
        Assert.assertTrue("Clip too small: " + mp3 + " (" + data.length + "B)", data.length > 512);
        Assert.assertTrue("Reject header in VoiceNavigator: " + mp3, VoiceNavigator.isValidMpegAudioBytes(data));
        // Verify ID3v2 header (0x49 0x44 0x33) and MPEG-1 Layer 3 44100Hz sync frame (0xFF 0xFB)
        Assert.assertTrue("Missing ID3v2 header in " + mp3,
                data.length >= 10 && data[0] == 0x49 && data[1] == 0x44 && data[2] == 0x33);
        int tagSize = ((data[6] & 0x7F) << 21)
                | ((data[7] & 0x7F) << 14)
                | ((data[8] & 0x7F) << 7)
                | (data[9] & 0x7F);
        int offset = 10 + tagSize;
        boolean foundMpeg1Frame = false;
        for (int i = Math.max(0, offset); i + 2 < data.length; i++) {
            int b0 = data[i] & 0xFF;
            int b1 = data[i + 1] & 0xFF;
            int b2 = data[i + 2] & 0xFF;
            if (b0 == 0xFF && (b1 & 0xFE) == 0xFA) {
                int sampleRateIdx = (b2 >> 2) & 0x03; // 0 == 44100 Hz for MPEG-1
                if (sampleRateIdx == 0) {
                    foundMpeg1Frame = true;
                    break;
                }
            }
        }
        Assert.assertTrue("Missing MPEG-1 Layer 3 44100Hz sync frame in " + mp3, foundMpeg1Frame);
    }
}
