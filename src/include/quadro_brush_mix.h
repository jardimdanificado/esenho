#ifndef QUADRO_BRUSH_MIX_H
#define QUADRO_BRUSH_MIX_H
#include "quadro.h"
#ifdef ESENHO_NATIVE_MATERIALS
#include "esenho_pigment.h"
#endif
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

static inline uint32_t w_mix_paint(int pigment_mode, uint32_t c1, uint32_t c2, int rate) {
    if (pigment_mode == 1) {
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

#endif
