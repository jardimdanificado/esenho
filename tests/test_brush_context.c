#include <assert.h>
#include <stdio.h>
#include <string.h>
#include "quadro_brush_context.h"

extern void w_clear_dirty_bounds(void);
extern int w_get_dirty_x0(void), w_get_dirty_y1(void);
extern uint32_t *get_active_layer_pixels(void);
extern void w_brush_reset(void);
extern int32_t w_texture_find_or_create(const char *name);
static uint32_t generation;
static int calls;

static void probe(w_brush_context_t *c) {
    assert(c->version == 2 && c->bytes >= sizeof(*c));
    assert(c->state_bytes >= sizeof(int));
    assert(c->target.width == 48 && c->target.height == 36 && c->tip.pixels);
    assert(c->texture.pixels && c->dual_tip.pixels);
    assert(c->water && c->height && c->coverage.mask && c->coverage.original && c->coverage.subpixels);
    assert(c->pressure == .5f && c->tilt_x == 12 && c->tilt_y == -4);
    assert(c->phase == calls++ % 3);
    if (c->phase == 0) {
        assert(c->coverage.generation != generation && c->elapsed == 0 && c->distance == 0);
        generation = c->coverage.generation;
        c->random_state = 1;
        assert(w_brush_random(c) == 270369);
    } else {
        assert(generation == c->coverage.generation && c->random_state == 270369);
        assert(c->distance == 5*c->phase && c->speed == 10 && c->elapsed == .5f*c->phase);
    }
    assert((*(int*)c->state)++ == c->phase);
    c->target.pixels[0] = c->color;
    w_brush_dirty(c, -3, 0, 4, 9);
    w_brush_dirty(c, 3, 5, 5, 12);
}

int main(void) {
    w_init(48, 36);
    w_brush_set_param(W_PARAM_TEX_LAYER, 1);
    w_brush_set_param(W_PARAM_DUAL_SHAPE, 2);
    w_brush_set_param(W_PARAM_WATER, 40);
    w_clear_dirty_bounds();
    for (int i = 0; i < 6; i++)
        w_brush_dispatch_segment(probe, i%3, 5, 7, 2, 3, 0xffabcdef, 0, 500, 12, -4, .5f);
    assert(calls == 6 && w_get_dirty_x0() == 0 && w_get_dirty_y1() == 12);
    w_brush_reset();
    w_brush_set_seed(781);
    w_brush_set_param(W_PARAM_SIZE, 5);
    w_brush_set_param(W_PARAM_SCATTER, 40);
    w_brush_set_param(W_PARAM_GRAIN, 65);
    w_brush_set_param(W_PARAM_REALISM_SIZE_VARIATION, 35);
    w_brush_set_param(W_PARAM_TEX_LAYER, w_texture_find_or_create("paper"));
    uint32_t *pixels = get_active_layer_pixels();
    uint32_t saved[48*36];
    memset(pixels, 0, sizeof(saved));
    w_brush_stroke(0, 10, 9, 10, 9, 0xff33cc88, 0);
    w_brush_stroke(1, 36, 25, 10, 9, 0xff33cc88, 0);
    w_brush_stroke(2, 36, 25, 36, 25, 0xff33cc88, 0);
    assert(w_vector_get_count(3) == 1);
    memcpy(saved, pixels, sizeof(saved));
    memset(pixels, 0, sizeof(saved));
    assert(memcmp(saved, pixels, sizeof(saved)) != 0);
    w_brush_reset();
    w_vector_replay_layer(3, 100, 0, 0);
    assert(memcmp(saved, pixels, sizeof(saved)) == 0);
    assert(w_vector_get_count(3) == 1);
    w_brush_set_param(W_PARAM_MODE, W_MODE_FILL);
    w_brush_stroke(0, 0, 0, 0, 0, 0xff123456, 0);
    assert(pixels[0] == 0xff123456);
    w_brush_set_param(W_PARAM_MODE, W_MODE_LASSO_FILL);
    w_brush_stroke(0, 1, 1, 1, 1, 0xff776655, 0);
    w_brush_stroke(1, 6, 1, 6, 1, 0xff776655, 0);
    w_brush_stroke(2, 1, 6, 1, 6, 0xff776655, 0);
    assert(pixels[2*48+2] == 0xff776655);
    puts("Brush context lifecycle, resources, timing, RNG and dirty bounds passed.");
}
