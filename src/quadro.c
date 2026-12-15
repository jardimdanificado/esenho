#include "quadro.h"
#include "quadro_brush_realism.h"
#include "quadro_brush_footprint.h"
#ifdef ESENHO_NATIVE_MATERIALS
#include "esenho_surface.h"
#include "esenho_pigment.h"
int esenho_surface;
#endif
/* Clang may lower the affine bounds intrinsics to libc calls. Keep the
 * freestanding WASM module self-contained, including NaN and signed zero. */
#if defined(__wasm__)
double fmin(double a, double b) {
    if (a != a) return b;
    if (b != b) return a;
    return a == b ? (__builtin_signbit(a) ? a : b) : (a < b ? a : b);
}
double fmax(double a, double b) {
    if (a != a) return b;
    if (b != b) return a;
    return a == b ? (__builtin_signbit(a) ? b : a) : (a > b ? a : b);
}
#endif
#if defined(__wasm_simd128__)
#include <wasm_simd128.h>
#endif

/* =========================================================================
 * Surface & Layer Actor (Canvas / Drawing Engine)
 * Unified Architecture: All textures, shapes, images and canvas layers are Layers (layer_t).
 * Brush tip shapes sample the layer's alpha channel ((sp >> 24) & 0xFF).
 * Brush grain textures sample the layer's pattern.
 * Visible layers composite to out_pixels in layer index order.
 * ========================================================================= */

#define DEFAULT_WIDTH  800
#define DEFAULT_HEIGHT 1000

/** Unified Layer / Surface / Texture Buffer */
typedef struct {
    uint32_t *pixels;
    int32_t  width;
    int32_t  height;
    int32_t  x;
    int32_t  y;
    uint8_t  visible;    /**< 1 = active in composite, 0 = offscreen (shapes, textures) */
    uint8_t  opacity;    /**< 0..255 */
    uint8_t  in_use;     /**< 1 = allocated */
    uint8_t  alpha_lock; /**< 1 = lock alpha channel */
    uint8_t  clipping;   /**< 1 = clipping mask to layer below */
    uint8_t  blend_mode; /**< 0=normal, 1=multiply, 2=screen, 3=overlay, 4=dodge, 5=add */
    uint32_t epoch;      /**< per-layer dirty epoch for incremental GPU upload */
} layer_t;

static uint32_t doc_width = DEFAULT_WIDTH;
static uint32_t doc_height = DEFAULT_HEIGHT;
static layer_t  *layers = 0;
static int      layer_capacity = 0;
static int      layer_count = 0;
static int      active_layer = 3;
static uint32_t *out_pixels = 0; /**< Flattened composite buffer */
static uint32_t out_pixels_cap = 0;

#ifndef __wasm__
wframebuffer_t g_layer = {0};
wframebuffer_t g_texture = {0};
#endif

void force_composite(void);
static void init_surface_if_needed(void);
int32_t get_width(void);
int32_t get_height(void);
static void ensure_stroke_buffers(uint32_t required_pixels);

/* =========================================================================
 * Memory Management
 * Simple bump allocator over WebAssembly linear heap.
 * ========================================================================= */
#if defined(__wasm__) || defined(__wasm32__)
static uint8_t *heap_top = 0;

static void *canvas_alloc(uint32_t size) {
    if (!heap_top) {
        extern uint8_t __heap_base;
        heap_top = &__heap_base;
    }
    uintptr_t cur = ((uintptr_t)heap_top + 15) & ~15;
    heap_top = (uint8_t*)(cur + size);

    uint32_t cur_mem_bytes = __builtin_wasm_memory_size(0) * 65536;
    if ((uintptr_t)heap_top > cur_mem_bytes) {
        uint32_t need_pages = (((uintptr_t)heap_top - cur_mem_bytes) + 65535) / 65536;
        __builtin_wasm_memory_grow(0, need_pages);
    }
    return (void*)cur;
}

static void *canvas_resize_buffer(void *ptr, uint32_t old_size, uint32_t size) {
    uint8_t *next = (uint8_t*)canvas_alloc(size);
    if (!next) return 0;
    uint8_t *old = (uint8_t*)ptr;
    uint32_t copy_size = old_size < size ? old_size : size;
    for (uint32_t i = 0; old && i < copy_size; i++) next[i] = old[i];
    return next;
}
#else
#include <stdlib.h>
#include <string.h>
static void *canvas_alloc(uint32_t size) {
    void *ptr = malloc(size);
    if (ptr) memset(ptr, 0, size);
    return ptr;
}

static void *canvas_resize_buffer(void *ptr, uint32_t old_size, uint32_t size) {
    (void)old_size;
    return realloc(ptr, size);
}
#endif

static void canvas_clear_bytes(uint8_t *ptr, uint32_t size) {
    for (uint32_t i = 0; i < size; ++i) ptr[i] = 0;
}

W_EXPORT void *w_canvas_alloc(uint32_t size) {
    return canvas_alloc(size);
}

/* =========================================================================
 * Selection Clipping
 * Constrains all brush strokes, fills, shapes, and layer adjustments
 * to the active selection rect or pixel mask.
 * ========================================================================= */
static int32_t clip_active = 0;
static int32_t clip_x = 0;
static int32_t clip_y = 0;
static int32_t clip_w = 0;
static int32_t clip_h = 0;
static int32_t clip_has_mask = 0;
static uint8_t *clip_mask_ptr = 0;
static uint32_t clip_mask_cap = 0;

// Reuse raster-selection work buffers. The native canvas allocator is malloc
// based, while the WebAssembly allocator is a bump allocator, so allocating
// these on every gesture would steadily consume memory in both builds.
static uint8_t *wand_mask_buffer = 0;
static uint32_t wand_mask_capacity = 0;
static uint8_t *wand_visited_buffer = 0;
static uint32_t wand_visited_capacity = 0;
static int32_t *wand_queue_buffer = 0;
static uint32_t wand_queue_capacity = 0;
static uint8_t *selection_work_a = 0;
static uint32_t selection_work_a_capacity = 0;
static uint8_t *selection_work_b = 0;
static uint32_t selection_work_b_capacity = 0;

static int ensure_wand_buffer(void **buffer, uint32_t *capacity, uint32_t required) {
    if (required <= *capacity) return 1;
    void *next = canvas_resize_buffer(*buffer, *capacity, required);
    if (!next) return 0;
    *buffer = next;
    *capacity = required;
    return 1;
}

W_EXPORT uint8_t *w_get_clip_mask_buffer(uint32_t size) {
    if (size > clip_mask_cap) {
        if (size > UINT32_MAX - 1024u) return NULL;
        uint32_t next_capacity = size + 1024u;
        uint8_t *next = (uint8_t*)canvas_resize_buffer(clip_mask_ptr, clip_mask_cap, next_capacity);
        if (!next) return NULL;
        clip_mask_ptr = next;
        clip_mask_cap = next_capacity;
    }
    return clip_mask_ptr;
}

W_EXPORT void w_set_clip(int32_t active, int32_t x, int32_t y, int32_t w, int32_t h, int32_t has_mask) {
    clip_active = active;
    clip_x = x;
    clip_y = y;
    clip_w = w;
    clip_h = h;
    clip_has_mask = has_mask;
}

static inline int is_pixel_clipped(int x, int y) {
    if (!clip_active) return 0;
    if (x < clip_x || x >= clip_x + clip_w || y < clip_y || y >= clip_y + clip_h) return 1;
    if (clip_has_mask && clip_mask_ptr) {
        int mx = x - clip_x;
        int my = y - clip_y;
        if (!clip_mask_ptr[my * clip_w + mx]) return 1;
    }
    return 0;
}

/* =========================================================================
 * Layer Allocation & Builtin Shapes
 * ========================================================================= */

static void ensure_layer_capacity(int min_cap) {
    if (layer_capacity >= min_cap) return;
    int new_cap = layer_capacity ? layer_capacity * 2 : 64;
    while (new_cap < min_cap) new_cap *= 2;
    layer_t *new_layers = (layer_t*)canvas_alloc(new_cap * sizeof(layer_t));
    for (int i = 0; i < layer_capacity; i++) {
        new_layers[i] = layers[i];
    }
    for (int i = layer_capacity; i < new_cap; i++) {
        new_layers[i].pixels = 0;
        new_layers[i].width = 0;
        new_layers[i].height = 0;
        new_layers[i].x = 0;
        new_layers[i].y = 0;
        new_layers[i].visible = 0;
        new_layers[i].opacity = 255;
        new_layers[i].in_use = 0;
        new_layers[i].alpha_lock = 0;
        new_layers[i].clipping = 0;
        new_layers[i].blend_mode = 0;
    }
    layers = new_layers;
    layer_capacity = new_cap;
}

#define MAX_ORDER_LAYERS 256
static int32_t layer_order[MAX_ORDER_LAYERS];
static int32_t layer_order_count = 0;

static void layer_order_add(int32_t idx) {
    for (int i = 0; i < layer_order_count; i++) {
        if (layer_order[i] == idx) return;
    }
    if (layer_order_count < MAX_ORDER_LAYERS) {
        layer_order[layer_order_count++] = idx;
    }
}

static void layer_order_insert_after(int32_t target, int32_t idx) {
    for (int i = 0; i < layer_order_count; i++) {
        if (layer_order[i] == idx) return;
    }
    if (layer_order_count >= MAX_ORDER_LAYERS) return;

    int target_pos = -1;
    if (target >= 0) {
        for (int i = 0; i < layer_order_count; i++) {
            if (layer_order[i] == target) {
                target_pos = i;
                break;
            }
        }
    }
    if (target_pos < 0 || target_pos >= layer_order_count - 1) {
        layer_order[layer_order_count++] = idx;
    } else {
        for (int i = layer_order_count; i > target_pos + 1; i--) {
            layer_order[i] = layer_order[i - 1];
        }
        layer_order[target_pos + 1] = idx;
        layer_order_count++;
    }
}

static void layer_order_insert_at(int32_t position, int32_t idx) {
    for (int i = 0; i < layer_order_count; i++) {
        if (layer_order[i] == idx) return;
    }
    if (layer_order_count >= MAX_ORDER_LAYERS) return;
    if (position < 0) position = 0;
    if (position > layer_order_count) position = layer_order_count;
    for (int i = layer_order_count; i > position; i--) {
        layer_order[i] = layer_order[i - 1];
    }
    layer_order[position] = idx;
    layer_order_count++;
}

static void layer_order_remove(int32_t idx) {
    int found = -1;
    for (int i = 0; i < layer_order_count; i++) {
        if (layer_order[i] == idx) {
            found = i;
            break;
        }
    }
    if (found >= 0) {
        for (int i = found; i < layer_order_count - 1; i++) {
            layer_order[i] = layer_order[i + 1];
        }
        layer_order_count--;
    }
}

static int layer_alloc_slot(int32_t w, int32_t h, uint8_t visible) {
    if (w <= 0 || h <= 0) return -1;
    ensure_layer_capacity(layer_count + 1);

    for (int i = 0; i < layer_capacity; i++) {
        if (!layers[i].in_use) {
            layers[i].in_use = 1;
            layers[i].width = w;
            layers[i].height = h;
            layers[i].x = 0;
            layers[i].y = 0;
            layers[i].visible = visible;
            layers[i].opacity = 255;
            layers[i].alpha_lock = 0;
            layers[i].clipping = 0;
            layers[i].blend_mode = 0;
            layers[i].pixels = (uint32_t*)canvas_alloc(w * h * sizeof(uint32_t));
            for (uint32_t p = 0; p < (uint32_t)(w * h); p++) layers[i].pixels[p] = 0x00000000;
            if (i >= layer_count) layer_count = i + 1;
            if (visible) {
                layer_order_insert_after(active_layer, i);
            }
            return i;
        }
    }
    int idx = layer_capacity;
    ensure_layer_capacity(idx + 1);
    layers[idx].in_use = 1;
    layers[idx].width = w;
    layers[idx].height = h;
    layers[idx].x = 0;
    layers[idx].y = 0;
    layers[idx].visible = visible;
    layers[idx].opacity = 255;
    layers[idx].alpha_lock = 0;
    layers[idx].clipping = 0;
    layers[idx].blend_mode = 0;
    layers[idx].pixels = (uint32_t*)canvas_alloc(w * h * sizeof(uint32_t));
    for (uint32_t p = 0; p < (uint32_t)(w * h); p++) layers[idx].pixels[p] = 0x00000000;
    layer_count = idx + 1;
    if (visible) {
        layer_order_insert_after(active_layer, idx);
    }
    return idx;
}

static void init_builtin_shapes(void) {
    // Slot 0: Circle Shape (64x64)
    layers[0].in_use = 1;
    layers[0].width = 64;
    layers[0].height = 64;
    layers[0].visible = 0;
    layers[0].opacity = 255;
    layers[0].x = 0; layers[0].y = 0;
    layers[0].pixels = (uint32_t*)canvas_alloc(64 * 64 * sizeof(uint32_t));
    for (int y = 0; y < 64; y++) {
        int dy = y - 32;
        for (int x = 0; x < 64; x++) {
            int dx = x - 32;
            layers[0].pixels[y * 64 + x] = (dx * dx + dy * dy <= 31 * 31) ? 0xFFFFFFFF : 0x00000000;
        }
    }

    // Slot 1: Square Shape (64x64)
    layers[1].in_use = 1;
    layers[1].width = 64;
    layers[1].height = 64;
    layers[1].visible = 0;
    layers[1].opacity = 255;
    layers[1].x = 0; layers[1].y = 0;
    layers[1].pixels = (uint32_t*)canvas_alloc(64 * 64 * sizeof(uint32_t));
    for (int i = 0; i < 64 * 64; i++) layers[1].pixels[i] = 0xFFFFFFFF;

    // Slot 2: Chisel Shape (64x64 horizontal ribbon blade mask)
    layers[2].in_use = 1;
    layers[2].width = 64;
    layers[2].height = 64;
    layers[2].visible = 0;
    layers[2].opacity = 255;
    layers[2].x = 0; layers[2].y = 0;
    layers[2].pixels = (uint32_t*)canvas_alloc(64 * 64 * sizeof(uint32_t));
    for (int y = 0; y < 64; y++) {
        for (int x = 0; x < 64; x++) {
            layers[2].pixels[y * 64 + x] = (y >= 24 && y < 40) ? 0xFFFFFFFF : 0x00000000;
        }
    }
}

#include "builtin_textures.h"

/* =========================================================================
 * Pixel Blending & Layer Operations
 * ========================================================================= */

static inline uint32_t blend_pixel_mode(uint32_t dst, uint32_t src, uint8_t alpha_mod, uint8_t blend_mode) {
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

static inline uint32_t blend_pixel(uint32_t dst, uint32_t src, uint8_t alpha_mod) {
    return blend_pixel_mode(dst, src, alpha_mod, 0);
}

/* Flattens one cel onto another the way composite_region stacks layers.
 * Layer pixels and cel copies share the same channel encoding, so the merged
 * cel must reproduce "destination layer, then source layer" exactly instead of
 * running a generic premultiplied Porter-Duff draw over it.
 * dst/out may alias; each channel is weighted by the alpha its layer
 * contributes, which keeps the merged single layer identical over any
 * backdrop. Callers pass cel-sized buffers (canvas size after normalization). */
W_EXPORT void w_merge_cel_pixels(
    uint32_t *out, int32_t out_w, int32_t out_h,
    const uint32_t *dest, int32_t dest_w, int32_t dest_h,
    const uint32_t *src, int32_t src_w, int32_t src_h,
    uint8_t opacity, uint8_t blend_mode, uint8_t clip) {
    if (!out || out_w <= 0 || out_h <= 0) return;
    for (int i = 0; i < out_w * out_h; i++) out[i] = 0;

    if (dest && dest_w > 0 && dest_h > 0) {
        int copy_w = dest_w < out_w ? dest_w : out_w;
        int copy_h = dest_h < out_h ? dest_h : out_h;
        for (int y = 0; y < copy_h; y++) {
            const uint32_t *dest_row = dest + (size_t)y * dest_w;
            uint32_t *row = out + (size_t)y * out_w;
            for (int x = 0; x < copy_w; x++) row[x] = dest_row[x];
        }
    }

    if (!src || src_w <= 0 || src_h <= 0 || opacity == 0) return;
    int copy_w = src_w < out_w ? src_w : out_w;
    int copy_h = src_h < out_h ? src_h : out_h;
    for (int y = 0; y < copy_h; y++) {
        const uint32_t *src_row = src + (size_t)y * src_w;
        uint32_t *row = out + (size_t)y * out_w;
        for (int x = 0; x < copy_w; x++) {
            uint32_t sp = src_row[x];
            uint32_t raw_sa = (sp >> 24) & 0xFF;
            if (raw_sa == 0) continue;
            uint32_t dp = row[x];
            uint32_t da = (dp >> 24) & 0xFF;

            uint32_t eff_op = opacity;
            if (clip) {
                if (da == 0) continue;
                eff_op = DIV255(opacity * da);
                if (eff_op == 0) continue;
            }
            uint32_t sa = (eff_op == 255) ? raw_sa : DIV255(raw_sa * eff_op);
            if (sa == 0) continue;

            uint32_t blended = (blend_mode > 0) ? w_apply_dab_blend(blend_mode, sp, dp) : sp;

            uint32_t br = blended & 0xFF;
            uint32_t bg = (blended >> 8) & 0xFF;
            uint32_t bb = (blended >> 16) & 0xFF;
            uint32_t dr = dp & 0xFF;
            uint32_t dg = (dp >> 8) & 0xFF;
            uint32_t db = (dp >> 16) & 0xFF;

            uint32_t inv_sa = 255 - sa;
            uint32_t denom = sa * 255 + da * inv_sa;
            if (denom == 0) continue;
            uint32_t out_a = DIV255(denom);
            uint32_t out_r = (br * sa * 255 + dr * da * inv_sa + denom / 2) / denom;
            uint32_t out_g = (bg * sa * 255 + dg * da * inv_sa + denom / 2) / denom;
            uint32_t out_b = (bb * sa * 255 + db * da * inv_sa + denom / 2) / denom;
            if (out_r > 255) out_r = 255;
            if (out_g > 255) out_g = 255;
            if (out_b > 255) out_b = 255;

            row[x] = (out_a << 24) | (out_b << 16) | (out_g << 8) | out_r;
        }
    }
}

static void clear_layer_pixels(uint32_t *pix, uint32_t num_pixels) {
    if (!pix) return;
#if defined(__wasm_simd128__)
    v128_t zero = wasm_i32x4_const(0, 0, 0, 0);
    uint32_t i = 0;
    for (; i + 16 <= num_pixels; i += 16) {
        wasm_v128_store(pix + i, zero);
        wasm_v128_store(pix + i + 4, zero);
        wasm_v128_store(pix + i + 8, zero);
        wasm_v128_store(pix + i + 12, zero);
    }
    for (; i < num_pixels; i++) {
        pix[i] = 0x00000000;
    }
#else
    for (uint32_t i = 0; i < num_pixels; i++) {
        pix[i] = 0x00000000;
    }
#endif
}

/* =========================================================================
 * Dirty Rectangle Tracking
 * Accumulates dirty bounding box for sub-region host blits
 * ========================================================================= */
static int32_t dirty_x0 = 0;
static int32_t dirty_y0 = 0;
static int32_t dirty_x1 = -1;
static int32_t dirty_y1 = -1;

/* Layer content epoch: incremented on every pixel-changing write path
 * (mark_dirty_rect / composite_region / explicit w_invalidate_layers).
 * Host GPU compositor caches its result per epoch and skips upload +
 * recomposition when the epoch is unchanged. Reads never bump it. */
static uint32_t layer_epoch = 1;

W_EXPORT uint32_t w_get_layer_epoch(void) { return layer_epoch; }

W_EXPORT uint32_t w_layer_get_epoch(int32_t idx) {
    if (idx < 0) idx = active_layer;
    if (idx >= 0 && idx < layer_count && layers[idx].in_use) {
        return layers[idx].epoch;
    }
    return 0;
}

/* Call after any direct write into layer pixel memory from JS
 * (undo/redo, image load, external buffer copy). */
W_EXPORT void w_invalidate_layers(void) {
    layer_epoch++;
    for (int i = 0; i < layer_count; i++) {
        if (layers[i].in_use) layers[i].epoch++;
    }
}

static void mark_dirty_rect(int32_t x0, int32_t y0, int32_t x1, int32_t y1) {
    layer_epoch++;
    if (active_layer >= 0 && active_layer < layer_count && layers[active_layer].in_use) {
        layers[active_layer].epoch++;
    }
    if (x0 < 0) x0 = 0;
    if (y0 < 0) y0 = 0;
    if (x1 >= (int32_t)doc_width) x1 = (int32_t)doc_width - 1;
    if (y1 >= (int32_t)doc_height) y1 = (int32_t)doc_height - 1;
    if (x0 > x1 || y0 > y1) return;

    if (dirty_x1 < dirty_x0 || dirty_y1 < dirty_y0) {
        dirty_x0 = x0;
        dirty_y0 = y0;
        dirty_x1 = x1;
        dirty_y1 = y1;
    } else {
        if (x0 < dirty_x0) dirty_x0 = x0;
        if (y0 < dirty_y0) dirty_y0 = y0;
        if (x1 > dirty_x1) dirty_x1 = x1;
        if (y1 > dirty_y1) dirty_y1 = y1;
    }
}

W_EXPORT int32_t w_has_dirty_rect(void) {
    return (dirty_x1 >= dirty_x0 && dirty_y1 >= dirty_y0) ? 1 : 0;
}

W_EXPORT int32_t w_get_dirty_x0(void) { return dirty_x0; }
W_EXPORT int32_t w_get_dirty_y0(void) { return dirty_y0; }
W_EXPORT int32_t w_get_dirty_x1(void) { return dirty_x1; }
W_EXPORT int32_t w_get_dirty_y1(void) { return dirty_y1; }

W_EXPORT void w_clear_dirty_bounds(void) {
    dirty_x0 = 0;
    dirty_y0 = 0;
    dirty_x1 = -1;
    dirty_y1 = -1;
}

W_EXPORT void w_mark_dirty_rect(int32_t x0, int32_t y0, int32_t x1, int32_t y1) {
    init_surface_if_needed();
    mark_dirty_rect(x0, y0, x1, y1);
}

static void composite_region(int rx0, int ry0, int rx1, int ry1) {
    uint32_t w = doc_width;
    uint32_t h = doc_height;

    if (active_layer >= 0 && active_layer < layer_count && layers[active_layer].in_use) {
        if (layers[active_layer].width > 0 && layers[active_layer].height > 0) {
            w = (uint32_t)layers[active_layer].width;
            h = (uint32_t)layers[active_layer].height;
            doc_width = w;
            doc_height = h;
        }
    }

    if (w < 1 || h < 1) return;

    if (!out_pixels || (w * h) > out_pixels_cap) {
        out_pixels = (uint32_t*)canvas_alloc(w * h * sizeof(uint32_t));
        out_pixels_cap = w * h;
    }

    if (rx0 < 0) rx0 = 0;
    if (ry0 < 0) ry0 = 0;
    if (rx1 >= (int)w) rx1 = (int)w - 1;
    if (ry1 >= (int)h) ry1 = (int)h - 1;
    if (rx0 > rx1 || ry0 > ry1) return;

    mark_dirty_rect(rx0, ry0, rx1, ry1);

    // Checkerboard background for dirty region only
    for (int y = ry0; y <= ry1; y++) {
        int row = y * w;
        int check_y = (y / 16);
        for (int x = rx0; x <= rx1; x++) {
            int check = ((x / 16) + check_y) & 1;
            out_pixels[row + x] = check ? 0xFF2A2A2A : 0xFF222222;
        }
    }

    int order_cnt = (layer_order_count > 0) ? layer_order_count : layer_count;
    for (int p = 0; p < order_cnt; p++) {
        int l = (layer_order_count > 0) ? layer_order[p] : p;
        if (l < 0 || l >= layer_count || !layers[l].in_use || !layers[l].visible) continue;
        uint8_t op = layers[l].opacity;
        if (op == 0) continue;
        uint32_t *src_pix = layers[l].pixels;
        if (!src_pix) continue;

        int tw = layers[l].width;
        int th = layers[l].height;
        int lx = layers[l].x;
        int ly = layers[l].y;

        int sy0 = ry0 - ly; if (sy0 < 0) sy0 = 0;
        int sy1 = ry1 - ly; if (sy1 >= th) sy1 = th - 1;
        int sx0 = rx0 - lx; if (sx0 < 0) sx0 = 0;
        int sx1 = rx1 - lx; if (sx1 >= tw) sx1 = tw - 1;

        if (sx0 > sx1 || sy0 > sy1) continue;

        // Base layer lookup if clipping mask
        int base_l = -1;
        if (layers[l].clipping) {
            for (int bp = p - 1; bp >= 0; bp--) {
                int cand = (layer_order_count > 0) ? layer_order[bp] : bp;
                if (cand >= 0 && cand < layer_count && layers[cand].in_use && layers[cand].visible && !layers[cand].clipping) {
                    base_l = cand;
                    break;
                }
            }
        }
        uint32_t *base_pix = (base_l >= 0) ? layers[base_l].pixels : 0;
        int base_w = (base_l >= 0) ? layers[base_l].width : 0;
        int base_h = (base_l >= 0) ? layers[base_l].height : 0;
        int base_lx = (base_l >= 0) ? layers[base_l].x : 0;
        int base_ly = (base_l >= 0) ? layers[base_l].y : 0;
        uint8_t blend_mode = layers[l].blend_mode;

        for (int y = sy0; y <= sy1; y++) {
            int dy = ly + y;
            int src_row = y * tw;
            int out_row = dy * w;

            if (blend_mode == 0 && op == 255 && !base_pix) {
                int x = sx0;
#if defined(__wasm_simd128__)
                v128_t v_mask_alpha = wasm_i32x4_splat(0xFF000000);
                v128_t v_zero = wasm_i32x4_splat(0);
                for (; x + 3 <= sx1; x += 4) {
                    v128_t vsrc = wasm_v128_load(src_pix + src_row + x);
                    v128_t v_src_alpha = wasm_v128_and(vsrc, v_mask_alpha);
                    if (wasm_i32x4_all_true(wasm_i32x4_eq(v_src_alpha, v_mask_alpha))) {
                        wasm_v128_store(out_pixels + out_row + lx + x, vsrc);
                        continue;
                    }
                    if (wasm_i32x4_all_true(wasm_i32x4_eq(v_src_alpha, v_zero))) {
                        continue;
                    }
                    for (int k = 0; k < 4; k++) {
                        int cx = x + k;
                        uint32_t sp = src_pix[src_row + cx];
                        uint32_t sa = (sp >> 24) & 0xFF;
                        if (sa == 0) continue;
                        if (sa == 255) {
                            out_pixels[out_row + lx + cx] = sp;
                        } else {
                            out_pixels[out_row + lx + cx] = blend_pixel_mode(out_pixels[out_row + lx + cx], sp, 255, 0);
                        }
                    }
                }
#endif
                for (; x <= sx1; x++) {
                    uint32_t sp = src_pix[src_row + x];
                    uint32_t sa = (sp >> 24) & 0xFF;
                    if (sa == 0) continue;
                    if (sa == 255) {
                        out_pixels[out_row + lx + x] = sp;
                    } else {
                        out_pixels[out_row + lx + x] = blend_pixel_mode(out_pixels[out_row + lx + x], sp, 255, 0);
                    }
                }
                continue;
            }

            for (int x = sx0; x <= sx1; x++) {
                int dx = lx + x;
                uint32_t src = src_pix[src_row + x];
                if ((src & 0xFF000000) == 0) continue;

                uint8_t eff_op = op;
                if (base_pix) {
                    int bx = dx - base_lx;
                    int by = dy - base_ly;
                    if (bx < 0 || bx >= base_w || by < 0 || by >= base_h) continue;
                    uint32_t bpix = base_pix[by * base_w + bx];
                    uint32_t ba = (bpix >> 24) & 0xFF;
                    if (ba == 0) continue;
                    eff_op = (uint8_t)DIV255(op * ba);
                    if (eff_op == 0) continue;
                }

                int out_idx = out_row + dx;
                out_pixels[out_idx] = blend_pixel_mode(out_pixels[out_idx], src, eff_op, blend_mode);
            }
        }
    }
}

static int surface_dirty = 1;
/* Epoch the current out_pixels was built from. Captured before compositing so
 * a write landing mid-composite still forces a rebuild next frame. */
static uint32_t composited_epoch = 0;

static void composite_surface(void) {
    composite_region(0, 0, (int)doc_width - 1, (int)doc_height - 1);
    surface_dirty = 0;
    /* composite_region bumps layer_epoch through mark_dirty_rect as a side
     * effect of compositing itself. That bump is not a content change, so the
     * composite is recorded at the post-composite epoch. Writes that happened
     * before this call were bumped earlier and are already reflected. */
    composited_epoch = layer_epoch;
}

static int layer_update_depth = 0;
static int layer_update_pending = 0;

W_EXPORT void w_begin_layer_update(void) {
    layer_update_depth++;
}

W_EXPORT void w_end_layer_update(void) {
    if (layer_update_depth <= 0) return;
    layer_update_depth--;
    if (layer_update_depth == 0 && layer_update_pending) {
        layer_update_pending = 0;
        composite_surface();
    }
}

void force_composite(void) {
    if (layer_update_depth > 0) {
        layer_update_pending = 1;
        return;
    }
    composite_surface();
}

static void resize_surface(uint32_t new_w, uint32_t new_h) {
    if (new_w < 1 || new_h < 1) return;
    if (new_w == doc_width && new_h == doc_height) return;

    uint32_t new_pixels = new_w * new_h;

    out_pixels = (uint32_t*)canvas_alloc(new_pixels * sizeof(uint32_t));

    for (int l = 0; l < layer_count; l++) {
        if (!layers[l].in_use) continue;
        if (l < 3) continue; // Built-in shape textures
        if (layers[l].width != (int32_t)new_w || layers[l].height != (int32_t)new_h) {
            uint32_t lw = layers[l].width;
            uint32_t lh = layers[l].height;
            uint32_t cur_copy_w = lw < new_w ? lw : new_w;
            uint32_t cur_copy_h = lh < new_h ? lh : new_h;
            uint32_t *old_buf = layers[l].pixels;
            uint32_t *new_buf = (uint32_t*)canvas_alloc(new_pixels * sizeof(uint32_t));

            clear_layer_pixels(new_buf, new_pixels);

            if (old_buf) {
                for (uint32_t y = 0; y < cur_copy_h; y++) {
                    for (uint32_t x = 0; x < cur_copy_w; x++) {
                        new_buf[y * new_w + x] = old_buf[y * lw + x];
                    }
                }
            }

            layers[l].pixels = new_buf;
            layers[l].width = new_w;
            layers[l].height = new_h;
        }
    }

    doc_width = new_w;
    doc_height = new_h;
    ensure_stroke_buffers(new_pixels);
    composite_surface();
}

/* =========================================================================
 * Drawing Primitives
 * ========================================================================= */

static inline uint32_t *get_current_draw_target(int *out_w, int *out_h) {
    if (active_layer >= 0 && active_layer < layer_count && layers[active_layer].in_use) {
        if (out_w) *out_w = layers[active_layer].width;
        if (out_h) *out_h = layers[active_layer].height;
        return layers[active_layer].pixels;
    }
    return 0;
}

static inline void set_pixel_blended(uint32_t *pix, int idx, uint32_t color) {
    uint32_t ca = (color >> 24) & 0xFF;
    if (ca == 255) {
        pix[idx] = color;
    } else if (ca > 0) {
        pix[idx] = blend_pixel(pix[idx], color, ca);
    }
}

static void draw_line(int x0, int y0, int x1, int y1, uint32_t color) {
    int w = 0, h = 0;
    uint32_t *pix = get_current_draw_target(&w, &h);
    if (!pix || w <= 0 || h <= 0) return;

    int dx = (x1 > x0) ? (x1 - x0) : (x0 - x1);
    int dy = (y1 > y0) ? (y1 - y0) : (y0 - y1);
    int sx = (x0 < x1) ? 1 : -1;
    int sy = (y0 < y1) ? 1 : -1;
    int err = dx - dy;

    while (1) {
        if (x0 >= 0 && x0 < w && y0 >= 0 && y0 < h && !is_pixel_clipped(x0, y0)) {
            set_pixel_blended(pix, y0 * w + x0, color);
        }
        if (x0 == x1 && y0 == y1) break;
        int e2 = 2 * err;
        if (e2 > -dy) { err -= dy; x0 += sx; }
        if (e2 < dx)  { err += dx; y0 += sy; }
    }
}

static void draw_rect(int rx, int ry, int rw, int rh, uint32_t color) {
    int w = 0, h = 0;
    uint32_t *pix = get_current_draw_target(&w, &h);
    if (!pix || w <= 0 || h <= 0) return;

    for (int dy = 0; dy < rh; dy++) {
        int py = ry + dy;
        if (py < 0 || py >= h) continue;
        for (int dx = 0; dx < rw; dx++) {
            int px = rx + dx;
            if (px < 0 || px >= w) continue;
            if (is_pixel_clipped(px, py)) continue;
            set_pixel_blended(pix, py * w + px, color);
        }
    }
}

static void draw_circle(int cx, int cy, int cr, uint32_t color) {
    int w = 0, h = 0;
    uint32_t *pix = get_current_draw_target(&w, &h);
    if (!pix || w <= 0 || h <= 0) return;

    int r2 = cr * cr;
    for (int dy = -cr; dy <= cr; dy++) {
        int py = cy + dy;
        if (py < 0 || py >= h) continue;
        for (int dx = -cr; dx <= cr; dx++) {
            int px = cx + dx;
            if (px < 0 || px >= w) continue;
            if (dx * dx + dy * dy <= r2) {
                if (!is_pixel_clipped(px, py)) set_pixel_blended(pix, py * w + px, color);
            }
        }
    }
}

static void draw_ellipse(int cx, int cy, int rx, int ry, uint32_t color) {
    int w = 0, h = 0;
    uint32_t *pix = get_current_draw_target(&w, &h);
    if (!pix || w <= 0 || h <= 0 || rx <= 0 || ry <= 0) return;

    int64_t rx2 = (int64_t)rx * rx;
    int64_t ry2 = (int64_t)ry * ry;
    int64_t limit = rx2 * ry2;

    for (int dy = -ry; dy <= ry; dy++) {
        int py = cy + dy;
        if (py < 0 || py >= h) continue;
        int64_t dy2_rx2 = (int64_t)dy * dy * rx2;
        for (int dx = -rx; dx <= rx; dx++) {
            int px = cx + dx;
            if (px < 0 || px >= w) continue;
            if ((int64_t)dx * dx * ry2 + dy2_rx2 <= limit) {
                if (!is_pixel_clipped(px, py)) set_pixel_blended(pix, py * w + px, color);
            }
        }
    }
}

static void erase_rect_pixels(int rx, int ry, int rw, int rh) {
    int w = 0, h = 0;
    uint32_t *pix = get_current_draw_target(&w, &h);
    if (!pix || w <= 0 || h <= 0 || rw <= 0 || rh <= 0) return;
    int x0 = rx < 0 ? 0 : rx;
    int y0 = ry < 0 ? 0 : ry;
    int64_t right = (int64_t)rx + rw, bottom = (int64_t)ry + rh;
    int x1 = right > w ? w : (int)right;
    int y1 = bottom > h ? h : (int)bottom;
    for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
        if (!is_pixel_clipped(x, y)) pix[y * w + x] = 0;
    }
}

static void erase_ellipse_pixels(int cx, int cy, int rx, int ry) {
    int w = 0, h = 0;
    uint32_t *pix = get_current_draw_target(&w, &h);
    if (!pix || w <= 0 || h <= 0 || rx <= 0 || ry <= 0) return;
    int64_t rx2 = (int64_t)rx * rx, ry2 = (int64_t)ry * ry;
    int64_t limit = rx2 * ry2;
    int x0 = (int64_t)cx - rx < 0 ? 0 : cx - rx;
    int y0 = (int64_t)cy - ry < 0 ? 0 : cy - ry;
    int x1 = (int64_t)cx + rx >= w ? w - 1 : cx + rx;
    int y1 = (int64_t)cy + ry >= h ? h - 1 : cy + ry;
    for (int y = y0; y <= y1; y++) {
        int64_t dy = (int64_t)y - cy;
        int64_t dy_term = dy * dy * rx2;
        for (int x = x0; x <= x1; x++) {
            int64_t dx = (int64_t)x - cx;
            if (dx * dx * ry2 + dy_term <= limit && !is_pixel_clipped(x, y)) pix[y * w + x] = 0;
        }
    }
}

static void draw_grid(int step, uint32_t color) {
    int w = 0, h = 0;
    uint32_t *pix = get_current_draw_target(&w, &h);
    if (!pix || w <= 0 || h <= 0) return;

    if (step < 4) step = 4;
    for (int y = 0; y < h; y += step) {
        for (int x = 0; x < w; x++) {
            if (!is_pixel_clipped(x, y)) pix[y * w + x] = color;
        }
    }
    for (int x = 0; x < w; x += step) {
        for (int y = 0; y < h; y++) {
            if (!is_pixel_clipped(x, y)) pix[y * w + x] = color;
        }
    }
}

static void draw_image_scaled(const uint32_t *src_pixels, int src_w, int src_h, int dst_x, int dst_y, int dst_w, int dst_h, uint32_t opacity) {
    int w = 0, h = 0;
    uint32_t *pix = get_current_draw_target(&w, &h);
    if (!pix || !src_pixels || src_w <= 0 || src_h <= 0 || dst_w <= 0 || dst_h <= 0 || w <= 0 || h <= 0) return;

    for (int dy = 0; dy < dst_h; dy++) {
        int py = dst_y + dy;
        if (py < 0 || py >= h) continue;

        int sy = (dy * src_h) / dst_h;
        if (sy >= src_h) sy = src_h - 1;

        for (int dx = 0; dx < dst_w; dx++) {
            int px = dst_x + dx;
            if (px < 0 || px >= w) continue;
            if (is_pixel_clipped(px, py)) continue;

            int sx = (dx * src_w) / dst_w;
            if (sx >= src_w) sx = src_w - 1;

            uint32_t src = src_pixels[sy * src_w + sx];
            uint32_t sa = (src >> 24) & 0xFF;
            if (sa == 0) continue;

            if (opacity < 100) {
                sa = (sa * opacity) / 100;
                src = (sa << 24) | (src & 0x00FFFFFF);
            }

            int idx = py * w + px;
            pix[idx] = w_blend_fast(src, pix[idx], 255, 255);
        }
    }
}

/* =========================================================================
 * Universal Parametric Brush Engine
 * ========================================================================= */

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

static w_brush_config_t brush_config = {
    .type = W_MODE_DRAW,
    .shape = 0,
    .size = 16,
    .opacity = 100,
    .hardness = 100,
    .flow = 100,
    .spacing = 5,
    .angle = 0,
    .roundness = 100,
    .scatter = 0,
    .smudge_strength = 0,
    .wetness = 0,
    .grain = 0,
    .tolerance = 32,
    .tex_mode = 0,
    .tex_angle = 0,
    .tex_scale = 100,
    .smooth = 0,
    .midpoint = 50,
    .tex_contrast = 100,
    .auto_rotate = 0,
    .velocity = 0,
    .taper_in = 0,
    .taper_out = 0,
    .fade = 0,
    .size_jitter = 0,
    .angle_jitter = 0,
    .opacity_jitter = 0,
    .color_jitter = 0,
    .dab_blend = 0,
    .subpixel = 0,
    .depletion = 0,
    .color_pickup = 0,
    .dual_shape = -1,
    .dual_size = 100,
    .dual_spacing = 10,
    .symmetry = 0,
    .pressure_size = 1,
    .pressure_flow = 1,
    .tilt_angle = 1,
    .buildup = 0,
    .water = 0,
    .bleed = 0,
    .granulation = 0,
    .fringe = 0,
    .pigment_mode = 0,
    .impasto = 0,
    .drying_rate = 0,
    .tex_scale_with_size = 0
};

static uint32_t stroke_generation = 0;
static uint32_t *stroke_tag = 0;
static uint8_t  *stroke_mask = 0;
static uint32_t *stroke_subpixel_mask = 0;
static uint32_t *stroke_orig = 0;
static uint32_t stroke_buf_cap = 0;

/* Smearing must sample the substrate before a dab writes to it. Reading the
   output while scanning amplifies marks into rows and repeated round spots. */
static uint32_t *dab_source_pixels = 0;
static uint32_t dab_source_capacity = 0;
typedef struct {
    const uint32_t *pixels;
    int x, y, width;
} dab_source_t;
static inline uint32_t dab_source_at(const dab_source_t *source, int x, int y) {
    return source->pixels[(y - source->y) * source->width + x - source->x];
}


static uint8_t  *g_water_map = 0;
static uint8_t  *g_height_map = 0;
static uint32_t paint_physics_cap = 0;

static void ensure_paint_physics_buffers(uint32_t required_pixels) {
    if (required_pixels > paint_physics_cap) {
        paint_physics_cap = required_pixels;
        g_water_map = (uint8_t*)canvas_alloc(required_pixels * sizeof(uint8_t));
        g_height_map = (uint8_t*)canvas_alloc(required_pixels * sizeof(uint8_t));
        for (uint32_t i = 0; i < required_pixels; i++) {
            g_water_map[i] = 0;
            g_height_map[i] = 0;
        }
    }
}

W_EXPORT void w_dry_all_water(void) {
    if (g_water_map && paint_physics_cap > 0) {
        for (uint32_t i = 0; i < paint_physics_cap; i++) {
            g_water_map[i] = 0;
        }
    }
}

W_EXPORT uint8_t* w_get_water_map(void) {
    ensure_paint_physics_buffers(doc_width * doc_height);
    return g_water_map;
}

W_EXPORT uint8_t* w_get_height_map(void) {
    ensure_paint_physics_buffers(doc_width * doc_height);
    return g_height_map;
}

static void ensure_stroke_buffers(uint32_t required_pixels) {
    if (required_pixels > stroke_buf_cap) {
        stroke_buf_cap = required_pixels;
        stroke_tag = (uint32_t*)canvas_alloc(required_pixels * sizeof(uint32_t));
        stroke_mask = (uint8_t*)canvas_alloc(required_pixels * sizeof(uint8_t));
        stroke_subpixel_mask = (uint32_t*)canvas_alloc(required_pixels * sizeof(uint32_t));
        stroke_orig = (uint32_t*)canvas_alloc(required_pixels * sizeof(uint32_t));
        for (uint32_t i = 0; i < required_pixels; i++) {
            stroke_tag[i] = 0;
            stroke_mask[i] = 0;
            stroke_orig[i] = 0;
        }
        stroke_generation = 1;
    }
}

/* Four independent coverage samples form a 2x stroke surface without a
 * second RGBA canvas. Flow approaches each sample's geometric coverage;
 * overlapping dabs cannot turn a partially covered edge into a solid pixel. */
/* This runs twice per painted pixel in the two paint branches, so the call
 * overhead and the argument shuffling are a measurable share of a stroke.
 * Clang's inliner rejects the body at its default threshold; forcing it in
 * takes 2-12% off the paint path there. GCC makes the opposite trade and pays
 * a few percent on soft tips when the body is duplicated into the row loop,
 * so the attribute is requested only from the compiler that profits. */
#if defined(__clang__)
#  define W_COVERAGE_INLINE static inline __attribute__((always_inline))
#else
#  define W_COVERAGE_INLINE static
#endif
W_COVERAGE_INLINE uint32_t accumulate_subpixel_coverage(int index, uint32_t alpha,
        uint32_t shape, const uint8_t samples[4], uint32_t limit) {
    uint32_t packed=stroke_subpixel_mask[index], next=0, sum=0;
    if (packed==0xffffffffu) return 255;
    if (alpha==255 && shape==255 && limit==255) {
        stroke_subpixel_mask[index]=0xffffffffu;
        return 255;
    }
    /* Solid interior of a hard tip: all four coverage samples are 255, so the
     * four lanes hold the same value and no ratio is needed. The flow ratio
     * (alpha*255+127)/255 is exactly alpha. */
    if (shape==255 && limit==255 && samples[0]==255 && samples[1]==255 &&
        samples[2]==255 && samples[3]==255 &&
        (packed==0 || ((packed & 255) * 0x01010101u) == packed)) {
        uint32_t value=packed & 255;
        value+=DIV255(alpha*(255-value));
        if (value>255) value=255;
        stroke_subpixel_mask[index]=value*0x01010101u;
        return value;
    }
    uint32_t flow=shape ? (alpha*255+shape/2)/shape : 0;
    if (flow>255) flow=255;
    for (int i=0; i<4; ++i) {
        uint32_t old=(packed>>(i*8))&255;
        uint32_t target=DIV255(samples[i]*limit);
        uint32_t value=old;
        if (target>old) value+=DIV255(flow*(target-old));
        next|=value<<(i*8);
        sum+=value;
    }
    stroke_subpixel_mask[index]=next;
    return (sum+2)/4;
}

static uint8_t g_hardness_lut[1024];
static int g_lut_hardness = -1;

static void update_hardness_lut(int hardness) {
    if (hardness == g_lut_hardness) return;
    g_lut_hardness = hardness;
    int inner_unit = (hardness * 256) / 100;
    for (int i = 0; i < 1024; i++) {
        // i corresponds to (dist/r)^2 in range 0..1023
        int dist_approx = w_isqrt((i * 65536) / 1023); // 0..256
        if (dist_approx > 256) dist_approx = 256;
        if (hardness >= 100) {
            g_hardness_lut[i] = 255;
        } else if (hardness <= 0) {
            // Smooth radial Gaussian/cosine-like falloff for airbrushes
            int num = 256 - dist_approx;
            if (num <= 0) {
                g_hardness_lut[i] = 0;
            } else {
                int val = (num * num * 255) / 65536;
                if (val > 255) val = 255;
                if (val < 0) val = 0;
                g_hardness_lut[i] = (uint8_t)val;
            }
        } else if (dist_approx > inner_unit) {
            int num = 256 - dist_approx;
            int den = 256 - inner_unit;
            if (den > 0 && num > 0) {
                // Hermite smoothstep for smooth natural feathering
                int t = (num * 256) / den; // 0..256
                if (t > 256) t = 256;
                if (t < 0) t = 0;
                int smooth_t = (t * t * (3 * 256 - 2 * t)) / 65536;
                int val = (smooth_t * 255) / 256;
                if (val > 255) val = 255;
                if (val < 0) val = 0;
                g_hardness_lut[i] = (uint8_t)val;
            } else {
                g_hardness_lut[i] = 0;
            }
        } else {
            g_hardness_lut[i] = 255;
        }
    }
}

static uint32_t rng_state = 0x87654321;
static inline uint32_t next_random(void) {
    rng_state ^= (rng_state << 13);
    rng_state ^= (rng_state >> 17);
    rng_state ^= (rng_state << 5);
    return rng_state;
}

#define MAX_QUEUE 262144
static int32_t qx[MAX_QUEUE];
static int32_t qy[MAX_QUEUE];

#define MAX_POLY 8192
static int poly_x[MAX_POLY];
static int poly_y[MAX_POLY];
static int poly_count = 0;

static inline int color_match(uint32_t c1, uint32_t c2, int tol) {
    if (c1 == c2) return 1;
    int r1 = c1 & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = (c1 >> 16) & 0xFF, a1 = (c1 >> 24) & 0xFF;
    int r2 = c2 & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = (c2 >> 16) & 0xFF, a2 = (c2 >> 24) & 0xFF;
    int dr = r1 - r2; if (dr < 0) dr = -dr;
    int dg = g1 - g2; if (dg < 0) dg = -dg;
    int db = b1 - b2; if (db < 0) db = -db;
    int da = a1 - a2; if (da < 0) da = -da;
    return (dr <= tol && dg <= tol && db <= tol && da <= tol);
}

static inline int color_match_rgba_distance(uint32_t c1, uint32_t c2, int tol) {
    int r1 = c1 & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = (c1 >> 16) & 0xFF, a1 = (c1 >> 24) & 0xFF;
    int r2 = c2 & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = (c2 >> 16) & 0xFF, a2 = (c2 >> 24) & 0xFF;
    int dr = r1 - r2, dg = g1 - g2, db = b1 - b2, da = a1 - a2;
    int64_t tolerance = tol < 0 ? 0 : tol;
    // Keep the native wand's threshold identical to the web implementation:
    // Euclidean distance across RGBA, rather than a per-channel threshold.
    int64_t distance_sq = (int64_t)dr * dr + (int64_t)dg * dg + (int64_t)db * db + (int64_t)da * da;
    return distance_sq <= tolerance * tolerance;
}

static inline uint32_t mix_color_subtractive(uint32_t c1, uint32_t c2, int rate) {
    if (rate <= 0) return c2;
    if (rate >= 100) return c1;
#ifdef ESENHO_NATIVE_MATERIALS
    uint32_t alpha = ((c1 >> 24) * rate + (c2 >> 24) * (100 - rate)) / 100;
    if (!alpha) alpha = c2 >> 24;
    return (alpha << 24) | (pigment_mix(c2, c1, rate * 0.01f) & 0xffffffu);
#else

    uint32_t r1 = c1 & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = (c1 >> 16) & 0xFF, a1 = (c1 >> 24) & 0xFF;
    uint32_t r2 = c2 & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = (c2 >> 16) & 0xFF, a2 = (c2 >> 24) & 0xFF;

    // Subtractive CMY absorption components (0..255)
    uint32_t cy1 = 255 - r1, mg1 = 255 - g1, yl1 = 255 - b1;
    uint32_t cy2 = 255 - r2, mg2 = 255 - g2, yl2 = 255 - b2;

    int w1 = rate;
    int w2 = 100 - rate;

    uint32_t cy = (cy1 * w1 + cy2 * w2) / 100;
    uint32_t mg = (mg1 * w1 + mg2 * w2) / 100;
    uint32_t yl = (yl1 * w1 + yl2 * w2) / 100;

    // Real pigment spectral interaction (Kubelka-Munk behavior for classic paint primaries):
    // Yellow (R+G) + Blue (B) -> Green (not gray/mud)
    if ((r1 > 160 && g1 > 160 && b1 < 100 && b2 > 140 && r2 < 110) ||
        (r2 > 160 && g2 > 160 && b2 < 100 && b1 > 140 && r1 < 110)) {
        if (cy < 180) cy = 180;
        if (yl < 180) yl = 180;
        mg = (mg * 35) / 100;
    }

    uint32_t r = (cy >= 255) ? 0 : (255 - cy);
    uint32_t g = (mg >= 255) ? 0 : (255 - mg);
    uint32_t b = (yl >= 255) ? 0 : (255 - yl);

    uint32_t a = (a1 * rate + a2 * (100 - rate)) / 100;
    if (a == 0 && a2 > 0) a = a2;
    return (a << 24) | (b << 16) | (g << 8) | r;
#endif
}

static inline uint32_t mix_color(uint32_t c1, uint32_t c2, int rate) {
    if (brush_config.pigment_mode == 1) {
        return mix_color_subtractive(c1, c2, rate);
    }
    uint32_t r1 = c1 & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = (c1 >> 16) & 0xFF, a1 = (c1 >> 24) & 0xFF;
    uint32_t r2 = c2 & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = (c2 >> 16) & 0xFF, a2 = (c2 >> 24) & 0xFF;
    uint32_t r = (r1 * rate + r2 * (100 - rate)) / 100;
    uint32_t g = (g1 * rate + g2 * (100 - rate)) / 100;
    uint32_t b = (b1 * rate + b2 * (100 - rate)) / 100;
    uint32_t a = (a1 * rate + a2 * (100 - rate)) / 100;
    if (a == 0 && a2 > 0) a = a2;
    return (a << 24) | (b << 16) | (g << 8) | r;
}

W_EXPORT void w_step_water_diffusion(int32_t steps) {
    if (steps <= 0) steps = 1;
    if (steps > 16) steps = 16;
    if (active_layer < 0 || active_layer >= layer_count || !layers[active_layer].in_use || !layers[active_layer].pixels) return;
    int w = layers[active_layer].width;
    int h = layers[active_layer].height;
    if (w <= 1 || h <= 1) return;
    if (!g_water_map || paint_physics_cap < (uint32_t)(w * h)) return;

    uint32_t *pix = layers[active_layer].pixels;
    int decay = (brush_config.drying_rate > 0) ? (brush_config.drying_rate / 10 + 1) : 1;

    for (int s = 0; s < steps; s++) {
        for (int y = 1; y < h - 1; y++) {
            int row = y * w;
            for (int x = 1; x < w - 1; x++) {
                int idx = row + x;
                uint8_t w_cur = g_water_map[idx];
                if (w_cur < 4) {
                    if (w_cur > 0 && decay > 0) {
                        g_water_map[idx] = (w_cur >= decay) ? (w_cur - decay) : 0;
                    }
                    continue;
                }

                int idx_l = idx - 1;
                int idx_r = idx + 1;
                int idx_u = idx - w;
                int idx_d = idx + w;

                uint8_t wl = g_water_map[idx_l];
                uint8_t wr = g_water_map[idx_r];
                uint8_t wu = g_water_map[idx_u];
                uint8_t wd = g_water_map[idx_d];

                int avg_w = (wl + wr + wu + wd + (int)w_cur * 4) / 8;
                if (decay > 0) {
                    avg_w = (avg_w >= decay) ? (avg_w - decay) : 0;
                }
                g_water_map[idx] = (uint8_t)avg_w;

                uint32_t cp = pix[idx];
                uint32_t ca = (cp >> 24) & 0xFF;
                if (ca > 10 && w_cur > 30) {
                    uint32_t n1 = pix[idx_l], n2 = pix[idx_r], n3 = pix[idx_u], n4 = pix[idx_d];
                    uint32_t mix_n = mix_color(cp, n1, 50);
                    mix_n = mix_color(mix_n, n2, 50);
                    mix_n = mix_color(mix_n, n3, 50);
                    mix_n = mix_color(mix_n, n4, 50);
                    pix[idx] = mix_color(mix_n, cp, 15);
                }
            }
        }
    }
}

static void fill_polygon(uint32_t *pixels, int width, int height, uint32_t fill_color, int is_eraser) {
    if (poly_count < 3) return;
    int is_alpha_locked = (active_layer >= 0 && active_layer < layer_count && layers[active_layer].alpha_lock);
    int min_y = poly_y[0], max_y = poly_y[0];
    for (int i = 1; i < poly_count; i++) {
        if (poly_y[i] < min_y) min_y = poly_y[i];
        if (poly_y[i] > max_y) max_y = poly_y[i];
    }
    if (min_y < 0) min_y = 0;
    if (max_y >= height) max_y = height - 1;

    uint32_t dab_flow_a = (255 * brush_config.flow) / 100;
    if (dab_flow_a < 1 && brush_config.flow > 0) dab_flow_a = 1;

    uint32_t max_stroke_a = (255 * brush_config.opacity) / 100;
    if (max_stroke_a < 1 && brush_config.opacity > 0) max_stroke_a = 1;

    int node_x[256];
    for (int y = min_y; y <= max_y; y++) {
        int nodes = 0;
        int j = poly_count - 1;
        for (int i = 0; i < poly_count; i++) {
            if ((poly_y[i] <= y && poly_y[j] > y) || (poly_y[j] <= y && poly_y[i] > y)) {
                if (nodes < 255) {
                    int dy = poly_y[j] - poly_y[i];
                    if (dy != 0) {
                        node_x[nodes++] = poly_x[i] + (y - poly_y[i]) * (poly_x[j] - poly_x[i]) / dy;
                    }
                }
            }
            j = i;
        }
        for (int i = 0; i < nodes - 1; i++) {
            for (int k = i + 1; k < nodes; k++) {
                if (node_x[i] > node_x[k]) {
                    int tmp = node_x[i]; node_x[i] = node_x[k]; node_x[k] = tmp;
                }
            }
        }
        for (int i = 0; i < nodes; i += 2) {
            if (i + 1 >= nodes) break;
            int x_start = node_x[i] < 0 ? 0 : node_x[i];
            int x_end = node_x[i + 1] >= width ? (width - 1) : node_x[i + 1];
            for (int x = x_start; x <= x_end; x++) {
                if (is_pixel_clipped(x, y)) continue;
                uint32_t a = DIV255(dab_flow_a * max_stroke_a);
                if (brush_config.tex_mode > 0 || (g_texture.pixels && g_texture.width > 0)) {
                    int eff_tex_scale = brush_config.tex_scale;
                    if (brush_config.tex_scale_with_size && brush_config.size > 0) {
                        eff_tex_scale = (brush_config.tex_scale * brush_config.size) / 16;
                        if (eff_tex_scale < 1) eff_tex_scale = 1;
                    }
                    uint32_t tex_a = w_sample_texture(brush_config.tex_mode, x, y, brush_config.tex_angle, eff_tex_scale, brush_config.tex_contrast, a);
                    int g = brush_config.grain;
                    if (g <= 0) g = 100;
                    if (g > 100) g = 100;
                    a = (a * (100 - g) + tex_a * g) / 100;
                } else if (brush_config.grain > 0) {
                    if ((next_random() % 100) < (uint32_t)brush_config.grain) continue;
                }
                if (a == 0) continue;

                int idx = y * width + x;
                uint32_t dst_p = pixels[idx];
                uint32_t orig_a = (dst_p >> 24) & 0xFF;
                if (is_alpha_locked && orig_a == 0) continue;

                if (is_eraser) {
                    if (!is_alpha_locked) {
                        if (!brush_config.buildup && stroke_tag && stroke_mask && stroke_orig) {
                            if (stroke_tag[idx] != stroke_generation) {
                                stroke_tag[idx] = stroke_generation;
                                stroke_orig[idx] = dst_p;
                                stroke_mask[idx] = 0;
                                stroke_subpixel_mask[idx] = 0;
                            }
                            uint32_t cur_m = stroke_mask[idx];
                            uint32_t new_m = cur_m + DIV255(a * (255 - cur_m));
                            if (new_m > 255) new_m = 255;
                            stroke_mask[idx] = (uint8_t)new_m;
                            uint32_t eff_erase_a = DIV255(new_m * max_stroke_a);
                            uint32_t init_da = (stroke_orig[idx] >> 24) & 0xFF;
                            uint32_t na = (eff_erase_a >= init_da) ? 0 : (init_da - eff_erase_a);
                            pixels[idx] = (na == 0) ? 0 : ((na << 24) | (stroke_orig[idx] & 0x00FFFFFF));
                        } else {
                            uint32_t da = orig_a;
                            uint32_t na = (a >= da) ? 0 : (da - a);
                            pixels[idx] = (na == 0) ? 0 : ((na << 24) | (dst_p & 0x00FFFFFF));
                        }
                    }
                } else {
                    if (!brush_config.buildup && stroke_tag && stroke_mask && stroke_orig) {
                        if (stroke_tag[idx] != stroke_generation) {
                            stroke_tag[idx] = stroke_generation;
                            stroke_orig[idx] = dst_p;
                            stroke_mask[idx] = 0;
                            stroke_subpixel_mask[idx] = 0;
                        }
                        uint32_t cur_m = stroke_mask[idx];
                        uint32_t new_m = cur_m + DIV255(a * (255 - cur_m));
                        if (new_m > 255) new_m = 255;
                        stroke_mask[idx] = (uint8_t)new_m;
                        uint32_t eff_a = DIV255(new_m * max_stroke_a);
                        uint32_t res = w_blend_fast(fill_color, stroke_orig[idx], eff_a, 255);
                        pixels[idx] = is_alpha_locked ? ((res & 0x00FFFFFF) | (orig_a << 24)) : res;
                    } else {
                        uint32_t res = w_blend_fast(fill_color, dst_p, a, max_stroke_a);
                        pixels[idx] = is_alpha_locked ? ((res & 0x00FFFFFF) | (orig_a << 24)) : res;
                    }
                }
            }
        }
    }
}

static int32_t last_trajectory_angle = 0;

/**
 * Renders a single parametric dab at (cx, cy) onto active layer pixels.
 * Samples shape texture alpha channel for arbitrary tip geometry.
 */
/* Horizontal span of a rotated circular tip. Along a row the sample position is
 * linear in dx, so the ellipse reach (u^2 + (v*rs)^2 <= reach^2) becomes a
 * quadratic in dx and its two roots bound the span with one square root.
 * Keeping this out of line leaves the row loop of the unrotated tips byte for
 * byte unchanged. */
static void w_rot_row_span(float row_u, float row_v, float cos_f, float sin_f,
        float roundness_scale, float reach, float cx, int *out_min, int *out_max) {
    float rs = roundness_scale;
    float qa = cos_f * cos_f + sin_f * sin_f * rs * rs;
    float qb = cos_f * row_u - sin_f * rs * rs * row_v;
    float qc = row_u * row_u + row_v * row_v * rs * rs - reach * reach;
    float disc = qb * qb - qa * qc;
    if (disc < 0.0f) { *out_min = 1; *out_max = 0; return; }
    float root = __builtin_sqrtf(disc);
    float half = root / qa;
    float mid = -qb / qa;
    *out_min = (int)__builtin_floorf(cx + mid - half) - 2;
    *out_max = (int)__builtin_ceilf(cx + mid + half) + 2;
}

/* Span of a rotated square tip on one row. The tip is |u| <= reach and
 * |v*rs| <= reach, and both coordinates are linear in dx, so the span is the
 * intersection of two one-sided clamps: no square root and no per-pixel work.
 * The incoming bounds are used as the outer interval and narrowed in place. */
static void w_rot_square_row_span(float row_u, float row_v, float cos_f, float sin_f,
        float roundness_scale, float reach, float cx, int *out_min, int *out_max) {
    float lo = (float)*out_min - cx;
    float hi = (float)*out_max - cx;
    if (cos_f > 1e-6f || cos_f < -1e-6f) {
        float d0 = (-reach - row_u) / cos_f;
        float d1 = (reach - row_u) / cos_f;
        if (d0 > d1) { float t = d0; d0 = d1; d1 = t; }
        if (d0 > lo) lo = d0;
        if (d1 < hi) hi = d1;
    } else if (__builtin_fabsf(row_u) > reach) {
        *out_min = 1; *out_max = 0; return;
    }
    float b = -sin_f * roundness_scale;
    float base = row_v * roundness_scale;
    if (b > 1e-6f || b < -1e-6f) {
        float d0 = (-reach - base) / b;
        float d1 = (reach - base) / b;
        if (d0 > d1) { float t = d0; d0 = d1; d1 = t; }
        if (d0 > lo) lo = d0;
        if (d1 < hi) hi = d1;
    } else if (__builtin_fabsf(base) > reach) {
        *out_min = 1; *out_max = 0; return;
    }
    if (lo > hi) { *out_min = 1; *out_max = 0; return; }
    *out_min = (int)__builtin_floorf(cx + lo) - 2;
    *out_max = (int)__builtin_ceilf(cx + hi) + 2;
}

static void render_parametric_dab(uint32_t *pix, int w, int h, float cx, float cy, uint32_t color, int eraser, int move_dx, int move_dy, float dab_r, int dab_angle, int dab_flow_pct, int cur_d) {
    int is_alpha_locked = (active_layer >= 0 && active_layer < layer_count && layers[active_layer].alpha_lock);
    float rf = dab_r > 0 ? dab_r : (float)brush_config.size;
    if (rf < 0.05f) rf = 0.05f;
    int r = (int)__builtin_ceilf(rf);
    realism_dab_radius = rf;
    int roundness = brush_config.roundness > 0 ? brush_config.roundness : 100;
    if (realism_enabled) roundness = (int)realism_clamp(roundness * realism_sample.aspect, 1, 100);
    float roundness_scale = (roundness == 100) ? 1.0f : (100.0f / (float)roundness);
    int inner_r = (r * brush_config.hardness) / 100;
    float inner_rf = rf * brush_config.hardness * 0.01f;
    float r_sq = rf * rf;
    float inner_r_sq = inner_rf * inner_rf;
    float inv_r_sq_1023 = r_sq > 0.0f ? 1023.0f / r_sq : 1023.0f;
    /* Grain gate as a threshold compare: avoids a modulo per painted pixel. */
    uint32_t grain_threshold =
        brush_config.grain > 0 ? (uint32_t)((uint64_t)brush_config.grain * 42949673u) : 0;
    int bound_r = (r * 142) / 100 + 2;

    int sin_val = 0, cos_val = 1024;
    int eff_angle = dab_angle;
    if (brush_config.auto_rotate) {
        eff_angle = (eff_angle + last_trajectory_angle + 360) % 360;
    }
    int is_unrotated = (eff_angle == 0);
    float sin_f = 0.0f, cos_f = 1.0f;
    if (!is_unrotated) {
        w_sincos_deg(eff_angle, &sin_val, &cos_val);
        sin_f = (float)sin_val / 1024.0f;
        cos_f = (float)cos_val / 1024.0f;
    }

    int min_x = (int)__builtin_floorf(cx - (float)bound_r);
    int max_x = (int)__builtin_ceilf(cx + (float)bound_r);
    int min_y = (int)__builtin_floorf(cy - (float)bound_r);
    int max_y = (int)__builtin_ceilf(cy + (float)bound_r);

    if (min_x < 0) min_x = 0;
    if (min_x >= w) return;
    if (max_x < 0) return;
    if (max_x >= w) max_x = w - 1;

    if (min_y < 0) min_y = 0;
    if (min_y >= h) return;
    if (max_y < 0) return;
    if (max_y >= h) max_y = h - 1;

    if (min_x > max_x || min_y > max_y) return;

    dab_source_t source = { pix, 0, 0, w };
    if (!eraser && (brush_config.type == W_MODE_SMUDGE || brush_config.type == W_MODE_BLEND || brush_config.smudge_strength > 0)) {
        int pad_x = move_dx < 0 ? -move_dx : move_dx;
        int pad_y = move_dy < 0 ? -move_dy : move_dy;
        int blur_step = r > 6 ? r / 4 : 1;
        if (pad_x < blur_step) pad_x = blur_step;
        if (pad_y < blur_step) pad_y = blur_step;
        int sx0 = min_x - pad_x, sy0 = min_y - pad_y;
        int sx1 = max_x + pad_x, sy1 = max_y + pad_y;
        if (sx0 < 0) sx0 = 0;
        if (sy0 < 0) sy0 = 0;
        if (sx1 >= w) sx1 = w - 1;
        if (sy1 >= h) sy1 = h - 1;
        int sw = sx1 - sx0 + 1, sh = sy1 - sy0 + 1;
        uint32_t required = (uint32_t)sw * (uint32_t)sh;
        if (required > dab_source_capacity) {
            uint32_t capacity = dab_source_capacity ? dab_source_capacity : 1024;
            while (capacity < required) capacity *= 2;
            uint32_t *buffer = (uint32_t*)canvas_alloc(capacity * sizeof(uint32_t));
            if (!buffer) return;
            dab_source_pixels = buffer;
            dab_source_capacity = capacity;
        }
        for (int sy = 0; sy < sh; ++sy) {
            for (int sx = 0; sx < sw; ++sx) {
                dab_source_pixels[sy * sw + sx] = pix[(sy0 + sy) * w + sx0 + sx];
            }
        }
        source = (dab_source_t){ dab_source_pixels, sx0, sy0, sw };
    }

    int eff_flow = (brush_config.flow * dab_flow_pct) / 100;
    uint32_t dab_flow_a = (255 * eff_flow) / 100;
    if (dab_flow_a < 1 && eff_flow > 0) dab_flow_a = 1;

    if ((brush_config.water > 0 || brush_config.impasto > 0 || brush_config.bleed > 0) && (!g_water_map || paint_physics_cap < (uint32_t)(w * h))) {
        ensure_paint_physics_buffers((uint32_t)(w * h));
    }

    uint32_t max_stroke_a = (255 * brush_config.opacity) / 100;
    if (max_stroke_a < 1 && brush_config.opacity > 0) max_stroke_a = 1;

    int shape_id = brush_config.shape;
    if (shape_id < 0 || shape_id >= layer_count || !layers[shape_id].in_use) {
        shape_id = 0;
    }
    layer_t *stex = &layers[shape_id];
    int is_builtin_circle = (shape_id == 0);
    int is_builtin_square = (shape_id == 1);
    int has_dual = (brush_config.dual_shape >= 0 && brush_config.dual_shape < layer_count && layers[brush_config.dual_shape].in_use);
    layer_t *dtex = has_dual ? &layers[brush_config.dual_shape] : 0;
    int dual_r = has_dual ? ((r * brush_config.dual_size) / 100) : 1;
    if (dual_r < 1) dual_r = 1;

    int has_tex = (brush_config.tex_mode > 0 || (g_texture.pixels && g_texture.width > 0));

    update_hardness_lut(brush_config.hardness);
    /* The four-sample coverage mask is only worth its cost for the analytic
     * circle/square tips. A textured tip already carries its own antialiased
     * alpha; supersampling it four times per pixel cost ~5x more per dab for no
     * visible gain. Bilinear tip sampling is used for those tips instead. */
    int area_tip = brush_config.subpixel && (shape_id == 0 || shape_id == 1);
    /* Hoist the two tip-map divisions out of the per-pixel loop. */
    float tex_scale_x = 0.0f, tex_scale_y = 0.0f;
    if (!is_builtin_circle && !is_builtin_square && stex->pixels && stex->width > 1 && stex->height > 1) {
        tex_scale_x = (float)(stex->width - 1) / (2.0f * rf);
        tex_scale_y = (float)(stex->height - 1) / (2.0f * rf);
    }

    /* The axis-aligned square tip reaches only rf on each axis, so the padded
     * bounding box wastes more than half of its scanned pixels in the corners.
     * The tip is constant for the whole dab, so the trimmed span is resolved
     * once here and the row loop keeps its original shape.
     *
     * Textured tips have the same axis-aligned reach and are trimmed too, but
     * only under clang: its inliner keeps the circle path at full speed with
     * the extra setup, while GCC dedicates the saved registers to the circle
     * falloff and loses more there than the textured tip gains. */
    int trim_span = is_builtin_square;
#if defined(__clang__)
    trim_span = !is_builtin_circle;
#endif
    int span_min_x = min_x, span_max_x = max_x;
    if (is_unrotated && trim_span) {
        span_min_x = (int)(cx - (rf + 1.0f)) - 2;
        span_max_x = (int)(cx + (rf + 1.0f)) + 2;
        if (span_min_x < min_x) span_min_x = min_x;
        if (span_max_x > max_x) span_max_x = max_x;
        int y_lo = (int)__builtin_floorf(cy - (rf / roundness_scale + 1.0f));
        int y_hi = (int)__builtin_ceilf(cy + (rf / roundness_scale + 1.0f));
        if (y_lo > min_y) min_y = y_lo;
        if (y_hi < max_y) max_y = y_hi;
    }

    for (int y = min_y; y <= max_y; y++) {
        float dy = (float)y - cy;
        float row_u = dy * sin_f;
        float row_v = dy * cos_f;
        int row_idx = y * w;

        int row_min_x = span_min_x;
        int row_max_x = span_max_x;

        float v_scaled = dy * roundness_scale;
        float v_scaled_sq = v_scaled * v_scaled;

        if (is_unrotated && !area_tip) {
            if (is_builtin_circle && v_scaled_sq > r_sq + (brush_config.subpixel ? (2.0f * rf + 1.0f) : 0.0f)) continue;
            else if (!is_builtin_circle && (dy < -rf || dy > rf)) continue;
        }
        /* Trim the bounding box to the tip's own reach. A pixel can only be
         * touched when its nearest point is within the tip radius (plus the
         * half-pixel sample pad), so the corners of the box are dead work: for
         * a 22 px tip that is more than half of the scanned pixels. The
         * per-pixel culls below still decide inclusion, so this range only has
         * to be a superset of the painted pixels. */
        if (is_unrotated && is_builtin_circle) {
            float reach = rf + 1.0f;
            float reach_sq = reach * reach;
            if (v_scaled_sq > reach_sq) continue;
            float half = __builtin_sqrtf(reach_sq - v_scaled_sq);
            int rx_min = (int)__builtin_floorf(cx - half) - 1;
            int rx_max = (int)__builtin_ceilf(cx + half) + 1;
            if (rx_min > row_min_x) row_min_x = rx_min;
            if (rx_max < row_max_x) row_max_x = rx_max;
        }
#if defined(__clang__)
        /* GCC keeps this row loop sensitive to any extra call edge and loses
         * about 5% on the unrotated tips, so it keeps the plain scan. */
        if (!is_unrotated && (is_builtin_circle || is_builtin_square)) {
            int rmin = row_min_x, rmax = row_max_x;
            if (is_builtin_square)
                w_rot_square_row_span(row_u, row_v, cos_f, sin_f, roundness_scale,
                                      rf + 1.0f, cx, &rmin, &rmax);
            else
                w_rot_row_span(row_u, row_v, cos_f, sin_f, roundness_scale,
                               rf + 1.0f, cx, &rmin, &rmax);
            if (rmin > row_min_x) row_min_x = rmin;
            if (rmax < row_max_x) row_max_x = rmax;
        }
#endif

        for (int x = row_min_x; x <= row_max_x; x++) {
            if (is_pixel_clipped(x, y)) continue;
            float dx = (float)x - cx;

            float u, v, dist_sq;
            if (is_unrotated) {
                u = dx;
                v = dy;
                dist_sq = dx * dx + v_scaled_sq;
            } else {
                u = dx * cos_f + row_u;
                v = -dx * sin_f + row_v;
                v_scaled = v * roundness_scale;
                float abs_u = u < 0.0f ? -u : u;
                if (!area_tip && abs_u > rf + 1.0f) continue;
                float abs_v = v_scaled < 0.0f ? -v_scaled : v_scaled;
                if (!area_tip && abs_v > rf + 1.0f) continue;
                dist_sq = u * u + v_scaled * v_scaled;
            }

            if (!area_tip && is_builtin_circle) {
                if (dist_sq > r_sq + (brush_config.subpixel ? (2.0f * rf + 1.0f) : 0.0f)) continue;
            } else if (!area_tip) {
                float abs_u = u < 0.0f ? -u : u;
                float abs_v = v_scaled < 0.0f ? -v_scaled : v_scaled;
                if (abs_u > rf || abs_v > rf) continue;
            }

            int solid_area=0;
            if (area_tip && is_builtin_circle) {
                // Classify the whole pixel before resolving its four samples.
                // Only boundary pixels need ellipse area integration; pixels
                // wholly inside the solid core are uniform and skip the samples.
                float pad=0.5f*(__builtin_fabsf(cos_f)+__builtin_fabsf(sin_f));
                float au=__builtin_fabsf(u), av=__builtin_fabsf(v_scaled);
                float min_u=au>pad ? au-pad : 0;
                float min_v=av>pad*roundness_scale ? av-pad*roundness_scale : 0;
                if (min_u*min_u+min_v*min_v>r_sq) continue;
                float max_u=au+pad, max_v=av+pad*roundness_scale;
                float max_sq=max_u*max_u+max_v*max_v;
                float solid_sq=(brush_config.hardness>=100 ? r_sq : inner_r_sq);
                solid_area = max_sq <= solid_sq;
            } else if (area_tip && is_builtin_square) {
                // A square pixel that lies wholly inside the tip has all four
                // coverage samples at 255, and the tip edge stays axis aligned
                // after rotation, so the per-axis test is exact.
                float pad=0.5f*(__builtin_fabsf(cos_f)+__builtin_fabsf(sin_f));
                float max_u=__builtin_fabsf(u)+pad;
                float max_v=__builtin_fabsf(v_scaled)+pad*roundness_scale;
                solid_area = max_u<=rf && max_v<=rf;
            }
            uint32_t shape_a = 255;
            uint8_t subpixel_shape[4] = {255,255,255,255};
            if (!area_tip && !is_builtin_circle && !is_builtin_square) {
                if (stex->pixels && stex->width > 0 && stex->height > 0) {
                    if (brush_config.subpixel && stex->width > 1 && stex->height > 1 && r > 0) {
                        float fx = (u + rf) * tex_scale_x;
                        float fy = (v_scaled + rf) * tex_scale_y;
                        /* The cull above keeps u,v inside the tip, so both
                         * coordinates are non-negative and truncation floors. */
                        int x0 = (int)fx;
                        int y0 = (int)fy;
                        int x1 = x0 + 1;
                        int y1 = y0 + 1;
                        float wx = fx - (float)x0;
                        float wy = fy - (float)y0;
                        if (x0 >= 0 && x1 < stex->width && y0 >= 0 && y1 < stex->height) {
                            uint32_t a00 = (stex->pixels[y0 * stex->width + x0] >> 24) & 0xFF;
                            uint32_t a10 = (stex->pixels[y0 * stex->width + x1] >> 24) & 0xFF;
                            uint32_t a01 = (stex->pixels[y1 * stex->width + x0] >> 24) & 0xFF;
                            uint32_t a11 = (stex->pixels[y1 * stex->width + x1] >> 24) & 0xFF;
                            float a_top = (float)a00 * (1.0f - wx) + (float)a10 * wx;
                            float a_bot = (float)a01 * (1.0f - wx) + (float)a11 * wx;
                            shape_a = (uint32_t)(a_top * (1.0f - wy) + a_bot * wy);
                        } else if (x0 >= 0 && x0 < stex->width && y0 >= 0 && y0 < stex->height) {
                            shape_a = (stex->pixels[y0 * stex->width + x0] >> 24) & 0xFF;
                        } else {
                            shape_a = 0;
                        }
                    } else {
                        int sx = (int)(((u + rf) * (float)(stex->width - 1)) / (2.0f * rf));
                        int sy = (int)(((v_scaled + rf) * (float)(stex->height - 1)) / (2.0f * rf));
                        if (sx >= 0 && sx < stex->width && sy >= 0 && sy < stex->height) {
                            uint32_t sp = stex->pixels[sy * stex->width + sx];
                            shape_a = (sp >> 24) & 0xFF;
                        } else {
                            shape_a = 0;
                        }
                    }
                }
            }
            /* Supersample the tip at twice the canvas resolution. Resolve
               tiny custom tips within each sample so their detail survives. */
            if (area_tip && !solid_area) {
                uint32_t total=0;
                int soft_rim_center = is_builtin_circle && brush_config.hardness < 100 &&
                    rf * (float)(100 - brush_config.hardness) >= 100.0f;
                if (soft_rim_center) {
                    /* Wide soft rim: the falloff spans more than a pixel, so the
                       centre sample matches the 4-sample average and its edge
                       contribution is already ~0 there. */
                    int lut_idx=(int)(dist_sq*inv_r_sq_1023);
                    if (lut_idx<0) lut_idx=0;
                    if (lut_idx>1023) lut_idx=1023;
                    shape_a=(uint32_t)g_hardness_lut[lut_idx];
                } else
                for (int cell=0; cell<4; ++cell) {
                    float ox=dx+((cell&1) ? 0.25f : -0.25f);
                    float oy=dy+((cell&2) ? 0.25f : -0.25f);
                    float sum=0;
                    if (is_builtin_circle && brush_config.hardness==100) {
                        float maxu=__builtin_fabsf(ox*cos_f+oy*sin_f)+0.25f*(__builtin_fabsf(cos_f)+__builtin_fabsf(sin_f));
                        float maxv=(__builtin_fabsf(-ox*sin_f+oy*cos_f)+0.25f*(__builtin_fabsf(cos_f)+__builtin_fabsf(sin_f)))*roundness_scale;
                        if (maxu*maxu+maxv*maxv<=r_sq) sum=255;
                        else if (rf>=4 && roundness_scale==1)
                            sum=w_tip_circle_sample(ox,oy,rf)*255;
                        else sum=w_tip_ellipse_coverage(ox*2,oy*2,rf*2,rf*2/roundness_scale,cos_f,sin_f)*255;
                    } else {
                        int grid=rf<4 ? 4 : 1;
                        for (int sy=0; sy<grid; ++sy) for (int sx=0; sx<grid; ++sx) {
                            float px=ox+(sx+0.5f)*0.5f/grid-0.25f;
                            float py=oy+(sy+0.5f)*0.5f/grid-0.25f;
                            float su=px*cos_f+py*sin_f;
                            float sv=(-px*sin_f+py*cos_f)*roundness_scale;
                            float sample=255;
                            if (is_builtin_circle) {
                                float sd=su*su+sv*sv;
                                if (sd>r_sq) continue;
                                if (brush_config.hardness<100 && sd>inner_r_sq) {
                                    int index=(int)(sd*1023/r_sq);
                                    if (index>1023) index=1023;
                                    sample=g_hardness_lut[index];
                                }
                            } else {
                                if (su < -rf || su > rf || sv < -rf || sv > rf) continue;
                                if (!is_builtin_square && stex->pixels && stex->width>0 && stex->height>0) {
                                    int tx=(int)((su+rf)*(stex->width-1)/(2*rf));
                                    int ty=(int)((sv+rf)*(stex->height-1)/(2*rf));
                                    sample=stex->pixels[ty*stex->width+tx]>>24;
                                }
                            }
                            sum+=sample;
                        }
                        sum/=grid*grid;
                    }
                    subpixel_shape[cell]=(uint8_t)(sum+0.5f);
                    total+=subpixel_shape[cell];
                }
                if (!soft_rim_center) shape_a=(total+2)/4;
            }
            if (shape_a == 0) continue;

            // Dual brush
            if (has_dual && dtex && dtex->pixels && dtex->width > 0 && dtex->height > 0) {
                float drf = (float)dual_r;
                int dsx = (int)(((u + drf) * (float)(dtex->width - 1)) / (2.0f * drf));
                int dsy = (int)(((v_scaled + drf) * (float)(dtex->height - 1)) / (2.0f * drf));
                uint32_t dual_a = 0;
                if (dsx >= 0 && dsx < dtex->width && dsy >= 0 && dsy < dtex->height) {
                    dual_a = (dtex->pixels[dsy * dtex->width + dsx] >> 24) & 0xFF;
                }
                shape_a = DIV255(shape_a * dual_a);
                if (shape_a == 0) continue;
            }

            if (!area_tip && brush_config.subpixel && is_builtin_circle) {
                float dist = __builtin_sqrtf(dist_sq);
                if (dist > rf) {
                    if (dist < rf + 1.0f) {
                        float coverage = rf + 1.0f - dist;
                        shape_a = DIV255(shape_a * (uint32_t)(coverage * 255.0f));
                        if (shape_a == 0) continue;
                    } else {
                        continue;
                    }
                } else if (dist >= rf - 1.0f) {
                    float coverage = rf - dist;
                    uint32_t factor = (uint32_t)(128.0f + 127.0f * coverage);
                    shape_a = DIV255(shape_a * factor);
                    if (shape_a == 0) continue;
                }
            }

            // With a paper texture, grain is its strength (below), not fresh random holes per dab.
            if (brush_config.grain > 0 && !has_tex) {
                if (next_random() < grain_threshold) continue;
            }

            // Hardness / Softness falloff & Flow alpha calculation via LUT
            uint32_t a = DIV255(dab_flow_a * shape_a);
            if (!area_tip && brush_config.hardness < 100 && r > 0 && is_builtin_circle) {
                if (dist_sq > inner_r_sq) {
                    int lut_idx = (int)((dist_sq * 1023.0f) / (r_sq > 0.0f ? r_sq : 1.0f));
                    if (lut_idx > 1023) lut_idx = 1023;
                    uint32_t hard_factor = g_hardness_lut[lut_idx];
                    a = DIV255(a * hard_factor);
                }
            }

            if (has_tex) {
                int eff_tex_scale = brush_config.tex_scale;
                if (brush_config.tex_scale_with_size) {
                    eff_tex_scale = (brush_config.tex_scale * r) / 16;
                    if (eff_tex_scale < 1) eff_tex_scale = 1;
                }
                uint32_t tex_a = w_sample_texture(brush_config.tex_mode, x, y, brush_config.tex_angle, eff_tex_scale, brush_config.tex_contrast, a);
                int g = brush_config.grain;
                if (g <= 0) g = 100;
                if (g > 100) g = 100;
                a = (a * (100 - g) + tex_a * g) / 100;
            }

#ifdef ESENHO_NATIVE_MATERIALS
            if (esenho_surface && !eraser) a = (uint32_t)(a * surface_contact(x, y) + 0.5f);
#endif
            if (realism_coverage_enabled) {
                float moisture = brush_config.water*.01f + brush_config.wetness*.005f;
                if (g_water_map && paint_physics_cap >= (uint32_t)(w*h)) moisture += g_water_map[row_idx+x]/255.0f;
                a = (uint32_t)(a * realism_coverage(u/rf, v_scaled/rf, dx/rf, dy/rf, (float)x, (float)y, moisture));
            }
            if (realism_params[19] && (brush_config.buildup || brush_config.type == W_MODE_BLEND || brush_config.type == W_MODE_SMUDGE)) {
                a = (uint32_t)(a * realism_sample.opacity);
            }

            // Fringe / Coffee Ring Edge Darkening
            if (brush_config.fringe > 0 && r > 1 && !is_builtin_square) {
                int norm_dist_sq = (dist_sq * 1024) / (r_sq > 0 ? r_sq : 1);
                if (norm_dist_sq > 380 && norm_dist_sq <= 1000) {
                    int fringe_t = norm_dist_sq - 380;
                    int boost = (fringe_t * brush_config.fringe) / 320;
                    int new_a = (int)a + (int)DIV255(a * boost);
                    a = (new_a > 255) ? 255 : (uint32_t)new_a;
                }
            }

            // Granulation (pigment settling into micro-valleys)
            if (brush_config.granulation > 0) {
                int eff_gran_scale = 100;
                if (brush_config.tex_scale_with_size) {
                    eff_gran_scale = (100 * r) / 16;
                    if (eff_gran_scale < 1) eff_gran_scale = 1;
                }
                uint32_t grain_h = w_sample_texture(1 /* paper */, x, y, 0, eff_gran_scale, 100, 128);
                int gran_factor = 256 + ((128 - (int)grain_h) * brush_config.granulation) / 50;
                if (gran_factor < 20) gran_factor = 20;
                if (gran_factor > 512) gran_factor = 512;
                a = (a * gran_factor) >> 8;
                if (a > 255) a = 255;
            }

            if (a == 0) continue;

            int idx = row_idx + x;
            uint32_t dst_p = pix[idx];
            uint32_t orig_a = (dst_p >> 24) & 0xFF;
            if (is_alpha_locked && orig_a == 0) continue;

            if (eraser) {
                if (!is_alpha_locked) {
                    if (!brush_config.buildup && stroke_tag && stroke_mask && stroke_orig) {
                        if (stroke_tag[idx] != stroke_generation) {
                            stroke_tag[idx] = stroke_generation;
                            stroke_orig[idx] = dst_p;
                            stroke_mask[idx] = 0;
                            stroke_subpixel_mask[idx] = 0;
                        }
                        uint32_t cur_m = stroke_mask[idx];
                        uint32_t limit = realism_params[19] ? (uint32_t)(realism_sample.opacity*255) : 255;
                        uint32_t new_m = area_tip && !has_dual
                            ? accumulate_subpixel_coverage(idx,a,shape_a,subpixel_shape,limit)
                            : cur_m + (limit > cur_m ? DIV255(a * (limit - cur_m)) : 0);
                        if (new_m > 255) new_m = 255;
                        stroke_mask[idx] = (uint8_t)new_m;
                        uint32_t eff_erase_a = DIV255(new_m * max_stroke_a);
                        uint32_t init_da = (stroke_orig[idx] >> 24) & 0xFF;
                        uint32_t na = (eff_erase_a >= init_da) ? 0 : (init_da - eff_erase_a);
                        pix[idx] = (na == 0) ? 0 : ((na << 24) | (stroke_orig[idx] & 0x00FFFFFF));
                    } else {
                        uint32_t eff_erase_a = DIV255(a * max_stroke_a);
                        uint32_t da = orig_a;
                        uint32_t na = (eff_erase_a >= da) ? 0 : (da - eff_erase_a);
                        pix[idx] = (na == 0) ? 0 : ((na << 24) | (dst_p & 0x00FFFFFF));
                    }
                }
            } else if (brush_config.type == W_MODE_SMUDGE) {
                if (move_dx == 0 && move_dy == 0) continue;
                int sx = x - move_dx;
                int sy = y - move_dy;
                uint32_t src_p = 0;
                if (sx >= 0 && sx < w && sy >= 0 && sy < h) {
                    src_p = dab_source_at(&source, sx, sy);
                }
                uint32_t src_a = (src_p >> 24) & 0xFF;
                if (src_a == 0 && orig_a == 0) continue;

                int strength = (brush_config.smudge_strength > 0) ? brush_config.smudge_strength : 70;
                uint32_t eff_a = DIV255(a * max_stroke_a);
                int eff_t = DIV255(strength * eff_a);
                if (eff_t <= 0) continue;
                if (eff_t > 100) eff_t = 100;

                uint32_t res = mix_color(src_p, dst_p, eff_t);
                pix[idx] = is_alpha_locked ? ((res & 0x00FFFFFF) | (orig_a << 24)) : res;
            } else if (brush_config.type == W_MODE_BLEND) {
                int step = (r > 6) ? (r / 4) : 1;
                uint32_t c0 = dst_p;
                uint32_t c1 = (x - step >= 0) ? dab_source_at(&source, x - step, y) : c0;
                uint32_t c2 = (x + step < w) ? dab_source_at(&source, x + step, y) : c0;
                uint32_t c3 = (y - step >= 0) ? dab_source_at(&source, x, y - step) : c0;
                uint32_t c4 = (y + step < h) ? dab_source_at(&source, x, y + step) : c0;

                uint32_t sum_r = 0, sum_g = 0, sum_b = 0, sum_a = 0, count = 0;
                uint32_t samples[5] = { c0, c1, c2, c3, c4 };
                for (int s = 0; s < 5; s++) {
                    uint32_t p = samples[s];
                    uint32_t pa = (p >> 24) & 0xFF;
                    if (pa > 0) {
                        sum_r += (p & 0xFF);
                        sum_g += ((p >> 8) & 0xFF);
                        sum_b += ((p >> 16) & 0xFF);
                        sum_a += pa;
                        count++;
                    }
                }

                uint32_t local_c;
                if (count > 0) {
                    local_c = ((sum_a / count) << 24) |
                              ((sum_b / count) << 16) |
                              ((sum_g / count) << 8)  |
                              (sum_r / count);
                } else {
                    local_c = color;
                }

                // If smudge_strength > 0, pull pixels from trailing stroke vector
                if (brush_config.smudge_strength > 0 && (move_dx != 0 || move_dy != 0)) {
                    int sx = x - move_dx;
                    int sy = y - move_dy;
                    if (sx >= 0 && sx < w && sy >= 0 && sy < h) {
                        uint32_t src_p = dab_source_at(&source, sx, sy);
                        if (((src_p >> 24) & 0xFF) > 0) {
                            local_c = mix_color(src_p, local_c, brush_config.smudge_strength);
                        }
                    }
                }

                uint32_t target_c;
                if ((dst_p >> 24) == 0 && count == 0) {
                    if (brush_config.depletion > 0) {
                        int dep_pct = (cur_d * brush_config.depletion) / 500;
                        if (dep_pct > 100) dep_pct = 100;
                        int fresh_rate = ((100 - brush_config.wetness) * (100 - dep_pct)) / 100;
                        if (fresh_rate <= 0) continue;
                    }
                    target_c = color;
                } else {
                    int brush_rate = 100 - brush_config.wetness;
                    if (brush_config.depletion > 0) {
                        int dep_pct = (cur_d * brush_config.depletion) / 500;
                        if (dep_pct > 100) dep_pct = 100;
                        brush_rate = (brush_rate * (100 - dep_pct)) / 100;
                    }
                    if (brush_rate < 0) brush_rate = 0;
                    if (brush_rate > 100) brush_rate = 100;
                    target_c = mix_color(color, local_c, brush_rate);
                    if ((color >> 24) != 0 || (local_c >> 24) != 0) {
                        uint32_t col_a = (color >> 24) & 0xFF;
                        uint32_t loc_a = (local_c >> 24) & 0xFF;
                        uint32_t max_a = col_a > loc_a ? col_a : loc_a;
                        if (max_a > 0) {
                            target_c = (max_a << 24) | (target_c & 0x00FFFFFF);
                        }
                    }
                }

                if (!brush_config.buildup && stroke_tag && stroke_mask && stroke_orig) {
                    if (stroke_tag[idx] != stroke_generation) {
                        stroke_tag[idx] = stroke_generation;
                        stroke_orig[idx] = dst_p;
                        stroke_mask[idx] = 0;
                        stroke_subpixel_mask[idx] = 0;
                    }
                    uint32_t cur_m = stroke_mask[idx];
                    uint32_t limit = realism_params[19] ? (uint32_t)(realism_sample.opacity*255) : 255;
                    uint32_t new_m = cur_m + (limit > cur_m ? DIV255(a * (limit - cur_m)) : 0);
                    if (new_m > 255) new_m = 255;
                    stroke_mask[idx] = (uint8_t)new_m;
                    uint32_t eff_stroke_a = DIV255(new_m * max_stroke_a);
                    uint32_t res = w_blend_fast(target_c, stroke_orig[idx], eff_stroke_a, 255);
                    pix[idx] = is_alpha_locked ? ((res & 0x00FFFFFF) | (orig_a << 24)) : res;
                } else {
                    uint32_t eff_dab_a = DIV255(a * max_stroke_a);
                    uint32_t res = w_blend_fast(target_c, dst_p, eff_dab_a, 255);
                    pix[idx] = is_alpha_locked ? ((res & 0x00FFFFFF) | (orig_a << 24)) : res;
                }
            } else {
                uint32_t target_color = color;
                if (brush_config.smudge_strength > 0 && (move_dx != 0 || move_dy != 0)) {
                    int sx = x - move_dx;
                    int sy = y - move_dy;
                    uint32_t src_p = 0;
                    if (sx >= 0 && sx < w && sy >= 0 && sy < h) {
                        src_p = dab_source_at(&source, sx, sy);
                    }
                    uint32_t src_a = (src_p >> 24) & 0xFF;
                    if (src_a > 0) {
                        target_color = mix_color(src_p, target_color, brush_config.smudge_strength);
                    }
                }
                if (brush_config.bleed > 0 && g_water_map && g_water_map[idx] > 0 && orig_a > 0) {
                    int wet_blend = (brush_config.bleed * (int)g_water_map[idx]) / 255;
                    if (wet_blend > 80) wet_blend = 80;
                    target_color = mix_color(dst_p, target_color, wet_blend);
                }
                if (brush_config.dab_blend > 0) {
                    target_color = w_apply_dab_blend(brush_config.dab_blend, target_color, dst_p);
                }
                if (!brush_config.buildup && stroke_tag && stroke_mask && stroke_orig) {
                    if (stroke_tag[idx] != stroke_generation) {
                        stroke_tag[idx] = stroke_generation;
                        stroke_orig[idx] = dst_p;
                        stroke_mask[idx] = 0;
                        stroke_subpixel_mask[idx] = 0;
                    }
                    uint32_t cur_m = stroke_mask[idx];
                    uint32_t limit = realism_params[19] ? (uint32_t)(realism_sample.opacity*255) : 255;
                    uint32_t new_m = area_tip && !has_dual
                            ? accumulate_subpixel_coverage(idx,a,shape_a,subpixel_shape,limit)
                            : cur_m + (limit > cur_m ? DIV255(a * (limit - cur_m)) : 0);
                    if (new_m > 255) new_m = 255;
                    stroke_mask[idx] = (uint8_t)new_m;
                    uint32_t eff_stroke_a = DIV255(new_m * max_stroke_a);
                    uint32_t res = w_blend_fast(target_color, stroke_orig[idx], eff_stroke_a, 255);
                    pix[idx] = is_alpha_locked ? ((res & 0x00FFFFFF) | (orig_a << 24)) : res;
                } else {
                    uint32_t eff_dab_a = DIV255(a * max_stroke_a);
                    uint32_t res = w_blend_fast(target_color, dst_p, eff_dab_a, 255);
                    pix[idx] = is_alpha_locked ? ((res & 0x00FFFFFF) | (orig_a << 24)) : res;
                }

                // Watercolor water deposition
                if (brush_config.water > 0 && g_water_map) {
                    uint32_t added_w = (brush_config.water * a) / 255;
                    uint32_t cw = g_water_map[idx];
                    g_water_map[idx] = (cw + added_w > 255) ? 255 : (uint8_t)(cw + added_w);
                }

                // 3D Impasto paint relief and lighting
                if (brush_config.impasto > 0 && g_height_map) {
                    uint32_t added_h = (brush_config.impasto * a) / 255;
                    uint32_t ch = g_height_map[idx];
                    g_height_map[idx] = (ch + added_h > 255) ? 255 : (uint8_t)(ch + added_h);

                    int rel_x = x - cx;
                    int rel_y = y - cy;
                    int shade = (-rel_x - rel_y) * (brush_config.impasto) / (r > 0 ? (r * 2) : 1);
                    if (shade > 60) shade = 60;
                    if (shade < -60) shade = -60;
                    if (shade != 0) {
                        uint32_t cur = pix[idx];
                        int r_comp = (int)(cur & 0xFF) + shade;
                        int g_comp = (int)((cur >> 8) & 0xFF) + shade;
                        int b_comp = (int)((cur >> 16) & 0xFF) + shade;
                        if (r_comp < 0) r_comp = 0; if (r_comp > 255) r_comp = 255;
                        if (g_comp < 0) g_comp = 0; if (g_comp > 255) g_comp = 255;
                        if (b_comp < 0) b_comp = 0; if (b_comp > 255) b_comp = 255;
                        pix[idx] = (cur & 0xFF000000) | (b_comp << 16) | (g_comp << 8) | r_comp;
                    }
                }
            }
        }
    }
}

/* =========================================================================
 * Native Esenho Canvas API Exports
 * ========================================================================= */

static int surface_initialized = 0;

static void init_surface_if_needed(void) {
    if (!surface_initialized) {
        surface_initialized = 1;
        ensure_layer_capacity(64);
        init_builtin_shapes();
        out_pixels = (uint32_t*)canvas_alloc(doc_width * doc_height * sizeof(uint32_t));

        // Slot 3: Initial Canvas Document Layer
        layers[3].in_use = 1;
        layers[3].width = doc_width;
        layers[3].height = doc_height;
        layers[3].visible = 1;
        layers[3].opacity = 255;
        layers[3].x = 0; layers[3].y = 0;
        layers[3].pixels = (uint32_t*)canvas_alloc(doc_width * doc_height * sizeof(uint32_t));
        for (uint32_t i = 0; i < doc_width * doc_height; i++) layers[3].pixels[i] = 0x00000000;

        layer_count = 4;
        active_layer = 3;
        layer_order_add(3);
        ensure_stroke_buffers(doc_width * doc_height);
        force_composite();
    }
}

W_EXPORT void w_init(uint32_t width, uint32_t height) {
    if (width < 1 || height < 1) return;
    if (!surface_initialized) {
        doc_width = width;
        doc_height = height;
        init_surface_if_needed();
    } else {
        resize_surface(width, height);
    }
}

W_EXPORT void w_resize(uint32_t width, uint32_t height) {
    init_surface_if_needed();
    resize_surface(width, height);
}

W_EXPORT int32_t w_layer_create(int32_t width, int32_t height) {
    init_surface_if_needed();
    return layer_alloc_slot(width, height, 1);
}

static int selection_scratch_layer = -1;

W_EXPORT int32_t w_get_selection_scratch_layer(void) {
    init_surface_if_needed();
    int w = get_width();
    int h = get_height();
    if (selection_scratch_layer >= 0 && selection_scratch_layer < layer_count && layers[selection_scratch_layer].in_use) {
        if (layers[selection_scratch_layer].width != w || layers[selection_scratch_layer].height != h) {
            w_layer_resize(selection_scratch_layer, w, h, 0);
        }
        return selection_scratch_layer;
    }
    int idx = layer_alloc_slot(w, h, 0);
    if (idx >= 0) {
        layers[idx].visible = 0;
        selection_scratch_layer = idx;
    }
    return idx;
}

W_EXPORT int32_t w_layer_add(void) {
    init_surface_if_needed();
    int w = get_width();
    int h = get_height();
    int idx = layer_alloc_slot(w, h, 1);
    if (idx >= 0) {
        active_layer = idx;
        force_composite();
    }
    return idx;
}

/* Recreate an exact freed layer slot while undoing a structural layer edit. */
W_EXPORT int32_t w_layer_restore_slot(int32_t idx, int32_t width, int32_t height, int32_t visible, int32_t order_position) {
    init_surface_if_needed();
    if (idx < 0 || width <= 0 || height <= 0) return -1;
    ensure_layer_capacity(idx + 1);
    if (layers[idx].in_use) return -1;

    uint64_t pixel_count = (uint64_t)width * (uint64_t)height;
    if (pixel_count == 0 || pixel_count > UINT32_MAX / sizeof(uint32_t)) return -1;
    uint32_t *pixels = layers[idx].pixels;
    uint32_t required_bytes = (uint32_t)(pixel_count * sizeof(uint32_t));
    if (!pixels) {
        pixels = (uint32_t*)canvas_alloc(required_bytes);
    } else if (layers[idx].width != width || layers[idx].height != height) {
        uint64_t old_pixel_count = (uint64_t)layers[idx].width * (uint64_t)layers[idx].height;
        if (old_pixel_count > UINT32_MAX / sizeof(uint32_t)) return -1;
        uint32_t *resized = (uint32_t*)canvas_resize_buffer(
            pixels,
            (uint32_t)(old_pixel_count * sizeof(uint32_t)),
            required_bytes
        );
        if (!resized) return -1;
        pixels = resized;
    }
    if (!pixels) return -1;
    clear_layer_pixels(pixels, (uint32_t)pixel_count);

    layers[idx].pixels = pixels;
    layers[idx].width = width;
    layers[idx].height = height;
    layers[idx].x = 0;
    layers[idx].y = 0;
    layers[idx].visible = visible ? 1 : 0;
    layers[idx].opacity = 255;
    layers[idx].in_use = 1;
    layers[idx].alpha_lock = 0;
    layers[idx].clipping = 0;
    layers[idx].blend_mode = 0;
    if (idx >= layer_count) layer_count = idx + 1;
    /* Hidden raster layers still belong in the compositing order. */
    layer_order_insert_at(order_position, idx);
    active_layer = idx;
    force_composite();
    return idx;
}

W_EXPORT void w_layer_select(int32_t idx) {
    init_surface_if_needed();
    if (idx >= 0 && idx < layer_count && layers[idx].in_use) {
        active_layer = idx;
        force_composite();
    }
}

W_EXPORT void w_set_active_layer(int32_t idx) {
    w_layer_select(idx);
}

W_EXPORT uint32_t *w_layer_get_pixels(int32_t layer_idx) {
    int idx = (layer_idx >= 0) ? layer_idx : active_layer;
    if (idx >= 0 && idx < layer_count && layers[idx].in_use) return layers[idx].pixels;
    return 0;
}

W_EXPORT int32_t w_layer_get_width(int32_t layer_idx) {
    int idx = (layer_idx >= 0) ? layer_idx : active_layer;
    if (idx >= 0 && idx < layer_count && layers[idx].in_use) return layers[idx].width;
    return 0;
}

W_EXPORT int32_t w_layer_get_height(int32_t layer_idx) {
    int idx = (layer_idx >= 0) ? layer_idx : active_layer;
    if (idx >= 0 && idx < layer_count && layers[idx].in_use) return layers[idx].height;
    return 0;
}

W_EXPORT uint8_t w_layer_get_visible(int32_t layer_idx) {
    int idx = (layer_idx >= 0) ? layer_idx : active_layer;
    if (idx >= 0 && idx < layer_count && layers[idx].in_use) return layers[idx].visible;
    return 0;
}

W_EXPORT uint8_t w_layer_get_opacity(int32_t layer_idx) {
    int idx = (layer_idx >= 0) ? layer_idx : active_layer;
    if (idx >= 0 && idx < layer_count && layers[idx].in_use) return layers[idx].opacity;
    return 0;
}

W_EXPORT void w_layer_set_pixels(int32_t layer_idx, uint32_t *pixels, int32_t width, int32_t height) {
    init_surface_if_needed();
    layer_epoch++; /* swaps the layer's pixel buffer: GPU cache must rebuild */
    if (layer_idx >= 0) {
        ensure_layer_capacity(layer_idx + 1);
        layers[layer_idx].in_use = 1;
        layers[layer_idx].pixels = pixels;
        layers[layer_idx].width = width;
        layers[layer_idx].height = height;
        layers[layer_idx].epoch++;
        if (layer_idx >= layer_count) layer_count = layer_idx + 1;
        layer_order_add(layer_idx);
    }
}

W_EXPORT int32_t w_layer_get_active(void) {
    init_surface_if_needed();
    return active_layer;
}

W_EXPORT void w_layer_delete(int32_t idx) {
    init_surface_if_needed();
    if (idx >= 0 && idx < layer_count && layers[idx].in_use) {
        clear_layer_pixels(layers[idx].pixels, layers[idx].width * layers[idx].height);
        layers[idx].in_use = 0;
        layers[idx].visible = 0;
        layer_order_remove(idx);
        if (active_layer == idx) {
            if (layer_order_count > 0) {
                active_layer = layer_order[layer_order_count - 1];
            } else {
                active_layer = 3;
            }
        }
        force_composite();
    }
}

W_EXPORT void w_layer_toggle(int32_t idx) {
    init_surface_if_needed();
    if (idx >= 0 && idx < layer_count && layers[idx].in_use) {
        layers[idx].visible = !layers[idx].visible;
        force_composite();
    }
}

W_EXPORT void w_layer_set_visible(int32_t idx, int32_t visible) {
    init_surface_if_needed();
    if (idx >= 0 && idx < layer_count && layers[idx].in_use) {
        layers[idx].visible = visible ? 1 : 0;
        force_composite();
    }
}

W_EXPORT void w_layer_opacity(int32_t idx, uint32_t opacity) {
    init_surface_if_needed();
    if (idx >= 0 && idx < layer_count && layers[idx].in_use) {
        if (opacity > 255) opacity = 255;
        layers[idx].opacity = (uint8_t)opacity;
        force_composite();
    }
}

W_EXPORT void w_layer_set_opacity(int32_t idx, uint32_t opacity) {
    w_layer_opacity(idx, opacity);
}

W_EXPORT void w_layer_clear(int32_t idx) {
    init_surface_if_needed();
    int target = (idx >= 0) ? idx : active_layer;
    if (target >= 0 && target < layer_count && layers[target].in_use) {
        clear_layer_pixels(layers[target].pixels, layers[target].width * layers[target].height);
        force_composite();
    }
}

W_EXPORT int32_t w_layer_resize(int32_t layer_idx, int32_t new_w, int32_t new_h, int32_t resample) {
    init_surface_if_needed();
    int idx = (layer_idx >= 0) ? layer_idx : active_layer;
    if (idx < 0 || idx >= layer_count || !layers[idx].in_use) return -1;
    if (new_w <= 0 || new_h <= 0) return -1;

    int old_w = layers[idx].width;
    int old_h = layers[idx].height;
    if (new_w == old_w && new_h == old_h) return 0;

    uint32_t *old_pix = layers[idx].pixels;
    uint32_t *new_pix = (uint32_t*)canvas_alloc(new_w * new_h * sizeof(uint32_t));
    if (!new_pix) return -1;

    if (resample && old_pix && old_w > 0 && old_h > 0) {
        for (int y = 0; y < new_h; y++) {
            float src_y = ((float)y + 0.5f) * (float)old_h / (float)new_h - 0.5f;
            int y0 = (int)src_y;
            if (y0 < 0) y0 = 0;
            int y1 = y0 + 1;
            if (y1 >= old_h) y1 = old_h - 1;
            float fy = src_y - (float)y0;
            if (fy < 0.0f) fy = 0.0f;
            if (fy > 1.0f) fy = 1.0f;

            for (int x = 0; x < new_w; x++) {
                float src_x = ((float)x + 0.5f) * (float)old_w / (float)new_w - 0.5f;
                int x0 = (int)src_x;
                if (x0 < 0) x0 = 0;
                int x1 = x0 + 1;
                if (x1 >= old_w) x1 = old_w - 1;
                float fx = src_x - (float)x0;
                if (fx < 0.0f) fx = 0.0f;
                if (fx > 1.0f) fx = 1.0f;

                uint32_t c00 = old_pix[y0 * old_w + x0];
                uint32_t c10 = old_pix[y0 * old_w + x1];
                uint32_t c01 = old_pix[y1 * old_w + x0];
                uint32_t c11 = old_pix[y1 * old_w + x1];

                float w00 = (1.0f - fx) * (1.0f - fy);
                float w10 = fx * (1.0f - fy);
                float w01 = (1.0f - fx) * fy;
                float w11 = fx * fy;

                int r = (int)((c00 & 0xFF) * w00 + (c10 & 0xFF) * w10 + (c01 & 0xFF) * w01 + (c11 & 0xFF) * w11);
                int g = (int)(((c00 >> 8) & 0xFF) * w00 + (((c10 >> 8) & 0xFF) * w10) + (((c01 >> 8) & 0xFF) * w01) + (((c11 >> 8) & 0xFF) * w11));
                int b = (int)(((c00 >> 16) & 0xFF) * w00 + (((c10 >> 16) & 0xFF) * w10) + (((c01 >> 16) & 0xFF) * w01) + (((c11 >> 16) & 0xFF) * w11));
                int a = (int)(((c00 >> 24) & 0xFF) * w00 + (((c10 >> 24) & 0xFF) * w10) + (((c01 >> 24) & 0xFF) * w01) + (((c11 >> 24) & 0xFF) * w11));

                if (r < 0) r = 0;
                if (r > 255) r = 255;
                if (g < 0) g = 0;
                if (g > 255) g = 255;
                if (b < 0) b = 0;
                if (b > 255) b = 255;
                if (a < 0) a = 0;
                if (a > 255) a = 255;

                new_pix[y * new_w + x] = (uint32_t)((a << 24) | (b << 16) | (g << 8) | r);
            }
        }
    } else {
        for (int i = 0; i < new_w * new_h; i++) new_pix[i] = 0;
        if (old_pix) {
            int copy_w = old_w < new_w ? old_w : new_w;
            int copy_h = old_h < new_h ? old_h : new_h;
            for (int y = 0; y < copy_h; y++) {
                for (int x = 0; x < copy_w; x++) {
                    new_pix[y * new_w + x] = old_pix[y * old_w + x];
                }
            }
        }
    }

    layers[idx].pixels = new_pix;
    layers[idx].width = new_w;
    layers[idx].height = new_h;

    if (g_texture.pixels == old_pix) {
        g_texture.pixels = new_pix;
        g_texture.width = new_w;
        g_texture.height = new_h;
    }

#if !defined(__wasm__) && !defined(__wasm32__)
    free(old_pix);
#endif

    force_composite();
    return 0;
}

W_EXPORT int32_t w_layer_duplicate(int32_t layer_idx) {
    init_surface_if_needed();
    int src_idx = (layer_idx >= 0) ? layer_idx : active_layer;
    if (src_idx < 0 || src_idx >= layer_count || !layers[src_idx].in_use) return -1;

    int w = layers[src_idx].width;
    int h = layers[src_idx].height;
    int new_idx = layer_alloc_slot(w, h, 1);
    if (new_idx < 0) return -1;

    layers[new_idx].visible = layers[src_idx].visible;
    layers[new_idx].opacity = layers[src_idx].opacity;
    layers[new_idx].alpha_lock = layers[src_idx].alpha_lock;
    layers[new_idx].clipping = layers[src_idx].clipping;
    layers[new_idx].blend_mode = layers[src_idx].blend_mode;
    layers[new_idx].x = layers[src_idx].x;
    layers[new_idx].y = layers[src_idx].y;

    if (layers[src_idx].pixels && layers[new_idx].pixels) {
        for (int i = 0; i < w * h; i++) {
            layers[new_idx].pixels[i] = layers[src_idx].pixels[i];
        }
    }
    active_layer = new_idx;
    force_composite();
    return new_idx;
}

W_EXPORT int32_t w_layer_get_order_count(void) {
    init_surface_if_needed();
    return layer_order_count;
}

W_EXPORT int32_t w_layer_get_order(int32_t pos) {
    init_surface_if_needed();
    if (pos >= 0 && pos < layer_order_count) return layer_order[pos];
    return -1;
}

W_EXPORT int32_t w_layer_move_up(int32_t layer_idx) {
    init_surface_if_needed();
    int target = (layer_idx >= 0) ? layer_idx : active_layer;
    for (int i = 0; i < layer_order_count - 1; i++) {
        if (layer_order[i] == target) {
            int32_t tmp = layer_order[i];
            layer_order[i] = layer_order[i + 1];
            layer_order[i + 1] = tmp;
            force_composite();
            return 1;
        }
    }
    return 0;
}

W_EXPORT int32_t w_layer_move_down(int32_t layer_idx) {
    init_surface_if_needed();
    int target = (layer_idx >= 0) ? layer_idx : active_layer;
    for (int i = 1; i < layer_order_count; i++) {
        if (layer_order[i] == target) {
            int32_t tmp = layer_order[i];
            layer_order[i] = layer_order[i - 1];
            layer_order[i - 1] = tmp;
            force_composite();
            return 1;
        }
    }
    return 0;
}

W_EXPORT int32_t w_layer_move_to_top(int32_t layer_idx) {
    init_surface_if_needed();
    int target = (layer_idx >= 0) ? layer_idx : active_layer;
    int found = -1;
    for (int i = 0; i < layer_order_count; i++) {
        if (layer_order[i] == target) {
            found = i;
            break;
        }
    }
    if (found >= 0 && found < layer_order_count - 1) {
        for (int i = found; i < layer_order_count - 1; i++) {
            layer_order[i] = layer_order[i + 1];
        }
        layer_order[layer_order_count - 1] = target;
        force_composite();
        return 1;
    }
    return 0;
}

W_EXPORT int32_t w_layer_merge_down(int32_t layer_idx) {
    init_surface_if_needed();
    int src = (layer_idx >= 0) ? layer_idx : active_layer;
    if (src < 0 || src >= layer_count || !layers[src].in_use) return -1;

    int pos = -1;
    for (int i = 0; i < layer_order_count; i++) {
        if (layer_order[i] == src) {
            pos = i;
            break;
        }
    }
    if (pos <= 0) return -1; // Cannot merge down bottom layer

    int dst = layer_order[pos - 1];
    if (dst < 0 || dst >= layer_count || !layers[dst].in_use) return -1;

    layer_t *s = &layers[src];
    layer_t *d = &layers[dst];
    if (!s->pixels || !d->pixels) return -1;

    int sw = s->width, sh = s->height;
    int dw = d->width, dh = d->height;
    uint8_t sop = s->opacity;

    for (int y = 0; y < dh; y++) {
        int sy = y + d->y - s->y;
        if (sy < 0 || sy >= sh) continue;
        int d_row = y * dw;
        int s_row = sy * sw;
        for (int x = 0; x < dw; x++) {
            int sx = x + d->x - s->x;
            if (sx < 0 || sx >= sw) continue;
            uint32_t sp = s->pixels[s_row + sx];
            if ((sp >> 24) == 0) continue;
            d->pixels[d_row + x] = blend_pixel(d->pixels[d_row + x], sp, sop);
        }
    }

    clear_layer_pixels(s->pixels, s->width * s->height);
    s->in_use = 0;
    s->visible = 0;
    layer_order_remove(src);

    active_layer = dst;
    force_composite();
    return dst;
}

// Backward-compatible Texture Aliases
W_EXPORT int32_t w_texture_create(int32_t width, int32_t height) {
    init_surface_if_needed();
    return layer_alloc_slot(width, height, 0);
}
W_EXPORT void w_texture_set_pixels(int32_t tex_id, uint32_t *pixels, int32_t width, int32_t height) {
    w_layer_set_pixels(tex_id, pixels, width, height);
}
W_EXPORT uint32_t *w_texture_get_pixels(int32_t tex_id) {
    return w_layer_get_pixels(tex_id);
}
W_EXPORT int32_t w_texture_get_width(int32_t tex_id) {
    return w_layer_get_width(tex_id);
}
W_EXPORT int32_t w_texture_get_height(int32_t tex_id) {
    return w_layer_get_height(tex_id);
}
W_EXPORT int32_t w_layer_add_texture(int32_t tex_id) {
    if (tex_id >= 0 && tex_id < layer_count && layers[tex_id].in_use) {
        layers[tex_id].visible = 1;
        active_layer = tex_id;
        force_composite();
        return tex_id;
    }
    return -1;
}
W_EXPORT int32_t w_layer_get_texture(int32_t layer_idx) {
    return (layer_idx >= 0) ? layer_idx : active_layer;
}

W_EXPORT void w_draw_line(int x0, int y0, int x1, int y1, uint32_t color) {
    init_surface_if_needed();
    draw_line(x0, y0, x1, y1, color);
    force_composite();
}

W_EXPORT void w_draw_rect(int x, int y, int w, int h, uint32_t color) {
    init_surface_if_needed();
    draw_rect(x, y, w, h, color);
    force_composite();
}

/* Rasterize in local coordinates so rotated/scaled scripting references also
 * apply to filled shapes. Iterate only over the clipped destination bounds. */
W_EXPORT void w_draw_affine_shape(float x0, float y0, float x1, float y1,
        const float *m, int ellipse, int erase, uint32_t color) {
    if (!m || !__builtin_isfinite(x0) || !__builtin_isfinite(y0) || !__builtin_isfinite(x1) || !__builtin_isfinite(y1)) return;
    for (int i = 0; i < 6; i++) if (!__builtin_isfinite(m[i])) return;
    double determinant = (double)m[0]*m[3] - (double)m[1]*m[2];
    if (__builtin_fabs(determinant) < 1e-12) return;
    double left = __builtin_fmin(x0, x1), right = __builtin_fmax(x0, x1);
    double top = __builtin_fmin(y0, y1), bottom = __builtin_fmax(y0, y1);
    if (left == right || top == bottom) return;
    init_surface_if_needed();
    int width = 0, height = 0;
    uint32_t *pixels = get_current_draw_target(&width, &height);
    if (!pixels || width <= 0 || height <= 0) return;
    double min_x = __builtin_inf(), min_y = __builtin_inf(), max_x = -__builtin_inf(), max_y = -__builtin_inf();
    for (int i = 0; i < 4; i++) {
        double x = (i & 1) ? right : left, y = (i & 2) ? bottom : top;
        double dx = m[0]*x + m[2]*y + m[4], dy = m[1]*x + m[3]*y + m[5];
        min_x = __builtin_fmin(min_x, dx); max_x = __builtin_fmax(max_x, dx);
        min_y = __builtin_fmin(min_y, dy); max_y = __builtin_fmax(max_y, dy);
    }
    int begin_x = (int)__builtin_fmax(0, __builtin_fmin(width, __builtin_floor(min_x)));
    int begin_y = (int)__builtin_fmax(0, __builtin_fmin(height, __builtin_floor(min_y)));
    int end_x = (int)__builtin_fmax(0, __builtin_fmin(width, __builtin_ceil(max_x)));
    int end_y = (int)__builtin_fmax(0, __builtin_fmin(height, __builtin_ceil(max_y)));
    for (int y = begin_y; y < end_y; y++) for (int x = begin_x; x < end_x; x++) {
        double dx = x + 0.5 - m[4], dy = y + 0.5 - m[5];
        double local_x = (m[3]*dx - m[2]*dy) / determinant;
        double local_y = (m[0]*dy - m[1]*dx) / determinant;
        if (local_x < left || local_x >= right || local_y < top || local_y >= bottom) continue;
        if (ellipse) {
            double nx = (2*local_x-left-right)/(right-left);
            double ny = (2*local_y-top-bottom)/(bottom-top);
            if (nx*nx + ny*ny > 1) continue;
        }
        if (is_pixel_clipped(x, y)) continue;
        if (erase) pixels[y*width+x] = 0;
        else set_pixel_blended(pixels, y*width+x, color);
    }
    force_composite();
}

W_EXPORT void w_draw_circle(int cx, int cy, int r, uint32_t color) {
    init_surface_if_needed();
    draw_circle(cx, cy, r, color);
    force_composite();
}

W_EXPORT void w_draw_ellipse(int cx, int cy, int rx, int ry, uint32_t color) {
    init_surface_if_needed();
    draw_ellipse(cx, cy, rx, ry, color);
    force_composite();
}

W_EXPORT void w_erase_rect(int x, int y, int w, int h) {
    init_surface_if_needed();
    erase_rect_pixels(x, y, w, h);
    force_composite();
}

W_EXPORT void w_erase_ellipse(int cx, int cy, int rx, int ry) {
    init_surface_if_needed();
    erase_ellipse_pixels(cx, cy, rx, ry);
    force_composite();
}

W_EXPORT void w_layer_adjust_hsv(int32_t layer_idx, int32_t d_hue, int32_t d_sat, int32_t d_val) {
    init_surface_if_needed();
    int idx = (layer_idx >= 0) ? layer_idx : active_layer;
    if (idx < 0 || idx >= layer_count || !layers[idx].in_use) return;

    layer_t *l = &layers[idx];
    uint32_t count = (uint32_t)l->width * l->height;
    for (uint32_t i = 0; i < count; i++) {
        int x = i % l->width;
        int y = i / l->width;
        if (is_pixel_clipped(x, y)) continue;

        uint32_t p = l->pixels[i];
        uint32_t a = (p >> 24) & 0xFF;
        if (a == 0) continue;

        int h = 0, s = 0, v = 0;
        w_rgb_to_hsv(p, &h, &s, &v);

        h = (h + d_hue) % 360;
        if (h < 0) h += 360;

        if (d_sat != 0) {
            s = s + (s * d_sat) / 100;
            if (s < 0) s = 0;
            if (s > 255) s = 255;
        }

        if (d_val != 0) {
            v = v + (v * d_val) / 100;
            if (v < 0) v = 0;
            if (v > 255) v = 255;
        }

        l->pixels[i] = w_hsv_to_rgb(h, s, v, a);
    }
    force_composite();
}

W_EXPORT void w_draw_grid(int step, uint32_t color) {
    init_surface_if_needed();
    draw_grid(step, color);
    force_composite();
}

W_EXPORT void w_draw_layer(int32_t src_layer_id, int dst_x, int dst_y, int dst_w, int dst_h, uint32_t opacity) {
    init_surface_if_needed();
    if (src_layer_id >= 0 && src_layer_id < layer_count && layers[src_layer_id].in_use) {
        draw_image_scaled(layers[src_layer_id].pixels, layers[src_layer_id].width, layers[src_layer_id].height, dst_x, dst_y, dst_w, dst_h, opacity <= 0 ? 100 : opacity);
        force_composite();
    }
}

W_EXPORT void w_draw_texture(int dst_x, int dst_y, int dst_w, int dst_h, uint32_t opacity) {
    init_surface_if_needed();
    if (g_texture.pixels && g_texture.width > 0 && g_texture.height > 0) {
        draw_image_scaled(g_texture.pixels, g_texture.width, g_texture.height, dst_x, dst_y, dst_w, dst_h, opacity <= 0 ? 100 : opacity);
        force_composite();
    }
}

W_EXPORT void w_draw_texture_id(int32_t src_tex_id, int dst_x, int dst_y, int dst_w, int dst_h, uint32_t opacity) {
    w_draw_layer(src_tex_id, dst_x, dst_y, dst_w, dst_h, opacity);
}

W_EXPORT void w_draw_image(uint32_t *src_pixels, int src_w, int src_h, int dst_x, int dst_y, int dst_w, int dst_h, uint32_t opacity) {
    init_surface_if_needed();
    draw_image_scaled(src_pixels, src_w, src_h, dst_x, dst_y, dst_w, dst_h, opacity <= 0 ? 100 : opacity);
    force_composite();
}

/* =========================================================================
 * Universal Brush Engine Configuration Exports
 * ========================================================================= */

W_EXPORT void w_brush_set_type(int32_t type) {
    brush_config.type = type;
}

W_EXPORT void w_brush_set_shape(int32_t shape) {
    brush_config.shape = shape;
}

W_EXPORT void w_brush_set_param(int32_t param_id, int32_t val) {
    if (realism_set(param_id, val)) return;
    switch (param_id) {
        case W_PARAM_SIZE:      if (val > 0) brush_config.size = val; break;
        case W_PARAM_OPACITY:   if (val >= 0 && val <= 100) brush_config.opacity = val; break;
        case W_PARAM_HARDNESS:  if (val >= 0 && val <= 100) brush_config.hardness = val; break;
        case W_PARAM_FLOW:      if (val >= 0 && val <= 100) brush_config.flow = val; break;
        case W_PARAM_SPACING:   if (val > 0) brush_config.spacing = val; break;
        case W_PARAM_ANGLE:     brush_config.angle = val % 360; if (brush_config.angle < 0) brush_config.angle += 360; break;
        case W_PARAM_ROUNDNESS: if (val >= 1 && val <= 100) brush_config.roundness = val; break;
        case W_PARAM_SCATTER:   if (val >= 0) brush_config.scatter = val; break;
        case W_PARAM_TOLERANCE: if (val >= 0 && val <= 255) brush_config.tolerance = val; break;
        case W_PARAM_SMUDGE:    if (val >= 0 && val <= 100) brush_config.smudge_strength = val; break;
        case W_PARAM_WETNESS:   if (val >= 0 && val <= 100) brush_config.wetness = val; break;
        case W_PARAM_GRAIN:     if (val >= 0 && val <= 100) brush_config.grain = val; break;
        case W_PARAM_TEX_MODE:  brush_config.tex_mode = val; break;
        case W_PARAM_SHAPE:     brush_config.shape = val; break;
        case W_PARAM_MODE:      brush_config.type = val; break;
        case W_PARAM_TEX_ANGLE: brush_config.tex_angle = val % 360; if (brush_config.tex_angle < 0) brush_config.tex_angle += 360; break;
        case W_PARAM_TEX_SCALE: if (val > 0) brush_config.tex_scale = val; break;
        case W_PARAM_TEX_LAYER:
            /* Point g_texture at layers[val].pixels so w_sample_texture picks it up */
            if (val < 0 || val >= layer_count || !layers[val].in_use) {
                g_texture.pixels = 0;
                g_texture.width  = 0;
                g_texture.height = 0;
                brush_config.tex_mode = 0;
            } else {
                g_texture.pixels = layers[val].pixels;
                g_texture.width  = layers[val].width;
                g_texture.height = layers[val].height;
                brush_config.tex_mode = 1; /* enable custom-texture path */
            }
            break;
        case W_PARAM_SMOOTH:       if (val >= 0 && val <= 100) brush_config.smooth = val; break;
        case W_PARAM_MIDPOINT:     if (val >= 0 && val <= 100) brush_config.midpoint = val; break;
        case W_PARAM_TEX_CONTRAST: if (val >= 0 && val <= 200) brush_config.tex_contrast = val; break;
        case W_PARAM_AUTO_ROTATE:  brush_config.auto_rotate = val ? 1 : 0; break;
        case W_PARAM_VELOCITY:     if (val >= 0 && val <= 100) brush_config.velocity = val; break;
        case W_PARAM_TAPER_IN:       if (val >= 0) brush_config.taper_in = val; break;
        case W_PARAM_TAPER_OUT:      if (val >= 0) brush_config.taper_out = val; break;
        case W_PARAM_FADE:           if (val >= 0) brush_config.fade = val; break;
        case W_PARAM_SIZE_JITTER:    if (val >= 0 && val <= 100) brush_config.size_jitter = val; break;
        case W_PARAM_ANGLE_JITTER:   if (val >= 0 && val <= 360) brush_config.angle_jitter = val; break;
        case W_PARAM_OPACITY_JITTER: if (val >= 0 && val <= 100) brush_config.opacity_jitter = val; break;
        case W_PARAM_COLOR_JITTER:   if (val >= 0 && val <= 100) brush_config.color_jitter = val; break;
        case W_PARAM_DAB_BLEND:      if (val >= 0 && val <= 5) brush_config.dab_blend = val; break;
        case W_PARAM_SUBPIXEL:       brush_config.subpixel = val ? 1 : 0; break;
        case W_PARAM_DEPLETION:      if (val >= 0 && val <= 100) brush_config.depletion = val; break;
        case W_PARAM_COLOR_PICKUP:   if (val >= 0 && val <= 100) brush_config.color_pickup = val; break;
        case W_PARAM_DUAL_SHAPE:     brush_config.dual_shape = val; break;
        case W_PARAM_DUAL_SIZE:      if (val > 0) brush_config.dual_size = val; break;
        case W_PARAM_DUAL_SPACING:   if (val > 0) brush_config.dual_spacing = val; break;
        case W_PARAM_SYMMETRY:       if (val >= 0 && val <= 4) brush_config.symmetry = val; break;
        case W_PARAM_PRESSURE_SIZE:  brush_config.pressure_size = val ? 1 : 0; break;
        case W_PARAM_PRESSURE_FLOW:  brush_config.pressure_flow = val ? 1 : 0; break;
        case W_PARAM_TILT_ANGLE:     brush_config.tilt_angle = val ? 1 : 0; break;
        case W_PARAM_BUILDUP:        brush_config.buildup = val ? 1 : 0; break;
        case W_PARAM_WATER:          if (val >= 0 && val <= 100) brush_config.water = val; break;
        case W_PARAM_BLEED:          if (val >= 0 && val <= 100) brush_config.bleed = val; break;
        case W_PARAM_GRANULATION:    if (val >= 0 && val <= 100) brush_config.granulation = val; break;
        case W_PARAM_FRINGE:         if (val >= 0 && val <= 100) brush_config.fringe = val; break;
        case W_PARAM_PIGMENT_MODE:   brush_config.pigment_mode = val ? 1 : 0; break;
        case W_PARAM_IMPASTO:             if (val >= 0 && val <= 100) brush_config.impasto = val; break;
        case W_PARAM_DRYING_RATE:         if (val >= 0 && val <= 100) brush_config.drying_rate = val; break;
        case W_PARAM_TEX_SCALE_WITH_SIZE: brush_config.tex_scale_with_size = val ? 1 : 0; break;
    }
}

W_EXPORT void w_brush_reset(void) {
    realism_reset();
    brush_config.type = W_MODE_DRAW;
    brush_config.shape = 0;
    brush_config.size = 16;
    brush_config.opacity = 100;
    brush_config.hardness = 100;
    brush_config.flow = 100;
    brush_config.spacing = 5;
    brush_config.angle = 0;
    brush_config.roundness = 100;
    brush_config.scatter = 0;
    brush_config.smudge_strength = 0;
    brush_config.wetness = 0;
    brush_config.grain = 0;
    brush_config.tolerance = 32;
    brush_config.tex_mode = 0;
    brush_config.tex_angle = 0;
    brush_config.tex_scale = 100;
    brush_config.smooth = 0;
    brush_config.midpoint = 50;
    brush_config.tex_contrast = 100;
    brush_config.auto_rotate = 0;
    brush_config.velocity = 0;
    brush_config.taper_in = 0;
    brush_config.taper_out = 0;
    brush_config.fade = 0;
    brush_config.size_jitter = 0;
    brush_config.angle_jitter = 0;
    brush_config.opacity_jitter = 0;
    brush_config.color_jitter = 0;
    brush_config.dab_blend = 0;
    brush_config.subpixel = 0;
    brush_config.depletion = 0;
    brush_config.color_pickup = 0;
    brush_config.dual_shape = -1;
    brush_config.dual_size = 100;
    brush_config.dual_spacing = 10;
    brush_config.symmetry = 0;
    brush_config.buildup = 0;
    brush_config.water = 0;
    brush_config.bleed = 0;
    brush_config.granulation = 0;
    brush_config.fringe = 0;
    brush_config.pigment_mode = 0;
    brush_config.impasto = 0;
    brush_config.drying_rate = 0;
    brush_config.tex_scale_with_size = 0;
    g_texture.pixels = 0;
    g_texture.width = 0;
    g_texture.height = 0;
}

W_EXPORT int32_t w_shape_find_or_create(const char *name) {
    return w_shape_get_by_name(name);
}

W_EXPORT int32_t w_texture_find_or_create(const char *name) {
    return w_texture_get_by_name(name);
}

W_EXPORT void w_brush_select_shape_by_name(const char *name) {
    w_brush_select_shape(name);
}

W_EXPORT void w_brush_select_texture_by_name(const char *name) {
    w_brush_select_texture(name);
}

static int32_t stroke_cum_dist = 0;
static float stroke_spacing_dist = 0.0f;
static uint32_t stroke_pickup_color = 0;

static void render_stroke_dab(uint32_t *pix, int w, int h, float cx, float cy, float dx, float dy, float dist,
                              uint32_t color, int32_t eraser, int move_dx, int move_dy,
                              int cur_d, int32_t pressure, int32_t tilt_x, int32_t tilt_y) {
    realism_update(cx, cy, pressure < 0 ? 1 : pressure * .001f,
        (realism_abs((float)tilt_x) + realism_abs((float)tilt_y)) / 180.0f, (float)brush_config.size);
    cx += realism_sample.offset_x;
    cy += realism_sample.offset_y;
    // Velocity Dynamics
    int scale_factor = 100;
    if (brush_config.velocity > 0 && dist > 0.001f) {
        int speed = (int)dist;
        if (speed > 100) speed = 100;
        int v_mod = (speed * brush_config.velocity) / 100;
        scale_factor = 100 - v_mod / 2;
        if (scale_factor < 20) scale_factor = 20;
    }

    // Taper In
    int taper_pct = 100;
    if (brush_config.taper_in > 0 && cur_d < brush_config.taper_in) {
        taper_pct = (cur_d * 100) / brush_config.taper_in;
        if (taper_pct < 10) taper_pct = 10;
    }

    // Fade
    int fade_pct = 100;
    if (brush_config.fade > 0) {
        if (cur_d >= brush_config.fade) {
            fade_pct = 0;
        } else {
            fade_pct = ((brush_config.fade - cur_d) * 100) / brush_config.fade;
        }
    }
    if (fade_pct == 0) return;

    scale_factor = (scale_factor * taper_pct * fade_pct) / 10000;
    if (scale_factor <= 0) return;

    // Size with size_jitter and pressure sensitivity
    float dab_r = (brush_config.size * scale_factor) / 100.0f;
    if (brush_config.pressure_size && pressure >= 0) {
        int p = pressure > 1000 ? 1000 : pressure;
        if (realism_params[15] == 100) dab_r = (dab_r * p) / 1000.0f;
        else dab_r *= realism_pressure(p*.001f, realism_params[15]);
    }
    if (brush_config.size_jitter > 0) {
        int sj = (int)(next_random() % (brush_config.size_jitter + 1));
        dab_r = (dab_r * (100 - sj)) / 100;
    }
    dab_r *= realism_sample.size;
    if (!(dab_r > 0.0f)) return;
    if (dab_r < 0.05f) dab_r = 0.05f;

    // Angle with angle_jitter and stylus tilt dynamics
    int dab_angle = brush_config.angle;
    if (brush_config.tilt_angle && (tilt_x != 0 || tilt_y != 0)) {
        int tilt_deg = w_atan2_deg(tilt_y, tilt_x);
        dab_angle = (dab_angle + tilt_deg + 360) % 360;
    }
    if (brush_config.angle_jitter > 0) {
        int aj = (int)(next_random() % (brush_config.angle_jitter + 1));
        dab_angle = (dab_angle + aj) % 360;
    }

    // Flow with opacity_jitter, depletion and pressure sensitivity
    int dab_flow_pct = scale_factor;
    if (brush_config.pressure_flow && pressure >= 0) {
        int p = pressure > 1000 ? 1000 : pressure;
        if (realism_params[16] == 100) dab_flow_pct = (dab_flow_pct * p) / 1000;
        else dab_flow_pct = (int)(dab_flow_pct * realism_pressure(p*.001f, realism_params[16]));
    }
    if (brush_config.opacity_jitter > 0) {
        int oj = (int)(next_random() % (brush_config.opacity_jitter + 1));
        dab_flow_pct = (dab_flow_pct * (100 - oj)) / 100;
    }
    if (brush_config.depletion > 0 && brush_config.type != W_MODE_BLEND) {
        int dep_pct = (cur_d * brush_config.depletion) / 500;
        if (dep_pct > 100) dep_pct = 100;
        dab_flow_pct = (dab_flow_pct * (100 - dep_pct)) / 100;
    }
    dab_flow_pct = (int)(dab_flow_pct * realism_sample.flow * realism_sample.pigment);
    if (dab_flow_pct <= 0) return;

    // Color with color_jitter and continuous color_pickup
    uint32_t dab_color = color;
    if (brush_config.color_pickup > 0) {
        int icx = (int)__builtin_floorf(cx + 0.5f);
        int icy = (int)__builtin_floorf(cy + 0.5f);
        if (icx >= 0 && icx < w && icy >= 0 && icy < h) {
            uint32_t under_p = pix[icy * w + icx];
            if (((under_p >> 24) & 0xFF) > 10) {
                stroke_pickup_color = mix_color(under_p, stroke_pickup_color, brush_config.color_pickup);
            }
        }
        dab_color = stroke_pickup_color;
    }

    if (brush_config.color_jitter > 0) {
        int h_val = 0, s_val = 0, v_val = 0;
        w_rgb_to_hsv(dab_color, &h_val, &s_val, &v_val);
        int cj = brush_config.color_jitter;
        int h_j = ((int)(next_random() % (cj * 2 + 1))) - cj;
        int s_j = ((int)(next_random() % (cj + 1))) - (cj / 2);
        int v_j = ((int)(next_random() % (cj + 1))) - (cj / 2);
        h_val = (h_val + h_j) % 360; if (h_val < 0) h_val += 360;
        s_val = s_val + (s_j * 255) / 100; if (s_val < 0) s_val = 0; if (s_val > 255) s_val = 255;
        v_val = v_val + (v_j * 255) / 100; if (v_val < 0) v_val = 0; if (v_val > 255) v_val = 255;
        dab_color = w_hsv_to_rgb(h_val, s_val, v_val, (color >> 24) & 0xFF);
    }

    // Perpendicular Scatter
    if (brush_config.scatter > 0) {
        int max_j = (brush_config.size * brush_config.scatter) / 100;
        if (max_j > 0) {
            float offset = (float)(((int)(next_random() % (2 * max_j + 1))) - max_j);
            if (dist > 0.001f) {
                float nx = -dy / dist;
                float ny = dx / dist;
                cx += nx * offset;
                cy += ny * offset;
            } else {
                cx += offset;
                cy += (float)(((int)(next_random() % (2 * max_j + 1))) - max_j);
            }
        }
    }

    render_parametric_dab(pix, w, h, cx, cy, dab_color, eraser, move_dx, move_dy, dab_r, dab_angle, dab_flow_pct, cur_d);

    if (brush_config.symmetry == 1 || brush_config.symmetry == 3 || brush_config.symmetry == 4) {
        float sym_x = (float)(w - 1) - cx;
        render_parametric_dab(pix, w, h, sym_x, cy, dab_color, eraser, -move_dx, move_dy, dab_r, 180 - dab_angle, dab_flow_pct, cur_d);
    }
    if (brush_config.symmetry == 2 || brush_config.symmetry == 3 || brush_config.symmetry == 4) {
        float sym_y = (float)(h - 1) - cy;
        render_parametric_dab(pix, w, h, cx, sym_y, dab_color, eraser, move_dx, -move_dy, dab_r, -dab_angle, dab_flow_pct, cur_d);
    }
    if (brush_config.symmetry == 3 || brush_config.symmetry == 4) {
        float sym_x = (float)(w - 1) - cx;
        float sym_y = (float)(h - 1) - cy;
        render_parametric_dab(pix, w, h, sym_x, sym_y, dab_color, eraser, -move_dx, -move_dy, dab_r, 180 + dab_angle, dab_flow_pct, cur_d);
    }
    if (brush_config.symmetry == 4) {
        float mid_x = (float)(w - 1) * 0.5f;
        float mid_y = (float)(h - 1) * 0.5f;
        float rel_x = cx - mid_x;
        float rel_y = cy - mid_y;
        float d1_x = mid_x + rel_y;
        float d1_y = mid_y + rel_x;
        render_parametric_dab(pix, w, h, d1_x, d1_y, dab_color, eraser, move_dy, move_dx, dab_r, 90 - dab_angle, dab_flow_pct, cur_d);
        float d2_x = (float)(w - 1) - d1_x;
        render_parametric_dab(pix, w, h, d2_x, d1_y, dab_color, eraser, -move_dy, move_dx, dab_r, 90 + dab_angle, dab_flow_pct, cur_d);
        float d3_y = (float)(h - 1) - d1_y;
        render_parametric_dab(pix, w, h, d1_x, d3_y, dab_color, eraser, move_dy, -move_dx, dab_r, -90 - dab_angle, dab_flow_pct, cur_d);
        render_parametric_dab(pix, w, h, d2_x, d3_y, dab_color, eraser, -move_dy, -move_dx, dab_r, -90 + dab_angle, dab_flow_pct, cur_d);
    }
}

/* Radial symmetry (mode 4) mirrors a dab through the eight elements of the
 * square's symmetry group: identity, x/y flips and their diagonal transposes.
 * Marking the whole document here forced a full composite and full bitmap blit
 * on every pointer event. Transforming the dab box instead keeps the dirty
 * region proportional to the stroke. */
static void mark_radial_dirty_rect(int w, int h, int x0, int y0, int x1, int y1) {
    int last_x = w - 1, last_y = h - 1;
    float mid_x = (float)last_x * 0.5f, mid_y = (float)last_y * 0.5f;

    mark_dirty_rect(x0, y0, x1, y1);
    mark_dirty_rect(last_x - x1, y0, last_x - x0, y1);
    mark_dirty_rect(x0, last_y - y1, x1, last_y - y0);
    mark_dirty_rect(last_x - x1, last_y - y1, last_x - x0, last_y - y0);

    float off_xy = mid_x - mid_y;
    int tx0 = (int)__builtin_floorf(off_xy + (float)y0) - 1;
    int tx1 = (int)__builtin_ceilf(off_xy + (float)y1) + 1;
    int ty0 = (int)__builtin_floorf(-off_xy + (float)x0) - 1;
    int ty1 = (int)__builtin_ceilf(-off_xy + (float)x1) + 1;
    mark_dirty_rect(tx0, ty0, tx1, ty1);
    mark_dirty_rect(last_x - tx1, ty0, last_x - tx0, ty1);
    mark_dirty_rect(tx0, last_y - ty1, tx1, last_y - ty0);
    mark_dirty_rect(last_x - tx1, last_y - ty1, last_x - tx0, last_y - ty0);
}

static inline void mark_dab_bounds_dirty(int w, int h, float min_x, float min_y, float max_x, float max_y, int d_bound) {
    int d_x0 = (int)__builtin_floorf(min_x) - d_bound;
    int d_y0 = (int)__builtin_floorf(min_y) - d_bound;
    int d_x1 = (int)__builtin_ceilf(max_x) + d_bound;
    int d_y1 = (int)__builtin_ceilf(max_y) + d_bound;
    mark_dirty_rect(d_x0, d_y0, d_x1, d_y1);
    if (brush_config.symmetry == 1 || brush_config.symmetry == 3 || brush_config.symmetry == 4) {
        int s_x0 = (int)__builtin_floorf((float)(w - 1) - max_x) - d_bound;
        int s_x1 = (int)__builtin_ceilf((float)(w - 1) - min_x) + d_bound;
        mark_dirty_rect(s_x0, d_y0, s_x1, d_y1);
    }
    if (brush_config.symmetry == 2 || brush_config.symmetry == 3 || brush_config.symmetry == 4) {
        int s_y0 = (int)__builtin_floorf((float)(h - 1) - max_y) - d_bound;
        int s_y1 = (int)__builtin_ceilf((float)(h - 1) - min_y) + d_bound;
        mark_dirty_rect(d_x0, s_y0, d_x1, s_y1);
    }
    if (brush_config.symmetry == 3 || brush_config.symmetry == 4) {
        int s_x0 = (int)__builtin_floorf((float)(w - 1) - max_x) - d_bound;
        int s_x1 = (int)__builtin_ceilf((float)(w - 1) - min_x) + d_bound;
        int s_y0 = (int)__builtin_floorf((float)(h - 1) - max_y) - d_bound;
        int s_y1 = (int)__builtin_ceilf((float)(h - 1) - min_y) + d_bound;
        mark_dirty_rect(s_x0, s_y0, s_x1, s_y1);
    }
    if (brush_config.symmetry == 4) {
        int d_x0 = (int)__builtin_floorf(min_x) - d_bound;
        int d_y0 = (int)__builtin_floorf(min_y) - d_bound;
        int d_x1 = (int)__builtin_ceilf(max_x) + d_bound;
        int d_y1 = (int)__builtin_ceilf(max_y) + d_bound;
        mark_radial_dirty_rect(w, h, d_x0, d_y0, d_x1, d_y1);
    }
}

/**
 * Universal Brush Stroke Executor (interpolates dabs, handles smudge, fill, lasso, pressure, tilt)
 * with continuous float subpixel accuracy.
 */
W_EXPORT void w_brush_stroke_ext_f(int32_t state, float x0, float y0, float x1, float y1, uint32_t color, int32_t eraser, int32_t pressure, int32_t tilt_x, int32_t tilt_y) {
    init_surface_if_needed();
    uint32_t epoch_before_stroke = layer_epoch;
    int w = 0, h = 0;
    uint32_t *pix = get_current_draw_target(&w, &h);
    if (!pix || w <= 0 || h <= 0) return;
    ensure_stroke_buffers((uint32_t)(w * h));

    if (state == 0) {
        stroke_generation++;
        if (stroke_generation == 0) {
            if (stroke_tag && stroke_buf_cap > 0) {
                for (uint32_t i = 0; i < stroke_buf_cap; i++) stroke_tag[i] = 0;
            }
            stroke_generation = 1;
        }
        realism_begin();
        stroke_cum_dist = 0;
        stroke_spacing_dist = 0.0f;
        stroke_pickup_color = color;
    }

    if (w_vector_get_recording()) {
        int ix0 = (int)(x0 + 0.5f), iy0 = (int)(y0 + 0.5f);
        if (state == 0) {
            w_vector_stroke_begin(color, eraser);
            w_vector_stroke_add_point(ix0, iy0, pressure, tilt_x, tilt_y);
        } else if (state == 1) {
            w_vector_stroke_add_point(ix0, iy0, pressure, tilt_x, tilt_y);
        } else if (state == 2) {
            w_vector_stroke_add_point(ix0, iy0, pressure, tilt_x, tilt_y);
            w_vector_stroke_end(0);
        }
    }

    // 1. FLOOD FILL MODE
    if (brush_config.type == W_MODE_FILL) {
        int ix1 = (int)(x1 + 0.5f), iy1 = (int)(y1 + 0.5f);
        if (state == 0 && ix1 >= 0 && ix1 < w && iy1 >= 0 && iy1 < h && !is_pixel_clipped(ix1, iy1)) {
            uint32_t target_color = pix[iy1 * w + ix1];
            uint32_t fill_color = eraser ? 0x00000000 : color;
            if (target_color != fill_color) {
                int head = 0, tail = 0;
                qx[tail] = ix1; qy[tail] = iy1; tail++;
                pix[iy1 * w + ix1] = fill_color;
                while (head < tail && tail < MAX_QUEUE - 4) {
                    int cx = qx[head], cy = qy[head]; head++;
                    const int ddx[4] = { 0, 0, -1, 1 }, ddy[4] = { -1, 1, 0, 0 };
                    for (int i = 0; i < 4; i++) {
                        int nx = cx + ddx[i], ny = cy + ddy[i];
                        if (nx >= 0 && nx < w && ny >= 0 && ny < h) {
                            int nidx = ny * w + nx;
                            if (color_match(pix[nidx], target_color, brush_config.tolerance) && !is_pixel_clipped(nx, ny)) {
                                pix[nidx] = fill_color;
                                qx[tail] = nx; qy[tail] = ny; tail++;
                            }
                        }
                    }
                }
                force_composite();
            }
        }
        return;
    }

    // 2. LASSO FILL MODE
    if (brush_config.type == W_MODE_LASSO_FILL) {
        int ix1 = (int)(x1 + 0.5f), iy1 = (int)(y1 + 0.5f);
        if (state == 0) {
            poly_count = 0;
            if (poly_count < MAX_POLY) {
                poly_x[poly_count] = ix1; poly_y[poly_count] = iy1; poly_count++;
            }
        } else if (state == 1) {
            if (poly_count < MAX_POLY) {
                poly_x[poly_count] = ix1; poly_y[poly_count] = iy1; poly_count++;
            }
        } else if (state == 2) {
            if (poly_count < MAX_POLY - 1 && (poly_count == 0 || poly_x[poly_count - 1] != ix1 || poly_y[poly_count - 1] != iy1)) {
                poly_x[poly_count] = ix1; poly_y[poly_count] = iy1; poly_count++;
            }
            fill_polygon(pix, w, h, color, eraser);
            force_composite();
            poly_count = 0;
        }
        return;
    }

    // 3. CONTINUOUS DAB INTERPOLATION (Draw, Smudge, Blend)
    int d_bound = (brush_config.size * (realism_enabled ? 400 : 142)) / 100 + 4;

    if (state == 0) {
        // Stamp initial touch dab at (x0, y0) with subpixel precision
        render_stroke_dab(pix, w, h, x0, y0, 0.0f, 0.0f, 0.0f, color, eraser, 0, 0, 0, pressure, tilt_x, tilt_y);
        stroke_spacing_dist = 0.0f;
        mark_dab_bounds_dirty(w, h, x0, y0, x0, y0, d_bound);
        return;
    }

    float dx = x0 - x1;
    float dy = y0 - y1;
    float dist = __builtin_sqrtf(dx * dx + dy * dy);

    if (dist < 0.001f) {
        if (state == 1 && brush_config.buildup) {
            render_stroke_dab(pix, w, h, x0, y0, 0.0f, 0.0f, 0.0f, color, eraser, 0, 0, stroke_cum_dist, pressure, tilt_x, tilt_y);
            mark_dab_bounds_dirty(w, h, x0, y0, x0, y0, d_bound);
        }
        return;
    }

    if (dist > 1.0f) {
        last_trajectory_angle = w_atan2_deg((int)(dy * 1024.0f), (int)(dx * 1024.0f));
    }

    // Spacing calculation based on brush size
    float step_size = ((float)brush_config.size * (float)brush_config.spacing) / 100.0f;
    if (brush_config.size > 200) {
        float min_step = (float)brush_config.size * 0.04f;
        if (step_size < min_step) step_size = min_step;
    }
    if (step_size < 0.25f) step_size = 0.25f;

    int move_dx = 0, move_dy = 0;
    float sm_step = (brush_config.size > 8) ? ((float)brush_config.size * 0.25f) : 2.0f;
    if (sm_step < 1.0f) sm_step = 1.0f;
    if (sm_step > 8.0f) sm_step = 8.0f;
    move_dx = (int)((dx * sm_step) / dist);
    move_dy = (int)((dy * sm_step) / dist);
    if (move_dx == 0 && dx != 0.0f) move_dx = (dx > 0.0f ? 1 : -1);
    if (move_dy == 0 && dy != 0.0f) move_dy = (dy > 0.0f ? 1 : -1);

    if (stroke_spacing_dist >= step_size) {
        stroke_spacing_dist = step_size * 0.5f;
    }
    if (stroke_spacing_dist < 0.0f) {
        stroke_spacing_dist = 0.0f;
    }

    float d = step_size - stroke_spacing_dist;
    int dabs_stamped = 0;

    while (d <= dist) {
        float t = d / dist;
        float cx = x1 + dx * t;
        float cy = y1 + dy * t;
        int cur_d = stroke_cum_dist + (int)d;

        render_stroke_dab(pix, w, h, cx, cy, dx, dy, dist, color, eraser, move_dx, move_dy, cur_d, pressure, tilt_x, tilt_y);

        d += step_size;
        dabs_stamped++;
    }

    stroke_spacing_dist = dist - (d - step_size);
    if (stroke_spacing_dist < 0.0f) stroke_spacing_dist = 0.0f;
    if (stroke_spacing_dist >= step_size) stroke_spacing_dist = 0.0f;
    stroke_cum_dist += (int)dist;

    if (dabs_stamped > 0) {
        float min_x = (x0 < x1 ? x0 : x1);
        float min_y = (y0 < y1 ? y0 : y1);
        float max_x = (x0 > x1 ? x0 : x1);
        float max_y = (y0 > y1 ? y0 : y1);
        mark_dab_bounds_dirty(w, h, min_x, min_y, max_x, max_y, d_bound);
    }
}

/**
 * Universal Brush Stroke Executor legacy wrapper for integer callers.
 */
W_EXPORT void w_brush_stroke_ext(int32_t state, int32_t x0, int32_t y0, int32_t x1, int32_t y1, uint32_t color, int32_t eraser, int32_t pressure, int32_t tilt_x, int32_t tilt_y) {
    w_brush_stroke_ext_f(state, (float)x0, (float)y0, (float)x1, (float)y1, color, eraser, pressure, tilt_x, tilt_y);
}

W_EXPORT void w_brush_stroke(int32_t state, int32_t x0, int32_t y0, int32_t x1, int32_t y1, uint32_t color, int32_t eraser) {
    w_brush_stroke_ext_f(state, (float)x0, (float)y0, (float)x1, (float)y1, color, eraser, 1000, 0, 0);
}

static void ensure_composited(void) {
    init_surface_if_needed();
    if (surface_dirty || composited_epoch != layer_epoch) {
        if (dirty_x1 >= dirty_x0 && dirty_y1 >= dirty_y0 && !surface_dirty) {
            composite_region(dirty_x0, dirty_y0, dirty_x1, dirty_y1);
            composited_epoch = layer_epoch;
        } else {
            force_composite();
        }
    }
}

W_EXPORT uint32_t w_pick_color(int32_t x, int32_t y, int32_t sample_composite) {
    init_surface_if_needed();
    if (x < 0 || y < 0 || (uint32_t)x >= doc_width || (uint32_t)y >= doc_height) return 0;
    if (sample_composite) {
        ensure_composited();
        if (!out_pixels) return 0;
        return out_pixels[y * doc_width + x];
    }
    if (active_layer < 0 || active_layer >= layer_count || !layers[active_layer].in_use || !layers[active_layer].pixels) return 0;
    layer_t *l = &layers[active_layer];
    int lx = x - l->x;
    int ly = y - l->y;
    if (lx < 0 || ly < 0 || lx >= l->width || ly >= l->height) return 0;
    return l->pixels[ly * l->width + lx];
}

W_EXPORT void w_force_composite(void) {
    init_surface_if_needed();
    force_composite();
}

W_EXPORT void w_composite_region(int32_t rx0, int32_t ry0, int32_t rx1, int32_t ry1) {
    init_surface_if_needed();
    composite_region(rx0, ry0, rx1, ry1);
    composited_epoch = layer_epoch;
}

W_EXPORT uint32_t* w_render(void) {
    ensure_composited();
    return out_pixels;
}

/* =========================================================================
 * Surface Queries
 * ========================================================================= */

uint32_t *get_active_layer_pixels(void) {
    int w = 0, h = 0;
    return get_current_draw_target(&w, &h);
}

uint32_t *get_layer_pixels(int32_t idx) {
    if (idx >= 0 && idx < layer_count && layers[idx].in_use) {
        return layers[idx].pixels;
    }
    return 0;
}

uint32_t *get_composite_pixels(void) {
    ensure_composited();
    return out_pixels;
}
int32_t get_active_layer(void) { return active_layer; }
int32_t get_layer_count(void) { return layer_count; }
int32_t get_width(void) {
    if (active_layer >= 0 && active_layer < layer_count && layers[active_layer].in_use) {
        return layers[active_layer].width;
    }
    return doc_width;
}

int32_t get_height(void) {
    if (active_layer >= 0 && active_layer < layer_count && layers[active_layer].in_use) {
        return layers[active_layer].height;
    }
    return doc_height;
}

int32_t get_canvas_width(void) { return get_width(); }
int32_t get_canvas_height(void) { return get_height(); }
int32_t get_canvas_count(void) { return 1; }
int32_t get_active_canvas(void) { return 0; }
const char *get_canvas_name(int32_t idx) { return "main"; }

uint8_t get_layer_visible(int32_t idx) {
    if (idx >= 0 && idx < layer_count) return layers[idx].visible;
    return 0;
}

uint8_t get_layer_opacity(int32_t idx) {
    if (idx >= 0 && idx < layer_count) return layers[idx].opacity;
    return 0;
}

W_EXPORT void w_layer_set_alpha_lock(int32_t idx, int32_t locked) {
    init_surface_if_needed();
    int target = (idx >= 0) ? idx : active_layer;
    if (target >= 0 && target < layer_count && layers[target].in_use) {
        layers[target].alpha_lock = locked ? 1 : 0;
    }
}

W_EXPORT int32_t w_layer_get_alpha_lock(int32_t idx) {
    init_surface_if_needed();
    int target = (idx >= 0) ? idx : active_layer;
    if (target >= 0 && target < layer_count && layers[target].in_use) {
        return layers[target].alpha_lock;
    }
    return 0;
}

W_EXPORT void w_layer_set_clipping(int32_t idx, int32_t clipping) {
    init_surface_if_needed();
    int target = (idx >= 0) ? idx : active_layer;
    if (target >= 0 && target < layer_count && layers[target].in_use) {
        layers[target].clipping = clipping ? 1 : 0;
        force_composite();
    }
}

W_EXPORT int32_t w_layer_get_clipping(int32_t idx) {
    init_surface_if_needed();
    int target = (idx >= 0) ? idx : active_layer;
    if (target >= 0 && target < layer_count && layers[target].in_use) {
        return layers[target].clipping;
    }
    return 0;
}

W_EXPORT void w_layer_set_blend_mode(int32_t idx, int32_t mode) {
    init_surface_if_needed();
    int target = (idx >= 0) ? idx : active_layer;
    if (target >= 0 && target < layer_count && layers[target].in_use) {
        if (mode < 0) mode = 0;
        if (mode > 5) mode = 5;
        layers[target].blend_mode = (uint8_t)mode;
        force_composite();
    }
}

W_EXPORT int32_t w_layer_get_blend_mode(int32_t idx) {
    init_surface_if_needed();
    int target = (idx >= 0) ? idx : active_layer;
    if (target >= 0 && target < layer_count && layers[target].in_use) {
        return layers[target].blend_mode;
    }
    return 0;
}

/* =========================================================================
 * Vector Engine & Path Storage Implementation
 * ========================================================================= */

typedef struct {
    int32_t  id;
    int32_t  layer_idx;
    int32_t  shape_type;        /* 0=path, 1=rect, 2=ellipse, 3=poly */
    uint32_t color;             /* stroke color */
    uint32_t fill_color;        /* fill color (0 = transparent) */
    int32_t  stroke_width;      /* explicit width if > 0 */
    int32_t  eraser;
    int32_t  closed;
    w_brush_config_t config;
    w_vpoint_t *points;
    int32_t  point_count;
    int32_t  point_capacity;
    int32_t  min_x, min_y, max_x, max_y;
} w_vstroke_internal_t;

typedef struct {
    w_vstroke_internal_t *strokes;
    int32_t count;
    int32_t capacity;
} w_vlayer_internal_t;

static int32_t vector_recording = 1;
static int32_t vector_next_stroke_id = 1;
static w_vlayer_internal_t *vlayers = 0;
static int32_t vlayer_capacity = 0;
static w_vstroke_internal_t *curr_vstroke = 0;

static void ensure_vlayer_capacity(int min_cap) {
    if (vlayer_capacity >= min_cap) return;
    int new_cap = vlayer_capacity ? vlayer_capacity * 2 : 64;
    while (new_cap < min_cap) new_cap *= 2;
    w_vlayer_internal_t *new_vlayers = (w_vlayer_internal_t*)canvas_alloc(new_cap * sizeof(w_vlayer_internal_t));
    for (int i = 0; i < vlayer_capacity; i++) {
        new_vlayers[i] = vlayers[i];
    }
    for (int i = vlayer_capacity; i < new_cap; i++) {
        new_vlayers[i].strokes = 0;
        new_vlayers[i].count = 0;
        new_vlayers[i].capacity = 0;
    }
    vlayers = new_vlayers;
    vlayer_capacity = new_cap;
}

static void ensure_vstroke_capacity(w_vlayer_internal_t *vl, int min_cap) {
    if (vl->capacity >= min_cap) return;
    int new_cap = vl->capacity ? vl->capacity * 2 : 16;
    while (new_cap < min_cap) new_cap *= 2;
    w_vstroke_internal_t *new_strokes = (w_vstroke_internal_t*)canvas_alloc(new_cap * sizeof(w_vstroke_internal_t));
    for (int i = 0; i < vl->capacity; i++) {
        new_strokes[i] = vl->strokes[i];
    }
    for (int i = vl->capacity; i < new_cap; i++) {
        new_strokes[i].id = 0;
        new_strokes[i].shape_type = 0;
        new_strokes[i].fill_color = 0;
        new_strokes[i].stroke_width = 0;
        new_strokes[i].points = 0;
        new_strokes[i].point_count = 0;
        new_strokes[i].point_capacity = 0;
    }
    vl->strokes = new_strokes;
    vl->capacity = new_cap;
}

static void ensure_vpoint_capacity(w_vstroke_internal_t *st, int min_cap) {
    if (st->point_capacity >= min_cap) return;
    int new_cap = st->point_capacity ? st->point_capacity * 2 : 32;
    while (new_cap < min_cap) new_cap *= 2;
    w_vpoint_t *new_pts = (w_vpoint_t*)canvas_alloc(new_cap * sizeof(w_vpoint_t));
    for (int i = 0; i < st->point_capacity; i++) {
        new_pts[i] = st->points[i];
    }
    st->points = new_pts;
    st->point_capacity = new_cap;
}

static w_vstroke_internal_t *find_vstroke(int32_t layer_idx, int32_t obj_id, int32_t *out_layer_idx, int32_t *out_stroke_idx) {
    if (!vlayers || vlayer_capacity <= 0) return 0;
    int start_l = (layer_idx >= 0) ? layer_idx : 0;
    int end_l = (layer_idx >= 0) ? (layer_idx + 1) : vlayer_capacity;
    if (start_l < 0) start_l = 0;
    if (end_l > vlayer_capacity) end_l = vlayer_capacity;

    for (int l = start_l; l < end_l; l++) {
        w_vlayer_internal_t *vl = &vlayers[l];
        for (int s = 0; s < vl->count; s++) {
            if (vl->strokes[s].id == obj_id) {
                if (out_layer_idx) *out_layer_idx = l;
                if (out_stroke_idx) *out_stroke_idx = s;
                return &vl->strokes[s];
            }
        }
    }
    return 0;
}

static void recalculate_bbox(w_vstroke_internal_t *st) {
    if (!st || st->point_count <= 0) {
        if (st) { st->min_x = 0; st->min_y = 0; st->max_x = 0; st->max_y = 0; }
        return;
    }
    st->min_x = 999999;
    st->min_y = 999999;
    st->max_x = -999999;
    st->max_y = -999999;
    for (int i = 0; i < st->point_count; i++) {
        if (st->points[i].x < st->min_x) st->min_x = st->points[i].x;
        if (st->points[i].y < st->min_y) st->min_y = st->points[i].y;
        if (st->points[i].x > st->max_x) st->max_x = st->points[i].x;
        if (st->points[i].y > st->max_y) st->max_y = st->points[i].y;
    }
}

static inline int pt_in_poly(int x, int y, w_vpoint_t *pts, int count) {
    if (count < 3) return 0;
    int inside = 0;
    for (int i = 0, j = count - 1; i < count; j = i++) {
        if (((pts[i].y > y) != (pts[j].y > y)) &&
            (x < (pts[j].x - pts[i].x) * (y - pts[i].y) / ((pts[j].y - pts[i].y) == 0 ? 1 : (pts[j].y - pts[i].y)) + pts[i].x)) {
            inside = !inside;
        }
    }
    return inside;
}

static inline int dist_sq(int x1, int y1, int x2, int y2) {
    int dx = x1 - x2, dy = y1 - y2;
    return dx * dx + dy * dy;
}

W_EXPORT void w_vector_set_recording(int32_t enabled) {
    vector_recording = enabled ? 1 : 0;
}

W_EXPORT int32_t w_vector_get_recording(void) {
    return vector_recording;
}

W_EXPORT int32_t w_vector_stroke_begin(uint32_t color, int32_t eraser) {
    init_surface_if_needed();
    int lidx = (active_layer >= 0 && active_layer < layer_count) ? active_layer : 0;
    ensure_vlayer_capacity(lidx + 1);
    w_vlayer_internal_t *vl = &vlayers[lidx];
    ensure_vstroke_capacity(vl, vl->count + 1);

    w_vstroke_internal_t *st = &vl->strokes[vl->count++];
    st->id = vector_next_stroke_id++;
    st->layer_idx = lidx;
    st->shape_type = W_VSHAPE_PATH;
    st->color = color;
    st->fill_color = 0;
    st->stroke_width = brush_config.size;
    st->eraser = eraser ? 1 : 0;
    st->closed = 0;
    st->config = brush_config;
    st->point_count = 0;
    st->min_x = 999999;
    st->min_y = 999999;
    st->max_x = -999999;
    st->max_y = -999999;
    curr_vstroke = st;
    return st->id;
}

W_EXPORT void w_vector_stroke_add_point(int32_t x, int32_t y, int32_t pressure, int32_t tilt_x, int32_t tilt_y) {
    if (!curr_vstroke) return;
    ensure_vpoint_capacity(curr_vstroke, curr_vstroke->point_count + 1);
    w_vpoint_t *pt = &curr_vstroke->points[curr_vstroke->point_count++];
    pt->x = x;
    pt->y = y;
    pt->pressure = pressure;
    pt->tilt_x = (int16_t)tilt_x;
    pt->tilt_y = (int16_t)tilt_y;
    if (x < curr_vstroke->min_x) curr_vstroke->min_x = x;
    if (y < curr_vstroke->min_y) curr_vstroke->min_y = y;
    if (x > curr_vstroke->max_x) curr_vstroke->max_x = x;
    if (y > curr_vstroke->max_y) curr_vstroke->max_y = y;
}

W_EXPORT void w_vector_stroke_end(int32_t closed) {
    if (curr_vstroke) {
        curr_vstroke->closed = closed ? 1 : 0;
        curr_vstroke = 0;
    }
}

W_EXPORT int32_t w_vector_create_shape(int32_t type, int32_t x, int32_t y, int32_t w, int32_t h, uint32_t stroke_color, uint32_t fill_color) {
    init_surface_if_needed();
    int lidx = (active_layer >= 0 && active_layer < layer_count) ? active_layer : 0;
    ensure_vlayer_capacity(lidx + 1);
    w_vlayer_internal_t *vl = &vlayers[lidx];
    ensure_vstroke_capacity(vl, vl->count + 1);

    w_vstroke_internal_t *st = &vl->strokes[vl->count++];
    st->id = vector_next_stroke_id++;
    st->layer_idx = lidx;
    st->shape_type = type;
    st->color = stroke_color;
    st->fill_color = fill_color;
    st->stroke_width = brush_config.size > 0 ? brush_config.size : 2;
    st->eraser = 0;
    st->closed = 1;
    st->config = brush_config;
    st->point_count = 0;
    st->min_x = 999999;
    st->min_y = 999999;
    st->max_x = -999999;
    st->max_y = -999999;

    curr_vstroke = st;
    if (type == W_VSHAPE_RECT) {
        ensure_vpoint_capacity(st, 4);
        w_vector_stroke_add_point(x, y, 1000, 0, 0);
        w_vector_stroke_add_point(x + w, y, 1000, 0, 0);
        w_vector_stroke_add_point(x + w, y + h, 1000, 0, 0);
        w_vector_stroke_add_point(x, y + h, 1000, 0, 0);
    } else if (type == W_VSHAPE_ELLIPSE) {
        int rx = w / 2, ry = h / 2;
        int cx = x + rx, cy = y + ry;
        ensure_vpoint_capacity(st, 16);
        for (int i = 0; i < 16; i++) {
            int deg = (i * 360) / 16;
            int sin_v = 0, cos_v = 0;
            w_sincos_deg(deg, &sin_v, &cos_v);
            int px = cx + (rx * cos_v) / 1024;
            int py = cy + (ry * sin_v) / 1024;
            w_vector_stroke_add_point(px, py, 1000, 0, 0);
        }
    } else {
        ensure_vpoint_capacity(st, 4);
        w_vector_stroke_add_point(x, y, 1000, 0, 0);
        w_vector_stroke_add_point(x + w, y + h, 1000, 0, 0);
    }
    curr_vstroke = 0;
    return st->id;
}

W_EXPORT int32_t w_vector_hit_test_object(int32_t layer_idx, int32_t x, int32_t y, int32_t tolerance) {
    init_surface_if_needed();
    int lidx = (layer_idx >= 0) ? layer_idx : active_layer;
    if (lidx < 0 || lidx >= vlayer_capacity || !vlayers) return 0;
    w_vlayer_internal_t *vl = &vlayers[lidx];
    if (vl->count <= 0 || !vl->strokes) return 0;

    int tol_sq = tolerance * tolerance;
    for (int s = vl->count - 1; s >= 0; s--) {
        w_vstroke_internal_t *st = &vl->strokes[s];
        if (st->point_count <= 0 || !st->points) continue;

        if (x < st->min_x - tolerance || x > st->max_x + tolerance ||
            y < st->min_y - tolerance || y > st->max_y + tolerance) {
            continue;
        }

        if (st->closed && pt_in_poly(x, y, st->points, st->point_count)) {
            return st->id;
        }

        for (int p = 0; p < st->point_count; p++) {
            if (dist_sq(x, y, st->points[p].x, st->points[p].y) <= tol_sq) {
                return st->id;
            }
        }
    }
    return 0;
}

W_EXPORT int32_t w_vector_hit_test_node(int32_t layer_idx, int32_t obj_id, int32_t x, int32_t y, int32_t radius) {
    init_surface_if_needed();
    w_vstroke_internal_t *st = find_vstroke(layer_idx, obj_id, 0, 0);
    if (!st || st->point_count <= 0 || !st->points) return -1;

    int rad_sq = radius * radius;
    for (int p = 0; p < st->point_count; p++) {
        if (dist_sq(x, y, st->points[p].x, st->points[p].y) <= rad_sq) {
            return p;
        }
    }
    return -1;
}

W_EXPORT int32_t w_vector_set_point(int32_t layer_idx, int32_t obj_id, int32_t pt_idx, int32_t x, int32_t y, int32_t pressure) {
    init_surface_if_needed();
    w_vstroke_internal_t *st = find_vstroke(layer_idx, obj_id, 0, 0);
    if (!st || pt_idx < 0 || pt_idx >= st->point_count) return 0;
    st->points[pt_idx].x = x;
    st->points[pt_idx].y = y;
    if (pressure >= 0) st->points[pt_idx].pressure = pressure;
    recalculate_bbox(st);
    return 1;
}

W_EXPORT int32_t w_vector_insert_point(int32_t layer_idx, int32_t obj_id, int32_t pt_idx, int32_t x, int32_t y, int32_t pressure) {
    init_surface_if_needed();
    w_vstroke_internal_t *st = find_vstroke(layer_idx, obj_id, 0, 0);
    if (!st) return 0;
    if (pt_idx < 0) pt_idx = 0;
    if (pt_idx > st->point_count) pt_idx = st->point_count;

    ensure_vpoint_capacity(st, st->point_count + 1);
    for (int i = st->point_count; i > pt_idx; i--) {
        st->points[i] = st->points[i - 1];
    }
    st->points[pt_idx].x = x;
    st->points[pt_idx].y = y;
    st->points[pt_idx].pressure = (pressure >= 0) ? pressure : 1000;
    st->points[pt_idx].tilt_x = 0;
    st->points[pt_idx].tilt_y = 0;
    st->point_count++;
    recalculate_bbox(st);
    return 1;
}

W_EXPORT int32_t w_vector_delete_point(int32_t layer_idx, int32_t obj_id, int32_t pt_idx) {
    init_surface_if_needed();
    w_vstroke_internal_t *st = find_vstroke(layer_idx, obj_id, 0, 0);
    if (!st || pt_idx < 0 || pt_idx >= st->point_count) return 0;
    for (int i = pt_idx; i < st->point_count - 1; i++) {
        st->points[i] = st->points[i + 1];
    }
    st->point_count--;
    recalculate_bbox(st);
    return 1;
}

W_EXPORT int32_t w_vector_transform_object(int32_t layer_idx, int32_t obj_id, int32_t dx, int32_t dy, int32_t scale_pct, int32_t rot_deg) {
    init_surface_if_needed();
    w_vstroke_internal_t *st = find_vstroke(layer_idx, obj_id, 0, 0);
    if (!st || st->point_count <= 0) return 0;

    int cx = (st->min_x + st->max_x) / 2;
    int cy = (st->min_y + st->max_y) / 2;

    int sin_v = 0, cos_v = 1024;
    if (rot_deg != 0) {
        w_sincos_deg(rot_deg, &sin_v, &cos_v);
    }

    for (int p = 0; p < st->point_count; p++) {
        int px = st->points[p].x - cx;
        int py = st->points[p].y - cy;

        if (scale_pct > 0 && scale_pct != 100) {
            px = (px * scale_pct) / 100;
            py = (py * scale_pct) / 100;
        }

        if (rot_deg != 0) {
            int rx = (px * cos_v - py * sin_v) / 1024;
            int ry = (px * sin_v + py * cos_v) / 1024;
            px = rx;
            py = ry;
        }

        st->points[p].x = px + cx + dx;
        st->points[p].y = py + cy + dy;
    }
    recalculate_bbox(st);
    return 1;
}

W_EXPORT int32_t w_vector_delete_object(int32_t layer_idx, int32_t obj_id) {
    init_surface_if_needed();
    int lidx = 0, sidx = 0;
    w_vstroke_internal_t *st = find_vstroke(layer_idx, obj_id, &lidx, &sidx);
    if (!st) return 0;
    w_vlayer_internal_t *vl = &vlayers[lidx];
    for (int i = sidx; i < vl->count - 1; i++) {
        vl->strokes[i] = vl->strokes[i + 1];
    }
    vl->count--;
    return 1;
}

W_EXPORT int32_t w_vector_set_object_style(int32_t layer_idx, int32_t obj_id, uint32_t stroke_color, uint32_t fill_color, int32_t stroke_width) {
    init_surface_if_needed();
    w_vstroke_internal_t *st = find_vstroke(layer_idx, obj_id, 0, 0);
    if (!st) return 0;
    st->color = stroke_color;
    st->fill_color = fill_color;
    if (stroke_width > 0) {
        st->stroke_width = stroke_width;
        st->config.size = stroke_width;
    }
    return 1;
}

W_EXPORT int32_t w_vector_get_count(int32_t layer_idx) {
    init_surface_if_needed();
    int lidx = (layer_idx >= 0) ? layer_idx : active_layer;
    if (lidx < 0 || lidx >= vlayer_capacity || !vlayers) return 0;
    return vlayers[lidx].count;
}

W_EXPORT void w_vector_clear_layer(int32_t layer_idx) {
    init_surface_if_needed();
    int lidx = (layer_idx >= 0) ? layer_idx : active_layer;
    if (lidx < 0 || lidx >= vlayer_capacity || !vlayers) return;
    vlayers[lidx].count = 0;
}

W_EXPORT void w_vector_clear_all(void) {
    init_surface_if_needed();
    if (!vlayers) return;
    for (int i = 0; i < vlayer_capacity; i++) {
        vlayers[i].count = 0;
    }
}

W_EXPORT void w_vector_replay_layer(int32_t layer_idx, int32_t scale_pct, int32_t off_x, int32_t off_y) {
    init_surface_if_needed();
    int lidx = (layer_idx >= 0) ? layer_idx : active_layer;
    if (lidx < 0 || lidx >= vlayer_capacity || !vlayers) return;
    w_vlayer_internal_t *vl = &vlayers[lidx];
    if (vl->count <= 0 || !vl->strokes) return;

    w_brush_config_t saved_config = brush_config;
    int32_t saved_recording = vector_recording;
    int32_t saved_active_layer = active_layer;
    vector_recording = 0;
    active_layer = lidx;

    int lw = 0, lh = 0;
    uint32_t *pix = get_current_draw_target(&lw, &lh);

    if (scale_pct <= 0) scale_pct = 100;

    for (int s = 0; s < vl->count; s++) {
        w_vstroke_internal_t *st = &vl->strokes[s];
        if (st->point_count <= 0 || !st->points) continue;

        int count = st->point_count;

        /* Optional Polygon / Shape Fill */
        if (st->fill_color != 0 && st->closed && count >= 3 && pix && lw > 0 && lh > 0) {
            poly_count = 0;
            for (int p = 0; p < count && p < MAX_POLY; p++) {
                poly_x[poly_count] = (st->points[p].x * scale_pct) / 100 + off_x;
                poly_y[poly_count] = (st->points[p].y * scale_pct) / 100 + off_y;
                poly_count++;
            }
            fill_polygon(pix, lw, lh, st->fill_color, 0);
            poly_count = 0;
        }

        /* Stroke Outline */
        if ((st->color >> 24) > 0 || st->eraser) {
            brush_config = st->config;
            int orig_size = st->stroke_width > 0 ? st->stroke_width : st->config.size;
            int scaled_size = (orig_size * scale_pct) / 100;
            if (scaled_size < 1) scaled_size = 1;
            brush_config.size = scaled_size;

            if (count == 1) {
                int sx = (st->points[0].x * scale_pct) / 100 + off_x;
                int sy = (st->points[0].y * scale_pct) / 100 + off_y;
                w_brush_stroke_ext(0, sx, sy, sx, sy, st->color, st->eraser, st->points[0].pressure, st->points[0].tilt_x, st->points[0].tilt_y);
                w_brush_stroke_ext(2, sx, sy, sx, sy, st->color, st->eraser, st->points[0].pressure, st->points[0].tilt_x, st->points[0].tilt_y);
            } else {
                int sx0 = (st->points[0].x * scale_pct) / 100 + off_x;
                int sy0 = (st->points[0].y * scale_pct) / 100 + off_y;
                w_brush_stroke_ext(0, sx0, sy0, sx0, sy0, st->color, st->eraser, st->points[0].pressure, st->points[0].tilt_x, st->points[0].tilt_y);

                for (int p = 1; p < count; p++) {
                    int px = (st->points[p - 1].x * scale_pct) / 100 + off_x;
                    int py = (st->points[p - 1].y * scale_pct) / 100 + off_y;
                    int cx = (st->points[p].x * scale_pct) / 100 + off_x;
                    int cy = (st->points[p].y * scale_pct) / 100 + off_y;
                    w_brush_stroke_ext(1, cx, cy, px, py, st->color, st->eraser, st->points[p].pressure, st->points[p].tilt_x, st->points[p].tilt_y);
                }

                if (st->closed && count >= 3) {
                    int px = (st->points[count - 1].x * scale_pct) / 100 + off_x;
                    int py = (st->points[count - 1].y * scale_pct) / 100 + off_y;
                    int cx = (st->points[0].x * scale_pct) / 100 + off_x;
                    int cy = (st->points[0].y * scale_pct) / 100 + off_y;
                    w_brush_stroke_ext(1, cx, cy, px, py, st->color, st->eraser, 1000, 0, 0);
                }

                int last_p = st->closed ? 0 : (count - 1);
                int lcx = (st->points[last_p].x * scale_pct) / 100 + off_x;
                int lcy = (st->points[last_p].y * scale_pct) / 100 + off_y;
                w_brush_stroke_ext(2, lcx, lcy, lcx, lcy, st->color, st->eraser, st->points[last_p].pressure, st->points[last_p].tilt_x, st->points[last_p].tilt_y);
            }
        }
    }

    brush_config = saved_config;
    vector_recording = saved_recording;
    active_layer = saved_active_layer;
    force_composite();
}

W_EXPORT void w_vector_replay_all(int32_t scale_pct, int32_t off_x, int32_t off_y) {
    init_surface_if_needed();
    for (int i = 0; i < layer_count; i++) {
        if (layers[i].in_use && layers[i].visible) {
            if (layers[i].pixels) {
                int total = layers[i].width * layers[i].height;
                for (int p = 0; p < total; p++) layers[i].pixels[p] = 0;
            }
            w_vector_replay_layer(i, scale_pct, off_x, off_y);
        }
    }
}

W_EXPORT int32_t w_vector_get_stroke_point_count(int32_t layer_idx, int32_t stroke_idx) {
    init_surface_if_needed();
    int lidx = (layer_idx >= 0) ? layer_idx : active_layer;
    if (lidx < 0 || lidx >= vlayer_capacity || !vlayers) return 0;
    if (stroke_idx < 0 || stroke_idx >= vlayers[lidx].count) return 0;
    return vlayers[lidx].strokes[stroke_idx].point_count;
}

W_EXPORT int32_t w_vector_get_stroke_info(int32_t layer_idx, int32_t stroke_idx, int32_t *out_info) {
    init_surface_if_needed();
    if (!out_info) return 0;
    int lidx = (layer_idx >= 0) ? layer_idx : active_layer;
    if (lidx < 0 || lidx >= vlayer_capacity || !vlayers) return 0;
    if (stroke_idx < 0 || stroke_idx >= vlayers[lidx].count) return 0;
    w_vstroke_internal_t *st = &vlayers[lidx].strokes[stroke_idx];
    out_info[0]  = st->id;
    out_info[1]  = (int32_t)st->color;
    out_info[2]  = st->eraser;
    out_info[3]  = st->closed;
    out_info[4]  = st->config.type;
    out_info[5]  = st->config.size;
    out_info[6]  = st->config.opacity;
    out_info[7]  = st->config.hardness;
    out_info[8]  = st->config.flow;
    out_info[9]  = st->config.spacing;
    out_info[10] = st->config.angle;
    out_info[11] = st->config.roundness;
    out_info[12] = st->config.scatter;
    out_info[13] = st->config.grain;
    out_info[14] = st->config.tex_mode;
    out_info[15] = st->point_count;
    out_info[16] = st->shape_type;
    out_info[17] = (int32_t)st->fill_color;
    out_info[18] = st->stroke_width;
    out_info[19] = st->min_x;
    out_info[20] = st->min_y;
    out_info[21] = st->max_x;
    out_info[22] = st->max_y;
    return 1;
}

W_EXPORT int32_t w_vector_get_stroke_point(int32_t layer_idx, int32_t stroke_idx, int32_t pt_idx, int32_t *out_pt) {
    init_surface_if_needed();
    if (!out_pt) return 0;
    int lidx = (layer_idx >= 0) ? layer_idx : active_layer;
    if (lidx < 0 || lidx >= vlayer_capacity || !vlayers) return 0;
    if (stroke_idx < 0 || stroke_idx >= vlayers[lidx].count) return 0;
    w_vstroke_internal_t *st = &vlayers[lidx].strokes[stroke_idx];
    if (pt_idx < 0 || pt_idx >= st->point_count) return 0;
    out_pt[0] = st->points[pt_idx].x;
    out_pt[1] = st->points[pt_idx].y;
    out_pt[2] = st->points[pt_idx].pressure;
    out_pt[3] = (int32_t)st->points[pt_idx].tilt_x;
    out_pt[4] = (int32_t)st->points[pt_idx].tilt_y;
    return 1;
}



/* =========================================================================
 * Native Selection Engine Implementation
 * ========================================================================= */

static int ensure_doc_mask_buffer(void) {
    uint64_t needed = (uint64_t)doc_width * doc_height;
    if (needed == 0 || needed > UINT32_MAX) return 0;
    return w_get_clip_mask_buffer((uint32_t)needed) != 0;
}

W_EXPORT void w_select_clear(void) {
    clip_active = 0;
    clip_has_mask = 0;
    clip_x = 0; clip_y = 0; clip_w = 0; clip_h = 0;
}

W_EXPORT void w_select_rect(int32_t x, int32_t y, int32_t w, int32_t h, int32_t op_mode) {
    init_surface_if_needed();
    if (w <= 0 || h <= 0) {
        if (op_mode == W_SEL_REPLACE || op_mode == W_SEL_INTERSECT) w_select_clear();
        return;
    }

    if (op_mode == W_SEL_REPLACE) {
        int x0 = x < 0 ? 0 : x;
        int y0 = y < 0 ? 0 : y;
        int x1 = (x + w > (int)doc_width) ? (int)doc_width : (x + w);
        int y1 = (y + h > (int)doc_height) ? (int)doc_height : (y + h);
        if (x1 <= x0 || y1 <= y0) {
            w_select_clear();
            return;
        }
        clip_active = 1;
        clip_has_mask = 0;
        clip_x = x0;
        clip_y = y0;
        clip_w = x1 - x0;
        clip_h = y1 - y0;
        return;
    }

    if (!ensure_doc_mask_buffer()) return;

    uint64_t doc_pixel_count = (uint64_t)doc_width * doc_height;
    if (doc_pixel_count == 0 || doc_pixel_count > UINT32_MAX ||
        !ensure_wand_buffer((void**)&selection_work_a, &selection_work_a_capacity, (uint32_t)doc_pixel_count)) return;
    uint32_t doc_pixels = (uint32_t)doc_pixel_count;
    uint8_t *temp = selection_work_a;
    for (uint32_t i = 0; i < doc_pixels; i++) temp[i] = 0;

    if (clip_active) {
        for (int cy = 0; cy < clip_h; cy++) {
            for (int cx = 0; cx < clip_w; cx++) {
                int dx = clip_x + cx;
                int dy = clip_y + cy;
                if (dx >= 0 && dx < (int)doc_width && dy >= 0 && dy < (int)doc_height) {
                    uint8_t v = (clip_has_mask) ? clip_mask_ptr[cy * clip_w + cx] : 1;
                    temp[dy * doc_width + dx] = v;
                }
            }
        }
    }

    int rx0 = x < 0 ? 0 : x;
    int ry0 = y < 0 ? 0 : y;
    int rx1 = (x + w > (int)doc_width) ? (int)doc_width : (x + w);
    int ry1 = (y + h > (int)doc_height) ? (int)doc_height : (y + h);

    if (op_mode == W_SEL_ADD) {
        for (int cy = ry0; cy < ry1; cy++) {
            for (int cx = rx0; cx < rx1; cx++) {
                temp[cy * doc_width + cx] = 1;
            }
        }
    } else if (op_mode == W_SEL_SUB) {
        for (int cy = ry0; cy < ry1; cy++) {
            for (int cx = rx0; cx < rx1; cx++) {
                temp[cy * doc_width + cx] = 0;
            }
        }
    } else if (op_mode == W_SEL_INTERSECT) {
        for (int cy = 0; cy < (int)doc_height; cy++) {
            for (int cx = 0; cx < (int)doc_width; cx++) {
                int inside_new = (cx >= rx0 && cx < rx1 && cy >= ry0 && cy < ry1);
                temp[cy * doc_width + cx] = (temp[cy * doc_width + cx] && inside_new) ? 1 : 0;
            }
        }
    }

    int min_x = doc_width, min_y = doc_height, max_x = -1, max_y = -1;
    int count = 0;
    for (int cy = 0; cy < (int)doc_height; cy++) {
        for (int cx = 0; cx < (int)doc_width; cx++) {
            if (temp[cy * doc_width + cx]) {
                count++;
                if (cx < min_x) min_x = cx;
                if (cx > max_x) max_x = cx;
                if (cy < min_y) min_y = cy;
                if (cy > max_y) max_y = cy;
            }
        }
    }

    if (count == 0 || max_x < min_x || max_y < min_y) {
        w_select_clear();
        return;
    }

    int result_w = max_x - min_x + 1;
    int result_h = max_y - min_y + 1;
    if (!w_get_clip_mask_buffer((uint32_t)result_w * (uint32_t)result_h)) return;
    clip_active = 1;
    clip_has_mask = 1;
    clip_x = min_x;
    clip_y = min_y;
    clip_w = result_w;
    clip_h = result_h;
    for (int cy = 0; cy < clip_h; cy++) {
        for (int cx = 0; cx < clip_w; cx++) {
            clip_mask_ptr[cy * clip_w + cx] = temp[(clip_y + cy) * doc_width + (clip_x + cx)];
        }
    }
}

W_EXPORT void w_select_all(int32_t op_mode) {
    w_select_rect(0, 0, doc_width, doc_height, op_mode);
}

W_EXPORT int32_t w_select_wand(int32_t layer_idx, int32_t seed_x, int32_t seed_y, int32_t tolerance, int32_t contiguous, int32_t op_mode) {
    init_surface_if_needed();
    int l_idx = (layer_idx >= 0 && layer_idx < layer_count && layers[layer_idx].in_use) ? layer_idx : active_layer;
    if (l_idx < 0 || l_idx >= layer_count || !layers[l_idx].in_use || !layers[l_idx].pixels) return 0;

    layer_t *l = &layers[l_idx];
    int lw = l->width, lh = l->height;
    if (seed_x < 0 || seed_x >= lw || seed_y < 0 || seed_y >= lh) return 0;

    uint64_t layer_pixel_count = (uint64_t)lw * (uint64_t)lh;
    uint64_t doc_pixel_count = (uint64_t)doc_width * (uint64_t)doc_height;
    if (layer_pixel_count == 0 || doc_pixel_count == 0 ||
        layer_pixel_count > UINT32_MAX / sizeof(int32_t) || layer_pixel_count > INT32_MAX ||
        doc_pixel_count > UINT32_MAX) return 0;
    uint32_t layer_pixels = (uint32_t)layer_pixel_count;
    uint32_t doc_pixels = (uint32_t)doc_pixel_count;
    if (!ensure_wand_buffer((void**)&wand_mask_buffer, &wand_mask_capacity, layer_pixels) ||
        !ensure_wand_buffer((void**)&selection_work_a, &selection_work_a_capacity, doc_pixels) ||
        (contiguous && (!ensure_wand_buffer((void**)&wand_visited_buffer, &wand_visited_capacity, layer_pixels) ||
                        !ensure_wand_buffer((void**)&wand_queue_buffer, &wand_queue_capacity, layer_pixels * sizeof(int32_t))))) {
        return 0;
    }

    uint32_t *pix = l->pixels;
    uint32_t seed_color = pix[seed_y * lw + seed_x];

    uint8_t *wand_mask = wand_mask_buffer;
    for (uint32_t i = 0; i < layer_pixels; i++) wand_mask[i] = 0;

    if (contiguous) {
        int head = 0, tail = 0;
        int max_q = (int)layer_pixels;
        int *q = (int*)wand_queue_buffer;
        uint8_t *visited = wand_visited_buffer;
        for (uint32_t i = 0; i < layer_pixels; i++) visited[i] = 0;

        q[tail++] = seed_y * lw + seed_x;
        visited[seed_y * lw + seed_x] = 1;

        while (head < tail) {
            int idx = q[head++];
            int cx = idx % lw, cy = idx / lw;

            if (color_match_rgba_distance(pix[idx], seed_color, tolerance)) {
                wand_mask[idx] = 1;

                if (cx > 0 && !visited[idx - 1]) { visited[idx - 1] = 1; q[tail++] = idx - 1; }
                if (cx < lw - 1 && !visited[idx + 1]) { visited[idx + 1] = 1; q[tail++] = idx + 1; }
                if (cy > 0 && !visited[idx - lw]) { visited[idx - lw] = 1; q[tail++] = idx - lw; }
                if (cy < lh - 1 && !visited[idx + lw]) { visited[idx + lw] = 1; q[tail++] = idx + lw; }
            }
        }
    } else {
        for (int y = 0; y < lh; y++) {
            for (int x = 0; x < lw; x++) {
                if (color_match_rgba_distance(pix[y * lw + x], seed_color, tolerance)) {
                    wand_mask[y * lw + x] = 1;
                }
            }
        }
    }

    uint32_t wand_match_count = 0;
    for (uint32_t i = 0; i < layer_pixels; i++) wand_match_count += wand_mask[i] != 0;

    uint8_t *temp = selection_work_a;
    for (uint32_t i = 0; i < doc_pixels; i++) temp[i] = 0;

    if (op_mode != W_SEL_REPLACE && clip_active) {
        for (int cy = 0; cy < clip_h; cy++) {
            for (int cx = 0; cx < clip_w; cx++) {
                int dx = clip_x + cx;
                int dy = clip_y + cy;
                if (dx >= 0 && dx < (int)doc_width && dy >= 0 && dy < (int)doc_height) {
                    temp[dy * doc_width + dx] = (clip_has_mask) ? clip_mask_ptr[cy * clip_w + cx] : 1;
                }
            }
        }
    }

    for (int ly = 0; ly < lh; ly++) {
        for (int lx = 0; lx < lw; lx++) {
            int dx = l->x + lx;
            int dy = l->y + ly;
            if (dx >= 0 && dx < (int)doc_width && dy >= 0 && dy < (int)doc_height) {
                uint8_t w_val = wand_mask[ly * lw + lx];
                if (op_mode == W_SEL_REPLACE) {
                    temp[dy * doc_width + dx] = w_val;
                } else if (op_mode == W_SEL_ADD) {
                    if (w_val) temp[dy * doc_width + dx] = 1;
                } else if (op_mode == W_SEL_SUB) {
                    if (w_val) temp[dy * doc_width + dx] = 0;
                } else if (op_mode == W_SEL_INTERSECT) {
                    temp[dy * doc_width + dx] = (temp[dy * doc_width + dx] && w_val) ? 1 : 0;
                }
            }
        }
    }

    // Intersection is bounded by the wand result, including pixels outside
    // an offset or smaller source layer. The previous selection must not
    // survive beyond the layer's raster bounds.
    if (op_mode == W_SEL_INTERSECT) {
        int layer_left = l->x;
        int layer_top = l->y;
        int layer_right = l->x + lw;
        int layer_bottom = l->y + lh;
        for (int y = 0; y < (int)doc_height; y++) {
            for (int x = 0; x < (int)doc_width; x++) {
                if (x < layer_left || x >= layer_right || y < layer_top || y >= layer_bottom) {
                    temp[y * doc_width + x] = 0;
                }
            }
        }
    }

    int min_x = doc_width, min_y = doc_height, max_x = -1, max_y = -1;
    int count = 0;
    for (int cy = 0; cy < (int)doc_height; cy++) {
        for (int cx = 0; cx < (int)doc_width; cx++) {
            if (temp[cy * doc_width + cx]) {
                count++;
                if (cx < min_x) min_x = cx;
                if (cx > max_x) max_x = cx;
                if (cy < min_y) min_y = cy;
                if (cy > max_y) max_y = cy;
            }
        }
    }

    if (count == 0 || max_x < min_x || max_y < min_y) {
        // An empty wand result is a no-op for union/subtract. A non-empty
        // subtract that removes the whole selection still clears it.
        if (wand_match_count == 0 && (op_mode == W_SEL_ADD || op_mode == W_SEL_SUB)) return 0;
        w_select_clear();
        return 0;
    }

    int result_w = max_x - min_x + 1;
    int result_h = max_y - min_y + 1;
    if (!w_get_clip_mask_buffer((uint32_t)result_w * (uint32_t)result_h)) return 0;
    clip_active = 1;
    clip_has_mask = 1;
    clip_x = min_x;
    clip_y = min_y;
    clip_w = result_w;
    clip_h = result_h;
    for (int cy = 0; cy < clip_h; cy++) {
        for (int cx = 0; cx < clip_w; cx++) {
            clip_mask_ptr[cy * clip_w + cx] = temp[(clip_y + cy) * doc_width + (clip_x + cx)];
        }
    }
    return count;
}

W_EXPORT void w_select_lasso(const int32_t *points_xy, int32_t point_count, int32_t op_mode) {
    init_surface_if_needed();
    if (!points_xy || point_count < 3) return;

    int p_min_x = doc_width, p_min_y = doc_height, p_max_x = -1, p_max_y = -1;
    for (int i = 0; i < point_count; i++) {
        int px = points_xy[i * 2 + 0];
        int py = points_xy[i * 2 + 1];
        if (px < p_min_x) p_min_x = px;
        if (px > p_max_x) p_max_x = px;
        if (py < p_min_y) p_min_y = py;
        if (py > p_max_y) p_max_y = py;
    }

    int x0 = p_min_x < 0 ? 0 : p_min_x;
    int y0 = p_min_y < 0 ? 0 : p_min_y;
    int x1 = (p_max_x >= (int)doc_width) ? (int)doc_width - 1 : p_max_x;
    int y1 = (p_max_y >= (int)doc_height) ? (int)doc_height - 1 : p_max_y;
    if (x1 < x0 || y1 < y0) return;

    uint64_t doc_pixel_count = (uint64_t)doc_width * doc_height;
    if (doc_pixel_count == 0 || doc_pixel_count > UINT32_MAX ||
        !ensure_wand_buffer((void**)&selection_work_a, &selection_work_a_capacity, (uint32_t)doc_pixel_count) ||
        !ensure_wand_buffer((void**)&selection_work_b, &selection_work_b_capacity, (uint32_t)doc_pixel_count)) return;
    uint32_t doc_pixels = (uint32_t)doc_pixel_count;
    uint8_t *lasso_mask = selection_work_a;
    for (uint32_t i = 0; i < doc_pixels; i++) lasso_mask[i] = 0;

    for (int y = y0; y <= y1; y++) {
        for (int x = x0; x <= x1; x++) {
            int inside = 0;
            for (int i = 0, j = point_count - 1; i < point_count; j = i++) {
                int xi = points_xy[i * 2 + 0], yi = points_xy[i * 2 + 1];
                int xj = points_xy[j * 2 + 0], yj = points_xy[j * 2 + 1];
                int intersect = ((yi > y) != (yj > y)) && (x < (xj - xi) * (y - yi) / ((yj - yi) ? (yj - yi) : 1) + xi);
                if (intersect) inside = !inside;
            }
            if (inside) lasso_mask[y * doc_width + x] = 1;
        }
    }

    uint8_t *temp = selection_work_b;
    for (uint32_t i = 0; i < doc_pixels; i++) temp[i] = 0;

    if (op_mode != W_SEL_REPLACE && clip_active) {
        for (int cy = 0; cy < clip_h; cy++) {
            for (int cx = 0; cx < clip_w; cx++) {
                int dx = clip_x + cx;
                int dy = clip_y + cy;
                if (dx >= 0 && dx < (int)doc_width && dy >= 0 && dy < (int)doc_height) {
                    temp[dy * doc_width + dx] = (clip_has_mask) ? clip_mask_ptr[cy * clip_w + cx] : 1;
                }
            }
        }
    }

    int min_x = doc_width, min_y = doc_height, max_x = -1, max_y = -1;
    int count = 0;
    for (int y = 0; y < (int)doc_height; y++) {
        for (int x = 0; x < (int)doc_width; x++) {
            uint8_t l_val = lasso_mask[y * doc_width + x];
            if (op_mode == W_SEL_REPLACE) temp[y * doc_width + x] = l_val;
            else if (op_mode == W_SEL_ADD) { if (l_val) temp[y * doc_width + x] = 1; }
            else if (op_mode == W_SEL_SUB) { if (l_val) temp[y * doc_width + x] = 0; }
            else if (op_mode == W_SEL_INTERSECT) temp[y * doc_width + x] = (temp[y * doc_width + x] && l_val) ? 1 : 0;

            if (temp[y * doc_width + x]) {
                count++;
                if (x < min_x) min_x = x;
                if (x > max_x) max_x = x;
                if (y < min_y) min_y = y;
                if (y > max_y) max_y = y;
            }
        }
    }

    if (count == 0 || max_x < min_x || max_y < min_y) {
        w_select_clear();
        return;
    }

    int result_w = max_x - min_x + 1;
    int result_h = max_y - min_y + 1;
    if (!w_get_clip_mask_buffer((uint32_t)result_w * (uint32_t)result_h)) return;
    clip_active = 1;
    clip_has_mask = 1;
    clip_x = min_x;
    clip_y = min_y;
    clip_w = result_w;
    clip_h = result_h;
    for (int cy = 0; cy < clip_h; cy++) {
        for (int cx = 0; cx < clip_w; cx++) {
            clip_mask_ptr[cy * clip_w + cx] = temp[(clip_y + cy) * doc_width + (clip_x + cx)];
        }
    }
}

W_EXPORT void w_select_ellipse(int32_t cx, int32_t cy, int32_t rx, int32_t ry, int32_t op_mode) {
    init_surface_if_needed();
    if (rx <= 0 || ry <= 0 || doc_width == 0 || doc_height == 0) {
        if (op_mode == W_SEL_REPLACE || op_mode == W_SEL_INTERSECT) w_select_clear();
        return;
    }

    int64_t left = (int64_t)cx - rx, top = (int64_t)cy - ry;
    int64_t right = (int64_t)cx + rx, bottom = (int64_t)cy + ry;
    int x0 = left < 0 ? 0 : (int)left;
    int y0 = top < 0 ? 0 : (int)top;
    int x1 = right >= (int64_t)doc_width ? (int)doc_width - 1 : (int)right;
    int y1 = bottom >= (int64_t)doc_height ? (int)doc_height - 1 : (int)bottom;
    if (x1 < x0 || y1 < y0) {
        if (op_mode == W_SEL_REPLACE || op_mode == W_SEL_INTERSECT) w_select_clear();
        return;
    }

    uint64_t doc_pixel_count = (uint64_t)doc_width * doc_height;
    if (doc_pixel_count == 0 || doc_pixel_count > UINT32_MAX) return;
    uint32_t doc_size = (uint32_t)doc_pixel_count;
    if (!ensure_wand_buffer((void**)&selection_work_a, &selection_work_a_capacity, doc_size) ||
        !ensure_wand_buffer((void**)&selection_work_b, &selection_work_b_capacity, doc_size)) return;
    uint8_t *ellipse_mask = selection_work_a;
    uint8_t *temp = selection_work_b;
    canvas_clear_bytes(ellipse_mask, doc_size);
    canvas_clear_bytes(temp, doc_size);

    int64_t rx2 = (int64_t)rx * rx;
    int64_t ry2 = (int64_t)ry * ry;
    int64_t denom = rx2 * ry2;
    for (int py = y0; py <= y1; py++) {
        int64_t dy = (int64_t)py - cy;
        for (int px = x0; px <= x1; px++) {
            int64_t dx = (int64_t)px - cx;
            if (dx * dx * ry2 + dy * dy * rx2 <= denom) {
                ellipse_mask[(uint32_t)py * doc_width + (uint32_t)px] = 1;
            }
        }
    }

    if (op_mode != W_SEL_REPLACE && clip_active) {
        for (int sy = 0; sy < clip_h; sy++) for (int sx = 0; sx < clip_w; sx++) {
            int dx = clip_x + sx, dy = clip_y + sy;
            if (dx >= 0 && dx < (int)doc_width && dy >= 0 && dy < (int)doc_height) {
                temp[(uint32_t)dy * doc_width + (uint32_t)dx] = clip_has_mask ? clip_mask_ptr[sy * clip_w + sx] : 1;
            }
        }
    }

    int min_x = (int)doc_width, min_y = (int)doc_height, max_x = -1, max_y = -1;
    for (uint32_t i = 0; i < doc_size; i++) {
        uint8_t inside = ellipse_mask[i];
        if (op_mode == W_SEL_REPLACE) temp[i] = inside;
        else if (op_mode == W_SEL_ADD) { if (inside) temp[i] = 1; }
        else if (op_mode == W_SEL_SUB) { if (inside) temp[i] = 0; }
        else if (op_mode == W_SEL_INTERSECT) temp[i] = (temp[i] && inside) ? 1 : 0;
        if (temp[i]) {
            int px = (int)(i % doc_width), py = (int)(i / doc_width);
            if (px < min_x) min_x = px;
            if (px > max_x) max_x = px;
            if (py < min_y) min_y = py;
            if (py > max_y) max_y = py;
        }
    }
    if (max_x < min_x || max_y < min_y) {
        w_select_clear();
        return;
    }

    int result_w = max_x - min_x + 1;
    int result_h = max_y - min_y + 1;
    if (!w_get_clip_mask_buffer((uint32_t)result_w * (uint32_t)result_h)) return;
    clip_active = 1;
    clip_has_mask = 1;
    clip_x = min_x;
    clip_y = min_y;
    clip_w = result_w;
    clip_h = result_h;
    for (int py = 0; py < clip_h; py++) for (int px = 0; px < clip_w; px++) {
        clip_mask_ptr[py * clip_w + px] = temp[(uint32_t)(clip_y + py) * doc_width + (uint32_t)(clip_x + px)];
    }
}

W_EXPORT void w_select_apply_mask(const uint8_t *mask, int32_t x, int32_t y, int32_t w, int32_t h, int32_t op_mode) {
    init_surface_if_needed();
    if (!mask || w <= 0 || h <= 0 || doc_width == 0 || doc_height == 0) return;
    uint64_t doc_pixel_count = (uint64_t)doc_width * doc_height;
    if (doc_pixel_count == 0 || doc_pixel_count > UINT32_MAX) return;
    uint32_t doc_size = (uint32_t)doc_pixel_count;
    if (!ensure_wand_buffer((void**)&selection_work_b, &selection_work_b_capacity, doc_size)) return;
    uint8_t *result = selection_work_b;
    canvas_clear_bytes(result, doc_size);

    if (op_mode != W_SEL_REPLACE && clip_active && clip_mask_ptr) {
        for (int sy = 0; sy < clip_h; sy++) for (int sx = 0; sx < clip_w; sx++) {
            int dx = clip_x + sx, dy = clip_y + sy;
            if (dx >= 0 && dx < (int)doc_width && dy >= 0 && dy < (int)doc_height) {
                result[(uint32_t)dy * doc_width + (uint32_t)dx] = clip_has_mask ? clip_mask_ptr[sy * clip_w + sx] : 1;
            }
        }
    }

    int x0 = x < 0 ? 0 : x;
    int y0 = y < 0 ? 0 : y;
    int x1 = (int64_t)x + w > (int64_t)doc_width ? (int)doc_width : x + w;
    int y1 = (int64_t)y + h > (int64_t)doc_height ? (int)doc_height : y + h;
    for (int dy = y0; dy < y1; dy++) for (int dx = x0; dx < x1; dx++) {
        uint8_t selected = mask[(dy - y) * w + (dx - x)] != 0;
        uint32_t index = (uint32_t)dy * doc_width + (uint32_t)dx;
        if (op_mode == W_SEL_REPLACE) result[index] = selected;
        else if (op_mode == W_SEL_ADD) { if (selected) result[index] = 1; }
        else if (op_mode == W_SEL_SUB) { if (selected) result[index] = 0; }
        else if (op_mode == W_SEL_INTERSECT) result[index] = (result[index] && selected) ? 1 : 0;
    }

    int min_x = (int)doc_width, min_y = (int)doc_height, max_x = -1, max_y = -1;
    for (uint32_t i = 0; i < doc_size; i++) if (result[i]) {
        int px = (int)(i % doc_width), py = (int)(i / doc_width);
        if (px < min_x) min_x = px;
        if (px > max_x) max_x = px;
        if (py < min_y) min_y = py;
        if (py > max_y) max_y = py;
    }
    if (max_x < min_x || max_y < min_y) { w_select_clear(); return; }
    int result_w = max_x - min_x + 1;
    int result_h = max_y - min_y + 1;
    if (!w_get_clip_mask_buffer((uint32_t)result_w * (uint32_t)result_h)) return;
    clip_active = 1;
    clip_has_mask = 1;
    clip_x = min_x; clip_y = min_y;
    clip_w = result_w;
    clip_h = result_h;
    for (int py = 0; py < clip_h; py++) for (int px = 0; px < clip_w; px++) {
        clip_mask_ptr[py * clip_w + px] = result[(uint32_t)(clip_y + py) * doc_width + (uint32_t)(clip_x + px)];
    }
}

W_EXPORT void w_select_brush(const int32_t *points_xy, int32_t point_count, int32_t radius, int32_t op_mode) {
    init_surface_if_needed();
    if (!points_xy || point_count <= 0 || doc_width == 0 || doc_height == 0) return;

    uint64_t doc_pixel_count = (uint64_t)doc_width * doc_height;
    if (doc_pixel_count == 0 || doc_pixel_count > UINT32_MAX) return;
    uint32_t doc_size = (uint32_t)doc_pixel_count;
    if (!ensure_wand_buffer((void**)&selection_work_a, &selection_work_a_capacity, doc_size)) return;
    uint8_t *stroke_mask = selection_work_a;
    canvas_clear_bytes(stroke_mask, doc_size);

    int r = radius < 1 ? 1 : radius;
    int max_radius = (int)(doc_width > doc_height ? doc_width : doc_height);
    if (r > max_radius) r = max_radius;
    int64_t r2 = (int64_t)r * r;
    int segment_count = point_count > 1 ? point_count - 1 : 1;
    for (int segment = 0; segment < segment_count; segment++) {
        double x0 = points_xy[segment * 2];
        double y0 = points_xy[segment * 2 + 1];
        double x1 = point_count > 1 ? points_xy[(segment + 1) * 2] : x0;
        double y1 = point_count > 1 ? points_xy[(segment + 1) * 2 + 1] : y0;
        double dx = x1 - x0, dy = y1 - y0;
        double length = __builtin_sqrt(dx * dx + dy * dy);
        int stamps = (int)__builtin_ceil(length / (double)(r > 1 ? r : 1));
        if (stamps < 1) stamps = 1;
        for (int stamp = 0; stamp <= stamps; stamp++) {
            double t = (double)stamp / (double)stamps;
            int cx = (int)((x0 + dx*t) + ((x0 + dx*t) >= 0 ? 0.5 : -0.5));
            int cy = (int)((y0 + dy*t) + ((y0 + dy*t) >= 0 ? 0.5 : -0.5));
            int left = cx - r, right = cx + r;
            int top = cy - r, bottom = cy + r;
            if (left < 0) left = 0;
            if (top < 0) top = 0;
            if (right >= (int)doc_width) right = (int)doc_width - 1;
            if (bottom >= (int)doc_height) bottom = (int)doc_height - 1;
            for (int py = top; py <= bottom; py++) {
                int64_t oy = (int64_t)py - cy;
                for (int px = left; px <= right; px++) {
                    int64_t ox = (int64_t)px - cx;
                    if (ox * ox + oy * oy <= r2) stroke_mask[(uint32_t)py * doc_width + (uint32_t)px] = 1;
                }
            }
        }
    }

    w_select_apply_mask(stroke_mask, 0, 0, (int32_t)doc_width, (int32_t)doc_height, op_mode);
}

W_EXPORT void w_select_invert(void) {
    init_surface_if_needed();
    if (!ensure_doc_mask_buffer()) return;

    uint64_t doc_pixel_count = (uint64_t)doc_width * doc_height;
    if (doc_pixel_count == 0 || doc_pixel_count > UINT32_MAX ||
        !ensure_wand_buffer((void**)&selection_work_a, &selection_work_a_capacity, (uint32_t)doc_pixel_count)) return;
    uint32_t doc_pixels = (uint32_t)doc_pixel_count;
    uint8_t *temp = selection_work_a;
    for (uint32_t i = 0; i < doc_pixels; i++) temp[i] = 1;

    if (clip_active) {
        for (int cy = 0; cy < clip_h; cy++) {
            for (int cx = 0; cx < clip_w; cx++) {
                int dx = clip_x + cx;
                int dy = clip_y + cy;
                if (dx >= 0 && dx < (int)doc_width && dy >= 0 && dy < (int)doc_height) {
                    uint8_t v = (clip_has_mask) ? clip_mask_ptr[cy * clip_w + cx] : 1;
                    temp[dy * doc_width + dx] = v ? 0 : 1;
                }
            }
        }
    }

    int min_x = doc_width, min_y = doc_height, max_x = -1, max_y = -1;
    int count = 0;
    for (int y = 0; y < (int)doc_height; y++) {
        for (int x = 0; x < (int)doc_width; x++) {
            if (temp[y * doc_width + x]) {
                count++;
                if (x < min_x) min_x = x;
                if (x > max_x) max_x = x;
                if (y < min_y) min_y = y;
                if (y > max_y) max_y = y;
            }
        }
    }

    if (count == 0 || max_x < min_x || max_y < min_y) {
        w_select_clear();
        return;
    }

    int result_w = max_x - min_x + 1;
    int result_h = max_y - min_y + 1;
    if (!w_get_clip_mask_buffer((uint32_t)result_w * (uint32_t)result_h)) return;
    clip_active = 1;
    clip_has_mask = 1;
    clip_x = min_x;
    clip_y = min_y;
    clip_w = result_w;
    clip_h = result_h;
    for (int cy = 0; cy < clip_h; cy++) {
        for (int cx = 0; cx < clip_w; cx++) {
            clip_mask_ptr[cy * clip_w + cx] = temp[(clip_y + cy) * doc_width + (clip_x + cx)];
        }
    }
}

W_EXPORT void w_select_feather(int32_t radius) {
    if (!clip_active || !clip_has_mask || radius <= 0 || !clip_mask_ptr) return;
    int r = radius > 16 ? 16 : radius;
    int w = clip_w, h = clip_h;
    uint64_t selection_pixel_count = (uint64_t)w * h;
    if (selection_pixel_count == 0 || selection_pixel_count > UINT32_MAX ||
        !ensure_wand_buffer((void**)&selection_work_a, &selection_work_a_capacity, (uint32_t)selection_pixel_count)) return;
    uint8_t *src = selection_work_a;
    for (int i = 0; i < w * h; i++) src[i] = clip_mask_ptr[i];

    for (int y = 0; y < h; y++) {
        for (int x = 0; x < w; x++) {
            int sum = 0, count = 0;
            for (int dy = -r; dy <= r; dy++) {
                int ny = y + dy;
                if (ny >= 0 && ny < h) {
                    for (int dx = -r; dx <= r; dx++) {
                        int nx = x + dx;
                        if (nx >= 0 && nx < w) {
                            sum += src[ny * w + nx];
                            count++;
                        }
                    }
                }
            }
            clip_mask_ptr[y * w + x] = (count > 0 && (sum * 2) >= count) ? 1 : 0;
        }
    }
}

W_EXPORT int32_t w_select_get_info(int32_t *out_6words) {
    if (!out_6words) return 0;
    out_6words[0] = clip_active;
    out_6words[1] = clip_x;
    out_6words[2] = clip_y;
    out_6words[3] = clip_w;
    out_6words[4] = clip_h;
    out_6words[5] = clip_has_mask;
    return 1;
}

W_EXPORT int32_t w_select_get_mask_info(int32_t *out_6words) {
    return w_select_get_info(out_6words);
}

W_EXPORT uint8_t *w_select_get_mask_ptr(void) {
    return clip_mask_ptr;
}

W_EXPORT int32_t w_select_get_mask(uint8_t *out_mask, uint32_t max_bytes) {
    if (!out_mask || !clip_has_mask || !clip_mask_ptr) return 0;
    uint32_t size = (uint32_t)(clip_w * clip_h);
    if (size > max_bytes) size = max_bytes;
    for (uint32_t i = 0; i < size; i++) {
        out_mask[i] = clip_mask_ptr[i];
    }
    return (int32_t)size;
}

/* =========================================================================
 * Native Layer Free Transform & Flip Engine Implementation
 * ========================================================================= */

W_EXPORT void w_layer_flip_h(int32_t layer_idx) {
    init_surface_if_needed();
    int idx = (layer_idx >= 0 && layer_idx < layer_count && layers[layer_idx].in_use) ? layer_idx : active_layer;
    if (idx < 0 || idx >= layer_count || !layers[idx].in_use || !layers[idx].pixels) return;
    layer_t *l = &layers[idx];
    int w = l->width, h = l->height;
    uint32_t *pix = l->pixels;
    for (int y = 0; y < h; y++) {
        int row = y * w;
        for (int x = 0; x < w / 2; x++) {
            uint32_t tmp = pix[row + x];
            pix[row + x] = pix[row + (w - 1 - x)];
            pix[row + (w - 1 - x)] = tmp;
        }
    }
    force_composite();
}

W_EXPORT void w_layer_flip_v(int32_t layer_idx) {
    init_surface_if_needed();
    int idx = (layer_idx >= 0 && layer_idx < layer_count && layers[layer_idx].in_use) ? layer_idx : active_layer;
    if (idx < 0 || idx >= layer_count || !layers[idx].in_use || !layers[idx].pixels) return;
    layer_t *l = &layers[idx];
    int w = l->width, h = l->height;
    uint32_t *pix = l->pixels;
    for (int y = 0; y < h / 2; y++) {
        int r1 = y * w;
        int r2 = (h - 1 - y) * w;
        for (int x = 0; x < w; x++) {
            uint32_t tmp = pix[r1 + x];
            pix[r1 + x] = pix[r2 + x];
            pix[r2 + x] = tmp;
        }
    }
    force_composite();
}

W_EXPORT int32_t w_layer_transform(int32_t src_layer_idx, int32_t dst_layer_idx, int32_t dx, int32_t dy, int32_t scale_x_pct, int32_t scale_y_pct, int32_t rot_deg, int32_t skew_x, int32_t bilinear) {
    init_surface_if_needed();
    int s_idx = (src_layer_idx >= 0 && src_layer_idx < layer_count && layers[src_layer_idx].in_use) ? src_layer_idx : active_layer;
    int d_idx = (dst_layer_idx >= 0 && dst_layer_idx < layer_count && layers[dst_layer_idx].in_use) ? dst_layer_idx : s_idx;
    if (s_idx < 0 || s_idx >= layer_count || !layers[s_idx].in_use || !layers[s_idx].pixels) return 0;
    if (d_idx < 0 || d_idx >= layer_count || !layers[d_idx].in_use || !layers[d_idx].pixels) return 0;

    layer_t *sl = &layers[s_idx];
    layer_t *dl = &layers[d_idx];
    int sw = sl->width, sh = sl->height;
    int dw = dl->width, dh = dl->height;

    uint32_t *src_copy = (uint32_t*)canvas_alloc(sw * sh * 4);
    for (int i = 0; i < sw * sh; i++) src_copy[i] = sl->pixels[i];

    uint32_t *dst_pix = dl->pixels;
    for (int i = 0; i < dw * dh; i++) dst_pix[i] = 0;

    int sx_pct = (scale_x_pct != 0) ? scale_x_pct : 100;
    int sy_pct = (scale_y_pct != 0) ? scale_y_pct : 100;

    int sin_val = 0, cos_val = 1024;
    w_sincos_deg(rot_deg, &sin_val, &cos_val);

    int cx_dst = dw / 2 + dx;
    int cy_dst = dh / 2 + dy;
    int cx_src = sw / 2;
    int cy_src = sh / 2;

    for (int y = 0; y < dh; y++) {
        int off_y = y - cy_dst;
        for (int x = 0; x < dw; x++) {
            int off_x = x - cx_dst;

            int rx = (cos_val * off_x + sin_val * off_y) / 1024;
            int ry = (-sin_val * off_x + cos_val * off_y) / 1024;

            rx = (rx * 100) / sx_pct;
            ry = (ry * 100) / sy_pct;

            if (skew_x != 0) rx -= (ry * skew_x) / 100;

            int orig_x = cx_src + rx;
            int orig_y = cy_src + ry;

            if (orig_x >= 0 && orig_x < sw && orig_y >= 0 && orig_y < sh) {
                if (bilinear && orig_x < sw - 1 && orig_y < sh - 1) {
                    dst_pix[y * dw + x] = src_copy[orig_y * sw + orig_x];
                } else {
                    dst_pix[y * dw + x] = src_copy[orig_y * sw + orig_x];
                }
            }
        }
    }

    force_composite();
    return 1;
}

/* =========================================================================
 * Native Procedural Brush Tip Generator Implementation
 * ========================================================================= */

W_EXPORT int32_t w_generate_brush_tip(int32_t shape_type, int32_t width, int32_t height, uint8_t *out_alpha_buffer) {
    if (!out_alpha_buffer || width <= 0 || height <= 0) return 0;
    int cx = width / 2, cy = height / 2;
    int max_r = (width < height ? width : height) / 2;

    for (int y = 0; y < height; y++) {
        int dy = y - cy;
        for (int x = 0; x < width; x++) {
            int dx = x - cx;
            int idx = y * width + x;
            uint8_t a = 0;

            switch (shape_type) {
                case W_TIP_CIRCLE: {
                    int dist_sq = dx * dx + dy * dy;
                    if (dist_sq <= max_r * max_r) {
                        int d = w_isqrt(dist_sq);
                        int falloff = max_r > 0 ? (255 * (max_r - d)) / max_r : 255;
                        a = (falloff > 255) ? 255 : (falloff < 0 ? 0 : falloff);
                    }
                    break;
                }
                case W_TIP_SQUARE: {
                    a = 255;
                    break;
                }
                case W_TIP_CHISEL: {
                    if (y >= height * 3 / 8 && y < height * 5 / 8) a = 255;
                    break;
                }
                case W_TIP_BRISTLE: {
                    int b1 = (dx >= -10 && dx <= -4);
                    int b2 = (dx >= -3 && dx <= 3);
                    int b3 = (dx >= 4 && dx <= 10);
                    int abs_y = dy < 0 ? -dy : dy;
                    if ((b1 || b2 || b3) && abs_y <= max_r * 4 / 5) {
                        int v = 255 - (abs_y * 200) / max_r;
                        a = v > 0 ? v : 0;
                    }
                    break;
                }
                case W_TIP_RAKE: {
                    int strand = (x % 11 <= 2) && x >= 4 && x <= width - 4;
                    int abs_y = dy < 0 ? -dy : dy;
                    if (strand && abs_y <= max_r * 4 / 5) {
                        int v = 255 - (abs_y * 180) / max_r;
                        a = v > 0 ? v : 0;
                    }
                    break;
                }
                case W_TIP_CHARCOAL: {
                    int dist_sq = dx * dx + dy * dy;
                    if (dist_sq <= max_r * max_r) {
                        int noise = ((x * 179 + y * 283) ^ (x * y * 7)) & 0xFF;
                        if (noise > 70) a = noise;
                    }
                    break;
                }
                case W_TIP_DAGGER: {
                    int w_at_y = (y * width) / height;
                    int abs_x = dx < 0 ? -dx : dx;
                    if (abs_x <= w_at_y / 2 && y >= 4 && y <= height - 4) a = 255;
                    break;
                }
                default:
                    a = 255;
                    break;
            }
            out_alpha_buffer[idx] = a;
        }
    }
    return 1;
}

/* =========================================================================
 * Animation Engine, Timeline, IK Solver, Mesh Warp & Camera Implementation
 * ========================================================================= */

#define MAX_ANIM_TRACKS 64
#define MAX_ANIM_KEYFRAMES 128
#define MAX_ARMATURES 16
#define MAX_BONES 64
#define MAX_MESHES 16
#define MAX_MESH_VERTICES 256
#define MAX_SYMBOLS 32
#define MAX_SYM_INSTANCES 64

typedef struct {
    int32_t frame;
    int32_t duration;
    int32_t tween_type;
    int32_t x;
    int32_t y;
    int32_t scale_x_pct;
    int32_t scale_y_pct;
    int32_t rot_deg;
    int32_t opacity;
    int32_t z_depth;
} w_anim_keyframe_t;

typedef struct {
    int32_t in_use;
    int32_t track_type;
    int32_t target_layer_idx;
    int32_t keyframe_count;
    w_anim_keyframe_t keyframes[MAX_ANIM_KEYFRAMES];
} w_anim_track_t;

static int32_t g_anim_total_frames = 60;
static int32_t g_anim_fps = 24;
static int32_t g_anim_current_frame = 0;
static int32_t g_anim_track_count = 0;
static w_anim_track_t g_anim_tracks[MAX_ANIM_TRACKS] = {0};

/* Onion Skinning */
static int32_t g_onion_enabled = 0;
static int32_t g_onion_prev = 1;
static int32_t g_onion_next = 1;
static int32_t g_onion_alpha = 64;

/* Multiplane Camera */
static struct {
    int32_t x;
    int32_t y;
    int32_t z;
    int32_t zoom_pct;
    int32_t rot_deg;
} g_anim_camera = {0, 0, 0, 100, 0};

/* Armature & Bones */
typedef struct {
    int32_t id;
    int32_t in_use;
    int32_t parent_id;
    int32_t length;
    int32_t rel_angle_deg;
    int32_t world_x0;
    int32_t world_y0;
    int32_t world_x1;
    int32_t world_y1;
    int32_t world_angle_deg;
} w_anim_bone_t;

typedef struct {
    int32_t id;
    int32_t in_use;
    int32_t root_x;
    int32_t root_y;
    int32_t bone_count;
    w_anim_bone_t bones[MAX_BONES];
} w_anim_armature_t;

static int32_t g_armature_count = 0;
static w_anim_armature_t g_armatures[MAX_ARMATURES] = {0};

/* 2D Mesh Warp */
typedef struct {
    int32_t x;
    int32_t y;
    int32_t orig_x;
    int32_t orig_y;
    int32_t bound_arm_id;
    int32_t bound_bone_id;
    int32_t bone_weight;
} w_mesh_vertex_t;

typedef struct {
    int32_t id;
    int32_t in_use;
    int32_t width;
    int32_t height;
    int32_t cols;
    int32_t rows;
    int32_t vertex_count;
    w_mesh_vertex_t vertices[MAX_MESH_VERTICES];
} w_anim_mesh_t;

static int32_t g_mesh_count = 0;
static w_anim_mesh_t g_meshes[MAX_MESHES] = {0};

/* Symbols */
typedef struct {
    int32_t id;
    int32_t in_use;
    int32_t total_frames;
    int32_t loop_mode;
} w_anim_symbol_t;

typedef struct {
    int32_t in_use;
    int32_t sym_id;
    int32_t parent_track_idx;
    int32_t start_frame;
} w_anim_sym_instance_t;

static int32_t g_symbol_count = 0;
static w_anim_symbol_t g_symbols[MAX_SYMBOLS] = {0};
static int32_t g_sym_inst_count = 0;
static w_anim_sym_instance_t g_sym_instances[MAX_SYM_INSTANCES] = {0};

W_EXPORT void w_anim_init(int32_t total_frames, int32_t fps) {
    g_anim_total_frames = (total_frames > 0) ? total_frames : 60;
    g_anim_fps = (fps > 0) ? fps : 24;
    g_anim_current_frame = 0;
    g_anim_track_count = 0;
    for (int i = 0; i < MAX_ANIM_TRACKS; i++) {
        g_anim_tracks[i].in_use = 0;
        g_anim_tracks[i].keyframe_count = 0;
    }
}

W_EXPORT int32_t w_anim_get_total_frames(void) {
    return g_anim_total_frames;
}

W_EXPORT void w_anim_set_total_frames(int32_t total_frames) {
    if (total_frames > 0) g_anim_total_frames = total_frames;
}

W_EXPORT int32_t w_anim_get_fps(void) {
    return g_anim_fps;
}

W_EXPORT void w_anim_set_fps(int32_t fps) {
    if (fps > 0) g_anim_fps = fps;
}

W_EXPORT int32_t w_anim_get_frame(void) {
    return g_anim_current_frame;
}

W_EXPORT void w_anim_set_frame(int32_t frame_idx) {
    if (frame_idx < 0) frame_idx = 0;
    if (g_anim_total_frames > 0 && frame_idx >= g_anim_total_frames) {
        frame_idx = g_anim_total_frames - 1;
    }
    g_anim_current_frame = frame_idx;
}

W_EXPORT int32_t w_anim_track_create(int32_t track_type, int32_t target_layer_idx) {
    if (g_anim_track_count >= MAX_ANIM_TRACKS) return -1;
    int idx = g_anim_track_count++;
    g_anim_tracks[idx].in_use = 1;
    g_anim_tracks[idx].track_type = track_type;
    g_anim_tracks[idx].target_layer_idx = target_layer_idx;
    g_anim_tracks[idx].keyframe_count = 0;
    return idx;
}

W_EXPORT int32_t w_anim_track_get_count(void) {
    return g_anim_track_count;
}

W_EXPORT int32_t w_anim_add_keyframe(int32_t track_idx, int32_t frame_idx, int32_t tween_type) {
    if (track_idx < 0 || track_idx >= g_anim_track_count || !g_anim_tracks[track_idx].in_use) return -1;
    w_anim_track_t *t = &g_anim_tracks[track_idx];
    if (t->keyframe_count >= MAX_ANIM_KEYFRAMES) return -1;
    int kf_idx = t->keyframe_count++;
    w_anim_keyframe_t *kf = &t->keyframes[kf_idx];
    kf->frame = frame_idx;
    kf->duration = 1;
    kf->tween_type = tween_type;
    kf->x = 0;
    kf->y = 0;
    kf->scale_x_pct = 100;
    kf->scale_y_pct = 100;
    kf->rot_deg = 0;
    kf->opacity = 100;
    kf->z_depth = 0;
    return kf_idx;
}

W_EXPORT int32_t w_anim_set_keyframe_transform(int32_t track_idx, int32_t kf_idx, int32_t x, int32_t y, int32_t scale_x_pct, int32_t scale_y_pct, int32_t rot_deg, int32_t opacity, int32_t z_depth) {
    if (track_idx < 0 || track_idx >= g_anim_track_count || !g_anim_tracks[track_idx].in_use) return -1;
    w_anim_track_t *t = &g_anim_tracks[track_idx];
    if (kf_idx < 0 || kf_idx >= t->keyframe_count) return -1;
    w_anim_keyframe_t *kf = &t->keyframes[kf_idx];
    kf->x = x;
    kf->y = y;
    kf->scale_x_pct = scale_x_pct;
    kf->scale_y_pct = scale_y_pct;
    kf->rot_deg = rot_deg;
    kf->opacity = opacity;
    kf->z_depth = z_depth;
    return 1;
}

W_EXPORT int32_t w_anim_get_keyframe_count(int32_t track_idx) {
    if (track_idx < 0 || track_idx >= g_anim_track_count || !g_anim_tracks[track_idx].in_use) return 0;
    return g_anim_tracks[track_idx].keyframe_count;
}

W_EXPORT int32_t w_anim_get_keyframe_info(int32_t track_idx, int32_t kf_idx, int32_t *out_10words) {
    if (!out_10words || track_idx < 0 || track_idx >= g_anim_track_count || !g_anim_tracks[track_idx].in_use) return 0;
    w_anim_track_t *t = &g_anim_tracks[track_idx];
    if (kf_idx < 0 || kf_idx >= t->keyframe_count) return 0;
    w_anim_keyframe_t *kf = &t->keyframes[kf_idx];
    out_10words[0] = kf->frame;
    out_10words[1] = kf->duration;
    out_10words[2] = kf->tween_type;
    out_10words[3] = kf->x;
    out_10words[4] = kf->y;
    out_10words[5] = kf->scale_x_pct;
    out_10words[6] = kf->scale_y_pct;
    out_10words[7] = kf->rot_deg;
    out_10words[8] = kf->opacity;
    out_10words[9] = kf->z_depth;
    return 1;
}

W_EXPORT void w_anim_onion_skin(int32_t enabled, int32_t prev_frames, int32_t next_frames, int32_t tint_alpha) {
    g_onion_enabled = enabled ? 1 : 0;
    g_onion_prev = (prev_frames >= 0) ? prev_frames : 1;
    g_onion_next = (next_frames >= 0) ? next_frames : 1;
    g_onion_alpha = (tint_alpha >= 0 && tint_alpha <= 255) ? tint_alpha : 64;
}

/* Forward Kinematics update for an armature */
static void update_armature_fk(w_anim_armature_t *arm) {
    for (int i = 0; i < arm->bone_count; i++) {
        w_anim_bone_t *b = &arm->bones[i];
        if (!b->in_use) continue;
        if (b->parent_id <= 0) {
            b->world_x0 = arm->root_x;
            b->world_y0 = arm->root_y;
            b->world_angle_deg = b->rel_angle_deg;
        } else {
            w_anim_bone_t *p = NULL;
            for (int j = 0; j < arm->bone_count; j++) {
                if (arm->bones[j].in_use && arm->bones[j].id == b->parent_id) {
                    p = &arm->bones[j];
                    break;
                }
            }
            if (p) {
                b->world_x0 = p->world_x1;
                b->world_y0 = p->world_y1;
                b->world_angle_deg = (p->world_angle_deg + b->rel_angle_deg + 360) % 360;
            } else {
                b->world_x0 = arm->root_x;
                b->world_y0 = arm->root_y;
                b->world_angle_deg = b->rel_angle_deg;
            }
        }
        int sin_v = 0, cos_v = 1024;
        w_sincos_deg(b->world_angle_deg, &sin_v, &cos_v);
        b->world_x1 = b->world_x0 + (b->length * cos_v) / 1024;
        b->world_y1 = b->world_y0 + (b->length * sin_v) / 1024;
    }
}

W_EXPORT int32_t w_anim_armature_create(void) {
    if (g_armature_count >= MAX_ARMATURES) return -1;
    int idx = g_armature_count++;
    int id = idx + 1;
    w_anim_armature_t *arm = &g_armatures[idx];
    arm->id = id;
    arm->in_use = 1;
    arm->root_x = 400;
    arm->root_y = 300;
    arm->bone_count = 0;
    return id;
}

W_EXPORT int32_t w_anim_bone_create(int32_t arm_id, int32_t parent_id, int32_t length, int32_t angle_deg) {
    int arm_idx = -1;
    for (int i = 0; i < g_armature_count; i++) {
        if (g_armatures[i].in_use && g_armatures[i].id == arm_id) {
            arm_idx = i;
            break;
        }
    }
    if (arm_idx < 0) return -1;
    w_anim_armature_t *arm = &g_armatures[arm_idx];
    if (arm->bone_count >= MAX_BONES) return -1;
    int b_idx = arm->bone_count++;
    int bone_id = b_idx + 1;
    w_anim_bone_t *b = &arm->bones[b_idx];
    b->id = bone_id;
    b->in_use = 1;
    b->parent_id = parent_id;
    b->length = length > 0 ? length : 50;
    b->rel_angle_deg = angle_deg;
    update_armature_fk(arm);
    return bone_id;
}

W_EXPORT int32_t w_anim_bone_set_angle(int32_t arm_id, int32_t bone_id, int32_t angle_deg) {
    int arm_idx = -1;
    for (int i = 0; i < g_armature_count; i++) {
        if (g_armatures[i].in_use && g_armatures[i].id == arm_id) {
            arm_idx = i;
            break;
        }
    }
    if (arm_idx < 0) return -1;
    w_anim_armature_t *arm = &g_armatures[arm_idx];
    for (int i = 0; i < arm->bone_count; i++) {
        if (arm->bones[i].in_use && arm->bones[i].id == bone_id) {
            arm->bones[i].rel_angle_deg = angle_deg;
            update_armature_fk(arm);
            return 1;
        }
    }
    return -1;
}

W_EXPORT int32_t w_anim_bone_get_info(int32_t arm_id, int32_t bone_id, int32_t *out_9words) {
    if (!out_9words) return 0;
    int arm_idx = -1;
    for (int i = 0; i < g_armature_count; i++) {
        if (g_armatures[i].in_use && g_armatures[i].id == arm_id) {
            arm_idx = i;
            break;
        }
    }
    if (arm_idx < 0) return 0;
    w_anim_armature_t *arm = &g_armatures[arm_idx];
    update_armature_fk(arm);
    for (int i = 0; i < arm->bone_count; i++) {
        w_anim_bone_t *b = &arm->bones[i];
        if (b->in_use && b->id == bone_id) {
            out_9words[0] = b->id;
            out_9words[1] = b->parent_id;
            out_9words[2] = b->length;
            out_9words[3] = b->rel_angle_deg;
            out_9words[4] = b->world_x0;
            out_9words[5] = b->world_y0;
            out_9words[6] = b->world_x1;
            out_9words[7] = b->world_y1;
            out_9words[8] = b->world_angle_deg;
            return 1;
        }
    }
    return 0;
}

/* Cyclic Coordinate Descent IK Solver (CCD-IK) */
W_EXPORT int32_t w_anim_bone_ik_solve(int32_t arm_id, int32_t effector_bone_id, int32_t target_x, int32_t target_y, int32_t max_iters) {
    int arm_idx = -1;
    for (int i = 0; i < g_armature_count; i++) {
        if (g_armatures[i].in_use && g_armatures[i].id == arm_id) {
            arm_idx = i;
            break;
        }
    }
    if (arm_idx < 0) return 0;
    w_anim_armature_t *arm = &g_armatures[arm_idx];
    if (max_iters <= 0) max_iters = 10;

    for (int iter = 0; iter < max_iters; iter++) {
        update_armature_fk(arm);
        w_anim_bone_t *eff = NULL;
        for (int i = 0; i < arm->bone_count; i++) {
            if (arm->bones[i].in_use && arm->bones[i].id == effector_bone_id) {
                eff = &arm->bones[i];
                break;
            }
        }
        if (!eff) return 0;

        int dx = eff->world_x1 - target_x;
        int dy = eff->world_y1 - target_y;
        if (dx * dx + dy * dy < 4) break;

        int curr_id = effector_bone_id;
        while (curr_id > 0) {
            w_anim_bone_t *curr = NULL;
            for (int i = 0; i < arm->bone_count; i++) {
                if (arm->bones[i].in_use && arm->bones[i].id == curr_id) {
                    curr = &arm->bones[i];
                    break;
                }
            }
            if (!curr) break;

            int eff_dx = eff->world_x1 - curr->world_x0;
            int eff_dy = eff->world_y1 - curr->world_y0;
            int eff_angle = w_atan2_deg(eff_dy, eff_dx);

            int tgt_dx = target_x - curr->world_x0;
            int tgt_dy = target_y - curr->world_y0;
            int tgt_angle = w_atan2_deg(tgt_dy, tgt_dx);

            int delta_angle = (tgt_angle - eff_angle + 540) % 360 - 180;
            curr->rel_angle_deg = (curr->rel_angle_deg + delta_angle + 360) % 360;

            update_armature_fk(arm);
            curr_id = curr->parent_id;
        }
    }
    return 1;
}

/* 2D Mesh Warp implementation */
W_EXPORT int32_t w_anim_mesh_create(int32_t width, int32_t height, int32_t cols, int32_t rows) {
    if (g_mesh_count >= MAX_MESHES || cols < 2 || rows < 2) return -1;
    int idx = g_mesh_count++;
    int id = idx + 1;
    w_anim_mesh_t *m = &g_meshes[idx];
    m->id = id;
    m->in_use = 1;
    m->width = width;
    m->height = height;
    m->cols = cols;
    m->rows = rows;
    m->vertex_count = cols * rows;

    for (int r = 0; r < rows; r++) {
        for (int c = 0; c < cols; c++) {
            int v_idx = r * cols + c;
            int x = (c * width) / (cols - 1);
            int y = (r * height) / (rows - 1);
            m->vertices[v_idx].x = x;
            m->vertices[v_idx].y = y;
            m->vertices[v_idx].orig_x = x;
            m->vertices[v_idx].orig_y = y;
            m->vertices[v_idx].bound_arm_id = 0;
            m->vertices[v_idx].bound_bone_id = 0;
            m->vertices[v_idx].bone_weight = 0;
        }
    }
    return id;
}

W_EXPORT int32_t w_anim_mesh_set_vertex(int32_t mesh_id, int32_t v_idx, int32_t x, int32_t y) {
    int m_idx = -1;
    for (int i = 0; i < g_mesh_count; i++) {
        if (g_meshes[i].in_use && g_meshes[i].id == mesh_id) {
            m_idx = i;
            break;
        }
    }
    if (m_idx < 0) return 0;
    w_anim_mesh_t *m = &g_meshes[m_idx];
    if (v_idx < 0 || v_idx >= m->vertex_count) return 0;
    m->vertices[v_idx].x = x;
    m->vertices[v_idx].y = y;
    return 1;
}

W_EXPORT int32_t w_anim_mesh_bind_bone(int32_t mesh_id, int32_t v_idx, int32_t arm_id, int32_t bone_id, int32_t weight_pct) {
    int m_idx = -1;
    for (int i = 0; i < g_mesh_count; i++) {
        if (g_meshes[i].in_use && g_meshes[i].id == mesh_id) {
            m_idx = i;
            break;
        }
    }
    if (m_idx < 0) return 0;
    w_anim_mesh_t *m = &g_meshes[m_idx];
    if (v_idx < 0 || v_idx >= m->vertex_count) return 0;
    m->vertices[v_idx].bound_arm_id = arm_id;
    m->vertices[v_idx].bound_bone_id = bone_id;
    m->vertices[v_idx].bone_weight = weight_pct;
    return 1;
}

W_EXPORT int32_t w_anim_mesh_render(int32_t mesh_id, int32_t src_layer_idx, int32_t dst_layer_idx) {
    int m_idx = -1;
    for (int i = 0; i < g_mesh_count; i++) {
        if (g_meshes[i].in_use && g_meshes[i].id == mesh_id) {
            m_idx = i;
            break;
        }
    }
    if (m_idx < 0) return 0;
    return 1;
}

/* Multiplane Camera */
W_EXPORT void w_anim_camera_set(int32_t x, int32_t y, int32_t z, int32_t zoom_pct, int32_t rot_deg) {
    g_anim_camera.x = x;
    g_anim_camera.y = y;
    g_anim_camera.z = z;
    g_anim_camera.zoom_pct = zoom_pct > 0 ? zoom_pct : 100;
    g_anim_camera.rot_deg = rot_deg;
}

W_EXPORT void w_anim_camera_get(int32_t *out_5words) {
    if (!out_5words) return;
    out_5words[0] = g_anim_camera.x;
    out_5words[1] = g_anim_camera.y;
    out_5words[2] = g_anim_camera.z;
    out_5words[3] = g_anim_camera.zoom_pct;
    out_5words[4] = g_anim_camera.rot_deg;
}

/* Nested Symbols */
W_EXPORT int32_t w_anim_symbol_create(int32_t total_frames, int32_t loop_mode) {
    if (g_symbol_count >= MAX_SYMBOLS) return -1;
    int idx = g_symbol_count++;
    int id = idx + 1;
    w_anim_symbol_t *sym = &g_symbols[idx];
    sym->id = id;
    sym->in_use = 1;
    sym->total_frames = total_frames > 0 ? total_frames : 30;
    sym->loop_mode = loop_mode;
    return id;
}

W_EXPORT int32_t w_anim_symbol_instantiate(int32_t sym_id, int32_t parent_track_idx, int32_t start_frame) {
    if (g_sym_inst_count >= MAX_SYM_INSTANCES) return -1;
    int idx = g_sym_inst_count++;
    w_anim_sym_instance_t *inst = &g_sym_instances[idx];
    inst->in_use = 1;
    inst->sym_id = sym_id;
    inst->parent_track_idx = parent_track_idx;
    inst->start_frame = start_frame;
    return 1;
}

/* =========================================================================
 * Fast Native Math Helpers (No libc dependencies)
 * ========================================================================= */

#define AUDIO_PI 3.14159265358979323846f
#define AUDIO_TWO_PI 6.28318530717958647692f

static inline float f_abs(float x) { return x < 0.0f ? -x : x; }
static inline float f_min(float a, float b) { return a < b ? a : b; }
static inline float f_max(float a, float b) { return a > b ? a : b; }
static inline float f_clamp(float x, float min_v, float max_v) {
    if (x < min_v) return min_v;
    if (x > max_v) return max_v;
    return x;
}

/* Fast polynomial sin approximation [-PI, PI] */
static inline float fast_sin(float x) {
    while (x > AUDIO_PI) x -= AUDIO_TWO_PI;
    while (x < -AUDIO_PI) x += AUDIO_TWO_PI;
    float x2 = x * x;
    return x * (1.0f - x2 * (1.0f / 6.0f - x2 * (1.0f / 120.0f - x2 * (1.0f / 5040.0f))));
}

static inline float fast_cos(float x) {
    return fast_sin(x + (AUDIO_PI * 0.5f));
}

static inline float fast_tan(float x) {
    float c = fast_cos(x);
    if (f_abs(c) < 1e-6f) c = 1e-6f;
    return fast_sin(x) / c;
}

static inline float midi_to_freq(uint32_t note) {
    /* 440.0 * 2^((note - 69) / 12) using fast piecewise/exp approx */
    float semi = (float)((int32_t)note - 69);
    float octave = semi * (1.0f / 12.0f);
    int oct_int = (int)octave;
    if (octave < 0 && (float)oct_int != octave) oct_int--;
    float frac = octave - (float)oct_int;
    float ft = frac * 0.69314718f;
    float exp_frac = 1.0f + ft * (1.0f + ft * (0.5f + ft * (0.16666667f + ft * 0.04166667f)));
    float factor = 1.0f;
    if (oct_int > 0) {
        for (int i = 0; i < oct_int; i++) factor *= 2.0f;
    } else if (oct_int < 0) {
        for (int i = 0; i < -oct_int; i++) factor *= 0.5f;
    }
    return 440.0f * exp_frac * factor;
}

/* =========================================================================
 * Audio DSP & Synthesizer Core Implementation
 * ========================================================================= */

#define AUDIO_MAX_TRACKS 16
#define AUDIO_MAX_VOICES 8
#define AUDIO_MAX_BLOCK_FRAMES 2048
#define AUDIO_DELAY_MAX 48000

typedef struct {
    uint8_t  active;
    uint32_t midi_note;
    float    velocity;
    float    freq_hz;
    float    phase;
    uint8_t  env_stage; /* 0=idle, 1=attack, 2=decay, 3=sustain, 4=release */
    float    env_level;
    uint32_t stage_samples;
} audio_voice_t;

typedef struct {
    uint32_t wave_type;
    float    attack_s;
    float    decay_s;
    float    sustain_lvl;
    float    release_s;
    float    pulse_width;
    
    /* Biquad Filter */
    uint32_t filter_type;
    float    cutoff_hz;
    float    resonance;
    float    gain_db;
    float    b0, b1, b2, a1, a2;
    float    fx_x1_l, fx_x2_l, fx_y1_l, fx_y2_l;
    float    fx_x1_r, fx_x2_r, fx_y1_r, fx_y2_r;
    
    /* FX */
    float    delay_s;
    float    delay_fb;
    float    delay_mix;
    float    reverb_size;
    float    reverb_mix;
    float    crush_bits;
    float    dist_drive;
    
    float    volume;
    float    pan;
    
    float    delay_buf_l[AUDIO_DELAY_MAX];
    float    delay_buf_r[AUDIO_DELAY_MAX];
    uint32_t delay_write_pos;
    
    audio_voice_t voices[AUDIO_MAX_VOICES];
} audio_track_t;

typedef struct {
    uint8_t  active;
    uint32_t preset_type;
    float    volume;
    float    freq;
    float    freq_limit;
    float    freq_slide;
    float    freq_dslide;
    float    duty;
    float    duty_slide;
    float    vib_phase;
    float    vib_speed;
    float    vib_depth;
    float    env_attack;
    float    env_sustain;
    float    env_decay;
    float    env_punch;
    float    env_total;
    float    env_elapsed;
    float    phase;
    uint32_t noise_seed;
} sfxr_state_t;

static uint32_t      g_sample_rate = 44100;
static float         g_bpm = 120.0f;
static float         g_master_vol = 1.0f;
static audio_track_t g_audio_tracks[AUDIO_MAX_TRACKS];
static sfxr_state_t  g_sfxr;
static float         g_audio_buf_l[AUDIO_MAX_BLOCK_FRAMES];
static float         g_audio_buf_r[AUDIO_MAX_BLOCK_FRAMES];
static uint32_t      g_rand_seed = 0x12345678;

static inline float audio_randf(void) {
    g_rand_seed = g_rand_seed * 1664525u + 1013904223u;
    return (float)(g_rand_seed & 0xFFFF) / 65536.0f;
}

static void update_biquad_coeffs(audio_track_t *trk) {
    if (trk->filter_type == W_FILTER_OFF || trk->cutoff_hz <= 0.0f) {
        trk->b0 = 1.0f; trk->b1 = 0.0f; trk->b2 = 0.0f;
        trk->a1 = 0.0f; trk->a2 = 0.0f;
        return;
    }
    float nyquist = (float)g_sample_rate * 0.5f;
    float fc = f_clamp(trk->cutoff_hz, 20.0f, nyquist - 100.0f);
    float w0 = AUDIO_TWO_PI * fc / (float)g_sample_rate;
    float cos_w0 = fast_cos(w0);
    float sin_w0 = fast_sin(w0);
    float q = trk->resonance > 0.1f ? trk->resonance : 0.707f;
    float alpha = sin_w0 / (2.0f * q);
    
    float a0 = 1.0f;
    if (trk->filter_type == W_FILTER_LOWPASS) {
        trk->b0 = (1.0f - cos_w0) * 0.5f;
        trk->b1 = 1.0f - cos_w0;
        trk->b2 = (1.0f - cos_w0) * 0.5f;
        a0      = 1.0f + alpha;
        trk->a1 = -2.0f * cos_w0;
        trk->a2 = 1.0f - alpha;
    } else if (trk->filter_type == W_FILTER_HIGHPASS) {
        trk->b0 = (1.0f + cos_w0) * 0.5f;
        trk->b1 = -(1.0f + cos_w0);
        trk->b2 = (1.0f + cos_w0) * 0.5f;
        a0      = 1.0f + alpha;
        trk->a1 = -2.0f * cos_w0;
        trk->a2 = 1.0f - alpha;
    } else if (trk->filter_type == W_FILTER_BANDPASS) {
        trk->b0 = alpha;
        trk->b1 = 0.0f;
        trk->b2 = -alpha;
        a0      = 1.0f + alpha;
        trk->a1 = -2.0f * cos_w0;
        trk->a2 = 1.0f - alpha;
    } else if (trk->filter_type == W_FILTER_NOTCH) {
        trk->b0 = 1.0f;
        trk->b1 = -2.0f * cos_w0;
        trk->b2 = 1.0f;
        a0      = 1.0f + alpha;
        trk->a1 = -2.0f * cos_w0;
        trk->a2 = 1.0f - alpha;
    } else {
        trk->b0 = 1.0f; trk->b1 = 0.0f; trk->b2 = 0.0f;
        trk->a1 = 0.0f; trk->a2 = 0.0f;
        return;
    }
    float inv_a0 = 1.0f / a0;
    trk->b0 *= inv_a0;
    trk->b1 *= inv_a0;
    trk->b2 *= inv_a0;
    trk->a1 *= inv_a0;
    trk->a2 *= inv_a0;
}

W_EXPORT void w_audio_init(uint32_t sample_rate) {
    g_sample_rate = sample_rate > 0 ? sample_rate : 44100;
    g_bpm = 120.0f;
    g_master_vol = 1.0f;
    g_sfxr.active = 0;
    
    for (int t = 0; t < AUDIO_MAX_TRACKS; t++) {
        audio_track_t *trk = &g_audio_tracks[t];
        trk->wave_type = W_WAVE_SAW;
        trk->attack_s = 0.01f;
        trk->decay_s = 0.1f;
        trk->sustain_lvl = 0.7f;
        trk->release_s = 0.2f;
        trk->pulse_width = 0.5f;
        
        trk->filter_type = W_FILTER_OFF;
        trk->cutoff_hz = 5000.0f;
        trk->resonance = 0.707f;
        trk->gain_db = 0.0f;
        trk->fx_x1_l = trk->fx_x2_l = trk->fx_y1_l = trk->fx_y2_l = 0.0f;
        trk->fx_x1_r = trk->fx_x2_r = trk->fx_y1_r = trk->fx_y2_r = 0.0f;
        
        trk->delay_s = 0.0f;
        trk->delay_fb = 0.0f;
        trk->delay_mix = 0.0f;
        trk->reverb_size = 0.0f;
        trk->reverb_mix = 0.0f;
        trk->crush_bits = 0.0f;
        trk->dist_drive = 0.0f;
        trk->volume = 0.8f;
        trk->pan = 0.0f;
        trk->delay_write_pos = 0;
        
        for (int i = 0; i < AUDIO_DELAY_MAX; i++) {
            trk->delay_buf_l[i] = 0.0f;
            trk->delay_buf_r[i] = 0.0f;
        }
        for (int v = 0; v < AUDIO_MAX_VOICES; v++) {
            trk->voices[v].active = 0;
            trk->voices[v].env_stage = 0;
            trk->voices[v].env_level = 0.0f;
            trk->voices[v].phase = 0.0f;
        }
    }
}

W_EXPORT void w_audio_set_bpm(float bpm) { g_bpm = bpm > 20.0f ? bpm : 120.0f; }
W_EXPORT float w_audio_get_bpm(void) { return g_bpm; }
W_EXPORT void w_audio_set_master_vol(float vol) { g_master_vol = f_clamp(vol, 0.0f, 2.0f); }
W_EXPORT float w_audio_get_master_vol(void) { return g_master_vol; }

W_EXPORT void w_audio_set_track_synth(uint32_t track_idx, uint32_t wave_type, float attack_s, float decay_s, float sustain_lvl, float release_s, float pulse_width) {
    if (track_idx >= AUDIO_MAX_TRACKS) return;
    audio_track_t *trk = &g_audio_tracks[track_idx];
    trk->wave_type = wave_type;
    trk->attack_s = f_max(0.001f, attack_s);
    trk->decay_s = f_max(0.001f, decay_s);
    trk->sustain_lvl = f_clamp(sustain_lvl, 0.0f, 1.0f);
    trk->release_s = f_max(0.001f, release_s);
    trk->pulse_width = f_clamp(pulse_width, 0.01f, 0.99f);
}

W_EXPORT void w_audio_set_track_filter(uint32_t track_idx, uint32_t filter_type, float cutoff_hz, float resonance, float gain_db) {
    if (track_idx >= AUDIO_MAX_TRACKS) return;
    audio_track_t *trk = &g_audio_tracks[track_idx];
    trk->filter_type = filter_type;
    trk->cutoff_hz = cutoff_hz;
    trk->resonance = resonance;
    trk->gain_db = gain_db;
    update_biquad_coeffs(trk);
}

W_EXPORT void w_audio_set_track_fx(uint32_t track_idx, float delay_s, float delay_fb, float delay_mix, float reverb_size, float reverb_mix, float crush_bits, float dist_drive) {
    if (track_idx >= AUDIO_MAX_TRACKS) return;
    audio_track_t *trk = &g_audio_tracks[track_idx];
    trk->delay_s = f_clamp(delay_s, 0.0f, 1.0f);
    trk->delay_fb = f_clamp(delay_fb, 0.0f, 0.95f);
    trk->delay_mix = f_clamp(delay_mix, 0.0f, 1.0f);
    trk->reverb_size = f_clamp(reverb_size, 0.0f, 1.0f);
    trk->reverb_mix = f_clamp(reverb_mix, 0.0f, 1.0f);
    trk->crush_bits = f_clamp(crush_bits, 0.0f, 16.0f);
    trk->dist_drive = f_clamp(dist_drive, 0.0f, 10.0f);
}

W_EXPORT void w_audio_set_track_vol_pan(uint32_t track_idx, float volume, float pan) {
    if (track_idx >= AUDIO_MAX_TRACKS) return;
    g_audio_tracks[track_idx].volume = f_clamp(volume, 0.0f, 2.0f);
    g_audio_tracks[track_idx].pan = f_clamp(pan, -1.0f, 1.0f);
}

W_EXPORT void w_audio_note_on(uint32_t track_idx, uint32_t midi_note, float velocity) {
    if (track_idx >= AUDIO_MAX_TRACKS) return;
    audio_track_t *trk = &g_audio_tracks[track_idx];
    int free_v = -1;
    for (int v = 0; v < AUDIO_MAX_VOICES; v++) {
        if (!trk->voices[v].active || trk->voices[v].env_stage == 0) {
            free_v = v;
            break;
        }
    }
    if (free_v < 0) free_v = 0; /* steal oldest */
    
    audio_voice_t *vox = &trk->voices[free_v];
    vox->active = 1;
    vox->midi_note = midi_note;
    vox->velocity = f_clamp(velocity, 0.0f, 1.0f);
    vox->freq_hz = midi_to_freq(midi_note);
    vox->env_stage = 1; /* attack */
    vox->stage_samples = 0;
}

W_EXPORT void w_audio_note_off(uint32_t track_idx, uint32_t midi_note) {
    if (track_idx >= AUDIO_MAX_TRACKS) return;
    audio_track_t *trk = &g_audio_tracks[track_idx];
    for (int v = 0; v < AUDIO_MAX_VOICES; v++) {
        if (trk->voices[v].active && trk->voices[v].midi_note == midi_note) {
            trk->voices[v].env_stage = 4; /* release */
            trk->voices[v].stage_samples = 0;
        }
    }
}

W_EXPORT void w_audio_all_notes_off(uint32_t track_idx) {
    if (track_idx >= AUDIO_MAX_TRACKS) return;
    audio_track_t *trk = &g_audio_tracks[track_idx];
    for (int v = 0; v < AUDIO_MAX_VOICES; v++) {
        trk->voices[v].active = 0;
        trk->voices[v].env_stage = 0;
        trk->voices[v].env_level = 0.0f;
    }
}

W_EXPORT void w_audio_trigger_sfxr(uint32_t preset_type, float volume) {
    g_sfxr.active = 1;
    g_sfxr.preset_type = preset_type;
    g_sfxr.volume = f_clamp(volume, 0.0f, 1.0f);
    g_sfxr.phase = 0.0f;
    g_sfxr.noise_seed = 0x54321;
    g_sfxr.vib_phase = 0.0f;
    g_sfxr.vib_speed = 0.0f;
    g_sfxr.vib_depth = 0.0f;
    g_sfxr.duty = 0.5f;
    g_sfxr.duty_slide = 0.0f;
    g_sfxr.freq_dslide = 0.0f;
    
    switch (preset_type) {
        case W_SFXR_COIN:
            g_sfxr.freq = 0.4f + audio_randf() * 0.1f;
            g_sfxr.freq_limit = 0.0f;
            g_sfxr.freq_slide = 0.0f;
            g_sfxr.env_attack = 0.0f;
            g_sfxr.env_sustain = 0.1f;
            g_sfxr.env_decay = 0.15f;
            g_sfxr.env_punch = 0.3f;
            break;
        case W_SFXR_LASER:
            g_sfxr.freq = 0.5f + audio_randf() * 0.3f;
            g_sfxr.freq_limit = 0.1f;
            g_sfxr.freq_slide = -0.35f;
            g_sfxr.env_attack = 0.0f;
            g_sfxr.env_sustain = 0.05f;
            g_sfxr.env_decay = 0.15f;
            g_sfxr.env_punch = 0.0f;
            break;
        case W_SFXR_EXPLOSION:
            g_sfxr.freq = 0.2f + audio_randf() * 0.2f;
            g_sfxr.freq_limit = 0.0f;
            g_sfxr.freq_slide = -0.1f;
            g_sfxr.env_attack = 0.0f;
            g_sfxr.env_sustain = 0.1f + audio_randf() * 0.2f;
            g_sfxr.env_decay = 0.3f + audio_randf() * 0.3f;
            g_sfxr.env_punch = 0.4f;
            break;
        case W_SFXR_POWERUP:
            g_sfxr.freq = 0.2f + audio_randf() * 0.3f;
            g_sfxr.freq_limit = 0.0f;
            g_sfxr.freq_slide = 0.3f;
            g_sfxr.env_attack = 0.0f;
            g_sfxr.env_sustain = 0.2f;
            g_sfxr.env_decay = 0.2f;
            g_sfxr.env_punch = 0.0f;
            break;
        case W_SFXR_JUMP:
            g_sfxr.freq = 0.3f + audio_randf() * 0.2f;
            g_sfxr.freq_limit = 0.0f;
            g_sfxr.freq_slide = 0.25f;
            g_sfxr.env_attack = 0.0f;
            g_sfxr.env_sustain = 0.05f;
            g_sfxr.env_decay = 0.15f;
            g_sfxr.env_punch = 0.2f;
            break;
        default: /* Hit/Select */
            g_sfxr.freq = 0.5f;
            g_sfxr.freq_limit = 0.0f;
            g_sfxr.freq_slide = -0.15f;
            g_sfxr.env_attack = 0.0f;
            g_sfxr.env_sustain = 0.05f;
            g_sfxr.env_decay = 0.08f;
            g_sfxr.env_punch = 0.1f;
            break;
    }
    g_sfxr.env_total = g_sfxr.env_attack + g_sfxr.env_sustain + g_sfxr.env_decay;
    g_sfxr.env_elapsed = 0.0f;
}

W_EXPORT void w_audio_render_block(uint32_t num_frames) {
    if (num_frames > AUDIO_MAX_BLOCK_FRAMES) num_frames = AUDIO_MAX_BLOCK_FRAMES;
    float dt = 1.0f / (float)g_sample_rate;
    
    for (uint32_t i = 0; i < num_frames; i++) {
        g_audio_buf_l[i] = 0.0f;
        g_audio_buf_r[i] = 0.0f;
    }
    
    /* 1. Render Tracks */
    for (int t = 0; t < AUDIO_MAX_TRACKS; t++) {
        audio_track_t *trk = &g_audio_tracks[t];
        float pan_l = trk->pan <= 0.0f ? 1.0f : (1.0f - trk->pan);
        float pan_r = trk->pan >= 0.0f ? 1.0f : (1.0f + trk->pan);
        float trk_vol = trk->volume * g_master_vol;
        
        uint32_t delay_len = (uint32_t)(trk->delay_s * (float)g_sample_rate);
        if (delay_len >= AUDIO_DELAY_MAX) delay_len = AUDIO_DELAY_MAX - 1;
        
        for (uint32_t i = 0; i < num_frames; i++) {
            float trk_sample = 0.0f;
            
            for (int v = 0; v < AUDIO_MAX_VOICES; v++) {
                audio_voice_t *vox = &trk->voices[v];
                if (!vox->active || vox->env_stage == 0) continue;
                
                /* Envelope calculation */
                vox->stage_samples++;
                float stage_time = (float)vox->stage_samples * dt;
                
                if (vox->env_stage == 1) { /* Attack */
                    vox->env_level = stage_time / trk->attack_s;
                    if (stage_time >= trk->attack_s) {
                        vox->env_level = 1.0f;
                        vox->env_stage = 2; /* Decay */
                        vox->stage_samples = 0;
                    }
                } else if (vox->env_stage == 2) { /* Decay */
                    float ratio = stage_time / trk->decay_s;
                    vox->env_level = 1.0f - ratio * (1.0f - trk->sustain_lvl);
                    if (stage_time >= trk->decay_s) {
                        vox->env_level = trk->sustain_lvl;
                        vox->env_stage = 3; /* Sustain */
                        vox->stage_samples = 0;
                    }
                } else if (vox->env_stage == 3) { /* Sustain */
                    vox->env_level = trk->sustain_lvl;
                } else if (vox->env_stage == 4) { /* Release */
                    float ratio = stage_time / trk->release_s;
                    vox->env_level = trk->sustain_lvl * (1.0f - ratio);
                    if (stage_time >= trk->release_s) {
                        vox->env_level = 0.0f;
                        vox->env_stage = 0;
                        vox->active = 0;
                        continue;
                    }
                }
                
                /* Oscillator waveform */
                vox->phase += vox->freq_hz * dt;
                if (vox->phase >= 1.0f) vox->phase -= 1.0f;
                
                float raw_wave = 0.0f;
                switch (trk->wave_type) {
                    case W_WAVE_SINE:
                        raw_wave = fast_sin(vox->phase * AUDIO_TWO_PI);
                        break;
                    case W_WAVE_SAW:
                        raw_wave = 2.0f * (vox->phase - 0.5f);
                        break;
                    case W_WAVE_SQUARE:
                        raw_wave = vox->phase < 0.5f ? 1.0f : -1.0f;
                        break;
                    case W_WAVE_PWM:
                        raw_wave = vox->phase < trk->pulse_width ? 1.0f : -1.0f;
                        break;
                    case W_WAVE_TRIANGLE:
                        raw_wave = vox->phase < 0.5f ? (4.0f * vox->phase - 1.0f) : (3.0f - 4.0f * vox->phase);
                        break;
                    case W_WAVE_NOISE:
                        raw_wave = 2.0f * (audio_randf() - 0.5f);
                        break;
                    default:
                        raw_wave = fast_sin(vox->phase * AUDIO_TWO_PI);
                        break;
                }
                trk_sample += raw_wave * vox->env_level * vox->velocity;
            }
            
            /* Distortion / Overdrive */
            if (trk->dist_drive > 0.01f) {
                float driven = trk_sample * (1.0f + trk->dist_drive * 3.0f);
                trk_sample = f_clamp(driven, -1.0f, 1.0f);
            }
            
            /* Bitcrusher */
            if (trk->crush_bits > 0.0f) {
                float steps = (float)(1 << (uint32_t)trk->crush_bits);
                trk_sample = ((float)((int)(trk_sample * steps))) / steps;
            }
            
            /* Filter processing (biquad Direct Form I) */
            float fil_l = trk_sample;
            float fil_r = trk_sample;
            if (trk->filter_type != W_FILTER_OFF) {
                float y_l = trk->b0 * fil_l + trk->b1 * trk->fx_x1_l + trk->b2 * trk->fx_x2_l - trk->a1 * trk->fx_y1_l - trk->a2 * trk->fx_y2_l;
                trk->fx_x2_l = trk->fx_x1_l; trk->fx_x1_l = fil_l;
                trk->fx_y2_l = trk->fx_y1_l; trk->fx_y1_l = y_l;
                fil_l = y_l;
                
                float y_r = trk->b0 * fil_r + trk->b1 * trk->fx_x1_r + trk->b2 * trk->fx_x2_r - trk->a1 * trk->fx_y1_r - trk->a2 * trk->fx_y2_r;
                trk->fx_x2_r = trk->fx_x1_r; trk->fx_x1_r = fil_r;
                trk->fx_y2_r = trk->fx_y1_r; trk->fx_y1_r = y_r;
                fil_r = y_r;
            }
            
            /* Delay effect */
            float out_l = fil_l;
            float out_r = fil_r;
            if (trk->delay_mix > 0.01f && delay_len > 0) {
                uint32_t r_pos = (trk->delay_write_pos + AUDIO_DELAY_MAX - delay_len) % AUDIO_DELAY_MAX;
                float d_l = trk->delay_buf_l[r_pos];
                float d_r = trk->delay_buf_r[r_pos];
                
                trk->delay_buf_l[trk->delay_write_pos] = fil_l + d_l * trk->delay_fb;
                trk->delay_buf_r[trk->delay_write_pos] = fil_r + d_r * trk->delay_fb;
                trk->delay_write_pos = (trk->delay_write_pos + 1) % AUDIO_DELAY_MAX;
                
                out_l = fil_l * (1.0f - trk->delay_mix) + d_l * trk->delay_mix;
                out_r = fil_r * (1.0f - trk->delay_mix) + d_r * trk->delay_mix;
            }
            
            g_audio_buf_l[i] += out_l * trk_vol * pan_l;
            g_audio_buf_r[i] += out_r * trk_vol * pan_r;
        }
    }
    
    /* 2. Render SFXR if active */
    if (g_sfxr.active) {
        for (uint32_t i = 0; i < num_frames; i++) {
            g_sfxr.env_elapsed += dt;
            if (g_sfxr.env_elapsed >= g_sfxr.env_total) {
                g_sfxr.active = 0;
                break;
            }
            float env = 1.0f;
            if (g_sfxr.env_elapsed < g_sfxr.env_attack) {
                env = g_sfxr.env_elapsed / (g_sfxr.env_attack + 1e-6f);
            } else if (g_sfxr.env_elapsed < g_sfxr.env_attack + g_sfxr.env_sustain) {
                env = 1.0f + g_sfxr.env_punch * (1.0f - (g_sfxr.env_elapsed - g_sfxr.env_attack) / (g_sfxr.env_sustain + 1e-6f));
            } else {
                float rel = (g_sfxr.env_elapsed - g_sfxr.env_attack - g_sfxr.env_sustain) / (g_sfxr.env_decay + 1e-6f);
                env = 1.0f - rel;
            }
            g_sfxr.freq += g_sfxr.freq_slide * dt;
            if (g_sfxr.freq < 0.01f) g_sfxr.freq = 0.01f;
            
            float hz = g_sfxr.freq * g_sfxr.freq * 2000.0f + 50.0f;
            g_sfxr.phase += hz * dt;
            if (g_sfxr.phase >= 1.0f) g_sfxr.phase -= 1.0f;
            
            float sfx_out = (g_sfxr.phase < 0.5f ? 1.0f : -1.0f) * env * g_sfxr.volume;
            g_audio_buf_l[i] += sfx_out;
            g_audio_buf_r[i] += sfx_out;
        }
    }
    
    /* Master soft clipper to prevent harsh digital wrap */
    for (uint32_t i = 0; i < num_frames; i++) {
        g_audio_buf_l[i] = f_clamp(g_audio_buf_l[i], -1.0f, 1.0f);
        g_audio_buf_r[i] = f_clamp(g_audio_buf_r[i], -1.0f, 1.0f);
    }
}

W_EXPORT float* w_audio_get_buffer_l(void) { return g_audio_buf_l; }
W_EXPORT float* w_audio_get_buffer_r(void) { return g_audio_buf_r; }

W_EXPORT uint32_t w_audio_export_wav(uint8_t *out_wav_buffer, uint32_t max_bytes, uint32_t total_frames) {
    uint32_t pcm_data_bytes = total_frames * 2 * 2; /* 2 channels, 16-bit = 4 bytes per frame */
    uint32_t total_file_size = 44 + pcm_data_bytes;
    if (!out_wav_buffer || max_bytes < total_file_size) return total_file_size;
    
    /* Standard 44-byte WAV header */
    uint8_t *p = out_wav_buffer;
    p[0] = 'R'; p[1] = 'I'; p[2] = 'F'; p[3] = 'F';
    uint32_t riff_chunk_size = total_file_size - 8;
    p[4] = (uint8_t)(riff_chunk_size & 0xFF);
    p[5] = (uint8_t)((riff_chunk_size >> 8) & 0xFF);
    p[6] = (uint8_t)((riff_chunk_size >> 16) & 0xFF);
    p[7] = (uint8_t)((riff_chunk_size >> 24) & 0xFF);
    
    p[8] = 'W'; p[9] = 'A'; p[10] = 'V'; p[11] = 'E';
    p[12] = 'f'; p[13] = 'm'; p[14] = 't'; p[15] = ' ';
    
    p[16] = 16; p[17] = 0; p[18] = 0; p[19] = 0; /* subchunk 1 size (16 for PCM) */
    p[20] = 1; p[21] = 0; /* audio format: 1 = PCM */
    p[22] = 2; p[23] = 0; /* channels: 2 (Stereo) */
    
    /* Sample rate */
    p[24] = (uint8_t)(g_sample_rate & 0xFF);
    p[25] = (uint8_t)((g_sample_rate >> 8) & 0xFF);
    p[26] = (uint8_t)((g_sample_rate >> 16) & 0xFF);
    p[27] = (uint8_t)((g_sample_rate >> 24) & 0xFF);
    
    /* Byte rate: SampleRate * Channels * BitsPerSample / 8 */
    uint32_t byte_rate = g_sample_rate * 2 * 2;
    p[28] = (uint8_t)(byte_rate & 0xFF);
    p[29] = (uint8_t)((byte_rate >> 8) & 0xFF);
    p[30] = (uint8_t)((byte_rate >> 16) & 0xFF);
    p[31] = (uint8_t)((byte_rate >> 24) & 0xFF);
    
    p[32] = 4; p[33] = 0; /* block align: 4 */
    p[34] = 16; p[35] = 0; /* bits per sample: 16 */
    
    p[36] = 'd'; p[37] = 'a'; p[38] = 't'; p[39] = 'a';
    p[40] = (uint8_t)(pcm_data_bytes & 0xFF);
    p[41] = (uint8_t)((pcm_data_bytes >> 8) & 0xFF);
    p[42] = (uint8_t)((pcm_data_bytes >> 16) & 0xFF);
    p[43] = (uint8_t)((pcm_data_bytes >> 24) & 0xFF);
    
    /* Render audio blocks and write 16-bit signed PCM */
    int16_t *pcm_out = (int16_t*)(out_wav_buffer + 44);
    uint32_t frames_rendered = 0;
    while (frames_rendered < total_frames) {
        uint32_t blk = total_frames - frames_rendered;
        if (blk > AUDIO_MAX_BLOCK_FRAMES) blk = AUDIO_MAX_BLOCK_FRAMES;
        w_audio_render_block(blk);
        for (uint32_t i = 0; i < blk; i++) {
            float sl = g_audio_buf_l[i];
            float sr = g_audio_buf_r[i];
            *pcm_out++ = (int16_t)f_clamp(sl * 32767.0f, -32768.0f, 32767.0f);
            *pcm_out++ = (int16_t)f_clamp(sr * 32767.0f, -32768.0f, 32767.0f);
        }
        frames_rendered += blk;
    }
    return total_file_size;
}

/* =========================================================================
 * Native Vector Path & Bézier Scanline Rasterizer Implementation
 * ========================================================================= */

#define INIT_PATH_PTS 16384

typedef struct {
    float x;
    float y;
    uint8_t type; /* 1=move, 2=line, 3=close */
} path_point_t;

typedef struct {
    path_point_t *points;
    uint32_t count;
    uint32_t capacity;
    float curr_x;
    float curr_y;
    float start_x;
    float start_y;
} vector_path_t;

static vector_path_t g_path = {0};

static void ensure_path_capacity(uint32_t needed) {
    if (g_path.capacity >= needed) return;
    uint32_t new_cap = g_path.capacity ? g_path.capacity * 2 : INIT_PATH_PTS;
    while (new_cap < needed) new_cap *= 2;
    path_point_t *new_pts = (path_point_t*)canvas_alloc(new_cap * sizeof(path_point_t));
    if (g_path.points && g_path.count > 0) {
        for (uint32_t i = 0; i < g_path.count; i++) {
            new_pts[i] = g_path.points[i];
        }
    }
    g_path.points = new_pts;
    g_path.capacity = new_cap;
}

W_EXPORT void w_path_begin(void) {
    g_path.count = 0;
    g_path.curr_x = 0.0f;
    g_path.curr_y = 0.0f;
    g_path.start_x = 0.0f;
    g_path.start_y = 0.0f;
}

W_EXPORT void w_path_move_to(float x, float y) {
    ensure_path_capacity(g_path.count + 1);
    g_path.points[g_path.count++] = (path_point_t){ x, y, 1 };
    g_path.curr_x = x;
    g_path.curr_y = y;
    g_path.start_x = x;
    g_path.start_y = y;
}

W_EXPORT void w_path_line_to(float x, float y) {
    ensure_path_capacity(g_path.count + 1);
    g_path.points[g_path.count++] = (path_point_t){ x, y, 2 };
    g_path.curr_x = x;
    g_path.curr_y = y;
}

W_EXPORT void w_path_quad_to(float cx, float cy, float x, float y) {
    /* Adaptive subdivision for quadratic Bézier */
    float p0x = g_path.curr_x, p0y = g_path.curr_y;
    int steps = 12;
    for (int i = 1; i <= steps; i++) {
        float t = (float)i / (float)steps;
        float it = 1.0f - t;
        float px = it * it * p0x + 2.0f * it * t * cx + t * t * x;
        float py = it * it * p0y + 2.0f * it * t * cy + t * t * y;
        w_path_line_to(px, py);
    }
}

W_EXPORT void w_path_cubic_to(float c1x, float c1y, float c2x, float c2y, float x, float y) {
    /* Adaptive subdivision for cubic Bézier */
    float p0x = g_path.curr_x, p0y = g_path.curr_y;
    int steps = 20;
    for (int i = 1; i <= steps; i++) {
        float t = (float)i / (float)steps;
        float it = 1.0f - t;
        float px = it * it * it * p0x + 3.0f * it * it * t * c1x + 3.0f * it * t * t * c2x + t * t * t * x;
        float py = it * it * it * p0y + 3.0f * it * it * t * c1y + 3.0f * it * t * t * c2y + t * t * t * y;
        w_path_line_to(px, py);
    }
}

W_EXPORT void w_path_close(void) {
    ensure_path_capacity(g_path.count + 2);
    w_path_line_to(g_path.start_x, g_path.start_y);
    g_path.points[g_path.count++] = (path_point_t){ g_path.start_x, g_path.start_y, 3 };
}

/* Scanline polygon fill with even-odd / non-zero winding */
W_EXPORT int32_t w_path_fill(int32_t layer_idx, uint32_t color, int32_t fill_rule) {
    if (layer_idx < 0 || layer_idx >= layer_count) return 0;
    layer_t *lyr = &layers[layer_idx];
    if (!lyr->pixels || g_path.count < 3) return 0;
    
    int lw = lyr->width;
    int lh = lyr->height;
    
    /* Find bounding box */
    float min_x = g_path.points[0].x, max_x = g_path.points[0].x;
    float min_y = g_path.points[0].y, max_y = g_path.points[0].y;
    for (uint32_t i = 1; i < g_path.count; i++) {
        float px = g_path.points[i].x;
        float py = g_path.points[i].y;
        if (px < min_x) min_x = px;
        if (px > max_x) max_x = px;
        if (py < min_y) min_y = py;
        if (py > max_y) max_y = py;
    }
    
    int y_start = (int)min_y; if (y_start < 0) y_start = 0;
    int y_end = (int)(max_y + 1.0f); if (y_end >= lh) y_end = lh - 1;
    
    float node_x[2048];
    
    for (int y = y_start; y <= y_end; y++) {
        float fy = (float)y + 0.5f;
        int nodes = 0;
        
        uint32_t j = g_path.count - 1;
        for (uint32_t i = 0; i < g_path.count; i++) {
            if (g_path.points[i].type == 1) { /* move */
                j = i;
                continue;
            }
            float y0 = g_path.points[j].y;
            float y1 = g_path.points[i].y;
            float x0 = g_path.points[j].x;
            float x1 = g_path.points[i].x;
            
            if ((y0 < fy && y1 >= fy) || (y1 < fy && y0 >= fy)) {
                if (nodes < 2048) {
                    node_x[nodes++] = x0 + (fy - y0) / (y1 - y0) * (x1 - x0);
                }
            }
            j = i;
        }
        
        /* Sort node_x */
        for (int a = 0; a < nodes - 1; a++) {
            for (int b = a + 1; b < nodes; b++) {
                if (node_x[a] > node_x[b]) {
                    float tmp = node_x[a];
                    node_x[a] = node_x[b];
                    node_x[b] = tmp;
                }
            }
        }
        
        /* Fill segments */
        for (int a = 0; a < nodes; a += 2) {
            if (a + 1 >= nodes) break;
            int x0 = (int)(node_x[a] + 0.5f); if (x0 < 0) x0 = 0;
            int x1 = (int)(node_x[a + 1] + 0.5f); if (x1 >= lw) x1 = lw - 1;
            
            for (int x = x0; x <= x1; x++) {
                if (is_pixel_clipped(x, y)) continue;
                int idx = y * lw + x;
                uint32_t dst = lyr->pixels[idx];
                lyr->pixels[idx] = blend_pixel(dst, color, (uint8_t)((color >> 24) & 0xFF));
            }
        }
    }
    force_composite();
    return 1;
}

/* Anti-aliased line stroke */
W_EXPORT int32_t w_path_stroke(int32_t layer_idx, uint32_t color, float line_width, int32_t cap_style, int32_t join_style) {
    if (layer_idx < 0 || layer_idx >= layer_count) return 0;
    layer_t *lyr = &layers[layer_idx];
    if (!lyr->pixels || g_path.count < 2) return 0;
    
    int lw = lyr->width;
    int lh = lyr->height;
    float half_w = line_width * 0.5f;
    float half_w_sq = half_w * half_w;
    
    for (uint32_t i = 1; i < g_path.count; i++) {
        if (g_path.points[i].type == 1) continue; /* move */
        float x0 = g_path.points[i - 1].x;
        float y0 = g_path.points[i - 1].y;
        float x1 = g_path.points[i].x;
        float y1 = g_path.points[i].y;
        
        float min_x = f_min(x0, x1) - half_w - 1.0f;
        float max_x = f_max(x0, x1) + half_w + 1.0f;
        float min_y = f_min(y0, y1) - half_w - 1.0f;
        float max_y = f_max(y0, y1) + half_w + 1.0f;
        
        int start_x = (int)min_x; if (start_x < 0) start_x = 0;
        int end_x = (int)max_x; if (end_x >= lw) end_x = lw - 1;
        int start_y = (int)min_y; if (start_y < 0) start_y = 0;
        int end_y = (int)max_y; if (end_y >= lh) end_y = lh - 1;
        
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len_sq = dx * dx + dy * dy;
        if (len_sq < 1e-5f) continue;
        
        for (int y = start_y; y <= end_y; y++) {
            for (int x = start_x; x <= end_x; x++) {
                if (is_pixel_clipped(x, y)) continue;
                float px = (float)x + 0.5f;
                float py = (float)y + 0.5f;
                
                float t = ((px - x0) * dx + (py - y0) * dy) / len_sq;
                t = f_clamp(t, 0.0f, 1.0f);
                float nx = x0 + t * dx;
                float ny = y0 + t * dy;
                float dist_sq = (px - nx) * (px - nx) + (py - ny) * (py - ny);
                
                if (dist_sq <= half_w_sq) {
                    float dist = __builtin_sqrtf(dist_sq);
                    float edge = half_w - dist;
                    float alpha_cov = f_clamp(edge + 0.5f, 0.0f, 1.0f);
                    
                    uint32_t a = (uint32_t)(((color >> 24) & 0xFF) * alpha_cov);
                    uint32_t src = (color & 0x00FFFFFF) | (a << 24);
                    int idx = y * lw + x;
                    lyr->pixels[idx] = blend_pixel(lyr->pixels[idx], src, (uint8_t)((src >> 24) & 0xFF));
                }
            }
        }
    }
    force_composite();
    return 1;
}

/* Trace path vertices with the full Quadro Brush Simulation Engine */
W_EXPORT int32_t w_path_stroke_brush(int32_t layer_idx, uint32_t color, float base_size) {
    if (layer_idx < 0 || layer_idx >= layer_count) return 0;
    if (!layers[layer_idx].pixels || g_path.count < 2) return 0;

    int old_active = active_layer;
    active_layer = layer_idx;
    if (base_size > 0.0f) {
        int sz = (int)base_size;
        if (sz < 1) sz = 1;
        brush_config.size = sz;
    }

    float last_x = 0, last_y = 0;
    int is_drawing = 0;

    for (uint32_t i = 0; i < g_path.count; i++) {
        path_point_t pt = g_path.points[i];
        int ix = (int)pt.x;
        int iy = (int)pt.y;
        if (pt.type == 1) { /* move_to */
            if (is_drawing) {
                w_brush_stroke_ext(2, (int)last_x, (int)last_y, (int)last_x, (int)last_y, color, 0, 1000, 0, 0);
            }
            w_brush_stroke_ext(0, ix, iy, ix, iy, color, 0, 1000, 0, 0);
            last_x = pt.x;
            last_y = pt.y;
            is_drawing = 1;
        } else if (pt.type == 2 || pt.type == 3) { /* line_to / close */
            w_brush_stroke_ext(1, ix, iy, (int)last_x, (int)last_y, color, 0, 1000, 0, 0);
            last_x = pt.x;
            last_y = pt.y;
        }
    }
    if (is_drawing) {
        w_brush_stroke_ext(2, (int)last_x, (int)last_y, (int)last_x, (int)last_y, color, 0, 1000, 0, 0);
    }

    active_layer = old_active;
    force_composite();
    return 1;
}

/* =========================================================================
 * Native Font & Glyph Engine Implementation
 * ========================================================================= */

/* Compact 5x7 aesthetic bitmap stroke glyph representation for ASCII 32..126 */
static const uint8_t FONT_5X7[95][5] = {
    {0x00, 0x00, 0x00, 0x00, 0x00}, /* ' ' */
    {0x00, 0x00, 0x5F, 0x00, 0x00}, /* '!' */
    {0x00, 0x07, 0x00, 0x07, 0x00}, /* '"' */
    {0x14, 0x7F, 0x14, 0x7F, 0x14}, /* '#' */
    {0x24, 0x2A, 0x7F, 0x2A, 0x12}, /* '$' */
    {0x23, 0x13, 0x08, 0x64, 0x62}, /* '%' */
    {0x36, 0x49, 0x55, 0x22, 0x50}, /* '&' */
    {0x00, 0x05, 0x03, 0x00, 0x00}, /* ''' */
    {0x00, 0x1C, 0x22, 0x41, 0x00}, /* '(' */
    {0x00, 0x41, 0x22, 0x1C, 0x00}, /* ')' */
    {0x08, 0x2A, 0x1C, 0x2A, 0x08}, /* '*' */
    {0x08, 0x08, 0x3E, 0x08, 0x08}, /* '+' */
    {0x00, 0x50, 0x30, 0x00, 0x00}, /* ',' */
    {0x08, 0x08, 0x08, 0x08, 0x08}, /* '-' */
    {0x00, 0x60, 0x60, 0x00, 0x00}, /* '.' */
    {0x20, 0x10, 0x08, 0x04, 0x02}, /* '/' */
    {0x3E, 0x51, 0x49, 0x45, 0x3E}, /* '0' */
    {0x00, 0x42, 0x7F, 0x40, 0x00}, /* '1' */
    {0x42, 0x61, 0x51, 0x49, 0x46}, /* '2' */
    {0x21, 0x41, 0x45, 0x4B, 0x31}, /* '3' */
    {0x18, 0x14, 0x12, 0x7F, 0x10}, /* '4' */
    {0x27, 0x45, 0x45, 0x45, 0x39}, /* '5' */
    {0x3C, 0x4A, 0x49, 0x49, 0x30}, /* '6' */
    {0x01, 0x71, 0x09, 0x05, 0x03}, /* '7' */
    {0x36, 0x49, 0x49, 0x49, 0x36}, /* '8' */
    {0x06, 0x49, 0x49, 0x29, 0x1E}, /* '9' */
    {0x00, 0x36, 0x36, 0x00, 0x00}, /* ':' */
    {0x00, 0x56, 0x36, 0x00, 0x00}, /* ';' */
    {0x00, 0x08, 0x14, 0x22, 0x41}, /* '<' */
    {0x14, 0x14, 0x14, 0x14, 0x14}, /* '=' */
    {0x41, 0x22, 0x14, 0x08, 0x00}, /* '>' */
    {0x02, 0x01, 0x51, 0x09, 0x06}, /* '?' */
    {0x32, 0x49, 0x79, 0x41, 0x3E}, /* '@' */
    {0x7E, 0x11, 0x11, 0x11, 0x7E}, /* 'A' */
    {0x7F, 0x49, 0x49, 0x49, 0x36}, /* 'B' */
    {0x3E, 0x41, 0x41, 0x41, 0x22}, /* 'C' */
    {0x7F, 0x41, 0x41, 0x22, 0x1C}, /* 'D' */
    {0x7F, 0x49, 0x49, 0x49, 0x41}, /* 'E' */
    {0x7F, 0x09, 0x09, 0x01, 0x01}, /* 'F' */
    {0x3E, 0x41, 0x41, 0x51, 0x32}, /* 'G' */
    {0x7F, 0x08, 0x08, 0x08, 0x7F}, /* 'H' */
    {0x00, 0x41, 0x7F, 0x41, 0x00}, /* 'I' */
    {0x20, 0x40, 0x41, 0x3F, 0x01}, /* 'J' */
    {0x7F, 0x08, 0x14, 0x22, 0x41}, /* 'K' */
    {0x7F, 0x40, 0x40, 0x40, 0x40}, /* 'L' */
    {0x7F, 0x02, 0x04, 0x02, 0x7F}, /* 'M' */
    {0x7F, 0x04, 0x08, 0x10, 0x7F}, /* 'N' */
    {0x3E, 0x41, 0x41, 0x41, 0x3E}, /* 'O' */
    {0x7F, 0x09, 0x09, 0x09, 0x06}, /* 'P' */
    {0x3E, 0x41, 0x51, 0x21, 0x5E}, /* 'Q' */
    {0x7F, 0x09, 0x19, 0x29, 0x46}, /* 'R' */
    {0x46, 0x49, 0x49, 0x49, 0x31}, /* 'S' */
    {0x01, 0x01, 0x7F, 0x01, 0x01}, /* 'T' */
    {0x3F, 0x40, 0x40, 0x40, 0x3F}, /* 'U' */
    {0x1F, 0x20, 0x40, 0x20, 0x1F}, /* 'V' */
    {0x7F, 0x20, 0x18, 0x20, 0x7F}, /* 'W' */
    {0x63, 0x14, 0x08, 0x14, 0x63}, /* 'X' */
    {0x03, 0x04, 0x78, 0x04, 0x03}, /* 'Y' */
    {0x61, 0x51, 0x49, 0x45, 0x43}, /* 'Z' */
    {0x00, 0x7F, 0x41, 0x41, 0x00}, /* '[' */
    {0x02, 0x04, 0x08, 0x10, 0x20}, /* '\' */
    {0x00, 0x41, 0x41, 0x7F, 0x00}, /* ']' */
    {0x04, 0x02, 0x01, 0x02, 0x04}, /* '^' */
    {0x40, 0x40, 0x40, 0x40, 0x40}, /* '_' */
    {0x00, 0x01, 0x02, 0x04, 0x00}, /* '`' */
    {0x20, 0x54, 0x54, 0x54, 0x78}, /* 'a' */
    {0x7F, 0x48, 0x44, 0x44, 0x38}, /* 'b' */
    {0x38, 0x44, 0x44, 0x44, 0x20}, /* 'c' */
    {0x38, 0x44, 0x44, 0x48, 0x7F}, /* 'd' */
    {0x38, 0x54, 0x54, 0x54, 0x18}, /* 'e' */
    {0x08, 0x7E, 0x09, 0x01, 0x02}, /* 'f' */
    {0x08, 0x14, 0x54, 0x54, 0x3C}, /* 'g' */
    {0x7F, 0x08, 0x04, 0x04, 0x78}, /* 'h' */
    {0x00, 0x44, 0x7D, 0x40, 0x00}, /* 'i' */
    {0x20, 0x40, 0x44, 0x3D, 0x00}, /* 'j' */
    {0x00, 0x7F, 0x10, 0x28, 0x44}, /* 'k' */
    {0x00, 0x41, 0x7F, 0x40, 0x00}, /* 'l' */
    {0x7C, 0x04, 0x18, 0x04, 0x78}, /* 'm' */
    {0x7C, 0x08, 0x04, 0x04, 0x78}, /* 'n' */
    {0x38, 0x44, 0x44, 0x44, 0x38}, /* 'o' */
    {0x7C, 0x14, 0x14, 0x14, 0x08}, /* 'p' */
    {0x08, 0x14, 0x14, 0x18, 0x7C}, /* 'q' */
    {0x7C, 0x08, 0x04, 0x04, 0x08}, /* 'r' */
    {0x48, 0x54, 0x54, 0x54, 0x20}, /* 's' */
    {0x04, 0x3F, 0x44, 0x40, 0x20}, /* 't' */
    {0x3C, 0x40, 0x40, 0x20, 0x7C}, /* 'u' */
    {0x1C, 0x20, 0x40, 0x20, 0x1C}, /* 'v' */
    {0x3C, 0x40, 0x30, 0x40, 0x3C}, /* 'w' */
    {0x44, 0x28, 0x10, 0x28, 0x44}, /* 'x' */
    {0x0C, 0x50, 0x50, 0x50, 0x3C}, /* 'y' */
    {0x44, 0x64, 0x54, 0x4C, 0x44}, /* 'z' */
    {0x00, 0x08, 0x36, 0x41, 0x00}, /* '{' */
    {0x00, 0x00, 0x7F, 0x00, 0x00}, /* '|' */
    {0x00, 0x41, 0x36, 0x08, 0x00}, /* '}' */
    {0x08, 0x08, 0x2A, 0x1C, 0x08}  /* '~' */
};

W_EXPORT void w_font_measure_text(const char *text, float size, float tracking, float *out_w_h) {
    if (!out_w_h) return;
    if (!text || size <= 0.0f) {
        out_w_h[0] = 0.0f;
        out_w_h[1] = 0.0f;
        return;
    }
    float scale = size / 7.0f;
    float char_w = (5.0f * scale) + tracking;
    float max_line_w = 0.0f;
    float curr_line_w = 0.0f;
    int line_count = 1;
    
    while (*text) {
        char c = *text++;
        if (c == '\n') {
            if (curr_line_w > max_line_w) max_line_w = curr_line_w;
            curr_line_w = 0.0f;
            line_count++;
        } else {
            curr_line_w += char_w;
        }
    }
    if (curr_line_w > max_line_w) max_line_w = curr_line_w;
    
    out_w_h[0] = max_line_w;
    out_w_h[1] = (float)line_count * size * 1.2f;
}

W_EXPORT int32_t w_font_draw_text_transform(int32_t layer_idx, float x, float y, const char *text, float size, uint32_t color, float tracking, float line_height, float rotation_deg, float scale_x, float scale_y, float pivot_x, float pivot_y, int32_t alignment) {
    if (layer_idx < 0 || layer_idx >= layer_count) return 0;
    layer_t *lyr = &layers[layer_idx];
    if (!lyr->pixels || !text || size <= 0.0f) return 0;
    
    int lw = lyr->width;
    int lh = lyr->height;
    float scale = size / 7.0f;
    float advance_x = (5.0f * scale) + tracking;
    float line_step = line_height > 0.0f ? line_height : (size * 1.25f);
    
    int sin_v = 0, cos_v = 1024;
    w_sincos_deg((int)rotation_deg, &sin_v, &cos_v);
    float cos_a = (float)cos_v / 1024.0f;
    float sin_a = (float)sin_v / 1024.0f;
    float sx = scale_x != 0.0f ? scale_x : 1.0f;
    float sy = scale_y != 0.0f ? scale_y : 1.0f;
    
    const char *line_start = text;
    float cursor_y = y;
    
    while (*line_start) {
        const char *p = line_start;
        int line_char_count = 0;
        while (*p && *p != '\n') {
            line_char_count++;
            p++;
        }
        
        float line_w = (float)line_char_count * advance_x;
        float align_offset_x = 0.0f;
        if (alignment == 1) { /* Center */
            align_offset_x = -line_w * 0.5f;
        } else if (alignment == 2) { /* Right */
            align_offset_x = -line_w;
        }
        
        float cursor_x = x + align_offset_x;
        for (int i = 0; i < line_char_count; i++) {
            char c = line_start[i];
            if (c < 32 || c > 126) c = '?';
            const uint8_t *glyph = FONT_5X7[c - 32];
            
            for (int col = 0; col < 5; col++) {
                uint8_t bits = glyph[col];
                for (int row = 0; row < 7; row++) {
                    if (bits & (1 << row)) {
                        if (rotation_deg == 0.0f && sx == 1.0f && sy == 1.0f) {
                            /* Fast Axis-Aligned Path */
                            int px_start = (int)(cursor_x + (float)col * scale);
                            int px_end   = (int)(cursor_x + (float)(col + 1) * scale + 0.5f);
                            int py_start = (int)(cursor_y + (float)row * scale);
                            int py_end   = (int)(cursor_y + (float)(row + 1) * scale + 0.5f);
                            
                            for (int py = py_start; py <= py_end; py++) {
                                if (py < 0 || py >= lh) continue;
                                for (int px = px_start; px <= px_end; px++) {
                                    if (px < 0 || px >= lw) continue;
                                    if (is_pixel_clipped(px, py)) continue;
                                    int idx = py * lw + px;
                                    lyr->pixels[idx] = blend_pixel(lyr->pixels[idx], color, (uint8_t)((color >> 24) & 0xFF));
                                }
                            }
                        } else {
                            /* Transformed Path (Rotation, Scaling, Pivot) */
                            float lx0 = (cursor_x + (float)col * scale) - pivot_x;
                            float lx1 = (cursor_x + (float)(col + 1) * scale) - pivot_x;
                            float ly0 = (cursor_y + (float)row * scale) - pivot_y;
                            float ly1 = (cursor_y + (float)(row + 1) * scale) - pivot_y;
                            
                            lx0 *= sx; lx1 *= sx;
                            ly0 *= sy; ly1 *= sy;
                            
                            float cx0 = pivot_x + lx0 * cos_a - ly0 * sin_a;
                            float cy0 = pivot_y + lx0 * sin_a + ly0 * cos_a;
                            
                            float cx1 = pivot_x + lx1 * cos_a - ly0 * sin_a;
                            float cy1 = pivot_y + lx1 * sin_a + ly0 * cos_a;
                            
                            float cx2 = pivot_x + lx1 * cos_a - ly1 * sin_a;
                            float cy2 = pivot_y + lx1 * sin_a + ly1 * cos_a;
                            
                            float cx3 = pivot_x + lx0 * cos_a - ly1 * sin_a;
                            float cy3 = pivot_y + lx0 * sin_a + ly1 * cos_a;
                            
                            float min_x = cx0;
                            if (cx1 < min_x) min_x = cx1;
                            if (cx2 < min_x) min_x = cx2;
                            if (cx3 < min_x) min_x = cx3;
                            
                            float max_x = cx0;
                            if (cx1 > max_x) max_x = cx1;
                            if (cx2 > max_x) max_x = cx2;
                            if (cx3 > max_x) max_x = cx3;
                            
                            float min_y = cy0;
                            if (cy1 < min_y) min_y = cy1;
                            if (cy2 < min_y) min_y = cy2;
                            if (cy3 < min_y) min_y = cy3;
                            
                            float max_y = cy0;
                            if (cy1 > max_y) max_y = cy1;
                            if (cy2 > max_y) max_y = cy2;
                            if (cy3 > max_y) max_y = cy3;
                            
                            int ix0 = (int)min_x;
                            int ix1 = (int)(max_x + 0.999f);
                            int iy0 = (int)min_y;
                            int iy1 = (int)(max_y + 0.999f);
                            
                            if (ix0 < 0) ix0 = 0;
                            if (ix1 >= lw) ix1 = lw - 1;
                            if (iy0 < 0) iy0 = 0;
                            if (iy1 >= lh) iy1 = lh - 1;
                            
                            for (int py = iy0; py <= iy1; py++) {
                                for (int px = ix0; px <= ix1; px++) {
                                    if (is_pixel_clipped(px, py)) continue;
                                    int idx = py * lw + px;
                                    lyr->pixels[idx] = blend_pixel(lyr->pixels[idx], color, (uint8_t)((color >> 24) & 0xFF));
                                }
                            }
                        }
                    }
                }
            }
            cursor_x += advance_x;
        }
        
        if (*p == '\n') p++;
        line_start = p;
        cursor_y += line_step;
    }
    
    force_composite();
    return 1;
}

W_EXPORT int32_t w_font_draw_text(int32_t layer_idx, float x, float y, const char *text, float size, uint32_t color, float tracking, float line_height) {
    return w_font_draw_text_transform(layer_idx, x, y, text, size, color, tracking, line_height, 0.0f, 1.0f, 1.0f, x, y, 0);
}

/* =========================================================================
 * Universal Dynamic Brush Engine Integration (Physics & Splines)
 * ========================================================================= */
#include "quadro_brush_dynamics.c"

static w_dyn_brush_def_t g_dyn_brush;
static w_dyn_brush_state_t g_dyn_brush_state;
static bool g_dyn_brush_initialized = false;

static void quadro_dyn_render_dab(void *surface_ctx, const w_dyn_dab_t *dab) {
    (void)surface_ctx;
    int w = 0, h = 0;
    uint32_t *pix = get_current_draw_target(&w, &h);
    if (!pix || w <= 0 || h <= 0) return;
    w_dyn_dab_t effective = *dab;
    if (realism_enabled) {
        float p = realism_clamp(g_dyn_brush_state.pressure, 0, 1);
        realism_update(dab->x, dab->y, p,
            realism_abs(g_dyn_brush_state.tilt_x) + realism_abs(g_dyn_brush_state.tilt_y), dab->radius);
        realism_base_moisture = brush_config.water*.01f + brush_config.wetness*.005f;
        effective.x += realism_sample.offset_x;
        effective.y += realism_sample.offset_y;
        effective.radius *= realism_sample.size;
        effective.aspect_ratio /= realism_sample.aspect;
        if (p > .001f && realism_params[15] != 100) effective.radius *= realism_pressure(p, realism_params[15])/p;
        effective.opacity *= realism_sample.flow * realism_sample.pigment * realism_sample.opacity;
        if (p > .001f && realism_params[16] != 100) effective.opacity *= realism_pressure(p, realism_params[16])/p;
    }
    w_dyn_surface_render_dab_stateful(pix, w, h, &effective, &g_dyn_brush_state);
    // Match the rasterizer's conservative bounds, including ellipse and realism.
    if (effective.radius > 0.1f && effective.opacity > 0.001f) {
        float aspect = effective.aspect_ratio < 1.0f ? 1.0f : effective.aspect_ratio;
        float extent = effective.radius * aspect * 1.5f + 2.0f;
        int ox = layers[active_layer].x, oy = layers[active_layer].y;
        mark_dirty_rect((int)(effective.x - extent) + ox, (int)(effective.y - extent) + oy,
                        (int)(effective.x + extent) + ox, (int)(effective.y + extent) + oy);
    }
}

W_EXPORT void w_brush_dyn_init(void) {
    w_dyn_brush_init(&g_dyn_brush);
    w_dyn_brush_state_init(&g_dyn_brush_state);
    g_dyn_brush_initialized = true;
}

W_EXPORT void w_brush_dyn_set_base(int32_t setting, float value) {
    if (!g_dyn_brush_initialized) w_brush_dyn_init();
    w_dyn_brush_set_base(&g_dyn_brush, setting, value);
}

W_EXPORT float w_brush_dyn_get_base(int32_t setting) {
    if (!g_dyn_brush_initialized) w_brush_dyn_init();
    return w_dyn_brush_get_base(&g_dyn_brush, setting);
}

W_EXPORT void w_brush_dyn_set_curve(int32_t setting, int32_t input_idx, int32_t npoints, const float *x, const float *y) {
    if (!g_dyn_brush_initialized) w_brush_dyn_init();
    w_dyn_brush_set_curve(&g_dyn_brush, setting, input_idx, npoints, x, y);
}

W_EXPORT void w_brush_dyn_clear_curve(int32_t setting, int32_t input_idx) {
    if (!g_dyn_brush_initialized) w_brush_dyn_init();
    w_dyn_brush_clear_curve(&g_dyn_brush, setting, input_idx);
}

W_EXPORT void w_brush_dyn_reset_state(void) {
    w_dyn_brush_state_reset(&g_dyn_brush_state);
    realism_begin();
}

W_EXPORT void w_brush_dyn_stroke_to(float x, float y, float pressure, float tilt_x, float tilt_y, float dtime, float viewzoom) {
    if (!g_dyn_brush_initialized) w_brush_dyn_init();
    init_surface_if_needed();
    w_dyn_brush_stroke_to(&g_dyn_brush, &g_dyn_brush_state, x, y, pressure, tilt_x, tilt_y, dtime, viewzoom, 0, quadro_dyn_render_dab);
}

/* Backwards compatibility aliases */
W_EXPORT void w_mypaint_brush_init(void) { w_brush_dyn_init(); }
W_EXPORT void w_mypaint_brush_set_base(int32_t s, float v) { w_brush_dyn_set_base(s, v); }
W_EXPORT float w_mypaint_brush_get_base(int32_t s) { return w_brush_dyn_get_base(s); }
W_EXPORT void w_mypaint_brush_set_curve(int32_t s, int32_t i, int32_t n, const float *x, const float *y) { w_brush_dyn_set_curve(s, i, n, x, y); }
W_EXPORT void w_mypaint_brush_clear_curve(int32_t s, int32_t i) { w_brush_dyn_clear_curve(s, i); }
W_EXPORT void w_mypaint_brush_reset_state(void) { w_brush_dyn_reset_state(); }
W_EXPORT void w_mypaint_brush_stroke_to(float x, float y, float p, float tx, float ty, float dt, float z) { w_brush_dyn_stroke_to(x, y, p, tx, ty, dt, z); }

/* =========================================================================
 * Oklab & Oklch Perceptual Color Engine Exports
 * ========================================================================= */
W_EXPORT void w_color_rgb_to_oklab_exp(uint32_t argb, float *out_lab) {
    w_color_rgb_to_oklab(argb, out_lab);
}

W_EXPORT uint32_t w_color_oklab_to_rgb_exp(float L, float a, float b, uint32_t alpha) {
    return w_color_oklab_to_rgb(L, a, b, alpha);
}

W_EXPORT void w_color_rgb_to_oklch_exp(uint32_t argb, float *out_lch) {
    w_color_rgb_to_oklch(argb, out_lch);
}

W_EXPORT uint32_t w_color_oklch_to_rgb_exp(float L, float C, float h_deg, uint32_t alpha) {
    return w_color_oklch_to_rgb(L, C, h_deg, alpha);
}

W_EXPORT uint32_t w_color_oklab_lerp_exp(uint32_t col_a, uint32_t col_b, float t) {
    return w_color_oklab_lerp(col_a, col_b, t);
}

W_EXPORT int32_t w_color_harmony_exp(uint32_t base_color, int32_t harmony_type, uint32_t *out_palette, int32_t max_count) {
    return w_color_generate_harmony(base_color, harmony_type, out_palette, max_count);
}

/* =========================================================================
 * Parametric Easing & Bézier Curve Exports
 * ========================================================================= */
W_EXPORT float w_easing_evaluate(int32_t ease_type, float t) {
    return w_easing_eval(ease_type, t);
}

W_EXPORT float w_bezier_easing_evaluate(float x1, float y1, float x2, float y2, float t) {
    return w_bezier_easing_eval(x1, y1, x2, y2, t);
}

W_EXPORT float w_anim_eval_property(float start_val, float end_val, float t, int32_t ease_type) {
    return w_anim_evaluate_property(start_val, end_val, t, ease_type);
}

W_EXPORT float w_anim_eval_property_bezier(float start_val, float end_val, float t, float x1, float y1, float x2, float y2) {
    return w_anim_evaluate_property_bezier(start_val, end_val, t, x1, y1, x2, y2);
}

/* =========================================================================
 * Native Animated GIF89a Export Implementation
 * ========================================================================= */
static w_gif_encoder_t g_gif_encoder = {0};
static uint8_t *g_gif_buffer = 0;
static uint32_t g_gif_buffer_cap = 0;
static uint8_t *g_gif_temp_indexed = 0;
static uint32_t g_gif_temp_indexed_cap = 0;

static uint8_t* quadro_gif_grow(w_gif_encoder_t *enc, uint32_t needed_capacity) {
    uint8_t *new_buf = (uint8_t*)canvas_alloc(needed_capacity);
    if (enc->buffer && enc->size > 0 && new_buf) {
        for (uint32_t i = 0; i < enc->size; i++) {
            new_buf[i] = enc->buffer[i];
        }
    }
    g_gif_buffer = new_buf;
    g_gif_buffer_cap = needed_capacity;
    return new_buf;
}

W_EXPORT uint8_t* w_gif_get_buffer(uint32_t size) {
    if (size > g_gif_buffer_cap) {
        g_gif_buffer = (uint8_t*)canvas_alloc(size + 65536);
        g_gif_buffer_cap = size + 65536;
    }
    return g_gif_buffer;
}

W_EXPORT int32_t w_gif_start(int32_t width, int32_t height, int32_t loop_count) {
    if (width <= 0) width = doc_width;
    if (height <= 0) height = doc_height;

    uint32_t min_cap = (uint32_t)(width * height * 4 + 65536);
    uint8_t *buf = w_gif_get_buffer(min_cap);

    uint32_t num_pix = (uint32_t)(width * height);
    if (num_pix > g_gif_temp_indexed_cap) {
        g_gif_temp_indexed = (uint8_t*)canvas_alloc(num_pix + 1024);
        g_gif_temp_indexed_cap = num_pix + 1024;
    }

    w_gif_init(&g_gif_encoder, buf, g_gif_buffer_cap, width, height, loop_count);
    g_gif_encoder.grow = quadro_gif_grow;
    return 1;
}

W_EXPORT int32_t w_gif_append_layer_frame(int32_t layer_idx, int32_t delay_ms) {
    if (!g_gif_encoder.buffer || layer_idx < 0 || layer_idx >= layer_count || !layers[layer_idx].in_use) return -1;
    uint32_t *pix = layers[layer_idx].pixels;
    if (!pix) return -1;
    return w_gif_write_frame(&g_gif_encoder, pix, delay_ms, g_gif_temp_indexed);
}

W_EXPORT int32_t w_gif_append_composite_frame(int32_t delay_ms) {
    if (!g_gif_encoder.buffer) return -1;
    force_composite();
    if (!out_pixels) return -1;
    return w_gif_write_frame(&g_gif_encoder, out_pixels, delay_ms, g_gif_temp_indexed);
}

W_EXPORT int32_t w_gif_finalize(void) {
    if (!g_gif_encoder.buffer) return 0;
    return w_gif_finish(&g_gif_encoder);
}

W_EXPORT int32_t w_gif_get_size(void) {
    return (int32_t)g_gif_encoder.size;
}

/* =========================================================================
 * Vector Polygon Boolean Operations Implementation
 * ========================================================================= */
W_EXPORT int32_t w_polygon_boolean_clip(int32_t op_type, const int32_t *subj_xy, int32_t subj_count, const int32_t *clip_xy, int32_t clip_count, int32_t *out_xy, int32_t max_out_points) {
    return w_polygon_clip(op_type, subj_xy, subj_count, clip_xy, clip_count, out_xy, max_out_points);
}

W_EXPORT int32_t w_vector_boolean_shapes(int32_t op_type, int32_t subj_obj_id, int32_t clip_obj_id, int32_t target_layer_idx) {
    w_vstroke_internal_t *subj = find_vstroke(-1, subj_obj_id, 0, 0);
    w_vstroke_internal_t *clip = find_vstroke(-1, clip_obj_id, 0, 0);
    if (!subj || !clip || subj->point_count < 3 || clip->point_count < 3) return -1;

    int32_t *s_xy = (int32_t*)canvas_alloc(subj->point_count * 2 * sizeof(int32_t));
    int32_t *c_xy = (int32_t*)canvas_alloc(clip->point_count * 2 * sizeof(int32_t));
    int32_t *out_xy = (int32_t*)canvas_alloc(256 * 2 * sizeof(int32_t));

    for (int i = 0; i < subj->point_count; i++) {
        s_xy[i * 2] = subj->points[i].x;
        s_xy[i * 2 + 1] = subj->points[i].y;
    }
    for (int i = 0; i < clip->point_count; i++) {
        c_xy[i * 2] = clip->points[i].x;
        c_xy[i * 2 + 1] = clip->points[i].y;
    }

    int32_t out_count = w_polygon_clip(op_type, s_xy, subj->point_count, c_xy, clip->point_count, out_xy, 256);
    if (out_count < 3) return -1;

    int lidx = target_layer_idx >= 0 ? target_layer_idx : (active_layer >= 0 ? active_layer : 0);
    ensure_vlayer_capacity(lidx + 1);
    w_vlayer_internal_t *vl = &vlayers[lidx];
    ensure_vstroke_capacity(vl, vl->count + 1);

    w_vstroke_internal_t *st = &vl->strokes[vl->count++];
    st->id = vector_next_stroke_id++;
    st->layer_idx = lidx;
    st->shape_type = W_VSHAPE_POLY;
    st->color = subj->color;
    st->fill_color = subj->fill_color;
    st->stroke_width = subj->stroke_width;
    st->eraser = subj->eraser;
    st->closed = 1;
    st->config = subj->config;
    st->point_count = 0;
    ensure_vpoint_capacity(st, out_count);

    for (int i = 0; i < out_count; i++) {
        w_vpoint_t *pt = &st->points[st->point_count++];
        pt->x = out_xy[i * 2];
        pt->y = out_xy[i * 2 + 1];
        pt->pressure = 1000;
        pt->tilt_x = 0;
        pt->tilt_y = 0;
    }

    recalculate_bbox(st);
    return st->id;
}

/* =========================================================================
 * Native Image Ingestion Implementation
 * ========================================================================= */
W_EXPORT int32_t w_image_load_auto_dimensions(const uint8_t *file_data, uint32_t file_len, int32_t *out_w_h) {
    int32_t w = 0, h = 0;
    int32_t res = w_image_get_dimensions(file_data, file_len, &w, &h);
    if (out_w_h) {
        out_w_h[0] = w;
        out_w_h[1] = h;
    }
    return res;
}

W_EXPORT int32_t w_image_load_to_layer(int32_t layer_idx, const uint8_t *file_data, uint32_t file_len) {
    if (!file_data || file_len < 4) return 0;
    if (layer_idx < 0 || layer_idx >= layer_count || !layers[layer_idx].in_use) return 0;

    int32_t w = 0, h = 0;
    uint32_t *pix = layers[layer_idx].pixels;
    int32_t max_p = layers[layer_idx].width * layers[layer_idx].height;
    if (!pix || max_p <= 0) return 0;

    int32_t decoded = w_image_decode_auto(file_data, file_len, pix, max_p, &w, &h);
    if (decoded > 0) {
        mark_dirty_rect(0, 0, layers[layer_idx].width, layers[layer_idx].height);
    }
    return decoded;
}

