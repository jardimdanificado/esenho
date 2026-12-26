#define _POSIX_C_SOURCE 200809L
#include <stdio.h>
#include <stdlib.h>
#include <time.h>
#include "quadro_viewport_filter.h"
#include "quadro.h"

extern void w_layer_select(int32_t index);
extern void w_layer_opacity(int32_t index, uint32_t opacity);

static double now(void) {
    struct timespec time;
    clock_gettime(CLOCK_MONOTONIC, &time);
    return time.tv_sec + time.tv_nsec * 1e-9;
}

/* Measure the native compositor alone, excluding bitmap transfer, brush
 * kernels and platform drawing. Use the same populated stack for each case. */
static void benchmark_composite(void) {
    enum { side = 1024, frames = 24, reads = 5000000, patches = 512 };
    w_init(side, side);
    int top = 3;
    for (int l = 0; l < 3; ++l) {
        if (l) top = w_layer_create(side, side);
        uint32_t *pixels = get_layer_pixels(top);
        for (int i = 0; i < side * side; ++i)
            pixels[i] = (l ? 0x80102030u : 0xff887766u) + (i & 255);
    }
    w_layer_select(top);
    uint32_t *pixels = get_layer_pixels(top);
    w_force_composite();
    w_clear_dirty_bounds();
    double start = now();
    for (int i = 0; i < frames; ++i) {
        pixels[0] ^= 0xff;
        w_force_composite();
        w_render();
        w_clear_dirty_bounds();
    }
    printf("Composite 1024x1024, 3 layers: full %.3f ms/frame", (now() - start) * 1000 / frames);
    start = now();
    for (int i = 0; i < reads; ++i) w_render();
    printf(", cached %.2f ns/read", (now() - start) * 1e9 / reads);
    start = now();
    for (int i = 0; i < patches; ++i) {
        int x = (i * 37) % (side - 64);
        pixels[side * 400 + x] ^= 0xff;
        w_mark_dirty_rect(x, 400, x + 63, 463);
        w_render();
        w_clear_dirty_bounds();
    }
    printf(", dirty 64x64 %.3f ms/frame\n", (now() - start) * 1000 / patches);
    start = now();
    for (int i = 0; i < frames; ++i) {
        w_layer_select(top);
        w_layer_opacity(top, 255);
        pixels[0] ^= 0xff;
        w_mark_dirty_rect(0, 0, 63, 63);
        w_render();
        w_clear_dirty_bounds();
    }
    printf("Reapply selection + opacity, dirty 64x64: %.3f ms/frame (pixel %08x)\n",
        (now() - start) * 1000 / frames, w_render()[0]);
}

int main(void) {
    const int size = 4096;
    unsigned *source = malloc((size_t)size * size * 4);
    unsigned *target = malloc((size_t)size * size / 16 * 4);
    if (!source || !target) return 1;
    for (int i = 0; i < size * size; ++i) source[i] = 0xff112233u + (i & 255);
    double start = now();
    for (int i = 0; i < 3; ++i)
        w_viewport_reduce(source, size, size, target, size / 4, size / 4,
            size, 0, 0, size / 4 - 1, size / 4 - 1);
    printf("Area reduction 4096 to 1024: %.3f ms/frame (pixel %08x)\n",
        (now() - start) * 1000 / 3, target[0]);
    free(source);
    free(target);

    /* Whole 700-pixel strokes, not individual pointer events. Both modes
       share the same size, hardness, flow, pressure, path and dab spacing. */
    w_init(1024, 1024);
    for (int radius = 4; radius <= 64; radius *= 4) {
        for (int aa = 0; aa <= 1; ++aa) {
            w_brush_set_param(1, radius);
            w_brush_set_param(3, 100);
            w_brush_set_param(4, 100);
            w_brush_set_param(32, aa);
            w_brush_set_param(39, 0);
            w_brush_set_param(40, 0);
            start = now();
            for (int stroke = 0; stroke < 8; ++stroke) {
                float y = 200 + stroke * 30;
                w_brush_stroke_ext_f(0, 100, y, 100, y, 0xff123456, 0, 1000, 0, 0);
                for (int x = 101; x < 801; ++x)
                    w_brush_stroke_ext_f(1, x, y, x - 1, y, 0xff123456, 0, 1000, 0, 0);
            }
            printf("Radius %d AA %d: %.3f ms/stroke\n",
                radius, aa, (now() - start) * 1000 / 8);
        }
    }
    benchmark_composite();
    return 0;
}
