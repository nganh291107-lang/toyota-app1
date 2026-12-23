package com.car.kitkatlauncher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class GoogleMapIconsTest {

    @Test
    public void maneuverToIconId_mapsStandardManeuversAccurately() {
        assertEquals(GoogleMapIcons.ICON_TURN_STRAIGHT,
                GoogleMapIcons.maneuverToIconId("depart", "straight"));
        assertEquals(GoogleMapIcons.ICON_TURN_LEFT,
                GoogleMapIcons.maneuverToIconId("turn", "left"));
        assertEquals(GoogleMapIcons.ICON_TURN_RIGHT,
                GoogleMapIcons.maneuverToIconId("turn", "right"));
        assertEquals(GoogleMapIcons.ICON_TURN_SLIGHT_LEFT,
                GoogleMapIcons.maneuverToIconId("fork", "slight left"));
        assertEquals(GoogleMapIcons.ICON_TURN_SLIGHT_RIGHT,
                GoogleMapIcons.maneuverToIconId("ramp", "keep right"));
        assertEquals(GoogleMapIcons.ICON_TURN_SHARP_LEFT,
                GoogleMapIcons.maneuverToIconId("turn", "sharp left"));
        assertEquals(GoogleMapIcons.ICON_TURN_SHARP_RIGHT,
                GoogleMapIcons.maneuverToIconId("turn", "sharp right"));
        assertEquals(GoogleMapIcons.ICON_TURN_UTURN_LEFT,
                GoogleMapIcons.maneuverToIconId("turn", "uturn"));
        assertEquals(GoogleMapIcons.ICON_TURN_UTURN_RIGHT,
                GoogleMapIcons.maneuverToIconId("uturn", "uturn right"));
        assertEquals(GoogleMapIcons.ICON_TURN_ROUNDABOUT,
                GoogleMapIcons.maneuverToIconId("roundabout", "right"));
        assertEquals(GoogleMapIcons.ICON_TURN_ARRIVE,
                GoogleMapIcons.maneuverToIconId("arrive", ""));
        assertEquals(GoogleMapIcons.ICON_TURN_STRAIGHT,
                GoogleMapIcons.maneuverToIconId(null, null));
    }
}
