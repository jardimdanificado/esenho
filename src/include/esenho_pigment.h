#ifndef ESENHO_PIGMENT_H
#define ESENHO_PIGMENT_H

#include "quadro.h"

static inline float pigment_absorption(float reflectance) {
    float loss = 1 - reflectance;
    return loss * loss / (2 * reflectance);
}

static inline float pigment_band(float first, float second, float amount) {
    float ratio = pigment_absorption((first + 12) / 267) * (1 - amount)
                + pigment_absorption((second + 12) / 267) * amount;
    return 267 / (1 + ratio + __builtin_sqrtf(ratio * (ratio + 2))) - 12;
}

static inline uint32_t pigment_mix(uint32_t paint, uint32_t other, float amount) {
    if (amount <= 0 || paint == other) return paint;
    uint32_t alpha = paint & 0xff000000u;
    if (amount >= 1) return alpha | (other & 0xffffffu);
    float red = paint & 255, green = (paint >> 8) & 255, blue = (paint >> 16) & 255;
    float red2 = other & 255, green2 = (other >> 8) & 255, blue2 = (other >> 16) & 255;
    float overlap = 4 * amount * (1 - amount);
    float cyan = blue > red && green < blue ? (blue - red) * (blue - green) / 510 : 0;
    float cyan2 = blue2 > red2 && green2 < blue2 ? (blue2 - red2) * (blue2 - green2) / 510 : 0;
    float yellow = green > blue && red > blue ? (green - blue) * (red - blue) / 65025 : 0;
    float yellow2 = green2 > blue2 && red2 > blue2 ? (green2 - blue2) * (red2 - blue2) / 65025 : 0;
    float middle = pigment_band(green + cyan * yellow2 * overlap, green2 + cyan2 * yellow * overlap, amount);
    return alpha | (uint32_t)(pigment_band(red, red2, amount) + 0.5f) | ((uint32_t)(middle + 0.5f) << 8)
                 | ((uint32_t)(pigment_band(blue, blue2, amount) + 0.5f) << 16);
}
#endif
