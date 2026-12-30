// frame_rate_hook.cpp - 30 / 40 / 60 FPS frame-pacer hook for AO4.Main (ReXGlue v0.16.1).
//
// Army of Two: The Devil's Cartel paces itself internally to 30 FPS via:
// 1. Frame calibration (sub_82EE7220) comparing against kExpectedFrameTime (1/30 s).
// 2. Pacer construction (sub_82EED050) deriving tick duration (1/rate) from fixed rate 30.
// 3. Pacer settings (pacer+44: base rate +32, cap +36).
// 4. D3D flip interval (sub_82CB85A0: vblank interval 2 -> 1).
//
// On Android and desktop, this hook supports 30, 40 (120 Hz mobile sweet spot), and 60 FPS with
// bounded catch-up steps (ao2dc.catch_up_steps) so gameplay stays real-time even under GPU load.

#include <algorithm>
#include <atomic>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <mutex>

#include <rex/kernel/memory_view.h>
#include <rex/kernel/title_runtime.h>
#include <rex/logging/log_category.h>
#include <rex/platform.h>

#include "../ao2dc_settings.h"
#include "ao2dc_pch.h"

#if REX_PLATFORM_WIN32
#ifndef WIN32_LEAN_AND_MEAN
#define WIN32_LEAN_AND_MEAN
#endif
#ifndef NOMINMAX
#define NOMINMAX
#endif
#include <windows.h>
#else
#include <sys/mman.h>
#include <unistd.h>
#endif

namespace {

// double, 1/30: calibration reference. Title Update 1 (0.0.1.11) moved .data by +0x10000.
#if AO2DC_TITLE_UPDATE
constexpr uint32_t kExpectedFrameTime = 0x84086CC0u;
#else
constexpr uint32_t kExpectedFrameTime = 0x84076CC0u;
#endif

std::once_flag g_latch_once;
std::atomic<int> g_latched{0};  // 0 undecided, 1 high-FPS active, 2 stock 30 FPS
int g_latched_rate = 30;
int g_requested_rate = 0;
int g_flip_interval = 0;

void Latch() {
  std::call_once(g_latch_once, [] {
    const auto& s = ao2dc::GetSettings();
    const int32_t raw_target = s.frame_rate.Get();
    const int32_t target = (raw_target == 40 || raw_target == 60 || raw_target > 30) ? raw_target : 30;
    const bool ok = target > 30;
    g_requested_rate = raw_target;
    g_flip_interval = s.flip_interval.Get();
    g_latched_rate = ok ? target : 30;
    if (ok) {
      REXCPU_INFO("AO2DC frame pacer: ACTIVE {} FPS (catch-up steps {}, flip interval {})",
                  g_latched_rate, s.catch_up_steps.Get(), g_flip_interval);
    } else {
      REXCPU_INFO("AO2DC frame pacer: ACTIVE 30 FPS (console cadence)");
    }
    g_latched = ok ? 1 : 2;
  });
}

int EffectiveRate() {
  Latch();
  return g_latched_rate;
}

bool Active() {
  Latch();
  return g_latched == 1;
}

float LoadFloat(const rex::kernel::MemoryView& mem, uint32_t addr) {
  const uint32_t bits = mem.Load<uint32_t>(addr);
  float f = 0.0f;
  std::memcpy(&f, &bits, 4);
  return f;
}

void StoreFloat(const rex::kernel::MemoryView& mem, uint32_t addr, float f) {
  uint32_t bits = 0;
  std::memcpy(&bits, &f, 4);
  mem.Store<uint32_t>(addr, bits);
}

double LoadDouble(const rex::kernel::MemoryView& mem, uint32_t addr) {
  const uint64_t bits = mem.Load<uint64_t>(addr);
  double d = 0.0;
  std::memcpy(&d, &bits, 8);
  return d;
}

// Writes into the guest image's read-only data by temporarily lifting host page protection.
bool StoreDoubleReadOnly(const rex::kernel::MemoryView& mem, uint32_t addr, double d) {
  uint64_t bits = 0;
  std::memcpy(&bits, &d, 8);
  uint8_t* p = mem.TranslateVirtual<uint8_t*>(addr);
  if (!p)
    return false;
#if REX_PLATFORM_WIN32
  DWORD old_protect = 0;
  if (VirtualProtect(p, 8, PAGE_READWRITE, &old_protect)) {
    mem.Store<uint64_t>(addr, bits);
    VirtualProtect(p, 8, old_protect, &old_protect);
  }
#else
  const uintptr_t page_size = static_cast<uintptr_t>(::sysconf(_SC_PAGESIZE));
  const uintptr_t start = reinterpret_cast<uintptr_t>(p) & ~(page_size - 1);
  const uintptr_t end = (reinterpret_cast<uintptr_t>(p) + 8 + page_size - 1) & ~(page_size - 1);
  const size_t len = static_cast<size_t>(end - start);
  if (::mprotect(reinterpret_cast<void*>(start), len, PROT_READ | PROT_WRITE) == 0) {
    mem.Store<uint64_t>(addr, bits);
    // Keep readable; some Android kernels disallow toggling back without tracking original flags.
    ::mprotect(reinterpret_cast<void*>(start), len, PROT_READ);
  } else {
    // Page may already be writable in guest heap mapping; attempt direct store safely.
    mem.Store<uint64_t>(addr, bits);
  }
#endif
  return mem.Load<uint64_t>(addr) == bits;
}

}  // namespace

// sub_82EED220 (TU1 0x82EED438): r3 = pacer, r29 = settings.
void Ao2dcFramePacer(PPCRegister& r3, PPCRegister& r29) {
  if (!r3.u32 || !r29.u32 || !Active())
    return;
  auto* rt = REX_RUNTIME();
  if (!rt)
    return;
  const rex::kernel::MemoryView mem = rt->GetGuestMemory().GetView();
  const int32_t target = EffectiveRate();
  const double want_expected = 1.0 / double(target);

  const double current = LoadDouble(mem, kExpectedFrameTime);
  if (std::fabs(current - want_expected) > 1e-9 &&
      (std::fabs(current - (1.0 / 30.0)) < 1e-5 || std::fabs(current - 2.0 * want_expected) < 1e-5)) {
    if (StoreDoubleReadOnly(mem, kExpectedFrameTime, want_expected)) {
      REXCPU_INFO("Frame rate {}: calibration reference set to {:.6f} s", target, want_expected);
    }
  }

  struct WaitConstant {
    uint32_t address;
    double from, to;
    const char* what;
  };
  const WaitConstant constants[] = {
      {kExpectedFrameTime + 8, 30.0, double(target), "rate substitute"},
      {kExpectedFrameTime + 16, 1.0 / 30.0, want_expected, "wait target"},
  };
  for (const WaitConstant& c : constants) {
    const double now_value = LoadDouble(mem, c.address);
    if (std::fabs(now_value - c.from) < 1e-9) {
      StoreDoubleReadOnly(mem, c.address, c.to);
    }
  }

  const float rate = float(target);
  if (LoadFloat(mem, r29.u32 + 32) > 0.0f && LoadFloat(mem, r29.u32 + 32) != rate)
    StoreFloat(mem, r29.u32 + 32, rate);
  if (LoadFloat(mem, r29.u32 + 36) > 0.0f && LoadFloat(mem, r29.u32 + 36) != rate)
    StoreFloat(mem, r29.u32 + 36, rate);
}

// sub_82EE7220 (TU1 0x82EE749C): time one counter step per frame instead of two.
void Ao2dcCalibrationStep(PPCRegister& r11) {
  if (Active())
    r11.u64 = r11.u32 - 1;
}

// sub_82EED050 (TU1 0x82EED264): construct fixed-rate pacers at EffectiveRate().
void Ao2dcPacerConstruct(PPCRegister& r5) {
  if (!Active() || r5.u32 != 30)
    return;
  const uint32_t rate = uint32_t(EffectiveRate());
  static std::atomic<int> logged{0};
  if (logged.fetch_add(1) < 4)
    REXCPU_INFO("Frame pacer created at {} FPS instead of 30", rate);
  r5.u64 = rate;
}

// sub_82CB85A0 (TU1 0x82CB85EC): flip on every vblank instead of every second one.
void Ao2dcFlipInterval(PPCRegister& r29) {
  if (Active() && r29.u32 > 1)
    r29.u64 = 1;
  if (Active() && g_flip_interval > 0)
    r29.u64 = uint32_t(g_flip_interval);
}

void Ao2dcGameTimeStep(PPCRegister& r3, PPCRegister& r30, PPCRegister& f1) {
  if (!ao2dc::GetSettings().trace_game_time.Get())
    return;
  static std::atomic<uint64_t> steps{0};
  const uint64_t n = steps.fetch_add(1, std::memory_order_relaxed);
  if ((n % 300) == 0) {
    REXCPU_DEBUG("GameTimeStep: player=0x{:08X} slot={} dt={:.5f}", r3.u32,
                 r30.u32 == 2 ? 0 : 1, f1.f64);
  }
}

void Ao2dcTickCount(PPCRegister& r31) {
  (void)r31;
}

constexpr int CatchUpStepCount(double worth, double scale, int limit, double& carry) {
  if (scale <= 0.0) {
    carry = 0.0;
    return 0;
  }
  if (worth > 0.98 && worth < 1.02)
    worth = 1.0;
  const double total = worth + carry;
  int steps = total >= 2.0 ? int(total + 1e-9) : 1;
  if (steps > limit)
    steps = limit;
  carry = total - steps;
  carry = carry > 1.0 ? 1.0 : carry < -1.0 ? -1.0 : carry;
  return steps;
}

constexpr int CatchUpStepsOver(double fps, double rate, int frames, int limit, double carry = 0.0) {
  int steps = 0;
  for (int i = 0; i < frames; ++i)
    steps += CatchUpStepCount(rate / fps, 1.0, limit, carry);
  return steps;
}

static_assert(CatchUpStepsOver(60.0, 60.0, 60, 8) == 60);
static_assert(CatchUpStepsOver(40.0, 40.0, 40, 8) == 40);
static_assert(CatchUpStepsOver(45.0, 60.0, 45, 8) >= 59 && CatchUpStepsOver(45.0, 60.0, 45, 8) <= 60);

bool Ao2dcCatchUpSteps(PPCRegister& r31, PPCRegister& r9, PPCRegister& r10) {
  const int32_t limit = ao2dc::GetSettings().catch_up_steps.Get();
  if (limit <= 0 || !r31.u32 || !r9.u32)
    return false;
  auto* rt = REX_RUNTIME();
  if (!rt)
    return false;
  const rex::kernel::MemoryView mem = rt->GetGuestMemory().GetView();
  const uint8_t fixed_elapsed = mem.Load<uint8_t>(r9.u32 + 58);
  if (!fixed_elapsed)
    return false;
  const uint32_t rate = mem.Load<uint32_t>(r31.u32 + 48);
  if (rate == 0)
    return false;
  const double scale = LoadDouble(mem, r31.u32 + 96);
  const double elapsed = LoadDouble(mem, r31.u32 + 88);
  const double tick_dur = LoadDouble(mem, r31.u32 + 432);
  if (tick_dur <= 0.0)
    return false;

  struct CarrySlot {
    uint32_t pacer = 0;
    double carry = 0.0;
  };
  static std::mutex mu;
  static CarrySlot slots[4];
  int steps = 0;
  {
    std::lock_guard<std::mutex> lk(mu);
    CarrySlot* slot = nullptr;
    for (auto& c : slots) {
      if (c.pacer == r31.u32 || c.pacer == 0) {
        c.pacer = r31.u32;
        slot = &c;
        break;
      }
    }
    if (!slot)
      return false;
    const double worth = elapsed * scale * double(rate);
    steps = CatchUpStepCount(worth, scale, limit, slot->carry);
  }
  if (steps <= 0)
    return false;
  mem.Store<uint32_t>(r31.u32 + 52, r10.u32 + uint32_t(steps));
  // Write elapsed frame time = steps * tick_dur to pacer+80
  const double total_dt = double(steps) * tick_dur;
  uint64_t dt_bits = 0;
  std::memcpy(&dt_bits, &total_dt, 8);
  mem.Store<uint64_t>(r31.u32 + 80, dt_bits);
  return true;
}
