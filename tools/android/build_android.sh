#!/usr/bin/env bash
set -euo pipefail

# Full Android arm64-v8a build script for Army of Two: The Devil's Cartel Mobile.
#
# Prerequisites:
#   - User's legally dumped Xbox 360 files in assets/ (default.xex, AO4.Main.xex, Engine.BuildInfo.xex)
#   - Title Update 1 (SHA-256 12a417208649711a53687ea33be0049409b965cae7cd82d9406ed2bd536f5675) in title_update/
#   - ANDROID_HOME (Android SDK 35 + build-tools) and ANDROID_NDK_HOME (NDK r27+ recommended)
#   - CMake 3.25+, Ninja, Clang (for host rexglue codegen), JDK 17/21, Gradle 8.8+

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
BUILD_TYPE="${1:-Release}"
PRESET="android-arm64-release"
GRADLE_TASK=":app:assembleRelease"
if [[ "${BUILD_TYPE,,}" == "debug" ]]; then
    PRESET="android-arm64-debug"
    GRADLE_TASK=":app:assembleDebug"
fi

if [[ -z "${ANDROID_NDK_HOME:-}" ]]; then
    echo "ERROR: ANDROID_NDK_HOME is not set. Point it to your Android NDK r27+ directory." >&2
    exit 1
fi
if [[ -z "${ANDROID_HOME:-}" ]]; then
    echo "ERROR: ANDROID_HOME is not set. Point it to your Android SDK directory." >&2
    exit 1
fi
if [[ ! -f "${REPO_ROOT}/assets/default.xex" ]]; then
    echo "ERROR: assets/default.xex not found. Copy your legally dumped Xbox 360 files into assets/." >&2
    exit 1
fi

if [[ ! -f "${REPO_ROOT}/thirdparty/rexglue-sdk/CMakeLists.txt" ]]; then
    "${SCRIPT_DIR}/setup_sdk.sh"
fi

echo "==> [1/4] Configuring Android arm64-v8a build (${PRESET})..."
cmake --preset "${PRESET}" -S "${REPO_ROOT}"

echo "==> [2/4] Building libao2dc.so, guest modules, and ReXGlue v0.16.1 runtime..."
cmake --build --preset "${PRESET}"

BUILD_DIR="${REPO_ROOT}/out/build/${PRESET}"
JNILIBS_DIR="${REPO_ROOT}/android/app/src/main/jniLibs/arm64-v8a"
LIBS_DIR="${REPO_ROOT}/android/app/libs"
mkdir -p "${JNILIBS_DIR}" "${LIBS_DIR}"

echo "==> [3/4] Staging arm64-v8a shared libraries and SDL3.jar into Android project..."
rm -f "${JNILIBS_DIR}"/*.so "${LIBS_DIR}"/SDL3.jar
find "${BUILD_DIR}" -maxdepth 4 -name "*.so" -exec cp -v {} "${JNILIBS_DIR}/" \;
if [[ -d "${REPO_ROOT}/thirdparty/rexglue-sdk/out/android-arm64" ]]; then
    find "${REPO_ROOT}/thirdparty/rexglue-sdk/out/android-arm64" -maxdepth 2 -name "*.so" -exec cp -vf {} "${JNILIBS_DIR}/" \;
fi

STL_SO="$(find "${ANDROID_NDK_HOME}/toolchains/llvm/prebuilt" -name "libc++_shared.so" -path "*aarch64-linux-android*" | head -n 1 || true)"
if [[ -n "${STL_SO}" && -f "${STL_SO}" ]]; then
    cp -v "${STL_SO}" "${JNILIBS_DIR}/libc++_shared.so"
fi

LLVM_STRIP="$(find "${ANDROID_NDK_HOME}/toolchains/llvm/prebuilt" -name "llvm-strip" | head -n 1 || true)"
if [[ -n "${LLVM_STRIP}" && -x "${LLVM_STRIP}" ]]; then
    "${LLVM_STRIP}" --strip-debug "${JNILIBS_DIR}"/*.so || true
fi

SDL_JAR="$(find "${BUILD_DIR}" -name "SDL3*.jar" ! -name "*sources*" | head -n 1 || true)"
if [[ -n "${SDL_JAR}" && -f "${SDL_JAR}" ]]; then
    cp -vL "${SDL_JAR}" "${LIBS_DIR}/SDL3.jar"
else
    echo "WARN: SDL3.jar not found in ${BUILD_DIR}; APK will use fallback SDLActivity stub."
fi

echo "==> [4/4] Building Android APK (${GRADLE_TASK})..."
GRADLE_BIN="gradle"
if [[ -x "${REPO_ROOT}/android/gradlew" ]]; then
    GRADLE_BIN="${REPO_ROOT}/android/gradlew"
fi
(cd "${REPO_ROOT}/android" && "${GRADLE_BIN}" "${GRADLE_TASK}")

echo "==> Build finished! APKs located under: ${REPO_ROOT}/android/app/build/outputs/apk/"
