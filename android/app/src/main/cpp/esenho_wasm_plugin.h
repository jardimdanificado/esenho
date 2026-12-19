#ifndef ESENHO_WASM_PLUGIN_H
#define ESENHO_WASM_PLUGIN_H

#include <jni.h>
#include <stdint.h>

/* Shared host brush controls read from esenho_jni.c so WASM brushes mirror builtin behavior. */
typedef struct {
    float brush_size;
    float procedural_spacing;
    float procedural_opacity;
    float procedural_flow;
    int procedural_symmetry;
    int stroke_replay;
    int (*map_pressure)(int pressure_milli);
    int (*capture_region)(uint32_t *pixels, int cw, int x0, int y0, int x1, int y1);
    void (*apply_region)(uint32_t *pixels, int cw, int x0, int y0, int x1, int y1, uint32_t coverage, int textured);
    void (*reach_box)(float x0, float y0, float x1, float y1, float reach, int cw, int ch,
                      int *ox0, int *oy0, int *ox1, int *oy1);
} esenho_wasm_host_t;

void esenho_wasm_get_host(esenho_wasm_host_t *out);

JNIEXPORT jboolean JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmHasBackend(
    JNIEnv *env, jobject thiz);
JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmFilterInspect(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes);
JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmFilterApply(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes, jint p1, jint p2);
JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmBrushInspect(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes);
JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmBrushBegin(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes, jfloat spacing, jintArray param_values);
JNIEXPORT void JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmBrushSetParam(
    JNIEnv *env, jobject thiz, jint param_idx, jint value);
JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmBrushSegment(
    JNIEnv *env, jobject thiz, jint phase, jfloat x, jfloat y, jfloat pressure,
    jint tilt_x, jint tilt_y, jint color, jboolean eraser);
JNIEXPORT void JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmBrushCancel(
    JNIEnv *env, jobject thiz);
JNIEXPORT jintArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmBrushPreview(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes, jint color, jfloat spacing, jintArray param_values);
JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmPatternInspect(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes);
JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmPatternEvaluate(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes,
    jfloat left, jfloat top, jfloat right, jfloat bottom,
    jfloat spacing, jfloat angle_deg, jfloat jitter, jint seed, jint max_points);

#endif
