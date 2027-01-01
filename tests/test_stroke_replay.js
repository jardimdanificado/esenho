// Pixel proof through the production Android/desktop native bridge, headlessly.
const { execFileSync } = require('node:child_process');
const { existsSync, mkdtempSync, rmSync } = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { presets, realismParameters } = require('../android/app/src/main/res/raw/esenho_native_metadata.json');

const root = path.resolve(__dirname, '..');
require('./test_no_guide_ui');
const javaHome = process.env.JAVA_HOME || [
  path.join(process.env.HOME || '', '.local/share/esenho-android-tools/jdk17'),
  path.join(process.env.HOME || '', '.local/share/android-studio/jbr'),
].find(dir => existsSync(path.join(dir, 'include/jni.h')));
const env = { ...process.env, ...(javaHome ? { JAVA_HOME: javaHome } : {}) };
function run(command, args, options = {}) {
  return execFileSync(command, args, { cwd: root, env, timeout: 300000, stdio: 'inherit', ...options });
}
run('cmake', ['-S', 'desktop', '-B', 'desktop/build/native', '-DCMAKE_BUILD_TYPE=Release']);
run('cmake', ['--build', 'desktop/build/native', '--target', 'test_stroke_replay', '-j2']);

// Same parameter mapping as the catalog pixel harness. Use real catalog values.
const fields = '- size opacity hardness flow spacing angle roundness scatter tolerance smudge wetness grain tex_mode shape_id mode tex_angle texture_scale - smoothing midpoint texture_contrast auto_rotate velocity taper_in taper_out fade size_jitter angle_jitter opacity_jitter color_jitter dab_blend subpixel depletion color_pickup - - - - pressure_size pressure_flow tilt_angle buildup'.split(' ');
fields.splice(43, 0, ...Array(7).fill('-'), ...'water bleed granulation fringe pigment_mode impasto drying_rate tex_scale_with_size'.split(' '));
for (const p of realismParameters) fields[p.id] = p.key;
const specs = ['pencil', 'smudge', 'real_sable_wash', 'watercolor'].map(id => {
  const p = presets.find(p => p.id === id);
  if (!p || p.engine !== 'parametric') throw Error(`Expected parametric preset ${id}`);
  return [`preset:${id}`, p.shape || 'circle', p.texture || 'none',
    ...fields.map(key => p[key] ?? -1)].join(' ');
});
run(path.join(root, 'desktop/build/native/test_stroke_replay'), specs, { stdio: 'inherit' });

const fixture = mkdtempSync(path.join(os.tmpdir(), 'esenho-portable-strokes-'));
try {
  for (const mode of ['--write-portable', '--read-portable']) {
    run(path.join(root, 'desktop/build/native/test_stroke_replay'), [...specs, mode, path.join(fixture, 'cold.eeso')]);
  }
  const javaBin = name => javaHome ? path.join(javaHome, 'bin', name) : name;
  run(javaBin('javac'), ['-encoding', 'UTF-8', '-d', fixture, 'tests/java/StrokeTrajectoryBridgeTest.java']);
  run(javaBin('java'), ['-ea', `-Djava.library.path=${path.join(root, 'desktop/build/native')}`,
    '-cp', fixture, 'app.esenho.nativeengine.StrokeTrajectoryBridgeTest']);
} finally { rmSync(fixture, { recursive: true, force: true }); }

run(path.join(root, 'desktop/build/native/test_stroke_replay'), [...specs, '--benchmark']);

// Shared Kotlin trajectory model, controller and ZIP migration tests through JNI.
run('python3', ['tests/test_trajectory_editor.py'], { timeout: 900000 });
