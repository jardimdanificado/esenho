cmake_minimum_required(VERSION 3.22.1)
project("esenho_core")

set(CMAKE_C_STANDARD 11)

# Optional ccache: speeds up native rebuilds when available, no-op otherwise.
find_program(ESENHO_CCACHE ccache)
if(ESENHO_CCACHE AND NOT CMAKE_C_COMPILER_LAUNCHER)
    set(CMAKE_C_COMPILER_LAUNCHER "${ESENHO_CCACHE}")
    set(CMAKE_CXX_COMPILER_LAUNCHER "${ESENHO_CCACHE}")
    message(STATUS "esenho: using ccache at ${ESENHO_CCACHE}")
endif()

# Independent JS runtime for the native editor. No WebView or browser assets.
add_library(esenho_script SHARED
    esenho_script_jni.c
    vendor/quickjs/quickjs.c
    vendor/quickjs/dtoa.c
    vendor/quickjs/libregexp.c
    vendor/quickjs/libunicode.c
    vendor/quickjs/cutils.c
)
target_include_directories(esenho_script PRIVATE vendor/quickjs)
target_compile_definitions(esenho_script PRIVATE _GNU_SOURCE CONFIG_VERSION="2026-06-04")
target_compile_options(esenho_script PRIVATE -O2 -fno-math-errno $<$<NOT:$<CONFIG:Debug>>:-DNDEBUG>)
target_link_libraries(esenho_script m)

# Include directories
include_directories(
    ${CMAKE_CURRENT_SOURCE_DIR}
    ${CMAKE_CURRENT_SOURCE_DIR}/gen
    ${CMAKE_CURRENT_SOURCE_DIR}/../../../../../src/include
    ${CMAKE_CURRENT_SOURCE_DIR}/../../../../../src/plugins
    ${CMAKE_CURRENT_SOURCE_DIR}/../../../../../src/plugins/brushes
)

option(ESENHO_BUILTIN_PLUGINS "Compile built-in C brushes and filters" ON)
option(ESENHO_WASM3 "Enable embedded wasm3 runtime for WASM brushes and filters" ON)

# Source files
if(ESENHO_BUILTIN_PLUGINS)
    file(GLOB BRUSH_SOURCES CONFIGURE_DEPENDS ${CMAKE_CURRENT_SOURCE_DIR}/gen/brushes/*.c)
    file(GLOB FILTER_SOURCES CONFIGURE_DEPENDS ${CMAKE_CURRENT_SOURCE_DIR}/gen/filters/*.c)
    set(PLUGIN_SOURCES
        ${CMAKE_CURRENT_SOURCE_DIR}/gen/esenho_plugins_registry.c
        ${BRUSH_SOURCES}
        ${FILTER_SOURCES}
    )
else()
    set(PLUGIN_SOURCES
        ${CMAKE_CURRENT_SOURCE_DIR}/esenho_empty_registry.c
    )
endif()

set(CORE_SOURCES
    ${CMAKE_CURRENT_SOURCE_DIR}/esenho_jni.c
    ${CMAKE_CURRENT_SOURCE_DIR}/esenho_js_brush.c
    ${CMAKE_CURRENT_SOURCE_DIR}/esenho_wasm_plugin.c
    ${PLUGIN_SOURCES}
    ${CMAKE_CURRENT_SOURCE_DIR}/../../../../../src/quadro.c
)

add_library(esenho_core SHARED
    ${CORE_SOURCES}
)
target_compile_definitions(esenho_core PRIVATE ESENHO_NATIVE_MATERIALS ESENHO_EXTERNAL_PARAMETRIC)
if(NOT ESENHO_BUILTIN_PLUGINS)
    target_compile_definitions(esenho_core PRIVATE ESENHO_NO_BUILTIN_PLUGINS)
endif()
if(ESENHO_WASM3)
    set(WASM3_DIR ${CMAKE_CURRENT_SOURCE_DIR}/vendor/wasm3/source)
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
    if(ANDROID_ABI STREQUAL "armeabi-v7a")
        # NDK 26 LLVM 17 crashes on musttail for wasm3's indirect op dispatch on ARM32.
        target_compile_definitions(esenho_wasm3 PRIVATE M3_HAS_TAIL_CALL=0)
    endif()
    target_compile_options(esenho_wasm3 PRIVATE -O3 -fno-math-errno -w)
    target_compile_definitions(esenho_core PRIVATE ESENHO_WASM3=1)
    target_include_directories(esenho_core PRIVATE ${WASM3_DIR})
endif()

# Compile flags
target_compile_options(esenho_core PRIVATE
    -O3
    # The brush renderer calls sqrtf and floorf in its innermost loops. Without
    # this flag clang must assume every one of those calls can set errno, so it
    # keeps the branch that tests and reports it. The renderer never reads errno,
    # and the flag does not change any floating point result: it only lets the
    # math builtins inline as instructions.
    -fno-math-errno
    -fvisibility=hidden
    -ffunction-sections
    -fdata-sections
    $<$<NOT:$<CONFIG:Debug>>:-DNDEBUG>
    $<$<NOT:$<CONFIG:Debug>>:-flto=thin>
    -Wall
    -Wextra
    -Wno-unused-parameter
    -Wno-missing-field-initializers
    -Wno-misleading-indentation
    -Wno-unused-function
    -Wno-unused-variable
)

target_link_options(esenho_core PRIVATE
    -Wl,--gc-sections
    $<$<NOT:$<CONFIG:Debug>>:-flto=thin>
)

find_package(Threads REQUIRED)
target_link_libraries(esenho_core
    esenho_script
    $<$<BOOL:${ESENHO_WASM3}>:esenho_wasm3>
    android
    jnigraphics
    log
    m
    Threads::Threads
)
