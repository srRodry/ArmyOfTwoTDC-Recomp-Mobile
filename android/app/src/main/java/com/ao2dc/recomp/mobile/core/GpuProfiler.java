package com.ao2dc.recomp.mobile.core;

import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.os.Build;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Multi-GPU hardware profiler for Android Vulkan devices:
 *   - Qualcomm Adreno 6xx / 7xx / 8xx (Turnip + AdrenoTools tuning)
 *   - ARM Mali & Immortalis (compute memexport + VS primitive expansion)
 *   - Samsung Xclipse / AMD RDNA mobile (dynamic rendering + mailbox present)
 *   - Generic Vulkan mobile GPUs
 *
 * The classification logic in {@link #analyze(String, String, String, String)} is pure Java
 * with zero Android dependencies so it is exhaustively verified by JVM unit tests.
 */
public final class GpuProfiler {

    public enum GpuFamily {
        ADRENO_6XX,
        ADRENO_7XX,
        ADRENO_8XX,
        MALI_IMMORTALIS,
        SAMSUNG_XCLIPSE,
        OTHER_VULKAN
    }

    public enum PerformanceTier {
        ENTRY,
        MAINSTREAM,
        FLAGSHIP
    }

    public static final class GpuProfile {
        public final String renderer;
        public final String vendor;
        public final String socModel;
        public final String manufacturer;
        public final GpuFamily family;
        public final PerformanceTier tier;
        public final int modelNumber;
        public final boolean supportsAdrenoTools;
        public final boolean recommendCustomTurnip;
        public final boolean needUbwcFlagHint;
        public final boolean needPushConstsWorkaround;
        public final boolean preferVertexShaderExpansion;
        public final boolean preferDynamicRendering;
        public final boolean allowMailboxPresent;
        public final int recommendedPipelineThreads;
        public final String recommendedPreset;
        public final String badgeText;
        public final String summaryNotes;

        public GpuProfile(
                String renderer,
                String vendor,
                String socModel,
                String manufacturer,
                GpuFamily family,
                PerformanceTier tier,
                int modelNumber,
                boolean supportsAdrenoTools,
                boolean recommendCustomTurnip,
                boolean needUbwcFlagHint,
                boolean needPushConstsWorkaround,
                boolean preferVertexShaderExpansion,
                boolean preferDynamicRendering,
                boolean allowMailboxPresent,
                int recommendedPipelineThreads,
                String recommendedPreset,
                String badgeText,
                String summaryNotes) {
            this.renderer = renderer;
            this.vendor = vendor;
            this.socModel = socModel;
            this.manufacturer = manufacturer;
            this.family = family;
            this.tier = tier;
            this.modelNumber = modelNumber;
            this.supportsAdrenoTools = supportsAdrenoTools;
            this.recommendCustomTurnip = recommendCustomTurnip;
            this.needUbwcFlagHint = needUbwcFlagHint;
            this.needPushConstsWorkaround = needPushConstsWorkaround;
            this.preferVertexShaderExpansion = preferVertexShaderExpansion;
            this.preferDynamicRendering = preferDynamicRendering;
            this.allowMailboxPresent = allowMailboxPresent;
            this.recommendedPipelineThreads = recommendedPipelineThreads;
            this.recommendedPreset = recommendedPreset;
            this.badgeText = badgeText;
            this.summaryNotes = summaryNotes;
        }
    }

    private static final Pattern NUMBER_PATTERN = Pattern.compile("(\\d{3,4})");
    private static volatile GpuProfile sCachedProfile;

    private GpuProfiler() {}

    /** Probes the live Android GPU via an offscreen EGL14 pbuffer context (cached per process). */
    public static GpuProfile detectLive() {
        if (sCachedProfile != null) {
            return sCachedProfile;
        }
        String renderer = "Unknown Vulkan GPU";
        String vendor = "Unknown";
        try {
            EGLDisplay dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            int[] version = new int[2];
            if (dpy != EGL14.EGL_NO_DISPLAY && EGL14.eglInitialize(dpy, version, 0, version, 1)) {
                int[] cfgAttr = {
                        EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                        EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                        EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                        EGL14.EGL_NONE
                };
                EGLConfig[] configs = new EGLConfig[1];
                int[] numCfg = new int[1];
                if (EGL14.eglChooseConfig(dpy, cfgAttr, 0, configs, 0, 1, numCfg, 0) && numCfg[0] > 0) {
                    int[] surfAttr = { EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE };
                    EGLSurface surf = EGL14.eglCreatePbufferSurface(dpy, configs[0], surfAttr, 0);
                    int[] ctxAttr = { EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE };
                    EGLContext ctx = EGL14.eglCreateContext(dpy, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttr, 0);
                    if (ctx != EGL14.EGL_NO_CONTEXT && surf != EGL14.EGL_NO_SURFACE) {
                        EGL14.eglMakeCurrent(dpy, surf, surf, ctx);
                        String r = GLES20.glGetString(GLES20.GL_RENDERER);
                        String v = GLES20.glGetString(GLES20.GL_VENDOR);
                        if (r != null && !r.isEmpty()) renderer = r;
                        if (v != null && !v.isEmpty()) vendor = v;
                        EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                    }
                    if (surf != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(dpy, surf);
                    if (ctx != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(dpy, ctx);
                }
                EGL14.eglTerminate(dpy);
            }
        } catch (Throwable ignored) {
            // Fall back to Build.HARDWARE / SOC_MODEL classification
        }

        String soc = Build.VERSION.SDK_INT >= 31 && Build.SOC_MODEL != null
                ? Build.SOC_MODEL : Build.HARDWARE;
        String mfg = Build.MANUFACTURER != null ? Build.MANUFACTURER : "";
        sCachedProfile = analyze(renderer, vendor, soc, mfg);
        return sCachedProfile;
    }

    /** Pure classification function — deterministic across Adreno, Mali/Immortalis, and Xclipse. */
    public static GpuProfile analyze(String rendererRaw, String vendorRaw,
                                     String socModelRaw, String manufacturerRaw) {
        String renderer = rendererRaw != null ? rendererRaw.trim() : "Unknown GPU";
        String vendor = vendorRaw != null ? vendorRaw.trim() : "Unknown";
        String soc = socModelRaw != null ? socModelRaw.trim() : "";
        String mfg = manufacturerRaw != null ? manufacturerRaw.trim() : "";

        String rl = renderer.toLowerCase(Locale.US);
        String vl = vendor.toLowerCase(Locale.US);
        String sl = soc.toLowerCase(Locale.US);
        String ml = mfg.toLowerCase(Locale.US);

        boolean ubwcOem = ml.contains("samsung") || ml.contains("xiaomi")
                || ml.contains("poco") || ml.contains("redmi");

        // 1. Qualcomm Adreno
        if (rl.contains("adreno") || vl.contains("qualcomm") || sl.startsWith("sm8") || sl.startsWith("sm7")) {
            int num = extractModelNumber(rl);
            if (num >= 800 || sl.contains("8750") || sl.contains("8850")) {
                return new GpuProfile(
                        renderer, vendor, soc, mfg,
                        GpuFamily.ADRENO_8XX, PerformanceTier.FLAGSHIP, num,
                        true, false, false, false,
                        false, true, true, 4,
                        AppPrefs.PRESET_MAX_60,
                        "ADRENO " + (num > 0 ? num : "8XX") + " • FLAGSHIP",
                        "Qualcomm Adreno 8xx detected: System Vulkan or Turnip Gen8 supported; 720p 60 FPS capable.");
            }
            if (num >= 700) {
                PerformanceTier tier = (num >= 735) ? PerformanceTier.FLAGSHIP : PerformanceTier.MAINSTREAM;
                return new GpuProfile(
                        renderer, vendor, soc, mfg,
                        GpuFamily.ADRENO_7XX, tier, num,
                        true, true, ubwcOem, false,
                        false, true, true, 4,
                        tier == PerformanceTier.FLAGSHIP ? AppPrefs.PRESET_PERF_40 : AppPrefs.PRESET_BALANCED_540,
                        "ADRENO " + num + " • TURNIP READY",
                        "Qualcomm Adreno 7xx detected: Mesa Turnip via AdrenoTools recommended for best Frostbite 2 shader compatibility and FPS.");
            }
            if (num >= 600 || num == 0) {
                PerformanceTier tier = (num >= 650) ? PerformanceTier.MAINSTREAM : PerformanceTier.ENTRY;
                return new GpuProfile(
                        renderer, vendor, soc, mfg,
                        GpuFamily.ADRENO_6XX, tier, num,
                        true, true, ubwcOem, true,
                        false, false, false, 3,
                        tier == PerformanceTier.MAINSTREAM ? AppPrefs.PRESET_BALANCED_540 : AppPrefs.PRESET_BATTERY_30,
                        "ADRENO " + (num > 0 ? num : "6XX") + " • TURNIP",
                        "Qualcomm Adreno 6xx detected: Turnip driver with push_consts_per_stage recommended; 480p–540p optimal.");
            }
        }

        // 2. Samsung Xclipse (AMD RDNA mobile: Exynos 2200 / 2400 / 1480 / 1580)
        if (rl.contains("xclipse") || rl.contains("angle (samsung") || sl.contains("s5e9925")
                || sl.contains("s5e9945") || sl.contains("s5e8845") || sl.contains("s5e8855")) {
            int num = extractModelNumber(rl);
            PerformanceTier tier = (num >= 940 || sl.contains("9945"))
                    ? PerformanceTier.FLAGSHIP : PerformanceTier.MAINSTREAM;
            return new GpuProfile(
                    renderer, vendor, soc, mfg,
                    GpuFamily.SAMSUNG_XCLIPSE, tier, num,
                    false, false, false, false,
                    false, true, true, 3,
                    tier == PerformanceTier.FLAGSHIP ? AppPrefs.PRESET_PERF_40 : AppPrefs.PRESET_BALANCED_540,
                    "XCLIPSE " + (num > 0 ? num : "RDNA") + " • VULKAN",
                    "Samsung Xclipse (AMD RDNA) detected: System Vulkan with dynamic rendering, compute memexport, and mailbox present enabled.");
        }

        // 3. ARM Mali / Immortalis (MediaTek Dimensity, Google Tensor, Exynos Mali)
        if (rl.contains("mali") || rl.contains("immortalis") || vl.contains("arm")) {
            int num = extractModelNumber(rl);
            boolean immortalis = rl.contains("immortalis") || num >= 720 || num >= 925;
            PerformanceTier tier = immortalis
                    ? PerformanceTier.FLAGSHIP
                    : (num >= 610 || num >= 710 ? PerformanceTier.MAINSTREAM : PerformanceTier.ENTRY);
            return new GpuProfile(
                    renderer, vendor, soc, mfg,
                    GpuFamily.MALI_IMMORTALIS, tier, num,
                    false, false, false, false,
                    true, false, false, 2,
                    tier == PerformanceTier.FLAGSHIP ? AppPrefs.PRESET_PERF_40 : AppPrefs.PRESET_BALANCED_540,
                    (rl.contains("immortalis") ? "IMMORTALIS" : "MALI")
                            + (num > 0 ? " G" + num : "") + " • MULTI-GPU",
                    "ARM Mali/Immortalis detected: System Vulkan with compute memexport fallback, vertex-shader primitive expansion, and non-sparse memory.");
        }

        // 4. Generic Vulkan fallback (PowerVR, Intel, Emulator, etc.)
        return new GpuProfile(
                renderer, vendor, soc, mfg,
                GpuFamily.OTHER_VULKAN, PerformanceTier.ENTRY, 0,
                false, false, false, false,
                true, false, false, 2,
                AppPrefs.PRESET_BATTERY_30,
                "VULKAN • COMPAT",
                "Generic Vulkan GPU detected: Conservative multi-GPU compatibility profile active.");
    }

    private static int extractModelNumber(String text) {
        Matcher m = NUMBER_PATTERN.matcher(text);
        int found = 0;
        while (m.find()) {
            try {
                int val = Integer.parseInt(m.group(1));
                if (val >= 500 && val <= 9999) {
                    found = val;
                    break;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return found;
    }
}
