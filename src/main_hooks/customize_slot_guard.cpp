// customize_slot_guard.cpp - split-screen customization crash guard (Title Update 1).
//
// sub_834E05D0 handles a customization menu message (weapons/appearance). At 0x834E26A0 it
// looks the selected item id up in a per-player std::map and reads `lwz r6,8(r9)` without a null
// check. When r9 is null, returning true skips cleanly to the handler's "nothing to apply" exit
// (0x834E4118).

#include <atomic>

#include <rex/kernel/memory_view.h>
#include <rex/logging/log_category.h>
#include <rex/ppc/context.h>
#include <rex/kernel/title_runtime.h>

#include "../ao2dc_settings.h"
#include "ao2dc_pch.h"

namespace {
std::atomic<rex::u32> g_hits{0};
}

bool Ao2dcGuardCustomizeSlot(PPCRegister& r9, PPCRegister& r3, PPCContext& ctx) {
  if (r9.u32 != 0 || !ao2dc::GetSettings().guard_customize_slot.Get())
    return false;
  const rex::u32 n = g_hits.fetch_add(1, std::memory_order_relaxed) + 1;
  if (n <= 10 || (n & (n - 1)) == 0) {
    rex::u32 key = 0;
    if (auto* rt = REX_RUNTIME()) {
      const rex::kernel::MemoryView mem = rt->GetGuestMemory().GetView();
      const rex::u32 orig_r1 = ctx.r1.u32 + rex::ppc::kRedZone;
      key = mem.Load<rex::u32>(orig_r1 + 80);
    }
    REXCPU_WARN("Customization item {:#010x} missing from player list (map entry {:#010x}); "
                "skipping instead of crashing (occurrence {})",
                key, r3.u32, n);
  }
  return true;
}
