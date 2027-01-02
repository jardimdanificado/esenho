#ifndef ESENHO_STROKE_RECORDER_H
#define ESENHO_STROKE_RECORDER_H

#include <stddef.h>
#include <stdint.h>

/* Build-time switch; document/workspace toggle is available at runtime. */
#ifndef ESENHO_STROKE_RECORDING
#define ESENHO_STROKE_RECORDING 1
#endif
#define ESENHO_STROKE_MAX_PARAMS 32

enum {
    ESENHO_STROKE_UNAUDITED_KERNEL = 1,
    ESENHO_STROKE_SELECTION = 2,
    ESENHO_STROKE_PARAM_OVERFLOW = 4,
    ESENHO_STROKE_CLIPPING = 8,
    ESENHO_STROKE_CONTEXT_CHANGED = 16,
    ESENHO_STROKE_ASSET_NOT_PORTABLE = 32,
    ESENHO_STROKE_FLATTENED = 64,
    ESENHO_STROKE_RASTER_CHANGE = 128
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
    int color;
    /* Read-only v2 migration data, discarded when converted to sample geometry. */
    char legacy_id[64];
    char *legacy_json;
    /* Editable object data belongs to this ordered log entry, including ink. */
    char object_id[64];
    char *object_json;
    int hidden, prepared; /* Prepared native paints replay through isolated kernels. */
    int operation; /* 0 sampled stroke, 2 solid area, 3 lens filter. */
    int even_odd, filter_p1, filter_p2;
    char filter_id[128];
    float *region_xy;
    uint32_t *region_ends;
    size_t region_points, region_contours;
    float bounds[4];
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

/* Isolated export, output is straight RGBA; prefix -1 renders all operations. */
int esenho_stroke_export_count(void);
int esenho_stroke_export_frame(int percent,int prefix,uint32_t *output,size_t pixels);

/* Portable per-layer payload. Caller owns returned allocation. Import is atomic
 * for the log; bitmap cache is supplied separately by project IO/history. */
uint8_t *esenho_stroke_layer_export(int layer, size_t *size);
int esenho_stroke_layer_import(int layer, const uint8_t *data, size_t size);
/* Import-only fallback for retired geometry that did not store a color. */
void esenho_stroke_migration_defaults(int color);
int esenho_stroke_edit(size_t index, int remove, float dx, float dy);
enum { ESENHO_EDIT_MOVE, ESENHO_EDIT_DELETE, ESENHO_EDIT_RECOLOR, ESENHO_EDIT_SCALE,
       ESENHO_EDIT_ORDER, ESENHO_EDIT_DUPLICATE, ESENHO_EDIT_PARAMS, ESENHO_EDIT_NODE };
/* Returns selected global index, -2 after deletion, or -1 on refusal.
 * a/b: move x/y, scale factor/unused, order direction/unused (-1 earlier,
 * +1 later), or size/opacity multipliers. Recolor uses native RGBA color. */
int esenho_stroke_edit_object(size_t index, int action, float a, float b, int color);
/* Replace a v2 legacy slot, or append when replace_index == -1.
 * Optional monotonic sample times in milliseconds preserve source dynamics. */
int esenho_stroke_path_add(int layer, const float *path, size_t count, int replace_index, const float *times_ms, int color);
int esenho_stroke_path_set(size_t index, const float *path, size_t count);
int esenho_stroke_paint_set(size_t index, const float *points, size_t count,
    const int *changes, size_t change_count, int color, uint32_t seed, int surface, int eraser);
int esenho_stroke_object_visible_set(size_t index, int visible);
int esenho_stroke_object_metadata_set(size_t index, const char *id, const char *json);
int esenho_stroke_region_set(size_t index, const float *xy, size_t points,
    const uint32_t *ends, size_t contours, int even_odd, int operation,
    int color, const char *filter_id, int p1, int p2);
void esenho_stroke_flatten(void);
void esenho_stroke_layer_select(int layer);
void esenho_stroke_layer_prepare(int layer);
void esenho_stroke_layer_forget(int layer);
int esenho_stroke_recording_enabled(void);

#endif
