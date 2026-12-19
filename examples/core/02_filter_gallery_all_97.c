#include <stdio.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include "showcase_common.h"

/*
 * 02_filter_gallery_all_97.c
 *
 * 100% pure-core showcase of ALL 97 native filters:
 *   - Master scene built purely with SVG gradients, selection fills,
 *     aurora_borealis, impasto_oil, and layer blend modes.
 *   - Runs all 97 filters using real non-zero parameters from ec_filter_info.
 *   - Labels rendered via ec_guide_text_to_polylines + ec_guide_stroke.
 *   - Contact sheet assembled via ec_transform_warp_rgba.
 */

static int parse_json_int_after(const char *json, const char *key, int fallback) {
    const char *p = strstr(json, key);
    if (!p) return fallback;
    p += strlen(key);
    while (*p == ' ' || *p == ':' || *p == '\t') p++;
    char *end = NULL;
    long v = strtol(p, &end, 10);
    return (end != p) ? (int)v : fallback;
}

static void extract_filter_params(const char *info, int *p1, int *p2) {
    *p1 = 55;
    *p2 = 30;
    if (!info) return;
    const char *params = strstr(info, "\"params\"");
    if (!params) return;
    const char *first = strchr(params, '{');
    if (first) {
        int d = parse_json_int_after(first, "\"default\"", 55);
        int lo = parse_json_int_after(first, "\"min\"", 0);
        int hi = parse_json_int_after(first, "\"max\"", 100);
        if (d == 0 && hi > 0) d = lo < 0 ? hi / 2 : (hi >= 40 ? 45 : hi / 2 + 1);
        *p1 = d;
        const char *second = strchr(first + 1, '{');
        if (second) {
            int d2 = parse_json_int_after(second, "\"default\"", 30);
            int hi2 = parse_json_int_after(second, "\"max\"", 100);
            if (d2 == 0 && hi2 > 0) d2 = hi2 >= 40 ? 35 : hi2 / 2 + 1;
            *p2 = d2;
        }
    }
}

static uint32_t *paint_master_scene(int w, int h) {
    ec_init(w, h);
    ec_set_stroke_replay(1);

    /* Sky & sea gradients via SVG */
    sc_fill_grad_active(0, 0, w, h * 2 / 3,
                        sc_rgba(14, 18, 48, 255), sc_rgba(218, 88, 62, 255));
    sc_fill_grad_active(0, h * 2 / 3, w, h - h * 2 / 3,
                        sc_rgba(28, 38, 86, 255), sc_rgba(8, 14, 34, 255));

    /* Glowing sun via concentric selection ellipses */
    float sx = w * 0.52f, sy = h * 0.42f;
    for (int r = (int)(h * 0.16f); r >= (int)(h * 0.055f); r -= 3) {
        float t = (float)((int)(h * 0.16f) - r) / (float)(h * 0.105f);
        sc_fill_circle(sx, sy, (float)r,
                       sc_lerp_rgba(sc_rgba(255, 130, 60, 28), sc_rgba(255, 245, 190, 255), t));
    }

    /* Distant aurora ribbon (ADD blend) */
    int32_t fx = ec_layer_add();
    ec_layer_select(fx);
    ec_layer_set_blend_mode(fx, W_LAYER_BLEND_ADD);
    ec_brush_reset();
    if (ec_brush_select("aurora_borealis")) {
        ec_brush_set_size(w > 300 ? 52.0f : 26.0f);
        sc_stroke_scurve(w * 0.04f, h * 0.22f, w * 0.96f, h * 0.16f, h * 0.09f, 40,
                         sc_rgba(45, 245, 190, 255), 500, 960, 0.016f);
    }

    /* Layered mountain silhouettes via lasso selections */
    int32_t mtn = ec_layer_add();
    ec_layer_select(mtn);
    const int npts = 32;
    int32_t ridge1[(npts + 2) * 2];
    int32_t ridge2[(npts + 2) * 2];
    for (int i = 0; i < npts; i++) {
        float t = (float)i / (float)(npts - 1);
        int x = (int)(t * (float)w);
        float y1 = h * 0.54f - fabsf(sinf(t * 7.5f + 0.5f)) * h * 0.16f - sinf(t * 17.0f) * h * 0.025f;
        float y2 = h * 0.62f - fabsf(sinf(t * 5.2f + 1.8f)) * h * 0.11f - cosf(t * 13.0f) * h * 0.02f;
        ridge1[i * 2] = x; ridge1[i * 2 + 1] = (int)y1;
        ridge2[i * 2] = x; ridge2[i * 2 + 1] = (int)y2;
    }
    ridge1[npts * 2] = w; ridge1[npts * 2 + 1] = h * 2 / 3;
    ridge1[(npts + 1) * 2] = 0; ridge1[(npts + 1) * 2 + 1] = h * 2 / 3;
    ridge2[npts * 2] = w; ridge2[npts * 2 + 1] = h * 2 / 3;
    ridge2[(npts + 1) * 2] = 0; ridge2[(npts + 1) * 2 + 1] = h * 2 / 3;
    ec_select_lasso(ridge1, npts + 2, 0);
    ec_fill_selection(sc_rgba(48, 36, 78, 255));
    ec_select_lasso(ridge2, npts + 2, 0);
    ec_fill_selection(sc_rgba(22, 18, 42, 255));
    ec_select_clear();

    /* Impasto water reflections */
    int32_t water = ec_layer_add();
    ec_layer_select(water);
    ec_brush_reset();
    if (ec_brush_select("impasto_oil")) {
        ec_brush_set_size(w > 300 ? 14.0f : 7.0f);
        for (int k = 0; k < 14; k++) {
            float ry = h * 0.69f + k * (h * 0.021f);
            float span = (float)(w * (0.05f + k * 0.011f));
            uint32_t c = (k % 2 == 0) ? sc_rgba(255, 198, 92, 255) : sc_rgba(244, 114, 182, 255);
            sc_stroke_scurve(sx - span, ry, sx + span, ry, 2.5f, 12, c, 650, 920, 0.016f);
        }
    }

    /* Crisp geometric badge for edge/sharpen/chromatic visibility */
    int32_t geo = ec_layer_add();
    ec_layer_select(geo);
    sc_fill_circle(w * 0.17f, h * 0.22f, w * 0.09f, sc_rgba(248, 250, 252, 240));
    sc_fill_circle(w * 0.17f, h * 0.22f, w * 0.055f, sc_rgba(14, 165, 233, 255));
    sc_fill_rect(w * 3 / 4, h / 12, w / 6, h / 6, sc_rgba(250, 204, 21, 255));
    sc_rect_border(w * 3 / 4, h / 12, w / 6, h / 6, sc_rgba(15, 23, 42, 255));

    ec_force_composite();
    uint32_t *master = malloc((size_t)w * (size_t)h * sizeof(uint32_t));
    memcpy(master, ec_render(), (size_t)w * (size_t)h * sizeof(uint32_t));
    return master;
}

static void run_pipeline(const char *name, const uint32_t *master, int w, int h,
                         const char *ids[], const int p1s[], const int p2s[], int count, const char *out_path) {
    ec_init(w, h);
    memcpy(ec_layer_get_pixels(ec_layer_get_active()), master, (size_t)w * (size_t)h * sizeof(uint32_t));
    for (int i = 0; i < count; i++) {
        int32_t ok = ec_apply_filter(ids[i], p1s[i], p2s[i]);
        printf("  pipeline[%s] step %d %-22s (%d,%d) -> %d\n", name, i + 1, ids[i], p1s[i], p2s[i], ok);
    }
    ec_force_composite();
    ec_save_composite_png(out_path);
    printf("saved %s\n", out_path);
}

int main(int argc, char **argv) {
    printf("=== 02: Pure-Core Filter Gallery (All %d Native Filters) ===\n", ec_filter_count());
    if (!sc_init_font(argc > 1 ? argv[1] : NULL)) {
        fprintf(stderr, "Failed to load TTF font\n");
        return 1;
    }

    const int mw = 640, mh = 400;
    uint32_t *master_hi = paint_master_scene(mw, mh);
    ec_save_png_rgba("out/02_master_scene.png", master_hi, mw, mh);
    printf("saved out/02_master_scene.png (%dx%d)\n", mw, mh);

    const char *cine_ids[] = { "kuwahara", "impasto_lighting", "bloom", "chromatic", "vignette", "film_grain" };
    const int   cine_p1[]  = { 3, 45, 50, 30, 48, 22 };
    const int   cine_p2[]  = { 0, 35, 25, 0,  35, 0  };
    run_pipeline("cinema_impasto", master_hi, mw, mh, cine_ids, cine_p1, cine_p2, 6, "out/02_graded_master.png");

    const char *wc_ids[] = { "watercolor_paper", "pigment_granulation", "ink_bleed", "split_tone" };
    const int   wc_p1[]  = { 65, 55, 35, 45 };
    const int   wc_p2[]  = { 40, 35, 25, 30 };
    run_pipeline("watercolor_lab", master_hi, mw, mh, wc_ids, wc_p1, wc_p2, 4, "out/02_watercolor_pipeline.png");
    free(master_hi);

    const int32_t total = ec_filter_count();
    const int tw = 192, th = 130;
    uint32_t *master_sm = paint_master_scene(tw, th);

    const int cols = 8;
    const int rows = (total + cols - 1) / cols;
    const int header = 70;
    const int pad = 6;
    const int cw = cols * tw + (cols + 1) * pad;
    const int ch = header + rows * th + (rows + 1) * pad;

    ec_init(cw, ch);
    sc_fill_grad_active(0, 0, cw, ch, sc_rgba(12, 16, 26, 255), sc_rgba(22, 28, 42, 255));
    char title[128];
    snprintf(title, sizeof(title), "ESENHO CORE - TODOS OS %d FILTROS NATIVOS", total);
    sc_draw_text(18, 12, title, 28.0f, sc_rgba(248, 250, 252, 255));
    sc_draw_text(18, 44, "MESMA CENA-MESTRE (AURORA + SOL + MONTANHAS + IMPASTO) PROCESSADA POR CADA FILTRO", 14.0f, sc_rgba(148, 163, 184, 255));
    ec_force_composite();

    uint32_t *sheet = malloc((size_t)cw * (size_t)ch * sizeof(uint32_t));
    memcpy(sheet, ec_render(), (size_t)cw * (size_t)ch * sizeof(uint32_t));

    ec_init(tw, th);
    int32_t layer = ec_layer_get_active();
    uint32_t *tile = malloc((size_t)tw * (size_t)th * sizeof(uint32_t));
    int ok_count = 0;

    for (int32_t i = 0; i < total; i++) {
        const char *id = ec_filter_id(i);
        const char *info = ec_filter_info(i);
        int p1 = 50, p2 = 30;
        extract_filter_params(info, &p1, &p2);

        memcpy(ec_layer_get_pixels(layer), master_sm, (size_t)tw * (size_t)th * sizeof(uint32_t));
        int32_t ok = ec_apply_filter(id, p1, p2);
        if (ok) ok_count++;

        sc_fill_rect(0, th - 22, tw, 22, sc_rgba(5, 8, 15, 225));
        char lbl[64];
        snprintf(lbl, sizeof(lbl), "%02d %s (%d,%d)", i + 1, id, p1, p2);
        if (strlen(lbl) > 26) lbl[26] = '\0';
        sc_draw_text(5, th - 18, lbl, 12.5f, ok ? sc_rgba(241, 245, 249, 255) : sc_rgba(248, 113, 113, 255));
        sc_rect_border(0, 0, tw, th, sc_rgba(71, 85, 105, 180));

        ec_force_composite();
        memcpy(tile, ec_render(), (size_t)tw * (size_t)th * sizeof(uint32_t));

        int dx = pad + (i % cols) * (tw + pad);
        int dy = header + pad + (i / cols) * (th + pad);
        sc_blit_warp(sheet, cw, ch, dx, dy, tw, th, tile, tw, th);
    }

    ec_save_png_rgba("out/02_all_97_filters.png", sheet, cw, ch);
    printf("applied %d/%d filters -> out/02_all_97_filters.png (%dx%d)\n", ok_count, total, cw, ch);
    free(tile);
    free(master_sm);
    free(sheet);
    ec_guide_text_unload_font();
    return 0;
}
