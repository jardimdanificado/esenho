#include <stdio.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include "showcase_common.h"

/*
 * 02_filter_gallery_all_97.c
 *
 * Paints a vivid, high-contrast master scene (sunset sky, aurora ribbons,
 * layered mountains, glowing solar disc, oil-impasto sea reflections, crisp
 * architectural/geometric detail), then runs ALL 97 native filters using their
 * real non-zero parameters parsed from ec_filter_info(idx) into a labeled
 * contact sheet, plus two multi-stage artistic grading pipelines.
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
        /* Push mildly near-zero defaults so the visual delta is clearly visible */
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
    int32_t bg = ec_layer_get_active();
    uint32_t *lp = ec_layer_get_pixels(bg);

    /* Rich dusk-to-horizon sky gradient */
    sc_fill_grad_v(lp, w, h, 0, 0, w, h * 2 / 3,
                   sc_rgba(14, 18, 48, 255), sc_rgba(218, 88, 62, 255));
    /* Deep indigo sea reflection */
    sc_fill_grad_v(lp, w, h, 0, h * 2 / 3, w, h - h * 2 / 3,
                   sc_rgba(28, 38, 86, 255), sc_rgba(8, 14, 34, 255));

    /* Glowing sun + crisp halo rings */
    float sx = w * 0.52f, sy = h * 0.42f;
    for (int r = 64; r >= 22; r -= 2) {
        float t = (float)(64 - r) / 42.0f;
        sc_fill_circle(lp, w, h, sx, sy, (float)r,
                       sc_lerp_rgba(sc_rgba(255, 130, 60, 26), sc_rgba(255, 245, 190, 255), t));
    }

    /* Distant aurora ribbon */
    int32_t fx = ec_layer_add();
    ec_layer_select(fx);
    ec_layer_set_blend_mode(fx, W_LAYER_BLEND_ADD);
    ec_brush_reset();
    if (ec_brush_select("aurora_borealis")) {
        ec_brush_set_size(52.0f);
        sc_stroke_scurve(w * 0.04f, h * 0.22f, w * 0.96f, h * 0.16f, h * 0.09f, 40,
                         sc_rgba(45, 245, 190, 255), 500, 960, 0.016f);
    }

    /* Layered mountain silhouettes */
    int32_t mtn = ec_layer_add();
    ec_layer_select(mtn);
    uint32_t *mp = ec_layer_get_pixels(mtn);
    for (int x = 0; x < w; x++) {
        float t = (float)x / (float)w;
        float ridge1 = h * 0.54f - fabsf(sinf(t * 7.5f + 0.5f)) * h * 0.16f - sinf(t * 17.0f) * h * 0.025f;
        float ridge2 = h * 0.62f - fabsf(sinf(t * 5.2f + 1.8f)) * h * 0.11f - cosf(t * 13.0f) * h * 0.02f;
        for (int y = (int)ridge1; y < h * 2 / 3; y++) {
            mp[y * w + x] = sc_rgba(48, 36, 78, 255);
        }
        for (int y = (int)ridge2; y < h * 2 / 3; y++) {
            mp[y * w + x] = sc_rgba(22, 18, 42, 255);
        }
    }

    /* Impasto water reflections + crisp highlights */
    int32_t water = ec_layer_add();
    ec_layer_select(water);
    ec_brush_reset();
    if (ec_brush_select("impasto_oil")) {
        ec_brush_set_size(14.0f);
        for (int k = 0; k < 14; k++) {
            float ry = h * 0.69f + k * (h * 0.021f);
            float span = (float)(32 + k * 7);
            uint32_t c = (k % 2 == 0) ? sc_rgba(255, 198, 92, 255) : sc_rgba(244, 114, 182, 255);
            sc_stroke_scurve(sx - span, ry, sx + span, ry, 2.5f, 12, c, 650, 920, 0.016f);
        }
    }

    /* Crisp geometric badge in top-left for edge/sharpen/chromatic visibility */
    int32_t geo = ec_layer_add();
    ec_layer_select(geo);
    uint32_t *gp = ec_layer_get_pixels(geo);
    sc_fill_circle(gp, w, h, w * 0.17f, h * 0.22f, w * 0.09f, sc_rgba(248, 250, 252, 240));
    sc_fill_circle(gp, w, h, w * 0.17f, h * 0.22f, w * 0.055f, sc_rgba(14, 165, 233, 255));
    sc_fill_rect(gp, w, h, w * 3 / 4, h / 12, w / 6, h / 6, sc_rgba(250, 204, 21, 255));
    sc_rect_border(gp, w, h, w * 3 / 4, h / 12, w / 6, h / 6, sc_rgba(15, 23, 42, 255));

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

int main(void) {
    printf("=== 02: Complete Filter Gallery (All %d Native Filters) ===\n", ec_filter_count());

    /* 1. High-res master scene (640x400) for multi-filter pipelines */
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

    /* 2. Contact sheet of ALL 97 native filters */
    const int32_t total = ec_filter_count();
    const int tw = 192, th = 128;
    uint32_t *master_sm = paint_master_scene(tw, th);

    const int cols = 8;
    const int rows = (total + cols - 1) / cols;
    const int header = 64;
    const int pad = 6;
    const int cw = cols * tw + (cols + 1) * pad;
    const int ch = header + rows * th + (rows + 1) * pad;
    uint32_t *sheet = calloc((size_t)cw * (size_t)ch, sizeof(uint32_t));
    sc_fill_grad_v(sheet, cw, ch, 0, 0, cw, ch, sc_rgba(12, 16, 26, 255), sc_rgba(22, 28, 42, 255));

    char title[128];
    snprintf(title, sizeof(title), "ESENHO CORE - TODOS OS %d FILTROS NATIVOS", total);
    sc_draw_text(sheet, cw, ch, 18, 16, title, 3, sc_rgba(248, 250, 252, 255));
    sc_draw_text(sheet, cw, ch, 18, 44, "MESMA CENA-MESTRE (AURORA + SOL + MONTANHAS + IMPASTO) PROCESSADA POR CADA FILTRO COM PARAMS REAIS", 1, sc_rgba(148, 163, 184, 255));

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
        memcpy(tile, ec_layer_get_pixels(layer), (size_t)tw * (size_t)th * sizeof(uint32_t));

        sc_fill_rect(tile, tw, th, 0, th - 19, tw, 19, sc_rgba(5, 8, 15, 220));
        char lbl[64];
        snprintf(lbl, sizeof(lbl), "%02d %s (%d,%d)", i + 1, id, p1, p2);
        if (strlen(lbl) > 30) lbl[30] = '\0';
        sc_draw_text(tile, tw, th, 5, th - 13, lbl, 1, ok ? sc_rgba(241, 245, 249, 255) : sc_rgba(248, 113, 113, 255));
        sc_rect_border(tile, tw, th, 0, 0, tw, th, sc_rgba(71, 85, 105, 180));

        int dx = pad + (i % cols) * (tw + pad);
        int dy = header + pad + (i / cols) * (th + pad);
        sc_blit_opaque(sheet, cw, ch, dx, dy, tile, tw, th);
    }

    ec_save_png_rgba("out/02_all_97_filters.png", sheet, cw, ch);
    printf("applied %d/%d filters -> out/02_all_97_filters.png (%dx%d)\n", ok_count, total, cw, ch);
    free(tile);
    free(master_sm);
    free(sheet);
    return 0;
}
