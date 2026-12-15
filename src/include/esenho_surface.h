#ifndef ESENHO_SURFACE_H
#define ESENHO_SURFACE_H

#include "quadro.h"

enum { ORIGINAL, BRISTOL, SULFITE, KRAFT, NEWSPRINT, PASTEL_PAPER, COTTON, LINEN, CARDBOARD, WOOD };
extern int esenho_surface;

static inline float surface_absorption(void) {
    static const float absorption[] = {0.36f, 0.09f, 0.42f, 0.62f, 0.94f, 0.52f, 0.31f, 0.24f, 0.79f, 0.47f};
    return absorption[esenho_surface];
}

static inline float surface_grain(int column, int row) {
    uint32_t bits = (uint32_t)column * 374761393u + (uint32_t)row * 668265263u + 0x9e3779b9u;
    bits = (bits ^ (bits >> 13)) * 1274126177u;
    return (float)((bits ^ (bits >> 16)) & 65535u) / 65535;
}

static inline float surface_yarn(float position) {
    float phase = position - (int)position - 0.5f;
    return 1 - 4 * phase * phase;
}

static inline float surface_contact_for(int surface, int column, int row) {
    float grain = surface_grain(column, row);
    switch (surface) {
        case BRISTOL: return 0.93f + 0.07f * grain;
        case SULFITE: return 0.64f + 0.27f * grain + 0.09f * surface_grain(column / 3, row);
        case KRAFT: return 0.19f + 0.35f * grain + 0.46f * surface_grain(column / 9, row + column / 5);
        case NEWSPRINT: return 0.52f + 0.23f * grain + 0.25f * surface_grain(column / 3, row / 2);
        case PASTEL_PAPER: return 0.04f + 0.96f * grain * grain;
        case COTTON:
        case LINEN: {
            float warp = (column + 0.5f) / 4, weft = (row + 0.5f) / 4;
            if (surface == LINEN) {
                warp = (column + surface_grain(column / 5, row / 21)) / 5;
                weft = (row + surface_grain(column / 19, row / 3)) / 3;
            }
            float cross = ((int)warp ^ (int)weft) & 1 ? surface_yarn(warp) : surface_yarn(weft);
            return 0.05f + 0.71f * cross * cross + 0.24f * grain;
        }
        case CARDBOARD: return 0.06f + 0.38f * grain + 0.32f * surface_grain(column / 4, row / 4)
                                + 0.24f * surface_yarn((column + 0.5f) / 19);
        case WOOD: {
            float rings = (row + 3 * w_sinf((column % 314) * 0.04f + (row % 524) * 0.012f)) * 0.12f + 1;
            return 0.13f + 0.24f * grain + 0.19f * surface_grain(column / 17, row) + 0.44f * surface_yarn(rings);
        }
        default: return 1;
    }
}
static inline float surface_contact(int column, int row) {
    return surface_contact_for(esenho_surface, column, row);
}
#endif
