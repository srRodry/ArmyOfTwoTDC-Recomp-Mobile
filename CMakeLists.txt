# Army of Two: The Devil's Cartel - ReXGlue v0.16.1 Static Recompilation (Desktop & Android Mobile)
cmake_minimum_required(VERSION 3.25)
project(ao2dc LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 23)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

option(AO2DC_TESTS_ONLY "Build only standalone host unit tests (no Xbox 360 dump required)" OFF)
option(AO2DC_BUILD_TESTS "Build standalone C++ unit tests alongside the game" OFF)
if(ANDROID OR NOT WIN32)
    option(AO2DC_MOBILE_SLIM_HOOKS "Use slim production-only AO4.Main hook set (no x64/Win32 diag probes)" ON)
else()
    option(AO2DC_MOBILE_SLIM_HOOKS "Use slim production-only AO4.Main hook set (no x64/Win32 diag probes)" OFF)
endif()

# Standalone host unit tests (cross-platform: Linux, macOS, Windows)
if(AO2DC_TESTS_ONLY OR AO2DC_BUILD_TESTS)
    include(CTest)
    add_executable(ao2dc_save_store_test
        src/save_store.cpp
        tests/save_store_test.cpp
    )
    target_include_directories(ao2dc_save_store_test PRIVATE
        "${CMAKE_CURRENT_SOURCE_DIR}/src"
    )
    if(WIN32)
        target_link_libraries(ao2dc_save_store_test PRIVATE bcrypt)
    endif()
    add_test(NAME ao2dc_save_store_test COMMAND ao2dc_save_store_test)
    if(AO2DC_TESTS_ONLY)
        return()
    endif()
endif()

# Verify user-supplied game assets (repository contains zero copyrighted Xbox 360 binaries)
if(NOT EXISTS "${CMAKE_CURRENT_SOURCE_DIR}/assets/default.xex")
    message(FATAL_ERROR
        "assets/default.xex not found.\n"
        "Dump your Xbox 360 disc (or extract your legally owned ISO) and copy the extracted "
        "files into assets/, so that default.xex is at assets/default.xex. See BUILDING.md.")
endif()

# Title Update 1 (required): exact Xbox 360 package copied from the console.
set(AO2DC_TU1_SHA256 "12a417208649711a53687ea33be0049409b965cae7cd82d9406ed2bd536f5675")
file(GLOB AO2DC_TU_FILES LIST_DIRECTORIES false "${CMAKE_CURRENT_SOURCE_DIR}/title_update/*")
list(FILTER AO2DC_TU_FILES EXCLUDE REGEX "\\.(md|txt)$")
list(LENGTH AO2DC_TU_FILES AO2DC_TU_COUNT)
if(AO2DC_TU_COUNT GREATER 1)
    message(FATAL_ERROR "title_update/ must hold exactly one title update package, found: ${AO2DC_TU_FILES}")
elseif(AO2DC_TU_COUNT EQUAL 1)
    file(SHA256 "${AO2DC_TU_FILES}" AO2DC_TU_HASH)
    if(NOT AO2DC_TU_HASH STREQUAL AO2DC_TU1_SHA256)
        message(FATAL_ERROR
            "Unsupported title update ${AO2DC_TU_FILES} (SHA-256 ${AO2DC_TU_HASH}).\n"
            "Only Title Update 1 (0.0.1.11, SHA-256 ${AO2DC_TU1_SHA256}) is supported.")
    endif()
    set(AO2DC_TITLE_UPDATE_PACKAGE "${AO2DC_TU_FILES}")
    if(AO2DC_MOBILE_SLIM_HOOKS)
        set(AO2DC_MAIN_HINTS "${CMAKE_CURRENT_SOURCE_DIR}/config/ao4_main_functions_tu1_mobile.toml")
        message(STATUS "AO2DC hooks: TU1 slim production profile (mobile/POSIX)")
    else()
        set(AO2DC_MAIN_HINTS "${CMAKE_CURRENT_SOURCE_DIR}/config/ao4_main_functions_tu1.toml")
        message(STATUS "AO2DC hooks: TU1 full profile")
    endif()
    set_property(DIRECTORY PROPERTY RULE_LAUNCH_CUSTOM
        "\"${CMAKE_COMMAND}\" -E env \"REX_UPDATE_DATA_ROOT=${AO2DC_TITLE_UPDATE_PACKAGE}\"")
    message(STATUS "Title Update 1: ${AO2DC_TITLE_UPDATE_PACKAGE}")
else()
    message(FATAL_ERROR
        "Title Update 1 is required but title_update/ is empty. Copy "
        "TU_12K22DB_000001C000000.000000000008B (SHA-256 ${AO2DC_TU1_SHA256}) into title_update/. "
        "See BUILDING.md.")
endif()
configure_file("${AO2DC_MAIN_HINTS}" "${CMAKE_CURRENT_SOURCE_DIR}/config/ao4_main_functions_active.toml" COPYONLY)

# ReXGlue SDK v0.16.1 (in-tree source or pre-installed package)
if(NOT DEFINED REXSDK_DIR AND EXISTS "${CMAKE_CURRENT_SOURCE_DIR}/thirdparty/rexglue-sdk/CMakeLists.txt")
    set(REXSDK_DIR "${CMAKE_CURRENT_SOURCE_DIR}/thirdparty/rexglue-sdk" CACHE PATH "Path to ReXGlue SDK v0.16.1")
endif()

set(REXGLUE_ENABLE_TRACY OFF CACHE BOOL "" FORCE)
if(ANDROID)
    set(REXGLUE_BUILD_TESTS OFF CACHE BOOL "" FORCE)
endif()

if(REXSDK_DIR AND EXISTS "${REXSDK_DIR}/CMakeLists.txt")
    include(cmake/apply_sdk_patches.cmake)
    add_subdirectory("${REXSDK_DIR}" rexglue-sdk)
else()
    find_package(rexglue 0.16.1 REQUIRED CONFIG)
endif()

rexglue_project(ao2dc OUTPUT_DIR generated/default)

# Optional Android AdrenoTools custom Vulkan driver loader (Turnip support for Qualcomm Adreno 6xx/7xx)
set(AO2DC_ADRENOTOOLS_DIR "${CMAKE_CURRENT_SOURCE_DIR}/thirdparty/libadrenotools"
    CACHE PATH "Optional path to byLaws/libadrenotools for custom Turnip Vulkan drivers on Android")
set(AO2DC_HAS_ADRENOTOOLS FALSE)
if(ANDROID AND EXISTS "${AO2DC_ADRENOTOOLS_DIR}/CMakeLists.txt")
    add_subdirectory("${AO2DC_ADRENOTOOLS_DIR}" libadrenotools EXCLUDE_FROM_ALL)
    if(TARGET adrenotools)
        set(AO2DC_HAS_ADRENOTOOLS TRUE)
        message(STATUS "Android AdrenoTools enabled: custom Turnip driver loading available")
    endif()
endif()

# Core host sources
set(AO2DC_HOST_SOURCES
    src/launcher_hook.cpp
    src/save_store.cpp
)
if(ANDROID)
    list(APPEND AO2DC_HOST_SOURCES
        src/android/ao2dc_touch_driver.cpp
        src/android/ao2dc_perf_affinity.cpp
        src/android/ao2dc_jni.cpp
    )
endif()

# OBJECT library preserves REX_EXPORT symbols across the linker
add_library(ao2dc_common OBJECT ${AO2DC_HOST_SOURCES})
rexglue_setup_host_library(ao2dc_common)
if(ANDROID)
    target_compile_definitions(ao2dc_common PRIVATE AO2DC_ANDROID_MOBILE=1)
endif()

if(ANDROID)
    # On Android, SDLActivity loads libao2dc.so directly and enters SDL_main (defined by REX_TITLE_APP)
    add_library(ao2dc SHARED src/main.cpp)
    target_link_libraries(ao2dc PRIVATE ao2dc_common log android)
    if(AO2DC_HAS_ADRENOTOOLS)
        target_link_libraries(ao2dc PRIVATE $<LINK_LIBRARY:WHOLE_ARCHIVE,adrenotools>)
        foreach(_adreno_hook main_hook file_redirect_hook)
            if(TARGET ${_adreno_hook})
                add_dependencies(ao2dc ${_adreno_hook})
            endif()
        endforeach()
    endif()
    set_target_properties(ao2dc PROPERTIES OUTPUT_NAME "ao2dc")
elseif(WIN32)
    enable_language(RC)
    add_executable(ao2dc WIN32 src/main.cpp resources/ao2dc.rc)
    set_source_files_properties(resources/ao2dc.rc PROPERTIES
        OBJECT_DEPENDS "${CMAKE_CURRENT_SOURCE_DIR}/resources/ao2dc.ico")
    target_link_libraries(ao2dc PRIVATE ao2dc_common bcrypt)
    set_target_properties(ao2dc PROPERTIES OUTPUT_NAME "ArmyOfTwoTDC X360 Recomp")
else()
    add_executable(ao2dc src/main.cpp)
    target_link_libraries(ao2dc PRIVATE ao2dc_common)
    set_target_properties(ao2dc PROPERTIES OUTPUT_NAME "ao2dc")
endif()

rexglue_setup_target(ao2dc)

# Hooks compiled into the AO4.Main guest DLL module target
if(TARGET ao2dc_AO4_Main)
    target_compile_definitions(ao2dc_AO4_Main PRIVATE AO2DC_TITLE_UPDATE=1)
    set(AO2DC_MAIN_HOOK_SOURCES
        src/main_hooks/task_wait_hook.cpp
        src/main_hooks/frame_rate_hook.cpp
        src/main_hooks/stale_bind_guard.cpp
        src/main_hooks/emitter_buffer_guard.cpp
        src/main_hooks/customize_slot_guard.cpp
    )
    if(AO2DC_MOBILE_SLIM_HOOKS OR NOT WIN32)
        list(APPEND AO2DC_MAIN_HOOK_SOURCES src/main_hooks/mobile_diag_stubs.cpp)
    else()
        list(APPEND AO2DC_MAIN_HOOK_SOURCES
            src/main_hooks/stack_sampler.cpp
            src/main_hooks/xas_check_hook.cpp
            src/main_hooks/filter_recorder.cpp
            src/main_hooks/mix_writer_probe.cpp
            src/main_hooks/centre_recorder.cpp
            src/main_hooks/ping_capture.cpp
            src/main_hooks/fs_device_diag.cpp
        )
    endif()
    target_sources(ao2dc_AO4_Main PRIVATE ${AO2DC_MAIN_HOOK_SOURCES})
endif()

# Generated *_register.cpp files contain 100k+ sequential SetFunction() calls inside one startup
# function; -O3 triggers quadratic LLVM register-allocation/GVN compile times with zero FPS gain.
file(GLOB _ao2dc_register_srcs "${CMAKE_CURRENT_SOURCE_DIR}/generated/*/*_register.cpp")
if(_ao2dc_register_srcs)
    set_source_files_properties(${_ao2dc_register_srcs} PROPERTIES
        COMPILE_OPTIONS "-O0"
        SKIP_PRECOMPILE_HEADERS ON)
endif()
