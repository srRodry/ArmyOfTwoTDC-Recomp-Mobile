// ao2dc_settings.h - ReXGlue v0.16.1 settings owner for Army of Two: The Devil's Cartel.
#pragma once

#include <string>

#include <rex/setting.h>
#include <rex/types.h>

namespace ao2dc {

class Ao2dcSettings final : public rex::SettingOwner {
 public:
  Ao2dcSettings() : SettingOwner("ao2dc") {}

  REX_SETTING(rex::i32, frame_rate, 30,
              "Target frame rate for AO4.Main's internal frame pacer (0 or 30 = console 30 FPS; "
              "40 = 120 Hz mobile sweet spot; 60 = unlocked 60 FPS). Applies on restart.",
              rex::Range{0, 120}, rex::kRequiresRestart);
  REX_SETTING(rex::i32, catch_up_steps, 8,
              "Maximum simulation steps per rendered frame when GPU dips below target FPS so game "
              "speed stays real-time (0 = slow-motion console fallback).",
              rex::Range{0, 8});
  REX_SETTING(rex::i32, flip_interval, 0,
              "Diagnostic display flip interval override (0 = automatic).", rex::Range{0, 4});
  REX_SETTING(bool, trace_game_time, false,
              "Diagnostic: log per-second GameTime and TickTime summaries.");
  REX_SETTING(bool, guard_stale_bind, true,
              "Chapter 35 stability guard: replace freed texture objects with default texture "
              "instead of crashing on stale vtable calls.");
  REX_SETTING(bool, guard_emitter_buffer, true,
              "Chapter 18 stability guard: defer sound-emitter scratch text buffer frees to "
              "prevent audio use-after-free crashes.");
  REX_SETTING(bool, guard_customize_slot, true,
              "Weapon/mask customization stability guard: reject out-of-range customization slot "
              "indices cleanly.");
  REX_SETTING(std::string, mobile_profile, "balanced",
              "Mobile performance preset: battery, balanced, performance, max_fps, or custom.",
              rex::Allowed("battery", "balanced", "performance", "max_fps", "custom"));
  REX_SETTING(bool, install_hd_pack, true,
              "Automatically mount the 1.4 GB HD texture pack from the disc dump when available.");
  REX_SETTING(bool, mobile_big_core_affinity, true,
              "Android: pin Frostbite 2 main/GPU threads onto performance cores and enable ADPF.");
};

inline Ao2dcSettings& GetSettings() {
  static Ao2dcSettings instance;
  return instance;
}

}  // namespace ao2dc
