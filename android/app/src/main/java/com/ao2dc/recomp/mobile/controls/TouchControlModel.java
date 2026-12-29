package com.ao2dc.recomp.mobile.controls;

/**
 * Pure-Java model and input math for Army of Two: The Devil's Cartel tactical mobile controls.
 *
 * Uses exact Xbox 360 XInput bitmasks consumed by ReXGlue v0.16.1 (src/android/ao2dc_touch_driver.cpp).
 */
public final class TouchControlModel {

    // Exact Xbox 360 XInput button bitmasks
    public static final int BTN_DPAD_UP    = 0x0001; // Partner AI: ADVANCE
    public static final int BTN_DPAD_DOWN  = 0x0002; // Partner AI: REGROUP
    public static final int BTN_DPAD_LEFT  = 0x0004; // Partner AI: HOLD
    public static final int BTN_DPAD_RIGHT = 0x0008; // Partner AI: AGGRO / FLANK
    public static final int BTN_START      = 0x0010; // Pause
    public static final int BTN_BACK       = 0x0020; // Objective / Tactical
    public static final int BTN_LS         = 0x0040; // Sprint / Roadie Run
    public static final int BTN_RS         = 0x0080; // Shoulder Camera Swap / Zoom
    public static final int BTN_LB         = 0x0100; // Grenade
    public static final int BTN_RB         = 0x0200; // OVERKILL
    public static final int BTN_A          = 0x1000; // COVER / VAULT / CONFIRM
    public static final int BTN_B          = 0x2000; // MELEE / CANCEL
    public static final int BTN_X          = 0x4000; // RELOAD / BREACH / INTERACT
    public static final int BTN_Y          = 0x8000; // SWITCH WEAPON

    public enum ControlStyle {
        STICK,
        FIRE,
        ADS,
        AUTO_FIRE,
        OVERKILL,
        COVER,
        ACTION,
        SQUAD,
        SYSTEM
    }

    public enum ControlId {
        LEFT_STICK("left_stick", "MOVE", "LS", 0, ControlStyle.STICK, 0.115f),
        FIRE_RIGHT("fire_right", "FIRE", "RT", 0, ControlStyle.FIRE, 0.088f),
        FIRE_LEFT("fire_left", "FIRE", "RT", 0, ControlStyle.FIRE, 0.072f),
        ADS_LT("ads_lt", "AIM", "LT", 0, ControlStyle.ADS, 0.076f),
        AUTO_ADS_FIRE("auto_ads_fire", "SNAP", "LT+RT", 0, ControlStyle.AUTO_FIRE, 0.068f),
        COVER_A("cover_a", "COVER", "A", BTN_A, ControlStyle.COVER, 0.076f),
        OVERKILL_RB("overkill_rb", "OVERKILL", "RB", BTN_RB, ControlStyle.OVERKILL, 0.074f),
        RELOAD_X("reload_x", "RELOAD", "X", BTN_X, ControlStyle.ACTION, 0.062f),
        WEAPON_Y("weapon_y", "SWAP", "Y", BTN_Y, ControlStyle.ACTION, 0.060f),
        GRENADE_LB("grenade_lb", "FRAG", "LB", BTN_LB, ControlStyle.ACTION, 0.060f),
        MELEE_B("melee_b", "MELEE", "B", BTN_B, ControlStyle.ACTION, 0.060f),
        SHOULDER_RS("shoulder_rs", "CAM", "RS", BTN_RS, ControlStyle.ACTION, 0.056f),
        SQUAD_ADVANCE("squad_adv", "ADV", "↑", BTN_DPAD_UP, ControlStyle.SQUAD, 0.050f),
        SQUAD_REGROUP("squad_reg", "REG", "↓", BTN_DPAD_DOWN, ControlStyle.SQUAD, 0.050f),
        SQUAD_HOLD("squad_hold", "HOLD", "←", BTN_DPAD_LEFT, ControlStyle.SQUAD, 0.050f),
        SQUAD_AGGRO("squad_aggro", "AGGRO", "→", BTN_DPAD_RIGHT, ControlStyle.SQUAD, 0.050f),
        PAUSE_START("pause_start", "PAUSE", "☰", BTN_START, ControlStyle.SYSTEM, 0.046f),
        OBJECTIVE_BACK("obj_back", "OBJ", "◎", BTN_BACK, ControlStyle.SYSTEM, 0.046f);

        public final String key;
        public final String combatLabel;
        public final String menuLabel;
        public final int buttonMask;
        public final ControlStyle style;
        public final float baseRadiusRatio; // Relative to screen height

        ControlId(String key, String combatLabel, String menuLabel, int buttonMask,
                  ControlStyle style, float baseRadiusRatio) {
            this.key = key;
            this.combatLabel = combatLabel;
            this.menuLabel = menuLabel;
            this.buttonMask = buttonMask;
            this.style = style;
            this.baseRadiusRatio = baseRadiusRatio;
        }

        public static ControlId fromKey(String key) {
            for (ControlId id : values()) {
                if (id.key.equals(key)) return id;
            }
            return null;
        }
    }

    public static final class ControlPlacement {
        public final ControlId id;
        public float normX;      // 0..1 of viewport width
        public float normY;      // 0..1 of viewport height
        public float scale;      // 0.6..1.6
        public boolean visible;

        public ControlPlacement(ControlId id, float normX, float normY, float scale, boolean visible) {
            this.id = id;
            this.normX = clamp(normX, 0.03f, 0.97f);
            this.normY = clamp(normY, 0.05f, 0.95f);
            this.scale = clamp(scale, 0.6f, 1.6f);
            this.visible = visible;
        }

        public ControlPlacement copy() {
            return new ControlPlacement(id, normX, normY, scale, visible);
        }
    }

    /** Result of virtual analog stick evaluation. */
    public static final class StickOutput {
        public final int axisX;         // -32768..32767
        public final int axisY;         // -32768..32767 (positive = up on Xbox 360)
        public final boolean autoSprint;

        public StickOutput(int axisX, int axisY, boolean autoSprint) {
            this.axisX = axisX;
            this.axisY = axisY;
            this.autoSprint = autoSprint;
        }
    }

    private TouchControlModel() {}

    /**
     * Converts pixel offset from stick center to Xbox 360 thumbstick axes (-32767..32767)
     * with inner deadzone (10%), non-linear precision curve, and AO2DC Roadie Run auto-sprint
     * trigger when pushed forward past 88% of stick radius.
     */
    public static StickOutput computeStickAxes(
            float dxPx, float dyPx, float radiusPx, boolean enableAutoSprint) {
        if (radiusPx <= 1f) {
            return new StickOutput(0, 0, false);
        }
        float nx = dxPx / radiusPx;
        float ny = -dyPx / radiusPx; // Screen Y down -> Xbox thumb Y up
        float mag = (float) Math.hypot(nx, ny);
        if (mag < 0.10f) {
            return new StickOutput(0, 0, false);
        }
        float clampedMag = Math.min(1f, mag);
        float rescaled = (clampedMag - 0.10f) / 0.90f;
        // Subtle power curve (1.25) gives fine aiming/strafing near center and snappy full deflection
        float curved = (float) Math.pow(rescaled, 1.25);
        float dirX = nx / mag;
        float dirY = ny / mag;

        int ax = clampAxis(Math.round(dirX * curved * 32767f));
        int ay = clampAxis(Math.round(dirY * curved * 32767f));
        // Auto-sprint activates when pushing predominantly forward past outer 88% ring
        boolean sprint = enableAutoSprint && mag >= 0.88f && dirY >= 0.65f;
        return new StickOutput(ax, ay, sprint);
    }

    /**
     * Converts right-half touch drag delta (pixels over dtSeconds) into Xbox 360 right-stick
     * camera deflection with separate Hip-Fire vs ADS sensitivity and subtle acceleration.
     */
    public static int[] computeLookAxes(
            float deltaXPx,
            float deltaYPx,
            float viewportHeightPx,
            float dtSeconds,
            boolean isAdsActive,
            float hipSens,
            float adsSens,
            boolean invertY) {
        if (viewportHeightPx <= 1f || dtSeconds <= 0.0005f) {
            return new int[] {0, 0};
        }
        float sens = isAdsActive ? adsSens : hipSens;
        float normVx = (deltaXPx / viewportHeightPx) / dtSeconds;
        float normVy = (deltaYPx / viewportHeightPx) / dtSeconds;

        // Smooth acceleration for quick 180-degree turns while keeping micro-aim steady
        float speed = (float) Math.hypot(normVx, normVy);
        float accel = 1.0f + Math.min(0.65f, speed * 0.22f);

        float gain = 0.52f * sens * accel;
        float rxF = normVx * gain * 32767f;
        float ryF = (invertY ? normVy : -normVy) * gain * 32767f;
        return new int[] { clampAxis(Math.round(rxF)), clampAxis(Math.round(ryF)) };
    }

    /**
     * Converts angular velocity (rad/s) from Android gyroscope into additive right-stick units.
     */
    public static int[] computeGyroAxes(
            float yawRadPerSec,
            float pitchRadPerSec,
            float gyroSensitivity,
            boolean invertY) {
        // Deadband tiny hand tremor (< 0.015 rad/s)
        float yaw = Math.abs(yawRadPerSec) < 0.015f ? 0f : yawRadPerSec;
        float pitch = Math.abs(pitchRadPerSec) < 0.015f ? 0f : pitchRadPerSec;
        float scale = 13500f * clamp(gyroSensitivity, 0.2f, 3.0f);
        int gx = clampAxis(Math.round(yaw * scale));
        int gy = clampAxis(Math.round((invertY ? -pitch : pitch) * scale));
        return new int[] { gx, gy };
    }

    public static int clampAxis(int v) {
        return Math.max(-32768, Math.min(32767, v));
    }

    public static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
