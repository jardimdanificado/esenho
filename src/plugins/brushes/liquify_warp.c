/**
 * =========================================================================
 * Liquify Warp Brush (src/plugins/brushes/liquify_warp.c)
 *
 * Real-time pixel displacement brush with 5 distortion modes:
 *   0 = Push (directional drag warp)
 *   1 = Bloat (radial outward expansion)
 *   2 = Pinch (radial inward contraction)
 *   3 = Twirl CW (clockwise vortex)
 *   4 = Twirl CCW (counter-clockwise vortex)
 *
 * Uses a local bounding-box scratch copy and premultiplied-safe bilinear
 * resampling so transparent edges never bleed dark fringes.
 * =========================================================================
 */

#include "quadro_brush_plugin.h"

#define LIQ_MAX_RADIUS 160.0f
#define LIQ_MAX_SIDE   336

static int _param_mode = 0;         /* 0=Push, 1=Bloat, 2=Pinch, 3=Twirl CW, 4=Twirl CCW */
static int _param_strength = 55;    /* 5..100 % */
static int _param_falloff = 70;     /* 10..100 % */
static int _param_pressure_mix = 1; /* 0=Fixed, 1=Pressure-scaled */

static int _has_prev = 0;
static float _prev_x = 0.0f;
static float _prev_y = 0.0f;

static uint32_t _scratch[LIQ_MAX_SIDE * LIQ_MAX_SIDE];

const char* w_brush_get_info(void) {
    return "{"
        "\"name\":\"liquify_warp\","
        "\"title\":\"Liquify Warp\","
        "\"category\":\"Distort\","
        "\"previewInk\":true,"
        "\"spacing\":0.05,"
        "\"minRadius\":6,"
        "\"maxRadius\":160,"
        "\"inputs\":[\"size\",\"pressure\",\"angle\",\"speed\",\"spacing\",\"params\"],"
        "\"params\":["
            "{\"name\":\"Mode (0:Push 1:Bloat 2:Pinch 3:CW 4:CCW)\",\"label\":\"Modo\",\"type\":\"select\",\"options\":[\"Empurrar\",\"Inflar\",\"Contrair\",\"Girar à direita\",\"Girar à esquerda\"],\"min\":0,\"max\":4,\"default\":0,\"unit\":\"\"},"
            "{\"name\":\"Strength\",\"min\":5,\"max\":100,\"default\":55,\"unit\":\"%\"},"
            "{\"name\":\"Falloff\",\"min\":10,\"max\":100,\"default\":70,\"unit\":\"%\"},"
            "{\"name\":\"Pressure Sensitivity\",\"type\":\"toggle\",\"min\":0,\"max\":1,\"default\":1,\"unit\":\"\"}"
        "]"
    "}";
}

void w_brush_init(int canvas_w, int canvas_h) {
    (void)canvas_w;
    (void)canvas_h;
    _has_prev = 0;
}

void w_brush_set_param(int param_idx, int val) {
    switch (param_idx) {
        case 0: _param_mode = (val < 0) ? 0 : (val > 4 ? 4 : val); break;
        case 1: _param_strength = (val < 5) ? 5 : (val > 100 ? 100 : val); break;
        case 2: _param_falloff = (val < 10) ? 10 : (val > 100 ? 100 : val); break;
        case 3: _param_pressure_mix = (val != 0) ? 1 : 0; break;
    }
}

void w_brush_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int is_eraser) {
    (void)pressure; (void)tilt_x; (void)tilt_y; (void)color; (void)is_eraser;
    _has_prev = 1;
    _prev_x = x;
    _prev_y = y;
}

void w_brush_stroke_end(void) {
    _has_prev = 0;
}

static inline uint32_t liq_sample_bilinear(
    const uint32_t *buf, int bw, int bh,
    int x0, int y0, float sx, float sy
) {
    float lx = sx - (float)x0;
    float ly = sy - (float)y0;
    if (lx < 0.0f) lx = 0.0f; else if (lx > (float)(bw - 1)) lx = (float)(bw - 1);
    if (ly < 0.0f) ly = 0.0f; else if (ly > (float)(bh - 1)) ly = (float)(bh - 1);

    int ix0 = (int)lx;
    int iy0 = (int)ly;
    int ix1 = (ix0 + 1 < bw) ? (ix0 + 1) : ix0;
    int iy1 = (iy0 + 1 < bh) ? (iy0 + 1) : iy0;
    float fx = lx - (float)ix0;
    float fy = ly - (float)iy0;

    float w00 = (1.0f - fx) * (1.0f - fy);
    float w10 = fx * (1.0f - fy);
    float w01 = (1.0f - fx) * fy;
    float w11 = fx * fy;

    uint32_t p00 = buf[iy0 * bw + ix0];
    uint32_t p10 = buf[iy0 * bw + ix1];
    uint32_t p01 = buf[iy1 * bw + ix0];
    uint32_t p11 = buf[iy1 * bw + ix1];

    float a00 = (float)w_color_get_a(p00);
    float a10 = (float)w_color_get_a(p10);
    float a01 = (float)w_color_get_a(p01);
    float a11 = (float)w_color_get_a(p11);

    float out_a = a00 * w00 + a10 * w10 + a01 * w01 + a11 * w11;
    if (out_a < 0.5f) return 0u;

    float pr = (float)w_color_get_r(p00) * a00 * w00 + (float)w_color_get_r(p10) * a10 * w10 +
               (float)w_color_get_r(p01) * a01 * w01 + (float)w_color_get_r(p11) * a11 * w11;
    float pg = (float)w_color_get_g(p00) * a00 * w00 + (float)w_color_get_g(p10) * a10 * w10 +
               (float)w_color_get_g(p01) * a01 * w01 + (float)w_color_get_g(p11) * a11 * w11;
    float pb = (float)w_color_get_b(p00) * a00 * w00 + (float)w_color_get_b(p10) * a10 * w10 +
               (float)w_color_get_b(p01) * a01 * w01 + (float)w_color_get_b(p11) * a11 * w11;

    float inv_a = 1.0f / out_a;
    uint32_t ir = (uint32_t)(pr * inv_a + 0.5f);
    uint32_t ig = (uint32_t)(pg * inv_a + 0.5f);
    uint32_t ib = (uint32_t)(pb * inv_a + 0.5f);
    uint32_t ia = (uint32_t)(out_a + 0.5f);

    if (ir > 255u) ir = 255u;
    if (ig > 255u) ig = 255u;
    if (ib > 255u) ib = 255u;
    if (ia > 255u) ia = 255u;
    return w_color_pack(ir, ig, ib, ia);
}

void w_brush_render_dab(
    uint32_t *pixels,
    int canvas_w,
    int canvas_h,
    float cx,
    float cy,
    float radius,
    float pressure,
    float angle_deg,
    float speed,
    uint32_t color,
    int is_eraser
) {
    (void)angle_deg; (void)speed; (void)color; (void)is_eraser;
    if (!pixels || canvas_w <= 0 || canvas_h <= 0 || radius <= 0.5f) return;

    float move_dx = _has_prev ? (cx - _prev_x) : 0.0f;
    float move_dy = _has_prev ? (cy - _prev_y) : 0.0f;
    _has_prev = 1;
    _prev_x = cx;
    _prev_y = cy;

    if (_param_mode == 0 && (move_dx * move_dx + move_dy * move_dy) < 0.0025f) {
        return;
    }

    float r = (radius > LIQ_MAX_RADIUS) ? LIQ_MAX_RADIUS : radius;
    int x0, y0, x1, y1;
    w_brush_compute_bounds((int)cx, (int)cy, (int)(r + 2.0f), canvas_w, canvas_h, &x0, &y0, &x1, &y1);
    int bw = x1 - x0;
    int bh = y1 - y0;
    if (bw <= 1 || bh <= 1 || bw > LIQ_MAX_SIDE || bh > LIQ_MAX_SIDE) return;

    for (int row = 0; row < bh; row++) {
        const uint32_t *src_row = pixels + ((y0 + row) * canvas_w + x0);
        uint32_t *dst_row = _scratch + (row * bw);
        for (int col = 0; col < bw; col++) {
            dst_row[col] = src_row[col];
        }
    }

    float eff_p = _param_pressure_mix ? ((pressure > 0.02f) ? pressure : 0.5f) : 1.0f;
    float strength = ((float)_param_strength * 0.01f) * eff_p;
    float falloff_exp = 0.6f + ((float)_param_falloff * 0.01f) * 2.2f;
    float r_sq = r * r;
    float inv_r_sq = 1.0f / r_sq;

    /* Clamp push step to avoid tearing when dragging very fast */
    float push_dx = move_dx * strength;
    float push_dy = move_dy * strength;
    float max_step = r * 0.45f;
    float step_len_sq = push_dx * push_dx + push_dy * push_dy;
    if (step_len_sq > max_step * max_step) {
        float scale = max_step / w_sqrtf(step_len_sq);
        push_dx *= scale;
        push_dy *= scale;
    }

    float radial_k = strength * 0.35f;
    float twirl_ang = strength * 0.55f * ((_param_mode == 4) ? -1.0f : 1.0f);

    for (int y = y0; y < y1; y++) {
        float dy = (float)y - cy;
        uint32_t *out_row = pixels + (y * canvas_w);
        for (int x = x0; x < x1; x++) {
            float dx = (float)x - cx;
            float dist_sq = dx * dx + dy * dy;
            if (dist_sq >= r_sq) continue;

            float w = w_brush_falloff_smooth(dist_sq, inv_r_sq);
            if (falloff_exp != 1.0f) {
                w = w_fast_powf(w, falloff_exp);
            }
            if (w <= 0.0005f) continue;

            float sx = (float)x;
            float sy = (float)y;

            switch (_param_mode) {
                case 0: /* Push */
                    sx -= push_dx * w;
                    sy -= push_dy * w;
                    break;
                case 1: /* Bloat */ {
                    float f = 1.0f - radial_k * w;
                    sx = cx + dx * f;
                    sy = cy + dy * f;
                    break;
                }
                case 2: /* Pinch */ {
                    float f = 1.0f + radial_k * w;
                    sx = cx + dx * f;
                    sy = cy + dy * f;
                    break;
                }
                case 3: /* Twirl CW */
                case 4: /* Twirl CCW */ {
                    float a = twirl_ang * w;
                    float ca = w_cosf(a);
                    float sa = w_sinf(a);
                    sx = cx + dx * ca - dy * sa;
                    sy = cy + dx * sa + dy * ca;
                    break;
                }
            }

            out_row[x] = liq_sample_bilinear(_scratch, bw, bh, x0, y0, sx, sy);
        }
    }
}
