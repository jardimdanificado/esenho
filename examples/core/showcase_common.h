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

/*
 * Pure-core showcase helpers.
 * Zero direct pixel-array writes, zero font5x7.h, zero custom blitters:
 * every visual primitive routes through libesenho_wagnostic.so (ec_*).
 */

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

/* Fill rectangle on active layer via ec_select_rect + ec_fill_selection */
static inline void sc_fill_rect(int x0, int y0, int rw, int rh, uint32_t col) {
    if (rw <= 0 || rh <= 0) return;
    ec_select_rect(x0, y0, rw, rh, 0);
    ec_fill_selection(col);
    ec_select_clear();
}

/* 1px (or thickness t) rectangle border via ec_select_rect + ec_fill_selection */
static inline void sc_rect_border(int x0, int y0, int rw, int rh, uint32_t col) {
    if (rw <= 0 || rh <= 0) return;
    ec_select_rect(x0, y0, rw, 1, 0);
    ec_fill_selection(col);
    ec_select_rect(x0, y0 + rh - 1, rw, 1, 0);
    ec_fill_selection(col);
    ec_select_rect(x0, y0, 1, rh, 0);
    ec_fill_selection(col);
    ec_select_rect(x0 + rw - 1, y0, 1, rh, 0);
    ec_fill_selection(col);
    ec_select_clear();
}

/* Fill circle on active layer via ec_select_ellipse + ec_fill_selection */
static inline void sc_fill_circle(float cx, float cy, float r, uint32_t col) {
    int ir = (int)ceilf(r);
    if (ir < 1) {
        sc_fill_rect((int)floorf(cx), (int)floorf(cy), 1, 1, col);
        return;
    }
    ec_select_ellipse((int)floorf(cx + 0.5f), (int)floorf(cy + 0.5f), ir, ir, 0);
    ec_fill_selection(col);
    ec_select_clear();
}

/* Blit/scale src into dst using core's ec_transform_warp_rgba */
static inline void sc_blit_warp(
    uint32_t *dst, int dw, int dh, int dx, int dy, int rw, int rh,
    const uint32_t *src, int sw, int sh
) {
    const float quad[8] = {
        (float)dx,        (float)dy,
        (float)(dx + rw), (float)dy,
        (float)(dx + rw), (float)(dy + rh),
        (float)dx,        (float)(dy + rh)
    };
    ec_transform_interp_t interp = (rw == sw && rh == sh) ? EC_TRANSFORM_NEAREST : EC_TRANSFORM_BILINEAR;
    ec_transform_warp_rgba(src, sw, sh, quad, EC_TRANSFORM_PROJECTIVE, interp, dst, dw, dh);
}

/* Fill a rectangle with a vertical linear gradient using ec_render_svg_to_rgba */
static inline void sc_fill_grad_buf(
    uint32_t *dst, int dw, int dh, int x0, int y0, int rw, int rh,
    uint32_t top, uint32_t bot
) {
    if (rw <= 0 || rh <= 0) return;
    char svg[512];
    snprintf(svg, sizeof(svg),
        "<svg xmlns='http://www.w3.org/2000/svg' width='%d' height='%d'>"
        "<defs><linearGradient id='g' x1='0%%' y1='0%%' x2='0%%' y2='100%%'>"
        "<stop offset='0%%' stop-color='#%02x%02x%02x'/>"
        "<stop offset='100%%' stop-color='#%02x%02x%02x'/>"
        "</linearGradient></defs>"
        "<rect x='0' y='0' width='%d' height='%d' fill='url(#g)'/>"
        "</svg>",
        rw, rh,
        (unsigned)(top & 255), (unsigned)((top >> 8) & 255), (unsigned)((top >> 16) & 255),
        (unsigned)(bot & 255), (unsigned)((bot >> 8) & 255), (unsigned)((bot >> 16) & 255),
        rw, rh);
    if (x0 == 0 && y0 == 0 && rw == dw && rh == dh) {
        ec_render_svg_to_rgba(svg, strlen(svg), dst, rw, rh, 1.0f);
    } else {
        uint32_t *tmp = (uint32_t *)malloc((size_t)rw * (size_t)rh * sizeof(uint32_t));
        if (!tmp) return;
        if (ec_render_svg_to_rgba(svg, strlen(svg), tmp, rw, rh, 1.0f)) {
            sc_blit_warp(dst, dw, dh, x0, y0, rw, rh, tmp, rw, rh);
        }
        free(tmp);
    }
}

/* Fill active layer (or sub-rect) with vertical linear gradient via SVG.
 * Renders SVG into a temp buffer first so any internal save/restore inside
 * ec_render_svg_to_rgba cannot invalidate the active layer pointer. */
static inline void sc_fill_grad_active(int x0, int y0, int rw, int rh, uint32_t top, uint32_t bot) {
    if (rw <= 0 || rh <= 0) return;
    uint32_t *tmp = (uint32_t *)malloc((size_t)rw * (size_t)rh * sizeof(uint32_t));
    if (!tmp) return;
    char svg[512];
    snprintf(svg, sizeof(svg),
        "<svg xmlns='http://www.w3.org/2000/svg' width='%d' height='%d'>"
        "<defs><linearGradient id='g' x1='0%%' y1='0%%' x2='0%%' y2='100%%'>"
        "<stop offset='0%%' stop-color='#%02x%02x%02x'/>"
        "<stop offset='100%%' stop-color='#%02x%02x%02x'/>"
        "</linearGradient></defs>"
        "<rect x='0' y='0' width='%d' height='%d' fill='url(#g)'/>"
        "</svg>",
        rw, rh,
        (unsigned)(top & 255), (unsigned)((top >> 8) & 255), (unsigned)((top >> 16) & 255),
        (unsigned)(bot & 255), (unsigned)((bot >> 8) & 255), (unsigned)((bot >> 16) & 255),
        rw, rh);
    if (ec_render_svg_to_rgba(svg, strlen(svg), tmp, rw, rh, 1.0f)) {
        int32_t lid = ec_layer_get_active();
        uint32_t *lp = ec_layer_get_pixels(lid);
        int32_t lw = ec_layer_get_width(lid), lh = ec_layer_get_height(lid);
        if (lp && lw > 0 && lh > 0) {
            sc_blit_warp(lp, lw, lh, x0, y0, rw, rh, tmp, rw, rh);
        }
    }
    free(tmp);
    ec_force_composite();
}

/* Load TrueType font once into core text engine (stb_truetype.h) */
static inline int32_t sc_init_font(const char *ttf_path) {
    const char *path = (ttf_path && ttf_path[0])
        ? ttf_path
        : "/usr/share/fonts/google-carlito-fonts/Carlito-Bold.ttf";
    return ec_guide_text_load_font(path);
}

/* Draw crisp filled vector text onto the active layer using ec_guide_text_to_polylines
 * + even-odd ec_guide_generate_fill + ec_guide_apply_fill_polylines */
static inline void sc_draw_text(float x, float y, const char *txt, float size_px, uint32_t col) {
    if (!txt || !txt[0] || size_px <= 0.0f) return;
    char err[128] = {0};
    ec_guide_polyline_list_t list = {0};
    float flat = size_px < 16.0f ? 0.35f : 0.5f;
    if (!ec_guide_text_to_polylines(txt, x, y, size_px, flat, &list, err, sizeof(err)) || list.count <= 0) {
        return;
    }

    int32_t lid = ec_layer_get_active();
    int32_t w = ec_layer_get_width(lid), h = ec_layer_get_height(lid);
    if (w <= 0 || h <= 0) { ec_guide_free_polylines(&list); return; }

    /* Convert glyph contours to ec_guide_poly_t for even-odd solid scanline fill */
    ec_guide_poly_t *polys = (ec_guide_poly_t *)calloc((size_t)list.count, sizeof(ec_guide_poly_t));
    float **bufs = (float **)calloc((size_t)list.count, sizeof(float *));
    int32_t poly_n = 0;
    if (polys && bufs) {
        for (int32_t i = 0; i < list.count; i++) {
            int32_t m = list.lines[i].count;
            if (m < 3) continue;
            float *xy = (float *)malloc((size_t)m * 2u * sizeof(float));
            if (!xy) break;
            for (int32_t j = 0; j < m; j++) {
                xy[j * 2 + 0] = list.lines[i].points[j].x;
                xy[j * 2 + 1] = list.lines[i].points[j].y;
            }
            bufs[poly_n] = xy;
            polys[poly_n].xy = xy;
            polys[poly_n].float_count = m * 2;
            poly_n++;
        }
    }

    if (poly_n > 0) {
        float fill_step = size_px <= 18.0f ? 0.8f  : (size_px <= 28.0f ? 1.0f  : 1.25f);
        float brush_px  = size_px <= 18.0f ? 1.0f  : (size_px <= 28.0f ? 1.15f : 1.5f);
        ec_guide_fill_config_t cfg = {
            .pattern = EC_FILL_CROSSHATCH,
            .angle_deg = 0.0f,
            .spacing = fill_step,
            .overshoot = 0.0f,
            .jitter = 0.0f,
            .seed = 1,
            .even_odd = 1
        };
        ec_guide_polyline_list_t flist = {0};
        if (ec_guide_generate_fill(polys, poly_n, &cfg, &flist)) {
            ec_guide_apply_fill_polylines(&flist, w, h, col, 1, 0,
                                          "parametric", brush_px, 100, 100, 100, 10);
            ec_guide_free_polylines(&flist);
        }
    }

    if (bufs) {
        for (int32_t i = 0; i < poly_n; i++) free(bufs[i]);
        free(bufs);
    }
    free(polys);
    ec_guide_free_polylines(&list);
    ec_force_composite();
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
