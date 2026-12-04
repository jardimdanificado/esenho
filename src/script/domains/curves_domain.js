/**
 * Brush Response Curves Domain (esenho.curves.*) for the Universal Esenho SDK.
 */

const CURVE_INPUT_IDS = ['pressure', 'speed', 'distance', 'time', 'tilt', 'direction', 'noise'];

const CLASSIC_CURVE_TARGETS = [
  { id: 1, name: 'Size', min: 1, max: 300, kind: 'slider', owner: '' },
  { id: 2, name: 'Opacity', min: 0, max: 100, kind: 'slider', owner: '' },
  { id: 3, name: 'Hardness', min: 0, max: 100, kind: 'slider', owner: 'classic' },
  { id: 4, name: 'Flow', min: 1, max: 100, kind: 'slider', owner: '' },
  { id: 5, name: 'Spacing', min: 1, max: 200, kind: 'slider', owner: '' },
  { id: 6, name: 'Roundness', min: 1, max: 100, kind: 'slider', owner: 'classic' },
  { id: 7, name: 'Angle', min: 0, max: 360, kind: 'slider', owner: 'classic' },
  { id: 8, name: 'Scatter', min: 0, max: 100, kind: 'slider', owner: 'classic' },
  { id: 9, name: 'Grain', min: 0, max: 100, kind: 'slider', owner: 'classic' },
  { id: 10, name: 'Smudge', min: 0, max: 100, kind: 'slider', owner: 'classic' },
  { id: 11, name: 'Wetness', min: 0, max: 100, kind: 'slider', owner: 'classic' },
  { id: 16, name: 'Size Jitter', min: 0, max: 100, kind: 'slider', owner: 'classic' },
  { id: 17, name: 'Angle Jitter', min: 0, max: 360, kind: 'slider', owner: 'classic' },
  { id: 18, name: 'Opacity Jitter', min: 0, max: 100, kind: 'slider', owner: 'classic' },
  { id: 23, name: 'Color Jitter', min: 0, max: 100, kind: 'slider', owner: 'classic' }
];

function idOfCurve(curve) {
  return typeof curve === 'object' && curve !== null ? curve.id : curve;
}

export class CurvesDomain {
  constructor(sdk) {
    this.sdk = sdk;
  }

  _lib() {
    const host = this.sdk.context?.host;
    return host?.brushCurves || null;
  }

  _runtime() {
    const host = this.sdk.context?.host;
    return host?.curveRuntime || null;
  }

  list() {
    const lib = this._lib();
    return lib ? lib.curves.slice() : [];
  }

  inputs() {
    return CURVE_INPUT_IDS.slice();
  }

  targets() {
    const host = this.sdk.context?.host;
    const rt = this._runtime();
    const out = CLASSIC_CURVE_TARGETS.filter((t) => (rt ? rt.supports(t) : true));
    const wb = host?.activeWasmBrush;
    if (wb) {
      const info = wb.getInfo ? wb.getInfo() : wb.info;
      const wasmId = wb.id || info?.id || (typeof host.activeBrush === 'string' && host.activeBrush.startsWith('wasm_') ? host.activeBrush.slice(5) : null);
      if (wasmId && Array.isArray(info?.params)) {
        info.params.forEach((p, idx) => {
          out.push({
            id: 10000 + idx,
            name: p.name || `Param ${idx}`,
            min: Number(p.min ?? 0),
            max: Number(p.max ?? 100),
            kind: p.type === 'choice' ? 'choice' : 'slider',
            options: Array.isArray(p.options) ? p.options : [],
            owner: `wasm:${wasmId}`
          });
        });
      }
    }
    return out;
  }

  bindings() {
    const lib = this._lib();
    return lib ? lib.bindings.slice() : [];
  }

  save(options) {
    const lib = this._lib();
    if (!lib) throw new Error('BrushCurveLibrary not initialized on host');
    const id = options.id || `user_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 6)}`;
    const ok = lib.save({ ...options, id });
    if (!ok) throw new Error('Failed to save curve (duplicate name or invalid points)');
    return lib.curves.find((c) => c.id === id) || null;
  }

  bind(parameter, curve, options = {}) {
    const lib = this._lib();
    if (!lib) throw new Error('BrushCurveLibrary not initialized on host');
    const targets = this.targets();
    const target = typeof parameter === 'object' && parameter !== null
      ? parameter
      : targets.find((t) => t.id === parameter || t.name.toLowerCase() === String(parameter).toLowerCase());
    if (!target) throw new Error(`Unsupported curve target: ${parameter}`);
    const curveId = idOfCurve(curve);
    const ok = lib.bind({ ...options, target, curveId });
    if (!ok) throw new Error(`Failed to bind curve ${curveId}`);
    return lib.bindings.find((b) => b.target.id === target.id) || null;
  }

  unbind(parameter) {
    const lib = this._lib();
    if (!lib) return false;
    const id = typeof parameter === 'object' && parameter !== null ? parameter.id : parameter;
    return lib.unbind(id);
  }

  reset() {
    const lib = this._lib();
    return lib ? lib.resetActiveBindings() : false;
  }

  remove(curve) {
    const lib = this._lib();
    return lib ? lib.delete(idOfCurve(curve)) : false;
  }

  evaluate(curve, value) {
    const lib = this._lib();
    const curveId = idOfCurve(curve);
    const def = lib ? lib.curves.find((c) => c.id === curveId) : (typeof curve === 'object' ? curve : null);
    if (!def) throw new Error(`Curve not found: ${curveId}`);
    const CurveCls = globalThis.BrushResponseCurve;
    if (!CurveCls) throw new Error('BrushResponseCurve not loaded');
    return new CurveCls(def.points, def.interpolation).valueAt(Number(value));
  }
}
