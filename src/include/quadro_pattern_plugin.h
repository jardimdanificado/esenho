#ifndef QUADRO_PATTERN_PLUGIN_H
#define QUADRO_PATTERN_PLUGIN_H

#include <stdint.h>

/* Input passed to freestanding wasm32 pattern plugins (exact 48-byte layout). */
typedef struct {
    float left;
    float top;
    float right;
    float bottom;
    float width;
    float height;
    float cx;
    float cy;
    float spacing;
    float angle_deg;
    float jitter;
    uint32_t seed;
} w_pattern_input_t;

/*
 * Required export:
 *   int32_t w_pattern_generate(
 *       const w_pattern_input_t *in,
 *       float *out_pts,      // packed [x, y, pressure] triples (max_points * 3 floats)
 *       int32_t max_points,
 *       int32_t *out_counts, // point count per polyline (max_polys ints)
 *       int32_t max_polys
 *   );
 * Returns: number of polylines written (0..max_polys), or negative on error.
 *
 * Optional exports:
 *   const char *w_pattern_get_info(void); // JSON metadata string
 *   uint32_t w_wasm_heap_base(void);      // 16-byte aligned &__heap_base
 */

#endif
