/**
 * Phase 2 "AFTER" oracle: zero-Java pure C11 consumer of libesenho_wagnostic.so.
 * Tests Kotlin XorWow RNG, all 17 guide fill patterns, 6 visual guide fills,
 * and QuickJS procedural brushes (preview + live stroke).
 */

#include "esenho_core.h"

#include <math.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static inline uint32_t rgba(uint32_t r, uint32_t g, uint32_t b, uint32_t a) {
    return ((a & 255u) << 24) | ((b & 255u) << 16) | ((g & 255u) << 8) | (r & 255u);
}

static inline uint32_t float_bits(float v) {
    uint32_t bits;
    memcpy(&bits, &v, sizeof(bits));
    return bits;
}

static inline float bits_float(uint32_t bits) {
    float v;
    memcpy(&v, &bits, sizeof(v));
    return v;
}

static void save_rgba(const char *dir, const char *name, int32_t w, int32_t h, const uint32_t *px) {
    char path[512];
    snprintf(path, sizeof(path), "%s/%s.rgba", dir, name);
    FILE *f = fopen(path, "wb");
    if (!f) { perror(path); exit(1); }
    fwrite(&w, sizeof(int32_t), 1, f);
    fwrite(&h, sizeof(int32_t), 1, f);
    fwrite(px, 4, (size_t)w * (size_t)h, f);
    fclose(f);
}

static void save_active(const char *dir, const char *name, int32_t w, int32_t h) {
    save_rgba(dir, name, w, h, ec_layer_get_pixels(ec_layer_get_active()));
}

static void fill_active(int w, int h, uint32_t col) {
    uint32_t *px = ec_layer_get_pixels(ec_layer_get_active());
    for (int i = 0; i < w * h; i++) px[i] = col;
}

static void dump_xorwow(const char *dir) {
    char path[512];
    snprintf(path, sizeof(path), "%s/xorwow_numeric.txt", dir);
    FILE *f = fopen(path, "w");
    const int32_t seeds[6] = {0, 1, 42, -7, 1337, 4242};
    for (int s = 0; s < 6; s++) {
        ec_xorwow_t rng;
        ec_xorwow_init(&rng, seeds[s]);
        for (int i = 0; i < 40; i++) {
            float v = ec_xorwow_next_float(&rng);
            fprintf(f, "%d %d %08x\n", seeds[s], i, float_bits(v));
        }
    }
    fclose(f);
}

static float *load_contour(const char *before_dir, int32_t *out_float_count) {
    char path[512];
    snprintf(path, sizeof(path), "%s/star_contour.txt", before_dir);
    FILE *f = fopen(path, "r");
    if (!f) { perror(path); exit(1); }
    int32_t cap = 512, n = 0;
    float *xy = (float *)malloc((size_t)cap * sizeof(float));
    uint32_t xb, yb;
    while (fscanf(f, "%x %x", &xb, &yb) == 2) {
        if (n + 2 > cap) {
            cap *= 2;
            xy = (float *)realloc(xy, (size_t)cap * sizeof(float));
        }
        xy[n++] = bits_float(xb);
        xy[n++] = bits_float(yb);
    }
    fclose(f);
    *out_float_count = n;
    return xy;
}

static void dump_guides(const char *before_dir, const char *dir) {
    int32_t float_count = 0;
    float *xy = load_contour(before_dir, &float_count);
    ec_guide_poly_t poly = { xy, float_count };

    const struct { const char *name; ec_fill_pattern_t pat; } all[17] = {
        { "PARALLEL",           EC_FILL_PARALLEL },
        { "CROSSHATCH",         EC_FILL_CROSSHATCH },
        { "TRIPLE_HATCH",       EC_FILL_TRIPLE_HATCH },
        { "DIAMOND_HATCH",      EC_FILL_DIAMOND_HATCH },
        { "CONTOUR_INSET",      EC_FILL_CONTOUR_INSET },
        { "CONTOUR_OUTLINE",    EC_FILL_CONTOUR_OUTLINE },
        { "CONCENTRIC_CIRCLES", EC_FILL_CONCENTRIC_CIRCLES },
        { "RADIAL_RAYS",        EC_FILL_RADIAL_RAYS },
        { "BRICK_GRID",         EC_FILL_BRICK_GRID },
        { "DOT_GRID",           EC_FILL_DOT_GRID },
        { "CROSS_STIPPLE",      EC_FILL_CROSS_STIPPLE },
        { "ORGANIC_WEAVE",      EC_FILL_ORGANIC_WEAVE },
        { "STIPPLING",          EC_FILL_STIPPLING },
        { "SCRIBBLE",           EC_FILL_SCRIBBLE },
        { "ZIGZAG",             EC_FILL_ZIGZAG },
        { "WAVY_FLOW",          EC_FILL_WAVY_FLOW },
        { "SPIRAL",             EC_FILL_SPIRAL },
    };

    char path[512];
    snprintf(path, sizeof(path), "%s/guide_polylines.txt", dir);
    FILE *f = fopen(path, "w");
    for (int i = 0; i < 17; i++) {
        ec_guide_fill_config_t cfg = {
            .pattern = all[i].pat,
            .angle_deg = 32.f,
            .spacing = 10.f,
            .overshoot = 2.f,
            .jitter = 0.35f,
            .seed = 4242,
            .even_odd = 0
        };
        ec_guide_polyline_list_t list = {0};
        ec_guide_generate_fill(&poly, 1, &cfg, &list);
        int32_t total = 0;
        for (int32_t li = 0; li < list.count; li++) total += list.lines[li].count;
        fprintf(f, "%s %d %d\n", all[i].name, list.count, total);
        for (int32_t li = 0; li < list.count; li++) {
            fprintf(f, "L %d\n", list.lines[li].count);
            for (int32_t pi = 0; pi < list.lines[li].count; pi++) {
                const ec_stroke_pt_t *pt = &list.lines[li].points[pi];
                fprintf(f, "%08x %08x %08x\n", float_bits(pt->x), float_bits(pt->y), float_bits(pt->pressure));
            }
        }
        ec_guide_free_polylines(&list);
    }
    fclose(f);

    const struct { const char *name; ec_fill_pattern_t pat; uint32_t col; } vis[6] = {
        { "g1_crosshatch",         EC_FILL_CROSSHATCH,         rgba(28, 62, 134, 255) },
        { "g2_organic_weave",      EC_FILL_ORGANIC_WEAVE,      rgba(182, 58, 46, 255) },
        { "g3_concentric_circles", EC_FILL_CONCENTRIC_CIRCLES, rgba(22, 122, 108, 255) },
        { "g4_radial_rays",        EC_FILL_RADIAL_RAYS,        rgba(128, 48, 148, 255) },
        { "g5_cross_stipple",      EC_FILL_CROSS_STIPPLE,      rgba(196, 112, 24, 255) },
        { "g6_spiral",             EC_FILL_SPIRAL,             rgba(40, 52, 72, 255) },
    };
    const int W = 256, H = 256;
    for (int vi = 0; vi < 6; vi++) {
        ec_guide_fill_config_t cfg = {
            .pattern = vis[vi].pat,
            .angle_deg = 32.f,
            .spacing = 10.f,
            .overshoot = 2.f,
            .jitter = 0.35f,
            .seed = 4242,
            .even_odd = 0
        };
        ec_guide_polyline_list_t list = {0};
        ec_guide_generate_fill(&poly, 1, &cfg, &list);
        ec_init(W, H);
        ec_set_surface(6);
        ec_brush_reset();
        fill_active(W, H, rgba(248, 244, 236, 255));
        ec_guide_apply_fill_polylines(&list, W, H, vis[vi].col, 4242u, 6, "parametric", 5.f, 85, 92, 100, 8);
        save_active(dir, vis[vi].name, W, H);
        ec_guide_free_polylines(&list);
    }
    free(xy);
}

static void scene_js_brush(const char *dir) {
    const char *code =
        "({"
        "strokeBegin(s){this.i=0;},"
        "renderDab(s,x,y,r,p,a,v,col){"
        "  const rr = Math.max(2, r * (0.4 + 0.6 * p));"
        "  s.fillCircle(x, y, rr, col);"
        "  const ang = this.i * 0.45;"
        "  s.strokeLine(x, y, x + Math.cos(ang)*rr*1.8, y + Math.sin(ang)*rr*1.8, 1.5, s.params.accent, 0.85);"
        "  this.i++;"
        "},"
        "strokeEnd(s){}"
        "})";
    const char *params = "{\"accent\":4294926390}";

    uint32_t preview[200 * 140];
    const char *err = ec_js_brush_preview(code, params, preview, 200 * 140);
    if (err) { fprintf(stderr, "js preview err: %s\n", err); exit(1); }
    uint32_t prev_rgba[200 * 140];
    for (int i = 0; i < 200 * 140; i++) {
        uint32_t p = preview[i];
        prev_rgba[i] = rgba((p >> 16) & 255u, (p >> 8) & 255u, p & 255u, (p >> 24) & 255u);
    }
    save_rgba(dir, "js_brush_preview", 200, 140, prev_rgba);

    const int W = 256, H = 200;
    ec_init(W, H);
    ec_set_surface(0);
    ec_brush_reset();
    fill_active(W, H, rgba(22, 26, 36, 255));
    err = ec_js_brush_begin(code, params, 0.25f);
    if (err) { fprintf(stderr, "js begin err: %s\n", err); exit(1); }
    ec_brush_set_size(22.f);
    for (int i = 0; i <= 30; i++) {
        float u = (float)i / 30.f;
        float x = 22.f + u * 212.f;
        float y = 100.f + (float)sin((double)u * 3.14159265358979323846 * 2.0) * 58.f;
        float p = 0.3f + 0.7f * (float)sin((double)u * 3.14159265358979323846);
        int phase = (i == 0) ? 0 : (i == 30 ? 2 : 1);
        err = ec_js_brush_segment(phase, x, y, p, 0, 0, rgba(72, 214, 240, 255), 0, -1.f);
        if (err) { fprintf(stderr, "js seg err: %s\n", err); exit(1); }
    }
    save_active(dir, "js_brush_stroke", W, H);
}

int main(int argc, char **argv) {
    if (argc < 3) return 1;
    dump_xorwow(argv[2]);
    dump_guides(argv[1], argv[2]);
    scene_js_brush(argv[2]);
    printf("AfterPhase2Oracle done -> %s\n", argv[2]);
    return 0;
}
