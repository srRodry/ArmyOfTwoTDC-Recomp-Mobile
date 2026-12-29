// ao2dc_touch_driver.cpp - ReXGlue v0.16.1 IInputDriver for AO2DC Tactical Touch HUD + Gyro Aim.
//
// Registered in Ao2dcApp::OnRegisterModules as "rexhid-ao2dc_touch" providing driver "ao2dc_touch".
// Uses lock-free atomics for zero-contention reads on the Xbox 360 polling thread, latches edge
// button presses so quick taps (reload, cover, partner orders) are never missed between polls,
// merges additive gyroscope aiming onto the right stick, and forwards X360 rumble back to Android.

#include "ao2dc_android.h"

#include <algorithm>
#include <array>
#include <atomic>
#include <cstdint>
#include <memory>
#include <span>
#include <string_view>
#include <vector>

#include <rex/driver_context.h>
#include <rex/driver_module.h>
#include <rex/driver_registration.h>
#include <rex/hid/input_driver.h>
#include <rex/hid/pad.h>
#include <rex/module.h>

namespace ao2dc::android {

namespace {

constexpr rex::hid::PadDeviceID kTouchPadId{0xA02DC001ULL};

struct SharedTouchState {
  std::atomic<uint16_t> buttons{0};
  std::atomic<uint16_t> latched_presses{0};
  std::atomic<uint8_t> lt{0};
  std::atomic<uint8_t> rt{0};
  std::atomic<int16_t> lx{0};
  std::atomic<int16_t> ly{0};
  std::atomic<int16_t> rx{0};
  std::atomic<int16_t> ry{0};
  std::atomic<int16_t> gyro_rx{0};
  std::atomic<int16_t> gyro_ry{0};
  std::atomic<uint16_t> prev_buttons{0};
  std::atomic<uint64_t> revision{1};
};

SharedTouchState& GetSharedTouchState() {
  static SharedTouchState state;
  return state;
}

inline int16_t ClampAxis(int32_t v) {
  return static_cast<int16_t>(std::clamp<int32_t>(v, -32768, 32767));
}

class Ao2dcTouchInputDriver final : public rex::hid::IInputDriver {
 public:
  std::string_view GetName() const override { return "ao2dc_touch"; }

  rex::Result<void> Initialize(rex::IDriverContext&) override { return rex::Ok(); }

  void Shutdown() override {
    auto& st = GetSharedTouchState();
    st.buttons.store(0, std::memory_order_relaxed);
    st.latched_presses.store(0, std::memory_order_relaxed);
    st.lt.store(0, std::memory_order_relaxed);
    st.rt.store(0, std::memory_order_relaxed);
    st.lx.store(0, std::memory_order_relaxed);
    st.ly.store(0, std::memory_order_relaxed);
    st.rx.store(0, std::memory_order_relaxed);
    st.ry.store(0, std::memory_order_relaxed);
    st.gyro_rx.store(0, std::memory_order_relaxed);
    st.gyro_ry.store(0, std::memory_order_relaxed);
  }

  rex::u64 GetDeviceRevision() const override {
    return GetSharedTouchState().revision.load(std::memory_order_acquire);
  }

  void EnumerateDevices(std::vector<rex::hid::PadDevice>& out) override {
    out.clear();
    rex::hid::PadDevice dev;
    dev.id = kTouchPadId;
    dev.name = "AO2DC Tactical Touch + Gyro";
    dev.info.type = rex::hid::PadType::kX360;
    dev.identity.xinput_slot = 0;  // Always share Player 1 (slot 0) seamlessly with gamepads
    dev.identity.serial = "AO2DC-TOUCH-0";
    out.push_back(std::move(dev));
  }

  rex::Result<rex::hid::PadState> GetDeviceState(rex::hid::PadDeviceID id) override {
    if (id != kTouchPadId) {
      return rex::Err<rex::hid::PadState>(rex::ErrorCategory::kNotFound, "unknown touch pad id");
    }
    auto& st = GetSharedTouchState();
    rex::hid::PadState ps;
    ps.buttons = st.buttons.load(std::memory_order_acquire);
    ps.left_trigger = st.lt.load(std::memory_order_relaxed);
    ps.right_trigger = st.rt.load(std::memory_order_relaxed);
    ps.thumb_lx = st.lx.load(std::memory_order_relaxed);
    ps.thumb_ly = st.ly.load(std::memory_order_relaxed);
    const int32_t rx = static_cast<int32_t>(st.rx.load(std::memory_order_relaxed)) +
                       static_cast<int32_t>(st.gyro_rx.load(std::memory_order_relaxed));
    const int32_t ry = static_cast<int32_t>(st.ry.load(std::memory_order_relaxed)) +
                       static_cast<int32_t>(st.gyro_ry.load(std::memory_order_relaxed));
    ps.thumb_rx = ClampAxis(rx);
    ps.thumb_ry = ClampAxis(ry);
    return ps;
  }

  rex::Result<rex::hid::PadCapabilities> GetDeviceCapabilities(rex::hid::PadDeviceID id) override {
    if (id != kTouchPadId) {
      return rex::Err<rex::hid::PadCapabilities>(rex::ErrorCategory::kNotFound,
                                                 "unknown touch pad id");
    }
    rex::hid::PadCapabilities caps;
    caps.subtype = 0x01;
    caps.flags = 0;
    caps.supported.buttons = 0xF3FF;
    caps.supported.left_trigger = 0xFF;
    caps.supported.right_trigger = 0xFF;
    caps.supported.thumb_lx = 32767;
    caps.supported.thumb_ly = 32767;
    caps.supported.thumb_rx = 32767;
    caps.supported.thumb_ry = 32767;
    caps.motors.left_motor = 0xFFFF;
    caps.motors.right_motor = 0xFFFF;
    return caps;
  }

  rex::u16 TakeDevicePresses(rex::hid::PadDeviceID id) override {
    if (id != kTouchPadId)
      return 0;
    return GetSharedTouchState().latched_presses.exchange(0, std::memory_order_acq_rel);
  }

  rex::Result<void> SetDeviceVibration(rex::hid::PadDeviceID id,
                                       const rex::hid::PadVibration& vibration) override {
    if (id != kTouchPadId) {
      return rex::Err<void>(rex::ErrorCategory::kNotFound, "unknown touch pad id");
    }
    NotifyAndroidRumble(vibration.left_motor, vibration.right_motor);
    return rex::Ok();
  }
};

std::unique_ptr<rex::IDriver> CreateTouchDriver() {
  return std::make_unique<Ao2dcTouchInputDriver>();
}

class Ao2dcTouchInputModule final : public rex::Module, public rex::IDriverModule {
 public:
  REX_MODULE_NAME("rexhid-ao2dc_touch")
  REX_SERVES(::rex::IDriverModule)

  rex::Result<void> Connect(rex::IInterfaceFactory&) override { return rex::Ok(); }

  std::span<const rex::DriverRegistration> GetDrivers() const override {
    static constexpr std::array<rex::DriverRegistration, 1> kDrivers = {{
        {rex::DriverType::kInput, "ao2dc_touch", rex::GraphicsFamily::kNone, &CreateTouchDriver},
    }};
    return kDrivers;
  }
};

}  // namespace

rex::IModule* GetTouchInputModule() {
  static Ao2dcTouchInputModule module;
  return &module;
}

void UpdateTouchState(const TouchPadInputState& state) {
  auto& st = GetSharedTouchState();
  const uint16_t prev = st.prev_buttons.exchange(state.buttons, std::memory_order_acq_rel);
  const uint16_t newly_pressed = static_cast<uint16_t>(state.buttons & ~prev);
  if (newly_pressed != 0) {
    st.latched_presses.fetch_or(newly_pressed, std::memory_order_acq_rel);
  }
  st.lt.store(state.left_trigger, std::memory_order_relaxed);
  st.rt.store(state.right_trigger, std::memory_order_relaxed);
  st.lx.store(state.thumb_lx, std::memory_order_relaxed);
  st.ly.store(state.thumb_ly, std::memory_order_relaxed);
  st.rx.store(state.thumb_rx, std::memory_order_relaxed);
  st.ry.store(state.thumb_ry, std::memory_order_relaxed);
  st.buttons.store(state.buttons, std::memory_order_release);
}

void UpdateGyroDelta(int16_t gx, int16_t gy) {
  auto& st = GetSharedTouchState();
  st.gyro_rx.store(gx, std::memory_order_relaxed);
  st.gyro_ry.store(gy, std::memory_order_relaxed);
}

}  // namespace ao2dc::android
