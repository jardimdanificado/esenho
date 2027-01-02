#define _POSIX_C_SOURCE 200809L
#include <assert.h>
#include <jni.h>
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include "quadro_brush_context.h"
#include "esenho_stroke_recorder.h"
#include "esenho_portable_io.h"
#include "esenho_plugins_registry.h"

#define JNI(name) Java_app_esenho_nativeengine_EsenhoNativeBridge_##name
extern void JNI(nativeInit)(JNIEnv *, jobject, jint, jint);
extern jboolean JNI(nativeSelectBrush)(JNIEnv *, jobject, jstring);
extern void JNI(nativeSetBrushParam)(JNIEnv *, jobject, jint, jint);
extern void JNI(nativeBrushReset)(JNIEnv *, jobject);
extern void JNI(nativeBrushSetSize)(JNIEnv *, jobject, jfloat);
extern void JNI(nativeBrushSetParam)(JNIEnv *, jobject, jint, jint);
extern void JNI(nativeBrushSetProceduralOpacity)(JNIEnv *, jobject, jfloat);
extern void JNI(nativeBrushSetPressureMap)(JNIEnv *, jobject, jint, jint, jint, jfloat);
extern void JNI(nativeSetStrokeReplay)(JNIEnv *, jobject, jboolean);
extern void JNI(nativeSetSurface)(JNIEnv *, jobject, jint);
extern void JNI(nativeCancelStroke)(JNIEnv *, jobject);
extern void JNI(nativeStrokeExt)(JNIEnv *, jobject, jint, jfloat, jfloat, jfloat, jfloat,
    jint, jint, jint, jint, jint);
extern int32_t w_layer_add(void);
extern uint32_t *w_layer_get_pixels(int32_t);
extern void w_layer_select(int32_t);
extern void w_layer_clear(int32_t);
extern void w_layer_delete(int32_t);
extern int32_t w_shape_find_or_create(const char *);
extern int32_t w_texture_find_or_create(const char *);
extern void w_brush_reset(void);

/* JNI string adapter only. Everything drawn runs through the production JNI
 * entry point and linked engine, with no Android VM or renderer stubs. */
static const char *test_utf(JNIEnv *env, jstring s, jboolean *copy) { return (const char *)s; }
static void test_release(JNIEnv *env, jstring s, const char *p) { }
static const struct JNINativeInterface_ test_interface = {
    .GetStringUTFChars = test_utf, .ReleaseStringUTFChars = test_release
};
static JNIEnv test_env = &test_interface;

enum { WIDTH = 128, HEIGHT = 96, PIXELS = WIDTH * HEIGHT, BYTES = PIXELS * 4 };
static uint32_t expected[PIXELS], before[PIXELS];
static uint8_t expected_water[PIXELS], expected_height[PIXELS];

static void select_brush(const char *id) {
    assert(JNI(nativeSelectBrush)(&test_env, NULL, (jstring)id));
}

static void empty_layer(int layer) {
    w_layer_select(layer);
    w_layer_clear(layer);
    memset(w_get_water_map(), 0, PIXELS);
    memset(w_get_height_map(), 0, PIXELS);
    w_select_clear();
}

static void configure(const char *spec) {
    JNI(nativeBrushReset)(NULL, NULL);
    JNI(nativeBrushSetPressureMap)(NULL, NULL, 0, 100, 0, 1);
    JNI(nativeSetStrokeReplay)(NULL, NULL, 0); /* Proof records actual live timing. */
    select_brush("parametric");
    char *text = strdup(spec);
    char *id = strtok(text, " "), *shape = strtok(NULL, " "), *texture = strtok(NULL, " ");
    assert(id && shape && texture);
    esenho_stroke_recording_identity(id);
    for (int i = 0; i <= 77; ++i) {
        char *value = strtok(NULL, " ");
        assert(value);
        int v = atoi(value);
        if (v < 0) continue;
        if (i == 1) JNI(nativeBrushSetSize)(NULL, NULL, v);
        else JNI(nativeBrushSetParam)(NULL, NULL, i, v);
        if (i == 2) JNI(nativeBrushSetProceduralOpacity)(NULL, NULL, v / 100.f);
    }
    JNI(nativeBrushSetParam)(NULL, NULL, 14, w_shape_find_or_create(shape));
    if (strcmp(texture, "none"))
        JNI(nativeBrushSetParam)(NULL, NULL, 18, w_texture_find_or_create(texture));
    free(text);
}

static void sample(int phase, float x, float y, float px, float py, int color, int legacy, int step) {
    JNI(nativeStrokeExt)(NULL, NULL, phase,
        legacy ? px : x, legacy ? py : y, legacy ? x : px, legacy ? y : py,
        color, 0, 350 + step * 37, step - 9, 17 - step);
}

static void stroke(int color, float y, int legacy, int modulate) {
    float px = 9.25f, py = y;
    sample(0, px, py, px, py, color, legacy, 0);
    for (int i = 1; i <= 14; ++i) {
        float x = 9.25f + i * 7.4f, cy = y + 11.f * w_sinf(i * .3f);
        if (modulate && i == 5) {
            JNI(nativeBrushSetParam)(NULL, NULL, 2, 59);
            JNI(nativeBrushSetSize)(NULL, NULL, 19.5f);
            JNI(nativeSetSurface)(NULL, NULL, 3);
        }
        if (modulate && legacy && i == 8) JNI(nativeSetBrushParam)(NULL, NULL, 0, 63);
        /* Actual elapsed clock time is intentionally different during replay. */
        struct timespec pause = {.tv_nsec = 2000000};
        nanosleep(&pause, NULL);
        sample(i == 14 ? 2 : 1, x, cy, px, py, color, legacy, i);
        px = x; py = cy;
    }
}

static size_t pixel_diff(const uint32_t *a, const uint32_t *b) {
    size_t count = 0;
    for (int i = 0; i < PIXELS; ++i) count += a[i] != b[i];
    return count;
}

static void paint_underlay(const char *preset) {
    configure(preset);
    JNI(nativeBrushSetSize)(NULL, NULL, 30);
    stroke(0xff10b5ed, 40, 0, 0);
    stroke(0xffe28016, 47, 0, 0);
}

static void proof(const char *label, const char *spec, const char *underlay, int spray, int smudge) {
    esenho_stroke_recording_clear();
    esenho_stroke_recording_enable(1);
    empty_layer(3);
    JNI(nativeSetSurface)(NULL, NULL, 5);
    w_brush_set_seed(0x71c8f193);
    if (smudge) paint_underlay(underlay);
    configure(spec);
    if (spray) {
        select_brush("particle_spray");
        esenho_stroke_recording_identity("brush:particle_spray");
        JNI(nativeBrushSetSize)(NULL, NULL, 24);
        JNI(nativeSetBrushParam)(NULL, NULL, 0, 41);
        JNI(nativeSetBrushParam)(NULL, NULL, 1, 83);
    }
    memcpy(before, w_layer_get_pixels(3), BYTES);
    stroke(0xffad3149, 44, spray, !smudge);
    if (!smudge) stroke(0xff29b098, 54, spray, 0);
    const size_t count = esenho_stroke_recording_count();
    assert(count == (smudge ? 3 : 2));
    assert(pixel_diff(before, w_layer_get_pixels(3)) > 0); /* Includes smudge. */
    memcpy(expected, w_layer_get_pixels(3), BYTES);
    memcpy(expected_water, w_get_water_map(), PIXELS);
    memcpy(expected_height, w_get_height_map(), PIXELS);
    const esenho_stroke_object_t *last = esenho_stroke_recording_get(count - 1);
    assert(last && !last->limitations && last->sample_count == 15);
    assert(last->layer == 3 && last->width == WIDTH && last->height == HEIGHT);
    assert(last->samples[1].event_ns >= last->samples[0].event_ns);
    assert(last->tool_id[0] && last->samples[2].pressure == 424);
    assert(last->samples[2].tilt_x == -7 && last->samples[2].tilt_y == 15);
    if (spray) {
        assert(last->samples[0].host.param_count == 4);
        assert(last->samples[0].host.params[0] == 63);
        assert(last->plugin_seed == (uint32_t)(9.25f * 777.f + 54.f * 333.f));
        assert(last->samples[1].render_ns > last->samples[0].render_ns);
    }

    /* A genuinely new, transparent native layer, with blank material maps. */
    int target = w_layer_add();
    assert(target >= 0 && target != 3);
    empty_layer(target);
    w_brush_set_seed(0xdeadbeef); /* Replay must restore, not inherit, the live RNG. */
    JNI(nativeBrushSetParam)(NULL, NULL, 12, 99);
    JNI(nativeSetSurface)(NULL, NULL, 9);
    for (size_t i = 0; i < count; ++i) assert(esenho_stroke_recording_replay(i, target));
    assert(esenho_stroke_recording_count() == count); /* No recursive recording. */
    uint32_t *actual = w_layer_get_pixels(target);
    size_t pixels = pixel_diff(expected, actual), bytes = 0;
    unsigned max_delta = 0;
    for (int i = 0; i < BYTES; ++i) {
        unsigned a = ((uint8_t *)expected)[i], b = ((uint8_t *)actual)[i];
        bytes += a != b;
        unsigned delta = a > b ? a - b : b - a;
        if (delta > max_delta) max_delta = delta;
    }
    int water_diff = memcmp(expected_water, w_get_water_map(), PIXELS) != 0;
    int height_diff = memcmp(expected_height, w_get_height_map(), PIXELS) != 0;
    printf("%s: pixels=%zu bytes=%zu max_delta=%u water=%s height=%s objects=%zu memory=%zu\n",
        label, pixels, bytes, max_delta, water_diff ? "DIFF" : "identical",
        height_diff ? "DIFF" : "identical", count, esenho_stroke_recording_bytes());
    fflush(stdout);
    assert(!pixels && !bytes && !water_diff && !height_diff);
    if (spray) {
        /* Negative control: replacing elapsed time with renderer throughput
         * changes this speed-sensitive spray despite preserving its RNG seed. */
        int64_t saved[2][15];
        empty_layer(target);
        for (size_t n = 0; n < count; ++n) {
            const esenho_stroke_object_t *s = esenho_stroke_recording_get(n);
            for (size_t i = 0; i < s->sample_count; ++i) {
                saved[n][i] = s->samples[i].render_ns;
                s->samples[i].render_ns = 1000000000LL * (i + 1);
            }
            assert(esenho_stroke_recording_replay(n, target));
            for (size_t i = 0; i < s->sample_count; ++i) s->samples[i].render_ns = saved[n][i];
        }
        size_t changed = pixel_diff(expected, w_layer_get_pixels(target));
        assert(changed > 0);
        printf("Spray with altered timing: %zu differing pixels (negative control)\n", changed);
    }
    if (smudge) {
        empty_layer(target);
        assert(esenho_stroke_recording_replay(count - 1, target));
        assert(pixel_diff(expected, w_layer_get_pixels(target)) > 0);
        puts("Smudge without its recorded underlay differs, as required for a canvas-reading brush");
    }
    w_layer_select(3);
    w_layer_delete(target);
}

static void lifecycle(const char *spec) {
    esenho_stroke_recording_clear();
    empty_layer(3);
    configure(spec);
    sample(0, 10, 20, 10, 20, 0xff123456, 0, 1);
    assert(!esenho_stroke_recording_count());
    JNI(nativeCancelStroke)(NULL, NULL);
    assert(!esenho_stroke_recording_count() && !esenho_stroke_recording_bytes());
    esenho_stroke_recording_enable(0);
    stroke(0xffabcdef, 45, 0, 0);
    assert(!esenho_stroke_recording_count());
    /* Recording is observational: same initial state, same parametric pixels. */
    empty_layer(3);
    configure(spec);
    void *initial = malloc(w_brush_snapshot_size());
    assert(initial);
    w_brush_snapshot_capture(initial);
    stroke(0xffabcdef, 45, 0, 0);
    memcpy(expected, w_layer_get_pixels(3), BYTES);
    empty_layer(3);
    w_brush_snapshot_restore(initial, 1);
    free(initial);
    esenho_stroke_recording_enable(1);
    stroke(0xffabcdef, 45, 0, 0);
    assert(!memcmp(expected, w_layer_get_pixels(3), BYTES));
    esenho_stroke_recording_clear();
    w_select_rect(4, 4, 64, 64, 0);
    stroke(0xff123456, 46, 0, 0);
    assert(esenho_stroke_recording_get(0)->limitations & ESENHO_STROKE_SELECTION);
    assert(!esenho_stroke_recording_replay(0, 3));
    w_select_clear();
    esenho_stroke_recording_clear();
    select_brush("bristle_oil");
    stroke(0xff891a27, 32, 1, 0);
    assert(esenho_stroke_recording_get(0)->limitations & ESENHO_STROKE_UNAUDITED_KERNEL);
    assert(!esenho_stroke_recording_replay(0, 3));
    esenho_stroke_recording_clear();
    configure(spec);
    sample(0, -100, -100, -100, -100, 0, 0, 0);
    for (int i = 0; i < 40000 && !esenho_stroke_recording_overflowed(); ++i)
        sample(1, -100, -100, -100, -100, 0, 0, 0);
    assert(esenho_stroke_recording_overflowed());
    sample(2, -100, -100, -100, -100, 0, 0, 0);
    assert(!esenho_stroke_recording_count() && !esenho_stroke_recording_bytes());
    esenho_stroke_recording_clear();
    assert(!esenho_stroke_recording_overflowed());
    puts("Completion, cancel, enabled/disabled pixel parity, replay guards, memory cap and clear passed");
}


extern jlong JNI(nativePushUndo)(JNIEnv*,jobject);
extern jlong JNI(nativeUndo)(JNIEnv*,jobject);
extern jlong JNI(nativeRedo)(JNIEnv*,jobject);
extern jdouble JNI(nativeStrokeReplayMillis)(JNIEnv*,jobject);
extern void w_layer_set_alpha_lock(int,int);
static uint32_t cache[PIXELS], edited[PIXELS];
static uint8_t cache_water[PIXELS], cache_height[PIXELS];
static void cache_layer(void) {
    memcpy(cache,w_layer_get_pixels(3),BYTES);
    memcpy(cache_water,w_get_water_map(),PIXELS); memcpy(cache_height,w_get_height_map(),PIXELS);
}
static void restore_cache(void) {
    memcpy(w_layer_get_pixels(3),cache,BYTES);
    memcpy(w_get_water_map(),cache_water,PIXELS); memcpy(w_get_height_map(),cache_height,PIXELS);
    w_layer_select(3);
}
static void document_fixture(const char *paint,const char *top) {
    esenho_stroke_recording_clear(); esenho_stroke_recording_enable(1);
    empty_layer(3); configure(paint);
    stroke(0xff10b5ed,40,0,0); stroke(0xffe28016,47,0,0);
    configure(top); stroke(0xffad3149,44,0,0);
    assert(esenho_stroke_recording_count()==3);
    cache_layer();
}
static void document_edits(const char *label,const char *paint,const char *top) {
    document_fixture(paint,top);
    size_t n; uint8_t *portable=esenho_stroke_layer_export(3,&n);
    assert(portable && n>100 && portable[0]=='E' && portable[1]=='E');
    /* Middle deletion expected from a fresh transparent target + blank maps. */
    int target=w_layer_add(); empty_layer(target);
    assert(esenho_stroke_recording_replay(0,target));
    assert(esenho_stroke_recording_replay(2,target));
    memcpy(expected,w_layer_get_pixels(target),BYTES);
    memcpy(expected_water,w_get_water_map(),PIXELS); memcpy(expected_height,w_get_height_map(),PIXELS);
    restore_cache(); w_layer_delete(target);
    esenho_stroke_recording_clear(); /* No process-local snapshots survive load. */
    assert(esenho_stroke_layer_import(3,portable,n));
    esenho_stroke_layer_select(3);
    assert(esenho_stroke_recording_count()==3);
    size_t n2; uint8_t *roundtrip=esenho_stroke_layer_export(3,&n2);
    assert(roundtrip && n==n2 && !memcmp(portable,roundtrip,n)); free(roundtrip);
    /* Malformed/truncated/unknown-version imports leave the log untouched. */
    assert(!esenho_stroke_layer_import(3,portable,n-1));
    portable[4]=99; assert(!esenho_stroke_layer_import(3,portable,n)); portable[4]=3;
    assert(esenho_stroke_recording_count()==3);
    assert(JNI(nativePushUndo)(NULL,NULL));
    assert(esenho_stroke_edit(1,1,0,0));
    assert(!memcmp(expected,w_layer_get_pixels(3),BYTES));
    assert(!memcmp(expected_water,w_get_water_map(),PIXELS));
    assert(!memcmp(expected_height,w_get_height_map(),PIXELS));
    memcpy(edited,w_layer_get_pixels(3),BYTES);
    assert(JNI(nativeUndo)(NULL,NULL));
    assert(esenho_stroke_recording_count()==3 && !memcmp(cache,w_layer_get_pixels(3),BYTES));
    assert(JNI(nativeRedo)(NULL,NULL));
    assert(esenho_stroke_recording_count()==2 && !memcmp(edited,w_layer_get_pixels(3),BYTES));
    printf("%s portable load + delete middle: 2 objects replayed in %.3f ms; pixels/maps/undo/redo identical\n",label,JNI(nativeStrokeReplayMillis)(NULL,NULL));

    restore_cache(); assert(esenho_stroke_layer_import(3,portable,n));
    const esenho_stroke_object_t *m=esenho_stroke_recording_get(1);
    const float dx=7.25f, dy=-3.5f;
    for(size_t i=0;i<m->sample_count;i++) {
        m->samples[i].x0+=dx; m->samples[i].x1+=dx; m->samples[i].y0+=dy; m->samples[i].y1+=dy;
    }
    target=w_layer_add(); empty_layer(target);
    for(size_t i=0;i<3;i++) assert(esenho_stroke_recording_replay(i,target));
    memcpy(expected,w_layer_get_pixels(target),BYTES);
    memcpy(expected_water,w_get_water_map(),PIXELS); memcpy(expected_height,w_get_height_map(),PIXELS);
    restore_cache(); w_layer_delete(target);
    assert(esenho_stroke_layer_import(3,portable,n));
    assert(esenho_stroke_edit(1,0,dx,dy));
    assert(!memcmp(expected,w_layer_get_pixels(3),BYTES));
    assert(!memcmp(expected_water,w_get_water_map(),PIXELS));
    assert(!memcmp(expected_height,w_get_height_map(),PIXELS));
    printf("%s move: 3 objects replayed in %.3f ms; translated fresh replay identical\n",label,JNI(nativeStrokeReplayMillis)(NULL,NULL));
    free(portable);

    /* Raster edits form an explicit immutable base, including prior objects. */
    w_layer_get_pixels(3)[0]=0xff123456;
    portable=esenho_stroke_layer_export(3,&n);
    assert(portable && (esenho_stroke_recording_get(0)->limitations&ESENHO_STROKE_FLATTENED));
    assert(!esenho_stroke_edit(0,1,0,0)); free(portable);
    memcpy(expected,w_layer_get_pixels(3),BYTES);
    esenho_stroke_flatten(); esenho_stroke_recording_enable(0);
    assert(!esenho_stroke_recording_count() && !esenho_stroke_recording_bytes());
    assert(!memcmp(expected,w_layer_get_pixels(3),BYTES));
    esenho_stroke_recording_enable(1);
}
/* Independent reference edits: core fields use the documented portable stream,
 * never the production multiplier helper. Replay order is explicit here. */
static uint32_t read_le32(const uint8_t *p) {
    return (uint32_t)p[0]|(uint32_t)p[1]<<8|(uint32_t)p[2]<<16|(uint32_t)p[3]<<24;
}
static void write_le32(uint8_t *p,uint32_t v) {
    for(int j=0;j<4;j++) p[j]=(uint8_t)(v>>(8*j));
}
static void reference_params(esenho_stroke_sample_t *p,float size,float opacity) {
    uint8_t core[1024]; size_t n=w_brush_snapshot_export(p->core,core,sizeof(core)); assert(n>16);
    int v=(int)floorf(read_le32(core+8)*size+.5f); if(v<1) v=1; if(v>100) v=100;
    write_le32(core+8,v);
    v=(int)floorf(read_le32(core+12)*opacity+.5f); if(v<0) v=0; if(v>100) v=100;
    write_le32(core+12,v); assert(w_brush_snapshot_import(p->core,core,n));
    p->host.size=fminf(100,fmaxf(1,p->host.size*size));
    p->host.opacity=fminf(1,p->host.opacity*opacity);
}
extern jint JNI(nativeStrokeObjectModify)(JNIEnv*,jobject,jint,jint,jfloat,jfloat,jint);
static void phase3_edits(const char *label,const char *paint,const char *top) {
    const struct { int action; float a,b; const char *name; } cases[]={
        {ESENHO_EDIT_RECOLOR,0,0,"recolor"},
        {ESENHO_EDIT_SCALE,.25f,0,"scale 25%"}, {ESENHO_EDIT_SCALE,4,0,"scale 400%"},
        {ESENHO_EDIT_ORDER,-1,0,"order earlier"}, {ESENHO_EDIT_ORDER,1,0,"order later"},
        {ESENHO_EDIT_DUPLICATE,0,0,"duplicate"},
        {ESENHO_EDIT_PARAMS,1.75f,1,"size multiplier"},
        {ESENHO_EDIT_PARAMS,1,.4f,"opacity multiplier"},
        {ESENHO_EDIT_PARAMS,.25f,0,"size/zero opacity"},
        {ESENHO_EDIT_PARAMS,4,4,"parameter caps"}
    };
    for(size_t c=0;c<sizeof(cases)/sizeof(cases[0]);c++) {
        document_fixture(paint,top);
        size_t n; uint8_t *original=esenho_stroke_layer_export(3,&n); assert(original);
        int action=cases[c].action; float a=cases[c].a,b=cases[c].b;
        const int color=0xffdc318a;
        esenho_stroke_object_t *m=(esenho_stroke_object_t*)esenho_stroke_recording_get(1);
        float cx=(m->bounds[0]+m->bounds[2])/2,cy=(m->bounds[1]+m->bounds[3])/2;
        for(size_t i=0;i<m->sample_count;i++) {
            esenho_stroke_sample_t *p=&m->samples[i];
            if(action==ESENHO_EDIT_RECOLOR) p->color=color;
            if(action==ESENHO_EDIT_SCALE) {
                p->x0=(p->x0-cx)*a+cx; p->x1=(p->x1-cx)*a+cx;
                p->y0=(p->y0-cy)*a+cy; p->y1=(p->y1-cy)*a+cy;
            }
            if(action==ESENHO_EDIT_PARAMS) reference_params(p,a,b);
        }
        size_t order[4]={0,1,2,0},count=3;
        if(action==ESENHO_EDIT_ORDER && a<0) { order[0]=1; order[1]=0; }
        if(action==ESENHO_EDIT_ORDER && a>0) { order[1]=2; order[2]=1; }
        if(action==ESENHO_EDIT_DUPLICATE) { order[2]=1; order[3]=2; count=4; }
        int target=w_layer_add(); empty_layer(target);
        for(size_t i=0;i<count;i++) assert(esenho_stroke_recording_replay(order[i],target));
        memcpy(expected,w_layer_get_pixels(target),BYTES);
        memcpy(expected_water,w_get_water_map(),PIXELS); memcpy(expected_height,w_get_height_map(),PIXELS);
        restore_cache(); w_layer_delete(target);
        assert(esenho_stroke_layer_import(3,original,n));
        assert(JNI(nativePushUndo)(NULL,NULL));
        int result=JNI(nativeStrokeObjectModify)(NULL,NULL,1,action,a,b,color);
        assert(result==(action==ESENHO_EDIT_DUPLICATE?2:action==ESENHO_EDIT_ORDER?1+(int)a:1));
        assert(esenho_stroke_recording_count()==count);
        const esenho_stroke_object_t *selected=esenho_stroke_recording_get(result);
        assert(selected->bounds[2]>=selected->bounds[0] && selected->bounds[3]>=selected->bounds[1]);
        assert(!memcmp(expected,w_layer_get_pixels(3),BYTES));
        assert(!memcmp(expected_water,w_get_water_map(),PIXELS));
        assert(!memcmp(expected_height,w_get_height_map(),PIXELS));
        if(action==ESENHO_EDIT_RECOLOR) assert(esenho_stroke_recording_get(1)->color==color);
        size_t saved_n; uint8_t *saved=esenho_stroke_layer_export(3,&saved_n); assert(saved);
        assert(JNI(nativeUndo)(NULL,NULL));
        assert(esenho_stroke_recording_count()==3 && !memcmp(cache,w_layer_get_pixels(3),BYTES));
        size_t undo_n; uint8_t *undo=esenho_stroke_layer_export(3,&undo_n);
        assert(undo && undo_n==n && !memcmp(original,undo,n)); free(undo);
        assert(JNI(nativeRedo)(NULL,NULL));
        assert(esenho_stroke_recording_count()==count && !memcmp(expected,w_layer_get_pixels(3),BYTES));
        esenho_stroke_recording_clear();
        assert(esenho_stroke_layer_import(3,saved,saved_n));
        esenho_stroke_layer_select(3);
        size_t round_n; uint8_t *round=esenho_stroke_layer_export(3,&round_n);
        assert(round && round_n==saved_n && !memcmp(round,saved,round_n)); free(round);
        /* Force reconstruction from the reloaded transformed snapshots. */
        assert(esenho_stroke_edit(result,0,0,0));
        assert(!memcmp(expected,w_layer_get_pixels(3),BYTES));
        assert(!memcmp(expected_water,w_get_water_map(),PIXELS));
        assert(!memcmp(expected_height,w_get_height_map(),PIXELS));
        if(action==ESENHO_EDIT_DUPLICATE) {
            assert(esenho_stroke_edit(result,0,3,-2));
            assert(esenho_stroke_recording_get(1)->samples[0].x0!=esenho_stroke_recording_get(2)->samples[0].x0);
        }
        printf("%s %s: fresh replay, maps, undo/redo and portable round-trip identical\n",label,cases[c].name);
        free(original); free(saved);
    }
    document_fixture(paint,top);
    size_t n; uint8_t *original=esenho_stroke_layer_export(3,&n); assert(original);
    assert(esenho_stroke_edit_object(0,ESENHO_EDIT_ORDER,-1,0,0)==-1);
    assert(esenho_stroke_edit_object(2,ESENHO_EDIT_ORDER,1,0,0)==-1);
    assert(esenho_stroke_edit_object(1,ESENHO_EDIT_SCALE,NAN,0,0)==-1);
    assert(esenho_stroke_edit_object(1,ESENHO_EDIT_SCALE,4.1f,0,0)==-1);
    assert(esenho_stroke_edit_object(1,ESENHO_EDIT_PARAMS,1,-1,0)==-1);
    size_t unchanged_n; uint8_t *unchanged=esenho_stroke_layer_export(3,&unchanged_n);
    assert(unchanged && unchanged_n==n && !memcmp(original,unchanged,n)); free(unchanged); free(original);
    esenho_stroke_object_t *m=(esenho_stroke_object_t*)esenho_stroke_recording_get(1);
    m->samples[0].eraser=1;
    assert(esenho_stroke_edit_object(1,ESENHO_EDIT_RECOLOR,0,0,0)==-1);
    w_layer_get_pixels(3)[0]^=1; /* Raster change consolidates all rows. */
    for(int action=ESENHO_EDIT_MOVE;action<=ESENHO_EDIT_PARAMS;action++)
        assert(esenho_stroke_edit_object(1,action,1,1,0)==-1);
}

extern int32_t get_width(void);
extern int32_t get_height(void);
/* Independent stroke sample edits and operation replay. */
static void phase4_expect_layer(void) {
    int target=w_layer_add(); empty_layer(target);
    for(size_t i=0;i<esenho_stroke_recording_count();i++) assert(esenho_stroke_recording_replay(i,target));
    memcpy(expected,w_layer_get_pixels(target),BYTES);
    memcpy(expected_water,w_get_water_map(),PIXELS); memcpy(expected_height,w_get_height_map(),PIXELS);
    restore_cache(); w_layer_delete(target);
}
static void phase4_assert_maps(void) {
    assert(!memcmp(expected,w_layer_get_pixels(3),BYTES));
    assert(!memcmp(expected_water,w_get_water_map(),PIXELS));
    assert(!memcmp(expected_height,w_get_height_map(),PIXELS));
}
static void phase4_history(const uint8_t *original,size_t n) {
    phase4_assert_maps();
    size_t saved_n; uint8_t *saved=esenho_stroke_layer_export(3,&saved_n); assert(saved);
    assert(JNI(nativeUndo)(NULL,NULL));
    assert(!memcmp(cache,w_layer_get_pixels(3),BYTES));
    assert(!memcmp(cache_water,w_get_water_map(),PIXELS)); assert(!memcmp(cache_height,w_get_height_map(),PIXELS));
    size_t undo_n; uint8_t *undo=esenho_stroke_layer_export(3,&undo_n);
    assert(undo && undo_n==n && !memcmp(original,undo,n)); free(undo);
    assert(JNI(nativeRedo)(NULL,NULL)); phase4_assert_maps();
    esenho_stroke_recording_clear(); assert(esenho_stroke_layer_import(3,saved,saved_n));
    esenho_stroke_layer_select(3);
    size_t round_n; uint8_t *round=esenho_stroke_layer_export(3,&round_n);
    assert(round && round_n==saved_n && !memcmp(round,saved,round_n)); free(round);
    assert(esenho_stroke_edit(0,0,0,0)); phase4_assert_maps();
    free(saved);
}
static void phase4_edits(const char *label,const char *paint,const char *top) {
    /* Hidden strokes retain geometry and order; later wet/smudge strokes replay. */
    document_fixture(paint,top);
    size_t n; uint8_t *original=esenho_stroke_layer_export(3,&n); assert(original && original[4]==3);
    esenho_stroke_object_t *m=(esenho_stroke_object_t*)esenho_stroke_recording_get(1);
    m->hidden=1;
    phase4_expect_layer();
    assert(esenho_stroke_layer_import(3,original,n));
    assert(JNI(nativePushUndo)(NULL,NULL));
    assert(esenho_stroke_object_visible_set(1,0));
    assert(esenho_stroke_recording_count()==3 && esenho_stroke_recording_get(1)->hidden);
    assert(esenho_stroke_recording_get(1)->sample_count==15);
    phase4_history(original,n); free(original);
    printf("%s visibility: hidden-stroke reference, maps, history and EESO v3 round-trip identical\n",label);

    /* Move each of first/interior/last samples, including adjacent previous endpoint. */
    const int nodes[]={0,7,14};
    for(size_t c=0;c<3;c++) {
        document_fixture(paint,top); original=esenho_stroke_layer_export(3,&n); assert(original);
        int node=nodes[c]; float dx=6.25f,dy=-9.5f;
        m=(esenho_stroke_object_t*)esenho_stroke_recording_get(1);
        m->samples[node].x0+=dx; m->samples[node].y0+=dy;
        if(node==0) { m->samples[0].x1+=dx; m->samples[0].y1+=dy; }
        if((size_t)node+1<m->sample_count) { m->samples[node+1].x1+=dx; m->samples[node+1].y1+=dy; }
        phase4_expect_layer(); assert(esenho_stroke_layer_import(3,original,n));
        assert(JNI(nativePushUndo)(NULL,NULL));
        assert(esenho_stroke_edit_object(1,ESENHO_EDIT_NODE,dx,dy,node)==1);
        phase4_history(original,n); free(original);
    }
    printf("%s first/middle/last node: independently moved samples, maps, history and round-trip identical\n",label);

    /* Replacing a sampled stroke captures current brush, color, pressure and width. */
    document_fixture(paint,top);
    cache_layer();
    original=esenho_stroke_layer_export(3,&n); assert(original && original[4]==3);
    configure(top);
    void *current=malloc(w_brush_snapshot_size()); assert(current); w_brush_snapshot_capture(current);
    m=(esenho_stroke_object_t*)esenho_stroke_recording_get(1);
    const esenho_stroke_object_t *donor=esenho_stroke_recording_get(2);
    char tool_id[192]; strcpy(tool_id,donor->tool_id);
    float path[15*4];
    for(int i=0;i<15;i++) {
        path[i*4]=12+i*6.5f; path[i*4+1]=28+8*w_sinf(i*.4f);
        path[i*4+2]=.2f+i*.045f; path[i*4+3]=.4f+i*.06f;
        esenho_stroke_sample_t *p=&m->samples[i];
        memcpy(p->core,current,w_brush_snapshot_size()); p->host=donor->samples[0].host;
        p->x0=path[i*4]; p->y0=path[i*4+1];
        p->x1=path[(i?i-1:i)*4]; p->y1=path[(i?i-1:i)*4+1];
        p->color=0xffba4291; p->eraser=0; p->tilt_x=p->tilt_y=0;
        p->pressure=(int)lroundf(path[i*4+2]*1000);
        p->event_ns=p->render_ns=1000000000LL+i*8000000LL;
        reference_params(p,path[i*4+3],1);
    }
    strcpy(m->brush_id,donor->brush_id); strcpy(m->tool_id,donor->tool_id);
    m->surface=donor->surface; m->alpha_lock=donor->alpha_lock;
    phase4_expect_layer(); assert(esenho_stroke_layer_import(3,original,n));
    configure(top); w_brush_snapshot_restore(current,1);
    assert(JNI(nativePushUndo)(NULL,NULL));
    assert(esenho_stroke_path_add(3,path,15,1,NULL,0xffba4291)==1);
    assert(!strcmp(esenho_stroke_recording_get(1)->tool_id,tool_id));
    phase4_history(original,n); free(original); free(current);
    printf("%s stroke replacement: independent current-brush/color/pressure/width replay, maps, history and round-trip identical\n",label);

    /* Shape samples paint immediately and support ordinary object edits. */
    float path2[]={10,20,.5f,1,60,40,.7f,1};
    int added=esenho_stroke_path_add(3,path2,2,-1,NULL,0xff123456); assert(added>=0);
    assert(esenho_stroke_recording_get(added)->sample_count==2);
    assert(esenho_stroke_recording_get(added)->color==(int)0xff123456);
    uint8_t *saved=esenho_stroke_layer_export(3,&n); assert(saved && saved[4]==3);
    assert(!esenho_stroke_layer_import(3,saved,n-1));
    assert(esenho_stroke_edit_object(added,ESENHO_EDIT_NODE,1,1,0)==added);
    assert(esenho_stroke_recording_get(added)->samples[0].x0==11);
    assert(esenho_stroke_edit_object(added,ESENHO_EDIT_MOVE,2,3,0)==added);
    assert(esenho_stroke_edit_object(added,ESENHO_EDIT_DUPLICATE,0,0,0)==added+1);
    assert(esenho_stroke_recording_get(added+1)->sample_count==2);
    assert(esenho_stroke_edit_object(added+1,ESENHO_EDIT_DELETE,0,0,0)==-2);
    assert(esenho_stroke_layer_import(3,saved,n));
    assert(esenho_stroke_edit_object(added,ESENHO_EDIT_NODE,1,1,-1)==-1);
    float invalid_path[]={10,20,.5f,1,NAN,40,.7f,1};
    assert(esenho_stroke_path_add(3,invalid_path,2,added,NULL,0xff123456)==-1);
    size_t refused_n; uint8_t *refused=esenho_stroke_layer_export(3,&refused_n);
    assert(refused && refused_n==n && !memcmp(saved,refused,n)); free(refused);
    invalid_path[4]=60;
    assert(esenho_stroke_path_add(3,invalid_path,2,added,(float[]){10,0},0xff123456)==-1);
    refused=esenho_stroke_layer_export(3,&refused_n);
    assert(refused && refused_n==n && !memcmp(saved,refused,n)); free(refused);
    /* Raster checkpoints honestly flatten painted samples; they are never kept
     * as a second kind of unpainted geometry. */
    w_layer_get_pixels(3)[0]^=0xff;
    refused=esenho_stroke_layer_export(3,&refused_n); assert(refused); free(refused);
    assert(esenho_stroke_recording_get(added)->limitations&ESENHO_STROKE_FLATTENED);
    assert(esenho_stroke_edit_object(added,ESENHO_EDIT_NODE,1,1,0)==-1);
    free(saved);
}

/* Real old EESO layouts assembled independently from the v3 object body. */
static void phase4_old_payloads(const char *paint) {
    esenho_stroke_recording_clear(); empty_layer(3); configure(paint);
    stroke(0xff765432,40,0,0); cache_layer();
    size_t n; uint8_t *current=esenho_stroke_layer_export(3,&n); assert(current && current[4]==3);
    const size_t at=28+PIXELS*8; /* header/base/material maps/object count */
    assert(n>at+4);
    uint8_t *v1=malloc(n-4); assert(v1);
    memcpy(v1,current,at); v1[4]=1; memcpy(v1+at,current+at+4,n-at-4);
    assert(esenho_stroke_layer_import(3,v1,n-4));
    size_t round_n; uint8_t *round=esenho_stroke_layer_export(3,&round_n);
    assert(round && round_n==n && !memcmp(round,current,n)); free(round); free(v1);
    for(int empty=0;empty<2;empty++) {
        ep_io old={0}; ep_data(&old,current,at); old.data[4]=2;
        char id[]="legacy-path"; ep_string(&old,id,sizeof(id));
        char json[]="{\"id\":\"legacy-path\",\"closed\":false,\"nodes\":[{\"x\":10,\"y\":20},{\"x\":60,\"y\":40}]}";
        ep_u32(&old,strlen(json)); ep_data(&old,json,strlen(json));
        if(empty) {
            ep_io body={.data=current+at+4,.size=n-at-4,.reading=1};
            char brush[128],tool[192]; ep_string(&body,brush,sizeof(brush)); ep_string(&body,tool,sizeof(tool));
            size_t body_n=body.pos+48;
            ep_data(&old,current+at+4,body_n);
            memset(old.data+old.pos-4,0,4); /* v2 standalone geometry has no ink samples. */
        } else ep_data(&old,current+at+4,n-at-4);
        assert(!old.failed && esenho_stroke_layer_import(3,old.data,old.pos));
        const esenho_stroke_object_t *s=esenho_stroke_recording_get(0);
        assert(s && !strcmp(s->legacy_json,json));
        assert(esenho_stroke_layer_export(3,&round_n)==NULL); /* Never silently write old model. */
        float path[]={10,20,.4f,1,60,40,.8f,1};
        float times[]={0,73.5f};
        assert(esenho_stroke_path_add(3,path,2,0,times,0xff123456)==0);
        s=esenho_stroke_recording_get(0);
        assert(!s->legacy_json && !s->legacy_id[0] && s->sample_count==2);
        assert(s->samples[1].event_ns-s->samples[0].event_ns==73500000LL);
        round=esenho_stroke_layer_export(3,&round_n); assert(round && round[4]==3);
        assert(esenho_stroke_layer_import(3,round,round_n)); free(round); free(old.data);
    }
    /* v3/v4 retired flags load as visible, ordinary ink using the captured
     * brush/color. The source cache is deliberately blank, like the old files. */
    for(int rich=0;rich<=1;rich++) {
        esenho_stroke_recording_clear(); empty_layer(3); configure(paint);
        stroke(0xff765432,40,0,0); cache_layer();
        if(rich) assert(esenho_stroke_object_metadata_set(0,"old-stroke","{\"id\":\"old-stroke\",\"name\":\"Old stroke\"}"));
        size_t old_n; uint8_t *old=esenho_stroke_layer_export(3,&old_n); assert(old);
        old[at]=1; /* Independently write the retired on-disk bit. */
        memset(w_layer_get_pixels(3),0,BYTES); memset(w_get_water_map(),0,PIXELS); memset(w_get_height_map(),0,PIXELS);
        assert(esenho_stroke_layer_import(3,old,old_n));
        assert(!memcmp(cache,w_layer_get_pixels(3),BYTES));
        assert(!memcmp(cache_water,w_get_water_map(),PIXELS));
        assert(!memcmp(cache_height,w_get_height_map(),PIXELS));
        const esenho_stroke_object_t *migrated=esenho_stroke_recording_get(0);
        assert(migrated && migrated->color==(int)0xff765432 && !migrated->hidden);
        if(rich) {
            assert(strstr(migrated->object_json,"\"legacyStrokeMigration\":true"));
            assert(esenho_stroke_object_metadata_set(0,"old-stroke","{\"id\":\"old-stroke\",\"name\":\"Old stroke\"}"));
        }
        size_t migrated_n; uint8_t *converted=esenho_stroke_layer_export(3,&migrated_n); assert(converted && converted[at]==0);
        assert(esenho_stroke_layer_import(3,converted,migrated_n));
        assert(esenho_stroke_edit_object(0,ESENHO_EDIT_NODE,3,-2,7)==0);
        assert(memcmp(cache,w_layer_get_pixels(3),BYTES));
        free(converted); free(old);
    }
    /* The only default is provided by the editor at the compatibility boundary. */
    esenho_stroke_recording_clear(); empty_layer(3); configure(paint);
    stroke(0xff765432,40,0,0);
    esenho_stroke_object_t *no_color=(esenho_stroke_object_t*)esenho_stroke_recording_get(0);
    no_color->color=0;
    for(size_t i=0;i<no_color->sample_count;i++) no_color->samples[i].color=0;
    size_t no_color_n; uint8_t *old=esenho_stroke_layer_export(3,&no_color_n); assert(old); old[at]=1;
    memset(w_layer_get_pixels(3),0,BYTES); memset(w_get_water_map(),0,PIXELS); memset(w_get_height_map(),0,PIXELS);
    esenho_stroke_migration_defaults(0xffaabbcc);
    esenho_stroke_recording_enable(0);
    assert(esenho_stroke_layer_import(3,old,no_color_n));
    assert(!esenho_stroke_recording_enabled());
    esenho_stroke_recording_enable(1);
    const esenho_stroke_object_t *fallback=esenho_stroke_recording_get(0);
    assert(fallback->color==(int)0xffaabbcc);
    for(size_t i=0;i<fallback->sample_count;i++) assert(fallback->samples[i].color==(int)0xffaabbcc);
    assert(esenho_stroke_edit_object(0,ESENHO_EDIT_NODE,1,1,7)==0);
    esenho_stroke_migration_defaults(0xff000000); free(old);
    free(current);
    puts("EESO v1-v4 migration: old geometry and retired flags become ordinary inked editable strokes");
}

static void phase4_legacy_node(const char *paint) {
    esenho_stroke_recording_clear(); empty_layer(3); configure(paint);
    stroke(0xff765432,40,0,0); select_brush("particle_spray");
    stroke(0xffbc3421,45,1,0); cache_layer();
    size_t n; uint8_t *original=esenho_stroke_layer_export(3,&n); assert(original);
    esenho_stroke_object_t *s=(esenho_stroke_object_t*)esenho_stroke_recording_get(1);
    s->samples[7].x1+=5; s->samples[7].y1-=6;
    s->samples[8].x0+=5; s->samples[8].y0-=6;
    phase4_expect_layer(); assert(esenho_stroke_layer_import(3,original,n));
    assert(JNI(nativePushUndo)(NULL,NULL));
    assert(esenho_stroke_edit_object(1,ESENHO_EDIT_NODE,5,-6,7)==1);
    phase4_history(original,n); free(original);
    puts("Particle Spray node: legacy endpoint ordering, deterministic timing, maps, history and round-trip identical");
}

static void first_stroke_history(const char *wet) {
    esenho_stroke_recording_clear(); esenho_stroke_recording_enable(1);
    empty_layer(3); configure(wet);
    memset(w_get_water_map(),23,PIXELS); memset(w_get_height_map(),17,PIXELS);
    assert(JNI(nativePushUndo)(NULL,NULL));
    stroke(0xffe28016,30,0,0);
    cache_layer();
    assert(JNI(nativeUndo)(NULL,NULL));
    assert(esenho_stroke_recording_count()==0);
    for(int i=0;i<PIXELS;i++) {
        assert(w_layer_get_pixels(3)[i]==0);
        assert(w_get_water_map()[i]==23 && w_get_height_map()[i]==17);
    }
    assert(JNI(nativeRedo)(NULL,NULL));
    assert(esenho_stroke_recording_count()==1);
    assert(!memcmp(cache,w_layer_get_pixels(3),BYTES));
    assert(!memcmp(cache_water,w_get_water_map(),PIXELS));
    assert(!memcmp(cache_height,w_get_height_map(),PIXELS));
    puts("First-stroke undo/redo restores the pre-object raster and material maps");
}
static void replay_benchmark(const char *spec) {
    esenho_stroke_recording_clear(); empty_layer(3); configure(spec);
    for(int i=0;i<64;i++) {
        float y=10.f+i;
        sample(0,10,y,10,y,0xff123456,0,0);
        for(int j=1;j<=14;j++) sample(j==14?2:1,10+j*7.f,y,10+(j-1)*7.f,y,0xff123456,0,j);
    }
    assert(esenho_stroke_recording_count()==64);
    assert(esenho_stroke_edit(31,0,2,1));
    printf("Full-layer replay benchmark: %dx%d, 64 objects, 960 samples, %.3f ms\n",get_width(),get_height(),JNI(nativeStrokeReplayMillis)(NULL,NULL));
    size_t n; uint8_t *baseline=esenho_stroke_layer_export(3,&n); assert(baseline);
    const int actions[]={ESENHO_EDIT_RECOLOR,ESENHO_EDIT_SCALE,ESENHO_EDIT_ORDER,ESENHO_EDIT_DUPLICATE,ESENHO_EDIT_PARAMS};
    const char *names[]={"recolor","scale","reorder","duplicate","params"};
    size_t pixels=(size_t)get_width()*get_height();
    uint32_t *bitmap=malloc(pixels*4); assert(bitmap); memcpy(bitmap,w_layer_get_pixels(3),pixels*4);
    for(int i=0;i<5;i++) {
        memcpy(w_layer_get_pixels(3),bitmap,pixels*4);
        assert(esenho_stroke_layer_import(3,baseline,n)); esenho_stroke_layer_select(3);
        assert(esenho_stroke_edit_object(31,actions[i],actions[i]==ESENHO_EDIT_ORDER?1:1.2f,.75f,0xff45ab91)>=0);
        printf("Phase 3 benchmark %s: %dx%d, %zu replayed objects, %.3f ms\n",names[i],get_width(),get_height(),esenho_stroke_recording_count(),JNI(nativeStrokeReplayMillis)(NULL,NULL));
    }
    for(int action=0;action<3;action++) {
        memcpy(w_layer_get_pixels(3),bitmap,pixels*4);
        assert(esenho_stroke_layer_import(3,baseline,n)); esenho_stroke_layer_select(3);
        if(action==0) assert(esenho_stroke_object_visible_set(31,0));
        if(action==1) assert(esenho_stroke_edit_object(31,ESENHO_EDIT_NODE,3,-2,7)==31);
        if(action==2) {
            float path[15*4]; const esenho_stroke_object_t *s=esenho_stroke_recording_get(31);
            for(int j=0;j<15;j++) {
                path[j*4]=s->samples[j].x0; path[j*4+1]=s->samples[j].y0;
                path[j*4+2]=s->samples[j].pressure/1000.f; path[j*4+3]=1;
            }
            configure(spec);
            assert(esenho_stroke_path_add(3,path,15,31,NULL,0xff45ab91)==31);
        }
        printf("Phase 4 benchmark %s: %dx%d, %d ink objects / %d samples, %.3f ms\n",
            action==0?"visibility":action==1?"node":"replace-stroke",get_width(),get_height(),
            action==0?63:64,action==0?945:960,JNI(nativeStrokeReplayMillis)(NULL,NULL));
    }
    free(bitmap); free(baseline);
}



extern void JNI(nativeLayerSelect)(JNIEnv*,jobject,jint);
extern jint JNI(nativeLayerAdd)(JNIEnv*,jobject);
extern void JNI(nativeLayerDelete)(JNIEnv*,jobject,jint);
extern void JNI(nativeStrokeObjectsEnable)(JNIEnv*,jobject,jboolean);
extern int32_t get_width(void);
extern int32_t get_height(void);
static void base_and_layers(const char *spec) {
    esenho_stroke_recording_clear(); esenho_stroke_recording_enable(1);
    empty_layer(3);
    /* Raster paint + wet/relief before the first recorded object is immutable. */
    for(int i=0;i<PIXELS;i++) w_layer_get_pixels(3)[i]=0xff706050;
    memset(w_get_water_map(),23,PIXELS); memset(w_get_height_map(),17,PIXELS);
    configure(spec); stroke(0xffe28016,30,0,0);
    size_t n; uint8_t *saved=esenho_stroke_layer_export(3,&n); assert(saved);
    assert(esenho_stroke_edit(0,1,0,0));
    for(int i=0;i<PIXELS;i++) {
        assert(w_layer_get_pixels(3)[i]==0xff706050);
        assert(w_get_water_map()[i]==23 && w_get_height_map()[i]==17);
    }
    /* Switching layers keeps independent material maps. */
    int other=w_layer_add();
    JNI(nativeLayerSelect)(NULL,NULL,other);
    for(int i=0;i<PIXELS;i++) assert(!w_get_water_map()[i] && !w_get_height_map()[i]);
    stroke(0xff123456,40,0,0);
    JNI(nativeLayerSelect)(NULL,NULL,3);
    for(int i=0;i<PIXELS;i++) assert(w_get_water_map()[i]==23 && w_get_height_map()[i]==17);
    assert(esenho_stroke_layer_import(3,saved,n)); free(saved);
    assert(esenho_stroke_edit(1,0,1,1)); /* other layer object remains indexed first */
    JNI(nativeLayerSelect)(NULL,NULL,other);
    assert(esenho_stroke_edit(0,1,0,0));
    for(int i=0;i<PIXELS;i++) assert(!w_get_water_map()[i] && !w_get_height_map()[i]);
    JNI(nativeLayerSelect)(NULL,NULL,3); w_layer_delete(other); esenho_stroke_layer_forget(other);
    memcpy(cache,w_layer_get_pixels(3),BYTES);
    assert(JNI(nativePushUndo)(NULL,NULL));
    JNI(nativeStrokeObjectsEnable)(NULL,NULL,0);
    assert(!esenho_stroke_recording_count() && !memcmp(cache,w_layer_get_pixels(3),BYTES));
    configure(spec); stroke(0xffabcdef,60,0,0);
    assert(!esenho_stroke_recording_count() && !esenho_stroke_recording_bytes());
    assert(memcmp(cache,w_layer_get_pixels(3),BYTES));
    cache_layer();
    JNI(nativeStrokeObjectsEnable)(NULL,NULL,1);
    stroke(0xff123456,70,0,0);
    assert(esenho_stroke_recording_count()==1 && esenho_stroke_edit(0,1,0,0));
    assert(!memcmp(cache,w_layer_get_pixels(3),BYTES));
    assert(!memcmp(cache_water,w_get_water_map(),PIXELS));
    assert(!memcmp(cache_height,w_get_height_map(),PIXELS));
    assert(JNI(nativeUndo)(NULL,NULL) && !esenho_stroke_recording_count());
    puts("Nonempty raster/material base, independent layer maps, OFF raster painting, re-enable base and flatten/history passed");
}

static void layer_lifecycle(const char *spec) {
    esenho_stroke_recording_clear(); empty_layer(3); configure(spec);
    memset(w_get_water_map(),23,PIXELS); memset(w_get_height_map(),17,PIXELS);
    int other=JNI(nativeLayerAdd)(NULL,NULL);
    assert(other>=0 && other!=3);
    for(int i=0;i<PIXELS;i++) assert(!w_get_water_map()[i] && !w_get_height_map()[i]);
    stroke(0xff123456,40,0,0);
    JNI(nativeLayerDelete)(NULL,NULL,other);
    assert(!esenho_stroke_recording_count());
    for(int i=0;i<PIXELS;i++) assert(w_get_water_map()[i]==23 && w_get_height_map()[i]==17);
    other=JNI(nativeLayerAdd)(NULL,NULL);
    assert(!esenho_stroke_recording_count());
    for(int i=0;i<PIXELS;i++) assert(!w_get_water_map()[i] && !w_get_height_map()[i]);
    stroke(0xff123456,40,0,0);
    /* Map-only changes must be consolidated before switching away, too. */
    w_get_water_map()[0]=99;
    JNI(nativeLayerSelect)(NULL,NULL,3);
    assert(esenho_stroke_recording_get(0)->limitations&ESENHO_STROKE_RASTER_CHANGE);
    JNI(nativeLayerDelete)(NULL,NULL,other);
    puts("JNI layer add/delete/reused slots preserve independent maps and detect map-only raster changes");
}

static void portable_process(const char *path,int writing,const char *paint,const char *wet) {
    FILE *file=fopen(path,writing?"wb":"rb"); assert(file);
    if(writing) {
        document_fixture(paint,wet);
        size_t n; uint8_t *data=esenho_stroke_layer_export(3,&n); assert(data);
        uint32_t len=(uint32_t)n;
        assert(fwrite(&len,4,1,file)==1 && fwrite(data,1,n,file)==n); free(data);
        assert(fwrite(cache,1,BYTES,file)==BYTES);
        assert(esenho_stroke_edit(1,1,0,0));
        assert(fwrite(w_layer_get_pixels(3),1,BYTES,file)==BYTES);
        assert(fwrite(w_get_water_map(),1,PIXELS,file)==PIXELS);
        assert(fwrite(w_get_height_map(),1,PIXELS,file)==PIXELS);
    } else {
        /* Deliberately allocate assets in another order in a fresh process. */
        w_texture_find_or_create("wood"); w_shape_find_or_create("star");
        uint32_t n=0; assert(fread(&n,4,1,file)==1 && n<1000000);
        uint8_t *data=malloc(n); assert(data && fread(data,1,n,file)==n);
        assert(fread(w_layer_get_pixels(3),1,BYTES,file)==BYTES);
        assert(fread(expected,1,BYTES,file)==BYTES);
        assert(fread(expected_water,1,PIXELS,file)==PIXELS);
        assert(fread(expected_height,1,PIXELS,file)==PIXELS);
        assert(esenho_stroke_layer_import(3,data,n)); free(data);
        esenho_stroke_layer_select(3);
        assert(esenho_stroke_edit(1,1,0,0));
        assert(!memcmp(expected,w_layer_get_pixels(3),BYTES));
        assert(!memcmp(expected_water,w_get_water_map(),PIXELS));
        assert(!memcmp(expected_height,w_get_height_map(),PIXELS));
        puts("Cold-process portable load/delete: identical pixels/material maps with reordered asset slots");
    }
    if(writing) {
        document_fixture(paint,wet);
        assert(esenho_stroke_edit_object(1,ESENHO_EDIT_RECOLOR,0,0,0xff123456)==1);
        assert(esenho_stroke_edit_object(2,ESENHO_EDIT_NODE,2,-3,7)==2);
        size_t n; uint8_t *data=esenho_stroke_layer_export(3,&n); assert(data && data[4]==3);
        uint32_t len=(uint32_t)n;
        assert(fwrite(&len,4,1,file)==1 && fwrite(data,1,n,file)==n); free(data);
        assert(fwrite(w_layer_get_pixels(3),1,BYTES,file)==BYTES);
        assert(fwrite(w_get_water_map(),1,PIXELS,file)==PIXELS);
        assert(fwrite(w_get_height_map(),1,PIXELS,file)==PIXELS);
    } else {
        uint32_t n; assert(fread(&n,4,1,file)==1 && n<1000000);
        uint8_t *data=malloc(n); assert(data && fread(data,1,n,file)==n);
        assert(fread(expected,1,BYTES,file)==BYTES);
        assert(fread(expected_water,1,PIXELS,file)==PIXELS);
        assert(fread(expected_height,1,PIXELS,file)==PIXELS);
        memcpy(w_layer_get_pixels(3),expected,BYTES);
        assert(esenho_stroke_layer_import(3,data,n)); esenho_stroke_layer_select(3);
        assert(esenho_stroke_recording_get(1)->color==(int)0xff123456);
        assert(esenho_stroke_recording_get(1)->sample_count==15);
        size_t round_n; uint8_t *round=esenho_stroke_layer_export(3,&round_n);
        assert(round && n==round_n && !memcmp(round,data,n)); free(round); free(data);
        assert(esenho_stroke_edit(0,0,0,0)); phase4_assert_maps();
        puts("Cold-process recolored stroke + moved nodes: EESO v3 bytes, pixels and material maps identical");
    }
    fclose(file);
}

static void phase4_original_appearance(const char *paint,const char *other) {
    esenho_stroke_recording_clear(); empty_layer(3); configure(paint);
    stroke(0xff4279ab,40,0,1);
    assert(esenho_stroke_object_metadata_set(0,"original-appearance","{\"id\":\"original-appearance\",\"useNativeAppearance\":true}"));
    const esenho_stroke_object_t *source=esenho_stroke_recording_get(0);
    size_t count=source->sample_count; float *path=malloc(count*4*sizeof(float)); assert(path);
    for(size_t i=0;i<count;i++) {
        path[i*4]=source->samples[i].x0+6; path[i*4+1]=source->samples[i].y0-4;
        path[i*4+2]=source->samples[i].pressure/1000.f; path[i*4+3]=1;
    }
    cache_layer(); size_t n; uint8_t *original=esenho_stroke_layer_export(3,&n); assert(original);
    assert(esenho_stroke_edit_object(0,ESENHO_EDIT_MOVE,6,-4,0)==0);
    memcpy(expected,w_layer_get_pixels(3),BYTES); memcpy(expected_water,w_get_water_map(),PIXELS); memcpy(expected_height,w_get_height_map(),PIXELS);
    restore_cache(); assert(esenho_stroke_layer_import(3,original,n));
    configure(other); JNI(nativeBrushSetSize)(NULL,NULL,99); JNI(nativeBrushSetParam)(NULL,NULL,2,12);
    assert(JNI(nativePushUndo)(NULL,NULL)); assert(esenho_stroke_path_set(0,path,count));
    phase4_assert_maps();
    assert(!strcmp(esenho_stroke_recording_get(0)->brush_id,"parametric"));
    assert(JNI(nativeUndo)(NULL,NULL) && !memcmp(cache,w_layer_get_pixels(3),BYTES));
    assert(JNI(nativeRedo)(NULL,NULL)); phase4_assert_maps();
    free(path); free(original);
    puts("Original per-sample appearance survives attaching curves and geometry resampling after active brush changes");
}

static void phase4_native_paints(const char *paint) {
    const float points[]={10,20,600,0,60,25,800,1,60,25,800,2,20,60,700,0,100,65,500,1,100,65,500,2};
    const int changes[]={0,1,12,0,2,80,0,4,70,0,5,12,0,15,0,0,39,1,0,40,1,3,1,18,3,5,200};
    uint32_t base[PIXELS]; uint8_t water[PIXELS],height[PIXELS];
    for(int y=0;y<HEIGHT;y++) for(int x=0;x<WIDTH;x++) {
        int i=y*WIDTH+x; base[i]=0xff000000u|((x*2)<<16)|((y*2)<<8)|(x+y); water[i]=(x+y)%24; height[i]=(x*3+y)%20;
    }
    int checked=0,segment=0,legacy=0;
    for(int k=0;k<native_get_brush_count();k++) {
        const native_brush_t *brush=native_get_brush(k);
        if(!brush || (!brush->render_segment && !brush->render_dab)) continue;
        esenho_stroke_recording_clear(); esenho_stroke_recording_enable(1); empty_layer(3); configure(paint);
        memcpy(w_layer_get_pixels(3),base,BYTES); memcpy(w_get_water_map(),water,PIXELS); memcpy(w_get_height_map(),height,PIXELS);
        select_brush(brush->id);
        float path[]={10,20,1,1,100,65,1,1};
        assert(esenho_stroke_path_add(3,path,2,-1,NULL,0xff123456)==0);
        if(!esenho_stroke_paint_set(0,points,6,changes,sizeof(changes)/sizeof(*changes),0xff123456,1234,0,0)) {
            fprintf(stderr,"Prepared native brush refused: %s\n",brush->id); assert(0);
        }
        assert(esenho_stroke_recording_get(0)->prepared);
        memcpy(expected,w_layer_get_pixels(3),BYTES); memcpy(expected_water,w_get_water_map(),PIXELS); memcpy(expected_height,w_get_height_map(),PIXELS);
        size_t n; uint8_t *saved=esenho_stroke_layer_export(3,&n); assert(saved && saved[4]==4);
        int target=w_layer_add(); empty_layer(target);
        memcpy(w_layer_get_pixels(target),base,BYTES); memcpy(w_get_water_map(),water,PIXELS); memcpy(w_get_height_map(),height,PIXELS);
        assert(esenho_stroke_recording_replay(0,target));
        if(memcmp(expected,w_layer_get_pixels(target),BYTES) || memcmp(expected_water,w_get_water_map(),PIXELS) || memcmp(expected_height,w_get_height_map(),PIXELS)) {
            fprintf(stderr,"Prepared native replay mismatch: %s\n",brush->id); assert(0);
        }
        w_layer_select(3); w_layer_delete(target);
        memcpy(w_layer_get_pixels(3),expected,BYTES); memcpy(w_get_water_map(),expected_water,PIXELS); memcpy(w_get_height_map(),expected_height,PIXELS);
        assert(esenho_stroke_layer_import(3,saved,n)); free(saved);
        assert(esenho_stroke_edit_object(0,ESENHO_EDIT_MOVE,0,0,0)==0); phase4_assert_maps();
        if(brush->render_segment) segment++; else legacy++;
        checked++;
    }
    printf("Prepared native kernel matrix: %d isolated kernels (%d segment, %d dab), full RGBA/water/height fresh replay and v4 reload passed\n",checked,segment,legacy);
}

extern void JNI(nativeBrushSetProceduralSpacing)(JNIEnv*,jobject,jfloat);
static void phase4_prepared_paint(const char *paint) {
    const float points[]={10,20,600,0,60,25,800,1,60,25,800,2,20,60,700,0,100,65,500,1,100,65,500,2};
    const int changes[]={0,1,8,0,2,100,0,5,5,1,1,18,3,1,5,3,2,50};
    esenho_stroke_recording_clear(); empty_layer(3); configure(paint);
    JNI(nativeSetStrokeReplay)(NULL,NULL,1); JNI(nativeSetSurface)(NULL,NULL,0);
    JNI(nativeBrushSetProceduralSpacing)(NULL,NULL,.05f);
    JNI(nativeBrushSetParam)(NULL,NULL,5,5);
    for(int i=0;i<6;i++) {
        if(i==0 || i==3) {
            w_brush_set_seed(1234);
            JNI(nativeBrushSetSize)(NULL,NULL,i==0?8:5);
            JNI(nativeBrushSetParam)(NULL,NULL,2,i==0?100:50);
            JNI(nativeBrushSetProceduralOpacity)(NULL,NULL,i==0?1:.5f);
        }
        if(i==1) JNI(nativeBrushSetSize)(NULL,NULL,18);
        const float *v=points+i*4,*previous=i && v[3]!=0?points+(i-1)*4:v;
        JNI(nativeStrokeExt)(NULL,NULL,(int)v[3],v[0],v[1],previous[0],previous[1],0xff123456,0,(int)v[2],0,0);
    }
    memcpy(expected,w_layer_get_pixels(3),BYTES);
    memcpy(expected_water,w_get_water_map(),PIXELS); memcpy(expected_height,w_get_height_map(),PIXELS);
    esenho_stroke_recording_clear(); empty_layer(3); configure(paint);
    float path[]={10,20,1,1,100,65,1,1};
    assert(esenho_stroke_path_add(3,path,2,-1,NULL,0xff123456)==0);
    assert(esenho_stroke_object_metadata_set(0,"compound-paint","{\"id\":\"compound-paint\",\"applyMode\":\"BRUSH_FILL\"}"));
    memcpy(before,w_layer_get_pixels(3),BYTES);
    assert(JNI(nativePushUndo)(NULL,NULL));
    assert(esenho_stroke_paint_set(0,points,6,changes,sizeof(changes)/sizeof(*changes),0xff123456,1234,0,0));
    phase4_assert_maps();
    size_t n; uint8_t *saved=esenho_stroke_layer_export(3,&n); assert(saved && saved[4]==4);
    assert(esenho_stroke_layer_import(3,saved,n));
    assert(esenho_stroke_edit_object(0,ESENHO_EDIT_MOVE,0,0,0)==0); phase4_assert_maps();
    assert(JNI(nativeUndo)(NULL,NULL)); assert(!memcmp(before,w_layer_get_pixels(3),BYTES));
    assert(JNI(nativeRedo)(NULL,NULL)); phase4_assert_maps();
    /* A wide brush can spill beyond a hatch centerline. Polygon clipping applies
     * to color AND material changes and survives a fresh ordered replay. */
    float clip[]={30,0,50,0,50,HEIGHT,30,HEIGHT}; uint32_t end[]={4};
    assert(esenho_stroke_region_set(0,clip,4,end,1,0,4,0,NULL,0,0));
    for(int y=0;y<HEIGHT;y++) for(int x=0;x<WIDTH;x++) {
        int at=y*WIDTH+x;
        assert(w_layer_get_pixels(3)[at]==(x>=30 && x<50?expected[at]:0));
        assert(w_get_water_map()[at]==(x>=30 && x<50?expected_water[at]:0));
        assert(w_get_height_map()[at]==(x>=30 && x<50?expected_height[at]:0));
    }
    memcpy(edited,w_layer_get_pixels(3),BYTES);
    assert(esenho_stroke_edit_object(0,ESENHO_EDIT_MOVE,0,0,0)==0); assert(!memcmp(edited,w_layer_get_pixels(3),BYTES));
    free(saved);
    puts("Prepared compound paint: independent live-stroke reference, per-sample appearance, multiple contours, hatch clipping, v4 reload and history passed");
}

static int reference_region_contains(const float *xy,const uint32_t *ends,int contours,int even_odd,float x,float y) {
    int winding=0,parity=0,start=0;
    for(int c=0;c<contours;c++) {
        int end=ends[c];
        for(int i=start,j=end-1;i<end;j=i++) {
            float ax=xy[j*2],ay=xy[j*2+1],bx=xy[i*2],by=xy[i*2+1];
            if((ay>y)!=(by>y) && ax+(y-ay)*(bx-ax)/(by-ay)>x) { winding+=by>ay?1:-1; parity^=1; }
        }
        start=end;
    }
    return even_odd?parity:winding!=0;
}
static void phase4_fractional_regions(const char *paint) {
    const float xy[]={9.2f,7.7f,105.4f,22.1f,48.8f,86.3f,30.4f,30.2f,55.5f,30.4f,45.9f,60.6f};
    const uint32_t ends[]={3,6}; float path[]={9.2f,7.7f,1,1,105.4f,22.1f,1,1,48.8f,86.3f,1,1};
    esenho_stroke_recording_clear(); empty_layer(3); configure(paint);
    assert(esenho_stroke_path_add(3,path,3,-1,NULL,0xff123456)==0);
    for(int even=0;even<=1;even++) {
        assert(esenho_stroke_region_set(0,xy,6,ends,2,even,2,0xff112233,NULL,0,0));
        for(int y=0;y<HEIGHT;y++) for(int x=0;x<WIDTH;x++) {
            int coverage=0;
            for(int sy=0;sy<4;sy++) for(int sx=0;sx<4;sx++) coverage+=reference_region_contains(xy,ends,2,even,x+(sx+.5f)/4,y+(sy+.5f)/4);
            uint32_t alpha=255u*coverage/16,expected_pixel=alpha?(alpha<<24)|0x112233u:0;
            assert(w_layer_get_pixels(3)[y*WIDTH+x]==expected_pixel);
        }
    }
    puts("Fractional compound fill: independent point-in-polygon coverage matches scanline rasterization for winding/even-odd paths");
}

extern jboolean JNI(nativeApplyFilter)(JNIEnv*,jobject,jstring,jint,jint);
static void phase4_regions(const char *paint,const char *wet) {
    esenho_stroke_recording_clear(); esenho_stroke_recording_enable(1); empty_layer(3); configure(paint);
    float path[]={10,10,1,1,80,10,1,1,80,80,1,1,10,80,1,1,10,10,1,1};
    float xy[]={10,10,80,10,80,80,10,80,30,30,50,30,50,50,30,50};
    uint32_t ends[]={4,8};
    assert(esenho_stroke_path_add(3,path,5,-1,NULL,0xff123456)==0);
    const char *json="{\"id\":\"filled-area\",\"closed\":true,\"appearance\":{\"color\":123},\"dynamics\":{\"pressure\":\"SPEED\"},\"widthProfile\":[[0,0.5],[1,1]],\"folderId\":\"objects\"}";
    assert(esenho_stroke_object_metadata_set(0,"filled-area",json));
    memcpy(before,w_layer_get_pixels(3),BYTES);
    assert(JNI(nativePushUndo)(NULL,NULL));
    assert(esenho_stroke_region_set(0,xy,8,ends,2,1,2,0xff112233,NULL,0,0));
    for(int y=0;y<HEIGHT;y++) for(int x=0;x<WIDTH;x++) {
        int inside=x>=10 && x<80 && y>=10 && y<80 && !(x>=30 && x<50 && y>=30 && y<50);
        assert(w_layer_get_pixels(3)[y*WIDTH+x]==(inside?0xff112233u:0));
        assert(!w_get_water_map()[y*WIDTH+x] && !w_get_height_map()[y*WIDTH+x]);
    }
    memcpy(edited,w_layer_get_pixels(3),BYTES);
    size_t n; uint8_t *filled=esenho_stroke_layer_export(3,&n); assert(filled && filled[4]==4);
    assert(esenho_stroke_layer_import(3,filled,n));
    size_t rn; uint8_t *round=esenho_stroke_layer_export(3,&rn); assert(round && rn==n && !memcmp(round,filled,n)); free(round);
    assert(!strcmp(esenho_stroke_recording_get(0)->object_json,json));
    assert(JNI(nativeUndo)(NULL,NULL));
    assert(!memcmp(before,w_layer_get_pixels(3),BYTES));
    assert(!strcmp(esenho_stroke_recording_get(0)->object_json,json));
    assert(JNI(nativeRedo)(NULL,NULL)); assert(!memcmp(edited,w_layer_get_pixels(3),BYTES));
    assert(!esenho_stroke_region_set(0,xy,8,ends,2,1,3,0,"missing-filter",1,2));
    uint32_t invalid_ends[]={4,9};
    assert(!esenho_stroke_region_set(0,xy,8,invalid_ends,2,1,2,0,NULL,0,0));
    assert(!esenho_stroke_object_metadata_set(0,"bad id",json));
    round=esenho_stroke_layer_export(3,&rn); assert(round && rn==n && !memcmp(round,filled,n)); free(round); free(filled);

    /* Neighborhood filters run on the entire ordered input, then composite only
     * the editable area. Pixels outside the area contribute to the blur. */
    float lens_xy[]={8,8,65,8,65,63,8,63,25,25,40,25,40,45,25,45};
    assert(esenho_stroke_path_add(3,path,5,-1,NULL,0xff123456)==1);
    assert(esenho_stroke_object_metadata_set(1,"lens-area","{\"id\":\"lens-area\",\"applyMode\":\"LENS_FILTER\"}"));
    assert(esenho_stroke_object_visible_set(1,0));
    memcpy(before,w_layer_get_pixels(3),BYTES);
    assert(JNI(nativeApplyFilter)(&test_env,NULL,(jstring)"blur",60,0));
    memcpy(expected,w_layer_get_pixels(3),BYTES); memcpy(w_layer_get_pixels(3),before,BYTES);
    assert(JNI(nativePushUndo)(NULL,NULL));
    assert(esenho_stroke_region_set(1,lens_xy,8,ends,2,1,3,0,"blur",60,0));
    assert(esenho_stroke_object_visible_set(1,1));
    for(int y=0;y<HEIGHT;y++) for(int x=0;x<WIDTH;x++) {
        int at=y*WIDTH+x,inside=x>=8 && x<65 && y>=8 && y<63 && !(x>=25 && x<40 && y>=25 && y<45);
        assert(w_layer_get_pixels(3)[at]==(inside?expected[at]:before[at]));
    }
    memcpy(edited,w_layer_get_pixels(3),BYTES);
    assert(JNI(nativeUndo)(NULL,NULL) && !memcmp(before,w_layer_get_pixels(3),BYTES));
    assert(JNI(nativeRedo)(NULL,NULL) && !memcmp(edited,w_layer_get_pixels(3),BYTES));
    assert(esenho_stroke_object_visible_set(1,0)); assert(!memcmp(before,w_layer_get_pixels(3),BYTES));
    assert(esenho_stroke_object_visible_set(1,1)); assert(!memcmp(edited,w_layer_get_pixels(3),BYTES));
    assert(esenho_stroke_edit_object(1,ESENHO_EDIT_MOVE,3,2,0)==1);
    assert(esenho_stroke_recording_get(1)->region_xy[0]==11 && esenho_stroke_recording_get(1)->region_xy[1]==10);
    assert(esenho_stroke_edit_object(1,ESENHO_EDIT_MOVE,-3,-2,0)==1);
    assert(!memcmp(edited,w_layer_get_pixels(3),BYTES));
    assert(esenho_stroke_edit_object(0,ESENHO_EDIT_RECOLOR,0,0,0xffaabbcc)==0);
    assert(memcmp(edited,w_layer_get_pixels(3),BYTES));
    configure(wet); stroke(0xff557799,45,0,0);
    cache_layer(); phase4_expect_layer(); phase4_assert_maps();
    size_t saved_n; uint8_t *saved=esenho_stroke_layer_export(3,&saved_n); assert(saved && saved[4]==4);
    assert(esenho_stroke_layer_import(3,saved,saved_n));
    assert(esenho_stroke_edit_object(0,ESENHO_EDIT_MOVE,0,0,0)==0); phase4_assert_maps(); free(saved);
    int copy=esenho_stroke_edit_object(0,ESENHO_EDIT_DUPLICATE,0,0,0); assert(copy==1);
    assert(strcmp(esenho_stroke_recording_get(0)->object_id,esenho_stroke_recording_get(1)->object_id));
    assert(esenho_stroke_recording_get(0)->region_xy!=esenho_stroke_recording_get(1)->region_xy);
    assert(esenho_stroke_recording_get(0)->object_json!=esenho_stroke_recording_get(1)->object_json);
    assert(esenho_stroke_edit_object(copy,ESENHO_EDIT_DELETE,0,0,0)==-2); phase4_assert_maps();
    /* Alpha lock is captured when materializing, including transparent boundary
     * neighbors of an alpha-changing filter. */
    cache_layer();
    int locked=esenho_stroke_path_add(3,path,5,-1,NULL,0xff123456); assert(locked>=0);
    w_layer_set_alpha_lock(3,1);
    assert(esenho_stroke_region_set(locked,xy,8,ends,2,1,3,0,"blur",75,0));
    for(int i=0;i<PIXELS;i++) assert((w_layer_get_pixels(3)[i]&0xff000000u)==(cache[i]&0xff000000u));
    assert(esenho_stroke_region_set(locked,xy,8,ends,2,1,2,0xffabcdef,NULL,0,0));
    for(int i=0;i<PIXELS;i++) assert((w_layer_get_pixels(3)[i]&0xff000000u)==(cache[i]&0xff000000u));
    w_layer_set_alpha_lock(3,0);
    puts("Recorded compound fill/lens: independent pixels, full-neighborhood blur, holes, visibility, edits, later wet replay, metadata, v4 reload, refusal and undo/redo passed");
}

static void phase5_export(const char *paint,const char *top) {
    document_fixture(paint,top);
    size_t log_n; uint8_t *log=esenho_stroke_layer_export(3,&log_n); assert(log);
    uint32_t *frame=malloc(BYTES*16); assert(frame);
    uint64_t version=w_display_version();
    assert(esenho_stroke_export_count()==3);
    for(int prefix=0;prefix<=3;prefix++) {
        assert(esenho_stroke_export_frame(100,prefix,frame,PIXELS));
        if(prefix==0) for(int i=0;i<PIXELS;i++)assert(frame[i]==0);
        if(prefix==3) {
            for(int i=0;i<PIXELS;i++)assert(frame[i]==((cache[i]>>24)?cache[i]:0));
        }
        assert(!memcmp(cache,w_layer_get_pixels(3),BYTES));
        assert(!memcmp(cache_water,w_get_water_map(),PIXELS));
        assert(!memcmp(cache_height,w_get_height_map(),PIXELS));
        assert(w_layer_get_active()==3 && get_width()==WIDTH && get_height()==HEIGHT);
        assert(w_display_version()==version);
    }
    for(int scale=50;scale<=400;scale*=2) {
        size_t n=(WIDTH*scale/100)*(HEIGHT*scale/100);
        assert(esenho_stroke_export_frame(scale,-1,frame,n));
        assert(!memcmp(cache,w_layer_get_pixels(3),BYTES));
    }
    assert(!esenho_stroke_export_frame(100,4,frame,PIXELS));
    assert(!esenho_stroke_export_frame(401,0,frame,PIXELS));
    assert(!esenho_stroke_export_frame(100,0,frame,PIXELS-1));
    size_t after_n; uint8_t *after=esenho_stroke_layer_export(3,&after_n);
    assert(after && after_n==log_n && !memcmp(after,log,log_n));free(after);
    /* An external raster edit becomes an export checkpoint without changing log. */
    w_layer_get_pixels(3)[0]=0x80aabbcc;
    assert(esenho_stroke_export_count()==0);
    assert(esenho_stroke_export_frame(100,-1,frame,PIXELS));
    assert(frame[0]==0x80aabbcc);
    w_layer_get_pixels(3)[0]=cache[0];
    after=esenho_stroke_layer_export(3,&after_n);
    assert(after && after_n==log_n && !memcmp(after,log,log_n));free(after);
    free(log);free(frame);
    puts("Isolated export: exact final pixels, transparent base, 50/100/200/400%, maps/log/version preserved, stale raster fallback passed");
}

extern void w_layer_set_visible(int,int);
extern void w_layer_set_clipping(int,int);
extern int w_select_get_info(int*);
static void phase5_layers(const char *paint) {
    esenho_stroke_recording_clear();esenho_stroke_recording_enable(1);
    empty_layer(3);
    for(int i=0;i<PIXELS;i++)w_layer_get_pixels(3)[i]=0xffffffff;
    configure(paint);stroke(0xff1040d0,28,0,0);
    int top=w_layer_add();empty_layer(top);
    configure(paint);stroke(0xffe08010,64,0,0);
    uint32_t bottom_pixels[PIXELS],top_pixels[PIXELS],live[PIXELS];
    memcpy(bottom_pixels,w_layer_get_pixels(3),BYTES);memcpy(top_pixels,w_layer_get_pixels(top),BYTES);
    /* Current layer settings can differ from those captured during painting. */
    w_layer_set_clipping(top,1);w_layer_select(3);
    w_invalidate_layers();memcpy(live,w_render(),BYTES);
    w_select_rect(7,9,45,36,0);int selection[5],after_selection[5];w_select_get_info(selection);
    uint64_t version=w_display_version();
    uint32_t frame[PIXELS];
    assert(esenho_stroke_export_count()==2);
    assert(esenho_stroke_export_frame(100,-1,frame,PIXELS));
    assert(!memcmp(frame,live,BYTES));
    assert(w_display_version()==version && w_layer_get_active()==3);
    w_select_get_info(after_selection);assert(!memcmp(selection,after_selection,sizeof(selection)));
    assert(!memcmp(bottom_pixels,w_layer_get_pixels(3),BYTES));assert(!memcmp(top_pixels,w_layer_get_pixels(top),BYTES));
    assert(esenho_stroke_export_frame(100,0,frame,PIXELS));
    for(int i=0;i<PIXELS;i++)assert(frame[i]==0xffffffff);
    assert(esenho_stroke_export_frame(100,1,frame,PIXELS));assert(!memcmp(frame,bottom_pixels,BYTES));
    w_layer_set_visible(top,0);assert(esenho_stroke_export_count()==1);
    assert(esenho_stroke_export_frame(100,-1,frame,PIXELS));assert(!memcmp(frame,bottom_pixels,BYTES));
    w_select_clear();w_layer_select(3);w_layer_delete(top);
    puts("Isolated export: multiple layers/prefixes, current clipping, selection, hidden layers and active layer preserved");
}

int main(int argc, char **argv) {
    setvbuf(stdout,NULL,_IONBF,0);
    assert(argc == 5 || argc == 6 || argc == 7); /* HB, smudge, realism preset, watercolor catalog snapshots. */
    const int benchmark=argc==6 && !strcmp(argv[5],"--benchmark");
    JNI(nativeInit)(NULL, NULL, benchmark?1024:WIDTH, benchmark?768:HEIGHT);
    w_vector_set_recording(0);
    if(argc==6 && !strcmp(argv[5],"--export-only")) {
        phase5_export(argv[1],argv[1]);phase5_export(argv[4],argv[4]);phase5_export(argv[1],argv[2]);
        phase5_layers(argv[1]);return 0;
    }
    if(argc==6 && !strcmp(argv[5],"--object-features")) {
        phase4_regions(argv[1],argv[4]); phase4_fractional_regions(argv[1]);
        phase4_prepared_paint(argv[1]); phase4_native_paints(argv[1]);
        phase4_original_appearance(argv[1],argv[2]); phase4_original_appearance(argv[4],argv[2]);
        return 0;
    }
    if(argc==6) { replay_benchmark(argv[1]); return 0; }
    if(argc==7) { portable_process(argv[6],!strcmp(argv[5],"--write-portable"),argv[1],argv[4]); return 0; }
    phase5_export(argv[1],argv[1]);
    phase5_export(argv[4],argv[4]);
    phase5_export(argv[1],argv[2]);
    phase5_layers(argv[1]);
    proof("HB Pencil", argv[1], argv[1], 0, 0);
    proof("Particle Spray", argv[1], argv[1], 1, 0);
    proof("Finger Smudge", argv[2], argv[1], 0, 1);
    proof("Parametric real_sable_wash", argv[3], argv[1], 0, 0);
    proof("Watercolor pigment", argv[4], argv[1], 0, 0);
    lifecycle(argv[1]);
    document_edits("Pencil",argv[1],argv[1]);
    document_edits("Smudge",argv[1],argv[2]);
    document_edits("Wet pigment",argv[4],argv[4]);
    phase3_edits("Pencil",argv[1],argv[1]);
    phase3_edits("Smudge",argv[1],argv[2]);
    phase3_edits("Wet pigment",argv[4],argv[4]);
    phase4_edits("Pencil",argv[1],argv[1]);
    phase4_edits("Smudge",argv[1],argv[2]);
    phase4_edits("Wet pigment",argv[4],argv[4]);
    phase4_legacy_node(argv[1]);
    phase4_old_payloads(argv[1]);
    first_stroke_history(argv[4]);
    phase4_regions(argv[1],argv[4]);
    phase4_fractional_regions(argv[1]);
    phase4_prepared_paint(argv[1]);
    phase4_native_paints(argv[1]);
    phase4_original_appearance(argv[1],argv[2]);
    phase4_original_appearance(argv[4],argv[2]);
    replay_benchmark(argv[1]);
    base_and_layers(argv[4]);
    layer_lifecycle(argv[4]);
    esenho_stroke_recording_clear();
    return 0;
}
