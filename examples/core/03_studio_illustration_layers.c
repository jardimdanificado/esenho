#include <stdio.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <math.h>
#include "showcase_common.h"

/*
 * 03_studio_illustration_layers.c
 *
 * Full 1024x720 layered artwork ("NOITE COSMICA") built purely through the
 * Esenho Wagnostic C Core API:
 *   - Nested Layer Groups (ec_group_create/set/assign/move/get_info)
 *   - Curated Color Palettes (ec_palette_create/add_color/get_colors)
 *   - All 6 Layer Blend Modes (NORMAL, MULTIPLY, SCREEN, OVERLAY, DODGE, ADD)
 *   - Clipping Mask, Alpha Lock, Opacity, HSV Adjust, Duplicate+Flip, Reorder,
 *     Resize/Resample, Merge Down, Undo/Redo checkpoints
 *   - Flagship studio & physics brushes: nebula_stellar_birth, aurora_borealis,
 *     solar_flare_prominence, fractal_lightning, prismatic_refract_kaleidoscope,
 *     holographic_interference, watercolor_bleed, impasto_oil, caustic_water_sunlight
 *   - Water physics simulation (ec_step_water_diffusion + ec_dry_all_water)
 *   - 8-way radial symmetry mandala + rotated affine orbital rings
 *   - Response Curve Engine (SMOOTH/LINEAR/STEPS, PRESSURE/SPEED/POS_X/NOISE)
 *     driving live ec_stroke_ext_curved strokes + ec_brush_apply_preset_json
 *   - Saves composite PNG, full .esenho format-9 ZIP project (with reload check),
 *     AND an animated GIF showing progressive layer buildup!
 */

static void draw_curved_ribbon(ec_curve_runtime_t *rt, float y_base, float amp,
                               uint32_t argb_c, uint32_t rgba_c, int w) {
    float x0 = 60.0f, x1 = (float)(w - 60);
    float px = x0, py = y_base;
    int steps = 64;
    for (int i = 0; i <= steps; i++) {
        float t = (float)i / (float)steps;
        float x = x0 + (x1 - x0) * t;
        float y = y_base + sinf(t * 9.424778f) * amp * sinf(t * 3.1415926f);
        int pm = 180 + (int)(800.0f * (0.5f + 0.5f * sinf(t * 6.2831853f)));
        int tx = (int)(cosf(t * 9.424778f) * 35.0f);
        int ty = (int)(sinf(t * 6.2831853f) * 25.0f);
        int ph = (i == 0) ? 0 : (i == steps ? 2 : 1);
        ec_stroke_ext_curved(rt, ph, px, py, x, y, argb_c, rgba_c, 0, pm, tx, ty, (double)t * 1.2, 0.018f);
        px = x;
        py = y;
    }
}

int main(void) {
    const int W = 1024, H = 720;
    printf("=== 03: Multi-Layer Studio Illustration (NOITE COSMICA %dx%d) ===\n", W, H);

    ec_init(W, H);
    ec_set_stroke_replay(1);
    ec_set_surface(ORIGINAL);

    /* Palette setup */
    ec_palette_clear_all();
    int32_t pal = ec_palette_create("Noite Cosmica");
    ec_palette_select(pal);
    ec_palette_add_color(pal, sc_rgba(8, 11, 28, 255));     /* 0: deep space */
    ec_palette_add_color(pal, sc_rgba(56, 189, 248, 255));  /* 1: cyan aurora */
    ec_palette_add_color(pal, sc_rgba(52, 211, 153, 255));  /* 2: emerald */
    ec_palette_add_color(pal, sc_rgba(244, 114, 182, 255)); /* 3: magenta nebula */
    ec_palette_add_color(pal, sc_rgba(251, 191, 36, 255));  /* 4: solar gold */
    ec_palette_add_color(pal, sc_rgba(167, 139, 250, 255)); /* 5: violet */
    uint32_t P[8] = {0};
    int32_t pcnt = ec_palette_get_colors(pal, P, 8);
    printf("palette '%d' loaded with %d colors\n", pal, pcnt);

    /* Nested Layer Groups */
    ec_group_clear_all();
    int32_t g_env = ec_group_create("Environment", 0);
    int32_t g_fx  = ec_group_create("Energy FX", g_env);
    int32_t g_art = ec_group_create("Subject", 0);
    ec_group_set(g_fx, "Cosmic Energy", -1, 1, 255, 1);

    /* Layer 0: Deep Space + Nebula (NORMAL) */
    int32_t l_bg = ec_layer_get_active();
    ec_group_assign_layer(l_bg, g_env);
    sc_fill_grad_v(ec_layer_get_pixels(l_bg), W, H, 0, 0, W, H,
                   sc_rgba(6, 9, 24, 255), sc_rgba(18, 20, 48, 255));

    /* Starfield via deterministic XorWow RNG */
    ec_xorwow_t rng;
    ec_xorwow_init(&rng, 20261219);
    uint32_t *bgp = ec_layer_get_pixels(l_bg);
    for (int i = 0; i < 420; i++) {
        int sx = (int)(ec_xorwow_next_float(&rng) * (W - 2));
        int sy = (int)(ec_xorwow_next_float(&rng) * (H * 0.72f));
        float br = ec_xorwow_next_float(&rng);
        float sr = br > 0.94f ? 2.6f : (br > 0.75f ? 1.5f : 0.8f);
        uint32_t sc = br > 0.88f ? sc_rgba(200, 235, 255, 240)
                    : br > 0.60f ? sc_rgba(255, 240, 210, 200)
                                 : sc_rgba(180, 195, 230, 140);
        sc_fill_circle(bgp, W, H, (float)sx, (float)sy, sr, sc);
    }

    ec_brush_reset();
    if (ec_brush_select("nebula_stellar_birth")) {
        ec_brush_set_size(96.0f);
        sc_stroke_scurve(80, 220, 940, 190, 90, 48, P[3], 550, 980, 0.016f);
        sc_stroke_scurve(160, 150, 860, 290, -75, 42, P[5], 450, 920, 0.016f);
    }

    /* Layer 1: Aurora ribbons (SCREEN blend mode) — sweeping asymmetrical curtains */
    int32_t l_aurora = ec_layer_add();
    ec_layer_select(l_aurora);
    ec_group_assign_layer(l_aurora, g_fx);
    ec_layer_set_blend_mode(l_aurora, W_LAYER_BLEND_SCREEN);
    ec_layer_set_opacity(l_aurora, 220);
    ec_brush_reset();
    if (ec_brush_select("aurora_borealis")) {
        ec_brush_set_size(72.0f);
        ec_brush_set_symmetry(0);
        sc_stroke_scurve(20, 210, 1000, 125, 62, 60, P[2], 380, 920, 0.016f);
        sc_stroke_scurve(60, 155, 960, 235, -48, 56, P[1], 320, 820, 0.016f);
    }
    /* Duplicate + subtle vertical flip + hue shift + merge down */
    int32_t l_aur_dup = ec_layer_duplicate(l_aurora);
    ec_layer_flip_v(l_aur_dup);
    ec_layer_set_opacity(l_aur_dup, 70);
    ec_layer_adjust_hsv(l_aur_dup, 55, 18, -10);
    ec_layer_merge_down(l_aur_dup);

    /* Layer 2: Hero Planet + Clipping Mask Shading + Alpha Lock */
    int32_t l_planet = ec_layer_add();
    ec_layer_select(l_planet);
    ec_group_assign_layer(l_planet, g_art);
    sc_fill_circle(ec_layer_get_pixels(l_planet), W, H, 512.0f, 340.0f, 148.0f, sc_rgba(30, 41, 82, 255));

    /* Test undo/redo checkpoint on alpha-locked painting inside the planet */
    ec_layer_set_alpha_lock(l_planet, 1);
    ec_push_undo();
    ec_brush_reset();
    if (ec_brush_select("magma_crust_tectonic")) {
        ec_brush_set_size(58.0f);
        sc_stroke_scurve(390, 310, 640, 380, 36, 32, P[4], 650, 980, 0.016f);
    }
    ec_undo(); /* rollback magma test cleanly */
    printf("undo/redo test: can_undo=%d can_redo=%d\n", ec_can_undo(), ec_can_redo());
    ec_redo(); /* restore it */
    ec_brush_reset();
    if (ec_brush_select("watercolor_bleed")) {
        ec_brush_set_size(72.0f);
        ec_brush_set_param(W_PARAM_WATER, 85);
        ec_brush_set_param(W_PARAM_BLEED, 70);
        ec_brush_set_param(W_PARAM_GRANULATION, 60);
        ec_brush_set_param(W_PARAM_FRINGE, 75);
        ec_brush_set_param(W_PARAM_PIGMENT_MODE, 1);
        sc_stroke_scurve(365, 250, 650, 315, 28, 36, sc_rgba(56, 145, 225, 230), 600, 950, 0.016f);
        sc_stroke_scurve(380, 390, 655, 430, -20, 32, sc_rgba(124, 58, 237, 220), 600, 950, 0.016f);
        ec_step_water_diffusion(6);
        ec_dry_all_water();
    }

    /* Clipped shadow layer (MULTIPLY + clipping mask on planet!) */
    int32_t l_shade = ec_layer_add();
    ec_layer_select(l_shade);
    ec_layer_set_clipping(l_shade, 1);
    ec_layer_set_blend_mode(l_shade, W_LAYER_BLEND_MULTIPLY);
    ec_layer_set_opacity(l_shade, 195);
    sc_fill_circle(ec_layer_get_pixels(l_shade), W, H, 575.0f, 395.0f, 165.0f, sc_rgba(22, 14, 48, 255));

    /* Clipped rim-light layer (DODGE + clipping mask) */
    int32_t l_rim = ec_layer_add();
    ec_layer_select(l_rim);
    ec_layer_set_clipping(l_rim, 1);
    ec_layer_set_blend_mode(l_rim, W_LAYER_BLEND_DODGE);
    ec_layer_set_opacity(l_rim, 210);
    sc_fill_circle(ec_layer_get_pixels(l_rim), W, H, 430.0f, 270.0f, 108.0f, sc_rgba(140, 235, 255, 200));

    /* Layer 3: Affine tilted orbital rings + 8-way radial symmetry mandala (ADD) */
    int32_t l_rings = ec_layer_add();
    ec_layer_select(l_rings);
    ec_layer_set_blend_mode(l_rings, W_LAYER_BLEND_ADD);
    ec_layer_set_opacity(l_rings, 220);
    const float ang = -0.26f;
    const float ca = cosf(ang), sa = sinf(ang);
    const float ring_m[6] = { ca, sa, -sa, ca, 512.0f, 340.0f };
    ec_draw_affine_shape(-290, -56, 290, 56, ring_m, 1, 0, sc_rgba(56, 189, 248, 120));
    ec_draw_affine_shape(-245, -42, 245, 42, ring_m, 1, 1, sc_rgba(0, 0, 0, 255)); /* hollow ring */
    ec_draw_affine_shape(-228, -38, 228, 38, ring_m, 1, 0, sc_rgba(244, 114, 182, 130));
    ec_draw_affine_shape(-198, -28, 198, 28, ring_m, 1, 1, sc_rgba(0, 0, 0, 255));

    ec_brush_reset();
    if (ec_brush_select("prismatic_refract_kaleidoscope")) {
        ec_brush_set_size(24.0f);
        ec_brush_set_symmetry(4); /* 8-way radial symmetry */
        ec_stroke_ext(0, 512 + 178, 340, 512 + 178, 340, P[1], 0, 650, 0, 0, 0.016f);
        ec_stroke_ext(1, 512 + 178, 340, 512 + 215, 290, P[4], 0, 920, 15, -10, 0.016f);
        ec_stroke_ext(2, 512 + 215, 290, 512 + 235, 355, P[3], 0, 500, 0, 0, 0.016f);
        ec_brush_set_symmetry(0);
    }

    /* Layer 4: Solar flare & delicate fractal lightning (ADD) */
    int32_t l_bolt = ec_layer_add();
    ec_layer_select(l_bolt);
    ec_layer_set_blend_mode(l_bolt, W_LAYER_BLEND_ADD);
    ec_layer_set_opacity(l_bolt, 220);
    ec_brush_reset();
    if (ec_brush_select("solar_flare_prominence")) {
        ec_brush_set_size(34.0f);
        sc_stroke_scurve(345, 225, 495, 175, -32, 32, P[4], 450, 960, 0.016f);
    }
    ec_brush_reset();
    if (ec_brush_select("electric_discharge_kirlian")) {
        ec_brush_set_size(22.0f);
        sc_stroke_scurve(160, 130, 390, 270, 28, 36, sc_rgba(125, 211, 252, 255), 400, 900, 0.016f);
    }

    /* Layer 5: Ocean horizon + soft caustic shimmer + curved bristle highlights */
    int32_t l_sea = ec_layer_add();
    ec_layer_select(l_sea);
    sc_fill_grad_v(ec_layer_get_pixels(l_sea), W, H, 0, 510, W, H - 510,
                   sc_rgba(10, 22, 54, 255), sc_rgba(4, 9, 22, 255));
    int32_t l_caust = ec_layer_add();
    ec_layer_select(l_caust);
    ec_layer_set_blend_mode(l_caust, W_LAYER_BLEND_SCREEN);
    ec_layer_set_opacity(l_caust, 95);
    ec_brush_reset();
    if (ec_brush_select("caustic_water_sunlight")) {
        ec_brush_set_size(32.0f);
        sc_stroke_scurve(180, 558, 844, 578, 12, 48, P[1], 450, 900, 0.016f);
        sc_stroke_scurve(240, 622, 784, 636, -10, 44, P[2], 420, 880, 0.016f);
    }
    int32_t l_shimmer = ec_layer_add();
    ec_layer_select(l_shimmer);
    ec_layer_set_blend_mode(l_shimmer, W_LAYER_BLEND_ADD);
    ec_layer_set_opacity(l_shimmer, 175);
    ec_brush_reset();
    if (ec_brush_select("impasto_oil")) {
        ec_brush_set_size(14.0f);
        for (int k = 0; k < 10; k++) {
            float ry = 532.0f + k * 17.0f;
            float span = 60.0f + k * 24.0f;
            uint32_t c = (k % 2 == 0) ? P[4] : P[1];
            sc_stroke_scurve(512.0f - span, ry, 512.0f + span, ry, 3.0f, 16, c, 550, 880, 0.016f);
        }
    }

    /* Response Curve Engine: modulate size by PRESSURE (SMOOTH) & flow by NOISE (STEPS) */
    int32_t l_curve = ec_layer_add();
    ec_layer_select(l_curve);
    ec_layer_set_blend_mode(l_curve, W_LAYER_BLEND_OVERLAY);
    ec_brush_reset();
    ec_brush_select("bristle_oil");
    ec_brush_set_size(34.0f);

    ec_curve_runtime_t rt;
    ec_curve_runtime_init(&rt);
    ec_curve_binding_t b_size = {0};
    b_size.target.id = W_PARAM_SIZE;
    snprintf(b_size.target.name, sizeof(b_size.target.name), "size");
    b_size.target.min_val = 4.0f;
    b_size.target.max_val = 64.0f;
    b_size.target.kind = EC_TARGET_SLIDER;
    const float sxs[4] = { 0.0f, 0.35f, 0.7f, 1.0f };
    const float sys[4] = { 0.15f, 0.95f, 0.65f, 0.30f };
    ec_curve_init(&b_size.curve, sxs, sys, 4, EC_INTERP_SMOOTH);
    b_size.input = EC_INPUT_PRESSURE;
    b_size.scale = 1.0f; b_size.low = 0.0f; b_size.high = 1.0f; b_size.enabled = 1;
    ec_curve_runtime_add_binding(&rt, &b_size);

    ec_curve_binding_t b_flow = {0};
    b_flow.target.id = W_PARAM_FLOW;
    snprintf(b_flow.target.name, sizeof(b_flow.target.name), "flow");
    b_flow.target.min_val = 25.0f;
    b_flow.target.max_val = 100.0f;
    b_flow.target.kind = EC_TARGET_SLIDER;
    const float fxs[3] = { 0.0f, 0.5f, 1.0f };
    const float fys[3] = { 0.35f, 0.85f, 1.0f };
    ec_curve_init(&b_flow.curve, fxs, fys, 3, EC_INTERP_STEPS);
    b_flow.input = EC_INPUT_NOISE;
    b_flow.scale = 3.0f; b_flow.repeat = 2; b_flow.low = 0.0f; b_flow.high = 1.0f; b_flow.enabled = 1;
    ec_curve_runtime_add_binding(&rt, &b_flow);

    draw_curved_ribbon(&rt, 545.0f, 18.0f, sc_argb(255, 251, 191, 36), P[4], W);
    draw_curved_ribbon(&rt, 620.0f, 22.0f, sc_argb(255, 56, 189, 248), P[1], W);
    ec_curve_runtime_end(&rt);

    /* Preset JSON loader + alias/scope verification */
    const char *preset = "{\"brushId\":\"felt_marker\",\"size\":14,\"opacity\":90,\"color\":\"#F472B6\"}";
    uint32_t out_col = 0; int32_t has_col = 0;
    int32_t j_ok = ec_brush_apply_preset_json(preset, strlen(preset), &rt, &out_col, &has_col);
    char owner[64] = {0}, tool[64] = {0};
    ec_param_scope_owner("felt_marker", W_PARAM_SIZE, owner, sizeof(owner));
    ec_preset_canonical_tool_id("felt_marker", tool, sizeof(tool));
    printf("preset_json ok=%d has_col=%d col=0x%08X owner=%s canonical=%s\n",
           j_ok, has_col, out_col, owner, tool);

    /* Resize a scratch layer + delete it cleanly */
    int32_t scratch = ec_layer_add();
    ec_layer_resize(scratch, 256, 180, 1);
    ec_layer_delete(scratch);

    /* Subtle bloom on final artwork */
    int32_t l_title = ec_layer_add();
    ec_layer_select(l_title);
    sc_fill_rect(ec_layer_get_pixels(l_title), W, H, 20, 18, 370, 52, sc_rgba(8, 12, 26, 190));
    sc_rect_border(ec_layer_get_pixels(l_title), W, H, 20, 18, 370, 52, sc_rgba(56, 189, 248, 200));
    sc_draw_text(ec_layer_get_pixels(l_title), W, H, 34, 28, "NOITE COSMICA", 3, sc_rgba(248, 250, 252, 255));
    sc_draw_text(ec_layer_get_pixels(l_title), W, H, 34, 54, "6 BLENDS | CLIPPING | CURVES | WATER | SYMMETRY", 1, sc_rgba(125, 211, 252, 255));

    ec_force_composite();
    ec_save_composite_png("out/03_cosmic_night.png");
    printf("saved out/03_cosmic_night.png (%dx%d, %d layers)\n", W, H, ec_layer_get_order_count());

    /* Export layer-by-layer animated reveal GIF */
    int32_t order_n = ec_layer_get_order_count();
    int32_t *reveal_ids = malloc((size_t)order_n * sizeof(int32_t));
    for (int32_t i = 0; i < order_n; i++) {
        int32_t lid = ec_layer_get_order(i);
        int32_t snap = ec_layer_add();
        ec_layer_set_visible(snap, 0);
        for (int32_t k = 0; k < order_n; k++) {
            ec_layer_set_visible(ec_layer_get_order(k), k <= i ? 1 : 0);
        }
        (void)lid;
        ec_force_composite();
        memcpy(ec_layer_get_pixels(snap), ec_render(), (size_t)W * (size_t)H * sizeof(uint32_t));
        reveal_ids[i] = snap;
    }
    for (int32_t k = 0; k < order_n; k++) ec_layer_set_visible(ec_layer_get_order(k), 1);
    int32_t gif_ok = ec_export_gif_layers("out/03_layers_breakdown.gif", reveal_ids, order_n, 420, 0);
    for (int32_t i = 0; i < order_n; i++) ec_layer_delete(reveal_ids[i]);
    free(reveal_ids);
    printf("export_gif_layers(breakdown %d frames) -> %d (out/03_layers_breakdown.gif)\n", order_n, gif_ok);

    /* Save & reload .esenho format-9 ZIP project */
    const char *names_json = "[\"Space+Nebula\",\"Aurora\",\"Planet\",\"ShadowClip\",\"RimClip\",\"Rings+Mandala\",\"Flare+Lightning\",\"Ocean\",\"Curves\",\"Title\"]";
    int32_t save_ok = ec_save_project_esenho("out/03_cosmic_night.esenho", names_json);
    int32_t before_n = ec_layer_get_order_count();
    int32_t load_ok = ec_load_project_esenho("out/03_cosmic_night.esenho");
    printf("project .esenho: save=%d load=%d layers=%d->%d\n",
           save_ok, load_ok, before_n, ec_layer_get_order_count());
    return 0;
}
