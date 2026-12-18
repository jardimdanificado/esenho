cmake_minimum_required(VERSION 3.22.1)
project("esenho_core")

set(CMAKE_C_STANDARD 11)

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

# Source files
file(GLOB BRUSH_SOURCES CONFIGURE_DEPENDS ${CMAKE_CURRENT_SOURCE_DIR}/gen/brushes/*.c)
file(GLOB FILTER_SOURCES CONFIGURE_DEPENDS ${CMAKE_CURRENT_SOURCE_DIR}/gen/filters/*.c)

set(CORE_SOURCES
    ${CMAKE_CURRENT_SOURCE_DIR}/esenho_jni.c
    ${CMAKE_CURRENT_SOURCE_DIR}/esenho_js_brush.c
    ${CMAKE_CURRENT_SOURCE_DIR}/gen/esenho_plugins_registry.c
    ${BRUSH_SOURCES}
    ${FILTER_SOURCES}
    ${CMAKE_CURRENT_SOURCE_DIR}/../../../../../src/quadro.c
)

add_library(esenho_core SHARED
    ${CORE_SOURCES}
)
target_compile_definitions(esenho_core PRIVATE ESENHO_NATIVE_MATERIALS ESENHO_EXTERNAL_PARAMETRIC)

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

target_link_libraries(esenho_core
    esenho_script
    android
    jnigraphics
    log
    m
)
