/* Private implementation, included only by esenho_jni.c. */
typedef struct stroke_param_state {
    const native_brush_t *brush;
    int count, values[ESENHO_STROKE_MAX_PARAMS];
    struct stroke_param_state *next;
} stroke_param_state_t;

static stroke_param_state_t *stroke_params;
static esenho_stroke_object_t *stroke_objects, stroke_pending;
static size_t stroke_count, stroke_bytes;
static const size_t stroke_budget = 16u * 1024u * 1024u;
static int stroke_enabled = ESENHO_STROKE_RECORDING, stroke_overflow, stroke_replaying;
static esenho_stroke_sample_t *stroke_current_sample;
static const esenho_stroke_sample_t *stroke_replay_sample;
static char stroke_tool_id[192];
static void stroke_layers_clear(void);
static void stroke_layer_begin(int layer);
static void stroke_layer_end(int layer, uint32_t flags);
static void stroke_layers_sync(void);

static int64_t stroke_now(void) {
    struct timespec now;
    clock_gettime(CLOCK_MONOTONIC, &now);
    return (int64_t)now.tv_sec * 1000000000LL + now.tv_nsec;
}

static int64_t stroke_clock_ns(void) {
    if (stroke_replay_sample) return stroke_replay_sample->render_ns;
    int64_t ns = stroke_now();
    if (stroke_current_sample) stroke_current_sample->render_ns = ns;
    return ns;
}

/* The bridge owns procedural parameter writes. Defaults come from the same
 * kernel metadata used by the UI; retain writes even before recording starts.
 * This does not claim to snapshot a plugin's private simulation/RNG state. */
static stroke_param_state_t *stroke_param_state(const native_brush_t *brush) {
    if (!brush) return NULL;
    for (stroke_param_state_t *p = stroke_params; p; p = p->next)
        if (p->brush == brush) return p;
    stroke_param_state_t *p = calloc(1, sizeof(*p));
    if (!p) { stroke_overflow = 1; return NULL; }
    p->brush = brush;
    const char *info = brush->get_info ? brush->get_info() : NULL;
    const char *at = info ? strstr(info, "\"params\"") : NULL;
    while (at && (at = strstr(at, "\"default\""))) {
        at = strchr(at, ':');
        if (!at) break;
        if (p->count < ESENHO_STROKE_MAX_PARAMS) p->values[p->count] = (int)strtol(at + 1, NULL, 10);
        ++p->count; ++at;
    }
    p->next = stroke_params;
    return stroke_params = p;
}

static void stroke_record_param(const native_brush_t *brush, int index, int value) {
    if (!ESENHO_STROKE_RECORDING) return;
    stroke_param_state_t *p = stroke_param_state(brush);
    if (p && index >= 0 && index < p->count && index < ESENHO_STROKE_MAX_PARAMS)
        p->values[index] = value; /* Replay uses the same setter/clamping. */
}

static void stroke_free(esenho_stroke_object_t *s) {
    for (size_t i = 0; i < s->sample_count; ++i) free(s->samples[i].core);
    free(s->samples);
    *s = (esenho_stroke_object_t){0};
}

static void stroke_record_cancel(void) {
    stroke_current_sample = NULL;
    stroke_bytes -= stroke_pending.sample_count *
        (sizeof(esenho_stroke_sample_t) + w_brush_snapshot_size());
    stroke_free(&stroke_pending);
}

void esenho_stroke_recording_enable(int enabled) {
    stroke_enabled = ESENHO_STROKE_RECORDING && enabled;
    if (!stroke_enabled) stroke_record_cancel();
}

void esenho_stroke_recording_clear(void) {
    stroke_record_cancel();
    stroke_layers_clear();
    for (size_t i = 0; i < stroke_count; ++i) stroke_free(&stroke_objects[i]);
    free(stroke_objects);
    stroke_objects = NULL;
    stroke_count = stroke_bytes = stroke_overflow = 0;
}

void esenho_stroke_recording_identity(const char *id) {
    snprintf(stroke_tool_id, sizeof stroke_tool_id, "%s", id ? id : "");
}

size_t esenho_stroke_recording_count(void) { return stroke_count; }
size_t esenho_stroke_recording_bytes(void) { return stroke_bytes; }
int esenho_stroke_recording_overflowed(void) { return stroke_overflow; }
const esenho_stroke_object_t *esenho_stroke_recording_get(size_t index) {
    return index < stroke_count ? &stroke_objects[index] : NULL;
}

static esenho_stroke_host_t stroke_host_capture(void) {
    esenho_stroke_host_t h = {
        .size = g_brush_size, .spacing = g_procedural_spacing,
        .opacity = g_procedural_opacity, .flow = g_procedural_flow,
        .gamma = g_pressure_gamma, .pressure_min = g_pressure_min,
        .pressure_max = g_pressure_max, .pressure_curve = g_pressure_curve,
        .symmetry = g_procedural_symmetry, .speed_mode = g_stroke_replay,
    };
    stroke_param_state_t *p = stroke_param_state(g_current_brush);
    if (p) {
        h.param_count = p->count;
        memcpy(h.params, p->values, sizeof h.params);
    }
    return h;
}

static void stroke_record_begin(int phase, float x0, float y0, float x1, float y1,
        int color, int eraser, int pressure, int tx, int ty) {
    if (!stroke_enabled || stroke_replaying || stroke_overflow) return;
    if (phase == 0) {
        stroke_record_cancel();
        stroke_layer_begin(w_layer_get_active());
        if (stroke_overflow) return;
        snprintf(stroke_pending.brush_id, sizeof stroke_pending.brush_id, "%s",
            g_current_brush ? g_current_brush->id : "classic");
        snprintf(stroke_pending.tool_id, sizeof stroke_pending.tool_id, "%s", stroke_tool_id);
        stroke_pending.layer = w_layer_get_active();
        stroke_pending.width = get_width(); stroke_pending.height = get_height();
        stroke_pending.surface = esenho_surface;
        stroke_pending.alpha_lock = w_layer_get_alpha_lock(stroke_pending.layer);
        stroke_pending.clipping = w_layer_get_clipping(stroke_pending.layer);
        if (stroke_pending.clipping) stroke_pending.limitations |= ESENHO_STROKE_CLIPPING;
        int32_t selection[6];
        w_select_get_info(selection);
        if (selection[0]) stroke_pending.limitations |= ESENHO_STROKE_SELECTION;
        if (g_current_brush && strcmp(g_current_brush->id, "parametric") &&
            strcmp(g_current_brush->id, "particle_spray"))
            stroke_pending.limitations |= ESENHO_STROKE_UNAUDITED_KERNEL;
        if (g_current_brush && !strcmp(g_current_brush->id, "particle_spray")) {
            stroke_pending.plugin_seed = (uint32_t)(x1 * 777.0f + y1 * 333.0f);
            if (!stroke_pending.plugin_seed) stroke_pending.plugin_seed = 0x8a5b3c1d;
        }
    } else if (!stroke_pending.sample_count || phase < 1 || phase > 2) return;
    if (strcmp(stroke_pending.brush_id, g_current_brush ? g_current_brush->id : "classic") ||
        stroke_pending.layer != w_layer_get_active() ||
        stroke_pending.width != get_width() || stroke_pending.height != get_height())
        stroke_pending.limitations |= ESENHO_STROKE_CONTEXT_CHANGED;
    size_t bytes = sizeof(esenho_stroke_sample_t) + w_brush_snapshot_size();
    if (stroke_bytes + bytes + sizeof(stroke_pending) > stroke_budget) {
        stroke_overflow = 1; stroke_record_cancel(); return;
    }
    void *core = malloc(w_brush_snapshot_size());
    esenho_stroke_sample_t *samples = realloc(stroke_pending.samples,
        (stroke_pending.sample_count + 1) * sizeof(*samples));
    if (!core || !samples) {
        free(core);
        if (samples) stroke_pending.samples = samples;
        stroke_overflow = 1; stroke_record_cancel(); return;
    }
    stroke_pending.samples = samples;
    stroke_current_sample = &samples[stroke_pending.sample_count++];
    *stroke_current_sample = (esenho_stroke_sample_t){
        .phase = phase, .x0 = x0, .y0 = y0, .x1 = x1, .y1 = y1,
        .color = color, .eraser = eraser, .pressure = pressure, .tilt_x = tx, .tilt_y = ty,
        .event_ns = stroke_now(), .core = core, .host = stroke_host_capture(),
    };
    w_brush_snapshot_capture(core);
    if (!w_brush_snapshot_export(core, NULL, 0))
        stroke_pending.limitations |= ESENHO_STROKE_ASSET_NOT_PORTABLE;
    stroke_bytes += bytes;
    if (!phase) stroke_pending.seed = w_brush_snapshot_seed(core);
    if (stroke_current_sample->host.param_count > ESENHO_STROKE_MAX_PARAMS)
        stroke_pending.limitations |= ESENHO_STROKE_PARAM_OVERFLOW;
}

static void stroke_record_end(int phase) {
    stroke_current_sample = NULL;
    if (phase != 2 || !stroke_pending.sample_count) return;
    if (stroke_overflow || stroke_pending.samples[stroke_pending.sample_count - 1].phase != 2) {
        stroke_record_cancel(); return;
    }
    esenho_stroke_object_t *objects = realloc(stroke_objects, (stroke_count + 1) * sizeof(*objects));
    if (!objects) { stroke_overflow = 1; stroke_record_cancel(); return; }
    stroke_objects = objects;
    stroke_pending.color = stroke_pending.samples[0].color;
    int32_t bounds[4]; w_stroke_dirty_get(bounds);
    for (int i=0;i<4;i++) stroke_pending.bounds[i]=(float)bounds[i];
    stroke_objects[stroke_count++] = stroke_pending;
    stroke_bytes += sizeof(stroke_pending);
    int layer=stroke_pending.layer; uint32_t flags=stroke_pending.limitations;
    stroke_pending = (esenho_stroke_object_t){0};
    stroke_layer_end(layer,flags);
}

static void stroke_host_restore(const esenho_stroke_host_t *h) {
    g_brush_size = h->size; g_procedural_spacing = h->spacing;
    g_procedural_opacity = h->opacity; g_procedural_flow = h->flow;
    g_pressure_gamma = h->gamma; g_pressure_min = h->pressure_min;
    g_pressure_max = h->pressure_max; g_pressure_curve = h->pressure_curve;
    g_procedural_symmetry = h->symmetry; g_stroke_replay = h->speed_mode;
    if (g_current_brush && g_current_brush->set_param)
        for (int i = 0; i < h->param_count; ++i) {
            g_current_brush->set_param(i, h->params[i]);
            stroke_record_param(g_current_brush, i, h->params[i]);
        }
}

int esenho_stroke_recording_replay(size_t index, int target_layer) {
    const esenho_stroke_object_t *s = esenho_stroke_recording_get(index);
    if (!s || s->limitations || stroke_pending.sample_count || stroke_replaying) return 0;
    int layer = target_layer < 0 ? s->layer : target_layer;
    if (get_width() != s->width || get_height() != s->height ||
        w_layer_get_width(layer) != s->width || w_layer_get_height(layer) != s->height ||
        !w_layer_get_pixels(layer)) return 0;
    const native_brush_t *brush = !strcmp(s->brush_id, "classic") ? NULL : native_find_brush(s->brush_id);
    if (!brush && strcmp(s->brush_id, "classic")) return 0;
    stroke_replaying = 1;
    g_current_brush = brush;
    if (brush && brush->init) brush->init(s->width, s->height);
    refresh_procedural_inputs();
    w_layer_select(layer);
    w_layer_set_alpha_lock(layer, s->alpha_lock);
    w_layer_set_clipping(layer, s->clipping);
    w_select_clear();
    esenho_surface = s->surface;
    g_procedural_last_ns = 0;
    int vector_recording = w_vector_get_recording();
    w_vector_set_recording(0);
    for (size_t i = 0; i < s->sample_count; ++i) {
        const esenho_stroke_sample_t *p = &s->samples[i];
        w_brush_snapshot_restore(p->core, i == 0);
        stroke_host_restore(&p->host);
        stroke_replay_sample = p;
        dispatch_recorded_stroke(NULL, NULL, p->phase, p->x0, p->y0, p->x1, p->y1,
            p->color, p->eraser, p->pressure, p->tilt_x, p->tilt_y);
    }
    stroke_replay_sample = NULL;
    w_vector_set_recording(vector_recording);
    stroke_replaying = 0;
    return 1;
}

JNIEXPORT void JNICALL
Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeRecordingIdentity(
    JNIEnv *env, jobject thiz, jstring identity) {
    const char *id = identity ? (*env)->GetStringUTFChars(env, identity, NULL) : NULL;
    esenho_stroke_recording_identity(id);
    if (id) (*env)->ReleaseStringUTFChars(env, identity, id);
}

#include "esenho_stroke_document_impl.h"

JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeObjectsExport(
        JNIEnv *env, jobject self, jint layer) {
    size_t n=0; uint8_t *data=esenho_stroke_layer_export(layer,&n);
    if(!data || n>INT32_MAX) { free(data); return NULL; }
    jbyteArray result=(*env)->NewByteArray(env,n);
    if(result) (*env)->SetByteArrayRegion(env,result,0,n,(jbyte*)data);
    free(data); return result;
}
JNIEXPORT jboolean JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeObjectsImport(
        JNIEnv *env, jobject self, jint layer, jbyteArray data) {
    jsize n=(*env)->GetArrayLength(env,data);
    jbyte *p=(*env)->GetByteArrayElements(env,data,NULL);
    int ok=p && esenho_stroke_layer_import(layer,(uint8_t*)p,n);
    if(p) (*env)->ReleaseByteArrayElements(env,data,p,JNI_ABORT);
    return ok;
}
JNIEXPORT void JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeObjectsEnable(
        JNIEnv *env, jobject self, jboolean enabled) {
    if(!enabled) {
        esenho_stroke_flatten();
        // Flattening drops editable history as well; bitmap undo remains available.
        for(int i=0;i<s_undo_count;i++) { free(s_undo_stack[i].objects); s_undo_stack[i].objects=NULL; s_undo_stack[i].object_bytes=0; }
        for(int i=0;i<s_redo_count;i++) { free(s_redo_stack[i].objects); s_redo_stack[i].objects=NULL; s_redo_stack[i].object_bytes=0; }
    }
    esenho_stroke_recording_enable(enabled);
}
JNIEXPORT jboolean JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeObjectsOverflowed(JNIEnv *env,jobject self) {
    return stroke_overflow;
}
JNIEXPORT jstring JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeObjectsList(JNIEnv *env,jobject self,jint layer) {
    stroke_layers_sync();
    /* JSON strings use only JSON-escaped identity fields. */
    size_t cap=stroke_count*2200+3; char *out=malloc(cap); if(!out) return NULL;
    size_t at=0; out[at++]='['; int first=1;
    for(size_t i=0;i<stroke_count;i++) {
        esenho_stroke_object_t *s=&stroke_objects[i]; if(s->layer!=layer) continue;
        char id[1200]; size_t k=0;
        const unsigned char *p=(unsigned char*)(s->tool_id[0]?s->tool_id:s->brush_id);
        for(;*p && k<sizeof(id)-7;p++) {
            if(*p=='"' || *p=='\\') id[k++]='\\';
            if(*p<32 || *p>=127) { k+=snprintf(id+k,sizeof(id)-k,"\\u%04x",*p); }
            else id[k++]=*p;
        }
        id[k]=0;
        int eraser=0;
        for(size_t j=0;j<s->sample_count;j++) eraser|=s->samples[j].eraser!=0;
        at+=snprintf(out+at,cap-at,"%s{\"index\":%zu,\"id\":\"%s\",\"color\":%d,\"flags\":%u,\"eraser\":%s,\"bounds\":[%.3f,%.3f,%.3f,%.3f]}",
            first?"":",",i,id,s->color,s->limitations,eraser?"true":"false",s->bounds[0],s->bounds[1],s->bounds[2],s->bounds[3]); first=0;
    }
    out[at++]=']'; out[at]=0;
    jstring result=(*env)->NewStringUTF(env,out); free(out); return result;
}
JNIEXPORT jboolean JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeObjectEdit(
        JNIEnv *env,jobject self,jint index,jboolean remove,jfloat dx,jfloat dy) {
    return index>=0 && esenho_stroke_edit((size_t)index,remove,dx,dy);
}
JNIEXPORT jint JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeObjectModify(
        JNIEnv *env,jobject self,jint index,jint action,jfloat a,jfloat b,jint color) {
    return index<0?-1:esenho_stroke_edit_object((size_t)index,action,a,b,color);
}
JNIEXPORT jdouble JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeReplayMillis(JNIEnv *env,jobject self) {
    return stroke_last_replay_ms;
}
