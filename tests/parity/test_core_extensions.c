#include "esenho_core.h"

#include <assert.h>
#include <math.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static uint32_t abgr(uint8_t a, uint8_t r, uint8_t g, uint8_t b) {
    return ((uint32_t)a << 24) | ((uint32_t)b << 16) | ((uint32_t)g << 8) | r;
}

static void fill_rect(int32_t layer, int x0, int y0, int w, int h, uint32_t col) {
    uint32_t *p = ec_layer_get_pixels(layer);
    int32_t lw = ec_layer_get_width(layer), lh = ec_layer_get_height(layer);
    assert(p);
    for (int y = y0; y < y0 + h; y++) {
        if (y < 0 || y >= lh) continue;
        for (int x = x0; x < x0 + w; x++) {
            if (x < 0 || x >= lw) continue;
            p[y * lw + x] = col;
        }
    }
}

static uint32_t px_at(int32_t layer, int x, int y) {
    int32_t lw = ec_layer_get_width(layer);
    return ec_layer_get_pixels(layer)[y * lw + x];
}

static void test_clipboard(void) {
    ec_init(64, 64);
    int32_t l0 = ec_layer_get_active();
    fill_rect(l0, 0, 0, 64, 64, 0);
    fill_rect(l0, 10, 10, 10, 10, abgr(255, 220, 40, 60));

    ec_select_rect(10, 10, 10, 10, 0);
    assert(ec_clipboard_cut(l0, 1) == 1);
    assert(ec_clipboard_has_data() == 1);
    int32_t cw = 0, ch = 0, ox = 0, oy = 0;
    assert(ec_clipboard_info(&cw, &ch, &ox, &oy) == 1);
    assert(cw == 10 && ch == 10 && ox == 10 && oy == 10);
    assert(px_at(l0, 12, 12) == 0);

    ec_select_clear();
    assert(ec_clipboard_paste(l0, 30, 30) == 1);
    assert(px_at(l0, 32, 32) == abgr(255, 220, 40, 60));
    assert(px_at(l0, 29, 32) == 0);

    /* Alpha lock respected on paste. */
    int32_t l1 = ec_layer_add();
    fill_rect(l1, 0, 0, 64, 64, 0);
    fill_rect(l1, 4, 4, 2, 2, abgr(128, 0, 0, 255));
    ec_layer_set_alpha_lock(l1, 1);
    assert(ec_clipboard_paste(l1, 4, 4) == 1);
    assert(px_at(l1, 4, 4) == abgr(128, 220, 40, 60));
    assert(px_at(l1, 8, 8) == 0);

    ec_clipboard_clear();
    assert(ec_clipboard_has_data() == 0);
    printf("PASS clipboard\n");
}

static void test_groups_palettes_presets(void) {
    ec_group_clear_all();
    int32_t g1 = ec_group_create("Lineart", 0);
    int32_t g2 = ec_group_create("Shading", g1);
    assert(g1 > 0 && g2 > 0 && ec_group_count() == 2);
    assert(ec_group_assign_layer(5, g2) == 1);
    assert(ec_group_get_layer_group(5) == g2);
    assert(ec_group_set(g2, "Shadows", -1, 0, 180, 0) == 1);
    ec_group_info_t gi = {0};
    assert(ec_group_get_info(1, &gi) == 1 && gi.visible == 0 && gi.opacity == 180 && strcmp(gi.name, "Shadows") == 0);
    assert(ec_group_move(g2, -1) == 1);
    assert(ec_group_get_info(0, &gi) == 1 && gi.id == g2);
    assert(ec_group_remove(g2) == 1);
    assert(ec_group_get_layer_group(5) == g1); /* reparented */
    ec_group_clear_all();

    ec_palette_clear_all();
    int32_t p1 = ec_palette_create("Warm");
    assert(p1 > 0 && ec_palette_get_active() == p1);
    assert(ec_palette_add_color(p1, abgr(255, 255, 100, 50)) == 0);
    assert(ec_palette_add_color(p1, abgr(255, 255, 200, 100)) == 1);
    uint32_t cols[4] = {0};
    assert(ec_palette_get_colors(p1, cols, 4) == 2);
    assert(cols[1] == abgr(255, 255, 200, 100));
    assert(ec_palette_remove_color(p1, 0) == 1);
    assert(ec_palette_get_colors(p1, cols, 4) == 1);
    assert(cols[0] == abgr(255, 255, 200, 100));
    assert(ec_palette_remove(p1) == 1 && ec_palette_count() == 0);

    ec_brush_preset_clear_all();
    int32_t bid = ec_brush_preset_save("Inker", "Pen", "{\"size\":12,\"opacity\":95}");
    assert(bid > 0 && ec_brush_preset_count() == 1);
    ec_brush_preset_entry_t be = {0};
    assert(ec_brush_preset_find(bid, &be) == 1);
    assert(strcmp(be.name, "Inker") == 0 && strstr(be.json, "\"size\":12") != NULL);
    assert(ec_brush_preset_remove(bid) == 1 && ec_brush_preset_count() == 0);
    printf("PASS groups_palettes_presets\n");
}

static void test_guide_boolean_and_selection(void) {
    const float a[] = { 10, 10, 30, 10, 30, 30, 10, 30 };
    const float b[] = { 20, 10, 40, 10, 40, 30, 20, 30 };
    float out[64] = {0};
    int32_t ni = ec_guide_boolean(EC_BOOL_INTERSECT, a, 4, b, 4, out, 32);
    assert(ni >= 4);
    float minx = 1e9f, maxx = -1e9f;
    for (int i = 0; i < ni; i++) {
        if (out[i * 2] < minx) minx = out[i * 2];
        if (out[i * 2] > maxx) maxx = out[i * 2];
    }
    assert(fabsf(minx - 20.0f) < 0.1f && fabsf(maxx - 30.0f) < 0.1f);

    int32_t nu = ec_guide_boolean(EC_BOOL_UNION, a, 4, b, 4, out, 32);
    assert(nu >= 4);
    int32_t nd = ec_guide_boolean(EC_BOOL_DIFFERENCE, a, 4, b, 4, out, 32);
    assert(nd >= 2);

    ec_init(64, 64);
    assert(ec_guide_poly_to_selection(a, 4, 0) == 1);
    int32_t info[6] = {0};
    assert(ec_select_get_info(info) && info[0] == 1);
    printf("PASS guide_boolean_and_selection (inter=%d union=%d diff=%d)\n", ni, nu, nd);
}

static void test_guide_js_pattern(void) {
    const float rect[] = { 10, 10, 110, 10, 110, 110, 10, 110 };
    ec_guide_poly_t poly = { rect, 8 };
    ec_guide_fill_config_t cfg = { .spacing = 12.0f, .angle_deg = 0.0f, .jitter = 0.0f, .seed = 42 };
    const char *js =
        "const pts = [];"
        "for (let x = bounds.left - 10; x <= bounds.right + 10; x += 5) {"
        "  pts.push([x, bounds.cy + Math.sin(x * 0.1) * 15, 0.75]);"
        "}"
        "return [pts];";

    ec_guide_polyline_list_t list = {0};
    char err[256] = {0};
    assert(ec_guide_generate_fill_js(&poly, 1, js, &cfg, 1, 350, &list, err, sizeof(err)) == 1);
    assert(list.count >= 1 && list.lines[0].count >= 5);
    /* auto_clip keeps points strictly inside [10..110]. */
    for (int i = 0; i < list.count; i++) {
        for (int j = 0; j < list.lines[i].count; j++) {
            assert(list.lines[i].points[j].x >= 10.0f && list.lines[i].points[j].x <= 110.0f);
        }
    }
    ec_guide_free_polylines(&list);

    /* Timeout guard catches infinite loop cleanly. */
    assert(ec_guide_generate_fill_js(&poly, 1, "while(true){}", &cfg, 0, 50, &list, err, sizeof(err)) == 0);
    assert(err[0] != '\0');
    printf("PASS guide_js_pattern (err_guard='%s')\n", err);
}

static void test_text_backend(void) {
    char err[256] = {0};
    ec_guide_polyline_list_t list = {0};
    int32_t has = ec_guide_text_has_backend();
    if (!has) {
        assert(ec_guide_text_to_polylines("Oi", 10, 10, 32, 0.5f, &list, err, sizeof(err)) == 0);
        assert(strstr(err, "stb_truetype") != NULL);
        printf("PASS text_backend_stub (waiting for stb_truetype.h)\n");
    } else {
        assert(ec_guide_text_load_font("/usr/share/fonts/adwaita-sans-fonts/AdwaitaSans-Regular.ttf") == 1);
        assert(ec_guide_text_to_polylines("Esenho", 10, 10, 32, 0.5f, &list, err, sizeof(err)) == 1);
        assert(list.count > 0);
        ec_guide_free_polylines(&list);
        ec_guide_text_unload_font();
        printf("PASS text_backend_stb_truetype\n");
    }
}

int main(void) {
    test_clipboard();
    test_groups_palettes_presets();
    test_guide_boolean_and_selection();
    test_guide_js_pattern();
    test_text_backend();
    printf("ALL 5 CORE EXTENSION SUITES PASSED!\n");
    return 0;
}
