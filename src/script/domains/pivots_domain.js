/**
 * Interactive Pivots & Affine Coordinate Spaces (esenho.pivots.*, esenho.pickPivot)
 * Web port of ScriptCanvasInteraction.kt & ScriptPivotsPanel.kt.
 */

function mulAffine(a, b) {
  return [
    a[0] * b[0] + a[2] * b[1],
    a[1] * b[0] + a[3] * b[1],
    a[0] * b[2] + a[2] * b[3],
    a[1] * b[2] + a[3] * b[3],
    a[0] * b[4] + a[2] * b[5] + a[4],
    a[1] * b[4] + a[3] * b[5] + a[5]
  ];
}

function makeSpace(raw) {
  const m = Array.isArray(raw.matrix) && raw.matrix.length === 6 ? raw.matrix.slice() : [1, 0, 0, 1, 0, 0];
  const spaceObj = {
    name: raw.name || null,
    kind: raw.kind || 'document',
    matrix: m,
    translate(dx = 0, dy = 0) {
      return makeSpace({
        name: this.name,
        kind: this.kind,
        matrix: mulAffine(this.matrix, [1, 0, 0, 1, dx, dy])
      });
    },
    rotate(deg = 0) {
      const rad = (deg * Math.PI) / 180;
      const c = Math.cos(rad);
      const s = Math.sin(rad);
      return makeSpace({
        name: this.name,
        kind: this.kind,
        matrix: mulAffine(this.matrix, [c, s, -s, c, 0, 0])
      });
    },
    scale(sx = 1, sy = sx) {
      return makeSpace({
        name: this.name,
        kind: this.kind,
        matrix: mulAffine(this.matrix, [sx, 0, 0, sy, 0, 0])
      });
    },
    transform(x = 0, y = 0) {
      return {
        x: this.matrix[0] * x + this.matrix[2] * y + this.matrix[4],
        y: this.matrix[1] * x + this.matrix[3] * y + this.matrix[5]
      };
    }
  };
  return spaceObj;
}

export class PivotsDomain {
  constructor(sdk) {
    this.sdk = sdk;
    this._pivots = new Map();
    this._nextId = 1;
  }

  _buildMatrix(options = {}) {
    if (Array.isArray(options.matrix) && options.matrix.length === 6) {
      return options.matrix.map(Number);
    }
    const x = Number(options.x || 0);
    const y = Number(options.y || 0);
    const rot = Number(options.rotation || 0);
    const rad = (rot * Math.PI) / 180;
    const c = Math.cos(rad);
    const s = Math.sin(rad);
    return [c, s, -s, c, x, y];
  }

  create(options = {}) {
    const name = (options.name && String(options.name).trim()) || `pivot_${this._nextId++}`;
    const kind = options.kind === 'screen' ? 'screen' : 'document';
    const entry = {
      name,
      kind,
      matrix: this._buildMatrix(options)
    };
    this._pivots.set(name, entry);
    return makeSpace(entry);
  }

  get(name) {
    const entry = this._pivots.get(name);
    return entry ? makeSpace(entry) : null;
  }

  list() {
    return Array.from(this._pivots.values()).map((e) => makeSpace(e));
  }

  update(name, options = {}) {
    const existing = this._pivots.get(name);
    if (!existing) throw new Error(`Pivot not found: ${name}`);
    const nextName = options.newName ? String(options.newName).trim() : name;
    if (nextName !== name && this._pivots.has(nextName)) {
      throw new Error(`Pivot already exists: ${nextName}`);
    }
    const updated = {
      name: nextName,
      kind: options.kind === 'screen' ? 'screen' : (options.kind === 'document' ? 'document' : existing.kind),
      matrix: (options.x !== undefined || options.y !== undefined || options.rotation !== undefined || options.matrix !== undefined)
        ? this._buildMatrix({
            x: options.x !== undefined ? options.x : existing.matrix[4],
            y: options.y !== undefined ? options.y : existing.matrix[5],
            rotation: options.rotation !== undefined ? options.rotation : (Math.atan2(existing.matrix[1], existing.matrix[0]) * 180) / Math.PI,
            matrix: options.matrix
          })
        : existing.matrix.slice()
    };
    if (nextName !== name) this._pivots.delete(name);
    this._pivots.set(nextName, updated);
    return makeSpace(updated);
  }

  rename(name, newName) {
    return this.update(name, { newName });
  }

  remove(name) {
    return this._pivots.delete(name);
  }

  clear() {
    this._pivots.clear();
  }

  pick(options = {}) {
    const opts = typeof options === 'string' ? { message: options } : (options || {});
    const kind = opts.kind === 'screen' ? 'screen' : 'document';
    if (opts.x !== undefined && opts.y !== undefined) {
      return Promise.resolve(this.create({ name: opts.name, kind, x: opts.x, y: opts.y, rotation: opts.rotation || 0 }));
    }
    if (typeof document === 'undefined') {
      return Promise.resolve(this.create({ name: opts.name, kind, x: 0, y: 0, rotation: 0 }));
    }
    const canvas = this.sdk.context?.canvas || document.getElementById('canvas') || document.querySelector('canvas');
    if (!canvas) {
      return Promise.resolve(this.create({ name: opts.name, kind, x: 0, y: 0, rotation: 0 }));
    }
    return new Promise((resolve) => {
      const banner = document.createElement('div');
      banner.style.cssText = 'position:fixed;top:16px;left:50%;transform:translateX(-50%);z-index:99999;background:#1e1e24;color:#ffd166;border:1px solid #ffd166;border-radius:8px;padding:8px 14px;font:600 13px system-ui,sans-serif;pointer-events:none;box-shadow:0 4px 16px rgba(0,0,0,0.5);';
      banner.textContent = opts.message || 'Click on canvas to set pivot';
      document.body.appendChild(banner);

      const onDown = (ev) => {
        ev.preventDefault();
        ev.stopPropagation();
        canvas.removeEventListener('pointerdown', onDown, true);
        banner.remove();
        const rect = canvas.getBoundingClientRect();
        const sx = ev.clientX - rect.left;
        const sy = ev.clientY - rect.top;
        let px = sx;
        let py = sy;
        const host = this.sdk.context?.host;
        if (kind === 'document' && host && typeof host.screenToCanvas === 'function') {
          const pt = host.screenToCanvas(sx, sy);
          px = pt.x;
          py = pt.y;
        }
        resolve(this.create({ name: opts.name, kind, x: px, y: py, rotation: opts.rotation || 0 }));
      };
      canvas.addEventListener('pointerdown', onDown, true);
    });
  }
}
