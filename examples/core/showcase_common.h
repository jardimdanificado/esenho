#ifndef ESENHO_SHOWCASE_COMMON_H
#define ESENHO_SHOWCASE_COMMON_H

#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <stdio.h>
#include <math.h>
#include "esenho_core.h"
#include "esenho_surface.h"
#include "quadro.h"
#include "font5x7.h"

/* Quadro canvas/layer straight RGBA little-endian (R|G<<8|B<<16|A<<24) */
static inline uint32_t sc_rgba(uint8_t r, uint8_t g, uint8_t b, uint8_t a) {
    return (uint32_t)r | ((uint32_t)g << 8) | ((uint32_t)b << 16) | ((uint32_t)a << 24);
}

/* ARGB pixel format used by JS brush callbacks & *_argb functions */
static inline uint32_t sc_argb(uint8_t a, uint8_t r, uint8_t g, uint8_t b) {
    return ((uint32_t)a << 24) | ((uint32_t)r << 16) | ((uint32_t)g << 8) | (uint32_t)b;
}

static inline uint32_t sc_lerp_rgba(uint32_t c0, uint32_t c1, float t) {
    if (t < 0.0f) t = 0.0f;
    if (t > 1.0f) t = 1.0f;
    float it = 1.0f - t;
    uint8_t r = (uint8_t)((c0 & 255) * it + (c1 & 255) * t + 0.5f);
    uint8_t g = (uint8_t)(((c0 >> 8) & 255) * it + ((c1 >> 8) & 255) * t + 0.5f);
    uint8_t b = (uint8_t)(((c0 >> 16) & 255) * it + ((c1 >> 16) & 255) * t + 0.5f);
    uint8_t a = (uint8_t)(((c0 >> 24) & 255) * it + ((c1 >> 24) & 255) * t + 0.5f);
    return sc_rgba(r, g, b, a);
}

static inline void sc_blend_px(uint32_t *dst, uint32_t src) {
    uint32_t sa = (src >> 24) & 255;
    if (sa == 0) return;
    if (sa == 255) { *dst = src; return; }
    uint32_t sr = src & 255, sg = (src >> 8) & 255, sb = (src >> 16) & 255;
    uint32_t dr = *dst & 255, dg = (*dst >> 8) & 255, db = (*dst >> 16) & 255, da = (*dst >> 24) & 255;
    uint32_t inv = 255 - sa;
    uint32_t oa = sa + (da * inv + 127) / 255;
    if (oa == 0) { *dst = 0; return; }
    uint32_t or_ = (sr * sa + dr * da * inv / 255 + oa / 2) / oa;
    uint32_t og  = (sg * sa + dg * da * inv / 255 + oa / 2) / oa;
    uint32_t ob  = (sb * sa + db * da * inv / 255 + oa / 2) / oa;
    if (or_ > 255) or_ = 255;
    if (og > 255) og = 255;
    if (ob > 255) ob = 255;
    *dst = sc_rgba((uint8_t)or_, (uint8_t)og, (uint8_t)ob, (uint8_t)oa);
}

static inline void sc_fill_rect(uint32_t *buf, int w, int h, int x0, int y0, int rw, int rh, uint32_t col) {
    int x1 = x0 + rw, y1 = y0 + rh;
    if (x0 < 0) x0 = 0;
    if (y0 < 0) y0 = 0;
    if (x1 > w) x1 = w;
    if (y1 > h) y1 = h;
    for (int y = y0; y < y1; y++) {
        uint32_t *row = buf + y * w;
        for (int x = x0; x < x1; x++) sc_blend_px(&row[x], col);
    }
}

static inline void sc_fill_grad_v(uint32_t *buf, int w, int h, int x0, int y0, int rw, int rh, uint32_t top, uint32_t bot) {
    if (rh <= 0) return;
    for (int y = 0; y < rh; y++) {
        int py = y0 + y;
        if (py < 0 || py >= h) continue;
        uint32_t c = sc_lerp_rgba(top, bot, (float)y / (float)(rh > 1 ? rh - 1 : 1));
        int sx = x0 < 0 ? 0 : x0;
        int ex = x0 + rw > w ? w : x0 + rw;
        uint32_t *row = buf + py * w;
        for (int x = sx; x < ex; x++) row[x] = c;
    }
}

static inline void sc_rect_border(uint32_t *buf, int w, int h, int x0, int y0, int rw, int rh, uint32_t col) {
    sc_fill_rect(buf, w, h, x0, y0, rw, 1, col);
    sc_fill_rect(buf, w, h, x0, y0 + rh - 1, rw, 1, col);
    sc_fill_rect(buf, w, h, x0, y0, 1, rh, col);
    sc_fill_rect(buf, w, h, x0 + rw - 1, y0, 1, rh, col);
}

static inline void sc_fill_circle(uint32_t *buf, int w, int h, float cx, float cy, float r, uint32_t col) {
    int x0 = (int)floorf(cx - r - 1), x1 = (int)ceilf(cx + r + 1);
    int y0 = (int)floorf(cy - r - 1), y1 = (int)ceilf(cy + r + 1);
    if (x0 < 0) x0 = 0;
    if (y0 < 0) y0 = 0;
    if (x1 >= w) x1 = w - 1;
    if (y1 >= h) y1 = h - 1;
    for (int y = y0; y <= y1; y++) {
        for (int x = x0; x <= x1; x++) {
            float d = hypotf((float)x - cx, (float)y - cy);
            if (d <= r + 0.7f) {
                float aa = d <= r - 0.3f ? 1.0f : (r + 0.7f - d);
                if (aa < 0.0f) aa = 0.0f;
                if (aa > 1.0f) aa = 1.0f;
                uint8_t a = (uint8_t)(((col >> 24) & 255) * aa);
                sc_blend_px(&buf[y * w + x], (col & 0x00FFFFFFu) | ((uint32_t)a << 24));
            }
        }
    }
}

static inline void sc_draw_text(uint32_t *buf, int w, int h, int x, int y, const char *txt, int scale, uint32_t col) {
    if (!txt || scale < 1) return;
    int cx = x;
    for (const char *p = txt; *p; p++) {
        unsigned char ch = (unsigned char)*p;
        if (ch == '\n') { cx = x; y += 9 * scale; continue; }
        if (ch >= 128) ch = '?';
        for (int col_i = 0; col_i < 5; col_i++) {
            uint8_t bits = font5x7[ch][col_i];
            for (int row_i = 0; row_i < 7; row_i++) {
                if (bits & (1u << row_i)) {
                    sc_fill_rect(buf, w, h, cx + col_i * scale, y + row_i * scale, scale, scale, col);
                }
            }
        }
        cx += 6 * scale;
    }
}

static inline void sc_blit_scaled(
    uint32_t *dst, int dw, int dh, int dx, int dy, int rw, int rh,
    const uint32_t *src, int sw, int sh
) {
    for (int y = 0; y < rh; y++) {
        int ty = dy + y;
        if (ty < 0 || ty >= dh) continue;
        int sy = (int)((int64_t)y * sh / rh);
        if (sy >= sh) sy = sh - 1;
        for (int x = 0; x < rw; x++) {
            int tx = dx + x;
            if (tx < 0 || tx >= dw) continue;
            int sx = (int)((int64_t)x * sw / rw);
            if (sx >= sw) sx = sw - 1;
            sc_blend_px(&dst[ty * dw + tx], src[sy * sw + sx]);
        }
    }
}

static inline void sc_blit_opaque(
    uint32_t *dst, int dw, int dh, int dx, int dy,
    const uint32_t *src, int sw, int sh
) {
    for (int y = 0; y < sh; y++) {
        int ty = dy + y;
        if (ty < 0 || ty >= dh) continue;
        for (int x = 0; x < sw; x++) {
            int tx = dx + x;
            if (tx < 0 || tx >= dw) continue;
            dst[ty * dw + tx] = src[y * sw + x];
        }
    }
}

/* Draw a smooth expressive S-curve stroke with pressure & tilt modulation */
static inline void sc_stroke_scurve(
    float x0, float y0, float x1, float y1, float amp,
    int steps, uint32_t color, int min_p, int max_p, float dt
) {
    float px = x0, py = y0;
    for (int i = 0; i <= steps; i++) {
        float t = (float)i / (float)steps;
        float x = x0 + (x1 - x0) * t;
        float y = y0 + (y1 - y0) * t + sinf(t * 6.2831853f) * amp;
        float penv = sinf(t * 3.1415926f);
        int p = min_p + (int)((max_p - min_p) * penv + 0.5f);
        int tx = (int)(cosf(t * 6.2831853f) * 25.0f);
        int ty = (int)(sinf(t * 6.2831853f) * 20.0f);
        int phase = (i == 0) ? 0 : (i == steps ? 2 : 1);
        ec_stroke_ext(phase, px, py, x, y, color, 0, p, tx, ty, dt);
        px = x;
        py = y;
    }
}

/* HSV [0..360, 0..1, 0..1] to straight RGBA */
static inline uint32_t sc_hsv(float h, float s, float v, uint8_t a) {
    h = fmodf(h, 360.0f);
    if (h < 0.0f) h += 360.0f;
    float c = v * s;
    float x = c * (1.0f - fabsf(fmodf(h / 60.0f, 2.0f) - 1.0f));
    float m = v - c;
    float r = 0, g = 0, b = 0;
    if      (h < 60)  { r = c; g = x; }
    else if (h < 120) { r = x; g = c; }
    else if (h < 180) { g = c; b = x; }
    else if (h < 240) { g = x; b = c; }
    else if (h < 300) { r = x; b = c; }
    else              { r = c; b = x; }
    return sc_rgba((uint8_t)((r + m) * 255.0f), (uint8_t)((g + m) * 255.0f), (uint8_t)((b + m) * 255.0f), a);
}

/* Fill active selection properly handling binary (0/1) or 0..255 masks */
static inline int32_t sc_fill_selection(uint32_t rgba_color) {
    int32_t info[6] = {0};
    if (!ec_select_get_info(info) || !info[0]) return 0;
    int32_t active = ec_layer_get_active();
    uint32_t *pix = ec_layer_get_pixels(active);
    int32_t lw = ec_layer_get_width(active), lh = ec_layer_get_height(active);
    int32_t cx = info[1], cy = info[2], cw = info[3], ch = info[4];
    int32_t has_mask = info[5];
    if (!pix || lw <= 0 || lh <= 0 || cw <= 0 || ch <= 0) return 0;
    uint8_t *mask = NULL;
    if (has_mask) {
        size_t sz = (size_t)cw * (size_t)ch;
        mask = (uint8_t *)malloc(sz);
        if (!mask) return 0;
        ec_select_get_mask(mask, (uint32_t)sz);
    }
    uint32_t sa = (rgba_color >> 24) & 255u;
    for (int32_t y = 0; y < ch; y++) {
        int32_t py = cy + y;
        if (py < 0 || py >= lh) continue;
        for (int32_t x = 0; x < cw; x++) {
            int32_t px = cx + x;
            if (px < 0 || px >= lw) continue;
            uint32_t m = 255u;
            if (mask) {
                uint8_t mv = mask[y * cw + x];
                m = (mv == 0) ? 0u : (mv == 1 ? 255u : (uint32_t)mv);
            }
            if (!m) continue;
            uint32_t ea = (sa * m + 127u) / 255u;
            sc_blend_px(&pix[py * lw + px], (rgba_color & 0x00FFFFFFu) | (ea << 24));
        }
    }
    free(mask);
    ec_force_composite();
    return 1;
}

/* Helper to detect dark-canvas luminous/FX brushes vs light-paper natural media */
static inline int sc_brush_prefers_dark(const char *id) {
    const char *light_ids[] = {
        "ballpoint_pen", "charcoal_chalk", "chisel_marker", "colored_pencil",
        "dip_pen", "dry_flat_brush", "dry_marker", "felt_marker", "fountain_pen",
        "gouache_flat", "graphite_grade", "graphite_pencil", "graphite_side",
        "kneaded_eraser", "poster_marker", "powder_pastel", "rollerball_pen",
        "soft_pastel", "sumi_ink", "wax_crayon", "worn_crayon", "watercolor_bleed",
        "drying_pigment", "calligraphy_cap", "calligraphy_ribbon", "sign_painter",
        "blending_stump", "sand_dune_ripples", NULL
    };
    for (int i = 0; light_ids[i]; i++) {
        if (strcmp(id, light_ids[i]) == 0) return 0;
    }
    return 1;
}

#endif /* ESENHO_SHOWCASE_COMMON_H */
