/**
 * Pure C11 BrushPresetModels JSON loader using QuickJS's built-in JSON parser.
 * Mirrors BrushPresetModels.kt fields, aliases, pressure curve, realism, and plugin params.
 */

#include "esenho_core.h"
#include "quickjs.h"

#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static int ec_p_int(JSContext *ctx, JSValueConst obj, const char *key, int32_t *out) {
    JSValue v = JS_GetPropertyStr(ctx, obj, key);
    if (JS_IsUndefined(v) || JS_IsNull(v)) { JS_FreeValue(ctx, v); return 0; }
    int32_t iv = 0;
    int ok = JS_ToInt32(ctx, &iv, v) == 0;
    JS_FreeValue(ctx, v);
    if (ok) *out = iv;
    return ok;
}

static int ec_p_str(JSContext *ctx, JSValueConst obj, const char *key, char *out, size_t cap) {
    JSValue v = JS_GetPropertyStr(ctx, obj, key);
    if (!JS_IsString(v)) { JS_FreeValue(ctx, v); return 0; }
    const char *s = JS_ToCString(ctx, v);
    int ok = 0;
    if (s) {
        snprintf(out, cap, "%s", s);
        ok = 1;
    }
    JS_FreeCString(ctx, s);
    JS_FreeValue(ctx, v);
    return ok;
}

static int ec_p_hex(const char *s, uint32_t *out_rgba) {
    if (!s || s[0] != '#') return 0;
    size_t n = strlen(s + 1);
    unsigned int r = 0, g = 0, b = 0, a = 255;
    if (n == 6) {
        if (sscanf(s + 1, "%02x%02x%02x", &r, &g, &b) != 3) return 0;
    } else if (n == 8) {
        if (sscanf(s + 1, "%02x%02x%02x%02x", &a, &r, &g, &b) != 4) return 0;
    } else return 0;
    *out_rgba = (a << 24) | (b << 16) | (g << 8) | r;
    return 1;
}

EC_API int32_t ec_brush_apply_preset_json(
    const char *json_utf8,
    size_t json_len,
    ec_curve_runtime_t *rt_opt,
    uint32_t *out_rgba_color_opt,
    int32_t *out_has_color_opt
) {
    if (!json_utf8) return 0;
    size_t len = json_len ? json_len : strlen(json_utf8);
    JSRuntime *rt = JS_NewRuntime();
    if (!rt) return 0;
    JSContext *ctx = JS_NewContext(rt);
    if (!ctx) { JS_FreeRuntime(rt); return 0; }

    JSValue obj = JS_ParseJSON(ctx, json_utf8, len, "<preset>");
    if (JS_IsException(obj) || !JS_IsObject(obj)) {
        if (JS_IsException(obj)) JS_FreeValue(ctx, JS_GetException(ctx));
        JS_FreeValue(ctx, obj);
        JS_FreeContext(ctx);
        JS_FreeRuntime(rt);
        return 0;
    }

    char engine[64] = "parametric";
    ec_p_str(ctx, obj, "engine", engine, sizeof(engine));
    if (engine[0] == '\0' || strcmp(engine, "default") == 0 || strcmp(engine, "classic") == 0 ||
        strcmp(engine, "dynamic") == 0 || strcmp(engine, "mypaint") == 0 || strcmp(engine, "parametric") == 0) {
        ec_brush_select("classic");
    } else {
        ec_brush_select(ec_preset_canonical_id(engine));
    }

    static const struct { const char *key; int32_t id; } param_map[] = {
        { "size", 1 }, { "opacity", 2 }, { "hardness", 3 }, { "flow", 4 }, { "spacing", 5 },
        { "angle", 6 }, { "roundness", 7 }, { "scatter", 8 }, { "tolerance", 9 },
        { "smudge", 10 }, { "wetness", 11 }, { "grain", 12 }, { "tex_mode", 13 },
        { "shape_id", 14 }, { "mode", 15 }, { "tex_angle", 16 }, { "texture_scale", 17 },
        { "smoothing", 19 }, { "midpoint", 20 }, { "texture_contrast", 21 }, { "auto_rotate", 22 },
        { "velocity", 23 }, { "taper_in", 24 }, { "taper_out", 25 }, { "fade", 26 },
        { "size_jitter", 27 }, { "angle_jitter", 28 }, { "opacity_jitter", 29 }, { "color_jitter", 30 },
        { "dab_blend", 31 }, { "subpixel", 32 }, { "depletion", 33 }, { "color_pickup", 34 },
        { "pressure_size", 39 }, { "pressure_flow", 40 }, { "tilt_angle", 41 }, { "buildup", 42 },
        { "water", 50 }, { "bleed", 51 }, { "granulation", 52 }, { "fringe", 53 },
        { "pigment_mode", 54 }, { "impasto", 55 }, { "drying_rate", 56 }, { "tex_scale_with_size", 57 },
        { "realism_flexibility", 58 }, { "realism_recovery", 59 }, { "realism_bristle_count", 60 },
        { "realism_bristle_spread", 61 }, { "realism_bristle_irregularity", 62 },
        { "realism_size_variation", 63 }, { "realism_flow_variation", 64 },
        { "realism_pigment_variation", 65 }, { "realism_variation_length", 66 },
        { "realism_paper_response", 67 }, { "realism_paper_depth", 68 }, { "realism_friction", 69 },
        { "realism_deposition_profile", 70 }, { "realism_deposition_strength", 71 },
        { "realism_tip_wear", 72 }, { "realism_pressure_size", 73 }, { "realism_pressure_flow", 74 },
        { "realism_pressure_opacity", 75 }, { "realism_pressure_deformation", 76 },
        { "realism_pressure_opacity_enabled", 77 }
    };

    int32_t v = 0;
    for (size_t i = 0; i < sizeof(param_map) / sizeof(param_map[0]); i++) {
        if (ec_p_int(ctx, obj, param_map[i].key, &v)) {
            if (param_map[i].id == 1) ec_brush_set_size((float)v);
            else ec_brush_set_param(param_map[i].id, v);
            if (param_map[i].id == 2) ec_brush_set_procedural_opacity((float)v / 100.0f);
        }
    }

    char shape[64] = {0};
    if (ec_p_str(ctx, obj, "shape", shape, sizeof(shape))) {
        if (strcmp(shape, "0") == 0) ec_select_shape("circle");
        else if (strcmp(shape, "1") == 0) ec_select_shape("square");
        else if (strcmp(shape, "2") == 0) ec_select_shape("chisel");
        else ec_select_shape(shape);
    }

    char texture[64] = {0};
    if (ec_p_str(ctx, obj, "texture", texture, sizeof(texture)) && texture[0] != '\0') {
        int32_t slot = ec_select_texture(texture);
        int32_t is_none = strcmp(texture, "none") == 0;
        ec_brush_set_param(18, is_none ? -1 : slot);
        if (is_none) ec_brush_set_param(13, 0);
    }

    int32_t p_min = 0, p_max = 100;
    char p_curve[32] = "linear";
    int has_p = ec_p_int(ctx, obj, "pressure_min", &p_min) |
                ec_p_int(ctx, obj, "pressure_max", &p_max) |
                ec_p_str(ctx, obj, "pressure_curve", p_curve, sizeof(p_curve));
    if (has_p) {
        int32_t type = 0;
        float gamma = 1.0f;
        if (strcmp(p_curve, "soft") == 0) type = 1;
        else if (strcmp(p_curve, "hard") == 0) type = 2;
        else if (strcmp(p_curve, "s-curve") == 0) type = 3;
        else {
            char *end = NULL;
            float parsed = strtof(p_curve, &end);
            if (end && end != p_curve && *end == '\0' && isfinite(parsed)) { type = 4; gamma = parsed; }
        }
        ec_brush_set_pressure_map(p_min, p_max, type, gamma);
        if (rt_opt) {
            rt_opt->base_pressure_min = p_min;
            rt_opt->base_pressure_max = p_max;
            snprintf(rt_opt->base_pressure_curve, sizeof(rt_opt->base_pressure_curve), "%s", p_curve);
        }
    }

    if (out_has_color_opt) *out_has_color_opt = 0;
    char color[32] = {0};
    if (ec_p_str(ctx, obj, "color", color, sizeof(color)) && color[0] != '\0') {
        uint32_t rgba = 0;
        if (ec_p_hex(color, &rgba)) {
            if (out_rgba_color_opt) *out_rgba_color_opt = rgba;
            if (out_has_color_opt) *out_has_color_opt = 1;
        }
    }

    JSValue pstate = JS_GetPropertyStr(ctx, obj, "plugin_state");
    if (JS_IsObject(pstate)) {
        JSValue parr = JS_GetPropertyStr(ctx, pstate, "params");
        if (JS_IsArray(ctx, parr)) {
            uint32_t n = 0;
            JSValue lv = JS_GetPropertyStr(ctx, parr, "length");
            JS_ToUint32(ctx, &n, lv);
            JS_FreeValue(ctx, lv);
            for (uint32_t i = 0; i < n; i++) {
                JSValue ev = JS_GetPropertyUint32(ctx, parr, i);
                int32_t iv = 0;
                if (JS_ToInt32(ctx, &iv, ev) == 0) ec_brush_set_plugin_param((int32_t)i, iv);
                JS_FreeValue(ctx, ev);
            }
        }
        JS_FreeValue(ctx, parr);
    }
    JS_FreeValue(ctx, pstate);

    JS_FreeValue(ctx, obj);
    JS_FreeContext(ctx);
    JS_FreeRuntime(rt);
    return 1;
}
