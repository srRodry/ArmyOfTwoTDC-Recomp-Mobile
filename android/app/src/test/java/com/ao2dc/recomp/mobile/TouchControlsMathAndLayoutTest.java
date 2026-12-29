package com.ao2dc.recomp.mobile;

import com.ao2dc.recomp.mobile.controls.TouchControlModel;
import com.ao2dc.recomp.mobile.controls.TouchControlModel.ControlId;
import com.ao2dc.recomp.mobile.controls.TouchControlModel.ControlPlacement;
import com.ao2dc.recomp.mobile.controls.TouchControlModel.StickOutput;
import com.ao2dc.recomp.mobile.controls.TouchLayoutStore;
import com.ao2dc.recomp.mobile.core.AppPrefs;

import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.*;

public final class TouchControlsMathAndLayoutTest {

    @Test
    public void stickDeadzoneAndAutoSprintWorkCorrectly() {
        // Inside 10% deadzone -> zero output, no sprint
        StickOutput dead = TouchControlModel.computeStickAxes(5f, -4f, 100f, true);
        assertEquals(0, dead.axisX);
        assertEquals(0, dead.axisY);
        assertFalse(dead.autoSprint);

        // Full forward push (negative screen dy = Xbox +Y) triggers Roadie Run auto-sprint
        StickOutput fwd = TouchControlModel.computeStickAxes(0f, -95f, 100f, true);
        assertEquals(0, fwd.axisX);
        assertTrue(fwd.axisY > 30000);
        assertTrue(fwd.autoSprint);

        // Full backward push never triggers auto-sprint
        StickOutput back = TouchControlModel.computeStickAxes(0f, 95f, 100f, true);
        assertTrue(back.axisY < -30000);
        assertFalse(back.autoSprint);

        // Full lateral strafe never triggers auto-sprint
        StickOutput right = TouchControlModel.computeStickAxes(95f, 0f, 100f, true);
        assertTrue(right.axisX > 30000);
        assertFalse(right.autoSprint);
    }

    @Test
    public void dragToLookSeparatesHipAndAdsSensitivityAndInvertY() {
        int[] hip = TouchControlModel.computeLookAxes(24f, -18f, 1080f, 0.016f, false, 1.0f, 0.5f, false);
        int[] ads = TouchControlModel.computeLookAxes(24f, -18f, 1080f, 0.016f, true, 1.0f, 0.5f, false);
        assertTrue(hip[0] > 0);
        assertTrue(hip[1] > 0); // screen up (-dy) -> look up (+ry)
        assertTrue(Math.abs(ads[0]) < Math.abs(hip[0]));

        int[] inv = TouchControlModel.computeLookAxes(24f, -18f, 1080f, 0.016f, false, 1.0f, 0.5f, true);
        assertEquals(-hip[1], inv[1]);
    }

    @Test
    public void gyroDeadbandSuppressesMicroTremor() {
        int[] quiet = TouchControlModel.computeGyroAxes(0.01f, -0.01f, 1.0f, false);
        assertEquals(0, quiet[0]);
        assertEquals(0, quiet[1]);

        int[] active = TouchControlModel.computeGyroAxes(0.6f, 0.4f, 1.5f, false);
        assertTrue(active[0] > 5000);
        assertTrue(active[1] > 3000);
    }

    @Test
    public void allFourPresetsContainAllControlsAndRoundTripJson() {
        String[] presets = {
                AppPrefs.TOUCH_PRESET_2F,
                AppPrefs.TOUCH_PRESET_3F,
                AppPrefs.TOUCH_PRESET_4F,
                AppPrefs.TOUCH_PRESET_CLASSIC
        };
        for (String p : presets) {
            Map<ControlId, ControlPlacement> map = TouchLayoutStore.buildPresetDefaults(p);
            assertEquals(ControlId.values().length, map.size());
        }

        Map<ControlId, ControlPlacement> custom = TouchLayoutStore.buildPresetDefaults(AppPrefs.TOUCH_PRESET_2F);
        ControlPlacement ok = custom.get(ControlId.OVERKILL_RB);
        assertNotNull(ok);
        ok.normX = 0.58f;
        ok.normY = 0.71f;
        ok.scale = 1.35f;
        ok.visible = true;

        String json = TouchLayoutStore.toJson(custom);
        Map<ControlId, ControlPlacement> restored = TouchLayoutStore.mergeFromJson(
                TouchLayoutStore.buildPresetDefaults(AppPrefs.TOUCH_PRESET_2F), json);

        ControlPlacement restoredOk = restored.get(ControlId.OVERKILL_RB);
        assertNotNull(restoredOk);
        assertEquals(0.58f, restoredOk.normX, 0.001f);
        assertEquals(0.71f, restoredOk.normY, 0.001f);
        assertEquals(1.35f, restoredOk.scale, 0.001f);
    }

    @Test
    public void xinputMasksMatchReXGlueContract() {
        assertEquals(0x1000, ControlId.COVER_A.buttonMask);
        assertEquals(0x0200, ControlId.OVERKILL_RB.buttonMask);
        assertEquals(0x4000, ControlId.RELOAD_X.buttonMask);
        assertEquals(0x8000, ControlId.WEAPON_Y.buttonMask);
        assertEquals(0x0001, ControlId.SQUAD_ADVANCE.buttonMask);
        assertEquals(0x0008, ControlId.SQUAD_AGGRO.buttonMask);
    }
}
