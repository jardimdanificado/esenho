#include <jni.h>
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include "vendor/quickjs/quickjs.h"
#include "quadro_brush_plugin.h"
#include "quadro_brush_coverage.h"
#include "quadro_brush_realism.h"
#include "esenho_pigment.h"
#include "esenho_surface.h"
#include "esenho_js_brush.h"

#ifndef ESENHO_JS_BRUSH_LIMITS_DEFINED
#define ESENHO_JS_BRUSH_LIMITS_DEFINED
typedef struct {
    int32_t memory_limit_bytes; /* default 16 MiB */
    int32_t max_stack_bytes;    /* default 384 KiB */
    int32_t open_timeout_ms;    /* default 150 */
    int32_t segment_timeout_ms; /* default 50 */
    int32_t param_timeout_ms;   /* default 15 */
    int32_t pixel_budget;       /* default 2000000 */
    float min_spacing;          /* default 0.02 */
    float max_spacing;          /* default 1.0 */
    float min_step_px;          /* default 1.5 */
    int32_t max_source_bytes;   /* default 262144 */
} esenho_js_brush_limits_t;
#endif

static esenho_js_brush_limits_t default_js_limits(void) {
    return (esenho_js_brush_limits_t){
        .memory_limit_bytes = 16 << 20,
        .max_stack_bytes = 384 << 10,
        .open_timeout_ms = 150,
        .segment_timeout_ms = 50,
        .param_timeout_ms = 15,
        .pixel_budget = 2000000,
        .min_spacing = 0.02f,
        .max_spacing = 1.0f,
        .min_step_px = 1.5f,
        .max_source_bytes = 262144,
    };
}

static esenho_js_brush_limits_t normalize_js_limits(esenho_js_brush_limits_t lim) {
    esenho_js_brush_limits_t def = default_js_limits();
    if (lim.memory_limit_bytes <= 0) lim.memory_limit_bytes = def.memory_limit_bytes;
    else if (lim.memory_limit_bytes < (64 << 10)) lim.memory_limit_bytes = 64 << 10;
    else if (lim.memory_limit_bytes > (512 << 20)) lim.memory_limit_bytes = 512 << 20;

    if (lim.max_stack_bytes <= 0) lim.max_stack_bytes = def.max_stack_bytes;
    else if (lim.max_stack_bytes < (64 << 10)) lim.max_stack_bytes = 64 << 10;
    else if (lim.max_stack_bytes > (8 << 20)) lim.max_stack_bytes = 8 << 20;

    if (lim.open_timeout_ms <= 0) lim.open_timeout_ms = def.open_timeout_ms;
    else if (lim.open_timeout_ms > 60000) lim.open_timeout_ms = 60000;

    if (lim.segment_timeout_ms <= 0) lim.segment_timeout_ms = def.segment_timeout_ms;
    else if (lim.segment_timeout_ms > 60000) lim.segment_timeout_ms = 60000;

    if (lim.param_timeout_ms <= 0) lim.param_timeout_ms = def.param_timeout_ms;
    else if (lim.param_timeout_ms > 60000) lim.param_timeout_ms = 60000;

    if (lim.pixel_budget <= 0) lim.pixel_budget = def.pixel_budget;
    else if (lim.pixel_budget < 1000) lim.pixel_budget = 1000;
    else if (lim.pixel_budget > 200000000) lim.pixel_budget = 200000000;

    if (!isfinite(lim.min_spacing) || lim.min_spacing <= 0.0f) lim.min_spacing = def.min_spacing;
    else if (lim.min_spacing < 0.001f) lim.min_spacing = 0.001f;
    else if (lim.min_spacing > 1.0f) lim.min_spacing = 1.0f;

    if (!isfinite(lim.max_spacing) || lim.max_spacing <= 0.0f) lim.max_spacing = def.max_spacing;
    else if (lim.max_spacing > 5.0f) lim.max_spacing = 5.0f;
    if (lim.max_spacing < lim.min_spacing) lim.max_spacing = lim.min_spacing;

    if (!isfinite(lim.min_step_px) || lim.min_step_px <= 0.0f) lim.min_step_px = def.min_step_px;
    else if (lim.min_step_px < 0.1f) lim.min_step_px = 0.1f;
    else if (lim.min_step_px > 64.0f) lim.min_step_px = 64.0f;

    if (lim.max_source_bytes <= 0) lim.max_source_bytes = def.max_source_bytes;
    else if (lim.max_source_bytes < 1024) lim.max_source_bytes = 1024;
    else if (lim.max_source_bytes > (8 << 20)) lim.max_source_bytes = 8 << 20;
    return lim;
}

static esenho_js_brush_limits_t g_js_limits = {
    .memory_limit_bytes = 16 << 20,
    .max_stack_bytes = 384 << 10,
    .open_timeout_ms = 150,
    .segment_timeout_ms = 50,
    .param_timeout_ms = 15,
    .pixel_budget = 2000000,
    .min_spacing = 0.02f,
    .max_spacing = 1.0f,
    .min_step_px = 1.5f,
    .max_source_bytes = 262144,
};

esenho_js_brush_limits_t esenho_js_brush_default_limits(void) {
    return default_js_limits();
}

void esenho_js_brush_set_limits(const esenho_js_brush_limits_t *limits) {
    g_js_limits = limits ? normalize_js_limits(*limits) : default_js_limits();
}

void esenho_js_brush_get_limits(esenho_js_brush_limits_t *out) {
    if (out) *out = g_js_limits;
}

void esenho_js_brush_reset_limits(void) {
    g_js_limits = default_js_limits();
}

/* A brush owns a VM for one stroke. Preview creates a separate VM and never
 * borrows the document. JS receives functions, never native buffer addresses. */
typedef struct {
    JSRuntime *rt;
    JSContext *js;
    JSValue brush, surface, begin, render, render_seg, end;
    JSValue config_obj, material_obj, realism_arr;
    w_brush_context_t *segment;
    esenho_js_brush_limits_t limits;
    double deadline, last_time;
    float x, y, spacing, carry;
    int budget;
    int trajectory;
    uint32_t random_state;
    char error[512];
} js_brush_t;

static js_brush_t live;

static double now_seconds(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return ts.tv_sec + ts.tv_nsec * 1e-9;
}

static int expired(JSRuntime *rt, void *opaque) {
    js_brush_t *b = opaque;
    return b->budget < 0 || now_seconds() > b->deadline;
}

static uint32_t swap_rb(uint32_t p) {
    return (p & 0xff00ff00u) | ((p & 255) << 16) | ((p >> 16) & 255);
}

static double trajectory_random_value(js_brush_t *b) {
    uint32_t x = b->random_state ? b->random_state : 0x87654321u;
    x ^= x << 13;
    x ^= x >> 17;
    b->random_state = x ^ (x << 5);
    return b->random_state / 4294967296.0;
}

static JSValue trajectory_random(JSContext *js, JSValueConst self, int argc, JSValueConst *args) {
    js_brush_t *b = JS_GetContextOpaque(js);
    if (--b->budget < 0) return JS_ThrowRangeError(js, "Brush budget exceeded");
    return JS_NewFloat64(js, trajectory_random_value(b));
}

enum { PIXEL, BLEND, CIRCLE, LINE, READ, WATER, HEIGHT, TIP, TEXTURE, RANDOM, CONTACT, DUAL };

static int js_charge_budget(JSContext *js, js_brush_t *b, int64_t cost) {
    if (cost < 0 || cost > b->budget) {
        b->budget = -1;
        JS_ThrowRangeError(js, "Brush pixel budget exceeded");
        return 0;
    }
    b->budget -= (int)cost;
    return 1;
}

static uint32_t apply_pixel_ext(
    w_brush_context_t *c,
    int idx,
    uint32_t color,
    double raw_alpha,
    int mode,
    int use_coverage,
    int use_pigment,
    int force_replace
) {
    uint32_t dst = c->target.pixels[idx];
    if (c->alpha_locked && (dst >> 24) == 0u) return dst;
    double alpha01 = fmin(1.0, fmax(0.0, raw_alpha));
    int eff_mode = mode < 0 ? c->config->dab_blend : mode;
    if (eff_mode < 0 || eff_mode > 5) eff_mode = 0;
    int pigment = use_pigment < 0 ? (c->config->pigment_mode != 0) : (use_pigment != 0);
    uint32_t out = dst;

    if (use_coverage && !c->config->buildup && c->coverage.tags && c->coverage.mask && c->coverage.original) {
        if (c->coverage.tags[idx] != c->coverage.generation) {
            c->coverage.tags[idx] = c->coverage.generation;
            c->coverage.original[idx] = dst;
            c->coverage.mask[idx] = 0;
            if (c->coverage.subpixels) c->coverage.subpixels[idx] = 0;
        }
        uint32_t cur_m = c->coverage.mask[idx];
        uint32_t dab_a = (uint32_t)(alpha01 * (c->config->flow * 0.01) * 255.0 + 0.5);
        if (dab_a > 255u) dab_a = 255u;
        uint32_t new_m = cur_m + DIV255(dab_a * (255u - cur_m));
        if (new_m > 255u) new_m = 255u;
        c->coverage.mask[idx] = (uint8_t)new_m;
        uint32_t stroke_cap = (uint32_t)(c->config->opacity * 255 + 50) / 100u;
        if (stroke_cap > 255u) stroke_cap = 255u;
        uint32_t eff_a = DIV255(new_m * stroke_cap);
        uint32_t base = c->coverage.original[idx];
        if (c->eraser) {
            out = w_brush_erase(base, color, eff_a);
        } else if (pigment && (base >> 24) != 0) {
            uint32_t src_col = eff_mode > 0 ? w_apply_dab_blend(eff_mode, color, base) : color;
            uint32_t pm = pigment_mix((base & 0xffffffu) | 0xff000000u, (src_col & 0xffffffu) | 0xff000000u,
                                      eff_a / 255.0f);
            uint32_t out_a = eff_a + DIV255((base >> 24) * (255u - eff_a));
            if (out_a > 255u) out_a = 255u;
            out = (out_a << 24) | (pm & 0xffffffu);
        } else {
            uint32_t src_col = eff_mode > 0 ? w_apply_dab_blend(eff_mode, color, base) : color;
            out = w_brush_blend_over(src_col, base, eff_a);
        }
    } else {
        double scaled = alpha01 * c->config->opacity * c->config->flow * 0.0001;
        uint32_t amount = (uint32_t)(scaled * 255.0 + 0.5);
        if (!amount) return dst;
        if (amount > 255u) amount = 255u;
        if (c->eraser) {
            out = w_brush_erase(dst, color, amount);
        } else if (force_replace && amount == 255u) {
            out = color;
        } else if (pigment && (dst >> 24) != 0) {
            uint32_t src_col = eff_mode > 0 ? w_apply_dab_blend(eff_mode, color, dst) : color;
            uint32_t pm = pigment_mix((dst & 0xffffffu) | 0xff000000u, (src_col & 0xffffffu) | 0xff000000u,
                                      amount / 255.0f);
            uint32_t out_a = amount + DIV255((dst >> 24) * (255u - amount));
            if (out_a > 255u) out_a = 255u;
            out = (out_a << 24) | (pm & 0xffffffu);
        } else {
            uint32_t src_col = eff_mode > 0 ? w_apply_dab_blend(eff_mode, color, dst) : color;
            out = w_brush_blend_over(src_col, dst, amount);
        }
    }
    return c->alpha_locked ? ((dst & 0xff000000u) | (out & 0xffffffu)) : out;
}

static JSValue surface_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args, int op) {
    js_brush_t *b = JS_GetContextOpaque(js);
    w_brush_context_t *c = b->segment;
    if (!c || --b->budget < 0) return JS_ThrowRangeError(js, "Brush budget exceeded");
    if (op == RANDOM) return JS_NewFloat64(js, b->trajectory ? trajectory_random_value(b) : w_brush_random(c) / 4294967296.0);
    int color_arg = op == LINE ? 5 : op == CIRCLE ? 3 : 2;
    if (argc < color_arg + (op <= LINE)) return JS_ThrowTypeError(js, "Missing brush arguments");
    double a[5];
    for (int i = 0; i < color_arg; ++i) {
        if (JS_ToFloat64(js, &a[i], args[i])) return JS_EXCEPTION;
        if (!isfinite(a[i]) || fabs(a[i]) > 1000000) return JS_ThrowRangeError(js, "Invalid coordinate");
    }
    int x = floor(a[0]), y = floor(a[1]);
    if (op == READ || op == TIP || op == TEXTURE || op == DUAL) {
        wframebuffer_t image = op == READ ? c->target : op == TIP ? c->tip : op == DUAL ? c->dual_tip : c->texture;
        if (!image.pixels || x < 0 || y < 0 || x >= image.width || y >= image.height) return JS_NewInt32(js, 0);
        return JS_NewUint32(js, swap_rb(image.pixels[y * image.width + x]));
    }
    int w = c->target.width, h = c->target.height;
    if (op == WATER || op == HEIGHT || op == CONTACT) {
        if (x < 0 || y < 0 || x >= w || y >= h) return JS_NewInt32(js, 0);
        if (op == CONTACT) return JS_NewFloat64(js, surface_contact_for(c->surface, x, y));
        uint8_t *map = op == WATER ? c->water : c->height;
        if (!map) return JS_NewInt32(js, 0);
        if (argc > 2 && !w_brush_clipped(c, x, y)) {
            int32_t value;
            if (JS_ToInt32(js, &value, args[2])) return JS_EXCEPTION;
            map[y*w+x] = value < 0 ? 0 : value > 255 ? 255 : value;
            w_brush_dirty(c, x, y, x, y);
        }
        return JS_NewInt32(js, map[y*w+x]);
    }
    uint32_t color;
    double raw_alpha = 1.0;
    int mode = 0, use_coverage = 0, use_pigment = 0;
    if (JS_ToUint32(js, &color, args[color_arg])) return JS_EXCEPTION;
    if (argc > color_arg + 1 && !JS_IsUndefined(args[color_arg+1]) && JS_ToFloat64(js, &raw_alpha, args[color_arg+1])) return JS_EXCEPTION;
    if (op == LINE || op == CIRCLE) {
        if (argc > color_arg + 2 && !JS_IsUndefined(args[color_arg+2])) {
            int32_t mv;
            if (JS_ToInt32(js, &mv, args[color_arg+2])) return JS_EXCEPTION;
            mode = mv;
        }
        if (argc > color_arg + 3 && !JS_IsUndefined(args[color_arg+3])) {
            use_coverage = JS_ToBool(js, args[color_arg+3]) > 0;
        }
        if (argc > color_arg + 4 && !JS_IsUndefined(args[color_arg+4])) {
            use_pigment = JS_ToBool(js, args[color_arg+4]) > 0;
        }
    }
    color = swap_rb(color);
    double alpha = fmin(1, fmax(0, raw_alpha)) * c->config->opacity * c->config->flow * .0001;
    double ex = op == LINE ? a[2] : a[0], ey = op == LINE ? a[3] : a[1];
    double dx = ex - a[0], dy = ey - a[1], len2 = dx*dx + dy*dy;
    double radius = op == LINE ? a[4]*.5 : op == CIRCLE ? a[2] : 0;
    if (radius < 0) return JS_UNDEFINED;
    int left = fmax(0, floor(fmin(a[0], ex) - radius)), top = fmax(0, floor(fmin(a[1], ey) - radius));
    int right = fmin(w-1, floor(fmax(a[0], ex) + radius)), bottom = fmin(h-1, floor(fmax(a[1], ey) + radius));
    if (left > right || top > bottom) return JS_UNDEFINED;
    int64_t cost = (int64_t)(right-left+1)*(bottom-top+1);
    if (!js_charge_budget(js, b, cost)) return JS_EXCEPTION;
    w_brush_dirty(c, left, top, right, bottom);
    int use_ext = (op == LINE || op == CIRCLE) && (mode != 0 || use_coverage || use_pigment);
    for (int j = top; j <= bottom; ++j) for (int i = left; i <= right; ++i) {
        if (w_brush_clipped(c, i, j)) continue;
        double shape_cov = 1.0;
        if (op == LINE || op == CIRCLE) {
            double u = i + .5 - a[0], v = j + .5 - a[1];
            double t = len2 ? fmin(1, fmax(0, (u*dx + v*dy)/len2)) : 0;
            u -= dx*t;
            v -= dy*t;
            shape_cov = fmin(1, fmax(0, radius + .5 - sqrt(u*u + v*v)));
        }
        uint32_t *p = &c->target.pixels[j*w+i];
        if (use_ext) {
            if (shape_cov <= 0.0) continue;
            *p = apply_pixel_ext(c, j*w+i, color, fmin(1, fmax(0, raw_alpha)) * shape_cov,
                                 mode, use_coverage, use_pigment, 0);
        } else {
            uint32_t amount = (uint32_t)(alpha * shape_cov * 255 + .5);
            if (!amount) continue;
            uint32_t out = c->eraser ? w_brush_erase(*p, color, amount) :
                op == PIXEL && amount == 255 ? color : w_brush_blend_over(color, *p, amount);
            *p = c->alpha_locked ? ((*p & 0xff000000) | (out & 0xffffff)) : out;
        }
    }
    return JS_UNDEFINED;
}

enum { COV_TAG, COV_ORIG, COV_MASK, COV_SUBPIXEL };
static JSValue coverage_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args, int op) {
    js_brush_t *b = JS_GetContextOpaque(js);
    w_brush_context_t *c = b->segment;
    if (!c || --b->budget < 0) return JS_ThrowRangeError(js, "Brush budget exceeded");
    if (argc < 2) return JS_ThrowTypeError(js, "Missing coverage coordinates");
    double dx, dy;
    if (JS_ToFloat64(js, &dx, args[0]) || JS_ToFloat64(js, &dy, args[1])) return JS_EXCEPTION;
    if (!isfinite(dx) || !isfinite(dy) || fabs(dx) > 1000000 || fabs(dy) > 1000000)
        return JS_ThrowRangeError(js, "Invalid coordinate");
    int x = (int)floor(dx), y = (int)floor(dy);
    if (x < 0 || y < 0 || x >= c->target.width || y >= c->target.height) return JS_NewUint32(js, 0);
    int idx = y * c->target.width + x;
    if (op == COV_MASK) {
        if (!c->coverage.mask) return JS_NewUint32(js, 0);
        if (argc > 2 && !JS_IsUndefined(args[2]) && !w_brush_clipped(c, x, y)) {
            int32_t val;
            if (JS_ToInt32(js, &val, args[2])) return JS_EXCEPTION;
            c->coverage.mask[idx] = (uint8_t)(val < 0 ? 0 : val > 255 ? 255 : val);
        }
        return JS_NewUint32(js, c->coverage.mask[idx]);
    }
    uint32_t *plane = op == COV_TAG ? c->coverage.tags :
                      op == COV_ORIG ? c->coverage.original : c->coverage.subpixels;
    if (!plane) return JS_NewUint32(js, 0);
    if (argc > 2 && !JS_IsUndefined(args[2]) && !w_brush_clipped(c, x, y)) {
        uint32_t val;
        if (JS_ToUint32(js, &val, args[2])) return JS_EXCEPTION;
        plane[idx] = op == COV_ORIG ? swap_rb(val) : val;
    }
    return JS_NewUint32(js, op == COV_ORIG ? swap_rb(plane[idx]) : plane[idx]);
}

static JSValue blend_dab_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args) {
    js_brush_t *b = JS_GetContextOpaque(js);
    w_brush_context_t *c = b->segment;
    if (!c || --b->budget < 0) return JS_ThrowRangeError(js, "Brush budget exceeded");
    if (argc < 3) return JS_ThrowTypeError(js, "blendDab(x, y, color[, alpha, mode, useCoverage, usePigment])");
    double dx, dy, alpha = 1.0;
    uint32_t color;
    int32_t mode = -1;
    int use_coverage = 0, use_pigment = -1;
    if (JS_ToFloat64(js, &dx, args[0]) || JS_ToFloat64(js, &dy, args[1])) return JS_EXCEPTION;
    if (!isfinite(dx) || !isfinite(dy) || fabs(dx) > 1000000 || fabs(dy) > 1000000)
        return JS_ThrowRangeError(js, "Invalid coordinate");
    if (JS_ToUint32(js, &color, args[2])) return JS_EXCEPTION;
    if (argc > 3 && !JS_IsUndefined(args[3]) && JS_ToFloat64(js, &alpha, args[3])) return JS_EXCEPTION;
    if (argc > 4 && !JS_IsUndefined(args[4]) && JS_ToInt32(js, &mode, args[4])) return JS_EXCEPTION;
    if (argc > 5 && !JS_IsUndefined(args[5])) use_coverage = JS_ToBool(js, args[5]) > 0;
    if (argc > 6 && !JS_IsUndefined(args[6])) use_pigment = JS_ToBool(js, args[6]) > 0 ? 1 : 0;
    int x = (int)floor(dx), y = (int)floor(dy);
    if (x < 0 || y < 0 || x >= c->target.width || y >= c->target.height) return JS_UNDEFINED;
    if (w_brush_clipped(c, x, y)) return JS_UNDEFINED;
    int idx = y * c->target.width + x;
    c->target.pixels[idx] = apply_pixel_ext(c, idx, swap_rb(color), alpha, mode, use_coverage, use_pigment, 0);
    w_brush_dirty(c, x, y, x, y);
    return JS_UNDEFINED;
}

static JSValue mix_coverage_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args) {
    js_brush_t *b = JS_GetContextOpaque(js);
    if (--b->budget < 0) return JS_ThrowRangeError(js, "Brush budget exceeded");
    if (argc < 3) return JS_ThrowTypeError(js, "mixCoverage(before, after, amount01)");
    uint32_t before, after;
    double amt;
    if (JS_ToUint32(js, &before, args[0]) || JS_ToUint32(js, &after, args[1]) || JS_ToFloat64(js, &amt, args[2]))
        return JS_EXCEPTION;
    amt = fmin(1.0, fmax(0.0, amt));
    uint32_t cov = (uint32_t)(amt * 255.0 + 0.5);
    return JS_NewUint32(js, swap_rb(w_brush_mix_coverage(swap_rb(before), swap_rb(after), cov)));
}

static JSValue apply_dab_blend_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args) {
    js_brush_t *b = JS_GetContextOpaque(js);
    if (--b->budget < 0) return JS_ThrowRangeError(js, "Brush budget exceeded");
    if (argc < 3) return JS_ThrowTypeError(js, "applyDabBlend(mode, src, dst)");
    int32_t mode;
    uint32_t src, dst;
    if (JS_ToInt32(js, &mode, args[0]) || JS_ToUint32(js, &src, args[1]) || JS_ToUint32(js, &dst, args[2]))
        return JS_EXCEPTION;
    return JS_NewUint32(js, swap_rb(w_apply_dab_blend(mode, swap_rb(src), swap_rb(dst))));
}

static JSValue pigment_mix_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args) {
    js_brush_t *b = JS_GetContextOpaque(js);
    if (--b->budget < 0) return JS_ThrowRangeError(js, "Brush budget exceeded");
    if (argc < 3) return JS_ThrowTypeError(js, "pigmentMix(paint, other, amount01)");
    uint32_t paint, other;
    double amt;
    if (JS_ToUint32(js, &paint, args[0]) || JS_ToUint32(js, &other, args[1]) || JS_ToFloat64(js, &amt, args[2]))
        return JS_EXCEPTION;
    return JS_NewUint32(js, swap_rb(pigment_mix(swap_rb(paint), swap_rb(other), (float)fmin(1.0, fmax(0.0, amt)))));
}

static JSValue realism_noise_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args) {
    js_brush_t *b = JS_GetContextOpaque(js);
    if (--b->budget < 0) return JS_ThrowRangeError(js, "Brush budget exceeded");
    if (argc < 2) return JS_ThrowTypeError(js, "realismNoise(x, y[, seed])");
    double x, y;
    uint32_t seed = (b->segment && b->segment->material_state) ? b->segment->material_state->seed : 0u;
    if (JS_ToFloat64(js, &x, args[0]) || JS_ToFloat64(js, &y, args[1])) return JS_EXCEPTION;
    if (argc > 2 && !JS_IsUndefined(args[2]) && JS_ToUint32(js, &seed, args[2])) return JS_EXCEPTION;
    return JS_NewFloat64(js, realism_noise((float)x, (float)y, seed));
}

static JSValue realism_pressure_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args) {
    js_brush_t *b = JS_GetContextOpaque(js);
    if (--b->budget < 0) return JS_ThrowRangeError(js, "Brush budget exceeded");
    if (argc < 2) return JS_ThrowTypeError(js, "realismPressure(pressure, curve)");
    double p;
    int32_t curve;
    if (JS_ToFloat64(js, &p, args[0]) || JS_ToInt32(js, &curve, args[1])) return JS_EXCEPTION;
    return JS_NewFloat64(js, realism_pressure((float)p, curve));
}

static float js_realism_coverage_eval(const w_brush_context_t *c, float u, float v, float dx, float dy,
                                      float x, float y, float moisture) {
    if (!c || !c->realism || !c->realism_coverage_enabled || !c->material_state) return 1.0f;
    const int32_t *rp = c->realism;
    const w_realism_state_t *s = c->material_state;
    float coverage = 1.0f;
    float across = -dx * s->tangent_y + dy * s->tangent_x;
    float radius = c->config ? c->config->size * 0.5f : 1.0f;
    if (radius < 1.0f) radius = 1.0f;
    if (rp[2] > 0) {
        int bcount = rp[2] > 48 ? 48 : rp[2];
        float count = (float)bcount;
        float lane = (across + 1.0f) * count * 0.5f;
        int index = (int)floorf(lane);
        float irregular = rp[4] * 0.01f;
        float spacing = rp[3] * 0.01f;
        float width = 0.48f - 0.32f * spacing;
        float footprint = count / (2.0f * radius);
        float feather = footprint > 0.15f ? footprint : 0.15f;
        float best = 0.0f;
        for (int i = index - 1; i <= index + 1; i++) {
            if (i < 0 || i >= bcount) continue;
            float shift = (realism_random(i, 0, s->seed) * 2.0f - 1.0f) * 0.3f * irregular +
                          (realism_noise(s->distance * 0.025f, (float)i, s->seed) * 2.0f - 1.0f) * 0.15f * irregular;
            float ink = 1.0f - irregular * 0.5f * realism_random(i, 2, s->seed);
            float d = realism_abs(lane - (i + 0.5f + shift));
            float strand = realism_smooth((width - d) / feather + 0.5f) * ink;
            if (strand > best) best = strand;
        }
        float blur = realism_clamp((footprint - 0.5f) / 0.7f, 0.0f, 1.0f);
        float density = realism_clamp(2.0f * width, 0.0f, 1.0f) * (1.0f - irregular * 0.25f);
        best = best * (1.0f - blur) + density * blur;
        coverage *= 0.08f + 0.92f * best;
    }
    if (rp[9] > 0) {
        float height = realism_noise(x * 0.55f, y * 0.55f, 0x12345678u) * 0.7f +
                       realism_noise(x * 0.17f, y * 0.17f, 0xabcdef01u) * 0.3f;
        float depth = rp[10] * 0.01f;
        float reach = 0.12f + c->pressure * 0.88f + realism_clamp(moisture, 0.0f, 1.0f) * 0.5f;
        float contact = realism_smooth((reach - height * (0.3f + depth)) * 2.5f + 0.1f);
        float strength = rp[9] * 0.01f;
        coverage *= 1.0f - strength + strength * contact;
    }
    if (rp[12] && rp[13]) {
        float radial = realism_clamp(u * u + v * v, 0.0f, 1.0f), profile = 1.0f;
        switch (rp[12]) {
            case 1: profile = 1.0f - 0.85f * radial; break;
            case 2: profile = 0.12f + 0.88f * radial; break;
            case 3: profile = 0.05f + 0.95f * realism_smooth(realism_abs(across) * 4.0f); break;
            case 4: profile = 0.15f + 0.85f * realism_noise(u * 3.0f + s->distance * 0.01f, v * 3.0f, s->seed); break;
        }
        float strength = rp[13] * 0.01f;
        coverage *= 1.0f - strength + strength * profile;
    }
    return realism_clamp(coverage, 0.0f, 1.0f);
}

static JSValue realism_coverage_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args) {
    js_brush_t *b = JS_GetContextOpaque(js);
    if (!b->segment || --b->budget < 0) return JS_ThrowRangeError(js, "Brush budget exceeded");
    if (argc < 7) return JS_ThrowTypeError(js, "realismCoverage(u, v, dx, dy, x, y, moisture)");
    double a[7];
    for (int i = 0; i < 7; i++) {
        if (JS_ToFloat64(js, &a[i], args[i])) return JS_EXCEPTION;
    }
    return JS_NewFloat64(js, js_realism_coverage_eval(b->segment, (float)a[0], (float)a[1],
                         (float)a[2], (float)a[3], (float)a[4], (float)a[5], (float)a[6]));
}

static void sync_material_float(JSContext *js, JSValueConst obj, const char *key, float *dst, int clamp01) {
    JSValue v = JS_GetPropertyStr(js, obj, key);
    if (JS_IsNumber(v)) {
        double d;
        if (JS_ToFloat64(js, &d, v) == 0 && isfinite(d)) {
            if (clamp01) d = fmin(1.0, fmax(0.0, d));
            *dst = (float)d;
        }
    }
    JS_FreeValue(js, v);
}

static JSValue set_material_state_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args) {
    js_brush_t *b = JS_GetContextOpaque(js);
    if (!b->segment || !b->segment->material_state) return JS_UNDEFINED;
    if (argc < 1 || !JS_IsObject(args[0])) return JS_ThrowTypeError(js, "Expected object");
    w_realism_state_t *s = b->segment->material_state;
    sync_material_float(js, args[0], "lastX", &s->last_x, 0);
    sync_material_float(js, args[0], "lastY", &s->last_y, 0);
    sync_material_float(js, args[0], "distance", &s->distance, 0);
    sync_material_float(js, args[0], "contact", &s->contact, 1);
    sync_material_float(js, args[0], "bendX", &s->bend_x, 0);
    sync_material_float(js, args[0], "bendY", &s->bend_y, 0);
    sync_material_float(js, args[0], "wear", &s->wear, 1);
    sync_material_float(js, args[0], "tangentX", &s->tangent_x, 0);
    sync_material_float(js, args[0], "tangentY", &s->tangent_y, 0);
    JSValue sv = JS_GetPropertyStr(js, args[0], "seed");
    if (JS_IsNumber(sv)) {
        uint32_t seed;
        if (JS_ToUint32(js, &seed, sv) == 0) s->seed = seed;
    }
    JS_FreeValue(js, sv);
    JSValue st = JS_GetPropertyStr(js, args[0], "started");
    if (!JS_IsUndefined(st)) s->started = JS_ToBool(js, st) > 0 ? 1 : 0;
    JS_FreeValue(js, st);
    return JS_UNDEFINED;
}

static uint8_t *get_typed_bytes(JSContext *js, JSValueConst val, size_t expected_bpe, size_t min_elems,
                                JSValue *out_abuf) {
    size_t offset = 0, byte_len = 0, bpe = 0, abuf_size = 0;
    JSValue abuf = JS_GetTypedArrayBuffer(js, val, &offset, &byte_len, &bpe);
    if (JS_IsException(abuf)) return NULL;
    if (bpe != expected_bpe || byte_len < min_elems * expected_bpe) {
        JS_FreeValue(js, abuf);
        JS_ThrowTypeError(js, expected_bpe == 4 ? "Expected Uint32Array with enough capacity"
                                                : "Expected Uint8Array with enough capacity");
        return NULL;
    }
    uint8_t *ptr = JS_GetArrayBuffer(js, &abuf_size, abuf);
    if (!ptr || offset + min_elems * expected_bpe > abuf_size) {
        JS_FreeValue(js, abuf);
        JS_ThrowRangeError(js, "TypedArray buffer out of bounds");
        return NULL;
    }
    *out_abuf = abuf;
    return ptr + offset;
}

static int parse_plane_name(JSContext *js, JSValueConst val, const char *def, char *out, size_t cap) {
    if (JS_IsUndefined(val) || JS_IsNull(val)) {
        snprintf(out, cap, "%s", def);
        return 1;
    }
    const char *s = JS_ToCString(js, val);
    if (!s) return 0;
    snprintf(out, cap, "%s", s);
    JS_FreeCString(js, s);
    return 1;
}

static JSValue read_rect_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args) {
    js_brush_t *b = JS_GetContextOpaque(js);
    w_brush_context_t *c = b->segment;
    if (!c) return JS_ThrowRangeError(js, "No active brush context");
    if (argc < 4) return JS_ThrowTypeError(js, "readRect(x, y, w, h[, dstUint32Array, plane])");
    int32_t x, y, w, h;
    if (JS_ToInt32(js, &x, args[0]) || JS_ToInt32(js, &y, args[1]) ||
        JS_ToInt32(js, &w, args[2]) || JS_ToInt32(js, &h, args[3])) return JS_EXCEPTION;
    if (w <= 0 || h <= 0 || w > 16384 || h > 16384) return JS_ThrowRangeError(js, "Invalid rect size");
    int64_t count = (int64_t)w * (int64_t)h;
    if (!js_charge_budget(js, b, count)) return JS_EXCEPTION;
    char plane[24];
    if (!parse_plane_name(js, argc > 5 ? args[5] : JS_UNDEFINED, "target", plane, sizeof(plane)))
        return JS_EXCEPTION;

    JSValue dst_val = JS_UNDEFINED;
    int own_dst = 0;
    if (argc > 4 && !JS_IsUndefined(args[4]) && !JS_IsNull(args[4])) {
        dst_val = JS_DupValue(js, args[4]);
    } else {
        JSValue len_v = JS_NewInt64(js, count);
        dst_val = JS_NewTypedArray(js, 1, &len_v, JS_TYPED_ARRAY_UINT32);
        JS_FreeValue(js, len_v);
        if (JS_IsException(dst_val)) return dst_val;
        own_dst = 1;
    }
    JSValue abuf = JS_UNDEFINED;
    uint32_t *dst = (uint32_t *)get_typed_bytes(js, dst_val, 4, (size_t)count, &abuf);
    if (!dst) { JS_FreeValue(js, dst_val); return JS_EXCEPTION; }

    int is_color = 1, src_w = c->target.width, src_h = c->target.height;
    const uint32_t *src = c->target.pixels;
    if (!strcmp(plane, "target")) { /* default */ }
    else if (!strcmp(plane, "tip")) { src = c->tip.pixels; src_w = c->tip.width; src_h = c->tip.height; }
    else if (!strcmp(plane, "dualTip")) { src = c->dual_tip.pixels; src_w = c->dual_tip.width; src_h = c->dual_tip.height; }
    else if (!strcmp(plane, "texture")) { src = c->texture.pixels; src_w = c->texture.width; src_h = c->texture.height; }
    else if (!strcmp(plane, "original")) { src = c->coverage.original; }
    else if (!strcmp(plane, "tags")) { src = c->coverage.tags; is_color = 0; }
    else if (!strcmp(plane, "subpixels")) { src = c->coverage.subpixels; is_color = 0; }
    else if (!strcmp(plane, "scratch")) { src = c->scratch; src_w = (int)c->scratch_pixels; src_h = 1; }
    else { JS_FreeValue(js, abuf); JS_FreeValue(js, dst_val); return JS_ThrowTypeError(js, "Unknown plane"); }

    if (!strcmp(plane, "scratch")) {
        memset(dst, 0, (size_t)count * 4);
        if (src && y == 0 && x >= 0 && x < (int)c->scratch_pixels && h == 1) {
            int avail = (int)c->scratch_pixels - x;
            int n = w < avail ? w : avail;
            for (int i = 0; i < n; i++) dst[i] = swap_rb(src[x + i]);
        }
    } else {
        for (int row = 0; row < h; row++) {
            int sy = y + row;
            uint32_t *dr = dst + (size_t)row * w;
            if (!src || sy < 0 || sy >= src_h) {
                memset(dr, 0, (size_t)w * 4);
                continue;
            }
            for (int col = 0; col < w; col++) {
                int sx = x + col;
                if (sx < 0 || sx >= src_w) dr[col] = 0;
                else {
                    uint32_t p = src[(size_t)sy * src_w + sx];
                    dr[col] = is_color ? swap_rb(p) : p;
                }
            }
        }
    }
    JS_FreeValue(js, abuf);
    if (own_dst) return dst_val;
    JS_FreeValue(js, dst_val);
    return JS_DupValue(js, args[4]);
}

static JSValue write_rect_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args) {
    js_brush_t *b = JS_GetContextOpaque(js);
    w_brush_context_t *c = b->segment;
    if (!c) return JS_ThrowRangeError(js, "No active brush context");
    if (argc < 5) return JS_ThrowTypeError(js, "writeRect(x, y, w, h, srcUint32Array[, plane, mode, useCoverage, usePigment])");
    int32_t x, y, w, h;
    if (JS_ToInt32(js, &x, args[0]) || JS_ToInt32(js, &y, args[1]) ||
        JS_ToInt32(js, &w, args[2]) || JS_ToInt32(js, &h, args[3])) return JS_EXCEPTION;
    if (w <= 0 || h <= 0 || w > 16384 || h > 16384) return JS_ThrowRangeError(js, "Invalid rect size");
    int64_t count = (int64_t)w * (int64_t)h;
    if (!js_charge_budget(js, b, count)) return JS_EXCEPTION;
    char plane[24];
    if (!parse_plane_name(js, argc > 5 ? args[5] : JS_UNDEFINED, "target", plane, sizeof(plane)))
        return JS_EXCEPTION;

    JSValue abuf = JS_UNDEFINED;
    const uint32_t *src = (const uint32_t *)get_typed_bytes(js, args[4], 4, (size_t)count, &abuf);
    if (!src) return JS_EXCEPTION;

    int is_target = !strcmp(plane, "target");
    int is_scratch = !strcmp(plane, "scratch");
    int mode_kind = 0; /* 0=replace, 1=blend, 2=dab, 3=coverage */
    int blend_mode = 0, use_cov = 0, use_pig = 0;
    if (is_target) {
        if (argc > 6 && !JS_IsUndefined(args[6])) {
            if (JS_IsString(args[6])) {
                char mname[24];
                parse_plane_name(js, args[6], "replace", mname, sizeof(mname));
                if (!strcmp(mname, "blend")) mode_kind = 1;
                else if (!strcmp(mname, "dab")) { mode_kind = 2; blend_mode = -1; use_pig = -1; }
                else if (!strcmp(mname, "coverage")) { mode_kind = 3; blend_mode = -1; use_cov = 1; use_pig = -1; }
                else mode_kind = 0;
            } else {
                int32_t mv;
                if (JS_ToInt32(js, &mv, args[6])) { JS_FreeValue(js, abuf); return JS_EXCEPTION; }
                mode_kind = 2;
                blend_mode = mv;
            }
        }
        if (argc > 7 && !JS_IsUndefined(args[7])) use_cov = JS_ToBool(js, args[7]) > 0;
        if (argc > 8 && !JS_IsUndefined(args[8])) use_pig = JS_ToBool(js, args[8]) > 0 ? 1 : 0;
    }

    if (is_scratch) {
        if (c->scratch && y == 0 && x >= 0 && x < (int)c->scratch_pixels && h == 1) {
            int avail = (int)c->scratch_pixels - x;
            int n = w < avail ? w : avail;
            for (int i = 0; i < n; i++) c->scratch[x + i] = swap_rb(src[i]);
        }
        JS_FreeValue(js, abuf);
        return JS_UNDEFINED;
    }

    uint32_t *dst_plane = NULL;
    int is_color = 1;
    if (is_target) dst_plane = c->target.pixels;
    else if (!strcmp(plane, "original")) dst_plane = c->coverage.original;
    else if (!strcmp(plane, "tags")) { dst_plane = c->coverage.tags; is_color = 0; }
    else if (!strcmp(plane, "subpixels")) { dst_plane = c->coverage.subpixels; is_color = 0; }
    else { JS_FreeValue(js, abuf); return JS_ThrowTypeError(js, "Read-only or unknown plane"); }

    if (dst_plane) {
        int x0 = x < 0 ? 0 : x, y0 = y < 0 ? 0 : y;
        int x1 = x + w - 1, y1 = y + h - 1;
        if (x1 >= c->target.width) x1 = c->target.width - 1;
        if (y1 >= c->target.height) y1 = c->target.height - 1;
        if (is_target && x0 <= x1 && y0 <= y1) w_brush_dirty(c, x0, y0, x1, y1);
        for (int dy = y0; dy <= y1; dy++) {
            const uint32_t *sr = src + (size_t)(dy - y) * w + (x0 - x);
            for (int dx = x0; dx <= x1; dx++) {
                if (w_brush_clipped(c, dx, dy)) continue;
                int idx = dy * c->target.width + dx;
                uint32_t raw = sr[dx - x0];
                if (!is_target) {
                    dst_plane[idx] = is_color ? swap_rb(raw) : raw;
                } else {
                    uint32_t col = swap_rb(raw);
                    if (mode_kind == 0) {
                        uint32_t oldp = dst_plane[idx];
                        if (c->alpha_locked && (oldp >> 24) == 0u) continue;
                        dst_plane[idx] = c->alpha_locked ? ((oldp & 0xff000000u) | (col & 0xffffffu)) : col;
                    } else {
                        double a01 = ((col >> 24) & 0xffu) / 255.0;
                        uint32_t opaque_col = (col & 0xffffffu) | 0xff000000u;
                        dst_plane[idx] = apply_pixel_ext(c, idx, mode_kind == 1 ? col : opaque_col,
                                                         mode_kind == 1 ? 1.0 : a01,
                                                         mode_kind == 1 ? 0 : blend_mode,
                                                         use_cov, use_pig, 0);
                    }
                }
            }
        }
    }
    JS_FreeValue(js, abuf);
    return JS_UNDEFINED;
}

static JSValue read_map_rect_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args) {
    js_brush_t *b = JS_GetContextOpaque(js);
    w_brush_context_t *c = b->segment;
    if (!c) return JS_ThrowRangeError(js, "No active brush context");
    if (argc < 4) return JS_ThrowTypeError(js, "readMapRect(x, y, w, h[, dstUint8Array, plane])");
    int32_t x, y, w, h;
    if (JS_ToInt32(js, &x, args[0]) || JS_ToInt32(js, &y, args[1]) ||
        JS_ToInt32(js, &w, args[2]) || JS_ToInt32(js, &h, args[3])) return JS_EXCEPTION;
    if (w <= 0 || h <= 0 || w > 16384 || h > 16384) return JS_ThrowRangeError(js, "Invalid rect size");
    int64_t count = (int64_t)w * (int64_t)h;
    if (!js_charge_budget(js, b, count)) return JS_EXCEPTION;
    char plane[24];
    if (!parse_plane_name(js, argc > 5 ? args[5] : JS_UNDEFINED, "water", plane, sizeof(plane)))
        return JS_EXCEPTION;
    const uint8_t *src = !strcmp(plane, "water") ? c->water :
                         !strcmp(plane, "height") ? c->height :
                         !strcmp(plane, "mask") ? c->coverage.mask : NULL;
    int is_clip = !strcmp(plane, "clip");
    if (!is_clip && strcmp(plane, "water") && strcmp(plane, "height") && strcmp(plane, "mask"))
        return JS_ThrowTypeError(js, "Unknown map plane");
    JSValue dst_val = JS_UNDEFINED;
    int own_dst = 0;
    if (argc > 4 && !JS_IsUndefined(args[4]) && !JS_IsNull(args[4])) {
        dst_val = JS_DupValue(js, args[4]);
    } else {
        JSValue len_v = JS_NewInt64(js, count);
        dst_val = JS_NewTypedArray(js, 1, &len_v, JS_TYPED_ARRAY_UINT8);
        JS_FreeValue(js, len_v);
        if (JS_IsException(dst_val)) return dst_val;
        own_dst = 1;
    }
    JSValue abuf = JS_UNDEFINED;
    uint8_t *dst = get_typed_bytes(js, dst_val, 1, (size_t)count, &abuf);
    if (!dst) { JS_FreeValue(js, dst_val); return JS_EXCEPTION; }
    for (int row = 0; row < h; row++) {
        int sy = y + row;
        uint8_t *dr = dst + (size_t)row * w;
        if (is_clip) {
            for (int col = 0; col < w; col++) {
                int sx = x + col;
                if (w_brush_clipped(c, sx, sy)) dr[col] = 0;
                else if (c->clip_mask) dr[col] = c->clip_mask[(size_t)(sy - c->clip_y) * c->clip_width + (sx - c->clip_x)];
                else dr[col] = 1;
            }
            continue;
        }
        if (!src || sy < 0 || sy >= c->target.height) {
            memset(dr, 0, (size_t)w);
            continue;
        }
        for (int col = 0; col < w; col++) {
            int sx = x + col;
            dr[col] = (sx < 0 || sx >= c->target.width) ? 0 : src[(size_t)sy * c->target.width + sx];
        }
    }
    JS_FreeValue(js, abuf);
    if (own_dst) return dst_val;
    JS_FreeValue(js, dst_val);
    return JS_DupValue(js, args[4]);
}

static JSValue write_map_rect_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args) {
    js_brush_t *b = JS_GetContextOpaque(js);
    w_brush_context_t *c = b->segment;
    if (!c) return JS_ThrowRangeError(js, "No active brush context");
    if (argc < 5) return JS_ThrowTypeError(js, "writeMapRect(x, y, w, h, srcUint8Array[, plane])");
    int32_t x, y, w, h;
    if (JS_ToInt32(js, &x, args[0]) || JS_ToInt32(js, &y, args[1]) ||
        JS_ToInt32(js, &w, args[2]) || JS_ToInt32(js, &h, args[3])) return JS_EXCEPTION;
    if (w <= 0 || h <= 0 || w > 16384 || h > 16384) return JS_ThrowRangeError(js, "Invalid rect size");
    int64_t count = (int64_t)w * (int64_t)h;
    if (!js_charge_budget(js, b, count)) return JS_EXCEPTION;
    char plane[24];
    if (!parse_plane_name(js, argc > 5 ? args[5] : JS_UNDEFINED, "water", plane, sizeof(plane)))
        return JS_EXCEPTION;
    uint8_t *dst = !strcmp(plane, "water") ? c->water :
                   !strcmp(plane, "height") ? c->height :
                   !strcmp(plane, "mask") ? c->coverage.mask : NULL;
    if (strcmp(plane, "water") && strcmp(plane, "height") && strcmp(plane, "mask"))
        return JS_ThrowTypeError(js, "Unknown map plane");
    JSValue abuf = JS_UNDEFINED;
    const uint8_t *src = get_typed_bytes(js, args[4], 1, (size_t)count, &abuf);
    if (!src) return JS_EXCEPTION;
    if (dst) {
        int x0 = x < 0 ? 0 : x, y0 = y < 0 ? 0 : y;
        int x1 = x + w - 1, y1 = y + h - 1;
        if (x1 >= c->target.width) x1 = c->target.width - 1;
        if (y1 >= c->target.height) y1 = c->target.height - 1;
        if (x0 <= x1 && y0 <= y1 && strcmp(plane, "mask")) w_brush_dirty(c, x0, y0, x1, y1);
        for (int dy = y0; dy <= y1; dy++) {
            const uint8_t *sr = src + (size_t)(dy - y) * w + (x0 - x);
            for (int dx = x0; dx <= x1; dx++) {
                if (w_brush_clipped(c, dx, dy)) continue;
                dst[dy * c->target.width + dx] = sr[dx - x0];
            }
        }
    }
    JS_FreeValue(js, abuf);
    return JS_UNDEFINED;
}

static JSValue snapshot_to_scratch_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args) {
    js_brush_t *b = JS_GetContextOpaque(js);
    w_brush_context_t *c = b->segment;
    if (!c) return JS_ThrowRangeError(js, "No active brush context");
    if (argc < 4) return JS_ThrowTypeError(js, "snapshotToScratch(x, y, w, h)");
    int32_t x, y, w, h;
    if (JS_ToInt32(js, &x, args[0]) || JS_ToInt32(js, &y, args[1]) ||
        JS_ToInt32(js, &w, args[2]) || JS_ToInt32(js, &h, args[3])) return JS_EXCEPTION;
    if (w <= 0 || h <= 0 || w > 16384 || h > 16384) return JS_NewInt32(js, 0);
    int64_t count = (int64_t)w * (int64_t)h;
    if (!c->scratch || count > (int64_t)c->scratch_pixels) return JS_NewInt32(js, 0);
    if (!js_charge_budget(js, b, count)) return JS_EXCEPTION;
    for (int row = 0; row < h; row++) {
        int sy = y + row;
        uint32_t *dr = c->scratch + (size_t)row * w;
        if (sy < 0 || sy >= c->target.height) {
            memset(dr, 0, (size_t)w * 4);
            continue;
        }
        for (int col = 0; col < w; col++) {
            int sx = x + col;
            dr[col] = (sx < 0 || sx >= c->target.width) ? 0 : c->target.pixels[(size_t)sy * c->target.width + sx];
        }
    }
    return JS_NewInt32(js, (int32_t)count);
}

static JSValue read_scratch_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args) {
    js_brush_t *b = JS_GetContextOpaque(js);
    w_brush_context_t *c = b->segment;
    if (!c || argc < 2) return JS_ThrowTypeError(js, "readScratch(offset, countOrUint32Array)");
    int32_t offset;
    if (JS_ToInt32(js, &offset, args[0]) || offset < 0) return JS_ThrowRangeError(js, "Invalid scratch offset");
    JSValue dst_val = JS_UNDEFINED;
    int own_dst = 0;
    size_t count = 0;
    if (JS_IsNumber(args[1])) {
        int32_t n;
        if (JS_ToInt32(js, &n, args[1]) || n < 0) return JS_ThrowRangeError(js, "Invalid scratch count");
        count = (size_t)n;
        JSValue len_v = JS_NewInt64(js, (int64_t)count);
        dst_val = JS_NewTypedArray(js, 1, &len_v, JS_TYPED_ARRAY_UINT32);
        JS_FreeValue(js, len_v);
        if (JS_IsException(dst_val)) return dst_val;
        own_dst = 1;
    } else {
        dst_val = JS_DupValue(js, args[1]);
        size_t bo = 0, bl = 0, bpe = 0;
        JSValue tmp = JS_GetTypedArrayBuffer(js, dst_val, &bo, &bl, &bpe);
        if (JS_IsException(tmp) || bpe != 4) {
            if (!JS_IsException(tmp)) JS_FreeValue(js, tmp);
            JS_FreeValue(js, dst_val);
            return JS_ThrowTypeError(js, "Expected Uint32Array");
        }
        count = bl / 4;
        JS_FreeValue(js, tmp);
    }
    if (!js_charge_budget(js, b, (int64_t)count)) { JS_FreeValue(js, dst_val); return JS_EXCEPTION; }
    JSValue abuf = JS_UNDEFINED;
    uint32_t *dst = (uint32_t *)get_typed_bytes(js, dst_val, 4, count, &abuf);
    if (!dst) { JS_FreeValue(js, dst_val); return JS_EXCEPTION; }
    for (size_t i = 0; i < count; i++) {
        size_t idx = (size_t)offset + i;
        dst[i] = (c->scratch && idx < c->scratch_pixels) ? swap_rb(c->scratch[idx]) : 0;
    }
    JS_FreeValue(js, abuf);
    if (own_dst) return dst_val;
    JS_FreeValue(js, dst_val);
    return JS_DupValue(js, args[1]);
}

static JSValue write_scratch_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args) {
    js_brush_t *b = JS_GetContextOpaque(js);
    w_brush_context_t *c = b->segment;
    if (!c || argc < 2) return JS_ThrowTypeError(js, "writeScratch(offset, srcUint32Array)");
    int32_t offset;
    if (JS_ToInt32(js, &offset, args[0]) || offset < 0) return JS_ThrowRangeError(js, "Invalid scratch offset");
    size_t bo = 0, bl = 0, bpe = 0;
    JSValue tmp = JS_GetTypedArrayBuffer(js, args[1], &bo, &bl, &bpe);
    if (JS_IsException(tmp) || bpe != 4) {
        if (!JS_IsException(tmp)) JS_FreeValue(js, tmp);
        return JS_ThrowTypeError(js, "Expected Uint32Array");
    }
    size_t count = bl / 4;
    JS_FreeValue(js, tmp);
    if (!js_charge_budget(js, b, (int64_t)count)) return JS_EXCEPTION;
    JSValue abuf = JS_UNDEFINED;
    const uint32_t *src = (const uint32_t *)get_typed_bytes(js, args[1], 4, count, &abuf);
    if (!src) return JS_EXCEPTION;
    if (c->scratch) {
        for (size_t i = 0; i < count; i++) {
            size_t idx = (size_t)offset + i;
            if (idx >= c->scratch_pixels) break;
            c->scratch[idx] = swap_rb(src[i]);
        }
    }
    JS_FreeValue(js, abuf);
    return JS_UNDEFINED;
}

static JSValue clip_mask_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args) {
    js_brush_t *b = JS_GetContextOpaque(js);
    w_brush_context_t *c = b->segment;
    if (!c || --b->budget < 0) return JS_ThrowRangeError(js, "Brush budget exceeded");
    if (argc < 2) return JS_ThrowTypeError(js, "clipMask(x, y)");
    double dx, dy;
    if (JS_ToFloat64(js, &dx, args[0]) || JS_ToFloat64(js, &dy, args[1])) return JS_EXCEPTION;
    if (!isfinite(dx) || !isfinite(dy) || fabs(dx) > 1000000 || fabs(dy) > 1000000)
        return JS_ThrowRangeError(js, "Invalid coordinate");
    int x = (int)floor(dx), y = (int)floor(dy);
    if (w_brush_clipped(c, x, y)) return JS_NewInt32(js, 0);
    if (c->clip_mask) {
        return JS_NewInt32(js, c->clip_mask[(size_t)(y - c->clip_y) * c->clip_width + (x - c->clip_x)]);
    }
    return JS_NewInt32(js, 1);
}

static JSValue set_random_state_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args) {
    js_brush_t *b = JS_GetContextOpaque(js);
    w_brush_context_t *c = b->segment;
    if (!c || argc < 1) return JS_ThrowTypeError(js, "setRandomState(uint32)");
    uint32_t state;
    if (JS_ToUint32(js, &state, args[0])) return JS_EXCEPTION;
    if (b->trajectory) b->random_state = state;
    c->random_state = state;
    JS_SetPropertyStr(js, b->surface, "randomState", JS_NewUint32(js, state));
    return JS_UNDEFINED;
}

static JSValue set_trajectory_deg_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args) {
    js_brush_t *b = JS_GetContextOpaque(js);
    w_brush_context_t *c = b->segment;
    if (!c || argc < 1) return JS_ThrowTypeError(js, "setTrajectoryDeg(deg)");
    double deg;
    if (JS_ToFloat64(js, &deg, args[0])) return JS_EXCEPTION;
    if (!isfinite(deg)) return JS_ThrowRangeError(js, "Invalid trajectory angle");
    int32_t val = (int32_t)deg;
    c->trajectory_deg = val;
    JS_SetPropertyStr(js, b->surface, "trajectoryDeg", JS_NewInt32(js, val));
    return JS_UNDEFINED;
}

static void exception_text(js_brush_t *b) {
    JSValue error = JS_GetException(b->js);
    const char *message = JS_ToCString(b->js, error);
    snprintf(b->error, sizeof(b->error), "%s", message ? message : "Brush interrupted");
    JS_FreeCString(b->js, message);
    JS_FreeValue(b->js, error);
}

static void close_brush(js_brush_t *b) {
    if (b->js) {
        JS_FreeValue(b->js, b->config_obj);
        JS_FreeValue(b->js, b->material_obj);
        JS_FreeValue(b->js, b->realism_arr);
        JS_FreeValue(b->js, b->surface);
        JS_FreeValue(b->js, b->brush);
        JS_FreeValue(b->js, b->begin);
        JS_FreeValue(b->js, b->render);
        JS_FreeValue(b->js, b->render_seg);
        JS_FreeValue(b->js, b->end);
        JS_FreeContext(b->js);
    }
    if (b->rt) JS_FreeRuntime(b->rt);
    *b = (js_brush_t){0};
}

static void open_brush(js_brush_t *b, const char *code, const char *params, float spacing) {
    b->limits = g_js_limits;
    b->rt = JS_NewRuntime();
    if (!b->rt) goto oom;
    JS_SetMemoryLimit(b->rt, (size_t)b->limits.memory_limit_bytes);
    JS_SetMaxStackSize(b->rt, (size_t)b->limits.max_stack_bytes);
    b->js = JS_NewContext(b->rt);
    JSContext *js = b->js;
    if (!js) goto oom;
    b->deadline = now_seconds() + b->limits.open_timeout_ms * 0.001;
    b->budget = b->limits.pixel_budget;
    b->spacing = fminf(b->limits.max_spacing, fmaxf(b->limits.min_spacing, spacing));
    JS_SetContextOpaque(js, b);
    JS_SetInterruptHandler(b->rt, expired, b);
    if (b->trajectory) {
        JSValue global = JS_GetGlobalObject(js);
        JSValue math = JS_GetPropertyStr(js, global, "Math");
        int result = JS_IsException(math) ? -1 : JS_SetPropertyStr(js, math, "random",
            JS_NewCFunction(js, trajectory_random, "random", 0));
        JS_FreeValue(js, math);
        JS_FreeValue(js, global);
        if (result < 0) return exception_text(b);
    }
    b->brush = JS_Eval(js, code, strlen(code), "brush.js", JS_EVAL_TYPE_GLOBAL);
    if (JS_IsException(b->brush)) return exception_text(b);
    b->surface = JS_NewObject(js);
    b->config_obj = JS_NewObject(js);
    b->material_obj = JS_NewObject(js);
    b->realism_arr = JS_NewArray(js);
    const char *names[] = {"setPixel", "blendPixel", "fillCircle", "strokeLine", "getPixel", "water", "heightMap", "tip", "texture", "random", "contact", "dualTip"};
    for (int i = 0; i <= DUAL; ++i)
        JS_SetPropertyStr(js, b->surface, names[i], JS_NewCFunctionMagic(js, surface_op, names[i], 0, JS_CFUNC_generic_magic, i));
    const char *cov_names[] = {"coverageTag", "coverageOriginal", "coverageMask", "coverageSubpixel"};
    for (int i = 0; i <= COV_SUBPIXEL; ++i)
        JS_SetPropertyStr(js, b->surface, cov_names[i], JS_NewCFunctionMagic(js, coverage_op, cov_names[i], 0, JS_CFUNC_generic_magic, i));
    JS_SetPropertyStr(js, b->surface, "blendDab", JS_NewCFunction(js, blend_dab_op, "blendDab", 7));
    JS_SetPropertyStr(js, b->surface, "mixCoverage", JS_NewCFunction(js, mix_coverage_op, "mixCoverage", 3));
    JS_SetPropertyStr(js, b->surface, "applyDabBlend", JS_NewCFunction(js, apply_dab_blend_op, "applyDabBlend", 3));
    JS_SetPropertyStr(js, b->surface, "pigmentMix", JS_NewCFunction(js, pigment_mix_op, "pigmentMix", 3));
    JS_SetPropertyStr(js, b->surface, "realismNoise", JS_NewCFunction(js, realism_noise_op, "realismNoise", 3));
    JS_SetPropertyStr(js, b->surface, "realismPressure", JS_NewCFunction(js, realism_pressure_op, "realismPressure", 2));
    JS_SetPropertyStr(js, b->surface, "realismCoverage", JS_NewCFunction(js, realism_coverage_op, "realismCoverage", 7));
    JS_SetPropertyStr(js, b->surface, "setMaterialState", JS_NewCFunction(js, set_material_state_op, "setMaterialState", 1));
    JS_SetPropertyStr(js, b->surface, "readRect", JS_NewCFunction(js, read_rect_op, "readRect", 6));
    JS_SetPropertyStr(js, b->surface, "writeRect", JS_NewCFunction(js, write_rect_op, "writeRect", 9));
    JS_SetPropertyStr(js, b->surface, "readMapRect", JS_NewCFunction(js, read_map_rect_op, "readMapRect", 6));
    JS_SetPropertyStr(js, b->surface, "writeMapRect", JS_NewCFunction(js, write_map_rect_op, "writeMapRect", 6));
    JS_SetPropertyStr(js, b->surface, "snapshotToScratch", JS_NewCFunction(js, snapshot_to_scratch_op, "snapshotToScratch", 4));
    JS_SetPropertyStr(js, b->surface, "readScratch", JS_NewCFunction(js, read_scratch_op, "readScratch", 2));
    JS_SetPropertyStr(js, b->surface, "writeScratch", JS_NewCFunction(js, write_scratch_op, "writeScratch", 2));
    JS_SetPropertyStr(js, b->surface, "clipMask", JS_NewCFunction(js, clip_mask_op, "clipMask", 2));
    JS_SetPropertyStr(js, b->surface, "setRandomState", JS_NewCFunction(js, set_random_state_op, "setRandomState", 1));
    JS_SetPropertyStr(js, b->surface, "setTrajectoryDeg", JS_NewCFunction(js, set_trajectory_deg_op, "setTrajectoryDeg", 1));
    JS_SetPropertyStr(js, b->surface, "config", JS_DupValue(js, b->config_obj));
    JS_SetPropertyStr(js, b->surface, "materialState", JS_DupValue(js, b->material_obj));
    JS_SetPropertyStr(js, b->surface, "realism", JS_DupValue(js, b->realism_arr));
    JSValue values = JS_ParseJSON(js, params, strlen(params), "parameters.json");
    if (JS_IsException(values)) return exception_text(b);
    JS_SetPropertyStr(js, b->surface, "params", values);
    b->begin = JS_GetPropertyStr(js, b->brush, "strokeBegin");
    b->end = JS_GetPropertyStr(js, b->brush, "strokeEnd");
    b->render = JS_GetPropertyStr(js, b->brush, "renderDab");
    b->render_seg = JS_GetPropertyStr(js, b->brush, "renderSegment");
    if (!JS_IsFunction(js, b->render) && !JS_IsFunction(js, b->render_seg))
        snprintf(b->error, sizeof(b->error), "renderDab ou renderSegment ausente");
    return;
oom:
    snprintf(b->error, sizeof(b->error), "Sem memoria para o pincel");
}

static void sync_config_obj(JSContext *js, JSValue obj, const w_brush_config_t *cfg) {
    if (!cfg) return;
#define CFG_I(name, field) JS_SetPropertyStr(js, obj, name, JS_NewInt32(js, cfg->field))
    CFG_I("type", type);
    CFG_I("shape", shape);
    CFG_I("size", size);
    CFG_I("opacity", opacity);
    CFG_I("hardness", hardness);
    CFG_I("flow", flow);
    CFG_I("spacing", spacing);
    CFG_I("angle", angle);
    CFG_I("roundness", roundness);
    CFG_I("scatter", scatter);
    CFG_I("smudgeStrength", smudge_strength);
    CFG_I("wetness", wetness);
    CFG_I("grain", grain);
    CFG_I("tolerance", tolerance);
    CFG_I("texMode", tex_mode);
    CFG_I("texAngle", tex_angle);
    CFG_I("texScale", tex_scale);
    CFG_I("smooth", smooth);
    CFG_I("midpoint", midpoint);
    CFG_I("texContrast", tex_contrast);
    CFG_I("autoRotate", auto_rotate);
    CFG_I("velocity", velocity);
    CFG_I("taperIn", taper_in);
    CFG_I("taperOut", taper_out);
    CFG_I("fade", fade);
    CFG_I("sizeJitter", size_jitter);
    CFG_I("angleJitter", angle_jitter);
    CFG_I("opacityJitter", opacity_jitter);
    CFG_I("colorJitter", color_jitter);
    CFG_I("dabBlend", dab_blend);
    CFG_I("subpixel", subpixel);
    CFG_I("depletion", depletion);
    CFG_I("colorPickup", color_pickup);
    CFG_I("dualShape", dual_shape);
    CFG_I("dualSize", dual_size);
    CFG_I("dualSpacing", dual_spacing);
    CFG_I("symmetry", symmetry);
    CFG_I("pressureSize", pressure_size);
    CFG_I("pressureFlow", pressure_flow);
    CFG_I("tiltAngle", tilt_angle);
    CFG_I("buildup", buildup);
    CFG_I("water", water);
    CFG_I("bleed", bleed);
    CFG_I("granulation", granulation);
    CFG_I("fringe", fringe);
    CFG_I("pigmentMode", pigment_mode);
    CFG_I("impasto", impasto);
    CFG_I("dryingRate", drying_rate);
    CFG_I("texScaleWithSize", tex_scale_with_size);
#undef CFG_I
}

static void sync_material_obj(JSContext *js, JSValue obj, const w_realism_state_t *m) {
    if (!m) return;
    JS_SetPropertyStr(js, obj, "lastX", JS_NewFloat64(js, m->last_x));
    JS_SetPropertyStr(js, obj, "lastY", JS_NewFloat64(js, m->last_y));
    JS_SetPropertyStr(js, obj, "distance", JS_NewFloat64(js, m->distance));
    JS_SetPropertyStr(js, obj, "contact", JS_NewFloat64(js, m->contact));
    JS_SetPropertyStr(js, obj, "bendX", JS_NewFloat64(js, m->bend_x));
    JS_SetPropertyStr(js, obj, "bendY", JS_NewFloat64(js, m->bend_y));
    JS_SetPropertyStr(js, obj, "wear", JS_NewFloat64(js, m->wear));
    JS_SetPropertyStr(js, obj, "tangentX", JS_NewFloat64(js, m->tangent_x));
    JS_SetPropertyStr(js, obj, "tangentY", JS_NewFloat64(js, m->tangent_y));
    JS_SetPropertyStr(js, obj, "seed", JS_NewUint32(js, m->seed));
    JS_SetPropertyStr(js, obj, "started", JS_NewBool(js, m->started != 0));
}

static int sync_surface_fields(js_brush_t *b, float tx, float ty, int copy) {
    JSContext *js = b->js;
    w_brush_context_t *c = b->segment;
    JSValue s = b->surface;
#define FIELD(name, v) if (JS_SetPropertyStr(js, s, name, JS_NewFloat64(js, v)) < 0) { exception_text(b); return 0; }
    FIELD("width", c->target.width);
    FIELD("height", c->target.height);
    FIELD("previousX", c->previous_x);
    FIELD("previousY", c->previous_y);
    FIELD("tiltX", tx);
    FIELD("tiltY", ty);
    FIELD("distance", c->distance);
    FIELD("elapsed", c->elapsed);
    FIELD("dt", c->dt);
    FIELD("surfaceId", c->surface);
    FIELD("copy", copy);
    FIELD("tipWidth", c->tip.width);
    FIELD("tipHeight", c->tip.height);
    FIELD("dualTipWidth", c->dual_tip.width);
    FIELD("dualTipHeight", c->dual_tip.height);
    FIELD("textureWidth", c->texture.width);
    FIELD("textureHeight", c->texture.height);
    FIELD("clipX", c->clip_x);
    FIELD("clipY", c->clip_y);
    FIELD("clipWidth", c->clip_width);
    FIELD("clipHeight", c->clip_height);
    FIELD("eraser", c->eraser);
    FIELD("alphaLocked", c->alpha_locked);
    FIELD("pressureMilli", c->pressure_milli);
    FIELD("trajectoryDeg", c->trajectory_deg);
    FIELD("directionDeg", c->direction_deg);
    FIELD("speed", c->speed);
    FIELD("phase", c->phase);
    FIELD("coverageGeneration", c->coverage.generation);
    FIELD("scratchPixels", c->scratch_pixels);
    FIELD("budgetRemaining", b->budget);
    FIELD("minStepPx", b->limits.min_step_px);
    FIELD("minSpacing", b->limits.min_spacing);
    FIELD("maxSpacing", b->limits.max_spacing);
#undef FIELD
    JS_SetPropertyStr(js, s, "hasClipMask", JS_NewBool(js, c->clip_mask != NULL));
    JS_SetPropertyStr(js, s, "randomState", JS_NewUint32(js, b->trajectory ? b->random_state : c->random_state));
    JS_SetPropertyStr(js, s, "realismEnabled", JS_NewBool(js, c->realism_enabled != 0));
    JS_SetPropertyStr(js, s, "realismCoverageEnabled", JS_NewBool(js, c->realism_coverage_enabled != 0));
    sync_config_obj(js, b->config_obj, c->config);
    sync_material_obj(js, b->material_obj, c->material_state);
    if (c->realism) {
        for (uint32_t i = 0; i < 20; i++)
            JS_SetPropertyUint32(js, b->realism_arr, i, JS_NewInt32(js, c->realism[i]));
    }
    return 1;
}

static void invoke(js_brush_t *b, JSValue fn, float x, float y, float angle, float tx, float ty, int copy) {
    JSContext *js = b->js;
    if (!JS_IsFunction(js, fn) || b->error[0]) return;
    w_brush_context_t *c = b->segment;
    if (!sync_surface_fields(b, tx, ty, copy)) return;
    JSValue args[] = {b->surface, JS_NewFloat64(js, x), JS_NewFloat64(js, y), JS_NewFloat64(js, c->config->size*.5),
        JS_NewFloat64(js, c->pressure), JS_NewFloat64(js, angle), JS_NewFloat64(js, c->speed),
        JS_NewUint32(js, c->color), JS_NewBool(js, c->eraser)};
    JSValue result = JS_Call(js, fn, b->brush, 9, args);
    if (JS_IsException(result)) exception_text(b);
    JS_FreeValue(js, result);
}

static void invoke_segment(js_brush_t *b, JSValue fn, float px, float py, float x, float y,
                           float angle, float tx, float ty, int copy) {
    JSContext *js = b->js;
    if (!JS_IsFunction(js, fn) || b->error[0]) return;
    w_brush_context_t *c = b->segment;
    if (!sync_surface_fields(b, tx, ty, copy)) return;
    JSValue args[] = {b->surface, JS_NewFloat64(js, px), JS_NewFloat64(js, py),
        JS_NewFloat64(js, x), JS_NewFloat64(js, y), JS_NewFloat64(js, c->config->size*.5),
        JS_NewFloat64(js, c->pressure), JS_NewFloat64(js, angle), JS_NewFloat64(js, c->speed),
        JS_NewUint32(js, c->color), JS_NewBool(js, c->eraser)};
    JSValue result = JS_Call(js, fn, b->brush, 11, args);
    if (JS_IsException(result)) exception_text(b);
    JS_FreeValue(js, result);
}

static void stamp(js_brush_t *b, float x, float y) {
    w_brush_context_t *c = b->segment;
    int mode = c->config->symmetry;
    float ax = (c->target.width-1)*.5f, ay = (c->target.height-1)*.5f;
    for (int i = 0; i < (mode == 4 ? 8 : 4); ++i) {
        if (mode != 4 && (mode & i) != i) continue;
        float a = mode == 4 ? i * .7853981634f : 0;
        float co = cosf(a), si = sinf(a);
        float mx = mode != 4 && (i & 1) ? -1 : 1, my = mode != 4 && (i & 2) ? -1 : 1;
        float angle = mode == 4 ? c->direction_deg + i*45 : (mx < 0 ? 180 : 0) + mx*my*c->direction_deg;
        invoke(b, b->render, ax + mx*(x-ax)*co - (y-ay)*si, ay + (x-ax)*si + my*(y-ay)*co,
            angle, mx*c->tilt_x*co - c->tilt_y*si, c->tilt_x*si + my*c->tilt_y*co, i);
    }
}

static void render_segment(js_brush_t *b, w_brush_context_t *c) {
    JS_UpdateStackTop(b->rt);
    b->segment = c;
    b->budget = b->limits.pixel_budget;
    b->deadline = now_seconds() + b->limits.segment_timeout_ms * 0.001;
    if (JS_IsFunction(b->js, b->render_seg)) {
        if (!c->phase) {
            b->carry = 0;
            invoke(b, b->begin, c->x, c->y, 0, c->tilt_x, c->tilt_y, 0);
        }
        invoke_segment(b, b->render_seg, c->previous_x, c->previous_y, c->x, c->y,
                       c->direction_deg, c->tilt_x, c->tilt_y, 0);
        if (c->phase == 2) invoke(b, b->end, c->x, c->y, c->direction_deg, c->tilt_x, c->tilt_y, 0);
        b->segment = NULL;
        return;
    }
    if (!c->phase) {
        b->carry = 0;
        invoke(b, b->begin, c->x, c->y, 0, c->tilt_x, c->tilt_y, 0);
        stamp(b, c->x, c->y);
    } else {
        float dx = c->x - c->previous_x, dy = c->y - c->previous_y;
        float length = hypotf(dx, dy);
        float step = fmaxf(b->limits.min_step_px, c->config->size * b->spacing);
        float d = step - fmodf(b->carry, step);
        for (; length > 0.0f && d <= length && !b->error[0]; d += step) {
            if (expired(b->rt, b)) { snprintf(b->error, sizeof(b->error), "Brush interrupted"); break; }
            stamp(b, c->previous_x + dx*d/length, c->previous_y + dy*d/length);
        }
        b->carry = length - (d-step);
        if (c->phase == 2) invoke(b, b->end, c->x, c->y, c->direction_deg, c->tilt_x, c->tilt_y, 0);
    }
    b->segment = NULL;
}

static void render_live(w_brush_context_t *c) { render_segment(&live, c); }

static int set_param(js_brush_t *b, const char *name, int value) {
    if (!b->js || b->error[0]) return 0;
    if (!name) {
        b->spacing = fminf(b->limits.max_spacing, fmaxf(b->limits.min_spacing, value * .01f));
        return 1;
    }
    JS_UpdateStackTop(b->rt);
    b->deadline = now_seconds() + b->limits.param_timeout_ms * 0.001;
    b->budget = b->limits.pixel_budget;
    JSValue params = JS_GetPropertyStr(b->js, b->surface, "params");
    if (JS_IsException(params) || JS_SetPropertyStr(b->js, params, name, JS_NewInt32(b->js, value)) < 0)
        exception_text(b);
    JS_FreeValue(b->js, params);
    return !b->error[0];
}

typedef struct trajectory_parameter {
    char *name;
    int value;
    struct trajectory_parameter *next;
} trajectory_parameter_t;

typedef struct {
    js_brush_t vm;
    char *source, *params;
    float spacing;
    uint32_t seed, contours;
    trajectory_parameter_t *overrides;
} trajectory_brush_t;

static char *copy_text(const char *text) {
    size_t bytes = strlen(text) + 1;
    char *copy = malloc(bytes);
    if (copy) memcpy(copy, text, bytes);
    return copy;
}

static void open_trajectory_vm(trajectory_brush_t *g) {
    g->vm.trajectory = 1;
    g->vm.random_state = g->seed + g->contours;
    open_brush(&g->vm, g->source, g->params, g->spacing);
    for (trajectory_parameter_t *p = g->overrides; p && !g->vm.error[0]; p = p->next)
        set_param(&g->vm, p->name, p->value);
}

void *esenho_js_trajectory_open(const char *source, const char *params, float spacing, uint32_t seed) {
    trajectory_brush_t *g = calloc(1, sizeof(*g));
    if (!g) return NULL;
    g->spacing = spacing;
    g->seed = seed;
    size_t max_src = (size_t)g_js_limits.max_source_bytes;
    if (!source || !params || strlen(source) > max_src || strlen(params) > max_src)
        snprintf(g->vm.error, sizeof(g->vm.error), "Limite de %zu bytes excedido", max_src);
    else {
        g->source = copy_text(source);
        g->params = copy_text(params);
        if (!g->source || !g->params)
            snprintf(g->vm.error, sizeof(g->vm.error), "Sem memoria para o pincel");
        else open_trajectory_vm(g);
    }
    return g;
}

int esenho_js_trajectory_set_param(void *handle, const char *name, int value) {
    trajectory_brush_t *g = handle;
    if (!g || !g->vm.js || g->vm.error[0]) return 0;
    if (!name) g->spacing = fminf(g->vm.limits.max_spacing, fmaxf(g->vm.limits.min_spacing, value * .01f));
    else {
        trajectory_parameter_t *p = g->overrides;
        while (p && strcmp(p->name, name)) p = p->next;
        if (!p) {
            p = calloc(1, sizeof(*p));
            if (p) p->name = copy_text(name);
            if (!p || !p->name) {
                free(p);
                snprintf(g->vm.error, sizeof(g->vm.error), "Sem memoria para o parametro");
                return 0;
            }
            p->next = g->overrides;
            g->overrides = p;
        }
        p->value = value;
    }
    return set_param(&g->vm, name, value);
}

int esenho_js_trajectory_render(void *handle, w_brush_context_t *context) {
    trajectory_brush_t *g = handle;
    if (!g || !g->vm.js || g->vm.error[0]) return 0;
    if (!context->phase) {
        if (g->contours) {
            close_brush(&g->vm);
            open_trajectory_vm(g);
            if (g->vm.error[0]) return 0;
        }
        g->contours++;
    }
    render_segment(&g->vm, context);
    return !g->vm.error[0];
}

const char *esenho_js_trajectory_error(void *handle) {
    trajectory_brush_t *g = handle;
    return g ? g->vm.error : "Sem memoria para o pincel";
}

void esenho_js_trajectory_close(void *handle) {
    trajectory_brush_t *g = handle;
    if (!g) return;
    close_brush(&g->vm);
    while (g->overrides) {
        trajectory_parameter_t *p = g->overrides;
        g->overrides = p->next;
        free(p->name);
        free(p);
    }
    free(g->source);
    free(g->params);
    free(g);
}

static jbyteArray error_bytes(JNIEnv *env, const char *error) {
    if (!*error) return NULL;
    jsize n = strlen(error);
    jbyteArray out = (*env)->NewByteArray(env, n);
    if (out) (*env)->SetByteArrayRegion(env, out, 0, n, (const jbyte *)error);
    return out;
}

static char *source_bytes(JNIEnv *env, jbyteArray input) {
    jsize n = (*env)->GetArrayLength(env, input);
    if (n > g_js_limits.max_source_bytes) return NULL;
    char *s = calloc(n+1, 1);
    if (s) (*env)->GetByteArrayRegion(env, input, 0, n, (jbyte *)s);
    return s;
}

char *esenho_js_utf8(JNIEnv *env, jstring input) {
    if (!input) return NULL;
    jclass type = (*env)->GetObjectClass(env, input);
    if (!type) return NULL;
    jmethodID encode = (*env)->GetMethodID(env, type, "getBytes", "(Ljava/lang/String;)[B");
    jstring charset = encode ? (*env)->NewStringUTF(env, "UTF-8") : NULL;
    jbyteArray bytes = charset ? (*env)->CallObjectMethod(env, input, encode, charset) : NULL;
    char *result = bytes && !(*env)->ExceptionCheck(env) ? source_bytes(env, bytes) : NULL;
    if (bytes) (*env)->DeleteLocalRef(env, bytes);
    if (charset) (*env)->DeleteLocalRef(env, charset);
    (*env)->DeleteLocalRef(env, type);
    return result;
}

static void start(JNIEnv *env, js_brush_t *b, jbyteArray code, jbyteArray params, float spacing) {
    char *source = source_bytes(env, code), *values = source_bytes(env, params);
    if (source && values) open_brush(b, source, values, spacing);
    else snprintf(b->error, sizeof(b->error), "Limite de 256 KiB excedido");
    free(source);
    free(values);
}

JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeJsBrushBegin(
        JNIEnv *env, jobject self, jbyteArray code, jbyteArray params, jfloat spacing) {
    close_brush(&live);
    start(env, &live, code, params, spacing);
    jbyteArray result = error_bytes(env, live.error);
    if (live.error[0]) close_brush(&live);
    return result;
}

JNIEXPORT void JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeJsBrushCancel(JNIEnv *env, jobject self) {
    close_brush(&live);
}

/* A response curve changes only the current stroke's copy of surface.params. */
JNIEXPORT void JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeJsBrushSetParam(
        JNIEnv *env, jobject self, jstring name, jint value) {
    if (!name) {
        set_param(&live, NULL, value);
        return;
    }
    char *key = esenho_js_utf8(env, name);
    if (!key) return;
    set_param(&live, key, value);
    free(key);
}

JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeJsBrushSegment(
        JNIEnv *env, jobject self, jint phase, jfloat x, jfloat y, jfloat pressure, jint tx, jint ty, jint color, jboolean erase) {
    if (!live.js) return NULL;
    double now = now_seconds();
    uint32_t c = (uint32_t)color;
    uint32_t native_color = (c & 0xFF00FF00u) | ((c & 0x00FF0000u) >> 16) | ((c & 0x000000FFu) << 16);
    w_brush_set_tool_color_override(1, native_color);
    w_brush_dispatch_segment(render_live, phase, x, y, live.x, live.y, color, erase,
        (int)(pressure*1000+.5f), tx, ty, now - live.last_time);
    w_brush_set_tool_color_override(0, 0);
    live.x = x;
    live.y = y;
    live.last_time = now;
    jbyteArray result = error_bytes(env, live.error);
    if (phase == 2 || live.error[0]) close_brush(&live);
    return result;
}

JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeJsBrushPreview(
        JNIEnv *env, jobject self, jbyteArray code, jbyteArray params, jintArray output) {
    enum { W = 200, H = 140, N = W*H };
    js_brush_t b = {0};
    if ((*env)->GetArrayLength(env, output) != N) return error_bytes(env, "Invalid preview");
    start(env, &b, code, params, .12f);
    uint32_t *pixels = calloc(N, 6);
    if (!pixels) snprintf(b.error, sizeof(b.error), "Sem memoria para a previa");
    if (!b.error[0] && pixels) {
        w_brush_config_t config = {.size = 70, .opacity = 100, .flow = 100};
        w_brush_context_t c = {.x = 100, .y = 70, .pressure = .85f, .config = &config, .color = 0xffffd166,
            .target = {pixels, W, H}, .clip_width = W, .clip_height = H, .water = (uint8_t *)(pixels+N),
            .height = (uint8_t *)(pixels+N)+N};
        render_segment(&b, &c);
        c.phase = 2;
        c.previous_x = c.x;
        c.previous_y = c.y;
        if (!b.error[0]) render_segment(&b, &c);
        for (int i = 0; i < N; i++) pixels[i] = swap_rb(pixels[i]);
        (*env)->SetIntArrayRegion(env, output, 0, N, (const jint *)pixels);
    }
    free(pixels);
    jbyteArray result = error_bytes(env, b.error);
    close_brush(&b);
    return result;
}
