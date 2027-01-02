#include "quadro_viewport_filter.h"
#include <jni.h>
#include <android/bitmap.h>
#include <android/log.h>
#include <string.h>
#include <stdlib.h>
#include <stdio.h>
#include <math.h>
#include <time.h>
#include "quadro.h"
#include "quadro_brush_context.h"
#include "quadro_brush_coverage.h"
#include "quadro_brush_realism.h"
#include "esenho_surface.h"
#include "esenho_plugins_registry.h"
#include "esenho_js_brush.h"
#include "esenho_wasm_plugin.h"
#include "esenho_stroke_recorder.h"

static void stroke_record_param(const native_brush_t *, int, int);
static void stroke_record_begin(int, float, float, float, float, int, int, int, int, int);
static void stroke_record_end(int);
static void stroke_record_cancel(void);
static int64_t stroke_clock_ns(void);

#define TAG "EsenhoNative"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

static const native_brush_t *g_current_brush = NULL;

// Quadro C exports
extern void w_init(uint32_t width, uint32_t height);
extern void w_resize(uint32_t width, uint32_t height);
extern void w_brush_stroke_ext_f(int32_t state, float x0, float y0, float x1, float y1, uint32_t color, int32_t eraser, int32_t pressure, int32_t tilt_x, int32_t tilt_y);
extern void w_brush_set_param(int32_t param_id, int32_t val);
extern void w_brush_set_type(int32_t type);
extern void w_brush_set_shape(int32_t shape);
extern void w_brush_reset(void);
extern uint32_t* w_render(void);
extern int32_t get_width(void);
extern int32_t get_height(void);
extern uint32_t* w_layer_get_pixels(int32_t layer_idx);
extern int32_t w_layer_get_width(int32_t layer_idx);
extern int32_t w_layer_get_height(int32_t layer_idx);
extern int32_t w_texture_create(int32_t width, int32_t height);
extern uint32_t* w_texture_get_pixels(int32_t tex_id);
extern uint8_t w_layer_get_visible(int32_t layer_idx);
extern uint8_t w_layer_get_opacity(int32_t layer_idx);

static int g_pressure_min = 0, g_pressure_max = 100;
static int g_pressure_curve = 0;
static float g_pressure_gamma = 1.0f;
static float g_procedural_spacing = -1.0f;
static float g_procedural_opacity = 1.0f;
static float g_procedural_flow = 1.0f;
static uint32_t *g_procedural_before = NULL;
static size_t g_procedural_before_capacity = 0;
static int g_procedural_symmetry = 0;
static int g_procedural_last_pressure = 1000;
static int64_t g_procedural_last_ns = 0;
static int g_brush_accept_pressure = 1;
static int g_brush_accept_tilt = 1;
static int g_brush_accept_angle = 1;
static int g_brush_accept_speed = 1;
static int g_brush_uses_height;
static int g_brush_uses_surface;
static int g_brush_preview_ink;
static int g_brush_revisits_stroke;

JNIEXPORT void JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeSetSurface(JNIEnv *env, jobject thiz, jint surface) {
    esenho_surface = surface >= ORIGINAL && surface <= WOOD ? surface : ORIGINAL;
}

JNIEXPORT void JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeBrushSetPressureMap(JNIEnv *env, jobject thiz, jint min, jint max, jint curve, jfloat gamma) {
    g_pressure_min = min < 0 ? 0 : (min > 99 ? 99 : min);
    g_pressure_max = max < g_pressure_min + 1 ? g_pressure_min + 1 : (max > 100 ? 100 : max);
    g_pressure_curve = curve < 0 ? 0 : (curve > 4 ? 0 : curve);
    g_pressure_gamma = gamma < 0.05f ? 0.05f : (gamma > 8.0f ? 8.0f : gamma);
}
JNIEXPORT void JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeBrushSetProceduralSpacing(JNIEnv *env, jobject thiz, jfloat spacing) {
    g_procedural_spacing = spacing < 0.0f ? -1.0f : fminf(1.0f, fmaxf(0.02f, spacing));
}
JNIEXPORT void JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeBrushSetProceduralOpacity(JNIEnv *env, jobject thiz, jfloat opacity) {
    g_procedural_opacity = fminf(1.0f, fmaxf(0.0f, opacity));
}
JNIEXPORT void JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeBrushSetSymmetry(JNIEnv *env, jobject thiz, jint mode) {
    g_procedural_symmetry = mode < 0 || mode > 4 ? 0 : mode;
}

static int mapped_pressure(int pressure) {
    float p = (float)pressure / 1000.0f;
    float lo = (float)g_pressure_min / 100.0f, hi = (float)g_pressure_max / 100.0f;
    if (p < lo) p = 0.0f; else if (p > hi) p = 1.0f; else p = (p - lo) / (hi - lo);
    if (g_pressure_curve == 1) p = powf(p, 0.6f);
    else if (g_pressure_curve == 2) p = powf(p, 1.8f);
    else if (g_pressure_curve == 3) p = p * p * (3.0f - 2.0f * p);
    else if (g_pressure_curve == 4) p = powf(p, g_pressure_gamma);
    return (int)(fminf(1.0f, fmaxf(0.0f, p)) * 1000.0f + 0.5f);
}

static int brush_accepts(const native_brush_t *brush, const char *input) {
    if (!brush || !brush->get_info) return 1;
    const char *info = brush->get_info();
    const char *inputs = info ? strstr(info, "\"inputs\"") : NULL;
    if (!inputs) return 1;
    const char *open = strchr(inputs, '['), *close = open ? strchr(open, ']') : NULL;
    if (!open || !close) return 1;
    char token[40]; snprintf(token, sizeof(token), "\"%s\"", input);
    const char *found = strstr(open, token);
    return found && found < close;
}
static int procedural_accepts(const char *input) { return brush_accepts(g_current_brush, input); }

/* Conservative box around every pixel a procedural dab can touch. Kernels may
 * reach well past the nominal radius (curtains, trails, tentacles), so allow a
 * fixed margin in addition to the radius. Symmetry transforms are applied to
 * the whole box, not to each dab, to keep this O(1) per pointer event. */
static void procedural_reach_box(float x0, float y0, float x1, float y1, float reach,
    int cw, int ch, int *out_x0, int *out_y0, int *out_x1, int *out_y1) {
    float bx0 = fminf(x0, x1) - reach, bx1 = fmaxf(x0, x1) + reach;
    float by0 = fminf(y0, y1) - reach, by1 = fmaxf(y0, y1) + reach;
    float min_x = bx0, min_y = by0, max_x = bx1, max_y = by1;

    if (g_procedural_symmetry == 1 || g_procedural_symmetry == 3) {
        float mx0 = (float)(cw - 1) - bx1, mx1 = (float)(cw - 1) - bx0;
        if (mx0 < min_x) min_x = mx0;
        if (mx1 > max_x) max_x = mx1;
    }
    if (g_procedural_symmetry == 2 || g_procedural_symmetry == 3) {
        float my0 = (float)(ch - 1) - by1, my1 = (float)(ch - 1) - by0;
        if (my0 < min_y) min_y = my0;
        if (my1 > max_y) max_y = my1;
    }
    if (g_procedural_symmetry == 4) {
        float cx = ((float)cw - 1) * 0.5f, cy = ((float)ch - 1) * 0.5f;
        float corners[4][2] = {{bx0, by0}, {bx1, by0}, {bx0, by1}, {bx1, by1}};
        for (int i = 0; i < 8; ++i) {
            float a = (float)i * 0.7853981634f, ca = cosf(a), sa = sinf(a);
            for (int k = 0; k < 4; ++k) {
                float dx = corners[k][0] - cx, dy = corners[k][1] - cy;
                float rx = cx + dx * ca - dy * sa, ry = cy + dx * sa + dy * ca;
                if (rx < min_x) min_x = rx;
                if (rx > max_x) max_x = rx;
                if (ry < min_y) min_y = ry;
                if (ry > max_y) max_y = ry;
            }
        }
    }

    int x0i = (int)floorf(min_x) - 1, y0i = (int)floorf(min_y) - 1;
    int x1i = (int)ceilf(max_x) + 1, y1i = (int)ceilf(max_y) + 1;
    if (x0i < 0) x0i = 0;
    if (y0i < 0) y0i = 0;
    if (x1i >= cw) x1i = cw - 1;
    if (y1i >= ch) y1i = ch - 1;
    *out_x0 = x0i; *out_y0 = y0i; *out_x1 = x1i; *out_y1 = y1i;
}

static int procedural_capture_region(uint32_t *pixels, int cw,
    int x0, int y0, int x1, int y1) {
    if (x1 < x0 || y1 < y0) return 1;
    int rw = x1 - x0 + 1, rh = y1 - y0 + 1;
    size_t need = (size_t)rw * (size_t)rh;
    if (need > g_procedural_before_capacity) {
        uint32_t *buffer = realloc(g_procedural_before, need * sizeof(uint32_t));
        if (!buffer) return 0;
        g_procedural_before = buffer;
        g_procedural_before_capacity = need;
    }
    for (int y = 0; y < rh; ++y) {
        memcpy(g_procedural_before + (size_t)y * rw,
            pixels + (size_t)(y0 + y) * cw + x0, (size_t)rw * sizeof(uint32_t));
    }
    return 1;
}

static void procedural_apply_region(uint32_t *pixels, int cw,
    int x0, int y0, int x1, int y1, uint32_t coverage, int textured) {
    int rw = x1 - x0 + 1;
    size_t row_bytes = (size_t)rw * sizeof(uint32_t);
    for (int y = y0; y <= y1; ++y) {
        uint32_t *row = pixels + (size_t)y * cw + x0;
        const uint32_t *before = g_procedural_before + (size_t)(y - y0) * rw;
        /* Most rows in a large capture box are untouched; memcmp skips them
         * with vectorized compares instead of a per-pixel branch. */
        if (memcmp(row, before, row_bytes) == 0) continue;
        if (!textured) {
            w_brush_apply_coverage(row, before, (size_t)rw, coverage);
        } else {
            for (int offset = 0; offset < rw; ++offset) {
                if (row[offset] == before[offset]) continue;
                uint32_t contact = (uint32_t)(coverage * surface_contact(x0 + offset, y) + 0.5f);
                row[offset] = w_brush_mix_coverage(before[offset], row[offset], contact);
            }
        }
    }
}

/* Brush metadata is immutable for the life of a selection. Parse its JSON
 * once here instead of once per dab (eight times per dab under radial symmetry). */
static int brush_flag_true(const native_brush_t *brush, const char *flag) {
    if (!brush || !brush->get_info) return 0;
    const char *info = brush->get_info();
    if (!info) return 0;
    char key[48];
    snprintf(key, sizeof(key), "\"%s\"", flag);
    const char *p = strstr(info, key);
    if (!p) return 0;
    p = strchr(p + strlen(key), ':');
    if (!p) return 0;
    p++;
    while (*p == ' ' || *p == '\t' || *p == '\n' || *p == '\r') p++;
    return strncmp(p, "true", 4) == 0;
}

static void refresh_procedural_inputs(void) {
    g_brush_accept_pressure = procedural_accepts("pressure");
    g_brush_accept_tilt = procedural_accepts("tilt");
    g_brush_accept_angle = procedural_accepts("angle");
    g_brush_accept_speed = procedural_accepts("speed");
    g_brush_uses_height = g_current_brush && g_current_brush->set_context && procedural_accepts("heightMap");
    g_brush_uses_surface = g_current_brush && g_current_brush->set_context && procedural_accepts("surface");
    g_brush_preview_ink = brush_flag_true(g_current_brush, "previewInk");
    // Hyphae keep growing from previous dabs after the pointer moves away.
    g_brush_revisits_stroke = g_current_brush && !strcmp(g_current_brush->id, "mycelium_hyphae");
}

static void render_procedural_tool_dab(uint32_t *pixels, int cw, int ch,
    float x, float y, float move_dx, float move_dy, float radius,
    float pressure, float angle, float speed, uint32_t color,
    float tilt_x, float tilt_y, float reach, uint32_t coverage, int textured) {
    uint8_t *relief = g_brush_uses_height ? w_get_height_map() : NULL;
    float coverage_f = g_procedural_opacity * g_procedural_flow;
    int copies = (g_procedural_symmetry == 4) ? 8 : 4;
    for (int copy = 0; copy < copies; ++copy) {
        float mx = x, my = y, mdx = move_dx, mdy = move_dy, dir = angle;
        float tx = tilt_x, ty = tilt_y;
        if (g_procedural_symmetry == 4) {
            if (copy > 0) {
                float cx = ((float)cw - 1.0f) * 0.5f, cy = ((float)ch - 1.0f) * 0.5f;
                float a = (float)copy * 0.7853981634f, ca = cosf(a), sa = sinf(a);
                float dx = x - cx, dy = y - cy;
                mx = cx + dx * ca - dy * sa;
                my = cy + dx * sa + dy * ca;
                mdx = move_dx * ca - move_dy * sa;
                mdy = move_dx * sa + move_dy * ca;
                dir = angle + (float)copy * 45.0f;
                tx = tilt_x * ca - tilt_y * sa;
                ty = tilt_x * sa + tilt_y * ca;
            }
        } else {
            if (copy > 0 && (g_procedural_symmetry & copy) != copy) continue;
            if (copy & 1) { mx = (float)(cw - 1) - x; mdx = -move_dx; tx = -tilt_x; }
            if (copy & 2) { my = (float)(ch - 1) - y; mdy = -move_dy; ty = -tilt_y; }
            if (copy == 1) dir = 180.0f - angle;
            else if (copy == 2) dir = -angle;
            else if (copy == 3) dir = 180.0f + angle;
        }
        if (g_brush_preview_ink) {
            w_brush_apply_tool_fallback(pixels, cw, ch, mx, my, mdx, mdy, radius, color, coverage, textured);
            continue;
        }
        uint32_t *mask = w_brush_acquire_tool_mask(cw, ch);
        if (!mask) {
            w_brush_apply_tool_fallback(pixels, cw, ch, mx, my, mdx, mdy, radius, color, coverage, textured);
            continue;
        }
        int bx0 = (int)floorf(mx - reach) - 1;
        int by0 = (int)floorf(my - reach) - 1;
        int bx1 = (int)ceilf(mx + reach) + 1;
        int by1 = (int)ceilf(my + reach) + 1;
        if (bx0 < 0) bx0 = 0;
        if (by0 < 0) by0 = 0;
        if (bx1 >= cw) bx1 = cw - 1;
        if (by1 >= ch) by1 = ch - 1;
        if (g_current_brush->set_context) g_current_brush->set_context(copy, tx, ty, relief, coverage_f);
        g_current_brush->render_dab(mask, cw, ch, mx, my, radius, pressure, dir, speed, color, 0);
        int applied = w_brush_apply_tool_mask(pixels, cw, ch, mask, cw, 0, 0,
            bx0, by0, bx1, by1, mdx, mdy, radius, color, coverage, textured);
        w_brush_clear_tool_mask(mask, cw, ch, bx0, by0, bx1, by1);
        if (!applied) {
            w_brush_apply_tool_fallback(pixels, cw, ch, mx, my, mdx, mdy, radius, color, coverage, textured);
        }
    }
}

static void render_procedural_dab(uint32_t *pixels, int cw, int ch, float x, float y, float radius,
    float pressure, float angle, float speed, uint32_t color, int eraser, float tilt_x, float tilt_y) {
    uint8_t *relief = g_brush_uses_height ? w_get_height_map() : NULL;
    float coverage = g_procedural_opacity * g_procedural_flow;
    if (g_current_brush->set_context) g_current_brush->set_context(0, tilt_x, tilt_y, relief, coverage);
    g_current_brush->render_dab(pixels, cw, ch, x, y, radius, pressure, angle, speed, color, eraser);
    if (g_procedural_symmetry > 0 && g_procedural_symmetry < 4) {
        for (int copy = 1; copy < 4; ++copy) {
            if ((g_procedural_symmetry & copy) != copy) continue;
            float mx = copy & 1 ? (float)(cw - 1) - x : x;
            float my = copy & 2 ? (float)(ch - 1) - y : y;
            float direction = copy == 1 ? 180 - angle : copy == 2 ? -angle : 180 + angle;
            if (g_current_brush->set_context) g_current_brush->set_context(copy, copy & 1 ? -tilt_x : tilt_x, copy & 2 ? -tilt_y : tilt_y, relief, coverage);
            g_current_brush->render_dab(pixels, cw, ch, mx, my, radius, pressure, direction, speed, color, eraser);
        }
    }
    if (g_procedural_symmetry == 4) {
        float cx = ((float)cw - 1.0f) * 0.5f, cy = ((float)ch - 1.0f) * 0.5f;
        float dx = x - cx, dy = y - cy;
        for (int i = 1; i < 8; i++) {
            float a = (float)i * 0.7853981634f, ca = cosf(a), sa = sinf(a);
            if (g_current_brush->set_context) g_current_brush->set_context(i, tilt_x * ca - tilt_y * sa, tilt_x * sa + tilt_y * ca, relief, coverage);
            g_current_brush->render_dab(pixels, cw, ch, cx + dx * ca - dy * sa, cy + dx * sa + dy * ca, radius, pressure, angle + (float)i * 45.0f, speed, color, eraser);
        }
    }
}

extern int32_t w_layer_add(void);
extern int32_t w_layer_restore_slot(int32_t idx, int32_t width, int32_t height, int32_t visible, int32_t order_position);
extern void w_layer_select(int32_t idx);
extern int32_t w_layer_get_active(void);
extern void w_layer_clear(int32_t idx);
extern void w_layer_delete(int32_t idx);
extern void w_layer_set_opacity(int32_t idx, uint32_t opacity);
extern void w_layer_set_visible(int32_t idx, int32_t visible);
extern int32_t w_layer_get_order_count(void);
extern int32_t w_layer_get_order(int32_t pos);
extern int32_t w_layer_duplicate(int32_t layer_idx);
extern int32_t w_layer_move_up(int32_t layer_idx);
extern int32_t w_layer_move_down(int32_t layer_idx);
extern int32_t w_layer_merge_down(int32_t layer_idx);
extern void w_layer_adjust_hsv(int32_t layer_idx, int32_t d_hue, int32_t d_sat, int32_t d_val);

extern void w_layer_set_alpha_lock(int32_t idx, int32_t locked);
extern int32_t w_layer_get_alpha_lock(int32_t idx);
extern void w_layer_set_clipping(int32_t idx, int32_t clipping);
extern int32_t w_layer_get_clipping(int32_t idx);
extern void w_layer_set_blend_mode(int32_t idx, int32_t mode);
extern int32_t w_layer_get_blend_mode(int32_t idx);

extern uint32_t w_pick_color(int32_t x, int32_t y, int32_t sample_composite);
extern void w_draw_line(int x0, int y0, int x1, int y1, uint32_t color);
extern void w_draw_rect(int x, int y, int w, int h, uint32_t color);
extern void w_draw_affine_shape(float x0, float y0, float x1, float y1,
    const float *matrix, int ellipse, int erase, uint32_t color);
extern void w_draw_circle(int cx, int cy, int r, uint32_t color);
extern void w_draw_ellipse(int cx, int cy, int rx, int ry, uint32_t color);
extern void w_erase_rect(int x, int y, int w, int h);
extern void w_erase_ellipse(int cx, int cy, int rx, int ry);
extern void w_draw_grid(int step, uint32_t color);
extern int32_t w_has_dirty_rect(void);
extern int32_t w_get_dirty_x0(void);
extern int32_t w_get_dirty_y0(void);
extern int32_t w_get_dirty_x1(void);
extern int32_t w_get_dirty_y1(void);
extern void w_clear_dirty_bounds(void);

extern void w_select_rect(int32_t x, int32_t y, int32_t w, int32_t h, int32_t op_mode);
extern void w_select_ellipse(int32_t x, int32_t y, int32_t w, int32_t h, int32_t op_mode);
extern int32_t w_select_wand(int32_t layer_idx, int32_t seed_x, int32_t seed_y, int32_t tolerance, int32_t contiguous, int32_t op_mode);
extern void w_select_lasso(const int32_t *points_xy, int32_t point_count, int32_t op_mode);
extern void w_select_apply_mask(const uint8_t *mask, int32_t x, int32_t y, int32_t w, int32_t h, int32_t op_mode);
extern int32_t w_get_selection_scratch_layer(void);
extern void w_select_all(int32_t op_mode);
extern void w_select_clear(void);
extern void w_select_invert(void);
extern int32_t w_select_get_info(int32_t *out_words);
extern int32_t w_select_get_mask_info(int32_t *out_words);
extern uint8_t *w_select_get_mask_ptr(void);
extern int32_t w_select_get_mask(uint8_t *out_mask, uint32_t max_bytes);
extern void w_layer_flip_h(int32_t layer_idx);
extern void w_layer_flip_v(int32_t layer_idx);
extern int32_t w_layer_transform(int32_t src_layer_idx, int32_t dst_layer_idx, int32_t dx, int32_t dy, int32_t scale_x_pct, int32_t scale_y_pct, int32_t rot_deg, int32_t skew_x, int32_t bilinear);
extern void w_dry_all_water(void);
extern void w_step_water_diffusion(int32_t steps);

extern int32_t w_shape_find_or_create(const char *name);
extern int32_t w_texture_find_or_create(const char *name);
extern void brush_parametric_render_segment(w_brush_context_t *ctx);

JNIEXPORT jint JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeAsset(
        JNIEnv *env, jobject thiz, jstring key, jboolean texture) {
    const char *name = (*env)->GetStringUTFChars(env, key, NULL);
    if (!name) return -1;
    int slot = texture ? w_texture_find_or_create(name) : w_shape_find_or_create(name);
    (*env)->ReleaseStringUTFChars(env, key, name);
    return slot;
}

JNIEXPORT jboolean JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeApplyStrokeFill(
        JNIEnv *env, jobject thiz, jobject bitmap, jint color, jint x, jint y) {
    AndroidBitmapInfo info;
    void *pixels = NULL;
    if (AndroidBitmap_getInfo(env, bitmap, &info) < 0 || info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 ||
        info.stride != info.width * 4 || AndroidBitmap_lockPixels(env, bitmap, &pixels) < 0) return JNI_FALSE;
    wframebuffer_t ink = {pixels, info.width, info.height};
    // Keep the path coverage but restore the exact straight color, even at low alpha.
    for (size_t i = 0; i < (size_t)info.width * info.height; i++)
        ink.pixels[i] = (ink.pixels[i] & 0xff000000u) | (color & 0xffffffu);
    int ok = w_apply_stroke_ink(&ink, x, y);
    AndroidBitmap_unlockPixels(env, bitmap);
    return ok ? JNI_TRUE : JNI_FALSE;
}

typedef struct { float x, y, pressure, carry; } stroke_dab_state_t;

static void stroke_legacy_dab(const native_brush_t *b, w_brush_context_t *c,
        float x, float y, float radius, float pressure, float angle) {
    if (b->set_context) b->set_context(0, 0, 0, c->height, c->config->opacity * c->config->flow / 10000.f);
    b->render_dab(c->target.pixels, c->target.width, c->target.height, x, y, radius,
        brush_accepts(b, "pressure") ? pressure : 1,
        brush_accepts(b, "angle") ? angle : 0,
        brush_accepts(b, "speed") ? c->speed : 0, c->color, c->eraser);
}

static void stroke_legacy_segment(const native_brush_t *b, w_brush_context_t *c, stroke_dab_state_t *last) {
    if (c->phase == 2) { if (b->stroke_end) b->stroke_end(); return; }
    if (!c->phase && b->stroke_begin) b->stroke_begin(c->x, c->y,
        brush_accepts(b, "pressure") ? c->pressure : 1, 0, 0, c->color, c->eraser);
    float radius = fmaxf(.5f, c->config->size * .5f);
    float dx = c->x - last->x, dy = c->y - last->y;
    float distance = hypotf(dx, dy);
    float step = fmaxf(.25f, radius * 2 * fmaxf(.02f, c->config->spacing / 100.f));
    float total = (c->phase ? last->carry : 0.0f) + distance;
    if (c->phase && total < step) {
        last->carry = total;
        last->x = c->x; last->y = c->y;
        return;
    }
    int w = c->target.width, h = c->target.height;
    int x0, y0, x1, y1;
    procedural_reach_box(c->phase ? last->x : c->x, c->phase ? last->y : c->y,
        c->x, c->y, fmaxf(radius * 2 + 160, radius * 3 + 8), w, h, &x0, &y0, &x1, &y1);
    if (x1 < x0 || y1 < y0) {
        if (c->phase) last->carry = fmodf(total, step);
        last->x = c->x; last->y = c->y; last->pressure = c->pressure;
        return;
    }
    for (int y = y0; y <= y1; y++)
        memcpy(c->scratch + y*w+x0, c->target.pixels + y*w+x0, (x1-x0+1)*sizeof(uint32_t));
    if (!c->phase) {
        stroke_legacy_dab(b, c, c->x, c->y, radius, c->pressure, 0);
        last->carry = 0.0f;
    } else {
        int steps = (int)(total / step);
        for (int s = 0; s < steps; s++) {
            /* Carry the leftover distance across points so dabs stay on the
             * configured step instead of snapping to every input event. */
            float pos = (step - last->carry) + (float)s * step;
            float t = pos / distance;
            if (t < 0.0f) t = 0.0f;
            if (t > 1.0f) t = 1.0f;
            stroke_legacy_dab(b, c, last->x + dx*t, last->y + dy*t, radius,
                last->pressure + (c->pressure-last->pressure)*t, c->direction_deg);
        }
        last->carry = total - (float)steps * step;
    }
    uint32_t coverage = (uint32_t)(c->config->opacity * c->config->flow * .0255f + .5f);
    int textured = c->surface && !c->eraser && !(b->set_context && brush_accepts(b, "surface"));
    for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) {
        int i = y*w+x;
        uint32_t contact = textured ? (uint32_t)(coverage * surface_contact_for(c->surface, x, y) + .5f) : coverage;
        c->target.pixels[i] = w_brush_mix_coverage(c->scratch[i], c->target.pixels[i], contact);
    }
    last->x = c->x; last->y = c->y; last->pressure = c->pressure;
}

// Points are x, y, mapped pressure (milli), phase. Parameter changes are
// (point index, parameter id, value), including initial settings at index 0.
JNIEXPORT jboolean JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeRender(
        JNIEnv *env, jobject thiz, jobject bitmap, jint color, jint seed, jint surface,
        jstring brush_id, jstring js_source, jstring js_params, jfloat js_spacing, jobjectArray js_names,
        jfloatArray points, jintArray changes, jint apply_x, jint apply_y, jboolean clip,
        jboolean replace, jobject clip_bitmap, jboolean eraser, jint brush_type) {
    AndroidBitmapInfo info;
    if (apply_x < 0 || apply_y < 0 ||
        AndroidBitmap_getInfo(env, bitmap, &info) < 0 || info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 ||
        !info.width || !info.height || info.stride != info.width * 4) return JNI_FALSE;
    int w = info.width, h = info.height;
    size_t n = (size_t)w * h;
    int len = (*env)->GetArrayLength(env, points), count = (*env)->GetArrayLength(env, changes);
    if (!len || len % 4 || count % 3 || n > INT32_MAX / 6) return JNI_FALSE;
    const char *id = brush_id ? (*env)->GetStringUTFChars(env, brush_id, NULL) : NULL;
    const native_brush_t *b = native_find_stroke_brush(id ? id : "parametric");
    if (id) (*env)->ReleaseStringUTFChars(env, brush_id, id);
    char *source = js_source ? esenho_js_utf8(env, js_source) : NULL;
    char *settings = js_params ? esenho_js_utf8(env, js_params) : NULL;
    void *js = source ? esenho_js_stroke_open(source, settings, js_spacing, seed) : NULL;
    free(settings); free(source);
    if ((js_source && !js) || (js && *esenho_js_stroke_error(js)) || (!b && !js)) { esenho_js_stroke_close(js); return JNI_FALSE; }
    int segment = !js && b->render_segment != NULL, legacy = !js && !segment;
    size_t work_words = segment ? 4 : legacy ? 1 : 0;
    size_t total_words = work_words;
    size_t map_bytes = (segment ? 3 : 2) + (clip ? 1 : 0);
    uint32_t *aux = calloc(n, total_words*sizeof(uint32_t) + map_bytes);
    if (!aux) { esenho_js_stroke_close(js); return JNI_FALSE; }
    jfloat *p = (*env)->GetFloatArrayElements(env, points, NULL);
    jint *params = p ? (*env)->GetIntArrayElements(env, changes, NULL) : NULL;
    void *pixels = NULL;
    int previous_surface = esenho_surface;
    jboolean ok = JNI_FALSE;
    if (!params || AndroidBitmap_lockPixels(env, bitmap, &pixels) < 0) goto finish;
    uint8_t *maps = (uint8_t *)(aux + n * total_words);
    uint8_t *water = maps + (segment ? n : 0), *height = water+n, *mask = height+n;
    uint32_t *ink = pixels;
    uint32_t *replace_source = NULL;
    int replace_width = 0;
    if (clip && clip_bitmap) {
        AndroidBitmapInfo mask_info; void *mask_pixels = NULL;
        if (AndroidBitmap_getInfo(env, clip_bitmap, &mask_info) < 0 || mask_info.width != info.width ||
            mask_info.height != info.height || mask_info.stride != info.stride ||
            AndroidBitmap_lockPixels(env, clip_bitmap, &mask_pixels) < 0) goto unlock;
        for (size_t i = 0; i < n; i++) mask[i] = ((uint32_t *)mask_pixels)[i] >> 24;
        AndroidBitmap_unlockPixels(env, clip_bitmap);
    } else if (clip) for (size_t i = 0; i < n; i++) mask[i] = ink[i] >> 24;
    uint32_t *before = replace && clip ? aux + n*work_words : NULL;
    if (replace) {
        uint32_t *layer = w_layer_get_pixels(w_layer_get_active());
        int lw = w_layer_get_width(w_layer_get_active()), lh = w_layer_get_height(w_layer_get_active());
        if (!layer || apply_x + w > lw || apply_y + h > lh) goto unlock;
        replace_source = layer;
        replace_width = lw;
        for (int row = 0; row < h; row++) memcpy(ink + row*w, layer + (row+apply_y)*lw+apply_x, w*4);
    } else memset(pixels, 0, n * 4);
    esenho_surface = surface >= ORIGINAL && surface <= WOOD ? surface : ORIGINAL;
    if (b && !js) { if (b->init) b->init(w, h); if (b->set_seed) b->set_seed(seed); }
    union { uint64_t alignment; uint8_t data[4096]; } state;
    int resolved_type = (brush_type >= W_MODE_DRAW && brush_type <= W_MODE_BLEND) ? brush_type : W_MODE_DRAW;
    w_brush_config_t config = {.type=resolved_type, .size=1, .spacing=5, .roundness=100,
        .opacity=100, .flow=100, .tex_scale=100, .dual_shape=-1};
    // The realism helpers have translation-unit-local storage, independent of quadro.c.
    realism_reset();
    w_realism_state_t material;
    w_brush_context_t c = {
        .version=W_BRUSH_CONTEXT_VERSION, .bytes=sizeof(c), .color=color, .eraser=eraser,
        .surface=surface, .config=&config, .realism=realism_params, .material_state=&material,
        .target={pixels,w,h}, .coverage={0, segment ? aux : NULL, segment ? aux+n : NULL, segment ? aux+2*n : NULL, segment ? maps : NULL},
        .scratch=legacy ? aux : segment ? aux+3*n : NULL, .scratch_pixels=js ? 0 : n, .water=water, .height=height,
        .clip_width=w, .clip_height=h, .state=state.data, .state_bytes=sizeof(state.data),
        .random_state=seed, .dirty_x0=w, .dirty_y0=h, .dirty_x1=-1, .dirty_y1=-1,
    };
    if (js) c.color = (color & 0xff00ff00u) | ((color & 255) << 16) | ((color >> 16) & 255);
    int next = 0;
    stroke_dab_state_t last = {0};
    for (int i = 0; i < len; i += 4) {
        while (next < count && params[next] == i / 4) {
            int id = params[next+1], value = params[next+2];
            next += 3;
            if (id >= 10000) {
                int slot = id - 10000;
                if (js) {
                    jstring key = js_names && slot < (*env)->GetArrayLength(env, js_names) ?
                        (*env)->GetObjectArrayElement(env, js_names, slot) : NULL;
                    char *name = key ? esenho_js_utf8(env, key) : NULL;
                    int valid = esenho_js_stroke_set_param(js, name, value);
                    free(name);
                    if (key) (*env)->DeleteLocalRef(env, key);
                    if (!valid) goto unlock;
                } else if (b->set_param) b->set_param(slot, value);
                continue;
            }
            if (js && id == W_PARAM_SPACING && !esenho_js_stroke_set_param(js, NULL, value)) goto unlock;
            if (id == W_PARAM_SHAPE) {
                c.tip = (wframebuffer_t){w_layer_get_pixels(value), w_layer_get_width(value), w_layer_get_height(value)};
            }
            if (!realism_set(id, value)) config = w_brush_config_param(config, &c.texture, id, value);
        }
        c.realism_enabled = realism_enabled;
        c.realism_coverage_enabled = realism_coverage_enabled;
        if (!isfinite(p[i+3]) || p[i+3] < 0 || p[i+3] > 2) goto unlock;
        c.phase = (int)p[i+3];
        c.x = p[i]; c.y = p[i+1];
        if (!isfinite(c.x) || !isfinite(c.y) || fabsf(c.x) > 1000000 || fabsf(c.y) > 1000000) goto unlock;
        if (!c.phase) {
            memset(state.data, 0, sizeof(state.data));
            material = (w_realism_state_t){.tangent_x=1, .seed=(uint32_t)seed + c.coverage.generation};
            c.coverage.generation++;
            c.previous_x = c.x; c.previous_y = c.y;
            c.stroke_heading_deg = 0;
            c.distance = c.elapsed = 0;
        } else if (!c.coverage.generation || hypotf(c.x-c.previous_x,c.y-c.previous_y) > 65536.f) goto unlock;
        c.pressure_milli = (int)p[i+2]; c.pressure = c.pressure_milli / 1000.f;
        float dx = c.x-c.previous_x, dy = c.y-c.previous_y, distance = hypotf(dx,dy);
        c.dt = c.phase ? fmaxf(.001f, distance/240.f) : 0;
        c.speed = c.dt ? distance/c.dt : 0;
        c.direction_deg = distance ? atan2f(dy,dx)*57.2957795f : c.direction_deg;
        c.distance += distance; c.elapsed += c.dt;
        if (js) { if (!esenho_js_stroke_render(js, &c)) goto unlock; }
        else if (b->render_segment) b->render_segment(&c);
        else if (b->render_dab) stroke_legacy_segment(b, &c, &last);
        else goto unlock;
        c.previous_x = c.x; c.previous_y = c.y;
    }
    // Quadro layers use straight RGBA. Android's Canvas expects premultiplied RGBA.
    if (clip) for (size_t i = 0; i < n; i++) {
        if (replace) {
            size_t row = i / (size_t)w, col = i % (size_t)w;
            uint32_t original = replace_source[(size_t)(apply_y + row) * replace_width + apply_x + col];
            ink[i] = w_brush_mix_coverage(original, ink[i], mask[i]);
        }
        else {
            uint32_t a = DIV255((ink[i] >> 24) * mask[i]);
            ink[i] = (ink[i] & 0xffffffu) | (a << 24);
        }
    }
    if (!(replace ? w_apply_stroke_result(&c.target, apply_x, apply_y) : w_apply_stroke_ink(&c.target, apply_x, apply_y))) goto unlock;
    ok = JNI_TRUE;
unlock:
    if (b && b->set_context) b->set_context(0, 0, 0, NULL, 1);
    AndroidBitmap_unlockPixels(env, bitmap);
finish:
    esenho_surface = previous_surface;
    esenho_js_stroke_close(js);
    if (params) (*env)->ReleaseIntArrayElements(env, changes, params, JNI_ABORT);
    if (p) (*env)->ReleaseFloatArrayElements(env, points, p, JNI_ABORT);
    free(aux);
    return ok;
}
extern void w_brush_select_shape_by_name(const char *name);
extern void w_brush_select_texture_by_name(const char *name);

// Active Procedural Brush State
static float g_brush_size = 14.0f;
static float g_last_dab_x = 0.0f;
static float g_last_dab_y = 0.0f;
static float g_dab_carry = 0.0f;

/* The properties panel samples the selected kernel between strokes. Keep
 * its pixels and relief private, including on brushes with long trails. */
JNIEXPORT jintArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeBrushPreview(
        JNIEnv *env, jobject self, jint color) {
    const native_brush_t *b = g_current_brush;
    if (!b || (!b->render_dab && !b->render_segment) || g_procedural_last_ns) return NULL;
    enum { W = 320, H = 88, N = W * H };
    uint32_t *pixels = calloc(N, b->render_segment ? 6*sizeof(uint32_t) : sizeof(uint32_t)*(b->preview_ink ? 2 : 1)+1);
    if (!pixels) return NULL;
    float opacity = 1;
    if (b->render_segment) {
        w_brush_preview_segment(b->render_segment, pixels, W, H, color);
    } else {
        uint32_t *before = pixels + N;
        uint8_t *relief = (uint8_t *)(before + (b->preview_ink ? N : 0));
        // Alternating ink and gaps reveal pickup, erasure and displacement.
        if (b->preview_ink) {
            for (int y = 10; y < H - 10; ++y) {
                for (int x = 16; x < W - 16; ++x) {
                    if ((x - 16) % 18 < 12) before[y*W+x] = color;
                }
            }
            memcpy(pixels, before, N * sizeof(*pixels));
        }
        float radius = fminf(32, g_brush_size*.5f);
        float spacing = g_procedural_spacing > 0 ? g_procedural_spacing : b->default_spacing;
        float step = fmaxf(2, radius * 2 * spacing);
        opacity = g_procedural_flow * g_procedural_opacity;
        if (b->stroke_begin) b->stroke_begin(36, 44, .5f, 0, 0, color, 0);
        for (float x = 36; x <= W-36; x += step) {
            float t = (x - 36) / (W - 72);
            if (b->set_context) b->set_context(0, 0, 0, relief, opacity);
            b->render_dab(pixels, W, H, x, 44 - 12*sinf(t*6.28f), radius,
                g_brush_accept_pressure ? .35f + .65f*sinf(t*3.14f) : 1,
                g_brush_accept_angle ? -17*cosf(t*6.28f) : 0, g_brush_accept_speed ? 240 : 0, color, 0);
        }
        if (b->stroke_end) b->stroke_end();
        if (b->set_context) b->set_context(0, 0, 0, NULL, 1);
        if (b->preview_ink) {
            w_brush_apply_coverage(pixels, before, N, (uint32_t)(opacity * 255 + .5f));
            opacity = 1;
        }
    }
    for (int i = 0; i < N; ++i) {
        uint32_t p = pixels[i];
        pixels[i] = ((uint32_t)((p >> 24)*opacity+.5f) << 24) | ((p & 255) << 16) | (p & 0xff00) | ((p >> 16) & 255);
    }
    jintArray result = (*env)->NewIntArray(env, N);
    if (result) (*env)->SetIntArrayRegion(env, result, 0, N, (const jint *)pixels);
    free(pixels);
    return result;
}

// ── Native C Undo / Redo Stack (Fast Raw Memory Snapshots) ──
#define DEFAULT_HISTORY_STEPS 24
#define MIN_HISTORY_STEPS 5
#define MAX_HISTORY_STEPS 100
// Snapshots retain full layers until stroke compaction shrinks them. The step
// limit is user-facing; this cap is the hard guard against runaway memory use.
#define HISTORY_MEMORY_CAP_BYTES (256ULL * 1024ULL * 1024ULL)
typedef struct {
    int layer_idx;
    int x;
    int y;
    int width;
    int height;
    int full;
    uint64_t token;
    uint32_t *pixels;
    uint8_t *objects;
    size_t object_bytes;
} layer_snapshot_t;

static layer_snapshot_t s_undo_stack[MAX_HISTORY_STEPS];
static int s_undo_count = 0;

static layer_snapshot_t s_redo_stack[MAX_HISTORY_STEPS];
static int s_redo_count = 0;
static int s_history_steps = DEFAULT_HISTORY_STEPS;
static uint64_t s_history_memory_cap = HISTORY_MEMORY_CAP_BYTES;
static uint64_t s_next_snapshot_token = 1;

static void free_snapshot(layer_snapshot_t *snap) {
    free(snap->objects); snap->objects=NULL; snap->object_bytes=0;
    if (snap->pixels) {
        free(snap->pixels);
        snap->pixels = NULL;
    }
}

static void clear_snapshot_stack(layer_snapshot_t *stack, int *count) {
    for (int i = 0; i < *count; i++) {
        free_snapshot(&stack[i]);
    }
    *count = 0;
}

static uint64_t snapshot_memory_bytes(const layer_snapshot_t *snap) {
    return (uint64_t)snap->width * (uint64_t)snap->height * sizeof(uint32_t) + snap->object_bytes;
}

static uint64_t stack_memory_bytes(const layer_snapshot_t *stack, int count) {
    uint64_t total = 0;
    for (int i = 0; i < count; i++) total += snapshot_memory_bytes(&stack[i]);
    return total;
}

static void drop_oldest_snapshot(layer_snapshot_t *stack, int *count) {
    if (*count <= 0) return;
    free_snapshot(&stack[0]);
    for (int i = 0; i < *count - 1; i++) stack[i] = stack[i + 1];
    (*count)--;
}

static void trim_snapshot_stack(layer_snapshot_t *stack, int *count) {
    while (*count > s_history_steps) drop_oldest_snapshot(stack, count);
    // Always keep the newest snapshot even if it alone exceeds the cap, so the
    // latest undo/redo remains available; older entries are the ones dropped.
    while (*count > 1 && stack_memory_bytes(stack, *count) > s_history_memory_cap) {
        drop_oldest_snapshot(stack, count);
    }
}

static uint64_t push_layer_snapshot_region(layer_snapshot_t *stack, int *count,
        uint64_t token, int layer_idx, int x, int y, int width, int height) {
    int active = (layer_idx >= 0) ? layer_idx : w_layer_get_active();
    uint32_t *src_pix = w_layer_get_pixels(active);
    int layer_w = w_layer_get_width(active);
    int layer_h = w_layer_get_height(active);
    int w = width > 0 ? width : layer_w;
    int h = height > 0 ? height : layer_h;
    if (width <= 0 || height <= 0) { x = 0; y = 0; }
    if (!src_pix || layer_w <= 0 || layer_h <= 0 || x < 0 || y < 0 ||
        w <= 0 || h <= 0 || x + w > layer_w || y + h > layer_h) return 0;

    size_t byte_size = (size_t)w * (size_t)h * sizeof(uint32_t);
    uint32_t *buf = (uint32_t *)malloc(byte_size);
    if (!buf) return 0;
    for (int row = 0; row < h; ++row)
        memcpy(buf + (size_t)row * w, src_pix + (size_t)(y + row) * layer_w + x, (size_t)w * 4);

    if (*count >= MAX_HISTORY_STEPS) drop_oldest_snapshot(stack, count);

    stack[*count].layer_idx = active;
    stack[*count].x = x;
    stack[*count].y = y;
    stack[*count].width = w;
    stack[*count].height = h;
    stack[*count].full = x == 0 && y == 0 && w == layer_w && h == layer_h;
    stack[*count].token = token ? token : s_next_snapshot_token++;
    stack[*count].pixels = buf;
    esenho_stroke_layer_prepare(active);
    stack[*count].object_bytes=0;
    stack[*count].objects=(esenho_stroke_recording_enabled() || esenho_stroke_recording_count()) ?
        esenho_stroke_layer_export(active,&stack[*count].object_bytes) : NULL;
    esenho_stroke_layer_select(w_layer_get_active());
    (*count)++;
    trim_snapshot_stack(stack, count);
    return stack[*count - 1].token;
}

static uint64_t push_layer_snapshot(layer_snapshot_t *stack, int *count,
        uint64_t token, int layer_idx) {
    return push_layer_snapshot_region(stack, count, token, layer_idx, 0, 0, 0, 0);
}

static int restore_snapshot_region(layer_snapshot_t *snap) {
    int layer_w = w_layer_get_width(snap->layer_idx);
    int layer_h = w_layer_get_height(snap->layer_idx);
    uint32_t *dst = w_layer_get_pixels(snap->layer_idx);
    if (!dst || layer_w <= 0 || layer_h <= 0 || snap->x < 0 || snap->y < 0 ||
        snap->x + snap->width > layer_w || snap->y + snap->height > layer_h) return 0;
    // Object-only edits can restore geometry while leaving pixels identical.
    int first = snap->height, last = -1;
    size_t bytes = (size_t)snap->width * sizeof(uint32_t);
    for (int row = 0; row < snap->height; ++row) {
        uint32_t *to = dst + (size_t)(snap->y + row) * layer_w + snap->x;
        const uint32_t *from = snap->pixels + (size_t)row * snap->width;
        if (memcmp(to, from, bytes) == 0) continue;
        memcpy(to, from, bytes);
        if (row < first) first = row;
        last = row;
    }
    if ((esenho_stroke_recording_enabled() || snap->objects || esenho_stroke_recording_count()) &&
        (!snap->objects || !esenho_stroke_layer_import(snap->layer_idx,snap->objects,snap->object_bytes)))
        esenho_stroke_layer_forget(snap->layer_idx);
    if (last >= first)
        w_mark_layer_dirty_rect(snap->layer_idx, snap->x, snap->y + first, snap->x + snap->width - 1, snap->y + last);
    return 1;
}

JNIEXPORT jboolean JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeCompactUndoToRect(
    JNIEnv *env, jobject thiz, jlong token, jint x0, jint y0, jint x1, jint y1) {
    (void)env; (void)thiz;
    if (s_undo_count <= 0) return JNI_FALSE;
    layer_snapshot_t *snap = &s_undo_stack[s_undo_count - 1];
    int layer_w = w_layer_get_width(snap->layer_idx), layer_h = w_layer_get_height(snap->layer_idx);
    if (snap->token != (uint64_t)token || !snap->full) return JNI_FALSE;
    if (x0 < 0) x0 = 0; if (y0 < 0) y0 = 0;
    if (x1 >= layer_w) x1 = layer_w - 1; if (y1 >= layer_h) y1 = layer_h - 1;
    if (x0 > x1 || y0 > y1) return JNI_FALSE;
    int width = x1 - x0 + 1, height = y1 - y0 + 1;
    size_t bytes = (size_t)width * (size_t)height * sizeof(uint32_t);
    uint32_t *region = (uint32_t *)malloc(bytes);
    if (!region) return JNI_FALSE;
    for (int row = 0; row < height; ++row)
        memcpy(region + (size_t)row * width, snap->pixels + (size_t)(y0 + row) * layer_w + x0, (size_t)width * 4);
    free(snap->pixels);
    snap->pixels = region; snap->x = x0; snap->y = y0; snap->width = width; snap->height = height;
    snap->full = x0 == 0 && y0 == 0 && width == layer_w && height == layer_h;
    return JNI_TRUE;
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeSetHistoryLimits(
    JNIEnv *env, jobject thiz, jint steps, jlong max_bytes) {
    (void)env; (void)thiz;
    int clamped = steps;
    if (clamped < MIN_HISTORY_STEPS) clamped = MIN_HISTORY_STEPS;
    if (clamped > MAX_HISTORY_STEPS) clamped = MAX_HISTORY_STEPS;
    s_history_steps = clamped;
    s_history_memory_cap = max_bytes > 0 ? (uint64_t)max_bytes : HISTORY_MEMORY_CAP_BYTES;
    trim_snapshot_stack(s_undo_stack, &s_undo_count);
    trim_snapshot_stack(s_redo_stack, &s_redo_count);
    return clamped;
}

JNIEXPORT jlong JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativePushUndo(
    JNIEnv *env, jobject thiz) {
    clear_snapshot_stack(s_redo_stack, &s_redo_count);
    return (jlong)push_layer_snapshot(s_undo_stack, &s_undo_count, 0, -1);
}

JNIEXPORT jlong JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativePeekUndoToken(
    JNIEnv *env, jobject thiz) {
    (void)env; (void)thiz;
    return s_undo_count > 0 ? (jlong)s_undo_stack[s_undo_count - 1].token : 0;
}

JNIEXPORT jlong JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativePeekRedoToken(
    JNIEnv *env, jobject thiz) {
    (void)env; (void)thiz;
    return s_redo_count > 0 ? (jlong)s_redo_stack[s_redo_count - 1].token : 0;
}

JNIEXPORT jlong JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeUndo(
    JNIEnv *env, jobject thiz) {
    if (s_undo_count <= 0) return 0;

    // 1. Save current state to redo
    uint64_t token = s_undo_stack[s_undo_count - 1].token;
    int layer_idx = s_undo_stack[s_undo_count - 1].layer_idx;
    layer_snapshot_t *source = &s_undo_stack[s_undo_count - 1];
    push_layer_snapshot_region(s_redo_stack, &s_redo_count, token, layer_idx,
        source->x, source->y, source->width, source->height);

    // 2. Pop from undo
    s_undo_count--;
    layer_snapshot_t *snap = &s_undo_stack[s_undo_count];

    int w = w_layer_get_width(snap->layer_idx);
    int h = w_layer_get_height(snap->layer_idx);
    if (snap->full && (w != snap->width || h != snap->height) &&
        w_layer_resize(snap->layer_idx, snap->width, snap->height, 0) != 0) {
        free_snapshot(snap);
        return 0;
    }
    if (restore_snapshot_region(snap)) {
        free_snapshot(snap);
        return (jlong)token;
    }

    free_snapshot(snap);
    return 0;
}

JNIEXPORT jlong JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeRedo(
    JNIEnv *env, jobject thiz) {
    if (s_redo_count <= 0) return 0;

    // 1. Save current state to undo
    uint64_t token = s_redo_stack[s_redo_count - 1].token;
    int layer_idx = s_redo_stack[s_redo_count - 1].layer_idx;
    layer_snapshot_t *source = &s_redo_stack[s_redo_count - 1];
    push_layer_snapshot_region(s_undo_stack, &s_undo_count, token, layer_idx,
        source->x, source->y, source->width, source->height);

    // 2. Pop from redo
    s_redo_count--;
    layer_snapshot_t *snap = &s_redo_stack[s_redo_count];

    int w = w_layer_get_width(snap->layer_idx);
    int h = w_layer_get_height(snap->layer_idx);
    if (snap->full && (w != snap->width || h != snap->height) &&
        w_layer_resize(snap->layer_idx, snap->width, snap->height, 0) != 0) {
        free_snapshot(snap);
        return 0;
    }
    if (restore_snapshot_region(snap)) {
        free_snapshot(snap);
        return (jlong)token;
    }

    free_snapshot(snap);
    return 0;
}

JNIEXPORT jboolean JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeCanUndo(
    JNIEnv *env, jobject thiz) {
    return s_undo_count > 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeCanRedo(
    JNIEnv *env, jobject thiz) {
    return s_redo_count > 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeCancelStroke(
    JNIEnv *env, jobject thiz) {
    stroke_record_cancel();
    if (s_undo_count > 0) {
        layer_snapshot_t *snap = &s_undo_stack[s_undo_count - 1];
        int w = w_layer_get_width(snap->layer_idx);
        int h = w_layer_get_height(snap->layer_idx);
        if (snap->full && (w != snap->width || h != snap->height) && w_layer_resize(snap->layer_idx, snap->width, snap->height, 0) != 0) {
            s_undo_count--;
            free_snapshot(snap);
            return;
        }
        restore_snapshot_region(snap);
        s_undo_count--;
        free_snapshot(snap);
    }
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeInit(
    JNIEnv *env, jobject thiz, jint width, jint height) {
    esenho_stroke_recording_clear();
    LOGI("Initializing Esenho Quadro Native: %dx%d", width, height);
    w_init((uint32_t)width, (uint32_t)height);
    memset(w_get_water_map(),0,(size_t)width*height);
    memset(w_get_height_map(),0,(size_t)width*height);
    g_current_brush = NULL;
    clear_snapshot_stack(s_undo_stack, &s_undo_count);
    clear_snapshot_stack(s_redo_stack, &s_redo_count);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeResize(
    JNIEnv *env, jobject thiz, jint width, jint height) {
    esenho_stroke_recording_clear();
    LOGI("Resizing Esenho Quadro: %dx%d", width, height);
    w_resize((uint32_t)width, (uint32_t)height);
    clear_snapshot_stack(s_undo_stack, &s_undo_count);
    clear_snapshot_stack(s_redo_stack, &s_redo_count);
}

// ── Brush Selection & Parameter Configuration ──

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeGetBrushCount(
    JNIEnv *env, jobject thiz) {
    return native_get_brush_count();
}

JNIEXPORT jstring JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeGetBrushInfo(
    JNIEnv *env, jobject thiz, jint idx) {
    const native_brush_t *b = native_get_brush(idx);
    if (!b || !b->get_info) return (*env)->NewStringUTF(env, "{}");
    const char *info = b->get_info();
    return (*env)->NewStringUTF(env, info ? info : "{}");
}

JNIEXPORT jboolean JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeSelectBrush(
    JNIEnv *env, jobject thiz, jstring brush_id) {
    if (brush_id == NULL) {
        g_current_brush = NULL;
        return JNI_TRUE;
    }
    const char *id_str = (*env)->GetStringUTFChars(env, brush_id, NULL);
    if (strcmp(id_str, "classic") == 0 || strcmp(id_str, "default") == 0) {
        g_current_brush = NULL;
        (*env)->ReleaseStringUTFChars(env, brush_id, id_str);
        return JNI_TRUE;
    }
    const native_brush_t *b = native_find_brush(id_str);
    (*env)->ReleaseStringUTFChars(env, brush_id, id_str);

    if (b) {
        g_current_brush = b;
        g_procedural_last_ns = 0;
        refresh_procedural_inputs();
        if (b->init) {
            b->init(get_width(), get_height());
        }
        return JNI_TRUE;
    }
    return JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeSetBrushParam(
    JNIEnv *env, jobject thiz, jint param_idx, jint val) {
    if (g_current_brush && g_current_brush->set_param) {
        stroke_record_param(g_current_brush, param_idx, val);
        g_current_brush->set_param(param_idx, val);
    }
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeBrushSetSize(
    JNIEnv *env, jobject thiz, jfloat size) {
    g_brush_size = fminf(100.0f, fmaxf(1.0f, size));
    w_brush_set_param(1, (int32_t)g_brush_size);
}

// Offline vector replay must not derive brush speed from CPU/rendering throughput.
static int g_stroke_replay = 0;
JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeSetStrokeReplay(
    JNIEnv *env, jobject thiz, jboolean enabled) {
    g_stroke_replay = enabled ? 1 : 0;
}

// ── Stroke Execution (Classic + Procedural WASM/C) ──

static void dispatch_recorded_stroke(
    JNIEnv *env, jobject thiz,
    jint state, jfloat x0, jfloat y0, jfloat x1, jfloat y1,
    jint color, jint eraser, jint pressure, jint tilt_x, jint tilt_y) {
    if (state == 0) w_stroke_dirty_reset();
    int stroke_pressure = mapped_pressure(pressure);

    if (g_current_brush && g_current_brush->render_segment) {
        int64_t ns = stroke_clock_ns();
        float dt = g_procedural_last_ns ? (float)(ns - g_procedural_last_ns) * 1e-9f : 0;
        if (g_stroke_replay) dt = fmaxf(.001f, hypotf(x0 - x1, y0 - y1) / 240.f);
        g_procedural_last_ns = state == 2 ? 0 : ns;
        w_brush_dispatch_segment(g_current_brush->render_segment, state, x0, y0, x1, y1,
            color, eraser, stroke_pressure, tilt_x, tilt_y, dt);
        return;
    }

    if (g_current_brush && g_current_brush->render_dab && !w_brush_is_fill()) {
        int active = w_layer_get_active();
        uint32_t *pixels = w_layer_get_pixels(active);
        int cw = get_width();
        int ch = get_height();
        if (!pixels || cw <= 0 || ch <= 0) return;

        float pNorm = (float)stroke_pressure / 1000.0f;
        if (pNorm < 0.0f) pNorm = 0.0f;
        if (pNorm > 1.0f) pNorm = 1.0f;
        float radius = g_brush_size * 0.5f;
        if (radius < 0.5f) radius = 0.5f;
        uint32_t procedural_color = (uint32_t)color;
        int tool_mode = w_brush_get_type();
        int use_tool_mode = !eraser && (tool_mode == W_MODE_SMUDGE || tool_mode == W_MODE_BLEND);
        uint32_t coverage = (uint32_t)(g_procedural_opacity * g_procedural_flow * 255.0f + 0.5f);
        int textured = esenho_surface && !eraser && !g_brush_uses_surface;
        int capture = !use_tool_mode && (coverage < 255 || textured);
        /* Capture only the region this segment can touch. Whole-layer copies
         * cost ~8 MB per move event on a phone screen at partial opacity. */
        int box_x0 = 0, box_y0 = 0, box_x1 = -1, box_y1 = -1;
        /* Cover both fixed-size trail kernels (about radius + 150 px) and the
         * widest scatter kernels (about 3x radius). The old 1.5x + 256 box was
         * up to twice as large as needed for small and medium brushes. */
        float reach = radius * 2.0f + 160.0f;
        float scatter_reach = radius * 3.0f + 8.0f;
        if (scatter_reach > reach) reach = scatter_reach;
        if (g_brush_uses_surface) reach = radius + 4.0f;

        float spacing = g_procedural_spacing >= 0.0f ? g_procedural_spacing : g_current_brush->default_spacing;
        if (spacing < 0.02f) spacing = 0.05f;
        float step = radius * 2.0f * spacing;
        if (step < 0.25f) step = 0.25f;

        int emitted = 0;
        if (state == 0) { // Touch down / start
            g_procedural_last_pressure = stroke_pressure;
            g_procedural_last_ns = stroke_clock_ns();
            if (g_current_brush->stroke_begin) {
                g_current_brush->stroke_begin(x1, y1, g_brush_accept_pressure ? pNorm : 1.0f,
                    g_brush_accept_tilt ? (float)tilt_x : 0.0f, g_brush_accept_tilt ? (float)tilt_y : 0.0f,
                    procedural_color, eraser);
            }
            procedural_reach_box(x1, y1, x1, y1, reach, cw, ch, &box_x0, &box_y0, &box_x1, &box_y1);
            if (capture) {
                if (!procedural_capture_region(pixels, cw, box_x0, box_y0, box_x1, box_y1)) return;
            }
            if (use_tool_mode) {
                render_procedural_tool_dab(pixels, cw, ch, x1, y1, 0.0f, 0.0f, radius,
                    g_brush_accept_pressure ? pNorm : 1.0f, 0.0f, 0.0f, procedural_color,
                    (float)tilt_x, (float)tilt_y, reach, coverage, textured);
            } else {
                render_procedural_dab(pixels, cw, ch, x1, y1, radius, g_brush_accept_pressure ? pNorm : 1.0f, 0.0f, 0.0f, procedural_color, eraser, tilt_x, tilt_y);
            }
            emitted = 1;
            g_last_dab_x = x1;
            g_last_dab_y = y1;
            g_dab_carry = 0.0f;
        } else if (state == 1) { // Move / drag
            float dx = x1 - g_last_dab_x;
            float dy = y1 - g_last_dab_y;
            float dist = sqrtf(dx * dx + dy * dy);

            if (dist > 0.0f) {
                float total = g_dab_carry + dist;
                int steps = (int)(total / step);
                if (steps > 0) {
                    procedural_reach_box(g_last_dab_x, g_last_dab_y, x1, y1, reach, cw, ch, &box_x0, &box_y0, &box_x1, &box_y1);
                    if (capture) {
                        if (!procedural_capture_region(pixels, cw, box_x0, box_y0, box_x1, box_y1)) return;
                    }
                    int64_t now_ns = stroke_clock_ns();
                    float dt = g_procedural_last_ns > 0 ? (float)(now_ns - g_procedural_last_ns) / 1000000000.0f : 1.0f / 60.0f;
                    if (g_stroke_replay) dt = fmaxf(0.001f, dist / 240.0f);
                    float speed = dt > 0.0001f ? total / dt : 0.0f;
                    float angle_deg = atan2f(dy, dx) * 180.0f / 3.14159265f;
                    for (int s = 0; s < steps; s++) {
                        /* Place dabs at exact arc-length multiples of step; the
                         * leftover distance is carried into the next event. */
                        float pos = (step - g_dab_carry) + (float)s * step;
                        float t = pos / dist;
                        if (t < 0.0f) t = 0.0f;
                        if (t > 1.0f) t = 1.0f;
                        float ix = g_last_dab_x + dx * t;
                        float iy = g_last_dab_y + dy * t;
                        float dab_pressure = ((float)g_procedural_last_pressure +
                            ((float)stroke_pressure - (float)g_procedural_last_pressure) * t) / 1000.0f;
                        float step_dx = dx * (step / dist);
                        float step_dy = dy * (step / dist);
                        if (use_tool_mode) {
                            render_procedural_tool_dab(pixels, cw, ch, ix, iy, step_dx, step_dy, radius,
                                g_brush_accept_pressure ? dab_pressure : 1.0f,
                                g_brush_accept_angle ? angle_deg : 0.0f,
                                g_brush_accept_speed ? speed : 0.0f, procedural_color,
                                (float)tilt_x, (float)tilt_y, reach, coverage, textured);
                        } else {
                            render_procedural_dab(pixels, cw, ch, ix, iy, radius,
                                g_brush_accept_pressure ? dab_pressure : 1.0f,
                                g_brush_accept_angle ? angle_deg : 0.0f,
                                g_brush_accept_speed ? speed : 0.0f, procedural_color, eraser, tilt_x, tilt_y);
                        }
                    }
                    g_dab_carry = total - (float)steps * step;
                    emitted = 1;
                    g_last_dab_x = x1;
                    g_last_dab_y = y1;
                    g_procedural_last_pressure = stroke_pressure;
                    g_procedural_last_ns = now_ns;
                } else {
                    g_dab_carry = total;
                    g_last_dab_x = x1;
                    g_last_dab_y = y1;
                }
            }
        } else if (state == 2) { // Up / end
            if (g_current_brush->stroke_end) {
                g_current_brush->stroke_end();
            }
            g_procedural_last_ns = 0;
            g_dab_carry = 0.0f;
        }
        if (box_x1 >= box_x0 && box_y1 >= box_y0) {
            if (capture)
                procedural_apply_region(pixels, cw, box_x0, box_y0, box_x1, box_y1, coverage, textured);
            w_stroke_dirty_add(box_x0, box_y0, box_x1, box_y1);
            if (!g_brush_revisits_stroke)
                w_mark_layer_dirty_rect(active, box_x0, box_y0, box_x1, box_y1);
        }
        if (g_brush_revisits_stroke && emitted) {
            int32_t rect[4];
            w_stroke_dirty_get(rect);
            w_mark_layer_dirty_rect(active, rect[0], rect[1], rect[2], rect[3]);
        }
        return;
    }

    // Classic Quadro stroke
    w_brush_stroke_ext_f(state, x0, y0, x1, y1, (uint32_t)color, eraser, stroke_pressure, tilt_x, tilt_y);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeExt(
    JNIEnv *env, jobject thiz,
    jint state, jfloat x0, jfloat y0, jfloat x1, jfloat y1,
    jint color, jint eraser, jint pressure, jint tilt_x, jint tilt_y) {
    stroke_record_begin(state, x0, y0, x1, y1, color, eraser, pressure, tilt_x, tilt_y);
    dispatch_recorded_stroke(env, thiz, state, x0, y0, x1, y1, color, eraser, pressure, tilt_x, tilt_y);
    stroke_record_end(state);
}

// ── Filters Suite ──

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeGetFilterCount(
    JNIEnv *env, jobject thiz) {
    return native_get_filter_count();
}

JNIEXPORT jstring JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeGetFilterInfo(
    JNIEnv *env, jobject thiz, jint idx) {
    const native_filter_t *f = native_get_filter(idx);
    if (!f || !f->get_info) return (*env)->NewStringUTF(env, "{}");
    const char *info = f->get_info();
    return (*env)->NewStringUTF(env, info ? info : "{}");
}

static uint32_t *s_filter_workspace = NULL;
static size_t s_filter_workspace_cap = 0;

JNIEXPORT jboolean JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeApplyFilter(
    JNIEnv *env, jobject thiz, jstring filter_id, jint p1, jint p2) {
    const char *id_str = (*env)->GetStringUTFChars(env, filter_id, NULL);
    const native_filter_t *filter = native_find_filter(id_str);
    (*env)->ReleaseStringUTFChars(env, filter_id, id_str);

    if (!filter || !filter->apply) return JNI_FALSE;

    int active = w_layer_get_active();
    uint32_t *pix = w_layer_get_pixels(active);
    int w = w_layer_get_width(active);
    int h = w_layer_get_height(active);

    if (!pix || w <= 0 || h <= 0) return JNI_FALSE;

    // Plugin ABI reserves scratch images immediately after the input image.
    // Engine layers only own their exact pixel allocation; never expose the
    // following layer/heap memory as scratch to a neighborhood filter.
    size_t workspace_images = strcmp(filter->id, "bloom") == 0 ? 3 : 2;
    if ((size_t)w > SIZE_MAX / (size_t)h / (workspace_images * sizeof(uint32_t))) return JNI_FALSE;
    size_t bytes = (size_t)w * (size_t)h * sizeof(uint32_t);
    size_t need = bytes * workspace_images;
    if (!s_filter_workspace || s_filter_workspace_cap < need) {
        uint32_t *next = (uint32_t*)realloc(s_filter_workspace, need);
        if (!next) return JNI_FALSE;
        s_filter_workspace = next;
        s_filter_workspace_cap = need;
    }
    uint32_t *workspace = s_filter_workspace;
    memcpy(workspace, pix, bytes);
    w_set_layer(workspace, w, h);
    filter->apply(p1, p2);
    memcpy(pix, workspace, bytes);
    w_set_layer(pix, w, h);
    w_invalidate_layers();
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerAdjustHsv(
    JNIEnv *env, jobject thiz, jint layer_idx, jint d_hue, jint d_sat, jint d_val) {
    w_layer_adjust_hsv(layer_idx, d_hue, d_sat, d_val);
}

// ── Color Picker & Eyedropper ──

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativePickColor(
    JNIEnv *env, jobject thiz, jint x, jint y, jint sample_composite) {
    uint32_t c = w_pick_color(x, y, sample_composite);
    // Convert ABGR (C) to ARGB (Android)
    uint32_t a = (c >> 24) & 0xFF;
    uint32_t b = (c >> 16) & 0xFF;
    uint32_t g = (c >> 8) & 0xFF;
    uint32_t r = c & 0xFF;
    return (jint)((a << 24) | (r << 16) | (g << 8) | b);
}

// ── Layer Operations (Full Stack) ──

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerAdd(
    JNIEnv *env, jobject thiz) {
    esenho_stroke_layer_prepare(w_layer_get_active());
    int layer=w_layer_add();
    if(layer>=0) esenho_stroke_layer_select(layer);
    return layer;
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeBeginLayerUpdate(
    JNIEnv *env, jobject thiz) {
    w_begin_layer_update();
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeEndLayerUpdate(
    JNIEnv *env, jobject thiz) {
    w_end_layer_update();
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerRestoreSlot(
    JNIEnv *env, jobject thiz, jint idx, jint width, jint height, jint visible, jint order_position) {
    (void)env; (void)thiz;
    return w_layer_restore_slot(idx, width, height, visible, order_position);
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerDuplicate(
    JNIEnv *env, jobject thiz, jint idx) {
    esenho_stroke_layer_prepare(w_layer_get_active());
    int layer=w_layer_duplicate(idx);
    if(layer>=0) {
        esenho_stroke_layer_forget(layer);
        esenho_stroke_layer_select(layer);
    }
    return layer;
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerSelect(
    JNIEnv *env, jobject thiz, jint idx) {
    esenho_stroke_layer_select(idx);
    w_layer_select(idx);
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerGetActive(
    JNIEnv *env, jobject thiz) {
    return w_layer_get_active();
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerClear(
    JNIEnv *env, jobject thiz, jint idx) {
    w_layer_clear(idx);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerDelete(
    JNIEnv *env, jobject thiz, jint idx) {
    int active=w_layer_get_active();
    esenho_stroke_layer_forget(idx);
    w_layer_delete(idx);
    if(active==idx && esenho_stroke_recording_enabled()) {
        size_t n=(size_t)get_width()*get_height();
        memset(w_get_water_map(),0,n); memset(w_get_height_map(),0,n);
        esenho_stroke_layer_select(w_layer_get_active());
    }
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerSetOpacity(
    JNIEnv *env, jobject thiz, jint idx, jint opacity) {
    w_layer_set_opacity(idx, (uint32_t)opacity);
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerGetOpacity(
    JNIEnv *env, jobject thiz, jint idx) {
    return w_layer_get_opacity(idx);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerSetVisible(
    JNIEnv *env, jobject thiz, jint idx, jint visible) {
    w_layer_set_visible(idx, visible);
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerGetVisible(
    JNIEnv *env, jobject thiz, jint idx) {
    return w_layer_get_visible(idx);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerSetBlendMode(
    JNIEnv *env, jobject thiz, jint idx, jint mode) {
    w_layer_set_blend_mode(idx, mode);
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerGetBlendMode(
    JNIEnv *env, jobject thiz, jint idx) {
    return w_layer_get_blend_mode(idx);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerSetAlphaLock(
    JNIEnv *env, jobject thiz, jint idx, jint lock) {
    w_layer_set_alpha_lock(idx, lock);
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerGetAlphaLock(
    JNIEnv *env, jobject thiz, jint idx) {
    return w_layer_get_alpha_lock(idx);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerSetClipping(
    JNIEnv *env, jobject thiz, jint idx, jint clip) {
    w_layer_set_clipping(idx, clip);
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerGetClipping(
    JNIEnv *env, jobject thiz, jint idx) {
    return w_layer_get_clipping(idx);
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerMoveUp(
    JNIEnv *env, jobject thiz, jint idx) {
    return w_layer_move_up(idx);
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerMoveDown(
    JNIEnv *env, jobject thiz, jint idx) {
    return w_layer_move_down(idx);
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerMergeDown(
    JNIEnv *env, jobject thiz, jint idx) {
    int source=idx<0?w_layer_get_active():idx;
    int layer=w_layer_merge_down(idx);
    if(layer>=0) {
        esenho_stroke_layer_forget(source);
        esenho_stroke_layer_select(layer);
    }
    return layer;
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerResize(
    JNIEnv *env, jobject thiz, jint idx, jint width, jint height, jint resample) {
    return w_layer_resize(idx, width, height, resample);
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerGetWidth(
    JNIEnv *env, jobject thiz, jint idx) {
    return w_layer_get_width(idx);
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerGetHeight(
    JNIEnv *env, jobject thiz, jint idx) {
    return w_layer_get_height(idx);
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerGetCount(
    JNIEnv *env, jobject thiz) {
    return w_layer_get_order_count();
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerGetOrder(
    JNIEnv *env, jobject thiz, jint pos) {
    return w_layer_get_order(pos);
}

// ── Shapes, Canvas Allocation & Rendering ──

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeBrushSetParam(
    JNIEnv *env, jobject thiz, jint param_id, jint val) {
    if (param_id == 1) val = val < 1 ? 1 : (val > 100 ? 100 : val);
    w_brush_set_param(param_id, val);
    if (param_id == 4) g_procedural_flow = fminf(1.0f, fmaxf(0.0f, val / 100.0f));
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeBrushSetType(
    JNIEnv *env, jobject thiz, jint type) {
    w_brush_set_type(type);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeBrushSetShape(
    JNIEnv *env, jobject thiz, jint shape) {
    w_brush_set_shape(shape);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeBrushReset(
    JNIEnv *env, jobject thiz) {
    w_brush_reset();
    g_procedural_flow = 1.0f;
    g_procedural_opacity = 1.0f;
    g_procedural_spacing = -1.0f;
    g_current_brush = NULL;
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeSelectShape(
    JNIEnv *env, jobject thiz, jstring shape_name) {
    if (!shape_name) {
        w_brush_select_shape_by_name("circle");
        return 0;
    }
    const char *name = (*env)->GetStringUTFChars(env, shape_name, NULL);
    int32_t slot = w_shape_find_or_create(name);
    w_brush_select_shape_by_name(name);
    (*env)->ReleaseStringUTFChars(env, shape_name, name);
    return slot;
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeSelectTexture(
    JNIEnv *env, jobject thiz, jstring tex_name) {
    if (!tex_name) {
        w_brush_select_texture_by_name("none");
        return -1;
    }
    const char *name = (*env)->GetStringUTFChars(env, tex_name, NULL);
    int32_t slot = w_texture_find_or_create(name);
    w_brush_select_texture_by_name(name);
    (*env)->ReleaseStringUTFChars(env, tex_name, name);
    return slot;
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeCreateBrushAsset(
    JNIEnv *env, jobject thiz, jobject bitmap) {
    AndroidBitmapInfo info;
    void *source = NULL;
    if (!bitmap || AndroidBitmap_getInfo(env, bitmap, &info) < 0 ||
        info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 || info.width == 0 || info.height == 0 ||
        (uint64_t)info.width * (uint64_t)info.height > 4194304ULL) return -1;
    if (AndroidBitmap_lockPixels(env, bitmap, &source) < 0 || !source) return -1;

    int32_t slot = w_texture_create((int32_t)info.width, (int32_t)info.height);
    uint32_t *destination = slot >= 0 ? w_texture_get_pixels(slot) : NULL;
    if (destination) {
        for (uint32_t y = 0; y < info.height; y++) {
            const void *row = (const uint8_t *)source + (size_t)y * info.stride;
            memcpy(destination + (size_t)y * info.width, row, (size_t)info.width * sizeof(uint32_t));
        }
    } else {
        slot = -1;
    }
    AndroidBitmap_unlockPixels(env, bitmap);
    return slot;
}

/* Quadro stores straight RGBA; Android/Desktop Bitmaps expose premultiplied RGBA. */
static inline uint32_t premul_rgba_pixel(uint32_t p) {
    uint32_t a = (p >> 24) & 0xFFu;
    if (a == 255u) return p;
    if (a == 0u) return 0u;
    uint32_t r = ((p & 0xFFu) * a + 127u) / 255u;
    uint32_t g = (((p >> 8) & 0xFFu) * a + 127u) / 255u;
    uint32_t b = (((p >> 16) & 0xFFu) * a + 127u) / 255u;
    return (a << 24) | (b << 16) | (g << 8) | r;
}

static inline uint32_t unpremul_rgba_pixel(uint32_t p) {
    uint32_t a = (p >> 24) & 0xFFu;
    if (a == 255u) return p;
    if (a == 0u) return 0u;
    uint32_t half = a / 2u;
    uint32_t r = ((p & 0xFFu) * 255u + half) / a;
    uint32_t g = (((p >> 8) & 0xFFu) * 255u + half) / a;
    uint32_t b = (((p >> 16) & 0xFFu) * 255u + half) / a;
    if (r > 255u) r = 255u;
    if (g > 255u) g = 255u;
    if (b > 255u) b = 255u;
    return (a << 24) | (b << 16) | (g << 8) | r;
}

JNIEXPORT jboolean JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeRenderToBitmap(
    JNIEnv *env, jobject thiz, jobject bitmap) {
    AndroidBitmapInfo info;
    void *pixels = NULL;

    if (AndroidBitmap_getInfo(env, bitmap, &info) < 0) {
        LOGE("Failed to get bitmap info");
        return JNI_FALSE;
    }

    if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
        LOGE("Bitmap format must be RGBA_8888");
        return JNI_FALSE;
    }

    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) < 0) {
        LOGE("Failed to lock bitmap pixels");
        return JNI_FALSE;
    }

    uint32_t *comp_pixels = w_render();
    if (comp_pixels != NULL && pixels != NULL) {
        int doc_w = get_width();
        int doc_h = get_height();
        int copy_w = ((int)info.width < doc_w) ? (int)info.width : doc_w;
        int copy_h = ((int)info.height < doc_h) ? (int)info.height : doc_h;

        for (int y = 0; y < copy_h; y++) {
            uint32_t *dst_row = (uint32_t *)((char *)pixels + y * info.stride);
            const uint32_t *src_row = comp_pixels + y * doc_w;
            for (int x = 0; x < copy_w; x++) dst_row[x] = premul_rgba_pixel(src_row[x]);
        }
    }

    AndroidBitmap_unlockPixels(env, bitmap);
    return JNI_TRUE;
}

JNIEXPORT jlong JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeDisplayVersion(
    JNIEnv *env, jobject thiz) {
    return (jlong)w_display_version();
}

JNIEXPORT jboolean JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeRenderDisplayBitmap(
    JNIEnv *env, jobject thiz, jobject bitmap, jlong previous_version) {
    AndroidBitmapInfo info;
    void *pixels = NULL;
    if (AndroidBitmap_getInfo(env, bitmap, &info) < 0 ||
        info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) return JNI_FALSE;
    uint32_t *src = w_render();
    if (!src) return JNI_FALSE;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) < 0) return JNI_FALSE;
    if (!pixels) {
        AndroidBitmap_unlockPixels(env, bitmap);
        return JNI_FALSE;
    }
    int width = get_width(), height = get_height();
    int x0 = 0, y0 = 0, x1 = width - 1, y1 = height - 1;
    // Another size may have consumed some edits since this bitmap's last
    // copy. In that case refresh it from the already composited surface.
    if (w_can_copy_dirty((uint64_t)previous_version)) {
        x0 = w_get_dirty_x0(); y0 = w_get_dirty_y0();
        x1 = w_get_dirty_x1(); y1 = w_get_dirty_y1();
    }
    if ((int)info.width <= width && (int)info.height <= height &&
        ((int)info.width != width || (int)info.height != height)) {
        // Map dirty source bounds to all reduced pixels whose area overlaps.
        int dx0=(int)((int64_t)x0*info.width/width);
        int dy0=(int)((int64_t)y0*info.height/height);
        int dx1=(int)(((int64_t)(x1+1)*info.width+width-1)/width)-1;
        int dy1=(int)(((int64_t)(y1+1)*info.height+height-1)/height)-1;
        w_viewport_reduce(src,width,height,pixels,info.width,info.height,info.stride,dx0,dy0,dx1,dy1);
        // w_render() is the opaque checkerboard composite, so every averaged
        // pixel has alpha 255 and straight/premultiplied bytes are identical.
        x0=dx0; y0=dy0; x1=dx1; y1=dy1;
    } else {
        if (x1 >= (int)info.width) x1 = (int)info.width - 1;
        if (y1 >= (int)info.height) y1 = (int)info.height - 1;
        // The checkerboard makes the flattened display opaque, so its
        // straight and premultiplied bytes are identical.
        for (int y = y0; y <= y1 && x0 <= x1; ++y) {
            uint32_t *dst_row = (uint32_t *)((char *)pixels + (size_t)y * info.stride);
            const uint32_t *src_row = src + (size_t)y * width;
            memcpy(dst_row + x0, src_row + x0, (size_t)(x1 - x0 + 1) * sizeof(uint32_t));
        }
    }
#ifdef ESENHO_DESKTOP_BITMAP
    if (AndroidBitmap_unlockPixelsRect(env, bitmap, x0, y0, x1, y1) < 0) return JNI_FALSE;
#else
    if (AndroidBitmap_unlockPixels(env, bitmap) < 0) return JNI_FALSE;
#endif
    w_clear_dirty_bounds();
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerGetBitmap(
    JNIEnv *env, jobject thiz, jint layer_idx, jobject bitmap) {
    AndroidBitmapInfo info;
    void *pixels = NULL;

    if (AndroidBitmap_getInfo(env, bitmap, &info) < 0) return JNI_FALSE;
    if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) return JNI_FALSE;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) < 0) return JNI_FALSE;

    int active = (layer_idx >= 0) ? layer_idx : w_layer_get_active();
    uint32_t *layer_pixels = w_layer_get_pixels(active);
    int lw = w_layer_get_width(active);
    int lh = w_layer_get_height(active);

    if (layer_pixels != NULL && pixels != NULL && lw > 0 && lh > 0) {
        int copy_w = ((int)info.width < lw) ? (int)info.width : lw;
        int copy_h = ((int)info.height < lh) ? (int)info.height : lh;
        for (int y = 0; y < copy_h; y++) {
            uint32_t *dst_row = (uint32_t *)((char *)pixels + y * info.stride);
            const uint32_t *src_row = layer_pixels + y * lw;
            for (int x = 0; x < copy_w; x++) dst_row[x] = premul_rgba_pixel(src_row[x]);
        }
    }

    AndroidBitmap_unlockPixels(env, bitmap);
    return JNI_TRUE;
}

// Project caches use explicit R,G,B,A bytes; never pass through a Bitmap or
// assume host byte order. Include RGB under alpha zero for an exact round trip.
JNIEXPORT jbyteArray JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerGetRgba(
    JNIEnv *env, jobject thiz, jint layer_idx) {
    uint32_t *pixels = w_layer_get_pixels(layer_idx);
    int width = w_layer_get_width(layer_idx), height = w_layer_get_height(layer_idx);
    if (!pixels || width <= 0 || height <= 0 || (int64_t)width * height > INT32_MAX / 4) return NULL;
    jsize size = (jsize)((int64_t)width * height * 4);
    jbyteArray result = (*env)->NewByteArray(env, size);
    if (!result) return NULL;
    jbyte *bytes = (*env)->GetByteArrayElements(env, result, NULL);
    if (!bytes) return NULL;
    for (jsize i = 0; i < size / 4; ++i) {
        uint32_t pixel = pixels[i];
        for (int channel = 0; channel < 4; ++channel) bytes[4*i+channel] = (jbyte)(pixel >> (8*channel));
    }
    (*env)->ReleaseByteArrayElements(env, result, bytes, 0);
    return result;
}

JNIEXPORT jboolean JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerSetRgba(
    JNIEnv *env, jobject thiz, jint layer_idx, jbyteArray rgba) {
    uint32_t *pixels = w_layer_get_pixels(layer_idx);
    int width = w_layer_get_width(layer_idx), height = w_layer_get_height(layer_idx);
    if (!rgba || !pixels || width <= 0 || height <= 0 || (int64_t)width * height > INT32_MAX / 4 ||
        (*env)->GetArrayLength(env, rgba) != (int64_t)width * height * 4) return JNI_FALSE;
    jbyte *bytes = (*env)->GetByteArrayElements(env, rgba, NULL);
    if (!bytes) return JNI_FALSE;
    jsize count = (jsize)((int64_t)width * height);
    for (jsize i = 0; i < count; ++i) {
        uint32_t pixel = 0;
        for (int channel = 0; channel < 4; ++channel) pixel |= (uint32_t)(uint8_t)bytes[4*i+channel] << (8*channel);
        pixels[i] = pixel;
    }
    (*env)->ReleaseByteArrayElements(env, rgba, bytes, JNI_ABORT);
    w_mark_layer_dirty_rect(layer_idx, 0, 0, width - 1, height - 1);
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerGetBitmapRegion(
    JNIEnv *env, jobject thiz, jint layer_idx, jobject bitmap,
    jint x0, jint y0, jint x1, jint y1) {
    (void)thiz;
    AndroidBitmapInfo info;
    void *pixels = NULL;
    if (AndroidBitmap_getInfo(env, bitmap, &info) < 0 || info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 ||
        AndroidBitmap_lockPixels(env, bitmap, &pixels) < 0) return JNI_FALSE;
    int active = layer_idx >= 0 ? layer_idx : w_layer_get_active();
    uint32_t *source = w_layer_get_pixels(active);
    int width = w_layer_get_width(active), height = w_layer_get_height(active);
    if (!source || !pixels || info.width != width || info.height != height ||
        x0 < 0 || y0 < 0 || x1 < x0 || y1 < y0 || x1 >= width || y1 >= height) {
        AndroidBitmap_unlockPixels(env, bitmap);
        return JNI_FALSE;
    }
    for (int y = y0; y <= y1; ++y) {
        uint32_t *destination = (uint32_t *)((char *)pixels + (size_t)y * info.stride);
        const uint32_t *source_row = source + (size_t)y * width;
        for (int x = x0; x <= x1; ++x) destination[x] = premul_rgba_pixel(source_row[x]);
    }
    AndroidBitmap_unlockPixels(env, bitmap);
    return JNI_TRUE;
}

JNIEXPORT jintArray JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeDirtyRect(
    JNIEnv *env, jobject thiz) {
    (void)thiz;
    jint rect[4];
    w_stroke_dirty_get(rect);
    jintArray result = (*env)->NewIntArray(env, 4);
    if (result) (*env)->SetIntArrayRegion(env, result, 0, 4, rect);
    return result;
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeDrawLine(
    JNIEnv *env, jobject thiz, jint x0, jint y0, jint x1, jint y1, jint color) {
    w_draw_line(x0, y0, x1, y1, (uint32_t)color);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeDrawRect(
    JNIEnv *env, jobject thiz, jint x, jint y, jint w, jint h, jint color) {
    w_draw_rect(x, y, w, h, (uint32_t)color);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeDrawCircle(
    JNIEnv *env, jobject thiz, jint cx, jint cy, jint r, jint color) {
    w_draw_circle(cx, cy, r, (uint32_t)color);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeDrawAffineShape(
    JNIEnv *env, jobject thiz, jfloat x0, jfloat y0, jfloat x1, jfloat y1,
    jfloatArray matrix, jboolean ellipse, jboolean erase, jint color) {
    if (!matrix || (*env)->GetArrayLength(env, matrix) != 6) return;
    float values[6];
    (*env)->GetFloatArrayRegion(env, matrix, 0, 6, values);
    w_draw_affine_shape(x0, y0, x1, y1, values, ellipse, erase, (uint32_t)color);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeDrawEllipse(
    JNIEnv *env, jobject thiz, jint cx, jint cy, jint rx, jint ry, jint color) {
    w_draw_ellipse(cx, cy, rx, ry, (uint32_t)color);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeEraseRect(
    JNIEnv *env, jobject thiz, jint x, jint y, jint w, jint h) {
    w_erase_rect(x, y, w, h);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeEraseEllipse(
    JNIEnv *env, jobject thiz, jint cx, jint cy, jint rx, jint ry) {
    w_erase_ellipse(cx, cy, rx, ry);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeDrawGrid(
    JNIEnv *env, jobject thiz, jint step, jint color) {
    w_draw_grid(step, (uint32_t)color);
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeHasDirtyRect(
    JNIEnv *env, jobject thiz) {
    return w_has_dirty_rect();
}

JNIEXPORT jboolean JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeGetDirtyRect(
    JNIEnv *env, jobject thiz, jintArray out) {
    if (!out || (*env)->GetArrayLength(env, out) < 4 || !w_has_dirty_rect()) return JNI_FALSE;
    jint bounds[4] = {
        w_get_dirty_x0(), w_get_dirty_y0(),
        w_get_dirty_x1(), w_get_dirty_y1()
    };
    (*env)->SetIntArrayRegion(env, out, 0, 4, bounds);
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeClearDirtyBounds(
    JNIEnv *env, jobject thiz) {
    w_clear_dirty_bounds();
}

// ── Selection JNI Bindings ──

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeSelectRect(
    JNIEnv *env, jobject thiz, jint x, jint y, jint w, jint h, jint op_mode) {
    w_select_rect(x, y, w, h, op_mode);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeSelectEllipse(
    JNIEnv *env, jobject thiz, jint x, jint y, jint w, jint h, jint op_mode) {
    w_select_ellipse(x, y, w, h, op_mode);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeSelectLasso(
    JNIEnv *env, jobject thiz, jintArray points_xy, jint point_count, jint op_mode) {
    if (!points_xy || point_count < 3) return;
    jint *pts = (*env)->GetIntArrayElements(env, points_xy, NULL);
    if (pts) {
        w_select_lasso(pts, point_count, op_mode);
        (*env)->ReleaseIntArrayElements(env, points_xy, pts, JNI_ABORT);
    }
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeSelectBrushMask(
    JNIEnv *env, jobject thiz, jintArray points_xy, jint point_count, jint radius, jint op_mode) {
    if (!points_xy || point_count <= 0) return;
    jint *pts = (*env)->GetIntArrayElements(env, points_xy, NULL);
    if (pts) {
        w_select_brush(pts, point_count, radius, op_mode);
        (*env)->ReleaseIntArrayElements(env, points_xy, pts, JNI_ABORT);
    }
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeSelectApplyMask(
    JNIEnv *env, jobject thiz, jbyteArray mask, jint x, jint y, jint w, jint h, jint op_mode) {
    if (!mask || w <= 0 || h <= 0 || (int64_t)w * h > INT32_MAX) return;
    jsize len = (*env)->GetArrayLength(env, mask);
    if ((int64_t)w * h > len) return;
    jbyte *bytes = (*env)->GetByteArrayElements(env, mask, NULL);
    if (!bytes) return;
    w_select_apply_mask((const uint8_t*)bytes, x, y, w, h, op_mode);
    (*env)->ReleaseByteArrayElements(env, mask, bytes, JNI_ABORT);
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeGetSelectionScratchLayer(
    JNIEnv *env, jobject thiz) {
    return w_get_selection_scratch_layer();
}

JNIEXPORT jint JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeSelectWand(
    JNIEnv *env, jobject thiz, jint layer_idx, jint seed_x, jint seed_y, jint tolerance, jint contiguous, jint op_mode) {
    return w_select_wand(layer_idx, seed_x, seed_y, tolerance, contiguous, op_mode);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeSelectAll(
    JNIEnv *env, jobject thiz, jint op_mode) {
    w_select_all(op_mode);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeSelectClear(
    JNIEnv *env, jobject thiz) {
    w_select_clear();
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeSelectInvert(
    JNIEnv *env, jobject thiz) {
    w_select_invert();
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeSelectFeather(
    JNIEnv *env, jobject thiz, jint radius) {
    w_select_feather(radius);
}

JNIEXPORT jboolean JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeSelectGetInfo(
    JNIEnv *env, jobject thiz, jintArray out_words) {
    if (!out_words) return JNI_FALSE;
    jsize len = (*env)->GetArrayLength(env, out_words);
    if (len < 5) return JNI_FALSE;
    int32_t buf[6] = {0};
    int res = w_select_get_info(buf);
    if (res) {
        int count = (len >= 6) ? 6 : 5;
        (*env)->SetIntArrayRegion(env, out_words, 0, count, buf);
        return JNI_TRUE;
    }
    return JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeSelectGetMask(
    JNIEnv *env, jobject thiz, jbyteArray out_buffer) {
    if (!out_buffer) return JNI_FALSE;
    jsize len = (*env)->GetArrayLength(env, out_buffer);
    if (len <= 0) return JNI_FALSE;
    jbyte *buf = (*env)->GetByteArrayElements(env, out_buffer, NULL);
    if (!buf) return JNI_FALSE;
    int32_t copied = w_select_get_mask((uint8_t*)buf, (uint32_t)len);
    (*env)->ReleaseByteArrayElements(env, out_buffer, buf, 0);
    return (copied > 0) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeClearSelectedPixels(
    JNIEnv *env, jobject thiz) {
    int32_t info[6] = {0};
    if (w_select_get_info(info) && info[0]) {
        int active = w_layer_get_active();
        uint32_t *pix = w_layer_get_pixels(active);
        int lw = w_layer_get_width(active);
        int lh = w_layer_get_height(active);
        int cx = info[1], cy = info[2], cw = info[3], ch = info[4];
        int has_mask = info[5];
        uint8_t *mask = (has_mask) ? w_select_get_mask_ptr() : NULL;
        if (pix && lw > 0 && lh > 0 && cw > 0 && ch > 0) {
            for (int y = 0; y < ch; y++) {
                int py = cy + y;
                if (py < 0 || py >= lh) continue;
                for (int x = 0; x < cw; x++) {
                    int px = cx + x;
                    if (px < 0 || px >= lw) continue;
                    if (has_mask && mask) {
                        if (mask[y * cw + x] == 0) continue;
                    }
                    pix[py * lw + px] = 0;
                }
            }
            w_mark_layer_dirty_rect(active, cx, cy, cx + cw - 1, cy + ch - 1);
        }
    }
}

// ── Transform & Flip JNI Bindings ──

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerFlipH(
    JNIEnv *env, jobject thiz, jint layer_idx) {
    w_layer_flip_h(layer_idx);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerFlipV(
    JNIEnv *env, jobject thiz, jint layer_idx) {
    w_layer_flip_v(layer_idx);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeCanvasFlipH(
    JNIEnv *env, jobject thiz) {
    int count = w_layer_get_order_count();
    for (int i = 0; i < count; i++) {
        int idx = w_layer_get_order(i);
        w_layer_flip_h(idx);
    }
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeCanvasFlipV(
    JNIEnv *env, jobject thiz) {
    int count = w_layer_get_order_count();
    for (int i = 0; i < count; i++) {
        int idx = w_layer_get_order(i);
        w_layer_flip_v(idx);
    }
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeMergeCelBitmaps(
    JNIEnv *env, jobject thiz, jobject out_bitmap, jobject dest_bitmap, jobject src_bitmap,
    jint source_opacity, jint blend_mode, jboolean clip_to_dest) {
    AndroidBitmapInfo out_info, dest_info, src_info;
    void *out_pixels = NULL;
    void *dest_pixels = NULL;
    void *src_pixels = NULL;
    int have_out = 0, have_dest = 0, have_src = 0;

    if (AndroidBitmap_getInfo(env, out_bitmap, &out_info) < 0) return;
    if (out_info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) return;
    if (AndroidBitmap_lockPixels(env, out_bitmap, &out_pixels) < 0 || !out_pixels) return;
    have_out = 1;

    if (dest_bitmap) {
        if (AndroidBitmap_getInfo(env, dest_bitmap, &dest_info) >= 0 &&
            dest_info.format == ANDROID_BITMAP_FORMAT_RGBA_8888 &&
            AndroidBitmap_lockPixels(env, dest_bitmap, &dest_pixels) >= 0 && dest_pixels) {
            have_dest = 1;
        }
    }
    if (src_bitmap) {
        if (AndroidBitmap_getInfo(env, src_bitmap, &src_info) >= 0 &&
            src_info.format == ANDROID_BITMAP_FORMAT_RGBA_8888 &&
            AndroidBitmap_lockPixels(env, src_bitmap, &src_pixels) >= 0 && src_pixels) {
            have_src = 1;
        }
    }

    size_t dest_count = have_dest ? (size_t)dest_info.width * dest_info.height : 0;
    size_t src_count = have_src ? (size_t)src_info.width * src_info.height : 0;
    uint32_t *dest_straight = dest_count ? malloc(dest_count * sizeof(uint32_t)) : NULL;
    uint32_t *src_straight = src_count ? malloc(src_count * sizeof(uint32_t)) : NULL;
    if ((dest_count && !dest_straight) || (src_count && !src_straight)) {
        free(dest_straight);
        free(src_straight);
        if (have_src) AndroidBitmap_unlockPixels(env, src_bitmap);
        if (have_dest) AndroidBitmap_unlockPixels(env, dest_bitmap);
        if (have_out) AndroidBitmap_unlockPixels(env, out_bitmap);
        return;
    }
    if (dest_straight) {
        const uint32_t *dpx = (const uint32_t *)dest_pixels;
        for (size_t i = 0; i < dest_count; i++) dest_straight[i] = unpremul_rgba_pixel(dpx[i]);
    }
    if (src_straight) {
        const uint32_t *spx = (const uint32_t *)src_pixels;
        for (size_t i = 0; i < src_count; i++) src_straight[i] = unpremul_rgba_pixel(spx[i]);
    }

    w_merge_cel_pixels(
        (uint32_t *)out_pixels, (int32_t)out_info.width, (int32_t)out_info.height,
        dest_straight,
        have_dest ? (int32_t)dest_info.width : 0,
        have_dest ? (int32_t)dest_info.height : 0,
        src_straight,
        have_src ? (int32_t)src_info.width : 0,
        have_src ? (int32_t)src_info.height : 0,
        (uint8_t)(source_opacity < 0 ? 0 : (source_opacity > 255 ? 255 : source_opacity)),
        (uint8_t)(blend_mode < 0 ? 0 : blend_mode),
        (uint8_t)(clip_to_dest ? 1 : 0));

    size_t out_count = (size_t)out_info.width * out_info.height;
    uint32_t *opx = (uint32_t *)out_pixels;
    for (size_t i = 0; i < out_count; i++) opx[i] = premul_rgba_pixel(opx[i]);
    free(dest_straight);
    free(src_straight);

    if (have_src) AndroidBitmap_unlockPixels(env, src_bitmap);
    if (have_dest) AndroidBitmap_unlockPixels(env, dest_bitmap);
    if (have_out) AndroidBitmap_unlockPixels(env, out_bitmap);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeLayerDrawBitmap(
    JNIEnv *env, jobject thiz, jint layer_idx, jobject bitmap, jint dst_x, jint dst_y, jint dst_w, jint dst_h) {
    AndroidBitmapInfo info;
    void *src_pixels = NULL;

    if (AndroidBitmap_getInfo(env, bitmap, &info) < 0) return;
    if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) return;
    if (AndroidBitmap_lockPixels(env, bitmap, &src_pixels) < 0) return;

    int active = (layer_idx >= 0) ? layer_idx : w_layer_get_active();
    uint32_t *layer_pixels = w_layer_get_pixels(active);
    int lw = w_layer_get_width(active);
    int lh = w_layer_get_height(active);

    if (layer_pixels && lw > 0 && lh > 0 && src_pixels && dst_w > 0 && dst_h > 0) {
        int src_w = (int)info.width;
        int src_h = (int)info.height;
        for (int y = 0; y < dst_h; y++) {
            int py = dst_y + y;
            if (py < 0 || py >= lh) continue;
            int sy = (y * src_h) / dst_h;
            if (sy < 0) sy = 0; if (sy >= src_h) sy = src_h - 1;
            uint32_t *src_row = (uint32_t *)((char *)src_pixels + sy * info.stride);
            uint32_t *dst_row = layer_pixels + py * lw;

            for (int x = 0; x < dst_w; x++) {
                int px = dst_x + x;
                if (px < 0 || px >= lw) continue;
                int sx = (x * src_w) / dst_w;
                if (sx < 0) sx = 0; if (sx >= src_w) sx = src_w - 1;
                uint32_t sp = src_row[sx];
                uint32_t sa = (sp >> 24) & 0xFF;
                if (sa == 255) {
                    dst_row[px] = sp;
                } else if (sa > 0) {
                    // Android/Desktop Bitmaps expose premultiplied RGBA, whereas
                    // quadro.c layers store straight RGBA. Convert source to
                    // straight RGBA before Porter-Duff source-over compositing.
                    uint32_t src_straight = unpremul_rgba_pixel(sp);
                    uint32_t sr = src_straight & 0xFFu;
                    uint32_t sg = (src_straight >> 8) & 0xFFu;
                    uint32_t sb = (src_straight >> 16) & 0xFFu;
                    uint32_t dp = dst_row[px];
                    uint32_t da = (dp >> 24) & 0xFFu;
                    uint32_t inv_sa = 255u - sa;
                    uint32_t da_w = (da * inv_sa + 127u) / 255u;
                    uint32_t out_a = sa + da_w;
                    if (out_a > 0u) {
                        uint32_t dr = dp & 0xFFu, dg = (dp >> 8) & 0xFFu, db = (dp >> 16) & 0xFFu;
                        uint32_t half = out_a / 2u;
                        uint32_t out_r = (sr * sa + dr * da_w + half) / out_a;
                        uint32_t out_g = (sg * sa + dg * da_w + half) / out_a;
                        uint32_t out_b = (sb * sa + db * da_w + half) / out_a;
                        if (out_r > 255u) out_r = 255u;
                        if (out_g > 255u) out_g = 255u;
                        if (out_b > 255u) out_b = 255u;
                        dst_row[px] = (out_a << 24) | (out_b << 16) | (out_g << 8) | out_r;
                    }
                }
            }
        }
        w_mark_layer_dirty_rect(active, dst_x, dst_y, dst_x + dst_w - 1, dst_y + dst_h - 1);
    }
    AndroidBitmap_unlockPixels(env, bitmap);
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeDryAllWater(
    JNIEnv *env, jobject thiz) {
    (void)env; (void)thiz;
    w_dry_all_water();
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStepWaterDiffusion(
    JNIEnv *env, jobject thiz, jint steps) {
    (void)env; (void)thiz;
    w_step_water_diffusion(steps);
}

void esenho_wasm_get_host(esenho_wasm_host_t *out) {
    if (!out) return;
    out->brush_size = g_brush_size;
    out->procedural_spacing = g_procedural_spacing;
    out->procedural_opacity = g_procedural_opacity;
    out->procedural_flow = g_procedural_flow;
    out->procedural_symmetry = g_procedural_symmetry;
    out->stroke_replay = g_stroke_replay;
    out->map_pressure = mapped_pressure;
    out->capture_region = procedural_capture_region;
    out->apply_region = procedural_apply_region;
    out->reach_box = procedural_reach_box;
}

/* Private bridge state stays private; the removable shadow recorder lives here. */
#include "esenho_stroke_recorder_impl.h"

/* Read the portable first effective brush snapshot without changing editor state.
 * The numeric field map follows core snapshot v1; the version is checked first. */
JNIEXPORT jstring JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeObjectAppearance(
        JNIEnv *env, jobject self, jint index) {
    const esenho_stroke_object_t *s=index<0?NULL:esenho_stroke_recording_get((size_t)index);
    if(!s || !s->sample_count || !s->samples[0].core) return NULL;
    const esenho_stroke_sample_t *sample=&s->samples[0];
    uint8_t portable[1024]; size_t bytes=w_brush_snapshot_export(sample->core,portable,sizeof(portable));
    if(!bytes || bytes>sizeof(portable)) return NULL;
    ep_io io={.data=portable,.size=bytes,.reading=1};
    if(ep_u32(&io,0)!=1) return NULL;
    static const int ids[]={15,1,2,3,4,5,6,7,8,10,11,12,9,13,16,17,19,20,21,22,23,24,25,26,27,28,29,30,31,32,33,34,36,37,38,39,40,41,42,50,51,52,53,54,55,56,57};
    int params[78]={0};
    for(size_t i=0;i<sizeof(ids)/sizeof(ids[0]);i++) params[ids[i]]=ep_i32(&io,0);
    ep_u32(&io,0); ep_i32(&io,0); ep_i32(&io,0);
    for(int i=0;i<20;i++) params[58+i]=ep_i32(&io,0);
    for(int i=0;i<11;i++) ep_u32(&io,0); /* material floats/seed/started */
    char assets[3][64]={{0}};
    for(int i=0;i<3;i++) ep_string(&io,assets[i],sizeof(assets[i]));
    if(io.failed) return NULL;
    if(strcmp(s->brush_id,"classic") && strcmp(s->brush_id,"parametric")) {
        params[1]=(int)lroundf(sample->host.size);
        params[2]=(int)lroundf(sample->host.opacity*100);
        params[4]=(int)lroundf(sample->host.flow*100);
        params[5]=(int)lroundf(sample->host.spacing*100);
    }
    char output[8192]; size_t at=0;
    at+=snprintf(output+at,sizeof(output)-at,"{\"brush\":\"%s\",\"color\":%d,\"surface\":%d,\"seed\":%u,\"pressureMin\":%d,\"pressureMax\":%d,\"pressureCurve\":\"",
        s->brush_id,sample->color,s->surface,s->seed,sample->host.pressure_min,sample->host.pressure_max);
    static const char *curves[]={"linear","soft","hard","s-curve"};
    if(sample->host.pressure_curve==4) at+=snprintf(output+at,sizeof(output)-at,"%.8g",sample->host.gamma);
    else at+=snprintf(output+at,sizeof(output)-at,"%s",curves[sample->host.pressure_curve>=0 && sample->host.pressure_curve<4?sample->host.pressure_curve:0]);
    at+=snprintf(output+at,sizeof(output)-at,"\",\"eraser\":%s,\"assets\":[",sample->eraser?"true":"false");
    for(int i=0;i<3;i++) {
        at+=snprintf(output+at,sizeof(output)-at,"%s\"",i?",":"");
        for(const unsigned char *p=(unsigned char*)assets[i];*p;p++) {
            if(*p=='"' || *p=='\\') output[at++]='\\';
            if(*p<32 || *p>=127) at+=snprintf(output+at,sizeof(output)-at,"\\u%04x",*p);
            else output[at++]=(char)*p;
        }
        output[at++]='"';
    }
    at+=snprintf(output+at,sizeof(output)-at,"],\"params\":[");
    for(int i=0;i<78;i++) at+=snprintf(output+at,sizeof(output)-at,"%s%d",i?",":"",params[i]);
    at+=snprintf(output+at,sizeof(output)-at,"],\"pluginParams\":[");
    for(int i=0;i<sample->host.param_count && i<ESENHO_STROKE_MAX_PARAMS;i++) at+=snprintf(output+at,sizeof(output)-at,"%s%d",i?",":"",sample->host.params[i]);
    snprintf(output+at,sizeof(output)-at,"]}");
    return (*env)->NewStringUTF(env,output);
}

JNIEXPORT jint JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeReplayExportCount(JNIEnv *env,jobject self) {
    return esenho_stroke_export_count();
}
JNIEXPORT jboolean JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeReplayExportFrame(JNIEnv *env,jobject self,jobject bitmap,jint percent,jint prefix) {
    AndroidBitmapInfo info;void *pixels=NULL;
    if(percent<1 || percent>400) return JNI_FALSE;
    int width=fmax(1,(int64_t)get_width()*percent/100),height=fmax(1,(int64_t)get_height()*percent/100);
    if(AndroidBitmap_getInfo(env,bitmap,&info)<0 || info.format!=ANDROID_BITMAP_FORMAT_RGBA_8888 ||
       info.width!=width || info.height!=height || (size_t)info.width*info.height>4194304)return JNI_FALSE;
    size_t n=(size_t)info.width*info.height;uint32_t *rgba=malloc(n*4);if(!rgba)return JNI_FALSE;
    int ok=esenho_stroke_export_frame(percent,prefix,rgba,n);
    if(ok) {
        ok=AndroidBitmap_lockPixels(env,bitmap,&pixels)>=0;
        if(ok) {
            if(!pixels)ok=0;
            else for(uint32_t y=0;y<info.height;y++)for(uint32_t x=0;x<info.width;x++)
                ((uint32_t*)((uint8_t*)pixels+y*info.stride))[x]=premul_rgba_pixel(rgba[(size_t)y*info.width+x]);
            AndroidBitmap_unlockPixels(env,bitmap);
        }
    }
    free(rgba);return ok?JNI_TRUE:JNI_FALSE;
}
