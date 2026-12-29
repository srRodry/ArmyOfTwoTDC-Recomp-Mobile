// customize_slot_guard.cpp - guard weapon/appearance customization messages against bad slot indices.
//
// sub_834E05D0 handles a customization menu message (weapons/masks/outfits). At 0x834E26A0 it
// indexes an array by slot r9 without bounds checking on stale Player 1/2 transitions. Returning
// true skips cleanly to the handler's "nothing to apply" exit (0x834E4118).

#include <atomic>

#include <rex/logging/log_category.h>

#include "../ao2dc_settings.h"
#include "ao2dc_pch.h"

// sub_834E05D0 (TU1) at 0x834E26A0: r9 = customization slot index, r11 = array count.
bool Ao2dcGuardCustomizeSlot(PPCRegister& r9, PPCRegister& r11) {
  if (!ao2dc::GetSettings().guard_customize_slot.Get())
    return false;
  if (r9.u32 < r11.u32)
    return false;
  static std::atomic<rex::u32> seen{0};
  const rex::u32 n = seen.fetch_add(1) + 1;
  if (n <= 8 || (n & (n - 1)) == 0) {
    REXCPU_WARN("Customize slot guard: out-of-range slot {} (count {}); skipping (occurrence {})",
                r9.u32, r11.u32, n);
  }
  return true;
}
