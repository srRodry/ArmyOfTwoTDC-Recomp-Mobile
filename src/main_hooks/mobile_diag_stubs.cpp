// mobile_diag_stubs.cpp - zero-overhead no-op stubs for Windows-only x64 audio/FS debug probes.
//
// Keeps full link compatibility when codegen runs against config/ao4_main_functions_tu1.toml on
// Android/Linux/macOS without compiling x86/Win32 SEH/VEH diagnostic probes into hot game paths.
// Production mobile builds use config/ao4_main_functions_tu1_mobile.toml which omits these probe
// call sites completely for maximum ARM64 FPS.

#include "ao2dc_pch.h"

#if !defined(_WIN32)

// xas_check_hook stubs
void Ao2dcXasBlockStart(PPCRegister&, PPCRegister&) {}
void Ao2dcXasBlockEnd() {}

// filter_recorder stubs
void Ao2dcFilterEntry(PPCRegister&, PPCRegister&, PPCRegister&) {}
void Ao2dcFilterExit(PPCRegister&) {}

// centre_recorder stubs
void Ao2dcCentreStart(PPCRegister&, PPCRegister&, PPCRegister&) {}
void Ao2dcCentreEnd(PPCRegister&) {}
void Ao2dcCentreMixEntry(PPCRegister&, PPCRegister&, PPCRegister&, PPCRegister&) {}
void Ao2dcCentreMixExit() {}
void Ao2dcCentreFallbackBefore(PPCRegister&) {}
void Ao2dcCentreFallbackAfter(PPCRegister&) {}
void Ao2dcCentreNodeOut(PPCRegister&, PPCRegister&) {}

// mix_writer_probe stubs
void Ao2dcCreateWatchInit(PPCRegister&, PPCRegister&) {}
void Ao2dcGainInitWatch(PPCRegister&, PPCRegister&) {}
void Ao2dcParamSet(PPCRegister&, PPCRegister&, PPCRegister&) {}
void Ao2dcStagingWatch(PPCRegister&, PPCRegister&) {}
void Ao2dcGainCalc(PPCRegister&, PPCRegister&, PPCRegister&) {}
void Ao2dcStageSet(PPCRegister&, PPCRegister&) {}
void Ao2dcXasEntry(PPCRegister&, PPCRegister&) {}
void Ao2dcXasExit() {}
void Ao2dcEntryGainWatch(PPCRegister&, PPCRegister&) {}
void Ao2dcPreClip(PPCRegister&, PPCRegister&) {}
void Ao2dcSndStarve(PPCRegister&) {}
void Ao2dcSndFormat(PPCRegister&, PPCRegister&) {}
void Ao2dcSndOk(PPCRegister&) {}

// ping_capture stubs
void Ao2dcPingAudioSys(PPCRegister&) {}
void Ao2dcPingZoomA(PPCRegister&) {}
void Ao2dcPingZoomB(PPCRegister&) {}
void Ao2dcPingFoley(PPCRegister&, PPCRegister&) {}
void Ao2dcPingEmitter(PPCRegister&, PPCRegister&) {}

// fs_device_diag stubs
bool Ao2dcTestNullFsDevice(PPCRegister&) { return false; }
bool Ao2dcSkipNullFsDevice(PPCRegister&) { return false; }
void Ao2dcLogFsRequest(PPCRegister&, PPCRegister&) {}
void Ao2dcLogFsJob(PPCRegister&, PPCRegister&) {}
void Ao2dcLogFsCopy(PPCRegister&, PPCRegister&, PPCRegister&) {}
void Ao2dcLogFsSource(PPCRegister&, PPCRegister&) {}
void Ao2dcLogAudioMsg(PPCRegister&, PPCRegister&) {}
void Ao2dcTrackAudioMsg(PPCRegister&, PPCRegister&) {}
void Ao2dcLogQueueAlloc(PPCRegister&, PPCRegister&) {}
void Ao2dcLogQueueAlloc8(PPCRegister&, PPCRegister&) {}
void Ao2dcLogParamCopy(PPCRegister&, PPCRegister&, PPCRegister&) {}
void Ao2dcLogListClear(PPCRegister&) {}
void Ao2dcLogListClearB(PPCRegister&) {}
void Ao2dcLogStrPropSet(PPCRegister&, PPCRegister&, PPCRegister&) {}
void Ao2dcLogEmitterBuf(PPCRegister&, PPCRegister&) {}
void Ao2dcTrackedFree(PPCRegister&) {}

#endif
