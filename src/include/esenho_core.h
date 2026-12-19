#ifndef ESENHO_CORE_H
#define ESENHO_CORE_H

/**
 * Pure C11 Wagnostic-style core API for Esenho.
 *
 * Zero Java, zero JNI, zero Android dependencies.
 * Unifies:
 *   - Core Quadro engine (src/quadro.c)
 *   - Native plugin brushes + studio brushes (106 brushes) & filters (97 filters)
 *   - Exact parity dispatch extracted from android/app/src/main/cpp/esenho_jni.c
 *   - Exact response-curve engine ported from BrushResponseCurve / BrushCurveInputs /
 *     BrushParameterScope / BrushPresetAliases / BrushCurveRuntime
 *   - Exact software transform engine ported from TransformState.kt
 */

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

#if defined(_WIN32)
  #define EC_API __declspec(dllexport)
#elif defined(__GNUC__) || defined(__clang__)
  #define EC_API __attribute__((visibility("default")))
#else
  #define EC_API
#endif

#define EC_MAX_CURVE_POINTS   32
#define EC_MAX_CURVE_BINDINGS 64
#define EC_MAX_DIRTY_RECTS    32
#define EC_MAX_UNDO_DEPTH     24
#define EC_MAX_CHOICE_OPTIONS 32

/* ── Wagnostic-inspired Flat State View ── */
typedef struct {
    int32_t x;
    int32_t y;
    int32_t w;
    int32_t h;
} ec_rect_t;

typedef struct {
    uint32_t width;
    uint32_t height;
    /* Dynamic bitfield pixel format matching Wagnostic convention.
     * Quadro native composite/layer pixels are straight RGBA bytes in LE uint32:
     *   r: 8<<0, g: 8<<8, b: 8<<16, a: 8<<24. */
    uint32_t r_bits, r_shift;
    uint32_t g_bits, g_shift;
    uint32_t b_bits, b_shift;
    uint32_t a_bits, a_shift;
    uint32_t *pixels;
    uint32_t dirty_count;
    ec_rect_t dirty_rects[EC_MAX_DIRTY_RECTS];
    int32_t active_layer;
    int32_t surface;
    int32_t symmetry;
    int32_t stroke_replay;
    int32_t can_undo;
    int32_t can_redo;
    uint64_t ticks_ms;
    char brush_id[64];
} ec_state_t;

/* ── Response Curves (exact port of BrushResponseCurve.java & BrushCurveInputs.java) ── */
typedef enum {
    EC_INTERP_LINEAR = 0,
    EC_INTERP_SMOOTH = 1,
    EC_INTERP_STEPS  = 2
} ec_curve_interp_t;

typedef enum {
    EC_INPUT_PRESSURE = 0,
    EC_INPUT_SPEED,
    EC_INPUT_DISTANCE,
    EC_INPUT_TIME,
    EC_INPUT_TILT,
    EC_INPUT_DIRECTION,
    EC_INPUT_NOISE,
    EC_INPUT_POS_X,
    EC_INPUT_POS_Y,
    EC_INPUT_RADIAL_CENTER,
    EC_INPUT_COLOR_R,
    EC_INPUT_COLOR_G,
    EC_INPUT_COLOR_B,
    EC_INPUT_COLOR_A,
    EC_INPUT_COLOR_LUMA,
    EC_INPUT_GUIDE_PROGRESS,
    EC_INPUT_GUIDE_INDEX,
    EC_INPUT_GUIDE_LENGTH,
    EC_INPUT_GUIDE_CURVATURE,
    EC_INPUT_GUIDE_BOUNDS_X,
    EC_INPUT_GUIDE_BOUNDS_Y
} ec_curve_input_t;

typedef enum {
    EC_TARGET_SLIDER = 0,
    EC_TARGET_SWITCH = 1,
    EC_TARGET_CHOICE = 2
} ec_target_kind_t;

typedef struct {
    float xs[EC_MAX_CURVE_POINTS];
    float ys[EC_MAX_CURVE_POINTS];
    float slopes[EC_MAX_CURVE_POINTS];
    int32_t count;
    ec_curve_interp_t interpolation;
} ec_curve_t;

typedef struct {
    float x, y, dab_x, dab_y;
    float pressure, tilt, direction, speed, distance;
    float canvas_width, canvas_height;
    float color_r, color_g, color_b, color_a;
    float guide_progress, guide_index, guide_length, guide_curvature;
    float guide_bounds_x, guide_bounds_y;
    int32_t has_guide;
    double started_at, last_at, elapsed;
    int32_t stroke_seed;
    int32_t has_dab;
} ec_curve_inputs_t;

typedef struct {
    int32_t id;
    char name[64];
    float min_val;
    float max_val;
    ec_target_kind_t kind;
    char owner[64];
    const char *options[EC_MAX_CHOICE_OPTIONS];
    int32_t option_count;
} ec_curve_target_t;

typedef struct {
    ec_curve_target_t target;
    ec_curve_t curve;
    ec_curve_input_t input;
    float scale;
    int32_t repeat;
    float low;
    float high;
    int32_t enabled;
} ec_curve_binding_t;

typedef struct {
    int32_t id;
    ec_curve_target_t target;
    float base_value;
    float current_value;
    int32_t has_current;
} ec_curve_slot_t;

typedef struct {
    ec_curve_inputs_t inputs;
    ec_curve_binding_t bindings[EC_MAX_CURVE_BINDINGS];
    int32_t binding_count;
    ec_curve_slot_t slots[EC_MAX_CURVE_BINDINGS];
    int32_t slot_count;
    int32_t intrinsic_ids[4];
    int32_t intrinsic_vals[4];
    int32_t intrinsic_count;
    int32_t active;
    int32_t is_preset_classic;
    int32_t base_pressure_min;
    int32_t base_pressure_max;
    char base_pressure_curve[32];
    int32_t base_shape_id;
    char base_texture_name[64];
    int32_t base_tex_slot;
    int32_t base_tex_mode;
    char active_brush_id[64];
    float last_pressure;
    int32_t last_tilt_x;
    int32_t last_tilt_y;
    double last_event_at;
    uint32_t current_argb;
} ec_curve_runtime_t;

/* ── Parameter Scope & Preset Aliases (exact port of Java helpers) ── */
EC_API int32_t ec_param_scope_is_common(int32_t id);
EC_API void ec_param_scope_owner(const char *brush_id, int32_t id, char *out, size_t cap);
EC_API int32_t ec_param_scope_matches(
    const char *stored_owner,
    const char *stored_name,
    const char *brush_id,
    int32_t id,
    const char *current_name
);
EC_API const char *ec_preset_canonical_id(const char *id);
EC_API int32_t ec_preset_is_alias(const char *id);
EC_API void ec_preset_canonical_tool_id(const char *id, char *out, size_t cap);

/* ── Curve Math API ── */
EC_API int32_t ec_curve_init(
    ec_curve_t *out,
    const float *xs,
    const float *ys,
    int32_t count,
    ec_curve_interp_t interpolation
);
EC_API float ec_curve_value_at(const ec_curve_t *curve, float input);
EC_API float ec_curve_map_output(
    float output,
    float low,
    float high,
    float min_val,
    float max_val,
    int32_t discrete
);
EC_API int32_t ec_curve_input_from_name(const char *name, ec_curve_input_t *out);
EC_API ec_curve_interp_t ec_curve_interp_from_name(const char *name);

EC_API void ec_curve_inputs_init(ec_curve_inputs_t *in);
EC_API void ec_curve_inputs_set_canvas_color(ec_curve_inputs_t *in, float w, float h, uint32_t argb);
EC_API void ec_curve_inputs_set_guide(
    ec_curve_inputs_t *in,
    float progress,
    float line_index_norm,
    float total_length,
    float curvature,
    float bounds_x,
    float bounds_y
);
EC_API void ec_curve_inputs_clear_guide(ec_curve_inputs_t *in);
EC_API void ec_curve_inputs_begin(
    ec_curve_inputs_t *in,
    float x,
    float y,
    float pressure,
    float tilt_x,
    float tilt_y,
    double seconds
);
EC_API void ec_curve_inputs_event(
    ec_curve_inputs_t *in,
    float x,
    float y,
    float pressure,
    float tilt_x,
    float tilt_y,
    double seconds
);
EC_API void ec_curve_inputs_dab(ec_curve_inputs_t *in, float x, float y);
EC_API float ec_curve_inputs_value(
    const ec_curve_inputs_t *in,
    ec_curve_input_t input,
    float scale,
    int32_t repeat,
    int32_t salt
);

EC_API float ec_curve_binding_evaluate(
    const ec_curve_binding_t *binding,
    const ec_curve_inputs_t *inputs,
    float base_value
);

EC_API void ec_curve_runtime_init(ec_curve_runtime_t *rt);
EC_API void ec_curve_runtime_clear_bindings(ec_curve_runtime_t *rt);
EC_API int32_t ec_curve_runtime_add_binding(ec_curve_runtime_t *rt, const ec_curve_binding_t *binding);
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
);
EC_API void ec_curve_runtime_event(
    ec_curve_runtime_t *rt,
    float x,
    float y,
    float pressure,
    int32_t tilt_x,
    int32_t tilt_y,
    double seconds,
    uint32_t argb_color
);
EC_API void ec_curve_runtime_apply_at(ec_curve_runtime_t *rt, float x, float y, uint32_t argb_color);
EC_API void ec_curve_runtime_end(ec_curve_runtime_t *rt);

/* ── Software Transform Engine (exact port of TransformState.kt) ── */
typedef enum {
    EC_TRANSFORM_NEAREST  = 0,
    EC_TRANSFORM_BILINEAR = 1
} ec_transform_interp_t;

typedef enum {
    EC_TRANSFORM_PROJECTIVE = 0, /* Perspective / Scale / Rotate / Skew */
    EC_TRANSFORM_DISTORT    = 1  /* Two affine triangles with shared diagonal */
} ec_transform_mode_t;

typedef struct {
    float v[9]; /* row-major: [scaleX, skewX, transX, skewY, scaleY, transY, persp0, persp1, persp2] */
} ec_mat3_t;

EC_API int32_t ec_mat3_poly_to_poly(const float *src_xy, const float *dst_xy, int32_t point_count, ec_mat3_t *out);
EC_API int32_t ec_mat3_invert(const ec_mat3_t *m, ec_mat3_t *out);
EC_API uint32_t ec_interpolate_premultiplied_argb(
    uint32_t p00, uint32_t p10, uint32_t p01, uint32_t p11,
    float w00, float w10, float w01, float w11
);
EC_API int32_t ec_transform_warp_argb(
    const uint32_t *src_pixels,
    int32_t src_w,
    int32_t src_h,
    const float dst_pts[8], /* TL, TR, BR, BL */
    ec_transform_mode_t mode,
    ec_transform_interp_t interp,
    uint32_t *dst_pixels,   /* caller-owned, zeroed or pre-filled backdrop */
    int32_t dst_w,
    int32_t dst_h
);
/* Same exact algorithm operating on Quadro straight RGBA bytes (R|G<<8|B<<16|A<<24). */
EC_API int32_t ec_transform_warp_rgba(
    const uint32_t *src_pixels,
    int32_t src_w,
    int32_t src_h,
    const float dst_pts[8],
    ec_transform_mode_t mode,
    ec_transform_interp_t interp,
    uint32_t *dst_pixels,
    int32_t dst_w,
    int32_t dst_h
);

/* ── Core Engine (zero-JNI extraction of esenho_jni.c) ── */
EC_API void ec_init(int32_t width, int32_t height);
EC_API void ec_resize(int32_t width, int32_t height);
EC_API void ec_get_state(ec_state_t *out);
EC_API int32_t ec_get_width(void);
EC_API int32_t ec_get_height(void);
EC_API uint32_t *ec_render(void);
EC_API void ec_force_composite(void);
EC_API void ec_set_surface(int32_t surface);
EC_API int32_t ec_get_surface(void);

/* ── Layers ── */
EC_API int32_t ec_layer_add(void);
EC_API void ec_layer_select(int32_t idx);
EC_API int32_t ec_layer_get_active(void);
EC_API void ec_layer_clear(int32_t idx);
EC_API void ec_layer_delete(int32_t idx);
EC_API int32_t ec_layer_duplicate(int32_t idx);
EC_API int32_t ec_layer_merge_down(int32_t idx);
EC_API void ec_layer_set_opacity(int32_t idx, uint32_t opacity);
EC_API void ec_layer_set_visible(int32_t idx, int32_t visible);
EC_API void ec_layer_set_blend_mode(int32_t idx, int32_t mode);
EC_API void ec_layer_set_alpha_lock(int32_t idx, int32_t locked);
EC_API void ec_layer_set_clipping(int32_t idx, int32_t clipping);
EC_API void ec_layer_flip_h(int32_t idx);
EC_API void ec_layer_flip_v(int32_t idx);
EC_API void ec_layer_adjust_hsv(int32_t idx, int32_t d_hue, int32_t d_sat, int32_t d_val);
EC_API uint32_t *ec_layer_get_pixels(int32_t idx);
EC_API int32_t ec_layer_get_width(int32_t idx);
EC_API int32_t ec_layer_get_height(int32_t idx);

/* ── Undo / Redo ── */
EC_API uint64_t ec_push_undo(void);
EC_API uint64_t ec_undo(void);
EC_API uint64_t ec_redo(void);
EC_API int32_t ec_can_undo(void);
EC_API int32_t ec_can_redo(void);

/* ── Brushes (Classic/Parametric + 106 Native/Studio Plugins) ── */
EC_API int32_t ec_brush_count(void);
EC_API const char *ec_brush_id(int32_t idx);
EC_API const char *ec_brush_info(int32_t idx);
EC_API int32_t ec_brush_select(const char *brush_id);
EC_API void ec_brush_reset(void);
EC_API void ec_brush_set_size(float size);
EC_API void ec_brush_set_type(int32_t type);
EC_API void ec_brush_set_shape(int32_t shape);
EC_API void ec_brush_set_param(int32_t param_id, int32_t val);
EC_API void ec_brush_set_plugin_param(int32_t param_idx, int32_t val);
EC_API void ec_brush_set_pressure_map(int32_t min_pct, int32_t max_pct, int32_t curve, float gamma);
EC_API void ec_brush_set_procedural_spacing(float spacing);
EC_API void ec_brush_set_procedural_opacity(float opacity);
EC_API void ec_brush_set_symmetry(int32_t mode);
EC_API int32_t ec_select_shape(const char *shape_name);
EC_API int32_t ec_select_texture(const char *tex_name);
EC_API void ec_set_stroke_replay(int32_t enabled);

/* Exact nativeStrokeExt equivalent. If explicit_dt >= 0, uses it deterministically
 * (no wall clock read). If explicit_dt < 0, uses stroke_replay formula or clock_gettime. */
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
);

/* Stroke with full curve runtime evaluation active. */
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
);

/* ── Filters (all 97 native filters) ── */
EC_API int32_t ec_filter_count(void);
EC_API const char *ec_filter_id(int32_t idx);
EC_API const char *ec_filter_info(int32_t idx);
EC_API int32_t ec_apply_filter(const char *filter_id, int32_t p1, int32_t p2);

/* ── Guide Replay (private kernel instance, zero JNI) ── */
EC_API int32_t ec_guide_stroke(
    uint32_t *out_pixels,
    int32_t w,
    int32_t h,
    uint32_t color,
    uint32_t seed,
    int32_t surface,
    const char *brush_id,
    const float *points_xypm,   /* tuples: x, y, mapped_pressure_milli, phase */
    int32_t point_float_count,
    const int32_t *changes_ipv, /* tuples: point_index, param_id, value */
    int32_t change_int_count,
    int32_t apply_x,
    int32_t apply_y,
    int32_t clip,
    int32_t replace,
    const uint32_t *clip_pixels,
    int32_t eraser,
    int32_t brush_type
);

/* ── Water & Selection ── */
EC_API void ec_dry_all_water(void);
EC_API void ec_step_water_diffusion(int32_t steps);
EC_API void ec_select_rect(int32_t x, int32_t y, int32_t w, int32_t h, int32_t op_mode);
EC_API void ec_select_all(int32_t op_mode);
EC_API void ec_select_clear(void);
EC_API void ec_select_invert(void);

/* ── QuickJS Procedural Brushes (zero JNI) ── */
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
} ec_js_brush_limits_t;

EC_API void ec_js_brush_set_limits(const ec_js_brush_limits_t *limits);
EC_API void ec_js_brush_get_limits(ec_js_brush_limits_t *out);
EC_API void ec_js_brush_reset_limits(void);
EC_API const char *ec_js_brush_begin(const char *source, const char *params_json, float spacing);
EC_API void ec_js_brush_set_param(const char *name, int32_t value);
EC_API const char *ec_js_brush_segment(
    int32_t phase, float x, float y, float pressure,
    int32_t tilt_x, int32_t tilt_y, uint32_t color, int32_t erase, float explicit_dt
);
EC_API void ec_js_brush_cancel(void);
EC_API const char *ec_js_brush_preview(
    const char *source, const char *params_json,
    uint32_t *out_argb_200x140, int32_t out_len
);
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
);

/* ── Vector Guide Fill Engine & Kotlin XorWow RNG (exact port of VectorGuideApplicator.kt) ── */
typedef struct {
    uint32_t x, y, z, w, v, addend;
} ec_xorwow_t;

EC_API void ec_xorwow_init(ec_xorwow_t *rng, int32_t seed);
EC_API uint32_t ec_xorwow_next_u32(ec_xorwow_t *rng);
EC_API float ec_xorwow_next_float(ec_xorwow_t *rng);

typedef enum {
    EC_FILL_PARALLEL = 0,
    EC_FILL_CROSSHATCH,
    EC_FILL_TRIPLE_HATCH,
    EC_FILL_DIAMOND_HATCH,
    EC_FILL_CONTOUR_INSET,
    EC_FILL_CONTOUR_OUTLINE,
    EC_FILL_CONCENTRIC_CIRCLES,
    EC_FILL_RADIAL_RAYS,
    EC_FILL_BRICK_GRID,
    EC_FILL_DOT_GRID,
    EC_FILL_CROSS_STIPPLE,
    EC_FILL_ORGANIC_WEAVE,
    EC_FILL_STIPPLING,
    EC_FILL_SCRIBBLE,
    EC_FILL_ZIGZAG,
    EC_FILL_WAVY_FLOW,
    EC_FILL_SPIRAL
} ec_fill_pattern_t;

typedef struct {
    const float *xy;     /* interleaved x0, y0, x1, y1, ... */
    int32_t float_count; /* 2 * vertex_count */
} ec_guide_poly_t;

typedef struct {
    float x, y, pressure;
} ec_stroke_pt_t;

typedef struct {
    ec_stroke_pt_t *points;
    int32_t count;
} ec_guide_polyline_t;

typedef struct {
    ec_fill_pattern_t pattern;
    float angle_deg;
    float spacing;
    float overshoot;
    float jitter;
    int32_t seed;
    int32_t even_odd;
} ec_guide_fill_config_t;

typedef struct {
    ec_guide_polyline_t *lines;
    int32_t count;
} ec_guide_polyline_list_t;

EC_API int32_t ec_guide_generate_fill(
    const ec_guide_poly_t *polys,
    int32_t poly_count,
    const ec_guide_fill_config_t *cfg,
    ec_guide_polyline_list_t *out
);
EC_API void ec_guide_free_polylines(ec_guide_polyline_list_t *list);
EC_API int32_t ec_guide_apply_fill_polylines(
    const ec_guide_polyline_list_t *list,
    int32_t w, int32_t h,
    uint32_t color, uint32_t seed, int32_t surface,
    const char *brush_id, float size_px, int32_t hardness,
    int32_t opacity, int32_t flow, int32_t spacing
);

/* ── Lossless PNG & .esenho (format 9 ZIP) I/O ── */
EC_API int32_t ec_save_png_rgba(const char *path, const uint32_t *rgba_pixels, int32_t w, int32_t h);
EC_API int32_t ec_load_png_rgba(const char *path, uint32_t **out_pixels, int32_t *out_w, int32_t *out_h);
EC_API int32_t ec_save_active_layer_png(const char *path);
EC_API int32_t ec_save_composite_png(const char *path);
EC_API int32_t ec_save_project_esenho(const char *path, const char *layer_names_json);
EC_API int32_t ec_load_project_esenho(const char *path);

/* ── Extended Layer / Selection / Drawing / SVG / GIF Wrappers ── */
EC_API int32_t ec_layer_get_order_count(void);
EC_API int32_t ec_layer_get_order(int32_t pos);
EC_API uint8_t ec_layer_get_opacity(int32_t idx);
EC_API uint8_t ec_layer_get_visible(int32_t idx);
EC_API int32_t ec_layer_get_blend_mode(int32_t idx);
EC_API int32_t ec_layer_get_alpha_lock(int32_t idx);
EC_API int32_t ec_layer_get_clipping(int32_t idx);
EC_API int32_t ec_layer_move_up(int32_t idx);
EC_API int32_t ec_layer_move_down(int32_t idx);
EC_API int32_t ec_layer_resize(int32_t idx, int32_t w, int32_t h, int32_t resample);
EC_API uint32_t ec_pick_color(int32_t x, int32_t y, int32_t sample_composite);
EC_API void ec_canvas_flip_h(void);
EC_API void ec_canvas_flip_v(void);
EC_API void ec_draw_affine_shape(
    float x0, float y0, float x1, float y1,
    const float matrix6[6], int32_t is_ellipse, int32_t erase, uint32_t color
);
EC_API void ec_select_ellipse(int32_t x, int32_t y, int32_t w, int32_t h, int32_t op_mode);
EC_API void ec_select_lasso(const int32_t *points_xy, int32_t point_count, int32_t op_mode);
EC_API void ec_select_feather(int32_t radius);
EC_API int32_t ec_select_wand(int32_t layer_idx, int32_t seed_x, int32_t seed_y, int32_t tolerance, int32_t contiguous, int32_t op_mode);
EC_API int32_t ec_select_get_info(int32_t out_words[6]);
EC_API int32_t ec_select_get_mask(uint8_t *out_mask, uint32_t max_bytes);
EC_API void ec_select_apply_mask(const uint8_t *mask, int32_t x, int32_t y, int32_t w, int32_t h, int32_t op_mode);
EC_API void ec_clear_selected_pixels(void);
EC_API int32_t ec_fill_selection(uint32_t rgba_color);
EC_API int32_t ec_export_gif_layers(const char *path, const int32_t *layer_ids, int32_t count, int32_t delay_ms, int32_t loop_count);
EC_API int32_t ec_render_svg_to_rgba(const char *svg_utf8, size_t svg_len, uint32_t *out_rgba, int32_t w, int32_t h, float scale);

/* ── Brush Preset JSON Loader (BrushPresetModels.kt fields + aliases + realism) ── */
EC_API int32_t ec_brush_apply_preset_json(
    const char *json_utf8,
    size_t json_len,
    ec_curve_runtime_t *rt_opt,
    uint32_t *out_rgba_color_opt,
    int32_t *out_has_color_opt
);

/* ── Pixel Clipboard (copy / cut / paste honoring selection & alpha lock) ── */
EC_API int32_t ec_clipboard_copy(int32_t layer_idx, int32_t use_selection);
EC_API int32_t ec_clipboard_cut(int32_t layer_idx, int32_t use_selection);
EC_API int32_t ec_clipboard_paste(int32_t dst_layer_idx, int32_t x, int32_t y);
EC_API void ec_clipboard_clear(void);
EC_API int32_t ec_clipboard_has_data(void);
EC_API int32_t ec_clipboard_info(int32_t *out_w, int32_t *out_h, int32_t *out_origin_x, int32_t *out_origin_y);

/* ── Layer Groups ── */
typedef struct {
    int32_t id;
    int32_t parent_id;
    int32_t visible;
    int32_t expanded;
    int32_t opacity;
    char name[64];
} ec_group_info_t;

EC_API int32_t ec_group_count(void);
EC_API int32_t ec_group_create(const char *name, int32_t parent_id);
EC_API int32_t ec_group_set(
    int32_t id, const char *name_opt, int32_t parent_id_opt,
    int32_t visible_opt, int32_t opacity_opt, int32_t expanded_opt
);
EC_API int32_t ec_group_remove(int32_t id);
EC_API int32_t ec_group_move(int32_t id, int32_t delta);
EC_API int32_t ec_group_assign_layer(int32_t layer_id, int32_t group_id);
EC_API int32_t ec_group_get_layer_group(int32_t layer_id);
EC_API int32_t ec_group_get_info(int32_t index, ec_group_info_t *out);
EC_API void ec_group_clear_all(void);

/* ── Color Palettes ── */
#define EC_MAX_PALETTE_COLORS 256
typedef struct {
    int32_t id;
    int32_t color_count;
    char name[64];
} ec_palette_info_t;

EC_API int32_t ec_palette_count(void);
EC_API int32_t ec_palette_create(const char *name);
EC_API int32_t ec_palette_select(int32_t id);
EC_API int32_t ec_palette_get_active(void);
EC_API int32_t ec_palette_remove(int32_t id);
EC_API int32_t ec_palette_add_color(int32_t id, uint32_t rgba_color);
EC_API int32_t ec_palette_remove_color(int32_t id, int32_t color_index);
EC_API int32_t ec_palette_get_info(int32_t index, ec_palette_info_t *out);
EC_API int32_t ec_palette_get_colors(int32_t id, uint32_t *out_colors, int32_t max_count);
EC_API void ec_palette_clear_all(void);

/* ── In-Memory Custom Brush Preset Catalog ── */
typedef struct {
    int32_t id;
    char name[64];
    char category[64];
    const char *json;
} ec_brush_preset_entry_t;

EC_API int32_t ec_brush_preset_count(void);
EC_API int32_t ec_brush_preset_save(const char *name, const char *category, const char *preset_json);
EC_API int32_t ec_brush_preset_get(int32_t index, ec_brush_preset_entry_t *out);
EC_API int32_t ec_brush_preset_find(int32_t id, ec_brush_preset_entry_t *out);
EC_API int32_t ec_brush_preset_remove(int32_t id);
EC_API void ec_brush_preset_clear_all(void);

/* ── Vector Guide Booleans & Selection Conversion ── */
typedef enum {
    EC_BOOL_UNION      = 0,
    EC_BOOL_INTERSECT  = 1,
    EC_BOOL_DIFFERENCE = 2,
    EC_BOOL_XOR        = 3
} ec_bool_op_t;

EC_API int32_t ec_guide_boolean(
    ec_bool_op_t op,
    const float *subj_xy, int32_t subj_count,
    const float *clip_xy, int32_t clip_count,
    float *out_xy, int32_t max_out_points
);
EC_API int32_t ec_guide_boolean_multi(
    ec_bool_op_t op,
    const float *subj_xy, int32_t subj_count,
    const float *clip_xy, int32_t clip_count,
    ec_guide_polyline_list_t *out
);
EC_API int32_t ec_guide_poly_to_selection(
    const float *xy, int32_t point_count, int32_t op_mode
);

/* ── Vector Guide JS Fill Patterns (VectorGuideJsPattern.kt compatible) ── */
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
);

/* ── Vector Text Outlines (stb_truetype backend) ── */
EC_API int32_t ec_guide_text_has_backend(void);
EC_API int32_t ec_guide_text_load_font(const char *ttf_path);
EC_API int32_t ec_guide_text_load_font_mem(const uint8_t *ttf_data, size_t size);
EC_API void ec_guide_text_unload_font(void);
EC_API int32_t ec_guide_text_to_polylines(
    const char *utf8_text,
    float x,
    float y,
    float size_px,
    float flatness,
    ec_guide_polyline_list_t *out,
    char *err_buf,
    size_t err_cap
);

/* ── Optional WASM Brushes (wasm3 freestanding runtime) ── */
EC_API int32_t ec_wasm_brush_has_backend(void);
EC_API const char *ec_wasm_brush_begin(const uint8_t *wasm_bytes, size_t wasm_size, const char *entry_name);
EC_API const char *ec_wasm_brush_segment(
    int32_t phase, float x, float y, float pressure,
    int32_t tilt_x, int32_t tilt_y, uint32_t color, int32_t erase, float explicit_dt
);
EC_API void ec_wasm_brush_cancel(void);

#ifdef __cplusplus
}
#endif

#endif /* ESENHO_CORE_H */
