# QuickJS Core Binding

For native core access, include `esenho_binding.h` and call `ec_qjs_install(ctx)`.
It installs `esenho.core` directly.

For a custom host bridge, load `esenho.js` after installing two host globals:

- `__esenhoCore(name, args)` calls one exported `ec_*` function.
- `__esenhoCoreSymbols` lists exported `ec_*` symbol names.

The native binding exposes every `ec_*` symbol as `esenho.core.ec_name(...)`.
The facade exposes every listed custom-host symbol the same way. It also provides `esenho.core.call(name, ...)` and `esenho.wasmBrush`.

The host owns ABI conversion. Convert JavaScript numbers, strings, `ArrayBuffer` values, and typed arrays to the C argument types declared in `src/include/esenho_core.h`. Return `const char *` as strings, scalar values as numbers, and pointer values as host-managed addresses or views. Never expose borrowed core pointers after the owning core state changes.

Example:

```js
load("bindings/quickjs/esenho.js");
esenho.core.ec_init(512, 320);
esenho.core.ec_brush_select("classic");
esenho.core.ec_save_composite_png("output.png");
```
