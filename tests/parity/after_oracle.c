/**
 * "AFTER" oracle: pure C11 consumer of bin/core/libesenho_wagnostic.so.
 * Zero Java, zero JNI, zero Android dependencies.
 */

#include "esenho_core.h"

#include <math.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

extern void w_draw_rect(int x, int y, int w, int h, uint32_t color);
extern void w_draw_circle(int cx, int cy, int r, uint32_t color);

static inline uint32_t rgba(uint32_t r, uint32_t g, uint32_t b, uint32_t a) {
    return ((a & 255u) << 24) | ((b & 255u) << 16) | ((g & 255u) << 8) | (r & 255u);
}

static inline uint32_t argb(uint32_t r, uint32_t g, uint32_t b, uint32_t a) {
    return ((a & 255u) << 24) | ((r & 255u) << 16) | ((g & 255u) << 8) | (b & 255u);
}

static inline uint32_t float_bits(float v) {
    uint32_t bits;
    memcpy(&bits, &v, sizeof(bits));
    return bits;
}

static inline int32_t java_round(float v) {
    return (int32_t)floorf(v + 0.5f);
}

static void save_rgba(const char *dir, const char *name, int32_t w, int32_t h, const uint32_t *pixels) {
    char path[512];
    snprintf(path, sizeof(path), "%s/%s.rgba", dir, name);
    FILE *f = fopen(path, "wb");
    if (!f) { perror(path); exit(1); }
    fwrite(&w, sizeof(int32_t), 1, f);
    fwrite(&h, sizeof(int32_t), 1, f);
    fwrite(pixels, 4, (size_t)w * (size_t)h, f);
    fclose(f);
}

static void save_active_layer(const char *dir, const char *name, int32_t w, int32_t h) {
    save_rgba(dir, name, w, h, ec_layer_get_pixels(ec_layer_get_active()));
}

static void save_argb_as_rgba(const char *dir, const char *name, int32_t w, int32_t h, const uint32_t *argb_px) {
    uint32_t *tmp = (uint32_t *)malloc((size_t)w * (size_t)h * 4);
    for (int i = 0; i < w * h; i++) {
        uint32_t p = argb_px[i];
        tmp[i] = rgba((p >> 16) & 255u, (p >> 8) & 255u, p & 255u, (p >> 24) & 255u);
    }
    save_rgba(dir, name, w, h, tmp);
    free(tmp);
}

static void dump_numeric_curves(const char *dir) {
    char path[512];
    snprintf(path, sizeof(path), "%s/curves_numeric.txt", dir);
    FILE *f = fopen(path, "w");
    if (!f) { perror(path); exit(1); }

    const float xs[4] = {0.f, 0.25f, 0.6f, 1.f};
    const float ys[4] = {0.1f, 0.9f, 0.3f, 0.95f};
    const char *interp_names[3] = {"linear", "smooth", "steps"};
    const ec_curve_interp_t interps[3] = {EC_INTERP_LINEAR, EC_INTERP_SMOOTH, EC_INTERP_STEPS};
    for (int k = 0; k < 3; k++) {
        ec_curve_t c;
        ec_curve_init(&c, xs, ys, 4, interps[k]);
        for (int i = 0; i <= 40; i++) {
            float t = (float)i / 40.f;
            float v = ec_curve_value_at(&c, t);
            float m = ec_curve_map_output(v, 0.1f, 0.9f, 2.f, 48.f, 0);
            float d = ec_curve_map_output(v, 0.0f, 1.0f, 0.f, 10.f, 1);
            fprintf(f, "%s %d %08x %08x %08x\n", interp_names[k], i, float_bits(v), float_bits(m), float_bits(d));
        }
    }

    ec_curve_inputs_t in;
    ec_curve_inputs_init(&in);
    ec_curve_inputs_set_canvas_color(&in, 384.f, 256.f, argb(40, 140, 220, 255));
    ec_curve_inputs_begin(&in, 20.f, 128.f, 0.2f, 15.f, -10.f, 1.0);
    ec_curve_inputs_dab(&in, 20.f, 128.f);
    const char *names[21] = {
        "pressure", "speed", "distance", "time", "tilt", "direction", "noise",
        "pos_x", "pos_y", "radial_center", "color_r", "color_g", "color_b", "color_a", "color_luma",
        "guide_progress", "guide_index", "guide_length", "guide_curvature", "guide_bounds_x", "guide_bounds_y"
    };
    for (int step = 1; step <= 12; step++) {
        float x = 20.f + step * 28.f;
        float y = 128.f + (float)sin(step * 0.65) * 70.f;
        float p = 0.2f + 0.8f * (float)sin(step * 0.25);
        ec_curve_inputs_event(&in, x, y, p, 20.f - step * 3.f, -10.f + step * 2.f, 1.0 + step * 0.04);
        ec_curve_inputs_dab(&in, x, y);
        if (step == 6) ec_curve_inputs_set_guide(&in, 0.45f, 0.3f, 240.f, 0.72f, 0.55f, 0.25f);
        for (int j = 0; j < 21; j++) {
            ec_curve_input_t inp;
            ec_curve_input_from_name(names[j], &inp);
            float v = ec_curve_inputs_value(&in, inp, 90.f, 1, 1);
            fprintf(f, "in %d %s %08x\n", step, names[j], float_bits(v));
        }
    }
    char owner[64], tool[64];
    ec_param_scope_owner("bristle_oil", 10002, owner, sizeof(owner));
    ec_preset_canonical_tool_id("preset:inker", tool, sizeof(tool));
    fprintf(f, "scope %s %s %s %s\n",
        ec_param_scope_is_common(1) ? "true" : "false",
        ec_param_scope_is_common(3) ? "true" : "false",
        owner,
        ec_param_scope_matches("wasm:bristle_oil", "Stiffness", "bristle_oil", 10003, "Stiffness") ? "true" : "false");
    fprintf(f, "alias %s %s %s\n",
        ec_preset_canonical_id("inker"),
        ec_preset_is_alias("airbrush") ? "true" : "false",
        tool);
    fclose(f);
}

static void fill_rect_active(int w, int h, uint32_t col) {
    uint32_t *pix = ec_layer_get_pixels(ec_layer_get_active());
    for (int i = 0; i < w * h; i++) pix[i] = col;
}

static void fill_rect_box(int cw, int ch, int rx, int ry, int rw, int rh, uint32_t col) {
    uint32_t *pix = ec_layer_get_pixels(ec_layer_get_active());
    for (int y = ry; y < ry + rh && y < ch; y++) {
        if (y < 0) continue;
        for (int x = rx; x < rx + rw && x < cw; x++) {
            if (x < 0) continue;
            pix[y * cw + x] = col;
        }
    }
}

static void fill_circle(int cw, int ch, int cx, int cy, int r, uint32_t col) {
    uint32_t *pix = ec_layer_get_pixels(ec_layer_get_active());
    for (int y = cy - r; y <= cy + r; y++) {
        if (y < 0 || y >= ch) continue;
        for (int x = cx - r; x <= cx + r; x++) {
            if (x < 0 || x >= cw) continue;
            if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= r * r) {
                pix[y * cw + x] = col;
            }
        }
    }
}

static void scene_curved_stroke(const char *dir) {
    const int W = 384, H = 256;
    ec_init(W, H);
    ec_set_surface(0);
    ec_set_stroke_replay(1);
    ec_brush_reset();
    fill_rect_active(W, H, rgba(248, 245, 238, 255));

    uint32_t color_quad = rgba(24, 58, 128, 255);
    uint32_t color_argb = argb(24, 58, 128, 255);
    ec_brush_select("classic");
    ec_brush_set_type(0);
    ec_brush_set_shape(0);
    ec_brush_set_size(38.f);
    ec_brush_set_param(2, 100);
    ec_brush_set_param(3, 92);
    ec_brush_set_param(4, 100);
    ec_brush_set_param(5, 4);
    ec_brush_set_param(39, 0);
    ec_brush_set_param(40, 0);
    ec_brush_set_param(77, 0);

    ec_curve_runtime_t rt;
    ec_curve_runtime_init(&rt);

    ec_curve_binding_t b_size = {0};
    b_size.target = (ec_curve_target_t){ .id = 1, .name = "Size", .min_val = 1.f, .max_val = 100.f, .kind = EC_TARGET_SLIDER, .owner = "" };
    const float sx[4] = {0.f, 0.35f, 0.7f, 1.f}, sy[4] = {0.15f, 1.f, 0.3f, 0.9f};
    ec_curve_init(&b_size.curve, sx, sy, 4, EC_INTERP_SMOOTH);
    b_size.input = EC_INPUT_DISTANCE; b_size.scale = 120.f; b_size.repeat = 1; b_size.low = 0.15f; b_size.high = 1.f; b_size.enabled = 1;
    ec_curve_runtime_add_binding(&rt, &b_size);

    ec_curve_binding_t b_flow = {0};
    b_flow.target = (ec_curve_target_t){ .id = 4, .name = "Flow", .min_val = 1.f, .max_val = 100.f, .kind = EC_TARGET_SLIDER, .owner = "" };
    const float fx[2] = {0.f, 1.f}, fy[2] = {0.35f, 1.f};
    ec_curve_init(&b_flow.curve, fx, fy, 2, EC_INTERP_LINEAR);
    b_flow.input = EC_INPUT_PRESSURE; b_flow.scale = 1.f; b_flow.repeat = 0; b_flow.low = 0.25f; b_flow.high = 1.f; b_flow.enabled = 1;
    ec_curve_runtime_add_binding(&rt, &b_flow);

    ec_curve_binding_t b_op = {0};
    b_op.target = (ec_curve_target_t){ .id = 2, .name = "Opacity", .min_val = 1.f, .max_val = 100.f, .kind = EC_TARGET_SLIDER, .owner = "" };
    const float ox[4] = {0.f, 0.4f, 0.75f, 1.f}, oy[4] = {0.45f, 0.7f, 0.95f, 1.f};
    ec_curve_init(&b_op.curve, ox, oy, 4, EC_INTERP_STEPS);
    b_op.input = EC_INPUT_NOISE; b_op.scale = 45.f; b_op.repeat = 0; b_op.low = 0.25f; b_op.high = 1.f; b_op.enabled = 1;
    ec_curve_runtime_add_binding(&rt, &b_op);

    ec_curve_binding_t b_hard = {0};
    b_hard.target = (ec_curve_target_t){ .id = 3, .name = "Hardness", .min_val = 1.f, .max_val = 100.f, .kind = EC_TARGET_SLIDER, .owner = "classic" };
    const float hx[3] = {0.f, 0.5f, 1.f}, hy[3] = {1.f, 0.35f, 0.15f};
    ec_curve_init(&b_hard.curve, hx, hy, 3, EC_INTERP_SMOOTH);
    b_hard.input = EC_INPUT_RADIAL_CENTER; b_hard.scale = 1.f; b_hard.repeat = 0; b_hard.low = 0.2f; b_hard.high = 1.f; b_hard.enabled = 1;
    ec_curve_runtime_add_binding(&rt, &b_hard);

    float px = 28.f, py = 128.f;
    const int n = 120;
    for (int i = 0; i <= n; i++) {
        float u = (float)i / (float)n;
        float x = 28.f + u * 328.f;
        float y = 128.f + (float)sin((double)u * 3.14159265358979323846 * 3.0) * 74.f;
        float p = 0.25f + 0.75f * (float)sin((double)u * 3.14159265358979323846);
        double t = 10.0 + i * 0.02;
        int phase = (i == 0) ? 0 : (i == n ? 2 : 1);
        ec_stroke_ext_curved(&rt, phase, px, py, x, y, color_argb, color_quad, 0, java_round(p * 1000.f), 0, 0, t, -1.f);
        px = x;
        py = y;
    }
    save_active_layer(dir, "01_curved_stroke", W, H);
}

static void scene_bristle_symmetry(const char *dir) {
    const int W = 320, H = 320;
    ec_init(W, H);
    ec_set_surface(9); // WOOD
    ec_set_stroke_replay(1);
    ec_brush_reset();
    fill_rect_active(W, H, rgba(242, 236, 224, 255));
    ec_brush_select("bristle_oil");
    ec_brush_set_size(22.f);
    ec_brush_set_param(2, 78);
    ec_brush_set_procedural_opacity(0.78f);
    ec_brush_set_procedural_spacing(0.08f);
    ec_brush_set_symmetry(4);

    uint32_t color = rgba(196, 68, 42, 255);
    float px = 160.f, py = 46.f;
    for (int i = 0; i <= 48; i++) {
        float u = (float)i / 48.f;
        double ang = (double)u * 3.14159265358979323846 * 1.4;
        float rad = 114.f - u * 66.f;
        float x = 160.f + (float)cos(ang) * rad;
        float y = 160.f + (float)sin(ang) * rad;
        int p = 350 + java_round(600.f * (float)sin((double)u * 3.14159265358979323846));
        int phase = (i == 0) ? 0 : (i == 48 ? 2 : 1);
        ec_stroke_ext(phase, px, py, x, y, color, 0, p, 12, -8, -1.f);
        px = x;
        py = y;
    }
    save_active_layer(dir, "02_bristle_symmetry_wood", W, H);
}

static void scene_charcoal_watercolor(const char *dir) {
    const int W = 384, H = 256;
    ec_init(W, H);
    ec_set_surface(6); // COTTON
    ec_set_stroke_replay(1);
    ec_brush_reset();
    fill_rect_active(W, H, rgba(250, 248, 242, 255));

    ec_brush_select("watercolor_bleed");
    ec_brush_set_size(34.f);
    ec_brush_set_procedural_opacity(0.85f);
    ec_brush_set_procedural_spacing(0.10f);
    uint32_t c1 = rgba(34, 128, 168, 255);
    float px = 36.f, py = 100.f;
    for (int i = 0; i <= 40; i++) {
        float u = (float)i / 40.f;
        float x = 36.f + u * 312.f;
        float y = 92.f + (float)sin((double)u * 3.14159265358979323846 * 2.0) * 44.f;
        int phase = (i == 0) ? 0 : (i == 40 ? 2 : 1);
        ec_stroke_ext(phase, px, py, x, y, c1, 0, 500 + java_round(450.f * u), 10, 5, -1.f);
        px = x; py = y;
    }

    ec_brush_select("charcoal_chalk");
    ec_brush_set_size(20.f);
    ec_brush_set_procedural_opacity(0.92f);
    ec_brush_set_procedural_spacing(0.06f);
    uint32_t c2 = rgba(38, 30, 32, 255);
    px = 40.f; py = 188.f;
    for (int i = 0; i <= 40; i++) {
        float u = (float)i / 40.f;
        float x = 40.f + u * 304.f;
        float y = 178.f - (float)sin((double)u * 3.14159265358979323846 * 2.5) * 46.f;
        int phase = (i == 0) ? 0 : (i == 40 ? 2 : 1);
        ec_stroke_ext(phase, px, py, x, y, c2, 0, 400 + java_round(550.f * (1.f - u)), -14, 8, -1.f);
        px = x; py = y;
    }
    save_active_layer(dir, "03_watercolor_charcoal_cotton", W, H);
}

static void paint_filter_base(int W, int H) {
    ec_init(W, H);
    ec_set_surface(0);
    ec_set_stroke_replay(1);
    ec_brush_reset();
    fill_rect_active(W, H, rgba(20, 26, 48, 255));
    fill_circle(W, H, 96, 110, 62, rgba(255, 190, 64, 255));
    fill_circle(W, H, 210, 128, 70, rgba(46, 210, 224, 255));
    fill_rect_box(W, H, 130, 42, 76, 146, rgba(235, 72, 120, 255));
    fill_circle(W, H, 262, 66, 28, rgba(255, 255, 255, 255));
    ec_brush_select("classic");
    ec_brush_set_size(16.f);
    ec_brush_set_param(2, 100);
    ec_brush_set_param(3, 80);
    ec_brush_set_param(4, 100);
    for (int i = 0; i <= 24; i++) {
        float x = 24.f + i * 11.f;
        float y = 200.f - (float)sin((double)i * 0.35) * 40.f;
        int phase = (i == 0) ? 0 : (i == 24 ? 2 : 1);
        ec_stroke_ext(phase, x - 11.f, y, x, y, rgba(255, 244, 180, 255), 0, 900, 0, 0, -1.f);
    }
}

static void scene_filters(const char *dir) {
    const int W = 320, H = 240;
    paint_filter_base(W, H);
    ec_apply_filter("bloom", 140, 10);
    save_active_layer(dir, "04_filter_bloom", W, H);

    paint_filter_base(W, H);
    ec_apply_filter("halftone_dot", 8, 2);
    save_active_layer(dir, "05_filter_halftone", W, H);
}

static uint32_t *make_transform_source(int sw, int sh) {
    uint32_t *px = (uint32_t *)malloc((size_t)sw * (size_t)sh * 4);
    for (int y = 0; y < sh; y++) {
        for (int x = 0; x < sw; x++) {
            int border = (x < 4 || y < 4 || x >= sw - 4 || y >= sh - 4);
            int checker = ((x / 16) + (y / 16)) % 2 == 0;
            if (border) {
                px[y * sw + x] = argb(255, 210, 48, 255);
            } else if (hypot((double)x - sw * 0.5, (double)y - sh * 0.5) < 34.0) {
                px[y * sw + x] = argb(24, 212, 232, 220);
            } else if (checker) {
                int r = 40 + (x * 190) / sw;
                int g = 60 + (y * 160) / sh;
                px[y * sw + x] = argb((uint32_t)r, (uint32_t)g, 200, 255);
            } else {
                px[y * sw + x] = argb(245, 240, 232, 255);
            }
        }
    }
    return px;
}

static void scene_transforms(const char *dir) {
    const int SW = 128, SH = 128, W = 256, H = 256;
    uint32_t *src = make_transform_source(SW, SH);
    uint32_t *dst = (uint32_t *)calloc((size_t)W * (size_t)H, 4);

    const float persp[8] = {34.f, 52.f, 210.f, 24.f, 238.f, 218.f, 20.f, 206.f};
    memset(dst, 0, (size_t)W * (size_t)H * 4);
    ec_transform_warp_argb(src, SW, SH, persp, EC_TRANSFORM_PROJECTIVE, EC_TRANSFORM_BILINEAR, dst, W, H);
    save_argb_as_rgba(dir, "06_transform_persp_bilinear", W, H, dst);

    memset(dst, 0, (size_t)W * (size_t)H * 4);
    ec_transform_warp_argb(src, SW, SH, persp, EC_TRANSFORM_PROJECTIVE, EC_TRANSFORM_NEAREST, dst, W, H);
    save_argb_as_rgba(dir, "07_transform_persp_nearest", W, H, dst);

    const float distort[8] = {26.f, 34.f, 218.f, 62.f, 234.f, 232.f, 54.f, 198.f};
    memset(dst, 0, (size_t)W * (size_t)H * 4);
    ec_transform_warp_argb(src, SW, SH, distort, EC_TRANSFORM_DISTORT, EC_TRANSFORM_BILINEAR, dst, W, H);
    save_argb_as_rgba(dir, "08_transform_distort_bilinear", W, H, dst);

    free(dst);
    free(src);
}

static void scene_guide_stroke(const char *dir) {
    const int W = 256, H = 256;
    ec_init(W, H);
    ec_set_surface(6);
    ec_brush_reset();
    fill_rect_active(W, H, rgba(244, 240, 232, 255));

    uint32_t *target = (uint32_t *)calloc((size_t)W * (size_t)H, 4);
    uint32_t *mask = (uint32_t *)calloc((size_t)W * (size_t)H, 4);
    for (int y = 0; y < H; y++) {
        for (int x = 0; x < W; x++) {
            double d = hypot((double)x - 128.0, (double)y - 128.0);
            uint32_t a = d < 92.0 ? 255u : (d < 100.0 ? (uint32_t)((100.0 - d) / 8.0 * 255.0) : 0u);
            mask[y * W + x] = a << 24;
        }
    }

    const int count = 32;
    float pts[32 * 4];
    for (int i = 0; i < count; i++) {
        float u = (float)i / (float)(count - 1);
        pts[i * 4 + 0] = 24.f + u * 208.f;
        pts[i * 4 + 1] = 128.f + (float)sin((double)u * 3.14159265358979323846 * 2.0) * 68.f;
        pts[i * 4 + 2] = 300.f + 700.f * (float)sin((double)u * 3.14159265358979323846);
        pts[i * 4 + 3] = (i == 0) ? 0.f : (i == count - 1 ? 2.f : 1.f);
    }
    const int32_t changes[15] = {
        0, 1, 24,
        0, 3, 78,
        0, 4, 100,
        0, 2, 95,
        16, 1, 42
    };
    ec_guide_stroke(target, W, H, rgba(168, 44, 92, 255), 42u, 6, "parametric",
                    pts, count * 4, changes, 15, 0, 0, 1, 0, mask, 0, 0);
    save_active_layer(dir, "09_guide_stroke_clip", W, H);
    free(target);
    free(mask);
}

int main(int argc, char **argv) {
    if (argc < 2) return 1;
    const char *dir = argv[1];
    dump_numeric_curves(dir);
    scene_curved_stroke(dir);
    scene_bristle_symmetry(dir);
    scene_charcoal_watercolor(dir);
    scene_filters(dir);
    scene_transforms(dir);
    scene_guide_stroke(dir);
    ec_state_t st;
    ec_get_state(&st);
    printf("AfterOracle done (brushes=%d filters=%d state=%ux%u fmt=R%ub@%u) -> %s\n",
           ec_brush_count(), ec_filter_count(), st.width, st.height, st.r_bits, st.r_shift, dir);
    return 0;
}
