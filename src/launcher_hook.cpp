// launcher_hook.cpp - sends default.xex's launcher straight to AO4.Main.xex.
//
// sub_82011520 in default.xex builds the engine module name "AO4.<Splash|Main>.xex" and loads
// it: the byte at this+8 selects "Main" (non-zero, string at 0x82000744) or "Splash" (zero,
// 0x8200073C). Splash and Main share the image base 0x82A00000, so only Main is recompiled;
// Main has its own front end (title, menus), so the game runs without Splash.
//
// The launcher also owns the package scan (sub_820126C8 on a thread started by sub_82012A60):
// it enumerates marketplace content (DLC) and probes UPDATE:\package.mft, so the engine learns
// the title update's and each DLC's data roots. Start it once for user 0 before Main loads.

#include <atomic>

#include <rex/logging/log_category.h>
#include <rex/ppc/hook.h>

#include "ao2dc_pch.h"

REX_EXTERN(__imp__sub_82011520);
REX_EXTERN(sub_82012C90);  // launcher vtable[18]: start the package scan for a user (r4)

REX_HOOK_RAW(sub_82011520) {
  if (REX_LOAD_U8(ctx.r3.u32 + 8) == 0) {
    REXCPU_INFO("Launcher: steering directly to AO4.Main.xex (skipping AO4.Splash.xex)");
    REX_STORE_U8(ctx.r3.u32 + 8, 1);
  }
  static std::atomic<bool> scan_started{false};
  if (!scan_started.exchange(true, std::memory_order_acq_rel)) {
    PPCContext saved = ctx;  // the call is made at this function's entry; restore everything after
    ctx.r4.u64 = 0;          // user index 0
    ctx.r5.u64 = 0;          // not a forced rescan
    sub_82012C90(ctx, base);
    REXCPU_INFO("Launcher: package scan started for user 0 (result {})", ctx.r3.u32);
    ctx = saved;
  }
  __imp__sub_82011520(ctx, base);
}
