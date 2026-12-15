#include "quadro_media_brush.h"

static void media_draw(MediaDab *dab) {
    float distance = media_amount(1), mist = media_amount(2), droplets = media_amount(3);
    float width = dab->radius * (0.39f + 0.61f * distance);
    if (MEDIA_TOOL == SKINNY) width *= 0.52f;
    width = media_max(0.68f, width);
    float depth = MEDIA_TOOL == FAN ? media_max(0.48f, width * media_amount(5)) : width;
    float angle = MEDIA_TOOL == FAN ? media_params[4] * media_radians : 0;
    float cosine = w_cosf(angle), sine = w_sinf(angle);
    float flow = media_amount(0) * dab->pressure / ((0.48f + distance) * (1 + 0.65f * dab->speed));
    float softness = MEDIA_TOOL == FAT ? 0.40f : MEDIA_TOOL == AIR ? 1 : 0.65f;
    float granularity = MEDIA_TOOL == AIR ? 0.10f : 0.66f;
    for (int row = dab->top; row < dab->bottom; ++row) for (int col = dab->left; col < dab->right; ++col) {
        float px = col + 0.5f - dab->cx, py = row + 0.5f - dab->cy;
        float along = (px * cosine + py * sine) / width;
        float across = (py * cosine - px * sine) / depth;
        float level = along * along + across * across;
        if (level >= 1) continue;
        float fade = media_unit((1 - level) / softness);
        float core = fade * fade / (1 + level * (1 + 8 * mist));
        float noise = media_noise(dab->stroke);
        float dose = core * (1 - granularity + 2 * noise * granularity);
        if (noise < droplets * mist * 0.095f * (1 - level)) dose += 0.65f * granularity;
        media_deposit(dab, row * dab->width + col, dab->color, dose * flow * (MEDIA_TOOL == AIR ? 0.19f : 0.43f));
    }
    int count = (int)(width * depth * 0.071f * mist * droplets);
    float size = 0.5f + droplets * media_min(2, width * 0.09f);
    for (int drop = 0; drop < count; ++drop) {
        float phase = media_noise(dab->stroke) * 6.2831853f;
        float ring = 0.54f + 0.46f * media_noise(dab->stroke);
        float along = width * ring * w_cosf(phase), across = depth * ring * w_sinf(phase);
        float center_x = dab->cx + along * cosine - across * sine;
        float center_y = dab->cy + along * sine + across * cosine;
        float drop_radius = size * media_noise(dab->stroke);
        for (int row = (int)center_y - 3; row <= (int)center_y + 3; ++row) {
            if (row < 0 || row >= dab->height) continue;
            for (int col = (int)center_x - 3; col <= (int)center_x + 3; ++col) {
                if (col < 0 || col >= dab->width) continue;
                float px = col + 0.5f - center_x, py = row + 0.5f - center_y;
                float edge = media_unit(drop_radius + 0.5f - w_sqrtf(px * px + py * py));
                media_deposit(dab, row * dab->width + col, dab->color, flow * edge * granularity);
            }
        }
    }
}
