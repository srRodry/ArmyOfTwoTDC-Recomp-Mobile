package com.ao2dc.recomp.mobile;

import com.ao2dc.recomp.mobile.core.AppPrefs;
import com.ao2dc.recomp.mobile.core.GpuProfiler;
import com.ao2dc.recomp.mobile.core.GpuProfiler.GpuFamily;
import com.ao2dc.recomp.mobile.core.GpuProfiler.GpuProfile;
import com.ao2dc.recomp.mobile.core.GpuProfiler.PerformanceTier;

import org.junit.Test;

import static org.junit.Assert.*;

public final class GpuProfilerTest {

    @Test
    public void detectsAdreno6xxWithWorkaroundsAndSamsungUbwc() {
        GpuProfile p = GpuProfiler.analyze("Adreno (TM) 650", "Qualcomm", "SM8250", "Samsung");
        assertEquals(GpuFamily.ADRENO_6XX, p.family);
        assertEquals(PerformanceTier.MAINSTREAM, p.tier);
        assertTrue(p.supportsAdrenoTools);
        assertTrue(p.recommendCustomTurnip);
        assertTrue(p.needPushConstsWorkaround);
        assertTrue(p.needUbwcFlagHint);
        assertFalse(p.preferVertexShaderExpansion);
        assertEquals(AppPrefs.PRESET_BALANCED_540, p.recommendedPreset);
    }

    @Test
    public void detectsAdreno7xxFlagshipTurnipReady() {
        GpuProfile p = GpuProfiler.analyze("Adreno (TM) 750", "Qualcomm", "SM8650", "OnePlus");
        assertEquals(GpuFamily.ADRENO_7XX, p.family);
        assertEquals(PerformanceTier.FLAGSHIP, p.tier);
        assertTrue(p.supportsAdrenoTools);
        assertTrue(p.recommendCustomTurnip);
        assertFalse(p.needPushConstsWorkaround);
        assertFalse(p.needUbwcFlagHint);
        assertEquals(4, p.recommendedPipelineThreads);
        assertEquals(AppPrefs.PRESET_PERF_40, p.recommendedPreset);
    }

    @Test
    public void detectsAdreno8xxFlagshipMax60() {
        GpuProfile p = GpuProfiler.analyze("Adreno (TM) 830", "Qualcomm", "SM8750", "Xiaomi");
        assertEquals(GpuFamily.ADRENO_8XX, p.family);
        assertEquals(PerformanceTier.FLAGSHIP, p.tier);
        assertTrue(p.supportsAdrenoTools);
        assertEquals(AppPrefs.PRESET_MAX_60, p.recommendedPreset);
    }

    @Test
    public void detectsMaliImmortalisWithVsExpansion() {
        GpuProfile p = GpuProfiler.analyze("Immortalis-G720 MC12", "ARM", "MT6989", "Vivo");
        assertEquals(GpuFamily.MALI_IMMORTALIS, p.family);
        assertEquals(PerformanceTier.FLAGSHIP, p.tier);
        assertFalse(p.supportsAdrenoTools);
        assertTrue(p.preferVertexShaderExpansion);
        assertEquals(2, p.recommendedPipelineThreads);
    }

    @Test
    public void detectsSamsungXclipseWithDynamicRendering() {
        GpuProfile p = GpuProfiler.analyze("Samsung Xclipse 940", "Samsung", "s5e9945", "Samsung");
        assertEquals(GpuFamily.SAMSUNG_XCLIPSE, p.family);
        assertEquals(PerformanceTier.FLAGSHIP, p.tier);
        assertFalse(p.supportsAdrenoTools);
        assertTrue(p.preferDynamicRendering);
        assertTrue(p.allowMailboxPresent);
        assertFalse(p.preferVertexShaderExpansion);
    }

    @Test
    public void fallsBackSafelyOnUnknownGpu() {
        GpuProfile p = GpuProfiler.analyze("PowerVR Rogue GE8320", "Imagination", "MT6765", "Generic");
        assertEquals(GpuFamily.OTHER_VULKAN, p.family);
        assertEquals(PerformanceTier.ENTRY, p.tier);
        assertTrue(p.preferVertexShaderExpansion);
        assertEquals(AppPrefs.PRESET_BATTERY_30, p.recommendedPreset);
    }
}
