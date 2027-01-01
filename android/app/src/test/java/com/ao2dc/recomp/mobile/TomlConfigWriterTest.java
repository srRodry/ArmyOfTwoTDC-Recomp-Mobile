package com.ao2dc.recomp.mobile;

import com.ao2dc.recomp.mobile.core.AppPrefs;
import com.ao2dc.recomp.mobile.core.AppStorage;
import com.ao2dc.recomp.mobile.core.DriverStore;
import com.ao2dc.recomp.mobile.core.GpuProfiler;
import com.ao2dc.recomp.mobile.core.TomlConfigWriter;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.util.Map;

import static org.junit.Assert.*;

public final class TomlConfigWriterTest {

    @Rule
    public final TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void rendersMaliMultiGpuVulkanTomlMatchingRexGlueV16Schema() {
        AppPrefs.SettingsSnapshot s = new AppPrefs.SettingsSnapshot();
        s.preset = AppPrefs.PRESET_PERF_40;
        s.targetFps = 40;
        s.resolutionHeight = 540;
        s.anisotropy = 4;
        s.disableSsao = true;
        s.asyncOcclusion = true;
        s.maliVsExpand = true;

        GpuProfiler.GpuProfile mali = GpuProfiler.analyze("Mali-G615 MC6", "ARM", "MT6897", "Xiaomi");
        String toml = TomlConfigWriter.renderToml(s, mali, "/cache/ao2dc_pipelines.bin");

        assertTrue(toml.contains("[ao2dc]"));
        assertTrue(toml.contains("frame_rate = 40"));
        assertTrue(toml.contains("mobile_profile = \"performance\""));
        assertTrue(toml.contains("install_hd_pack = true"));
        assertTrue(toml.contains("[gpu]"));
        assertTrue(toml.contains("driver = \"vulkan\""));
        assertTrue(toml.contains("anisotropic_override = 3"));
        assertTrue(toml.contains("[gpu.xenos]"));
        assertTrue(toml.contains("draw_resolution_percent = 100"));
        assertTrue(toml.contains("ao2dc_disable_ssao = true"));
        assertTrue(toml.contains("ao2dc_async_occlusion_queries = true"));
        assertTrue(toml.contains("readback_resolve_formats = \"38\""));
        assertTrue(toml.contains("readback_resolve_small_bytes = 16384"));
        assertTrue(toml.contains("async_shader_compilation = true"));
        assertTrue(toml.contains("gamma_render_target_as_unorm16 = false"));
        assertTrue(toml.contains("mobile_relaxed_shader_math = true"));
        assertTrue(toml.contains("render_target_7e3_as_r11g11b10 = false"));
        assertTrue(toml.contains("texture_fetch = \"fast\""));
        assertTrue(toml.contains("swap_post_effect = \"fxaa\""));
        assertTrue(toml.contains("[gpu.vulkan]"));
        assertTrue(toml.contains("log_debug_messages = false"));
        assertTrue(toml.contains("async_skip_incomplete_frames = false"));
        assertTrue(toml.contains("submit_on_primary_buffer_end = false"));
        assertTrue(toml.contains("mid_frame_submission_draws = 1500"));
        assertTrue(toml.contains("drained_submission_draws = 100"));
        assertTrue(toml.contains("mobile_ps_fp16 = false"));
        assertTrue(toml.contains("adrenotools_turbo = false"));
        assertTrue(toml.contains("frame_gen_mode = \"off\""));
        assertTrue(toml.contains("frame_gen_factor = 2"));
        assertTrue(toml.contains("frame_gen_max_height = 1080"));
        assertTrue(toml.contains("sparse_shared_memory = false"));
        assertTrue(toml.contains("require_vertex_pipeline_stores_and_atomics = false"));
        assertTrue(toml.contains("require_geometry_shader = false"));
        assertTrue(toml.contains("force_expand_point_sprites_in_vs = true"));
        assertTrue(toml.contains("force_expand_rectangle_lists_in_vs = true"));
        assertTrue(toml.contains("pipeline_creation_threads = 2"));
        assertTrue(toml.contains("pipeline_cache_path = \"/cache/ao2dc_pipelines.bin\""));
        assertTrue(toml.contains("[apu]"));
        assertTrue(toml.contains("force_stereo = true"));
        assertTrue(toml.contains("[hid]"));
        assertTrue(toml.contains("drivers = \"ao2dc_touch,sdl3\""));
        assertTrue(toml.contains("shared_pads = true"));
    }

    @Test
    public void rendersXclipseDynamicRenderingAndMailbox() {
        AppPrefs.SettingsSnapshot s = new AppPrefs.SettingsSnapshot();
        s.targetFps = 60;
        s.xclipseDynamicRendering = true;

        GpuProfiler.GpuProfile xclipse = GpuProfiler.analyze("Samsung Xclipse 940", "Samsung", "s5e9945", "Samsung");
        String toml = TomlConfigWriter.renderToml(s, xclipse, "/cache/pipe.bin");

        assertTrue(toml.contains("dynamic_rendering = true"));
        assertTrue(toml.contains("allow_present_mode_mailbox = true"));
        assertTrue(toml.contains("allow_present_mode_immediate = true"));
        assertTrue(toml.contains("force_expand_point_sprites_in_vs = false"));
    }

    @Test
    public void mapsAnisotropyLevelsIntoValidRexRange() {
        assertEquals(1, TomlConfigWriter.mapAnisotropyToRexLevel(1));
        assertEquals(2, TomlConfigWriter.mapAnisotropyToRexLevel(2));
        assertEquals(3, TomlConfigWriter.mapAnisotropyToRexLevel(4));
        assertEquals(4, TomlConfigWriter.mapAnisotropyToRexLevel(8));
        assertEquals(5, TomlConfigWriter.mapAnisotropyToRexLevel(16));
    }

    @Test
    public void buildsAdrenoTurnipEnvOnlyOnAdreno() throws Exception {
        AppStorage storage = new AppStorage(tmp.newFolder("files"), tmp.newFolder("cache"));
        AppPrefs.SettingsSnapshot s = new AppPrefs.SettingsSnapshot();
        s.driverMode = AppPrefs.DRIVER_CUSTOM;
        s.tuForceSysmem = true;
        s.tuNoconform = true;
        DriverStore.InstalledDriver drv = new DriverStore.InstalledDriver(
                "d1", "Mesa Turnip 25.1", "K11MCH1", "25.1.0",
                "vulkan.ad07xx.so", "/data/drivers/d1", "abc");

        GpuProfiler.GpuProfile adreno6 = GpuProfiler.analyze("Adreno (TM) 660", "Qualcomm", "SM8350", "Samsung");
        Map<String, String> adrenoEnv = TomlConfigWriter.buildLaunchEnv(s, adreno6, storage, drv);
        assertEquals("/data/drivers/d1/", adrenoEnv.get("REX_VULKAN_DRIVER_DIR"));
        assertEquals("vulkan.ad07xx.so", adrenoEnv.get("REX_VULKAN_DRIVER_NAME"));
        assertEquals("push_consts_per_stage,sysmem,noconform", adrenoEnv.get("TU_DEBUG"));
        assertEquals("enable_tp_ubwc_flag_hint=1", adrenoEnv.get("FD_DEV_FEATURES"));
        assertEquals("1", adrenoEnv.get("AO2DC_PERF_AFFINITY"));

        // Verify Mali NEVER receives AdrenoTools Turnip env vars even if driverMode == custom
        GpuProfiler.GpuProfile mali = GpuProfiler.analyze("Mali-G715", "ARM", "Tensor G3", "Google");
        Map<String, String> maliEnv = TomlConfigWriter.buildLaunchEnv(s, mali, storage, drv);
        assertNull(maliEnv.get("REX_VULKAN_DRIVER_DIR"));
        assertNull(maliEnv.get("TU_DEBUG"));
    }

    @Test
    public void stagesCustomDriverToExecutableInternalDirectory() throws Exception {
        java.io.File extDir = tmp.newFolder("ext_drv");
        java.io.File so = new java.io.File(extDir, "libvulkan_freedreno.so");
        try (java.io.FileOutputStream fos = new java.io.FileOutputStream(so)) {
            fos.write(new byte[] {0x7F, 'E', 'L', 'F', 2, 1, 1, 0});
        }
        DriverStore.InstalledDriver extDrv = new DriverStore.InstalledDriver(
                "drv_123", "Turnip", "Mesa", "27.0",
                "libvulkan_freedreno.so", extDir.getAbsolutePath(), "deadbeef");
        java.io.File execRoot = tmp.newFolder("internal_exec_drivers");
        DriverStore.InstalledDriver staged = DriverStore.stageForExecution(extDrv, execRoot);

        assertNotEquals(extDir.getAbsolutePath(), staged.dirPath);
        java.io.File stagedSo = new java.io.File(staged.dirPath, "libvulkan_freedreno.so");
        assertTrue(stagedSo.isFile());
        assertEquals(8L, stagedSo.length());
    }
}
