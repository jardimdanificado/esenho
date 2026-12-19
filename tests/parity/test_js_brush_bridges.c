#include "esenho_core.h"
#include "quadro.h"

#include <assert.h>
#include <math.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static uint32_t px_at(int x, int y) {
    int32_t id = ec_layer_get_active();
    int32_t w = ec_layer_get_width(id), h = ec_layer_get_height(id);
    const uint32_t *p = ec_layer_get_pixels(id);
    assert(p && x >= 0 && y >= 0 && x < w && y < h);
    return p[y * w + x];
}

static void fill_active(uint32_t color) {
    int32_t id = ec_layer_get_active();
    int32_t w = ec_layer_get_width(id), h = ec_layer_get_height(id);
    uint32_t *p = ec_layer_get_pixels(id);
    assert(p);
    for (int32_t i = 0; i < w * h; i++) p[i] = color;
}

static uint32_t argb(uint8_t a, uint8_t r, uint8_t g, uint8_t b) {
    return ((uint32_t)a << 24) | ((uint32_t)r << 16) | ((uint32_t)g << 8) | b;
}

static uint32_t abgr(uint8_t a, uint8_t r, uint8_t g, uint8_t b) {
    return ((uint32_t)a << 24) | ((uint32_t)b << 16) | ((uint32_t)g << 8) | r;
}

static void assert_null_err(const char *err, const char *ctx) {
    if (err) {
        fprintf(stderr, "FAIL [%s]: %s\n", ctx, err);
        exit(1);
    }
}

static void test_coverage_no_double_accum(void) {
    ec_init(64, 64);
    fill_active(abgr(255, 255, 255, 255));
    ec_brush_set_param(W_PARAM_SIZE, 20);
    ec_brush_set_param(W_PARAM_OPACITY, 50);
    ec_brush_set_param(W_PARAM_FLOW, 100);
    ec_brush_set_param(W_PARAM_BUILDUP, 0);
    ec_brush_set_param(W_PARAM_DAB_BLEND, 0);
    ec_brush_set_param(W_PARAM_PIGMENT_MODE, 0);

    const char *src =
        "({"
        "  renderDab(s, x, y, r, p, a, sp, col) {"
        "    if (s.coverageGeneration <= 0) throw new Error('missing generation');"
        "    for (let k = 0; k < 5; k++) {"
        "      s.blendDab(10, 10, 0xffff0000, 1.0, 0, true, false);"
        "    }"
        "    if (s.coverageTag(10, 10) !== s.coverageGeneration) throw new Error('tag mismatch');"
        "    if (s.coverageOriginal(10, 10) !== 0xffffffff) throw new Error('orig mismatch');"
        "    if (s.coverageMask(10, 10) !== 255) throw new Error('mask mismatch');"
        "    s.coverageSubpixel(10, 10, 0x12345678);"
        "    if (s.coverageSubpixel(10, 10) !== 0x12345678) throw new Error('subpixel mismatch');"
        "    s.blendDab(12, 10, 0xffff0000, 1.0, 0, false, false);"
        "    for (let k = 0; k < 4; k++) s.blendDab(12, 10, 0xffff0000, 1.0, 0, false, false);"
        "  }"
        "})";
    assert_null_err(ec_js_brush_begin(src, "{}", 0.25f), "cov.begin");
    assert_null_err(ec_js_brush_segment(0, 10, 10, 1.0f, 0, 0, argb(255, 255, 0, 0), 0, 0.01f), "cov.seg0");
    assert_null_err(ec_js_brush_segment(2, 10, 10, 1.0f, 0, 0, argb(255, 255, 0, 0), 0, 0.01f), "cov.seg2");

    uint32_t capped = px_at(10, 10);
    uint32_t buildup = px_at(12, 10);
    uint8_t cg = (uint8_t)((capped >> 8) & 255);
    uint8_t bg = (uint8_t)((buildup >> 8) & 255);
    /* Capped at ~50% red over white => G/B around 127. Uncapped 5 dabs => G/B near 8. */
    assert(cg >= 124 && cg <= 131);
    assert(bg < 20);
    printf("PASS coverage_no_double_accum (capped_g=%u buildup_g=%u)\n", cg, bg);
}

static void test_dab_blend_and_pigment(void) {
    ec_init(64, 64);
    fill_active(abgr(255, 200, 200, 200));
    ec_brush_set_param(W_PARAM_OPACITY, 100);
    ec_brush_set_param(W_PARAM_FLOW, 100);
    ec_brush_set_param(W_PARAM_DAB_BLEND, 1); /* Multiply */
    ec_brush_set_param(W_PARAM_PIGMENT_MODE, 0);

    const char *src =
        "({"
        "  renderDab(s) {"
        "    if (s.config.dabBlend !== 1) throw new Error('config.dabBlend');"
        "    s.blendDab(5, 5, 0xff808080, 1.0);" /* uses config.dabBlend = multiply */
        "    const m = s.applyDabBlend(5, 0xff808080, 0xffa0a0a0);" /* add -> ffffff */
        "    s.setPixel(6, 5, m);"
        "    const pig = s.pigmentMix(0xff0040ff, 0xffffff00, 0.5);" /* blue + yellow -> green-ish */
        "    s.setPixel(7, 5, pig);"
        "    const cov = s.mixCoverage(0xff000000, 0xffffffff, 0.5);"
        "    s.setPixel(8, 5, cov);"
        "    s.fillCircle(20, 20, 3, 0xff808080, 1.0, 1, false, false);" /* multiply circle */
        "  }"
        "})";
    assert_null_err(ec_js_brush_begin(src, "{}", 0.25f), "blend.begin");
    assert_null_err(ec_js_brush_segment(0, 5, 5, 1.0f, 0, 0, argb(255, 255, 0, 0), 0, 0.01f), "blend.seg0");
    assert_null_err(ec_js_brush_segment(2, 5, 5, 1.0f, 0, 0, argb(255, 255, 0, 0), 0, 0.01f), "blend.seg2");

    uint32_t mul = px_at(5, 5);
    uint32_t add = px_at(6, 5);
    uint32_t pig = px_at(7, 5);
    uint32_t cov = px_at(8, 5);
    uint32_t circ = px_at(20, 20);
    assert((mul & 255) >= 99 && (mul & 255) <= 102);
    assert((circ & 255) >= 99 && (circ & 255) <= 102);
    assert((add & 255) == 255 && ((add >> 8) & 255) == 255);
    uint8_t pr = (uint8_t)(pig & 255), pg = (uint8_t)((pig >> 8) & 255), pb = (uint8_t)((pig >> 16) & 255);
    /* Subtractive blue+yellow mix has green strictly dominant over red and blue. */
    assert(pg > pr && pg > pb);
    assert((cov & 255) >= 126 && (cov & 255) <= 129);
    printf("PASS dab_blend_and_pigment (mul=%u pig=rgb(%u,%u,%u) cov=%u)\n", mul & 255, pr, pg, pb, cov & 255);
}

static void test_realism_config_and_scratch(void) {
    ec_init(64, 64);
    fill_active(abgr(255, 10, 20, 30));
    ec_brush_set_type(W_MODE_SMUDGE);
    ec_brush_set_param(W_PARAM_SMUDGE, 50);
    ec_brush_set_param(W_PARAM_SIZE, 16);
    ec_brush_set_param(W_PARAM_PIGMENT_MODE, 1);
    ec_brush_set_param(60, 12); /* realism bristle count -> enables realism & coverage */
    ec_brush_set_param(67, 40); /* paper relief */

    const char *src =
        "({"
        "  strokeBegin(s) {"
        "    if (!s.realismEnabled || !s.realismCoverageEnabled) throw new Error('realism flags');"
        "    if (s.realism.length !== 20 || s.realism[2] !== 12) throw new Error('realism array');"
        "    if (s.config.pigmentMode !== 1 || s.config.size !== 16) throw new Error('config fields');"
        "    if (s.scratchPixels <= 0) throw new Error('scratchPixels missing');"
        "    s.setMaterialState({ wear: 0.42, seed: 777, contact: 0.75 });"
        "    const n = s.snapshotToScratch(0, 0, 4, 4);"
        "    if (n !== 16) throw new Error('snapshotToScratch failed');"
        "    const buf = s.readScratch(0, 4);"
        "    if (buf[0] !== 0xff0a141e) throw new Error('readScratch mismatch: ' + buf[0].toString(16));"
        "    buf[0] = 0xff336699;"
        "    s.writeScratch(0, buf);"
        "    const buf2 = s.readScratch(0, 1);"
        "    if (buf2[0] !== 0xff336699) throw new Error('writeScratch mismatch');"
        "    const rc = s.realismCoverage(0, 0, 0.1, 0.1, 10, 10, 0.3);"
        "    const rn = s.realismNoise(1.5, 2.5, 777);"
        "    const rp = s.realismPressure(0.5, 50);"
        "    if (!(rc >= 0 && rc <= 1 && rn >= 0 && rn <= 1 && rp > 0.5)) throw new Error('realism helpers');"
        "  },"
        "  renderDab(s) {"
        "    if (Math.abs(s.materialState.wear - 0.42) > 1e-4) throw new Error('wear lost');"
        "    if (s.materialState.seed !== 777) throw new Error('seed lost');"
        "    s.setPixel(2, 2, 0xff112233);"
        "  }"
        "})";
    assert_null_err(ec_js_brush_begin(src, "{}", 0.25f), "real.begin");
    assert_null_err(ec_js_brush_segment(0, 8, 8, 0.7f, 0, 0, argb(255, 200, 100, 50), 0, 0.01f), "real.seg0");
    assert_null_err(ec_js_brush_segment(2, 8, 8, 0.7f, 0, 0, argb(255, 200, 100, 50), 0, 0.01f), "real.seg2");
    assert(px_at(2, 2) == abgr(255, 0x11, 0x22, 0x33));
    printf("PASS realism_config_and_scratch\n");
}

static void test_typedarray_batch_and_clip_alphalock(void) {
    ec_init(64, 64);
    fill_active(0);
    ec_select_rect(4, 4, 8, 8, 0); /* clip to 4..11, 4..11 */
    ec_layer_set_alpha_lock(ec_layer_get_active(), 1);
    ec_brush_set_type(W_MODE_DRAW);
    ec_brush_set_param(W_PARAM_OPACITY, 100);
    ec_brush_set_param(W_PARAM_FLOW, 100);

    const char *src =
        "({"
        "  renderDab(s) {"
        "    const src = new Uint32Array(16);"
        "    src.fill(0xffff0000);"
        "    s.writeRect(2, 2, 4, 4, src, 'target', 'replace');"
        "    const out = s.readRect(2, 2, 4, 4, null, 'target');"
        "    if (out[0] !== 0) throw new Error('clip failed');"
        "    const m = new Uint8Array(4);"
        "    m[0] = 200; m[1] = 150; m[2] = 100; m[3] = 50;"
        "    s.writeMapRect(4, 4, 2, 2, m, 'water');"
        "    const rm = s.readMapRect(4, 4, 2, 2, null, 'water');"
        "    if (rm[0] !== 200 || rm[3] !== 50) throw new Error('water map mismatch');"
        "    s.writeMapRect(4, 4, 2, 2, m, 'height');"
        "    const rh = s.readMapRect(4, 4, 2, 2, null, 'height');"
        "    if (rh[1] !== 150) throw new Error('height map mismatch');"
        "    s.writeMapRect(4, 4, 2, 2, m, 'mask');"
        "    const mk = s.readMapRect(4, 4, 2, 2, null, 'mask');"
        "    if (mk[2] !== 100) throw new Error('mask map mismatch');"
        "    const tags = new Uint32Array([11, 22, 33, 44]);"
        "    s.writeRect(4, 4, 2, 2, tags, 'tags');"
        "    const rt = s.readRect(4, 4, 2, 2, null, 'tags');"
        "    if (rt[0] !== 11 || rt[3] !== 44) throw new Error('tags mismatch');"
        "  }"
        "})";
    /* Put one opaque pixel inside clip at (4,4) to verify alphaLock preserves alpha on (5,5)=0. */
    ec_layer_set_alpha_lock(ec_layer_get_active(), 0);
    ec_select_clear();
    const char *seed = "({renderDab(s){s.setPixel(4,4,0x8000ff00);}})";
    assert_null_err(ec_js_brush_begin(seed, "{}", 0.25f), "batch.seed");
    assert_null_err(ec_js_brush_segment(0, 4, 4, 1.0f, 0, 0, 0xffffffffu, 0, 0.01f), "batch.seed0");
    assert_null_err(ec_js_brush_segment(2, 4, 4, 1.0f, 0, 0, 0xffffffffu, 0, 0.01f), "batch.seed2");

    ec_select_rect(4, 4, 8, 8, 0);
    ec_layer_set_alpha_lock(ec_layer_get_active(), 1);
    assert_null_err(ec_js_brush_begin(src, "{}", 0.25f), "batch.begin");
    assert_null_err(ec_js_brush_segment(0, 4, 4, 1.0f, 0, 0, 0xffffffffu, 0, 0.01f), "batch.seg0");
    assert_null_err(ec_js_brush_segment(2, 4, 4, 1.0f, 0, 0, 0xffffffffu, 0, 0.01f), "batch.seg2");
    /* (4,4) kept alpha 0x80 with new RGB ff0000; (5,5) stayed transparent; (2,2) outside clip stayed 0. */
    assert(px_at(4, 4) == abgr(0x80, 0xff, 0x00, 0x00));
    assert(px_at(5, 5) == 0);
    assert(px_at(2, 2) == 0);
    printf("PASS typedarray_batch_and_clip_alphalock\n");
}

static void test_configurable_limits_and_subpixel_step(void) {
    ec_js_brush_reset_limits();
    ec_js_brush_limits_t lim = {0};
    ec_js_brush_get_limits(&lim);
    assert(fabsf(lim.min_step_px - 1.5f) < 1e-5f);
    assert(lim.pixel_budget == 2000000);

    const char *counter_src =
        "({"
        "  strokeBegin(s){ this.n = 0; },"
        "  renderDab(s, x, y){ this.n++; s.setPixel(0, 0, 0xff000000 | this.n); }"
        "})";
    ec_init(32, 32);
    ec_select_clear();
    ec_layer_set_alpha_lock(ec_layer_get_active(), 0);
    fill_active(0);
    ec_brush_set_param(W_PARAM_SIZE, 2);
    ec_brush_set_param(W_PARAM_OPACITY, 100);
    ec_brush_set_param(W_PARAM_FLOW, 100);
    assert_null_err(ec_js_brush_begin(counter_src, "{}", 0.05f), "lim.def.begin");
    assert_null_err(ec_js_brush_segment(0, 0, 0, 1.0f, 0, 0, 0xffffffffu, 0, 0.01f), "lim.def.s0");
    assert_null_err(ec_js_brush_segment(2, 6, 0, 1.0f, 0, 0, 0xffffffffu, 0, 0.01f), "lim.def.s2");
    uint32_t default_dabs = px_at(0, 0) & 0xffffffu;

    /* Drop min_step_px to 0.5f and min_spacing to 0.01f -> ~3x denser dabs! */
    lim.min_step_px = 0.5f;
    lim.min_spacing = 0.01f;
    lim.pixel_budget = 1500;
    lim.max_source_bytes = 2048;
    lim.memory_limit_bytes = 32 << 20;
    lim.segment_timeout_ms = 200;
    ec_js_brush_set_limits(&lim);

    ec_init(32, 32);
    ec_select_clear();
    ec_layer_set_alpha_lock(ec_layer_get_active(), 0);
    fill_active(0);
    ec_brush_set_param(W_PARAM_SIZE, 2);
    ec_brush_set_param(W_PARAM_OPACITY, 100);
    ec_brush_set_param(W_PARAM_FLOW, 100);
    assert_null_err(ec_js_brush_begin(counter_src, "{}", 0.05f), "lim.sub.begin");
    assert_null_err(ec_js_brush_segment(0, 0, 0, 1.0f, 0, 0, 0xffffffffu, 0, 0.01f), "lim.sub.s0");
    assert_null_err(ec_js_brush_segment(2, 6, 0, 1.0f, 0, 0, 0xffffffffu, 0, 0.01f), "lim.sub.s2");
    uint32_t fine_dabs = px_at(0, 0) & 0xffffffu;
    printf("  subpixel step counts: default=%u fine=%u\n", default_dabs, fine_dabs);
    assert(fine_dabs > default_dabs * 2u);

    /* Tight pixel_budget triggers clean error. */
    const char *heavy_src = "({renderDab(s){ const b = new Uint32Array(2000); s.writeRect(0, 0, 40, 40, b); }})";
    assert_null_err(ec_js_brush_begin(heavy_src, "{}", 0.25f), "lim.bud.begin");
    const char *berr = ec_js_brush_segment(0, 0, 0, 1.0f, 0, 0, 0xffffffffu, 0, 0.01f);
    assert(berr && strstr(berr, "budget") != NULL);

    /* Raising budget makes the same brush succeed. */
    lim.pixel_budget = 50000;
    ec_js_brush_set_limits(&lim);
    assert_null_err(ec_js_brush_begin(heavy_src, "{}", 0.25f), "lim.bud2.begin");
    assert_null_err(ec_js_brush_segment(0, 0, 0, 1.0f, 0, 0, 0xffffffffu, 0, 0.01f), "lim.bud2.s0");
    ec_js_brush_cancel();

    /* max_source_bytes enforced cleanly. */
    char big[2200];
    memset(big, ' ', sizeof(big) - 1);
    big[sizeof(big) - 1] = '\0';
    memcpy(big, "({renderDab(){}})", 17);
    const char *serr = ec_js_brush_begin(big, "{}", 0.25f);
    assert(serr != NULL);

    ec_js_brush_reset_limits();
    printf("PASS configurable_limits_and_subpixel_step (default=%u fine=%u)\n", default_dabs, fine_dabs);
}

static void test_render_segment_control(void) {
    ec_init(64, 64);
    ec_select_clear();
    ec_layer_set_alpha_lock(ec_layer_get_active(), 0);
    fill_active(0);
    ec_brush_set_param(W_PARAM_SIZE, 4);
    ec_brush_set_param(W_PARAM_OPACITY, 100);
    ec_brush_set_param(W_PARAM_FLOW, 100);
    ec_brush_set_symmetry(4); /* segment owns symmetry: must be called once per segment */

    const char *src =
        "({"
        "  strokeBegin(s){ this.calls = 0; },"
        "  renderSegment(s, px, py, x, y, r, p, angle, speed, col, eraser) {"
        "    if (px !== s.previousX || py !== s.previousY) throw new Error('prev mismatch');"
        "    this.calls++;"
        "    if (this.calls === 2 && (px !== 2 || py !== 3 || x !== 30 || y !== 3)) throw new Error('seg2 coords');"
        "    s.setPixel(this.calls, 0, 0xff00ff00);"
        "    s.setPixel(0, 1, 0xff000000 | this.calls);"
        "    s.strokeLine(px, py, x, y, 2, 0xffff0000, 1.0);"
        "  }"
        "})";
    assert_null_err(ec_js_brush_begin(src, "{}", 0.1f), "seg.begin");
    assert_null_err(ec_js_brush_segment(0, 2, 3, 1.0f, 0, 0, argb(255, 255, 0, 0), 0, 0.01f), "seg.p0");
    assert_null_err(ec_js_brush_segment(1, 30, 3, 0.8f, 0, 0, argb(255, 255, 0, 0), 0, 0.01f), "seg.p1");
    assert_null_err(ec_js_brush_segment(2, 30, 15, 0.5f, 0, 0, argb(255, 255, 0, 0), 0, 0.01f), "seg.p2");
    uint32_t calls = (px_at(0, 1) >> 16) & 0xffu;
    assert(calls == 3u);
    assert(px_at(1, 0) == abgr(255, 0, 255, 0));
    assert(px_at(2, 0) == abgr(255, 0, 255, 0));
    assert(px_at(3, 0) == abgr(255, 0, 255, 0));
    assert(px_at(4, 0) == 0);
    assert(px_at(16, 3) != 0);
    assert(px_at(30, 9) != 0);
    printf("PASS render_segment_control (calls=%u)\n", calls);
}

static void test_clip_mask_read(void) {
    ec_init(64, 64);
    ec_layer_set_alpha_lock(ec_layer_get_active(), 0);
    fill_active(0);
    ec_select_ellipse(20, 20, 10, 10, 0); /* cx=20, cy=20, rx=10, ry=10 -> 10..30 (21x21) */

    const char *src =
        "({"
        "  renderDab(s) {"
        "    if (!s.hasClipMask) throw new Error('expected clip mask');"
        "    if (s.clipX !== 10 || s.clipY !== 10 || s.clipWidth !== 21 || s.clipHeight !== 21) {"
        "      throw new Error('clip bounds mismatch: ' + [s.clipX,s.clipY,s.clipWidth,s.clipHeight]);"
        "    }"
        "    if (s.clipMask(20, 20) !== 1) throw new Error('center should be unclipped');"
        "    if (s.clipMask(10, 10) !== 0) throw new Error('ellipse corner should be clipped');"
        "    if (s.clipMask(2, 2) !== 0) throw new Error('outside rect should be clipped');"
        "    const buf = s.readMapRect(10, 10, 21, 21, null, 'clip');"
        "    if (buf[0] !== 0) throw new Error('readMapRect corner');"
        "    if (buf[10 * 21 + 10] !== 1) throw new Error('readMapRect center');"
        "    let threw = false;"
        "    try { s.writeMapRect(10, 10, 21, 21, buf, 'clip'); } catch (e) { threw = true; }"
        "    if (!threw) throw new Error('clip plane must be read-only');"
        "  }"
        "})";
    assert_null_err(ec_js_brush_begin(src, "{}", 0.25f), "clip.begin");
    assert_null_err(ec_js_brush_segment(0, 20, 20, 1.0f, 0, 0, 0xffffffffu, 0, 0.01f), "clip.p0");
    assert_null_err(ec_js_brush_segment(2, 20, 20, 1.0f, 0, 0, 0xffffffffu, 0, 0.01f), "clip.p2");

    ec_select_rect(5, 6, 12, 8, 0);
    const char *rect_src =
        "({"
        "  renderDab(s) {"
        "    if (s.hasClipMask) throw new Error('rect clip should not have mask');"
        "    if (s.clipMask(6, 7) !== 1 || s.clipMask(4, 7) !== 0) throw new Error('rect clipMask');"
        "    const r = s.readMapRect(4, 6, 3, 1, null, 'clip');"
        "    if (r[0] !== 0 || r[1] !== 1 || r[2] !== 1) throw new Error('rect readMapRect');"
        "  }"
        "})";
    assert_null_err(ec_js_brush_begin(rect_src, "{}", 0.25f), "clipr.begin");
    assert_null_err(ec_js_brush_segment(0, 6, 7, 1.0f, 0, 0, 0xffffffffu, 0, 0.01f), "clipr.p0");
    assert_null_err(ec_js_brush_segment(2, 6, 7, 1.0f, 0, 0, 0xffffffffu, 0, 0.01f), "clipr.p2");
    printf("PASS clip_mask_read\n");
}

static void test_random_state_and_trajectory_out(void) {
    ec_init(64, 64);
    ec_select_clear();
    ec_layer_set_alpha_lock(ec_layer_get_active(), 0);
    fill_active(0);
    ec_brush_set_param(W_PARAM_OPACITY, 100);
    ec_brush_set_param(W_PARAM_FLOW, 100);

    const char *rng_src =
        "({"
        "  renderDab(s) {"
        "    s.setRandomState(123456789);"
        "    if (s.randomState !== 123456789) throw new Error('randomState getter');"
        "    const r1 = s.random();"
        "    s.setRandomState(123456789);"
        "    const r2 = s.random();"
        "    if (r1 !== r2) throw new Error('rng not deterministic: ' + r1 + ' vs ' + r2);"
        "    s.setTrajectoryDeg(137);"
        "    if (s.trajectoryDeg !== 137) throw new Error('trajectoryDeg setter');"
        "    s.setPixel(1, 1, 0xff000000 | ((r1 * 255) | 0));"
        "  }"
        "})";
    assert_null_err(ec_js_brush_begin(rng_src, "{}", 0.25f), "out.begin1");
    assert_null_err(ec_js_brush_segment(0, 10, 10, 1.0f, 0, 0, 0xffffffffu, 0, 0.01f), "out.p0");
    assert_null_err(ec_js_brush_segment(2, 10, 10, 1.0f, 0, 0, 0xffffffffu, 0, 0.01f), "out.p2");

    /* Next stroke observes trajectory_deg=137 persisted by w_brush_dispatch_segment. */
    const char *read_traj_src =
        "({"
        "  renderDab(s) {"
        "    if (s.trajectoryDeg !== 137) throw new Error('trajectoryDeg did not persist: ' + s.trajectoryDeg);"
        "    s.setPixel(2, 2, 0xff11cc55);"
        "  }"
        "})";
    assert_null_err(ec_js_brush_begin(read_traj_src, "{}", 0.25f), "out.begin2");
    assert_null_err(ec_js_brush_segment(0, 10, 10, 1.0f, 0, 0, 0xffffffffu, 0, 0.01f), "out.2p0");
    assert_null_err(ec_js_brush_segment(2, 10, 10, 1.0f, 0, 0, 0xffffffffu, 0, 0.01f), "out.2p2");
    assert(px_at(2, 2) == abgr(255, 0x11, 0xcc, 0x55));
    printf("PASS random_state_and_trajectory_out\n");
}

int main(void) {
    test_coverage_no_double_accum();
    test_dab_blend_and_pigment();
    test_realism_config_and_scratch();
    test_typedarray_batch_and_clip_alphalock();
    test_configurable_limits_and_subpixel_step();
    test_render_segment_control();
    test_clip_mask_read();
    test_random_state_and_trajectory_out();
    printf("ALL 8 JS BRUSH BRIDGE SUITES PASSED!\n");
    return 0;
}
