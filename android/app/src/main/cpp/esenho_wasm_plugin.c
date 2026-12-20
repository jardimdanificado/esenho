#include "esenho_wasm_plugin.h"

#include "esenho_surface.h"
#include "quadro.h"
#include "quadro_brush_context.h"
#include "quadro_brush_coverage.h"
#include "quadro_brush_realism.h"
#include "quadro_pattern_plugin.h"

#include <limits.h>
#include <math.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

extern int32_t get_width(void);
extern int32_t get_height(void);
extern int32_t w_layer_get_active(void);
extern uint32_t *w_layer_get_pixels(int32_t layer_idx);
extern int32_t w_layer_get_width(int32_t layer_idx);
extern int32_t w_layer_get_height(int32_t layer_idx);
extern uint8_t *w_get_height_map(void);
extern void w_mark_dirty_rect(int x0, int y0, int x1, int y1);
extern void w_invalidate_layers(void);
extern void force_composite(void);

static void refresh_host(esenho_wasm_host_t *out) {
    memset(out, 0, sizeof(*out));
    out->brush_size = 14.0f;
    out->procedural_spacing = -1.0f;
    out->procedural_opacity = 1.0f;
    out->procedural_flow = 1.0f;
    esenho_wasm_get_host(out);
}

static jbyteArray to_jbytes(JNIEnv *env, const char *str) {
    if (!str) return NULL;
    jsize len = (jsize)strlen(str);
    jbyteArray arr = (*env)->NewByteArray(env, len);
    if (arr && len > 0) (*env)->SetByteArrayRegion(env, arr, 0, len, (const jbyte *)str);
    return arr;
}

static jbyteArray to_pattern_error(JNIEnv *env, const char *msg) {
    const char *text = msg ? msg : "Erro ao executar padrão WASM";
    size_t len = strlen(text);
    if (len > 4096) len = 4096;
    jbyteArray arr = (*env)->NewByteArray(env, (jsize)(len + 1));
    if (!arr) return NULL;
    jbyte tag = 0;
    (*env)->SetByteArrayRegion(env, arr, 0, 1, &tag);
    if (len > 0) (*env)->SetByteArrayRegion(env, arr, 1, (jsize)len, (const jbyte *)text);
    return arr;
}

#ifndef ESENHO_WASM3

JNIEXPORT jboolean JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmHasBackend(
    JNIEnv *env, jobject thiz) {
    (void)env; (void)thiz;
    return JNI_FALSE;
}
JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmFilterInspect(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes) {
    (void)thiz; (void)wasm_bytes;
    return to_jbytes(env, "{\"error\":\"Suporte WASM (wasm3) desativado neste build\"}");
}
JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmFilterApply(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes, jint p1, jint p2) {
    (void)thiz; (void)wasm_bytes; (void)p1; (void)p2;
    return to_jbytes(env, "Suporte WASM (wasm3) desativado neste build");
}
JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmBrushInspect(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes) {
    (void)thiz; (void)wasm_bytes;
    return to_jbytes(env, "{\"error\":\"Suporte WASM (wasm3) desativado neste build\"}");
}
JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmBrushBegin(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes, jfloat spacing, jintArray param_values) {
    (void)thiz; (void)wasm_bytes; (void)spacing; (void)param_values;
    return to_jbytes(env, "Suporte WASM (wasm3) desativado neste build");
}
JNIEXPORT void JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmBrushSetParam(
    JNIEnv *env, jobject thiz, jint param_idx, jint value) {
    (void)env; (void)thiz; (void)param_idx; (void)value;
}
JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmBrushSegment(
    JNIEnv *env, jobject thiz, jint phase, jfloat x, jfloat y, jfloat pressure,
    jint tilt_x, jint tilt_y, jint color, jboolean eraser) {
    (void)thiz; (void)phase; (void)x; (void)y; (void)pressure;
    (void)tilt_x; (void)tilt_y; (void)color; (void)eraser;
    return to_jbytes(env, "Suporte WASM (wasm3) desativado neste build");
}
JNIEXPORT void JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmBrushCancel(
    JNIEnv *env, jobject thiz) {
    (void)env; (void)thiz;
}
JNIEXPORT jintArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmBrushPreview(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes, jint color, jfloat spacing, jintArray param_values) {
    (void)env; (void)thiz; (void)wasm_bytes; (void)color; (void)spacing; (void)param_values;
    return NULL;
}
JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmPatternInspect(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes) {
    (void)thiz; (void)wasm_bytes;
    return to_jbytes(env, "{\"error\":\"Suporte WASM (wasm3) desativado neste build\"}");
}
JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmPatternEvaluate(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes,
    jfloat left, jfloat top, jfloat right, jfloat bottom,
    jfloat spacing, jfloat angle_deg, jfloat jitter, jint seed, jint max_points) {
    (void)thiz; (void)wasm_bytes; (void)left; (void)top; (void)right; (void)bottom;
    (void)spacing; (void)angle_deg; (void)jitter; (void)seed; (void)max_points;
    return to_pattern_error(env, "Suporte WASM (wasm3) desativado neste build");
}

#else /* ESENHO_WASM3 */

#include "m3_env.h"
#include "wasm3.h"

#define ES_WASM_STACK_BYTES (256u * 1024u)
#define ES_WASM_MAX_MEM_FILTER (96u * 1024u * 1024u)
#define ES_WASM_MAX_MEM_BRUSH  (96u * 1024u * 1024u)
#define ES_WASM_MAX_MEM_PATTERN (32u * 1024u * 1024u)
#define ES_WASM_MAX_FILE_BYTES (8u * 1024u * 1024u)
#define ES_WASM_PATTERN_MAX_POINTS 12000
/* wasm3 uses ewasm gas units (10,000 per gas: local/mem=120, mul/add=45, div=36,000). */
#define ES_WASM_FILTER_GAS     (1000000000000ULL)
#define ES_WASM_SEGMENT_GAS    (50000000000ULL)
#define ES_WASM_PATTERN_GAS    (50000000000ULL)
#define ES_WASM_INFO_GAS       (500000000ULL)

/* Exact wasm32 layouts verified against clang --target=wasm32. */
typedef struct {
    uint32_t pixels;
    int32_t width, height;
} es_w32_fb_t;

typedef struct {
    uint32_t generation, tags, original, subpixels, mask;
} es_w32_cov_t;

typedef struct {
    uint32_t version, bytes;
    int32_t phase;
    float x, y, previous_x, previous_y;
    float pressure, tilt_x, tilt_y, direction_deg, speed;
    float distance, elapsed, dt;
    uint32_t color;
    int32_t eraser, pressure_milli, surface, alpha_locked;
    uint32_t config;
    uint32_t realism;
    uint32_t material_state;
    int32_t realism_enabled, realism_coverage_enabled;
    int32_t trajectory_deg;
    es_w32_fb_t target, tip, dual_tip, texture;
    uint32_t water, height;
    es_w32_cov_t coverage;
    int32_t clip_x, clip_y, clip_width, clip_height;
    uint32_t clip_mask;
    uint32_t scratch, scratch_pixels;
    uint32_t state;
    uint32_t state_bytes, random_state;
    int32_t dirty_x0, dirty_y0, dirty_x1, dirty_y1;
} es_w32_ctx_t;

_Static_assert(sizeof(es_w32_fb_t) == 12, "wasm32 wframebuffer_t size mismatch");
_Static_assert(sizeof(es_w32_cov_t) == 20, "wasm32 w_brush_coverage_t size mismatch");
_Static_assert(sizeof(w_brush_config_t) == 196, "wasm32 w_brush_config_t size mismatch");
_Static_assert(sizeof(w_realism_state_t) == 44, "wasm32 w_realism_state_t size mismatch");
_Static_assert(sizeof(es_w32_ctx_t) == 236, "wasm32 w_brush_context_t size mismatch");
_Static_assert(sizeof(w_pattern_input_t) == 48, "wasm32 w_pattern_input_t size mismatch");

static uint32_t align16(uint32_t v) { return (v + 15u) & ~15u; }

static int json_contains_input(const char *info, const char *input) {
    if (!info) return 1;
    const char *inputs = strstr(info, "\"inputs\"");
    if (!inputs) return 1;
    const char *open = strchr(inputs, '[');
    const char *close = open ? strchr(open, ']') : NULL;
    if (!open || !close) return 1;
    char token[40];
    snprintf(token, sizeof(token), "\"%s\"", input);
    const char *found = strstr(open, token);
    return found && found < close;
}

static int json_int_field(const char *info, const char *key, int fallback) {
    if (!info || !key) return fallback;
    char pat[64];
    snprintf(pat, sizeof(pat), "\"%s\"", key);
    const char *p = strstr(info, pat);
    if (!p) return fallback;
    p = strchr(p + strlen(pat), ':');
    if (!p) return fallback;
    p++;
    while (*p == ' ' || *p == '\t' || *p == '\n' || *p == '\r') p++;
    return atoi(p);
}

static float json_float_field(const char *info, const char *key, float fallback) {
    if (!info || !key) return fallback;
    char pat[64];
    snprintf(pat, sizeof(pat), "\"%s\"", key);
    const char *p = strstr(info, pat);
    if (!p) return fallback;
    p = strchr(p + strlen(pat), ':');
    if (!p) return fallback;
    p++;
    while (*p == ' ' || *p == '\t' || *p == '\n' || *p == '\r') p++;
    char *end = NULL;
    float v = strtof(p, &end);
    return (end && end != p) ? v : fallback;
}

static int json_bool_field(const char *info, const char *key, int fallback) {
    if (!info || !key) return fallback;
    char pat[64];
    snprintf(pat, sizeof(pat), "\"%s\"", key);
    const char *p = strstr(info, pat);
    if (!p) return fallback;
    p = strchr(p + strlen(pat), ':');
    if (!p) return fallback;
    p++;
    while (*p == ' ' || *p == '\t' || *p == '\n' || *p == '\r') p++;
    if (strncmp(p, "true", 4) == 0) return 1;
    if (strncmp(p, "false", 5) == 0) return 0;
    return fallback;
}

static void json_escape(const char *src, char *dst, size_t cap) {
    size_t j = 0;
    for (size_t i = 0; src && src[i] && j + 2 < cap; i++) {
        unsigned char c = (unsigned char)src[i];
        if (c == '"' || c == '\\') {
            if (j + 3 >= cap) break;
            dst[j++] = '\\';
            dst[j++] = (char)c;
        } else if (c == '\n') {
            if (j + 3 >= cap) break;
            dst[j++] = '\\';
            dst[j++] = 'n';
        } else if (c == '\r') {
            continue;
        } else if (c >= 0x20) {
            dst[j++] = (char)c;
        }
    }
    dst[j] = '\0';
}

static jbyteArray json_error(JNIEnv *env, const char *msg) {
    char escaped[384], out[432];
    json_escape(msg ? msg : "Erro WASM", escaped, sizeof(escaped));
    snprintf(out, sizeof(out), "{\"error\":\"%s\"}", escaped);
    return to_jbytes(env, out);
}

static uint8_t *ensure_memory(IM3Runtime rt, IM3Module mod, uint64_t required_bytes, size_t *out_size, const char **out_err) {
    if (!mod || mod->numMemories == 0 || !mod->memories || !mod->memories[0]) {
        if (out_err) *out_err = "Módulo WASM sem memória linear exportada";
        return NULL;
    }
    size_t cur_size = 0;
    uint8_t *mem = m3_GetMemory(mod, &cur_size, 0);
    if (required_bytes > cur_size) {
        uint64_t pages = (required_bytes + 65535ULL) / 65536ULL;
        M3Result r = ResizeMemory(rt, mod->memories[0], pages);
        if (r) {
            if (out_err) *out_err = r;
            return NULL;
        }
        mem = m3_GetMemory(mod, &cur_size, 0);
    }
    if (!mem || required_bytes > cur_size) {
        if (out_err) *out_err = "Falha ao expandir memória linear WASM";
        return NULL;
    }
    if (out_size) *out_size = cur_size;
    return mem;
}

static const char *read_cstr_copy(IM3Module mod, uint32_t offset, char **out_str) {
    *out_str = NULL;
    size_t mem_size = 0;
    uint8_t *mem = m3_GetMemory(mod, &mem_size, 0);
    if (!mem || offset >= mem_size) return "Ponteiro de string fora da memória WASM";
    size_t max_len = mem_size - offset;
    if (max_len > 65536) max_len = 65536;
    size_t len = 0;
    while (len < max_len && mem[offset + len] != 0) len++;
    if (len == max_len) return "String JSON sem terminador nulo na memória WASM";
    char *copy = (char *)malloc(len + 1);
    if (!copy) return "Sem memória";
    memcpy(copy, mem + offset, len);
    copy[len] = '\0';
    *out_str = copy;
    return NULL;
}

static uint32_t query_heap_base(IM3Runtime rt, IM3Module mod) {
    IM3Function fn = NULL;
    if (m3_FindFunctionIn(&fn, mod, "w_wasm_heap_base") != m3Err_none || !fn) {
        return 65536u;
    }
    m3_SetResourceLimit(rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
    if (m3_CallV(fn) != m3Err_none) return 65536u;
    uint32_t base = 0;
    if (m3_GetResultsV(fn, &base) != m3Err_none || base == 0) return 65536u;
    return align16(base);
}

static uint8_t *copy_jbytes(JNIEnv *env, jbyteArray arr, size_t *out_len) {
    if (!arr) return NULL;
    jsize len = (*env)->GetArrayLength(env, arr);
    if (len <= 0 || (size_t)len > ES_WASM_MAX_FILE_BYTES) return NULL;
    uint8_t *buf = (uint8_t *)malloc((size_t)len);
    if (!buf) return NULL;
    (*env)->GetByteArrayRegion(env, arr, 0, len, (jbyte *)buf);
    *out_len = (size_t)len;
    return buf;
}

typedef struct {
    IM3Environment env;
    IM3Runtime rt;
    IM3Module mod;
    uint8_t *wasm_copy;
    size_t wasm_len;
    uint32_t heap_base;
    char *info_json;
    float default_spacing;
    float active_spacing;
    int accept_pressure;
    int accept_tilt;
    int accept_angle;
    int accept_speed;
    int uses_height;
    int uses_surface;
    int preview_ink;
    int is_segment;
    int last_pressure;
    int64_t last_ns;
    float last_dab_x;
    float last_dab_y;
    IM3Function fn_info;
    IM3Function fn_init;
    IM3Function fn_set_param;
    IM3Function fn_set_surface;
    IM3Function fn_set_context;
    IM3Function fn_set_seed;
    IM3Function fn_stroke_begin;
    IM3Function fn_stroke_end;
    IM3Function fn_render_dab;
    IM3Function fn_render_segment;
} wasm_brush_state_t;

static wasm_brush_state_t g_wb = {0};

static void wb_free(wasm_brush_state_t *s) {
    if (s->rt) m3_FreeRuntime(s->rt);
    if (s->env) m3_FreeEnvironment(s->env);
    free(s->wasm_copy);
    free(s->info_json);
    memset(s, 0, sizeof(*s));
}

static const char *wb_load(wasm_brush_state_t *s, const uint8_t *bytes, size_t len, uint32_t max_mem) {
    memset(s, 0, sizeof(*s));
    s->wasm_copy = (uint8_t *)malloc(len);
    if (!s->wasm_copy) return "Sem memória para módulo WASM";
    memcpy(s->wasm_copy, bytes, len);
    s->wasm_len = len;
    s->env = m3_NewEnvironment();
    if (!s->env) return "Falha ao criar ambiente wasm3";
    s->rt = m3_NewRuntime(s->env, ES_WASM_STACK_BYTES, NULL);
    if (!s->rt) return "Falha ao criar runtime wasm3";
    m3_SetValidation(s->rt, true);
    m3_SetResourceLimit(s->rt, c_m3Limit_MemoryBytes, max_mem);
    m3_SetResourceLimit(s->rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);

    M3Result r = m3_ParseModule(s->env, &s->mod, s->wasm_copy, (uint32_t)len);
    if (r) return r;
    r = m3_LoadModule(s->rt, s->mod);
    if (r) {
        s->mod = NULL;
        return r;
    }

    m3_FindFunctionIn(&s->fn_info, s->mod, "w_brush_get_info");
    m3_FindFunctionIn(&s->fn_init, s->mod, "w_brush_init");
    m3_FindFunctionIn(&s->fn_set_param, s->mod, "w_brush_set_param");
    m3_FindFunctionIn(&s->fn_set_surface, s->mod, "w_wasm_set_surface");
    m3_FindFunctionIn(&s->fn_set_context, s->mod, "w_brush_set_context");
    m3_FindFunctionIn(&s->fn_set_seed, s->mod, "w_brush_set_seed");
    m3_FindFunctionIn(&s->fn_stroke_begin, s->mod, "w_brush_stroke_begin");
    m3_FindFunctionIn(&s->fn_stroke_end, s->mod, "w_brush_stroke_end");
    m3_FindFunctionIn(&s->fn_render_dab, s->mod, "w_brush_render_dab");
    m3_FindFunctionIn(&s->fn_render_segment, s->mod, "w_brush_render_segment");

    if (!s->fn_render_dab && !s->fn_render_segment) {
        return "Brush WASM precisa exportar w_brush_render_dab ou w_brush_render_segment";
    }
    s->is_segment = s->fn_render_segment != NULL;
    s->heap_base = query_heap_base(s->rt, s->mod);

    if (s->fn_info) {
        m3_SetResourceLimit(s->rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
        r = m3_CallV(s->fn_info);
        if (r) return r;
        uint32_t ptr = 0;
        r = m3_GetResultsV(s->fn_info, &ptr);
        if (r) return r;
        r = read_cstr_copy(s->mod, ptr, &s->info_json);
        if (r) return r;
    } else {
        s->info_json = strdup("{}");
    }

    s->default_spacing = json_float_field(s->info_json, "spacing", 0.08f);
    if (s->default_spacing < 0.02f) s->default_spacing = 0.08f;
    s->active_spacing = s->default_spacing;
    s->accept_pressure = json_contains_input(s->info_json, "pressure");
    s->accept_tilt = json_contains_input(s->info_json, "tilt");
    s->accept_angle = json_contains_input(s->info_json, "angle");
    s->accept_speed = json_contains_input(s->info_json, "speed");
    s->uses_height = json_contains_input(s->info_json, "heightMap");
    s->uses_surface = json_contains_input(s->info_json, "surface");
    s->preview_ink = json_bool_field(s->info_json, "previewInk", 0);
    return NULL;
}

static void copy_rect_u32(uint32_t *dst, const uint32_t *src, int w, int x0, int y0, int x1, int y1) {
    if (x0 > x1 || y0 > y1) return;
    size_t row_bytes = (size_t)(x1 - x0 + 1) * sizeof(uint32_t);
    for (int y = y0; y <= y1; y++) {
        memcpy(dst + (size_t)y * w + x0, src + (size_t)y * w + x0, row_bytes);
    }
}

static void clear_rect_u32(uint32_t *dst, int w, int x0, int y0, int x1, int y1) {
    if (x0 > x1 || y0 > y1) return;
    size_t row_bytes = (size_t)(x1 - x0 + 1) * sizeof(uint32_t);
    for (int y = y0; y <= y1; y++) {
        memset(dst + (size_t)y * w + x0, 0, row_bytes);
    }
}

static void copy_rect_u8(uint8_t *dst, const uint8_t *src, int w, int x0, int y0, int x1, int y1) {
    if (x0 > x1 || y0 > y1) return;
    size_t row_bytes = (size_t)(x1 - x0 + 1);
    for (int y = y0; y <= y1; y++) {
        memcpy(dst + (size_t)y * w + x0, src + (size_t)y * w + x0, row_bytes);
    }
}

/* Marshals one w_brush_context_t call into wasm3 linear memory and syncs back dirty output. */
static wasm_brush_state_t *g_active_seg_wb = NULL;

static uint32_t bump_alloc(uint32_t *cursor, uint32_t size) {
    uint32_t off = align16(*cursor);
    *cursor = off + align16(size);
    return off;
}

#define ES_REALISM_COUNT (W_REALISM_LAST - W_REALISM_FIRST + 1)

static void wasm_segment_trampoline(w_brush_context_t *c) {
    wasm_brush_state_t *wb = g_active_seg_wb;
    if (!wb || !wb->fn_render_segment || !c || !c->target.pixels) return;
    if (c->target.width <= 0 || c->target.height <= 0) return;

    int tw = c->target.width, th = c->target.height;
    uint32_t tcount = (uint32_t)tw * (uint32_t)th;
    uint32_t tbytes = tcount * 4u;
    uint32_t tip_bytes = (c->tip.pixels && c->tip.width > 0 && c->tip.height > 0)
        ? (uint32_t)c->tip.width * (uint32_t)c->tip.height * 4u : 0;
    uint32_t dual_bytes = (c->dual_tip.pixels && c->dual_tip.width > 0 && c->dual_tip.height > 0)
        ? (uint32_t)c->dual_tip.width * (uint32_t)c->dual_tip.height * 4u : 0;
    uint32_t tex_bytes = (c->texture.pixels && c->texture.width > 0 && c->texture.height > 0)
        ? (uint32_t)c->texture.width * (uint32_t)c->texture.height * 4u : 0;
    uint32_t clip_bytes = (c->clip_mask && c->clip_width > 0 && c->clip_height > 0)
        ? (uint32_t)c->clip_width * (uint32_t)c->clip_height : 0;
    uint32_t scratch_bytes = c->scratch ? c->scratch_pixels * 4u : 0;
    uint32_t state_bytes = c->state ? c->state_bytes : 0;

    uint32_t cursor = wb->heap_base;
    uint32_t ctx_off = bump_alloc(&cursor, sizeof(es_w32_ctx_t));
    uint32_t cfg_off = bump_alloc(&cursor, sizeof(w_brush_config_t));
    uint32_t real_off = c->realism ? bump_alloc(&cursor, sizeof(int32_t) * ES_REALISM_COUNT) : 0;
    uint32_t mat_off = c->material_state ? bump_alloc(&cursor, sizeof(w_realism_state_t)) : 0;
    uint32_t target_off = bump_alloc(&cursor, tbytes);
    uint32_t tip_off = tip_bytes ? bump_alloc(&cursor, tip_bytes) : 0;
    uint32_t dual_off = dual_bytes ? bump_alloc(&cursor, dual_bytes) : 0;
    uint32_t tex_off = tex_bytes ? bump_alloc(&cursor, tex_bytes) : 0;
    uint32_t water_off = c->water ? bump_alloc(&cursor, tcount) : 0;
    uint32_t height_off = c->height ? bump_alloc(&cursor, tcount) : 0;
    uint32_t tag_off = c->coverage.tags ? bump_alloc(&cursor, tbytes) : 0;
    uint32_t orig_off = c->coverage.original ? bump_alloc(&cursor, tbytes) : 0;
    uint32_t sub_off = c->coverage.subpixels ? bump_alloc(&cursor, tbytes) : 0;
    uint32_t mask_off = c->coverage.mask ? bump_alloc(&cursor, tcount) : 0;
    uint32_t clip_off = clip_bytes ? bump_alloc(&cursor, clip_bytes) : 0;
    uint32_t scratch_off = scratch_bytes ? bump_alloc(&cursor, scratch_bytes) : 0;
    uint32_t state_off = state_bytes ? bump_alloc(&cursor, state_bytes) : 0;

    size_t mem_size = 0;
    uint8_t *mem = ensure_memory(wb->rt, wb->mod, cursor, &mem_size, NULL);
    if (!mem) return;

    if (c->config) memcpy(mem + cfg_off, c->config, sizeof(w_brush_config_t));
    if (real_off) memcpy(mem + real_off, c->realism, sizeof(int32_t) * ES_REALISM_COUNT);
    if (mat_off) memcpy(mem + mat_off, c->material_state, sizeof(w_realism_state_t));
    memcpy(mem + target_off, c->target.pixels, tbytes);
    if (tip_off) memcpy(mem + tip_off, c->tip.pixels, tip_bytes);
    if (dual_off) memcpy(mem + dual_off, c->dual_tip.pixels, dual_bytes);
    if (tex_off) memcpy(mem + tex_off, c->texture.pixels, tex_bytes);
    if (water_off) memcpy(mem + water_off, c->water, tcount);
    if (height_off) memcpy(mem + height_off, c->height, tcount);
    if (tag_off) memcpy(mem + tag_off, c->coverage.tags, tbytes);
    if (orig_off) memcpy(mem + orig_off, c->coverage.original, tbytes);
    if (sub_off) memcpy(mem + sub_off, c->coverage.subpixels, tbytes);
    if (mask_off) memcpy(mem + mask_off, c->coverage.mask, tcount);
    if (clip_off) memcpy(mem + clip_off, c->clip_mask, clip_bytes);
    if (scratch_off) memcpy(mem + scratch_off, c->scratch, scratch_bytes);
    if (state_off) memcpy(mem + state_off, c->state, state_bytes);

    es_w32_ctx_t wctx = {
        .version = c->version, .bytes = sizeof(es_w32_ctx_t), .phase = c->phase,
        .x = c->x, .y = c->y, .previous_x = c->previous_x, .previous_y = c->previous_y,
        .pressure = c->pressure, .tilt_x = c->tilt_x, .tilt_y = c->tilt_y,
        .direction_deg = c->direction_deg, .speed = c->speed,
        .distance = c->distance, .elapsed = c->elapsed, .dt = c->dt,
        .color = c->color, .eraser = c->eraser, .pressure_milli = c->pressure_milli,
        .surface = c->surface, .alpha_locked = c->alpha_locked,
        .config = cfg_off, .realism = real_off, .material_state = mat_off,
        .realism_enabled = c->realism_enabled, .realism_coverage_enabled = c->realism_coverage_enabled,
        .trajectory_deg = c->trajectory_deg,
        .target = { target_off, tw, th },
        .tip = { tip_off, c->tip.width, c->tip.height },
        .dual_tip = { dual_off, c->dual_tip.width, c->dual_tip.height },
        .texture = { tex_off, c->texture.width, c->texture.height },
        .water = water_off, .height = height_off,
        .coverage = { c->coverage.generation, tag_off, orig_off, sub_off, mask_off },
        .clip_x = c->clip_x, .clip_y = c->clip_y, .clip_width = c->clip_width, .clip_height = c->clip_height,
        .clip_mask = clip_off, .scratch = scratch_off, .scratch_pixels = c->scratch_pixels,
        .state = state_off, .state_bytes = state_bytes, .random_state = c->random_state,
        .dirty_x0 = c->dirty_x0, .dirty_y0 = c->dirty_y0, .dirty_x1 = c->dirty_x1, .dirty_y1 = c->dirty_y1,
    };
    memcpy(mem + ctx_off, &wctx, sizeof(wctx));

    if (wb->fn_set_surface) {
        m3_SetResourceLimit(wb->rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
        m3_CallV(wb->fn_set_surface, c->surface);
    }
    m3_SetResourceLimit(wb->rt, c_m3Limit_GasUnits, ES_WASM_SEGMENT_GAS);
    if (m3_CallV(wb->fn_render_segment, ctx_off) != m3Err_none) return;

    mem = m3_GetMemory(wb->mod, &mem_size, 0);
    if (!mem || ctx_off + sizeof(wctx) > mem_size) return;
    memcpy(&wctx, mem + ctx_off, sizeof(wctx));
    c->trajectory_deg = wctx.trajectory_deg;
    c->random_state = wctx.random_state;
    c->dirty_x0 = wctx.dirty_x0;
    c->dirty_y0 = wctx.dirty_y0;
    c->dirty_x1 = wctx.dirty_x1;
    c->dirty_y1 = wctx.dirty_y1;
    if (mat_off && mat_off + sizeof(w_realism_state_t) <= mem_size)
        memcpy(c->material_state, mem + mat_off, sizeof(w_realism_state_t));
    if (state_off && state_off + state_bytes <= mem_size)
        memcpy(c->state, mem + state_off, state_bytes);
    if (wctx.dirty_x1 >= wctx.dirty_x0 && wctx.dirty_y1 >= wctx.dirty_y0) {
        int x0 = wctx.dirty_x0 < 0 ? 0 : wctx.dirty_x0;
        int y0 = wctx.dirty_y0 < 0 ? 0 : wctx.dirty_y0;
        int x1 = wctx.dirty_x1 >= tw ? tw - 1 : wctx.dirty_x1;
        int y1 = wctx.dirty_y1 >= th ? th - 1 : wctx.dirty_y1;
        copy_rect_u32(c->target.pixels, (const uint32_t *)(mem + target_off), tw, x0, y0, x1, y1);
        if (water_off) copy_rect_u8(c->water, mem + water_off, tw, x0, y0, x1, y1);
        if (height_off) copy_rect_u8(c->height, mem + height_off, tw, x0, y0, x1, y1);
        if (tag_off) copy_rect_u32(c->coverage.tags, (const uint32_t *)(mem + tag_off), tw, x0, y0, x1, y1);
        if (orig_off) copy_rect_u32(c->coverage.original, (const uint32_t *)(mem + orig_off), tw, x0, y0, x1, y1);
        if (sub_off) copy_rect_u32(c->coverage.subpixels, (const uint32_t *)(mem + sub_off), tw, x0, y0, x1, y1);
        if (mask_off) copy_rect_u8(c->coverage.mask, mem + mask_off, tw, x0, y0, x1, y1);
    }
}

static M3Result wb_render_dab_with_symmetry(
    wasm_brush_state_t *wb,
    uint32_t pixels_off, uint32_t height_off,
    int cw, int ch, float x, float y, float radius,
    float pressure, float angle, float speed, uint32_t color, int eraser,
    float tilt_x, float tilt_y, float coverage, int symmetry) {
    M3Result r = m3Err_none;
    uint32_t hptr = (wb->uses_height && height_off) ? height_off : 0;
    if (wb->fn_set_context) {
        m3_SetResourceLimit(wb->rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
        r = m3_CallV(wb->fn_set_context, 0, tilt_x, tilt_y, hptr, coverage);
        if (r) return r;
    }
    m3_SetResourceLimit(wb->rt, c_m3Limit_GasUnits, ES_WASM_SEGMENT_GAS);
    r = m3_CallV(wb->fn_render_dab, pixels_off, cw, ch, x, y, radius, pressure, angle, speed, color, eraser);
    if (r) return r;

    if (symmetry > 0 && symmetry < 4) {
        for (int copy = 1; copy < 4; ++copy) {
            if ((symmetry & copy) != copy) continue;
            float mx = (copy & 1) ? (float)(cw - 1) - x : x;
            float my = (copy & 2) ? (float)(ch - 1) - y : y;
            float dir = (copy == 1) ? 180.0f - angle : (copy == 2) ? -angle : 180.0f + angle;
            if (wb->fn_set_context) {
                m3_SetResourceLimit(wb->rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
                r = m3_CallV(wb->fn_set_context, copy, (copy & 1) ? -tilt_x : tilt_x, (copy & 2) ? -tilt_y : tilt_y, hptr, coverage);
                if (r) return r;
            }
            m3_SetResourceLimit(wb->rt, c_m3Limit_GasUnits, ES_WASM_SEGMENT_GAS);
            r = m3_CallV(wb->fn_render_dab, pixels_off, cw, ch, mx, my, radius, pressure, dir, speed, color, eraser);
            if (r) return r;
        }
    } else if (symmetry == 4) {
        float cx = ((float)cw - 1.0f) * 0.5f, cy = ((float)ch - 1.0f) * 0.5f;
        float dx = x - cx, dy = y - cy;
        for (int i = 1; i < 8; i++) {
            float a = (float)i * 0.7853981634f, ca = cosf(a), sa = sinf(a);
            if (wb->fn_set_context) {
                m3_SetResourceLimit(wb->rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
                r = m3_CallV(wb->fn_set_context, i, tilt_x * ca - tilt_y * sa, tilt_x * sa + tilt_y * ca, hptr, coverage);
                if (r) return r;
            }
            m3_SetResourceLimit(wb->rt, c_m3Limit_GasUnits, ES_WASM_SEGMENT_GAS);
            r = m3_CallV(wb->fn_render_dab, pixels_off, cw, ch, cx + dx * ca - dy * sa, cy + dx * sa + dy * ca,
                radius, pressure, angle + (float)i * 45.0f, speed, color, eraser);
            if (r) return r;
        }
    }
    return m3Err_none;
}

static M3Result wb_render_dab_tool_mode(
    wasm_brush_state_t *wb,
    uint32_t *pixels, uint32_t pixels_off, uint32_t height_off,
    int cw, int ch, float x, float y, float move_dx, float move_dy, float radius,
    float pressure, float angle, float speed, uint32_t color,
    float tilt_x, float tilt_y, float reach, float coverage_f,
    uint32_t coverage, int textured, int symmetry) {
    uint32_t hptr = (wb->uses_height && height_off) ? height_off : 0;
    int copies = (symmetry == 4) ? 8 : 4;
    size_t mem_size = 0;
    for (int copy = 0; copy < copies; ++copy) {
        float mx = x, my = y, mdx = move_dx, mdy = move_dy, dir = angle;
        float tx = tilt_x, ty = tilt_y;
        if (symmetry == 4) {
            if (copy > 0) {
                float cx = ((float)cw - 1.0f) * 0.5f, cy = ((float)ch - 1.0f) * 0.5f;
                float a = (float)copy * 0.7853981634f, ca = cosf(a), sa = sinf(a);
                float dx = x - cx, dy = y - cy;
                mx = cx + dx * ca - dy * sa;
                my = cy + dx * sa + dy * ca;
                mdx = move_dx * ca - move_dy * sa;
                mdy = move_dx * sa + move_dy * ca;
                dir = angle + (float)copy * 45.0f;
                tx = tilt_x * ca - tilt_y * sa;
                ty = tilt_x * sa + tilt_y * ca;
            }
        } else {
            if (copy > 0 && (symmetry & copy) != copy) continue;
            if (copy & 1) { mx = (float)(cw - 1) - x; mdx = -move_dx; tx = -tilt_x; }
            if (copy & 2) { my = (float)(ch - 1) - y; mdy = -move_dy; ty = -tilt_y; }
            if (copy == 1) dir = 180.0f - angle;
            else if (copy == 2) dir = -angle;
            else if (copy == 3) dir = 180.0f + angle;
        }
        if (wb->preview_ink) {
            w_brush_apply_tool_fallback(pixels, cw, ch, mx, my, mdx, mdy, radius, color, coverage, textured);
            continue;
        }
        int bx0 = (int)floorf(mx - reach) - 1;
        int by0 = (int)floorf(my - reach) - 1;
        int bx1 = (int)ceilf(mx + reach) + 1;
        int by1 = (int)ceilf(my + reach) + 1;
        if (bx0 < 0) bx0 = 0;
        if (by0 < 0) by0 = 0;
        if (bx1 >= cw) bx1 = cw - 1;
        if (by1 >= ch) by1 = ch - 1;
        uint8_t *mem = m3_GetMemory(wb->mod, &mem_size, 0);
        if (!mem) return "Memória WASM indisponível";
        clear_rect_u32((uint32_t *)(mem + pixels_off), cw, bx0, by0, bx1, by1);
        if (wb->fn_set_context) {
            m3_SetResourceLimit(wb->rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
            M3Result r = m3_CallV(wb->fn_set_context, copy, tx, ty, hptr, coverage_f);
            if (r) return r;
        }
        m3_SetResourceLimit(wb->rt, c_m3Limit_GasUnits, ES_WASM_SEGMENT_GAS);
        M3Result r = m3_CallV(wb->fn_render_dab, pixels_off, cw, ch, mx, my, radius, pressure, dir, speed, color, 0);
        if (r) return r;
        mem = m3_GetMemory(wb->mod, &mem_size, 0);
        if (!mem) return "Memória WASM indisponível";
        int applied = w_brush_apply_tool_mask(pixels, cw, ch, (const uint32_t *)(mem + pixels_off), cw, 0, 0,
            bx0, by0, bx1, by1, mdx, mdy, radius, color, coverage, textured);
        if (!applied) {
            w_brush_apply_tool_fallback(pixels, cw, ch, mx, my, mdx, mdy, radius, color, coverage, textured);
        }
    }
    return m3Err_none;
}

static void apply_params_jarray(JNIEnv *env, wasm_brush_state_t *wb, jintArray param_values) {
    if (!param_values || !wb->fn_set_param) return;
    jsize count = (*env)->GetArrayLength(env, param_values);
    if (count <= 0) return;
    jint *vals = (*env)->GetIntArrayElements(env, param_values, NULL);
    if (!vals) return;
    for (jsize i = 0; i < count; i++) {
        m3_SetResourceLimit(wb->rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
        m3_CallV(wb->fn_set_param, (int32_t)i, (int32_t)vals[i]);
    }
    (*env)->ReleaseIntArrayElements(env, param_values, vals, JNI_ABORT);
}

/* ── JNI Exports ── */

JNIEXPORT jboolean JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmHasBackend(
    JNIEnv *env, jobject thiz) {
    (void)env; (void)thiz;
    return JNI_TRUE;
}

JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmFilterInspect(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes) {
    (void)thiz;
    size_t len = 0;
    uint8_t *buf = copy_jbytes(env, wasm_bytes, &len);
    if (!buf) return json_error(env, "Módulo WASM vazio ou grande demais");

    IM3Environment m3env = m3_NewEnvironment();
    IM3Runtime rt = m3env ? m3_NewRuntime(m3env, ES_WASM_STACK_BYTES, NULL) : NULL;
    IM3Module mod = NULL;
    char *info = NULL;
    const char *err = NULL;

    if (!rt) { err = "Falha ao criar runtime wasm3"; goto done; }
    m3_SetValidation(rt, true);
    m3_SetResourceLimit(rt, c_m3Limit_MemoryBytes, ES_WASM_MAX_MEM_FILTER);
    m3_SetResourceLimit(rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
    err = m3_ParseModule(m3env, &mod, buf, (uint32_t)len);
    if (err) goto done;
    err = m3_LoadModule(rt, mod);
    if (err) { mod = NULL; goto done; }

    IM3Function fn_info = NULL, fn_apply = NULL;
    if (m3_FindFunctionIn(&fn_apply, mod, "w_filter_apply") != m3Err_none || !fn_apply) {
        err = "Filtro WASM precisa exportar w_filter_apply";
        goto done;
    }
    if (m3_FindFunctionIn(&fn_info, mod, "w_plugin_get_info") == m3Err_none && fn_info) {
        m3_SetResourceLimit(rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
        err = m3_CallV(fn_info);
        if (err) goto done;
        uint32_t ptr = 0;
        err = m3_GetResultsV(fn_info, &ptr);
        if (err) goto done;
        err = read_cstr_copy(mod, ptr, &info);
        if (err) goto done;
    } else {
        info = strdup("{}");
    }

done:
    if (rt) m3_FreeRuntime(rt);
    if (m3env) m3_FreeEnvironment(m3env);
    free(buf);
    jbyteArray out = err ? json_error(env, err) : to_jbytes(env, info ? info : "{}");
    free(info);
    return out;
}

JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmFilterApply(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes, jint p1, jint p2) {
    (void)thiz;
    int active = w_layer_get_active();
    uint32_t *pix = w_layer_get_pixels(active);
    int w = w_layer_get_width(active);
    int h = w_layer_get_height(active);
    if (!pix || w <= 0 || h <= 0) return to_jbytes(env, "Camada ativa inválida");

    size_t len = 0;
    uint8_t *buf = copy_jbytes(env, wasm_bytes, &len);
    if (!buf) return to_jbytes(env, "Módulo WASM vazio ou grande demais");

    IM3Environment m3env = m3_NewEnvironment();
    IM3Runtime rt = m3env ? m3_NewRuntime(m3env, ES_WASM_STACK_BYTES, NULL) : NULL;
    IM3Module mod = NULL;
    char *info = NULL;
    const char *err = NULL;

    if (!rt) { err = "Falha ao criar runtime wasm3"; goto done; }
    m3_SetValidation(rt, true);
    m3_SetResourceLimit(rt, c_m3Limit_MemoryBytes, ES_WASM_MAX_MEM_FILTER);
    m3_SetResourceLimit(rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
    err = m3_ParseModule(m3env, &mod, buf, (uint32_t)len);
    if (err) goto done;
    err = m3_LoadModule(rt, mod);
    if (err) { mod = NULL; goto done; }

    IM3Function fn_info = NULL, fn_apply = NULL, fn_set_layer = NULL;
    if (m3_FindFunctionIn(&fn_apply, mod, "w_filter_apply") != m3Err_none || !fn_apply) {
        err = "Filtro WASM precisa exportar w_filter_apply";
        goto done;
    }
    if (m3_FindFunctionIn(&fn_set_layer, mod, "w_wasm_set_layer") != m3Err_none || !fn_set_layer) {
        err = "Filtro WASM precisa exportar w_wasm_set_layer";
        goto done;
    }
    if (m3_FindFunctionIn(&fn_info, mod, "w_plugin_get_info") == m3Err_none && fn_info) {
        m3_SetResourceLimit(rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
        if (m3_CallV(fn_info) == m3Err_none) {
            uint32_t ptr = 0;
            if (m3_GetResultsV(fn_info, &ptr) == m3Err_none) read_cstr_copy(mod, ptr, &info);
        }
    }

    int workspace_images = json_int_field(info, "workspaceImages", 3);
    if (workspace_images < 1) workspace_images = 1;
    if (workspace_images > 4) workspace_images = 4;

    uint32_t heap = query_heap_base(rt, mod);
    uint64_t img_bytes = (uint64_t)w * (uint64_t)h * 4ULL;
    uint64_t need = (uint64_t)heap + img_bytes * (uint64_t)workspace_images;
    if (need > ES_WASM_MAX_MEM_FILTER) {
        err = "Canvas excede limite de memória do filtro WASM";
        goto done;
    }

    size_t mem_size = 0;
    uint8_t *mem = ensure_memory(rt, mod, need, &mem_size, &err);
    if (!mem) goto done;
    memcpy(mem + heap, pix, (size_t)img_bytes);
    if (workspace_images > 1) memset(mem + heap + img_bytes, 0, (size_t)(img_bytes * (uint64_t)(workspace_images - 1)));

    m3_SetResourceLimit(rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
    err = m3_CallV(fn_set_layer, heap, (int32_t)w, (int32_t)h);
    if (err) goto done;

    m3_SetResourceLimit(rt, c_m3Limit_GasUnits, ES_WASM_FILTER_GAS);
    err = m3_CallV(fn_apply, (int32_t)p1, (int32_t)p2);
    if (err) goto done;

    mem = m3_GetMemory(mod, &mem_size, 0);
    if (!mem || heap + img_bytes > mem_size) {
        err = "Memória WASM corrompida após w_filter_apply";
        goto done;
    }
    memcpy(pix, mem + heap, (size_t)img_bytes);
    w_invalidate_layers();
    force_composite();

done:
    if (rt) m3_FreeRuntime(rt);
    if (m3env) m3_FreeEnvironment(m3env);
    free(info);
    free(buf);
    return err ? to_jbytes(env, err) : NULL;
}

JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmBrushInspect(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes) {
    (void)thiz;
    size_t len = 0;
    uint8_t *buf = copy_jbytes(env, wasm_bytes, &len);
    if (!buf) return json_error(env, "Módulo WASM vazio ou grande demais");
    wasm_brush_state_t tmp;
    const char *err = wb_load(&tmp, buf, len, ES_WASM_MAX_MEM_BRUSH);
    free(buf);
    jbyteArray out = err ? json_error(env, err) : to_jbytes(env, tmp.info_json ? tmp.info_json : "{}");
    wb_free(&tmp);
    return out;
}

JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmBrushBegin(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes, jfloat spacing, jintArray param_values) {
    (void)thiz;
    wb_free(&g_wb);
    size_t len = 0;
    uint8_t *buf = copy_jbytes(env, wasm_bytes, &len);
    if (!buf) return to_jbytes(env, "Módulo WASM vazio ou grande demais");
    const char *err = wb_load(&g_wb, buf, len, ES_WASM_MAX_MEM_BRUSH);
    free(buf);
    if (err) {
        jbyteArray out = to_jbytes(env, err);
        wb_free(&g_wb);
        return out;
    }
    g_wb.active_spacing = spacing > 0.0f ? spacing : g_wb.default_spacing;
    if (g_wb.fn_set_surface) {
        m3_SetResourceLimit(g_wb.rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
        m3_CallV(g_wb.fn_set_surface, esenho_surface);
    }
    if (g_wb.fn_init) {
        m3_SetResourceLimit(g_wb.rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
        m3_CallV(g_wb.fn_init, get_width(), get_height());
    }
    apply_params_jarray(env, &g_wb, param_values);
    return NULL;
}

JNIEXPORT void JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmBrushSetParam(
    JNIEnv *env, jobject thiz, jint param_idx, jint value) {
    (void)env; (void)thiz;
    if (!g_wb.rt || !g_wb.fn_set_param) return;
    m3_SetResourceLimit(g_wb.rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
    m3_CallV(g_wb.fn_set_param, (int32_t)param_idx, (int32_t)value);
}

JNIEXPORT void JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmBrushCancel(
    JNIEnv *env, jobject thiz) {
    (void)env; (void)thiz;
    wb_free(&g_wb);
}

JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmBrushSegment(
    JNIEnv *env, jobject thiz, jint phase, jfloat x, jfloat y, jfloat pressure,
    jint tilt_x, jint tilt_y, jint color, jboolean eraser) {
    (void)thiz;
    if (!g_wb.rt) return to_jbytes(env, "Nenhum brush WASM ativo");
    esenho_wasm_host_t host;
    refresh_host(&host);
    int stroke_pressure = host.map_pressure ? host.map_pressure((int)(pressure * 1000.0f)) : (int)(pressure * 1000.0f);
    int is_eraser = eraser ? 1 : 0;

    if (g_wb.is_segment) {
        struct timespec now;
        clock_gettime(CLOCK_MONOTONIC, &now);
        int64_t ns = (int64_t)now.tv_sec * 1000000000LL + now.tv_nsec;
        float px = (phase == 0) ? x : g_wb.last_dab_x;
        float py = (phase == 0) ? y : g_wb.last_dab_y;
        float dt = g_wb.last_ns ? (float)(ns - g_wb.last_ns) * 1e-9f : 0.0f;
        if (host.stroke_replay) dt = fmaxf(0.001f, hypotf(x - px, y - py) / 240.0f);
        g_wb.last_dab_x = x;
        g_wb.last_dab_y = y;
        g_wb.last_ns = (phase == 2) ? 0 : ns;

        g_active_seg_wb = &g_wb;
        w_brush_dispatch_segment(wasm_segment_trampoline, phase, x, y, px, py,
            (uint32_t)color, is_eraser, stroke_pressure, tilt_x, tilt_y, dt);
        g_active_seg_wb = NULL;
        return NULL;
    }

    int active = w_layer_get_active();
    uint32_t *pixels = w_layer_get_pixels(active);
    int cw = get_width();
    int ch = get_height();
    if (!pixels || cw <= 0 || ch <= 0) return to_jbytes(env, "Camada ativa inválida");

    uint64_t img_bytes = (uint64_t)cw * (uint64_t)ch * 4ULL;
    uint32_t height_bytes = g_wb.uses_height ? (uint32_t)((uint64_t)cw * (uint64_t)ch) : 0;
    uint32_t pixels_off = g_wb.heap_base;
    uint32_t height_off = height_bytes ? align16(pixels_off + (uint32_t)img_bytes) : 0;
    uint64_t need = (height_bytes ? (uint64_t)height_off + height_bytes : (uint64_t)pixels_off + img_bytes);
    if (need > ES_WASM_MAX_MEM_BRUSH) return to_jbytes(env, "Canvas excede limite de memória do brush WASM");

    const char *err = NULL;
    size_t mem_size = 0;
    uint8_t *mem = ensure_memory(g_wb.rt, g_wb.mod, need, &mem_size, &err);
    if (!mem) return to_jbytes(env, err);

    float pNorm = (float)stroke_pressure / 1000.0f;
    if (pNorm < 0.0f) pNorm = 0.0f;
    if (pNorm > 1.0f) pNorm = 1.0f;
    float radius = host.brush_size * 0.5f;
    if (radius < 0.5f) radius = 0.5f;
    int tool_mode = w_brush_get_type();
    int use_tool_mode = !is_eraser && (tool_mode == W_MODE_SMUDGE || tool_mode == W_MODE_BLEND);
    float coverage_f = host.procedural_opacity * host.procedural_flow;
    uint32_t coverage = (uint32_t)(coverage_f * 255.0f + 0.5f);
    int textured = esenho_surface && !is_eraser && !g_wb.uses_surface;
    int capture = !use_tool_mode && (coverage < 255 || textured);
    int symmetry = host.procedural_symmetry;

    float reach = radius * 2.0f + 160.0f;
    float scatter_reach = radius * 3.0f + 8.0f;
    if (scatter_reach > reach) reach = scatter_reach;
    float dirty_reach = (symmetry == 4) ? reach : radius + 4.0f;
    if (g_wb.uses_surface) reach = dirty_reach = radius + 4.0f;

    float spacing = host.procedural_spacing >= 0.0f ? host.procedural_spacing : g_wb.active_spacing;
    if (spacing < 0.02f) spacing = 0.05f;
    float step = radius * 2.0f * spacing;
    if (step < 0.25f) step = 0.25f;

    int box_x0 = 0, box_y0 = 0, box_x1 = -1, box_y1 = -1;
    int dirty_x0 = 0, dirty_y0 = 0, dirty_x1 = -1, dirty_y1 = -1;
    uint8_t *height_host = g_wb.uses_height ? w_get_height_map() : NULL;
    if (g_wb.fn_set_surface) {
        m3_SetResourceLimit(g_wb.rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
        m3_CallV(g_wb.fn_set_surface, esenho_surface);
    }

    M3Result r = m3Err_none;
    if (phase == 0) {
        g_wb.last_pressure = stroke_pressure;
        struct timespec now;
        clock_gettime(CLOCK_MONOTONIC, &now);
        g_wb.last_ns = (int64_t)now.tv_sec * 1000000000LL + now.tv_nsec;
        if (g_wb.fn_stroke_begin) {
            m3_SetResourceLimit(g_wb.rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
            r = m3_CallV(g_wb.fn_stroke_begin, x, y,
                g_wb.accept_pressure ? pNorm : 1.0f,
                g_wb.accept_tilt ? (float)tilt_x : 0.0f,
                g_wb.accept_tilt ? (float)tilt_y : 0.0f,
                (uint32_t)color, is_eraser);
            if (r) return to_jbytes(env, r);
        }
        host.reach_box(x, y, x, y, dirty_reach, cw, ch, &dirty_x0, &dirty_y0, &dirty_x1, &dirty_y1);
        host.reach_box(x, y, x, y, reach, cw, ch, &box_x0, &box_y0, &box_x1, &box_y1);
        if (use_tool_mode) {
            r = wb_render_dab_tool_mode(&g_wb, pixels, pixels_off, height_off, cw, ch, x, y, 0.0f, 0.0f, radius,
                g_wb.accept_pressure ? pNorm : 1.0f, 0.0f, 0.0f, (uint32_t)color,
                (float)tilt_x, (float)tilt_y, reach, coverage_f, coverage, textured, symmetry);
            if (r) return to_jbytes(env, r);
        } else {
            if (capture && host.capture_region) host.capture_region(pixels, cw, box_x0, box_y0, box_x1, box_y1);
            copy_rect_u32((uint32_t *)(mem + pixels_off), pixels, cw, box_x0, box_y0, box_x1, box_y1);
            if (height_host && height_off) copy_rect_u8(mem + height_off, height_host, cw, box_x0, box_y0, box_x1, box_y1);

            r = wb_render_dab_with_symmetry(&g_wb, pixels_off, height_off, cw, ch, x, y, radius,
                g_wb.accept_pressure ? pNorm : 1.0f, 0.0f, 0.0f, (uint32_t)color, is_eraser,
                (float)tilt_x, (float)tilt_y, coverage_f, symmetry);
            if (r) return to_jbytes(env, r);
            mem = m3_GetMemory(g_wb.mod, &mem_size, 0);
            copy_rect_u32(pixels, (const uint32_t *)(mem + pixels_off), cw, box_x0, box_y0, box_x1, box_y1);
            if (height_host && height_off) copy_rect_u8(height_host, mem + height_off, cw, box_x0, box_y0, box_x1, box_y1);
        }

        g_wb.last_dab_x = x;
        g_wb.last_dab_y = y;
        w_mark_dirty_rect(dirty_x0, dirty_y0, dirty_x1, dirty_y1);
        w_invalidate_layers();
    } else if (phase == 1) {
        float dx = x - g_wb.last_dab_x;
        float dy = y - g_wb.last_dab_y;
        float dist = sqrtf(dx * dx + dy * dy);
        if (dist >= step) {
            host.reach_box(g_wb.last_dab_x, g_wb.last_dab_y, x, y, dirty_reach, cw, ch, &dirty_x0, &dirty_y0, &dirty_x1, &dirty_y1);
            host.reach_box(g_wb.last_dab_x, g_wb.last_dab_y, x, y, reach, cw, ch, &box_x0, &box_y0, &box_x1, &box_y1);
            if (capture && host.capture_region) host.capture_region(pixels, cw, box_x0, box_y0, box_x1, box_y1);
            copy_rect_u32((uint32_t *)(mem + pixels_off), pixels, cw, box_x0, box_y0, box_x1, box_y1);
            if (height_host && height_off) copy_rect_u8(mem + height_off, height_host, cw, box_x0, box_y0, box_x1, box_y1);

            struct timespec now;
            clock_gettime(CLOCK_MONOTONIC, &now);
            int64_t now_ns = (int64_t)now.tv_sec * 1000000000LL + now.tv_nsec;
            float dt = g_wb.last_ns > 0 ? (float)(now_ns - g_wb.last_ns) / 1000000000.0f : 1.0f / 60.0f;
            if (host.stroke_replay) dt = fmaxf(0.001f, dist / 240.0f);
            float speed = dt > 0.0001f ? dist / dt : 0.0f;
            float angle_deg = atan2f(dy, dx) * 180.0f / 3.14159265f;
            int steps = (int)(dist / step);
            if (radius >= 16.0f) {
                int max_steps = (int)(2000.0f / radius);
                if (max_steps < 16) max_steps = 16;
                if (max_steps > 64) max_steps = 64;
                if (steps > max_steps) steps = max_steps;
            }
            if (steps < 1) steps = 1;
            float step_dx = dx / (float)steps;
            float step_dy = dy / (float)steps;
            for (int s = 1; s <= steps; s++) {
                float t = (float)s / (float)steps;
                float ix = g_wb.last_dab_x + dx * t;
                float iy = g_wb.last_dab_y + dy * t;
                float dab_p = ((float)g_wb.last_pressure + ((float)stroke_pressure - (float)g_wb.last_pressure) * t) / 1000.0f;
                if (use_tool_mode) {
                    r = wb_render_dab_tool_mode(&g_wb, pixels, pixels_off, height_off, cw, ch, ix, iy, step_dx, step_dy, radius,
                        g_wb.accept_pressure ? dab_p : 1.0f,
                        g_wb.accept_angle ? angle_deg : 0.0f,
                        g_wb.accept_speed ? speed : 0.0f, (uint32_t)color,
                        (float)tilt_x, (float)tilt_y, reach, coverage_f, coverage, textured, symmetry);
                } else {
                    r = wb_render_dab_with_symmetry(&g_wb, pixels_off, height_off, cw, ch, ix, iy, radius,
                        g_wb.accept_pressure ? dab_p : 1.0f,
                        g_wb.accept_angle ? angle_deg : 0.0f,
                        g_wb.accept_speed ? speed : 0.0f, (uint32_t)color, is_eraser,
                        (float)tilt_x, (float)tilt_y, coverage_f, symmetry);
                }
                if (r) return to_jbytes(env, r);
            }
            if (!use_tool_mode) {
                mem = m3_GetMemory(g_wb.mod, &mem_size, 0);
                copy_rect_u32(pixels, (const uint32_t *)(mem + pixels_off), cw, box_x0, box_y0, box_x1, box_y1);
                if (height_host && height_off) copy_rect_u8(height_host, mem + height_off, cw, box_x0, box_y0, box_x1, box_y1);
            }
            g_wb.last_dab_x = x;
            g_wb.last_dab_y = y;
            g_wb.last_pressure = stroke_pressure;
            g_wb.last_ns = now_ns;
            w_mark_dirty_rect(dirty_x0, dirty_y0, dirty_x1, dirty_y1);
        }
    } else if (phase == 2) {
        if (g_wb.fn_stroke_end) {
            m3_SetResourceLimit(g_wb.rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
            m3_CallV(g_wb.fn_stroke_end);
        }
        w_invalidate_layers();
        force_composite();
        g_wb.last_ns = 0;
    }

    if (capture && host.apply_region && box_x1 >= box_x0 && box_y1 >= box_y0) {
        host.apply_region(pixels, cw, box_x0, box_y0, box_x1, box_y1, coverage, textured);
        w_invalidate_layers();
        if (phase == 2) force_composite();
    }
    return NULL;
}

JNIEXPORT jintArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmBrushPreview(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes, jint color, jfloat spacing, jintArray param_values) {
    (void)thiz;
    size_t len = 0;
    uint8_t *buf = copy_jbytes(env, wasm_bytes, &len);
    if (!buf) return NULL;
    wasm_brush_state_t wb;
    if (wb_load(&wb, buf, len, ES_WASM_MAX_MEM_BRUSH) != NULL) {
        free(buf);
        wb_free(&wb);
        return NULL;
    }
    free(buf);
    if (wb.fn_set_surface) {
        m3_SetResourceLimit(wb.rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
        m3_CallV(wb.fn_set_surface, esenho_surface);
    }
    enum { W = 320, H = 88, N = W * H };
    if (wb.fn_init) {
        m3_SetResourceLimit(wb.rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
        m3_CallV(wb.fn_init, W, H);
    }
    apply_params_jarray(env, &wb, param_values);

    uint32_t *pixels = (uint32_t *)calloc(N, wb.is_segment ? 6 * sizeof(uint32_t) : (sizeof(uint32_t) * (wb.preview_ink ? 2 : 1) + 1));
    if (!pixels) { wb_free(&wb); return NULL; }
    float opacity = 1.0f;
    if (wb.is_segment) {
        g_active_seg_wb = &wb;
        w_brush_preview_segment(wasm_segment_trampoline, pixels, W, H, (uint32_t)color);
        g_active_seg_wb = NULL;
    } else {
        uint32_t *before = pixels + N;
        uint8_t *relief = (uint8_t *)(before + (wb.preview_ink ? N : 0));
        if (wb.preview_ink) {
            for (int y = 10; y < H - 10; ++y)
                for (int x = 16; x < W - 16; ++x)
                    if ((x - 16) % 18 < 12) before[y * W + x] = (uint32_t)color;
            memcpy(pixels, before, N * sizeof(*pixels));
        }
        uint32_t pixels_off = wb.heap_base;
        uint32_t relief_off = align16(pixels_off + N * 4u);
        size_t mem_size = 0;
        uint8_t *mem = ensure_memory(wb.rt, wb.mod, (uint64_t)relief_off + N, &mem_size, NULL);
        if (!mem) { free(pixels); wb_free(&wb); return NULL; }
        memcpy(mem + pixels_off, pixels, N * 4u);
        memset(mem + relief_off, 0, N);

        esenho_wasm_host_t host;
        refresh_host(&host);
        float radius = fminf(32.0f, host.brush_size * 0.5f);
        float use_spacing = spacing > 0.0f ? spacing : wb.default_spacing;
        float step = fmaxf(2.0f, radius * 2.0f * use_spacing);
        opacity = host.procedural_flow * host.procedural_opacity;
        if (wb.fn_stroke_begin) {
            m3_SetResourceLimit(wb.rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
            m3_CallV(wb.fn_stroke_begin, 36.0f, 44.0f, 0.5f, 0.0f, 0.0f, (uint32_t)color, 0);
        }
        for (float x = 36.0f; x <= W - 36.0f; x += step) {
            float t = (x - 36.0f) / (W - 72.0f);
            if (wb.fn_set_context) {
                m3_SetResourceLimit(wb.rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
                m3_CallV(wb.fn_set_context, 0, 0.0f, 0.0f, relief_off, opacity);
            }
            m3_SetResourceLimit(wb.rt, c_m3Limit_GasUnits, ES_WASM_SEGMENT_GAS);
            if (m3_CallV(wb.fn_render_dab, pixels_off, W, H, x, 44.0f - 12.0f * sinf(t * 6.28f),
                radius, wb.accept_pressure ? 0.35f + 0.65f * sinf(t * 3.14f) : 1.0f,
                wb.accept_angle ? -17.0f * cosf(t * 6.28f) : 0.0f,
                wb.accept_speed ? 240.0f : 0.0f, (uint32_t)color, 0) != m3Err_none) {
                free(pixels);
                wb_free(&wb);
                return NULL;
            }
        }
        if (wb.fn_stroke_end) {
            m3_SetResourceLimit(wb.rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
            m3_CallV(wb.fn_stroke_end);
        }
        mem = m3_GetMemory(wb.mod, &mem_size, 0);
        memcpy(pixels, mem + pixels_off, N * 4u);
        (void)relief;
        if (wb.preview_ink) {
            w_brush_apply_coverage(pixels, before, N, (uint32_t)(opacity * 255.0f + 0.5f));
            opacity = 1.0f;
        }
    }

    for (int i = 0; i < N; ++i) {
        uint32_t p = pixels[i];
        pixels[i] = ((uint32_t)((p >> 24) * opacity + 0.5f) << 24) | ((p & 255) << 16) | (p & 0xff00) | ((p >> 16) & 255);
    }
    jintArray result = (*env)->NewIntArray(env, N);
    if (result) (*env)->SetIntArrayRegion(env, result, 0, N, (const jint *)pixels);
    free(pixels);
    wb_free(&wb);
    return result;
}

static int is_valid_pattern_fn(IM3Function fn) {
    if (!fn || m3_GetArgCount(fn) != 5 || m3_GetRetCount(fn) != 1) return 0;
    for (uint32_t i = 0; i < 5; i++) {
        if (m3_GetArgType(fn, i) != c_m3Type_i32) return 0;
    }
    return m3_GetRetType(fn, 0) == c_m3Type_i32;
}

static int is_valid_pattern_info_fn(IM3Function fn) {
    return fn && m3_GetArgCount(fn) == 0 && m3_GetRetCount(fn) == 1 &&
           m3_GetRetType(fn, 0) == c_m3Type_i32;
}

static void write_le_u32(uint8_t *dst, uint32_t v) {
    dst[0] = (uint8_t)(v & 0xFFu);
    dst[1] = (uint8_t)((v >> 8) & 0xFFu);
    dst[2] = (uint8_t)((v >> 16) & 0xFFu);
    dst[3] = (uint8_t)((v >> 24) & 0xFFu);
}

static void write_le_f32(uint8_t *dst, float f) {
    uint32_t bits = 0;
    memcpy(&bits, &f, sizeof(bits));
    write_le_u32(dst, bits);
}

static int32_t read_le_i32(const uint8_t *src) {
    uint32_t v = (uint32_t)src[0] |
                 ((uint32_t)src[1] << 8) |
                 ((uint32_t)src[2] << 16) |
                 ((uint32_t)src[3] << 24);
    int32_t s = 0;
    memcpy(&s, &v, sizeof(s));
    return s;
}

static float read_le_f32(const uint8_t *src) {
    uint32_t v = (uint32_t)src[0] |
                 ((uint32_t)src[1] << 8) |
                 ((uint32_t)src[2] << 16) |
                 ((uint32_t)src[3] << 24);
    float f = 0.0f;
    memcpy(&f, &v, sizeof(f));
    return f;
}

JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmPatternInspect(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes) {
    (void)thiz;
    size_t len = 0;
    uint8_t *buf = copy_jbytes(env, wasm_bytes, &len);
    if (!buf) return json_error(env, "Módulo WASM vazio ou grande demais");

    IM3Environment m3env = m3_NewEnvironment();
    IM3Runtime rt = m3env ? m3_NewRuntime(m3env, ES_WASM_STACK_BYTES, NULL) : NULL;
    IM3Module mod = NULL;
    char *info = NULL;
    const char *err = NULL;

    if (!rt) { err = "Falha ao criar runtime wasm3"; goto done; }
    m3_SetValidation(rt, true);
    m3_SetResourceLimit(rt, c_m3Limit_MemoryBytes, ES_WASM_MAX_MEM_PATTERN);
    m3_SetResourceLimit(rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
    err = m3_ParseModule(m3env, &mod, buf, (uint32_t)len);
    if (err) goto done;
    err = m3_LoadModule(rt, mod);
    if (err) { mod = NULL; goto done; }

    IM3Function fn_gen = NULL, fn_info = NULL;
    if (m3_FindFunctionIn(&fn_gen, mod, "w_pattern_generate") != m3Err_none || !fn_gen) {
        err = "Padrão WASM precisa exportar w_pattern_generate";
        goto done;
    }
    if (!is_valid_pattern_fn(fn_gen)) {
        err = "Assinatura inválida em w_pattern_generate (esperado: 5 i32 -> i32)";
        goto done;
    }
    if (m3_FindFunctionIn(&fn_info, mod, "w_pattern_get_info") == m3Err_none && fn_info) {
        if (!is_valid_pattern_info_fn(fn_info)) {
            err = "Assinatura inválida em w_pattern_get_info (esperado: () -> i32)";
            goto done;
        }
        m3_SetResourceLimit(rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
        err = m3_CallV(fn_info);
        if (err) goto done;
        uint32_t ptr = 0;
        err = m3_GetResultsV(fn_info, &ptr);
        if (err) goto done;
        err = read_cstr_copy(mod, ptr, &info);
        if (err) goto done;
    } else {
        info = strdup("{}");
    }

done:
    if (rt) m3_FreeRuntime(rt);
    if (m3env) m3_FreeEnvironment(m3env);
    free(buf);
    jbyteArray out = err ? json_error(env, err) : to_jbytes(env, info ? info : "{}");
    free(info);
    return out;
}

JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeWasmPatternEvaluate(
    JNIEnv *env, jobject thiz, jbyteArray wasm_bytes,
    jfloat left, jfloat top, jfloat right, jfloat bottom,
    jfloat spacing, jfloat angle_deg, jfloat jitter, jint seed, jint max_points) {
    (void)thiz;
    size_t len = 0;
    uint8_t *buf = copy_jbytes(env, wasm_bytes, &len);
    if (!buf) return to_pattern_error(env, "Módulo WASM vazio ou grande demais");

    int32_t max_pts = max_points;
    if (max_pts < 1) max_pts = 1;
    if (max_pts > ES_WASM_PATTERN_MAX_POINTS) max_pts = ES_WASM_PATTERN_MAX_POINTS;
    int32_t max_polys = max_pts;

    IM3Environment m3env = m3_NewEnvironment();
    IM3Runtime rt = m3env ? m3_NewRuntime(m3env, ES_WASM_STACK_BYTES, NULL) : NULL;
    IM3Module mod = NULL;
    int32_t *out_counts = NULL;
    float *out_pts = NULL;
    uint8_t *packed = NULL;
    const char *err = NULL;
    char err_buf[128];
    jbyteArray result = NULL;

    if (!rt) { err = "Falha ao criar runtime wasm3"; goto done; }
    m3_SetValidation(rt, true);
    m3_SetResourceLimit(rt, c_m3Limit_MemoryBytes, ES_WASM_MAX_MEM_PATTERN);
    m3_SetResourceLimit(rt, c_m3Limit_GasUnits, ES_WASM_INFO_GAS);
    err = m3_ParseModule(m3env, &mod, buf, (uint32_t)len);
    if (err) goto done;
    err = m3_LoadModule(rt, mod);
    if (err) { mod = NULL; goto done; }

    IM3Function fn_gen = NULL;
    if (m3_FindFunctionIn(&fn_gen, mod, "w_pattern_generate") != m3Err_none || !fn_gen) {
        err = "Padrão WASM precisa exportar w_pattern_generate";
        goto done;
    }
    if (!is_valid_pattern_fn(fn_gen)) {
        err = "Assinatura inválida em w_pattern_generate (esperado: 5 i32 -> i32)";
        goto done;
    }

    uint32_t heap = query_heap_base(rt, mod);
    if (heap > ES_WASM_MAX_MEM_PATTERN) {
        err = "heap_base do padrão WASM excede limite de memória";
        goto done;
    }
    uint64_t in_off64 = (uint64_t)heap;
    uint64_t pts_off64 = (in_off64 + (uint64_t)sizeof(w_pattern_input_t) + 15ULL) & ~15ULL;
    uint64_t counts_off64 = (pts_off64 + (uint64_t)max_pts * 12ULL + 15ULL) & ~15ULL;
    uint64_t need = counts_off64 + (uint64_t)max_polys * 4ULL;
    if (need > ES_WASM_MAX_MEM_PATTERN) {
        err = "Buffers do padrão WASM excedem limite de memória";
        goto done;
    }
    uint32_t in_off = (uint32_t)in_off64;
    uint32_t pts_off = (uint32_t)pts_off64;
    uint32_t counts_off = (uint32_t)counts_off64;

    size_t mem_size = 0;
    uint8_t *mem = ensure_memory(rt, mod, need, &mem_size, &err);
    if (!mem) goto done;

    w_pattern_input_t input;
    input.left = left;
    input.top = top;
    input.right = right;
    input.bottom = bottom;
    input.width = right - left;
    input.height = bottom - top;
    input.cx = (left + right) * 0.5f;
    input.cy = (top + bottom) * 0.5f;
    input.spacing = spacing;
    input.angle_deg = angle_deg;
    input.jitter = jitter;
    input.seed = (uint32_t)seed;
    memcpy(mem + in_off, &input, sizeof(input));
    memset(mem + counts_off, 0, (size_t)max_polys * sizeof(int32_t));

    m3_SetResourceLimit(rt, c_m3Limit_GasUnits, ES_WASM_PATTERN_GAS);
    err = m3_CallV(fn_gen, in_off, pts_off, max_pts, counts_off, max_polys);
    if (err) goto done;
    int32_t poly_count = 0;
    err = m3_GetResultsV(fn_gen, &poly_count);
    if (err) goto done;

    mem = m3_GetMemory(mod, &mem_size, 0);
    if (!mem || need > mem_size) {
        err = "Memória linear inválida após execução do padrão WASM";
        goto done;
    }
    if (poly_count < 0) {
        snprintf(err_buf, sizeof(err_buf), "Padrão WASM retornou erro (%d)", (int)poly_count);
        err = err_buf;
        goto done;
    }
    if (poly_count > max_polys) {
        err = "Padrão WASM excedeu limite de polilinhas";
        goto done;
    }

    out_counts = (int32_t *)malloc((size_t)(poly_count > 0 ? poly_count : 1) * sizeof(int32_t));
    out_pts = (float *)malloc((size_t)max_pts * 3u * sizeof(float));
    if (!out_counts || !out_pts) {
        err = "Sem memória para saída do padrão WASM";
        goto done;
    }

    int32_t raw_total = 0;
    int32_t out_poly_count = 0;
    int32_t out_total_pts = 0;
    for (int32_t i = 0; i < poly_count; i++) {
        int32_t cnt = read_le_i32(mem + counts_off + (size_t)i * 4u);
        if (cnt < 0 || cnt > max_pts - raw_total) {
            err = "Padrão WASM excedeu limite de pontos";
            goto done;
        }
        int32_t kept = 0;
        for (int32_t j = 0; j < cnt; j++) {
            const uint8_t *p = mem + pts_off + (size_t)(raw_total + j) * 12u;
            float x = read_le_f32(p);
            float y = read_le_f32(p + 4);
            float pr = read_le_f32(p + 8);
            if (!isfinite(x) || !isfinite(y)) continue;
            if (!isfinite(pr)) pr = 1.0f;
            if (pr < 0.05f) pr = 0.05f;
            if (pr > 1.0f) pr = 1.0f;
            size_t dst_idx = (size_t)(out_total_pts + kept) * 3u;
            out_pts[dst_idx] = x;
            out_pts[dst_idx + 1u] = y;
            out_pts[dst_idx + 2u] = pr;
            kept++;
        }
        raw_total += cnt;
        if (kept > 0) {
            out_counts[out_poly_count++] = kept;
            out_total_pts += kept;
        }
    }

    size_t packed_len = 1u + 4u + (size_t)out_poly_count * 4u + (size_t)out_total_pts * 12u;
    packed = (uint8_t *)malloc(packed_len);
    if (!packed) {
        err = "Sem memória para empacotar saída do padrão WASM";
        goto done;
    }
    packed[0] = 1;
    write_le_u32(packed + 1u, (uint32_t)out_poly_count);
    size_t cursor = 5u;
    for (int32_t i = 0; i < out_poly_count; i++) {
        write_le_u32(packed + cursor, (uint32_t)out_counts[i]);
        cursor += 4u;
    }
    for (int32_t i = 0; i < out_total_pts * 3; i++) {
        write_le_f32(packed + cursor, out_pts[i]);
        cursor += 4u;
    }
    result = (*env)->NewByteArray(env, (jsize)packed_len);
    if (result) (*env)->SetByteArrayRegion(env, result, 0, (jsize)packed_len, (const jbyte *)packed);

done:
    free(packed);
    free(out_pts);
    free(out_counts);
    if (rt) m3_FreeRuntime(rt);
    if (m3env) m3_FreeEnvironment(m3env);
    free(buf);
    if (err) return to_pattern_error(env, err);
    return result ? result : to_pattern_error(env, "Falha ao alocar saída do padrão WASM");
}

#endif /* ESENHO_WASM3 */
