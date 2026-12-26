#include <assert.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include "quadro.h"

extern void w_init(uint32_t, uint32_t);
extern int32_t w_layer_add(void);
extern uint32_t *w_layer_get_pixels(int32_t);
extern uint32_t *w_render(void);
extern int32_t w_layer_get_width(int32_t), w_layer_get_height(int32_t);
extern uint8_t w_layer_get_visible(int32_t), w_layer_get_opacity(int32_t);
extern int32_t w_layer_get_blend_mode(int32_t), w_layer_get_clipping(int32_t);
extern void w_layer_set_visible(int32_t, int32_t);
extern void w_layer_set_opacity(int32_t, uint32_t);
extern void w_layer_set_blend_mode(int32_t, int32_t);
extern void w_layer_set_clipping(int32_t, int32_t);
extern int32_t w_layer_get_order_count(void), w_layer_get_order(int32_t);
extern void w_mark_layer_dirty_rect(int32_t, int32_t, int32_t, int32_t, int32_t);
extern void w_clear_dirty_bounds(void);

/* The reference formula from before the opaque-destination fast path. */
static uint32_t reference_blend_pixel_mode(uint32_t dst, uint32_t src,
        uint8_t alpha_mod, uint8_t blend_mode) {
    uint32_t raw_sa = (src >> 24) & 0xFF;
    uint32_t sa = (alpha_mod == 255) ? raw_sa : DIV255(raw_sa * alpha_mod);
    if (sa == 0) return dst;
    if (blend_mode == 0 && sa == 255) return src;

    uint32_t blended_src = (blend_mode > 0) ? w_apply_dab_blend(blend_mode, src, dst) : src;
    uint32_t sr = blended_src & 0xFF;
    uint32_t sg = (blended_src >> 8) & 0xFF;
    uint32_t sb = (blended_src >> 16) & 0xFF;

    uint32_t dr = dst & 0xFF;
    uint32_t dg = (dst >> 8) & 0xFF;
    uint32_t db = (dst >> 16) & 0xFF;
    uint32_t da = (dst >> 24) & 0xFF;

    uint32_t inv_sa = 255 - sa;
    uint32_t out_r = DIV255(sr * sa + dr * inv_sa);
    uint32_t out_g = DIV255(sg * sa + dg * inv_sa);
    uint32_t out_b = DIV255(sb * sa + db * inv_sa);
    uint32_t out_a = sa + DIV255(da * inv_sa);
    return (out_a << 24) | (out_b << 16) | (out_g << 8) | out_r;
}

static void reference_composite(uint32_t *out, int w, int h) {
    int order_count = w_layer_get_order_count();
    for (int y = 0; y < h; ++y) {
        for (int x = 0; x < w; ++x) {
            uint32_t dst = ((((x >> 4) + (y >> 4)) & 1) ? 0xFF2A2A2A : 0xFF222222);
            for (int p = 0; p < order_count; ++p) {
                int l = w_layer_get_order(p);
                if (!w_layer_get_visible(l)) continue;
                uint32_t op = w_layer_get_opacity(l);
                if (op == 0) continue;
                if (x >= w_layer_get_width(l) || y >= w_layer_get_height(l)) continue;
                uint32_t src = w_layer_get_pixels(l)[y * w_layer_get_width(l) + x];
                if ((src & 0xFF000000u) == 0) continue;
                uint32_t eff_op = op;
                if (w_layer_get_clipping(l)) {
                    int base = -1;
                    for (int bp = p - 1; bp >= 0; --bp) {
                        int cand = w_layer_get_order(bp);
                        if (w_layer_get_visible(cand) && !w_layer_get_clipping(cand)) {
                            base = cand;
                            break;
                        }
                    }
                    if (base < 0) continue;
                    uint32_t bp = w_layer_get_pixels(base)[y * w_layer_get_width(base) + x];
                    uint32_t ba = (bp >> 24) & 0xFF;
                    if (ba == 0) continue;
                    eff_op = DIV255(op * ba);
                    if (eff_op == 0) continue;
                }
                dst = reference_blend_pixel_mode(dst, src, (uint8_t)eff_op,
                    (uint8_t)w_layer_get_blend_mode(l));
            }
            out[y * w + x] = dst;
        }
    }
}

int main(void) {
    const int w = 43, h = 37;
    w_init(w, h);
    int ids[6];
    for (int i = 0; i < 6; ++i) ids[i] = w_layer_add();
    const uint8_t opacities[6] = {255, 255, 173, 220, 200, 255};
    const uint8_t modes[6] = {0, 0, 0, 0, 2, 1};
    const uint8_t clips[6] = {0, 0, 0, 1, 0, 0};
    for (int i = 0; i < 6; ++i) {
        int id = ids[i];
        w_layer_set_visible(id, 1);
        w_layer_set_opacity(id, opacities[i]);
        w_layer_set_blend_mode(id, modes[i]);
        w_layer_set_clipping(id, clips[i]);
        uint32_t *pix = w_layer_get_pixels(id);
        for (int y = 0; y < h; ++y) {
            for (int x = 0; x < w; ++x) {
                uint32_t hash = (uint32_t)(x * 73 + y * 151 + i * 997);
                uint32_t alpha = (hash % 5 == 0) ? 0u : (hash % 3 == 0 ? 255u : (hash % 254) + 1u);
                pix[y * w + x] = (alpha << 24) | ((hash & 0xFF) << 16) |
                    (((hash >> 8) & 0xFF) << 8) | ((hash >> 16) & 0xFF);
            }
        }
    }
    uint32_t *expected = malloc((size_t)w * h * sizeof(uint32_t));
    assert(expected);
    reference_composite(expected, w, h);

    uint32_t *actual = w_render();
    assert(actual);
    for (int i = 0; i < w * h; ++i) {
        if (actual[i] != expected[i]) {
            fprintf(stderr, "full composite mismatch at %d,%d: %08x != %08x\n",
                i % w, i / w, actual[i], expected[i]);
            return 1;
        }
    }

    // Edit a non-tile-aligned patch and compose it through the dirty path.
    uint32_t *layer = w_layer_get_pixels(ids[2]);
    for (int y = 7; y <= 12; ++y) {
        for (int x = 5; x <= 20; ++x) layer[y * w + x] ^= 0xFF00FF80u;
    }
    w_mark_layer_dirty_rect(ids[2], 5, 7, 20, 12);
    reference_composite(expected, w, h);
    actual = w_render();
    assert(actual);
    for (int i = 0; i < w * h; ++i) {
        if (actual[i] != expected[i]) {
            fprintf(stderr, "dirty composite mismatch at %d,%d: %08x != %08x\n",
                i % w, i / w, actual[i], expected[i]);
            return 1;
        }
    }
    w_clear_dirty_bounds();
    free(expected);
    puts("Opaque-destination fast paths match the reference compositor (full and dirty).");
    return 0;
}
