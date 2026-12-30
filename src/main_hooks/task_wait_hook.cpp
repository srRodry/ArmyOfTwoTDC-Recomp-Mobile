// task_wait_hook.cpp - AO4.Main's job worker waits for a task's function pointer to become visible.
//
// The Frostbite 2 job worker claims a task via 64-bit CAS on its state word, then invokes task+8
// with task+12. On weakly-ordered ARM64 (Android) and fast multi-core hosts, the worker can observe
// the CAS before task+8's store is visible. This mid-asm hook spins briefly with acquire barriers
// and skips null-function tasks safely instead of jumping to address 0.

#include <atomic>
#include <thread>

#include <rex/kernel/memory_view.h>
#include <rex/kernel/title_runtime.h>
#include <rex/logging/log_category.h>

#include "ao2dc_pch.h"

namespace {
inline void CpuRelax() {
#if defined(__aarch64__) || defined(_M_ARM64)
  asm volatile("yield" ::: "memory");
#elif defined(__x86_64__) || defined(_M_X64)
  __builtin_ia32_pause();
#else
  std::this_thread::yield();
#endif
}
}  // namespace

bool Ao2dcWaitForTaskFunction(PPCRegister& r11, PPCRegister& r3, PPCRegister& r31) {
  if (r11.u32 != 0)
    return false;
  auto* rt = REX_RUNTIME();
  if (!rt)
    return true;
  const rex::kernel::MemoryView mem = rt->GetGuestMemory().GetView();
  for (int i = 0; i < 2000; ++i) {
    std::atomic_thread_fence(std::memory_order_acquire);
    const rex::u32 fn = mem.Load<rex::u32>(r31.u32 + 8u);
    if (fn != 0) {
      r11.u64 = fn;
      r3.u64 = mem.Load<rex::u32>(r31.u32 + 12u);
      static std::atomic<int> logged{0};
      if (logged.fetch_add(1) < 8) {
        REXCPU_WARN("Job worker: task 0x{:08X} had no function yet; resolved 0x{:08X} after {} spins",
                    r31.u32, fn, i + 1);
      }
      return false;
    }
    if ((i & 31) == 31) {
      std::this_thread::yield();
    } else {
      CpuRelax();
    }
  }
  static std::atomic<int> skipped{0};
  if (skipped.fetch_add(1) < 16) {
    REXCPU_WARN("Job worker: task 0x{:08X} stayed null; skipping call", r31.u32);
  }
  return true;  // skip the call
}
