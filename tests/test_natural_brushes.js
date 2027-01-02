const test = require('node:test');
const assert = require('node:assert/strict');
const presets = require('../src/presets_data').CURATED_BRUSH_PRESETS;

test('natural preset calibrations preserve intentional technical and FX behavior', () => {
  for (const id of ['pencil','soft_pencil','conte','charcoal','hard_charcoal','pastel','watercolor','oil']) {
    assert.equal(presets[id].tex_scale_with_size,0, id+' paper must not scale with the tip');
    assert.ok(!presets[id].scatter,id+' must not scatter its centerline');
  }
  assert.equal(presets.mech_pencil.pressure_size,0);
  assert.equal(presets.precision_liner.pressure_size,0);
  assert.equal(presets.clear_water_wash, undefined);
  assert.equal(require('../src/presets_data').LEGACY_BRUSH_PRESETS.clear_water_wash.opacity, 0);
  assert.equal(presets.solid_vector.id, 'solid_vector');
  assert.equal(presets.solid_vector.name, 'Clean Line');
  assert.equal(presets.solid_vector.category, 'ink');
  assert.equal(presets.solid_vector.isVectorPure, undefined);
  assert.equal(presets.studio_inker.dynamics.velocityScaling,presets.studio_inker.velocity);
  assert.equal(presets.wet_acrylic.wet.wetness,presets.wet_acrylic.wetness);
});
