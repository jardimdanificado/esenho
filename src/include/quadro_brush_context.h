#ifndef QUADRO_BRUSH_CONTEXT_H
#define QUADRO_BRUSH_CONTEXT_H

#include "quadro.h"

typedef struct {
    int32_t type;            // W_MODE_DRAW, W_MODE_SMUDGE, W_MODE_BLEND, W_MODE_FILL, W_MODE_LASSO_FILL
    int32_t shape;           // Texture ID for tip shape (0=circle, 1=square, 2=chisel, or custom texture)
    int32_t size;            // Radius in px (1..512)
    int32_t opacity;         // 0..100 %
    int32_t hardness;        // 0..100 %
    int32_t flow;            // 0..100 %
    int32_t spacing;         // 1..500 % of size
    int32_t angle;           // 0..359 deg
    int32_t roundness;       // 1..100 %
    int32_t scatter;         // 0..200 %
    int32_t smudge_strength; // 0..100 %
    int32_t wetness;         // 0..100 %
    int32_t grain;           // 0..100 %
    int32_t tolerance;       // 0..255 (for fill)
    int32_t tex_mode;        // 0=off, 1=paper, 2=canvas, 3=noise, 4=dots, 5=grid, 6=grunge, 7=hatch
    int32_t tex_angle;       // 0..359 deg
    int32_t tex_scale;       // 1..500 %
    int32_t smooth;          // 0..100 % stroke smoothing
    int32_t midpoint;        // 0..100 % bezier midpoint ratio (default 50)
    int32_t tex_contrast;    // 0..200 % grain texture contrast (default 100)
    int32_t auto_rotate;     // 0=off, 1=on (follows trajectory angle)
    int32_t velocity;        // 0..100 % velocity dynamics sensitivity
    int32_t taper_in;        // taper in distance in px (0..500)
    int32_t taper_out;       // taper out distance in px (0..500)
    int32_t fade;            // fade stroke distance in px (0=off, 1..5000)
    int32_t size_jitter;     // 0..100 %
    int32_t angle_jitter;    // 0..360 deg
    int32_t opacity_jitter;  // 0..100 %
    int32_t color_jitter;    // 0..100 %
    int32_t dab_blend;       // 0=normal, 1=multiply, 2=screen, 3=overlay, 4=dodge, 5=add
    int32_t subpixel;        // 0=off, 1=on
    int32_t depletion;       // 0..100 %
    int32_t color_pickup;    // 0..100 %
    int32_t dual_shape;      // -1=none, or layer id
    int32_t dual_size;       // 1..500 % (default 100)
    int32_t dual_spacing;    // 1..500 % (default 20)
    int32_t symmetry;        // 0=off, 1=vertical, 2=horizontal, 3=both
    int32_t pressure_size;   // 0=off, 1=on (stylus pressure scales size)
    int32_t pressure_flow;   // 0=off, 1=on (stylus pressure scales flow)
    int32_t tilt_angle;      // 0=off, 1=on (stylus tilt controls angle/roundness)
    int32_t buildup;         // 0=off (Photoshop stroke opacity ceiling), 1=on (continuous accumulation)
    int32_t water;           // 0..100 % (water saturation in brush)
    int32_t bleed;           // 0..100 % (watercolor spread / diffusion)
    int32_t granulation;     // 0..100 % (pigment settling into paper texture)
    int32_t fringe;          // 0..100 % (edge darkening / coffee-ring effect)
    int32_t pigment_mode;    // 0=digital RGB, 1=subtractive physical pigment
    int32_t impasto;         // 0..100 % (3D oil/acrylic paint thickness relief)
    int32_t drying_rate;     // 0..100 % (evaporation rate)
    int32_t tex_scale_with_size; // 0=fixed texture scale, 1=scale texture proportionally with brush size
} w_brush_config_t;

w_brush_config_t w_brush_config_param(w_brush_config_t config, wframebuffer_t *texture,
        int32_t param_id, int32_t val);
int w_apply_trajectory_ink(const wframebuffer_t *ink, int x, int y);
int w_apply_trajectory_result(const wframebuffer_t *result, int x, int y);

/* Segment ABI. The host maps pressure and records input once. A segment plugin
 * owns spacing, symmetry, pressure response, opacity, flow and material contact.
 * Old render_dab plugins retain their original host-side processing. All views
 * are borrowed for one call. Pointers are native or WASM linear-memory offsets. */
#define W_BRUSH_CONTEXT_VERSION 2u
typedef struct {
    uint32_t generation, *tags, *original, *subpixels;
    uint8_t *mask;
} w_brush_coverage_t;

typedef struct {
    uint32_t version, bytes;
    int32_t phase; /* 0 begin, 1 move, 2 end (may contain a final segment) */
    float x, y, previous_x, previous_y;
    float pressure, tilt_x, tilt_y, direction_deg, speed;
    float distance, elapsed, dt; /* px, seconds, seconds */
    uint32_t color;
    int32_t eraser, pressure_milli, surface, alpha_locked;
    const w_brush_config_t *config;
    const int32_t *realism;
    struct w_realism_state *material_state;
    int32_t realism_enabled, realism_coverage_enabled;
    int32_t trajectory_deg; /* last established heading, including the previous stroke */
    wframebuffer_t target, tip, dual_tip, texture;
    uint8_t *water, *height;
    w_brush_coverage_t coverage;
    int32_t clip_x, clip_y, clip_width, clip_height;
    const uint8_t *clip_mask;
    uint32_t *scratch, scratch_pixels;
    void *state; /* zeroed on begin, preserved through end */
    uint32_t state_bytes, random_state;
    int32_t dirty_x0, dirty_y0, dirty_x1, dirty_y1; /* inclusive, empty if inverted */
} w_brush_context_t;

static inline int w_brush_clipped(const w_brush_context_t *c, int x, int y) {
    x -= c->clip_x;
    y -= c->clip_y;
    return (uint32_t)x >= (uint32_t)c->clip_width || (uint32_t)y >= (uint32_t)c->clip_height ||
        (c->clip_mask && !c->clip_mask[y * c->clip_width + x]);
}

static inline void w_brush_dirty(w_brush_context_t *c, int x0, int y0, int x1, int y1) {
    if (x0 < 0) x0 = 0;
    if (y0 < 0) y0 = 0;
    if (x1 >= c->target.width) x1 = c->target.width - 1;
    if (y1 >= c->target.height) y1 = c->target.height - 1;
    if (x0 > x1 || y0 > y1) return;
    if (x0 < c->dirty_x0) c->dirty_x0 = x0;
    if (y0 < c->dirty_y0) c->dirty_y0 = y0;
    if (x1 > c->dirty_x1) c->dirty_x1 = x1;
    if (y1 > c->dirty_y1) c->dirty_y1 = y1;
}

static inline uint32_t w_brush_random(w_brush_context_t *c) {
    uint32_t x = c->random_state ? c->random_state : 0x87654321u;
    x ^= x << 13;
    x ^= x >> 17;
    return c->random_state = x ^ (x << 5);
}

typedef void (*w_brush_segment_fn)(w_brush_context_t *);
void w_brush_preview_segment(w_brush_segment_fn render, uint32_t *buffer, int w, int h, uint32_t color);
int w_brush_is_fill(void);
int32_t w_brush_get_type(void);
void w_brush_set_tool_color_override(int32_t enabled, uint32_t color);
uint32_t *w_brush_acquire_tool_mask(int cw, int ch);
void w_brush_clear_tool_mask(uint32_t *mask, int cw, int ch, int x0, int y0, int x1, int y1);
int w_brush_apply_tool_mask(uint32_t *pixels, int cw, int ch,
    const uint32_t *mask, int mask_stride, int mask_ox, int mask_oy,
    int x0, int y0, int x1, int y1,
    float move_dx, float move_dy, float radius,
    uint32_t color, uint32_t coverage, int textured);
void w_brush_apply_tool_fallback(uint32_t *pixels, int cw, int ch,
    float cx, float cy, float move_dx, float move_dy, float radius,
    uint32_t color, uint32_t coverage, int textured);
void w_brush_set_seed(uint32_t seed);
/* In-process stroke prototype. Opaque snapshots contain config, RNG, material,
 * heading and asset slots, never canvas pixels. Not a persistence ABI. */
size_t w_brush_snapshot_size(void);
void w_brush_snapshot_capture(void *snapshot);
void w_brush_snapshot_multiply(void *snapshot, float size, float opacity);
void w_brush_snapshot_restore(const void *snapshot, int initial);
uint32_t w_brush_snapshot_seed(const void *snapshot);
size_t w_brush_snapshot_export(const void *snapshot, uint8_t *out, size_t capacity);
int w_brush_snapshot_import(void *snapshot, const uint8_t *data, size_t size);
void w_brush_dispatch_segment(w_brush_segment_fn render, int32_t phase,
    float x, float y, float px, float py, uint32_t color, int32_t eraser,
    int32_t pressure, int32_t tilt_x, int32_t tilt_y, float dt);
#endif
