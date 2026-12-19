#include <stdio.h>
#include <stdint.h>
#include <string.h>
#include "esenho_core.h"

static uint32_t rgba(uint8_t r, uint8_t g, uint8_t b, uint8_t a) {
    return (uint32_t)r | ((uint32_t)g << 8) | ((uint32_t)b << 16) | ((uint32_t)a << 24);
}

int main(void) {
    printf("=== 02: Brushes, Strokes, Curves & Preset JSON ===\n");

    ec_init(512, 512);
    printf("total brushes: %d\n", ec_brush_count());
    for (int32_t i = 0; i < 5 && i < ec_brush_count(); i++) {
        printf("  brush[%d]: %s\n", i, ec_brush_id(i));
    }

    /* Select brush and configure parameters */
    ec_brush_reset();
    ec_brush_select("bristle_oil");
    ec_brush_set_size(24.0f);
    ec_brush_set_type(0);
    ec_brush_set_shape(0);
    ec_brush_set_param(0, 80);
    ec_brush_set_plugin_param(0, 50);
    ec_brush_set_pressure_map(20, 100, 1, 1.2f);
    ec_brush_set_procedural_spacing(0.15f);
    ec_brush_set_procedural_opacity(0.95f);
    ec_brush_set_symmetry(4); /* 8-way radial symmetry */
    ec_select_shape("circle");
    ec_select_texture("paper");
    ec_set_stroke_replay(1);

    uint32_t orange = rgba(255, 112, 67, 255);
    ec_stroke_ext(0, 256, 120, 256, 120, orange, 0, 700, 0, 0, 0.016f);
    ec_stroke_ext(1, 256, 120, 360, 200, orange, 0, 950, 10, -5, 0.016f);
    ec_stroke_ext(2, 360, 200, 360, 200, orange, 0, 600, 0, 0, 0.016f);

    /* Affine shape (rotated ellipse) */
    const float m6[6] = { 0.866f, 0.5f, -0.5f, 0.866f, 256.0f, 120.0f };
    ec_draw_affine_shape(-90, -50, 90, 50, m6, 1, 0, rgba(56, 189, 248, 200));

    /* Parameter scope & preset aliases */
    char owner[64] = {0}, tool[64] = {0};
    ec_param_scope_owner("bristle_oil", 0, owner, sizeof(owner));
    ec_preset_canonical_tool_id("bristle_oil", tool, sizeof(tool));
    printf("param_common(0)=%d owner=%s canonical=%s is_alias=%d\n",
           ec_param_scope_is_common(0), owner,
           ec_preset_canonical_id("bristle_oil"),
           ec_preset_is_alias("bristle_oil"));
    printf("scope_matches=%d tool=%s\n",
           ec_param_scope_matches(owner, "size", "bristle_oil", 0, "size"), tool);

    /* Response curves & runtime */
    ec_curve_t curve;
    const float xs[3] = { 0.0f, 0.5f, 1.0f };
    const float ys[3] = { 0.2f, 0.9f, 0.4f };
    ec_curve_init(&curve, xs, ys, 3, EC_INTERP_SMOOTH);
    printf("curve(0.5)=%.3f map=%.3f\n",
           ec_curve_value_at(&curve, 0.5f),
           ec_curve_map_output(0.75f, 0.0f, 1.0f, 4.0f, 64.0f, 0));

    ec_curve_input_t inp = EC_INPUT_PRESSURE;
    ec_curve_input_from_name("pressure", &inp);
    ec_curve_interp_t interp = ec_curve_interp_from_name("smooth");

    ec_curve_runtime_t rt;
    ec_curve_runtime_init(&rt);
    ec_curve_binding_t b;
    memset(&b, 0, sizeof(b));
    b.target.id = 0;
    snprintf(b.target.name, sizeof(b.target.name), "size");
    b.target.min_val = 4.0f;
    b.target.max_val = 48.0f;
    b.target.kind = EC_TARGET_SLIDER;
    b.curve = curve;
    b.input = inp;
    b.scale = 1.0f;
    b.low = 0.0f;
    b.high = 1.0f;
    b.enabled = 1;
    (void)interp;
    ec_curve_runtime_add_binding(&rt, &b);

    ec_brush_set_symmetry(0);
    ec_stroke_ext_curved(&rt, 0, 80, 420, 80, 420, 0xFF22C55Eu, rgba(34, 197, 94, 255), 0, 500, 0, 0, 0.0, 0.016f);
    ec_stroke_ext_curved(&rt, 1, 80, 420, 430, 420, 0xFF22C55Eu, rgba(34, 197, 94, 255), 0, 950, 0, 0, 0.1, 0.016f);
    ec_stroke_ext_curved(&rt, 2, 430, 420, 430, 420, 0xFF22C55Eu, rgba(34, 197, 94, 255), 0, 300, 0, 0, 0.2, 0.016f);
    ec_curve_runtime_end(&rt);

    /* Apply preset JSON */
    const char *preset = "{\"brushId\":\"marker\",\"size\":20,\"color\":\"#38BDF8\"}";
    uint32_t out_color = 0;
    int32_t has_color = 0;
    int32_t ok = ec_brush_apply_preset_json(preset, strlen(preset), &rt, &out_color, &has_color);
    printf("apply_preset_json ok=%d has_color=%d color=0x%08X\n", ok, has_color, out_color);

    /* Guide stroke replay into an offscreen buffer */
    uint32_t buf[128 * 128] = {0};
    const float pts[8] = { 16, 64, 800, 0, 112, 64, 900, 2 };
    int32_t gok = ec_guide_stroke(buf, 128, 128, rgba(250, 204, 21, 255), 42, 0, "marker",
                                  pts, 8, NULL, 0, 0, 0, 0, 0, NULL, 0, 0);
    printf("guide_stroke rc=%d\n", gok);
    ec_save_png_rgba("out/02_guide_stroke.png", buf, 128, 128);

    ec_save_composite_png("out/02_brushes_curves.png");
    printf("saved out/02_brushes_curves.png\n");
    return 0;
}
