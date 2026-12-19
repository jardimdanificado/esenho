/**
 * Phase 3 "AFTER" oracle: pure C11 consumer of libesenho_wagnostic.so (zero Java/JNI).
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

static void fill_active(int w, int h, uint32_t col) {
    uint32_t *px = ec_layer_get_pixels(ec_layer_get_active());
    for (int i = 0; i < w * h; i++) px[i] = col;
}

static void scene_preset_json(const char *dir) {
    const char *json =
        "{"
        "\"id\":\"parity_preset\",\"name\":\"Parity Ink\",\"engine\":\"parametric\","
        "\"size\":28,\"opacity\":90,\"hardness\":72,\"flow\":85,\"spacing\":6,"
        "\"roundness\":65,\"angle\":30,\"shape\":\"circle\",\"texture\":\"none\","
        "\"pressure_min\":10,\"pressure_max\":95,\"pressure_curve\":\"s-curve\","
        "\"color\":\"#ff1c3b7a\""
        "}";

    const int W = 320, H = 200;
    ec_init(W, H);
    ec_set_surface(0);
    ec_set_stroke_replay(1);
    ec_brush_reset();
    fill_active(W, H, rgba(248, 245, 238, 255));

    uint32_t col = 0;
    int32_t has_col = 0;
    if (!ec_brush_apply_preset_json(json, 0, NULL, &col, &has_col) || !has_col) {
        fprintf(stderr, "Preset JSON load failed\n");
        exit(1);
    }

    float px = 24.f, py = 100.f;
    for (int i = 0; i <= 50; i++) {
        float u = (float)i / 50.f;
        float x = 24.f + u * 272.f;
        float y = 100.f + (float)sin((double)u * 3.14159265358979323846 * 2.5) * 60.f;
        int p = 150 + (int)floorf(800.f * (float)sin((double)u * 3.14159265358979323846) + 0.5f);
        int phase = (i == 0) ? 0 : (i == 50 ? 2 : 1);
        ec_stroke_ext(phase, px, py, x, y, col, 0, p, 0, 0, -1.f);
        px = x; py = y;
    }
    save_rgba(dir, "p1_preset_json_stroke", W, H, ec_layer_get_pixels(ec_layer_get_active()));
}

static void scene_affine_select_hsv(const char *dir) {
    const int W = 320, H = 220;
    ec_init(W, H);
    ec_set_surface(0);
    ec_brush_reset();
    fill_active(W, H, rgba(24, 30, 48, 255));

    double r1 = 22.0 * 3.14159265358979323846 / 180.0;
    float aff1[6] = { (float)cos(r1), (float)sin(r1), (float)(-sin(r1)), (float)cos(r1), 120.f, 105.f };
    ec_draw_affine_shape(-72.f, -44.f, 72.f, 44.f, aff1, 0, 0, rgba(46, 210, 224, 255));

    double r2 = -18.0 * 3.14159265358979323846 / 180.0;
    float aff2[6] = { (float)cos(r2), (float)sin(r2), (float)(-sin(r2)), (float)cos(r2), 220.f, 128.f };
    ec_draw_affine_shape(-66.f, -40.f, 66.f, 40.f, aff2, 1, 0, rgba(235, 72, 120, 255));

    ec_select_ellipse(70, 35, 180, 150, 0);
    ec_select_invert();
    ec_clear_selected_pixels();
    ec_select_clear();
    ec_layer_adjust_hsv(ec_layer_get_active(), 35, 12, 8);
    save_rgba(dir, "p2_affine_select_hsv", W, H, ec_layer_get_pixels(ec_layer_get_active()));
}

static void scene_project_java_to_c(const char *root_dir, const char *dir) {
    char path[512];
    snprintf(path, sizeof(path), "%s/from_java.esenho", root_dir);
    if (!ec_load_project_esenho(path)) {
        fprintf(stderr, "Failed to load Java .esenho project: %s\n", path);
        exit(1);
    }
    int32_t ids[16], n = 0;
    for (int32_t i = 0; i < ec_layer_get_order_count() && n < 16; i++) {
        int32_t id = ec_layer_get_order(i);
        if (id >= 3) ids[n++] = id;
    }
    if (n != 2) {
        fprintf(stderr, "Expected 2 drawing layers in Java .esenho, got %d\n", n);
        exit(1);
    }
    printf("JAVA->C .esenho LOADED: %dx%d layers=%d l0(op=%u,blend=%d) l1(op=%u,blend=%d,alphaLock=%d)\n",
           ec_get_width(), ec_get_height(), n,
           (unsigned)ec_layer_get_opacity(ids[0]), ec_layer_get_blend_mode(ids[0]),
           (unsigned)ec_layer_get_opacity(ids[1]), ec_layer_get_blend_mode(ids[1]),
           ec_layer_get_alpha_lock(ids[1]));
    save_rgba(dir, "p3_java_to_c_layer0", ec_get_width(), ec_get_height(), ec_layer_get_pixels(ids[0]));
    save_rgba(dir, "p3_java_to_c_layer1", ec_get_width(), ec_get_height(), ec_layer_get_pixels(ids[1]));
}

static void test_svg_render(const char *dir) {
    const char *svg =
        "<svg width=\"256\" height=\"160\" xmlns=\"http://www.w3.org/2000/svg\">"
        "<rect x=\"0\" y=\"0\" width=\"256\" height=\"160\" fill=\"#182034\"/>"
        "<circle cx=\"84\" cy=\"80\" r=\"50\" fill=\"#2ad2e0\"/>"
        "<rect x=\"126\" y=\"34\" width=\"88\" height=\"92\" rx=\"14\" fill=\"#eb4878\" opacity=\"0.85\"/>"
        "</svg>";
    uint32_t *px = (uint32_t *)calloc(256 * 160, 4);
    if (ec_render_svg_to_rgba(svg, 0, px, 256, 160, 1.f)) {
        char path[512];
        snprintf(path, sizeof(path), "%s/svg_demo.png", dir);
        ec_save_png_rgba(path, px, 256, 160);
    }
    free(px);
}

int main(int argc, char **argv) {
    if (argc < 2) return 1;
    char after_dir[512];
    snprintf(after_dir, sizeof(after_dir), "%s/after", argv[1]);
    scene_preset_json(after_dir);
    scene_affine_select_hsv(after_dir);
    scene_project_java_to_c(argv[1], after_dir);
    test_svg_render(after_dir);
    printf("AfterPhase3Oracle done -> %s\n", after_dir);
    return 0;
}
