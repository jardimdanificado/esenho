#include <stdio.h>
#include <string.h>
#include <stdlib.h>
#include "quadro_brush_context.h"

extern void brush_parametric_render_segment(w_brush_context_t *);

extern void w_brush_reset(void);
extern uint32_t *get_active_layer_pixels(void);
extern int32_t w_shape_find_or_create(const char *name);
extern int32_t w_texture_find_or_create(const char *name);

int main(int argc, char **argv) {
    enum { count = 128 * 96 };
    w_init(128, 96);
    w_vector_set_recording(0);
    for (int row = 1; row < argc; row++) {
        char *shape = strtok(argv[row], " "), *texture = strtok(NULL, " ");
        char *eraser = strtok(NULL, " ");
        if (!shape || !texture || !eraser) return 1;
        int erase = atoi(eraser);
        w_brush_reset();
        uint32_t *pixels = get_active_layer_pixels();
        for (int i = 0; i < count; ++i) pixels[i] = (i % 128 < 64) ? 0 : 0xd04488aau + i;
        memset(w_get_water_map(), 0, count);
        memset(w_get_height_map(), 0, count);
        for (int i = 0; i <= 77; ++i) {
            char *token = strtok(NULL, " ");
            if (!token) return 1;
            int value = atoi(token);
            if (value >= 0) w_brush_set_param(i, value);
        }
        w_brush_set_param(W_PARAM_SHAPE, w_shape_find_or_create(shape));
        if (strcmp(texture, "none")) w_brush_set_param(W_PARAM_TEX_LAYER, w_texture_find_or_create(texture));
        w_brush_dispatch_segment(brush_parametric_render_segment, 0, 19, 29, 19, 29, 0xffd03388, erase, 340, 5, 9, 0);
        w_brush_dispatch_segment(brush_parametric_render_segment, 1, 91.5f, 64, 19, 29, 0xffd03388, erase, 890, 20, -7, .1f);
        w_brush_dispatch_segment(brush_parametric_render_segment, 2, 56, 42, 91.5f, 64, 0xffd03388, erase, 610, -5, 4, .1f);
        fwrite(pixels, sizeof(*pixels), count, stdout);
        fwrite(w_get_water_map(), 1, count, stdout);
        fwrite(w_get_height_map(), 1, count, stdout);
    }
}
