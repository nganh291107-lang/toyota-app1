package com.car.kitkatlauncher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BluetoothAudioMixHelperTest {

    @Test
    public void fadeDownAndGradualFadeUpWithTailHold() {
        BluetoothAudioMixHelper.DuckMixController ctrl = new BluetoothAudioMixHelper.DuckMixController();
        assertEquals(BluetoothAudioMixHelper.DuckMixController.NORMAL_VOLUME, ctrl.getCurrentVolume(), 0.001f);
        assertFalse(ctrl.isDucking());

        // Bluetooth HFP/SCO speaks at t = 1000ms
        ctrl.setReasonActive(BluetoothAudioMixHelper.REASON_BT_SCO_HFP, true, 1000L);
        assertTrue(ctrl.isDucking());

        // Mid-fade down (t = 1130ms) should be strictly between DUCK_VOLUME and NORMAL_VOLUME
        assertTrue(ctrl.step(1130L));
        float midDown = ctrl.getCurrentVolume();
        assertTrue("Expected lowered volume mid-fade, got " + midDown,
                midDown < 0.90f && midDown > BluetoothAudioMixHelper.DuckMixController.DUCK_VOLUME);

        // At t = 1260ms fade-down settles at DUCK_VOLUME
        ctrl.step(1260L);
        assertEquals(BluetoothAudioMixHelper.DuckMixController.DUCK_VOLUME, ctrl.getCurrentVolume(), 0.003f);

        // Phone finishes speaking at t = 2000ms -> stays low during 500ms tail-hold
        ctrl.setReasonActive(BluetoothAudioMixHelper.REASON_BT_SCO_HFP, false, 2000L);
        assertTrue(ctrl.step(2250L));
        assertEquals(BluetoothAudioMixHelper.DuckMixController.DUCK_VOLUME, ctrl.getCurrentVolume(), 0.003f);

        // At t = 2500ms tail-hold ends and smooth fade-up begins (1200ms curve)
        assertTrue(ctrl.step(2500L));
        assertTrue(ctrl.step(2900L));
        float earlyUp = ctrl.getCurrentVolume();
        assertTrue(ctrl.step(3300L));
        float lateUp = ctrl.getCurrentVolume();
        assertTrue("Volume should gradually increase during fade-up: " + earlyUp + " -> " + lateUp,
                earlyUp > BluetoothAudioMixHelper.DuckMixController.DUCK_VOLUME
                        && lateUp > earlyUp
                        && lateUp < BluetoothAudioMixHelper.DuckMixController.NORMAL_VOLUME);

        // At t = 3700ms (2500 + 1200) music is smoothly restored to 100%
        ctrl.step(3700L);
        assertEquals(BluetoothAudioMixHelper.DuckMixController.NORMAL_VOLUME, ctrl.getCurrentVolume(), 0.003f);
        assertFalse(ctrl.isDucking());
    }

    @Test
    public void multipleDuckReasonsDoNotRestoreUntilAllClear() {
        BluetoothAudioMixHelper.DuckMixController ctrl = new BluetoothAudioMixHelper.DuckMixController();
        ctrl.setReasonActive(BluetoothAudioMixHelper.REASON_BT_SCO_HFP, true, 100L);
        ctrl.setReasonActive(BluetoothAudioMixHelper.REASON_VOICE_NAV, true, 120L);
        ctrl.step(500L);
        assertEquals(BluetoothAudioMixHelper.DuckMixController.DUCK_VOLUME, ctrl.getCurrentVolume(), 0.003f);

        // Voice nav finishes at 800ms, but BT SCO is still speaking -> must stay ducked!
        ctrl.setReasonActive(BluetoothAudioMixHelper.REASON_VOICE_NAV, false, 800L);
        ctrl.step(2500L);
        assertEquals(BluetoothAudioMixHelper.DuckMixController.DUCK_VOLUME, ctrl.getCurrentVolume(), 0.003f);
        assertTrue(ctrl.isDucking());

        // Finally BT SCO finishes -> swells back up after tail-hold
        ctrl.setReasonActive(BluetoothAudioMixHelper.REASON_BT_SCO_HFP, false, 3000L);
        ctrl.step(3500L);
        ctrl.step(4700L);
        assertEquals(BluetoothAudioMixHelper.DuckMixController.NORMAL_VOLUME, ctrl.getCurrentVolume(), 0.003f);
    }

    @Test
    public void transientFocusLossGraceTimeoutRecoversWithoutFocusGain() {
        BluetoothAudioMixHelper.DuckMixController ctrl = new BluetoothAudioMixHelper.DuckMixController();
        ctrl.triggerTransientFocusDuck(4000L, 1000L);
        ctrl.step(1300L);
        assertEquals(BluetoothAudioMixHelper.DuckMixController.DUCK_VOLUME, ctrl.getCurrentVolume(), 0.003f);

        // Even if external app never abandons audio focus, deadline clears at 5000ms and swells back at 6700ms
        assertTrue(ctrl.step(5000L));
        ctrl.step(5500L);
        ctrl.step(6700L);
        assertEquals(BluetoothAudioMixHelper.DuckMixController.NORMAL_VOLUME, ctrl.getCurrentVolume(), 0.003f);
    }

    @Test
    public void parallelPolicyNeverPausesOrClaimsExclusiveFocus() {
        assertFalse(BluetoothAudioMixHelper.shouldPauseOnPermanentFocusLoss(true));
        assertFalse(BluetoothAudioMixHelper.shouldClaimExclusiveAudioFocus(true));

        assertTrue(BluetoothAudioMixHelper.shouldPauseOnPermanentFocusLoss(false));
        assertTrue(BluetoothAudioMixHelper.shouldClaimExclusiveAudioFocus(false));
    }
}
