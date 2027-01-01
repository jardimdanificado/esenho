#include "quadro_brush_context.h"
#include "quadro_brush_realism.h"
#include "quadro_brush_footprint.h"
#include "quadro_brush_mix.h"
#include "esenho_surface.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"id\":\"parametric\",\"title\":\"Parametric\",\"category\":\"Painting\",\"contextVersion\":2,\"inputs\":[\"size\",\"pressure\",\"angle\",\"tilt\",\"speed\",\"color\",\"surface\",\"heightMap\",\"waterMap\",\"texture\",\"tip\",\"dual\",\"opacity\",\"spacing\"]}";
}

typedef struct {
    int32_t distance;
    float spacing;
    uint32_t pickup;
} parametric_stroke_t;

/* Optional space in the host's zeroed stroke state. Smaller hosts still
 * need only parametric_stroke_t. A zero radius never matches a live dab. */
typedef struct {
    float dx, dy, radius;
    uint8_t samples[4];
} circle_edge_t;

/* A prime number of entries that fits with the stroke in 4096 bytes. */
enum { CIRCLE_EDGE_SLOTS = 251 };
typedef struct {
    parametric_stroke_t stroke;
    circle_edge_t edges[CIRCLE_EDGE_SLOTS];
} cached_stroke_t;

typedef struct {
    const uint32_t *pixels;
    int x, y, width;
} dab_source_t;
static inline uint32_t dab_source_at(const dab_source_t *source, int x, int y) {
    return source->pixels[(y - source->y) * source->width + x - source->x];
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
W_COVERAGE_INLINE uint32_t accumulate_subpixel_coverage(uint32_t *stroke_subpixel_mask, int index, uint32_t alpha,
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

static void render_parametric_dab(w_brush_context_t *ctx, uint32_t *pix, int w, int h, float cx, float cy, uint32_t color, int eraser, int move_dx, int move_dy, float dab_r, int dab_angle, int dab_flow_pct, int cur_d) {
    const w_brush_config_t brush_config = *ctx->config;
    int is_alpha_locked = ctx->alpha_locked;
    uint32_t *stroke_tag = ctx->coverage.tags, *stroke_orig = ctx->coverage.original;
    uint32_t *stroke_subpixel_mask = ctx->coverage.subpixels;
    uint8_t *stroke_mask = ctx->coverage.mask, *g_water_map = ctx->water, *g_height_map = ctx->height;
    uint32_t stroke_generation = ctx->coverage.generation;
    uint32_t *dab_source_pixels = ctx->scratch;
    float rf = dab_r > 0 ? dab_r : (float)brush_config.size;
    if (rf < 0.05f) rf = 0.05f;
    int r = (int)__builtin_ceilf(rf);
    realism_dab_radius = rf;
    int roundness = brush_config.roundness > 0 ? brush_config.roundness : 100;
    if (realism_enabled) roundness = (int)realism_clamp(roundness * realism_sample.aspect, 1, 100);
    float roundness_scale = (roundness == 100) ? 1.0f : (100.0f / (float)roundness);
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
        eff_angle = (eff_angle + ctx->stroke_heading_deg + 360) % 360;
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

    w_brush_dirty(ctx, min_x, min_y, max_x, max_y);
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
        if (required > ctx->scratch_pixels) return;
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



    uint32_t max_stroke_a = (255 * brush_config.opacity) / 100;
    if (max_stroke_a < 1 && brush_config.opacity > 0) max_stroke_a = 1;

    int shape_id = ctx->tip.pixels ? brush_config.shape : 0;
    const wframebuffer_t *stex = &ctx->tip, *dtex = &ctx->dual_tip;
    int is_builtin_circle = shape_id == 0, is_builtin_square = shape_id == 1;
    int has_dual = dtex->pixels != NULL;
    int dual_r = has_dual ? ((r * brush_config.dual_size) / 100) : 1;
    if (dual_r < 1) dual_r = 1;

    int has_tex = (brush_config.tex_mode > 0 || (ctx->texture.pixels && ctx->texture.width > 0));

    update_hardness_lut(brush_config.hardness);
    /* The four-sample coverage mask is only worth its cost for the analytic
     * circle/square tips. A textured tip already carries its own antialiased
     * alpha; supersampling it four times per pixel cost ~5x more per dab for no
     * visible gain. Bilinear tip sampling is used for those tips instead. */
    int area_tip = brush_config.subpixel && (shape_id == 0 || shape_id == 1);
    /* A solid sample of plain, opaque paint replaces the destination.
     * Exclude anything that can change coverage, mix colors, consume random
     * numbers or deposit material in the pixel loop. */
    int opaque_paint = (is_builtin_circle || is_builtin_square) &&
        brush_config.type == W_MODE_DRAW && !eraser && !is_alpha_locked &&
        dab_flow_a == 255 && max_stroke_a == 255 && (color >> 24) == 255 &&
        !brush_config.buildup && !has_dual && !has_tex && !ctx->surface &&
        !realism_coverage_enabled && !realism_params[19] &&
        !brush_config.grain && !brush_config.fringe && !brush_config.granulation &&
        !brush_config.smudge_strength && !brush_config.bleed && !brush_config.dab_blend &&
        !brush_config.water && !brush_config.impasto &&
        stroke_tag && stroke_orig && stroke_mask && stroke_subpixel_mask;
    /* For small round tips many successive dabs visit the same edge
     * coordinates. Larger circumferences quickly evict the entire table. */
    circle_edge_t *edges = area_tip && is_builtin_circle && is_unrotated &&
        roundness_scale == 1 && brush_config.hardness == 100 && rf <= 16 &&
        ctx->state_bytes >= sizeof(cached_stroke_t) ? ((cached_stroke_t *)ctx->state)->edges : NULL;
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
            int idx = row_idx + x;
            /* A rounded mask of 255 alone doesn't guarantee four full
             * samples. Check the actual lanes and the current paint color. */
            if (opaque_paint && stroke_tag[idx] == stroke_generation &&
                stroke_mask[idx] == 255 && (!area_tip || stroke_subpixel_mask[idx] == 0xffffffffu) &&
                pix[idx] == color) continue;
            if (w_brush_clipped(ctx, x, y)) continue;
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
            if (opaque_paint && (area_tip ? solid_area :
                    is_builtin_square || brush_config.hardness == 100 || dist_sq <= inner_r_sq)) {
                if (stroke_tag[idx] != stroke_generation) {
                    stroke_tag[idx] = stroke_generation;
                    stroke_orig[idx] = pix[idx];
                    stroke_subpixel_mask[idx] = 0;
                }
                if (area_tip) stroke_subpixel_mask[idx] = 0xffffffffu;
                stroke_mask[idx] = 255;
                pix[idx] = color;
                continue;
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
                circle_edge_t *edge = NULL;
                if (edges) {
                    /* Quarter pixels select a slot only. Require exact float
                     * equality before reusing any of the four samples. */
                    uint32_t key = (uint32_t)(int)(dx*4) + 37u*(uint32_t)(int)(dy*4);
                    edge = &edges[key % CIRCLE_EDGE_SLOTS];
                }
                int soft_rim_center = is_builtin_circle && brush_config.hardness < 100 &&
                    rf * (float)(100 - brush_config.hardness) >= 100.0f;
                if (edge && edge->dx == dx && edge->dy == dy && edge->radius == rf) {
                    for (int i=0; i<4; ++i) {
                        subpixel_shape[i] = edge->samples[i];
                        total += subpixel_shape[i];
                    }
                    edge = NULL;
                } else if (soft_rim_center) {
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
                if (edge) {
                    edge->dx = dx;
                    edge->dy = dy;
                    edge->radius = rf;
                    for (int i=0; i<4; ++i) edge->samples[i] = subpixel_shape[i];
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
                if (w_brush_random(ctx) < grain_threshold) continue;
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
                uint32_t tex_a = w_sample_texture_image(ctx->texture, brush_config.tex_mode, x, y, brush_config.tex_angle, eff_tex_scale, brush_config.tex_contrast, a);
                int g = brush_config.grain;
                if (g <= 0) g = 100;
                if (g > 100) g = 100;
                a = (a * (100 - g) + tex_a * g) / 100;
            }

            if (ctx->surface && !eraser) a = (uint32_t)(a * surface_contact_for(ctx->surface, x, y) + 0.5f);
            if (realism_coverage_enabled) {
                float moisture = brush_config.water*.01f + brush_config.wetness*.005f;
                if (g_water_map) moisture += g_water_map[row_idx+x]/255.0f;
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
                uint32_t grain_h = w_sample_texture_image(ctx->texture, 1 /* paper */, x, y, 0, eff_gran_scale, 100, 128);
                int gran_factor = 256 + ((128 - (int)grain_h) * brush_config.granulation) / 50;
                if (gran_factor < 20) gran_factor = 20;
                if (gran_factor > 512) gran_factor = 512;
                a = (a * gran_factor) >> 8;
                if (a > 255) a = 255;
            }

            if (a == 0) continue;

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
                            ? accumulate_subpixel_coverage(stroke_subpixel_mask, idx,a,shape_a,subpixel_shape,limit)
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

                uint32_t res = w_mix_paint(brush_config.pigment_mode, src_p, dst_p, eff_t);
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
                            local_c = w_mix_paint(brush_config.pigment_mode, src_p, local_c, brush_config.smudge_strength);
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
                    target_c = w_mix_paint(brush_config.pigment_mode, color, local_c, brush_rate);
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
                        target_color = w_mix_paint(brush_config.pigment_mode, src_p, target_color, brush_config.smudge_strength);
                    }
                }
                if (brush_config.bleed > 0 && g_water_map && g_water_map[idx] > 0 && orig_a > 0) {
                    int wet_blend = (brush_config.bleed * (int)g_water_map[idx]) / 255;
                    if (wet_blend > 80) wet_blend = 80;
                    target_color = w_mix_paint(brush_config.pigment_mode, dst_p, target_color, wet_blend);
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
                            ? accumulate_subpixel_coverage(stroke_subpixel_mask, idx,a,shape_a,subpixel_shape,limit)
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
                        if (r_comp < 0) r_comp = 0;
                        if (r_comp > 255) r_comp = 255;
                        if (g_comp < 0) g_comp = 0;
                        if (g_comp > 255) g_comp = 255;
                        if (b_comp < 0) b_comp = 0;
                        if (b_comp > 255) b_comp = 255;
                        pix[idx] = (cur & 0xFF000000) | (b_comp << 16) | (g_comp << 8) | r_comp;
                    }
                }
            }
        }
    }
}

static void render_stroke_dab(w_brush_context_t *ctx, uint32_t *pix, int w, int h, float cx, float cy, float dx, float dy, float dist,
                              uint32_t color, int32_t eraser, int move_dx, int move_dy,
                              int cur_d, int32_t pressure, int32_t tilt_x, int32_t tilt_y) {
    const w_brush_config_t brush_config = *ctx->config;
    parametric_stroke_t *stroke = ctx->state;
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
        int sj = (int)(w_brush_random(ctx) % (brush_config.size_jitter + 1));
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
        int aj = (int)(w_brush_random(ctx) % (brush_config.angle_jitter + 1));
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
        int oj = (int)(w_brush_random(ctx) % (brush_config.opacity_jitter + 1));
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
                stroke->pickup = w_mix_paint(brush_config.pigment_mode, under_p, stroke->pickup, brush_config.color_pickup);
            }
        }
        dab_color = stroke->pickup;
    }

    if (brush_config.color_jitter > 0) {
        int h_val = 0, s_val = 0, v_val = 0;
        w_rgb_to_hsv(dab_color, &h_val, &s_val, &v_val);
        int cj = brush_config.color_jitter;
        int h_j = ((int)(w_brush_random(ctx) % (cj * 2 + 1))) - cj;
        int s_j = ((int)(w_brush_random(ctx) % (cj + 1))) - (cj / 2);
        int v_j = ((int)(w_brush_random(ctx) % (cj + 1))) - (cj / 2);
        h_val = (h_val + h_j) % 360; if (h_val < 0) h_val += 360;
        s_val = s_val + (s_j * 255) / 100; if (s_val < 0) s_val = 0; if (s_val > 255) s_val = 255;
        v_val = v_val + (v_j * 255) / 100; if (v_val < 0) v_val = 0; if (v_val > 255) v_val = 255;
        dab_color = w_hsv_to_rgb(h_val, s_val, v_val, (color >> 24) & 0xFF);
    }

    // Perpendicular Scatter
    if (brush_config.scatter > 0) {
        int max_j = (brush_config.size * brush_config.scatter) / 100;
        if (max_j > 0) {
            float offset = (float)(((int)(w_brush_random(ctx) % (2 * max_j + 1))) - max_j);
            if (dist > 0.001f) {
                float nx = -dy / dist;
                float ny = dx / dist;
                cx += nx * offset;
                cy += ny * offset;
            } else {
                cx += offset;
                cy += (float)(((int)(w_brush_random(ctx) % (2 * max_j + 1))) - max_j);
            }
        }
    }

    render_parametric_dab(ctx, pix, w, h, cx, cy, dab_color, eraser, move_dx, move_dy, dab_r, dab_angle, dab_flow_pct, cur_d);

    if (brush_config.symmetry == 1 || brush_config.symmetry == 3 || brush_config.symmetry == 4) {
        float sym_x = (float)(w - 1) - cx;
        render_parametric_dab(ctx, pix, w, h, sym_x, cy, dab_color, eraser, -move_dx, move_dy, dab_r, 180 - dab_angle, dab_flow_pct, cur_d);
    }
    if (brush_config.symmetry == 2 || brush_config.symmetry == 3 || brush_config.symmetry == 4) {
        float sym_y = (float)(h - 1) - cy;
        render_parametric_dab(ctx, pix, w, h, cx, sym_y, dab_color, eraser, move_dx, -move_dy, dab_r, -dab_angle, dab_flow_pct, cur_d);
    }
    if (brush_config.symmetry == 3 || brush_config.symmetry == 4) {
        float sym_x = (float)(w - 1) - cx;
        float sym_y = (float)(h - 1) - cy;
        render_parametric_dab(ctx, pix, w, h, sym_x, sym_y, dab_color, eraser, -move_dx, -move_dy, dab_r, 180 + dab_angle, dab_flow_pct, cur_d);
    }
    if (brush_config.symmetry == 4) {
        float mid_x = (float)(w - 1) * 0.5f;
        float mid_y = (float)(h - 1) * 0.5f;
        float rel_x = cx - mid_x;
        float rel_y = cy - mid_y;
        float d1_x = mid_x + rel_y;
        float d1_y = mid_y + rel_x;
        render_parametric_dab(ctx, pix, w, h, d1_x, d1_y, dab_color, eraser, move_dy, move_dx, dab_r, 90 - dab_angle, dab_flow_pct, cur_d);
        float d2_x = (float)(w - 1) - d1_x;
        render_parametric_dab(ctx, pix, w, h, d2_x, d1_y, dab_color, eraser, -move_dy, move_dx, dab_r, 90 + dab_angle, dab_flow_pct, cur_d);
        float d3_y = (float)(h - 1) - d1_y;
        render_parametric_dab(ctx, pix, w, h, d1_x, d3_y, dab_color, eraser, move_dy, -move_dx, dab_r, -90 - dab_angle, dab_flow_pct, cur_d);
        render_parametric_dab(ctx, pix, w, h, d2_x, d3_y, dab_color, eraser, -move_dy, -move_dx, dab_r, -90 + dab_angle, dab_flow_pct, cur_d);
    }
}


static void run_segment(w_brush_context_t *ctx) {
    const w_brush_config_t brush_config = *ctx->config;
    int w = ctx->target.width, h = ctx->target.height;
    uint32_t *pix = ctx->target.pixels;
    int state = ctx->phase, eraser = ctx->eraser, pressure = ctx->pressure_milli;
    int tilt_x = ctx->tilt_x, tilt_y = ctx->tilt_y;
    uint32_t color = ctx->color;
    float x0 = ctx->x, y0 = ctx->y, x1 = ctx->previous_x, y1 = ctx->previous_y;
    parametric_stroke_t *stroke = ctx->state;
    if (!state) stroke->pickup = color;
    // 3. CONTINUOUS DAB INTERPOLATION (Draw, Smudge, Blend)

    if (state == 0) {
        // Stamp initial touch dab at (x0, y0) with subpixel precision
        render_stroke_dab(ctx, pix, w, h, x0, y0, 0.0f, 0.0f, 0.0f, color, eraser, 0, 0, 0, pressure, tilt_x, tilt_y);
        stroke->spacing = 0.0f;
        return;
    }

    float dx = x0 - x1;
    float dy = y0 - y1;
    float dist = __builtin_sqrtf(dx * dx + dy * dy);

    if (dist < 0.001f) {
        if (state == 1 && brush_config.buildup) {
            render_stroke_dab(ctx, pix, w, h, x0, y0, 0.0f, 0.0f, 0.0f, color, eraser, 0, 0, stroke->distance, pressure, tilt_x, tilt_y);
        }
        return;
    }

    if (dist > 1.0f) {
        ctx->stroke_heading_deg = w_atan2_deg((int)(dy * 1024.0f), (int)(dx * 1024.0f));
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

    if (stroke->spacing >= step_size) {
        stroke->spacing = step_size * 0.5f;
    }
    if (stroke->spacing < 0.0f) {
        stroke->spacing = 0.0f;
    }

    float d = step_size - stroke->spacing;

    while (d <= dist) {
        float t = d / dist;
        float cx = x1 + dx * t;
        float cy = y1 + dy * t;
        int cur_d = stroke->distance + (int)d;

        render_stroke_dab(ctx, pix, w, h, cx, cy, dx, dy, dist, color, eraser, move_dx, move_dy, cur_d, pressure, tilt_x, tilt_y);

        d += step_size;
    }

    stroke->spacing = dist - (d - step_size);
    if (stroke->spacing < 0.0f) stroke->spacing = 0.0f;
    if (stroke->spacing >= step_size) stroke->spacing = 0.0f;
    stroke->distance += (int)dist;


}

W_EXPORT void w_brush_render_segment(w_brush_context_t *ctx) {
    if (!ctx || ctx->version != W_BRUSH_CONTEXT_VERSION || ctx->bytes < sizeof(*ctx) ||
        !ctx->state || ctx->state_bytes < sizeof(parametric_stroke_t) || !ctx->config ||
        !ctx->target.pixels || !ctx->material_state || !ctx->realism) return;
    for (int i = 0; i < 20; ++i) realism_params[i] = ctx->realism[i];
    realism_enabled = ctx->realism_enabled;
    realism_coverage_enabled = ctx->realism_coverage_enabled;
    realism_state = *ctx->material_state;
    run_segment(ctx);
    *ctx->material_state = realism_state;
}
