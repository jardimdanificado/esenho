#include "esenho_brush_abi.h"
#include "quadro.h"
#include "quadro_svg.h"

extern void w_set_active_layer(int32_t idx);

#include <ctype.h>
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#define ESB_MAX_BRUSHES 64
#define ESB_MAX_PARAMS  64
#define ESB_MAX_CURVES  32
#define ESB_MAX_RAW_PTS 4096

struct esb_brush {
    char id[64];
    int is_plugin;
    esb_plugin_vtable_t plugin;
    int builtin_preset; /* 0=round, 1=inker, 2=pencil, 3=charcoal, 4=chisel, 5=watercolor */
    int has_param[ESB_MAX_PARAMS];
    float params[ESB_MAX_PARAMS];
    esb_curve_t curves[ESB_MAX_CURVES];
    size_t curve_count;
    int owned_by_ctx;
};

struct esb_context {
    esb_brush_t *brushes[ESB_MAX_BRUSHES];
    size_t brush_count;
    uint32_t canvas_w;
    uint32_t canvas_h;
    int32_t scratch_layer;
};

static float esb_clampf(float v, float lo, float hi) {
    return v < lo ? lo : (v > hi ? hi : v);
}

static void esb_apply_builtin_defaults(esb_brush_t *b, int preset) {
    memset(b->has_param, 0, sizeof(b->has_param));
    b->builtin_preset = preset;
    /* Set sensible defaults matching quadro_svg.c presets */
    b->has_param[W_PARAM_OPACITY] = 1;   b->params[W_PARAM_OPACITY] = 100.0f;
    b->has_param[W_PARAM_MODE] = 1;      b->params[W_PARAM_MODE] = 0.0f;
    b->has_param[W_PARAM_FLOW] = 1;      b->params[W_PARAM_FLOW] = 100.0f;
    b->has_param[W_PARAM_HARDNESS] = 1;  b->params[W_PARAM_HARDNESS] = 95.0f;
    b->has_param[W_PARAM_SPACING] = 1;   b->params[W_PARAM_SPACING] = 5.0f;
    b->has_param[W_PARAM_ROUNDNESS] = 1; b->params[W_PARAM_ROUNDNESS] = 100.0f;
    b->has_param[W_PARAM_BUILDUP] = 1;   b->params[W_PARAM_BUILDUP] = 1.0f;

    if (preset == 1) { /* inker */
        b->params[W_PARAM_HARDNESS] = 100.0f;
        b->params[W_PARAM_SPACING] = 4.0f;
        b->has_param[W_PARAM_TAPER_IN] = 1;  b->params[W_PARAM_TAPER_IN] = 18.0f;
        b->has_param[W_PARAM_TAPER_OUT] = 1; b->params[W_PARAM_TAPER_OUT] = 24.0f;
    } else if (preset == 2) { /* pencil */
        b->params[W_PARAM_FLOW] = 85.0f;
        b->params[W_PARAM_HARDNESS] = 75.0f;
        b->params[W_PARAM_SPACING] = 6.0f;
        b->has_param[W_PARAM_GRAIN] = 1;       b->params[W_PARAM_GRAIN] = 45.0f;
        b->has_param[W_PARAM_TEX_MODE] = 1;    b->params[W_PARAM_TEX_MODE] = 1.0f;
        b->has_param[W_PARAM_SIZE_JITTER] = 1; b->params[W_PARAM_SIZE_JITTER] = 8.0f;
    } else if (preset == 3) { /* charcoal */
        b->params[W_PARAM_FLOW] = 75.0f;
        b->params[W_PARAM_HARDNESS] = 45.0f;
        b->params[W_PARAM_SPACING] = 8.0f;
        b->has_param[W_PARAM_SCATTER] = 1;     b->params[W_PARAM_SCATTER] = 18.0f;
        b->has_param[W_PARAM_GRAIN] = 1;       b->params[W_PARAM_GRAIN] = 70.0f;
        b->has_param[W_PARAM_TEX_MODE] = 1;    b->params[W_PARAM_TEX_MODE] = 9.0f;
    } else if (preset == 4) { /* chisel */
        b->params[W_PARAM_HARDNESS] = 95.0f;
        b->params[W_PARAM_ROUNDNESS] = 35.0f;
        b->has_param[W_PARAM_ANGLE] = 1;       b->params[W_PARAM_ANGLE] = 35.0f;
        b->has_param[W_PARAM_AUTO_ROTATE] = 1; b->params[W_PARAM_AUTO_ROTATE] = 1.0f;
    } else if (preset == 5) { /* watercolor */
        b->params[W_PARAM_FLOW] = 60.0f;
        b->params[W_PARAM_HARDNESS] = 30.0f;
        b->params[W_PARAM_SPACING] = 6.0f;
        b->has_param[W_PARAM_WETNESS] = 1;   b->params[W_PARAM_WETNESS] = 80.0f;
        b->has_param[W_PARAM_SMUDGE] = 1;    b->params[W_PARAM_SMUDGE] = 50.0f;
        b->has_param[W_PARAM_DAB_BLEND] = 1; b->params[W_PARAM_DAB_BLEND] = 1.0f;
    }
}

ESB_API uint32_t esb_abi_version(void) {
    return ((uint32_t)ESB_ABI_VERSION_MAJOR << 16) | (uint32_t)ESB_ABI_VERSION_MINOR;
}

ESB_API esb_context_t *esb_context_create(void) {
    esb_context_t *ctx = (esb_context_t *)calloc(1, sizeof(esb_context_t));
    if (!ctx) return NULL;
    ctx->scratch_layer = -1;
    return ctx;
}

ESB_API void esb_context_destroy(esb_context_t *ctx) {
    if (!ctx) return;
    for (size_t i = 0; i < ctx->brush_count; i++) {
        free(ctx->brushes[i]);
    }
    free(ctx);
}

static esb_status_t esb_add_builtin(esb_context_t *ctx, const char *id, int preset) {
    if (ctx->brush_count >= ESB_MAX_BRUSHES) return ESB_ERR_NO_MEMORY;
    esb_brush_t *b = (esb_brush_t *)calloc(1, sizeof(esb_brush_t));
    if (!b) return ESB_ERR_NO_MEMORY;
    snprintf(b->id, sizeof(b->id), "%s", id);
    b->owned_by_ctx = 1;
    esb_apply_builtin_defaults(b, preset);
    ctx->brushes[ctx->brush_count++] = b;
    return ESB_OK;
}

ESB_API esb_status_t esb_register_builtin_brushes(esb_context_t *ctx) {
    if (!ctx) return ESB_ERR_INVALID_ARG;
    const struct { const char *id; int preset; } builtins[] = {
        { "builtin:round",      0 },
        { "builtin:inker",      1 },
        { "builtin:pencil",     2 },
        { "builtin:charcoal",   3 },
        { "builtin:chisel",     4 },
        { "builtin:watercolor", 5 },
    };
    for (size_t i = 0; i < sizeof(builtins) / sizeof(builtins[0]); i++) {
        if (!esb_find_brush(ctx, builtins[i].id)) {
            esb_status_t st = esb_add_builtin(ctx, builtins[i].id, builtins[i].preset);
            if (st != ESB_OK) return st;
        }
    }
    return ESB_OK;
}

ESB_API esb_status_t esb_register_plugin_brush(
    esb_context_t *ctx,
    const char *brush_id,
    const esb_plugin_vtable_t *vtable,
    esb_brush_t **out_brush
) {
    if (!ctx || !brush_id || !vtable || !vtable->render_dab) return ESB_ERR_INVALID_ARG;
    esb_brush_t *existing = esb_find_brush(ctx, brush_id);
    if (existing) {
        existing->is_plugin = 1;
        existing->plugin = *vtable;
        if (out_brush) *out_brush = existing;
        return ESB_OK;
    }
    if (ctx->brush_count >= ESB_MAX_BRUSHES) return ESB_ERR_NO_MEMORY;
    esb_brush_t *b = (esb_brush_t *)calloc(1, sizeof(esb_brush_t));
    if (!b) return ESB_ERR_NO_MEMORY;
    snprintf(b->id, sizeof(b->id), "%s", brush_id);
    b->is_plugin = 1;
    b->plugin = *vtable;
    b->owned_by_ctx = 1;
    ctx->brushes[ctx->brush_count++] = b;
    if (out_brush) *out_brush = b;
    return ESB_OK;
}

ESB_API esb_status_t esb_load_esbrush_memory(
    esb_context_t *ctx,
    const uint8_t *bundle_bytes,
    size_t bundle_size,
    esb_brush_t **out_brush
) {
    (void)ctx;
    (void)bundle_bytes;
    (void)bundle_size;
    (void)out_brush;
    /* Reserved for .esbrush (manifest + WASM/curve bundle) loader */
    return ESB_ERR_UNSUPPORTED;
}

ESB_API esb_brush_t *esb_find_brush(esb_context_t *ctx, const char *brush_id) {
    if (!ctx || !brush_id) return NULL;
    for (size_t i = 0; i < ctx->brush_count; i++) {
        if (strcmp(ctx->brushes[i]->id, brush_id) == 0) {
            return ctx->brushes[i];
        }
    }
    return NULL;
}

ESB_API void esb_brush_destroy(esb_brush_t *brush) {
    if (!brush || brush->owned_by_ctx) return;
    free(brush);
}

ESB_API esb_status_t esb_brush_set_param(esb_brush_t *brush, int32_t param_id, float value) {
    if (!brush || param_id < 0 || param_id >= ESB_MAX_PARAMS) return ESB_ERR_INVALID_ARG;
    brush->has_param[param_id] = 1;
    brush->params[param_id] = value;
    return ESB_OK;
}

ESB_API esb_status_t esb_brush_set_curves(esb_brush_t *brush, const esb_curve_t *curves, size_t count) {
    if (!brush || (!curves && count > 0)) return ESB_ERR_INVALID_ARG;
    if (count > ESB_MAX_CURVES) count = ESB_MAX_CURVES;
    brush->curve_count = count;
    for (size_t i = 0; i < count; i++) {
        brush->curves[i] = curves[i];
    }
    return ESB_OK;
}

/* ── Response-Curve Evaluation (C11 equivalent of BrushCurveRuntime) ── */
static float esb_eval_curve_y(const esb_curve_t *c, float x) {
    if (c->point_count == 0) return x;
    x = esb_clampf(x, 0.0f, 1.0f);
    if (x <= c->points[0].x) return c->points[0].y;
    for (uint8_t i = 1; i < c->point_count; i++) {
        if (x <= c->points[i].x) {
            float dx = c->points[i].x - c->points[i - 1].x;
            if (dx <= 1e-6f) return c->points[i].y;
            float t = (x - c->points[i - 1].x) / dx;
            return c->points[i - 1].y + t * (c->points[i].y - c->points[i - 1].y);
        }
    }
    return c->points[c->point_count - 1].y;
}

static float esb_curve_input_value(
    const esb_curve_t *c,
    const esb_stroke_point_t *pt,
    float progress,
    float curvature
) {
    switch (c->input) {
        case ESB_CURVE_INPUT_PRESSURE:  return esb_clampf(pt->pressure, 0.0f, 1.0f);
        case ESB_CURVE_INPUT_VELOCITY:  return esb_clampf(pt->velocity, 0.0f, 1.0f);
        case ESB_CURVE_INPUT_TILT: {
            float mag = sqrtf(pt->tilt_x * pt->tilt_x + pt->tilt_y * pt->tilt_y) / 90.0f;
            return esb_clampf(mag, 0.0f, 1.0f);
        }
        case ESB_CURVE_INPUT_TIME:      return esb_clampf(pt->time_sec, 0.0f, 1.0f);
        case ESB_CURVE_INPUT_PROGRESS:  return esb_clampf(progress, 0.0f, 1.0f);
        case ESB_CURVE_INPUT_CURVATURE: return esb_clampf(curvature, 0.0f, 1.0f);
        default: return 1.0f;
    }
}

/* ── Synthetic SVG Path Sampler ── */
static void esb_skip_ws_comma(const char **p) {
    while (**p && (isspace((unsigned char)**p) || **p == ',')) (*p)++;
}

static int esb_parse_float(const char **p, float *out) {
    esb_skip_ws_comma(p);
    if (!**p) return 0;
    char *end = NULL;
    float v = strtof(*p, &end);
    if (end == *p) return 0;
    *p = end;
    *out = v;
    return 1;
}

static void esb_push_raw(esb_vec2_t *pts, size_t *count, float x, float y) {
    if (*count < ESB_MAX_RAW_PTS) {
        pts[*count].x = x;
        pts[*count].y = y;
        (*count)++;
    }
}

ESB_API esb_status_t esb_sample_svg_path(
    const char *svg_d,
    const esb_svg_sample_opts_t *opts,
    esb_stroke_point_t *out_points,
    size_t max_points,
    size_t *out_count
) {
    if (!svg_d || !out_count) return ESB_ERR_INVALID_ARG;

    esb_svg_sample_opts_t cfg = {
        .step_px = 2.0f,
        .taper_in = 0.0f,
        .taper_out = 0.0f,
        .base_pressure = 1.0f,
        .virtual_speed_px = 400.0f,
        .curvature_tilt = 0.0f,
        .seed = 1
    };
    if (opts) {
        if (opts->step_px > 0.1f) cfg.step_px = opts->step_px;
        cfg.taper_in = esb_clampf(opts->taper_in, 0.0f, 1.0f);
        cfg.taper_out = esb_clampf(opts->taper_out, 0.0f, 1.0f);
        if (opts->base_pressure > 0.0f) cfg.base_pressure = esb_clampf(opts->base_pressure, 0.01f, 1.0f);
        if (opts->virtual_speed_px > 1.0f) cfg.virtual_speed_px = opts->virtual_speed_px;
        cfg.curvature_tilt = esb_clampf(opts->curvature_tilt, 0.0f, 1.0f);
        cfg.seed = opts->seed;
    }

    esb_vec2_t *raw = (esb_vec2_t *)malloc(sizeof(esb_vec2_t) * ESB_MAX_RAW_PTS);
    if (!raw) return ESB_ERR_NO_MEMORY;
    size_t raw_n = 0;

    const char *p = svg_d;
    char cmd = 0;
    float cx = 0.0f, cy = 0.0f, sx = 0.0f, sy = 0.0f;

    while (*p) {
        esb_skip_ws_comma(&p);
        if (!*p) break;
        if (isalpha((unsigned char)*p)) {
            cmd = *p++;
        } else if (!cmd) {
            free(raw);
            return ESB_ERR_PARSE;
        }

        if (cmd == 'M' || cmd == 'm') {
            float x, y;
            if (!esb_parse_float(&p, &x) || !esb_parse_float(&p, &y)) break;
            if (cmd == 'm') { x += cx; y += cy; }
            cx = sx = x; cy = sy = y;
            esb_push_raw(raw, &raw_n, cx, cy);
            cmd = (cmd == 'm') ? 'l' : 'L';
        } else if (cmd == 'L' || cmd == 'l') {
            float x, y;
            if (!esb_parse_float(&p, &x) || !esb_parse_float(&p, &y)) break;
            if (cmd == 'l') { x += cx; y += cy; }
            cx = x; cy = y;
            esb_push_raw(raw, &raw_n, cx, cy);
        } else if (cmd == 'H' || cmd == 'h') {
            float x;
            if (!esb_parse_float(&p, &x)) break;
            cx = (cmd == 'h') ? (cx + x) : x;
            esb_push_raw(raw, &raw_n, cx, cy);
        } else if (cmd == 'V' || cmd == 'v') {
            float y;
            if (!esb_parse_float(&p, &y)) break;
            cy = (cmd == 'v') ? (cy + y) : y;
            esb_push_raw(raw, &raw_n, cx, cy);
        } else if (cmd == 'C' || cmd == 'c') {
            float x1, y1, x2, y2, x, y;
            if (!esb_parse_float(&p, &x1) || !esb_parse_float(&p, &y1) ||
                !esb_parse_float(&p, &x2) || !esb_parse_float(&p, &y2) ||
                !esb_parse_float(&p, &x)  || !esb_parse_float(&p, &y)) break;
            if (cmd == 'c') {
                x1 += cx; y1 += cy; x2 += cx; y2 += cy; x += cx; y += cy;
            }
            const int segs = 24;
            for (int i = 1; i <= segs; i++) {
                float t = (float)i / (float)segs;
                float u = 1.0f - t;
                float px = u*u*u*cx + 3.0f*u*u*t*x1 + 3.0f*u*t*t*x2 + t*t*t*x;
                float py = u*u*u*cy + 3.0f*u*u*t*y1 + 3.0f*u*t*t*y2 + t*t*t*y;
                esb_push_raw(raw, &raw_n, px, py);
            }
            cx = x; cy = y;
        } else if (cmd == 'Q' || cmd == 'q') {
            float x1, y1, x, y;
            if (!esb_parse_float(&p, &x1) || !esb_parse_float(&p, &y1) ||
                !esb_parse_float(&p, &x)  || !esb_parse_float(&p, &y)) break;
            if (cmd == 'q') { x1 += cx; y1 += cy; x += cx; y += cy; }
            const int segs = 16;
            for (int i = 1; i <= segs; i++) {
                float t = (float)i / (float)segs;
                float u = 1.0f - t;
                float px = u*u*cx + 2.0f*u*t*x1 + t*t*x;
                float py = u*u*cy + 2.0f*u*t*y1 + t*t*y;
                esb_push_raw(raw, &raw_n, px, py);
            }
            cx = x; cy = y;
        } else if (cmd == 'Z' || cmd == 'z') {
            esb_push_raw(raw, &raw_n, sx, sy);
            cx = sx; cy = sy;
            cmd = 0;
        } else {
            p++;
        }
    }

    if (raw_n == 0) {
        free(raw);
        *out_count = 0;
        return ESB_OK;
    }

    /* Compute total arc length */
    float total_len = 0.0f;
    for (size_t i = 1; i < raw_n; i++) {
        float dx = raw[i].x - raw[i - 1].x;
        float dy = raw[i].y - raw[i - 1].y;
        total_len += sqrtf(dx * dx + dy * dy);
    }

    size_t needed = (total_len < 1e-4f) ? 1 : ((size_t)ceilf(total_len / cfg.step_px) + 1);
    *out_count = needed;
    if (!out_points) {
        free(raw);
        return ESB_OK;
    }
    if (max_points < needed) {
        free(raw);
        return ESB_ERR_BUFFER_TOO_SMALL;
    }

    if (needed == 1) {
        out_points[0] = (esb_stroke_point_t){
            .x = raw[0].x, .y = raw[0].y,
            .pressure = cfg.base_pressure,
            .tilt_x = 0.0f, .tilt_y = 0.0f,
            .velocity = 0.0f, .time_sec = 0.0f
        };
        free(raw);
        return ESB_OK;
    }

    /* Resample uniformly along arc length */
    size_t seg = 1;
    float seg_start_d = 0.0f;
    float seg_len = hypotf(raw[1].x - raw[0].x, raw[1].y - raw[0].y);

    for (size_t k = 0; k < needed; k++) {
        float progress = (float)k / (float)(needed - 1);
        float target_d = progress * total_len;
        while (seg + 1 < raw_n && seg_start_d + seg_len < target_d) {
            seg_start_d += seg_len;
            seg++;
            seg_len = hypotf(raw[seg].x - raw[seg - 1].x, raw[seg].y - raw[seg - 1].y);
        }
        float local_t = (seg_len > 1e-6f) ? esb_clampf((target_d - seg_start_d) / seg_len, 0.0f, 1.0f) : 0.0f;
        float x = raw[seg - 1].x + local_t * (raw[seg].x - raw[seg - 1].x);
        float y = raw[seg - 1].y + local_t * (raw[seg].y - raw[seg - 1].y);

        float tx = (seg_len > 1e-6f) ? (raw[seg].x - raw[seg - 1].x) / seg_len : 1.0f;
        float ty = (seg_len > 1e-6f) ? (raw[seg].y - raw[seg - 1].y) / seg_len : 0.0f;

        float pr = cfg.base_pressure;
        if (cfg.taper_in > 0.001f && progress < cfg.taper_in) {
            pr *= (progress / cfg.taper_in);
        }
        if (cfg.taper_out > 0.001f && progress > (1.0f - cfg.taper_out)) {
            pr *= ((1.0f - progress) / cfg.taper_out);
        }
        pr = esb_clampf(pr, 0.02f, 1.0f);

        out_points[k] = (esb_stroke_point_t){
            .x = x,
            .y = y,
            .pressure = pr,
            .tilt_x = tx * cfg.curvature_tilt * 45.0f,
            .tilt_y = ty * cfg.curvature_tilt * 45.0f,
            .velocity = 0.5f,
            .time_sec = target_d / cfg.virtual_speed_px
        };
    }

    free(raw);
    return ESB_OK;
}

static void esb_ensure_canvas(esb_context_t *ctx, uint32_t w, uint32_t h) {
    if (ctx->canvas_w != w || ctx->canvas_h != h) {
        if (ctx->scratch_layer >= 0) {
            w_layer_delete(ctx->scratch_layer);
            ctx->scratch_layer = -1;
        }
        w_init(w, h);
        ctx->canvas_w = w;
        ctx->canvas_h = h;
        ctx->scratch_layer = w_layer_create((int32_t)w, (int32_t)h);
        if (ctx->scratch_layer >= 0) {
            w_set_active_layer(ctx->scratch_layer);
        }
    }
    if (ctx->scratch_layer >= 0) {
        w_set_active_layer(ctx->scratch_layer);
    }
    uint32_t *pix = get_layer_pixels(ctx->scratch_layer >= 0 ? ctx->scratch_layer : 3);
    if (pix) {
        memset(pix, 0, (size_t)w * (size_t)h * sizeof(uint32_t));
        w_mark_dirty_rect(0, 0, (int32_t)w - 1, (int32_t)h - 1);
    }
}

static void esb_write_surface(const uint32_t *src_argb, esb_surface_t *surface) {
    uint32_t w = surface->width;
    uint32_t h = surface->height;
    uint32_t stride = surface->stride_bytes ? surface->stride_bytes : (w * 4);
    for (uint32_t y = 0; y < h; y++) {
        uint8_t *row = surface->pixels + (size_t)y * stride;
        for (uint32_t x = 0; x < w; x++) {
            uint32_t p = src_argb[y * w + x];
            uint8_t a = (uint8_t)((p >> 24) & 0xFF);
            uint8_t b = (uint8_t)((p >> 16) & 0xFF);
            uint8_t g = (uint8_t)((p >> 8) & 0xFF);
            uint8_t r = (uint8_t)(p & 0xFF);
            if (surface->format == ESB_OUTPUT_RGBA_PREMUL && a < 255) {
                r = (uint8_t)((r * a + 127) / 255);
                g = (uint8_t)((g * a + 127) / 255);
                b = (uint8_t)((b * a + 127) / 255);
            }
            row[x * 4 + 0] = r;
            row[x * 4 + 1] = g;
            row[x * 4 + 2] = b;
            row[x * 4 + 3] = a;
        }
    }
}

static void esb_apply_brush_and_curves(
    const esb_brush_t *brush,
    float base_size_px,
    const esb_stroke_point_t *pt,
    float progress,
    float curvature
) {
    w_brush_set_param(W_PARAM_SIZE, (int32_t)roundf(base_size_px < 1.0f ? 1.0f : base_size_px));
    if (!brush) return;

    for (int pid = 1; pid < ESB_MAX_PARAMS; pid++) {
        if (brush->has_param[pid]) {
            w_brush_set_param(pid, (int32_t)roundf(brush->params[pid]));
        }
    }
    for (size_t i = 0; i < brush->curve_count; i++) {
        const esb_curve_t *c = &brush->curves[i];
        if (!c->enabled) continue;
        float x = esb_curve_input_value(c, pt, progress, curvature);
        float y = esb_eval_curve_y(c, x);
        float val = c->min_out + y * (c->max_out - c->min_out);
        w_brush_set_param(c->param_id, (int32_t)roundf(val));
    }
}

ESB_API esb_status_t esb_stroke_points_rgba(
    esb_context_t *ctx,
    esb_brush_t *brush,
    uint32_t argb_color,
    float base_size_px,
    const esb_stroke_point_t *points,
    size_t point_count,
    esb_surface_t *surface
) {
    if (!ctx || !points || point_count == 0 || !surface || !surface->pixels) {
        return ESB_ERR_INVALID_ARG;
    }
    if (surface->width == 0 || surface->height == 0) return ESB_ERR_INVALID_ARG;

    esb_ensure_canvas(ctx, surface->width, surface->height);
    uint32_t *pix = get_layer_pixels(ctx->scratch_layer >= 0 ? ctx->scratch_layer : 3);
    if (!pix) return ESB_ERR_NO_MEMORY;

    if (brush && brush->is_plugin) {
        int32_t w = (int32_t)surface->width;
        int32_t h = (int32_t)surface->height;
        if (brush->plugin.init) brush->plugin.init(w, h);
        if (brush->plugin.set_param) {
            for (int pid = 0; pid < ESB_MAX_PARAMS; pid++) {
                if (brush->has_param[pid]) {
                    brush->plugin.set_param(pid, (int32_t)roundf(brush->params[pid]));
                }
            }
        }
        if (brush->plugin.stroke_begin) {
            brush->plugin.stroke_begin(points[0].x, points[0].y,
                                       esb_clampf(points[0].pressure, 0.01f, 2.0f),
                                       points[0].tilt_x, points[0].tilt_y, argb_color, 0);
        }

        float spacing_pct = (brush->has_param[W_PARAM_SPACING] && brush->params[W_PARAM_SPACING] > 0.0f)
            ? brush->params[W_PARAM_SPACING]
            : (brush->plugin.default_spacing > 0.0f ? brush->plugin.default_spacing : 15.0f);
        float base_r = (base_size_px < 1.0f ? 1.0f : base_size_px) * 0.5f;
        float step_px = esb_clampf(base_r * 2.0f * (spacing_pct * 0.01f), 1.0f, 64.0f);
        float accum = step_px; /* emit first dab immediately */

        for (size_t i = 0; i < point_count; i++) {
            float progress = (point_count > 1) ? (float)i / (float)(point_count - 1) : 0.0f;
            float eff_size = base_size_px;
            if (brush->plugin.set_param || brush->curve_count > 0) {
                for (size_t c = 0; c < brush->curve_count; c++) {
                    const esb_curve_t *cv = &brush->curves[c];
                    if (!cv->enabled) continue;
                    float xv = esb_curve_input_value(cv, &points[i], progress, 0.0f);
                    float yv = esb_eval_curve_y(cv, xv);
                    float val = cv->min_out + yv * (cv->max_out - cv->min_out);
                    if (cv->param_id == W_PARAM_SIZE) eff_size = val;
                    else if (brush->plugin.set_param) {
                        int32_t pid = (cv->param_id >= 10000) ? (cv->param_id - 10000) : cv->param_id;
                        brush->plugin.set_param(pid, (int32_t)roundf(val));
                    }
                }
            }
            float dx = (i > 0) ? (points[i].x - points[i - 1].x) : 0.0f;
            float dy = (i > 0) ? (points[i].y - points[i - 1].y) : 0.0f;
            float seg_d = hypotf(dx, dy);
            float angle_deg = (seg_d > 1e-4f) ? (atan2f(dy, dx) * 180.0f / 3.14159265f) : 0.0f;
            accum += seg_d;
            if (i == 0 || accum >= step_px || i + 1 == point_count) {
                accum = 0.0f;
                float r = (eff_size < 1.0f ? 1.0f : eff_size) * 0.5f;
                brush->plugin.render_dab(pix, w, h, points[i].x, points[i].y, r,
                                         esb_clampf(points[i].pressure, 0.01f, 2.0f),
                                         angle_deg, points[i].velocity, argb_color, 0);
            }
        }
        if (brush->plugin.stroke_end) brush->plugin.stroke_end();
        esb_write_surface(pix, surface);
        return ESB_OK;
    }

    for (size_t i = 0; i < point_count; i++) {
        float progress = (point_count > 1) ? (float)i / (float)(point_count - 1) : 0.0f;
        esb_apply_brush_and_curves(brush, base_size_px, &points[i], progress, 0.0f);
        int32_t pr = (int32_t)roundf(esb_clampf(points[i].pressure, 0.01f, 2.0f) * 1000.0f);
        int32_t tx = (int32_t)roundf(points[i].tilt_x);
        int32_t ty = (int32_t)roundf(points[i].tilt_y);
        if (i == 0) {
            w_brush_stroke_ext_f(0, points[0].x, points[0].y, points[0].x, points[0].y, argb_color, 0, pr, tx, ty);
        } else {
            w_brush_stroke_ext_f(1, points[i - 1].x, points[i - 1].y, points[i].x, points[i].y, argb_color, 0, pr, tx, ty);
        }
    }
    const esb_stroke_point_t *last = &points[point_count - 1];
    int32_t last_pr = (int32_t)roundf(esb_clampf(last->pressure, 0.01f, 2.0f) * 1000.0f);
    w_brush_stroke_ext_f(2, last->x, last->y, last->x, last->y, argb_color, 0, last_pr,
                         (int32_t)roundf(last->tilt_x), (int32_t)roundf(last->tilt_y));

    esb_write_surface(pix, surface);
    return ESB_OK;
}

ESB_API esb_status_t esb_render_svg_rgba(
    esb_context_t *ctx,
    const char *svg_utf8,
    size_t svg_len,
    const esb_svg_render_opts_t *opts,
    esb_surface_t *surface
) {
    (void)ctx;
    if (!svg_utf8 || !surface || !surface->pixels || surface->width == 0 || surface->height == 0) {
        return ESB_ERR_INVALID_ARG;
    }
    size_t len = svg_len ? svg_len : strlen(svg_utf8);
    quadro_svg_doc_t *doc = quadro_svg_parse_string(svg_utf8, len);
    if (!doc) return ESB_ERR_PARSE;

    size_t px_count = (size_t)surface->width * (size_t)surface->height;
    uint32_t *tmp = (uint32_t *)calloc(px_count, sizeof(uint32_t));
    if (!tmp) {
        quadro_svg_doc_free(doc);
        return ESB_ERR_NO_MEMORY;
    }

    float scale = (opts && opts->scale > 0.0f) ? opts->scale : 1.0f;
    int ok = quadro_svg_render(doc, tmp, (int)surface->width, (int)surface->height, scale);
    quadro_svg_doc_free(doc);
    if (!ok) {
        free(tmp);
        return ESB_ERR_PARSE;
    }

    esb_write_surface(tmp, surface);
    free(tmp);
    return ESB_OK;
}

ESB_API esb_status_t esb_stroke_to_svg_paths(
    esb_context_t *ctx,
    esb_brush_t *brush,
    uint32_t argb_color,
    float base_size_px,
    const esb_stroke_point_t *points,
    size_t point_count,
    char *out_svg_buf,
    size_t buf_capacity,
    size_t *out_written_len
) {
    (void)ctx;
    if (!points || point_count < 2 || !out_written_len) return ESB_ERR_INVALID_ARG;

    /* Expand variable-width ribbon outline for pure-vector editors */
    esb_vec2_t *left = (esb_vec2_t *)malloc(sizeof(esb_vec2_t) * point_count);
    esb_vec2_t *right = (esb_vec2_t *)malloc(sizeof(esb_vec2_t) * point_count);
    if (!left || !right) {
        free(left); free(right);
        return ESB_ERR_NO_MEMORY;
    }

    for (size_t i = 0; i < point_count; i++) {
        size_t i0 = (i == 0) ? 0 : i - 1;
        size_t i1 = (i + 1 < point_count) ? i + 1 : i;
        float dx = points[i1].x - points[i0].x;
        float dy = points[i1].y - points[i0].y;
        float len = hypotf(dx, dy);
        float nx = (len > 1e-6f) ? (-dy / len) : 0.0f;
        float ny = (len > 1e-6f) ? (dx / len) : 1.0f;

        float eff_size = base_size_px * esb_clampf(points[i].pressure, 0.05f, 2.0f);
        if (brush) {
            float progress = (float)i / (float)(point_count - 1);
            for (size_t c = 0; c < brush->curve_count; c++) {
                if (brush->curves[c].enabled && brush->curves[c].param_id == W_PARAM_SIZE) {
                    float xv = esb_curve_input_value(&brush->curves[c], &points[i], progress, 0.0f);
                    float yv = esb_eval_curve_y(&brush->curves[c], xv);
                    eff_size = brush->curves[c].min_out + yv * (brush->curves[c].max_out - brush->curves[c].min_out);
                }
            }
        }
        float r = (eff_size < 0.5f ? 0.5f : eff_size) * 0.5f;
        left[i].x = points[i].x + nx * r;
        left[i].y = points[i].y + ny * r;
        right[i].x = points[i].x - nx * r;
        right[i].y = points[i].y - ny * r;
    }

    size_t pos = 0;
    uint8_t a = (uint8_t)((argb_color >> 24) & 0xFF);
    uint8_t b = (uint8_t)((argb_color >> 16) & 0xFF);
    uint8_t g = (uint8_t)((argb_color >> 8) & 0xFF);
    uint8_t r = (uint8_t)(argb_color & 0xFF);

    #define ESB_APPEND(...) do { \
        int n = snprintf(out_svg_buf && pos < buf_capacity ? out_svg_buf + pos : NULL, \
                         out_svg_buf && pos < buf_capacity ? buf_capacity - pos : 0, __VA_ARGS__); \
        if (n > 0) pos += (size_t)n; \
    } while (0)

    ESB_APPEND("<path fill=\"#%02x%02x%02x\" fill-opacity=\"%.3f\" d=\"M %.2f %.2f",
               r, g, b, (float)a / 255.0f, left[0].x, left[0].y);
    for (size_t i = 1; i < point_count; i++) {
        ESB_APPEND(" L %.2f %.2f", left[i].x, left[i].y);
    }
    for (size_t i = point_count; i-- > 0;) {
        ESB_APPEND(" L %.2f %.2f", right[i].x, right[i].y);
    }
    ESB_APPEND(" Z\"/>");

    #undef ESB_APPEND

    free(left);
    free(right);
    *out_written_len = pos;
    if (!out_svg_buf || pos >= buf_capacity) {
        return ESB_ERR_BUFFER_TOO_SMALL;
    }
    return ESB_OK;
}
