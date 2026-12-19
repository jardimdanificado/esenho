/**
 * Zero-JNI wrapper around QuickJS procedural brush engine
 * (generated from android/app/src/main/cpp/esenho_js_brush.c at configure time).
 */

#include "esenho_core.h"
#include "esenho_surface.h"
#include "quadro_brush_context.h"
#include "quadro_brush_coverage.h"
#include "quadro_brush_realism.h"
#include "esenho_plugins_registry.h"

#include "esenho_js_brush_pure.inc"

extern int32_t w_layer_get_active(void);
extern uint32_t *w_layer_get_pixels(int32_t idx);
extern int32_t w_layer_get_width(int32_t idx);
extern int32_t w_layer_get_height(int32_t idx);

static esenho_js_brush_limits_t ec_to_internal_limits(const ec_js_brush_limits_t *in) {
    return (esenho_js_brush_limits_t){
        .memory_limit_bytes = in->memory_limit_bytes,
        .max_stack_bytes = in->max_stack_bytes,
        .open_timeout_ms = in->open_timeout_ms,
        .segment_timeout_ms = in->segment_timeout_ms,
        .param_timeout_ms = in->param_timeout_ms,
        .pixel_budget = in->pixel_budget,
        .min_spacing = in->min_spacing,
        .max_spacing = in->max_spacing,
        .min_step_px = in->min_step_px,
        .max_source_bytes = in->max_source_bytes,
    };
}

EC_API void ec_js_brush_set_limits(const ec_js_brush_limits_t *limits) {
    if (!limits) {
        esenho_js_brush_reset_limits();
        return;
    }
    esenho_js_brush_limits_t conv = ec_to_internal_limits(limits);
    esenho_js_brush_set_limits(&conv);
}

EC_API void ec_js_brush_get_limits(ec_js_brush_limits_t *out) {
    if (!out) return;
    esenho_js_brush_limits_t cur = {0};
    esenho_js_brush_get_limits(&cur);
    *out = (ec_js_brush_limits_t){
        .memory_limit_bytes = cur.memory_limit_bytes,
        .max_stack_bytes = cur.max_stack_bytes,
        .open_timeout_ms = cur.open_timeout_ms,
        .segment_timeout_ms = cur.segment_timeout_ms,
        .param_timeout_ms = cur.param_timeout_ms,
        .pixel_budget = cur.pixel_budget,
        .min_spacing = cur.min_spacing,
        .max_spacing = cur.max_spacing,
        .min_step_px = cur.min_step_px,
        .max_source_bytes = cur.max_source_bytes,
    };
}

EC_API void ec_js_brush_reset_limits(void) {
    esenho_js_brush_reset_limits();
}

static void ec_js_open_safe(js_brush_t *b, const char *source, const char *params_json, float spacing) {
    size_t max_src = (size_t)g_js_limits.max_source_bytes;
    if (!source || !params_json || strlen(source) > max_src || strlen(params_json) > max_src) {
        snprintf(b->error, sizeof(b->error), "Limite de %zu bytes excedido", max_src);
        return;
    }
    open_brush(b, source, params_json, spacing);
}

EC_API const char *ec_js_brush_begin(const char *source, const char *params_json, float spacing) {
    close_brush(&live);
    ec_js_open_safe(&live, source, params_json ? params_json : "{}", spacing);
    if (live.error[0]) {
        static char err_copy[512];
        snprintf(err_copy, sizeof(err_copy), "%s", live.error);
        close_brush(&live);
        return err_copy;
    }
    return NULL;
}

EC_API void ec_js_brush_set_param(const char *name, int32_t value) {
    set_param(&live, name, value);
}

EC_API const char *ec_js_brush_segment(
    int32_t phase, float x, float y, float pressure,
    int32_t tilt_x, int32_t tilt_y, uint32_t color, int32_t erase, float explicit_dt
) {
    if (!live.js) return NULL;
    double dt;
    double now = now_seconds();
    if (explicit_dt >= 0.0f) {
        dt = (double)explicit_dt;
    } else {
        dt = now - live.last_time;
    }
    w_brush_dispatch_segment(render_live, phase, x, y, live.x, live.y, color, erase,
                             (int32_t)(pressure * 1000.0f + 0.5f), tilt_x, tilt_y, (float)dt);
    live.x = x;
    live.y = y;
    live.last_time = now;
    const char *err = NULL;
    if (live.error[0]) {
        static char err_copy[512];
        snprintf(err_copy, sizeof(err_copy), "%s", live.error);
        err = err_copy;
    }
    if (phase == 2 || live.error[0]) close_brush(&live);
    return err;
}

EC_API void ec_js_brush_cancel(void) {
    close_brush(&live);
}

EC_API const char *ec_js_brush_preview(
    const char *source, const char *params_json,
    uint32_t *out_argb_200x140, int32_t out_len
) {
    enum { W = 200, H = 140, N = W * H };
    static char err_copy[512];
    if (!out_argb_200x140 || out_len != N) return "Invalid preview";
    js_brush_t b = {0};
    ec_js_open_safe(&b, source, params_json ? params_json : "{}", 0.12f);
    uint32_t *pixels = (uint32_t *)calloc(N, 6);
    uint32_t *cov_buf = (uint32_t *)calloc(N, sizeof(uint32_t) * 3 + 1);
    uint32_t *scratch = (uint32_t *)calloc(N, sizeof(uint32_t));
    if (!pixels || !cov_buf || !scratch) snprintf(b.error, sizeof(b.error), "Sem memoria para a previa");
    if (!b.error[0] && pixels && cov_buf && scratch) {
        w_brush_config_t config = { .size = 70, .opacity = 100, .flow = 100 };
        w_realism_state_t material = { .tangent_x = 1, .seed = 42 };
        w_brush_context_t c = {
            .x = 100, .y = 70, .pressure = 0.85f, .config = &config, .color = 0xffffd166u,
            .material_state = &material,
            .target = { pixels, W, H }, .clip_width = W, .clip_height = H,
            .water = (uint8_t *)(pixels + N), .height = (uint8_t *)(pixels + N) + N,
            .coverage = { 1u, cov_buf, cov_buf + N, cov_buf + 2 * N, (uint8_t *)(cov_buf + 3 * N) },
            .scratch = scratch, .scratch_pixels = N
        };
        render_segment(&b, &c);
        c.phase = 2;
        c.previous_x = c.x;
        c.previous_y = c.y;
        if (!b.error[0]) render_segment(&b, &c);
        for (int i = 0; i < N; i++) out_argb_200x140[i] = swap_rb(pixels[i]);
    }
    free(scratch);
    free(cov_buf);
    free(pixels);
    const char *err = NULL;
    if (b.error[0]) {
        snprintf(err_copy, sizeof(err_copy), "%s", b.error);
        err = err_copy;
    }
    close_brush(&b);
    return err;
}

EC_API int32_t ec_guide_stroke_js(
    uint32_t *out_pixels,
    int32_t w,
    int32_t h,
    uint32_t color,
    uint32_t seed,
    int32_t surface,
    const char *js_source,
    const char *js_params_json,
    float js_spacing,
    const char *const *js_param_names,
    int32_t js_param_name_count,
    const float *points_xypm,
    int32_t point_float_count,
    const int32_t *changes_ipv,
    int32_t change_int_count,
    int32_t apply_x,
    int32_t apply_y,
    int32_t clip,
    int32_t replace,
    const uint32_t *clip_pixels,
    int32_t eraser,
    int32_t brush_type
) {
    if (!out_pixels || !js_source || !points_xypm || apply_x < 0 || apply_y < 0 || w <= 0 || h <= 0) return 0;
    size_t n = (size_t)w * (size_t)h;
    if (!point_float_count || (point_float_count % 4) != 0 || (change_int_count % 3) != 0 || n > 0x7fffffffu / 6u) {
        return 0;
    }
    void *js = esenho_js_guide_open(js_source, js_params_json ? js_params_json : "{}", js_spacing, seed);
    if (!js || *esenho_js_guide_error(js)) {
        esenho_js_guide_close(js);
        return 0;
    }
    size_t total_words = (replace && clip) ? 1 : 0;
    size_t alloc_cov = (n <= 2048u * 2048u) ? 1 : 0;
    size_t cov_words = alloc_cov ? 3 : 0;
    size_t scratch_words = alloc_cov ? 1 : 0;
    size_t map_bytes = 2 + (clip ? 1 : 0) + (alloc_cov ? 1 : 0);
    uint32_t *aux = (uint32_t *)calloc(n, (total_words + cov_words + scratch_words) * sizeof(uint32_t) + map_bytes);
    if (!aux) {
        esenho_js_guide_close(js);
        return 0;
    }
    int previous_surface = esenho_surface;
    int32_t ok = 0;
    uint32_t *before = (replace && clip) ? aux : NULL;
    uint32_t *cov_ptr = aux + n * total_words;
    uint32_t *cov_tags = alloc_cov ? cov_ptr : NULL;
    uint32_t *cov_orig = alloc_cov ? cov_ptr + n : NULL;
    uint32_t *cov_sub = alloc_cov ? cov_ptr + 2 * n : NULL;
    uint32_t *scratch_buf = alloc_cov ? cov_ptr + 3 * n : NULL;
    uint8_t *maps = (uint8_t *)(aux + n * (total_words + cov_words + scratch_words));
    uint8_t *water = maps;
    uint8_t *height = water + n;
    uint8_t *mask = height + n;
    uint8_t *cov_mask = alloc_cov ? (mask + (clip ? n : 0)) : NULL;

    if (clip && clip_pixels) {
        for (size_t i = 0; i < n; i++) mask[i] = (uint8_t)(clip_pixels[i] >> 24);
    } else if (clip) {
        for (size_t i = 0; i < n; i++) mask[i] = (uint8_t)(out_pixels[i] >> 24);
    }
    if (replace) {
        uint32_t *layer = w_layer_get_pixels(w_layer_get_active());
        int lw = w_layer_get_width(w_layer_get_active());
        int lh = w_layer_get_height(w_layer_get_active());
        if (!layer || apply_x + w > lw || apply_y + h > lh) goto cleanup;
        for (int row = 0; row < h; row++) {
            memcpy(out_pixels + (size_t)row * w, layer + (size_t)(row + apply_y) * lw + apply_x, (size_t)w * 4);
        }
    } else {
        memset(out_pixels, 0, n * 4);
    }
    if (before) memcpy(before, out_pixels, n * 4);

    esenho_surface = (surface >= ORIGINAL && surface <= WOOD) ? surface : ORIGINAL;
    union { uint64_t alignment; uint8_t data[4096]; } state;
    int resolved_type = (brush_type >= W_MODE_DRAW && brush_type <= W_MODE_BLEND) ? brush_type : W_MODE_DRAW;
    w_brush_config_t config = {
        .type = resolved_type, .size = 1, .spacing = 5, .roundness = 100,
        .opacity = 100, .flow = 100, .tex_scale = 100, .dual_shape = -1
    };
    realism_reset();
    w_realism_state_t material;
    w_brush_context_t c = {
        .version = W_BRUSH_CONTEXT_VERSION,
        .bytes = sizeof(c),
        .color = (color & 0xff00ff00u) | ((color & 255u) << 16) | ((color >> 16) & 255u),
        .eraser = eraser,
        .surface = surface,
        .config = &config,
        .realism = realism_params,
        .material_state = &material,
        .target = { out_pixels, w, h },
        .scratch = scratch_buf,
        .scratch_pixels = alloc_cov ? (uint32_t)n : 0,
        .coverage = { 0u, cov_tags, cov_orig, cov_sub, cov_mask },
        .water = water,
        .height = height,
        .clip_width = w,
        .clip_height = h,
        .state = state.data,
        .state_bytes = sizeof(state.data),
        .random_state = seed,
        .dirty_x0 = w, .dirty_y0 = h, .dirty_x1 = -1, .dirty_y1 = -1
    };
    int next = 0;
    for (int i = 0; i < point_float_count; i += 4) {
        while (changes_ipv && next < change_int_count && changes_ipv[next] == i / 4) {
            int id = changes_ipv[next + 1];
            int value = changes_ipv[next + 2];
            next += 3;
            if (id >= 10000) {
                int slot = id - 10000;
                const char *name = (js_param_names && slot < js_param_name_count) ? js_param_names[slot] : NULL;
                if (!esenho_js_guide_set_param(js, name, value)) goto cleanup;
                continue;
            }
            if (id == W_PARAM_SPACING && !esenho_js_guide_set_param(js, NULL, value)) goto cleanup;
            if (!realism_set(id, value)) config = w_brush_config_param(config, &c.texture, id, value);
        }
        c.realism_enabled = realism_enabled;
        c.realism_coverage_enabled = realism_coverage_enabled;
        c.phase = (int)points_xypm[i + 3];
        c.x = points_xypm[i];
        c.y = points_xypm[i + 1];
        if (!c.phase) {
            memset(state.data, 0, sizeof(state.data));
            material = (w_realism_state_t){ .tangent_x = 1, .seed = seed + c.coverage.generation };
            c.coverage.generation++;
            c.previous_x = c.x;
            c.previous_y = c.y;
            c.trajectory_deg = 0;
            c.distance = 0.0f;
            c.elapsed = 0.0f;
        }
        c.pressure_milli = (int)points_xypm[i + 2];
        c.pressure = (float)c.pressure_milli / 1000.0f;
        float dx = c.x - c.previous_x, dy = c.y - c.previous_y;
        float distance = hypotf(dx, dy);
        c.dt = c.phase ? fmaxf(0.001f, distance / 240.0f) : 0.0f;
        c.speed = c.dt ? distance / c.dt : 0.0f;
        c.direction_deg = distance ? atan2f(dy, dx) * 57.2957795f : c.direction_deg;
        c.distance += distance;
        c.elapsed += c.dt;
        if (!esenho_js_guide_render(js, &c)) goto cleanup;
        c.previous_x = c.x;
        c.previous_y = c.y;
    }
    if (clip) {
        for (size_t i = 0; i < n; i++) {
            if (replace) {
                out_pixels[i] = w_brush_mix_coverage(before[i], out_pixels[i], mask[i]);
            } else {
                uint32_t a = DIV255((out_pixels[i] >> 24) * mask[i]);
                out_pixels[i] = (out_pixels[i] & 0xffffffu) | (a << 24);
            }
        }
    }
    ok = (replace ? w_apply_guide_result(&c.target, apply_x, apply_y)
                  : w_apply_guide_ink(&c.target, apply_x, apply_y)) ? 1 : 0;

cleanup:
    esenho_surface = previous_surface;
    esenho_js_guide_close(js);
    free(aux);
    return ok;
}
