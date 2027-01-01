const assert = require('node:assert/strict');
const { readdirSync, readFileSync } = require('node:fs');
const path = require('node:path');
const root = path.resolve(__dirname, '..');
function files(dir) {
  return readdirSync(dir, { withFileTypes: true }).flatMap(e => e.isDirectory()
    ? files(path.join(dir, e.name)) : [path.join(dir, e.name)]);
}
for (const file of files(path.join(root, 'android/app/src/main/java/app/esenho/ui'))) {
  assert.doesNotMatch(readFileSync(file, 'utf8'), /guide|guia/i, `${file}: retired UI concept`);
}
const engine = readFileSync(path.join(root, 'android/app/src/main/java/app/esenho/nativeengine/EsenhoEngine.kt'), 'utf8');
assert.doesNotMatch(engine, /VectorGuide|vectorGuides|canvasGuides|rulerGuides|StrokeGuide/);
const writer = readFileSync(path.join(root, 'android/app/src/main/java/app/esenho/nativeengine/EsenhoProjectIO.kt'), 'utf8').split('    fun load(')[0];
assert.doesNotMatch(writer, /vectorGuide|guideSnap|rulerGuide|GuideSnapshot/);
console.log('Retired guide UI, engine collection and project writer absence checks passed');
