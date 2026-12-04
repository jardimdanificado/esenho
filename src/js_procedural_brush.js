/**
 * JS Procedural Brush API (1:1 equivalent to EsenhoWasmBrush).
 * Allows users to write custom procedural brushes in JavaScript using the
 * exact same lifecycle (init, setParam, strokeBegin, renderDab, strokeEnd)
 * and direct RGBA/ABGR pixel buffer access as WASM brushes.
 */
(function (root) {
  'use strict';

  class JsBrushSurface {
    constructor(memory, pixelsPtr, width, height) {
      this.width = width | 0;
      this.height = height | 0;
      this.pixelsPtr = pixelsPtr | 0;
      this.pixels = (memory && pixelsPtr)
        ? new Uint32Array(memory.buffer, pixelsPtr, this.width * this.height)
        : null;
    }

    getPixel(x, y) {
      const ix = x | 0;
      const iy = y | 0;
      if (!this.pixels || ix < 0 || iy < 0 || ix >= this.width || iy >= this.height) return 0;
      return this.pixels[iy * this.width + ix] >>> 0;
    }

    setPixel(x, y, color) {
      const ix = x | 0;
      const iy = y | 0;
      if (!this.pixels || ix < 0 || iy < 0 || ix >= this.width || iy >= this.height) return;
      this.pixels[iy * this.width + ix] = color >>> 0;
    }

    /** Porter-Duff source-over alpha blend onto the canvas pixel buffer (ABGR uint32). */
    blendPixel(x, y, color, alpha01 = 1.0) {
      const ix = x | 0;
      const iy = y | 0;
      if (!this.pixels || ix < 0 || iy < 0 || ix >= this.width || iy >= this.height) return;
      const idx = iy * this.width + ix;
      const srcA = (((color >>> 24) & 0xff) / 255.0) * Math.max(0, Math.min(1, alpha01));
      if (srcA <= 0.001) return;
      const sr = color & 0xff;
      const sg = (color >>> 8) & 0xff;
      const sb = (color >>> 16) & 0xff;
      const dst = this.pixels[idx] >>> 0;
      const da = ((dst >>> 24) & 0xff) / 255.0;
      const dr = dst & 0xff;
      const dg = (dst >>> 8) & 0xff;
      const db = (dst >>> 16) & 0xff;

      const outA = srcA + da * (1 - srcA);
      if (outA <= 0.0001) {
        this.pixels[idx] = 0;
        return;
      }
      const r = Math.round((sr * srcA + dr * da * (1 - srcA)) / outA) & 0xff;
      const g = Math.round((sg * srcA + dg * da * (1 - srcA)) / outA) & 0xff;
      const b = Math.round((sb * srcA + db * da * (1 - srcA)) / outA) & 0xff;
      const a = Math.round(outA * 255) & 0xff;
      this.pixels[idx] = ((a << 24) | (b << 16) | (g << 8) | r) >>> 0;
    }
  }

  class EsenhoJsBrush {
    constructor(definition, options = {}) {
      let def = definition;
      if (typeof definition === 'string') {
        const fn = new Function(`"use strict"; return (${definition});`);
        def = fn();
      }
      if (!def || typeof def !== 'object') {
        throw new Error('JS brush definition must be an object or expression returning an object');
      }
      this.def = def;
      this.canvasActor = options.canvasActor || null;
      this.memory = options.memory || (this.canvasActor ? this.canvasActor.memory : null);
      this.params = new Map();
      this._paramValues = [];
      const info = def.info || {};
      this.name = String(options.name || info.id || info.name || `js_brush_${Date.now().toString(36)}`).toLowerCase();
      this.id = this.name;
      this._info = {
        id: this.name,
        name: this.name,
        title: info.title || this.name,
        category: info.category || 'JS Procedural',
        spacing: typeof info.spacing === 'number' ? info.spacing : 0.08,
        minRadius: typeof info.minRadius === 'number' ? info.minRadius : 1,
        maxRadius: typeof info.maxRadius === 'number' ? info.maxRadius : 150,
        inputs: Array.isArray(info.inputs) ? info.inputs.slice() : ['size', 'pressure', 'angle', 'speed', 'color', 'spacing', 'params'],
        params: Array.isArray(info.params) ? info.params.map((p) => Object.assign({}, p)) : []
      };
      this._info.params.forEach((p, idx) => {
        this.setParam(idx, p.default !== undefined ? p.default : 0);
      });
    }

    getInfo() {
      return this._info;
    }

    getAcceptedInputs() {
      return this._info.inputs.map((s) => String(s).toLowerCase().trim());
    }

    acceptsInput(name) {
      if (!name) return false;
      const inputs = this.getAcceptedInputs();
      if (inputs.includes('*') || inputs.includes('all')) return true;
      return inputs.includes(String(name).toLowerCase().trim());
    }

    setParam(idx, val) {
      this.params.set(idx, val);
      this._paramValues[idx] = val;
      if (typeof this.def.setParam === 'function') {
        this.def.setParam(idx, val);
      }
    }

    getParam(idx) {
      return this.params.get(idx);
    }

    getParamsObject() {
      const obj = {};
      for (const [k, v] of this.params.entries()) obj[k] = v;
      return obj;
    }

    applyParams(paramsObj) {
      if (!paramsObj || typeof paramsObj !== 'object') return;
      for (const [k, v] of Object.entries(paramsObj)) {
        this.setParam(parseInt(k, 10), v);
      }
    }

    init(cw, ch) {
      if (typeof this.def.init === 'function') {
        this.def.init(cw, ch);
      }
    }

    strokeBegin(x, y, pressure, tiltX, tiltY, color, isEraser) {
      if (typeof this.def.strokeBegin === 'function') {
        this.def.strokeBegin(x, y, pressure, tiltX, tiltY, color >>> 0, !!isEraser);
      }
    }

    renderDab(pixelsPtr, canvasW, canvasH, cx, cy, radius, pressure, angleDeg, speed, color, isEraser) {
      if (typeof this.def.renderDab !== 'function') return;
      const mem = this.memory || this.canvasActor?.memory || null;
      const surface = new JsBrushSurface(mem, pixelsPtr, canvasW, canvasH);
      this.def.renderDab(
        surface,
        cx,
        cy,
        radius,
        pressure,
        angleDeg,
        speed,
        color >>> 0,
        !!isEraser
      );
    }

    strokeEnd() {
      if (typeof this.def.strokeEnd === 'function') {
        this.def.strokeEnd();
      }
    }
  }

  const exported = { EsenhoJsBrush, JsBrushSurface };
  if (typeof module !== 'undefined' && module.exports) {
    module.exports = exported;
  }
  if (root) {
    Object.assign(root, exported);
  }
})(typeof globalThis !== 'undefined' ? globalThis : this);
