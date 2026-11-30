#include "esenho_brush_abi.h"
#include "quadro.h"

#include <assert.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

extern const char *brush_bristle_oil_get_info(void);
extern void brush_bristle_oil_init(int32_t w, int32_t h);
extern void brush_bristle_oil_set_param(int32_t idx, int32_t val);
extern void brush_bristle_oil_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_bristle_oil_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_bristle_oil_stroke_end(void);

static size_t count_opaque_pixels(const uint8_t *rgba, uint32_t w, uint32_t h) {
    size_t count = 0;
    for (uint32_t i = 0; i < w * h; i++) {
        if (rgba[i * 4 + 3] > 0) count++;
    }
    return count;
}

int main(void) {
    assert(esb_abi_version() == ((1u << 16) | 0u));

    esb_context_t *ctx = esb_context_create();
    assert(ctx != NULL);
    assert(esb_register_builtin_brushes(ctx) == ESB_OK);

    esb_brush_t *inker = esb_find_brush(ctx, "builtin:inker");
    assert(inker != NULL);
    assert(esb_find_brush(ctx, "builtin:watercolor") != NULL);

    /* 1. Sample cubic Bezier SVG path with synthetic taper */
    const char *svg_d = "M 12 64 C 40 12, 88 116, 116 64";
    esb_svg_sample_opts_t sample_opts = {
        .step_px = 3.0f,
        .taper_in = 0.2f,
        .taper_out = 0.2f,
        .base_pressure = 1.0f,
        .virtual_speed_px = 300.0f,
        .curvature_tilt = 0.5f,
        .seed = 42
    };
    size_t needed = 0;
    assert(esb_sample_svg_path(svg_d, &sample_opts, NULL, 0, &needed) == ESB_OK);
    assert(needed > 10);

    esb_stroke_point_t *pts = (esb_stroke_point_t *)malloc(sizeof(esb_stroke_point_t) * needed);
    assert(pts != NULL);
    size_t got = 0;
    assert(esb_sample_svg_path(svg_d, &sample_opts, pts, needed, &got) == ESB_OK);
    assert(got == needed);
    assert(pts[0].pressure < pts[got / 2].pressure);
    assert(pts[got - 1].pressure < pts[got / 2].pressure);

    /* 2. Attach response curve (progress -> W_PARAM_SIZE) and rasterize RGBA */
    esb_curve_t curve = {
        .param_id = W_PARAM_SIZE,
        .input = ESB_CURVE_INPUT_PROGRESS,
        .points = { {0.0f, 0.2f}, {0.5f, 1.0f}, {1.0f, 0.2f} },
        .point_count = 3,
        .min_out = 4.0f,
        .max_out = 18.0f,
        .enabled = 1
    };
    assert(esb_brush_set_curves(inker, &curve, 1) == ESB_OK);

    const uint32_t W = 128, H = 128;
    uint8_t *rgba = (uint8_t *)calloc(W * H * 4, 1);
    assert(rgba != NULL);
    esb_surface_t surface = {
        .width = W, .height = H, .stride_bytes = W * 4,
        .pixels = rgba, .format = ESB_OUTPUT_RGBA_STRAIGHT
    };
    assert(esb_stroke_points_rgba(ctx, inker, 0xFF112233u, 10.0f, pts, got, &surface) == ESB_OK);
    size_t painted = count_opaque_pixels(rgba, W, H);
    assert(painted > 50);

    /* 3. Pure vector SVG path expansion */
    size_t svg_len = 0;
    assert(esb_stroke_to_svg_paths(ctx, inker, 0xFF112233u, 10.0f, pts, got, NULL, 0, &svg_len) == ESB_ERR_BUFFER_TOO_SMALL);
    assert(svg_len > 32);
    char *svg_out = (char *)malloc(svg_len + 1);
    assert(svg_out != NULL);
    assert(esb_stroke_to_svg_paths(ctx, inker, 0xFF112233u, 10.0f, pts, got, svg_out, svg_len + 1, &svg_len) == ESB_OK);
    assert(strncmp(svg_out, "<path ", 6) == 0);
    assert(strstr(svg_out, " Z\"/>") != NULL);

    /* 4. Full SVG document rasterization via ABI */
    memset(rgba, 0, W * H * 4);
    const char *svg_doc =
        "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"128\" height=\"128\">"
        "<path d=\"M 16 64 L 112 64\" fill=\"none\" stroke=\"#ff4400\" stroke-width=\"8\" data-brush=\"flow:90,hardness:80\"/>"
        "</svg>";
    esb_svg_render_opts_t ropts = { .scale = 1.0f };
    assert(esb_render_svg_rgba(ctx, svg_doc, strlen(svg_doc), &ropts, &surface) == ESB_OK);
    assert(count_opaque_pixels(rgba, W, H) > 100);

    /* 5. Real plugin brush dispatch (bristle_oil) */
    esb_plugin_vtable_t oil_vt = {
        .default_spacing = 12.0f,
        .get_info = brush_bristle_oil_get_info,
        .init = brush_bristle_oil_init,
        .set_param = brush_bristle_oil_set_param,
        .stroke_begin = brush_bristle_oil_stroke_begin,
        .render_dab = brush_bristle_oil_render_dab,
        .stroke_end = brush_bristle_oil_stroke_end
    };
    esb_brush_t *oil = NULL;
    assert(esb_register_plugin_brush(ctx, "plugin:bristle_oil", &oil_vt, &oil) == ESB_OK);
    assert(oil != NULL);
    memset(rgba, 0, W * H * 4);
    assert(esb_stroke_points_rgba(ctx, oil, 0xFF336699u, 14.0f, pts, got, &surface) == ESB_OK);
    size_t oil_painted = count_opaque_pixels(rgba, W, H);
    assert(oil_painted > 50);

    free(svg_out);
    free(rgba);
    free(pts);
    esb_context_destroy(ctx);
    printf("PASS: test_portable_brush_abi (painted=%zu, oil_painted=%zu, svg_len=%zu)\n", painted, oil_painted, svg_len);
    return 0;
}
