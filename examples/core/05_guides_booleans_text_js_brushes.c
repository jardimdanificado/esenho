#include <stdio.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <math.h>
#include "showcase_common.h"

/*
 * 05_guides_booleans_text_js_brushes.c
 *
 * Showcase of Esenho's vector, procedural JS, and typography engines:
 *   1. ALL 17 vector guide fill patterns inside stars & rings with even-odd cutouts
 *      rendered with real natural-media brushes -> out/05_all_17_fills.png
 *   2. Custom QuickJS guide fill patterns (Moire wave field + Lissajous web)
 *      with auto_clip + infinite-loop timeout guard -> out/05_js_patterns.png
 *   3. ALL 4 polygon boolean ops (UNION, INTERSECT, DIFFERENCE, XOR) on complex
 *      overlapping 5-point stars/octagons -> out/05_booleans.png
 *   4. TrueType vector text outlines (stb_truetype.h via Carlito-Bold.ttf or argv[1])
 *      filled with even-odd vector hatching + stroked with ec_guide_stroke
 *      -> out/05_vector_text.png
 *   5. Advanced QuickJS procedural brushes using the FULL surface API:
 *      - Brush A: Subtractive pigment watercolor dabber using pigmentMix,
 *        realismNoise, realismPressure, realismCoverage, setMaterialState,
 *        coverageTag/Original/Mask/Subpixel, snapshotToScratch/readScratch/
 *        writeScratch, readRect/writeRect, readMapRect/writeMapRect ("water"/"height")
 *      - Brush B: renderSegment chromatic ribbon using strokeLine, fillCircle,
 *        applyDabBlend, mixCoverage, trajectoryDeg
 *      - Plus ec_guide_stroke_js replaying Brush A along a mathematical rose curve!
 *      -> out/05_js_brushes_showcase.png
 */

static const char *fill_pattern_name(ec_fill_pattern_t p) {
    static const char *names[17] = {
        "PARALLEL", "CROSSHATCH", "TRIPLE_HATCH", "DIAMOND_HATCH",
        "CONTOUR_INSET", "CONTOUR_OUTLINE", "CONCENTRIC", "RADIAL_RAYS",
        "BRICK_GRID", "DOT_GRID", "CROSS_STIPPLE", "ORGANIC_WEAVE",
        "STIPPLING", "SCRIBBLE", "ZIGZAG", "WAVY_FLOW", "SPIRAL"
    };
    return (p >= 0 && p < 17) ? names[p] : "UNKNOWN";
}

static void make_star_poly(float cx, float cy, float r_outer, float r_inner, int pts, float rot, float *xy) {
    for (int i = 0; i < pts * 2; i++) {
        float ang = rot + (float)i * 3.1415926f / (float)pts;
        float r = (i % 2 == 0) ? r_outer : r_inner;
        xy[i * 2]     = cx + cosf(ang) * r;
        xy[i * 2 + 1] = cy + sinf(ang) * r;
    }
}

static void make_ngon_poly(float cx, float cy, float r, int sides, float rot, float *xy) {
    for (int i = 0; i < sides; i++) {
        float ang = rot + (float)i * 6.2831853f / (float)sides;
        xy[i * 2]     = cx + cosf(ang) * r;
        xy[i * 2 + 1] = cy + sinf(ang) * r;
    }
}

static void render_all_17_fills(void) {
    const int tw = 160, th = 160, cols = 6, rows = 3, pad = 10, hdr = 60;
    const int W = cols * tw + (cols + 1) * pad;
    const int H = hdr + rows * th + (rows + 1) * pad;
    ec_init(W, H);
    uint32_t *bg = ec_layer_get_pixels(ec_layer_get_active());
    sc_fill_grad_v(bg, W, H, 0, 0, W, H, sc_rgba(14, 18, 30, 255), sc_rgba(24, 30, 48, 255));
    sc_draw_text(bg, W, H, 18, 14, "TODOS OS 17 PADROES DE PREENCHIMENTO VETORIAL (ESTRELAS + EVEN-ODD)", 2, sc_rgba(248, 250, 252, 255));
    sc_draw_text(bg, W, H, 18, 38, "CADA POLIGONO COM RECORTES INTERNOS + BRUSHES NATURAIS (DIP_PEN / SUMI_INK / CHARCOAL)", 1, sc_rgba(148, 163, 184, 255));

    const char *brushes[3] = { "dip_pen", "sumi_ink", "charcoal_chalk" };
    for (int p = 0; p < 17; p++) {
        int c = p % cols, r = p / cols;
        float cx = (float)(pad + c * (tw + pad) + tw / 2);
        float cy = (float)(hdr + pad + r * (th + pad) + (th - 18) / 2);
        int tx = pad + c * (tw + pad);
        int ty = hdr + pad + r * (th + pad);

        sc_fill_rect(bg, W, H, tx, ty, tw, th, sc_rgba(245, 240, 230, 255));
        sc_rect_border(bg, W, H, tx, ty, tw, th, sc_rgba(71, 85, 105, 220));

        /* Alternate complex outer/inner even-odd shapes */
        float outer[24], hole[16];
        int o_floats = 0, h_floats = 0;
        if (p % 3 == 0) {
            make_star_poly(cx, cy, 58.0f, 28.0f, 6, -1.57f, outer);
            o_floats = 24;
            make_ngon_poly(cx, cy, 18.0f, 6, 0.0f, hole);
            h_floats = 12;
        } else if (p % 3 == 1) {
            make_ngon_poly(cx, cy, 56.0f, 8, 0.39f, outer);
            o_floats = 16;
            make_ngon_poly(cx, cy, 22.0f, 8, 0.39f, hole);
            h_floats = 16;
        } else {
            make_star_poly(cx, cy, 58.0f, 34.0f, 5, -1.57f, outer);
            o_floats = 20;
            h_floats = 0;
        }
        ec_guide_poly_t polys[2] = { { outer, o_floats }, { hole, h_floats } };
        int pcnt = h_floats > 0 ? 2 : 1;

        ec_guide_fill_config_t cfg = {
            .pattern = (ec_fill_pattern_t)p,
            .angle_deg = 25.0f + (p * 11.0f),
            .spacing = (p == EC_FILL_STIPPLING || p == EC_FILL_DOT_GRID) ? 9.5f : 10.5f,
            .overshoot = 1.0f,
            .jitter = 0.14f,
            .seed = 300 + p,
            .even_odd = 1
        };
        ec_guide_polyline_list_t list = {0};
        int32_t ok = ec_guide_generate_fill(polys, pcnt, &cfg, &list);
        if (ok && list.count > 0) {
            ec_guide_apply_fill_polylines(&list, W, H, sc_hsv(p * 21.0f + 190.0f, 0.80f, 0.34f, 255),
                                          (uint32_t)(700 + p), COTTON, brushes[p % 3], 2.9f, 100, 100, 100, 8);
        }
        ec_guide_free_polylines(&list);

        sc_fill_rect(bg, W, H, tx, ty + th - 20, tw, 20, sc_rgba(15, 23, 42, 230));
        char lbl[32];
        snprintf(lbl, sizeof(lbl), "%02d %s", p + 1, fill_pattern_name((ec_fill_pattern_t)p));
        sc_draw_text(bg, W, H, tx + 6, ty + th - 14, lbl, 1, sc_rgba(241, 245, 249, 255));
    }

    ec_force_composite();
    ec_save_composite_png("out/05_all_17_fills.png");
    printf("saved out/05_all_17_fills.png (%dx%d)\n", W, H);
}

static void render_js_fill_patterns(void) {
    const int W = 900, H = 440;
    ec_init(W, H);
    uint32_t *p = ec_layer_get_pixels(ec_layer_get_active());
    sc_fill_grad_v(p, W, H, 0, 0, W, H, sc_rgba(10, 14, 24, 255), sc_rgba(18, 24, 42, 255));
    sc_draw_text(p, W, H, 20, 14, "QUICKJS VECTOR GUIDE FILL PATTERNS (AUTO_CLIP + TIMEOUT GUARD)", 2, sc_rgba(248, 250, 252, 255));

    float oct1[16], oct2[16];
    make_ngon_poly(225, 235, 175, 12, 0.0f, oct1);
    make_ngon_poly(675, 235, 175, 12, 0.0f, oct2);
    ec_guide_poly_t g1 = { oct1, 16 }, g2 = { oct2, 16 };
    ec_guide_fill_config_t cfg = { .spacing = 10.0f, .angle_deg = 0.0f, .jitter = 0.0f, .seed = 77, .even_odd = 1 };

    /* Pattern 1: Op-art warped Moire wave field */
    const char *js_moire =
        "const out = [];\n"
        "for (let y = bounds.top - 20; y <= bounds.bottom + 20; y += params.spacing) {\n"
        "  const pts = [];\n"
        "  for (let x = bounds.left - 20; x <= bounds.right + 20; x += 6) {\n"
        "    const dx = x - bounds.cx, dy = y - bounds.cy;\n"
        "    const d = Math.hypot(dx, dy);\n"
        "    const warp = Math.sin(d * 0.065) * 14;\n"
        "    pts.push({ x: x, y: y + warp, pressure: 0.4 + 0.6 * (0.5 + 0.5 * Math.cos(d * 0.05)) });\n"
        "  }\n"
        "  out.push(pts);\n"
        "}\n"
        "return out;\n";

    /* Pattern 2: Lissajous harmonic web */
    const char *js_liss =
        "const out = [];\n"
        "const r = Math.min(bounds.width, bounds.height) * 0.52;\n"
        "for (let layer = 0; layer < 4; layer++) {\n"
        "  const pts = [];\n"
        "  const a = 3 + layer, b = 4 + (layer % 2);\n"
        "  const phase = layer * 0.55;\n"
        "  for (let i = 0; i <= 260; i++) {\n"
        "    const t = i / 260 * Math.PI * 2;\n"
        "    const x = bounds.cx + Math.sin(a * t + phase) * r;\n"
        "    const y = bounds.cy + Math.cos(b * t) * r;\n"
        "    pts.push([x, y, 0.5 + 0.5 * Math.sin(t * 6)]);\n"
        "  }\n"
        "  out.push(pts);\n"
        "}\n"
        "return out;\n";

    char err[256] = {0};
    ec_guide_polyline_list_t l1 = {0}, l2 = {0}, l_bad = {0};
    int32_t ok1 = ec_guide_generate_fill_js(&g1, 1, js_moire, &cfg, 1, 500, &l1, err, sizeof(err));
    printf("js_pattern(moire) ok=%d lines=%d err='%s'\n", ok1, l1.count, err);
    if (ok1) ec_guide_apply_fill_polylines(&l1, W, H, sc_rgba(56, 189, 248, 255), 77, 0, "felt_marker", 4.0f, 100, 100, 100, 10);
    ec_guide_free_polylines(&l1);

    int32_t ok2 = ec_guide_generate_fill_js(&g2, 1, js_liss, &cfg, 1, 500, &l2, err, sizeof(err));
    printf("js_pattern(lissajous) ok=%d lines=%d err='%s'\n", ok2, l2.count, err);
    if (ok2) ec_guide_apply_fill_polylines(&l2, W, H, sc_rgba(244, 114, 182, 255), 88, 0, "neon_glow", 3.8f, 85, 100, 100, 8);
    ec_guide_free_polylines(&l2);

    /* Timeout guard test */
    int32_t bad = ec_guide_generate_fill_js(&g1, 1, "while(true){}", &cfg, 1, 50, &l_bad, err, sizeof(err));
    printf("js_pattern(timeout guard) ok=%d err='%s'\n", bad, err);
    sc_draw_text(p, W, H, 112, 418, "OP-ART MOIRE (AUTO_CLIP)", 1, sc_rgba(56, 189, 248, 255));
    sc_draw_text(p, W, H, 560, 418, "LISSAJOUS HARMONIC WEB", 1, sc_rgba(244, 114, 182, 255));

    ec_force_composite();
    ec_save_composite_png("out/05_js_patterns.png");
}

static void render_booleans(void) {
    const int W = 920, H = 280;
    ec_init(W, H);
    uint32_t *p = ec_layer_get_pixels(ec_layer_get_active());
    sc_fill_grad_v(p, W, H, 0, 0, W, H, sc_rgba(12, 16, 26, 255), sc_rgba(20, 26, 40, 255));
    sc_draw_text(p, W, H, 20, 14, "POLYGON BOOLEANS (QUADRO_BOOLEAN.H): 5-POINT STAR vs OCTAGON", 2, sc_rgba(248, 250, 252, 255));

    const ec_bool_op_t ops[4] = { EC_BOOL_UNION, EC_BOOL_INTERSECT, EC_BOOL_DIFFERENCE, EC_BOOL_XOR };
    const char *names[4] = { "UNION", "INTERSECT", "DIFFERENCE", "XOR" };
    uint32_t cols[4] = {
        sc_rgba(52, 211, 153, 255), sc_rgba(56, 189, 248, 255),
        sc_rgba(251, 146, 60, 255), sc_rgba(192, 132, 252, 255)
    };
    for (int i = 0; i < 4; i++) {
        float cx = (float)(120 + i * 226), cy = 148.0f;
        float a[20], b[16];
        make_star_poly(cx - 22, cy - 8, 72, 34, 5, -1.57f, a);
        make_ngon_poly(cx + 26, cy + 12, 62, 8, 0.2f, b);
        ec_guide_polyline_list_t blist = {0};
        int32_t nc = ec_guide_boolean_multi(ops[i], a, 10, b, 8, &blist);
        int32_t total_v = 0;
        for (int32_t c = 0; c < nc; c++) total_v += blist.lines[c].count;
        printf("boolean %-10s -> %d contour(s), %d verts\n", names[i], nc, total_v);
        if (nc > 0) {
            ec_select_clear();
            for (int32_t c = 0; c < nc; c++) {
                int32_t vn = blist.lines[c].count;
                if (vn < 3) continue;
                float *xy = malloc((size_t)vn * 2u * sizeof(float));
                for (int32_t k = 0; k < vn; k++) {
                    xy[k * 2]     = blist.lines[c].points[k].x;
                    xy[k * 2 + 1] = blist.lines[c].points[k].y;
                }
                double area = 0.0;
                for (int32_t k = 0; k < vn; k++) {
                    int32_t nk = (k + 1) % vn;
                    area += (double)blist.lines[c].points[k].x * blist.lines[c].points[nk].y
                          - (double)blist.lines[c].points[nk].x * blist.lines[c].points[k].y;
                }
                /* CCW (area >= 0) = outer boundary (replace/add), CW (area < 0) = hole (subtract) */
                int32_t op_m = (c == 0) ? 0 : (area >= 0.0 ? 1 : 2);
                ec_guide_poly_to_selection(xy, vn, op_m);
                free(xy);
            }
            ec_fill_selection(cols[i]);
            ec_select_clear();
            ec_guide_free_polylines(&blist);
        }
        sc_draw_text(p, W, H, (int)cx - 32, 250, names[i], 1, cols[i]);
    }
    ec_force_composite();
    ec_save_composite_png("out/05_booleans.png");
}

static void render_vector_text(const char *ttf_path) {
    printf("text backend available: %d\n", ec_guide_text_has_backend());
    if (!ttf_path) return;
    if (ec_guide_text_load_font(ttf_path) != 1) {
        printf("could not load font: %s\n", ttf_path);
        return;
    }

    char err[256] = {0};
    ec_guide_polyline_list_t tlist = {0};
    int32_t ok = ec_guide_text_to_polylines("ESENHO", 42, 48, 220.0f, 0.7f, &tlist, err, sizeof(err));
    printf("text_to_polylines('ESENHO') ok=%d contours=%d err='%s'\n", ok, tlist.count, err);
    if (!ok || tlist.count == 0) { ec_guide_text_unload_font(); return; }

    const int W = 920, H = 300;
    ec_init(W, H);
    uint32_t *bg = ec_layer_get_pixels(ec_layer_get_active());
    sc_fill_grad_v(bg, W, H, 0, 0, W, H, sc_rgba(12, 16, 28, 255), sc_rgba(24, 28, 52, 255));
    sc_draw_text(bg, W, H, 24, 14, "STB_TRUETYPE VECTOR OUTLINES + EVEN-ODD GUIDE HATCH + NEON GUIDE STROKE", 1, sc_rgba(148, 163, 184, 255));

    /* Convert all glyph contours to ec_guide_poly_t array & fill with WAVY_FLOW */
    ec_guide_poly_t *polys = calloc((size_t)tlist.count, sizeof(ec_guide_poly_t));
    float **bufs = calloc((size_t)tlist.count, sizeof(float *));
    for (int i = 0; i < tlist.count; i++) {
        int m = tlist.lines[i].count;
        bufs[i] = malloc((size_t)(m * 2) * sizeof(float));
        for (int j = 0; j < m; j++) {
            bufs[i][j * 2]     = tlist.lines[i].points[j].x;
            bufs[i][j * 2 + 1] = tlist.lines[i].points[j].y;
        }
        polys[i].xy = bufs[i];
        polys[i].float_count = m * 2;
    }

    ec_guide_fill_config_t cfg = {
        .pattern = EC_FILL_WAVY_FLOW, .angle_deg = 22.0f, .spacing = 7.5f,
        .overshoot = 0.0f, .jitter = 0.08f, .seed = 123, .even_odd = 1
    };
    ec_guide_polyline_list_t flist = {0};
    if (ec_guide_generate_fill(polys, tlist.count, &cfg, &flist)) {
        ec_guide_apply_fill_polylines(&flist, W, H, sc_rgba(56, 189, 248, 255),
                                      123, 0, "felt_marker", 3.0f, 100, 95, 95, 10);
        ec_guide_free_polylines(&flist);
    }

    /* Stroke every glyph outline with ec_guide_stroke (neon_glow!) */
    int32_t l_out = ec_layer_add();
    ec_layer_select(l_out);
    ec_layer_set_blend_mode(l_out, W_LAYER_BLEND_ADD);
    uint32_t *tmp_px = calloc((size_t)W * (size_t)H, sizeof(uint32_t));
    for (int i = 0; i < tlist.count; i++) {
        int m = tlist.lines[i].count;
        if (m < 2) continue;
        float *xypm = malloc((size_t)(m * 4) * sizeof(float));
        for (int j = 0; j < m; j++) {
            xypm[j * 4 + 0] = tlist.lines[i].points[j].x;
            xypm[j * 4 + 1] = tlist.lines[i].points[j].y;
            xypm[j * 4 + 2] = 850.0f;
            xypm[j * 4 + 3] = (j == 0) ? 0.0f : (j == m - 1 ? 2.0f : 1.0f);
        }
        ec_guide_stroke(tmp_px, W, H, sc_rgba(244, 114, 182, 255), (uint32_t)(500 + i), 0,
                        "neon_glow", xypm, m * 4, NULL, 0, 0, 0, 0, 0, NULL, 0, 0);
        free(xypm);
    }
    free(tmp_px);

    for (int i = 0; i < tlist.count; i++) free(bufs[i]);
    free(bufs);
    free(polys);
    ec_guide_free_polylines(&tlist);
    ec_guide_text_unload_font();

    ec_force_composite();
    ec_save_composite_png("out/05_vector_text.png");
    printf("saved out/05_vector_text.png (%dx%d)\n", W, H);
}

static void render_js_brushes_showcase(void) {
    /* Brush A: full realism + subtractive pigmentMix + scratch + water/height planes */
    const char *brush_pigment =
        "({"
        "  strokeBegin(s, x, y) {\n"
        "    s.setMaterialState({ wear: 0.15, seed: 2026, contact: 0.85 });\n"
        "    s.snapshotToScratch(0, 0, 8, 8);\n"
        "    const sb = s.readScratch(0, 4);\n"
        "    s.writeScratch(0, sb);\n"
        "  },\n"
        "  renderDab(s, x, y, r, p, a, sp, col) {\n"
        "    const count = (s.params && s.params.bristles) ? s.params.bristles : 10;\n"
        "    const alt = 0xfffbbf24;\n"
        "    const noise = s.realismNoise(x * 0.08, y * 0.08, s.materialState.seed || 7);\n"
        "    const pr = s.realismPressure(p, 50);\n"
        "    const mixed = s.pigmentMix(col, alt, noise * 0.65);\n"
        "    for (let i = 0; i < count; i++) {\n"
        "      const ang = (i / count) * Math.PI * 2 + a * 0.2;\n"
        "      const dist = r * (0.2 + 0.75 * s.random()) * pr;\n"
        "      const bx = x + Math.cos(ang) * dist;\n"
        "      const by = y + Math.sin(ang) * dist;\n"
        "      const cov = s.realismCoverage(bx, by, Math.cos(a), Math.sin(a), r, r, 0.35);\n"
        "      s.fillCircle(bx, by, Math.max(1.8, r * 0.24 * (0.5 + cov)), mixed, 0.68, s.config.dabBlend || 0, true, true);\n"
        "    }\n"
        "    /* Batch map plane write: deposit moisture & relief height */\n"
        "    const ix = Math.max(0, Math.floor(x - 4)), iy = Math.max(0, Math.floor(y - 4));\n"
        "    const wmap = s.readMapRect(ix, iy, 8, 8, undefined, 'water');\n"
        "    for (let k = 0; k < wmap.length; k++) wmap[k] = Math.min(255, wmap[k] + 40);\n"
        "    s.writeMapRect(ix, iy, 8, 8, wmap, 'water');\n"
        "  }\n"
        "})";

    /* Brush B: renderSegment chromatic ribbon using strokeLine + applyDabBlend + mixCoverage */
    const char *brush_ribbon =
        "({"
        "  renderSegment(s, x0, y0, x1, y1, r, p, a, sp, col) {\n"
        "    s.setTrajectoryDeg(Math.round(a * 180 / Math.PI));\n"
        "    const glow = s.applyDabBlend(5, col, 0xff38bdf8);\n"
        "    const mid = s.mixCoverage(col, glow, 0.55);\n"
        "    const w = Math.max(2, r * (0.35 + 0.65 * p));\n"
        "    s.strokeLine(x0, y0, x1, y1, w * 1.4, col, 0.45, 5, false, false);\n"
        "    s.strokeLine(x0, y0, x1, y1, w * 0.55, mid, 0.92, 0, false, false);\n"
        "    s.fillCircle(x1, y1, w * 0.35, 0xffffffff, 0.85, 5, false, false);\n"
        "  }\n"
        "})";

    const int W = 960, H = 480;
    ec_init(W, H);
    uint32_t *bg = ec_layer_get_pixels(ec_layer_get_active());
    sc_fill_grad_v(bg, W, H, 0, 0, W, H, sc_rgba(12, 16, 28, 255), sc_rgba(22, 28, 46, 255));
    sc_draw_text(bg, W, H, 20, 14, "QUICKJS PROCEDURAL BRUSH SHOWCASE (FULL SURFACE API)", 2, sc_rgba(248, 250, 252, 255));

    /* Left: Brush A live stroke (pigmentMix + realism + map planes) */
    ec_brush_reset();
    ec_brush_set_size(42.0f);
    ec_brush_set_param(W_PARAM_PIGMENT_MODE, 1);
    ec_brush_set_param(60, 14); /* realism bristle count */
    ec_brush_set_param(67, 45); /* paper relief */
    const char *e1 = ec_js_brush_begin(brush_pigment, "{\"bristles\":12}", 0.16f);
    printf("js_brush_A(pigment+realism) begin: %s\n", e1 ? e1 : "OK");
    if (!e1) {
        ec_js_brush_set_param("bristles", 16);
        ec_js_brush_segment(0, 60, 190, 0.5f, 0, 0, sc_argb(255, 29, 78, 216), 0, 0.016f);
        for (int i = 1; i <= 36; i++) {
            float t = (float)i / 36.0f;
            float x = 60 + t * 380;
            float y = 190 + sinf(t * 6.28318f) * 65.0f;
            float p = 0.35f + 0.65f * sinf(t * 3.14159f);
            ec_js_brush_segment(i == 36 ? 2 : 1, x, y, p, 0, 0, sc_argb(255, 29, 78, 216), 0, 0.016f);
        }
        ec_js_brush_cancel();
    }
    sc_draw_text(bg, W, H, 60, 290, "A: PIGMENTMIX + REALISM + WATER MAP", 1, sc_rgba(251, 191, 36, 255));

    /* Right: Brush B renderSegment ribbon */
    ec_brush_set_size(28.0f);
    const char *e2 = ec_js_brush_begin(brush_ribbon, "{}", 0.12f);
    printf("js_brush_B(renderSegment ribbon) begin: %s\n", e2 ? e2 : "OK");
    if (!e2) {
        ec_js_brush_segment(0, 510, 190, 0.4f, 0, 0, sc_argb(255, 244, 114, 182), 0, 0.016f);
        for (int i = 1; i <= 40; i++) {
            float t = (float)i / 40.0f;
            float x = 510 + t * 390;
            float y = 190 + sinf(t * 9.424778f) * 60.0f;
            float p = 0.3f + 0.7f * sinf(t * 3.14159f);
            ec_js_brush_segment(i == 40 ? 2 : 1, x, y, p, 0, 0, sc_argb(255, 244, 114, 182), 0, 0.016f);
        }
        ec_js_brush_cancel();
    }
    sc_draw_text(bg, W, H, 510, 290, "B: RENDERSEGMENT CHROMATIC RIBBON", 1, sc_rgba(244, 114, 182, 255));

    /* Bottom strip: two 200x140 previews + ec_guide_stroke_js rose curve */
    uint32_t *prevA = calloc(200 * 140, sizeof(uint32_t));
    uint32_t *prevB = calloc(200 * 140, sizeof(uint32_t));
    ec_js_brush_preview(brush_pigment, "{\"bristles\":12}", prevA, 200 * 140);
    ec_js_brush_preview(brush_ribbon, "{}", prevB, 200 * 140);
    sc_fill_rect(bg, W, H, 58, 318, 204, 144, sc_rgba(240, 236, 226, 255));
    sc_blit_scaled(bg, W, H, 60, 320, 200, 140, prevA, 200, 140);
    sc_fill_rect(bg, W, H, 288, 318, 204, 144, sc_rgba(10, 14, 24, 255));
    sc_blit_scaled(bg, W, H, 290, 320, 200, 140, prevB, 200, 140);
    free(prevA);
    free(prevB);

    /* ec_guide_stroke_js replaying Brush B along a 5-petal rose curve! */
    const int rp = 120;
    float *xypm = malloc((size_t)(rp * 4) * sizeof(float));
    for (int i = 0; i < rp; i++) {
        float t = (float)i / (float)(rp - 1) * 6.2831853f;
        float rad = 60.0f * cosf(5.0f * t);
        xypm[i * 4 + 0] = 735.0f + rad * cosf(t);
        xypm[i * 4 + 1] = 390.0f + rad * sinf(t);
        xypm[i * 4 + 2] = 650.0f;
        xypm[i * 4 + 3] = (i == 0) ? 0.0f : (i == rp - 1 ? 2.0f : 1.0f);
    }
    uint32_t *rose_buf = calloc((size_t)W * (size_t)H, sizeof(uint32_t));
    int32_t rok = ec_guide_stroke_js(rose_buf, W, H, sc_rgba(52, 211, 153, 255), 42, 0,
                                     brush_ribbon, "{}", 0.14f, NULL, 0,
                                     xypm, rp * 4, NULL, 0, 0, 0, 0, 0, NULL, 0, 0);
    free(rose_buf);
    printf("ec_guide_stroke_js(rose curve) -> %d\n", rok);
    free(xypm);
    sc_draw_text(bg, W, H, 650, 458, "ec_guide_stroke_js (ROSE)", 1, sc_rgba(52, 211, 153, 255));

    ec_force_composite();
    ec_save_composite_png("out/05_js_brushes_showcase.png");
    printf("saved out/05_js_brushes_showcase.png (%dx%d)\n", W, H);
}

int main(int argc, char **argv) {
    printf("=== 05: Vector Guides (17), JS Patterns, 4 Booleans, TTF Text & JS Brushes ===\n");
    const char *ttf = (argc > 1) ? argv[1] : "/usr/share/fonts/google-carlito-fonts/Carlito-Bold.ttf";
    render_all_17_fills();
    render_js_fill_patterns();
    render_booleans();
    render_vector_text(ttf);
    render_js_brushes_showcase();
    return 0;
}
