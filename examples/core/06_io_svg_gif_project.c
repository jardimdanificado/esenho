#include <stdio.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include "esenho_core.h"

static uint32_t rgba(uint8_t r, uint8_t g, uint8_t b, uint8_t a) {
    return (uint32_t)r | ((uint32_t)g << 8) | ((uint32_t)b << 16) | ((uint32_t)a << 24);
}

int main(void) {
    printf("=== 06: SVG, PNG, GIF & .esenho Project I/O ===\n");

    /* 1. Render SVG to RGBA buffer and save PNG */
    const char *svg =
        "<svg xmlns='http://www.w3.org/2000/svg' width='256' height='256'>"
        "  <rect x='16' y='16' width='224' height='224' rx='32' fill='#1e293b'/>"
        "  <circle cx='128' cy='128' r='72' fill='#f97316'/>"
        "  <circle cx='128' cy='128' r='32' fill='#fef08a'/>"
        "</svg>";
    const int32_t w = 256, h = 256;
    uint32_t *svg_buf = calloc((size_t)(w * h), sizeof(uint32_t));
    int32_t src = ec_render_svg_to_rgba(svg, strlen(svg), svg_buf, w, h, 1.0f);
    printf("render_svg_to_rgba rc=%d\n", src);
    ec_save_png_rgba("out/06_svg.png", svg_buf, w, h);

    /* Reload PNG to verify roundtrip */
    uint32_t *loaded = NULL;
    int32_t lw = 0, lh = 0;
    int32_t lrc = ec_load_png_rgba("out/06_svg.png", &loaded, &lw, &lh);
    printf("load_png_rgba rc=%d size=%dx%d\n", lrc, lw, lh);
    free(loaded);
    free(svg_buf);

    /* 2. Build a 3-layer animation and export GIF */
    ec_init(256, 256);
    ec_brush_select("marker");
    ec_brush_set_size(40.0f);

    int32_t l0 = ec_layer_get_active();
    ec_stroke_ext(0, 64, 128, 64, 128, rgba(239, 68, 68, 255), 0, 1000, 0, 0, 0.016f);
    ec_stroke_ext(2, 64, 128, 64, 128, rgba(239, 68, 68, 255), 0, 1000, 0, 0, 0.016f);

    int32_t l1 = ec_layer_add();
    ec_layer_select(l1);
    ec_stroke_ext(0, 128, 128, 128, 128, rgba(34, 197, 94, 255), 0, 1000, 0, 0, 0.016f);
    ec_stroke_ext(2, 128, 128, 128, 128, rgba(34, 197, 94, 255), 0, 1000, 0, 0, 0.016f);

    int32_t l2 = ec_layer_add();
    ec_layer_select(l2);
    ec_stroke_ext(0, 192, 128, 192, 128, rgba(59, 130, 246, 255), 0, 1000, 0, 0, 0.016f);
    ec_stroke_ext(2, 192, 128, 192, 128, rgba(59, 130, 246, 255), 0, 1000, 0, 0, 0.016f);

    ec_save_active_layer_png("out/06_active_layer.png");
    ec_save_composite_png("out/06_composite.png");

    int32_t ids[3] = { l0, l1, l2 };
    int32_t grc = ec_export_gif_layers("out/06_anim.gif", ids, 3, 250, 0);
    printf("export_gif_layers rc=%d\n", grc);

    /* 3. Save & reload .esenho project (format 9 ZIP) */
    int32_t prc = ec_save_project_esenho("out/06_project.esenho", "[\"Red\",\"Green\",\"Blue\"]");
    int32_t rrc = ec_load_project_esenho("out/06_project.esenho");
    printf("save_project=%d load_project=%d layers=%d\n", prc, rrc, ec_layer_get_order_count());

    printf("saved out/06_svg.png, out/06_active_layer.png, out/06_composite.png, out/06_anim.gif, out/06_project.esenho\n");
    return 0;
}
