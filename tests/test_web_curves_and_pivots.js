const test = require('node:test');
const assert = require('node:assert/strict');
const {
  BrushResponseCurve,
  BrushCurveInputs,
  BrushCurveLibrary,
  BrushCurveRuntime
} = require('../src/brush_curves.js');
const { EsenhoScreenHost } = require('../src/esenho.js');
const builtins = require('../src/brush_curves_data.json');

test('BrushResponseCurve evaluates smooth, linear, steps and mapOutput', () => {
  const lin = new BrushResponseCurve([[0, 0], [1, 1]], 'linear');
  assert.equal(lin.valueAt(0.5), 0.5);

  const steps = new BrushResponseCurve([[0, 0.2], [0.5, 0.8], [1, 1]], 'steps');
  assert.equal(steps.valueAt(0.25), 0.2);
  assert.equal(steps.valueAt(0.6), 0.8);

  const smooth = new BrushResponseCurve([[0, 0], [0.5, 0.2], [1, 1]], 'smooth');
  const mid = smooth.valueAt(0.5);
  assert.ok(Math.abs(mid - 0.2) < 1e-6);

  assert.equal(BrushResponseCurve.mapOutput(0.5, 0.2, 0.8, 0, 100, false), 50);
  assert.equal(BrushResponseCurve.mapOutput(0.33, 0, 1, 0, 10, true), 3);
});

test('BrushCurveInputs tracks speed, distance, time, tilt, direction, and noise', () => {
  const inputs = new BrushCurveInputs();
  inputs.begin(0, 0, 0.5, 45, 0, 1.0);
  assert.ok(Math.abs(inputs.value('pressure', 1, false, 1) - 0.5) < 1e-6);
  assert.ok(Math.abs(inputs.value('tilt', 1, false, 1) - 0.5) < 1e-6);

  inputs.event(100, 0, 0.8, 0, 0, 1.1);
  inputs.dab(100, 0);
  inputs.dab(150, 0);
  assert.ok(inputs.value('speed', 2000, false, 1) > 0);
  assert.ok(Math.abs(inputs.value('distance', 100, false, 1) - 0.5) < 1e-6);
  assert.ok(Math.abs(inputs.value('distance', 40, true, 1) - 0.25) < 1e-6);
  assert.ok(Math.abs(inputs.value('time', 0.2, false, 1) - 0.5) < 1e-6);
  assert.equal(inputs.value('direction', 1, false, 1), 0);
  const n = inputs.value('noise', 50, false, 7);
  assert.ok(n >= 0 && n <= 1);
});

test('BrushCurveLibrary manages builtins, user curves, and bindings', () => {
  const lib = new BrushCurveLibrary(null);
  lib.installBuiltins(builtins);
  assert.equal(lib.curves.length, builtins.length);

  lib.activate('ink_pen', []);
  assert.equal(lib.bindings.length, 0);

  assert.equal(lib.save({ id: 'u1', name: 'My Custom Curve', interpolation: 'linear', points: [[0, 0.1], [1, 0.9]] }), true);
  assert.equal(lib.save({ id: 'u2', name: 'my custom curve', interpolation: 'linear', points: [[0, 0], [1, 1]] }), false);

  const target = { id: 1, name: 'Size', min: 1, max: 300, kind: 'slider', owner: '' };
  assert.equal(lib.bind({ curveId: 'u1', target, input: 'pressure', low: 0, high: 1, scale: 1 }), true);
  assert.equal(lib.bindings.length, 1);

  assert.equal(lib.unbind(1), true);
  assert.equal(lib.bindings.length, 0);

  lib.bind({ curveId: 'u1', target, input: 'pressure', low: 0, high: 1, scale: 1 });
  assert.equal(lib.delete('u1'), true);
  assert.equal(lib.bindings.length, 0);
});

test('BrushCurveRuntime modulates and restores base values on end()', () => {
  const sent = [];
  const host = {
    brushParams: { size: 40, opacity: 80, pressure_size: 1 },
    activeWasmBrush: null,
    canvasActor: {
      exports: {
        w_brush_set_param: (id, val) => sent.push([id, val])
      }
    },
    brushCurves: new BrushCurveLibrary(null)
  };
  host.brushCurves.installBuiltins(builtins);
  host.brushCurves.activate('test_brush', []);
  host.brushCurves.save({ id: 'half', name: 'Half', interpolation: 'linear', points: [[0, 0.5], [1, 0.5]] });
  host.brushCurves.bind({
    curveId: 'half',
    target: { id: 1, name: 'Size', min: 0, max: 100, kind: 'slider', owner: '' },
    input: 'pressure',
    low: 0,
    high: 1,
    scale: 1
  });

  const rt = new BrushCurveRuntime(host);
  rt.begin(0, 0, 1.0, 0, 0, 1.0);
  rt.applyAt(0, 0);
  assert.equal(host.brushParams.size, 50);
  assert.equal(host.brushParams.pressure_size, 0);

  rt.end();
  assert.equal(host.brushParams.size, 40);
  assert.equal(host.brushParams.pressure_size, 1);
  assert.ok(sent.length >= 2);
});

test('EsenhoScreenHost supports setStrokeReplay and installs brushCurves', () => {
  const host = new EsenhoScreenHost({ headless: true });
  assert.ok(host.brushCurves instanceof BrushCurveLibrary);
  assert.ok(host.brushCurves.curves.length >= 9);
  assert.equal(host.strokeReplay, false);
  host.setStrokeReplay(true);
  assert.equal(host.strokeReplay, true);
});

test('EsenhoSDK exposes pivots and curves domains', async () => {
  const { EsenhoSDK } = await import('../src/script/esenho_sdk.js');
  const host = new EsenhoScreenHost({ headless: true });
  host.brushCurves.activate('ink', []);
  const sdk = new EsenhoSDK({ context: { host } });

  const p = await sdk.pickPivot({ name: 'origin', x: 100, y: 50, rotation: 90 });
  assert.equal(p.name, 'origin');
  const rotPt = p.translate(10, 0).transform(0, 0);
  assert.ok(Math.abs(rotPt.x - 100) < 1e-6);
  assert.ok(Math.abs(rotPt.y - 60) < 1e-6);

  sdk.pivots.rename('origin', 'center');
  assert.equal(sdk.pivots.list().length, 1);
  assert.equal(sdk.pivots.get('center').name, 'center');

  assert.ok(sdk.curves.inputs().includes('noise'));
  const saved = sdk.curves.save({ name: 'SDK Test', interpolation: 'linear', points: [[0, 0], [1, 1]] });
  assert.equal(sdk.curves.evaluate(saved, 0.25), 0.25);
  const bound = sdk.curves.bind(1, saved, { input: 'speed', scale: 500 });
  assert.equal(bound.input, 'speed');
  assert.equal(sdk.curves.bindings().length, 1);
});
