# ReXGlue SDK v0.16.1 Patch Series (AO2DC Mobile)

All patches in this directory target **ReXGlue SDK `v0.16.1`** (`62ca06cdb403dcd7c3b87407d8295d6ec90d5e60`) and are applied automatically at configure time by `cmake/apply_sdk_patches.cmake` (or by `tools/android/setup_sdk.sh`).

Upgrading from ReXGlue `v0.10.0` to `v0.16.1` upstreamed 31 of the original Windows-era patches (lock-free guest interrupt handling, memory barriers, exact `vexptefp`, XMA empty-pass preservation, APU stereo mix & stream guard, persistent shader storage, async pipeline compilation, compute-shader memexport fallback, double-buffered resolve readback, and native `REX_PLATFORM_ANDROID` support).

The 6 remaining patches provide AO2DC-specific rendering accuracy and maximum mobile Vulkan FPS/stability across **Adreno, Mali, and Xclipse** GPUs:

| Patch | Purpose |
|---|---|
| `0001-android-multi-gpu-vulkan-compatibility.patch` | Makes `vertexPipelineStoresAndAtomics`, `geometryShader`, and `fillModeNonSolid` optional on Android (enabling ARM Mali, Immortalis, and Samsung Xclipse via compute memexport & VS primitive expansion fallbacks), disables sparse shared memory by default on Android, and registers AO2DC + persistent pipeline cache settings. |
| `0002-android-custom-vulkan-driver-adrenotools.patch` | Adds Android custom Vulkan driver loading (`REX_VULKAN_DRIVER_DIR` / `REX_VULKAN_DRIVER_NAME` via `libadrenotools` for Mesa Turnip on Adreno, or `REX_VULKAN_CUSTOM_LOADER_PATH`) with seamless automatic fallback to system `libvulkan.so` for Mali, Xclipse, and Adreno 8xx. |
| `0003-ao2dc-title-update-xexp-and-codegen.patch` | Enables `.xexp` Title Update 1 patch resolution inside `update:\` (LIVE packages) and honors `REX_UPDATE_DATA_ROOT` during `rexglue codegen`. |
| `0004-ao2dc-vulkan-hdr-ssao-readback-and-async-occlusion.patch` | Ports AO2DC's 16-bit integer HDR resolve exponent adjustment, SSAO horizontal-stripe suppression (`ao2dc_disable_ssao`), resolve readback format filtering (`readback_resolve_formats = "38"`), delayed readback GPU coherency, and asynchronous occlusion query readback (`ao2dc_async_occlusion_queries`) to eliminate Vulkan pipeline stalls on mobile. |
| `0005-vulkan-persistent-pipeline-cache.patch` | Adds disk-backed `VkPipelineCache` (`REX_PIPELINE_CACHE_PATH` / `gpu.vulkan.pipeline_cache_path`) to eliminate repeat driver shader-compilation hitches across launches on Adreno, Mali, and Xclipse. |
| `0006-android-api29-compat-and-fast-register-table.patch` | Enables Android 10+ (API 29+) support via `_Unwind_Backtrace` and `SYS_renameat2` fallbacks, and converts `ReXRegisterModule` from 100k+ sequential calls into a compact static table loop so large XEX modules compile in seconds instead of 30+ minutes. |
