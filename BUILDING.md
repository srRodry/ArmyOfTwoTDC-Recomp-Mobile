# Building Army of Two: The Devil's Cartel — Recomp Mobile

This guide covers building:
1. **The Full Native Android APK (`arm64-v8a`)** using your legally dumped Xbox 360 disc + Title Update 1 + Android NDK.
2. **The Android UI/HUD/Controls APK Shell** (no game dump or NDK needed — ideal for UI/HUD iteration and CI).
3. **Standalone C++ Host Unit Tests** (`ao2dc_save_store_test`).

---

## Required User-Supplied Xbox 360 Files (Full Native Build)

No copyrighted binaries are shipped in this repository. Dump your own Xbox 360 disc of *Army of Two: The Devil's Cartel* (Title ID `454109AB`, Media ID `60F8EF51`) and place the extracted files under `assets/`:

| File | Expected SHA-256 |
| --- | --- |
| `assets/default.xex` | `76de620af99c6a1f4c15972b726074e9c6219950842a50aecd45971dcf98bf38` |
| `assets/AO4.Main.xex` | `bedc9c918716454fdf6573af154073052272597c8b43329ed24c62b62cc2c137` |
| `assets/Engine.BuildInfo.xex` | `575af0d4d5ceb1e51c1a0fc5c918d35467d02b06fc11dc6fa765c7c5b5cb0e52` |
| `title_update/TU_12K22DB_000001C000000.000000000008B` | `12a417208649711a53687ea33be0049409b965cae7cd82d9406ed2bd536f5675` |

Optional content (mounted **in-place** at runtime on Android with zero storage duplication):
- **HD Texture Pack (1.4 GB)**: `assets/Content/0000000000000000/454109AB/00000002/454109AB00000000`
- **DLC STFS Packages** (Hitmakers Pack / Overkill Edition): place inside `dlc/` on desktop or import via *Game Data & ISO* in the Android app.

---

## Prerequisites

- **OS**: Linux (Ubuntu 24.04 recommended), macOS, or WSL2
- **Toolchain**: Clang 18+, CMake 3.25+, Ninja, Git
- **Android Toolchain**:
  - JDK 17 or 21
  - Gradle 8.8+
  - Android SDK (`ANDROID_HOME`) with `platforms;android-35` and `build-tools;35.0.0`
  - Android NDK r27+ (`ANDROID_NDK_HOME`) — required only for the full native `.so` build

---

## 1. Setup ReXGlue SDK v0.16.1 + Multi-GPU Patches

```bash
./tools/android/setup_sdk.sh
```

This script:
- Checks out `rexglue/rexglue-sdk` at pinned commit `62ca06cdb403dcd7c3b87407d8295d6ec90d5e60` (`v0.16.1`).
- Initializes required SDK submodules.
- Applies the 5 clean patches from `thirdparty/patches/`.
- Optionally clones `byLaws/libadrenotools` into `thirdparty/libadrenotools` so Qualcomm Adreno 6xx/7xx users can load custom Mesa Turnip `.zip` drivers at runtime (set `WITH_ADRENOTOOLS=0` to skip).

---

## 2. Full Native Android APK (`arm64-v8a`)

Ensure `assets/` and `title_update/` are populated and `ANDROID_HOME` + `ANDROID_NDK_HOME` are exported:

```bash
export ANDROID_HOME=/path/to/android-sdk
export ANDROID_NDK_HOME=$ANDROID_HOME/ndk/27.2.12479018
./tools/android/build_android.sh Release
```

The script automatically:
1. Configures and builds `android-arm64-release` via CMake (`AO2DC_MOBILE_SLIM_HOOKS=ON`).
2. Runs host `rexglue` codegen against `assets/` + `REX_UPDATE_DATA_ROOT=<TU1>`.
3. Compiles `libao2dc.so`, `libao2dc_AO4_Main.so`, `libao2dc_Engine_BuildInfo.so`, `libSDL3.so`, and ReXGlue v0.16.1 provider modules.
4. Stages all `.so` libraries + `libc++_shared.so` into `android/app/src/main/jniLibs/arm64-v8a/` and `SDL3.jar` into `android/app/libs/SDL3.jar`.
5. Builds the APK under `android/app/build/outputs/apk/`.

### On-Device Game Files Setup
After installing the APK on your Android phone or handheld:
1. Open **AO2: TDC Recomp** → **Game Data & ISO**.
2. Tap **Extract Xbox 360 ISO** (built-in pure-Java XDVDFS extractor) or **Import Extracted Folder**.
3. Tap **Import Title Update 1** and (optionally) **Add DLC Package**.
4. Confirm all 4 SHA-256 checks show `[OK] VERIFIED SHA-256`.
5. *(Qualcomm Adreno 6xx/7xx)* Open **Vulkan Driver & GPU** to import a Mesa Turnip `.zip` driver for best Frostbite 2 shader compatibility and FPS. On **ARM Mali/Immortalis** and **Samsung Xclipse**, the System Vulkan multi-GPU profile is configured automatically.

---

## 3. Android UI / HUD APK Shell Build (No Dump / No NDK Needed)

To build and test the Launcher, ISO Extractor, Multi-GPU Profiler, Driver Manager, Tactical Touch HUD, Gyroscope Aim, and Interactive Layout Editor directly:

```bash
./tools/android/build_apk_shell.sh
```

Output: `android/app/build/outputs/apk/debug/app-debug.apk`

---

## 4. Standalone C++ Unit Tests (Linux / macOS / Windows)

```bash
cmake -S . -B out/build/host-tests -G Ninja -DAO2DC_TESTS_ONLY=ON \
  -DCMAKE_C_COMPILER=clang -DCMAKE_CXX_COMPILER=clang++
cmake --build out/build/host-tests
ctest --test-dir out/build/host-tests --output-on-failure
```
