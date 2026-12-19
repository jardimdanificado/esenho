/**
 * Pure C11 QuickJS scripting runtime + full Android API v2 compatible host.
 * Zero Java, zero JNI. Runs unmodified android/app/src/main/res/raw/esenho_script_api.js
 * directly against libesenho_wagnostic.so.
 */

#include "esenho_core.h"
#include "quickjs.h"

#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

typedef struct {
    ec_script_invoke_fn invoke;
    ec_script_stop_fn should_stop;
    void *user_data;
    double started;
} ec_script_host_t;

static double ec_cpu_seconds(void) {
    struct timespec t;
    clock_gettime(CLOCK_THREAD_CPUTIME_ID, &t);
    return (double)t.tv_sec + (double)t.tv_nsec / 1e9;
}

static int ec_interrupt_script(JSRuntime *rt, void *opaque) {
    (void)rt;
    ec_script_host_t *host = (ec_script_host_t *)opaque;
    if (ec_cpu_seconds() - host->started > 30.0) return 1;
    if (host->should_stop && host->should_stop(host->user_data)) return 1;
    return 0;
}

static JSValue ec_host_call(JSContext *ctx, JSValueConst self, int argc, JSValueConst *argv) {
    (void)self;
    ec_script_host_t *host = (ec_script_host_t *)JS_GetContextOpaque(ctx);
    if (ec_interrupt_script(JS_GetRuntime(ctx), host)) {
        return JS_ThrowInternalError(ctx, "Script interrompido");
    }
    if (argc != 2) return JS_ThrowTypeError(ctx, "Comando e argumentos obrigatorios");
    const char *op = JS_ToCString(ctx, argv[0]);
    size_t len = 0;
    const char *args = JS_ToCStringLen(ctx, &len, argv[1]);
    if (!op || !args) {
        JS_FreeCString(ctx, op);
        JS_FreeCString(ctx, args);
        return JS_EXCEPTION;
    }
    size_t out_len = 0;
    char *resp = host->invoke ? host->invoke(host->user_data, op, args, len, &out_len) : NULL;
    JS_FreeCString(ctx, op);
    JS_FreeCString(ctx, args);
    if (!resp) return JS_ThrowInternalError(ctx, "Resposta nativa ausente");
    JSValue val = JS_NewStringLen(ctx, resp, out_len ? out_len : strlen(resp));
    free(resp);
    return val;
}

static JSValue ec_eval_buf(JSContext *ctx, const char *src, size_t len, const char *filename) {
    char *data = (char *)js_malloc(ctx, len + 1);
    if (!data) return JS_ThrowOutOfMemory(ctx);
    memcpy(data, src, len);
    data[len] = '\0';
    JSValue val = JS_Eval(ctx, data, len, filename, JS_EVAL_TYPE_GLOBAL);
    js_free(ctx, data);
    return val;
}

EC_API void ec_script_free(char *ptr) { free(ptr); }

EC_API char *ec_script_exec(
    const char *bootstrap_js, size_t bootstrap_len,
    const char *source_js, size_t source_len,
    ec_script_invoke_fn invoke, ec_script_stop_fn should_stop, void *user_data
) {
    if (!source_js) {
        char *e = (char *)malloc(16);
        if (e) snprintf(e, 16, "Script vazio");
        return e;
    }
    JSRuntime *rt = JS_NewRuntime();
    if (!rt) return NULL;
    JS_SetMemoryLimit(rt, 64 * 1024 * 1024);
    JS_SetMaxStackSize(rt, 512 * 1024);
    JSContext *ctx = JS_NewContext(rt);
    if (!ctx) { JS_FreeRuntime(rt); return NULL; }

    ec_script_host_t host = { invoke, should_stop, user_data, ec_cpu_seconds() };
    JS_SetContextOpaque(ctx, &host);
    JS_SetInterruptHandler(rt, ec_interrupt_script, &host);
    JSValue global = JS_GetGlobalObject(ctx);
    JS_SetPropertyStr(ctx, global, "__esenhoHost", JS_NewCFunction(ctx, ec_host_call, "__esenhoHost", 2));
    JS_FreeValue(ctx, global);

    JSValue val = (bootstrap_js && bootstrap_len > 0)
        ? ec_eval_buf(ctx, bootstrap_js, bootstrap_len, "esenho-api.js") : JS_UNDEFINED;
    if (!JS_IsException(val)) {
        JS_FreeValue(ctx, val);
        val = ec_eval_buf(ctx, source_js, source_len ? source_len : strlen(source_js), "script.js");
    }
    if (!JS_IsException(val)) {
        JSContext *jc = NULL;
        int res;
        while ((res = JS_ExecutePendingJob(rt, &jc)) > 0) {}
        if (res < 0) { JS_FreeValue(ctx, val); val = JS_EXCEPTION; }
    }
    char *err = NULL;
    if (JS_IsException(val)) {
        JSValue exc = JS_GetException(ctx);
        JSValue st = JS_GetPropertyStr(ctx, exc, "stack");
        const char *msg = JS_ToCString(ctx, exc);
        const char *tr = JS_IsUndefined(st) ? NULL : JS_ToCString(ctx, st);
        const char *desc = msg ? msg : "Erro JavaScript";
        size_t sz = strlen(desc) + (tr ? strlen(tr) : 0) + 2;
        err = (char *)malloc(sz);
        if (err) snprintf(err, sz, "%s%s%s", desc, tr ? "\n" : "", tr ? tr : "");
        JS_FreeCString(ctx, msg); JS_FreeCString(ctx, tr);
        JS_FreeValue(ctx, st); JS_FreeValue(ctx, exc);
    }
    JS_FreeValue(ctx, val);
    JS_FreeContext(ctx);
    JS_FreeRuntime(rt);
    return err;
}

/* ── Full Android API v2 C Host State ── */
#define EC_MAX_GUIDES   64
#define EC_MAX_GROUPS   32
#define EC_MAX_PALETTES 16
#define EC_MAX_CURVES   32
#define EC_MAX_FRAMES   64
#define EC_MAX_KV       64
#define EC_MAX_PIVOTS   32

typedef struct {
    char id[32], name[64];
    int32_t visible, locked;
    float *xy;
    int32_t float_count;
    ec_fill_pattern_t pattern;
    float spacing, angle_deg, overshoot, jitter;
    int32_t seed;
} ec_host_guide_t;

typedef struct {
    char id[32], name[64], parent_id[32];
    int32_t visible, collapsed;
    int32_t layer_ids[64];
    int32_t layer_count;
} ec_host_group_t;

typedef struct {
    char id[32], name[64];
    uint32_t colors[64];
    int32_t count;
} ec_host_palette_t;

typedef struct {
    char id[64], name[64];
    ec_curve_t curve;
} ec_host_curve_t;

typedef struct {
    char key[64];
    char *val;
} ec_host_kv_t;

typedef struct {
    char name[64];
    float mat[6];
} ec_host_pivot_t;

typedef struct {
    JSRuntime *rt;
    JSContext *ctx;
    uint32_t color_rgba;
    char tool[32];
    float brush_size, brush_opacity;
    float last_x, last_y;
    int32_t stroke_active, eraser, selection_op;
    float space_mat[6];
    float view_mat[6];
    float view_zoom, view_rot, view_x, view_y;
    int32_t wand_tol, wand_contig;

    char layer_names[64][64];

    /* Floating Transform */
    int32_t tf_active, tf_w, tf_h;
    uint32_t *tf_src;
    float tf_dst[8];
    ec_transform_mode_t tf_mode;
    ec_transform_interp_t tf_interp;

    /* Clipboard */
    uint32_t *clip_px;
    int32_t clip_w, clip_h;

    /* Animation Frames (layer snapshots) */
    int32_t anim_fps, anim_loop, anim_cur;
    int32_t anim_count;
    int32_t anim_durations[EC_MAX_FRAMES];
    int32_t anim_layer_ids[EC_MAX_FRAMES];

    /* Metadata tables */
    ec_host_guide_t guides[EC_MAX_GUIDES];
    int32_t guide_count, selected_guide;
    ec_host_group_t groups[EC_MAX_GROUPS];
    int32_t group_count;
    ec_host_palette_t palettes[EC_MAX_PALETTES];
    int32_t palette_count, active_palette;
    ec_host_curve_t curves[EC_MAX_CURVES];
    int32_t curve_count;
    ec_curve_runtime_t curve_rt;
    ec_host_kv_t kv[EC_MAX_KV];
    int32_t kv_count;
    ec_host_pivot_t pivots[EC_MAX_PIVOTS];
    int32_t pivot_count;
} ec_api_host_t;

static void ec_host_free(ec_api_host_t *h) {
    for (int i = 0; i < h->guide_count; i++) free(h->guides[i].xy);
    for (int i = 0; i < h->kv_count; i++) free(h->kv[i].val);
    free(h->tf_src);
    free(h->clip_px);
}

static char *ec_dup(const char *s, size_t *out_len) {
    size_t n = strlen(s);
    char *p = (char *)malloc(n + 1);
    if (!p) return NULL;
    memcpy(p, s, n + 1);
    if (out_len) *out_len = n;
    return p;
}

static char *ec_jwrap_ok(JSContext *ctx, JSValue val, size_t *out_len) {
    JSValue wrap = JS_NewObject(ctx);
    JS_SetPropertyStr(ctx, wrap, "value", val);
    JSValue j = JS_JSONStringify(ctx, wrap, JS_UNDEFINED, JS_UNDEFINED);
    JS_FreeValue(ctx, wrap);
    const char *s = JS_ToCString(ctx, j);
    char *ret = ec_dup(s ? s : "{\"value\":null}", out_len);
    JS_FreeCString(ctx, s);
    JS_FreeValue(ctx, j);
    return ret;
}

static char *ec_jok_null(size_t *out_len) { return ec_dup("{\"value\":null}", out_len); }

static char *ec_jerr(const char *msg, size_t *out_len) {
    char buf[512];
    snprintf(buf, sizeof(buf), "{\"error\":\"%s\"}", msg);
    return ec_dup(buf, out_len);
}

static int ec_jf(JSContext *ctx, JSValueConst o, const char *k, float *out) {
    JSValue v = JS_GetPropertyStr(ctx, o, k);
    if (JS_IsUndefined(v) || JS_IsNull(v)) { JS_FreeValue(ctx, v); return 0; }
    double d = 0.0;
    int ok = JS_ToFloat64(ctx, &d, v) == 0 && isfinite(d);
    JS_FreeValue(ctx, v);
    if (ok) *out = (float)d;
    return ok;
}

static int ec_ji(JSContext *ctx, JSValueConst o, const char *k, int32_t *out) {
    JSValue v = JS_GetPropertyStr(ctx, o, k);
    if (JS_IsUndefined(v) || JS_IsNull(v)) { JS_FreeValue(ctx, v); return 0; }
    int32_t iv = 0;
    int ok = JS_ToInt32(ctx, &iv, v) == 0;
    JS_FreeValue(ctx, v);
    if (ok) *out = iv;
    return ok;
}

static int ec_js_str(JSContext *ctx, JSValueConst o, const char *k, char *out, size_t cap) {
    JSValue v = JS_GetPropertyStr(ctx, o, k);
    if (!JS_IsString(v)) { JS_FreeValue(ctx, v); return 0; }
    const char *s = JS_ToCString(ctx, v);
    int ok = 0;
    if (s) { snprintf(out, cap, "%s", s); ok = 1; }
    JS_FreeCString(ctx, s);
    JS_FreeValue(ctx, v);
    return ok;
}

static int ec_parse_color(const char *s, uint32_t *out_rgba) {
    if (!s || s[0] != '#') return 0;
    size_t len = strlen(s + 1);
    unsigned int r = 0, g = 0, b = 0, a = 255;
    if (len == 6) {
        if (sscanf(s + 1, "%02x%02x%02x", &r, &g, &b) != 3) return 0;
    } else if (len == 8) {
        if (sscanf(s + 1, "%02x%02x%02x%02x", &a, &r, &g, &b) != 4) return 0;
    } else return 0;
    *out_rgba = (a << 24) | (b << 16) | (g << 8) | r;
    return 1;
}

static int ec_jc(JSContext *ctx, JSValueConst o, const char *k, uint32_t *out_rgba) {
    JSValue v = JS_GetPropertyStr(ctx, o, k);
    if (JS_IsUndefined(v) || JS_IsNull(v)) { JS_FreeValue(ctx, v); return 0; }
    int ok = 0;
    if (JS_IsString(v)) {
        const char *s = JS_ToCString(ctx, v);
        ok = s && ec_parse_color(s, out_rgba);
        JS_FreeCString(ctx, s);
    } else {
        int64_t argb = 0;
        if (JS_ToInt64(ctx, &argb, v) == 0) {
            uint32_t c = (uint32_t)argb;
            *out_rgba = ((c >> 24) << 24) | ((c & 255u) << 16) | (c & 0xff00u) | ((c >> 16) & 255u);
            ok = 1;
        }
    }
    JS_FreeValue(ctx, v);
    return ok;
}

static void ec_read_space(JSContext *ctx, JSValueConst args, float mat[6]) {
    mat[0] = 1.f; mat[1] = 0.f; mat[2] = 0.f; mat[3] = 1.f; mat[4] = 0.f; mat[5] = 0.f;
    JSValue sp = JS_GetPropertyStr(ctx, args, "space");
    if (JS_IsObject(sp)) {
        JSValue m = JS_GetPropertyStr(ctx, sp, "matrix");
        if (JS_IsArray(ctx, m)) {
            for (int i = 0; i < 6; i++) {
                JSValue e = JS_GetPropertyUint32(ctx, m, (uint32_t)i);
                double d = mat[i];
                if (JS_ToFloat64(ctx, &d, e) == 0 && isfinite(d)) mat[i] = (float)d;
                JS_FreeValue(ctx, e);
            }
        }
        JS_FreeValue(ctx, m);
    }
    JS_FreeValue(ctx, sp);
}

static uint32_t ec_rgba_to_argb(uint32_t c) {
    return (c & 0xff00ff00u) | ((c & 255u) << 16) | ((c >> 16) & 255u);
}

static const char *ec_blend_name(int32_t mode) {
    static const char *names[] = {
        "normal", "multiply", "screen", "overlay", "darken", "lighten",
        "dodge", "burn", "hardlight", "softlight", "difference", "exclusion"
    };
    return (mode >= 0 && mode < 12) ? names[mode] : "normal";
}

static int32_t ec_blend_from_name(const char *s) {
    static const char *names[] = {
        "normal", "multiply", "screen", "overlay", "darken", "lighten",
        "dodge", "burn", "hardlight", "softlight", "difference", "exclusion"
    };
    for (int i = 0; i < 12; i++) if (strcasecmp(s, names[i]) == 0) return i;
    return 0;
}

static JSValue ec_layer_obj(JSContext *ctx, ec_api_host_t *h, int32_t id) {
    JSValue o = JS_NewObject(ctx);
    JS_SetPropertyStr(ctx, o, "id", JS_NewInt32(ctx, id));
    const char *nm = (id >= 0 && id < 64 && h->layer_names[id][0]) ? h->layer_names[id] : "Camada";
    JS_SetPropertyStr(ctx, o, "name", JS_NewString(ctx, nm));
    JS_SetPropertyStr(ctx, o, "opacity", JS_NewFloat64(ctx, (double)ec_layer_get_opacity(id) / 255.0));
    JS_SetPropertyStr(ctx, o, "visible", JS_NewBool(ctx, ec_layer_get_visible(id)));
    JS_SetPropertyStr(ctx, o, "blendMode", JS_NewString(ctx, ec_blend_name(ec_layer_get_blend_mode(id))));
    JS_SetPropertyStr(ctx, o, "alphaLock", JS_NewBool(ctx, ec_layer_get_alpha_lock(id)));
    JS_SetPropertyStr(ctx, o, "clipping", JS_NewBool(ctx, ec_layer_get_clipping(id)));
    return o;
}

static ec_fill_pattern_t ec_pattern_from_name(const char *s) {
    if (!s) return EC_FILL_PARALLEL;
    if (!strcasecmp(s, "CROSSHATCH")) return EC_FILL_CROSSHATCH;
    if (!strcasecmp(s, "TRIPLE_HATCH")) return EC_FILL_TRIPLE_HATCH;
    if (!strcasecmp(s, "DIAMOND_HATCH")) return EC_FILL_DIAMOND_HATCH;
    if (!strcasecmp(s, "CONTOUR_INSET")) return EC_FILL_CONTOUR_INSET;
    if (!strcasecmp(s, "CONTOUR_OUTLINE")) return EC_FILL_CONTOUR_OUTLINE;
    if (!strcasecmp(s, "CONCENTRIC_CIRCLES")) return EC_FILL_CONCENTRIC_CIRCLES;
    if (!strcasecmp(s, "RADIAL_RAYS")) return EC_FILL_RADIAL_RAYS;
    if (!strcasecmp(s, "BRICK_GRID")) return EC_FILL_BRICK_GRID;
    if (!strcasecmp(s, "DOT_GRID")) return EC_FILL_DOT_GRID;
    if (!strcasecmp(s, "CROSS_STIPPLE")) return EC_FILL_CROSS_STIPPLE;
    if (!strcasecmp(s, "ORGANIC_WEAVE")) return EC_FILL_ORGANIC_WEAVE;
    if (!strcasecmp(s, "STIPPLING")) return EC_FILL_STIPPLING;
    if (!strcasecmp(s, "SCRIBBLE")) return EC_FILL_SCRIBBLE;
    if (!strcasecmp(s, "ZIGZAG")) return EC_FILL_ZIGZAG;
    if (!strcasecmp(s, "WAVY_FLOW")) return EC_FILL_WAVY_FLOW;
    if (!strcasecmp(s, "SPIRAL")) return EC_FILL_SPIRAL;
    return EC_FILL_PARALLEL;
}

static ec_host_guide_t *ec_add_guide_shape(ec_api_host_t *h, const char *name, float *xy, int32_t float_count) {
    if (h->guide_count >= EC_MAX_GUIDES) { free(xy); return NULL; }
    ec_host_guide_t *g = &h->guides[h->guide_count];
    memset(g, 0, sizeof(*g));
    snprintf(g->id, sizeof(g->id), "guide_%d", h->guide_count + 1);
    snprintf(g->name, sizeof(g->name), "%s", name ? name : "Guide");
    g->visible = 1;
    g->xy = xy;
    g->float_count = float_count;
    g->pattern = EC_FILL_PARALLEL;
    g->spacing = 10.f;
    g->angle_deg = 32.f;
    g->overshoot = 2.f;
    g->jitter = 0.2f;
    g->seed = 42;
    h->selected_guide = h->guide_count;
    h->guide_count++;
    return g;
}

static int ec_find_guide(ec_api_host_t *h, const char *id) {
    if (!id || !id[0]) return h->selected_guide;
    for (int i = 0; i < h->guide_count; i++) {
        if (strcmp(h->guides[i].id, id) == 0) return i;
    }
    return -1;
}

static char *ec_api_invoke(void *user_data, const char *op, const char *args_json, size_t args_len, size_t *out_len) {
    ec_api_host_t *h = (ec_api_host_t *)user_data;
    JSContext *ctx = h->ctx;
    JSValue a = JS_ParseJSON(ctx, args_json, args_len, "<args>");
    if (JS_IsException(a)) {
        JS_FreeValue(ctx, JS_GetException(ctx));
        return ec_jerr("JSON invalido", out_len);
    }

    char *res = NULL;
    if (strcmp(op, "state") == 0) {
        ec_state_t st; ec_get_state(&st);
        JSValue o = JS_NewObject(ctx);
        JS_SetPropertyStr(ctx, o, "width", JS_NewUint32(ctx, st.width));
        JS_SetPropertyStr(ctx, o, "height", JS_NewUint32(ctx, st.height));
        JS_SetPropertyStr(ctx, o, "tool", JS_NewString(ctx, h->tool));
        JS_SetPropertyStr(ctx, o, "color", JS_NewUint32(ctx, ec_rgba_to_argb(h->color_rgba)));
        JS_SetPropertyStr(ctx, o, "brushSize", JS_NewFloat64(ctx, h->brush_size));
        JS_SetPropertyStr(ctx, o, "brushOpacity", JS_NewFloat64(ctx, h->brush_opacity));
        JS_SetPropertyStr(ctx, o, "brush", JS_NewString(ctx, st.brush_id));
        JS_SetPropertyStr(ctx, o, "surface", JS_NewInt32(ctx, st.surface));
        JS_SetPropertyStr(ctx, o, "symmetry", JS_NewInt32(ctx, st.symmetry));
        JS_SetPropertyStr(ctx, o, "activeLayer", JS_NewInt32(ctx, st.active_layer));
        JS_SetPropertyStr(ctx, o, "layer", ec_layer_obj(ctx, h, st.active_layer));
        JS_SetPropertyStr(ctx, o, "canUndo", JS_NewBool(ctx, st.can_undo));
        JS_SetPropertyStr(ctx, o, "canRedo", JS_NewBool(ctx, st.can_redo));
        int32_t sinfo[6] = {0}; ec_select_get_info(sinfo);
        JS_SetPropertyStr(ctx, o, "selectionActive", JS_NewBool(ctx, sinfo[0] != 0));
        res = ec_jwrap_ok(ctx, o, out_len);
    } else if (strcmp(op, "document.init") == 0 || strcmp(op, "document.new") == 0) {
        int32_t w = 512, ht = 512;
        uint32_t bg = 0xffffffffu;
        ec_ji(ctx, a, "width", &w); ec_ji(ctx, a, "height", &ht);
        ec_jc(ctx, a, "background", &bg);
        if (w < 1) w = 1; if (ht < 1) ht = 1;
        ec_init(w, ht);
        ec_set_stroke_replay(1);
        uint32_t *pix = ec_layer_get_pixels(ec_layer_get_active());
        if (pix) for (size_t i = 0; i < (size_t)w * (size_t)ht; i++) pix[i] = bg;
        snprintf(h->layer_names[ec_layer_get_active()], 64, "Camada 1");
        ec_force_composite();
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "document.resize") == 0) {
        int32_t w = ec_get_width(), ht = ec_get_height();
        ec_ji(ctx, a, "width", &w); ec_ji(ctx, a, "height", &ht);
        if (w > 0 && ht > 0) ec_resize(w, ht);
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "document.clear") == 0) {
        ec_layer_clear(ec_layer_get_active()); ec_force_composite(); res = ec_jok_null(out_len);
    } else if (strcmp(op, "document.flipH") == 0) {
        ec_canvas_flip_h(); res = ec_jok_null(out_len);
    } else if (strcmp(op, "document.flipV") == 0) {
        ec_canvas_flip_v(); res = ec_jok_null(out_len);
    } else if (strcmp(op, "project.save") == 0) {
        char path[512] = {0};
        ec_js_str(ctx, a, "path", path, sizeof(path));
        res = ec_save_project_esenho(path, NULL) ? ec_jwrap_ok(ctx, JS_NewString(ctx, path), out_len)
                                                  : ec_jerr("Falha ao salvar .esenho", out_len);
    } else if (strcmp(op, "project.open") == 0) {
        char path[512] = {0};
        ec_js_str(ctx, a, "path", path, sizeof(path));
        res = ec_load_project_esenho(path) ? ec_jok_null(out_len) : ec_jerr("Falha ao abrir .esenho", out_len);
    } else if (strcmp(op, "export.image") == 0 || strcmp(op, "io.savePng") == 0) {
        char path[512] = {0};
        ec_js_str(ctx, a, "path", path, sizeof(path));
        res = ec_save_composite_png(path) ? ec_jwrap_ok(ctx, JS_NewString(ctx, path), out_len)
                                          : ec_jerr("Falha ao exportar PNG", out_len);
    } else if (strcmp(op, "export.animation") == 0) {
        char path[512] = {0};
        int32_t fps = h->anim_fps > 0 ? h->anim_fps : 12;
        ec_js_str(ctx, a, "path", path, sizeof(path));
        ec_ji(ctx, a, "fps", &fps);
        int32_t ids[64], n = 0;
        for (int32_t i = 0; i < ec_layer_get_order_count() && n < 64; i++) {
            int32_t id = ec_layer_get_order(i);
            if (id >= 3) ids[n++] = id;
        }
        int32_t delay = 1000 / (fps > 0 ? fps : 12);
        res = (n > 0 && ec_export_gif_layers(path, ids, n, delay, 0))
            ? ec_jwrap_ok(ctx, JS_NewString(ctx, path), out_len)
            : ec_jerr("Falha ao exportar GIF", out_len);
    } else if (strcmp(op, "image.import") == 0) {
        char path[512] = {0};
        ec_js_str(ctx, a, "path", path, sizeof(path));
        uint32_t *px = NULL; int32_t pw = 0, ph = 0;
        if (ec_load_png_rgba(path, &px, &pw, &ph)) {
            int32_t lid = ec_layer_add();
            if (lid >= 0) {
                uint32_t *dst = ec_layer_get_pixels(lid);
                int32_t dw = ec_layer_get_width(lid), dh = ec_layer_get_height(lid);
                int32_t cw = pw < dw ? pw : dw, ch = ph < dh ? ph : dh;
                for (int32_t y = 0; y < ch; y++) memcpy(dst + (size_t)y * dw, px + (size_t)y * pw, (size_t)cw * 4);
                ec_layer_select(lid);
                ec_force_composite();
            }
            free(px);
            res = ec_jok_null(out_len);
        } else res = ec_jerr("Falha ao importar PNG", out_len);
    } else if (strcmp(op, "files.writeText") == 0) {
        char path[512] = {0}; ec_js_str(ctx, a, "path", path, sizeof(path));
        JSValue tv = JS_GetPropertyStr(ctx, a, "text");
        size_t tlen = 0; const char *txt = JS_ToCStringLen(ctx, &tlen, tv);
        FILE *f = (path[0] && txt) ? fopen(path, "wb") : NULL;
        if (f) { fwrite(txt, 1, tlen, f); fclose(f); res = ec_jok_null(out_len); }
        else res = ec_jerr("Falha ao escrever arquivo", out_len);
        JS_FreeCString(ctx, txt); JS_FreeValue(ctx, tv);
    } else if (strcmp(op, "files.readText") == 0) {
        char path[512] = {0}; ec_js_str(ctx, a, "path", path, sizeof(path));
        FILE *f = path[0] ? fopen(path, "rb") : NULL;
        if (f) {
            fseek(f, 0, SEEK_END); long sz = ftell(f); fseek(f, 0, SEEK_SET);
            char *buf = (char *)malloc((size_t)(sz > 0 ? sz : 0) + 1);
            size_t n = sz > 0 ? fread(buf, 1, (size_t)sz, f) : 0; buf[n] = '\0'; fclose(f);
            res = ec_jwrap_ok(ctx, JS_NewStringLen(ctx, buf, n), out_len);
            free(buf);
        } else res = ec_jerr("Falha ao ler arquivo", out_len);
    } else if (strcmp(op, "surface.set") == 0) {
        int32_t s = 0; ec_ji(ctx, a, "surface", &s); ec_set_surface(s); res = ec_jok_null(out_len);
    } else if (strcmp(op, "symmetry.set") == 0) {
        int32_t m = 0; ec_ji(ctx, a, "mode", &m); ec_brush_set_symmetry(m); res = ec_jok_null(out_len);
    } else if (strcmp(op, "assist.set") == 0) {
        char sym[32] = {0};
        if (ec_js_str(ctx, a, "symmetry", sym, sizeof(sym))) {
            int32_t m = 0;
            if (!strcasecmp(sym, "vertical")) m = 1;
            else if (!strcasecmp(sym, "horizontal")) m = 2;
            else if (!strcasecmp(sym, "both")) m = 3;
            else if (!strcasecmp(sym, "radial")) m = 4;
            ec_brush_set_symmetry(m);
        }
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "assist.state") == 0) {
        ec_state_t st; ec_get_state(&st);
        JSValue o = JS_NewObject(ctx);
        JS_SetPropertyStr(ctx, o, "symmetry", JS_NewInt32(ctx, st.symmetry));
        res = ec_jwrap_ok(ctx, o, out_len);
    } else if (strcmp(op, "tools.list") == 0) {
        static const char *tools[] = {
            "brush", "eraser", "smudge", "blend", "rectangle", "ellipse",
            "erase_rectangle", "erase_ellipse", "select_rect", "select_ellipse",
            "select_lasso", "transform"
        };
        JSValue arr = JS_NewArray(ctx);
        for (uint32_t i = 0; i < 12; i++) JS_SetPropertyUint32(ctx, arr, i, JS_NewString(ctx, tools[i]));
        res = ec_jwrap_ok(ctx, arr, out_len);
    } else if (strcmp(op, "tools.select") == 0) {
        ec_js_str(ctx, a, "name", h->tool, sizeof(h->tool));
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "spaces.resolve") == 0 || strcmp(op, "spaces.view") == 0) {
        float m[6]; ec_read_space(ctx, a, m);
        JSValue o = JS_NewObject(ctx);
        JS_SetPropertyStr(ctx, o, "kind", JS_NewString(ctx, "document"));
        JSValue arr = JS_NewArray(ctx);
        for (uint32_t i = 0; i < 6; i++) JS_SetPropertyUint32(ctx, arr, i, JS_NewFloat64(ctx, m[i]));
        JS_SetPropertyStr(ctx, o, "matrix", arr);
        res = ec_jwrap_ok(ctx, o, out_len);
    } else if (strcmp(op, "view.reset") == 0) {
        h->view_zoom = 1.f; h->view_rot = 0.f; h->view_x = ec_get_width() * 0.5f; h->view_y = ec_get_height() * 0.5f;
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "view.set") == 0) {
        ec_jf(ctx, a, "zoom", &h->view_zoom); ec_jf(ctx, a, "rotation", &h->view_rot);
        ec_jf(ctx, a, "x", &h->view_x); ec_jf(ctx, a, "y", &h->view_y);
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "view.state") == 0) {
        JSValue o = JS_NewObject(ctx);
        JS_SetPropertyStr(ctx, o, "zoom", JS_NewFloat64(ctx, h->view_zoom));
        JS_SetPropertyStr(ctx, o, "rotation", JS_NewFloat64(ctx, h->view_rot));
        JS_SetPropertyStr(ctx, o, "x", JS_NewFloat64(ctx, h->view_x));
        JS_SetPropertyStr(ctx, o, "y", JS_NewFloat64(ctx, h->view_y));
        res = ec_jwrap_ok(ctx, o, out_len);
    } else if (strcmp(op, "pivots.create") == 0 || strcmp(op, "pivots.update") == 0) {
        char name[64] = "pivot"; ec_js_str(ctx, a, "name", name, sizeof(name));
        int idx = -1;
        for (int i = 0; i < h->pivot_count; i++) if (strcmp(h->pivots[i].name, name) == 0) idx = i;
        if (idx < 0 && h->pivot_count < EC_MAX_PIVOTS) idx = h->pivot_count++;
        if (idx >= 0) {
            snprintf(h->pivots[idx].name, 64, "%s", name);
            float x = 0.f, y = 0.f; ec_jf(ctx, a, "x", &x); ec_jf(ctx, a, "y", &y);
            float m[6] = {1.f, 0.f, 0.f, 1.f, x, y};
            memcpy(h->pivots[idx].mat, m, sizeof(m));
            JSValue o = JS_NewObject(ctx);
            JS_SetPropertyStr(ctx, o, "kind", JS_NewString(ctx, "pivot"));
            JS_SetPropertyStr(ctx, o, "name", JS_NewString(ctx, name));
            JSValue arr = JS_NewArray(ctx);
            for (uint32_t i = 0; i < 6; i++) JS_SetPropertyUint32(ctx, arr, i, JS_NewFloat64(ctx, m[i]));
            JS_SetPropertyStr(ctx, o, "matrix", arr);
            res = ec_jwrap_ok(ctx, o, out_len);
        } else res = ec_jerr("Limite de pivots atingido", out_len);
    } else if (strcmp(op, "pivots.list") == 0) {
        JSValue arr = JS_NewArray(ctx);
        for (int i = 0; i < h->pivot_count; i++) {
            JSValue o = JS_NewObject(ctx);
            JS_SetPropertyStr(ctx, o, "kind", JS_NewString(ctx, "pivot"));
            JS_SetPropertyStr(ctx, o, "name", JS_NewString(ctx, h->pivots[i].name));
            JSValue m = JS_NewArray(ctx);
            for (uint32_t j = 0; j < 6; j++) JS_SetPropertyUint32(ctx, m, j, JS_NewFloat64(ctx, h->pivots[i].mat[j]));
            JS_SetPropertyStr(ctx, o, "matrix", m);
            JS_SetPropertyUint32(ctx, arr, (uint32_t)i, o);
        }
        res = ec_jwrap_ok(ctx, arr, out_len);
    } else if (strcmp(op, "pivots.clear") == 0) {
        h->pivot_count = 0; res = ec_jok_null(out_len);
    } else if (strcmp(op, "brush.list") == 0 || strcmp(op, "brush.presets") == 0) {
        int32_t n = ec_brush_count();
        JSValue arr = JS_NewArray(ctx);
        for (int32_t i = 0; i < n; i++) {
            const char *id = ec_brush_id(i);
            if (strcmp(op, "brush.list") == 0) {
                JS_SetPropertyUint32(ctx, arr, (uint32_t)i, JS_NewString(ctx, id ? id : ""));
            } else {
                JSValue o = JS_NewObject(ctx);
                char fid[96]; snprintf(fid, sizeof(fid), "brush:%s", id ? id : "");
                JS_SetPropertyStr(ctx, o, "id", JS_NewString(ctx, fid));
                JS_SetPropertyStr(ctx, o, "name", JS_NewString(ctx, id ? id : ""));
                JS_SetPropertyUint32(ctx, arr, (uint32_t)i, o);
            }
        }
        res = ec_jwrap_ok(ctx, arr, out_len);
    } else if (strcmp(op, "brush.select") == 0) {
        char id[96] = "classic"; ec_js_str(ctx, a, "id", id, sizeof(id));
        const char *cid = id;
        if (strncmp(cid, "brush:", 6) == 0) cid += 6;
        else if (strncmp(cid, "preset:", 7) == 0) cid = ec_preset_canonical_id(cid + 7);
        int ok = ec_brush_select(cid);
        res = ok ? ec_jok_null(out_len) : ec_jerr("Pincel nao encontrado", out_len);
    } else if (strcmp(op, "brush.reset") == 0) {
        ec_brush_reset(); res = ec_jok_null(out_len);
    } else if (strcmp(op, "brush.shape") == 0) {
        char nm[64] = "circle"; ec_js_str(ctx, a, "name", nm, sizeof(nm));
        ec_select_shape(nm); res = ec_jok_null(out_len);
    } else if (strcmp(op, "brush.texture") == 0) {
        char nm[64] = "none"; ec_js_str(ctx, a, "name", nm, sizeof(nm));
        int32_t slot = ec_select_texture(nm);
        ec_brush_set_param(18, strcmp(nm, "none") == 0 ? -1 : slot);
        ec_brush_set_param(13, strcmp(nm, "none") == 0 ? 0 : 1);
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "brush.param") == 0 || strcmp(op, "brush.setParameter") == 0) {
        int32_t id = 0; float fv = 0.f;
        ec_ji(ctx, a, "id", &id);
        if (ec_jf(ctx, a, "value", &fv)) {
            if (id >= 10000) ec_brush_set_plugin_param(id - 10000, (int32_t)floorf(fv + 0.5f));
            else if (id == 1) { h->brush_size = fv; ec_brush_set_size(fv); }
            else ec_brush_set_param(id, (int32_t)floorf(fv + 0.5f));
        }
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "brush.set") == 0) {
        float f = 0.f; int32_t iv = 0;
        if (ec_jf(ctx, a, "size", &f)) { h->brush_size = f; ec_brush_set_size(f); }
        if (ec_jf(ctx, a, "opacity", &f)) {
            h->brush_opacity = f;
            ec_brush_set_param(2, (int32_t)floorf(f * 100.f + 0.5f));
            ec_brush_set_procedural_opacity(f);
        }
        if (ec_jf(ctx, a, "spacing", &f)) {
            ec_brush_set_procedural_spacing(f);
            ec_brush_set_param(5, (int32_t)floorf(f * 100.f + 0.5f));
        }
        if (ec_ji(ctx, a, "hardness", &iv)) ec_brush_set_param(3, iv);
        if (ec_ji(ctx, a, "flow", &iv)) ec_brush_set_param(4, iv);
        if (ec_ji(ctx, a, "smoothing", &iv)) ec_brush_set_param(19, iv);
        ec_jc(ctx, a, "color", &h->color_rgba);
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "brush.state") == 0) {
        ec_state_t st; ec_get_state(&st);
        JSValue o = JS_NewObject(ctx);
        JS_SetPropertyStr(ctx, o, "procedural", JS_NewString(ctx, st.brush_id));
        JS_SetPropertyStr(ctx, o, "size", JS_NewFloat64(ctx, h->brush_size));
        JS_SetPropertyStr(ctx, o, "opacity", JS_NewFloat64(ctx, h->brush_opacity));
        JS_SetPropertyStr(ctx, o, "color", JS_NewUint32(ctx, ec_rgba_to_argb(h->color_rgba)));
        res = ec_jwrap_ok(ctx, o, out_len);
    } else if (strcmp(op, "brush.pressure") == 0) {
        int32_t mn = 0, mx = 100; char curve[32] = "linear";
        ec_ji(ctx, a, "min", &mn); ec_ji(ctx, a, "max", &mx); ec_js_str(ctx, a, "curve", curve, sizeof(curve));
        int32_t type = !strcmp(curve, "soft") ? 1 : !strcmp(curve, "hard") ? 2 : !strcmp(curve, "s-curve") ? 3 : 0;
        ec_brush_set_pressure_map(mn, mx, type, 1.f);
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "brush.applyPreset") == 0) {
        uint32_t col = h->color_rgba; int32_t has_col = 0;
        ec_brush_apply_preset_json(args_json, args_len, &h->curve_rt, &col, &has_col);
        if (has_col) h->color_rgba = col;
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "color.set") == 0) {
        ec_jc(ctx, a, "color", &h->color_rgba); res = ec_jok_null(out_len);
    } else if (strcmp(op, "color.sample") == 0) {
        float x = 0.f, y = 0.f; ec_jf(ctx, a, "x", &x); ec_jf(ctx, a, "y", &y);
        res = ec_jwrap_ok(ctx, JS_NewUint32(ctx, ec_pick_color((int32_t)x, (int32_t)y, 1)), out_len);
    } else if (strcmp(op, "color.adjust") == 0) {
        int32_t dh = 0, ds = 0, dv = 0;
        ec_ji(ctx, a, "hue", &dh); ec_ji(ctx, a, "saturation", &ds); ec_ji(ctx, a, "value", &dv);
        ec_layer_adjust_hsv(ec_layer_get_active(), dh, ds, dv);
        ec_force_composite();
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "filters.list") == 0) {
        int32_t n = ec_filter_count();
        JSValue arr = JS_NewArray(ctx);
        for (int32_t i = 0; i < n; i++) {
            const char *id = ec_filter_id(i);
            JSValue o = JS_NewObject(ctx);
            JS_SetPropertyStr(ctx, o, "id", JS_NewString(ctx, id ? id : ""));
            JS_SetPropertyStr(ctx, o, "name", JS_NewString(ctx, id ? id : ""));
            JS_SetPropertyUint32(ctx, arr, (uint32_t)i, o);
        }
        res = ec_jwrap_ok(ctx, arr, out_len);
    } else if (strcmp(op, "filters.apply") == 0) {
        char id[64] = {0}; int32_t p1 = 0, p2 = 0;
        ec_js_str(ctx, a, "id", id, sizeof(id));
        ec_ji(ctx, a, "p1", &p1); ec_ji(ctx, a, "p2", &p2);
        res = ec_apply_filter(id, p1, p2) ? ec_jok_null(out_len) : ec_jerr("Filtro falhou", out_len);
    } else if (strcmp(op, "shape") == 0) {
        char tool[32] = "rectangle"; ec_js_str(ctx, a, "tool", tool, sizeof(tool));
        float m[6]; ec_read_space(ctx, a, m);
        JSValue st = JS_GetPropertyStr(ctx, a, "start");
        JSValue en = JS_GetPropertyStr(ctx, a, "end");
        float x0 = 0.f, y0 = 0.f, x1 = 0.f, y1 = 0.f;
        ec_jf(ctx, st, "x", &x0); ec_jf(ctx, st, "y", &y0);
        ec_jf(ctx, en, "x", &x1); ec_jf(ctx, en, "y", &y1);
        JS_FreeValue(ctx, st); JS_FreeValue(ctx, en);
        if (strcmp(tool, "select_rect") == 0) {
            ec_select_rect((int32_t)fminf(x0, x1), (int32_t)fminf(y0, y1),
                           (int32_t)fabsf(x1 - x0), (int32_t)fabsf(y1 - y0), h->selection_op);
        } else if (strcmp(tool, "select_ellipse") == 0) {
            ec_select_ellipse((int32_t)fminf(x0, x1), (int32_t)fminf(y0, y1),
                              (int32_t)fabsf(x1 - x0), (int32_t)fabsf(y1 - y0), h->selection_op);
        } else {
            int32_t is_ell = (strstr(tool, "ellipse") != NULL);
            int32_t erase = (strstr(tool, "erase") != NULL);
            ec_draw_affine_shape(x0, y0, x1, y1, m, is_ell, erase, h->color_rgba);
        }
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "stroke.begin") == 0) {
        ec_read_space(ctx, a, h->space_mat);
        char tool[32] = {0}; ec_js_str(ctx, a, "tool", tool, sizeof(tool));
        h->eraser = (strcmp(tool, "eraser") == 0) ? 1 : 0;
        JSValue pt = JS_GetPropertyStr(ctx, a, "point");
        float x = 0.f, y = 0.f, p = 0.85f, tx = 0.f, ty = 0.f;
        ec_jf(ctx, pt, "x", &x); ec_jf(ctx, pt, "y", &y);
        ec_jf(ctx, pt, "pressure", &p); ec_jf(ctx, pt, "tiltX", &tx); ec_jf(ctx, pt, "tiltY", &ty);
        JS_FreeValue(ctx, pt);
        float mx = h->space_mat[0] * x + h->space_mat[2] * y + h->space_mat[4];
        float my = h->space_mat[1] * x + h->space_mat[3] * y + h->space_mat[5];
        ec_stroke_ext_curved(&h->curve_rt, 0, mx, my, mx, my, ec_rgba_to_argb(h->color_rgba),
                             h->color_rgba, h->eraser, (int32_t)floorf(p * 1000.f + 0.5f), (int32_t)tx, (int32_t)ty, 0.0, -1.f);
        h->last_x = mx; h->last_y = my; h->stroke_active = 1;
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "stroke.move") == 0) {
        JSValue pts = JS_GetPropertyStr(ctx, a, "points");
        uint32_t n = 0;
        if (JS_IsArray(ctx, pts)) {
            JSValue lv = JS_GetPropertyStr(ctx, pts, "length"); JS_ToUint32(ctx, &n, lv); JS_FreeValue(ctx, lv);
            for (uint32_t i = 0; i < n; i++) {
                JSValue pt = JS_GetPropertyUint32(ctx, pts, i);
                float x = 0.f, y = 0.f, p = 0.85f, tx = 0.f, ty = 0.f;
                ec_jf(ctx, pt, "x", &x); ec_jf(ctx, pt, "y", &y);
                ec_jf(ctx, pt, "pressure", &p); ec_jf(ctx, pt, "tiltX", &tx); ec_jf(ctx, pt, "tiltY", &ty);
                JS_FreeValue(ctx, pt);
                float mx = h->space_mat[0] * x + h->space_mat[2] * y + h->space_mat[4];
                float my = h->space_mat[1] * x + h->space_mat[3] * y + h->space_mat[5];
                ec_stroke_ext_curved(&h->curve_rt, 1, h->last_x, h->last_y, mx, my, ec_rgba_to_argb(h->color_rgba),
                                     h->color_rgba, h->eraser, (int32_t)floorf(p * 1000.f + 0.5f), (int32_t)tx, (int32_t)ty, (i + 1) * 0.016, -1.f);
                h->last_x = mx; h->last_y = my;
            }
        }
        JS_FreeValue(ctx, pts);
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "stroke.end") == 0 || strcmp(op, "stroke.cancel") == 0) {
        JSValue pt = JS_GetPropertyStr(ctx, a, "point");
        float x = h->last_x, y = h->last_y, p = 0.85f, tx = 0.f, ty = 0.f;
        if (JS_IsObject(pt)) {
            if (ec_jf(ctx, pt, "x", &x) && ec_jf(ctx, pt, "y", &y)) {
                float mx = h->space_mat[0] * x + h->space_mat[2] * y + h->space_mat[4];
                float my = h->space_mat[1] * x + h->space_mat[3] * y + h->space_mat[5];
                x = mx; y = my;
            }
            ec_jf(ctx, pt, "pressure", &p); ec_jf(ctx, pt, "tiltX", &tx); ec_jf(ctx, pt, "tiltY", &ty);
        }
        JS_FreeValue(ctx, pt);
        ec_stroke_ext_curved(&h->curve_rt, 2, h->last_x, h->last_y, x, y, ec_rgba_to_argb(h->color_rgba),
                             h->color_rgba, h->eraser, (int32_t)floorf(p * 1000.f + 0.5f), (int32_t)tx, (int32_t)ty, 0.016, -1.f);
        h->stroke_active = 0;
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "layers.list") == 0) {
        int32_t n = ec_layer_get_order_count();
        JSValue arr = JS_NewArray(ctx);
        uint32_t k = 0;
        for (int32_t i = 0; i < n; i++) {
            int32_t id = ec_layer_get_order(i);
            if (id >= 3) JS_SetPropertyUint32(ctx, arr, k++, ec_layer_obj(ctx, h, id));
        }
        res = ec_jwrap_ok(ctx, arr, out_len);
    } else if (strcmp(op, "layers.create") == 0 || strcmp(op, "layers.add") == 0 || strcmp(op, "layers.duplicate") == 0) {
        int32_t src = ec_layer_get_active(); ec_ji(ctx, a, "id", &src);
        int32_t id = strcmp(op, "layers.duplicate") == 0 ? ec_layer_duplicate(src) : ec_layer_add();
        if (id >= 0) {
            ec_layer_select(id);
            char nm[64] = {0};
            if (ec_js_str(ctx, a, "name", nm, sizeof(nm)) && id < 64) snprintf(h->layer_names[id], 64, "%s", nm);
            else if (id < 64) snprintf(h->layer_names[id], 64, "Camada %d", id - 2);
            res = ec_jwrap_ok(ctx, ec_layer_obj(ctx, h, id), out_len);
        } else res = ec_jerr("Nao foi possivel criar camada", out_len);
    } else if (strcmp(op, "layers.select") == 0) {
        int32_t id = ec_layer_get_active(); ec_ji(ctx, a, "id", &id);
        ec_layer_select(id); res = ec_jok_null(out_len);
    } else if (strcmp(op, "layers.remove") == 0) {
        int32_t id = ec_layer_get_active(); ec_ji(ctx, a, "id", &id);
        ec_layer_delete(id); res = ec_jok_null(out_len);
    } else if (strcmp(op, "layers.clear") == 0) {
        ec_layer_clear(ec_layer_get_active()); ec_force_composite(); res = ec_jok_null(out_len);
    } else if (strcmp(op, "layers.mergeDown") == 0) {
        int32_t id = ec_layer_get_active(); ec_ji(ctx, a, "id", &id);
        ec_layer_merge_down(id); ec_force_composite(); res = ec_jok_null(out_len);
    } else if (strcmp(op, "layers.move") == 0) {
        int32_t id = ec_layer_get_active(), delta = 0; ec_ji(ctx, a, "id", &id); ec_ji(ctx, a, "delta", &delta);
        if (delta > 0) for (int32_t i = 0; i < delta; i++) ec_layer_move_up(id);
        else for (int32_t i = 0; i < -delta; i++) ec_layer_move_down(id);
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "layers.flipH") == 0) {
        int32_t id = ec_layer_get_active(); ec_ji(ctx, a, "id", &id);
        ec_layer_flip_h(id); ec_force_composite(); res = ec_jok_null(out_len);
    } else if (strcmp(op, "layers.flipV") == 0) {
        int32_t id = ec_layer_get_active(); ec_ji(ctx, a, "id", &id);
        ec_layer_flip_v(id); ec_force_composite(); res = ec_jok_null(out_len);
    } else if (strcmp(op, "layers.set") == 0) {
        int32_t id = ec_layer_get_active(); ec_ji(ctx, a, "id", &id);
        char nm[64] = {0}, bm[32] = {0}; float opf = 1.f;
        if (ec_js_str(ctx, a, "name", nm, sizeof(nm)) && id >= 0 && id < 64) snprintf(h->layer_names[id], 64, "%s", nm);
        if (ec_jf(ctx, a, "opacity", &opf)) ec_layer_set_opacity(id, (uint32_t)(fminf(1.f, fmaxf(0.f, opf)) * 255.f + 0.5f));
        JSValue vis = JS_GetPropertyStr(ctx, a, "visible"); if (JS_IsBool(vis)) ec_layer_set_visible(id, JS_ToBool(ctx, vis)); JS_FreeValue(ctx, vis);
        JSValue al = JS_GetPropertyStr(ctx, a, "alphaLock"); if (JS_IsBool(al)) ec_layer_set_alpha_lock(id, JS_ToBool(ctx, al)); JS_FreeValue(ctx, al);
        JSValue cl = JS_GetPropertyStr(ctx, a, "clipping"); if (JS_IsBool(cl)) ec_layer_set_clipping(id, JS_ToBool(ctx, cl)); JS_FreeValue(ctx, cl);
        if (ec_js_str(ctx, a, "blendMode", bm, sizeof(bm))) ec_layer_set_blend_mode(id, ec_blend_from_name(bm));
        ec_force_composite(); res = ec_jok_null(out_len);
    } else if (strcmp(op, "selection.all") == 0) {
        ec_select_all(h->selection_op); res = ec_jok_null(out_len);
    } else if (strcmp(op, "selection.clear") == 0) {
        ec_select_clear(); res = ec_jok_null(out_len);
    } else if (strcmp(op, "selection.invert") == 0) {
        ec_select_invert(); res = ec_jok_null(out_len);
    } else if (strcmp(op, "selection.feather") == 0) {
        int32_t r = 0; ec_ji(ctx, a, "radius", &r); ec_select_feather(r); res = ec_jok_null(out_len);
    } else if (strcmp(op, "selection.fill") == 0) {
        uint32_t col = h->color_rgba; ec_jc(ctx, a, "color", &col);
        ec_fill_selection(col); res = ec_jok_null(out_len);
    } else if (strcmp(op, "selection.erase") == 0) {
        ec_clear_selected_pixels(); res = ec_jok_null(out_len);
    } else if (strcmp(op, "selection.operation") == 0) {
        char nm[32] = "replace"; ec_js_str(ctx, a, "name", nm, sizeof(nm));
        h->selection_op = !strcasecmp(nm, "add") ? 1 : !strcasecmp(nm, "subtract") ? 2 : !strcasecmp(nm, "intersect") ? 3 : 0;
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "selection.state") == 0) {
        int32_t info[6] = {0}; ec_select_get_info(info);
        JSValue o = JS_NewObject(ctx);
        JS_SetPropertyStr(ctx, o, "active", JS_NewBool(ctx, info[0] != 0));
        JS_SetPropertyStr(ctx, o, "hasMask", JS_NewBool(ctx, info[5] != 0));
        res = ec_jwrap_ok(ctx, o, out_len);
    } else if (strcmp(op, "transform.begin") == 0) {
        int32_t lid = ec_layer_get_active();
        uint32_t *pix = ec_layer_get_pixels(lid);
        int32_t w = ec_layer_get_width(lid), ht = ec_layer_get_height(lid);
        free(h->tf_src);
        h->tf_src = (uint32_t *)malloc((size_t)w * (size_t)ht * 4);
        memcpy(h->tf_src, pix, (size_t)w * (size_t)ht * 4);
        h->tf_w = w; h->tf_h = ht; h->tf_active = 1;
        float dst[8] = {0.f, 0.f, (float)w, 0.f, (float)w, (float)ht, 0.f, (float)ht};
        memcpy(h->tf_dst, dst, sizeof(dst));
        res = ec_jwrap_ok(ctx, JS_NewBool(ctx, 1), out_len);
    } else if (strcmp(op, "transform.rotate") == 0 && h->tf_active) {
        float deg = 0.f; ec_jf(ctx, a, "degrees", &deg);
        float cx = h->tf_w * 0.5f, cy = h->tf_h * 0.5f;
        double rad = (double)deg * (M_PI / 180.0), ca = cos(rad), sa = sin(rad);
        for (int i = 0; i < 4; i++) {
            double dx = h->tf_dst[i * 2] - cx, dy = h->tf_dst[i * 2 + 1] - cy;
            h->tf_dst[i * 2] = (float)(cx + dx * ca - dy * sa);
            h->tf_dst[i * 2 + 1] = (float)(cy + dx * sa + dy * ca);
        }
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "transform.scale") == 0 && h->tf_active) {
        float sx = 1.f, sy = 1.f; ec_jf(ctx, a, "x", &sx); ec_jf(ctx, a, "y", &sy);
        float cx = h->tf_w * 0.5f, cy = h->tf_h * 0.5f;
        for (int i = 0; i < 4; i++) {
            h->tf_dst[i * 2] = cx + (h->tf_dst[i * 2] - cx) * sx;
            h->tf_dst[i * 2 + 1] = cy + (h->tf_dst[i * 2 + 1] - cy) * sy;
        }
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "transform.translate") == 0 && h->tf_active) {
        float dx = 0.f, dy = 0.f; ec_jf(ctx, a, "x", &dx); ec_jf(ctx, a, "y", &dy);
        for (int i = 0; i < 4; i++) { h->tf_dst[i * 2] += dx; h->tf_dst[i * 2 + 1] += dy; }
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "transform.configure") == 0) {
        char md[32] = {0}, it[32] = {0};
        if (ec_js_str(ctx, a, "mode", md, sizeof(md))) h->tf_mode = !strcasecmp(md, "DISTORT") ? EC_TRANSFORM_DISTORT : EC_TRANSFORM_PROJECTIVE;
        if (ec_js_str(ctx, a, "interpolation", it, sizeof(it))) h->tf_interp = !strcasecmp(it, "BILINEAR") ? EC_TRANSFORM_BILINEAR : EC_TRANSFORM_NEAREST;
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "transform.commit") == 0 && h->tf_active) {
        int32_t lid = ec_layer_get_active();
        uint32_t *pix = ec_layer_get_pixels(lid);
        int32_t dw = ec_layer_get_width(lid), dh = ec_layer_get_height(lid);
        memset(pix, 0, (size_t)dw * (size_t)dh * 4);
        ec_transform_warp_rgba(h->tf_src, h->tf_w, h->tf_h, h->tf_dst, h->tf_mode, h->tf_interp, pix, dw, dh);
        free(h->tf_src); h->tf_src = NULL; h->tf_active = 0;
        ec_force_composite();
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "transform.cancel") == 0) {
        free(h->tf_src); h->tf_src = NULL; h->tf_active = 0; res = ec_jok_null(out_len);
    } else if (strcmp(op, "paint.dry") == 0) {
        ec_dry_all_water(); res = ec_jok_null(out_len);
    } else if (strcmp(op, "paint.diffuse") == 0) {
        int32_t steps = 1; ec_ji(ctx, a, "steps", &steps); ec_step_water_diffusion(steps); res = ec_jok_null(out_len);
    } else if (strcmp(op, "guides.star") == 0 || strcmp(op, "guides.rect") == 0 || strcmp(op, "guides.ellipse") == 0 || strcmp(op, "guides.polygon") == 0) {
        float cx = 128.f, cy = 128.f, rx = 80.f, ry = 80.f;
        ec_jf(ctx, a, "cx", &cx); ec_jf(ctx, a, "cy", &cy);
        if (!ec_jf(ctx, a, "radius", &rx)) ec_jf(ctx, a, "width", &rx);
        if (!ec_jf(ctx, a, "height", &ry)) ry = rx;
        float *xy = NULL; int32_t fc = 0;
        if (strcmp(op, "guides.rect") == 0) {
            float hw = rx * 0.5f, hh = ry * 0.5f;
            xy = (float *)malloc(8 * sizeof(float)); fc = 8;
            xy[0]=cx-hw; xy[1]=cy-hh; xy[2]=cx+hw; xy[3]=cy-hh; xy[4]=cx+hw; xy[5]=cy+hh; xy[6]=cx-hw; xy[7]=cy+hh;
        } else if (strcmp(op, "guides.star") == 0) {
            int32_t points = 5; float inner = rx * 0.46f;
            ec_ji(ctx, a, "points", &points); ec_jf(ctx, a, "innerRadius", &inner);
            int32_t n = points * 2;
            xy = (float *)malloc((size_t)n * 2 * sizeof(float)); fc = n * 2;
            for (int32_t i = 0; i < n; i++) {
                double ang = (i * 2.0 * M_PI) / n - M_PI * 0.5;
                float r = (i % 2 == 0) ? rx : inner;
                xy[i * 2 + 0] = cx + (float)cos(ang) * r;
                xy[i * 2 + 1] = cy + (float)sin(ang) * r;
            }
        } else {
            int32_t sides = 24; ec_ji(ctx, a, "sides", &sides);
            if (sides < 3) sides = 3;
            xy = (float *)malloc((size_t)sides * 2 * sizeof(float)); fc = sides * 2;
            for (int32_t i = 0; i < sides; i++) {
                double ang = (i * 2.0 * M_PI) / sides;
                xy[i * 2 + 0] = cx + (float)cos(ang) * rx;
                xy[i * 2 + 1] = cy + (float)sin(ang) * ry;
            }
        }
        char nm[64] = "Guide"; ec_js_str(ctx, a, "name", nm, sizeof(nm));
        ec_host_guide_t *g = ec_add_guide_shape(h, nm, xy, fc);
        if (g) {
            char pat[32] = {0};
            if (ec_js_str(ctx, a, "pattern", pat, sizeof(pat))) g->pattern = ec_pattern_from_name(pat);
            ec_jf(ctx, a, "spacing", &g->spacing);
            ec_jf(ctx, a, "angle", &g->angle_deg);
            ec_jf(ctx, a, "jitter", &g->jitter);
            ec_ji(ctx, a, "seed", &g->seed);
            JSValue o = JS_NewObject(ctx);
            JS_SetPropertyStr(ctx, o, "id", JS_NewString(ctx, g->id));
            JS_SetPropertyStr(ctx, o, "name", JS_NewString(ctx, g->name));
            res = ec_jwrap_ok(ctx, o, out_len);
        } else res = ec_jerr("Limite de guias", out_len);
    } else if (strcmp(op, "guides.set") == 0) {
        char id[32] = {0}; ec_js_str(ctx, a, "id", id, sizeof(id));
        int gi = ec_find_guide(h, id);
        if (gi >= 0) {
            ec_host_guide_t *g = &h->guides[gi];
            char pat[32] = {0};
            if (ec_js_str(ctx, a, "pattern", pat, sizeof(pat))) g->pattern = ec_pattern_from_name(pat);
            ec_jf(ctx, a, "spacing", &g->spacing); ec_jf(ctx, a, "angle", &g->angle_deg);
            ec_jf(ctx, a, "overshoot", &g->overshoot); ec_jf(ctx, a, "jitter", &g->jitter);
            ec_ji(ctx, a, "seed", &g->seed);
            res = ec_jok_null(out_len);
        } else res = ec_jerr("Guia nao encontrada", out_len);
    } else if (strcmp(op, "guides.apply") == 0) {
        char id[32] = {0}; ec_js_str(ctx, a, "id", id, sizeof(id));
        int gi = ec_find_guide(h, id);
        if (gi >= 0) {
            ec_host_guide_t *g = &h->guides[gi];
            ec_guide_poly_t poly = { g->xy, g->float_count };
            ec_guide_fill_config_t cfg = { g->pattern, g->angle_deg, g->spacing, g->overshoot, g->jitter, g->seed, 0 };
            ec_guide_polyline_list_t list = {0};
            ec_guide_generate_fill(&poly, 1, &cfg, &list);
            ec_guide_apply_fill_polylines(&list, ec_get_width(), ec_get_height(),
                h->color_rgba, (uint32_t)g->seed, ec_get_surface(), "parametric", h->brush_size, 85,
                (int32_t)(h->brush_opacity * 100.f + 0.5f), 100, 8);
            ec_guide_free_polylines(&list);
            ec_force_composite();
            res = ec_jok_null(out_len);
        } else res = ec_jerr("Guia nao encontrada", out_len);
    } else if (strcmp(op, "guides.list") == 0) {
        JSValue arr = JS_NewArray(ctx);
        for (int i = 0; i < h->guide_count; i++) {
            JSValue o = JS_NewObject(ctx);
            JS_SetPropertyStr(ctx, o, "id", JS_NewString(ctx, h->guides[i].id));
            JS_SetPropertyStr(ctx, o, "name", JS_NewString(ctx, h->guides[i].name));
            JS_SetPropertyUint32(ctx, arr, (uint32_t)i, o);
        }
        res = ec_jwrap_ok(ctx, arr, out_len);
    } else if (strcmp(op, "guides.clear") == 0) {
        for (int i = 0; i < h->guide_count; i++) free(h->guides[i].xy);
        h->guide_count = 0; h->selected_guide = -1; res = ec_jok_null(out_len);
    } else if (strcmp(op, "groups.create") == 0 && h->group_count < EC_MAX_GROUPS) {
        ec_host_group_t *g = &h->groups[h->group_count++];
        memset(g, 0, sizeof(*g));
        snprintf(g->id, 32, "group_%d", h->group_count);
        ec_js_str(ctx, a, "name", g->name, 64);
        g->visible = 1;
        JSValue o = JS_NewObject(ctx);
        JS_SetPropertyStr(ctx, o, "id", JS_NewString(ctx, g->id));
        JS_SetPropertyStr(ctx, o, "name", JS_NewString(ctx, g->name));
        res = ec_jwrap_ok(ctx, o, out_len);
    } else if (strcmp(op, "groups.list") == 0) {
        JSValue arr = JS_NewArray(ctx);
        for (int i = 0; i < h->group_count; i++) {
            JSValue o = JS_NewObject(ctx);
            JS_SetPropertyStr(ctx, o, "id", JS_NewString(ctx, h->groups[i].id));
            JS_SetPropertyStr(ctx, o, "name", JS_NewString(ctx, h->groups[i].name));
            JS_SetPropertyUint32(ctx, arr, (uint32_t)i, o);
        }
        res = ec_jwrap_ok(ctx, arr, out_len);
    } else if (strcmp(op, "groups.assign") == 0) {
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "curves.save") == 0 && h->curve_count < EC_MAX_CURVES) {
        char id[64] = {0}, nm[64] = "Curva", interp[16] = "smooth";
        ec_js_str(ctx, a, "id", id, 64); ec_js_str(ctx, a, "name", nm, 64); ec_js_str(ctx, a, "interpolation", interp, 16);
        if (!id[0]) snprintf(id, 64, "curve_%d", h->curve_count + 1);
        JSValue pts = JS_GetPropertyStr(ctx, a, "points");
        uint32_t n = 0; float xs[32], ys[32];
        if (JS_IsArray(ctx, pts)) {
            JSValue lv = JS_GetPropertyStr(ctx, pts, "length"); JS_ToUint32(ctx, &n, lv); JS_FreeValue(ctx, lv);
            if (n > 32) n = 32;
            for (uint32_t i = 0; i < n; i++) {
                JSValue p = JS_GetPropertyUint32(ctx, pts, i);
                JSValue px = JS_GetPropertyUint32(ctx, p, 0), py = JS_GetPropertyUint32(ctx, p, 1);
                double dx = 0, dy = 0; JS_ToFloat64(ctx, &dx, px); JS_ToFloat64(ctx, &dy, py);
                xs[i] = (float)dx; ys[i] = (float)dy;
                JS_FreeValue(ctx, px); JS_FreeValue(ctx, py); JS_FreeValue(ctx, p);
            }
        }
        JS_FreeValue(ctx, pts);
        ec_host_curve_t *c = &h->curves[h->curve_count];
        if (ec_curve_init(&c->curve, xs, ys, (int32_t)n, ec_curve_interp_from_name(interp))) {
            snprintf(c->id, 64, "%s", id); snprintf(c->name, 64, "%s", nm);
            h->curve_count++;
            JSValue o = JS_NewObject(ctx);
            JS_SetPropertyStr(ctx, o, "id", JS_NewString(ctx, id));
            res = ec_jwrap_ok(ctx, o, out_len);
        } else res = ec_jerr("Curva invalida", out_len);
    } else if (strcmp(op, "curves.evaluate") == 0) {
        char id[64] = {0}; float v = 0.f;
        ec_js_str(ctx, a, "id", id, 64); ec_jf(ctx, a, "value", &v);
        for (int i = 0; i < h->curve_count; i++) {
            if (strcmp(h->curves[i].id, id) == 0) {
                res = ec_jwrap_ok(ctx, JS_NewFloat64(ctx, ec_curve_value_at(&h->curves[i].curve, v)), out_len);
                break;
            }
        }
        if (!res) res = ec_jerr("Curva nao encontrada", out_len);
    } else if (strcmp(op, "animation.add") == 0) {
        int32_t lid = ec_layer_add();
        if (lid >= 0 && h->anim_count < EC_MAX_FRAMES) {
            h->anim_layer_ids[h->anim_count] = lid;
            h->anim_durations[h->anim_count] = 1;
            h->anim_cur = h->anim_count++;
            ec_layer_select(lid);
        }
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "animation.state") == 0) {
        JSValue o = JS_NewObject(ctx);
        JS_SetPropertyStr(ctx, o, "fps", JS_NewInt32(ctx, h->anim_fps));
        JS_SetPropertyStr(ctx, o, "frameCount", JS_NewInt32(ctx, h->anim_count));
        JS_SetPropertyStr(ctx, o, "currentFrame", JS_NewInt32(ctx, h->anim_cur));
        res = ec_jwrap_ok(ctx, o, out_len);
    } else if (strcmp(op, "animation.configure") == 0) {
        ec_ji(ctx, a, "fps", &h->anim_fps); res = ec_jok_null(out_len);
    } else if (strcmp(op, "storage.set") == 0) {
        char k[64] = {0}; ec_js_str(ctx, a, "key", k, 64);
        JSValue v = JS_GetPropertyStr(ctx, a, "value");
        const char *s = JS_ToCString(ctx, v);
        int idx = -1;
        for (int i = 0; i < h->kv_count; i++) if (strcmp(h->kv[i].key, k) == 0) idx = i;
        if (idx < 0 && h->kv_count < EC_MAX_KV) idx = h->kv_count++;
        if (idx >= 0 && s) {
            free(h->kv[idx].val);
            snprintf(h->kv[idx].key, 64, "%s", k);
            h->kv[idx].val = ec_dup(s, NULL);
        }
        JS_FreeCString(ctx, s); JS_FreeValue(ctx, v);
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "storage.get") == 0) {
        char k[64] = {0}; ec_js_str(ctx, a, "key", k, 64);
        for (int i = 0; i < h->kv_count; i++) {
            if (strcmp(h->kv[i].key, k) == 0 && h->kv[i].val) {
                res = ec_jwrap_ok(ctx, JS_NewString(ctx, h->kv[i].val), out_len);
                break;
            }
        }
        if (!res) res = ec_jok_null(out_len);
    } else if (strcmp(op, "undo") == 0 || strcmp(op, "history.undo") == 0) {
        ec_undo(); res = ec_jok_null(out_len);
    } else if (strcmp(op, "redo") == 0 || strcmp(op, "history.redo") == 0) {
        ec_redo(); res = ec_jok_null(out_len);
    } else if (strcmp(op, "history.push") == 0) {
        ec_push_undo(); res = ec_jok_null(out_len);
    } else if (strcmp(op, "log") == 0) {
        JSValue v = JS_GetPropertyStr(ctx, a, "message");
        const char *msg = JS_ToCString(ctx, v);
        if (msg) fprintf(stdout, "%s\n", msg);
        JS_FreeCString(ctx, msg); JS_FreeValue(ctx, v);
        res = ec_jok_null(out_len);
    } else if (strcmp(op, "wait") == 0) {
        res = ec_jok_null(out_len);
    } else {
        char msg[128]; snprintf(msg, sizeof(msg), "Operacao nao suportada no host C: %s", op);
        res = ec_jerr(msg, out_len);
    }

    JS_FreeValue(ctx, a);
    return res;
}

EC_API char *ec_script_exec_core(const char *bootstrap_js, size_t bootstrap_len, const char *source_js, size_t source_len) {
    JSRuntime *rt = JS_NewRuntime();
    if (!rt) return NULL;
    JS_SetMemoryLimit(rt, 64 * 1024 * 1024);
    JS_SetMaxStackSize(rt, 512 * 1024);
    JSContext *ctx = JS_NewContext(rt);
    if (!ctx) { JS_FreeRuntime(rt); return NULL; }

    ec_api_host_t builtin;
    memset(&builtin, 0, sizeof(builtin));
    builtin.rt = rt;
    builtin.ctx = ctx;
    builtin.color_rgba = 0xff000000u;
    snprintf(builtin.tool, sizeof(builtin.tool), "brush");
    builtin.brush_size = 14.f;
    builtin.brush_opacity = 1.f;
    builtin.space_mat[0] = 1.f; builtin.space_mat[3] = 1.f;
    builtin.view_mat[0] = 1.f; builtin.view_mat[3] = 1.f;
    builtin.view_zoom = 1.f;
    builtin.selected_guide = -1;
    builtin.anim_fps = 12; builtin.anim_loop = 1;
    ec_curve_runtime_init(&builtin.curve_rt);

    ec_script_host_t host = { ec_api_invoke, NULL, &builtin, ec_cpu_seconds() };
    JS_SetContextOpaque(ctx, &host);
    JS_SetInterruptHandler(rt, ec_interrupt_script, &host);

    JSValue global = JS_GetGlobalObject(ctx);
    JS_SetPropertyStr(ctx, global, "__esenhoHost", JS_NewCFunction(ctx, ec_host_call, "__esenhoHost", 2));
    JS_FreeValue(ctx, global);

    static const char *fallback_bootstrap =
        "(() => { const h = globalThis.__esenhoHost; delete globalThis.__esenhoHost;"
        " const call = (op, a={}) => { const r = JSON.parse(h(op, JSON.stringify(a))); if(r.error) throw new Error(r.error); return r.value; };"
        " globalThis.esenho = {"
        "  state: () => call('state'),"
        "  document: { init: (w,h,bg='#ffffffff') => call('document.init',{width:w,height:h,background:bg}),"
        "    resize: (w,h) => call('document.resize',{width:w,height:h}), clear: () => call('document.clear') },"
        "  project: { save: p => call('project.save',{path:p}), open: p => call('project.open',{path:p}) },"
        "  surface: { set: s => call('surface.set',{surface:s}) },"
        "  symmetry: { set: m => call('symmetry.set',{mode:m}) },"
        "  brush: { select: id => call('brush.select',{id}), reset: () => call('brush.reset'), set: o => call('brush.set',o),"
        "    applyPreset: o => call('brush.applyPreset',o), list: () => call('brush.list') },"
        "  filters: { list: () => call('filters.list'), apply: (id,p1=0,p2=0) => call('filters.apply',{id,p1,p2}) },"
        "  layers: { list: () => call('layers.list'), add: () => call('layers.add'), select: id => call('layers.select',{id}) },"
        "  history: { push: () => call('history.push'), undo: () => call('history.undo'), redo: () => call('history.redo') },"
        "  stroke: o => { const pts = o.points; call('stroke.begin',{point:pts[0],tool:o.tool,space:o.space});"
        "    for(let i=1;i<pts.length;i+=64) call('stroke.move',{points:pts.slice(i,i+64)});"
        "    call('stroke.end',{point:pts[pts.length-1]}); },"
        "  io: { savePng: p => call('io.savePng',{path:p}) },"
        "  log: m => call('log',{message:String(m)})"
        " }; })();";

    JSValue val = (bootstrap_js && bootstrap_len > 0)
        ? ec_eval_buf(ctx, bootstrap_js, bootstrap_len, "esenho-api.js")
        : ec_eval_buf(ctx, fallback_bootstrap, strlen(fallback_bootstrap), "esenho-core-api.js");
    if (!JS_IsException(val)) {
        JS_FreeValue(ctx, val);
        val = ec_eval_buf(ctx, source_js, source_len ? source_len : strlen(source_js), "script.js");
    }
    if (!JS_IsException(val)) {
        JSContext *jc = NULL; int res;
        while ((res = JS_ExecutePendingJob(rt, &jc)) > 0) {}
        if (res < 0) { JS_FreeValue(ctx, val); val = JS_EXCEPTION; }
    }
    char *err = NULL;
    if (JS_IsException(val)) {
        JSValue exc = JS_GetException(ctx);
        JSValue st = JS_GetPropertyStr(ctx, exc, "stack");
        const char *msg = JS_ToCString(ctx, exc);
        const char *tr = JS_IsUndefined(st) ? NULL : JS_ToCString(ctx, st);
        const char *desc = msg ? msg : "Erro JavaScript";
        size_t sz = strlen(desc) + (tr ? strlen(tr) : 0) + 2;
        err = (char *)malloc(sz);
        if (err) snprintf(err, sz, "%s%s%s", desc, tr ? "\n" : "", tr ? tr : "");
        JS_FreeCString(ctx, msg); JS_FreeCString(ctx, tr);
        JS_FreeValue(ctx, st); JS_FreeValue(ctx, exc);
    }
    ec_host_free(&builtin);
    JS_FreeValue(ctx, val);
    JS_FreeContext(ctx);
    JS_FreeRuntime(rt);
    return err;
}

EC_API char *ec_script_exec_android_api(const char *bootstrap_js, size_t bootstrap_len, const char *source_js, size_t source_len) {
    return ec_script_exec_core(bootstrap_js, bootstrap_len, source_js, source_len);
}
