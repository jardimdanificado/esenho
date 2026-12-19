/**
 * Zero-JNI Wagnostic-style core runtime extracted from android/app/src/main/cpp/esenho_jni.c.
 *
 * Keeps identical math, dispatch, capture/apply coverage, surface contact,
 * symmetry, pressure mapping, filter workspace allocation, undo/redo snapshots,
 * and guide kernel replay — with zero JNI/Android dependencies.
 */

#include "esenho_core.h"
#include "quadro.h"
#include "quadro_brush_context.h"
#include "quadro_brush_coverage.h"
#include "quadro_brush_realism.h"
#include "esenho_surface.h"
#include "esenho_plugins_registry.h"

#include <limits.h>
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

extern void w_init(uint32_t width, uint32_t height);
extern void w_resize(uint32_t width, uint32_t height);
extern void w_brush_stroke_ext_f(int32_t state, float x0, float y0, float x1, float y1, uint32_t color, int32_t eraser, int32_t pressure, int32_t tilt_x, int32_t tilt_y);
extern void w_brush_set_param(int32_t param_id, int32_t val);
extern void w_brush_set_type(int32_t type);
extern void w_brush_set_shape(int32_t shape);
extern void w_brush_reset(void);
extern void w_brush_select_shape_by_name(const char *name);
extern void w_brush_select_texture_by_name(const char *name);
extern uint32_t *w_render(void);
extern void force_composite(void);
extern void w_invalidate_layers(void);
extern int32_t get_width(void);
extern int32_t get_height(void);
extern int32_t w_layer_add(void);
extern void w_layer_select(int32_t idx);
extern int32_t w_layer_get_active(void);
extern int32_t w_layer_get_order_count(void);
extern int32_t w_layer_get_order(int32_t pos);
extern void w_layer_clear(int32_t idx);
extern void w_layer_delete(int32_t idx);
extern int32_t w_layer_duplicate(int32_t idx);
extern int32_t w_layer_merge_down(int32_t idx);
extern void w_layer_set_opacity(int32_t idx, uint32_t opacity);
extern void w_layer_set_visible(int32_t idx, int32_t visible);
extern void w_layer_set_blend_mode(int32_t idx, int32_t mode);
extern void w_layer_set_alpha_lock(int32_t idx, int32_t locked);
extern void w_layer_set_clipping(int32_t idx, int32_t clipping);
extern void w_layer_flip_h(int32_t idx);
extern void w_layer_flip_v(int32_t idx);
extern void w_layer_adjust_hsv(int32_t idx, int32_t d_hue, int32_t d_sat, int32_t d_val);
extern uint32_t *w_layer_get_pixels(int32_t idx);
extern int32_t w_layer_get_width(int32_t idx);
extern int32_t w_layer_get_height(int32_t idx);
extern int32_t w_layer_resize(int32_t idx, int32_t w, int32_t h, int32_t resample);
extern int32_t w_has_dirty_rect(void);
extern int32_t w_get_dirty_x0(void);
extern int32_t w_get_dirty_y0(void);
extern int32_t w_get_dirty_x1(void);
extern int32_t w_get_dirty_y1(void);
extern void w_mark_dirty_rect(int32_t x0, int32_t y0, int32_t x1, int32_t y1);
extern int32_t w_shape_find_or_create(const char *name);
extern int32_t w_texture_find_or_create(const char *name);
extern void w_dry_all_water(void);
extern void w_step_water_diffusion(int32_t steps);
extern void w_select_rect(int32_t x, int32_t y, int32_t w, int32_t h, int32_t op_mode);
extern void w_select_all(int32_t op_mode);
extern void w_select_clear(void);
extern void w_select_invert(void);

static const native_brush_t *g_current_brush = NULL;
static char g_current_brush_id[64] = {0};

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
static int g_brush_uses_height = 0;
static int g_brush_uses_surface = 0;
static float g_brush_size = 14.0f;
static float g_last_dab_x = 0.0f;
static float g_last_dab_y = 0.0f;
static int g_stroke_replay = 0;
static uint32_t *s_filter_workspace = NULL;
static size_t s_filter_workspace_cap = 0;

/* Tracked shadows for curve runtime base lookup & restoration. */
static int32_t g_shadow_params[128] = {0};
static int32_t g_shadow_plugin_params[64] = {0};
static int32_t g_shadow_shape_id = 0;
static int32_t g_shadow_tex_slot = -1;
static int32_t g_shadow_tex_mode = 0;

int32_t ec_core_get_base_param(int32_t id) {
    if (id >= 0 && id < 128) return g_shadow_params[id];
    return 0;
}
int32_t ec_core_get_plugin_param(int32_t slot) {
    if (slot >= 0 && slot < 64) return g_shadow_plugin_params[slot];
    return 0;
}
float ec_core_get_brush_size(void) { return g_brush_size; }
int32_t ec_core_get_tex_slot(void) { return g_shadow_tex_slot; }
int32_t ec_core_get_tex_mode(void) { return g_shadow_tex_mode; }
int32_t ec_core_get_shape_id(void) { return g_shadow_shape_id; }

void ec_core_restore_texture(const char *tex_name, int32_t slot, int32_t mode) {
    if (tex_name && tex_name[0] != '\0') {
        w_brush_select_texture_by_name(tex_name);
    }
    ec_brush_set_param(18, slot);
    ec_brush_set_param(13, mode);
}

/* ── Snapshot Undo/Redo Stack ── */
typedef struct {
    int layer_idx;
    int width;
    int height;
    uint64_t token;
    uint32_t *pixels;
} ec_snapshot_t;

static ec_snapshot_t s_undo_stack[EC_MAX_UNDO_DEPTH];
static int s_undo_count = 0;
static ec_snapshot_t s_redo_stack[EC_MAX_UNDO_DEPTH];
static int s_redo_count = 0;
static uint64_t s_next_snapshot_token = 1;

static void ec_free_snapshot(ec_snapshot_t *snap) {
    if (snap->pixels) {
        free(snap->pixels);
        snap->pixels = NULL;
    }
}

static void ec_clear_stack(ec_snapshot_t *stack, int *count) {
    for (int i = 0; i < *count; i++) ec_free_snapshot(&stack[i]);
    *count = 0;
}

static uint64_t ec_push_snapshot(ec_snapshot_t *stack, int *count, uint64_t token, int layer_idx) {
    int active = (layer_idx >= 0) ? layer_idx : w_layer_get_active();
    uint32_t *src_pix = w_layer_get_pixels(active);
    int w = w_layer_get_width(active);
    int h = w_layer_get_height(active);
    if (!src_pix || w <= 0 || h <= 0) return 0;

    size_t byte_size = (size_t)w * (size_t)h * sizeof(uint32_t);
    uint32_t *buf = (uint32_t *)malloc(byte_size);
    if (!buf) return 0;
    memcpy(buf, src_pix, byte_size);

    if (*count >= EC_MAX_UNDO_DEPTH) {
        ec_free_snapshot(&stack[0]);
        for (int i = 0; i < *count - 1; i++) stack[i] = stack[i + 1];
        (*count)--;
    }
    stack[*count].layer_idx = active;
    stack[*count].width = w;
    stack[*count].height = h;
    stack[*count].token = token ? token : s_next_snapshot_token++;
    stack[*count].pixels = buf;
    (*count)++;
    return stack[*count - 1].token;
}

static int ec_mapped_pressure(int pressure) {
    float p = (float)pressure / 1000.0f;
    float lo = (float)g_pressure_min / 100.0f;
    float hi = (float)g_pressure_max / 100.0f;
    if (p < lo) p = 0.0f;
    else if (p > hi) p = 1.0f;
    else p = (p - lo) / (hi - lo);
    if (g_pressure_curve == 1) p = powf(p, 0.6f);
    else if (g_pressure_curve == 2) p = powf(p, 1.8f);
    else if (g_pressure_curve == 3) p = p * p * (3.0f - 2.0f * p);
    else if (g_pressure_curve == 4) p = powf(p, g_pressure_gamma);
    return (int)(fminf(1.0f, fmaxf(0.0f, p)) * 1000.0f + 0.5f);
}

static int ec_brush_accepts(const native_brush_t *brush, const char *input) {
    if (!brush || !brush->get_info) return 1;
    const char *info = brush->get_info();
    const char *inputs = info ? strstr(info, "\"inputs\"") : NULL;
    if (!inputs) return 1;
    const char *open = strchr(inputs, '[');
    const char *close = open ? strchr(open, ']') : NULL;
    if (!open || !close) return 1;
    char token[40];
    snprintf(token, sizeof(token), "\"%s\"", input);
    const char *found = strstr(open, token);
    return found && found < close;
}

static int ec_procedural_accepts(const char *input) {
    return ec_brush_accepts(g_current_brush, input);
}

static void ec_refresh_procedural_inputs(void) {
    g_brush_accept_pressure = ec_procedural_accepts("pressure");
    g_brush_accept_tilt = ec_procedural_accepts("tilt");
    g_brush_accept_angle = ec_procedural_accepts("angle");
    g_brush_accept_speed = ec_procedural_accepts("speed");
    g_brush_uses_height = g_current_brush && g_current_brush->set_context && ec_procedural_accepts("heightMap");
    g_brush_uses_surface = g_current_brush && g_current_brush->set_context && ec_procedural_accepts("surface");
}

static void ec_procedural_reach_box(
    float x0, float y0, float x1, float y1, float reach,
    int cw, int ch, int *out_x0, int *out_y0, int *out_x1, int *out_y1
) {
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
    *out_x0 = x0i;
    *out_y0 = y0i;
    *out_x1 = x1i;
    *out_y1 = y1i;
}

static int ec_procedural_capture_region(uint32_t *pixels, int cw, int x0, int y0, int x1, int y1) {
    if (x1 < x0 || y1 < y0) return 1;
    int rw = x1 - x0 + 1, rh = y1 - y0 + 1;
    size_t need = (size_t)rw * (size_t)rh;
    if (need > g_procedural_before_capacity) {
        uint32_t *buffer = (uint32_t *)realloc(g_procedural_before, need * sizeof(uint32_t));
        if (!buffer) return 0;
        g_procedural_before = buffer;
        g_procedural_before_capacity = need;
    }
    for (int y = 0; y < rh; ++y) {
        memcpy(g_procedural_before + (size_t)y * rw,
               pixels + (size_t)(y0 + y) * cw + x0,
               (size_t)rw * sizeof(uint32_t));
    }
    return 1;
}

static void ec_procedural_apply_region(
    uint32_t *pixels, int cw, int x0, int y0, int x1, int y1, uint32_t coverage, int textured
) {
    int rw = x1 - x0 + 1;
    size_t row_bytes = (size_t)rw * sizeof(uint32_t);
    for (int y = y0; y <= y1; ++y) {
        uint32_t *row = pixels + (size_t)y * cw + x0;
        const uint32_t *before = g_procedural_before + (size_t)(y - y0) * rw;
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

static void ec_render_procedural_dab(
    uint32_t *pixels, int cw, int ch, float x, float y, float radius,
    float pressure, float angle, float speed, uint32_t color, int eraser, float tilt_x, float tilt_y
) {
    uint8_t *relief = g_brush_uses_height ? w_get_height_map() : NULL;
    float coverage = g_procedural_opacity * g_procedural_flow;
    if (g_current_brush->set_context) g_current_brush->set_context(0, tilt_x, tilt_y, relief, coverage);
    g_current_brush->render_dab(pixels, cw, ch, x, y, radius, pressure, angle, speed, color, eraser);
    if (g_procedural_symmetry > 0 && g_procedural_symmetry < 4) {
        for (int copy = 1; copy < 4; ++copy) {
            if ((g_procedural_symmetry & copy) != copy) continue;
            float mx = (copy & 1) ? (float)(cw - 1) - x : x;
            float my = (copy & 2) ? (float)(ch - 1) - y : y;
            float direction = copy == 1 ? 180.0f - angle : copy == 2 ? -angle : 180.0f + angle;
            if (g_current_brush->set_context) {
                g_current_brush->set_context(copy, (copy & 1) ? -tilt_x : tilt_x, (copy & 2) ? -tilt_y : tilt_y, relief, coverage);
            }
            g_current_brush->render_dab(pixels, cw, ch, mx, my, radius, pressure, direction, speed, color, eraser);
        }
    }
    if (g_procedural_symmetry == 4) {
        float cx = ((float)cw - 1.0f) * 0.5f, cy = ((float)ch - 1.0f) * 0.5f;
        float dx = x - cx, dy = y - cy;
        for (int i = 1; i < 8; i++) {
            float a = (float)i * 0.7853981634f, ca = cosf(a), sa = sinf(a);
            if (g_current_brush->set_context) {
                g_current_brush->set_context(i, tilt_x * ca - tilt_y * sa, tilt_x * sa + tilt_y * ca, relief, coverage);
            }
            g_current_brush->render_dab(pixels, cw, ch, cx + dx * ca - dy * sa, cy + dx * sa + dy * ca,
                                        radius, pressure, angle + (float)i * 45.0f, speed, color, eraser);
        }
    }
}

static void ec_reset_layers_clean(void) {
    /* w_init() calls resize_surface() when already initialized, leaving extra
     * layers and layer flags alive. Reset explicitly to a clean single layer 3. */
    int32_t safety = 0;
    while (safety++ < 128) {
        int32_t n = w_layer_get_order_count();
        int32_t extra = -1;
        for (int32_t i = 0; i < n; i++) {
            int32_t id = w_layer_get_order(i);
            if (id > 3) { extra = id; break; }
        }
        if (extra < 0) break;
        w_layer_delete(extra);
    }
    w_layer_clear(3);
    w_layer_set_opacity(3, 255);
    w_layer_set_visible(3, 1);
    w_layer_set_blend_mode(3, 0);
    w_layer_set_alpha_lock(3, 0);
    w_layer_set_clipping(3, 0);
    w_layer_select(3);
}

/* ── Public Lifecycle & Wagnostic State ── */
EC_API void ec_init(int32_t width, int32_t height) {
    w_init((uint32_t)width, (uint32_t)height);
    ec_reset_layers_clean();
    g_current_brush = NULL;
    g_current_brush_id[0] = '\0';
    memset(g_shadow_params, 0, sizeof(g_shadow_params));
    memset(g_shadow_plugin_params, 0, sizeof(g_shadow_plugin_params));
    g_shadow_shape_id = 0;
    g_shadow_tex_slot = -1;
    g_shadow_tex_mode = 0;
    g_brush_size = 14.0f;
    g_procedural_spacing = -1.0f;
    g_procedural_opacity = 1.0f;
    g_procedural_flow = 1.0f;
    g_procedural_symmetry = 0;
    g_pressure_min = 0;
    g_pressure_max = 100;
    g_pressure_curve = 0;
    g_pressure_gamma = 1.0f;
    g_stroke_replay = 0;
    esenho_surface = ORIGINAL;
    ec_clear_stack(s_undo_stack, &s_undo_count);
    ec_clear_stack(s_redo_stack, &s_redo_count);
}

EC_API void ec_resize(int32_t width, int32_t height) {
    w_resize((uint32_t)width, (uint32_t)height);
    ec_clear_stack(s_undo_stack, &s_undo_count);
    ec_clear_stack(s_redo_stack, &s_redo_count);
}

EC_API void ec_get_state(ec_state_t *out) {
    if (!out) return;
    memset(out, 0, sizeof(*out));
    out->width = (uint32_t)get_width();
    out->height = (uint32_t)get_height();
    out->r_bits = 8; out->r_shift = 0;
    out->g_bits = 8; out->g_shift = 8;
    out->b_bits = 8; out->b_shift = 16;
    out->a_bits = 8; out->a_shift = 24;
    out->pixels = w_render();
    if (w_has_dirty_rect()) {
        int32_t x0 = w_get_dirty_x0(), y0 = w_get_dirty_y0();
        int32_t x1 = w_get_dirty_x1(), y1 = w_get_dirty_y1();
        if (x1 >= x0 && y1 >= y0) {
            out->dirty_count = 1;
            out->dirty_rects[0] = (ec_rect_t){ x0, y0, x1 - x0 + 1, y1 - y0 + 1 };
        }
    }
    out->active_layer = w_layer_get_active();
    out->surface = esenho_surface;
    out->symmetry = g_procedural_symmetry;
    out->stroke_replay = g_stroke_replay;
    out->can_undo = s_undo_count > 0 ? 1 : 0;
    out->can_redo = s_redo_count > 0 ? 1 : 0;
    snprintf(out->brush_id, sizeof(out->brush_id), "%s", g_current_brush_id);
}

EC_API int32_t ec_get_width(void) { return get_width(); }
EC_API int32_t ec_get_height(void) { return get_height(); }
EC_API uint32_t *ec_render(void) { return w_render(); }
EC_API void ec_force_composite(void) { force_composite(); }
EC_API void ec_set_surface(int32_t surface) {
    esenho_surface = (surface >= ORIGINAL && surface <= WOOD) ? surface : ORIGINAL;
}
EC_API int32_t ec_get_surface(void) { return esenho_surface; }

/* ── Layers ── */
EC_API int32_t ec_layer_add(void) { return w_layer_add(); }
EC_API void ec_layer_select(int32_t idx) { w_layer_select(idx); }
EC_API int32_t ec_layer_get_active(void) { return w_layer_get_active(); }
EC_API void ec_layer_clear(int32_t idx) { w_layer_clear(idx); }
EC_API void ec_layer_delete(int32_t idx) { w_layer_delete(idx); }
EC_API int32_t ec_layer_duplicate(int32_t idx) { return w_layer_duplicate(idx); }
EC_API int32_t ec_layer_merge_down(int32_t idx) { return w_layer_merge_down(idx); }
EC_API void ec_layer_set_opacity(int32_t idx, uint32_t opacity) { w_layer_set_opacity(idx, opacity); }
EC_API void ec_layer_set_visible(int32_t idx, int32_t visible) { w_layer_set_visible(idx, visible); }
EC_API void ec_layer_set_blend_mode(int32_t idx, int32_t mode) { w_layer_set_blend_mode(idx, mode); }
EC_API void ec_layer_set_alpha_lock(int32_t idx, int32_t locked) { w_layer_set_alpha_lock(idx, locked); }
EC_API void ec_layer_set_clipping(int32_t idx, int32_t clipping) { w_layer_set_clipping(idx, clipping); }
EC_API void ec_layer_flip_h(int32_t idx) { w_layer_flip_h(idx); }
EC_API void ec_layer_flip_v(int32_t idx) { w_layer_flip_v(idx); }
EC_API void ec_layer_adjust_hsv(int32_t idx, int32_t d_hue, int32_t d_sat, int32_t d_val) {
    w_layer_adjust_hsv(idx, d_hue, d_sat, d_val);
}
EC_API uint32_t *ec_layer_get_pixels(int32_t idx) { return w_layer_get_pixels(idx); }
EC_API int32_t ec_layer_get_width(int32_t idx) { return w_layer_get_width(idx); }
EC_API int32_t ec_layer_get_height(int32_t idx) { return w_layer_get_height(idx); }

/* ── Undo / Redo ── */
EC_API uint64_t ec_push_undo(void) {
    ec_clear_stack(s_redo_stack, &s_redo_count);
    return ec_push_snapshot(s_undo_stack, &s_undo_count, 0, -1);
}

EC_API uint64_t ec_undo(void) {
    if (s_undo_count <= 0) return 0;
    uint64_t token = s_undo_stack[s_undo_count - 1].token;
    int layer_idx = s_undo_stack[s_undo_count - 1].layer_idx;
    ec_push_snapshot(s_redo_stack, &s_redo_count, token, layer_idx);

    s_undo_count--;
    ec_snapshot_t *snap = &s_undo_stack[s_undo_count];
    int w = w_layer_get_width(snap->layer_idx);
    int h = w_layer_get_height(snap->layer_idx);
    if ((w != snap->width || h != snap->height) && w_layer_resize(snap->layer_idx, snap->width, snap->height, 0) != 0) {
        ec_free_snapshot(snap);
        return 0;
    }
    uint32_t *dst_pix = w_layer_get_pixels(snap->layer_idx);
    w = w_layer_get_width(snap->layer_idx);
    h = w_layer_get_height(snap->layer_idx);
    if (dst_pix && w == snap->width && h == snap->height) {
        memcpy(dst_pix, snap->pixels, (size_t)w * (size_t)h * sizeof(uint32_t));
        ec_free_snapshot(snap);
        w_invalidate_layers();
        force_composite();
        return token;
    }
    ec_free_snapshot(snap);
    return 0;
}

EC_API uint64_t ec_redo(void) {
    if (s_redo_count <= 0) return 0;
    uint64_t token = s_redo_stack[s_redo_count - 1].token;
    int layer_idx = s_redo_stack[s_redo_count - 1].layer_idx;
    ec_push_snapshot(s_undo_stack, &s_undo_count, token, layer_idx);

    s_redo_count--;
    ec_snapshot_t *snap = &s_redo_stack[s_redo_count];
    int w = w_layer_get_width(snap->layer_idx);
    int h = w_layer_get_height(snap->layer_idx);
    if ((w != snap->width || h != snap->height) && w_layer_resize(snap->layer_idx, snap->width, snap->height, 0) != 0) {
        ec_free_snapshot(snap);
        return 0;
    }
    uint32_t *dst_pix = w_layer_get_pixels(snap->layer_idx);
    w = w_layer_get_width(snap->layer_idx);
    h = w_layer_get_height(snap->layer_idx);
    if (dst_pix && w == snap->width && h == snap->height) {
        memcpy(dst_pix, snap->pixels, (size_t)w * (size_t)h * sizeof(uint32_t));
        ec_free_snapshot(snap);
        w_invalidate_layers();
        force_composite();
        return token;
    }
    ec_free_snapshot(snap);
    return 0;
}

EC_API int32_t ec_can_undo(void) { return s_undo_count > 0 ? 1 : 0; }
EC_API int32_t ec_can_redo(void) { return s_redo_count > 0 ? 1 : 0; }

/* ── Brushes ── */
EC_API int32_t ec_brush_count(void) { return native_get_brush_count(); }
EC_API const char *ec_brush_id(int32_t idx) {
    const native_brush_t *b = native_get_brush(idx);
    return b ? b->id : NULL;
}
EC_API const char *ec_brush_info(int32_t idx) {
    const native_brush_t *b = native_get_brush(idx);
    return (b && b->get_info) ? b->get_info() : "{}";
}

EC_API int32_t ec_brush_select(const char *brush_id) {
    if (!brush_id || strcmp(brush_id, "classic") == 0 || strcmp(brush_id, "default") == 0) {
        g_current_brush = NULL;
        g_current_brush_id[0] = '\0';
        return 1;
    }
    const native_brush_t *b = native_find_brush(brush_id);
    if (!b) return 0;
    g_current_brush = b;
    snprintf(g_current_brush_id, sizeof(g_current_brush_id), "%s", brush_id);
    g_procedural_last_ns = 0;
    memset(g_shadow_plugin_params, 0, sizeof(g_shadow_plugin_params));
    ec_refresh_procedural_inputs();
    if (b->init) b->init(get_width(), get_height());
    return 1;
}

EC_API void ec_brush_reset(void) {
    w_brush_reset();
    g_procedural_flow = 1.0f;
    g_procedural_opacity = 1.0f;
    g_procedural_spacing = -1.0f;
    g_current_brush = NULL;
    g_current_brush_id[0] = '\0';
    memset(g_shadow_params, 0, sizeof(g_shadow_params));
}

EC_API void ec_brush_set_size(float size) {
    g_brush_size = fminf(100.0f, fmaxf(1.0f, size));
    w_brush_set_param(1, (int32_t)g_brush_size);
    g_shadow_params[1] = (int32_t)g_brush_size;
}

EC_API void ec_brush_set_type(int32_t type) {
    w_brush_set_type(type);
}

EC_API void ec_brush_set_shape(int32_t shape) {
    w_brush_set_shape(shape);
    g_shadow_shape_id = shape;
}

EC_API void ec_brush_set_param(int32_t param_id, int32_t val) {
    if (param_id == 1) val = val < 1 ? 1 : (val > 100 ? 100 : val);
    w_brush_set_param(param_id, val);
    if (param_id >= 0 && param_id < 128) g_shadow_params[param_id] = val;
    if (param_id == 4) g_procedural_flow = fminf(1.0f, fmaxf(0.0f, (float)val / 100.0f));
    if (param_id == 13) g_shadow_tex_mode = val;
    if (param_id == 14) g_shadow_shape_id = val;
    if (param_id == 18) g_shadow_tex_slot = val;
}

EC_API void ec_brush_set_plugin_param(int32_t param_idx, int32_t val) {
    if (param_idx >= 0 && param_idx < 64) g_shadow_plugin_params[param_idx] = val;
    if (g_current_brush && g_current_brush->set_param) {
        g_current_brush->set_param(param_idx, val);
    }
}

EC_API void ec_brush_set_pressure_map(int32_t min_pct, int32_t max_pct, int32_t curve, float gamma) {
    g_pressure_min = min_pct < 0 ? 0 : (min_pct > 99 ? 99 : min_pct);
    g_pressure_max = max_pct < g_pressure_min + 1 ? g_pressure_min + 1 : (max_pct > 100 ? 100 : max_pct);
    g_pressure_curve = (curve < 0 || curve > 4) ? 0 : curve;
    g_pressure_gamma = gamma < 0.05f ? 0.05f : (gamma > 8.0f ? 8.0f : gamma);
}

EC_API void ec_brush_set_procedural_spacing(float spacing) {
    g_procedural_spacing = spacing < 0.0f ? -1.0f : fminf(1.0f, fmaxf(0.02f, spacing));
}

EC_API void ec_brush_set_procedural_opacity(float opacity) {
    g_procedural_opacity = fminf(1.0f, fmaxf(0.0f, opacity));
}

EC_API void ec_brush_set_symmetry(int32_t mode) {
    g_procedural_symmetry = (mode < 0 || mode > 4) ? 0 : mode;
}

EC_API int32_t ec_select_shape(const char *shape_name) {
    if (!shape_name) {
        w_brush_select_shape_by_name("circle");
        g_shadow_shape_id = 0;
        return 0;
    }
    int32_t slot = w_shape_find_or_create(shape_name);
    w_brush_select_shape_by_name(shape_name);
    g_shadow_shape_id = slot;
    return slot;
}

EC_API int32_t ec_select_texture(const char *tex_name) {
    if (!tex_name) {
        w_brush_select_texture_by_name("none");
        g_shadow_tex_slot = -1;
        return -1;
    }
    int32_t slot = w_texture_find_or_create(tex_name);
    w_brush_select_texture_by_name(tex_name);
    g_shadow_tex_slot = slot;
    return slot;
}

EC_API void ec_set_stroke_replay(int32_t enabled) {
    g_stroke_replay = enabled ? 1 : 0;
}

/* ── Stroke Execution ── */
EC_API void ec_stroke_ext(
    int32_t state,
    float x0, float y0,
    float x1, float y1,
    uint32_t color,
    int32_t eraser,
    int32_t pressure_milli,
    int32_t tilt_x,
    int32_t tilt_y,
    float explicit_dt
) {
    int stroke_pressure = ec_mapped_pressure(pressure_milli);

    if (g_current_brush && g_current_brush->render_segment) {
        float dt;
        if (explicit_dt >= 0.0f) {
            dt = explicit_dt;
        } else if (g_stroke_replay) {
            dt = fmaxf(0.001f, hypotf(x0 - x1, y0 - y1) / 240.0f);
        } else {
            struct timespec now;
            clock_gettime(CLOCK_MONOTONIC, &now);
            int64_t ns = (int64_t)now.tv_sec * 1000000000LL + now.tv_nsec;
            dt = g_procedural_last_ns ? (float)(ns - g_procedural_last_ns) * 1e-9f : 0.0f;
            g_procedural_last_ns = (state == 2) ? 0 : ns;
        }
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

        float pNorm = fminf(1.0f, fmaxf(0.0f, (float)stroke_pressure / 1000.0f));
        float radius = fmaxf(0.5f, g_brush_size * 0.5f);
        uint32_t coverage = (uint32_t)(g_procedural_opacity * g_procedural_flow * 255.0f + 0.5f);
        int textured = esenho_surface && !eraser && !g_brush_uses_surface;
        int capture = coverage < 255 || textured;
        int box_x0 = 0, box_y0 = 0, box_x1 = -1, box_y1 = -1;
        int dirty_x0 = 0, dirty_y0 = 0, dirty_x1 = -1, dirty_y1 = -1;
        float reach = fmaxf(radius * 2.0f + 160.0f, radius * 3.0f + 8.0f);
        float dirty_reach = (g_procedural_symmetry == 4) ? reach : radius + 4.0f;
        if (g_brush_uses_surface) reach = dirty_reach = radius + 4.0f;

        float spacing = g_procedural_spacing >= 0.0f ? g_procedural_spacing : g_current_brush->default_spacing;
        if (spacing < 0.02f) spacing = 0.05f;
        float step = fmaxf(0.25f, radius * 2.0f * spacing);

        if (state == 0) {
            g_procedural_last_pressure = stroke_pressure;
            if (explicit_dt < 0.0f && !g_stroke_replay) {
                struct timespec now;
                clock_gettime(CLOCK_MONOTONIC, &now);
                g_procedural_last_ns = (int64_t)now.tv_sec * 1000000000LL + now.tv_nsec;
            }
            if (g_current_brush->stroke_begin) {
                g_current_brush->stroke_begin(
                    x1, y1,
                    g_brush_accept_pressure ? pNorm : 1.0f,
                    g_brush_accept_tilt ? (float)tilt_x : 0.0f,
                    g_brush_accept_tilt ? (float)tilt_y : 0.0f,
                    color, eraser
                );
            }
            ec_procedural_reach_box(x1, y1, x1, y1, dirty_reach, cw, ch, &dirty_x0, &dirty_y0, &dirty_x1, &dirty_y1);
            if (capture) {
                ec_procedural_reach_box(x1, y1, x1, y1, reach, cw, ch, &box_x0, &box_y0, &box_x1, &box_y1);
                if (!ec_procedural_capture_region(pixels, cw, box_x0, box_y0, box_x1, box_y1)) return;
            }
            ec_render_procedural_dab(pixels, cw, ch, x1, y1, radius,
                                     g_brush_accept_pressure ? pNorm : 1.0f,
                                     0.0f, 0.0f, color, eraser, (float)tilt_x, (float)tilt_y);
            g_last_dab_x = x1;
            g_last_dab_y = y1;
            w_mark_dirty_rect(dirty_x0, dirty_y0, dirty_x1, dirty_y1);
            w_invalidate_layers();
        } else if (state == 1) {
            float dx = x1 - g_last_dab_x;
            float dy = y1 - g_last_dab_y;
            float dist = sqrtf(dx * dx + dy * dy);
            if (dist >= step) {
                ec_procedural_reach_box(g_last_dab_x, g_last_dab_y, x1, y1, dirty_reach, cw, ch, &dirty_x0, &dirty_y0, &dirty_x1, &dirty_y1);
                if (capture) {
                    ec_procedural_reach_box(g_last_dab_x, g_last_dab_y, x1, y1, reach, cw, ch, &box_x0, &box_y0, &box_x1, &box_y1);
                    if (!ec_procedural_capture_region(pixels, cw, box_x0, box_y0, box_x1, box_y1)) return;
                }
                float dt;
                if (explicit_dt >= 0.0f) {
                    dt = explicit_dt;
                } else if (g_stroke_replay) {
                    dt = fmaxf(0.001f, dist / 240.0f);
                } else {
                    struct timespec now;
                    clock_gettime(CLOCK_MONOTONIC, &now);
                    int64_t now_ns = (int64_t)now.tv_sec * 1000000000LL + now.tv_nsec;
                    dt = g_procedural_last_ns > 0 ? (float)(now_ns - g_procedural_last_ns) * 1e-9f : (1.0f / 60.0f);
                    g_procedural_last_ns = now_ns;
                }
                float speed = dt > 0.0001f ? dist / dt : 0.0f;
                float angle_deg = atan2f(dy, dx) * 180.0f / 3.14159265f;
                int steps = (int)(dist / step);
                if (radius >= 16.0f) {
                    int max_steps = (int)(2000.0f / radius);
                    if (max_steps < 16) max_steps = 16;
                    if (max_steps > 64) max_steps = 64;
                    if (steps > max_steps) steps = max_steps;
                }
                if (steps < 1) steps = 1;
                for (int s = 1; s <= steps; s++) {
                    float t = (float)s / (float)steps;
                    float ix = g_last_dab_x + dx * t;
                    float iy = g_last_dab_y + dy * t;
                    float dab_pressure = ((float)g_procedural_last_pressure +
                        ((float)stroke_pressure - (float)g_procedural_last_pressure) * t) / 1000.0f;
                    ec_render_procedural_dab(
                        pixels, cw, ch, ix, iy, radius,
                        g_brush_accept_pressure ? dab_pressure : 1.0f,
                        g_brush_accept_angle ? angle_deg : 0.0f,
                        g_brush_accept_speed ? speed : 0.0f,
                        color, eraser, (float)tilt_x, (float)tilt_y
                    );
                }
                g_last_dab_x = x1;
                g_last_dab_y = y1;
                g_procedural_last_pressure = stroke_pressure;
                w_mark_dirty_rect(dirty_x0, dirty_y0, dirty_x1, dirty_y1);
            }
        } else if (state == 2) {
            if (g_current_brush->stroke_end) g_current_brush->stroke_end();
            if (!capture) {
                w_invalidate_layers();
                force_composite();
            }
            g_procedural_last_ns = 0;
        }
        if (capture && box_x1 >= box_x0 && box_y1 >= box_y0) {
            ec_procedural_apply_region(pixels, cw, box_x0, box_y0, box_x1, box_y1, coverage, textured);
            w_invalidate_layers();
            if (state == 2) force_composite();
        }
        return;
    }

    w_brush_stroke_ext_f(state, x0, y0, x1, y1, color, eraser, stroke_pressure, tilt_x, tilt_y);
}

EC_API void ec_stroke_ext_curved(
    ec_curve_runtime_t *rt,
    int32_t state,
    float x0, float y0,
    float x1, float y1,
    uint32_t argb_color,
    uint32_t quadro_color,
    int32_t eraser,
    int32_t pressure_milli,
    int32_t tilt_x,
    int32_t tilt_y,
    double seconds,
    float explicit_dt
) {
    float p = (float)pressure_milli / 1000.0f;
    if (rt) {
        if (state == 0) {
            ec_curve_runtime_begin(rt, x1, y1, p, tilt_x, tilt_y, seconds, argb_color,
                                   g_current_brush == NULL, g_current_brush_id);
        } else {
            ec_curve_runtime_event(rt, x1, y1, p, tilt_x, tilt_y, seconds, argb_color);
        }
        ec_curve_runtime_apply_at(rt, x1, y1, argb_color);
    }
    ec_stroke_ext(state, x0, y0, x1, y1, quadro_color, eraser, pressure_milli, tilt_x, tilt_y, explicit_dt);
    if (rt && state == 2) {
        ec_curve_runtime_end(rt);
    }
}

/* ── Filters ── */
EC_API int32_t ec_filter_count(void) { return native_get_filter_count(); }
EC_API const char *ec_filter_id(int32_t idx) {
    const native_filter_t *f = native_get_filter(idx);
    return f ? f->id : NULL;
}
EC_API const char *ec_filter_info(int32_t idx) {
    const native_filter_t *f = native_get_filter(idx);
    return (f && f->get_info) ? f->get_info() : "{}";
}

EC_API int32_t ec_apply_filter(const char *filter_id, int32_t p1, int32_t p2) {
    if (!filter_id) return 0;
    const native_filter_t *filter = native_find_filter(filter_id);
    if (!filter || !filter->apply) return 0;

    int active = w_layer_get_active();
    uint32_t *pix = w_layer_get_pixels(active);
    int w = w_layer_get_width(active);
    int h = w_layer_get_height(active);
    if (!pix || w <= 0 || h <= 0) return 0;

    size_t workspace_images = strcmp(filter->id, "bloom") == 0 ? 3 : 2;
    if ((size_t)w > SIZE_MAX / (size_t)h / (workspace_images * sizeof(uint32_t))) return 0;
    size_t bytes = (size_t)w * (size_t)h * sizeof(uint32_t);
    size_t need = bytes * workspace_images;
    if (!s_filter_workspace || s_filter_workspace_cap < need) {
        uint32_t *next = (uint32_t *)realloc(s_filter_workspace, need);
        if (!next) return 0;
        s_filter_workspace = next;
        s_filter_workspace_cap = need;
    }
    memcpy(s_filter_workspace, pix, bytes);
    w_set_layer(s_filter_workspace, w, h);
    filter->apply(p1, p2);
    memcpy(pix, s_filter_workspace, bytes);
    w_set_layer(pix, w, h);
    w_invalidate_layers();
    force_composite();
    return 1;
}

/* ── Guide Replay (private kernel instance, zero JNI) ── */
typedef struct { float x, y, pressure; } ec_guide_dab_state_t;

static void ec_guide_legacy_dab(
    const native_brush_t *b, w_brush_context_t *c,
    float x, float y, float radius, float pressure, float angle
) {
    if (b->set_context) b->set_context(0, 0, 0, c->height, c->config->opacity * c->config->flow / 10000.0f);
    b->render_dab(
        c->target.pixels, c->target.width, c->target.height, x, y, radius,
        ec_brush_accepts(b, "pressure") ? pressure : 1.0f,
        ec_brush_accepts(b, "angle") ? angle : 0.0f,
        ec_brush_accepts(b, "speed") ? c->speed : 0.0f,
        c->color, c->eraser
    );
}

static void ec_guide_legacy_segment(const native_brush_t *b, w_brush_context_t *c, ec_guide_dab_state_t *last) {
    if (c->phase == 2) {
        if (b->stroke_end) b->stroke_end();
        return;
    }
    if (!c->phase && b->stroke_begin) {
        b->stroke_begin(c->x, c->y, ec_brush_accepts(b, "pressure") ? c->pressure : 1.0f, 0, 0, c->color, c->eraser);
    }
    float radius = fmaxf(0.5f, c->config->size * 0.5f);
    float dx = c->x - last->x, dy = c->y - last->y;
    float distance = hypotf(dx, dy);
    float step = fmaxf(0.25f, radius * 2.0f * fmaxf(0.02f, c->config->spacing / 100.0f));
    if (c->phase && distance < step) return;
    int w = c->target.width, h = c->target.height;
    int x0, y0, x1, y1;
    int saved_sym = g_procedural_symmetry;
    g_procedural_symmetry = 0;
    ec_procedural_reach_box(c->phase ? last->x : c->x, c->phase ? last->y : c->y,
                            c->x, c->y, fmaxf(radius * 2.0f + 160.0f, radius * 3.0f + 8.0f),
                            w, h, &x0, &y0, &x1, &y1);
    g_procedural_symmetry = saved_sym;
    if (x1 < x0 || y1 < y0) {
        *last = (ec_guide_dab_state_t){ c->x, c->y, c->pressure };
        return;
    }
    for (int y = y0; y <= y1; y++) {
        memcpy(c->scratch + y * w + x0, c->target.pixels + y * w + x0, (size_t)(x1 - x0 + 1) * sizeof(uint32_t));
    }
    if (!c->phase) {
        ec_guide_legacy_dab(b, c, c->x, c->y, radius, c->pressure, 0.0f);
    } else {
        int steps = (int)(distance / step);
        if (radius >= 16.0f) {
            int max_steps = (int)(2000.0f / radius);
            if (max_steps < 16) max_steps = 16;
            if (max_steps > 64) max_steps = 64;
            if (steps > max_steps) steps = max_steps;
        }
        if (steps < 1) steps = 1;
        for (int s = 1; s <= steps; s++) {
            float t = (float)s / (float)steps;
            ec_guide_legacy_dab(b, c, last->x + dx * t, last->y + dy * t, radius,
                                last->pressure + (c->pressure - last->pressure) * t, c->direction_deg);
        }
    }
    uint32_t coverage = (uint32_t)(c->config->opacity * c->config->flow * 0.0255f + 0.5f);
    int textured = c->surface && !c->eraser && !(b->set_context && ec_brush_accepts(b, "surface"));
    for (int y = y0; y <= y1; y++) {
        for (int x = x0; x <= x1; x++) {
            int i = y * w + x;
            uint32_t contact = textured ? (uint32_t)(coverage * surface_contact_for(c->surface, x, y) + 0.5f) : coverage;
            c->target.pixels[i] = w_brush_mix_coverage(c->scratch[i], c->target.pixels[i], contact);
        }
    }
    *last = (ec_guide_dab_state_t){ c->x, c->y, c->pressure };
}

EC_API int32_t ec_guide_stroke(
    uint32_t *out_pixels,
    int32_t w,
    int32_t h,
    uint32_t color,
    uint32_t seed,
    int32_t surface,
    const char *brush_id,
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
    if (!out_pixels || !points_xypm || apply_x < 0 || apply_y < 0 || w <= 0 || h <= 0) return 0;
    size_t n = (size_t)w * (size_t)h;
    if (!point_float_count || (point_float_count % 4) != 0 || (change_int_count % 3) != 0 || n > INT32_MAX / 6) {
        return 0;
    }
    const native_brush_t *b = native_find_guide_brush(brush_id ? brush_id : "parametric");
    if (!b) return 0;

    int segment = (b->render_segment != NULL);
    int legacy = !segment;
    size_t work_words = segment ? 4 : 1;
    size_t total_words = work_words + ((replace && clip) ? 1 : 0);
    size_t map_bytes = (segment ? 3 : 2) + (clip ? 1 : 0);
    uint32_t *aux = (uint32_t *)calloc(n, total_words * sizeof(uint32_t) + map_bytes);
    if (!aux) return 0;

    int previous_surface = esenho_surface;
    int32_t ok = 0;
    uint8_t *maps = (uint8_t *)(aux + n * total_words);
    uint8_t *water = maps + (segment ? n : 0);
    uint8_t *height = water + n;
    uint8_t *mask = height + n;

    if (clip && clip_pixels) {
        for (size_t i = 0; i < n; i++) mask[i] = (uint8_t)(clip_pixels[i] >> 24);
    } else if (clip) {
        for (size_t i = 0; i < n; i++) mask[i] = (uint8_t)(out_pixels[i] >> 24);
    }
    uint32_t *before = (replace && clip) ? (aux + n * work_words) : NULL;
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
    if (b->init) b->init(w, h);
    if (b->set_seed) b->set_seed(seed);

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
        .color = color,
        .eraser = eraser,
        .surface = surface,
        .config = &config,
        .realism = realism_params,
        .material_state = &material,
        .target = { out_pixels, w, h },
        .coverage = { 0, segment ? aux : NULL, segment ? aux + n : NULL, segment ? aux + 2 * n : NULL, segment ? maps : NULL },
        .scratch = legacy ? aux : (segment ? aux + 3 * n : NULL),
        .scratch_pixels = n,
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
    ec_guide_dab_state_t last = {0};
    for (int i = 0; i < point_float_count; i += 4) {
        while (changes_ipv && next < change_int_count && changes_ipv[next] == i / 4) {
            int id = changes_ipv[next + 1];
            int value = changes_ipv[next + 2];
            next += 3;
            if (id >= 10000) {
                if (b->set_param) b->set_param(id - 10000, value);
                continue;
            }
            if (id == W_PARAM_SHAPE) {
                c.tip = (wframebuffer_t){ w_layer_get_pixels(value), w_layer_get_width(value), w_layer_get_height(value) };
            }
            if (!realism_set(id, value)) {
                config = w_brush_config_param(config, &c.texture, id, value);
            }
        }
        c.realism_enabled = realism_enabled;
        c.realism_coverage_enabled = realism_coverage_enabled;
        if (!isfinite(points_xypm[i + 3]) || points_xypm[i + 3] < 0 || points_xypm[i + 3] > 2) goto cleanup;
        c.phase = (int)points_xypm[i + 3];
        c.x = points_xypm[i];
        c.y = points_xypm[i + 1];
        if (!isfinite(c.x) || !isfinite(c.y) || fabsf(c.x) > 1000000.0f || fabsf(c.y) > 1000000.0f) goto cleanup;
        if (!c.phase) {
            memset(state.data, 0, sizeof(state.data));
            material = (w_realism_state_t){ .tangent_x = 1, .seed = seed + c.coverage.generation };
            c.coverage.generation++;
            c.previous_x = c.x;
            c.previous_y = c.y;
            c.trajectory_deg = 0;
            c.distance = 0.0f;
            c.elapsed = 0.0f;
        } else if (!c.coverage.generation || hypotf(c.x - c.previous_x, c.y - c.previous_y) > 65536.0f) {
            goto cleanup;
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
        if (b->render_segment) b->render_segment(&c);
        else if (b->render_dab) ec_guide_legacy_segment(b, &c, &last);
        else goto cleanup;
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
    if (b->set_context) b->set_context(0, 0, 0, NULL, 1.0f);
    esenho_surface = previous_surface;
    free(aux);
    return ok;
}

/* ── Water, Selection, Extended Layers, Shapes, GIF & SVG ── */
extern int32_t w_layer_get_order_count(void);
extern int32_t w_layer_get_order(int32_t pos);
extern uint8_t w_layer_get_opacity(int32_t idx);
extern uint8_t w_layer_get_visible(int32_t idx);
extern int32_t w_layer_get_blend_mode(int32_t idx);
extern int32_t w_layer_get_alpha_lock(int32_t idx);
extern int32_t w_layer_get_clipping(int32_t idx);
extern int32_t w_layer_move_up(int32_t idx);
extern int32_t w_layer_move_down(int32_t idx);
extern uint32_t w_pick_color(int32_t x, int32_t y, int32_t sample_composite);
extern void w_draw_affine_shape(float x0, float y0, float x1, float y1,
    const float *matrix, int is_ellipse, int erase_flag, uint32_t color);
extern void w_select_ellipse(int32_t x, int32_t y, int32_t w, int32_t h, int32_t op_mode);
extern void w_select_lasso(const int32_t *points_xy, int32_t point_count, int32_t op_mode);
extern void w_select_feather(int32_t radius);
extern int32_t w_select_wand(int32_t layer_idx, int32_t seed_x, int32_t seed_y, int32_t tolerance, int32_t contiguous, int32_t op_mode);
extern int32_t w_select_get_info(int32_t *out_words);
extern int32_t w_select_get_mask(uint8_t *out_mask, uint32_t max_bytes);
extern uint8_t *w_select_get_mask_ptr(void);
extern void w_select_apply_mask(const uint8_t *mask, int32_t x, int32_t y, int32_t w, int32_t h, int32_t op_mode);
extern int32_t w_gif_start(int32_t width, int32_t height, int32_t loop_count);
extern int32_t w_gif_append_layer_frame(int32_t layer_idx, int32_t delay_ms);
extern int32_t w_gif_finalize(void);
extern int32_t w_gif_get_size(void);
extern uint8_t *w_gif_get_buffer(uint32_t size);

EC_API void ec_dry_all_water(void) { w_dry_all_water(); }
EC_API void ec_step_water_diffusion(int32_t steps) { w_step_water_diffusion(steps); }
EC_API void ec_select_rect(int32_t x, int32_t y, int32_t w, int32_t h, int32_t op_mode) {
    w_select_rect(x, y, w, h, op_mode);
}
EC_API void ec_select_all(int32_t op_mode) { w_select_all(op_mode); }
EC_API void ec_select_clear(void) { w_select_clear(); }
EC_API void ec_select_invert(void) { w_select_invert(); }

EC_API int32_t ec_layer_get_order_count(void) { return w_layer_get_order_count(); }
EC_API int32_t ec_layer_get_order(int32_t pos) { return w_layer_get_order(pos); }
EC_API uint8_t ec_layer_get_opacity(int32_t idx) { return w_layer_get_opacity(idx); }
EC_API uint8_t ec_layer_get_visible(int32_t idx) { return w_layer_get_visible(idx); }
EC_API int32_t ec_layer_get_blend_mode(int32_t idx) { return w_layer_get_blend_mode(idx); }
EC_API int32_t ec_layer_get_alpha_lock(int32_t idx) { return w_layer_get_alpha_lock(idx); }
EC_API int32_t ec_layer_get_clipping(int32_t idx) { return w_layer_get_clipping(idx); }
EC_API int32_t ec_layer_move_up(int32_t idx) { return w_layer_move_up(idx); }
EC_API int32_t ec_layer_move_down(int32_t idx) { return w_layer_move_down(idx); }
EC_API int32_t ec_layer_resize(int32_t idx, int32_t w, int32_t h, int32_t resample) {
    return w_layer_resize(idx, w, h, resample);
}
EC_API uint32_t ec_pick_color(int32_t x, int32_t y, int32_t sample_composite) {
    uint32_t c = w_pick_color(x, y, sample_composite);
    return ((c >> 24) << 24) | ((c & 0xffu) << 16) | (c & 0xff00u) | ((c >> 16) & 0xffu);
}
EC_API void ec_canvas_flip_h(void) {
    int32_t n = w_layer_get_order_count();
    for (int32_t i = 0; i < n; i++) w_layer_flip_h(w_layer_get_order(i));
    w_invalidate_layers();
    force_composite();
}
EC_API void ec_canvas_flip_v(void) {
    int32_t n = w_layer_get_order_count();
    for (int32_t i = 0; i < n; i++) w_layer_flip_v(w_layer_get_order(i));
    w_invalidate_layers();
    force_composite();
}
EC_API void ec_draw_affine_shape(
    float x0, float y0, float x1, float y1,
    const float matrix6[6], int32_t is_ellipse, int32_t erase, uint32_t color
) {
    float id[6] = {1.f, 0.f, 0.f, 1.f, 0.f, 0.f};
    w_draw_affine_shape(x0, y0, x1, y1, matrix6 ? matrix6 : id, is_ellipse, erase, color);
    w_invalidate_layers();
    force_composite();
}
EC_API void ec_select_ellipse(int32_t x, int32_t y, int32_t w, int32_t h, int32_t op_mode) {
    w_select_ellipse(x, y, w, h, op_mode);
}
EC_API void ec_select_lasso(const int32_t *points_xy, int32_t point_count, int32_t op_mode) {
    w_select_lasso(points_xy, point_count, op_mode);
}
EC_API void ec_select_feather(int32_t radius) { w_select_feather(radius); }
EC_API int32_t ec_select_wand(int32_t layer_idx, int32_t seed_x, int32_t seed_y, int32_t tolerance, int32_t contiguous, int32_t op_mode) {
    return w_select_wand(layer_idx, seed_x, seed_y, tolerance, contiguous, op_mode);
}
EC_API int32_t ec_select_get_info(int32_t out_words[6]) { return w_select_get_info(out_words); }
EC_API int32_t ec_select_get_mask(uint8_t *out_mask, uint32_t max_bytes) { return w_select_get_mask(out_mask, max_bytes); }
EC_API void ec_select_apply_mask(const uint8_t *mask, int32_t x, int32_t y, int32_t w, int32_t h, int32_t op_mode) {
    w_select_apply_mask(mask, x, y, w, h, op_mode);
}
EC_API void ec_clear_selected_pixels(void) {
    int32_t info[6] = {0};
    if (!w_select_get_info(info) || !info[0]) return;
    int32_t active = w_layer_get_active();
    uint32_t *pix = w_layer_get_pixels(active);
    int32_t lw = w_layer_get_width(active), lh = w_layer_get_height(active);
    int32_t cx = info[1], cy = info[2], cw = info[3], ch = info[4];
    int32_t has_mask = info[5];
    uint8_t *mask = has_mask ? w_select_get_mask_ptr() : NULL;
    if (!pix || lw <= 0 || lh <= 0 || cw <= 0 || ch <= 0) return;
    for (int32_t y = 0; y < ch; y++) {
        int32_t py = cy + y;
        if (py < 0 || py >= lh) continue;
        for (int32_t x = 0; x < cw; x++) {
            int32_t px = cx + x;
            if (px < 0 || px >= lw) continue;
            if (has_mask && mask && mask[y * cw + x] == 0) continue;
            pix[py * lw + px] = 0u;
        }
    }
    w_invalidate_layers();
    force_composite();
}
EC_API int32_t ec_fill_selection(uint32_t rgba_color) {
    int32_t info[6] = {0};
    if (!w_select_get_info(info) || !info[0]) return 0;
    int32_t active = w_layer_get_active();
    uint32_t *pix = w_layer_get_pixels(active);
    int32_t lw = w_layer_get_width(active), lh = w_layer_get_height(active);
    int32_t cx = info[1], cy = info[2], cw = info[3], ch = info[4];
    int32_t has_mask = info[5];
    uint8_t *mask = has_mask ? w_select_get_mask_ptr() : NULL;
    if (!pix || lw <= 0 || lh <= 0 || cw <= 0 || ch <= 0) return 0;
    uint32_t sa = (rgba_color >> 24) & 255u;
    uint32_t sr = rgba_color & 255u;
    uint32_t sg = (rgba_color >> 8) & 255u;
    uint32_t sb = (rgba_color >> 16) & 255u;
    for (int32_t y = 0; y < ch; y++) {
        int32_t py = cy + y;
        if (py < 0 || py >= lh) continue;
        for (int32_t x = 0; x < cw; x++) {
            int32_t px = cx + x;
            if (px < 0 || px >= lw) continue;
            uint32_t m = 255u;
            if (has_mask && mask) {
                uint8_t mv = mask[y * cw + x];
                m = (mv == 0u) ? 0u : (mv == 1u ? 255u : (uint32_t)mv);
            }
            if (!m) continue;
            uint32_t eff_a = (sa * m + 127u) / 255u;
            if (!eff_a) continue;
            uint32_t dst = pix[py * lw + px];
            uint32_t da = (dst >> 24) & 255u;
            if (!da || eff_a == 255u) {
                pix[py * lw + px] = (eff_a << 24) | (sb << 16) | (sg << 8) | sr;
                continue;
            }
            uint32_t dr = dst & 255u, dg = (dst >> 8) & 255u, db = (dst >> 16) & 255u;
            uint32_t inv = 255u - eff_a;
            uint32_t oa = eff_a + (da * inv + 127u) / 255u;
            uint32_t num = eff_a * 255u + da * inv;
            uint32_t r = (sr * eff_a * 255u + dr * da * inv + num / 2u) / num;
            uint32_t g = (sg * eff_a * 255u + dg * da * inv + num / 2u) / num;
            uint32_t b = (sb * eff_a * 255u + db * da * inv + num / 2u) / num;
            pix[py * lw + px] = (oa << 24) | (b << 16) | (g << 8) | r;
        }
    }
    w_invalidate_layers();
    force_composite();
    return 1;
}
EC_API int32_t ec_export_gif_layers(const char *path, const int32_t *layer_ids, int32_t count, int32_t delay_ms, int32_t loop_count) {
    if (!path || !layer_ids || count <= 0) return 0;
    if (!w_gif_start(get_width(), get_height(), loop_count)) return 0;
    for (int32_t i = 0; i < count; i++) {
        w_gif_append_layer_frame(layer_ids[i], delay_ms > 0 ? delay_ms : 100);
    }
    int32_t sz = w_gif_finalize();
    if (sz <= 0) return 0;
    uint8_t *buf = w_gif_get_buffer((uint32_t)sz);
    if (!buf) return 0;
    FILE *f = fopen(path, "wb");
    if (!f) return 0;
    size_t wrote = fwrite(buf, 1, (size_t)sz, f);
    fclose(f);
    return wrote == (size_t)sz ? 1 : 0;
}

#include "quadro_svg.h"
typedef struct {
    int32_t orig_id;
    int32_t w, h;
    uint8_t opacity, visible;
    int32_t blend_mode, alpha_lock, clipping;
    uint32_t *pixels;
} ec_svg_layer_snap_t;

EC_API int32_t ec_render_svg_to_rgba(const char *svg_utf8, size_t svg_len, uint32_t *out_rgba, int32_t w, int32_t h, float scale) {
    if (!svg_utf8 || !out_rgba || w <= 0 || h <= 0) return 0;
    quadro_svg_doc_t *doc = quadro_svg_parse_string(svg_utf8, svg_len ? svg_len : strlen(svg_utf8));
    if (!doc) return 0;

    int32_t prev_w = get_width();
    int32_t prev_h = get_height();
    int32_t prev_count = (prev_w > 0 && prev_h > 0) ? w_layer_get_order_count() : 0;
    int32_t prev_active = w_layer_get_active();
    int32_t prev_surface = esenho_surface;
    ec_svg_layer_snap_t *snaps = NULL;
    int32_t saved_n = 0;

    if (prev_count > 0) {
        snaps = (ec_svg_layer_snap_t *)calloc((size_t)prev_count, sizeof(ec_svg_layer_snap_t));
        if (snaps) {
            for (int32_t i = 0; i < prev_count; i++) {
                int32_t id = w_layer_get_order(i);
                int32_t lw = w_layer_get_width(id);
                int32_t lh = w_layer_get_height(id);
                uint32_t *src = w_layer_get_pixels(id);
                if (!src || lw <= 0 || lh <= 0) continue;
                size_t bytes = (size_t)lw * (size_t)lh * sizeof(uint32_t);
                uint32_t *copy = (uint32_t *)malloc(bytes);
                if (!copy) continue;
                memcpy(copy, src, bytes);
                snaps[saved_n].orig_id = id;
                snaps[saved_n].w = lw;
                snaps[saved_n].h = lh;
                snaps[saved_n].opacity = w_layer_get_opacity(id);
                snaps[saved_n].visible = w_layer_get_visible(id);
                snaps[saved_n].blend_mode = w_layer_get_blend_mode(id);
                snaps[saved_n].alpha_lock = w_layer_get_alpha_lock(id);
                snaps[saved_n].clipping = w_layer_get_clipping(id);
                snaps[saved_n].pixels = copy;
                saved_n++;
            }
        }
    }

    ec_reset_layers_clean();
    int ok = quadro_svg_render(doc, out_rgba, w, h, scale > 0.f ? scale : 1.f);
    quadro_svg_doc_free(doc);

    if (saved_n > 0) {
        w_init((uint32_t)prev_w, (uint32_t)prev_h);
        ec_reset_layers_clean();
        int32_t restore_active = 3;
        for (int32_t i = 0; i < saved_n; i++) {
            int32_t dst_id = (i == 0) ? 3 : w_layer_add();
            if (dst_id < 0) continue;
            if (snaps[i].w != prev_w || snaps[i].h != prev_h) {
                w_layer_resize(dst_id, snaps[i].w, snaps[i].h, 0);
            }
            uint32_t *dst = w_layer_get_pixels(dst_id);
            if (dst && snaps[i].pixels) {
                memcpy(dst, snaps[i].pixels, (size_t)snaps[i].w * (size_t)snaps[i].h * sizeof(uint32_t));
            }
            w_layer_set_opacity(dst_id, snaps[i].opacity);
            w_layer_set_visible(dst_id, snaps[i].visible);
            w_layer_set_blend_mode(dst_id, snaps[i].blend_mode);
            w_layer_set_alpha_lock(dst_id, snaps[i].alpha_lock);
            w_layer_set_clipping(dst_id, snaps[i].clipping);
            if (snaps[i].orig_id == prev_active) restore_active = dst_id;
        }
        w_layer_select(restore_active);
        esenho_surface = prev_surface;
        w_invalidate_layers();
        force_composite();
    }
    if (snaps) {
        for (int32_t i = 0; i < saved_n; i++) free(snaps[i].pixels);
        free(snaps);
    }
    return ok ? 1 : 0;
}
