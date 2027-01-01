#define _POSIX_C_SOURCE 200809L
#include <assert.h>
#include <jni.h>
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

int main(int argc, char **argv) {
    assert(argc == 5); /* HB, smudge, realism preset, watercolor catalog snapshots. */
    JNI(nativeInit)(NULL, NULL, WIDTH, HEIGHT);
    w_vector_set_recording(0);
    proof("HB Pencil", argv[1], argv[1], 0, 0);
    proof("Particle Spray", argv[1], argv[1], 1, 0);
    proof("Finger Smudge", argv[2], argv[1], 0, 1);
    proof("Parametric real_sable_wash", argv[3], argv[1], 0, 0);
    proof("Watercolor pigment", argv[4], argv[1], 0, 0);
    lifecycle(argv[1]);
    esenho_stroke_recording_clear();
    return 0;
}
