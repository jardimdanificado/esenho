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

static int stroke_legacy_coordinates(const esenho_stroke_object_t *s) {
    const native_brush_t *b=s->prepared?native_find_trajectory_brush(s->brush_id):NULL;
    return !strcmp(s->brush_id,"particle_spray") || (b && !b->render_segment);
}
static void stroke_free(esenho_stroke_object_t *s) {
    for (size_t i = 0; i < s->sample_count; ++i) free(s->samples[i].core);
    free(s->legacy_json); free(s->object_json); free(s->region_xy); free(s->region_ends);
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

/* Half-open scanline intersections retain compound winding/even-odd semantics.
 * Four by four coverage is derived from editable polygons; it is never stored as
 * an independent raster object. Workspaces are reused on the drawing thread. */
typedef struct { float x; int winding; } stroke_crossing_t;
static uint8_t *stroke_region_coverage;
static size_t stroke_region_coverage_cap,stroke_region_crossings_cap;
static stroke_crossing_t *stroke_region_crossings;
static int stroke_region_workspace(int w,int h,size_t points) {
    if(w<=0 || h<=0 || (size_t)w>SIZE_MAX/(size_t)h) return 0;
    size_t n=(size_t)w*h;
    if(stroke_region_coverage_cap<n) {
        void *next=realloc(stroke_region_coverage,n); if(!next) return 0;
        stroke_region_coverage=next; stroke_region_coverage_cap=n;
    }
    if(stroke_region_crossings_cap<points) {
        void *next=realloc(stroke_region_crossings,points*sizeof(*stroke_region_crossings)); if(!next) return 0;
        stroke_region_crossings=next; stroke_region_crossings_cap=points;
    }
    return 1;
}
static int stroke_crossing_compare(const void *a,const void *b) {
    float x=((const stroke_crossing_t*)a)->x,y=((const stroke_crossing_t*)b)->x;
    return x<y?-1:x>y;
}
static uint8_t *stroke_region_rasterize(const esenho_stroke_object_t *s) {
    if(!stroke_region_workspace(s->width,s->height,s->region_points)) return NULL;
    uint8_t *mask=stroke_region_coverage; size_t n=(size_t)s->width*s->height;
    memset(mask,0,n);
    int y0=(int)fmaxf(0,fminf(s->height-1,floorf(s->bounds[1])));
    int y1=(int)fmaxf(0,fminf(s->height-1,ceilf(s->bounds[3])));
    for(int py=y0;py<=y1;py++) for(int sy=0;sy<4;sy++) {
        float y=py+(sy+.5f)/4; size_t count=0,start=0;
        for(size_t c=0;c<s->region_contours;c++) {
            size_t end=s->region_ends[c];
            for(size_t i=start,j=end-1;i<end;j=i++) {
                float ax=s->region_xy[j*2],ay=s->region_xy[j*2+1],bx=s->region_xy[i*2],by=s->region_xy[i*2+1];
                if((ay>y)!=(by>y)) stroke_region_crossings[count++]=(stroke_crossing_t){ax+(y-ay)*(bx-ax)/(by-ay),by>ay?1:-1};
            }
            start=end;
        }
        qsort(stroke_region_crossings,count,sizeof(*stroke_region_crossings),stroke_crossing_compare);
        int winding=0,parity=0;
        for(size_t i=0;i<count;) {
            float left=stroke_region_crossings[i].x;
            do { winding+=stroke_region_crossings[i].winding; parity^=1; i++; } while(i<count && stroke_region_crossings[i].x==left);
            if(i==count || !(s->even_odd?parity:winding!=0)) continue;
            int a=(int)ceilf(left*4-.5f),b=(int)ceilf(stroke_region_crossings[i].x*4-.5f);
            if(a<0) a=0; if(b>s->width*4) b=s->width*4;
            for(int sub=a;sub<b;sub++) mask[(size_t)py*s->width+sub/4]++;
        }
    }
    return mask;
}
static int stroke_filter_workspace(const char *id,int w,int h) {
    const native_filter_t *filter=id?native_find_filter(id):NULL;
    if(!filter || !filter->apply || w<=0 || h<=0) return 0;
    size_t images=!strcmp(id,"bloom")?3:2;
    if((size_t)w>SIZE_MAX/(size_t)h/(images*4)) return 0;
    size_t need=(size_t)w*h*images*4;
    if(s_filter_workspace_cap<need) {
        uint32_t *next=realloc(s_filter_workspace,need); if(!next) return 0;
        s_filter_workspace=next; s_filter_workspace_cap=need;
    }
    return 1;
}
static int stroke_region_replay(const esenho_stroke_object_t *s,int layer) {
    int w=s->width,h=s->height; uint32_t *pixels=w_layer_get_pixels(layer);
    uint8_t *mask=stroke_region_rasterize(s); if(!mask) return 0;
    if(s->operation==3) {
        if(!stroke_filter_workspace(s->filter_id,w,h)) return 0;
        size_t bytes=(size_t)w*h*4;
        memcpy(s_filter_workspace,pixels,bytes);
        memset((uint8_t*)s_filter_workspace+bytes,0,s_filter_workspace_cap-bytes);
        w_set_layer(s_filter_workspace,w,h);
        native_find_filter(s->filter_id)->apply(s->filter_p1,s->filter_p2);
        w_set_layer(pixels,w,h);
    }
    int x0=(int)fmaxf(0,fminf(w-1,floorf(s->bounds[0]))), y0=(int)fmaxf(0,fminf(h-1,floorf(s->bounds[1])));
    int x1=(int)fmaxf(0,fminf(w-1,ceilf(s->bounds[2]))), y1=(int)fmaxf(0,fminf(h-1,ceilf(s->bounds[3])));
    for(int y=y0;y<=y1;y++) for(int x=x0;x<=x1;x++) {
        size_t at=(size_t)y*w+x; int coverage=mask[at]; if(!coverage) continue;
        uint32_t old=pixels[at],value;
        if(s->alpha_lock && !(old>>24)) continue;
        if(s->operation==2) {
            unsigned alpha=((uint32_t)s->color>>24)*coverage/16;
            uint32_t src=((uint32_t)s->color&0xffffffu)|(alpha<<24);
            value=w_blend_fast(src,old,255,255);
        } else {
            uint32_t filtered=s_filter_workspace[at]; value=0;
            for(int b=0;b<32;b+=8) value|=(((((old>>b)&255)*(16-coverage)+((filtered>>b)&255)*coverage)+8)/16)<<b;
        }
        pixels[at]=s->alpha_lock?(old&0xff000000u)|(value&0xffffffu):value;
    }
    w_mark_layer_dirty_rect(layer,x0,y0,x1,y1);
    return 1;
}
int esenho_stroke_recording_replay(size_t index, int target_layer) {
    const esenho_stroke_object_t *s = esenho_stroke_recording_get(index);
    if (!s || s->limitations || stroke_pending.sample_count || stroke_replaying) return 0;
    if (s->hidden || s->inkless || s->legacy_id[0]) return 1;
    int layer = target_layer < 0 ? s->layer : target_layer;
    if (get_width() != s->width || get_height() != s->height ||
        w_layer_get_width(layer) != s->width || w_layer_get_height(layer) != s->height ||
        !w_layer_get_pixels(layer)) return 0;
    if(s->operation==2 || s->operation==3) return stroke_region_replay(s,layer);
    const native_brush_t *brush = !strcmp(s->brush_id, "classic") ? NULL : s->prepared?native_find_trajectory_brush(s->brush_id):native_find_brush(s->brush_id);
    if (!brush && strcmp(s->brush_id, "classic")) return 0;
    size_t clip_n=(size_t)s->width*s->height;
    uint8_t *clip_mask=s->operation==4?stroke_region_rasterize(s):NULL;
    int capture_before=s->operation==4 || s->alpha_lock;
    uint8_t *clip_before=capture_before?malloc(clip_n*6):NULL;
    if((capture_before && !clip_before) || (s->operation==4 && !clip_mask)) { free(clip_before); return 0; }
    if(clip_before) {
        memcpy(clip_before,w_layer_get_pixels(layer),clip_n*4);
        memcpy(clip_before+clip_n*4,w_get_water_map(),clip_n);
        memcpy(clip_before+clip_n*5,w_get_height_map(),clip_n);
    }
    stroke_replaying = 1;
    g_current_brush = brush;
    if (brush && brush->init) brush->init(s->width, s->height);
    if(s->prepared && brush && brush->set_seed) brush->set_seed(s->seed);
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
        w_brush_snapshot_restore(p->core, p->phase == 0);
        stroke_host_restore(&p->host);
        stroke_replay_sample = p;
        dispatch_recorded_stroke(NULL, NULL, p->phase, p->x0, p->y0, p->x1, p->y1,
            p->color, p->eraser, p->pressure, p->tilt_x, p->tilt_y);
    }
    stroke_replay_sample = NULL;
    if(clip_before) {
        uint32_t *pixels=w_layer_get_pixels(layer),*original=(uint32_t*)clip_before;
        uint8_t *water=w_get_water_map(),*height=w_get_height_map();
        for(int y=0;y<s->height;y++) for(int x=0;x<s->width;x++) {
            size_t at=(size_t)y*s->width+x; int coverage=clip_mask?clip_mask[at]:16;
            uint32_t a=original[at];
            if(coverage!=16) {
                uint32_t b=pixels[at],value=0;
                for(int c=0;c<32;c+=8) value|=((((a>>c)&255)*(16-coverage)+((b>>c)&255)*coverage+8)/16)<<c;
                pixels[at]=value;
                water[at]=(clip_before[clip_n*4+at]*(16-coverage)+water[at]*coverage+8)/16;
                height[at]=(clip_before[clip_n*5+at]*(16-coverage)+height[at]*coverage+8)/16;
            }
            /* Dab kernels write raw pixels and do not consult the layer lock. */
            if(s->alpha_lock) {
                pixels[at]=(a>>24)?(a&0xff000000u)|(pixels[at]&0xffffffu):a;
                if(!(a>>24)) {
                    water[at]=clip_before[clip_n*4+at];
                    height[at]=clip_before[clip_n*5+at];
                }
            }
        }
        free(clip_before);
    }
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
    int rich=0;
    for(size_t i=0;i<stroke_count;i++) rich|=stroke_objects[i].object_id[0]!=0;
    if(!enabled && !rich) {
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
    size_t cap=stroke_count*2400+3; char *out=malloc(cap); if(!out) return NULL;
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
        at+=snprintf(out+at,cap-at,"%s{\"index\":%zu,\"id\":\"%s\",\"color\":%d,\"flags\":%u,\"inkless\":%s,\"objectId\":\"%s\",\"operation\":%d,\"visible\":%s,\"legacy\":%s,\"eraser\":%s,\"bounds\":[%.3f,%.3f,%.3f,%.3f]}",
            first?"":",",i,id,s->color,s->limitations,s->inkless?"true":"false",s->object_id,s->operation,s->hidden?"false":"true",s->legacy_id[0]?"true":"false",eraser?"true":"false",s->bounds[0],s->bounds[1],s->bounds[2],s->bounds[3]); first=0;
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

JNIEXPORT jstring JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeLegacyData(JNIEnv *env,jobject self,jint index) {
    const esenho_stroke_object_t *s=index<0?NULL:esenho_stroke_recording_get(index);
    return s && s->legacy_json?(*env)->NewStringUTF(env,s->legacy_json):NULL;
}
JNIEXPORT jfloatArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeObjectSamples(JNIEnv *env,jobject self,jint index) {
    stroke_layers_sync();
    const esenho_stroke_object_t *s=index<0?NULL:esenho_stroke_recording_get(index);
    if(!s || s->limitations || s->legacy_id[0]) return NULL;
    size_t n=s->sample_count;
    float *v=malloc(n*4*sizeof(float)); if(!v) return NULL;
    int legacy=stroke_legacy_coordinates(s);
    for(size_t i=0;i<n;i++) {
        const esenho_stroke_sample_t *p=&s->samples[i];
        v[i*4]=legacy?p->x1:p->x0; v[i*4+1]=legacy?p->y1:p->y0;
        v[i*4+2]=p->pressure/1000.f; v[i*4+3]=(p->event_ns-s->samples[0].event_ns)/1000000.f;
    }
    jfloatArray out=(*env)->NewFloatArray(env,n*4);
    if(out) (*env)->SetFloatArrayRegion(env,out,0,n*4,v);
    free(v); return out;
}
JNIEXPORT jint JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeSetInk(JNIEnv *env,jobject self,jint index,jboolean ink,jfloatArray path,jint color) {
    if(index<0 || (ink && !path)) return -1;
    jsize n=path?(*env)->GetArrayLength(env,path):0;
    if(n%4) return -1;
    float *v=path?(*env)->GetFloatArrayElements(env,path,NULL):NULL;
    int result=(!path || v)?esenho_stroke_set_ink(index,ink,v,n/4,color):-1;
    if(v) (*env)->ReleaseFloatArrayElements(env,path,v,JNI_ABORT);
    return result;
}
JNIEXPORT jint JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeTrajectoryAdd(JNIEnv *env,jobject self,jint layer,jfloatArray path,jint replace_index,jfloatArray times) {
    if(!path) return -1;
    jsize n=(*env)->GetArrayLength(env,path);
    if(n%4) return -1;
    float *v=(*env)->GetFloatArrayElements(env,path,NULL);
    if(times && (*env)->GetArrayLength(env,times)!=n/4) {
        if(v) (*env)->ReleaseFloatArrayElements(env,path,v,JNI_ABORT);
        return -1;
    }
    float *t=times?(*env)->GetFloatArrayElements(env,times,NULL):NULL;
    int result=v && (!times || t)?esenho_stroke_trajectory_add(layer,v,n/4,replace_index,t):-1;
    if(t) (*env)->ReleaseFloatArrayElements(env,times,t,JNI_ABORT);
    if(v) (*env)->ReleaseFloatArrayElements(env,path,v,JNI_ABORT);
    return result;
}

JNIEXPORT jstring JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeObjectMetadata(JNIEnv *env,jobject self,jint index) {
    const esenho_stroke_object_t *s=index<0?NULL:esenho_stroke_recording_get(index);
    return s && s->object_json?(*env)->NewStringUTF(env,s->object_json):NULL;
}
JNIEXPORT jboolean JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeObjectMetadataSet(JNIEnv *env,jobject self,jint index,jstring id,jstring json) {
    if(index<0 || !id || !json) return JNI_FALSE;
    const char *key=(*env)->GetStringUTFChars(env,id,NULL),*value=(*env)->GetStringUTFChars(env,json,NULL);
    int result=key && value && esenho_stroke_object_metadata_set(index,key,value);
    if(key) (*env)->ReleaseStringUTFChars(env,id,key);
    if(value) (*env)->ReleaseStringUTFChars(env,json,value);
    return result;
}
JNIEXPORT jboolean JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeRegionSet(JNIEnv *env,jobject self,jint index,
        jfloatArray points,jintArray ends,jboolean even_odd,jint operation,jint color,jstring filter_id,jint p1,jint p2) {
    if(index<0 || !points || !ends) return JNI_FALSE;
    jsize n=(*env)->GetArrayLength(env,points),c=(*env)->GetArrayLength(env,ends);
    if(n%2) return JNI_FALSE;
    float *xy=(*env)->GetFloatArrayElements(env,points,NULL);
    jint *end=(*env)->GetIntArrayElements(env,ends,NULL);
    const char *filter=filter_id?(*env)->GetStringUTFChars(env,filter_id,NULL):NULL;
    int result=xy && end && (!filter_id || filter) && esenho_stroke_region_set(index,xy,n/2,(uint32_t*)end,c,even_odd,operation,color,filter,p1,p2);
    if(xy) (*env)->ReleaseFloatArrayElements(env,points,xy,JNI_ABORT);
    if(end) (*env)->ReleaseIntArrayElements(env,ends,end,JNI_ABORT);
    if(filter) (*env)->ReleaseStringUTFChars(env,filter_id,filter);
    return result;
}

JNIEXPORT jboolean JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokePaintSet(JNIEnv *env,jobject self,jint index,
        jfloatArray points,jintArray changes,jint color,jint seed,jint surface,jboolean eraser) {
    if(index<0 || !points || !changes) return JNI_FALSE;
    jsize n=(*env)->GetArrayLength(env,points),c=(*env)->GetArrayLength(env,changes);
    if(n%4 || c%3) return JNI_FALSE;
    float *p=(*env)->GetFloatArrayElements(env,points,NULL);
    jint *ch=(*env)->GetIntArrayElements(env,changes,NULL);
    int result=p && ch && esenho_stroke_paint_set(index,p,n/4,ch,c,color,(uint32_t)seed,surface,eraser);
    if(p) (*env)->ReleaseFloatArrayElements(env,points,p,JNI_ABORT);
    if(ch) (*env)->ReleaseIntArrayElements(env,changes,ch,JNI_ABORT);
    return result;
}

JNIEXPORT jboolean JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokeObjectVisibleSet(JNIEnv *env,jobject self,jint index,jboolean visible) {
    return index>=0 && esenho_stroke_object_visible_set((size_t)index,visible);
}

JNIEXPORT jboolean JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeStrokePathSet(JNIEnv *env,jobject self,jint index,jfloatArray path) {
    if(index<0 || !path) return JNI_FALSE;
    jsize n=(*env)->GetArrayLength(env,path); if(n%4) return JNI_FALSE;
    float *p=(*env)->GetFloatArrayElements(env,path,NULL);
    int result=p && esenho_stroke_path_set(index,p,n/4);
    if(p) (*env)->ReleaseFloatArrayElements(env,path,p,JNI_ABORT);
    return result;
}
