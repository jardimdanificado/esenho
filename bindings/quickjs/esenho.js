/*
 * QuickJS facade for a host-provided native core bridge.
 *
 * The embedding host must provide __esenhoCore(name, args), where args is a
 * JavaScript array and the result follows the native ABI conversion rules.
 * This keeps the facade independent from Android, JNI, and any host UI.
 */
(function (global) {
  "use strict";

  if (typeof global.__esenhoCore !== "function" && global.esenho && global.esenho.core) {
    const nativeCore = global.esenho.core;
    nativeCore.wasmBrush = {
      hasBackend: function () { return nativeCore.ec_wasm_brush_has_backend(); },
      begin: function (bytes, entryName) {
        return nativeCore.ec_wasm_brush_begin(bytes, entryName || "render_segment");
      },
      segment: function (phase, x, y, pressure, tiltX, tiltY, color, erase, dt) {
        return nativeCore.ec_wasm_brush_segment(phase, x, y, pressure, tiltX, tiltY, color, erase, dt);
      },
      cancel: function () { return nativeCore.ec_wasm_brush_cancel(); }
    };
    global.esenho.wasmBrush = nativeCore.wasmBrush;
    return;
  }
  if (typeof global.__esenhoCore !== "function") {
    throw new Error("QuickJS host must provide __esenhoCore(name, args)");
  }

  const core = function (name, args) {
    return global.__esenhoCore(name, args || []);
  };

  const api = {
    call: function (name) {
      return core(name, Array.prototype.slice.call(arguments, 1));
    },
    wasmBrush: {
      hasBackend: function () { return core("ec_wasm_brush_has_backend", []); },
      begin: function (bytes, entryName) {
        return core("ec_wasm_brush_begin", [bytes, entryName || "render_segment"]);
      },
      segment: function (phase, x, y, pressure, tiltX, tiltY, color, erase, dt) {
        return core("ec_wasm_brush_segment", [phase, x, y, pressure, tiltX, tiltY, color, erase, dt]);
      },
      cancel: function () { return core("ec_wasm_brush_cancel", []); }
    }
  };

  /* Every exported C symbol is available as api.ec_name(...). */
  const symbols = global.__esenhoCoreSymbols || [];
  for (let i = 0; i < symbols.length; i += 1) {
    const name = symbols[i];
    if (name.indexOf("ec_") !== 0 || api[name]) continue;
    api[name] = function () {
      return core(name, Array.prototype.slice.call(arguments));
    };
  }

  global.esenho = global.esenho || {};
  global.esenho.core = api;
  global.esenho.wasmBrush = api.wasmBrush;
})(globalThis);
