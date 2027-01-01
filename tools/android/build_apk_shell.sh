#!/usr/bin/env bash
set -euo pipefail

# Builds the Android APK shell (Launcher, ISO Extractor, SHA-256 Verifier, Multi-GPU Profiler,
# Turnip Driver Manager, Tactical Touch HUD, Gyro Aim, and Interactive Layout Editor)
# without requiring Xbox 360 dumps or Android NDK cross-compilation.

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
GRADLE_BIN="gradle"
if [[ -x "${REPO_ROOT}/android/gradlew" ]]; then
    GRADLE_BIN="${REPO_ROOT}/android/gradlew"
fi

echo "==> Running Android JVM unit tests and assembling Debug APK shell..."
(cd "${REPO_ROOT}/android" && "${GRADLE_BIN}" :app:testDebugUnitTest :app:assembleDebug -Pao2dcSkipNativeCheck=true)

echo "==> APK ready at: ${REPO_ROOT}/android/app/build/outputs/apk/debug/app-debug.apk"
