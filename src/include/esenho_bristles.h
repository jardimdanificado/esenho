#ifndef ESENHO_BRISTLES_H
#define ESENHO_BRISTLES_H

static void studio_filament(MediaDab *dab, float start_x, float start_y, float end_x, float end_y,
                            float width, uint32_t paint, float amount) {
    float travel_x = end_x - start_x, travel_y = end_y - start_y;
    float inverse = 1 / (travel_x * travel_x + travel_y * travel_y + 0.00001f);
    int left = media_max(dab->left, media_min(start_x, end_x) - width - 1);
    int right = media_min(dab->right, media_max(start_x, end_x) + width + 2);
    int top = media_max(dab->top, media_min(start_y, end_y) - width - 1);
    int bottom = media_min(dab->bottom, media_max(start_y, end_y) + width + 2);
    for (int row = top; row < bottom; ++row) for (int column = left; column < right; ++column) {
        float offset_x = column + 0.5f - start_x, offset_y = row + 0.5f - start_y;
        float phase = media_unit((offset_x * travel_x + offset_y * travel_y) * inverse);
        offset_x -= phase * travel_x;
        offset_y -= phase * travel_y;
        float edge = media_unit(width + 0.5f - __builtin_sqrtf(offset_x * offset_x + offset_y * offset_y));
        if (edge <= 0) continue;
        float grip = studio_grip(column, row, dab->pressure);
        float coverage = media_unit(grip * 1.5f - (1 - amount) * 0.48f);
        media_deposit(dab, row * dab->width + column, paint, edge * amount * coverage);
    }
}

#if STUDIO_BUNDLES
static void studio_bristles(MediaDab *dab, StudioState *state, float load) {
    int bundles = media_params[4];
    float flex = media_amount(1), spread = media_amount(2), cohesion = media_amount(3);
    float pressure = dab->pressure, radius = dab->radius;
    float response = dab->step / (dab->step + radius * (0.08f + 0.65f * flex));
    if (dab->step > 0 && dab->stroke->distance == dab->step) response = 1;
    float turn = w_atan2f(state->heading_x * dab->sine - state->heading_y * dab->cosine,
                          state->heading_x * dab->cosine + state->heading_y * dab->sine) * response;
    float heading = w_atan2f(state->heading_y, state->heading_x) + turn;
    float tangent_x = state->heading_x = w_cosf(heading), tangent_y = state->heading_y = w_sinf(heading);
    float tilt = (media_tilt_y * tangent_x - media_tilt_x * tangent_y) / 100;
    float opening = 0.12f + spread * (0.19f + 0.59f * pressure);
    float lag = flex * (0.11f + 0.22f * pressure);
    float thickness = 1.5f, depth = 0;
    switch (MEDIA_TOOL) {
        case STUDIO_RIGGER: opening *= 0.41f; lag *= 1.8f; thickness = 2.2f; break;
        case STUDIO_PINSTRIPING: opening *= 0.50f; lag *= 2.1f; thickness = 2.4f; break;
        case STUDIO_FILBERT: depth = 0.38f; thickness = 2.6f; break;
        case STUDIO_NATURAL_FAN: opening = 0.32f + 0.62f * spread * pressure; thickness = 0.76f; depth = 0.32f; break;
        case STUDIO_WORN_FLAT: opening = 0.44f + 0.43f * spread * pressure; thickness = 1.18f; break;
        case STUDIO_RAKE_BRUSH: opening = 0.42f + 0.47f * spread * pressure; thickness = 0.38f; break;
        case STUDIO_MOP_BRUSH: depth = 0.47f; thickness = 3.7f; break;
    }
    float speed = dab->speed / (1 + dab->speed);
    float wet = load * cohesion * (1 - 0.37f * pressure);
    float strain = dab->step / (1 + radius);
    float previous_x[48], previous_y[48];
    uint32_t paint[48];
    for (int bundle = 0; bundle < bundles; ++bundle) {
        float lane = 2.0f * (bundle + 0.5f) / bundles - 1;
        float uneven = surface_grain(bundle, 163) - 0.5f;
        float group = (2.0f * ((bundle / 3) * 3 + 1.5f) / bundles - 1);
        float across = (lane + (group - lane) * wet + uneven * 0.55f / bundles) * opening;
        float along = depth * (0.6f - lane * lane) - lag * (0.85f + uneven * 0.33f);
        if (MEDIA_TOOL == STUDIO_WORN_FLAT) along += 0.39f * uneven;
        if (MEDIA_TOOL == STUDIO_PINSTRIPING) along += 0.25f * lane;
        if (MEDIA_TOOL == STUDIO_MOP_BRUSH) along += uneven * 0.33f;
        across += tilt * (0.09f + flex * 0.12f);
        float target_x = dab->cx + radius * (tangent_x * along - tangent_y * across);
        float target_y = dab->cy + radius * (tangent_y * along + tangent_x * across);
        if (state->bundles != bundles) {
            state->tip_x[bundle] = target_x;
            state->tip_y[bundle] = target_y;
            state->ink[bundle] = 0.85f + uneven * 0.29f;
            if (MEDIA_TOOL == STUDIO_WORN_FLAT) state->ink[bundle] *= media_unit(0.57f + 1.75f * uneven);
        }
        previous_x[bundle] = state->tip_x[bundle];
        previous_y[bundle] = state->tip_y[bundle];
        float spring = media_unit(0.27f + strain + (1 - flex) * 0.48f + uneven * 0.13f);
        state->tip_x[bundle] += (target_x - previous_x[bundle]) * spring;
        state->tip_y[bundle] += (target_y - previous_y[bundle]) * spring;
        paint[bundle] = studio_pickup(dab, bundle, target_x + dab->cosine * radius * 0.13f,
                                     target_y + dab->sine * radius * 0.13f, media_amount(5));
    }
    state->bundles = bundles;
    for (int bundle = 0; bundle < bundles; ++bundle) {
        float lane = 2.0f * (bundle + 0.5f) / bundles - 1;
        float shape = 1;
        if (MEDIA_TOOL == STUDIO_FILBERT) shape = __builtin_sqrtf(1 - lane * lane);
        if (MEDIA_TOOL == STUDIO_MOP_BRUSH) shape = 1 - 0.86f * lane * lane;
        if (MEDIA_TOOL == STUDIO_PINSTRIPING) shape = 0.85f + 0.31f * lane;
        float width = media_max(0.44f, radius * opening * thickness * shape / bundles);
        float flow = load * state->ink[bundle] * shape * (0.28f + 0.72f * pressure) * (1 - speed * 0.32f);
        if (MEDIA_TOOL == STUDIO_FILBERT) flow *= 1.45f;
        if (MEDIA_TOOL == STUDIO_MOP_BRUSH) flow *= 0.37f;
        if (MEDIA_TOOL == STUDIO_RIGGER || MEDIA_TOOL == STUDIO_PINSTRIPING) flow *= 0.74f;
        studio_filament(dab, previous_x[bundle], previous_y[bundle], state->tip_x[bundle], state->tip_y[bundle],
                        width, paint[bundle], media_unit(flow));
        float drain = strain * (0.011f + 0.026f * surface_grain(bundle, 39)) * pressure;
        state->ink[bundle] += strain * wet * (load - state->ink[bundle]) * 0.25f - drain * state->ink[bundle];
    }
}
#endif
#endif
