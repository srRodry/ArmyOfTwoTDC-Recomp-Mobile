// ao2dc_jni.cpp - JNI bridge between Android tactical shell and ReXGlue v0.16.1 runtime.
//
// Connects com.ao2dc.recomp.mobile.game.NativeBridge with:
//   - Tactical Touch HUD + Gyro Aim input driver (ao2dc_touch)
//   - Live runtime option updates (SettingsRegistry)
//   - Live FPS / 1% low / frame-time / SoC thermal telemetry
//   - Audio pause/resume & clean shutdown lifecycle
//   - Rumble haptics callback to Android VibratorManager
//   - POSIX signal crash recorder (<REX_APP_DIR>/logs/last_crash.txt)

#include "ao2dc_android.h"

#include <atomic>
#include <chrono>
#include <csignal>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <filesystem>
#include <mutex>
#include <string>

#include <rex/app/title_app.h>
#include <rex/gpu/graphics_system.h>
#include <rex/kernel/title_runtime.h>
#include <rex/settings_registry.h>

#include "../ao2dc_settings.h"
#include "../save_store.h"

#if defined(__ANDROID__)
#include <android/log.h>
#include <fcntl.h>
#include <jni.h>
#include <unistd.h>
#endif

namespace ao2dc::android {

namespace {

std::atomic<rex::app::TitleApp*> g_app{nullptr};
std::atomic<rex::kernel::TitleRuntime*> g_title{nullptr};
std::atomic<bool> g_title_loaded{false};

#if defined(__ANDROID__)
JavaVM* g_jvm = nullptr;
std::mutex g_callback_mu;
jobject g_activity_ref = nullptr;
jmethodID g_rumble_method = nullptr;
jmethodID g_error_method = nullptr;

char g_crash_log_path[512] = {};
struct sigaction g_prev_sigsegv{};
struct sigaction g_prev_sigabrt{};
struct sigaction g_prev_sigbus{};
struct sigaction g_prev_sigill{};

void CrashSignalHandler(int sig, siginfo_t* info, void* ucontext) {
  if (g_crash_log_path[0] != '\0') {
    const int fd = ::open(g_crash_log_path, O_WRONLY | O_CREAT | O_TRUNC, 0644);
    if (fd >= 0) {
      char buf[256];
      const int n = std::snprintf(
          buf, sizeof(buf),
          "AO2DC Recomp Mobile Native Crash\nsignal=%d\ncode=%d\nfault_addr=%p\n",
          sig, info ? info->si_code : 0, info ? info->si_addr : nullptr);
      if (n > 0) {
        (void)::write(fd, buf, static_cast<size_t>(n));
      }
      ::close(fd);
    }
  }
  struct sigaction* prev = nullptr;
  switch (sig) {
    case SIGSEGV: prev = &g_prev_sigsegv; break;
    case SIGABRT: prev = &g_prev_sigabrt; break;
    case SIGBUS:  prev = &g_prev_sigbus;  break;
    case SIGILL:  prev = &g_prev_sigill;  break;
    default: break;
  }
  if (prev && (prev->sa_flags & SA_SIGINFO) && prev->sa_sigaction) {
    prev->sa_sigaction(sig, info, ucontext);
  } else if (prev && prev->sa_handler && prev->sa_handler != SIG_DFL &&
             prev->sa_handler != SIG_IGN) {
    prev->sa_handler(sig);
  } else {
    signal(sig, SIG_DFL);
    raise(sig);
  }
}

void InstallCrashSignalHandlers() {
  if (const char* app_dir = std::getenv("REX_APP_DIR"); app_dir != nullptr && app_dir[0] != '\0') {
    std::error_code ec;
    std::filesystem::create_directories(std::filesystem::path(app_dir) / "logs", ec);
    std::snprintf(g_crash_log_path, sizeof(g_crash_log_path), "%s/logs/last_crash.txt", app_dir);
  }
  struct sigaction sa{};
  sa.sa_sigaction = &CrashSignalHandler;
  sa.sa_flags = SA_SIGINFO | SA_RESETHAND;
  sigemptyset(&sa.sa_mask);
  sigaction(SIGSEGV, &sa, &g_prev_sigsegv);
  sigaction(SIGABRT, &sa, &g_prev_sigabrt);
  sigaction(SIGBUS, &sa, &g_prev_sigbus);
  sigaction(SIGILL, &sa, &g_prev_sigill);
}
#endif

}  // namespace

void OnNativeRuntimeInit(rex::app::TitleApp* app) {
  g_app.store(app, std::memory_order_release);
#if defined(__ANDROID__)
  InstallCrashSignalHandlers();
  __android_log_print(ANDROID_LOG_INFO, "AO2DC-Native",
                      "Ao2dcApp initialized on ReXGlue v0.16.1 (arm64-v8a Vulkan)");
#endif
}

void OnTitleLaunched(rex::kernel::TitleRuntime* title) {
  g_title.store(title, std::memory_order_release);
  g_title_loaded.store(true, std::memory_order_release);
#if defined(__ANDROID__)
  __android_log_print(ANDROID_LOG_INFO, "AO2DC-Native",
                      "Title launched: ID=0x%08X", title ? title->GetTitleID() : 0u);
#endif
}

void OnNativeRuntimeShutdown() {
  g_title_loaded.store(false, std::memory_order_release);
  g_title.store(nullptr, std::memory_order_release);
  g_app.store(nullptr, std::memory_order_release);
}

void NotifyAndroidRumble(uint16_t left_motor, uint16_t right_motor) {
#if defined(__ANDROID__)
  if (!g_jvm)
    return;
  std::lock_guard<std::mutex> lk(g_callback_mu);
  if (!g_activity_ref || !g_rumble_method)
    return;
  JNIEnv* env = nullptr;
  bool detach = false;
  if (g_jvm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) == JNI_EDETACHED) {
    if (g_jvm->AttachCurrentThread(&env, nullptr) != JNI_OK)
      return;
    detach = true;
  }
  if (env) {
    env->CallVoidMethod(g_activity_ref, g_rumble_method, static_cast<jint>(left_motor),
                        static_cast<jint>(right_motor));
    if (env->ExceptionCheck()) {
      env->ExceptionClear();
    }
  }
  if (detach) {
    g_jvm->DetachCurrentThread();
  }
#else
  (void)left_motor;
  (void)right_motor;
#endif
}

}  // namespace ao2dc::android

#if defined(__ANDROID__)
extern "C" {

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
  ao2dc::android::g_jvm = vm;
  return JNI_VERSION_1_6;
}

JNIEXPORT void JNICALL
Java_com_ao2dc_recomp_mobile_game_NativeBridge_nativeRegisterCallbacks(JNIEnv* env, jclass,
                                                                       jobject activity) {
  std::lock_guard<std::mutex> lk(ao2dc::android::g_callback_mu);
  if (ao2dc::android::g_activity_ref) {
    env->DeleteGlobalRef(ao2dc::android::g_activity_ref);
    ao2dc::android::g_activity_ref = nullptr;
  }
  ao2dc::android::g_rumble_method = nullptr;
  ao2dc::android::g_error_method = nullptr;
  if (activity) {
    ao2dc::android::g_activity_ref = env->NewGlobalRef(activity);
    jclass cls = env->GetObjectClass(activity);
    ao2dc::android::g_rumble_method = env->GetMethodID(cls, "onNativeRumble", "(II)V");
    if (env->ExceptionCheck()) {
      env->ExceptionClear();
      ao2dc::android::g_rumble_method = nullptr;
    }
    ao2dc::android::g_error_method =
        env->GetMethodID(cls, "onNativeFatalError", "(Ljava/lang/String;)V");
    if (env->ExceptionCheck()) {
      env->ExceptionClear();
      ao2dc::android::g_error_method = nullptr;
    }
    env->DeleteLocalRef(cls);
  }
}

JNIEXPORT void JNICALL
Java_com_ao2dc_recomp_mobile_game_NativeBridge_nativeSetTouchState(JNIEnv*, jclass, jint buttons,
                                                                   jint lt, jint rt, jint lx,
                                                                   jint ly, jint rx, jint ry) {
  ao2dc::android::TouchPadInputState st;
  st.buttons = static_cast<uint16_t>(buttons & 0xFFFF);
  st.left_trigger = static_cast<uint8_t>(lt < 0 ? 0 : (lt > 255 ? 255 : lt));
  st.right_trigger = static_cast<uint8_t>(rt < 0 ? 0 : (rt > 255 ? 255 : rt));
  st.thumb_lx = static_cast<int16_t>(lx < -32768 ? -32768 : (lx > 32767 ? 32767 : lx));
  st.thumb_ly = static_cast<int16_t>(ly < -32768 ? -32768 : (ly > 32767 ? 32767 : ly));
  st.thumb_rx = static_cast<int16_t>(rx < -32768 ? -32768 : (rx > 32767 ? 32767 : rx));
  st.thumb_ry = static_cast<int16_t>(ry < -32768 ? -32768 : (ry > 32767 ? 32767 : ry));
  ao2dc::android::UpdateTouchState(st);
}

JNIEXPORT void JNICALL
Java_com_ao2dc_recomp_mobile_game_NativeBridge_nativeSetGyroDelta(JNIEnv*, jclass, jint gx,
                                                                  jint gy) {
  const int16_t cx = static_cast<int16_t>(gx < -32768 ? -32768 : (gx > 32767 ? 32767 : gx));
  const int16_t cy = static_cast<int16_t>(gy < -32768 ? -32768 : (gy > 32767 ? 32767 : gy));
  ao2dc::android::UpdateGyroDelta(cx, cy);
}

JNIEXPORT void JNICALL
Java_com_ao2dc_recomp_mobile_game_NativeBridge_nativeSetAudioPaused(JNIEnv*, jclass,
                                                                    jboolean paused) {
  if (auto* rt = ao2dc::android::g_title.load(std::memory_order_acquire)) {
    rt->SetAudioPaused(paused == JNI_TRUE);
  }
}

JNIEXPORT void JNICALL
Java_com_ao2dc_recomp_mobile_game_NativeBridge_nativeRequestShutdown(JNIEnv*, jclass) {
  if (auto* app = ao2dc::android::g_app.load(std::memory_order_acquire)) {
    app->RequestShutdown();
  }
}

JNIEXPORT jboolean JNICALL
Java_com_ao2dc_recomp_mobile_game_NativeBridge_nativeSetRuntimeOption(JNIEnv* env, jclass,
                                                                      jstring jkey,
                                                                      jstring jval) {
  if (!jkey || !jval)
    return JNI_FALSE;
  const char* key = env->GetStringUTFChars(jkey, nullptr);
  const char* val = env->GetStringUTFChars(jval, nullptr);
  bool ok = false;
  if (key && val) {
    if (auto* reg = REX_INTERFACE(rex::ISettingsRegistry)) {
      if (auto setting = reg->Find(key); setting && *setting) {
        ok = static_cast<bool>((*setting)->SetText(rex::SettingLayer::kRuntime, val));
      }
    }
  }
  if (key)
    env->ReleaseStringUTFChars(jkey, key);
  if (val)
    env->ReleaseStringUTFChars(jval, val);
  return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_ao2dc_recomp_mobile_game_NativeBridge_nativeGetPerfTelemetry(JNIEnv* env, jclass,
                                                                      jfloatArray out_arr) {
  if (!out_arr || env->GetArrayLength(out_arr) < 6)
    return;
  ao2dc::android::PerfSnapshot snap = ao2dc::android::CapturePerfSnapshot();
  if (auto* gfx = REX_GRAPHICS()) {
    const auto stats = gfx->GetFrameStats();
    if (stats.fps > 0.0) {
      snap.fps = static_cast<float>(stats.fps);
      snap.frame_time_ms = static_cast<float>(stats.frame_time_ms);
      snap.total_frames = stats.frame_count;
      if (snap.low_1pct_fps <= 0.0f) {
        snap.low_1pct_fps = snap.fps;
      }
    }
  }
  snap.title_loaded = ao2dc::android::g_title_loaded.load(std::memory_order_acquire);
  jfloat values[6] = {
      snap.fps,
      snap.frame_time_ms,
      snap.low_1pct_fps,
      snap.soc_temp_c,
      static_cast<jfloat>(snap.total_frames),
      snap.title_loaded ? 1.0f : 0.0f,
  };
  env->SetFloatArrayRegion(out_arr, 0, 6, values);
}

JNIEXPORT jboolean JNICALL
Java_com_ao2dc_recomp_mobile_game_NativeBridge_nativeQueueSaveBackup(JNIEnv*, jclass) {
  const char* app_dir = std::getenv("REX_APP_DIR");
  if (!app_dir || app_dir[0] == '\0')
    return JNI_FALSE;
  ao2dc::saves::Context ctx;
  ctx.user_root = std::filesystem::path(app_dir) / "user";
  ctx.backups_root = ao2dc::saves::DefaultBackupsRoot();
  ctx.build = "AO2DC Recomp Mobile (ReXGlue 0.16.1)";
  const auto res = ao2dc::saves::QueueBackup(ctx);
  return res.ok ? JNI_TRUE : JNI_FALSE;
}

}  // extern "C"
#endif
