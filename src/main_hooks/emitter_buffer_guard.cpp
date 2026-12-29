// emitter_buffer_guard.cpp - Chapter 18 stability guard: defer sound-emitter scratch buffer frees.
//
// Delays freeing sound-emitter scratch text buffers by at least 64 later destructions and 250 ms
// (up to 256 queued buffers) so racing audio instances still referencing the buffer read intact text
// instead of crashing on freed memory.

#include <chrono>
#include <cstdint>
#include <mutex>

#include <rex/logging/log_category.h>

#include "../ao2dc_settings.h"
#include "ao2dc_pch.h"

namespace {
constexpr uint32_t kMinDepth = 64, kMax = 256;
constexpr int64_t kMinHoldUs = 250000;
struct Held {
  uint32_t p;
  int64_t us;
};
std::mutex g_mu;
Held g_q[kMax];
uint32_t g_head = 0, g_count = 0;
uint32_t g_deferred = 0, g_young = 0;

int64_t NowUs() {
  return std::chrono::duration_cast<std::chrono::microseconds>(
             std::chrono::steady_clock::now().time_since_epoch())
      .count();
}
}  // namespace

bool Ao2dcEmitterBufferHeld(uint32_t p) {
  std::lock_guard<std::mutex> lk(g_mu);
  for (uint32_t i = 0; i < g_count; ++i)
    if (g_q[(g_head + i) % kMax].p == p)
      return true;
  return false;
}

// sub_82E55868 at 0x82E558DC (the `bl sub_82D68DF0` that frees [this+36]): r4 = buffer (non-null).
// Returns true to skip the free; otherwise r4 receives the oldest held buffer to free instead.
bool Ao2dcDeferEmitterBufferFree(PPCRegister& r4) {
  if (!ao2dc::GetSettings().guard_emitter_buffer.Get())
    return false;
  std::lock_guard<std::mutex> lk(g_mu);
  const int64_t now = NowUs();
  if (++g_deferred <= 5) {
    REXCPU_INFO("Emitter scratch buffer 0x{:08X} free deferred (guard, occurrence {})", r4.u32,
                g_deferred);
  }
  if (g_count < kMax && (g_count < kMinDepth || now - g_q[g_head].us < kMinHoldUs)) {
    g_q[(g_head + g_count++) % kMax] = {r4.u32, now};
    return true;
  }
  const Held oldest = g_q[g_head];
  if (now - oldest.us < kMinHoldUs && ++g_young <= 5) {
    REXCPU_WARN("Emitter buffer guard: queue of {} full, freeing buffer 0x{:08X} held {} ms "
                "(occurrence {})",
                kMax, oldest.p, (now - oldest.us) / 1000, g_young);
  }
  g_q[g_head] = {r4.u32, now};
  g_head = (g_head + 1) % kMax;
  r4.u32 = oldest.p;
  return false;
}
