/* Empty plugin registry used when ESENHO_BUILTIN_PLUGINS=OFF ("bare" build). */
#include "esenho_plugins_registry.h"

int native_get_brush_count(void) { return 0; }
const native_brush_t *native_get_brush(int idx) { (void)idx; return NULL; }
const native_brush_t *native_find_brush(const char *id) { (void)id; return NULL; }
const native_brush_t *native_find_trajectory_brush(const char *id) { (void)id; return NULL; }

int native_get_filter_count(void) { return 0; }
const native_filter_t *native_get_filter(int idx) { (void)idx; return NULL; }
const native_filter_t *native_find_filter(const char *id) { (void)id; return NULL; }

/* Referenced by src/quadro.c when ESENHO_EXTERNAL_PARAMETRIC is defined. */
void brush_parametric_render_segment(w_brush_context_t *ctx) { (void)ctx; }
