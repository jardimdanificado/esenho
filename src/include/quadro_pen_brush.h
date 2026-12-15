#include "quadro_media_brush.h"

static void media_draw(MediaDab *dab) {
    MediaStroke *stroke = dab->stroke;
    float pressure = dab->pressure, flow = media_amount(0), texture = media_amount(2);
    float dwell = 1 / (1 + 1.8f * dab->speed);
    float pool = media_amount(3) * dwell;
    float major = dab->radius, minor = major, cosine = dab->cosine, sine = dab->sine;
    float density, bleed = 0;
    if (MEDIA_TOOL == BALLPOINT) {
        major *= 0.36f + 0.35f * pressure;
        minor = major;
        float roll = w_brush_paper(stroke->distance, 32, 2.8f);
        float skip = media_amount(1) * (1 - pressure * 0.83f) * (1.3f - roll);
        density = flow * ((0.13f + 0.51f * pressure) * media_unit(1 - 1.7f * skip) + pool * 0.28f);
    } else if (MEDIA_TOOL == ROLLERBALL) {
        major *= 0.61f + 0.17f * pressure;
        minor = major;
        bleed = media_amount(1) * w_sqrtf(dwell) * media_min(1.65f, dab->radius * 0.3f);
        density = flow * (0.23f + 0.21f * pressure + pool * 0.45f);
    } else {
        float spread = pressure * media_amount(1);
        major *= 0.32f + 0.65f * spread;
        minor *= 0.17f + 0.12f * pressure;
        float radians = media_params[4] * media_radians;
        cosine = w_cosf(radians);
        sine = w_sinf(radians);
        bleed = texture * dwell * media_min(1.8f, dab->radius * 0.17f);
        stroke->charge += (1 - stroke->charge) * dwell * 0.14f;
        stroke->charge = media_max(0.35f, stroke->charge - dab->step * spread * (1 - dwell) * 0.009f);
        density = flow * stroke->charge * (0.39f + 0.28f * pressure + 0.48f * pool);
    }
    major = media_max(major, 0.46f);
    minor = media_max(minor, 0.35f);
    for (int row = dab->top; row < dab->bottom; ++row) for (int col = dab->left; col < dab->right; ++col) {
        float px = col + 0.5f - dab->cx, py = row + 0.5f - dab->cy;
        float along = px * cosine + py * sine, across = py * cosine - px * sine;
        if (media_abs(along) > major + bleed + 1 || media_abs(across) > minor + bleed + 1) continue;
        float grain = w_brush_paper(col, row, 1.8f);
        float fringe = bleed * grain;
        float amount = media_ellipse(along, across, major + fringe, minor + fringe) * density;
        if (MEDIA_TOOL == BALLPOINT) {
            float lane = across / major;
            float groove = w_brush_paper(lane * 9, stroke->distance * 0.026f, 1.1f);
            amount *= media_unit(1 + texture * (groove + grain - 1.47f) + 0.25f * lane * lane);
        } else if (MEDIA_TOOL == ROLLERBALL) {
            amount *= 1 - texture * (1 - grain);
        }
        media_deposit(dab, row * dab->width + col, dab->color, amount);
    }
}
