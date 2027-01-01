#ifndef ESENHO_STROKE_RECORDER_H
#define ESENHO_STROKE_RECORDER_H

#include <stddef.h>
#include <stdint.h>

/* One switch removes live recording. No UI or document format integration. */
#ifndef ESENHO_STROKE_RECORDING
#define ESENHO_STROKE_RECORDING 1
#endif
#define ESENHO_STROKE_MAX_PARAMS 32

enum {
    ESENHO_STROKE_UNAUDITED_KERNEL = 1,
    ESENHO_STROKE_SELECTION = 2,
    ESENHO_STROKE_PARAM_OVERFLOW = 4,
    ESENHO_STROKE_CLIPPING = 8,
    ESENHO_STROKE_CONTEXT_CHANGED = 16
};

typedef struct {
    float size, spacing, opacity, flow, gamma;
    int pressure_min, pressure_max, pressure_curve, symmetry, speed_mode;
    int params[ESENHO_STROKE_MAX_PARAMS], param_count;
} esenho_stroke_host_t;

typedef struct {
    int phase, color, eraser, pressure, tilt_x, tilt_y;
    /* Preserve both coordinates: legacy dab and segment ABIs order them differently. */
    float x0, y0, x1, y1;
    int64_t event_ns, render_ns;
    void *core; /* Full effective core snapshot, after curve modulation. */
    esenho_stroke_host_t host;
} esenho_stroke_sample_t;

typedef struct {
    char brush_id[128], tool_id[192];
    int layer, width, height, surface, alpha_lock, clipping;
    uint32_t seed, plugin_seed, limitations;
    /* plugin_seed is valid only for the audited coordinate-seeded particle_spray. */
    esenho_stroke_sample_t *samples;
    size_t sample_count;
} esenho_stroke_object_t;

void esenho_stroke_recording_enable(int enabled);
void esenho_stroke_recording_clear(void);
void esenho_stroke_recording_identity(const char *tool_id);
size_t esenho_stroke_recording_count(void);
size_t esenho_stroke_recording_bytes(void);
int esenho_stroke_recording_overflowed(void);
const esenho_stroke_object_t *esenho_stroke_recording_get(size_t index);
/* Destructive headless API. Caller supplies a fresh, correctly sized target
 * and replays preceding objects in order. -1 keeps the recorded layer index.
 * Returns 0 before rendering for unaudited kernels/unsupported contexts. */
int esenho_stroke_recording_replay(size_t index, int target_layer);

#endif
