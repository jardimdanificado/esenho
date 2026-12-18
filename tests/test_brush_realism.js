const test = require('node:test');
const assert = require('node:assert/strict');
const parameters = require('../src/brush_realism_params.json');
const presets = require('../src/presets_data').CURATED_BRUSH_PRESETS;
const metadata = require('../android/app/src/main/res/raw/esenho_native_metadata.json');

test('presets, metadata and all pin definitions use one complete schema', () => {
  assert.equal(new Set(parameters.map(p => p.id)).size, parameters.length);
  assert.deepEqual(metadata.realismParameters, parameters);
  const physical = Object.values(presets).filter(p => p.id.startsWith('real_'));
  assert.equal(physical.length, 8);
  for (const param of parameters) {
    assert.ok(physical.some(p => p[param.key] !== undefined && p[param.key] !== param.default), `Showcase ${param.key}`);
    for (const preset of physical) {
      if (preset[param.key] !== undefined) assert.ok(preset[param.key] >= param.min && preset[param.key] <= param.max);
      assert.equal(metadata.presets.find(p => p.id === preset.id)[param.key] ?? param.default, preset[param.key] ?? param.default);
    }
  }
  assert.ok(parameters.some(p => p.switch));
  assert.ok(parameters.some(p => p.options));
  assert.ok(physical.every(p => p.size <= 100 && p.texture === 'none' && p.tex_mode === 0));
});
