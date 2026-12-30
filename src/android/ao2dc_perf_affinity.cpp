// ao2dc_perf_affinity.cpp - ARM64 big/prime core affinity, Android ADPF, and SoC thermal telemetry.
//
// Works across Qualcomm Snapdragon (Adreno), MediaTek Dimensity (Mali/Immortalis), and Samsung
// Exynos (Xclipse/AMD RDNA). Dynamically resolves Android 12+ ADPF (APerformanceHintManager) via
// dlsym so the binary remains compatible down to API 26 while unlocking sustained-clock hints on
// modern Android 12-16 devices.

#include "ao2dc_android.h"

#include <algorithm>
#include <array>
#include <atomic>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <filesystem>
#include <fstream>
#include <mutex>
#include <string>
#include <vector>

#if defined(__ANDROID__) || defined(__linux__)
#include <dlfcn.h>
#include <sched.h>
#include <sys/syscall.h>
#include <unistd.h>
#endif

namespace ao2dc::android {

namespace {

// Dynamic ADPF function signatures (Android NDK API 33+, gracefully no-op on older APIs).
struct APerformanceHintManager;
struct APerformanceHintSession;
using GetManagerFn = APerformanceHintManager* (*)();
using CreateSessionFn = APerformanceHintSession* (*)(APerformanceHintManager*, const int32_t*,
                                                     size_t, int64_t);
using ReportActualWorkDurationFn = int (*)(APerformanceHintSession*, int64_t);
using CloseSessionFn = void (*)(APerformanceHintSession*);

struct AdpfRuntime {
  std::mutex mu;
  bool initialized = false;
  APerformanceHintManager* manager = nullptr;
  APerformanceHintSession* session = nullptr;
  ReportActualWorkDurationFn report_fn = nullptr;
  CloseSessionFn close_fn = nullptr;

  void InitForThread(int32_t tid, int64_t target_ns) {
    std::lock_guard<std::mutex> lk(mu);
    if (initialized)
      return;
    initialized = true;
#if defined(__ANDROID__)
    void* lib = dlopen("libandroid.so", RTLD_NOW | RTLD_LOCAL);
    if (!lib)
      return;
    auto* get_mgr =
        reinterpret_cast<GetManagerFn>(dlsym(lib, "APerformanceHint_getManager"));
    auto* create_sess =
        reinterpret_cast<CreateSessionFn>(dlsym(lib, "APerformanceHint_createSession"));
    report_fn = reinterpret_cast<ReportActualWorkDurationFn>(
        dlsym(lib, "APerformanceHint_reportActualWorkDuration"));
    close_fn = reinterpret_cast<CloseSessionFn>(dlsym(lib, "APerformanceHint_closeSession"));
    if (get_mgr && create_sess) {
      manager = get_mgr();
      if (manager) {
        session = create_sess(manager, &tid, 1, target_ns);
      }
    }
#else
    (void)tid;
    (void)target_ns;
#endif
  }

  void Report(int64_t duration_ns) {
    if (!session || !report_fn || duration_ns <= 0)
      return;
    report_fn(session, duration_ns);
  }
};

AdpfRuntime& GetAdpf() {
  static AdpfRuntime rt;
  return rt;
}

// Ring buffer of recent frame durations (in ms) for accurate 1% low FPS computation.
struct FrameRing {
  std::mutex mu;
  std::array<float, 120> samples_ms{};
  size_t count = 0;
  size_t cursor = 0;
  uint64_t total_frames = 0;

  void Push(float ms) {
    std::lock_guard<std::mutex> lk(mu);
    samples_ms[cursor] = ms;
    cursor = (cursor + 1) % samples_ms.size();
    if (count < samples_ms.size())
      ++count;
    ++total_frames;
  }

  void Compute(float& avg_fps, float& avg_ms, float& low_1pct_fps, uint64_t& total) {
    std::lock_guard<std::mutex> lk(mu);
    total = total_frames;
    if (count == 0) {
      avg_fps = avg_ms = low_1pct_fps = 0.0f;
      return;
    }
    std::array<float, 120> sorted{};
    double sum = 0.0;
    for (size_t i = 0; i < count; ++i) {
      sorted[i] = samples_ms[i];
      sum += samples_ms[i];
    }
    std::sort(sorted.begin(), sorted.begin() + static_cast<ptrdiff_t>(count));
    avg_ms = static_cast<float>(sum / static_cast<double>(count));
    avg_fps = avg_ms > 0.01f ? 1000.0f / avg_ms : 0.0f;
    const size_t p99_idx = std::min(count - 1, (count * 99) / 100);
    const float p99_ms = sorted[p99_idx];
    low_1pct_fps = p99_ms > 0.01f ? 1000.0f / p99_ms : 0.0f;
  }
};

FrameRing& GetFrameRing() {
  static FrameRing ring;
  return ring;
}

float ReadSocTemperatureC() {
#if defined(__ANDROID__) || defined(__linux__)
  namespace fs = std::filesystem;
  std::error_code ec;
  float best_temp = 0.0f;
  const fs::path thermal_root("/sys/class/thermal");
  if (!fs::is_directory(thermal_root, ec))
    return 0.0f;
  for (const auto& entry : fs::directory_iterator(thermal_root, ec)) {
    const std::string name = entry.path().filename().string();
    if (name.rfind("thermal_zone", 0) != 0)
      continue;
    std::ifstream type_in(entry.path() / "type");
    std::string zone_type;
    if (!std::getline(type_in, zone_type))
      continue;
    // Match Snapdragon (cpu/gpuss/tsens), Dimensity (mtktscpu/soc), and Exynos (BIG/G3D/soc).
    const bool interesting =
        zone_type.find("cpu") != std::string::npos || zone_type.find("CPU") != std::string::npos ||
        zone_type.find("gpu") != std::string::npos || zone_type.find("G3D") != std::string::npos ||
        zone_type.find("soc") != std::string::npos || zone_type.find("BIG") != std::string::npos;
    if (!interesting)
      continue;
    std::ifstream temp_in(entry.path() / "temp");
    long milli_c = 0;
    if (temp_in >> milli_c) {
      const float c = milli_c > 1000 ? static_cast<float>(milli_c) / 1000.0f
                                     : static_cast<float>(milli_c);
      if (c > 15.0f && c < 115.0f && c > best_temp) {
        best_temp = c;
      }
    }
  }
  return best_temp;
#else
  return 0.0f;
#endif
}

}  // namespace

void ApplyPerformanceThreadHints() {
#if defined(__ANDROID__) || defined(__linux__)
  // Discover big/prime CPU cluster via sysfs max clock frequencies.
  struct CoreFreq {
    int cpu;
    long max_khz;
  };
  std::vector<CoreFreq> cores;
  for (int cpu = 0; cpu < 32; ++cpu) {
    char path[128];
    std::snprintf(path, sizeof(path), "/sys/devices/system/cpu/cpu%d/cpufreq/cpuinfo_max_freq",
                  cpu);
    std::ifstream in(path);
    long khz = 0;
    if (in >> khz && khz > 0) {
      cores.push_back({cpu, khz});
    }
  }
  if (cores.size() >= 4) {
    long max_khz = 0;
    long min_khz = cores[0].max_khz;
    for (const auto& c : cores) {
      max_khz = std::max(max_khz, c.max_khz);
      min_khz = std::min(min_khz, c.max_khz);
    }
    // Pin onto non-LITTLE cores (big + prime cluster) when heterogeneous big.LITTLE is detected.
    if (max_khz > min_khz) {
      const long threshold = min_khz + ((max_khz - min_khz) / 3);
      cpu_set_t set;
      CPU_ZERO(&set);
      int pinned = 0;
      for (const auto& c : cores) {
        if (c.max_khz >= threshold) {
          CPU_SET(c.cpu, &set);
          ++pinned;
        }
      }
      if (pinned > 0) {
        sched_setaffinity(0, sizeof(set), &set);
      }
    }
  }

  const int32_t tid = static_cast<int32_t>(syscall(SYS_gettid));
  // Match ADPF target work duration to the active profile FPS (30 -> 33.3ms, 40 -> 25ms, 60 -> 16.6ms)
  // so 30 FPS / Battery profiles do not over-boost SoC voltages into thermal throttling.
  int target_fps = 30;
  if (const char* fps_env = std::getenv("AO2DC_TARGET_FPS"); fps_env && fps_env[0] != '\0') {
    const int parsed = std::atoi(fps_env);
    if (parsed >= 24 && parsed <= 120) {
      target_fps = parsed;
    }
  }
  const int64_t target_ns = 1000000000LL / static_cast<int64_t>(target_fps);
  GetAdpf().InitForThread(tid, target_ns);
#endif
}

void ReportFrameDurationNs(int64_t duration_ns) {
  if (duration_ns <= 0)
    return;
  const float ms = static_cast<float>(static_cast<double>(duration_ns) / 1e6);
  GetFrameRing().Push(ms);
  GetAdpf().Report(duration_ns);
}

PerfSnapshot CapturePerfSnapshot() {
  PerfSnapshot snap;
  GetFrameRing().Compute(snap.fps, snap.frame_time_ms, snap.low_1pct_fps, snap.total_frames);
  snap.soc_temp_c = ReadSocTemperatureC();
  return snap;
}

}  // namespace ao2dc::android
