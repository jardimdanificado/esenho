#include <stdio.h>
#include <stdint.h>
#include <stdlib.h>
#include "esenho_core.h"

static uint32_t rgba(uint8_t r, uint8_t g, uint8_t b, uint8_t a) {
    return (uint32_t)r | ((uint32_t)g << 8) | ((uint32_t)b << 16) | ((uint32_t)a << 24);
}

int main(void) {
    printf("=== 03: Filters, Water Physics & Software Transform ===\n");

    ec_init(512, 512);
    printf("total filters: %d\n", ec_filter_count());
    for (int32_t i = 0; i < 5 && i < ec_filter_count(); i++) {
        printf("  filter[%d]: %s\n", i, ec_filter_id(i));
    }

    /* Paint watercolor-ish stroke & diffuse water */
    ec_brush_select("bristle_oil");
    ec_brush_set_size(40.0f);
    ec_stroke_ext(0, 120, 160, 390, 160, rgba(99, 102, 241, 255), 0, 900, 0, 0, 0.016f);
    ec_stroke_ext(1, 390, 160, 256, 360, rgba(236, 72, 153, 255), 0, 900, 0, 0, 0.016f);
    ec_stroke_ext(2, 256, 360, 120, 160, rgba(34, 211, 238, 255), 0, 900, 0, 0, 0.016f);

    ec_step_water_diffusion(4);
    ec_dry_all_water();

    /* Apply filter */
    int32_t frc = ec_apply_filter("bloom", 40, 20);
    printf("apply_filter(bloom) rc=%d\n", frc);
    ec_save_composite_png("out/03_filtered.png");

    /* Matrix helpers & premultiplied interpolation */
    const float src_quad[8] = { 0, 0, 128, 0, 128, 128, 0, 128 };
    const float dst_quad[8] = { 20, 10, 220, 30, 200, 230, 0, 200 };
    ec_mat3_t m, inv;
    int32_t mok = ec_mat3_poly_to_poly(src_quad, dst_quad, 4, &m);
    int32_t iok = ec_mat3_invert(&m, &inv);
    uint32_t interp_px = ec_interpolate_premultiplied_argb(
        0xFFFF0000u, 0xFF00FF00u, 0xFF0000FFu, 0xFFFFFFFFu,
        0.25f, 0.25f, 0.25f, 0.25f);
    printf("poly_to_poly=%d invert=%d interp_argb=0x%08X\n", mok, iok, interp_px);

    /* Warp a 128x128 checkerboard into 256x256 with PROJECTIVE and DISTORT */
    const int32_t sw = 128, sh = 128, dw = 256, dh = 256;
    uint32_t *src = calloc((size_t)(sw * sh), sizeof(uint32_t));
    uint32_t *dst_proj = calloc((size_t)(dw * dh), sizeof(uint32_t));
    uint32_t *dst_dist = calloc((size_t)(dw * dh), sizeof(uint32_t));
    for (int32_t y = 0; y < sh; y++) {
        for (int32_t x = 0; x < sw; x++) {
            int chk = ((x / 16) + (y / 16)) & 1;
            src[y * sw + x] = chk ? rgba(248, 250, 252, 255) : rgba(14, 165, 233, 255);
        }
    }

    ec_transform_warp_rgba(src, sw, sh, dst_quad,
                           EC_TRANSFORM_PROJECTIVE, EC_TRANSFORM_BILINEAR,
                           dst_proj, dw, dh);
    ec_transform_warp_rgba(src, sw, sh, dst_quad,
                           EC_TRANSFORM_DISTORT, EC_TRANSFORM_NEAREST,
                           dst_dist, dw, dh);
    ec_save_png_rgba("out/03_warp_projective.png", dst_proj, dw, dh);
    ec_save_png_rgba("out/03_warp_distort.png", dst_dist, dw, dh);

    free(src);
    free(dst_proj);
    free(dst_dist);
    printf("saved out/03_filtered.png, out/03_warp_projective.png, out/03_warp_distort.png\n");
    return 0;
}
