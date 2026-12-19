globalThis.__esenhoCoreSymbols = ["ec_init", "ec_wasm_brush_has_backend"];
globalThis.__esenhoCore = function (name, args) {
  if (name === "ec_wasm_brush_has_backend") return 1;
  return { name: name, args: args };
};
load("bindings/quickjs/esenho.js");
if (esenho.core.ec_init(4, 5).name !== "ec_init") throw new Error("QuickJS binding failed");
if (esenho.wasmBrush.hasBackend() !== 1) throw new Error("WASM brush binding failed");
print("QuickJS binding facade loaded");
