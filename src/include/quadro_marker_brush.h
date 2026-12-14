#ifndef QUADRO_MARKER_BRUSH_H
#define QUADRO_MARKER_BRUSH_H

#include "quadro_brush_plugin.h"

typedef struct {
    float x, y, width, depth, spread, charge;
} MarkerContact;

static MarkerContact marker_last;
static int marker_started;

static float marker_min(float left, float right) { return left < right ? left : right; }
static float marker_max(float left, float right) { return left > right ? left : right; }
static float marker_abs(float value) { return value < 0 ? -value : value; }
static float marker_unit(float value) { return marker_min(1, marker_max(0, value)); }

W_EXPORT uint32_t w_brush_get_inputs(void) {
    return W_BRUSH_INPUT_SIZE | W_BRUSH_INPUT_PRESSURE | W_BRUSH_INPUT_SPEED |
           W_BRUSH_INPUT_COLOR | W_BRUSH_INPUT_OPACITY | W_BRUSH_INPUT_SPACING | W_BRUSH_INPUT_PARAMS;
}

W_EXPORT void w_brush_set_param(int32_t index, int32_t value) {
    static const int minimum[] = {0, 0, 8, 0, 0, 0};
    static const int maximum[] = {100, 180, 60, 100, 100, 100};
    if (index < 0 || index >= 6) return;
    marker_params[index] = value < minimum[index] ? minimum[index] :
                           value > maximum[index] ? maximum[index] : value;
}

W_EXPORT void w_brush_init(int32_t width, int32_t height) { marker_started = 0; }
W_EXPORT void w_brush_stroke_begin(float x, float y, float pressure, float tx, float ty,
                                   uint32_t color, int32_t eraser) { marker_started = 0; }
W_EXPORT void w_brush_stroke_end(void) { marker_started = 0; }

W_EXPORT void w_brush_render_dab(uint32_t *pixels, int32_t width, int32_t height,
                                float cx, float cy, float radius, float pressure,
                                float angle, float speed, uint32_t color, int32_t eraser) {
    if (!pixels || width <= 0 || height <= 0 || !(radius > 0) || !(pressure > 0) ||
        !w_color_get_a(color) || !marker_params[0]) {
        marker_started = 0;
        return;
    }
    float flow = marker_params[0] * 0.01f;
    float radians = marker_params[1] * 0.01745329252f;
    float cosine = w_cosf(radians), sine = w_sinf(radians);
    float ratio = marker_params[2] * 0.01f;
    float absorbency = marker_params[3] * 0.01f;
    float fibers = marker_params[4] * 0.01f;
    float depletion = marker_params[5] * 0.01f;
    pressure = marker_unit(pressure);
#ifndef __wasm__
    speed *= 0.001f;
#endif
    float dwell = 1.0f / (1.0f + marker_max(speed, 0) * 1.6f);
    float dx = cx - marker_last.x, dy = cy - marker_last.y;
    float distance = w_sqrtf(dx * dx + dy * dy);
    int connected = marker_started && distance <= radius * 0.75f + 1.0f;
    if (!connected) dx = dy = distance = 0;
    float charge = connected ? marker_last.charge : 1.0f;
    charge -= distance / (radius + 1) * depletion * (0.026f + 0.036f * (1 - dwell));
    charge = marker_max(0.26f, charge);
    float wetness = flow * charge * (0.68f + 0.32f * pressure) * (0.78f + 0.22f * dwell);
    float half_width = radius * (0.94f + 0.06f * pressure) / w_sqrtf(1 + ratio * ratio);
    float half_depth = half_width * ratio * (0.76f + 0.24f * pressure);
    float spread = absorbency * wetness * w_sqrtf(dwell) * marker_min(1.8f, radius * 0.18f);
    MarkerContact previous = marker_last;
    marker_last = (MarkerContact){cx, cy, half_width, half_depth, spread, charge};
    marker_started = 1;

    float along = dx * cosine + dy * sine, across = dy * cosine - dx * sine;
    float tangent = distance > 0 ? along / distance : 0;
    float normal = distance > 0 ? across / distance : 1;
    float span = marker_abs(normal) * half_width + marker_abs(tangent) * half_depth;
    float extent_x = marker_abs(cosine) * half_width + marker_abs(sine) * half_depth + 2 * spread + 1;
    float extent_y = marker_abs(sine) * half_width + marker_abs(cosine) * half_depth + 2 * spread + 1;
    int left = (int)marker_max(0, cx - extent_x - marker_max(0, dx));
    int right = (int)marker_min(width, cx + extent_x - marker_min(0, dx) + 1);
    int top = (int)marker_max(0, cy - extent_y - marker_max(0, dy));
    int bottom = (int)marker_min(height, cy + extent_y - marker_min(0, dy) + 1);
    float opacity = w_color_get_a(color) / 255.0f;
    float fine = marker_min(1, 2 * half_depth);
    for (int row = top; row < bottom; ++row) for (int column = left; column < right; ++column) {
        float offset_x = column + 0.5f - cx, offset_y = row + 0.5f - cy;
        float longitudinal = offset_x * cosine + offset_y * sine;
        float transverse = offset_y * cosine - offset_x * sine;
        float last_u = longitudinal + along, last_v = transverse + across;
        float old_edge = marker_min(previous.width - marker_abs(last_u), previous.depth - marker_abs(last_v));
        if (connected && old_edge >= 0.5f) continue;

        /* The swept rectangle is bounded by the two nib axes and the normal to travel. */
        float lane = longitudinal * normal - transverse * tangent;
        float side = span - marker_abs(lane);
        float edge = marker_min(side, marker_min(
            half_width + 0.5f * marker_abs(along) - marker_abs(longitudinal + 0.5f * along),
            half_depth + 0.5f * marker_abs(across) - marker_abs(transverse + 0.5f * across)));
        if (edge < -0.5f - 2 * spread) continue;
        float paper = w_brush_paper(column, row, 2.3f);
        float wick = 0.1f + 1.8f * paper;
        float contact = marker_unit(edge + 0.5f + spread * wick);
        float prior = connected ? marker_unit(old_edge + 0.5f + previous.spread * wick) : 0;
        if (contact <= prior) continue;

        float strand = w_brush_paper(lane + 73.5f, 18.3f, 1.6f);
        float dryness = fibers * (1.22f - 0.58f * wetness);
        float transfer = marker_unit(1 - dryness * (1.45f - 1.6f * strand + 0.85f * (0.5f - paper)));
        float rim = marker_unit(1.4f - marker_abs(side)) * absorbency;
        float ink = marker_unit(wetness * (1 + 0.32f * rim + 0.09f * (paper - 0.5f))) * transfer * fine;
        /* Deposit only newly covered paper, including fractional edge coverage. */
        float coverage = ink * (contact - prior) / (1 - opacity * ink * prior);
        uint32_t alpha = (uint32_t)(marker_unit(coverage) * 255 + 0.5f);
        if (!alpha) continue;
        uint32_t *pixel = pixels + row * width + column;
        uint32_t paint = color;
#ifdef MARKER_TRANSPARENT_DYE
        if (!eraser && w_color_get_a(*pixel) == 255) {
            paint = w_color_pack(DIV255(w_color_get_r(color) * w_color_get_r(*pixel)),
                                 DIV255(w_color_get_g(color) * w_color_get_g(*pixel)),
                                 DIV255(w_color_get_b(color) * w_color_get_b(*pixel)),
                                 w_color_get_a(color));
        }
#endif
        *pixel = eraser ? w_brush_erase(*pixel, color, alpha) : w_brush_blend_over(paint, *pixel, alpha);
    }
}
#endif
