const test = require('node:test');
const assert = require('node:assert/strict');
const presets = require('../src/presets_data').CURATED_BRUSH_PRESETS;

test('drawing, painting, blending and erasing presets do not impose a fixed surface mask',()=>{
  for(const p of Object.values(presets)) {
    if(!p.category || ['fx','texture'].includes(p.category) || p.id==='salt_bloom_wash' || p.id==='watercolor_granulating') continue;
    assert.ok(!p.tex_mode, `${p.id}: fixed mask must be disabled`);
    assert.ok(!p.texture || p.texture==='none',`${p.id}: background texture must be unset`);
  }
  for(const id of ['conte','pastel','charcoal','pencil']) assert.ok(presets[id].grain>0,`${id}: dry pigment keeps granulation`);
  assert.equal(presets.smudge.grain,0,'a finger moves pigment without adding grain');
  assert.ok(Object.values(presets).some(p=>p.category==='fx' && p.texture==='manga_dots'));
});
