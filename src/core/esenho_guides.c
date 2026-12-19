/**
 * Pure C11 port of VectorGuideApplicator.kt fill/hatch generators
 * + exact Kotlin kotlin.random.XorWowRandom bytecode semantics.
 */

#include "esenho_core.h"

#include <math.h>
#include <stdlib.h>
#include <string.h>

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

static inline float ec_clampf(float v, float lo, float hi) {
    return v < lo ? lo : (v > hi ? hi : v);
}

static inline int32_t ec_clampi(int32_t v, int32_t lo, int32_t hi) {
    return v < lo ? lo : (v > hi ? hi : v);
}

/* ── Exact Kotlin kotlin.random.Random(seed) -> XorWowRandom ── */
EC_API uint32_t ec_xorwow_next_u32(ec_xorwow_t *r) {
    uint32_t t = r->x;
    t ^= (t >> 2);
    r->x = r->y;
    r->y = r->z;
    r->z = r->w;
    uint32_t v0 = r->v;
    r->w = v0;
    t = (t ^ (t << 1)) ^ v0 ^ (v0 << 4);
    r->v = t;
    r->addend += 362437u;
    return t + r->addend;
}

EC_API void ec_xorwow_init(ec_xorwow_t *r, int32_t seed) {
    uint32_t s1 = (uint32_t)seed;
    uint32_t s2 = (uint32_t)(seed >> 31);
    r->x = s1;
    r->y = s2;
    r->z = 0u;
    r->w = 0u;
    r->v = ~s1;
    r->addend = (s1 << 10) ^ (s2 >> 4);
    for (int i = 0; i < 64; i++) (void)ec_xorwow_next_u32(r);
}

EC_API float ec_xorwow_next_float(ec_xorwow_t *r) {
    return (float)(ec_xorwow_next_u32(r) >> 8) / 16777216.0f;
}

/* ── Polyline List Helpers ── */
static int ec_push_line(ec_guide_polyline_list_t *list, ec_stroke_pt_t *pts, int32_t count) {
    if (count <= 0) {
        free(pts);
        return 1;
    }
    ec_guide_polyline_t *next = (ec_guide_polyline_t *)realloc(
        list->lines, (size_t)(list->count + 1) * sizeof(ec_guide_polyline_t));
    if (!next) {
        free(pts);
        return 0;
    }
    list->lines = next;
    list->lines[list->count].points = pts;
    list->lines[list->count].count = count;
    list->count++;
    return 1;
}

typedef struct {
    ec_stroke_pt_t *pts;
    int32_t count;
    int32_t cap;
} ec_pt_buf_t;

static void ec_pt_push(ec_pt_buf_t *b, float x, float y, float p) {
    if (b->count == b->cap) {
        int32_t ncap = b->cap ? b->cap * 2 : 32;
        ec_stroke_pt_t *next = (ec_stroke_pt_t *)realloc(b->pts, (size_t)ncap * sizeof(ec_stroke_pt_t));
        if (!next) return;
        b->pts = next;
        b->cap = ncap;
    }
    b->pts[b->count++] = (ec_stroke_pt_t){ x, y, p };
}

static void ec_sort_floats(float *arr, int32_t count) {
    for (int32_t a = 1; a < count; a++) {
        float key = arr[a];
        int32_t b = a - 1;
        while (b >= 0 && arr[b] > key) {
            arr[b + 1] = arr[b];
            b--;
        }
        arr[b + 1] = key;
    }
}

typedef struct {
    const ec_guide_poly_t *polys;
    int32_t count;
    int32_t even_odd;
    float *min_x, *min_y, *max_x, *max_y;
    float all_min_x, all_min_y, all_max_x, all_max_y;
    uint8_t *mask;
    int32_t mask_x0, mask_y0, mask_w, mask_h;
} ec_poly_index_t;

static void ec_poly_index_free(ec_poly_index_t *idx) {
    free(idx->min_x);
    free(idx->min_y);
    free(idx->max_x);
    free(idx->max_y);
    free(idx->mask);
}

static int ec_poly_index_init(ec_poly_index_t *idx, const ec_guide_poly_t *polys, int32_t count, int32_t even_odd) {
    memset(idx, 0, sizeof(*idx));
    idx->polys = polys;
    idx->count = count;
    idx->even_odd = even_odd;
    idx->all_min_x = INFINITY; idx->all_min_y = INFINITY;
    idx->all_max_x = -INFINITY; idx->all_max_y = -INFINITY;
    idx->min_x = (float *)malloc((size_t)count * sizeof(float));
    idx->min_y = (float *)malloc((size_t)count * sizeof(float));
    idx->max_x = (float *)malloc((size_t)count * sizeof(float));
    idx->max_y = (float *)malloc((size_t)count * sizeof(float));
    if (!idx->min_x || !idx->min_y || !idx->max_x || !idx->max_y) {
        ec_poly_index_free(idx);
        return 0;
    }
    for (int32_t p = 0; p < count; p++) {
        const float *xy = polys[p].xy;
        int32_t n = polys[p].float_count;
        float mnX = INFINITY, mnY = INFINITY, mxX = -INFINITY, mxY = -INFINITY;
        for (int32_t i = 0; i + 1 < n; i += 2) {
            float x = xy[i], y = xy[i + 1];
            if (x < mnX) mnX = x;
            if (x > mxX) mxX = x;
            if (y < mnY) mnY = y;
            if (y > mxY) mxY = y;
        }
        idx->min_x[p] = mnX; idx->min_y[p] = mnY; idx->max_x[p] = mxX; idx->max_y[p] = mxY;
        if (mnX < idx->all_min_x) idx->all_min_x = mnX;
        if (mnY < idx->all_min_y) idx->all_min_y = mnY;
        if (mxX > idx->all_max_x) idx->all_max_x = mxX;
        if (mxY > idx->all_max_y) idx->all_max_y = mxY;
    }
    return 1;
}

static int ec_poly_contains_exact(const ec_poly_index_t *idx, float x, float y) {
    int inside_count = 0;
    for (int32_t p = 0; p < idx->count; p++) {
        const float *poly = idx->polys[p].xy;
        int32_t n = idx->polys[p].float_count;
        if (n < 6 || y < idx->min_y[p] || y > idx->max_y[p] || x < idx->min_x[p] || x > idx->max_x[p]) continue;
        int inside = 0;
        int32_t j = n - 2;
        for (int32_t i = 0; i < n; i += 2) {
            float xi = poly[i], yi = poly[i + 1];
            float xj = poly[j], yj = poly[j + 1];
            if ((yi > y) != (yj > y)) {
                float dy = yj - yi;
                float denom = fabsf(dy) < 1e-6f ? 1e-6f : dy;
                if (x < (xj - xi) * (y - yi) / denom + xi) inside = !inside;
            }
            j = i;
        }
        if (inside) {
            inside_count++;
            if (!idx->even_odd) return 1;
        }
    }
    return idx->even_odd ? ((inside_count & 1) == 1) : (inside_count > 0);
}

static void ec_poly_prepare_lookup(ec_poly_index_t *idx) {
    if (idx->mask || idx->count == 0) return;
    int32_t x0 = (int32_t)floorf(idx->all_min_x) - 1;
    int32_t y0 = (int32_t)floorf(idx->all_min_y) - 1;
    int32_t x1 = (int32_t)ceilf(idx->all_max_x) + 1;
    int32_t y1 = (int32_t)ceilf(idx->all_max_y) + 1;
    int32_t w = x1 - x0 + 1;
    int32_t h = y1 - y0 + 1;
    if (w < 1) w = 1;
    if (h < 1) h = 1;
    if ((int64_t)w * (int64_t)h > 4000000LL) return;
    uint8_t *mask = (uint8_t *)calloc((size_t)w * (size_t)h, 1);
    if (!mask) return;
    for (int32_t py = 0; py < h; py++) {
        float y = (float)(y0 + py) + 0.5f;
        if (y < idx->all_min_y || y > idx->all_max_y) continue;
        for (int32_t px = 0; px < w; px++) {
            float x = (float)(x0 + px) + 0.5f;
            if (ec_poly_contains_exact(idx, x, y)) mask[py * w + px] = 1;
        }
    }
    idx->mask = mask;
    idx->mask_x0 = x0; idx->mask_y0 = y0; idx->mask_w = w; idx->mask_h = h;
}

static int ec_poly_contains(const ec_poly_index_t *idx, float x, float y) {
    if (x < idx->all_min_x || x > idx->all_max_x || y < idx->all_min_y || y > idx->all_max_y) return 0;
    if (idx->mask) {
        int32_t ix = (int32_t)floorf(x) - idx->mask_x0;
        int32_t iy = (int32_t)floorf(y) - idx->mask_y0;
        if (ix < 0 || ix >= idx->mask_w || iy < 0 || iy >= idx->mask_h) return 0;
        return idx->mask[iy * idx->mask_w + ix] != 0;
    }
    return ec_poly_contains_exact(idx, x, y);
}

static void ec_build_line_points(
    ec_guide_polyline_list_t *out,
    float ox, float oy, float cos_a, float sin_a, float nx, float ny,
    float t0, float t1, int32_t wavy
) {
    float len = fabsf(t1 - t0);
    int32_t count = ec_clampi((int32_t)ceilf(len / 4.0f), 2, 256);
    ec_stroke_pt_t *pts = (ec_stroke_pt_t *)malloc((size_t)(count + 1) * sizeof(ec_stroke_pt_t));
    if (!pts) return;
    for (int32_t i = 0; i <= count; i++) {
        float f = (float)i / (float)count;
        float t = t0 + (t1 - t0) * f;
        float wave = wavy ? sinf(t * 0.12f) * 3.5f : 0.0f;
        pts[i] = (ec_stroke_pt_t){ ox + cos_a * t + nx * wave, oy + sin_a * t + ny * wave, 1.0f };
    }
    ec_push_line(out, pts, count + 1);
}

static void ec_hatch_lines_at_angle(
    const ec_poly_index_t *idx,
    ec_guide_polyline_list_t *out,
    float cx, float cy, float radius,
    float angle_deg, float spacing, float overshoot, float jitter,
    ec_xorwow_t *rng, int32_t wavy
) {
    double rad = (double)angle_deg * (M_PI / 180.0);
    float cos_a = (float)cos(rad);
    float sin_a = (float)sin(rad);
    float nx = -sin_a, ny = cos_a;
    float step = spacing < 2.0f ? 2.0f : spacing;
    int32_t p_count = idx->count;

    float **rot = (float **)calloc((size_t)p_count, sizeof(float *));
    float *v_min = (float *)malloc((size_t)p_count * sizeof(float));
    float *v_max = (float *)malloc((size_t)p_count * sizeof(float));
    for (int32_t p = 0; p < p_count; p++) {
        int32_t n = idx->polys[p].float_count;
        rot[p] = (float *)malloc((size_t)n * sizeof(float));
        float mn = INFINITY, mx = -INFINITY;
        for (int32_t i = 0; i + 1 < n; i += 2) {
            float dx = idx->polys[p].xy[i] - cx;
            float dy = idx->polys[p].xy[i + 1] - cy;
            float u = dx * cos_a + dy * sin_a;
            float v = dx * nx + dy * ny;
            rot[p][i] = u;
            rot[p][i + 1] = v;
            if (v < mn) mn = v;
            if (v > mx) mx = v;
        }
        v_min[p] = mn;
        v_max[p] = mx;
    }

    int32_t cross_cap = 16, ev_cap = 16;
    float *crossings = (float *)malloc((size_t)cross_cap * sizeof(float));
    float *ev_u = (float *)malloc((size_t)ev_cap * sizeof(float));
    int32_t *ev_d = (int32_t *)malloc((size_t)ev_cap * sizeof(int32_t));

    float offset = -radius;
    while (offset <= radius) {
        float j_off = jitter > 0.0f ? (ec_xorwow_next_float(rng) - 0.5f) * step * jitter : 0.0f;
        float v_line = offset + j_off;
        float ox = cx + nx * v_line;
        float oy = cy + ny * v_line;

        if (p_count == 1) {
            const float *rp = rot[0];
            int32_t n = idx->polys[0].float_count;
            if (n >= 6 && v_line >= v_min[0] && v_line <= v_max[0]) {
                int32_t c = 0, j = n - 2;
                for (int32_t i = 0; i < n; i += 2) {
                    float ui = rp[i], vi = rp[i + 1];
                    float uj = rp[j], vj = rp[j + 1];
                    if ((vi > v_line) != (vj > v_line)) {
                        float dv = vj - vi;
                        float denom = fabsf(dv) < 1e-6f ? 1e-6f : dv;
                        float iu = (uj - ui) * (v_line - vi) / denom + ui;
                        if (c == cross_cap) {
                            cross_cap *= 2;
                            crossings = (float *)realloc(crossings, (size_t)cross_cap * sizeof(float));
                        }
                        crossings[c++] = iu;
                    }
                    j = i;
                }
                ec_sort_floats(crossings, c);
                for (int32_t k = 0; k + 1 < c; k += 2) {
                    float u0 = crossings[k] < -radius ? -radius : crossings[k];
                    float u1 = crossings[k + 1] > radius ? radius : crossings[k + 1];
                    if (u1 > u0) ec_build_line_points(out, ox, oy, cos_a, sin_a, nx, ny, u0 - overshoot, u1 + overshoot, wavy);
                }
            }
        } else {
            int32_t e_count = 0;
            for (int32_t p = 0; p < p_count; p++) {
                const float *rp = rot[p];
                int32_t n = idx->polys[p].float_count;
                if (n < 6 || v_line < v_min[p] || v_line > v_max[p]) continue;
                int32_t c = 0, j = n - 2;
                for (int32_t i = 0; i < n; i += 2) {
                    float ui = rp[i], vi = rp[i + 1];
                    float uj = rp[j], vj = rp[j + 1];
                    if ((vi > v_line) != (vj > v_line)) {
                        float dv = vj - vi;
                        float denom = fabsf(dv) < 1e-6f ? 1e-6f : dv;
                        float iu = (uj - ui) * (v_line - vi) / denom + ui;
                        if (c == cross_cap) {
                            cross_cap *= 2;
                            crossings = (float *)realloc(crossings, (size_t)cross_cap * sizeof(float));
                        }
                        crossings[c++] = iu;
                    }
                    j = i;
                }
                ec_sort_floats(crossings, c);
                for (int32_t k = 0; k + 1 < c; k += 2) {
                    if (e_count + 2 > ev_cap) {
                        ev_cap = (e_count + 2) * 2;
                        ev_u = (float *)realloc(ev_u, (size_t)ev_cap * sizeof(float));
                        ev_d = (int32_t *)realloc(ev_d, (size_t)ev_cap * sizeof(int32_t));
                    }
                    ev_u[e_count] = crossings[k];     ev_d[e_count] = 1;  e_count++;
                    ev_u[e_count] = crossings[k + 1]; ev_d[e_count] = -1; e_count++;
                }
            }
            if (e_count >= 2) {
                for (int32_t a = 1; a < e_count; a++) {
                    float ku = ev_u[a];
                    int32_t kd = ev_d[a];
                    int32_t b = a - 1;
                    while (b >= 0 && ev_u[b] > ku) {
                        ev_u[b + 1] = ev_u[b];
                        ev_d[b + 1] = ev_d[b];
                        b--;
                    }
                    ev_u[b + 1] = ku;
                    ev_d[b + 1] = kd;
                }
                int32_t depth = 0, in_span = 0;
                float span_start = 0.0f;
                for (int32_t e = 0; e < e_count; e++) {
                    depth += ev_d[e];
                    int32_t inside = idx->even_odd ? ((depth & 1) == 1) : (depth > 0);
                    if (inside && !in_span) {
                        in_span = 1;
                        span_start = ev_u[e];
                    } else if (!inside && in_span) {
                        in_span = 0;
                        float u0 = span_start < -radius ? -radius : span_start;
                        float u1 = ev_u[e] > radius ? radius : ev_u[e];
                        if (u1 > u0) ec_build_line_points(out, ox, oy, cos_a, sin_a, nx, ny, u0 - overshoot, u1 + overshoot, wavy);
                    }
                }
            }
        }
        offset += step;
    }

    free(crossings); free(ev_u); free(ev_d);
    for (int32_t p = 0; p < p_count; p++) free(rot[p]);
    free(rot); free(v_min); free(v_max);
}

EC_API void ec_guide_free_polylines(ec_guide_polyline_list_t *list) {
    if (!list) return;
    for (int32_t i = 0; i < list->count; i++) free(list->lines[i].points);
    free(list->lines);
    list->lines = NULL;
    list->count = 0;
}

EC_API int32_t ec_guide_generate_fill(
    const ec_guide_poly_t *polys,
    int32_t poly_count,
    const ec_guide_fill_config_t *cfg,
    ec_guide_polyline_list_t *out
) {
    if (!polys || poly_count <= 0 || !cfg || !out) return 0;
    out->lines = NULL;
    out->count = 0;

    ec_poly_index_t idx;
    if (!ec_poly_index_init(&idx, polys, poly_count, cfg->even_odd)) return 0;
    float bw = idx.all_max_x - idx.all_min_x;
    float bh = idx.all_max_y - idx.all_min_y;
    if (bw < 1.0f || bh < 1.0f) {
        ec_poly_index_free(&idx);
        return 1;
    }
    float cx = (idx.all_min_x + idx.all_max_x) * 0.5f;
    float cy = (idx.all_min_y + idx.all_max_y) * 0.5f;
    float radius = hypotf(bw, bh) * 0.55f;
    const float pif = (float)M_PI;

    ec_xorwow_t rng;
    ec_xorwow_init(&rng, cfg->seed);

    switch (cfg->pattern) {
        case EC_FILL_PARALLEL:
            ec_hatch_lines_at_angle(&idx, out, cx, cy, radius, cfg->angle_deg, cfg->spacing, cfg->overshoot, cfg->jitter, &rng, 0);
            break;
        case EC_FILL_CROSSHATCH:
            ec_hatch_lines_at_angle(&idx, out, cx, cy, radius, cfg->angle_deg, cfg->spacing, cfg->overshoot, cfg->jitter, &rng, 0);
            ec_hatch_lines_at_angle(&idx, out, cx, cy, radius, cfg->angle_deg + 90.0f, cfg->spacing, cfg->overshoot, cfg->jitter, &rng, 0);
            break;
        case EC_FILL_TRIPLE_HATCH:
            ec_hatch_lines_at_angle(&idx, out, cx, cy, radius, cfg->angle_deg, cfg->spacing, cfg->overshoot, cfg->jitter, &rng, 0);
            ec_hatch_lines_at_angle(&idx, out, cx, cy, radius, cfg->angle_deg + 60.0f, cfg->spacing, cfg->overshoot, cfg->jitter, &rng, 0);
            ec_hatch_lines_at_angle(&idx, out, cx, cy, radius, cfg->angle_deg + 120.0f, cfg->spacing, cfg->overshoot, cfg->jitter, &rng, 0);
            break;
        case EC_FILL_DIAMOND_HATCH:
            ec_hatch_lines_at_angle(&idx, out, cx, cy, radius, cfg->angle_deg + 30.0f, cfg->spacing, cfg->overshoot, cfg->jitter, &rng, 0);
            ec_hatch_lines_at_angle(&idx, out, cx, cy, radius, cfg->angle_deg - 30.0f, cfg->spacing, cfg->overshoot, cfg->jitter, &rng, 0);
            break;
        case EC_FILL_WAVY_FLOW:
            ec_hatch_lines_at_angle(&idx, out, cx, cy, radius, cfg->angle_deg, cfg->spacing, cfg->overshoot, cfg->jitter, &rng, 1);
            break;
        case EC_FILL_ORGANIC_WEAVE: {
            float j = cfg->jitter < 0.25f ? 0.25f : cfg->jitter;
            ec_hatch_lines_at_angle(&idx, out, cx, cy, radius, cfg->angle_deg, cfg->spacing, cfg->overshoot, j, &rng, 1);
            ec_hatch_lines_at_angle(&idx, out, cx, cy, radius, cfg->angle_deg + 90.0f, cfg->spacing, cfg->overshoot, j, &rng, 1);
            break;
        }
        case EC_FILL_ZIGZAG: {
            ec_guide_polyline_list_t base = {0};
            ec_hatch_lines_at_angle(&idx, &base, cx, cy, radius, cfg->angle_deg, cfg->spacing, cfg->overshoot, cfg->jitter, &rng, 0);
            if (base.count < 2) {
                *out = base;
            } else {
                ec_pt_buf_t buf = {0};
                for (int32_t li = 0; li < base.count; li++) {
                    const ec_guide_polyline_t *seg = &base.lines[li];
                    if ((li % 2) == 0) {
                        for (int32_t k = 0; k < seg->count; k++) ec_pt_push(&buf, seg->points[k].x, seg->points[k].y, seg->points[k].pressure);
                    } else {
                        for (int32_t k = seg->count - 1; k >= 0; k--) ec_pt_push(&buf, seg->points[k].x, seg->points[k].y, seg->points[k].pressure);
                    }
                }
                ec_push_line(out, buf.pts, buf.count);
                ec_guide_free_polylines(&base);
            }
            break;
        }
        case EC_FILL_CONTOUR_OUTLINE: {
            for (int32_t p = 0; p < poly_count; p++) {
                int32_t n = polys[p].float_count;
                if (n < 4) continue;
                int32_t vc = n / 2;
                ec_stroke_pt_t *pts = (ec_stroke_pt_t *)malloc((size_t)vc * sizeof(ec_stroke_pt_t));
                for (int32_t i = 0; i < vc; i++) pts[i] = (ec_stroke_pt_t){ polys[p].xy[i * 2], polys[p].xy[i * 2 + 1], 1.0f };
                ec_push_line(out, pts, vc);
            }
            float denom = bw > bh ? bw : bh;
            if (denom < 10.0f) denom = 10.0f;
            float scale = ec_clampf(1.0f - (cfg->spacing / denom) * 2.0f, 0.4f, 0.96f);
            for (int32_t p = 0; p < poly_count; p++) {
                int32_t n = polys[p].float_count;
                if (n < 4) continue;
                int32_t vc = n / 2;
                ec_stroke_pt_t *pts = (ec_stroke_pt_t *)malloc((size_t)vc * sizeof(ec_stroke_pt_t));
                for (int32_t i = 0; i < vc; i++) {
                    pts[i] = (ec_stroke_pt_t){ cx + (polys[p].xy[i * 2] - cx) * scale, cy + (polys[p].xy[i * 2 + 1] - cy) * scale, 1.0f };
                }
                ec_push_line(out, pts, vc);
            }
            break;
        }
        case EC_FILL_CONTOUR_INSET: {
            float mn = bw < bh ? bw : bh;
            float sp = cfg->spacing < 2.0f ? 2.0f : cfg->spacing;
            int32_t max_steps = ec_clampi((int32_t)(mn / (2.0f * sp)), 1, 32);
            for (int32_t s = 0; s < max_steps; s++) {
                float scale = 1.0f - ((float)s / (float)max_steps) * 0.9f;
                for (int32_t p = 0; p < poly_count; p++) {
                    int32_t n = polys[p].float_count;
                    if (n < 4) continue;
                    int32_t vc = n / 2;
                    ec_stroke_pt_t *pts = (ec_stroke_pt_t *)malloc((size_t)vc * sizeof(ec_stroke_pt_t));
                    for (int32_t i = 0; i < vc; i++) {
                        pts[i] = (ec_stroke_pt_t){ cx + (polys[p].xy[i * 2] - cx) * scale, cy + (polys[p].xy[i * 2 + 1] - cy) * scale, 1.0f };
                    }
                    ec_push_line(out, pts, vc);
                }
            }
            break;
        }
        case EC_FILL_CONCENTRIC_CIRCLES: {
            ec_poly_prepare_lookup(&idx);
            float step_r = cfg->spacing < 3.0f ? 3.0f : cfg->spacing;
            for (float r = step_r; r <= radius; r += step_r) {
                int32_t segs = ec_clampi((int32_t)ceilf((2.0f * pif * r) / 5.0f), 12, 180);
                ec_pt_buf_t cur = {0};
                for (int32_t i = 0; i <= segs; i++) {
                    float a = (2.0f * pif * (float)i) / (float)segs;
                    float px = cx + r * cosf(a);
                    float py = cy + r * sinf(a);
                    if (ec_poly_contains(&idx, px, py)) {
                        ec_pt_push(&cur, px, py, 1.0f);
                    } else if (cur.count >= 2) {
                        ec_push_line(out, cur.pts, cur.count);
                        cur = (ec_pt_buf_t){0};
                    } else {
                        cur.count = 0;
                    }
                }
                if (cur.count >= 2) ec_push_line(out, cur.pts, cur.count);
                else free(cur.pts);
            }
            break;
        }
        case EC_FILL_RADIAL_RAYS: {
            ec_poly_prepare_lookup(&idx);
            float sp = cfg->spacing < 4.0f ? 4.0f : cfg->spacing;
            int32_t ray_count = ec_clampi((int32_t)((2.0f * pif * radius) / sp), 8, 120);
            float base_rad = (float)((double)cfg->angle_deg * (M_PI / 180.0));
            for (int32_t i = 0; i < ray_count; i++) {
                float a = base_rad + (2.0f * pif * (float)i) / (float)ray_count;
                float ca = cosf(a), sa = sinf(a);
                ec_pt_buf_t cur = {0};
                for (float t = 0.0f; t <= radius; t += 3.0f) {
                    float px = cx + ca * t, py = cy + sa * t;
                    if (ec_poly_contains(&idx, px, py)) {
                        ec_pt_push(&cur, px, py, 1.0f);
                    } else if (cur.count >= 2) {
                        ec_push_line(out, cur.pts, cur.count);
                        cur = (ec_pt_buf_t){0};
                    } else {
                        cur.count = 0;
                    }
                }
                if (cur.count >= 2) ec_push_line(out, cur.pts, cur.count);
                else free(cur.pts);
            }
            break;
        }
        case EC_FILL_BRICK_GRID: {
            ec_poly_prepare_lookup(&idx);
            float step = cfg->spacing < 4.0f ? 4.0f : cfg->spacing;
            ec_hatch_lines_at_angle(&idx, out, cx, cy, radius, cfg->angle_deg, step, cfg->overshoot, cfg->jitter, &rng, 0);
            float rad = (float)((double)(cfg->angle_deg + 90.0f) * (M_PI / 180.0));
            float ca = cosf(rad), sa = sinf(rad);
            float nx = -sa, ny = ca;
            float brick_w = step * 1.8f;
            int32_t row_idx = 0;
            for (float y_off = -radius; y_off <= radius; y_off += step, row_idx++) {
                float stagger = (row_idx % 2 == 1) ? brick_w * 0.5f : 0.0f;
                for (float x_off = -radius + stagger; x_off <= radius; x_off += brick_w) {
                    float p0x = cx + nx * x_off + ca * y_off;
                    float p0y = cy + ny * x_off + sa * y_off;
                    float p1x = p0x + ca * step;
                    float p1y = p0y + sa * step;
                    if (ec_poly_contains(&idx, (p0x + p1x) * 0.5f, (p0y + p1y) * 0.5f)) {
                        ec_stroke_pt_t *pts = (ec_stroke_pt_t *)malloc(2 * sizeof(ec_stroke_pt_t));
                        pts[0] = (ec_stroke_pt_t){ p0x, p0y, 1.0f };
                        pts[1] = (ec_stroke_pt_t){ p1x, p1y, 1.0f };
                        ec_push_line(out, pts, 2);
                    }
                }
            }
            break;
        }
        case EC_FILL_DOT_GRID: {
            ec_poly_prepare_lookup(&idx);
            float step = cfg->spacing < 3.0f ? 3.0f : cfg->spacing;
            float rad = (float)((double)cfg->angle_deg * (M_PI / 180.0));
            float ca = cosf(rad), sa = sinf(rad);
            for (float u = -radius; u <= radius; u += step) {
                for (float v = -radius; v <= radius; v += step) {
                    float px = cx + ca * u - sa * v;
                    float py = cy + sa * u + ca * v;
                    if (ec_poly_contains(&idx, px, py)) {
                        ec_stroke_pt_t *pts = (ec_stroke_pt_t *)malloc(sizeof(ec_stroke_pt_t));
                        pts[0] = (ec_stroke_pt_t){ px, py, 1.0f };
                        ec_push_line(out, pts, 1);
                    }
                }
            }
            break;
        }
        case EC_FILL_CROSS_STIPPLE: {
            ec_poly_prepare_lookup(&idx);
            float step = cfg->spacing < 5.0f ? 5.0f : cfg->spacing;
            float arm = step * 0.28f;
            int32_t count = ec_clampi((int32_t)((bw * bh) / (step * step)), 8, 900);
            for (int32_t i = 0; i < count; i++) {
                float px = idx.all_min_x + ec_xorwow_next_float(&rng) * bw;
                float py = idx.all_min_y + ec_xorwow_next_float(&rng) * bh;
                if (ec_poly_contains(&idx, px, py)) {
                    float a = ec_xorwow_next_float(&rng) * pif;
                    float ca = cosf(a) * arm, sa = sinf(a) * arm;
                    ec_stroke_pt_t *l1 = (ec_stroke_pt_t *)malloc(2 * sizeof(ec_stroke_pt_t));
                    l1[0] = (ec_stroke_pt_t){ px - ca, py - sa, 0.9f };
                    l1[1] = (ec_stroke_pt_t){ px + ca, py + sa, 0.9f };
                    ec_push_line(out, l1, 2);
                    ec_stroke_pt_t *l2 = (ec_stroke_pt_t *)malloc(2 * sizeof(ec_stroke_pt_t));
                    l2[0] = (ec_stroke_pt_t){ px + sa, py - ca, 0.9f };
                    l2[1] = (ec_stroke_pt_t){ px - sa, py + ca, 0.9f };
                    ec_push_line(out, l2, 2);
                }
            }
            break;
        }
        case EC_FILL_SPIRAL: {
            ec_poly_prepare_lookup(&idx);
            ec_pt_buf_t spiral = {0};
            float sp = cfg->spacing < 2.0f ? 2.0f : cfg->spacing;
            float max_theta = (radius / sp) * (2.0f * pif);
            for (float theta = 0.0f; theta <= max_theta; theta += 0.2f) {
                float r = (cfg->spacing / (2.0f * pif)) * theta;
                float px = cx + r * cosf(theta);
                float py = cy + r * sinf(theta);
                if (ec_poly_contains(&idx, px, py)) {
                    ec_pt_push(&spiral, px, py, 1.0f);
                } else if (spiral.count >= 2) {
                    ec_push_line(out, spiral.pts, spiral.count);
                    spiral = (ec_pt_buf_t){0};
                } else {
                    spiral.count = 0;
                }
            }
            if (spiral.count >= 2) ec_push_line(out, spiral.pts, spiral.count);
            else free(spiral.pts);
            break;
        }
        case EC_FILL_STIPPLING: {
            ec_poly_prepare_lookup(&idx);
            int32_t count = ec_clampi((int32_t)((bw * bh) / (cfg->spacing * cfg->spacing)), 10, 1500);
            for (int32_t i = 0; i < count; i++) {
                float px = idx.all_min_x + ec_xorwow_next_float(&rng) * bw;
                float py = idx.all_min_y + ec_xorwow_next_float(&rng) * bh;
                if (ec_poly_contains(&idx, px, py)) {
                    float pr = 0.7f + ec_xorwow_next_float(&rng) * 0.3f;
                    ec_stroke_pt_t *pts = (ec_stroke_pt_t *)malloc(sizeof(ec_stroke_pt_t));
                    pts[0] = (ec_stroke_pt_t){ px, py, pr };
                    ec_push_line(out, pts, 1);
                }
            }
            break;
        }
        case EC_FILL_SCRIBBLE: {
            ec_poly_prepare_lookup(&idx);
            int32_t count = ec_clampi((int32_t)((bw * bh) / (cfg->spacing * cfg->spacing)), 12, 600);
            ec_pt_buf_t scribble = {0};
            for (int32_t i = 0; i < count; i++) {
                float nx = idx.all_min_x + ec_xorwow_next_float(&rng) * bw;
                float ny = idx.all_min_y + ec_xorwow_next_float(&rng) * bh;
                if (ec_poly_contains(&idx, nx, ny)) {
                    ec_pt_push(&scribble, nx, ny, 0.6f + ec_xorwow_next_float(&rng) * 0.4f);
                } else if (scribble.count >= 2) {
                    ec_push_line(out, scribble.pts, scribble.count);
                    scribble = (ec_pt_buf_t){0};
                }
            }
            if (scribble.count >= 2) ec_push_line(out, scribble.pts, scribble.count);
            else free(scribble.pts);
            break;
        }
    }

    ec_poly_index_free(&idx);
    return 1;
}

EC_API int32_t ec_guide_apply_fill_polylines(
    const ec_guide_polyline_list_t *list,
    int32_t w, int32_t h,
    uint32_t color, uint32_t seed, int32_t surface,
    const char *brush_id, float size_px, int32_t hardness,
    int32_t opacity, int32_t flow, int32_t spacing
) {
    if (!list || w <= 0 || h <= 0) return 0;
    uint32_t *scratch = (uint32_t *)calloc((size_t)w * (size_t)h, 4);
    if (!scratch) return 0;
    int32_t total_pts = 0;
    for (int32_t i = 0; i < list->count; i++) total_pts += list->lines[i].count;
    if (total_pts == 0) {
        free(scratch);
        return 1;
    }
    float *pts = (float *)malloc((size_t)total_pts * 4 * sizeof(float));
    if (!pts) {
        free(scratch);
        return 0;
    }
    int32_t k = 0;
    for (int32_t li = 0; li < list->count; li++) {
        const ec_guide_polyline_t *ln = &list->lines[li];
        for (int32_t i = 0; i < ln->count; i++) {
            float phase = (i == 0) ? 0.0f : (i == ln->count - 1 ? 2.0f : 1.0f);
            pts[k * 4 + 0] = ln->points[i].x;
            pts[k * 4 + 1] = ln->points[i].y;
            pts[k * 4 + 2] = floorf(ln->points[i].pressure * 1000.0f + 0.5f);
            pts[k * 4 + 3] = phase;
            k++;
        }
    }
    const int32_t changes[15] = {
        0, 1, (int32_t)floorf(size_px + 0.5f),
        0, 2, opacity,
        0, 3, hardness,
        0, 4, flow,
        0, 5, spacing
    };
    int32_t ok = ec_guide_stroke(scratch, w, h, color, seed, surface, brush_id,
                                 pts, total_pts * 4, changes, 15, 0, 0, 0, 0, NULL, 0, 0);
    free(pts);
    free(scratch);
    return ok;
}
