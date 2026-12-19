/**
 * VectorGuideJsPattern.kt-compatible mathematical JS fill pattern evaluator
 * running in an isolated QuickJS VM with timeout and point-count caps.
 */

#include "esenho_core.h"
#include "quickjs.h"

#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

#define EC_JS_PATTERN_MAX_POINTS 12000

typedef struct {
    double deadline_s;
    int32_t total_points;
} js_pattern_guard_t;

static double pat_now_s(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (double)ts.tv_sec + (double)ts.tv_nsec * 1e-9;
}

static int pat_expired(JSRuntime *rt, void *opaque) {
    (void)rt;
    js_pattern_guard_t *g = (js_pattern_guard_t *)opaque;
    return pat_now_s() > g->deadline_s;
}

static int point_in_poly_even_odd(float px, float py, const ec_guide_poly_t *poly) {
    int n = poly->float_count / 2;
    if (n < 3) return 0;
    int inside = 0;
    for (int i = 0, j = n - 1; i < n; j = i++) {
        float xi = poly->xy[i * 2], yi = poly->xy[i * 2 + 1];
        float xj = poly->xy[j * 2], yj = poly->xy[j * 2 + 1];
        if (((yi > py) != (yj > py)) &&
            (px < (xj - xi) * (py - yi) / (yj - yi + 1e-9f) + xi)) {
            inside = !inside;
        }
    }
    return inside;
}

static int point_in_polys(float px, float py, const ec_guide_poly_t *polys, int32_t poly_count) {
    int inside = 0;
    for (int32_t i = 0; i < poly_count; i++) {
        if (point_in_poly_even_odd(px, py, &polys[i])) inside = !inside;
    }
    return inside;
}

static int append_line(ec_guide_polyline_list_t *list, int32_t *cap, ec_stroke_pt_t *pts, int32_t count) {
    if (count < 2) return 1;
    if (list->count >= *cap) {
        int32_t next_cap = (*cap == 0) ? 16 : (*cap * 2);
        ec_guide_polyline_t *next = (ec_guide_polyline_t *)realloc(
            list->lines, (size_t)next_cap * sizeof(ec_guide_polyline_t));
        if (!next) return 0;
        list->lines = next;
        *cap = next_cap;
    }
    ec_stroke_pt_t *copy = (ec_stroke_pt_t *)malloc((size_t)count * sizeof(ec_stroke_pt_t));
    if (!copy) return 0;
    memcpy(copy, pts, (size_t)count * sizeof(ec_stroke_pt_t));
    list->lines[list->count].points = copy;
    list->lines[list->count].count = count;
    list->count++;
    return 1;
}

static void clip_and_append_line(
    const ec_guide_poly_t *polys, int32_t poly_count,
    const ec_stroke_pt_t *pts, int32_t count,
    ec_guide_polyline_list_t *out, int32_t *cap
) {
    ec_stroke_pt_t *run = (ec_stroke_pt_t *)malloc((size_t)count * sizeof(ec_stroke_pt_t));
    if (!run) return;
    int32_t run_len = 0;
    for (int32_t i = 0; i < count; i++) {
        if (point_in_polys(pts[i].x, pts[i].y, polys, poly_count)) {
            run[run_len++] = pts[i];
        } else if (run_len > 0) {
            append_line(out, cap, run, run_len);
            run_len = 0;
        }
    }
    if (run_len > 0) append_line(out, cap, run, run_len);
    free(run);
}

static void set_err(char *buf, size_t cap, const char *msg) {
    if (buf && cap > 0) snprintf(buf, cap, "%s", msg ? msg : "JS pattern error");
}

EC_API int32_t ec_guide_generate_fill_js(
    const ec_guide_poly_t *polys,
    int32_t poly_count,
    const char *js_code,
    const ec_guide_fill_config_t *cfg,
    int32_t auto_clip,
    int32_t timeout_ms,
    ec_guide_polyline_list_t *out,
    char *err_buf,
    size_t err_cap
) {
    if (out) *out = (ec_guide_polyline_list_t){0};
    if (err_buf && err_cap > 0) err_buf[0] = '\0';
    if (!polys || poly_count <= 0 || !js_code || !cfg || !out) {
        set_err(err_buf, err_cap, "Invalid JS pattern arguments");
        return 0;
    }

    float min_x = 1e30f, min_y = 1e30f, max_x = -1e30f, max_y = -1e30f;
    int has_pt = 0;
    for (int32_t i = 0; i < poly_count; i++) {
        for (int32_t j = 0; j + 1 < polys[i].float_count; j += 2) {
            float x = polys[i].xy[j], y = polys[i].xy[j + 1];
            if (x < min_x) min_x = x;
            if (y < min_y) min_y = y;
            if (x > max_x) max_x = x;
            if (y > max_y) max_y = y;
            has_pt = 1;
        }
    }
    if (!has_pt || max_x - min_x < 1.0f || max_y - min_y < 1.0f) return 1;

    float bw = max_x - min_x, bh = max_y - min_y;
    float cx = (min_x + max_x) * 0.5f, cy = (min_y + max_y) * 0.5f;

    if (timeout_ms <= 0) timeout_ms = 350;
    if (timeout_ms > 5000) timeout_ms = 5000;

    size_t code_len = strlen(js_code);
    if (code_len > 262144) {
        set_err(err_buf, err_cap, "JS pattern exceeds 256 KiB");
        return 0;
    }
    size_t wrap_cap = code_len + 1024;
    char *wrapped = (char *)malloc(wrap_cap);
    if (!wrapped) {
        set_err(err_buf, err_cap, "Out of memory");
        return 0;
    }
    snprintf(wrapped, wrap_cap,
        "(function(){\n"
        "  const bounds = {left:%.6f,top:%.6f,right:%.6f,bottom:%.6f,width:%.6f,height:%.6f,cx:%.6f,cy:%.6f};\n"
        "  const params = {spacing:%.6f,angle:%.6f,jitter:%.6f,seed:%d};\n"
        "  let randomState = params.seed >>> 0;\n"
        "  Math.random = function(){ randomState = (1664525 * randomState + 1013904223) >>> 0; return randomState / 4294967296; };\n"
        "  return (function(bounds, params){\n%s\n  })(bounds, params);\n"
        "})();",
        min_x, min_y, max_x, max_y, bw, bh, cx, cy,
        cfg->spacing, cfg->angle_deg, cfg->jitter, cfg->seed, js_code);

    JSRuntime *rt = JS_NewRuntime();
    if (!rt) { free(wrapped); set_err(err_buf, err_cap, "Failed to create QuickJS runtime"); return 0; }
    JS_SetMemoryLimit(rt, 16 << 20);
    JS_SetMaxStackSize(rt, 384 << 10);
    js_pattern_guard_t guard = { .deadline_s = pat_now_s() + timeout_ms * 0.001, .total_points = 0 };
    JS_SetInterruptHandler(rt, pat_expired, &guard);
    JSContext *ctx = JS_NewContext(rt);
    if (!ctx) { JS_FreeRuntime(rt); free(wrapped); set_err(err_buf, err_cap, "Failed to create QuickJS context"); return 0; }

    JSValue res = JS_Eval(ctx, wrapped, strlen(wrapped), "guide_pattern.js", JS_EVAL_TYPE_GLOBAL);
    free(wrapped);
    if (JS_IsException(res)) {
        JSValue exc = JS_GetException(ctx);
        const char *msg = JS_ToCString(ctx, exc);
        set_err(err_buf, err_cap, msg ? msg : "JS pattern interrupted");
        JS_FreeCString(ctx, msg);
        JS_FreeValue(ctx, exc);
        JS_FreeValue(ctx, res);
        JS_FreeContext(ctx);
        JS_FreeRuntime(rt);
        return 0;
    }

    int32_t ok = 1;
    int32_t out_cap = 0;
    if (JS_IsArray(ctx, res)) {
        uint32_t nlines = 0;
        JSValue lval = JS_GetPropertyStr(ctx, res, "length");
        JS_ToUint32(ctx, &nlines, lval);
        JS_FreeValue(ctx, lval);
        for (uint32_t i = 0; i < nlines && guard.total_points < EC_JS_PATTERN_MAX_POINTS; i++) {
            JSValue poly_v = JS_GetPropertyUint32(ctx, res, i);
            if (!JS_IsArray(ctx, poly_v)) { JS_FreeValue(ctx, poly_v); continue; }
            uint32_t npts = 0;
            JSValue pval = JS_GetPropertyStr(ctx, poly_v, "length");
            JS_ToUint32(ctx, &npts, pval);
            JS_FreeValue(ctx, pval);
            if (npts > 0) {
                ec_stroke_pt_t *pts = (ec_stroke_pt_t *)malloc((size_t)npts * sizeof(ec_stroke_pt_t));
                int32_t valid = 0;
                if (pts) {
                    for (uint32_t j = 0; j < npts && guard.total_points < EC_JS_PATTERN_MAX_POINTS; j++) {
                        JSValue pt = JS_GetPropertyUint32(ctx, poly_v, j);
                        double x = NAN, y = NAN, p = 1.0;
                        if (JS_IsArray(ctx, pt)) {
                            JSValue xv = JS_GetPropertyUint32(ctx, pt, 0);
                            JSValue yv = JS_GetPropertyUint32(ctx, pt, 1);
                            JSValue pv = JS_GetPropertyUint32(ctx, pt, 2);
                            JS_ToFloat64(ctx, &x, xv);
                            JS_ToFloat64(ctx, &y, yv);
                            if (JS_IsNumber(pv)) JS_ToFloat64(ctx, &p, pv);
                            JS_FreeValue(ctx, xv); JS_FreeValue(ctx, yv); JS_FreeValue(ctx, pv);
                        } else if (JS_IsObject(pt)) {
                            JSValue xv = JS_GetPropertyStr(ctx, pt, "x");
                            JSValue yv = JS_GetPropertyStr(ctx, pt, "y");
                            JSValue pv = JS_GetPropertyStr(ctx, pt, "pressure");
                            JS_ToFloat64(ctx, &x, xv);
                            JS_ToFloat64(ctx, &y, yv);
                            if (JS_IsNumber(pv)) JS_ToFloat64(ctx, &p, pv);
                            JS_FreeValue(ctx, xv); JS_FreeValue(ctx, yv); JS_FreeValue(ctx, pv);
                        }
                        JS_FreeValue(ctx, pt);
                        if (isfinite(x) && isfinite(y)) {
                            float pf = (float)p;
                            if (!isfinite(pf)) pf = 1.0f;
                            if (pf < 0.05f) pf = 0.05f;
                            if (pf > 1.0f) pf = 1.0f;
                            pts[valid++] = (ec_stroke_pt_t){ (float)x, (float)y, pf };
                            guard.total_points++;
                        }
                    }
                    if (valid >= 2) {
                        if (auto_clip) {
                            clip_and_append_line(polys, poly_count, pts, valid, out, &out_cap);
                        } else if (!append_line(out, &out_cap, pts, valid)) {
                            ok = 0;
                        }
                    }
                    free(pts);
                }
            }
            JS_FreeValue(ctx, poly_v);
        }
    }

    JS_FreeValue(ctx, res);
    JS_FreeContext(ctx);
    JS_FreeRuntime(rt);
    if (!ok) {
        ec_guide_free_polylines(out);
        set_err(err_buf, err_cap, "Out of memory collecting JS pattern points");
    }
    return ok;
}
