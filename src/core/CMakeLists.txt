cmake_minimum_required(VERSION 3.22)
project(esenho_wagnostic C)
set(CMAKE_C_STANDARD 11)

option(ESENHO_WASM "Build standalone WebAssembly cartridge (requires wasi-sdk or Emscripten)" OFF)
option(ESENHO_WASM3 "Enable optional wasm3 runtime for freestanding WASM brushes" OFF)
set(ESENHO_WASM3_ROOT "" CACHE PATH "wasm3 source directory containing wasm3.h")

set(REPO ${CMAKE_CURRENT_SOURCE_DIR}/../..)
set(ANDROID_CPP ${REPO}/android/app/src/main/cpp)
set(QJS ${ANDROID_CPP}/vendor/quickjs)
find_package(Python3 COMPONENTS Interpreter REQUIRED)
set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS
    ${REPO}/src/include/esenho_core.h
    ${REPO}/scripts/generate-quickjs-binding.py
)
set(QJS_BINDING ${CMAKE_CURRENT_BINARY_DIR}/esenho_quickjs_binding.c)
execute_process(
    COMMAND ${Python3_EXECUTABLE} ${REPO}/scripts/generate-quickjs-binding.py
            ${REPO}/src/include/esenho_core.h ${QJS_BINDING}
    RESULT_VARIABLE QJS_BINDING_RESULT
)
if(NOT QJS_BINDING_RESULT EQUAL 0)
    message(FATAL_ERROR "QuickJS binding generation failed")
endif()

# Generate zero-JNI pure-C QuickJS brush core from Android source (single source of truth).
file(READ ${ANDROID_CPP}/esenho_js_brush.c JS_BRUSH_RAW)
string(REPLACE "#include <jni.h>" "" JS_BRUSH_RAW "${JS_BRUSH_RAW}")
string(REPLACE "#include \"esenho_js_brush.h\"" "" JS_BRUSH_RAW "${JS_BRUSH_RAW}")
string(REPLACE "#include \"vendor/quickjs/quickjs.h\"" "#include \"quickjs.h\"" JS_BRUSH_RAW "${JS_BRUSH_RAW}")
string(FIND "${JS_BRUSH_RAW}" "static jbyteArray error_bytes(" JS_CUT_POS)
string(SUBSTRING "${JS_BRUSH_RAW}" 0 ${JS_CUT_POS} JS_BRUSH_PURE)
file(WRITE ${CMAKE_CURRENT_BINARY_DIR}/esenho_js_brush_pure.inc "${JS_BRUSH_PURE}")

add_library(esenho_qjs STATIC
    ${QJS}/quickjs.c
    ${QJS}/dtoa.c
    ${QJS}/libregexp.c
    ${QJS}/libunicode.c
    ${QJS}/cutils.c
)
set_target_properties(esenho_qjs PROPERTIES POSITION_INDEPENDENT_CODE ON)
target_include_directories(esenho_qjs PUBLIC ${QJS})
target_compile_definitions(esenho_qjs PRIVATE _GNU_SOURCE CONFIG_VERSION="2026-06-04")
target_compile_options(esenho_qjs PRIVATE -O2 -fno-math-errno -w)

file(GLOB BRUSHES CONFIGURE_DEPENDS ${ANDROID_CPP}/gen/brushes/*.c)
file(GLOB FILTERS CONFIGURE_DEPENDS ${ANDROID_CPP}/gen/filters/*.c)

set(CORE_SOURCES
    esenho_core.c
    esenho_curves.c
    esenho_transform.c
    esenho_guides.c
    esenho_guide_js.c
    esenho_collections.c
    esenho_text.c
    esenho_presets.c
    esenho_io.c
    esenho_js_bridge.c
    esenho_wasm_brush.c
    ${QJS_BINDING}
    ${REPO}/src/svg/quadro_svg.c
    ${REPO}/src/svg/quadro_font.c
    ${ANDROID_CPP}/gen/esenho_plugins_registry.c
    ${BRUSHES}
    ${FILTERS}
    ${REPO}/src/quadro.c
)

if(ESENHO_WASM)
    add_executable(esenho_wagnostic ${CORE_SOURCES})
    set_target_properties(esenho_wagnostic PROPERTIES SUFFIX ".wasm")
    target_link_options(esenho_wagnostic PRIVATE -Wl,--export-dynamic -Wl,--no-entry)
else()
    find_package(PNG REQUIRED)
    find_package(ZLIB REQUIRED)
    add_library(esenho_wagnostic SHARED ${CORE_SOURCES})
    target_link_libraries(esenho_wagnostic esenho_qjs PNG::PNG ZLIB::ZLIB m)
    set(WASM3_SOURCE_DIR "${ESENHO_WASM3_ROOT}")
    if(NOT WASM3_SOURCE_DIR)
        set(WASM3_SOURCE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/vendor/wasm3/source")
    endif()
    if(ESENHO_WASM3 AND EXISTS "${WASM3_SOURCE_DIR}/wasm3.h")
        file(GLOB WASM3_SOURCES CONFIGURE_DEPENDS "${WASM3_SOURCE_DIR}/*.c")
        add_library(esenho_wasm3 STATIC ${WASM3_SOURCES})
        set_target_properties(esenho_wasm3 PROPERTIES POSITION_INDEPENDENT_CODE ON)
        target_include_directories(esenho_wasm3 PUBLIC "${WASM3_SOURCE_DIR}")
        target_compile_definitions(esenho_wasm3 PRIVATE d_m3HasFloat=1)
        target_compile_options(esenho_wasm3 PRIVATE -O3 -w)
        target_compile_definitions(esenho_wagnostic PRIVATE ESENHO_WASM3=1)
        target_link_libraries(esenho_wagnostic esenho_wasm3)
    elseif(ESENHO_WASM3)
        message(FATAL_ERROR "ESENHO_WASM3 enabled but wasm3.h was not found in ${WASM3_SOURCE_DIR}")
    endif()
endif()

target_compile_definitions(esenho_wagnostic PRIVATE ESENHO_NATIVE_MATERIALS ESENHO_EXTERNAL_PARAMETRIC _GNU_SOURCE)
target_include_directories(esenho_wagnostic PRIVATE
    ${CMAKE_CURRENT_BINARY_DIR}
    ${CMAKE_CURRENT_SOURCE_DIR}/vendor
    ${ANDROID_CPP}/gen
    ${REPO}/src/include
    ${REPO}/src/plugins
    ${REPO}/src/plugins/brushes
    ${QJS}
)
target_compile_options(esenho_wagnostic PRIVATE
    -O3
    -fno-math-errno
    -ffp-contract=off
    -fvisibility=hidden
    -w
)
set_source_files_properties(${REPO}/src/quadro.c PROPERTIES COMPILE_OPTIONS "-O2;-fno-math-errno;-ffp-contract=off")

if(NOT ESENHO_WASM)
endif()
