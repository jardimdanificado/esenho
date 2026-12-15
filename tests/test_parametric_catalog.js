// Native reference renders use the same material options and parameter IDs as Android.
const { execFileSync } = require('node:child_process');
const { createHash } = require('node:crypto');
const assert = require('node:assert/strict');
const { presets, realismParameters } = require('../android/app/src/main/res/raw/esenho_native_metadata.json');
const fields = `- size opacity hardness flow spacing angle roundness scatter tolerance smudge wetness grain tex_mode shape_id mode tex_angle texture_scale - smoothing midpoint texture_contrast auto_rotate velocity taper_in taper_out fade size_jitter angle_jitter opacity_jitter color_jitter dab_blend subpixel depletion color_pickup - - - - pressure_size pressure_flow tilt_angle buildup`.split(' ');
fields.splice(43, 0, ...Array(7).fill('-'), ...'water bleed granulation fringe pigment_mode impasto drying_rate tex_scale_with_size'.split(' '));
for (const param of realismParameters) fields[param.id] = param.key;
const input = presets.map(p => [p.shape || 'circle', p.texture || 'none', p.eraser,
  ...fields.map(key => p[key] ?? -1)].join(' '));
const pixels = execFileSync('bin/test_parametric_catalog', input, { timeout: 30000, maxBuffer: 32 << 20 });
const size = 128 * 96 * 6;
assert.equal(pixels.length, size * presets.length);
const hashes = Object.fromEntries(presets.map(({ id }, i) => [id,
  createHash('sha256').update(pixels.subarray(i * size, (i + 1) * size)).digest('hex')]));
const reference = require('./parametric_reference.json');
for (const [id, hash] of Object.entries(reference)) assert.equal(hashes[id], hash, id);
console.log(`Matched ${Object.keys(reference).length} native RGBA, water and relief renders`);
