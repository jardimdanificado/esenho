const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { CURATED_BRUSH_PRESETS } = require('../src/presets_data');
const metadata = require('../android/app/src/main/res/raw/esenho_native_metadata.json');

test('native presets preserve their declared tips as names accepted by the native lookup', () => {
  const header = fs.readFileSync(path.join(__dirname, '../src/include/builtin_textures.h'), 'utf8');
  const knownShapes = new Set(['circle', 'round', 'square', 'chisel', 'flat']);
  for (const match of header.matchAll(/\{\s*"([^"]+)",\s*"shape"/g)) knownShapes.add(match[1]);
  const legacyShapes = new Map([[0, 'circle'], [1, 'square'], [2, 'chisel']]);
  const primitiveIds = new Map([['circle', 0], ['round', 0], ['square', 1], ['chisel', 2], ['flat', 2]]);

  for (const preset of metadata.presets) {
    const source = CURATED_BRUSH_PRESETS[preset.id];
    assert.ok(source, `missing source preset: ${preset.id}`);
    const sourceShape = source.tip?.ref ?? source.shape ?? 'circle';
    const expectedShape = legacyShapes.get(Number(sourceShape)) ?? sourceShape;
    assert.equal(preset.shape, expectedShape, `${preset.id}: source tip must survive generation`);
    assert.ok(knownShapes.has(preset.shape), `${preset.id}: native lookup cannot resolve ${preset.shape}`);
    if (primitiveIds.has(preset.shape)) {
      assert.equal(preset.shape_id, primitiveIds.get(preset.shape), `${preset.id}: shape and shape_id disagree`);
    }
  }
});

test('legacy chisel presets reach the chisel lookup instead of falling back to a circle', () => {
  for (const id of ['fountain', 'oil_impasto', 'palette_knife', 'marker', 'highlighter']) {
    const preset = metadata.presets.find(preset => preset.id === id);
    assert.ok(preset, id);
    assert.equal(preset.shape, 'chisel', id);
    assert.equal(preset.shape_id, 2, id);
  }
});
