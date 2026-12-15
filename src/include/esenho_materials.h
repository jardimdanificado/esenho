#ifndef ESENHO_MATERIALS_H
#define ESENHO_MATERIALS_H

static void studio_splatter(MediaDab *dab, StudioState *state, float load) {
    float viscosity = media_amount(1), spread = media_amount(2), force = media_amount(3);
    float speed = dab->speed / (0.65f + dab->speed);
    float velocity_x = speed * dab->cosine, velocity_y = speed * dab->sine;
    float change_x = velocity_x - state->velocity_x, change_y = velocity_y - state->velocity_y;
    state->velocity_x = velocity_x;
    state->velocity_y = velocity_y;
    float impulse = media_unit(force * (0.32f + speed + 1.9f * __builtin_sqrtf(change_x * change_x + change_y * change_y)));
    int drops = 1 + (int)((7 + 39 * impulse) * load * (1 - 0.67f * viscosity) * dab->pressure);
    for (int drop = 0; drop < drops; ++drop) {
        float angle = media_noise(dab->stroke) * 6.2831853f;
        float reach = drop ? dab->radius * spread * media_noise(dab->stroke) * (0.47f + 0.34f * impulse) : 0;
        float px = dab->cx + reach * (w_cosf(angle) + 0.23f * velocity_x);
        float py = dab->cy + reach * (w_sinf(angle) + 0.23f * velocity_y);
        float size = media_noise(dab->stroke);
        float radius = 0.49f + dab->radius * (0.025f + 0.16f * viscosity) * size * size;
        float tail = drop ? radius * impulse * (1 - viscosity) : 0;
        studio_filament(dab, px, py, px + tail * dab->cosine, py + tail * dab->sine,
                        radius, dab->color, load * (0.48f + 0.52f * size));
    }
}

static float studio_sponge(float horizontal, float vertical, float compression) {
    float coarse = w_brush_paper(horizontal * 18, vertical * 18, 3.6f);
    float fine = w_brush_paper(horizontal * 39 + 13, vertical * 39 + 6, 2.9f);
    float pores = 0.64f * coarse + 0.36f * fine;
    return media_unit((pores - 0.26f - media_amount(1) * 0.57f + compression * 0.23f) * 9);
}

static void studio_displace(MediaDab *dab, float compression, float width, float depth) {
    if (!media_relief || dab->erase || !dab->step || compression <= 0) return;
    int shift_x = (int)(dab->dx + (dab->dx >= 0 ? 0.5f : -0.5f));
    int shift_y = (int)(dab->dy + (dab->dy >= 0 ? 0.5f : -0.5f));
    if (!shift_x && !shift_y) return;
    int direction_x = shift_x > 0 ? -1 : 1, direction_y = shift_y > 0 ? -1 : 1;
    int first_x = shift_x > 0 ? dab->right - 1 : dab->left;
    int first_y = shift_y > 0 ? dab->bottom - 1 : dab->top;
    float drag = compression * media_coverage * w_color_get_a(dab->color) / 255;
    for (int row = first_y; row >= dab->top && row < dab->bottom; row += direction_y) {
        int from_y = row - shift_y;
        if (from_y < dab->top || from_y >= dab->bottom) continue;
        for (int column = first_x; column >= dab->left && column < dab->right; column += direction_x) {
            int from_x = column - shift_x;
            if (from_x < dab->left || from_x >= dab->right) continue;
            int from = from_y * dab->width + from_x, to = row * dab->width + column;
            if (!media_relief[from] || !w_color_get_a(dab->pixels[from])) continue;
            float horizontal = (column + 0.5f - dab->cx) / width, vertical = (row + 0.5f - dab->cy) / depth;
            float transfer = drag * media_unit(1 - horizontal * horizontal - vertical * vertical);
            if (!transfer) continue;
            int old = w_color_get_a(dab->pixels[to]) ? media_relief[to] : 0;
            int moved = media_min(255 - old, media_relief[from] * transfer);
            if (!moved) continue;
            dab->pixels[to] = w_brush_blend_over(dab->pixels[from], dab->pixels[to], (uint32_t)(255 * transfer));
            media_relief[from] -= moved;
            media_relief[to] = old + moved;
        }
    }
}

static void studio_paste(MediaDab *dab, int index, float side, float along, float amount,
                         float tooth, uint32_t paint, float compression) {
    float thickness = media_amount(2), softness = media_amount(1);
    float edge = media_unit((side * side + along * along - 0.54f) * 2.7f);
    float light = 1;
    if (media_relief) {
        float old = w_color_get_a(dab->pixels[index]) ? media_relief[index] : 0;
        float weight = amount * media_coverage * w_color_get_a(dab->color) / 255;
        float added = thickness * (MEDIA_TOOL == STUDIO_PIGMENT_PUTTY ? 78 : 39);
        float pressed = old * compression * softness * (1 - edge) * 0.38f;
        float delta = added * (0.38f + tooth * 0.4f + edge) - pressed;
        float level = dab->erase ? old * (1 - weight) : old + delta * weight;
        media_relief[index] = (uint8_t)(media_unit(level / 255) * 255 + 0.5f);
        light += thickness * (media_relief[index] - old) * 0.002f;
    }
    light += thickness * (0.35f * (tooth - 0.5f) - side * (0.16f + edge * 0.28f) - along * 0.14f);
    media_deposit(dab, index, studio_tone(paint, media_max(0.5f, light)), amount);
}

static void studio_material(MediaDab *dab, StudioState *state, float load) {
    float pressure = dab->pressure, radius = dab->radius;
    float speed = dab->speed / (0.65f + dab->speed);
    float absorb = surface_absorption();
    float target = pressure * media_amount(MEDIA_TOOL == STUDIO_SEA_SPONGE ? 2 : 1);
    state->compression += (target - state->compression) * (dab->stroke->started ? 0.28f : 1);
    float compression = state->compression;
    float angle = MEDIA_TOOL == STUDIO_SCREEN_SQUEEGEE ? media_params[4] * media_radians : 0;
    if (MEDIA_TOOL == STUDIO_SEA_SPONGE || MEDIA_TOOL == STUDIO_OIL_STICK || MEDIA_TOOL == STUDIO_PIGMENT_PUTTY)
        angle = (media_tilt_x - media_tilt_y) * media_radians * 0.65f;
    float cosine = w_cosf(angle), sine = w_sinf(angle);
    float width = radius, depth = radius;
    if (MEDIA_TOOL == STUDIO_TECHNICAL_PEN) {
        width = depth = radius * (0.59f + media_amount(1) * (0.07f + media_amount(2) * absorb * (1 - speed)));
    } else if (MEDIA_TOOL == STUDIO_SILVERPOINT) {
        width = depth = radius * (0.17f + 0.26f * pressure);
    } else if (MEDIA_TOOL == STUDIO_SCREEN_SQUEEGEE) {
        width = radius * 0.94f;
        depth = radius * (0.08f + 0.19f * pressure);
    } else {
        width = radius * (0.61f + 0.36f * compression);
        depth = radius * (0.45f + 0.44f * compression);
    }
    width = media_max(width, 0.58f);
    depth = media_max(depth, 0.58f);
    if (MEDIA_TOOL == STUDIO_PIGMENT_PUTTY) studio_displace(dab, compression, width, depth);
    uint32_t pigment[16];
    for (int lane = 0; lane < 16; ++lane) {
        float offset = (lane - 7.5f) * width / 8;
        float px = dab->cx + offset * cosine + dab->cosine * depth * 0.81f;
        float py = dab->cy + offset * sine + dab->sine * depth * 0.81f;
        pigment[lane] = MEDIA_TOOL == STUDIO_SILVERPOINT ? pigment_mix(dab->color, 0xff8d8986, media_amount(3))
                        : studio_pickup(dab, lane, px, py, media_amount(3) * (1 - speed * 0.36f));
    }
    for (int row = dab->top; row < dab->bottom; ++row) for (int column = dab->left; column < dab->right; ++column) {
        float px = column + 0.5f - dab->cx, py = row + 0.5f - dab->cy;
        float side = (px * cosine + py * sine) / width, along = (py * cosine - px * sine) / depth;
        float distance = side * side + along * along;
        float outline = 1;
        if (MEDIA_TOOL == STUDIO_SEA_SPONGE) outline = 0.74f + 0.4f * w_brush_paper(side * 5, along * 5, 2);
        if (MEDIA_TOOL == STUDIO_OIL_STICK) distance = 0.58f * distance + 0.42f * (side * side * side * side + along * along * along * along);
        if (MEDIA_TOOL == STUDIO_PIGMENT_PUTTY) outline += 0.14f * (w_brush_paper(side * 8, along * 8, 3) - 0.5f);
        float contact = MEDIA_TOOL == STUDIO_SCREEN_SQUEEGEE
            ? media_unit(0.5f + media_min((1 - media_abs(side)) * width, (1 - media_abs(along)) * depth))
            : media_unit(0.5f + (outline - distance) * media_min(width, depth) * 0.5f);
        if (!contact) continue;
        int index = row * dab->width + column;
        int lane = (int)(media_unit(0.5f + 0.5f * side) * 15.999f);
        uint32_t paint = pigment[lane];
        float grip = studio_grip(column, row, pressure);
        float grain = surface_grain(column, row);
        float amount = contact * load * (0.16f + pressure * 0.84f);
        switch (MEDIA_TOOL) {
            case STUDIO_SILVERPOINT: {
                float polished = w_color_get_a(dab->pixels[index]) / 255.0f * media_amount(2);
                float abrasion = media_unit((grip + grain * 0.45f + media_amount(1) - 1.17f) * 2);
                amount *= (0.06f + 0.31f * abrasion) * (1 - polished * 0.87f) * (1 - 0.3f * speed);
                break;
            }
            case STUDIO_TECHNICAL_PEN: {
                float supply = (0.76f + media_amount(1) * 0.24f) / (1 + speed * (1 - media_amount(1)));
                float feather = media_amount(2) * absorb * (1 - speed) * (grain - 0.5f);
                amount = load * supply * (0.78f + 0.22f * pressure) * media_unit(contact + feather) * (0.43f + 0.57f * grip);
                break;
            }
            case STUDIO_SEA_SPONGE: {
                float pores = studio_sponge(side, along, compression);
                amount *= (0.025f + pores) * grip * (1 - speed * 0.32f);
                break;
            }
            case STUDIO_SCREEN_SQUEEGEE: {
                int pitch = media_params[1];
                float thread = column % pitch == 0 || row % pitch == 0 ? 0.14f + 0.38f * pressure : 1;
                float filament = w_brush_paper(side * width, dab->stroke->distance * 0.11f, 1.5f);
                float release = media_amount(2) * (0.46f + speed) * (1 - filament);
                amount *= thread * grip * media_unit(1 - release);
                break;
            }
            default: {
                float tooth = grip * (0.53f + 0.47f * grain);
                if (MEDIA_TOOL == STUDIO_OIL_STICK) amount *= media_unit(1.58f * tooth + compression - 0.89f);
                else amount *= (0.21f + 0.18f * tooth) * (1 - speed * 0.29f);
                studio_paste(dab, index, side, along, amount, tooth, paint, compression);
                continue;
            }
        }
        media_deposit(dab, index, paint, amount);
    }
}
#endif
