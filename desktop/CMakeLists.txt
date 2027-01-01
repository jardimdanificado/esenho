cmake_minimum_required(VERSION 3.22)
project(esenho_desktop C)
find_package(JNI REQUIRED)
set(CMAKE_C_STANDARD 11)
set(REPO ${CMAKE_CURRENT_SOURCE_DIR}/..)
set(ANDROID_CPP ${REPO}/android/app/src/main/cpp)
file(READ ${ANDROID_CPP}/esenho_jni.c JNI_SOURCE)
string(REPLACE "#include <android/bitmap.h>" "#include \"bitmap_compat.h\"" JNI_SOURCE "${JNI_SOURCE}")
string(REPLACE "#include <android/log.h>" "" JNI_SOURCE "${JNI_SOURCE}")
file(WRITE ${CMAKE_CURRENT_BINARY_DIR}/esenho_jni.c "${JNI_SOURCE}")
option(ESENHO_BUILTIN_PLUGINS "Compile built-in C brushes and filters" ON)
option(ESENHO_WASM3 "Enable embedded wasm3 runtime for WASM brushes and filters" ON)
if(ESENHO_BUILTIN_PLUGINS)
    file(GLOB BRUSHES CONFIGURE_DEPENDS ${ANDROID_CPP}/gen/brushes/*.c)
    file(GLOB FILTERS CONFIGURE_DEPENDS ${ANDROID_CPP}/gen/filters/*.c)
    set(PLUGIN_SOURCES ${ANDROID_CPP}/gen/esenho_plugins_registry.c ${BRUSHES} ${FILTERS})
else()
    set(PLUGIN_SOURCES ${ANDROID_CPP}/esenho_empty_registry.c)
endif()
add_library(esenho_core SHARED ${CMAKE_CURRENT_BINARY_DIR}/esenho_jni.c ${ANDROID_CPP}/esenho_wasm_plugin.c ${PLUGIN_SOURCES} ${REPO}/src/quadro.c)
target_compile_definitions(esenho_core PRIVATE ESENHO_NATIVE_MATERIALS ESENHO_EXTERNAL_PARAMETRIC)
if(NOT ESENHO_BUILTIN_PLUGINS)
    target_compile_definitions(esenho_core PRIVATE ESENHO_NO_BUILTIN_PLUGINS)
endif()
if(ESENHO_WASM3)
    set(WASM3_DIR ${ANDROID_CPP}/vendor/wasm3/source)
    add_library(esenho_wasm3 STATIC
        ${WASM3_DIR}/m3_bind.c
        ${WASM3_DIR}/m3_code.c
        ${WASM3_DIR}/m3_compile.c
        ${WASM3_DIR}/m3_core.c
        ${WASM3_DIR}/m3_deterministic.c
        ${WASM3_DIR}/m3_env.c
        ${WASM3_DIR}/m3_exec.c
        ${WASM3_DIR}/m3_function.c
        ${WASM3_DIR}/m3_info.c
        ${WASM3_DIR}/m3_module.c
        ${WASM3_DIR}/m3_parse.c
        ${WASM3_DIR}/m3_snapshot.c
        ${WASM3_DIR}/m3_validate.c
        ${WASM3_DIR}/m3_xxh64.c
    )
    set_target_properties(esenho_wasm3 PROPERTIES POSITION_INDEPENDENT_CODE ON)
    target_include_directories(esenho_wasm3 PUBLIC ${WASM3_DIR})
    target_compile_definitions(esenho_wasm3 PRIVATE d_m3HasFloat=1)
    target_compile_options(esenho_wasm3 PRIVATE -O3 -fno-math-errno -w)
    target_compile_definitions(esenho_core PRIVATE ESENHO_WASM3=1)
    target_include_directories(esenho_core PRIVATE ${WASM3_DIR})
    target_link_libraries(esenho_core esenho_wasm3)
endif()
target_include_directories(esenho_core PRIVATE ${JNI_INCLUDE_DIRS} native ${ANDROID_CPP} ${ANDROID_CPP}/gen ${REPO}/src/include ${REPO}/src/plugins ${REPO}/src/plugins/brushes)
target_compile_options(esenho_core PRIVATE -O3 -w)
# GCC's -O3 vectorises the brush row loops badly: measured 4-33% fewer cycles
# for src/quadro.c at -O2 (circle h55 1/0.75, h100 1/0.92, square 1/0.96). The
# rest of the core keeps -O3. Clang, used by the Android NDK, is neutral here,
# so this only touches the desktop compiler.
set_source_files_properties(${REPO}/src/quadro.c PROPERTIES COMPILE_OPTIONS "-O2")
target_link_libraries(esenho_core m)
add_executable(test_native_studio EXCLUDE_FROM_ALL ${REPO}/tests/test_native_studio.c)
target_include_directories(test_native_studio PRIVATE ${ANDROID_CPP}/gen ${REPO}/src/include)
target_compile_options(test_native_studio PRIVATE -UNDEBUG)
target_link_libraries(test_native_studio esenho_core m)
add_executable(test_stroke_replay EXCLUDE_FROM_ALL ${REPO}/tests/test_stroke_replay.c)
target_include_directories(test_stroke_replay PRIVATE ${JNI_INCLUDE_DIRS} ${ANDROID_CPP} ${ANDROID_CPP}/gen ${REPO}/src/include)
target_compile_options(test_stroke_replay PRIVATE -UNDEBUG)
target_link_libraries(test_stroke_replay esenho_core m)
set(QJS ${ANDROID_CPP}/vendor/quickjs)
add_library(esenho_script SHARED ${ANDROID_CPP}/esenho_script_jni.c ${QJS}/quickjs.c ${QJS}/dtoa.c ${QJS}/libregexp.c ${QJS}/libunicode.c ${QJS}/cutils.c)
target_include_directories(esenho_script PRIVATE ${JNI_INCLUDE_DIRS} ${QJS})
target_compile_definitions(esenho_script PRIVATE _GNU_SOURCE CONFIG_VERSION="2026-06-04")
target_compile_options(esenho_script PRIVATE -O2)
target_link_libraries(esenho_script m)
target_sources(esenho_core PRIVATE ${ANDROID_CPP}/esenho_js_brush.c)
target_link_libraries(esenho_core esenho_script)
set_target_properties(esenho_core PROPERTIES BUILD_RPATH_USE_ORIGIN TRUE)
# Optional hardware valuators: AWT itself exposes only mouse coordinates.
find_package(X11)
if(X11_FOUND AND X11_Xi_FOUND)
    find_package(Threads REQUIRED)
    add_library(esenho_input SHARED native/tablet_input.c)
    target_include_directories(esenho_input PRIVATE ${JNI_INCLUDE_DIRS} ${X11_INCLUDE_DIR})
    target_link_libraries(esenho_input ${X11_LIBRARIES} ${X11_Xi_LIB} Threads::Threads m)
endif()
