// stale_bind_guard.cpp - Chapter 35 stability guard: prevent renderer calls through freed textures.
//
// In Chapter 35 ("Rooftop Rampage", Narco Hell), a worker render job can reach sub_82E73770 with a
// freed texture object whose first word is a heap free-list pointer instead of a vtable. If the
// first word is not an image vtable pointing to valid AO4.Main/Engine.BuildInfo code at vtable[14],
// clear r29 to 0 so the engine cleanly takes its default-texture null path.

#include <atomic>

#include <rex/kernel/memory_view.h>
#include <rex/kernel/title_runtime.h>
#include <rex/logging/log_category.h>

#include "../ao2dc_settings.h"
#include "ao2dc_pch.h"

namespace {
bool InImage(rex::u32 a) {
  return (a >= 0x82000000u && a < 0x84400000u) || (a >= 0x89000000u && a < 0x89100000u);
}

// Code ranges (Title Update 1: AO4.Main and Engine.BuildInfo): where a virtual method can live.
bool InMainCode(rex::u32 a) {
  return ((a >= 0x82CB0000u && a < 0x84060260u) || (a >= 0x89010000u && a < 0x8901FD63u)) &&
         (a & 3u) == 0;
}
}  // namespace

// sub_82E73770 (TU1) at 0x82E73794: r29 = the texture object handed to the bind.
void Ao2dcGuardStaleBind(PPCRegister& r29) {
  const rex::u32 obj = r29.u32;
  if (obj < 0x10000u || obj >= 0xA0000000u || !ao2dc::GetSettings().guard_stale_bind.Get())
    return;
  auto* rt = REX_RUNTIME();
  if (!rt)
    return;
  const rex::kernel::MemoryView mem = rt->GetGuestMemory().GetView();
  const auto first_opt = mem.TryLoad<rex::u32>(obj);
  const rex::u32 first = first_opt.value_or(0);
  if (InImage(first)) {
    const auto method_opt = mem.TryLoad<rex::u32>(first + 56u);
    if (method_opt && InMainCode(*method_opt))
      return;
  }
  static std::atomic<rex::u32> seen{0};
  const rex::u32 n = seen.fetch_add(1) + 1;
  if (n <= 8 || (n & (n - 1)) == 0) {
    REXCPU_WARN("Stale texture bound: object 0x{:08X} starts with 0x{:08X}; substituting default "
                "texture (occurrence {})",
                obj, first, n);
  }
  r29.u64 = 0;
}
