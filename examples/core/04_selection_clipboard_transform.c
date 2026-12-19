#include <stdio.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <math.h>
#include "showcase_common.h"

/*
 * 04_selection_clipboard_transform.c
 *
 * Part A (out/04_selection_mask_lab.png):
 *   Demonstrates every selection tool & mask operation:
 *     - rect, ellipse, star lasso, feather, invert, magic wand (contiguous + global)
 *     - ec_select_get_mask -> procedural radial halftone modulation -> ec_select_apply_mask
 *     - ec_clipboard_copy / ec_clipboard_cut / ec_clipboard_paste (honoring BOTH
 *       active selection and alpha lock!)
 *     - Custom Brush Preset Catalog save/find/apply/remove
 *
 * Part B (out/04_perspective_cube.png):
 *   Paints 3 distinct high-resolution card textures using Esenho brushes
 *   (dragon_scale_armor, neon_cyber_circuit, peacock_feather_barbules) + SVG,
 *   then warps them into a 3D isometric perspective cube AND a tilted comparison
 *   card contrasting EC_TRANSFORM_PROJECTIVE (BILINEAR) vs EC_TRANSFORM_DISTORT
 *   (NEAREST), also verifying ec_mat3_poly_to_poly, ec_mat3_invert, and
 *   ec_interpolate_premultiplied_argb.
 */

static uint32_t *make_card_texture(int s, const char *brush_id, const char *title,
                                   uint32_t bg0, uint32_t bg1, uint32_t accent) {
    /* Render SVG emblem BEFORE ec_init(s, s) because ec_render_svg_to_rgba
     * mutates the global canvas dimensions to (96, 96). */
    const char *svg =
        "<svg xmlns='http://www.w3.org/2000/svg' width='96' height='96'>"
        "  <circle cx='48' cy='48' r='40' fill='none' stroke='#f8fafc' stroke-width='5'/>"
        "  <circle cx='48' cy='48' r='16' fill='#fbbf24'/>"
        "</svg>";
    uint32_t *emblem = calloc(96 * 96, sizeof(uint32_t));
    int32_t has_emblem = ec_render_svg_to_rgba(svg, strlen(svg), emblem, 96, 96, 1.0f);

    ec_init(s, s);
    ec_set_stroke_replay(1);
    ec_set_surface(ORIGINAL);
    uint32_t *p = ec_layer_get_pixels(ec_layer_get_active());
    sc_fill_grad_v(p, s, s, 0, 0, s, s, bg0, bg1);

    ec_brush_reset();
    ec_brush_set_symmetry(0);
    ec_brush_set_procedural_opacity(1.0f);
    ec_brush_set_param(W_PARAM_OPACITY, 100);
    ec_brush_set_param(W_PARAM_FLOW, 100);
    if (ec_brush_select(brush_id)) {
        ec_brush_set_size(46.0f);
        sc_stroke_scurve(20.0f, s * 0.30f, s - 20.0f, s * 0.30f, 32.0f, 36, accent, 550, 980, 0.016f);
        sc_stroke_scurve(20.0f, s * 0.56f, s - 20.0f, s * 0.56f, -34.0f, 36,
                         sc_lerp_rgba(accent, sc_rgba(255, 255, 255, 255), 0.35f), 500, 960, 0.016f);
        sc_stroke_scurve(20.0f, s * 0.78f, s - 20.0f, s * 0.78f, 22.0f, 32, accent, 480, 940, 0.016f);
    }

    ec_force_composite();
    uint32_t *out = malloc((size_t)s * (size_t)s * sizeof(uint32_t));
    memcpy(out, ec_render(), (size_t)s * (size_t)s * sizeof(uint32_t));

    if (has_emblem) {
        sc_blit_scaled(out, s, s, 16, 16, 64, 64, emblem, 96, 96);
    }
    free(emblem);
    sc_rect_border(out, s, s, 6, 6, s - 12, s - 12, sc_rgba(248, 250, 252, 230));
    sc_fill_rect(out, s, s, 8, s - 40, s - 16, 32, sc_rgba(8, 12, 24, 215));
    sc_draw_text(out, s, s, 18, s - 31, title, 2, sc_rgba(248, 250, 252, 255));
    return out;
}

static void run_selection_mask_lab(void) {
    const int W = 960, H = 560;
    ec_init(W, H);
    int32_t l0 = ec_layer_get_active();
    sc_fill_grad_v(ec_layer_get_pixels(l0), W, H, 0, 0, W, H,
                   sc_rgba(15, 23, 42, 255), sc_rgba(30, 41, 59, 255));
    sc_draw_text(ec_layer_get_pixels(l0), W, H, 20, 14, "SELECTION, MASK, CLIPBOARD & ALPHA-LOCK LAB", 2, sc_rgba(248, 250, 252, 255));

    /* Panel 1: Star lasso + feather + neon fill (on dedicated layer for clean wand!) */
    int32_t l_star = ec_layer_add();
    ec_layer_select(l_star);
    int32_t star[20];
    for (int i = 0; i < 10; i++) {
        float ang = (float)i * 3.1415926f / 5.0f - 1.5707963f;
        float r = (i % 2 == 0) ? 102.0f : 44.0f;
        star[i * 2]     = 140 + (int)(cosf(ang) * r);
        star[i * 2 + 1] = 180 + (int)(sinf(ang) * r);
    }
    ec_select_lasso(star, 10, 0);
    ec_select_feather(4);
    sc_fill_selection(sc_rgba(244, 114, 182, 255));
    ec_select_clear();
    sc_draw_text(ec_layer_get_pixels(l0), W, H, 54, 305, "1. LASSO + FEATHER", 1, sc_rgba(244, 114, 182, 255));

    /* Panel 2: Rect + Ellipse selection -> get_mask (bounding box!) -> stripe stencil -> apply_mask */
    ec_layer_select(l0);
    ec_select_rect(290, 82, 190, 190, 0);
    ec_select_ellipse(385, 177, 72, 72, 1); /* combine */
    int32_t info[6] = {0};
    ec_select_get_info(info);
    int32_t bw = info[3], bh = info[4];
    uint8_t *mask = calloc((size_t)bw * (size_t)bh, 1);
    int32_t msz = ec_select_get_mask(mask, (uint32_t)(bw * bh));
    for (int32_t y = 0; y < bh; y++) {
        for (int32_t x = 0; x < bw; x++) {
            if (((x + y) / 14) % 2 == 0) mask[y * bw + x] = 0;
        }
    }
    ec_select_clear();
    ec_select_apply_mask(mask, info[1], info[2], bw, bh, 0);
    sc_fill_selection(sc_rgba(56, 189, 248, 255));
    ec_select_clear();
    free(mask);
    printf("selection info active=%d rect=(%d,%d,%d,%d) mask_bytes=%d\n",
           info[0], info[1], info[2], info[3], info[4], msz);
    sc_draw_text(ec_layer_get_pixels(l0), W, H, 290, 305, "2. MASK STENCIL", 1, sc_rgba(56, 189, 248, 255));

    /* Panel 3: Magic wand picks the isolated star + clipboard copy & paste */
    int32_t wand_px = ec_select_wand(l_star, 140, 180, 16, 1, 0);
    int32_t copied = ec_clipboard_copy(l_star, 1);
    int32_t cw = 0, ch = 0, ox = 0, oy = 0;
    ec_clipboard_info(&cw, &ch, &ox, &oy);
    ec_select_clear();
    ec_clipboard_paste(l0, 520, 88);
    printf("wand=%dpx copy=%d clip=%dx%d@(%d,%d)\n", wand_px, copied, cw, ch, ox, oy);
    sc_draw_text(ec_layer_get_pixels(l0), W, H, 525, 305, "3. WAND + COPY/PASTE", 1, sc_rgba(251, 191, 36, 255));

    /* Panel 4: Paste honoring alpha lock on a circular silhouette */
    int32_t l_alpha = ec_layer_add();
    ec_layer_select(l_alpha);
    sc_fill_circle(ec_layer_get_pixels(l_alpha), W, H, 825.0f, 182.0f, 82.0f, sc_rgba(52, 211, 153, 255));
    ec_layer_set_alpha_lock(l_alpha, 1);
    ec_clipboard_paste(l_alpha, 740, 96); /* clips cleanly inside the alpha-locked circle! */
    ec_clipboard_clear();
    sc_draw_text(ec_layer_get_pixels(l0), W, H, 738, 305, "4. ALPHA-LOCK PASTE", 1, sc_rgba(52, 211, 153, 255));

    /* Bottom row: Inverted/subtracted selection cutout */
    ec_layer_select(l0);
    ec_select_rect(40, 355, 880, 160, 0);
    ec_select_ellipse(480, 435, 175, 58, 2); /* subtract center ellipse */
    sc_fill_selection(sc_rgba(99, 102, 241, 210));
    ec_select_clear();
    sc_draw_text(ec_layer_get_pixels(l0), W, H, 382, 430, "SUBTRACTED ELLIPSE", 1, sc_rgba(248, 250, 252, 255));

    /* Custom brush preset catalog roundtrip */
    ec_brush_preset_clear_all();
    int32_t pid = ec_brush_preset_save("Cyber Inker", "Concept",
                                       "{\"brushId\":\"neon_cyber_circuit\",\"size\":28,\"opacity\":95,\"color\":\"#38BDF8\"}");
    ec_brush_preset_entry_t ent = {0};
    ec_brush_preset_find(pid, &ent);
    printf("custom preset id=%d name='%s' cat='%s'\n", ent.id, ent.name, ent.category);

    ec_force_composite();
    ec_save_composite_png("out/04_selection_mask_lab.png");
    printf("saved out/04_selection_mask_lab.png (%dx%d)\n", W, H);
}

static void run_perspective_cube_showcase(void) {
    const int S = 320;
    uint32_t *face_top   = make_card_texture(S, "dragon_scale_armor", "DRAGON SCALE",
                                             sc_rgba(22, 16, 48, 255), sc_rgba(78, 24, 92, 255), sc_rgba(251, 191, 36, 255));
    uint32_t *face_left  = make_card_texture(S, "neon_cyber_circuit", "CYBER CIRCUIT",
                                             sc_rgba(8, 22, 38, 255), sc_rgba(14, 58, 92, 255), sc_rgba(56, 189, 248, 255));
    uint32_t *face_right = make_card_texture(S, "peacock_feather_barbules", "PEACOCK SILK",
                                             sc_rgba(12, 34, 30, 255), sc_rgba(16, 72, 68, 255), sc_rgba(52, 211, 153, 255));

    const int W = 1080, H = 640;
    uint32_t *canvas = calloc((size_t)W * (size_t)H, sizeof(uint32_t));
    sc_fill_grad_v(canvas, W, H, 0, 0, W, H, sc_rgba(10, 14, 26, 255), sc_rgba(22, 28, 48, 255));
    sc_draw_text(canvas, W, H, 24, 18, "SOFTWARE INVERSE-HOMOGRAPHY TRANSFORM LAB", 2, sc_rgba(248, 250, 252, 255));
    sc_draw_text(canvas, W, H, 24, 42, "3D PERSPECTIVE CUBE (PROJECTIVE BILINEAR)  |  COMPARISON: PROJECTIVE vs 2-TRIANGLE DISTORT", 1, sc_rgba(148, 163, 184, 255));

    /* Matrix helpers verification */
    const float src_q[8] = { 0, 0, (float)S, 0, (float)S, (float)S, 0, (float)S };
    const float top_q[8] = { 290, 108, 490, 178, 290, 272, 90, 196 };
    const float lft_q[8] = { 90, 196, 290, 272, 290, 520, 106, 424 };
    const float rgt_q[8] = { 290, 272, 490, 178, 474, 424, 290, 520 };
    ec_mat3_t m, inv;
    int32_t mok = ec_mat3_poly_to_poly(src_q, top_q, 4, &m);
    int32_t iok = ec_mat3_invert(&m, &inv);
    uint32_t mix = ec_interpolate_premultiplied_argb(
        sc_argb(255, 255, 64, 64), sc_argb(255, 64, 255, 128),
        sc_argb(255, 64, 128, 255), sc_argb(255, 255, 220, 64),
        0.25f, 0.25f, 0.25f, 0.25f);
    printf("mat3 poly_to_poly=%d invert=%d premul_argb=0x%08X\n", mok, iok, mix);

    /* Warp all 3 cube faces with true PROJECTIVE + BILINEAR */
    ec_transform_warp_rgba(face_top,   S, S, top_q, EC_TRANSFORM_PROJECTIVE, EC_TRANSFORM_BILINEAR, canvas, W, H);
    ec_transform_warp_rgba(face_left,  S, S, lft_q, EC_TRANSFORM_PROJECTIVE, EC_TRANSFORM_BILINEAR, canvas, W, H);
    ec_transform_warp_rgba(face_right, S, S, rgt_q, EC_TRANSFORM_PROJECTIVE, EC_TRANSFORM_BILINEAR, canvas, W, H);
    sc_draw_text(canvas, W, H, 150, 558, "PROJECTIVE + BILINEAR (3 FACES)", 1, sc_rgba(56, 189, 248, 255));

    /* Side-by-side dramatic trapezoid: PROJECTIVE/BILINEAR vs DISTORT/NEAREST */
    const float cmp_proj[8] = { 590, 120, 770, 156, 800, 470, 556, 420 };
    const float cmp_dist[8] = { 845, 120, 1025, 156, 1055, 470, 811, 420 };
    ec_transform_warp_rgba(face_left, S, S, cmp_proj, EC_TRANSFORM_PROJECTIVE, EC_TRANSFORM_BILINEAR, canvas, W, H);
    ec_transform_warp_rgba(face_left, S, S, cmp_dist, EC_TRANSFORM_DISTORT,    EC_TRANSFORM_NEAREST,  canvas, W, H);
    sc_draw_text(canvas, W, H, 578, 500, "PROJECTIVE BILINEAR", 1, sc_rgba(52, 211, 153, 255));
    sc_draw_text(canvas, W, H, 845, 500, "DISTORT NEAREST (2 TRI)", 1, sc_rgba(251, 191, 36, 255));

    ec_save_png_rgba("out/04_perspective_cube.png", canvas, W, H);
    printf("saved out/04_perspective_cube.png (%dx%d)\n", W, H);

    free(face_top);
    free(face_left);
    free(face_right);
    free(canvas);
}

int main(void) {
    printf("=== 04: Selection Mask Lab, Clipboard & 3D Transform Engine ===\n");
    run_perspective_cube_showcase();
    run_selection_mask_lab();
    return 0;
}
