#include <stdio.h>
#include <stdint.h>
#include "esenho_core.h"

/* Helper: straight RGBA little-endian (R|G<<8|B<<16|A<<24) */
static uint32_t rgba(uint8_t r, uint8_t g, uint8_t b, uint8_t a) {
    return (uint32_t)r | ((uint32_t)g << 8) | ((uint32_t)b << 16) | ((uint32_t)a << 24);
}

int main(void) {
    printf("=== 01: Lifecycle, Layers & Undo/Redo ===\n");

    ec_init(512, 512);
    ec_state_t st;
    ec_get_state(&st);
    printf("init: %ux%u surface=%d active_layer=%d brushes=%d filters=%d\n",
           st.width, st.height, st.surface, st.active_layer,
           ec_brush_count(), ec_filter_count());

    ec_set_surface(1);
    printf("surface now: %d\n", ec_get_surface());

    /* Base background layer */
    int32_t bg = ec_layer_get_active();
    ec_brush_select("marker");
    ec_brush_set_size(180.0f);
    ec_stroke_ext(0, 60, 256, 452, 256, rgba(30, 41, 59, 255), 0, 1000, 0, 0, 0.016f);
    ec_stroke_ext(2, 452, 256, 452, 256, rgba(30, 41, 59, 255), 0, 1000, 0, 0, 0.016f);

    /* Add layer, draw, inspect undo/redo */
    int32_t l1 = ec_layer_add();
    ec_layer_select(l1);
    ec_push_undo();
    ec_brush_set_size(28.0f);
    ec_stroke_ext(0, 100, 140, 400, 360, rgba(249, 115, 22, 255), 0, 900, 0, 0, 0.016f);
    ec_stroke_ext(2, 400, 360, 400, 360, rgba(249, 115, 22, 255), 0, 900, 0, 0, 0.016f);
    printf("can_undo=%d can_redo=%d\n", ec_can_undo(), ec_can_redo());

    ec_undo();
    printf("after undo: can_undo=%d can_redo=%d\n", ec_can_undo(), ec_can_redo());
    ec_redo();
    printf("after redo: can_undo=%d can_redo=%d\n", ec_can_undo(), ec_can_redo());

    /* Layer properties & transforms */
    ec_layer_set_opacity(l1, 210);
    ec_layer_set_visible(l1, 1);
    ec_layer_set_blend_mode(l1, 0);
    ec_layer_set_alpha_lock(l1, 1);
    ec_layer_set_clipping(l1, 0);
    ec_layer_adjust_hsv(l1, 15, 10, 5);
    printf("l1 opacity=%u visible=%u blend=%d alpha_lock=%d clipping=%d\n",
           ec_layer_get_opacity(l1), ec_layer_get_visible(l1),
           ec_layer_get_blend_mode(l1), ec_layer_get_alpha_lock(l1),
           ec_layer_get_clipping(l1));

    int32_t dup = ec_layer_duplicate(l1);
    ec_layer_flip_h(dup);
    ec_layer_flip_v(dup);
    ec_layer_move_down(dup);
    ec_layer_move_up(dup);
    printf("layer order count=%d\n", ec_layer_get_order_count());
    for (int32_t i = 0; i < ec_layer_get_order_count(); i++) {
        printf("  order[%d] = layer %d\n", i, ec_layer_get_order(i));
    }

    /* Resize & merge/delete */
    int32_t tmp = ec_layer_add();
    ec_layer_resize(tmp, 256, 256, 1);
    printf("tmp size=%dx%d\n", ec_layer_get_width(tmp), ec_layer_get_height(tmp));
    ec_layer_clear(tmp);
    ec_layer_delete(tmp);
    ec_layer_merge_down(dup);

    /* Composite, pick color, flip canvas */
    ec_force_composite();
    uint32_t *fb = ec_render();
    uint32_t picked = ec_pick_color(256, 256, 1);
    printf("fb=%p picked(256,256)=0x%08X\n", (void *)fb, picked);

    ec_canvas_flip_h();
    ec_canvas_flip_v();
    ec_resize(512, 512);
    printf("final size=%dx%d bg=%d\n", ec_get_width(), ec_get_height(), bg);

    ec_save_composite_png("out/01_lifecycle_layers.png");
    printf("saved out/01_lifecycle_layers.png\n");
    return 0;
}
