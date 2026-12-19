/**
 * Pure C11 port of TransformState.kt exact software rasterizers:
 *   - 3-point affine & 4-point projective homography solver (poly-to-poly)
 *   - Exact 3x3 matrix inversion
 *   - Premultiplied bilinear interpolation matching interpolatePremultipliedArgb
 *   - Projective warp (NEAREST + BILINEAR)
 *   - Two-triangle free Distort warp with exact shared-diagonal ownership
 */

#include "esenho_core.h"

#include <math.h>
#include <stdlib.h>
#include <string.h>

static inline int32_t ec_round_java(float v) {
    return (int32_t)floorf(v + 0.5f);
}

static inline int32_t ec_clampi(int32_t v, int32_t lo, int32_t hi) {
    return v < lo ? lo : (v > hi ? hi : v);
}

static inline float ec_clampf(float v, float lo, float hi) {
    return v < lo ? lo : (v > hi ? hi : v);
}

static int ec_solve_linear(double *a, double *b, int n, double *x) {
    /* Gaussian elimination with partial pivoting */
    for (int col = 0; col < n; col++) {
        int pivot = col;
        double max_abs = fabs(a[col * n + col]);
        for (int row = col + 1; row < n; row++) {
            double v = fabs(a[row * n + col]);
            if (v > max_abs) {
                max_abs = v;
                pivot = row;
            }
        }
        if (max_abs < 1e-12) return 0;
        if (pivot != col) {
            for (int k = col; k < n; k++) {
                double tmp = a[col * n + k];
                a[col * n + k] = a[pivot * n + k];
                a[pivot * n + k] = tmp;
            }
            double tb = b[col];
            b[col] = b[pivot];
            b[pivot] = tb;
        }
        double diag = a[col * n + col];
        for (int row = col + 1; row < n; row++) {
            double factor = a[row * n + col] / diag;
            a[row * n + col] = 0.0;
            for (int k = col + 1; k < n; k++) {
                a[row * n + k] -= factor * a[col * n + k];
            }
            b[row] -= factor * b[col];
        }
    }
    for (int row = n - 1; row >= 0; row--) {
        double sum = b[row];
        for (int k = row + 1; k < n; k++) {
            sum -= a[row * n + k] * x[k];
        }
        x[row] = sum / a[row * n + row];
    }
    return 1;
}

static int32_t ec_poly_to_poly_d(const float *src_xy, const float *dst_xy, int32_t point_count, double out[9]) {
    if (!src_xy || !dst_xy || !out) return 0;
    if (point_count == 3) {
        double a[36] = {0}, b[6] = {0}, sol[6] = {0};
        for (int i = 0; i < 3; i++) {
            double sx = src_xy[i * 2], sy = src_xy[i * 2 + 1];
            double dx = dst_xy[i * 2], dy = dst_xy[i * 2 + 1];
            int r0 = i * 2, r1 = r0 + 1;
            a[r0 * 6 + 0] = sx; a[r0 * 6 + 1] = sy; a[r0 * 6 + 2] = 1.0; b[r0] = dx;
            a[r1 * 6 + 3] = sx; a[r1 * 6 + 4] = sy; a[r1 * 6 + 5] = 1.0; b[r1] = dy;
        }
        if (!ec_solve_linear(a, b, 6, sol)) return 0;
        out[0] = sol[0]; out[1] = sol[1]; out[2] = sol[2];
        out[3] = sol[3]; out[4] = sol[4]; out[5] = sol[5];
        out[6] = 0.0;    out[7] = 0.0;    out[8] = 1.0;
        return 1;
    }
    if (point_count == 4) {
        double a[64] = {0}, b[8] = {0}, sol[8] = {0};
        for (int i = 0; i < 4; i++) {
            double sx = src_xy[i * 2], sy = src_xy[i * 2 + 1];
            double dx = dst_xy[i * 2], dy = dst_xy[i * 2 + 1];
            int r0 = i * 2, r1 = r0 + 1;
            a[r0 * 8 + 0] = sx; a[r0 * 8 + 1] = sy; a[r0 * 8 + 2] = 1.0;
            a[r0 * 8 + 6] = -dx * sx; a[r0 * 8 + 7] = -dx * sy;
            b[r0] = dx;
            a[r1 * 8 + 3] = sx; a[r1 * 8 + 4] = sy; a[r1 * 8 + 5] = 1.0;
            a[r1 * 8 + 6] = -dy * sx; a[r1 * 8 + 7] = -dy * sy;
            b[r1] = dy;
        }
        if (!ec_solve_linear(a, b, 8, sol)) return 0;
        out[0] = sol[0]; out[1] = sol[1]; out[2] = sol[2];
        out[3] = sol[3]; out[4] = sol[4]; out[5] = sol[5];
        out[6] = sol[6]; out[7] = sol[7]; out[8] = 1.0;
        return 1;
    }
    return 0;
}

static int32_t ec_invert_d(const double m[9], double out[9]) {
    double a = m[0], b = m[1], c = m[2];
    double d = m[3], e = m[4], f = m[5];
    double g = m[6], h = m[7], i = m[8];
    double c00 =  (e * i - f * h);
    double c01 = -(d * i - f * g);
    double c02 =  (d * h - e * g);
    double det = a * c00 + b * c01 + c * c02;
    if (fabs(det) < 1e-12) return 0;
    out[0] =  c00 / det;
    out[1] = -(b * i - c * h) / det;
    out[2] =  (b * f - c * e) / det;
    out[3] =  c01 / det;
    out[4] =  (a * i - c * g) / det;
    out[5] = -(a * f - c * d) / det;
    out[6] =  c02 / det;
    out[7] = -(a * h - b * g) / det;
    out[8] =  (a * e - b * d) / det;
    return 1;
}

EC_API int32_t ec_mat3_poly_to_poly(const float *src_xy, const float *dst_xy, int32_t point_count, ec_mat3_t *out) {
    double d[9];
    if (!ec_poly_to_poly_d(src_xy, dst_xy, point_count, d)) return 0;
    for (int i = 0; i < 9; i++) out->v[i] = (float)d[i];
    return 1;
}

EC_API int32_t ec_mat3_invert(const ec_mat3_t *m, ec_mat3_t *out) {
    if (!m || !out) return 0;
    double d[9], inv[9];
    for (int i = 0; i < 9; i++) d[i] = m->v[i];
    if (!ec_invert_d(d, inv)) return 0;
    for (int i = 0; i < 9; i++) out->v[i] = (float)inv[i];
    return 1;
}

static inline int32_t ec_interp_channel(
    uint32_t p00, uint32_t p10, uint32_t p01, uint32_t p11,
    int shift, float w00, float w10, float w01, float w11
) {
    float val = (float)((p00 >> shift) & 255u) * w00
              + (float)((p10 >> shift) & 255u) * w10
              + (float)((p01 >> shift) & 255u) * w01
              + (float)((p11 >> shift) & 255u) * w11;
    return ec_clampi(ec_round_java(val), 0, 255);
}

static inline int32_t ec_premul_channel(
    uint32_t p00, uint32_t p10, uint32_t p01, uint32_t p11,
    int shift, int32_t alpha, float w00, float w10, float w01, float w11
) {
    float c00 = (float)(((p00 >> shift) & 255u) * ((p00 >> 24) & 255u)) / 255.0f;
    float c10 = (float)(((p10 >> shift) & 255u) * ((p10 >> 24) & 255u)) / 255.0f;
    float c01 = (float)(((p01 >> shift) & 255u) * ((p01 >> 24) & 255u)) / 255.0f;
    float c11 = (float)(((p11 >> shift) & 255u) * ((p11 >> 24) & 255u)) / 255.0f;
    float val = c00 * w00 + c10 * w10 + c01 * w01 + c11 * w11;
    return ec_clampi(ec_round_java(val * 255.0f / (float)alpha), 0, 255);
}

EC_API uint32_t ec_interpolate_premultiplied_argb(
    uint32_t p00, uint32_t p10, uint32_t p01, uint32_t p11,
    float w00, float w10, float w01, float w11
) {
    int32_t alpha = ec_interp_channel(p00, p10, p01, p11, 24, w00, w10, w01, w11);
    if (alpha == 0) return 0u;
    uint32_t r = (uint32_t)ec_premul_channel(p00, p10, p01, p11, 16, alpha, w00, w10, w01, w11);
    uint32_t g = (uint32_t)ec_premul_channel(p00, p10, p01, p11, 8,  alpha, w00, w10, w01, w11);
    uint32_t b = (uint32_t)ec_premul_channel(p00, p10, p01, p11, 0,  alpha, w00, w10, w01, w11);
    return ((uint32_t)alpha << 24) | (r << 16) | (g << 8) | b;
}

static inline uint32_t ec_blend_over_argb(uint32_t src, uint32_t dst) {
    uint32_t sa = (src >> 24) & 255u;
    if (sa == 0) return dst;
    if (sa == 255) return src;
    uint32_t da = (dst >> 24) & 255u;
    if (da == 0) return src;
    float s_a = (float)sa / 255.0f;
    float d_a = (float)da / 255.0f;
    float out_a = s_a + d_a * (1.0f - s_a);
    if (out_a <= 0.0f) return 0u;
    uint32_t a = (uint32_t)ec_clampi(ec_round_java(out_a * 255.0f), 0, 255);
    uint32_t out = a << 24;
    for (int shift = 16; shift >= 0; shift -= 8) {
        float sc = (float)((src >> shift) & 255u) / 255.0f;
        float dc = (float)((dst >> shift) & 255u) / 255.0f;
        float c = (sc * s_a + dc * d_a * (1.0f - s_a)) / out_a;
        out |= (uint32_t)ec_clampi(ec_round_java(c * 255.0f), 0, 255) << shift;
    }
    return out;
}

static inline uint32_t ec_sample_pixel(
    const uint32_t *pixels,
    int32_t width,
    int32_t height,
    float source_x,
    float source_y,
    ec_transform_interp_t interp
) {
    if (interp == EC_TRANSFORM_NEAREST) {
        int32_t ix = (int32_t)floorf(source_x + 0.5f);
        int32_t iy = (int32_t)floorf(source_y + 0.5f);
        if (ix >= 0 && ix < width && iy >= 0 && iy < height) {
            return pixels[iy * width + ix];
        }
        return 0u;
    }
    if (source_x < -0.5f || source_x >= (float)width - 0.5f ||
        source_y < -0.5f || source_y >= (float)height - 0.5f) {
        return 0u;
    }
    int32_t x0 = ec_clampi((int32_t)floorf(source_x), 0, width - 1);
    int32_t y0 = ec_clampi((int32_t)floorf(source_y), 0, height - 1);
    int32_t x1 = (x0 + 1 < width) ? (x0 + 1) : (width - 1);
    int32_t y1 = (y0 + 1 < height) ? (y0 + 1) : (height - 1);
    float fx = ec_clampf(source_x - (float)x0, 0.0f, 1.0f);
    float fy = ec_clampf(source_y - (float)y0, 0.0f, 1.0f);
    float w00 = (1.0f - fx) * (1.0f - fy);
    float w10 = fx * (1.0f - fy);
    float w01 = (1.0f - fx) * fy;
    float w11 = fx * fy;
    return ec_interpolate_premultiplied_argb(
        pixels[y0 * width + x0],
        pixels[y0 * width + x1],
        pixels[y1 * width + x0],
        pixels[y1 * width + x1],
        w00, w10, w01, w11
    );
}

static inline float ec_edge_fn(float ax, float ay, float bx, float by, float px, float py) {
    return (px - ax) * (by - ay) - (py - ay) * (bx - ax);
}

static int32_t ec_draw_triangle(
    const uint32_t *src_pixels,
    int32_t src_w,
    int32_t src_h,
    const float src_tri[6],
    const float dst_tri[6],
    const float dst_pts[8],
    int32_t owns_shared_edge,
    ec_transform_interp_t interp,
    uint32_t *dst_pixels,
    int32_t dst_w,
    int32_t dst_h
) {
    double mapping_d[9], inv_d[9];
    if (!ec_poly_to_poly_d(src_tri, dst_tri, 3, mapping_d)) return 0;
    if (!ec_invert_d(mapping_d, inv_d)) return 0;
    ec_mat3_t inv;
    for (int i = 0; i < 9; i++) inv.v[i] = (float)inv_d[i];

    float min_x = INFINITY, min_y = INFINITY, max_x = -INFINITY, max_y = -INFINITY;
    for (int i = 0; i < 3; i++) {
        float x = dst_tri[i * 2], y = dst_tri[i * 2 + 1];
        if (x < min_x) min_x = x;
        if (y < min_y) min_y = y;
        if (x > max_x) max_x = x;
        if (y > max_y) max_y = y;
    }
    int32_t left = (int32_t)floorf(min_x);
    int32_t top = (int32_t)floorf(min_y);
    int32_t right = (int32_t)ceilf(max_x);
    int32_t bottom = (int32_t)ceilf(max_y);
    if (left < 0) left = 0;
    if (top < 0) top = 0;
    if (right > dst_w - 1) right = dst_w - 1;
    if (bottom > dst_h - 1) bottom = dst_h - 1;
    if (left > right || top > bottom) return 1;

    float tr_x = dst_pts[2], tr_y = dst_pts[3];
    float bl_x = dst_pts[6], bl_y = dst_pts[7];
    float edge_len = hypotf(bl_x - tr_x, bl_y - tr_y);
    if (edge_len < 1.0f) edge_len = 1.0f;

    for (int32_t y = top; y <= bottom; y++) {
        float py = (float)y + 0.5f;
        for (int32_t x = left; x <= right; x++) {
            float px = (float)x + 0.5f;
            float d0 = ec_edge_fn(dst_tri[0], dst_tri[1], dst_tri[2], dst_tri[3], px, py);
            float d1 = ec_edge_fn(dst_tri[2], dst_tri[3], dst_tri[4], dst_tri[5], px, py);
            float d2 = ec_edge_fn(dst_tri[4], dst_tri[5], dst_tri[0], dst_tri[1], px, py);
            int neg = (d0 < -1e-4f || d1 < -1e-4f || d2 < -1e-4f);
            int pos = (d0 >  1e-4f || d1 >  1e-4f || d2 >  1e-4f);
            if (neg && pos) continue;
            if (!owns_shared_edge) {
                float cross = ec_edge_fn(tr_x, tr_y, bl_x, bl_y, px, py);
                if (fabsf(cross) <= edge_len * 1e-4f) continue;
            }
            float denom = inv.v[6] * px + inv.v[7] * py + inv.v[8];
            if (fabsf(denom) < 1e-8f) continue;
            float sx = (inv.v[0] * px + inv.v[1] * py + inv.v[2]) / denom - 0.5f;
            float sy = (inv.v[3] * px + inv.v[4] * py + inv.v[5]) / denom - 0.5f;
            uint32_t color = ec_sample_pixel(src_pixels, src_w, src_h, sx, sy, interp);
            if ((color >> 24) != 0) {
                uint32_t *dst = &dst_pixels[y * dst_w + x];
                *dst = (*dst == 0) ? color : ec_blend_over_argb(color, *dst);
            }
        }
    }
    return 1;
}

EC_API int32_t ec_transform_warp_argb(
    const uint32_t *src_pixels,
    int32_t src_w,
    int32_t src_h,
    const float dst_pts[8],
    ec_transform_mode_t mode,
    ec_transform_interp_t interp,
    uint32_t *dst_pixels,
    int32_t dst_w,
    int32_t dst_h
) {
    if (!src_pixels || !dst_pixels || !dst_pts || src_w <= 0 || src_h <= 0 || dst_w <= 0 || dst_h <= 0) {
        return 0;
    }

    if (mode == EC_TRANSFORM_DISTORT) {
        float src_first[6]  = { 0.0f, 0.0f, (float)src_w, 0.0f, 0.0f, (float)src_h };
        float dst_first[6]  = { dst_pts[0], dst_pts[1], dst_pts[2], dst_pts[3], dst_pts[6], dst_pts[7] };
        float src_second[6] = { (float)src_w, (float)src_h, 0.0f, (float)src_h, (float)src_w, 0.0f };
        float dst_second[6] = { dst_pts[4], dst_pts[5], dst_pts[6], dst_pts[7], dst_pts[2], dst_pts[3] };
        int32_t ok1 = ec_draw_triangle(src_pixels, src_w, src_h, src_first, dst_first, dst_pts, 1, interp, dst_pixels, dst_w, dst_h);
        int32_t ok2 = ec_draw_triangle(src_pixels, src_w, src_h, src_second, dst_second, dst_pts, 0, interp, dst_pixels, dst_w, dst_h);
        return ok1 || ok2;
    }

    float src_corners[8] = {
        0.0f, 0.0f,
        (float)src_w, 0.0f,
        (float)src_w, (float)src_h,
        0.0f, (float)src_h
    };
    double mapping_d[9], inv_d[9];
    if (!ec_poly_to_poly_d(src_corners, dst_pts, 4, mapping_d)) return 0;
    if (!ec_invert_d(mapping_d, inv_d)) return 0;
    ec_mat3_t inv;
    for (int i = 0; i < 9; i++) inv.v[i] = (float)inv_d[i];

    float min_x = INFINITY, min_y = INFINITY, max_x = -INFINITY, max_y = -INFINITY;
    for (int i = 0; i < 4; i++) {
        float x = dst_pts[i * 2], y = dst_pts[i * 2 + 1];
        if (x < min_x) min_x = x;
        if (y < min_y) min_y = y;
        if (x > max_x) max_x = x;
        if (y > max_y) max_y = y;
    }
    int32_t left = (int32_t)floorf(min_x);
    int32_t top = (int32_t)floorf(min_y);
    int32_t right = (int32_t)ceilf(max_x);
    int32_t bottom = (int32_t)ceilf(max_y);
    if (left < 0) left = 0;
    if (top < 0) top = 0;
    if (right > dst_w - 1) right = dst_w - 1;
    if (bottom > dst_h - 1) bottom = dst_h - 1;
    if (left > right || top > bottom) return 1;

    for (int32_t y = top; y <= bottom; y++) {
        float dy = (float)y + 0.5f;
        for (int32_t x = left; x <= right; x++) {
            float dx = (float)x + 0.5f;
            float denom = inv.v[6] * dx + inv.v[7] * dy + inv.v[8];
            if (fabsf(denom) < 1e-8f) continue;
            float sx = (inv.v[0] * dx + inv.v[1] * dy + inv.v[2]) / denom - 0.5f;
            float sy = (inv.v[3] * dx + inv.v[4] * dy + inv.v[5]) / denom - 0.5f;
            uint32_t color = ec_sample_pixel(src_pixels, src_w, src_h, sx, sy, interp);
            if ((color >> 24) != 0) {
                uint32_t *dst = &dst_pixels[y * dst_w + x];
                *dst = (*dst == 0) ? color : ec_blend_over_argb(color, *dst);
            }
        }
    }
    return 1;
}

EC_API int32_t ec_transform_warp_rgba(
    const uint32_t *src_pixels,
    int32_t src_w,
    int32_t src_h,
    const float dst_pts[8],
    ec_transform_mode_t mode,
    ec_transform_interp_t interp,
    uint32_t *dst_pixels,
    int32_t dst_w,
    int32_t dst_h
) {
    /* Channels R and B are processed symmetrically by ec_transform_warp_argb. */
    return ec_transform_warp_argb(src_pixels, src_w, src_h, dst_pts, mode, interp, dst_pixels, dst_w, dst_h);
}
