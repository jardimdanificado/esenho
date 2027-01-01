#ifndef ESENHO_JS_BRUSH_H
#define ESENHO_JS_BRUSH_H

#include <jni.h>
#include "quadro_brush_context.h"

/* Unlike JNI modified UTF-8, these malloc-owned bytes preserve JS astral text. */
char *esenho_js_utf8(JNIEnv *env, jstring input);

#ifndef ESENHO_JS_BRUSH_LIMITS_DEFINED
#define ESENHO_JS_BRUSH_LIMITS_DEFINED
typedef struct {
    int32_t memory_limit_bytes; /* default 16 MiB */
    int32_t max_stack_bytes;    /* default 384 KiB */
    int32_t open_timeout_ms;    /* default 150 */
    int32_t segment_timeout_ms; /* default 50 */
    int32_t param_timeout_ms;   /* default 15 */
    int32_t pixel_budget;       /* default 2000000 */
    float min_spacing;          /* default 0.02 */
    float max_spacing;          /* default 1.0 */
    float min_step_px;          /* default 1.5 */
    int32_t max_source_bytes;   /* default 262144 */
} esenho_js_brush_limits_t;
#endif

esenho_js_brush_limits_t esenho_js_brush_default_limits(void);
void esenho_js_brush_set_limits(const esenho_js_brush_limits_t *limits);
void esenho_js_brush_get_limits(esenho_js_brush_limits_t *out);
void esenho_js_brush_reset_limits(void);

/* Trajectory VMs are independent of the brush currently drawing on the document.
 * A non-NULL handle can contain a compilation error; inspect error() first. */
void *esenho_js_trajectory_open(const char *source, const char *params, float spacing, uint32_t seed);
int esenho_js_trajectory_set_param(void *handle, const char *name, int value);
int esenho_js_trajectory_render(void *handle, w_brush_context_t *context);
const char *esenho_js_trajectory_error(void *handle);
void esenho_js_trajectory_close(void *handle);

#endif
