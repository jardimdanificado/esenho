# Esenho Wagnostic Core ABI

Platform-agnostic, zero-Java, zero-JNI C11 core inspired by [wagnostic](https://github.com/jardimdanificado/wagnostic).

## Goals
- Single shared engine for Android, Linux, CLI, Python, Rust, Go, Node, and WASM.
- Explicit pixel format bitfields (`r_bits/shift`, `g_bits/shift`, `b_bits/shift`, `a_bits/shift`) and `dirty_rects`.
- Deterministic output (`-ffp-contract=off -fno-math-errno`, explicit `dt`, exact Kotlin `XorWowRandom`).
- Embedded QuickJS runtime supporting both JS procedural brushes and Android API v2 scripts without JVM.

## State View (`ec_state_t`)
`ec_get_state(&state)` returns the flat contract:
- `width`, `height`: canvas dimensions.
- `r_bits=8, r_shift=0, g_bits=8, g_shift=8, b_bits=8, b_shift=16, a_bits=8, a_shift=24` (straight RGBA little-endian `uint32_t`).
- `pixels`: pointer to composed framebuffer owned by the core.
- `dirty_count`, `dirty_rects[32]`: changed regions for incremental host presentation.
- `active_layer`, `surface`, `symmetry`, `stroke_replay`, `can_undo`, `can_redo`, `brush_id`.

## Subsystems
1. **Engine & Dispatch** (`esenho_core.c`): 106 brushes (92 plugin + 14 studio), 97 filters (`3*w*h` scratch for `bloom`, `2*w*h` others), surfaces, symmetry (0..4), pressure maps, undo/redo snapshots, selection, shapes, GIF export, SVG rendering, guide kernel replay.
2. **Response Curves** (`esenho_curves.c`): exact IEEE-754 port of `BrushResponseCurve.java`, `BrushCurveInputs.java`, `BrushParameterScope.java`, `BrushPresetAliases.java`, `BrushCurveRuntime.kt`.
3. **Transform Engine** (`esenho_transform.c`): exact software inverse-homography (`double` solve + invert) for `NEAREST`, premultiplied `BILINEAR`, and 2-triangle free `DISTORT`.
4. **Vector Guides** (`esenho_guides.c`): exact Kotlin `XorWowRandom` + all 17 non-JS `BrushFillPattern` generators + `ec_guide_apply_fill_polylines`.
5. **Presets JSON** (`esenho_presets.c`): loads `BrushPresetModels.kt` JSON objects (parameters, aliases, shape, texture, pressure map, realism, `plugin_state`).
6. **I/O** (`esenho_io.c`): lossless PNG read/write (`libpng16` + `stb_image_write.h`) and Android-compatible `.esenho` format 9 ZIP (`DEFLATE`/`STORE`) archives via `zlib`.
7. **QuickJS Brushes & Scripting** (`esenho_js_bridge.c`, `esenho_script.c`): zero-JNI JS procedural brushes and Android API v2 host (`android/app/src/main/res/raw/esenho_script_api.js`).

## Build
```bash
# Native shared library + CLI (zero Java)
cmake -S src/core -B bin/core -DCMAKE_BUILD_TYPE=Release
cmake --build bin/core -j4

# Run any JS script using the real Android API v2 bootstrap
./bin/core/esenho-cli my_script.js android/app/src/main/res/raw/esenho_script_api.js

# WebAssembly build (requires wasi-sdk or Emscripten for libc/libm/malloc)
cmake -S src/core -B bin/wasm -DESENHO_WASM=ON -DCMAKE_TOOLCHAIN_FILE=$WASI_SDK/share/cmake/wasi-sdk.cmake
cmake --build bin/wasm -j4
```

## Rollback / Migration Safety
Existing Android/Kotlin/Desktop sources remain untouched until hosts explicitly opt into `libesenho_wagnostic.so`. Removing `src/core/`, `src/include/esenho_core.h`, and `tests/parity/` reverts the repo cleanly.
