#ifndef QUADRO_MEDIA_BRUSH_H
#define QUADRO_MEDIA_BRUSH_H

#include "quadro_brush_plugin.h"
#ifdef ESENHO_NATIVE_MATERIALS
#include "esenho_pigment.h"
#endif

enum {
    BALLPOINT, ROLLERBALL, FOUNTAIN, SUMI, LETTERING, GRAPHITE, SIDE_LEAD,
    STUMP, KNEADED, WAX, PASTEL, OIL, KNIFE, DOUBLE_LOAD, SKINNY, FAT, FAN, AIR
};

typedef struct {
    int started;
    float last_x, last_y, distance, bend_x, bend_y, charge, residue;
    uint32_t pigment, seed;
    uint32_t strands[48];
} MediaStroke;

typedef struct {
    uint32_t *pixels, color;
    int width, height, erase, left, top, right, bottom;
    float cx, cy, radius, pressure, speed, step, cosine, sine, dx, dy;
    MediaStroke *stroke;
} MediaDab;

static MediaStroke media_copies[8];
static int media_copy;
static float media_tilt_x, media_tilt_y, media_coverage = 1;
static uint8_t *media_relief;
static const float media_radians = 0.01745329252f;

static float media_min(float first, float second) { return first < second ? first : second; }
static float media_max(float first, float second) { return first > second ? first : second; }
static float media_abs(float value) { return value < 0 ? -value : value; }
static float media_unit(float value) { return media_min(1, media_max(0, value)); }
static float media_amount(int index) { return media_params[index] * 0.01f; }
static float media_noise(MediaStroke *stroke) {
    stroke->seed = stroke->seed * 1664525u + 1013904223u;
    return (stroke->seed >> 8) * (1.0f / 16777216.0f);
}

static void media_deposit(MediaDab *dab, int index, uint32_t paint, float amount) {
    uint32_t alpha = (uint32_t)(255 * media_unit(amount) + 0.5f);
    if (!alpha) return;
    uint32_t under = dab->pixels[index];
    dab->pixels[index] = dab->erase ? w_brush_erase(under, dab->color, alpha) : w_brush_blend_over(paint, under, alpha);
}

static uint32_t media_mix(uint32_t paint, uint32_t pickup, float amount) {
#ifdef ESENHO_NATIVE_MATERIALS
    return pigment_mix(paint, pickup, amount);
#else
    int percent = (int)(100 * media_unit(amount) + 0.5f);
    return (w_brush_blend_pigment(pickup, paint, percent) & 0xffffffu) | (paint & 0xff000000u);
#endif
}

static uint32_t media_sample(MediaDab *dab, float px, float py) {
    if (px < 0 || py < 0 || px >= dab->width || py >= dab->height) return 0;
    return dab->pixels[(int)py * dab->width + (int)px];
}

static float media_ellipse(float along, float across, float major, float minor) {
    float unit_x = along / major, unit_y = across / minor;
    float level = unit_x * unit_x + unit_y * unit_y;
    float distance = (1 - level) / (1 + w_sqrtf(level));
    return media_unit(0.5f + distance * media_min(major, minor));
}

W_EXPORT uint32_t w_brush_get_inputs(void) {
    return W_BRUSH_INPUT_SIZE | W_BRUSH_INPUT_PRESSURE | W_BRUSH_INPUT_SPEED |
           W_BRUSH_INPUT_ANGLE | W_BRUSH_INPUT_OPACITY | W_BRUSH_INPUT_SPACING |
           W_BRUSH_INPUT_PARAMS | MEDIA_EXTRA_INPUTS;
}

W_EXPORT void w_brush_set_param(int32_t index, int32_t value) {
    if ((uint32_t)index >= sizeof(media_params) / sizeof(media_params[0])) return;
    media_params[index] = value < media_lo[index] ? media_lo[index] : value > media_hi[index] ? media_hi[index] : value;
}

W_EXPORT void w_brush_set_context(int copy, float tilt_x, float tilt_y, uint8_t *height_map, float coverage) {
    media_copy = (unsigned)copy < 8 ? copy : 0;
    media_tilt_x = tilt_x;
    media_tilt_y = tilt_y;
    media_relief = height_map;
    media_coverage = media_unit(coverage);
}

W_EXPORT void w_brush_stroke_end(void) {
    for (int copy = 0; copy < 8; ++copy) media_copies[copy].started = 0;
    w_brush_set_context(0, 0, 0, NULL, 1);
}

W_EXPORT void w_brush_init(int32_t width, int32_t height) { w_brush_stroke_end(); }

W_EXPORT void w_brush_stroke_begin(float cx, float cy, float pressure, float tilt_x, float tilt_y,
                                   uint32_t color, int32_t eraser) {
    w_brush_stroke_end();
    w_brush_set_context(0, tilt_x, tilt_y, NULL, 1);
}

static void media_draw(MediaDab *dab);

W_EXPORT void w_brush_render_dab(uint32_t *pixels, int32_t width, int32_t height,
                                float cx, float cy, float radius, float pressure,
                                float angle, float speed, uint32_t color, int32_t eraser) {
    MediaStroke *stroke = &media_copies[media_copy];
    if (!pixels || width < 1 || height < 1 || !(radius > 0) || !(pressure > 0) ||
        !w_color_get_a(color) || !media_coverage) {
        stroke->started = 0;
        return;
    }
    float dx = cx - stroke->last_x, dy = cy - stroke->last_y;
    float step = w_sqrtf(dx * dx + dy * dy);
    if (!stroke->started || step > 2 * radius + 2) {
#ifdef ESENHO_NATIVE_MATERIALS
        stroke->started = 0;
#endif
        dx = dy = step = 0;
        stroke->charge = 1;
        stroke->residue = stroke->distance = stroke->bend_x = stroke->bend_y = 0;
        stroke->seed = 1234567u ^ ((uint32_t)(int)cx * 257u) ^ (uint32_t)(int)cy;
        stroke->pigment = 0;
        for (int strand = 0; strand < 48; ++strand) stroke->strands[strand] = 0;
    }
    stroke->last_x = cx;
    stroke->last_y = cy;
    stroke->distance += step;
    if (step > 0) angle = w_atan2f(dy, dx) / media_radians;
#ifndef __wasm__
    speed *= 0.001f;
#endif
    MediaDab dab = {
        .pixels = pixels, .color = color, .width = width, .height = height, .erase = eraser,
        .cx = cx, .cy = cy, .radius = radius, .pressure = media_unit(pressure),
        .speed = media_max(speed, 0), .step = step, .stroke = stroke, .dx = dx, .dy = dy,
        .cosine = w_cosf(angle * media_radians), .sine = w_sinf(angle * media_radians)
    };
    w_brush_compute_bounds((int)cx, (int)cy, (int)radius + 3, width, height,
                           &dab.left, &dab.top, &dab.right, &dab.bottom);
    media_draw(&dab);
    stroke->started = 1;
}
#endif
