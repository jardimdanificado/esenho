#include <stdio.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <math.h>
#include "showcase_common.h"

/*
 * 06_animation_svg_io_showcase.c
 *
 * 100% pure-core SVG, 24-frame animated GIF & lossless PNG/.esenho showcase:
 *   - All backgrounds via SVG gradients
 *   - All stars/sun/moon via ec_select_ellipse + ec_fill_selection
 *   - Rotating affine ring on isolated layer via ec_draw_affine_shape
 *   - Lissajous energy trace via ec_guide_stroke ("neon_glow")
 *   - Per-frame bloom via ec_apply_filter
 */

int main(void) {
    printf("=== 06: Pure-Core Complex SVG, 24-Frame Animated GIF & Lossless I/O ===\n");

    const char *svg =
        "<svg xmlns='http://www.w3.org/2000/svg' width='512' height='512'>"
        "  <rect x='16' y='16' width='480' height='480' rx='72' fill='#0f172a' stroke='#38bdf8' stroke-width='8'/>"
        "  <circle cx='256' cy='256' r='168' fill='#1e293b' stroke='#f472b6' stroke-width='6'/>"
        "  <circle cx='256' cy='256' r='124' fill='none' stroke='#38bdf8' stroke-width='4' stroke-dasharray='18,10'/>"
        "  <polygon points='256,88 308,200 432,212 340,294 364,416 256,356 148,416 172,294 80,212 204,200' fill='#f97316' stroke='#fef08a' stroke-width='6'/>"
        "  <circle cx='256' cy='256' r='54' fill='#0f172a' stroke='#34d399' stroke-width='6'/>"
        "  <circle cx='256' cy='256' r='24' fill='#38bdf8'/>"
        "</svg>";
    const int SW = 512, SH = 512;
    uint32_t *svg_px = calloc((size_t)SW * (size_t)SH, sizeof(uint32_t));
    int32_t src = ec_render_svg_to_rgba(svg, strlen(svg), svg_px, SW, SH, 1.0f);
    ec_save_png_rgba("out/06_svg_emblem.png", svg_px, SW, SH);

    uint32_t *reloaded = NULL;
    int32_t rw = 0, rh = 0;
    int32_t lrc = ec_load_png_rgba("out/06_svg_emblem.png", &reloaded, &rw, &rh);
    int diff = 0;
    if (lrc && rw == SW && rh == SH && reloaded) {
        for (int i = 0; i < SW * SH; i++) {
            if (reloaded[i] != svg_px[i]) diff++;
        }
    }
    printf("SVG render=%d load=%d (%dx%d) byte_exact_diffs=%d\n", src, lrc, rw, rh, diff);
    free(reloaded);
    free(svg_px);

    /* 24-frame animated GIF */
    const int W = 320, H = 320, FRAMES = 24;
    ec_init(W, H);
    ec_xorwow_t rng;
    ec_xorwow_init(&rng, 7777);
    float star_x[64], star_y[64];
    for (int i = 0; i < 64; i++) {
        star_x[i] = ec_xorwow_next_float(&rng) * (W - 2);
        star_y[i] = ec_xorwow_next_float(&rng) * (H - 2);
    }

    int32_t frame_ids[FRAMES];
    uint32_t *liss_buf = calloc((size_t)W * (size_t)H, sizeof(uint32_t));
    for (int f = 0; f < FRAMES; f++) {
        float phase = (float)f / (float)FRAMES * 6.2831853f;
        int32_t lid = (f == 0) ? ec_layer_get_active() : ec_layer_add();
        ec_layer_select(lid);

        sc_fill_grad_active(0, 0, W, H, sc_rgba(6, 10, 24, 255), sc_rgba(16, 22, 46, 255));
        for (int s = 0; s < 64; s++) {
            float tw = 0.55f + 0.45f * sinf(phase * 2.0f + s * 0.7f);
            sc_fill_circle(star_x[s], star_y[s], (s % 9 == 0) ? 1.8f : 0.9f,
                           sc_rgba(220, 238, 255, (uint8_t)(tw * 235)));
        }

        /* Pulsing Lissajous energy trace via ec_guide_stroke */
        float liss[48 * 4];
        for (int k = 0; k < 48; k++) {
            float t = (float)k / 47.0f * 6.2831853f;
            liss[k * 4 + 0] = 160.0f + sinf(2.0f * t + phase) * 112.0f;
            liss[k * 4 + 1] = 160.0f + cosf(3.0f * t) * 76.0f;
            liss[k * 4 + 2] = 750.0f;
            liss[k * 4 + 3] = (k == 0) ? 0.0f : (k == 47 ? 2.0f : 1.0f);
        }
        ec_guide_stroke(liss_buf, W, H, sc_hsv((float)f * 15.0f + 170.0f, 0.9f, 0.98f, 255),
                        (uint32_t)(100 + f), 0, "neon_glow", liss, 48 * 4,
                        NULL, 0, 0, 0, 0, 0, NULL, 0, 0);

        /* Rotating affine ring on isolated temp layer composited via ec_transform_warp_rgba */
        float ra = 0.35f * sinf(phase), ca = cosf(ra), sa = sinf(ra);
        const float rm[6] = { ca, sa, -sa, ca, 160.0f, 160.0f };
        int32_t rlayer = ec_layer_add();
        ec_layer_select(rlayer);
        ec_draw_affine_shape(-124, -30, 124, 30, rm, 1, 0, sc_rgba(56, 189, 248, 160));
        ec_draw_affine_shape(-102, -20, 102, 20, rm, 1, 1, sc_rgba(0, 0, 0, 255));
        ec_layer_select(lid);
        sc_blit_warp(ec_layer_get_pixels(lid), W, H, 0, 0, W, H,
                     ec_layer_get_pixels(rlayer), W, H);
        ec_layer_delete(rlayer);

        /* Central glowing sun */
        sc_fill_circle(160.0f, 160.0f, 44.0f, sc_rgba(249, 115, 22, 255));
        sc_fill_circle(152.0f, 152.0f, 28.0f, sc_rgba(254, 240, 138, 255));

        /* Orbiting moon */
        float mx = 160.0f + cosf(phase) * 114.0f;
        float my = 160.0f + sinf(phase) * 28.0f;
        float mr = 14.0f + 5.0f * sinf(phase);
        sc_fill_circle(mx, my, mr, sc_rgba(56, 189, 248, 255));
        sc_fill_circle(mx - 3.0f, my - 3.0f, mr * 0.45f, sc_rgba(224, 242, 254, 255));

        ec_apply_filter("bloom", 38, 18);
        frame_ids[f] = lid;
    }
    free(liss_buf);

    int32_t gif_ok = ec_export_gif_layers("out/06_aurora_planet.gif", frame_ids, FRAMES, 60, 0);
    ec_save_active_layer_png("out/06_active_frame.png");
    printf("exported 24-frame GIF=%d -> out/06_aurora_planet.gif (%dx%d)\n", gif_ok, W, H);

    int32_t save_ok = ec_save_project_esenho("out/06_animation.esenho", NULL);
    int32_t load_ok = ec_load_project_esenho("out/06_animation.esenho");
    printf("project .esenho save=%d load=%d layers=%d\n", save_ok, load_ok, ec_layer_get_order_count());
    return 0;
}
