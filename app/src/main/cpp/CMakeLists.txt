cmake_minimum_required(VERSION 3.22.1)

project("myplayer_native_modules")

# ── Security compiler flags ───────────────────────────────────────────────────
set(SECURITY_FLAGS
    "-fstack-protector-strong"
    "-D_FORTIFY_SOURCE=2"
    "-O2"
    "-fvisibility=hidden"
    "-fPIC"
)

# ── Target 1: Security & Tamper Detection (myplayer_security) ─────────────────
add_library(
    myplayer_security
    SHARED
    native-lib.cpp
)

target_compile_options(myplayer_security PRIVATE ${SECURITY_FLAGS})

target_link_options(myplayer_security PRIVATE
    "-Wl,--exclude-libs,ALL"
    "-Wl,-z,noexecstack"
    "-Wl,-z,relro"
    "-Wl,-z,now"
    "-Wl,-z,max-page-size=16384"
)

find_library(log-lib log)
target_link_libraries(myplayer_security ${log-lib})

# ── Target 2: LastWave 64-Bit DSP Audio Engine (lastwave_audio_engine) ─────────
add_library(
    lastwave_audio_engine
    SHARED
    AudioEngine.cpp
    DspProcessor.cpp
    ParametricEq.cpp
    dsd/DsdDecimator.cpp
    dsd/DsdJniBridge.cpp
)

target_compile_options(lastwave_audio_engine PRIVATE
    "-std=c++17"
    "-O3"
    "-Wall"
    "-fPIC"
)
# Note: "-ffast-math" intentionally ABSENT — the DSP engine relies on
# std::isfinite() guards and anti-denormal checks that ffast-math optimizes away.

# 16KB page alignment for Android 15/16 (from LastWave commit f7afa9b)
target_link_options(lastwave_audio_engine PRIVATE
    "-Wl,-z,max-page-size=16384"
)

target_link_libraries(
    lastwave_audio_engine
    android
    log
    m
)

# ── Target 3: 3D Sims Spatializer Stage (myplayerstage) ───────────────────────
add_library(myplayerstage SHARED
    stage/splitter.cpp
    stage/hrtf.cpp
    stage/tail.cpp
    stage/engine.cpp
    stage/stage_jni.cpp
)
set_target_properties(myplayerstage PROPERTIES CXX_STANDARD 17 CXX_STANDARD_REQUIRED ON)
target_compile_options(myplayerstage PRIVATE -O3 -ffp-contract=fast -Wall -fvisibility=hidden)
target_link_options(myplayerstage PRIVATE "-Wl,-z,max-page-size=16384")

# ── Target 4: JamesDSP EEL2 Script Engine (jamesdsp_eel2) ─────────────────────
file(GLOB_RECURSE EEL2_SOURCES CONFIGURE_DEPENDS third_party/jamesdsp_eel2/*.c)
add_library(jamesdsp_eel2 STATIC ${EEL2_SOURCES})
target_include_directories(jamesdsp_eel2 PUBLIC third_party/jamesdsp_eel2)
target_compile_definitions(jamesdsp_eel2 PUBLIC CUSTOM_CMD MOCHY_EEL_SANDBOX)
target_compile_options(jamesdsp_eel2 PRIVATE
    -std=gnu11 -O2 -w -fPIC -fvisibility=hidden
    -Wno-error=implicit-function-declaration
    -Wno-error=int-conversion
    -Wno-error=incompatible-pointer-types
    -Wno-error=implicit-int
)

# ── Target 5: Mixer DSP Engine (myplayerfx) ───────────────────────────────────
add_library(myplayerfx SHARED
    fx/engine.cpp
    fx/engine_build.cpp
    fx/model.cpp
    fx/liveprog.cpp
    fx/native_plugin.cpp
    fx/tail.cpp
    fx/fx_jni.cpp
    fx/plugins/builtin.cpp
    fx/reverb/progenitor.cpp
)
set_target_properties(myplayerfx PROPERTIES CXX_STANDARD 17 CXX_STANDARD_REQUIRED ON)
target_include_directories(myplayerfx PRIVATE fx)
target_compile_options(myplayerfx PRIVATE -O3 -ffp-contract=fast -Wall -fvisibility=hidden)
target_link_libraries(myplayerfx jamesdsp_eel2 log dl)
target_link_options(myplayerfx PRIVATE "-Wl,-z,max-page-size=16384")

# ── Target 6: Direct USB Isochronous & Exclusive AAudio Driver (myplayerusb) ──
add_library(myplayerusb SHARED
    usb/usb_io_usbfs.cpp
    usb/usb_pass.cpp
    usb/exclusive_pass.cpp
)
set_target_properties(myplayerusb PROPERTIES CXX_STANDARD 17 CXX_STANDARD_REQUIRED ON)
target_include_directories(myplayerusb PRIVATE usb)
target_compile_options(myplayerusb PRIVATE -O3 -Wall -fvisibility=hidden)
target_link_libraries(myplayerusb log dl)
target_link_options(myplayerusb PRIVATE "-Wl,-z,max-page-size=16384")
