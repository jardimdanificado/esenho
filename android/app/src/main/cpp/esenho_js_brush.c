#include <jni.h>
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include "vendor/quickjs/quickjs.h"
#include "quadro_brush_plugin.h"
#include "esenho_surface.h"

/* A brush owns a VM for one stroke. Preview creates a separate VM and never
 * borrows the document. JS receives functions, never native buffer addresses. */
typedef struct {
    JSRuntime *rt;
    JSContext *js;
    JSValue brush, surface, begin, render, end;
    w_brush_context_t *segment;
    double deadline, last_time;
    float x, y, spacing, carry;
    int budget;
    char error[512];
} js_brush_t;

static js_brush_t live;

static double now_seconds(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return ts.tv_sec + ts.tv_nsec * 1e-9;
}

static int expired(JSRuntime *rt, void *opaque) {
    js_brush_t *b = opaque;
    return b->budget < 0 || now_seconds() > b->deadline;
}

static uint32_t swap_rb(uint32_t p) {
    return (p & 0xff00ff00u) | ((p & 255) << 16) | ((p >> 16) & 255);
}

enum { PIXEL, BLEND, CIRCLE, LINE, READ, WATER, HEIGHT, TIP, TEXTURE, RANDOM, CONTACT, DUAL };
static JSValue surface_op(JSContext *js, JSValueConst self, int argc, JSValueConst *args, int op) {
    js_brush_t *b = JS_GetContextOpaque(js);
    w_brush_context_t *c = b->segment;
    if (!c || --b->budget < 0) return JS_ThrowRangeError(js, "Brush budget exceeded");
    if (op == RANDOM) return JS_NewFloat64(js, w_brush_random(c) / 4294967296.0);
    int color_arg = op == LINE ? 5 : op == CIRCLE ? 3 : 2;
    if (argc < color_arg + (op <= LINE)) return JS_ThrowTypeError(js, "Missing brush arguments");
    double a[5];
    for (int i = 0; i < color_arg; ++i) {
        if (JS_ToFloat64(js, &a[i], args[i])) return JS_EXCEPTION;
        if (!isfinite(a[i]) || fabs(a[i]) > 1000000) return JS_ThrowRangeError(js, "Invalid coordinate");
    }
    int x = floor(a[0]), y = floor(a[1]);
    if (op == READ || op == TIP || op == TEXTURE || op == DUAL) {
        wframebuffer_t image = op == READ ? c->target : op == TIP ? c->tip : op == DUAL ? c->dual_tip : c->texture;
        if (!image.pixels || x < 0 || y < 0 || x >= image.width || y >= image.height) return JS_NewInt32(js, 0);
        return JS_NewUint32(js, swap_rb(image.pixels[y * image.width + x]));
    }
    int w = c->target.width, h = c->target.height;
    if (op == WATER || op == HEIGHT || op == CONTACT) {
        if (x < 0 || y < 0 || x >= w || y >= h) return JS_NewInt32(js, 0);
        if (op == CONTACT) return JS_NewFloat64(js, surface_contact_for(c->surface, x, y));
        uint8_t *map = op == WATER ? c->water : c->height;
        if (!map) return JS_NewInt32(js, 0);
        if (argc > 2 && !w_brush_clipped(c, x, y)) {
            int32_t value;
            if (JS_ToInt32(js, &value, args[2])) return JS_EXCEPTION;
            map[y*w+x] = value < 0 ? 0 : value > 255 ? 255 : value;
            w_brush_dirty(c, x, y, x, y);
        }
        return JS_NewInt32(js, map[y*w+x]);
    }
    uint32_t color;
    double alpha = 1;
    if (JS_ToUint32(js, &color, args[color_arg])) return JS_EXCEPTION;
    if (argc > color_arg + 1 && !JS_IsUndefined(args[color_arg+1]) && JS_ToFloat64(js, &alpha, args[color_arg+1])) return JS_EXCEPTION;
    color = swap_rb(color);
    alpha = fmin(1, fmax(0, alpha)) * c->config->opacity * c->config->flow * .0001;
    double ex = op == LINE ? a[2] : a[0], ey = op == LINE ? a[3] : a[1];
    double dx = ex - a[0], dy = ey - a[1], len2 = dx*dx + dy*dy;
    double radius = op == LINE ? a[4]*.5 : op == CIRCLE ? a[2] : 0;
    if (radius < 0) return JS_UNDEFINED;
    int left = fmax(0, floor(fmin(a[0], ex) - radius)), top = fmax(0, floor(fmin(a[1], ey) - radius));
    int right = fmin(w-1, floor(fmax(a[0], ex) + radius)), bottom = fmin(h-1, floor(fmax(a[1], ey) + radius));
    if (left > right || top > bottom) return JS_UNDEFINED;
    int64_t cost = (int64_t)(right-left+1)*(bottom-top+1);
    if (cost > b->budget) {
        b->budget = -1;
        return JS_ThrowRangeError(js, "Brush pixel budget exceeded");
    }
    b->budget -= (int)cost;
    w_brush_dirty(c, left, top, right, bottom);
    for (int j = top; j <= bottom; ++j) for (int i = left; i <= right; ++i) {
        if (w_brush_clipped(c, i, j)) continue;
        double coverage = alpha;
        if (op == LINE || op == CIRCLE) {
            double u = i + .5 - a[0], v = j + .5 - a[1];
            double t = len2 ? fmin(1, fmax(0, (u*dx + v*dy)/len2)) : 0;
            u -= dx*t;
            v -= dy*t;
            coverage *= fmin(1, fmax(0, radius + .5 - sqrt(u*u + v*v)));
        }
        uint32_t amount = (uint32_t)(coverage*255 + .5);
        if (!amount) continue;
        uint32_t *p = &c->target.pixels[j*w+i];
        uint32_t out = c->eraser ? w_brush_erase(*p, color, amount) :
            op == PIXEL && amount == 255 ? color : w_brush_blend_over(color, *p, amount);
        *p = c->alpha_locked ? ((*p & 0xff000000) | (out & 0xffffff)) : out;
    }
    return JS_UNDEFINED;
}

static void exception_text(js_brush_t *b) {
    JSValue error = JS_GetException(b->js);
    const char *message = JS_ToCString(b->js, error);
    snprintf(b->error, sizeof(b->error), "%s", message ? message : "Brush interrupted");
    JS_FreeCString(b->js, message);
    JS_FreeValue(b->js, error);
}

static void close_brush(js_brush_t *b) {
    if (b->js) {
        JS_FreeValue(b->js, b->surface);
        JS_FreeValue(b->js, b->brush);
        JS_FreeValue(b->js, b->begin);
        JS_FreeValue(b->js, b->render);
        JS_FreeValue(b->js, b->end);
        JS_FreeContext(b->js);
    }
    if (b->rt) JS_FreeRuntime(b->rt);
    *b = (js_brush_t){0};
}

static void open_brush(js_brush_t *b, const char *code, const char *params, float spacing) {
    b->rt = JS_NewRuntime();
    if (!b->rt) goto oom;
    JS_SetMemoryLimit(b->rt, 16 << 20);
    JS_SetMaxStackSize(b->rt, 384 << 10);
    b->js = JS_NewContext(b->rt);
    JSContext *js = b->js;
    if (!js) goto oom;
    b->deadline = now_seconds() + .15;
    b->spacing = fminf(1, fmaxf(.02f, spacing));
    JS_SetContextOpaque(js, b);
    JS_SetInterruptHandler(b->rt, expired, b);
    b->brush = JS_Eval(js, code, strlen(code), "brush.js", JS_EVAL_TYPE_GLOBAL);
    if (JS_IsException(b->brush)) return exception_text(b);
    b->surface = JS_NewObject(js);
    const char *names[] = {"setPixel", "blendPixel", "fillCircle", "strokeLine", "getPixel", "water", "heightMap", "tip", "texture", "random", "contact", "dualTip"};
    for (int i = 0; i <= DUAL; ++i)
        JS_SetPropertyStr(js, b->surface, names[i], JS_NewCFunctionMagic(js, surface_op, names[i], 0, JS_CFUNC_generic_magic, i));
    JSValue values = JS_ParseJSON(js, params, strlen(params), "parameters.json");
    if (JS_IsException(values)) return exception_text(b);
    JS_SetPropertyStr(js, b->surface, "params", values);
    b->begin = JS_GetPropertyStr(js, b->brush, "strokeBegin");
    b->end = JS_GetPropertyStr(js, b->brush, "strokeEnd");
    b->render = JS_GetPropertyStr(js, b->brush, "renderDab");
    if (!JS_IsFunction(js, b->render)) snprintf(b->error, sizeof(b->error), "renderDab ausente");
    return;
oom:
    snprintf(b->error, sizeof(b->error), "Sem memoria para o pincel");
}

static void invoke(js_brush_t *b, JSValue fn, float x, float y, float angle, float tx, float ty, int copy) {
    JSContext *js = b->js;
    if (!JS_IsFunction(js, fn) || b->error[0]) return;
    w_brush_context_t *c = b->segment;
    JSValue s = b->surface;
#define FIELD(name, v) if (JS_SetPropertyStr(js, s, name, JS_NewFloat64(js, v)) < 0) return exception_text(b)
    FIELD("width", c->target.width);
    FIELD("height", c->target.height);
    FIELD("tiltX", tx);
    FIELD("tiltY", ty);
    FIELD("distance", c->distance);
    FIELD("elapsed", c->elapsed);
    FIELD("dt", c->dt);
    FIELD("surfaceId", c->surface);
    FIELD("copy", copy);
    FIELD("tipWidth", c->tip.width);
    FIELD("tipHeight", c->tip.height);
    FIELD("textureWidth", c->texture.width);
    FIELD("textureHeight", c->texture.height);
#undef FIELD
    JSValue args[] = {s, JS_NewFloat64(js, x), JS_NewFloat64(js, y), JS_NewFloat64(js, c->config->size*.5),
        JS_NewFloat64(js, c->pressure), JS_NewFloat64(js, angle), JS_NewFloat64(js, c->speed),
        JS_NewUint32(js, c->color), JS_NewBool(js, c->eraser)};
    JSValue result = JS_Call(js, fn, b->brush, 9, args);
    if (JS_IsException(result)) exception_text(b);
    JS_FreeValue(js, result);
}

static void stamp(js_brush_t *b, float x, float y) {
    w_brush_context_t *c = b->segment;
    int mode = c->config->symmetry;
    float ax = (c->target.width-1)*.5f, ay = (c->target.height-1)*.5f;
    for (int i = 0; i < (mode == 4 ? 8 : 4); ++i) {
        if (mode != 4 && (mode & i) != i) continue;
        float a = mode == 4 ? i * .7853981634f : 0;
        float co = cosf(a), si = sinf(a);
        float mx = mode != 4 && (i & 1) ? -1 : 1, my = mode != 4 && (i & 2) ? -1 : 1;
        float angle = mode == 4 ? c->direction_deg + i*45 : (mx < 0 ? 180 : 0) + mx*my*c->direction_deg;
        invoke(b, b->render, ax + mx*(x-ax)*co - (y-ay)*si, ay + (x-ax)*si + my*(y-ay)*co,
            angle, mx*c->tilt_x*co - c->tilt_y*si, c->tilt_x*si + my*c->tilt_y*co, i);
    }
}

static void render_segment(js_brush_t *b, w_brush_context_t *c) {
    JS_UpdateStackTop(b->rt);
    b->segment = c;
    b->budget = 2000000;
    b->deadline = now_seconds() + .05;
    if (!c->phase) {
        invoke(b, b->begin, c->x, c->y, 0, c->tilt_x, c->tilt_y, 0);
        stamp(b, c->x, c->y);
    } else {
        float dx = c->x - c->previous_x, dy = c->y - c->previous_y;
        float length = hypotf(dx, dy), step = fmaxf(1.5f, c->config->size*b->spacing);
        float d = step - fmodf(b->carry, step);
        for (; d <= length && !b->error[0]; d += step) {
            if (expired(b->rt, b)) { snprintf(b->error, sizeof(b->error), "Brush interrupted"); break; }
            stamp(b, c->previous_x + dx*d/length, c->previous_y + dy*d/length);
        }
        b->carry = length - (d-step);
        if (c->phase == 2) invoke(b, b->end, c->x, c->y, c->direction_deg, c->tilt_x, c->tilt_y, 0);
    }
    b->segment = NULL;
}

static void render_live(w_brush_context_t *c) { render_segment(&live, c); }

static jbyteArray error_bytes(JNIEnv *env, const char *error) {
    if (!*error) return NULL;
    jsize n = strlen(error);
    jbyteArray out = (*env)->NewByteArray(env, n);
    if (out) (*env)->SetByteArrayRegion(env, out, 0, n, (const jbyte *)error);
    return out;
}

static char *source_bytes(JNIEnv *env, jbyteArray input) {
    jsize n = (*env)->GetArrayLength(env, input);
    if (n > 262144) return NULL;
    char *s = calloc(n+1, 1);
    if (s) (*env)->GetByteArrayRegion(env, input, 0, n, (jbyte *)s);
    return s;
}

static void start(JNIEnv *env, js_brush_t *b, jbyteArray code, jbyteArray params, float spacing) {
    char *source = source_bytes(env, code), *values = source_bytes(env, params);
    if (source && values) open_brush(b, source, values, spacing);
    else snprintf(b->error, sizeof(b->error), "Limite de 256 KiB excedido");
    free(source);
    free(values);
}

JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeJsBrushBegin(
        JNIEnv *env, jobject self, jbyteArray code, jbyteArray params, jfloat spacing) {
    close_brush(&live);
    start(env, &live, code, params, spacing);
    jbyteArray result = error_bytes(env, live.error);
    if (live.error[0]) close_brush(&live);
    return result;
}

JNIEXPORT void JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeJsBrushCancel(JNIEnv *env, jobject self) {
    close_brush(&live);
}

/* A response curve changes only the current stroke's copy of surface.params. */
JNIEXPORT void JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeJsBrushSetParam(
        JNIEnv *env, jobject self, jstring name, jint value) {
    if (!live.js || live.error[0]) return;
    if (!name) {
        live.spacing = fminf(1, fmaxf(.02f, value * .01f));
        return;
    }
    JS_UpdateStackTop(live.rt);
    live.deadline = now_seconds() + .015;
    const char *key = (*env)->GetStringUTFChars(env, name, NULL);
    if (!key) return;
    JSValue params = JS_GetPropertyStr(live.js, live.surface, "params");
    if (JS_IsException(params) || JS_SetPropertyStr(live.js, params, key, JS_NewInt32(live.js, value)) < 0)
        exception_text(&live);
    JS_FreeValue(live.js, params);
    (*env)->ReleaseStringUTFChars(env, name, key);
}

JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeJsBrushSegment(
        JNIEnv *env, jobject self, jint phase, jfloat x, jfloat y, jfloat pressure, jint tx, jint ty, jint color, jboolean erase) {
    if (!live.js) return NULL;
    double now = now_seconds();
    w_brush_dispatch_segment(render_live, phase, x, y, live.x, live.y, color, erase,
        (int)(pressure*1000+.5f), tx, ty, now - live.last_time);
    live.x = x;
    live.y = y;
    live.last_time = now;
    jbyteArray result = error_bytes(env, live.error);
    if (phase == 2 || live.error[0]) close_brush(&live);
    return result;
}

JNIEXPORT jbyteArray JNICALL Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeJsBrushPreview(
        JNIEnv *env, jobject self, jbyteArray code, jbyteArray params, jintArray output) {
    enum { W = 200, H = 140, N = W*H };
    js_brush_t b = {0};
    if ((*env)->GetArrayLength(env, output) != N) return error_bytes(env, "Invalid preview");
    start(env, &b, code, params, .12f);
    uint32_t *pixels = calloc(N, 6);
    if (!pixels) snprintf(b.error, sizeof(b.error), "Sem memoria para a previa");
    if (!b.error[0] && pixels) {
        w_brush_config_t config = {.size = 70, .opacity = 100, .flow = 100};
        w_brush_context_t c = {.x = 100, .y = 70, .pressure = .85f, .config = &config, .color = 0xffffd166,
            .target = {pixels, W, H}, .clip_width = W, .clip_height = H, .water = (uint8_t *)(pixels+N),
            .height = (uint8_t *)(pixels+N)+N};
        render_segment(&b, &c);
        c.phase = 2;
        c.previous_x = c.x;
        c.previous_y = c.y;
        if (!b.error[0]) render_segment(&b, &c);
        for (int i = 0; i < N; i++) pixels[i] = swap_rb(pixels[i]);
        (*env)->SetIntArrayRegion(env, output, 0, N, (const jint *)pixels);
    }
    free(pixels);
    jbyteArray result = error_bytes(env, b.error);
    close_brush(&b);
    return result;
}
