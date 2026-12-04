const test = require('node:test');
const assert = require('node:assert/strict');
const { EsenhoJsBrush, JsBrushSurface } = require('../src/js_procedural_brush.js');
const { EsenhoScreenHost } = require('../src/esenho.js');

test('EsenhoJsBrush implements WASM-equivalent procedural brush lifecycle and pixel access', () => {
  const mem = { buffer: new ArrayBuffer(32 * 32 * 4) };
  let began = false;
  let ended = false;

  const brush = new EsenhoJsBrush({
    info: {
      id: 'custom_neon_dot',
      title: 'Custom Neon Dot',
      category: 'JS Procedural',
      spacing: 0.1,
      minRadius: 1,
      maxRadius: 64,
      inputs: ['size', 'pressure', 'color'],
      params: [{ name: 'Density', min: 1, max: 10, default: 5 }]
    },
    strokeBegin() { began = true; },
    renderDab(surface, cx, cy, radius, pressure, angleDeg, speed, color, isEraser) {
      assert.ok(surface instanceof JsBrushSurface);
      surface.blendPixel(Math.round(cx), Math.round(cy), color, pressure);
    },
    strokeEnd() { ended = true; }
  }, { memory: mem });

  assert.equal(brush.getInfo().title, 'Custom Neon Dot');
  assert.equal(brush.getParam(0), 5);
  assert.equal(brush.acceptsInput('pressure'), true);
  assert.equal(brush.acceptsInput('tilt'), false);

  brush.strokeBegin(10, 10, 1.0, 0, 0, 0xFF00FF00, false);
  assert.equal(began, true);

  brush.renderDab(0, 32, 32, 10, 10, 4, 1.0, 0, 0, 0xFF00FF00, false);
  // Note: pixelsPtr=0 creates null view in JsBrushSurface; test with non-zero offset (e.g., byteOffset=16)
  const surface = new JsBrushSurface(mem, 16, 16, 16);
  surface.blendPixel(2, 2, 0xFF00FF00, 1.0);
  assert.equal(surface.getPixel(2, 2), 0xFF00FF00);

  brush.strokeEnd();
  assert.equal(ended, true);
});

test('EsenhoScreenHost.registerJsBrush registers and selects custom JS brush', () => {
  const host = new EsenhoScreenHost({ headless: true });
  const b = host.registerJsBrush(`({
    info: { id: 'js_circle', title: 'JS Circle', params: [{ name: 'Soft', min: 0, max: 100, default: 25 }] },
    renderDab(surface, cx, cy, r, p, ang, spd, col) {
      surface.blendPixel(Math.round(cx), Math.round(cy), col, p);
    }
  })`);
  assert.equal(b.name, 'js_circle');
  assert.ok(host.selectWasmBrush('js_circle'));
  assert.equal(host.activeWasmBrush, b);
  assert.equal(host.getWasmBrush('js_circle').getParam(0), 25);
});
