const assert = require('node:assert/strict');
const { existsSync, readdirSync, readFileSync } = require('node:fs');
const path = require('node:path');
const root = path.resolve(__dirname, '..');
function files(dir) {
  return readdirSync(dir, { withFileTypes: true }).flatMap(e => e.isDirectory()
    ? (e.name === 'vendor' ? [] : files(path.join(dir, e.name))) : [path.join(dir, e.name)]);
}
for (const file of files(path.join(root, 'android/app/src/main/java/app/esenho/ui'))) {
  assert.doesNotMatch(readFileSync(file, 'utf8'), /guide|guia|trajectory|trajet[oó]ria|sem tinta|aplicar tinta|barra de pinceladas|pinceladas da camada|vector brush/i, `${file}: retired UI concept`);
}
const engine = readFileSync(path.join(root, 'android/app/src/main/java/app/esenho/nativeengine/EsenhoEngine.kt'), 'utf8');
assert.doesNotMatch(engine, /VectorGuide|vectorGuides|canvasGuides|rulerGuides|StrokeGuide|VectorTrajectory|inkless|setSelectedStrokeInk/);
const writer = readFileSync(path.join(root, 'android/app/src/main/java/app/esenho/nativeengine/EsenhoProjectIO.kt'), 'utf8').split('    fun load(')[0];
assert.doesNotMatch(writer, /vectorGuide|guideSnap|rulerGuide|GuideSnapshot/);
assert.doesNotMatch(engine, /nativeStrokeTrajectoryAdd|nativeStrokeSetInk/);
// Inspect implementation, JNI exports and generated wrappers as well as UI names.
// Persisted legacy keys are isolated in the compatibility reader.
for (const dir of ['android/app/src/main/java', 'android/app/src/main/cpp', 'src', 'scripts']) {
  for (const file of files(path.join(root, dir)).filter(f => /\.(?:kt|java|c|h|js|py|sh|json)$/.test(f))) {
    assert.doesNotMatch(path.basename(file), /trajectory|guide/i, `${file}: retired filename`);
    const source = readFileSync(file, 'utf8');
    const implementation = ['LegacyStrokeMigration.kt', 'LegacyBrushCurveMigration.kt'].includes(path.basename(file))
      ? source.replace(/"(?:\\.|[^"\\])*"/g, '""') : source;
    assert.doesNotMatch(implementation, /trajectory|guide|inkless|setSelectedStrokeInk/i, `${file}: retired internal vocabulary`);
  }
}
console.log('Stroke vocabulary checks passed for UI, engine, native APIs, generated code and project writer');

const ui = path.join(root, 'android/app/src/main/java/app/esenho/ui');
for (const retired of ['StrokeControls.kt', 'StrokeObjectPanel.kt']) {
  assert.equal(existsSync(path.join(ui, 'components', retired)), false, `${retired}: separate stroke UI must be deleted`);
}
const workspace = readFileSync(path.join(ui, 'components/Workspace.kt'), 'utf8');
assert.doesNotMatch(workspace, /strokesBarVisible|onToggleStrokesBar|onStrokePanel|Pincelada: Desenhar|Pincelada: Formas/);
const screen = readFileSync(path.join(ui, 'NativePainterActivity.kt'), 'utf8');
assert.doesNotMatch(screen, /StrokeCompactBar|StrokeObjectPanel|strokes_bar_visible|showStrokesBar/);
const presets = require('../src/presets_data').CURATED_BRUSH_PRESETS;
assert.equal(presets.solid_vector.id, 'solid_vector');
assert.equal(presets.solid_vector.category, 'ink');
assert.equal(presets.solid_vector.isVectorPure, undefined);
assert.doesNotMatch(presets.solid_vector.name + ' ' + presets.solid_vector.desc, /vector/i);
console.log('Unified brush UI: separate bars/panels/toggles removed and legacy preset remains ordinary ink');
