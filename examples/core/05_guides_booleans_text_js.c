#include <stdio.h>
#include <stdint.h>
#include <stdlib.h>
#include <math.h>
#include "esenho_core.h"

static uint32_t rgba(uint8_t r, uint8_t g, uint8_t b, uint8_t a) {
    return (uint32_t)r | ((uint32_t)g << 8) | ((uint32_t)b << 16) | ((uint32_t)a << 24);
}

static const char *fill_pattern_name(ec_fill_pattern_t p) {
    switch (p) {
        case EC_FILL_PARALLEL:           return "PARALLEL";
        case EC_FILL_CROSSHATCH:         return "CROSSHATCH";
        case EC_FILL_TRIPLE_HATCH:       return "TRIPLE_HATCH";
        case EC_FILL_DIAMOND_HATCH:      return "DIAMOND_HATCH";
        case EC_FILL_CONTOUR_INSET:      return "CONTOUR_INSET";
        case EC_FILL_CONTOUR_OUTLINE:    return "CONTOUR_OUTLINE";
        case EC_FILL_CONCENTRIC_CIRCLES: return "CONCENTRIC_CIRCLES";
        case EC_FILL_RADIAL_RAYS:        return "RADIAL_RAYS";
        case EC_FILL_BRICK_GRID:         return "BRICK_GRID";
        case EC_FILL_DOT_GRID:           return "DOT_GRID";
        case EC_FILL_CROSS_STIPPLE:      return "CROSS_STIPPLE";
        case EC_FILL_ORGANIC_WEAVE:      return "ORGANIC_WEAVE";
        case EC_FILL_STIPPLING:          return "STIPPLING";
        case EC_FILL_SCRIBBLE:           return "SCRIBBLE";
        case EC_FILL_ZIGZAG:             return "ZIGZAG";
        case EC_FILL_WAVY_FLOW:          return "WAVY_FLOW";
        case EC_FILL_SPIRAL:             return "SPIRAL";
        default:                         return "UNKNOWN";
    }
}

int main(int argc, char **argv) {
    printf("=== 05: All 17 Guide Fills, JS Pattern, 4 Booleans, Text & Live QuickJS Brush ===\n");

    /* 1. XorWow RNG sequence */
    ec_xorwow_t rng;
    ec_xorwow_init(&rng, 12345);
    printf("xorwow[0..2]: %u (%.3f), %u (%.3f), %u (%.3f)\n",
           ec_xorwow_next_u32(&rng), ec_xorwow_next_float(&rng),
           ec_xorwow_next_u32(&rng), ec_xorwow_next_float(&rng),
           ec_xorwow_next_u32(&rng), ec_xorwow_next_float(&rng));

    /* 2. Contact sheet of ALL 17 built-in vector guide fill patterns */
    const int32_t cell = 128, cols = 5, rows = 4;
    const int32_t sheet_w = cell * cols, sheet_h = cell * rows;
    ec_init(sheet_w, sheet_h);
    ec_select_all(0);
    ec_fill_selection(rgba(15, 23, 42, 255));
    ec_select_clear();

    for (int p = 0; p < 17; p++) {
        int col = p % cols;
        int row = p / cols;
        float x0 = (float)(col * cell + 14);
        float y0 = (float)(row * cell + 14);
        float x1 = (float)(col * cell + cell - 14);
        float y1 = (float)(row * cell + cell - 14);
        const float sq[8] = { x0, y0, x1, y0, x1, y1, x0, y1 };
        ec_guide_poly_t poly = { sq, 8 };
        ec_guide_fill_config_t cfg = {
            .pattern = (ec_fill_pattern_t)p,
            .angle_deg = 28.0f,
            .spacing = 12.0f,
            .overshoot = 1.0f,
            .jitter = 0.15f,
            .seed = 42 + p,
            .even_odd = 1
        };
        ec_guide_polyline_list_t list = {0};
        int32_t rc = ec_guide_generate_fill(&poly, 1, &cfg, &list);
        printf("  fill[%2d] %-19s rc=%d lines=%d\n", p, fill_pattern_name((ec_fill_pattern_t)p), rc, list.count);
        if (rc && list.count > 0) {
            uint8_t r = (uint8_t)(80 + (p * 37) % 175);
            uint8_t g = (uint8_t)(120 + (p * 53) % 135);
            uint8_t b = (uint8_t)(160 + (p * 29) % 95);
            ec_guide_apply_fill_polylines(&list, sheet_w, sheet_h, rgba(r, g, b, 255),
                                          (uint32_t)(100 + p), 0, "marker", 2.0f, 100, 100, 100, 10);
        }
        ec_guide_free_polylines(&list);
    }
    ec_save_composite_png("out/05_all_17_fills.png");
    printf("saved out/05_all_17_fills.png (%dx%d)\n", sheet_w, sheet_h);

    /* 3. Real JS guide fill pattern (concentric wavy arcs) */
    const float box[8] = { 40, 40, 360, 40, 360, 360, 40, 360 };
    ec_guide_poly_t box_poly = { box, 8 };
    ec_guide_fill_config_t jcfg = {
        .pattern = EC_FILL_PARALLEL,
        .angle_deg = 0.0f,
        .spacing = 14.0f,
        .overshoot = 0.0f,
        .jitter = 0.0f,
        .seed = 99,
        .even_odd = 1
    };
    const char *js_fill =
        "const lines = [];\n"
        "for (let y = bounds.top + 8; y < bounds.bottom - 8; y += params.spacing) {\n"
        "  const pts = [];\n"
        "  for (let x = bounds.left; x <= bounds.right; x += 8) {\n"
        "    const wy = y + Math.sin((x - bounds.left) * 0.05 + y * 0.04) * 6;\n"
        "    pts.push({ x: x, y: wy, pressure: 0.7 + 0.3 * Math.sin(x * 0.03) });\n"
        "  }\n"
        "  lines.push(pts);\n"
        "}\n"
        "return lines;\n";
    char err[256] = {0};
    ec_guide_polyline_list_t js_list = {0};
    int32_t jrc = ec_guide_generate_fill_js(&box_poly, 1, js_fill, &jcfg, 1, 500, &js_list, err, sizeof(err));
    printf("generate_fill_js: rc=%d lines=%d err='%s'\n", jrc, js_list.count, err);
    ec_init(400, 400);
    ec_select_all(0);
    ec_fill_selection(rgba(17, 24, 39, 255));
    ec_select_clear();
    if (jrc && js_list.count > 0) {
        ec_guide_apply_fill_polylines(&js_list, 400, 400, rgba(56, 189, 248, 255),
                                      99, 0, "marker", 3.0f, 100, 100, 100, 10);
    }
    ec_guide_free_polylines(&js_list);
    ec_save_composite_png("out/05_js_fill.png");

    /* 4. All 4 polygon boolean operations side by side */
    ec_init(640, 200);
    ec_select_all(0);
    ec_fill_selection(rgba(15, 23, 42, 255));
    ec_select_clear();
    const ec_bool_op_t ops[4] = { EC_BOOL_UNION, EC_BOOL_INTERSECT, EC_BOOL_DIFFERENCE, EC_BOOL_XOR };
    const char *op_names[4] = { "UNION", "INTERSECT", "DIFFERENCE", "XOR" };
    uint32_t op_colors[4] = {
        rgba(34, 197, 94, 255),
        rgba(56, 189, 248, 255),
        rgba(249, 115, 22, 255),
        rgba(168, 85, 247, 255)
    };
    for (int i = 0; i < 4; i++) {
        float ox = (float)(i * 155 + 20);
        const float a[8] = { ox, 30, ox + 80, 30, ox + 80, 110, ox, 110 };
        const float b[8] = { ox + 40, 70, ox + 120, 70, ox + 120, 150, ox + 40, 150 };
        float out_xy[512] = {0};
        int32_t npts = ec_guide_boolean(ops[i], a, 4, b, 4, out_xy, 256);
        printf("  boolean %-10s -> %d vertices\n", op_names[i], npts);
        if (npts > 2) {
            ec_guide_poly_to_selection(out_xy, npts, 0);
            ec_fill_selection(op_colors[i]);
            ec_select_clear();
        }
    }
    ec_save_composite_png("out/05_booleans.png");

    /* 5. Vector text outlines (optional .ttf via argv[1]) */
    printf("text backend available: %d\n", ec_guide_text_has_backend());
    if (argc > 1 && ec_guide_text_load_font(argv[1]) == 0) {
        ec_guide_polyline_list_t tlist = {0};
        int32_t trc = ec_guide_text_to_polylines("Esenho Core", 20, 110, 56.0f, 0.5f, &tlist, err, sizeof(err));
        printf("text_to_polylines: rc=%d contours=%d\n", trc, tlist.count);
        ec_guide_free_polylines(&tlist);
        ec_guide_text_unload_font();
    } else {
        printf("pass a .ttf path as argv[1] to render vector text outlines\n");
    }

    /* 6. Real QuickJS procedural brush (preview + live stroke) */
    ec_js_brush_limits_t lim;
    ec_js_brush_get_limits(&lim);
    lim.open_timeout_ms = 250;
    ec_js_brush_set_limits(&lim);
    ec_js_brush_reset_limits();

    const char *js_brush =
        "var brush = {\n"
        "  strokeBegin: function(s, x, y, r, p, a, sp, col, er) {},\n"
        "  renderDab: function(s, x, y, r, p, a, sp, col, er) {\n"
        "    var count = (s.params && s.params.dots) ? s.params.dots : 5;\n"
        "    var spread = Math.max(4, r * (0.4 + p * 0.8));\n"
        "    for (var i = 0; i < count; i++) {\n"
        "      var ang = s.random() * Math.PI * 2;\n"
        "      var dist = s.random() * spread;\n"
        "      var dx = Math.cos(ang) * dist;\n"
        "      var dy = Math.sin(ang) * dist;\n"
        "      s.fillCircle(x + dx, y + dy, Math.max(1.5, r * 0.28 * (0.5 + s.random())), col, 0.75, 0);\n"
        "    }\n"
        "  },\n"
        "  strokeEnd: function(s, x, y, r, p, a, sp, col, er) {}\n"
        "};\n"
        "brush;\n";

    uint32_t *preview = calloc(200 * 140, sizeof(uint32_t));
    const char *perr = ec_js_brush_preview(js_brush, "{\"dots\":7}", preview, 200 * 140);
    printf("js_brush_preview: %s\n", perr ? perr : "OK");
    ec_save_png_rgba("out/05_js_brush_preview.png", preview, 200, 140);
    free(preview);

    /* Live JS brush stroke on a 400x200 canvas */
    ec_init(400, 200);
    ec_brush_set_size(22.0f);
    const char *berr = ec_js_brush_begin(js_brush, "{\"dots\":6}", 0.15f);
    printf("js_brush_begin: %s\n", berr ? berr : "OK");
    if (!berr) {
        ec_js_brush_set_param("dots", 8);
        ec_js_brush_segment(0, 40.0f, 100.0f, 0.5f, 0, 0, 0xFF38BDF8u, 0, 0.016f);
        for (int i = 1; i <= 24; i++) {
            float t = (float)i / 24.0f;
            float x = 40.0f + t * 320.0f;
            float y = 100.0f + sinf(t * 6.28318f) * 55.0f;
            float p = 0.35f + 0.65f * sinf(t * 3.14159f);
            ec_js_brush_segment(i == 24 ? 2 : 1, x, y, p, 0, 0, 0xFF38BDF8u, 0, 0.016f);
        }
        ec_js_brush_cancel();
    }
    ec_save_composite_png("out/05_js_brush_stroke.png");
    printf("saved out/05_all_17_fills.png, out/05_js_fill.png, out/05_booleans.png, out/05_js_brush_preview.png, out/05_js_brush_stroke.png\n");
    return 0;
}
