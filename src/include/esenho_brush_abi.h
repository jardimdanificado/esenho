#ifndef ESENHO_BRUSH_ABI_H
#define ESENHO_BRUSH_ABI_H

/**
 * Portable C11 ABI for the Esenho Brush & Stylized SVG Engine.
 *
 * Unifies:
 *   1. Built-in Quadro stroke kernels (quadro.c / quadro_brush_dynamics.c)
 *   2. Plugin brushes (src/plugins/brushes/ C sources or .wasm)
 *   3. Response-curve evaluation (matching Android BrushCurveRuntime)
 *   4. Synthetic SVG path sampling (pressure, tilt, velocity, time from static paths)
 *   5. Dual output: RGBA pixel buffer or expanded SVG vector paths
 */

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

#define ESB_ABI_VERSION_MAJOR 1
#define ESB_ABI_VERSION_MINOR 0

#if defined(_WIN32)
  #define ESB_API __declspec(dllexport)
#elif defined(__GNUC__) || defined(__clang__)
  #define ESB_API __attribute__((visibility("default")))
#else
  #define ESB_API
#endif

typedef struct esb_context esb_context_t;
typedef struct esb_brush   esb_brush_t;

typedef enum {
    ESB_OK = 0,
    ESB_ERR_INVALID_ARG = -1,
    ESB_ERR_NO_MEMORY   = -2,
    ESB_ERR_NOT_FOUND   = -3,
    ESB_ERR_UNSUPPORTED = -4,
    ESB_ERR_PARSE       = -5,
    ESB_ERR_BUFFER_TOO_SMALL = -6
} esb_status_t;

typedef enum {
    ESB_OUTPUT_RGBA_PREMUL = 0,
    ESB_OUTPUT_RGBA_STRAIGHT = 1,
    ESB_OUTPUT_SVG_PATHS = 2
} esb_output_mode_t;

typedef enum {
    ESB_CURVE_INPUT_PRESSURE = 0,
    ESB_CURVE_INPUT_VELOCITY = 1,
    ESB_CURVE_INPUT_TILT     = 2,
    ESB_CURVE_INPUT_TIME     = 3,
    ESB_CURVE_INPUT_PROGRESS = 4, /* 0..1 along SVG path length */
    ESB_CURVE_INPUT_CURVATURE = 5 /* Local path curvature proxy */
} esb_curve_input_t;

typedef struct {
    float x;
    float y;
} esb_vec2_t;

typedef struct {
    float x;
    float y;
    float pressure; /* 0.0 .. 1.0 (default 1.0) */
    float tilt_x;   /* -90 .. 90 deg */
    float tilt_y;   /* -90 .. 90 deg */
    float velocity; /* normalized 0.0 .. 1.0 */
    float time_sec; /* elapsed stroke time in seconds */
} esb_stroke_point_t;

typedef struct {
    int32_t param_id;       /* W_PARAM_* or >= 10000 for plugin params */
    esb_curve_input_t input;
    esb_vec2_t points[16];  /* Piecewise-linear / monotonic spline control points */
    uint8_t point_count;
    float min_out;
    float max_out;
    uint8_t enabled;
} esb_curve_t;

typedef struct {
    float step_px;          /* Resampling interval in pixels (default 2.0) */
    float taper_in;         /* 0.0 .. 1.0 synthetic pressure ramp-in */
    float taper_out;        /* 0.0 .. 1.0 synthetic pressure ramp-out */
    float base_pressure;    /* 0.0 .. 1.0 (default 1.0) */
    float virtual_speed_px; /* Used to synthesize time_sec & velocity */
    float curvature_tilt;   /* 0.0 .. 1.0 maps path tangent/curvature to tilt */
    uint32_t seed;          /* Deterministic jitter seed */
} esb_svg_sample_opts_t;

typedef struct {
    uint32_t width;
    uint32_t height;
    uint32_t stride_bytes;  /* 0 = width * 4 */
    uint8_t *pixels;        /* Caller-owned RGBA buffer */
    esb_output_mode_t format;
} esb_surface_t;

typedef struct {
    float scale;            /* Rasterization / sampling scale (default 1.0) */
    uint32_t default_argb;  /* Fallback stroke color */
    float default_width_px; /* Fallback stroke width */
    esb_svg_sample_opts_t sample_opts;
} esb_svg_render_opts_t;

typedef struct {
    float default_spacing;
    const char *(*get_info)(void);
    void (*init)(int32_t w, int32_t h);
    void (*set_param)(int32_t idx, int32_t val);
    void (*stroke_begin)(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
    void (*render_dab)(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
    void (*stroke_end)(void);
} esb_plugin_vtable_t;

/* ── Lifecycle ── */
ESB_API uint32_t esb_abi_version(void);
ESB_API esb_context_t *esb_context_create(void);
ESB_API void esb_context_destroy(esb_context_t *ctx);

/* ── Brush Registration & Presets ── */
ESB_API esb_status_t esb_register_builtin_brushes(esb_context_t *ctx);
ESB_API esb_status_t esb_register_plugin_brush(
    esb_context_t *ctx,
    const char *brush_id,
    const esb_plugin_vtable_t *vtable,
    esb_brush_t **out_brush
);
ESB_API esb_status_t esb_load_esbrush_memory(
    esb_context_t *ctx,
    const uint8_t *bundle_bytes,
    size_t bundle_size,
    esb_brush_t **out_brush
);
ESB_API esb_brush_t *esb_find_brush(esb_context_t *ctx, const char *brush_id);
ESB_API void esb_brush_destroy(esb_brush_t *brush);

/* ── Brush Parameters & Dynamics Curves ── */
ESB_API esb_status_t esb_brush_set_param(esb_brush_t *brush, int32_t param_id, float value);
ESB_API esb_status_t esb_brush_set_curves(esb_brush_t *brush, const esb_curve_t *curves, size_t count);

/* ── Synthetic SVG Path Sampling ── */
ESB_API esb_status_t esb_sample_svg_path(
    const char *svg_d,
    const esb_svg_sample_opts_t *opts,
    esb_stroke_point_t *out_points,
    size_t max_points,
    size_t *out_count
);

/* ── Raster Rendering (Points or Full SVG) ── */
ESB_API esb_status_t esb_stroke_points_rgba(
    esb_context_t *ctx,
    esb_brush_t *brush,
    uint32_t argb_color,
    float base_size_px,
    const esb_stroke_point_t *points,
    size_t point_count,
    esb_surface_t *surface
);

ESB_API esb_status_t esb_render_svg_rgba(
    esb_context_t *ctx,
    const char *svg_utf8,
    size_t svg_len,
    const esb_svg_render_opts_t *opts,
    esb_surface_t *surface
);

/* ── Pure Vector Output (for Vector Editors: Figma, Inkscape, Penpot) ── */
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
);

#ifdef __cplusplus
}
#endif

#endif /* ESENHO_BRUSH_ABI_H */
