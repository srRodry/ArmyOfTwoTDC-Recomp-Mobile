package com.ao2dc.recomp.mobile.core;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Central preferences and performance presets for AO2: The Devil's Cartel Mobile.
 */
public final class AppPrefs {
    private static final String PREFS_NAME = "ao2dc_mobile_prefs";

    public static final String PRESET_BATTERY_30 = "battery_30";
    public static final String PRESET_BALANCED_540 = "balanced_540";
    public static final String PRESET_PERF_40 = "perf_40";
    public static final String PRESET_MAX_60 = "max_60";

    public static final String DRIVER_SYSTEM = "system";
    public static final String DRIVER_CUSTOM = "custom";

    public static final String GYRO_OFF = "off";
    public static final String GYRO_ADS_ONLY = "ads_only";
    public static final String GYRO_ALWAYS = "always";

    public static final String FRAME_GEN_OFF = "off";
    public static final String FRAME_GEN_REALLYZERO = "reallyzero";
    public static final String FRAME_GEN_COMPAT = "compat";

    public static final String TOUCH_PRESET_2F = "two_finger";
    public static final String TOUCH_PRESET_3F = "three_finger_claw";
    public static final String TOUCH_PRESET_4F = "four_finger_pro";
    public static final String TOUCH_PRESET_CLASSIC = "classic_xbox";

    /** Immutable snapshot used by TomlConfigWriter, Launcher, and JVM unit tests. */
    public static final class SettingsSnapshot {
        public String preset = PRESET_BALANCED_540;
        public int resolutionHeight = 540; // 360, 480, 540, 720, 900, 1080
        public int targetFps = 30;         // 30, 40, 60
        public int catchUpSteps = 3;       // 1..6
        public String postAa = "fxaa";     // "none", "fxaa", "fxaa_extreme"
        public int anisotropy = 4;         // 1, 2, 4, 8, 16
        public boolean fillScreen = true;
        public boolean disableSsao = true;
        public boolean asyncOcclusion = true;
        public boolean asyncShaders = true;
        public boolean bigCoreAdpf = true;
        public boolean showPerfHud = true;
        public boolean lowLatencyAudio = true;
        public boolean mountHdPack = true;
        public boolean psFp16 = false;
        public boolean rt7e3R11G11B10 = false;
        public boolean adrenoTurbo = true;
        public String frameGenMode = FRAME_GEN_OFF; // "off", "reallyzero", "compat"
        public int frameGenFactor = 2;              // 2, 3, 4

        // Vulkan Driver & GPU quirks
        public String driverMode = DRIVER_SYSTEM;
        public String customDriverId = "";
        public boolean tuForceSysmem = false;
        public boolean tuNoconform = true;
        public boolean maliVsExpand = true;
        public boolean xclipseDynamicRendering = true;

        // Controls, Touch HUD & Gyro
        public String touchPreset = TOUCH_PRESET_2F;
        public int hudOpacity = 78;        // 25..100
        public float hipSensitivity = 1.0f;
        public float adsSensitivity = 0.62f;
        public boolean adsToggleMode = false;
        public boolean autoSprint = true;
        public boolean invertY = false;
        public String gyroMode = GYRO_ADS_ONLY;
        public float gyroSensitivity = 1.0f;
        public boolean hapticsEnabled = true;
        public boolean autoHideHudOnGamepad = true;

        // Language: "auto", "pt-BR", "en"
        public String language = "auto";
    }

    private static final int PREFS_SCHEMA_VERSION = 8;

    private final SharedPreferences sp;

    public AppPrefs(Context context) {
        this.sp = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public SettingsSnapshot load() {
        SettingsSnapshot s = new SettingsSnapshot();
        s.preset = sp.getString("preset", PRESET_BALANCED_540);
        s.resolutionHeight = sp.getInt("resolutionHeight", 540);
        s.targetFps = sp.getInt("targetFps", 30);
        s.catchUpSteps = sp.getInt("catchUpSteps", 2);
        s.postAa = sp.getString("postAa", "fxaa");
        s.anisotropy = sp.getInt("anisotropy", 4);
        s.fillScreen = sp.getBoolean("fillScreen", true);
        s.disableSsao = sp.getBoolean("disableSsao", true);
        s.asyncOcclusion = sp.getBoolean("asyncOcclusion", true);
        s.bigCoreAdpf = sp.getBoolean("bigCoreAdpf", true);
        s.showPerfHud = sp.getBoolean("showPerfHud", true);
        s.lowLatencyAudio = sp.getBoolean("lowLatencyAudio", true);
        s.mountHdPack = sp.getBoolean("mountHdPack", true);
        int schemaVersion = sp.getInt("prefs_schema_version", 1);
        if (schemaVersion < 7) {
            // v2.6 migration: disable psFp16 & rt7e3R11G11B10 by default (Frostbite 2 deferred
            // lighting/fog requires FP32 PS + 7e3 2-bit alpha), and enable adrenoTurbo on all
            // presets so Turnip does not get trapped at idle KGSL clocks.
            s.asyncShaders = true;
            s.psFp16 = false;
            s.rt7e3R11G11B10 = false;
            s.adrenoTurbo = true;
            if (PRESET_BATTERY_30.equals(s.preset)) {
                s.catchUpSteps = 1;
                s.mountHdPack = false;
            } else if (s.targetFps <= 30 && s.catchUpSteps > 2) {
                s.catchUpSteps = 2;
            }
            sp.edit()
                    .putBoolean("asyncShaders", true)
                    .putBoolean("psFp16", false)
                    .putBoolean("rt7e3R11G11B10", false)
                    .putBoolean("adrenoTurbo", true)
                    .putInt("catchUpSteps", s.catchUpSteps)
                    .putBoolean("mountHdPack", s.mountHdPack)
                    .putInt("prefs_schema_version", PREFS_SCHEMA_VERSION)
                    .apply();
        } else {
            s.asyncShaders = sp.getBoolean("asyncShaders", true);
            s.psFp16 = sp.getBoolean("psFp16", false);
            s.rt7e3R11G11B10 = sp.getBoolean("rt7e3R11G11B10", false);
            s.adrenoTurbo = sp.getBoolean("adrenoTurbo", true);
            if (schemaVersion < PREFS_SCHEMA_VERSION) {
                sp.edit().putInt("prefs_schema_version", PREFS_SCHEMA_VERSION).apply();
            }
        }
        s.frameGenMode = sp.getString("frameGenMode", FRAME_GEN_OFF);
        s.frameGenFactor = Math.max(2, Math.min(4, sp.getInt("frameGenFactor", 2)));

        s.driverMode = sp.getString("driverMode", DRIVER_SYSTEM);
        s.customDriverId = sp.getString("customDriverId", "");
        s.tuForceSysmem = sp.getBoolean("tuForceSysmem", false);
        s.tuNoconform = sp.getBoolean("tuNoconform", true);
        s.maliVsExpand = sp.getBoolean("maliVsExpand", true);
        s.xclipseDynamicRendering = sp.getBoolean("xclipseDynamicRendering", true);

        s.touchPreset = sp.getString("touchPreset", TOUCH_PRESET_2F);
        s.hudOpacity = sp.getInt("hudOpacity", 78);
        s.hipSensitivity = sp.getFloat("hipSensitivity", 1.0f);
        s.adsSensitivity = sp.getFloat("adsSensitivity", 0.62f);
        s.adsToggleMode = sp.getBoolean("adsToggleMode", false);
        s.autoSprint = sp.getBoolean("autoSprint", true);
        s.invertY = sp.getBoolean("invertY", false);
        s.gyroMode = sp.getString("gyroMode", GYRO_ADS_ONLY);
        s.gyroSensitivity = sp.getFloat("gyroSensitivity", 1.0f);
        s.hapticsEnabled = sp.getBoolean("hapticsEnabled", true);
        s.autoHideHudOnGamepad = sp.getBoolean("autoHideHudOnGamepad", true);

        s.language = sp.getString("language", "auto");
        return s;
    }

    public void save(SettingsSnapshot s) {
        sp.edit()
                .putInt("prefs_schema_version", PREFS_SCHEMA_VERSION)
                .putString("preset", s.preset)
                .putInt("resolutionHeight", s.resolutionHeight)
                .putInt("targetFps", s.targetFps)
                .putInt("catchUpSteps", s.catchUpSteps)
                .putString("postAa", s.postAa)
                .putInt("anisotropy", s.anisotropy)
                .putBoolean("fillScreen", s.fillScreen)
                .putBoolean("disableSsao", s.disableSsao)
                .putBoolean("asyncOcclusion", s.asyncOcclusion)
                .putBoolean("asyncShaders", s.asyncShaders)
                .putBoolean("bigCoreAdpf", s.bigCoreAdpf)
                .putBoolean("showPerfHud", s.showPerfHud)
                .putBoolean("lowLatencyAudio", s.lowLatencyAudio)
                .putBoolean("mountHdPack", s.mountHdPack)
                .putBoolean("psFp16", s.psFp16)
                .putBoolean("rt7e3R11G11B10", s.rt7e3R11G11B10)
                .putBoolean("adrenoTurbo", s.adrenoTurbo)
                .putString("frameGenMode", s.frameGenMode)
                .putInt("frameGenFactor", s.frameGenFactor)
                .putString("driverMode", s.driverMode)
                .putString("customDriverId", s.customDriverId)
                .putBoolean("tuForceSysmem", s.tuForceSysmem)
                .putBoolean("tuNoconform", s.tuNoconform)
                .putBoolean("maliVsExpand", s.maliVsExpand)
                .putBoolean("xclipseDynamicRendering", s.xclipseDynamicRendering)
                .putString("touchPreset", s.touchPreset)
                .putInt("hudOpacity", s.hudOpacity)
                .putFloat("hipSensitivity", s.hipSensitivity)
                .putFloat("adsSensitivity", s.adsSensitivity)
                .putBoolean("adsToggleMode", s.adsToggleMode)
                .putBoolean("autoSprint", s.autoSprint)
                .putBoolean("invertY", s.invertY)
                .putString("gyroMode", s.gyroMode)
                .putFloat("gyroSensitivity", s.gyroSensitivity)
                .putBoolean("hapticsEnabled", s.hapticsEnabled)
                .putBoolean("autoHideHudOnGamepad", s.autoHideHudOnGamepad)
                .putString("language", s.language)
                .apply();
    }

    public static void applyPreset(SettingsSnapshot s, String presetId, GpuProfiler.GpuProfile gpu) {
        s.preset = presetId;
        s.disableSsao = true;
        s.asyncOcclusion = true;
        s.asyncShaders = true;
        s.bigCoreAdpf = true;
        s.psFp16 = false;
        s.rt7e3R11G11B10 = false;
        s.adrenoTurbo = true;

        boolean highEnd = gpu != null && (gpu.tier == GpuProfiler.PerformanceTier.FLAGSHIP);
        switch (presetId) {
            case PRESET_BATTERY_30:
                s.resolutionHeight = 480;
                s.targetFps = 30;
                s.catchUpSteps = 1;
                s.postAa = "none";
                s.anisotropy = 2;
                s.mountHdPack = false;
                break;
            case PRESET_PERF_40:
                s.resolutionHeight = highEnd ? 720 : 540;
                s.targetFps = 40;
                s.catchUpSteps = 2;
                s.postAa = "fxaa";
                s.anisotropy = 4;
                s.mountHdPack = true;
                break;
            case PRESET_MAX_60:
                s.resolutionHeight = highEnd ? 720 : 540;
                s.targetFps = 60;
                s.catchUpSteps = 3;
                s.postAa = highEnd ? "fxaa" : "none";
                s.anisotropy = highEnd ? 8 : 4;
                s.mountHdPack = true;
                break;
            case PRESET_BALANCED_540:
            default:
                s.preset = PRESET_BALANCED_540;
                s.resolutionHeight = highEnd ? 720 : 540;
                s.targetFps = 30;
                s.catchUpSteps = 2;
                s.postAa = "fxaa";
                s.anisotropy = 4;
                s.mountHdPack = true;
                break;
        }
    }

    public String getLanguage() {
        return sp.getString("language", "auto");
    }

    public void setLanguage(String lang) {
        sp.edit().putString("language", lang).apply();
    }

    public boolean isFirstRunInitialized() {
        return sp.getBoolean("first_run_gpu_init", false);
    }

    public void markFirstRunInitialized() {
        sp.edit().putBoolean("first_run_gpu_init", true).apply();
    }
}
