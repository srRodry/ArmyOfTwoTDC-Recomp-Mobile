// ao2dc_android.h - Android native runtime bridge (JNI, Touch/Gyro IInputDriver, ADPF & Telemetry).
#pragma once

#include <cstdint>

namespace rex {
class IModule;
namespace app {
class TitleApp;
}
namespace kernel {
class TitleRuntime;
}
}  // namespace rex

namespace ao2dc::android {

struct TouchPadInputState {
  uint16_t buttons = 0;
  uint8_t left_trigger = 0;
  uint8_t right_trigger = 0;
  int16_t thumb_lx = 0;
  int16_t thumb_ly = 0;
  int16_t thumb_rx = 0;
  int16_t thumb_ry = 0;
};

struct PerfSnapshot {
  float fps = 0.0f;
  float frame_time_ms = 0.0f;
  float low_1pct_fps = 0.0f;
  float soc_temp_c = 0.0f;
  uint64_t total_frames = 0;
  bool title_loaded = false;
};

// Returns the statically allocated ReXGlue v0.16.1 IDriverModule providing "ao2dc_touch".
rex::IModule* GetTouchInputModule();

// Lifecycle hooks invoked from Ao2dcApp on Android.
void OnNativeRuntimeInit(rex::app::TitleApp* app);
void OnTitleLaunched(rex::kernel::TitleRuntime* title);
void OnNativeRuntimeShutdown();

// Updates lock-free touch/gyro state from the Android UI/sensor thread.
void UpdateTouchState(const TouchPadInputState& state);
void UpdateGyroDelta(int16_t gx, int16_t gy);

// Forward rumble motor values (0..65535) from Xbox 360 XAM vibration to Android Vibrator.
void NotifyAndroidRumble(uint16_t left_motor, uint16_t right_motor);

// Pins hot threads to big/prime ARM64 cores and initializes Android ADPF PerformanceHint sessions.
void ApplyPerformanceThreadHints();
void ReportFrameDurationNs(int64_t duration_ns);
PerfSnapshot CapturePerfSnapshot();

}  // namespace ao2dc::android
