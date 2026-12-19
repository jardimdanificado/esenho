#!/usr/bin/env node
/**
 * Compiles every built-in brush (106) and filter (97) from the exact same C
 * sources used by native builds into standalone freestanding wasm32 modules.
 *
 * Output:
 *   bin/wasm-plugins/brushes/<id>.wasm (+ <id>.brush.json sidecar when present)
 *   bin/wasm-plugins/filters/<id>.wasm
 *   bin/wasm-plugins/manifest.json
 */
const fs = require('fs');
const path = require('path');
const cp = require('child_process');
const os = require('os');

const rootDir = path.resolve(__dirname, '..');
const outDir = path.resolve(process.argv[2] || path.join(rootDir, 'bin/wasm-plugins'));
const brushOutDir = path.join(outDir, 'brushes');
const filterOutDir = path.join(outDir, 'filters');
const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'esenho-wasm-build-'));

const clang = process.env.WASM_CC || 'clang';

fs.rmSync(outDir, { recursive: true, force: true });
fs.mkdirSync(brushOutDir, { recursive: true });
fs.mkdirSync(filterOutDir, { recursive: true });

const FILTER_SHIM = `
#include "quadro.h"
W_EXPORT void w_wasm_set_layer(uint32_t ptr, int32_t w, int32_t h) {
    g_layer.pixels = (uint32_t *)(uintptr_t)ptr;
    g_layer.width = w;
    g_layer.height = h;
}
extern unsigned char __heap_base;
W_EXPORT uint32_t w_wasm_heap_base(void) {
    return ((uint32_t)(uintptr_t)&__heap_base + 15u) & ~15u;
}
`;

const BRUSH_SHIM = `
#include "quadro.h"
int esenho_surface = 0;
W_EXPORT void w_wasm_set_surface(int32_t surface) {
    esenho_surface = surface;
}
extern unsigned char __heap_base;
W_EXPORT uint32_t w_wasm_heap_base(void) {
    return ((uint32_t)(uintptr_t)&__heap_base + 15u) & ~15u;
}
`;

const COMMON_FLAGS = [
  '--target=wasm32',
  '-O2',
  '-ffreestanding',
  '-nostdlib',
  '-mno-simd128',
  '-fno-math-errno',
  '-ffp-contract=off',
  '-I' + path.join(rootDir, 'src/include'),
  '-I' + path.join(rootDir, 'src/plugins'),
  '-I' + path.join(rootDir, 'src/plugins/brushes'),
  '-Wl,--no-entry',
  '-Wl,--gc-sections',
];

const FILTER_EXPORTS = [
  'w_plugin_get_info',
  'w_filter_apply',
  'w_wasm_set_layer',
  'w_wasm_heap_base',
];

const BRUSH_EXPORTS = [
  'w_brush_get_info',
  'w_brush_get_inputs',
  'w_brush_init',
  'w_brush_set_param',
  'w_brush_set_context',
  'w_brush_set_seed',
  'w_brush_stroke_begin',
  'w_brush_stroke_end',
  'w_brush_render_dab',
  'w_brush_render_segment',
  'w_wasm_set_surface',
  'w_wasm_heap_base',
];

function compileUnit(srcFile, outFile, extraFlags, exportSymbols) {
  const args = [
    ...COMMON_FLAGS,
    ...extraFlags,
    ...exportSymbols.map(sym => `-Wl,--export-if-defined=${sym}`),
    srcFile,
    '-o',
    outFile,
  ];
  const r = cp.spawnSync(clang, args, { encoding: 'utf8' });
  if (r.status !== 0) {
    throw new Error(`clang failed for ${srcFile}:\n${r.stderr || r.stdout}`);
  }
  const bytes = fs.readFileSync(outFile);
  const mod = new WebAssembly.Module(bytes);
  const imports = WebAssembly.Module.imports(mod);
  if (imports.length > 0) {
    throw new Error(`${outFile} has unexpected imports: ${imports.map(i => `${i.module}.${i.name}`).join(', ')}`);
  }
  const exports = new Set(WebAssembly.Module.exports(mod).map(e => e.name));
  return { size: bytes.length, exports };
}

try {
  // 1. Filters (all src/plugins/*.c)
  const filterFiles = fs.readdirSync(path.join(rootDir, 'src/plugins'))
    .filter(f => f.endsWith('.c'))
    .sort();
  const filterManifest = [];
  for (const file of filterFiles) {
    const id = file.replace(/\.c$/, '');
    const wrap = path.join(tmpDir, `filter_${id}.c`);
    const abs = path.resolve(rootDir, 'src/plugins', file);
    fs.writeFileSync(wrap, `${FILTER_SHIM}\n#include ${JSON.stringify(abs)}\n`);
    const outFile = path.join(filterOutDir, `${id}.wasm`);
    const { size, exports } = compileUnit(wrap, outFile, [], FILTER_EXPORTS);
    for (const req of ['w_plugin_get_info', 'w_filter_apply', 'w_wasm_set_layer', 'w_wasm_heap_base']) {
      if (!exports.has(req)) throw new Error(`Filter ${id} missing export ${req}`);
    }
    filterManifest.push({ id, file: `filters/${id}.wasm`, bytes: size });
  }

  // 2. Brushes (all src/plugins/brushes/*.c + studio brushes)
  const brushFiles = fs.readdirSync(path.join(rootDir, 'src/plugins/brushes'))
    .filter(f => f.endsWith('.c'))
    .sort();
  const studioBrushes = require('./native-studio-brushes');
  const brushManifest = [];
  for (const source of [...brushFiles, ...studioBrushes]) {
    const studio = typeof source === 'object';
    const id = studio ? source.name : source.replace(/\.c$/, '');
    const wrap = path.join(tmpDir, `brush_${id}.c`);
    const impl = studio
      ? `#define MEDIA_TOOL STUDIO_${id.toUpperCase()}
#define STUDIO_BUNDLES ${source.inputs.includes('bristles') ? 1 : 0}
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR${source.inputs.includes('tilt') ? ' | W_BRUSH_INPUT_TILT' : ''})
static int media_params[] = {${source.params.map(p => p.default).join(', ')}};
static const int media_lo[] = {${source.params.map(p => p.min).join(', ')}};
static const int media_hi[] = {${source.params.map(p => p.max).join(', ')}};
#include "esenho_studio.h"
W_EXPORT const char *w_brush_get_info(void) {
    return ${JSON.stringify(JSON.stringify(source))};
}`
      : `#include ${JSON.stringify(path.resolve(rootDir, 'src/plugins/brushes', source))}`;
    fs.writeFileSync(
      wrap,
      `${BRUSH_SHIM}\n${impl}\n#include "quadro_brush_plugin.h"\nW_EXPORT void w_brush_set_seed(uint32_t seed) { w_brush_srand(seed); }\n`
    );
    const outFile = path.join(brushOutDir, `${id}.wasm`);
    const { size, exports } = compileUnit(
      wrap,
      outFile,
      ['-DESENHO_NATIVE_MATERIALS', '-DESENHO_EXTERNAL_PARAMETRIC'],
      BRUSH_EXPORTS
    );
    if (!exports.has('w_brush_get_info') || !exports.has('w_wasm_heap_base')) {
      throw new Error(`Brush ${id} missing required metadata exports`);
    }
    if (!exports.has('w_brush_render_dab') && !exports.has('w_brush_render_segment')) {
      throw new Error(`Brush ${id} missing render callback export`);
    }
    const sidecarSrc = path.join(rootDir, 'src/plugins/brushes', `${id}.brush.json`);
    let sidecar = null;
    if (fs.existsSync(sidecarSrc)) {
      fs.copyFileSync(sidecarSrc, path.join(brushOutDir, `${id}.brush.json`));
      sidecar = `brushes/${id}.brush.json`;
    }
    brushManifest.push({
      id,
      file: `brushes/${id}.wasm`,
      bytes: size,
      mode: exports.has('w_brush_render_segment') ? 'segment' : 'dab',
      ...(sidecar ? { manifest: sidecar } : {}),
    });
  }

  fs.writeFileSync(
    path.join(outDir, 'manifest.json'),
    JSON.stringify({ brushes: brushManifest, filters: filterManifest }, null, 2) + '\n'
  );
  console.log(`Built WASM plugins: ${brushManifest.length} brushes, ${filterManifest.length} filters -> ${outDir}`);
} finally {
  fs.rmSync(tmpDir, { recursive: true, force: true });
}
