#ifndef ESENHO_JS_BRUSH_H
#define ESENHO_JS_BRUSH_H

#include <jni.h>
#include "quadro_brush_context.h"

/* Unlike JNI modified UTF-8, these malloc-owned bytes preserve JS astral text. */
char *esenho_js_utf8(JNIEnv *env, jstring input);

/* Guide VMs are independent of the brush currently drawing on the document.
 * A non-NULL handle can contain a compilation error; inspect error() first. */
void *esenho_js_guide_open(const char *source, const char *params, float spacing, uint32_t seed);
int esenho_js_guide_set_param(void *handle, const char *name, int value);
int esenho_js_guide_render(void *handle, w_brush_context_t *context);
const char *esenho_js_guide_error(void *handle);
void esenho_js_guide_close(void *handle);

#endif
