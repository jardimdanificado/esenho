#include <assert.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "quadro_brush_context.h"

extern void w_layer_select(int32_t), w_layer_set_visible(int32_t, int32_t);
extern void w_layer_opacity(int32_t, uint32_t), w_layer_clear(int32_t);
extern int32_t w_layer_move_up(int32_t), w_layer_merge_down(int32_t);
extern void w_layer_set_pixels(int32_t, uint32_t *, int32_t, int32_t);
extern void w_draw_rect(int, int, int, int, uint32_t);

static uint64_t version;

/* Every edit must wake the display. Reading its result (even twice) must
 * neither advance the version nor consume the rectangle needed by the host. */
static void check_edit(void) {
    uint64_t next = w_display_version();
    assert(next != version && w_has_dirty_rect());
    size_t bytes = (size_t)get_width() * get_height() * sizeof(uint32_t);
    uint32_t *snapshot = malloc(bytes);
    assert(snapshot);
    memcpy(snapshot, w_render(), bytes);
    assert(memcmp(snapshot, w_render(), bytes) == 0);
    assert(w_display_version() == next && w_has_dirty_rect());
    w_force_composite();
    assert(memcmp(snapshot, w_render(), bytes) == 0);
    free(snapshot);
    w_clear_dirty_bounds();
    version = w_display_version();
}

int main(void) {
    w_init(95, 63);
    check_edit();
    w_layer_select(3);
    w_layer_set_visible(3, 1);
    w_layer_opacity(3, 255);
    w_layer_set_blend_mode(3, 0);
    w_layer_set_clipping(3, 0);
    w_layer_set_alpha_lock(3, 1);
    w_layer_set_alpha_lock(3, 0);
    w_select_rect(2, 3, 4, 5, 0);
    w_select_clear();
    int scratch = w_get_selection_scratch_layer();
    w_layer_select(scratch);
    w_layer_clear(scratch);
    w_draw_rect(0, 0, 5, 5, 0xffffffff);
    w_layer_select(3);
    assert(w_render() == get_composite_pixels());
    assert(version == w_display_version() && !w_has_dirty_rect());

    w_draw_rect(1, 2, 3, 4, 0xff102030);
    assert(w_pick_color(1, 2, 1) == 0xff102030);
    w_draw_rect(90, 60, 2, 2, 0xff405060);
    assert(w_can_copy_dirty(version) && !w_can_copy_dirty(0));
    assert(w_get_dirty_x0() == 1 && w_get_dirty_y0() == 2);
    assert(w_get_dirty_x1() == 91 && w_get_dirty_y1() == 61);
    uint64_t old_bitmap = version;
    check_edit();

    // An acknowledged copy to another bitmap must not lose this one's edits.
    w_draw_rect(7, 8, 1, 1, 0xff112233);
    assert(!w_can_copy_dirty(old_bitmap) && w_can_copy_dirty(version));
    w_clear_dirty_bounds();
    w_draw_rect(12, 15, 1, 1, 0xff223344);
    assert(!w_can_copy_dirty(version));
    check_edit();

    // Unknown bounds must replace any smaller outstanding region.
    w_draw_rect(0, 0, 1, 1, 0xffabcdef);
    get_layer_pixels(3)[94] = 0xff778899;
    w_invalidate_layers();
    assert(w_get_dirty_x1() == 94 && w_get_dirty_y1() == 62);
    check_edit();

    w_brush_set_param(W_PARAM_SIZE, 4);
    for (int erase = 0; erase <= 1; ++erase) {
        w_brush_stroke(0, 30, 30, 30, 30, 0xff123456, erase);
        w_brush_stroke(1, 38, 33, 30, 30, 0xff123456, erase);
        w_brush_stroke(2, 38, 33, 38, 33, 0xff123456, erase);
        assert(w_get_dirty_x0() > 0 && w_get_dirty_x1() < 94);
        check_edit();
    }
    w_brush_set_param(W_PARAM_MODE, W_MODE_FILL);
    w_brush_stroke(0, 40, 40, 40, 40, 0xff345678, 0);
    check_edit();
    uint32_t ink[] = {0x809922aa, 0xffcc7744};
    wframebuffer_t tile = {ink, 2, 1};
    assert(w_apply_trajectory_ink(&tile, 93, 62));
    check_edit();
    assert(w_apply_trajectory_result(&tile, 4, 8));
    check_edit();
    w_layer_flip_h(3);
    check_edit();
    assert(w_layer_transform(3, 3, 2, -3, 100, 100, 0, 0, 0));
    check_edit();
    w_dry_all_water();
    w_step_water_diffusion(1);
    assert(w_display_version() == version);
    w_draw_rect(20, 20, 1, 1, 0xffffffff);
    check_edit();
    w_get_water_map()[20 * 95 + 20] = 255;
    w_step_water_diffusion(1);
    check_edit();
    const uint8_t tga[21] = {[2] = 2, [12] = 1, [14] = 1, [16] = 24, [18] = 0x33, 0x22, 0x11};
    assert(w_image_load_to_layer(3, tga, sizeof(tga)) == 1);
    assert(w_pick_color(0, 0, 1) == 0xff332211);
    check_edit();
    int top = w_layer_duplicate(3);
    assert(top > 3);
    check_edit();
    w_begin_layer_update();
    w_begin_layer_update();
    w_layer_opacity(top, 121);
    w_layer_set_clipping(top, 1);
    w_layer_set_blend_mode(top, 2);
    w_end_layer_update();
    w_end_layer_update();
    check_edit();
    w_layer_set_visible(top, 0);
    check_edit();
    uint32_t hidden_epoch = w_layer_get_epoch(top);
    w_draw_rect(5, 6, 1, 1, 0xff886644);
    assert(w_display_version() == version && w_layer_get_epoch(top) != hidden_epoch);
    w_layer_set_visible(top, 1);
    check_edit();
    assert(w_layer_move_up(3));
    check_edit();
    assert(w_layer_merge_down(3) == top);
    check_edit();
    w_layer_clear(top);
    check_edit();
    // Reuse the buffer to exercise a raw swap without transferring ownership.
    get_layer_pixels(top)[11] = 0xffabcdef;
    w_layer_set_pixels(top, get_layer_pixels(top), 95, 63);
    check_edit();
    w_resize(37, 23);
    w_resize(105, 72);
    assert(w_get_dirty_x1() == 104 && w_get_dirty_y1() == 71);
    check_edit();
    assert(w_layer_resize(top, 40, 60, 0) == 0);
    assert(w_get_dirty_x1() == 39 && w_get_dirty_y1() == 59);
    check_edit();
    puts("Display versions, interleaved reads, edits and resize match full composites.");
}
