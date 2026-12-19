# Dynamic Language Bindings

The standalone C core exposes its `ec_*` ABI to LuaJIT and QuickJS. These bindings do not modify or depend on the Android/Kotlin application.

## LuaJIT

`bindings/lua/esenho.lua` loads `src/include/esenho_core.h` with LuaJIT FFI. It exposes every declared `ec_*` function through the returned module and `binding.C`, plus numeric `EC_*` constants through `binding.constants`.

```lua
local esenho = require("esenho")
esenho.ec_init(512, 320)
esenho.ec_brush_select("classic")
esenho.ec_brush_set_size(18)
esenho.ec_stroke_ext(0, 20, 20, 160, 120, 0xffff6b4a, 0, 1000, 0, 0, 0.016)
esenho.ec_save_composite_png("output.png")
```

Set `ESENHO_CORE_LIB` to the shared library path when it is not on the system library path. C pointers, structs, arrays, ownership, and pixel formats follow `src/include/esenho_core.h` and this ABI reference. LuaJIT FFI does not copy or automatically free core-owned memory.

## QuickJS

Include `bindings/quickjs/esenho_binding.h` and call `ec_qjs_install(ctx)` after creating a QuickJS context. It installs global `esenho.core` with one typed wrapper for every `ec_*` declaration in `esenho_core.h`.

```js
esenho.core.ec_init(512, 320);
esenho.core.ec_brush_select("classic");
esenho.core.ec_brush_set_size(18);
esenho.core.ec_save_composite_png("output.png");
```

Pointer arguments use BigInt addresses. The embedding host must provide allocation and memory views for caller-owned buffers. Functions returning pointers return BigInt addresses, except `const char *` results, which become JavaScript strings. C integer widths and pixel formats remain defined by the C ABI.

## WebAssembly Brushes

Both bindings expose the core's `ec_wasm_brush_*` entry points. A brush begins with its WASM bytes and optional exported entry name, receives segment events, and must be cancelled or ended through the segment phase defined by the brush ABI. Call `ec_wasm_brush_has_backend()` before loading a brush.

The native core must be built with wasm3 enabled. Place wasm3 sources under `src/core/vendor/wasm3/source/`, or pass `-DESENHO_WASM3_ROOT=/path/to/wasm3/source`. Configure with `-DESENHO_WASM3=ON`. Without wasm3, the API remains present but reports that the backend is disabled. See `docs/android-brushes.md` for the freestanding WASM brush ABI.

## Build the Core

```sh
cmake -S src/core -B bin/core -DCMAKE_BUILD_TYPE=Release
cmake --build bin/core -j
```

The public C API defines full pointer and memory ownership semantics. The language bindings do not add safety checks for invalid pointers or out-of-range native values.
