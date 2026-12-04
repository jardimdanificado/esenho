/**
 * Dynamic Brush Response Curves Engine (Web port of BrushResponseCurve,
 * BrushCurveInputs, BrushCurveLibrary, and BrushCurveRuntime).
 */
(function (root) {
  'use strict';

  const STORAGE_KEY = 'esenho_brush_curve_library_v1';
  const COMMON_PARAM_IDS = new Set([1, 2, 4, 5, 19, 20]);

  function clamp01(v) {
    return Number.isFinite(v) ? Math.max(0, Math.min(1, v)) : 0;
  }

  function hashInt(v) {
    v = Math.imul(v ^ (v >>> 16), 0x7feb352d);
    v = Math.imul(v ^ (v >>> 15), 0x846ca68b);
    return (v ^ (v >>> 16)) >>> 0;
  }

  function random01(index, seed) {
    return (hashInt((index ^ seed) | 0) & 65535) / 65535;
  }

  function phase01(value, repeat) {
    return repeat ? value - Math.floor(value) : clamp01(value);
  }

  /** Immutable normalized response curve, shared by sliders and discrete controls. */
  class BrushResponseCurve {
    constructor(points, interpolation = 'smooth') {
      if (!Array.isArray(points) || points.length < 2 || points.length > 32) {
        throw new Error('A curve needs 2-32 points');
      }
      this.xs = new Float64Array(points.length);
      this.ys = new Float64Array(points.length);
      this.slopes = new Float64Array(points.length);
      this.interpolation = interpolation || 'smooth';

      for (let i = 0; i < points.length; i++) {
        const pt = points[i];
        const x = Number(Array.isArray(pt) ? pt[0] : pt.x);
        const y = Number(Array.isArray(pt) ? pt[1] : pt.y);
        if (!Number.isFinite(x) || !Number.isFinite(y) || x < 0 || x > 1 || y < 0 || y > 1 ||
            (i > 0 && x - this.xs[i - 1] < 0.0001)) {
          throw new Error('Invalid curve point');
        }
        this.xs[i] = x;
        this.ys[i] = y;
      }
      if (this.xs[0] !== 0 || this.xs[this.xs.length - 1] !== 1) {
        throw new Error('Curve endpoints must cover 0-1');
      }

      const secant = (i) => (this.ys[i + 1] - this.ys[i]) / (this.xs[i + 1] - this.xs[i]);
      for (let i = 0; i < this.xs.length; i++) {
        if (i === 0) {
          this.slopes[i] = secant(0);
        } else if (i === this.xs.length - 1) {
          this.slopes[i] = secant(i - 1);
        } else {
          const left = secant(i - 1);
          const right = secant(i);
          if (left * right <= 0) {
            this.slopes[i] = 0;
          } else {
            const h0 = this.xs[i] - this.xs[i - 1];
            const h1 = this.xs[i + 1] - this.xs[i];
            const w0 = 2 * h1 + h0;
            const w1 = h1 + 2 * h0;
            this.slopes[i] = (w0 + w1) / (w0 / left + w1 / right);
          }
        }
      }
    }

    valueAt(input) {
      if (!Number.isFinite(input)) input = 0;
      if (input <= 0) return this.ys[0];
      if (input >= 1) return this.ys[this.ys.length - 1];
      let i = 0;
      while (i < this.xs.length - 2 && input >= this.xs[i + 1]) i++;
      if (this.interpolation === 'steps') return this.ys[i];
      const h = this.xs[i + 1] - this.xs[i];
      const t = (input - this.xs[i]) / h;
      if (this.interpolation !== 'smooth') {
        return this.ys[i] + (this.ys[i + 1] - this.ys[i]) * t;
      }
      const t2 = t * t;
      const t3 = t2 * t;
      const val = (2 * t3 - 3 * t2 + 1) * this.ys[i] +
                  (t3 - 2 * t2 + t) * h * this.slopes[i] +
                  (-2 * t3 + 3 * t2) * this.ys[i + 1] +
                  (t3 - t2) * h * this.slopes[i + 1];
      const lo = Math.min(this.ys[i], this.ys[i + 1]);
      const hi = Math.max(this.ys[i], this.ys[i + 1]);
      return Math.max(lo, Math.min(hi, val));
    }

    static mapOutput(output, low, high, min, max, discrete = false) {
      const normalized = clamp01(low + (high - low) * output);
      const value = min + (max - min) * normalized;
      return discrete ? Math.round(value) : value;
    }
  }

  /** Tracks stroke sensor/kinematic inputs for dynamic curve evaluation. */
  class BrushCurveInputs {
    constructor() {
      this.x = 0;
      this.y = 0;
      this.dabX = 0;
      this.dabY = 0;
      this.pressure = 0;
      this.tilt = 0;
      this.direction = 0;
      this.speed = 0;
      this.distance = 0;
      this.startedAt = 0;
      this.lastAt = 0;
      this.elapsed = 0;
      this.strokeSeed = 0;
      this.hasDab = false;
    }

    begin(x, y, pressure, tiltX = 0, tiltY = 0, seconds = 0) {
      this.x = x;
      this.y = y;
      this.startedAt = seconds;
      this.lastAt = seconds;
      this.speed = 0;
      this.distance = 0;
      this.direction = 0;
      this.elapsed = 0;
      this.hasDab = false;
      this.strokeSeed = hashInt((this.strokeSeed + 0x9e3779b9) | 0) | 0;
      this.pressure = clamp01(pressure);
      this.tilt = clamp01(Math.hypot(tiltX || 0, tiltY || 0) / 90);
    }

    event(x, y, pressure, tiltX = 0, tiltY = 0, seconds = 0) {
      const dx = x - this.x;
      const dy = y - this.y;
      const d = Math.hypot(dx, dy);
      const dt = Math.max(0.001, seconds - this.lastAt);
      const velocity = Math.min(20000, d / dt);
      this.speed += (velocity - this.speed) * (1 - Math.exp(-dt / 0.045));
      if (d > 0.01) {
        this.direction = ((Math.atan2(dy, dx) / (2 * Math.PI)) + 1) % 1;
      }
      this.x = x;
      this.y = y;
      this.lastAt = seconds;
      this.elapsed = Math.max(0, seconds - this.startedAt);
      this.pressure = clamp01(pressure);
      this.tilt = clamp01(Math.hypot(tiltX || 0, tiltY || 0) / 90);
    }

    dab(x, y) {
      if (this.hasDab) {
        this.distance += Math.hypot(x - this.dabX, y - this.dabY);
      }
      this.dabX = x;
      this.dabY = y;
      this.hasDab = true;
    }

    value(input, scale = 1, repeat = false, salt = 0) {
      const s = Math.max(0.001, Number(scale) || 1);
      switch (input) {
        case 'speed': return clamp01(this.speed / s);
        case 'distance': return phase01(this.distance / s, !!repeat);
        case 'time': return phase01(this.elapsed / s, !!repeat);
        case 'tilt': return this.tilt;
        case 'direction': return this.direction;
        case 'noise': {
          const p = this.distance / s;
          const i = Math.floor(p);
          let t = p - i;
          t = t * t * (3 - 2 * t);
          const a = random01(i, this.strokeSeed ^ salt);
          const b = random01(i + 1, this.strokeSeed ^ salt);
          return a + (b - a) * t;
        }
        default: return this.pressure;
      }
    }
  }

  function curveOwnerFor(wasmBrushId, paramId) {
    if (COMMON_PARAM_IDS.has(paramId)) return '';
    return paramId >= 10000 && wasmBrushId ? `wasm:${wasmBrushId}` : 'classic';
  }

  function curveScopeMatches(storedOwner, storedName, wasmBrushId, paramId, currentName) {
    if (paramId >= 10000) {
      return !!wasmBrushId &&
        `wasm:${wasmBrushId}` === storedOwner &&
        !!storedName &&
        storedName === currentName;
    }
    if (wasmBrushId && !COMMON_PARAM_IDS.has(paramId)) return false;
    return curveOwnerFor(wasmBrushId, paramId) === (storedOwner || '');
  }

  /** Stores built-in and user curves plus per-tool parameter bindings. */
  class BrushCurveLibrary {
    constructor(storage = null) {
      this._storage = storage || (typeof localStorage !== 'undefined' ? localStorage : null);
      this.builtins = [];
      this.proceduralDefaults = {};
      this.state = this._load();
      this.activeKey = '';
      this.defaults = [];
      this.revision = 0;
    }

    _load() {
      if (!this._storage) return { curves: [], bindings: {} };
      try {
        const raw = this._storage.getItem(STORAGE_KEY);
        if (!raw) return { curves: [], bindings: {} };
        const parsed = JSON.parse(raw);
        return {
          curves: Array.isArray(parsed.curves) ? parsed.curves : [],
          bindings: parsed.bindings && typeof parsed.bindings === 'object' ? parsed.bindings : {}
        };
      } catch (_) {
        return { curves: [], bindings: {} };
      }
    }

    _persist(nextState) {
      this.state = nextState;
      this.revision++;
      if (this._storage) {
        try {
          this._storage.setItem(STORAGE_KEY, JSON.stringify({
            version: 1,
            curves: nextState.curves,
            bindings: nextState.bindings
          }));
        } catch (_) {}
      }
      return true;
    }

    installBuiltins(arr) {
      if (!Array.isArray(arr)) return;
      this.builtins = arr.map((c) => Object.assign({}, c, { builtin: true }));
      this.revision++;
    }

    installProceduralDefaults(map) {
      if (map && typeof map === 'object') {
        this.proceduralDefaults = map;
      }
    }

    get curves() {
      return [...this.builtins, ...this.state.curves];
    }

    get bindings() {
      if (!this.activeKey) return this.defaults;
      return this.state.bindings[this.activeKey] || this.defaults;
    }

    activate(toolKey, defaults = []) {
      this.activeKey = toolKey || '';
      this.defaults = Array.isArray(defaults) ? defaults : [];
      this.revision++;
    }

    save(curve) {
      if (!curve || curve.builtin || !curve.name || !String(curve.name).trim()) {
        throw new Error('Curve name is required');
      }
      const name = String(curve.name).trim();
      const id = curve.id || `user_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 6)}`;
      // Validate points/interpolation via BrushResponseCurve
      new BrushResponseCurve(curve.points, curve.interpolation || 'smooth');
      if (this.curves.some((c) => c.id !== id && String(c.name).toLowerCase() === name.toLowerCase())) {
        return false;
      }
      const saved = {
        id,
        name,
        interpolation: curve.interpolation || 'smooth',
        points: curve.points.map((p) => [Number(p[0]), Number(p[1])]),
        builtin: false
      };
      const nextCurves = this.state.curves.filter((c) => c.id !== id).concat(saved);
      return this._persist({ curves: nextCurves, bindings: this.state.bindings });
    }

    bind(binding) {
      if (!this.activeKey || !binding || !binding.target) return false;
      if (!this.curves.some((c) => c.id === binding.curveId)) return false;
      const normalized = {
        curveId: binding.curveId,
        target: Object.assign({}, binding.target),
        input: binding.input || 'pressure',
        scale: Math.max(0.001, Number(binding.scale) || 1),
        repeat: !!binding.repeat,
        low: clamp01(binding.low !== undefined ? Number(binding.low) : 0),
        high: clamp01(binding.high !== undefined ? Number(binding.high) : 1),
        enabled: binding.enabled !== false
      };
      const nextBindings = this.bindings
        .filter((b) => b.target.id !== normalized.target.id)
        .concat(normalized);
      return this._persist({
        curves: this.state.curves,
        bindings: Object.assign({}, this.state.bindings, { [this.activeKey]: nextBindings })
      });
    }

    unbind(paramId) {
      if (!this.activeKey) return false;
      const nextBindings = this.bindings.filter((b) => b.target.id !== paramId);
      return this._persist({
        curves: this.state.curves,
        bindings: Object.assign({}, this.state.bindings, { [this.activeKey]: nextBindings })
      });
    }

    resetActiveBindings() {
      if (!this.activeKey) return false;
      const next = Object.assign({}, this.state.bindings);
      delete next[this.activeKey];
      return this._persist({ curves: this.state.curves, bindings: next });
    }

    delete(curveId) {
      if (this.builtins.some((c) => c.id === curveId)) return false;
      const cleanedBindings = {};
      for (const [k, list] of Object.entries(this.state.bindings)) {
        cleanedBindings[k] = (list || []).filter((b) => b.curveId !== curveId);
      }
      return this._persist({
        curves: this.state.curves.filter((c) => c.id !== curveId),
        bindings: cleanedBindings
      });
    }
  }

  // Maps numeric classic parameter IDs to host brushParams keys
  const CLASSIC_ID_TO_KEY = {
    1: 'size',
    2: 'opacity',
    3: 'hardness',
    4: 'flow',
    5: 'spacing',
    6: 'roundness',
    7: 'angle',
    8: 'scatter',
    9: 'grain',
    10: 'smudge',
    11: 'wetness',
    16: 'size_jitter',
    17: 'angle_jitter',
    18: 'opacity_jitter',
    19: 'smoothing',
    20: 'midpoint',
    23: 'color_jitter',
    24: 'depletion',
    25: 'color_pickup',
    26: 'velocity',
    27: 'taper_in',
    28: 'taper_out',
    29: 'fade',
    39: 'pressure_size',
    40: 'pressure_flow',
    42: 'autorotate',
    43: 'buildup',
    44: 'water',
    45: 'bleed',
    46: 'granulation',
    47: 'fringe',
    48: 'pigment_mode',
    49: 'impasto',
    50: 'drying_rate'
  };

  /** Evaluates active curve bindings during strokes without mutating saved preset state. */
  class BrushCurveRuntime {
    constructor(host) {
      this.host = host;
      this.inputs = new BrushCurveInputs();
      this.prepared = [];
      this.bases = new Map();
      this.values = new Map();
      this.intrinsicFlags = new Map();
    }

    get active() {
      return this.prepared.length > 0;
    }

    _activeWasmId() {
      const b = this.host?.activeWasmBrush;
      if (!b) return null;
      return b.id || (b.info && b.info.id) || (typeof this.host.activeBrush === 'string' && this.host.activeBrush.startsWith('wasm_')
        ? this.host.activeBrush.slice(5) : null);
    }

    supports(target) {
      if (!target) return false;
      const wasmId = this._activeWasmId();
      if (target.id < 0 && target.id !== -2001 && target.id !== -2002 && target.id !== -2003) return false;
      let currentName = '';
      if (target.id >= 10000) {
        const idx = target.id - 10000;
        const info = this.host?.activeWasmBrush?.getInfo ? this.host.activeWasmBrush.getInfo() : this.host?.activeWasmBrush?.info;
        const param = info?.params?.[idx];
        if (!param) return false;
        currentName = param.name || '';
      }
      return curveScopeMatches(target.owner, target.name, wasmId, target.id, currentName);
    }

    base(target) {
      const bp = this.host?.brushParams || {};
      if (target.id >= 10000) {
        const idx = target.id - 10000;
        const info = this.host?.activeWasmBrush?.getInfo ? this.host.activeWasmBrush.getInfo() : this.host?.activeWasmBrush?.info;
        const p = info?.params?.[idx];
        if (this.host?.activeWasmBrush?._paramValues && this.host.activeWasmBrush._paramValues[idx] !== undefined) {
          return Number(this.host.activeWasmBrush._paramValues[idx]);
        }
        return p && p.default !== undefined ? Number(p.default) : target.min;
      }
      if (target.id === -2001) return Number(bp.pressure_min ?? 0);
      if (target.id === -2002) return Number(bp.pressure_max ?? 100);
      if (target.id === -2003) {
        const cur = String(bp.pressure_curve || 'linear');
        const idx = Array.isArray(target.options) ? target.options.indexOf(cur) : -1;
        return Math.max(0, idx);
      }
      const key = CLASSIC_ID_TO_KEY[target.id];
      if (key && bp[key] !== undefined) return Number(bp[key]);
      return Number(target.min || 0);
    }

    begin(x, y, pressure, tiltX = 0, tiltY = 0, nowSec = performance.now() / 1000) {
      this.end();
      const lib = this.host?.brushCurves;
      if (!lib) return;
      const curvesById = new Map(lib.curves.map((c) => [c.id, c]));
      this.prepared = lib.bindings
        .filter((b) => b.enabled !== false && this.supports(b.target))
        .map((b) => {
          const def = curvesById.get(b.curveId);
          if (!def) return null;
          try {
            return { binding: b, evaluator: new BrushResponseCurve(def.points, def.interpolation) };
          } catch (_) {
            return null;
          }
        })
        .filter(Boolean);

      if (!this.active) return;

      for (const { binding } of this.prepared) {
        this.bases.set(binding.target.id, { target: binding.target, value: this.base(binding.target) });
      }

      // Direct curve on size(1), flow(4) replaces simple pressure toggles during stroke
      if (!this._activeWasmId()) {
        for (const [targetId, flagId] of [[1, 39], [4, 40]]) {
          if (this.bases.has(targetId) && !this.bases.has(flagId)) {
            const flagKey = CLASSIC_ID_TO_KEY[flagId];
            this.intrinsicFlags.set(flagId, Number(this.host?.brushParams?.[flagKey] ?? 0));
            this._sendClassic(flagId, 0);
          }
        }
      }

      this.inputs.begin(x, y, pressure, tiltX, tiltY, nowSec);
    }

    event(x, y, pressure, tiltX = 0, tiltY = 0, nowSec = performance.now() / 1000) {
      if (!this.active) return;
      this.inputs.event(x, y, pressure, tiltX, tiltY, nowSec);
    }

    applyAt(x, y) {
      if (!this.active) return;
      this.inputs.dab(x, y);
      for (const { binding, evaluator } of this.prepared) {
        const target = binding.target;
        const rawIn = this.inputs.value(binding.input, binding.scale, binding.repeat, target.id);
        let out = BrushResponseCurve.mapOutput(
          evaluator.valueAt(rawIn),
          binding.low,
          binding.high,
          target.min,
          target.max,
          target.kind !== 'slider'
        );
        if (target.id >= 0 && target.id !== 1) out = Math.round(out);
        if (this.values.get(target.id) !== out) {
          this.values.set(target.id, out);
          this._send(target, out);
        }
      }
    }

    _sendClassic(paramId, value) {
      const key = CLASSIC_ID_TO_KEY[paramId];
      if (key && this.host?.brushParams) {
        this.host.brushParams[key] = value;
      }
      if (this.host?.canvasActor?.exports?.w_brush_set_param) {
        this.host.canvasActor.exports.w_brush_set_param(paramId, Math.round(value));
      }
    }

    _send(target, value) {
      const id = target.id;
      if (id >= 10000) {
        const idx = id - 10000;
        const b = this.host?.activeWasmBrush;
        if (b && typeof b.setParam === 'function') {
          const clamped = Math.max(target.min, Math.min(target.max, Math.round(value)));
          b.setParam(idx, clamped);
        }
        return;
      }
      if (id === -2001 && this.host?.brushParams) {
        this.host.brushParams.pressure_min = Math.max(0, Math.min(99, Math.round(value)));
        return;
      }
      if (id === -2002 && this.host?.brushParams) {
        this.host.brushParams.pressure_max = Math.max(1, Math.min(100, Math.round(value)));
        return;
      }
      if (id === -2003 && this.host?.brushParams) {
        const opt = target.options?.[Math.round(value)];
        if (opt !== undefined) this.host.brushParams.pressure_curve = opt;
        return;
      }
      this._sendClassic(id, value);
    }

    end() {
      if (!this.active) return;
      this.values.clear();
      for (const { target, value } of this.bases.values()) {
        this._send(target, value);
      }
      for (const [flagId, val] of this.intrinsicFlags.entries()) {
        this._sendClassic(flagId, val);
      }
      this.bases.clear();
      this.intrinsicFlags.clear();
      this.prepared = [];
    }
  }

  const exported = {
    BrushResponseCurve,
    BrushCurveInputs,
    BrushCurveLibrary,
    BrushCurveRuntime,
    CLASSIC_ID_TO_KEY,
    curveOwnerFor,
    curveScopeMatches
  };

  if (typeof module !== 'undefined' && module.exports) {
    module.exports = exported;
  }
  if (root) {
    Object.assign(root, exported);
  }
})(typeof globalThis !== 'undefined' ? globalThis : this);
