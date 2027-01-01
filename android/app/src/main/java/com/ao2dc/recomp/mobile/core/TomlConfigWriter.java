package com.ao2dc.recomp.mobile.core;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Generates ReXGlue v0.16.1 ao2dc.toml configuration and Vulkan/AdrenoTools environment variables
 * matching the exact SettingOwner keys in src/ao2dc_settings.h and ReXGlue v0.16.1 headers:
 *   - [ao2dc]
 *   - [gpu]
 *   - [gpu.xenos]
 *   - [gpu.vulkan]
 *   - [apu]
 *   - [hid]
 */
public final class TomlConfigWriter {

    private TomlConfigWriter() {}

    /** Renders the complete ReXGlue v0.16.1 ao2dc.toml text deterministically (unit-testable). */
    public static String renderToml(
            AppPrefs.SettingsSnapshot s,
            GpuProfiler.GpuProfile gpu,
            String pipelineCachePath) {
        int resHeight = Math.max(360, Math.min(1080, s.resolutionHeight));
        int scale = resHeight >= 1080 ? 2 : 1;
        int drawResolutionPercent;
        if (scale > 1 || resHeight >= 720) {
            drawResolutionPercent = 100;
        } else if (resHeight <= 360) {
            drawResolutionPercent = 50;
        } else if (resHeight <= 480) {
            drawResolutionPercent = 67;
        } else {
            drawResolutionPercent = 75;
        }
        int fpsCap = (s.targetFps == 40 || s.targetFps == 60) ? s.targetFps : 30;
        int catchUp = Math.max(0, Math.min(8, s.catchUpSteps));
        int anisoLevel = mapAnisotropyToRexLevel(s.anisotropy);
        String aa = sanitizeAa(s.postAa);
        String mobileProfile = mapPresetToRexProfile(s.preset);

        boolean vsExpand = gpu.preferVertexShaderExpansion && s.maliVsExpand;
        boolean dynRender = gpu.preferDynamicRendering && s.xclipseDynamicRendering;
        boolean mailbox = gpu.allowMailboxPresent && (fpsCap >= 40);
        int pipelineThreads = Math.max(1, Math.min(4, gpu.recommendedPipelineThreads));

        StringBuilder sb = new StringBuilder(2048);
        sb.append("# Army of Two: The Devil's Cartel - ReXGlue v0.16.1 Mobile Configuration\n");
        sb.append("# Auto-generated for GPU: ").append(escape(gpu.renderer))
                .append(" (").append(gpu.family.name()).append(")\n\n");

        sb.append("[ao2dc]\n");
        sb.append("frame_rate = ").append(fpsCap).append('\n');
        sb.append("catch_up_steps = ").append(catchUp).append('\n');
        sb.append("guard_stale_bind = true\n");
        sb.append("guard_emitter_buffer = true\n");
        sb.append("guard_customize_slot = true\n");
        sb.append("install_hd_pack = ").append(s.mountHdPack).append('\n');
        sb.append("mobile_profile = \"").append(mobileProfile).append("\"\n");
        sb.append("mobile_big_core_affinity = ").append(s.bigCoreAdpf).append('\n');
        sb.append('\n');

        sb.append("[gpu]\n");
        sb.append("driver = \"vulkan\"\n");
        sb.append("vsync = ").append(fpsCap == 30).append('\n');
        sb.append("frame_limit = ").append(fpsCap).append(".0\n");
        sb.append("resolution_scale_x = ").append(scale).append('\n');
        sb.append("resolution_scale_y = ").append(scale).append('\n');
        sb.append("anisotropic_override = ").append(anisoLevel).append('\n');
        sb.append('\n');

        sb.append("[gpu.xenos]\n");
        sb.append("present_letterbox = ").append(!s.fillScreen).append('\n');
        sb.append("swap_post_effect = \"").append(aa).append("\"\n");
        sb.append("draw_resolution_percent = ").append(drawResolutionPercent).append('\n');
        sb.append("readback_resolve = \"fast\"\n");
        sb.append("readback_resolve_formats = \"38\"\n");
        sb.append("readback_resolve_small_bytes = 16384\n");
        sb.append("readback_memexport = true\n");
        sb.append("readback_memexport_fast = true\n");
        sb.append("ao2dc_disable_ssao = ").append(s.disableSsao).append('\n');
        sb.append("ao2dc_async_occlusion_queries = ").append(s.asyncOcclusion).append('\n');
        sb.append("store_shaders = true\n");
        sb.append("async_shader_compilation = ").append(s.asyncShaders).append('\n');
        sb.append("direct_host_resolve = true\n");
        sb.append("execute_unclipped_draw_vs_on_cpu = true\n");
        sb.append("gamma_render_target_as_unorm16 = false\n");
        sb.append("mobile_relaxed_shader_math = true\n");
        sb.append("render_target_7e3_as_r11g11b10 = ").append(s.rt7e3R11G11B10).append('\n');
        sb.append("vertex_math = \"fast\"\n");
        sb.append("texture_fetch = \"fast\"\n");
        sb.append("force_convert_quad_lists_to_triangle_lists = ").append(vsExpand).append('\n');
        sb.append('\n');

        sb.append("[gpu.vulkan]\n");
        sb.append("log_debug_messages = false\n");
        sb.append("async_skip_incomplete_frames = false\n");
        sb.append("submit_on_primary_buffer_end = false\n");
        sb.append("mid_frame_submission_draws = 1500\n");
        sb.append("drained_submission_draws = 100\n");
        sb.append("mobile_ps_fp16 = ").append(s.psFp16).append('\n');
        String fgMode = sanitizeFrameGenMode(s.frameGenMode);
        int fgFactor = Math.max(2, Math.min(4, s.frameGenFactor));
        sb.append("adrenotools_turbo = ").append(s.adrenoTurbo && gpu != null && gpu.supportsAdrenoTools).append('\n');
        sb.append("frame_gen_mode = \"").append(fgMode).append("\"\n");
        sb.append("frame_gen_factor = ").append(fgFactor).append('\n');
        sb.append("frame_gen_max_height = 1080\n");
        sb.append("sparse_shared_memory = false\n");
        sb.append("require_vertex_pipeline_stores_and_atomics = false\n");
        sb.append("require_geometry_shader = false\n");
        sb.append("require_fill_mode_non_solid = false\n");
        sb.append("force_expand_point_sprites_in_vs = ").append(vsExpand).append('\n');
        sb.append("force_expand_rectangle_lists_in_vs = ").append(vsExpand).append('\n');
        sb.append("force_convert_quad_lists_to_triangle_lists = ").append(vsExpand).append('\n');
        sb.append("dynamic_rendering = ").append(dynRender).append('\n');
        sb.append("pipeline_creation_threads = ").append(pipelineThreads).append('\n');
        sb.append("allow_present_mode_mailbox = ").append(mailbox).append('\n');
        sb.append("allow_present_mode_immediate = ").append(fpsCap >= 60).append('\n');
        sb.append("allow_present_mode_fifo_relaxed = true\n");
        if (pipelineCachePath != null && !pipelineCachePath.isEmpty()) {
            sb.append("pipeline_cache_path = \"").append(escape(pipelineCachePath)).append("\"\n");
        }
        sb.append('\n');

        sb.append("[apu]\n");
        sb.append("driver = \"sdl3\"\n");
        sb.append("mute = false\n");
        sb.append("force_stereo = true\n");
        sb.append("max_queued_frames = ").append(s.lowLatencyAudio ? 6 : 10).append('\n');
        sb.append('\n');

        sb.append("[hid]\n");
        sb.append("drivers = \"ao2dc_touch,sdl3\"\n");
        sb.append("shared_pads = true\n");
        sb.append("vibration = ").append(s.hapticsEnabled).append('\n');

        return sb.toString();
    }

    /** Maps UI anisotropy factor (1, 2, 4, 8, 16) to ReXGlue v0.16.1 anisotropic_override (1..5). */
    public static int mapAnisotropyToRexLevel(int aniso) {
        if (aniso >= 16) return 5;
        if (aniso >= 8) return 4;
        if (aniso >= 4) return 3;
        if (aniso >= 2) return 2;
        return 1;
    }

    private static String mapPresetToRexProfile(String preset) {
        if (AppPrefs.PRESET_BATTERY_30.equals(preset)) return "battery";
        if (AppPrefs.PRESET_PERF_40.equals(preset)) return "performance";
        if (AppPrefs.PRESET_MAX_60.equals(preset)) return "max_fps";
        return "balanced";
    }

    /** Writes ao2dc.toml atomically to disk. */
    public static void writeToFile(File target, String tomlContent) throws IOException {
        File parent = target.getParentFile();
        if (parent != null && !parent.exists()) {
            //noinspection ResultOfMethodCallIgnored
            parent.mkdirs();
        }
        File tmp = new File(target.getAbsolutePath() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(tomlContent.getBytes(StandardCharsets.UTF_8));
            fos.getFD().sync();
        }
        if (target.exists() && !target.delete()) {
            // Overwrite fallback
        }
        if (!tmp.renameTo(target)) {
            try (FileOutputStream fos = new FileOutputStream(target)) {
                fos.write(tomlContent.getBytes(StandardCharsets.UTF_8));
            }
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }

    /**
     * Builds the environment variables passed to libao2dc.so + ReXGlue v0.16.1 Vulkan loader
     * before SDLActivity loads native libraries.
     */
    public static Map<String, String> buildLaunchEnv(
            AppPrefs.SettingsSnapshot s,
            GpuProfiler.GpuProfile gpu,
            AppStorage storage,
            DriverStore.InstalledDriver customDriver) {
        Map<String, String> env = new LinkedHashMap<>();
        env.put("REX_APP_DIR", storage.getRoot().getAbsolutePath());
        env.put("XDG_CONFIG_HOME", storage.getRoot().getAbsolutePath());
        env.put("XDG_DATA_HOME", storage.getRoot().getAbsolutePath());
        env.put("REX_CONFIG_PATH", storage.getConfigTomlFile().getAbsolutePath());
        env.put("REX_PIPELINE_CACHE_PATH", storage.getPipelineCacheFile().getAbsolutePath());
        env.put("AO2DC_GAME_ROOT", storage.getGameDir().getAbsolutePath());
        env.put("AO2DC_GAME_DIR", storage.getGameDir().getAbsolutePath());
        env.put("AO2DC_TU_DIR", storage.getTitleUpdateDir().getAbsolutePath());
        File tuFile = GameDataVerifier.findTitleUpdateFile(storage.getTitleUpdateDir());
        if (tuFile != null) {
            env.put("AO2DC_TU1_PATH", tuFile.getAbsolutePath());
            env.put("REX_UPDATE_DATA_ROOT", tuFile.getAbsolutePath());
        }
        env.put("AO2DC_DLC_DIR", storage.getDlcDir().getAbsolutePath());
        env.put("AO2DC_PERF_AFFINITY", s.bigCoreAdpf ? "1" : "0");
        env.put("AO2DC_TARGET_FPS", String.valueOf(s.targetFps));
        env.put("AO2DC_INTERNAL_HEIGHT", String.valueOf(s.resolutionHeight));
        env.put("AO2DC_GPU_FAMILY", gpu.family.name());

        if (AppPrefs.DRIVER_CUSTOM.equals(s.driverMode) && customDriver != null && gpu.supportsAdrenoTools) {
            String dirWithSlash = customDriver.dirPath.endsWith("/")
                    ? customDriver.dirPath : (customDriver.dirPath + "/");
            env.put("REX_VULKAN_DRIVER_DIR", dirWithSlash);
            env.put("REX_VULKAN_DRIVER_NAME", customDriver.libraryName);

            List<String> tuFlags = new ArrayList<>();
            if (gpu.needPushConstsWorkaround) {
                tuFlags.add("push_consts_per_stage");
            }
            if (s.tuForceSysmem) {
                tuFlags.add("sysmem");
            }
            if (s.tuNoconform) {
                tuFlags.add("noconform");
            }
            if (!tuFlags.isEmpty()) {
                env.put("TU_DEBUG", String.join(",", tuFlags));
            }
            if (gpu.needUbwcFlagHint) {
                env.put("FD_DEV_FEATURES", "enable_tp_ubwc_flag_hint=1");
            }
        }
        return env;
    }

    private static String sanitizeAa(String aa) {
        if ("none".equals(aa) || "fxaa".equals(aa) || "fxaa_extreme".equals(aa)) {
            return aa;
        }
        return "fxaa";
    }

    private static String sanitizeFrameGenMode(String mode) {
        if (AppPrefs.FRAME_GEN_REALLYZERO.equals(mode) || AppPrefs.FRAME_GEN_COMPAT.equals(mode)) {
            return mode;
        }
        return AppPrefs.FRAME_GEN_OFF;
    }

    private static String escape(String v) {
        if (v == null) return "";
        return v.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
