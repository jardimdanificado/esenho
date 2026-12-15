#include "quadro_media_brush.h"

static uint32_t media_shade(uint32_t color, float light) {
    return w_color_pack(media_min(255, w_color_get_r(color) * light),
                        media_min(255, w_color_get_g(color) * light),
                        media_min(255, w_color_get_b(color) * light), w_color_get_a(color));
}

static void media_paint_relief(MediaDab *dab, int index, uint32_t paint, float amount, float relief, float light) {
    if (media_relief) {
        float old = w_color_get_a(dab->pixels[index]) ? media_relief[index] : 0;
        float weight = amount * media_coverage * w_color_get_a(dab->color) / 255;
        float level = dab->erase ? old * (1 - weight) : old + weight * relief;
        media_relief[index] = (uint8_t)(media_max(0, media_min(255, level)) + 0.5f);
        light += (level - old) * 0.0015f;
    }
    media_deposit(dab, index, media_shade(paint, media_max(0.45f, light)), amount);
}

static void media_knife(MediaDab *dab) {
    MediaStroke *stroke = dab->stroke;
    float cut = media_amount(1) * dab->pressure, thickness = media_amount(2);
    float direction = media_params[3] * media_radians;
    float cosine = w_cosf(direction), sine = w_sinf(direction);
    float width = media_max(0.55f, dab->radius * 0.94f);
    float depth = media_max(0.42f, dab->radius * (0.13f + 0.16f * dab->pressure));
    float travel = dab->dy * cosine - dab->dx * sine;
    uint32_t pickup = media_sample(dab, dab->cx, dab->cy);
    if (w_color_get_a(pickup) && !dab->erase) {
        stroke->pigment = stroke->residue > 0 ? media_mix(stroke->pigment, pickup, 0.18f) : pickup;
        stroke->residue += (1 - stroke->residue) * cut * w_color_get_a(pickup) / 255;
    }
    float load = media_amount(0);
    uint32_t paint = media_mix(dab->color, stroke->pigment, stroke->residue * (1 - 0.7f * load));
    for (int row = dab->top; row < dab->bottom; ++row) for (int col = dab->left; col < dab->right; ++col) {
        float px = col + 0.5f - dab->cx, py = row + 0.5f - dab->cy;
        float blade = px * cosine + py * sine, cross = py * cosine - px * sine;
        float edge = media_min(width - media_abs(blade), depth - media_abs(cross));
        if (edge <= -0.5f) continue;
        float ridge = media_unit(1.6f - edge) * (cross * travel >= 0 ? 1 : 0.36f);
        float contact = media_unit(edge + 0.5f) * dab->pressure;
        float tooth = w_brush_paper(col, row, 2.8f);
        int index = row * dab->width + col;
        float height = media_relief && w_color_get_a(dab->pixels[index]) ? media_relief[index] / 255.0f : 0;
        float scrape = cut * contact * (1 - ridge) * (0.25f + 0.55f * height + 0.2f * tooth);
        if (!dab->erase && scrape > 0) {
            dab->pixels[index] = w_brush_erase(dab->pixels[index], dab->color, (uint32_t)(scrape * 255));
            if (media_relief) media_relief[index] *= 1 - scrape * media_coverage * w_color_get_a(dab->color) / 255;
        }
        float amount = contact * (load * (1 - 0.85f * cut) * (0.42f + 0.58f * tooth) + stroke->residue * (0.15f + 0.85f * ridge));
        media_paint_relief(dab, index, paint, dab->erase ? contact : media_unit(amount),
                           thickness * (24 + 114 * ridge), 1 + thickness * (ridge * 0.38f - 0.14f * cross / depth));
    }
    stroke->residue *= media_max(0, 1 - dab->step * 0.17f / (dab->radius + 1));
}

static void media_draw(MediaDab *dab) {
    if (MEDIA_TOOL == KNIFE) {
        media_knife(dab);
        return;
    }
    MediaStroke *stroke = dab->stroke;
    float flex = media_amount(1), split = media_amount(2);
    float pressure = dab->pressure, radius = dab->radius;
    float recovery = media_unit((dab->step + 0.5f) / (1 + radius * (0.1f + flex)));
    float lag = flex * radius * pressure * 0.26f;
    stroke->bend_x += (-dab->cosine * lag - stroke->bend_x) * recovery;
    stroke->bend_y += (-dab->sine * lag - stroke->bend_y) * recovery;
    float width = radius * (0.15f + 0.64f * pressure);
    float depth = width * 0.42f;
    float cosine = -dab->sine, sine = dab->cosine;
    if (MEDIA_TOOL == LETTERING || MEDIA_TOOL == DOUBLE_LOAD) {
        float direction = media_params[3] * media_radians;
        cosine = w_cosf(direction);
        sine = w_sinf(direction);
        width = radius * (0.61f + 0.25f * pressure);
        depth = radius * (0.10f + 0.12f * pressure);
    }
    if (MEDIA_TOOL == SUMI) {
        width = radius * (0.055f + 0.76f * pressure * pressure);
        depth = radius * (0.11f + 0.33f * pressure);
    }
    width = media_max(width, 0.5f);
    depth = media_max(depth, 0.44f);
    float depletion = MEDIA_TOOL == SUMI ? media_amount(3) : 0.12f;
    stroke->charge = media_max(0.12f, stroke->charge - depletion * dab->step * (0.025f + 0.035f * pressure) / (radius + 1));
    float flow = media_amount(0) * stroke->charge * (0.36f + 0.64f * pressure) / (1 + dab->speed * 0.15f);
    int count = MEDIA_TOOL == OIL ? media_params[5] : 32;
    if (MEDIA_TOOL == OIL && !dab->erase) {
        for (int strand = 0; strand < count; ++strand) {
            float lane = width * ((strand + 0.5f) * 2 / count - 1);
            uint32_t pickup = media_sample(dab, dab->cx + lane * cosine, dab->cy + lane * sine);
            uint32_t previous = stroke->strands[strand];
            if (!w_color_get_a(previous)) previous = dab->color;
            float mix = media_amount(3) * w_color_get_a(pickup) / 255;
            stroke->strands[strand] = media_mix(previous, pickup, mix * (stroke->started ? 0.19f : 1));
        }
    }
    for (int row = dab->top; row < dab->bottom; ++row) for (int col = dab->left; col < dab->right; ++col) {
        float px = col + 0.5f - dab->cx - stroke->bend_x;
        float py = row + 0.5f - dab->cy - stroke->bend_y;
        float across = px * cosine + py * sine, along = py * cosine - px * sine;
        if (media_abs(across) > width + 2 || media_abs(along) > depth + 2) continue;
        float position = media_unit(0.5f + 0.5f * across / width);
        int strand = (int)(position * (count - 0.001f));
        float hair = w_brush_paper_hash(strand, 23);
        float paper = w_brush_paper(col, row, 2);
        float contact;
        if (MEDIA_TOOL == SUMI) {
            float wick = media_amount(4) * paper * media_min(1.7f, radius * 0.22f) / (1 + dab->speed);
            contact = media_ellipse(across, along, width + wick, depth + wick);
        } else {
            float tip = depth * (1 + split * (hair - 0.5f));
            contact = media_unit(0.5f + media_min(width - media_abs(across), tip - media_abs(along)));
        }
        if (!contact) continue;
        float separation = split * (1.6f - 0.75f * stroke->charge);
        float amount = contact * flow * media_unit(1 - separation * (1.35f - 1.65f * hair - 0.22f * paper));
        uint32_t paint = dab->color;
        int index = row * dab->width + col;
        if (MEDIA_TOOL == OIL) {
            paint = media_mix(paint, stroke->strands[strand], 0.85f);
            float thickness = media_amount(4);
            float ridge = hair - w_brush_paper_hash(strand - 1, 23);
            media_paint_relief(dab, index, paint, amount * 0.69f, thickness * (22 + 45 * hair),
                               1 + thickness * (ridge * 0.47f - 0.15f * across / width));
        } else {
            if (MEDIA_TOOL == DOUBLE_LOAD) {
                uint32_t second = w_color_pack(media_params[4], media_params[5], media_params[6], 255);
                float mix = media_unit(0.5f + (position - 0.5f + 0.11f * (hair - 0.5f)) / (0.02f + media_amount(7)));
                paint = media_mix(paint, second, mix);
            }
            media_deposit(dab, index, paint, amount);
        }
    }
}
