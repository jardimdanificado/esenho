#include <stdio.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include "showcase_common.h"

/*
 * 01_brush_gallery_all_106.c
 *
 * Renders EVERY native & studio brush in libesenho_wagnostic.so (all 106!),
 * each with its own expressive pressure/tilt S-curve on a contrast-matched tile
 * (warm archival paper for natural media, deep obsidian for luminous/physics FX).
 *
 * Also renders a second comparison sheet showing ALL 10 physical paper/wood
 * surfaces (ORIGINAL..WOOD), 8 embedded brush tip shapes, and 8 procedural
 * textures.
 */

static void truncate_label(const char *src, char *dst, size_t max_chars) {
    size_t n = strlen(src);
    if (n <= max_chars) {
        strcpy(dst, src);
    } else {
        memcpy(dst, src, max_chars - 2);
        dst[max_chars - 2] = '.';
        dst[max_chars - 1] = '.';
        dst[max_chars] = '\0';
    }
}

static void render_all_106_brushes(void) {
    const int32_t total = ec_brush_count();
    const int tw = 220, th = 104;
    const int cols = 8;
    const int rows = (total + cols - 1) / cols;
    const int header = 68;
    const int pad = 8;
    const int cw = cols * tw + (cols + 1) * pad;
    const int ch = header + rows * th + (rows + 1) * pad;

    uint32_t *sheet = calloc((size_t)cw * (size_t)ch, sizeof(uint32_t));
    sc_fill_grad_v(sheet, cw, ch, 0, 0, cw, ch, sc_rgba(12, 16, 26, 255), sc_rgba(20, 26, 40, 255));

    char title[128];
    snprintf(title, sizeof(title), "ESENHO CORE - TODOS OS %d PINCEIS NATIVOS & STUDIO", total);
    sc_draw_text(sheet, cw, ch, 20, 18, title, 3, sc_rgba(248, 250, 252, 255));
    sc_draw_text(sheet, cw, ch, 20, 46, "CURVAS S COM PRESSAO + INCLINACAO + SUPERFICIE ADAPTATIVA (PAPEL CLARO vs OBSIDIAN)", 1, sc_rgba(148, 163, 184, 255));

    uint32_t *tile = malloc((size_t)tw * (size_t)th * sizeof(uint32_t));
    ec_init(tw, th);
    ec_set_stroke_replay(1);

    int rendered = 0;
    for (int32_t i = 0; i < total; i++) {
        const char *id = ec_brush_id(i);
        if (!id) continue;
        int dark = sc_brush_prefers_dark(id);

        ec_brush_reset();
        ec_layer_clear(ec_layer_get_active());
        uint32_t *lp = ec_layer_get_pixels(ec_layer_get_active());
        if (dark) {
            sc_fill_grad_v(lp, tw, th, 0, 0, tw, th, sc_rgba(10, 14, 24, 255), sc_rgba(18, 24, 38, 255));
            ec_set_surface(ORIGINAL);
        } else {
            sc_fill_grad_v(lp, tw, th, 0, 0, tw, th, sc_rgba(247, 242, 232, 255), sc_rgba(235, 227, 210, 255));
            ec_set_surface(COTTON);
        }

        if (!ec_brush_select(id)) continue;

        /* Give each brush a rich, varied hue and realistic stroke size */
        float hue = fmodf((float)i * 29.0f + 12.0f, 360.0f);
        uint32_t col = dark
            ? sc_hsv(hue, 0.85f, 1.0f, 255)
            : sc_hsv(hue, 0.72f, 0.38f, 255);

        float sz = (strstr(id, "pencil") || strstr(id, "pen") || strstr(id, "dip")) ? 14.0f :
                   (strstr(id, "nebula") || strstr(id, "aurora") || strstr(id, "smoke")) ? 42.0f :
                   26.0f;
        ec_brush_set_size(sz);
        ec_brush_set_procedural_opacity(1.0f);
        ec_brush_set_param(W_PARAM_OPACITY, 100);
        ec_brush_set_param(W_PARAM_FLOW, 100);
        ec_brush_set_param(W_PARAM_REALISM_PAPER_RESPONSE, dark ? 0 : 45);
        ec_brush_set_param(W_PARAM_REALISM_PAPER_DEPTH, dark ? 0 : 35);

        /* Sweep an expressive pressure-modulated S-curve across the tile */
        sc_stroke_scurve(20.0f, 44.0f, (float)(tw - 20), 44.0f, 20.0f, 36, col, 260, 980, 0.016f);

        /* Also add a small accent dab near the tail for stipple/spray clarity */
        if (strstr(id, "spray") || strstr(id, "particle") || strstr(id, "bubble")) {
            ec_stroke_ext(0, (float)tw - 42.0f, 28.0f, (float)tw - 42.0f, 28.0f,
                          sc_hsv(hue + 50.0f, 0.9f, 1.0f, 255), 0, 880, 0, 0, 0.016f);
            ec_stroke_ext(2, (float)tw - 42.0f, 28.0f, (float)tw - 42.0f, 28.0f,
                          sc_hsv(hue + 50.0f, 0.9f, 1.0f, 255), 0, 880, 0, 0, 0.016f);
        }

        ec_force_composite();
        memcpy(tile, ec_render(), (size_t)tw * (size_t)th * sizeof(uint32_t));

        /* Footer bar with readable ID */
        sc_fill_rect(tile, tw, th, 0, th - 20, tw, 20,
                     dark ? sc_rgba(5, 8, 15, 225) : sc_rgba(30, 35, 48, 220));
        char label[36];
        char idx_lbl[48];
        truncate_label(id, label, 26);
        snprintf(idx_lbl, sizeof(idx_lbl), "%03d %s", i + 1, label);
        sc_draw_text(tile, tw, th, 6, th - 14, idx_lbl, 1, sc_rgba(241, 245, 249, 255));
        sc_rect_border(tile, tw, th, 0, 0, tw, th, sc_rgba(71, 85, 105, 180));

        int col_i = i % cols;
        int row_i = i / cols;
        int dx = pad + col_i * (tw + pad);
        int dy = header + pad + row_i * (th + pad);
        sc_blit_opaque(sheet, cw, ch, dx, dy, tile, tw, th);
        rendered++;
    }

    ec_save_png_rgba("out/01_brush_gallery.png", sheet, cw, ch);
    printf("rendered %d/%d brushes -> out/01_brush_gallery.png (%dx%d)\n", rendered, total, cw, ch);
    free(tile);
    free(sheet);
}

static void render_surfaces_shapes_textures(void) {
    const char *surf_names[10] = {
        "ORIGINAL", "BRISTOL", "SULFITE", "KRAFT", "NEWSPRINT",
        "PASTEL_PAPER", "COTTON", "LINEN", "CARDBOARD", "WOOD"
    };
    const uint32_t surf_bg[10] = {
        sc_rgba(248, 248, 245, 255), sc_rgba(246, 243, 236, 255),
        sc_rgba(250, 248, 242, 255), sc_rgba(196, 158, 114, 255),
        sc_rgba(222, 218, 206, 255), sc_rgba(232, 224, 212, 255),
        sc_rgba(247, 243, 233, 255), sc_rgba(228, 217, 198, 255),
        sc_rgba(176, 142, 102, 255), sc_rgba(166, 124, 82, 255)
    };
    const char *shapes[8] = {
        "bristle", "calligraphy", "dagger", "fan", "rake", "splatter", "star", "cloud"
    };
    const char *textures[8] = {
        "canvas", "charcoal_tooth", "crackle", "engraving_lines",
        "manga_dots", "washi", "wood", "marble"
    };

    const int sw = 1280, sh = 760;
    uint32_t *out = calloc((size_t)sw * (size_t)sh, sizeof(uint32_t));
    sc_fill_grad_v(out, sw, sh, 0, 0, sw, sh, sc_rgba(15, 23, 42, 255), sc_rgba(30, 41, 59, 255));
    sc_draw_text(out, sw, sh, 20, 16, "10 SUPERFICIES FISICAS + 8 FORMAS DE PONTA + 8 TEXTURAS PROCEDURAIS", 2, sc_rgba(248, 250, 252, 255));

    /* Section 1: 10 Physical Surfaces (5x2 grid) */
    sc_draw_text(out, sw, sh, 20, 46, "SUPERFICIES FISICAS (CHARCOAL_CHALK + BRISTLE_OIL)", 1, sc_rgba(56, 189, 248, 255));
    const int tw = 240, th = 140;
    uint32_t *tile = malloc((size_t)tw * (size_t)th * sizeof(uint32_t));
    ec_init(tw, th);
    for (int s = 0; s < 10; s++) {
        ec_brush_reset();
        ec_layer_clear(ec_layer_get_active());
        sc_fill_rect(ec_layer_get_pixels(ec_layer_get_active()), tw, th, 0, 0, tw, th, surf_bg[s]);
        ec_set_surface(s);

        ec_brush_select("charcoal_chalk");
        ec_brush_set_size(34.0f);
        ec_brush_set_param(W_PARAM_REALISM_PAPER_RESPONSE, 90);
        ec_brush_set_param(W_PARAM_REALISM_PAPER_DEPTH, 80);
        sc_stroke_scurve(20, 45, 220, 45, 16, 30, sc_rgba(28, 25, 23, 255), 350, 960, 0.016f);

        ec_brush_select("bristle_oil");
        ec_brush_set_size(28.0f);
        sc_stroke_scurve(20, 88, 220, 88, -14, 30, sc_rgba(185, 62, 34, 255), 400, 950, 0.016f);

        ec_force_composite();
        memcpy(tile, ec_render(), (size_t)tw * (size_t)th * sizeof(uint32_t));
        sc_fill_rect(tile, tw, th, 0, th - 20, tw, 20, sc_rgba(15, 23, 42, 215));
        sc_draw_text(tile, tw, th, 8, th - 14, surf_names[s], 1, sc_rgba(248, 250, 252, 255));
        sc_rect_border(tile, tw, th, 0, 0, tw, th, sc_rgba(100, 116, 139, 180));

        int dx = 20 + (s % 5) * (tw + 10);
        int dy = 64 + (s / 5) * (th + 10);
        sc_blit_opaque(out, sw, sh, dx, dy, tile, tw, th);
    }
    free(tile);

    /* Section 2: 8 Embedded Brush Tip Shapes */
    sc_draw_text(out, sw, sh, 20, 378, "PONTAS EMBUTIDAS (CLASSIC BRUSH + ec_select_shape)", 1, sc_rgba(251, 191, 36, 255));
    const int mw = 148, mh = 140;
    tile = malloc((size_t)mw * (size_t)mh * sizeof(uint32_t));
    ec_init(mw, mh);
    ec_set_surface(ORIGINAL);
    for (int i = 0; i < 8; i++) {
        ec_brush_reset();
        ec_layer_clear(ec_layer_get_active());
        sc_fill_rect(ec_layer_get_pixels(ec_layer_get_active()), mw, mh, 0, 0, mw, mh, sc_rgba(24, 30, 46, 255));
        ec_brush_select("classic");
        ec_select_shape(shapes[i]);
        ec_brush_set_size(44.0f);
        ec_brush_set_param(W_PARAM_OPACITY, 95);
        ec_brush_set_param(W_PARAM_FLOW, 90);
        ec_brush_set_param(W_PARAM_SPACING, 18);
        ec_brush_set_param(W_PARAM_ANGLE_JITTER, 25);
        ec_brush_set_param(W_PARAM_SIZE_JITTER, 18);
        ec_brush_set_param(W_PARAM_AUTO_ROTATE, 1);
        sc_stroke_scurve(22, 62, 126, 62, 22, 22, sc_hsv(i * 42.0f + 10.0f, 0.85f, 0.98f, 255), 750, 980, 0.016f);

        ec_force_composite();
        memcpy(tile, ec_render(), (size_t)mw * (size_t)mh * sizeof(uint32_t));
        sc_fill_rect(tile, mw, mh, 0, mh - 20, mw, 20, sc_rgba(10, 14, 24, 225));
        sc_draw_text(tile, mw, mh, 8, mh - 14, shapes[i], 1, sc_rgba(253, 224, 71, 255));
        sc_rect_border(tile, mw, mh, 0, 0, mw, mh, sc_rgba(100, 116, 139, 180));
        sc_blit_opaque(out, sw, sh, 20 + i * (mw + 8), 398, tile, mw, mh);
    }

    /* Section 3: 8 Embedded Procedural Textures */
    sc_draw_text(out, sw, sh, 20, 560, "TEXTURAS PROCEDURAIS (ec_select_texture + GRAIN/CONTRAST)", 1, sc_rgba(52, 211, 153, 255));
    for (int i = 0; i < 8; i++) {
        ec_brush_reset();
        ec_layer_clear(ec_layer_get_active());
        sc_fill_rect(ec_layer_get_pixels(ec_layer_get_active()), mw, mh, 0, 0, mw, mh, sc_rgba(244, 239, 228, 255));
        ec_brush_select("classic");
        ec_select_shape("circle");
        ec_select_texture(textures[i]);
        ec_brush_set_size(68.0f);
        ec_brush_set_param(W_PARAM_OPACITY, 98);
        ec_brush_set_param(W_PARAM_FLOW, 95);
        ec_brush_set_param(W_PARAM_GRAIN, 95);
        ec_brush_set_param(W_PARAM_TEX_MODE, 1);
        ec_brush_set_param(W_PARAM_TEX_CONTRAST, 165);
        ec_brush_set_param(W_PARAM_TEX_SCALE, 100);
        sc_stroke_scurve(20, 62, 128, 62, 14, 18, sc_hsv(i * 38.0f + 190.0f, 0.78f, 0.55f, 255), 900, 980, 0.016f);

        ec_force_composite();
        memcpy(tile, ec_render(), (size_t)mw * (size_t)mh * sizeof(uint32_t));
        sc_fill_rect(tile, mw, mh, 0, mh - 20, mw, 20, sc_rgba(10, 14, 24, 225));
        char short_tex[24];
        truncate_label(textures[i], short_tex, 20);
        sc_draw_text(tile, mw, mh, 8, mh - 14, short_tex, 1, sc_rgba(110, 231, 183, 255));
        sc_rect_border(tile, mw, mh, 0, 0, mw, mh, sc_rgba(100, 116, 139, 180));
        sc_blit_opaque(out, sw, sh, 20 + i * (mw + 8), 580, tile, mw, mh);
    }

    ec_save_png_rgba("out/01_surfaces_and_textures.png", out, sw, sh);
    printf("saved out/01_surfaces_and_textures.png (%dx%d)\n", sw, sh);
    free(tile);
    free(out);
}

int main(void) {
    printf("=== 01: Complete Brush Gallery (106) + 10 Surfaces + Shapes & Textures ===\n");
    render_all_106_brushes();
    render_surfaces_shapes_textures();
    return 0;
}
