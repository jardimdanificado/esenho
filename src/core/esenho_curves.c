/**
 * Pure C11 port of:
 *   - BrushResponseCurve.java
 *   - BrushCurveInputs.java
 *   - BrushParameterScope.java
 *   - BrushPresetAliases.java
 *   - BrushCurveRuntime.kt
 *
 * Uses exact IEEE-754 operations and Java Math.round(float) semantics
 * (floorf(x + 0.5f) for finite values) to match JVM/Android bit-for-bit.
 */

#include "esenho_core.h"

#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

static inline int32_t ec_java_roundf(float v) {
    if (!isfinite(v)) return 0;
    return (int32_t)floorf(v + 0.5f);
}

static inline float ec_clamp01(float v) {
    if (!isfinite(v)) return 0.0f;
    if (v < 0.0f) return 0.0f;
    if (v > 1.0f) return 1.0f;
    return v;
}

static inline float ec_clampf(float v, float lo, float hi) {
    if (v < lo) return lo;
    if (v > hi) return hi;
    return v;
}

static inline int32_t ec_clampi(int32_t v, int32_t lo, int32_t hi) {
    if (v < lo) return lo;
    if (v > hi) return hi;
    return v;
}

/* ── BrushParameterScope.java ── */
EC_API int32_t ec_param_scope_is_common(int32_t id) {
    return id == 1 || id == 2 || id == 4 || id == 5 || id == 19 || id == 20;
}

EC_API void ec_param_scope_owner(const char *brush_id, int32_t id, char *out, size_t cap) {
    if (!out || cap == 0) return;
    if (ec_param_scope_is_common(id)) {
        out[0] = '\0';
        return;
    }
    if (id >= 10000 && brush_id) {
        snprintf(out, cap, "wasm:%s", brush_id);
        return;
    }
    snprintf(out, cap, "classic");
}

EC_API int32_t ec_param_scope_matches(
    const char *stored_owner,
    const char *stored_name,
    const char *brush_id,
    int32_t id,
    const char *current_name
) {
    if (!stored_owner) return 0;
    if (id >= 10000) {
        if (!brush_id || !stored_name || stored_name[0] == '\0' || !current_name) return 0;
        char expected[128];
        snprintf(expected, sizeof(expected), "wasm:%s", brush_id);
        return strcmp(expected, stored_owner) == 0 && strcmp(stored_name, current_name) == 0;
    }
    if (brush_id && !ec_param_scope_is_common(id)) return 0;
    char own[128];
    ec_param_scope_owner(brush_id, id, own, sizeof(own));
    return strcmp(own, stored_owner) == 0;
}

/* ── BrushPresetAliases.java ── */
EC_API const char *ec_preset_canonical_id(const char *id) {
    if (!id) return NULL;
    if (strcmp(id, "inker") == 0) return "studio_inker";
    if (strcmp(id, "airbrush") == 0) return "soft_airbrush";
    return id;
}

EC_API int32_t ec_preset_is_alias(const char *id) {
    if (!id) return 0;
    return strcmp(id, ec_preset_canonical_id(id)) != 0;
}

EC_API void ec_preset_canonical_tool_id(const char *id, char *out, size_t cap) {
    if (!out || cap == 0) return;
    if (!id) {
        out[0] = '\0';
        return;
    }
    if (strncmp(id, "preset:", 7) == 0) {
        snprintf(out, cap, "preset:%s", ec_preset_canonical_id(id + 7));
        return;
    }
    snprintf(out, cap, "%s", id);
}

/* ── BrushResponseCurve.java ── */
static float ec_secant(const ec_curve_t *c, int32_t i) {
    return (c->ys[i + 1] - c->ys[i]) / (c->xs[i + 1] - c->xs[i]);
}

EC_API int32_t ec_curve_init(
    ec_curve_t *out,
    const float *xs,
    const float *ys,
    int32_t count,
    ec_curve_interp_t interpolation
) {
    if (!out || !xs || !ys || count < 2 || count > EC_MAX_CURVE_POINTS) return 0;
    memset(out, 0, sizeof(*out));
    out->count = count;
    out->interpolation = interpolation;
    for (int32_t i = 0; i < count; i++) {
        if (!isfinite(xs[i]) || !isfinite(ys[i]) ||
            xs[i] < 0.0f || xs[i] > 1.0f || ys[i] < 0.0f || ys[i] > 1.0f ||
            (i > 0 && xs[i] - xs[i - 1] < 0.0001f)) {
            return 0;
        }
        out->xs[i] = xs[i];
        out->ys[i] = ys[i];
    }
    if (out->xs[0] != 0.0f || out->xs[count - 1] != 1.0f) return 0;

    for (int32_t i = 0; i < count; i++) {
        if (i == 0) {
            out->slopes[i] = ec_secant(out, 0);
        } else if (i == count - 1) {
            out->slopes[i] = ec_secant(out, i - 1);
        } else {
            float left = ec_secant(out, i - 1);
            float right = ec_secant(out, i);
            if (left * right <= 0.0f) {
                out->slopes[i] = 0.0f;
            } else {
                float h0 = out->xs[i] - out->xs[i - 1];
                float h1 = out->xs[i + 1] - out->xs[i];
                float w0 = 2.0f * h1 + h0;
                float w1 = h1 + 2.0f * h0;
                out->slopes[i] = (w0 + w1) / (w0 / left + w1 / right);
            }
        }
    }
    return 1;
}

EC_API float ec_curve_value_at(const ec_curve_t *c, float input) {
    if (!c || c->count < 2) return 0.0f;
    if (!isfinite(input)) input = 0.0f;
    if (input <= 0.0f) return c->ys[0];
    if (input >= 1.0f) return c->ys[c->count - 1];

    int32_t i = 0;
    while (i < c->count - 2 && input >= c->xs[i + 1]) i++;
    if (c->interpolation == EC_INTERP_STEPS) return c->ys[i];

    float h = c->xs[i + 1] - c->xs[i];
    float t = (input - c->xs[i]) / h;
    if (c->interpolation != EC_INTERP_SMOOTH) {
        return c->ys[i] + (c->ys[i + 1] - c->ys[i]) * t;
    }

    float t2 = t * t;
    float t3 = t2 * t;
    float value = (2.0f * t3 - 3.0f * t2 + 1.0f) * c->ys[i]
                + (t3 - 2.0f * t2 + t) * h * c->slopes[i]
                + (-2.0f * t3 + 3.0f * t2) * c->ys[i + 1]
                + (t3 - t2) * h * c->slopes[i + 1];
    float lo = c->ys[i] < c->ys[i + 1] ? c->ys[i] : c->ys[i + 1];
    float hi = c->ys[i] > c->ys[i + 1] ? c->ys[i] : c->ys[i + 1];
    return ec_clampf(value, lo, hi);
}

EC_API float ec_curve_map_output(
    float output,
    float low,
    float high,
    float min_val,
    float max_val,
    int32_t discrete
) {
    float normalized = ec_clampf(low + (high - low) * output, 0.0f, 1.0f);
    float value = min_val + (max_val - min_val) * normalized;
    return discrete ? (float)ec_java_roundf(value) : value;
}

EC_API ec_curve_interp_t ec_curve_interp_from_name(const char *name) {
    if (!name) return EC_INTERP_SMOOTH;
    if (strcmp(name, "linear") == 0) return EC_INTERP_LINEAR;
    if (strcmp(name, "steps") == 0) return EC_INTERP_STEPS;
    return EC_INTERP_SMOOTH;
}

EC_API int32_t ec_curve_input_from_name(const char *name, ec_curve_input_t *out) {
    if (!name || !out) return 0;
    static const struct { const char *name; ec_curve_input_t val; } map[] = {
        { "pressure",        EC_INPUT_PRESSURE },
        { "speed",           EC_INPUT_SPEED },
        { "distance",        EC_INPUT_DISTANCE },
        { "time",            EC_INPUT_TIME },
        { "tilt",            EC_INPUT_TILT },
        { "direction",       EC_INPUT_DIRECTION },
        { "noise",           EC_INPUT_NOISE },
        { "pos_x",           EC_INPUT_POS_X },
        { "pos_y",           EC_INPUT_POS_Y },
        { "radial_center",   EC_INPUT_RADIAL_CENTER },
        { "color_r",         EC_INPUT_COLOR_R },
        { "color_g",         EC_INPUT_COLOR_G },
        { "color_b",         EC_INPUT_COLOR_B },
        { "color_a",         EC_INPUT_COLOR_A },
        { "color_luma",      EC_INPUT_COLOR_LUMA },
        { "guide_progress",  EC_INPUT_GUIDE_PROGRESS },
        { "guide_index",     EC_INPUT_GUIDE_INDEX },
        { "guide_length",    EC_INPUT_GUIDE_LENGTH },
        { "guide_curvature", EC_INPUT_GUIDE_CURVATURE },
        { "guide_bounds_x",  EC_INPUT_GUIDE_BOUNDS_X },
        { "guide_bounds_y",  EC_INPUT_GUIDE_BOUNDS_Y },
    };
    for (size_t i = 0; i < sizeof(map) / sizeof(map[0]); i++) {
        if (strcmp(name, map[i].name) == 0) {
            *out = map[i].val;
            return 1;
        }
    }
    return 0;
}

/* ── BrushCurveInputs.java ── */
static uint32_t ec_hash32(uint32_t v) {
    v ^= v >> 16;
    v *= 0x7feb352du;
    v ^= v >> 15;
    v *= 0x846ca68bu;
    return v ^ (v >> 16);
}

static float ec_random_hash(int32_t index, int32_t seed) {
    return (float)(ec_hash32((uint32_t)index ^ (uint32_t)seed) & 65535u) / 65535.0f;
}

static float ec_phase(float value, int32_t repeat) {
    return repeat ? (value - floorf(value)) : ec_clamp01(value);
}

EC_API void ec_curve_inputs_init(ec_curve_inputs_t *in) {
    if (!in) return;
    memset(in, 0, sizeof(*in));
    in->canvas_width = 1.0f;
    in->canvas_height = 1.0f;
    in->color_a = 1.0f;
}

EC_API void ec_curve_inputs_set_canvas_color(ec_curve_inputs_t *in, float w, float h, uint32_t argb) {
    if (!in) return;
    in->canvas_width = w > 1.0f ? w : 1.0f;
    in->canvas_height = h > 1.0f ? h : 1.0f;
    in->color_a = (float)((argb >> 24) & 0xFFu) / 255.0f;
    in->color_r = (float)((argb >> 16) & 0xFFu) / 255.0f;
    in->color_g = (float)((argb >> 8) & 0xFFu) / 255.0f;
    in->color_b = (float)(argb & 0xFFu) / 255.0f;
}

EC_API void ec_curve_inputs_set_guide(
    ec_curve_inputs_t *in,
    float progress,
    float line_index_norm,
    float total_length,
    float curvature,
    float bounds_x,
    float bounds_y
) {
    if (!in) return;
    in->has_guide = 1;
    in->guide_progress = ec_clamp01(progress);
    in->guide_index = ec_clamp01(line_index_norm);
    in->guide_length = total_length > 0.0f ? total_length : 0.0f;
    in->guide_curvature = ec_clamp01(curvature);
    in->guide_bounds_x = ec_clamp01(bounds_x);
    in->guide_bounds_y = ec_clamp01(bounds_y);
}

EC_API void ec_curve_inputs_clear_guide(ec_curve_inputs_t *in) {
    if (!in) return;
    in->has_guide = 0;
    in->guide_progress = 0.0f;
    in->guide_index = 0.0f;
    in->guide_length = 0.0f;
    in->guide_curvature = 0.0f;
    in->guide_bounds_x = 0.0f;
    in->guide_bounds_y = 0.0f;
}

EC_API void ec_curve_inputs_begin(
    ec_curve_inputs_t *in,
    float x,
    float y,
    float pressure,
    float tilt_x,
    float tilt_y,
    double seconds
) {
    if (!in) return;
    in->x = x;
    in->y = y;
    in->started_at = seconds;
    in->last_at = seconds;
    in->speed = 0.0f;
    in->distance = 0.0f;
    in->direction = 0.0f;
    in->elapsed = 0.0;
    in->has_dab = 0;
    in->stroke_seed = (int32_t)ec_hash32((uint32_t)in->stroke_seed + 0x9e3779b9u);
    in->pressure = ec_clamp01(pressure);
    in->tilt = ec_clamp01((float)hypot((double)tilt_x, (double)tilt_y) / 90.0f);
}

EC_API void ec_curve_inputs_event(
    ec_curve_inputs_t *in,
    float x,
    float y,
    float pressure,
    float tilt_x,
    float tilt_y,
    double seconds
) {
    if (!in) return;
    float dx = x - in->x;
    float dy = y - in->y;
    float d = (float)hypot((double)dx, (double)dy);
    double dt = seconds - in->last_at;
    if (dt < 0.001) dt = 0.001;
    float velocity = d / (float)dt;
    if (velocity > 20000.0f) velocity = 20000.0f;
    in->speed += (velocity - in->speed) * (float)(1.0 - exp(-dt / 0.045));
    if (d > 0.01f) {
        in->direction = (float)fmod(atan2((double)dy, (double)dx) / (2.0 * M_PI) + 1.0, 1.0);
    }
    in->x = x;
    in->y = y;
    in->last_at = seconds;
    double el = seconds - in->started_at;
    in->elapsed = el > 0.0 ? el : 0.0;
    in->pressure = ec_clamp01(pressure);
    in->tilt = ec_clamp01((float)hypot((double)tilt_x, (double)tilt_y) / 90.0f);
}

EC_API void ec_curve_inputs_dab(ec_curve_inputs_t *in, float x, float y) {
    if (!in) return;
    if (in->has_dab) {
        in->distance += (float)hypot((double)(x - in->dab_x), (double)(y - in->dab_y));
    }
    in->dab_x = x;
    in->dab_y = y;
    in->has_dab = 1;
}

EC_API float ec_curve_inputs_value(
    const ec_curve_inputs_t *in,
    ec_curve_input_t input,
    float scale,
    int32_t repeat,
    int32_t salt
) {
    if (!in) return 0.0f;
    if (scale < 0.001f) scale = 0.001f;
    switch (input) {
        case EC_INPUT_SPEED:
            return ec_clamp01(in->speed / scale);
        case EC_INPUT_DISTANCE:
            return ec_phase(in->distance / scale, repeat);
        case EC_INPUT_TIME:
            return ec_phase((float)in->elapsed / scale, repeat);
        case EC_INPUT_TILT:
            return in->tilt;
        case EC_INPUT_DIRECTION:
            return in->direction;
        case EC_INPUT_POS_X:
            return ec_phase(in->dab_x / in->canvas_width, repeat);
        case EC_INPUT_POS_Y:
            return ec_phase(in->dab_y / in->canvas_height, repeat);
        case EC_INPUT_RADIAL_CENTER: {
            float nx = (in->dab_x - in->canvas_width * 0.5f) / (in->canvas_width * 0.5f);
            float ny = (in->dab_y - in->canvas_height * 0.5f) / (in->canvas_height * 0.5f);
            return ec_clamp01((float)(hypot((double)nx, (double)ny) / sqrt(2.0)));
        }
        case EC_INPUT_COLOR_R:
            return in->color_r;
        case EC_INPUT_COLOR_G:
            return in->color_g;
        case EC_INPUT_COLOR_B:
            return in->color_b;
        case EC_INPUT_COLOR_A:
            return in->color_a;
        case EC_INPUT_COLOR_LUMA:
            return ec_clamp01(0.2126f * in->color_r + 0.7152f * in->color_g + 0.0722f * in->color_b);
        case EC_INPUT_GUIDE_PROGRESS:
            return in->has_guide ? in->guide_progress : ec_phase(in->distance / scale, repeat);
        case EC_INPUT_GUIDE_INDEX:
            return in->has_guide ? in->guide_index : 0.0f;
        case EC_INPUT_GUIDE_LENGTH:
            return in->has_guide ? ec_clamp01(in->guide_length / scale) : ec_clamp01(in->distance / scale);
        case EC_INPUT_GUIDE_CURVATURE:
            return in->has_guide ? in->guide_curvature : 0.0f;
        case EC_INPUT_GUIDE_BOUNDS_X:
            return in->has_guide ? in->guide_bounds_x : ec_phase(in->dab_x / in->canvas_width, repeat);
        case EC_INPUT_GUIDE_BOUNDS_Y:
            return in->has_guide ? in->guide_bounds_y : ec_phase(in->dab_y / in->canvas_height, repeat);
        case EC_INPUT_NOISE: {
            float p = in->distance / scale;
            int32_t i = (int32_t)floorf(p);
            float t = p - (float)i;
            t = t * t * (3.0f - 2.0f * t);
            float a = ec_random_hash(i, in->stroke_seed ^ salt);
            float b = ec_random_hash(i + 1, in->stroke_seed ^ salt);
            return a + (b - a) * t;
        }
        case EC_INPUT_PRESSURE:
        default:
            return in->pressure;
    }
}

EC_API float ec_curve_binding_evaluate(
    const ec_curve_binding_t *binding,
    const ec_curve_inputs_t *inputs,
    float base_value
) {
    if (!binding || !inputs) return base_value;
    float x = ec_curve_inputs_value(inputs, binding->input, binding->scale, binding->repeat, binding->target.id);
    float y = ec_curve_value_at(&binding->curve, x);
    if (binding->target.kind == EC_TARGET_SLIDER && base_value != 0.0f) {
        float val = base_value * (binding->low + (binding->high - binding->low) * y);
        return ec_clampf(val, binding->target.min_val, binding->target.max_val);
    }
    return ec_curve_map_output(
        y,
        ec_clamp01(binding->low),
        ec_clamp01(binding->high),
        binding->target.min_val,
        binding->target.max_val,
        binding->target.kind != EC_TARGET_SLIDER
    );
}

/* ── BrushCurveRuntime.kt ── */
extern int32_t w_brush_get_param(int32_t param_id); /* optional helper; fallback handled in core */

static int32_t ec_rt_find_slot(ec_curve_runtime_t *rt, int32_t id) {
    for (int32_t i = 0; i < rt->slot_count; i++) {
        if (rt->slots[i].id == id) return i;
    }
    return -1;
}

static int32_t ec_rt_supports(const ec_curve_runtime_t *rt, const ec_curve_target_t *t) {
    if (t->id < 0 && t->id != -3001 && t->id != -3002 &&
        t->id != -2001 && t->id != -2002 && t->id != -2003) {
        return 0;
    }
    if (t->id == 25) return 0;
    const char *brush_id = (rt->active_brush_id[0] != '\0') ? rt->active_brush_id : NULL;
    if (t->id >= 10000) {
        if (!brush_id) return 0;
        return ec_param_scope_matches(t->owner, t->name, brush_id, t->id, t->name);
    }
    return ec_param_scope_matches(t->owner, "", brush_id, t->id, "");
}

/* Defined in esenho_core.c so runtime drives engine directly with zero JNI. */
extern int32_t ec_core_get_base_param(int32_t id);
extern int32_t ec_core_get_plugin_param(int32_t slot);
extern float ec_core_get_brush_size(void);
extern int32_t ec_core_get_tex_slot(void);
extern int32_t ec_core_get_tex_mode(void);
extern int32_t ec_core_get_shape_id(void);
extern void ec_core_restore_texture(const char *tex_name, int32_t slot, int32_t mode);

static float ec_rt_base_value(const ec_curve_runtime_t *rt, const ec_curve_target_t *t) {
    if (t->id >= 10000) return (float)ec_core_get_plugin_param(t->id - 10000);
    if (t->id == -3001) return (float)rt->base_shape_id;
    if (t->id == -3002) return 0.0f;
    if (t->id == -2001) return (float)rt->base_pressure_min;
    if (t->id == -2002) return (float)rt->base_pressure_max;
    if (t->id == -2003) {
        for (int32_t i = 0; i < t->option_count; i++) {
            if (t->options[i] && strcmp(t->options[i], rt->base_pressure_curve) == 0) {
                return (float)i;
            }
        }
        return 0.0f;
    }
    if (t->id == 1) return ec_core_get_brush_size();
    return (float)ec_core_get_base_param(t->id);
}

static void ec_rt_send(ec_curve_runtime_t *rt, const ec_curve_target_t *t, float value) {
    int32_t id = t->id;
    if (id >= 10000) {
        int32_t bounded = ec_clampi(ec_java_roundf(value), ec_java_roundf(t->min_val), ec_java_roundf(t->max_val));
        ec_brush_set_plugin_param(id - 10000, bounded);
        return;
    }
    if (id == -3001) {
        int32_t idx = ec_java_roundf(value);
        if (idx >= 0 && idx < t->option_count && t->options[idx]) {
            int32_t slot = ec_select_shape(t->options[idx]);
            if (slot >= 0) ec_brush_set_param(14, slot);
        }
        return;
    }
    if (id == -3002) {
        int32_t idx = ec_java_roundf(value);
        if (idx >= 0 && idx < t->option_count && t->options[idx]) {
            const char *key = t->options[idx];
            int32_t slot = ec_select_texture(key);
            int32_t is_none = (strcmp(key, "none") == 0);
            ec_brush_set_param(18, is_none ? -1 : slot);
            ec_brush_set_param(13, is_none ? 0 : 1);
        }
        return;
    }
    if (id >= -2003 && id <= -2001) return; /* combined in send_pressure_map */
    if (id == 1) {
        ec_brush_set_size(ec_clampf(value, 1.0f, 100.0f));
        return;
    }
    int32_t iv = ec_java_roundf(value);
    ec_brush_set_param(id, iv);
    if (id == 2) ec_brush_set_procedural_opacity(ec_clamp01(value / 100.0f));
    if (id == 5 && rt->active_brush_id[0] != '\0') {
        ec_brush_set_procedural_spacing(ec_clampf(value, 2.0f, 100.0f) / 100.0f);
    }
}

static void ec_rt_send_pressure_map(ec_curve_runtime_t *rt) {
    int32_t low = rt->base_pressure_min;
    int32_t high = rt->base_pressure_max;
    const char *key = rt->base_pressure_curve[0] ? rt->base_pressure_curve : "linear";
    int32_t s_low = ec_rt_find_slot(rt, -2001);
    if (s_low >= 0 && rt->slots[s_low].has_current) low = ec_java_roundf(rt->slots[s_low].current_value);
    int32_t s_high = ec_rt_find_slot(rt, -2002);
    if (s_high >= 0 && rt->slots[s_high].has_current) high = ec_java_roundf(rt->slots[s_high].current_value);
    int32_t s_curve = ec_rt_find_slot(rt, -2003);
    if (s_curve >= 0 && rt->slots[s_curve].has_current) {
        int32_t idx = ec_java_roundf(rt->slots[s_curve].current_value);
        if (idx >= 0 && idx < rt->slots[s_curve].target.option_count && rt->slots[s_curve].target.options[idx]) {
            key = rt->slots[s_curve].target.options[idx];
        }
    }
    low = ec_clampi(low, 0, 99);
    high = ec_clampi(high, low + 1, 100);
    int32_t type = 0;
    float gamma = 1.0f;
    if (strcmp(key, "soft") == 0) type = 1;
    else if (strcmp(key, "hard") == 0) type = 2;
    else if (strcmp(key, "s-curve") == 0) type = 3;
    else {
        char *end = NULL;
        float parsed = strtof(key, &end);
        if (end && end != key && *end == '\0' && isfinite(parsed)) {
            type = 4;
            gamma = parsed;
        }
    }
    ec_brush_set_pressure_map(low, high, type, gamma);
}

EC_API void ec_curve_runtime_init(ec_curve_runtime_t *rt) {
    if (!rt) return;
    memset(rt, 0, sizeof(*rt));
    ec_curve_inputs_init(&rt->inputs);
    rt->base_pressure_max = 100;
    snprintf(rt->base_pressure_curve, sizeof(rt->base_pressure_curve), "linear");
    rt->base_tex_slot = -1;
    rt->last_pressure = 0.85f;
}

EC_API void ec_curve_runtime_clear_bindings(ec_curve_runtime_t *rt) {
    if (!rt) return;
    ec_curve_runtime_end(rt);
    rt->binding_count = 0;
}

EC_API int32_t ec_curve_runtime_add_binding(ec_curve_runtime_t *rt, const ec_curve_binding_t *binding) {
    if (!rt || !binding || rt->binding_count >= EC_MAX_CURVE_BINDINGS) return 0;
    rt->bindings[rt->binding_count++] = *binding;
    return 1;
}

EC_API void ec_curve_runtime_begin(
    ec_curve_runtime_t *rt,
    float x,
    float y,
    float pressure,
    int32_t tilt_x,
    int32_t tilt_y,
    double seconds,
    uint32_t argb_color,
    int32_t is_preset_classic,
    const char *active_brush_id
) {
    if (!rt) return;
    ec_curve_runtime_end(rt);
    rt->is_preset_classic = is_preset_classic;
    if (active_brush_id) snprintf(rt->active_brush_id, sizeof(rt->active_brush_id), "%s", active_brush_id);
    else rt->active_brush_id[0] = '\0';

    rt->slot_count = 0;
    rt->intrinsic_count = 0;
    rt->active = 0;
    for (int32_t i = 0; i < rt->binding_count; i++) {
        if (!rt->bindings[i].enabled) continue;
        if (!ec_rt_supports(rt, &rt->bindings[i].target)) continue;
        rt->active = 1;
        int32_t id = rt->bindings[i].target.id;
        if (ec_rt_find_slot(rt, id) < 0 && rt->slot_count < EC_MAX_CURVE_BINDINGS) {
            ec_curve_slot_t *s = &rt->slots[rt->slot_count++];
            s->id = id;
            s->target = rt->bindings[i].target;
            s->base_value = ec_rt_base_value(rt, &s->target);
            s->current_value = 0.0f;
            s->has_current = 0;
        }
    }
    if (!rt->active) return;

    rt->base_shape_id = ec_core_get_shape_id();
    rt->base_tex_slot = ec_core_get_tex_slot();
    rt->base_tex_mode = ec_core_get_tex_mode();

    if (is_preset_classic && rt->active_brush_id[0] == '\0') {
        static const struct { int32_t target; int32_t flag; } pairs[3] = {
            { 1, 39 }, { 4, 40 }, { 2, 77 }
        };
        for (int32_t i = 0; i < 3; i++) {
            if (ec_rt_find_slot(rt, pairs[i].target) >= 0 && ec_rt_find_slot(rt, pairs[i].flag) < 0) {
                rt->intrinsic_ids[rt->intrinsic_count] = pairs[i].flag;
                rt->intrinsic_vals[rt->intrinsic_count] = ec_core_get_base_param(pairs[i].flag);
                rt->intrinsic_count++;
                ec_brush_set_param(pairs[i].flag, 0);
            }
        }
    }
    rt->current_argb = argb_color;
    rt->last_event_at = seconds;
    rt->last_pressure = pressure;
    rt->last_tilt_x = tilt_x;
    rt->last_tilt_y = tilt_y;
    ec_curve_inputs_set_canvas_color(&rt->inputs, (float)ec_get_width(), (float)ec_get_height(), argb_color);
    ec_curve_inputs_begin(&rt->inputs, x, y, pressure, (float)tilt_x, (float)tilt_y, seconds);
}

EC_API void ec_curve_runtime_event(
    ec_curve_runtime_t *rt,
    float x,
    float y,
    float pressure,
    int32_t tilt_x,
    int32_t tilt_y,
    double seconds,
    uint32_t argb_color
) {
    if (!rt || !rt->active) return;
    rt->current_argb = argb_color;
    rt->last_event_at = seconds;
    rt->last_pressure = pressure;
    rt->last_tilt_x = tilt_x;
    rt->last_tilt_y = tilt_y;
    ec_curve_inputs_set_canvas_color(&rt->inputs, (float)ec_get_width(), (float)ec_get_height(), argb_color);
    ec_curve_inputs_event(&rt->inputs, x, y, pressure, (float)tilt_x, (float)tilt_y, seconds);
}

EC_API void ec_curve_runtime_apply_at(ec_curve_runtime_t *rt, float x, float y, uint32_t argb_color) {
    if (!rt || !rt->active) return;
    ec_curve_inputs_set_canvas_color(&rt->inputs, (float)ec_get_width(), (float)ec_get_height(), argb_color);
    ec_curve_inputs_dab(&rt->inputs, x, y);

    int32_t changed_idxs[EC_MAX_CURVE_BINDINGS];
    int32_t changed_count = 0;
    int32_t pressure_changed = 0;

    for (int32_t i = 0; i < rt->binding_count; i++) {
        const ec_curve_binding_t *b = &rt->bindings[i];
        if (!b->enabled || !ec_rt_supports(rt, &b->target)) continue;
        int32_t si = ec_rt_find_slot(rt, b->target.id);
        if (si < 0) continue;
        ec_curve_slot_t *s = &rt->slots[si];
        float output = ec_curve_binding_evaluate(b, &rt->inputs, s->base_value);
        if (b->target.id >= 0 && b->target.id != 1) {
            output = (float)ec_java_roundf(output);
        }
        if (!s->has_current || s->current_value != output) {
            s->current_value = output;
            s->has_current = 1;
            changed_idxs[changed_count++] = si;
            if (b->target.id >= -2003 && b->target.id <= -2001) pressure_changed = 1;
        }
    }
    for (int32_t i = 0; i < changed_count; i++) {
        ec_curve_slot_t *s = &rt->slots[changed_idxs[i]];
        ec_rt_send(rt, &s->target, s->current_value);
    }
    if (pressure_changed) ec_rt_send_pressure_map(rt);
}

EC_API void ec_curve_runtime_end(ec_curve_runtime_t *rt) {
    if (!rt || !rt->active) return;
    int32_t had_pressure = 0;
    for (int32_t i = 0; i < rt->slot_count; i++) {
        ec_curve_slot_t *s = &rt->slots[i];
        s->has_current = 0;
        if (s->id >= -2003 && s->id <= -2001) had_pressure = 1;
        if (s->id == -3001) {
            ec_brush_set_param(14, rt->base_shape_id);
        } else if (s->id == -3002) {
            ec_core_restore_texture(rt->base_texture_name, rt->base_tex_slot, rt->base_tex_mode);
        } else {
            ec_rt_send(rt, &s->target, s->base_value);
        }
    }
    if (had_pressure) ec_rt_send_pressure_map(rt);
    for (int32_t i = 0; i < rt->intrinsic_count; i++) {
        ec_brush_set_param(rt->intrinsic_ids[i], rt->intrinsic_vals[i]);
    }
    rt->slot_count = 0;
    rt->intrinsic_count = 0;
    rt->active = 0;
}
