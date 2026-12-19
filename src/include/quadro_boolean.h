#ifndef QUADRO_BOOLEAN_H
#define QUADRO_BOOLEAN_H

#include <stdint.h>
#include <stddef.h>
#include <stdbool.h>

#ifndef W_EXPORT
#define W_EXPORT __attribute__((visibility("default")))
#endif

/**
 * =========================================================================
 * Quadro Vector Polygon Boolean Engine (Exact Multi-Contour CSG)
 * Freestanding C99 implementation (Zero libc dependencies).
 * Supports Union, Intersect, Difference, and Symmetric Difference (Xor)
 * on convex and concave polygons, including disconnected multi-contour
 * results and holes.
 * =========================================================================
 */

#ifdef __cplusplus
extern "C" {
#endif

enum {
    W_BOOL_UNION       = 0,
    W_BOOL_INTERSECT   = 1,
    W_BOOL_DIFFERENCE  = 2,
    W_BOOL_XOR         = 3
};

/** 2D Point structure */
typedef struct {
    float x;
    float y;
} w_bpoint_t;

typedef struct {
    double x;
    double y;
} w_bpoint_d_t;

typedef struct {
    w_bpoint_d_t a;
    w_bpoint_d_t b;
    uint8_t used;
} w_bseg_t;

static inline double w_bd_abs(double v) { return v < 0.0 ? -v : v; }

static inline double w_bd_dist2(w_bpoint_d_t p, w_bpoint_d_t q) {
    double dx = p.x - q.x;
    double dy = p.y - q.y;
    return dx * dx + dy * dy;
}

static inline double w_bd_cross(double ax, double ay, double bx, double by) {
    return ax * by - ay * bx;
}

static inline double w_bd_dot(double ax, double ay, double bx, double by) {
    return ax * bx + ay * by;
}

static inline double w_bd_signed_area(const w_bpoint_d_t *poly, int32_t n) {
    double sum = 0.0;
    for (int32_t i = 0; i < n; i++) {
        w_bpoint_d_t p = poly[i];
        w_bpoint_d_t q = poly[(i + 1) % n];
        sum += p.x * q.y - q.x * p.y;
    }
    return 0.5 * sum;
}

static inline int32_t w_bd_clean_poly(const int32_t *xy, int32_t count, w_bpoint_d_t *out, int32_t max_out) {
    int32_t n = 0;
    int32_t limit = count < max_out ? count : max_out;
    for (int32_t i = 0; i < limit; i++) {
        w_bpoint_d_t p = { (double)xy[i * 2], (double)xy[i * 2 + 1] };
        if (n > 0 && w_bd_dist2(out[n - 1], p) <= 1e-6) continue;
        out[n++] = p;
    }
    while (n > 1 && w_bd_dist2(out[0], out[n - 1]) <= 1e-6) n--;
    if (n < 3) return 0;
    if (w_bd_signed_area(out, n) < 0.0) {
        for (int32_t i = 0; i < n / 2; i++) {
            w_bpoint_d_t tmp = out[i];
            out[i] = out[n - 1 - i];
            out[n - 1 - i] = tmp;
        }
    }
    return n;
}

/** Checks if a point (px, py) is inside polygon poly of n vertices (Even-Odd ray casting) */
static inline bool w_poly_point_inside_d(double px, double py, const w_bpoint_d_t *poly, int32_t n) {
    if (n < 3) return false;
    bool inside = false;
    for (int32_t i = 0, j = n - 1; i < n; j = i++) {
        double xi = poly[i].x, yi = poly[i].y;
        double xj = poly[j].x, yj = poly[j].y;
        if ((yi > py) != (yj > py)) {
            double x_int = (xj - xi) * (py - yi) / (yj - yi) + xi;
            if (px < x_int) inside = !inside;
        }
    }
    return inside;
}

/** Legacy float helper kept for ABI/source compatibility */
static inline bool w_poly_point_inside(float px, float py, const w_bpoint_t *poly, int32_t n) {
    if (n < 3) return false;
    bool inside = false;
    for (int32_t i = 0, j = n - 1; i < n; j = i++) {
        float xi = poly[i].x, yi = poly[i].y;
        float xj = poly[j].x, yj = poly[j].y;
        bool intersect = ((yi > py) != (yj > py)) &&
                         (px < (xj - xi) * (py - yi) / (yj - yi + 1e-7f) + xi);
        if (intersect) inside = !inside;
    }
    return inside;
}

/** Line-Line intersection: returns true if segment (p1-p2) intersects (p3-p4) */
static inline bool w_segment_intersect(w_bpoint_t p1, w_bpoint_t p2, w_bpoint_t p3, w_bpoint_t p4,
                                       float *out_t, float *out_u, w_bpoint_t *out_pt) {
    float d = (p2.x - p1.x) * (p4.y - p3.y) - (p2.y - p1.y) * (p4.x - p3.x);
    if (d > -1e-6f && d < 1e-6f) return false;

    float t = ((p3.x - p1.x) * (p4.y - p3.y) - (p3.y - p1.y) * (p4.x - p3.x)) / d;
    float u = ((p3.x - p1.x) * (p2.y - p1.y) - (p3.y - p1.y) * (p2.x - p1.x)) / d;

    if (t >= 0.0f && t <= 1.0f && u >= 0.0f && u <= 1.0f) {
        if (out_t) *out_t = t;
        if (out_u) *out_u = u;
        if (out_pt) {
            out_pt->x = p1.x + t * (p2.x - p1.x);
            out_pt->y = p1.y + t * (p2.y - p1.y);
        }
        return true;
    }
    return false;
}

static inline void w_bd_push_split(double *splits, int32_t *count, int32_t max_splits, double t) {
    if (t <= 1e-7 || t >= 1.0 - 1e-7) return;
    for (int32_t i = 0; i < *count; i++) {
        if (w_bd_abs(splits[i] - t) <= 1e-7) return;
    }
    if (*count < max_splits) splits[(*count)++] = t;
}

static inline void w_bd_sort_splits(double *splits, int32_t count) {
    for (int32_t i = 1; i < count; i++) {
        double v = splits[i];
        int32_t j = i - 1;
        while (j >= 0 && splits[j] > v) {
            splits[j + 1] = splits[j];
            j--;
        }
        splits[j + 1] = v;
    }
}

static inline bool w_bd_point_on_poly_edge(
    w_bpoint_d_t m, w_bpoint_d_t dir,
    const w_bpoint_d_t *poly, int32_t n,
    bool *out_same_dir
) {
    const double eps = 1e-4;
    for (int32_t i = 0; i < n; i++) {
        w_bpoint_d_t a = poly[i];
        w_bpoint_d_t b = poly[(i + 1) % n];
        double ex = b.x - a.x, ey = b.y - a.y;
        double len2 = ex * ex + ey * ey;
        if (len2 <= 1e-12) continue;
        double t = ((m.x - a.x) * ex + (m.y - a.y) * ey) / len2;
        if (t < -eps || t > 1.0 + eps) continue;
        double px = a.x + t * ex;
        double py = a.y + t * ey;
        double dx = m.x - px, dy = m.y - py;
        if (dx * dx + dy * dy <= 0.25) {
            if (out_same_dir) *out_same_dir = w_bd_dot(dir.x, dir.y, ex, ey) > 0.0;
            return true;
        }
    }
    return false;
}

static inline void w_bd_push_seg(w_bseg_t *segs, int32_t *seg_count, int32_t max_segs, w_bpoint_d_t a, w_bpoint_d_t b) {
    if (w_bd_dist2(a, b) <= 1e-4) return;
    /* Cancel exact opposite edge if already present; skip exact duplicate */
    for (int32_t i = 0; i < *seg_count; i++) {
        if (w_bd_dist2(segs[i].a, b) <= 0.25 && w_bd_dist2(segs[i].b, a) <= 0.25) {
            segs[i] = segs[--(*seg_count)];
            return;
        }
        if (w_bd_dist2(segs[i].a, a) <= 0.25 && w_bd_dist2(segs[i].b, b) <= 0.25) {
            return;
        }
    }
    if (*seg_count < max_segs) {
        segs[*seg_count].a = a;
        segs[*seg_count].b = b;
        segs[*seg_count].used = 0;
        (*seg_count)++;
    }
}

static inline void w_bd_classify_and_add(
    int32_t op_type, bool is_subj,
    const w_bpoint_d_t *src, int32_t src_n,
    const w_bpoint_d_t *other, int32_t other_n,
    w_bseg_t *segs, int32_t *seg_count, int32_t max_segs
) {
    enum { MAX_SPLITS = 64 };
    double splits[MAX_SPLITS];

    for (int32_t i = 0; i < src_n; i++) {
        w_bpoint_d_t p1 = src[i];
        w_bpoint_d_t p2 = src[(i + 1) % src_n];
        double dx1 = p2.x - p1.x, dy1 = p2.y - p1.y;
        double len1_sq = dx1 * dx1 + dy1 * dy1;
        if (len1_sq <= 1e-12) continue;

        int32_t sc = 0;
        splits[sc++] = 0.0;
        splits[sc++] = 1.0;

        for (int32_t j = 0; j < other_n; j++) {
            w_bpoint_d_t p3 = other[j];
            w_bpoint_d_t p4 = other[(j + 1) % other_n];
            double dx2 = p4.x - p3.x, dy2 = p4.y - p3.y;
            double len2_sq = dx2 * dx2 + dy2 * dy2;
            if (len2_sq <= 1e-12) continue;

            double denom = w_bd_cross(dx1, dy1, dx2, dy2);
            double scale_eps = 1e-6 * (len1_sq + len2_sq);
            if (w_bd_abs(denom) > scale_eps * 1e-3 && w_bd_abs(denom) > 1e-9) {
                double t = w_bd_cross(p3.x - p1.x, p3.y - p1.y, dx2, dy2) / denom;
                double u = w_bd_cross(p3.x - p1.x, p3.y - p1.y, dx1, dy1) / denom;
                if (t >= -1e-6 && t <= 1.0 + 1e-6 && u >= -1e-6 && u <= 1.0 + 1e-6) {
                    if (t < 0.0) t = 0.0;
                    if (t > 1.0) t = 1.0;
                    w_bd_push_split(splits, &sc, MAX_SPLITS, t);
                }
            } else {
                /* Collinear overlap: project other endpoints onto p1-p2 */
                double dist_num = w_bd_abs(w_bd_cross(p3.x - p1.x, p3.y - p1.y, dx1, dy1));
                if (dist_num * dist_num <= 0.25 * len1_sq) {
                    double t3 = ((p3.x - p1.x) * dx1 + (p3.y - p1.y) * dy1) / len1_sq;
                    double t4 = ((p4.x - p1.x) * dx1 + (p4.y - p1.y) * dy1) / len1_sq;
                    w_bd_push_split(splits, &sc, MAX_SPLITS, t3);
                    w_bd_push_split(splits, &sc, MAX_SPLITS, t4);
                }
            }
        }

        w_bd_sort_splits(splits, sc);

        w_bpoint_d_t dir = { dx1, dy1 };
        for (int32_t k = 0; k + 1 < sc; k++) {
            double ta = splits[k], tb = splits[k + 1];
            if (tb - ta <= 1e-7) continue;
            w_bpoint_d_t a = { p1.x + ta * dx1, p1.y + ta * dy1 };
            w_bpoint_d_t b = { p1.x + tb * dx1, p1.y + tb * dy1 };
            w_bpoint_d_t m = { 0.5 * (a.x + b.x), 0.5 * (a.y + b.y) };

            bool same_dir = false;
            bool on_edge = w_bd_point_on_poly_edge(m, dir, other, other_n, &same_dir);
            bool inside = on_edge ? false : w_poly_point_inside_d(m.x, m.y, other, other_n);

            int keep = 0; /* 0=drop, +1=forward, -1=reverse */
            if (op_type == W_BOOL_UNION) {
                if (!on_edge && !inside) keep = 1;
                else if (is_subj && on_edge && same_dir) keep = 1;
            } else if (op_type == W_BOOL_INTERSECT) {
                if (!on_edge && inside) keep = 1;
                else if (is_subj && on_edge && same_dir) keep = 1;
            } else if (op_type == W_BOOL_DIFFERENCE) {
                if (is_subj) {
                    if (!on_edge && !inside) keep = 1;
                    else if (on_edge && !same_dir) keep = 1;
                } else {
                    if (!on_edge && inside) keep = -1;
                }
            } else if (op_type == W_BOOL_XOR) {
                if (!on_edge) keep = inside ? -1 : 1;
            }

            if (keep == 1) w_bd_push_seg(segs, seg_count, max_segs, a, b);
            else if (keep == -1) w_bd_push_seg(segs, seg_count, max_segs, b, a);
        }
    }
}

/**
 * Exact multi-contour polygon boolean operation.
 * Writes vertices into flat out_xy[] and per-contour counts into out_contour_counts[].
 * Returns number of contours written (0 on error/empty).
 */
static inline int32_t w_polygon_clip_multi(
    int32_t op_type,
    const int32_t *subj_xy, int32_t subj_count,
    const int32_t *clip_xy, int32_t clip_count,
    int32_t *out_xy, int32_t max_out_points,
    int32_t *out_contour_counts, int32_t max_contours
) {
    if (subj_count < 3 || clip_count < 3 || !subj_xy || !clip_xy ||
        !out_xy || max_out_points < 3 || !out_contour_counts || max_contours < 1) {
        return 0;
    }

    #define W_MAX_CLIP_VERTS 256
    #define W_MAX_BOOL_SEGS  1024

    w_bpoint_d_t s_poly[W_MAX_CLIP_VERTS];
    w_bpoint_d_t c_poly[W_MAX_CLIP_VERTS];
    int32_t s_n = w_bd_clean_poly(subj_xy, subj_count, s_poly, W_MAX_CLIP_VERTS);
    int32_t c_n = w_bd_clean_poly(clip_xy, clip_count, c_poly, W_MAX_CLIP_VERTS);
    if (s_n < 3 || c_n < 3) return 0;

    w_bseg_t segs[W_MAX_BOOL_SEGS];
    int32_t seg_count = 0;

    w_bd_classify_and_add(op_type, true,  s_poly, s_n, c_poly, c_n, segs, &seg_count, W_MAX_BOOL_SEGS);
    w_bd_classify_and_add(op_type, false, c_poly, c_n, s_poly, s_n, segs, &seg_count, W_MAX_BOOL_SEGS);

    if (seg_count == 0) return 0;

    /* Stitch directed half-edges into closed loops */
    int32_t contour_count = 0;
    int32_t total_written = 0;
    const double snap_d2 = 1.0;

    for (int32_t start_idx = 0; start_idx < seg_count && contour_count < max_contours; start_idx++) {
        if (segs[start_idx].used) continue;
        if (total_written + 3 > max_out_points) break;

        w_bpoint_d_t loop_pts[W_MAX_CLIP_VERTS];
        int32_t loop_n = 0;

        int32_t cur_idx = start_idx;
        w_bpoint_d_t start_pt = segs[cur_idx].a;
        w_bpoint_d_t prev_pt = segs[cur_idx].a;
        w_bpoint_d_t cur_pt = segs[cur_idx].b;
        segs[cur_idx].used = 1;
        loop_pts[loop_n++] = start_pt;

        for (int32_t guard = 0; guard < seg_count && loop_n < W_MAX_CLIP_VERTS; guard++) {
            if (loop_n >= 2 && w_bd_dist2(cur_pt, start_pt) <= snap_d2) break;
            loop_pts[loop_n++] = cur_pt;

            double ix = cur_pt.x - prev_pt.x;
            double iy = cur_pt.y - prev_pt.y;
            double ilen2 = ix * ix + iy * iy;

            int32_t best_idx = -1;
            double best_score = -1e30;
            double best_d2 = 1e30;

            for (int32_t j = 0; j < seg_count; j++) {
                if (segs[j].used) continue;
                double d2 = w_bd_dist2(segs[j].a, cur_pt);
                if (d2 > snap_d2) continue;

                double ox = segs[j].b.x - segs[j].a.x;
                double oy = segs[j].b.y - segs[j].a.y;
                double olen2 = ox * ox + oy * oy;
                if (olen2 <= 1e-12) continue;

                /* Prefer sharpest left turn at pinch vertices */
                double score = 0.0;
                if (ilen2 > 1e-12) {
                    double dot = w_bd_dot(ix, iy, ox, oy);
                    double cr  = w_bd_cross(ix, iy, ox, oy);
                    /* Map turn angle: left turns (cr > 0) beat right turns (cr < 0) */
                    double norm_dot = dot / (ilen2 + olen2);
                    score = (cr >= 0.0 ? 1.0 : -1.0) - norm_dot;
                }
                if (best_idx < 0 || d2 + 0.05 < best_d2 || (w_bd_abs(d2 - best_d2) <= 0.05 && score > best_score)) {
                    best_idx = j;
                    best_d2 = d2;
                    best_score = score;
                }
            }
            if (best_idx < 0) break;
            segs[best_idx].used = 1;
            prev_pt = cur_pt;
            cur_pt = segs[best_idx].b;
        }

        if (loop_n < 3) continue;
        int32_t avail = max_out_points - total_written;
        if (loop_n > avail) loop_n = avail;
        for (int32_t k = 0; k < loop_n; k++) {
            out_xy[(total_written + k) * 2]     = (int32_t)(loop_pts[k].x + (loop_pts[k].x >= 0.0 ? 0.5 : -0.5));
            out_xy[(total_written + k) * 2 + 1] = (int32_t)(loop_pts[k].y + (loop_pts[k].y >= 0.0 ? 0.5 : -0.5));
        }
        out_contour_counts[contour_count++] = loop_n;
        total_written += loop_n;
    }

    return contour_count;
}

/**
 * Single-contour compatibility wrapper: returns the contour with the largest
 * absolute area from w_polygon_clip_multi().
 */
static inline int32_t w_polygon_clip(int32_t op_type,
                                     const int32_t *subj_xy, int32_t subj_count,
                                     const int32_t *clip_xy, int32_t clip_count,
                                     int32_t *out_xy, int32_t max_out_points) {
    if (subj_count < 3 || clip_count < 3 || !subj_xy || !clip_xy || !out_xy || max_out_points < 3) {
        return 0;
    }
    enum { MAX_CONTOURS = 32, MAX_PTS = 512 };
    int32_t all_xy[MAX_PTS * 2];
    int32_t counts[MAX_CONTOURS];
    int32_t n_contours = w_polygon_clip_multi(
        op_type, subj_xy, subj_count, clip_xy, clip_count,
        all_xy, MAX_PTS, counts, MAX_CONTOURS
    );
    if (n_contours <= 0) return 0;

    int32_t best_off = 0, best_n = counts[0];
    double best_area = -1.0;
    int32_t off = 0;
    for (int32_t c = 0; c < n_contours; c++) {
        int32_t cn = counts[c];
        double area = 0.0;
        for (int32_t i = 0; i < cn; i++) {
            double x0 = (double)all_xy[(off + i) * 2];
            double y0 = (double)all_xy[(off + i) * 2 + 1];
            double x1 = (double)all_xy[(off + ((i + 1) % cn)) * 2];
            double y1 = (double)all_xy[(off + ((i + 1) % cn)) * 2 + 1];
            area += x0 * y1 - x1 * y0;
        }
        if (area < 0.0) area = -area;
        if (area > best_area) {
            best_area = area;
            best_off = off;
            best_n = cn;
        }
        off += cn;
    }

    int32_t final_count = best_n > max_out_points ? max_out_points : best_n;
    for (int32_t i = 0; i < final_count; i++) {
        out_xy[i * 2]     = all_xy[(best_off + i) * 2];
        out_xy[i * 2 + 1] = all_xy[(best_off + i) * 2 + 1];
    }
    return final_count;
}

#ifdef __cplusplus
}
#endif

#endif /* QUADRO_BOOLEAN_H */
