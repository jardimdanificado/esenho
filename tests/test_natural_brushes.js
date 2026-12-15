const test = require('node:test');
const assert = require('node:assert/strict');
const { loadBrush, NATURAL_BRUSHES, alphaMass } = require('../scripts/lib/brush-renderer');
const presets = require('../src/presets_data').CURATED_BRUSH_PRESETS;
const mediaTools = [
  'ballpoint_pen', 'rollerball_pen', 'fountain_pen', 'sumi_ink', 'sign_painter',
  'graphite_grade', 'graphite_side', 'blending_stump', 'kneaded_eraser', 'worn_crayon',
  'powder_pastel', 'impasto_oil', 'impasto_knife', 'double_load', 'skinny_cap', 'fat_cap',
  'calligraphy_cap', 'studio_airbrush',
];

for (const name of mediaTools) test(`${name}: native catalog, stroke reset, clipping and opacity`, () => {
  const brush = loadBrush(name, 140, 80);
  const native = require('../android/app/src/main/res/raw/esenho_native_metadata.json').brushes.find(entry => entry.id === name);
  assert.ok(require('../plugins/brushes/manifest.json').includes(`${name}.wasm`));
  assert.deepEqual(native.params, brush.info.params);
  assert.equal(native.title, brush.info.title);
  const existing = name === 'blending_stump' || name === 'kneaded_eraser';
  if (existing) brush.pixels.fill(0xff394356, 0, 40 * brush.width);
  const blank = brush.pixels.slice();
  brush.stroke({pressure: 0});
  brush.stroke({color: 0x00304080});
  assert.deepEqual(brush.pixels, blank);
  brush.stroke({wave: 12});
  const first = brush.pixels.slice();
  assert.notDeepEqual(first, blank);
  brush.pixels.set(blank);
  brush.stroke({wave: 12});
  assert.deepEqual(brush.pixels, first);
  brush.pixels.fill(0xff334455);
  brush.stroke({eraser: 1});
  assert.ok(brush.pixels.some(pixel => pixel >>> 24 < 255));
  for (const [left, top] of [[-1,0], [139,79], [150,100], [12,-14]]) brush.dab(left, top, 31);
  assert.ok(brush.guard.slice(0,16).every(pixel => pixel === 0x12563478));
  assert.ok(brush.guard.slice(-16).every(pixel => pixel === 0x12563478));
});

test('lead grade, tilt and wear affect deposition without moving the paper', () => {
  const brush = loadBrush('graphite_grade');
  const sample = (grade, tilt) => {
    brush.pixels.fill(0);
    brush.api.w_brush_set_param(0, grade);
    brush.begin();
    brush.api.w_brush_set_context(0, 0, tilt, 0, 1);
    for (let col = 30; col <= 290; col += 1.5) brush.dab(col, 50, 18, 0.85);
    return alphaMass(brush.pixels);
  };
  assert.ok(sample(8, 0) > 2 * sample(-4, 0));
  sample(2, 0);
  const span = () => new Set(brush.pixels.map((pixel, index) => pixel >>> 24 ? Math.floor(index / brush.width) : 0)).size;
  const upright = span();
  sample(2, 75);
  assert.ok(span() > upright);
  const wax = loadBrush('worn_crayon');
  wax.api.w_brush_set_param(2, 0);
  wax.stroke();
  const unworn = wax.pixels.slice();
  wax.pixels.fill(0);
  wax.api.w_brush_set_param(2, 100);
  wax.stroke();
  assert.notDeepEqual(wax.pixels, unworn);
});

test('stump picks up pigment, kneaded eraser lifts it in stages', () => {
  for (const name of ['blending_stump', 'kneaded_eraser']) {
    const brush = loadBrush(name);
    brush.stroke();
    assert.equal(alphaMass(brush.pixels), 0);
    for (let row = 0; row < brush.height; ++row) brush.pixels.fill(0xff295085, row * brush.width, row * brush.width + 130);
    brush.stroke({color: 0xffdd3344});
    const center = 50 * brush.width + 90;
    if (name === 'blending_stump') {
      assert.equal(brush.pixels[center], 0xff295085);
      assert.equal(brush.pixels[center + 55] & 0xffffff, 0x295085);
    } else {
      const first = brush.pixels[center] >>> 24;
      assert.ok(first > 0 && first < 255);
      brush.stroke();
      assert.ok(brush.pixels[center] >>> 24 < first);
    }
  }
});

test('double load preserves separate colors, cap width and calligraphic angle change the spray', () => {
  const brush = loadBrush('double_load');
  brush.api.w_brush_set_param(3, 90);
  brush.stroke({radius: 22, color: 0xff603018});
  const center = 50 * brush.width + 155;
  assert.equal(brush.pixels[center - 12 * brush.width] & 0xffffff, 0x603018);
  assert.equal(brush.pixels[center + 12 * brush.width] & 0xffffff, 0x31b5ff);
  const span = (name, angle) => {
    const cap = loadBrush(name);
    cap.api.w_brush_set_param(4, angle);
    cap.stroke({radius: 24});
    return new Set(cap.pixels.map((pixel, index) => pixel >>> 24 ? Math.floor(index / cap.width) : 0)).size;
  };
  assert.ok(span('fat_cap', 0) > 1.6 * span('skinny_cap', 0));
  assert.ok(span('calligraphy_cap', 90) > 2 * span('calligraphy_cap', 0));
});

test('the web host passes the same relief map to oil and knife and isolates mirrored strokes', async () => {
  const {EsenhoModule, EsenhoScreenHost} = require('../src/esenho');
  const host = new EsenhoScreenHost();
  host.canvasActor = new EsenhoModule(require.resolve('../plugins/canvas.wasm'));
  host.canvasActor.exports.w_init(256, 100);
  host.syncBrushParams(host.canvasActor);
  host.setBrushParam('size', 28);
  host.setBrushParam('symmetry', 1);
  host.strokeReplay = true;
  for (const name of ['impasto_oil', 'impasto_knife']) {
    const bytes = require('node:fs').readFileSync(require.resolve(`../plugins/brushes/${name}.wasm`));
    const brush = await host.loadWasmBrush(name, bytes);
    host.selectWasmBrush(name);
    if (name === 'impasto_knife') {
      brush.setParam(0, 0);
      brush.setParam(1, 100);
      brush.setParam(2, 0);
    }
    const height = () => host.getHeightMap().reduce((total, value) => total + value, 0);
    const before = height();
    host.sendStroke(28, 50, 28, 50, 0, 0, 0xff405080, 1, 0, 0);
    host.sendStroke(94, 50, 28, 50, 1, 0, 0xff405080, 1, 0, 0);
    host.sendStroke(94, 50, 94, 50, 2, 0, 0xff405080, 1, 0, 0);
    if (name === 'impasto_oil') {
      assert.ok(height() > before);
      assert.ok(host.getHeightMap().some((level, index) => level && index % 256 > 180));
      assert.ok(host.getHeightMap().every((level, index) => !level || Math.abs(index % 256 - 128) > 8));
    } else assert.ok(height() < before);
  }
});

for (const name of NATURAL_BRUSHES) test(`${name}: pressure, opacity, eraser, edges and lifecycle`, () => {
  const b = loadBrush(name);
  if (name === "watercolor_bleed") b.api.w_brush_set_param(1,0); // Disable intentional fringe darkening for the hue invariant.
  b.stroke({pressure: 0});
  assert.equal(alphaMass(b.pixels), 0, 'zero pressure must not paint');
  b.stroke({color: 0x00304080});
  assert.equal(alphaMass(b.pixels), 0, 'transparent color must not paint');
  b.stroke({pressure: 0.2}); const light = alphaMass(b.pixels);
  b.pixels.fill(0); b.stroke({pressure: 1}); const heavy = alphaMass(b.pixels);
  assert.ok(heavy > light && light > 0, `${name} pressure: ${heavy} > ${light}`);
  for (const p of b.pixels) if (p >>> 24) assert.equal(p & 0xffffff, 0x304080, 'transparent substrate must preserve pigment hue');
  const first = b.pixels.slice();
  b.pixels.fill(0); b.stroke({pressure: 1});
  assert.deepEqual(b.pixels, first, 'a new stroke must restore its paint charge');
  b.pixels.fill(0xff304080); b.stroke({color: 0x00304080, eraser: 1});
  assert.ok(b.pixels.every(p => p === 0xff304080), 'transparent eraser must not erase');
  b.stroke({eraser: 1});
  assert.ok(alphaMass(b.pixels) < 255 * b.pixels.length);
  for (const p of b.pixels) if (p >>> 24) assert.equal(p & 0xffffff, 0x304080, 'erasing must preserve straight RGB');
  for (const [x,y] of [[-15,-15],[0,0],[319,99],[340,110]]) b.dab(x,y,25,1);
  assert.ok(b.guard.subarray(0,16).every(p=>p===0x12563478));
  assert.ok(b.guard.subarray(b.guard.length-16).every(p=>p===0x12563478));
  b.api.w_brush_set_param(-1, -1000); b.api.w_brush_set_param(1000, 1000);
  for (let i=0;i<b.info.params.length;i++) {
    b.api.w_brush_set_param(i, -10000); b.dab(40,40);
    b.api.w_brush_set_param(i, 10000); b.dab(40,40);
  }
});

test('transparent layers blend without dark rims', () => {
  const b=loadBrush('dip_pen');
  b.begin(0x80304080); b.dab(70,50,16,1,0x80304080); b.dab(70,50,16,1,0x80304080);
  for(const p of b.pixels) if(p>>>24) assert.equal(p&0xffffff,0x304080);
});

function markerLine(name, {step = 2, speed = 0.4, vertical = false, params = {}} = {}) {
  const brush = loadBrush(name, 320, 320);
  for (const [index, value] of Object.entries(params)) brush.api.w_brush_set_param(Number(index), value);
  brush.begin(0xff304080, 30, 30);
  for (let position = 30; position <= 270; position += step) {
    brush.dab(vertical ? 30 : position, vertical ? position : 30, 15, 1, 0xff304080, 0, 0, speed);
  }
  brush.api.w_brush_stroke_end();
  return brush.pixels;
}

test('poster nib keeps its orientation through changes in stroke direction', () => {
  const horizontal = alphaMass(markerLine('poster_marker'));
  const vertical = alphaMass(markerLine('poster_marker', {vertical: true}));
  assert.ok(vertical > 2 * horizontal);
  assert.ok(alphaMass(markerLine('poster_marker', {params: {1: 90}})) > 2 * horizontal);
  assert.ok(alphaMass(markerLine('poster_marker', {params: {2: 50}})) > 1.5 * horizontal);
});

for (const name of ['poster_marker', 'chisel_marker', 'dry_marker']) {
  test(`${name}: ink depends on speed and absorbency, not sample count`, () => {
    const dense = alphaMass(markerLine(name, {step: 0.5}));
    const sparse = alphaMass(markerLine(name, {step: 6}));
    assert.ok(Math.abs(dense / sparse - 1) < 0.04);
    assert.ok(alphaMass(markerLine(name, {speed: 0.1})) > alphaMass(markerLine(name, {speed: 2})));
    const area = absorbency => markerLine(name, {params: {3: absorbency}}).filter(pixel => pixel >>> 24).length;
    assert.ok(area(100) > area(0));
    assert.equal(alphaMass(markerLine(name, {params: {0: 0}})), 0);
  });
}

test('dry felt loses ink along a stroke and leaves distinct fiber tracks', () => {
  const pixels = markerLine('dry_marker');
  const band = start => alphaMass(pixels.filter((pixel, index) => index % 320 >= start && index % 320 < start + 20));
  assert.ok(band(60) > 1.5 * band(220));
  assert.ok(alphaMass(markerLine('dry_marker', {params: {4: 0}})) > alphaMass(pixels));
  assert.ok(alphaMass(markerLine('dry_marker', {params: {5: 0}})) > alphaMass(pixels));
});

test('alcohol marker deepens successive coats on paper without covering black lettering', () => {
  const brush = loadBrush('chisel_marker');
  brush.pixels.fill(0xffffffff);
  const center = 50 * brush.width + 150;
  brush.pixels[center + 1] = 0xff000000;
  brush.stroke();
  const first = brush.pixels[center] & 255;
  brush.stroke();
  assert.ok(first < 255 && (brush.pixels[center] & 255) < first);
  assert.equal(brush.pixels[center + 1], 0xff000000);
});
test('paper stays in canvas space; new coats accumulate', () => {
  const b=loadBrush('graphite_pencil'); b.stroke({pressure:.5}); const first=b.pixels.slice();
  b.stroke({pressure:.5});
  for(let i=0;i<first.length;i++) {
    if(!(first[i]>>>24)) assert.equal(b.pixels[i]>>>24,0, 'paper holes must not crawl between strokes');
    else assert.ok((b.pixels[i]>>>24)>=(first[i]>>>24));
  }
});
test('distinct dry materials produce distinct deposition', () => {
  const hashes = new Set();
  for(const name of NATURAL_BRUSHES.slice(0,4)) { const b=loadBrush(name); b.stroke(); hashes.add(require('node:crypto').createHash('sha256').update(Buffer.from(b.pixels.buffer,b.pixels.byteOffset,b.pixels.byteLength)).digest('hex')); }
  assert.equal(hashes.size,4);
});
test('pickup transports existing paint; no opacity increase from opaque substrate', () => {
  const b=loadBrush('gouache_flat');
  b.api.w_brush_set_param(2,100);
  for(let y=0;y<b.height;y++) for(let x=0;x<120;x++) b.pixels[y*b.width+x]=0xffff0000;
  b.stroke({color:0x80304080});
  assert.ok(b.pixels.some((p,i)=> i%b.width>150 && p>>>24 && (p&0xffffff)!==0x304080),'picked pigment must travel to a transparent area');
});
test('natural preset calibrations preserve intentional technical and FX behavior', () => {
  for (const id of ['pencil','soft_pencil','conte','charcoal','hard_charcoal','pastel','watercolor','oil']) {
    assert.equal(presets[id].tex_scale_with_size,0, id+' paper must not scale with the tip');
    assert.ok(!presets[id].scatter,id+' must not scatter its centerline');
  }
  assert.equal(presets.mech_pencil.pressure_size,0);
  assert.equal(presets.precision_liner.pressure_size,0);
  assert.equal(presets.clear_water_wash.opacity,0);
  assert.equal(presets.solid_vector.isVectorPure,true);
  assert.equal(presets.studio_inker.dynamics.velocityScaling,presets.studio_inker.velocity);
  assert.equal(presets.wet_acrylic.wet.wetness,presets.wet_acrylic.wetness);
});

for (const name of NATURAL_BRUSHES.slice(0, 10)) test(`${name}: fine tips retain coverage and respond to size`, () => {
  let previous = 0;
  for (const radius of [0.5, 1, 2, 4]) {
    const b = loadBrush(name);
    b.stroke({ radius, y: 50.37 });
    const mass = alphaMass(b.pixels);
    assert.ok(mass > previous, `${name}: radius ${radius} must increase pigment coverage`);
    previous = mass;
    b.pixels.fill(0);
    b.stroke({ radius, pressure: 0, y: 50.37 });
    assert.equal(alphaMass(b.pixels), 0);
  }
});

test('fine oil fibers stay within the small tip footprint', () => {
  const b = loadBrush('bristle_oil');
  b.stroke({ radius: 0.5, y: 50.37 });
  const rows = new Set();
  b.pixels.forEach((p, i) => { if (p >>> 24) rows.add(Math.floor(i / b.width)); });
  assert.ok(rows.size > 0 && rows.size <= 3, `one-pixel oil tip painted ${rows.size} rows`);
});

test('fine dry materials keep distinct pigment deposition', () => {
  const hashes = new Set();
  for (const name of NATURAL_BRUSHES.slice(0, 4)) {
    const b = loadBrush(name);
    b.stroke({ radius: 0.5, y: 50.37 });
    hashes.add(require('node:crypto').createHash('sha256').update(Buffer.from(b.pixels.buffer, b.pixels.byteOffset, b.pixels.byteLength)).digest('hex'));
  }
  assert.equal(hashes.size, 4);
});
