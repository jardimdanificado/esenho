#include "quadro_media_brush.h"

static void media_pickup(MediaDab *dab, float radius, float pickup, float decay) {
    MediaStroke *stroke = dab->stroke;
    uint32_t red = 0, green = 0, blue = 0, weight = 0;
    for (int sample_y = -2; sample_y <= 2; ++sample_y) for (int sample_x = -2; sample_x <= 2; ++sample_x) {
        uint32_t sample = media_sample(dab, dab->cx + sample_x * radius * 0.3f, dab->cy + sample_y * radius * 0.3f);
        uint32_t alpha = w_color_get_a(sample);
        red += w_color_get_r(sample) * alpha;
        green += w_color_get_g(sample) * alpha;
        blue += w_color_get_b(sample) * alpha;
        weight += alpha;
    }
    float fill = weight / (25.0f * 255);
    float change = media_unit(pickup * (dab->step + 0.5f) / (1 + radius) * 2);
    stroke->residue *= media_max(0, 1 - decay * dab->step / (1 + radius));
    if (weight) {
        uint32_t pigment = w_color_pack(red / weight, green / weight, blue / weight, 255);
        if (!stroke->started) change = pickup;
        stroke->pigment = stroke->residue > 0.001f ? media_mix(stroke->pigment, pigment, change * fill) : pigment;
        stroke->residue += (1 - stroke->residue) * change * fill;
    }
}

static void media_draw(MediaDab *dab) {
    MediaStroke *stroke = dab->stroke;
    float pressure = dab->pressure, radius = dab->radius;
    float tilt = media_unit(w_sqrtf(media_tilt_x * media_tilt_x + media_tilt_y * media_tilt_y) / 75);
    float direction = tilt > 0.02f ? w_atan2f(media_tilt_y, media_tilt_x) : 0;
    float major = radius * (0.5f + 0.5f * pressure), minor = major;
    float load = media_amount(0), texture = media_amount(1), wear = media_amount(2);
    float speed = 1 / (1 + 0.27f * dab->speed);
    float abrasion = media_unit(stroke->distance * pressure * wear / (radius * 22 + 1));
    float softness = 0;
    if (MEDIA_TOOL == GRAPHITE || MEDIA_TOOL == SIDE_LEAD) {
        softness = (media_params[0] + 4) / 12.0f;
        float angle = MEDIA_TOOL == SIDE_LEAD ? 0.68f + 0.32f * tilt : tilt;
        major = radius * (0.22f + 0.13f * pressure + 0.11f * softness + 0.20f * abrasion);
        minor = major * (1 - angle * 0.5f);
        major += (radius - major) * angle;
        if (tilt <= 0.02f) direction = media_params[3] * media_radians;
        load = (0.10f + softness * 0.29f) * (1 - 0.48f * angle);
    } else if (MEDIA_TOOL == WAX) {
        direction = media_params[3] * media_radians;
        major = radius * (0.54f + 0.36f * abrasion + 0.10f * pressure);
        minor = radius * (0.52f - 0.25f * abrasion + 0.18f * pressure);
        if (!dab->erase) media_pickup(dab, minor, media_amount(4), 0.28f);
    } else if (MEDIA_TOOL == PASTEL) {
        major = radius * (0.77f + 0.23f * pressure);
        minor = major * (0.37f + 0.21f * pressure);
        direction = media_params[3] * media_radians;
        if (!dab->erase) media_pickup(dab, minor, wear, 0.5f);
    } else if (MEDIA_TOOL == STUMP && !dab->erase) {
        media_pickup(dab, radius, texture, 0.08f + 0.9f * (1 - wear));
    }
    major = media_max(major, 0.48f);
    minor = media_max(minor, 0.38f);
    float cosine = w_cosf(direction), sine = w_sinf(direction);
    for (int row = dab->top; row < dab->bottom; ++row) for (int col = dab->left; col < dab->right; ++col) {
        float px = col + 0.5f - dab->cx, py = row + 0.5f - dab->cy;
        float along = px * cosine + py * sine, across = py * cosine - px * sine;
        if (media_abs(along) > major + 1 || media_abs(across) > minor + 1) continue;
        float contact = media_ellipse(along, across, major, minor);
        if (contact <= 0) continue;
        float paper = w_brush_paper(col, row, 2.15f);
        int index = row * dab->width + col;
        float amount = load * contact * pressure * speed;
        uint32_t paint = dab->color;
        if (MEDIA_TOOL == KNEADED || MEDIA_TOOL == STUMP) {
            float rolloff = media_unit(1 - (px * px + py * py) / (major * major + 0.3f));
            amount *= (0.12f + 0.88f * rolloff) * (0.5f + 0.5f * paper);
            if (MEDIA_TOOL == KNEADED || dab->erase) {
                amount *= (0.25f + 0.75f * (1 - texture + texture * paper)) * (0.12f + 0.38f * wear);
                dab->pixels[index] = w_brush_erase(dab->pixels[index], paint, (uint32_t)(amount * 255 + 0.5f));
            } else {
                uint32_t under = dab->pixels[index];
                float lift = amount * texture * (1 - stroke->residue) * 0.24f;
                uint32_t lifted = w_brush_erase(under, paint, (uint32_t)(lift * (255 - w_color_get_a(under))));
                paint = (stroke->pigment & 0xffffffu) | (paint & 0xff000000u);
                dab->pixels[index] = w_brush_blend_over(paint, lifted, (uint32_t)(amount * stroke->residue * 158));
            }
            continue;
        }
        if (MEDIA_TOOL == WAX || MEDIA_TOOL == PASTEL) {
            float powder = MEDIA_TOOL == PASTEL ? w_brush_paper(col, row, 3.6f) : paper;
            float tooth = media_unit(2.6f * (powder + pressure * 0.26f - 0.64f * texture));
            float mix = MEDIA_TOOL == WAX ? media_amount(4) : wear;
            paint = media_mix(paint, stroke->pigment, mix * stroke->residue);
            amount *= tooth * (MEDIA_TOOL == PASTEL ? 0.32f : 0.52f);
            if (MEDIA_TOOL == WAX) amount *= 1 - 0.64f * abrasion * media_unit(0.5f - across / minor);
        } else {
            float valley = media_unit(1.9f * (paper + 0.32f * pressure + 0.16f * softness - 0.69f));
            float drag = w_brush_paper(along * 0.45f + stroke->distance * 0.024f, across * 0.7f, 1.4f);
            amount *= (1 - texture + texture * valley) * (0.74f + 0.36f * drag);
        }
        media_deposit(dab, index, paint, amount);
    }
}
