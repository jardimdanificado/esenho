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
    portable[4]=99; assert(!esenho_stroke_layer_import(3,portable,n)); portable[4]=1;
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
    fclose(file);
}

int main(int argc, char **argv) {
    assert(argc == 5 || argc == 6 || argc == 7); /* HB, smudge, realism preset, watercolor catalog snapshots. */
    JNI(nativeInit)(NULL, NULL, argc==6?1024:WIDTH, argc==6?768:HEIGHT);
    w_vector_set_recording(0);
    if(argc==6) { replay_benchmark(argv[1]); return 0; }
    if(argc==7) { portable_process(argv[6],!strcmp(argv[5],"--write-portable"),argv[1],argv[4]); return 0; }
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
    first_stroke_history(argv[4]);
    replay_benchmark(argv[1]);
    base_and_layers(argv[4]);
    layer_lifecycle(argv[4]);
    esenho_stroke_recording_clear();
    return 0;
}
