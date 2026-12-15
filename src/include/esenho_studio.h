#ifndef ESENHO_STUDIO_H
#define ESENHO_STUDIO_H

#include "quadro_media_brush.h"
#include "esenho_surface.h"
#include "esenho_pigment.h"

enum {
    STUDIO_RIGGER, STUDIO_FILBERT, STUDIO_NATURAL_FAN, STUDIO_WORN_FLAT,
    STUDIO_PINSTRIPING, STUDIO_RAKE_BRUSH, STUDIO_MOP_BRUSH, STUDIO_SPLATTER_BRUSH,
    STUDIO_SILVERPOINT, STUDIO_TECHNICAL_PEN, STUDIO_SEA_SPONGE, STUDIO_SCREEN_SQUEEGEE,
    STUDIO_OIL_STICK, STUDIO_PIGMENT_PUTTY
};

typedef struct {
    float tip_x[48], tip_y[48], ink[48];
    float heading_x, heading_y, velocity_x, velocity_y, compression;
    int bundles;
} StudioState;

static StudioState studio_states[8];

static float studio_grip(int column, int row, float pressure) {
    float grain = surface_grain(column, row);
    float contact = esenho_surface ? surface_contact(column, row) : 0.69f + 0.31f * grain;
    return media_unit(contact * (0.69f + 0.51f * pressure) + 0.19f * pressure);
}

static uint32_t studio_pickup(MediaDab *dab, int bundle, float px, float py, float amount) {
    if (dab->erase || amount <= 0) return dab->color;
    uint32_t *stored = &dab->stroke->strands[bundle];
    uint32_t base = *stored ? pigment_mix(*stored, dab->color, media_unit(dab->step / (dab->radius * 6 + 1))) : dab->color;
    uint32_t picked = media_sample(dab, px, py);
    float weight = amount * w_color_get_a(picked) / 255 * (0.25f + 0.75f * dab->pressure);
    *stored = pigment_mix(base, picked, weight);
    return *stored;
}

static uint32_t studio_tone(uint32_t paint, float light) {
    return w_color_pack(media_min(255, w_color_get_r(paint) * light),
                        media_min(255, w_color_get_g(paint) * light),
                        media_min(255, w_color_get_b(paint) * light), w_color_get_a(paint));
}

#include "esenho_bristles.h"
#include "esenho_materials.h"

static void media_draw(MediaDab *dab) {
    StudioState *state = &studio_states[media_copy];
    MediaStroke *stroke = dab->stroke;
    if (!stroke->started) {
        *state = (StudioState){.heading_x = dab->cosine, .heading_y = dab->sine};
    }
    float load = dab->erase ? 1 : media_amount(0) * stroke->charge;
    if (load <= 0) return;
#if STUDIO_BUNDLES
    studio_bristles(dab, state, load);
#else
    if (MEDIA_TOOL == STUDIO_SPLATTER_BRUSH) studio_splatter(dab, state, load);
    else studio_material(dab, state, load);
#endif
    float capacity = MEDIA_TOOL == STUDIO_MOP_BRUSH ? 135 : MEDIA_TOOL == STUDIO_SPLATTER_BRUSH ? 28 : 65;
    if (MEDIA_TOOL != STUDIO_SILVERPOINT && MEDIA_TOOL != STUDIO_TECHNICAL_PEN && !dab->erase) {
        float spent = dab->step * (0.25f + dab->pressure) * (0.7f + surface_absorption());
        stroke->charge = media_max(0, stroke->charge - spent / (capacity * (2 + dab->radius)));
    }
}
#endif
