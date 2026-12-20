#include <jni.h>
#include <string.h>
#include <stdlib.h>
#include <stdio.h>
#include "quickjs.h"

#define MAX_TRACKED_REJECTIONS 16

typedef struct {
    JSValue promise;
    JSValue reason;
} TrackedRejection;

typedef struct {
    JNIEnv *env;
    jobject host;
    jmethodID invoke;
    jmethodID stopped;
    TrackedRejection rejections[MAX_TRACKED_REJECTIONS];
    int rejection_count;
} ScriptHost;

static void track_promise_rejection(JSContext *ctx, JSValueConst promise,
        JSValueConst reason, JS_BOOL is_handled, void *opaque) {
    ScriptHost *host = opaque;
    if (!is_handled) {
        for (int i = 0; i < host->rejection_count; ++i) {
            if (JS_VALUE_GET_PTR(host->rejections[i].promise) == JS_VALUE_GET_PTR(promise)) return;
        }
        if (host->rejection_count < MAX_TRACKED_REJECTIONS) {
            host->rejections[host->rejection_count].promise = JS_DupValue(ctx, promise);
            host->rejections[host->rejection_count].reason = JS_DupValue(ctx, reason);
            host->rejection_count++;
        }
    } else {
        for (int i = 0; i < host->rejection_count; ++i) {
            if (JS_VALUE_GET_PTR(host->rejections[i].promise) == JS_VALUE_GET_PTR(promise)) {
                JS_FreeValue(ctx, host->rejections[i].promise);
                JS_FreeValue(ctx, host->rejections[i].reason);
                for (int j = i + 1; j < host->rejection_count; ++j) {
                    host->rejections[j - 1] = host->rejections[j];
                }
                host->rejection_count--;
                return;
            }
        }
    }
}

static jbyteArray bytes(JNIEnv *env, const char *s, size_t length) {
    jbyteArray result = (*env)->NewByteArray(env, (jsize)length);
    if (result) (*env)->SetByteArrayRegion(env, result, 0, (jsize)length, (const jbyte *)s);
    return result;
}

static jbyteArray format_exception(JNIEnv *env, JSContext *ctx, JSValueConst exception, const char *prefix) {
    JSValue stack = JS_GetPropertyStr(ctx, exception, "stack");
    const char *message = JS_ToCString(ctx, exception);
    const char *trace = JS_IsUndefined(stack) ? NULL : JS_ToCString(ctx, stack);
    const char *description = message ? message : "Erro JavaScript";
    const char *pfx = prefix ? prefix : "";
    size_t length = strlen(pfx) + strlen(description) + (trace ? strlen(trace) : 0) + 2;
    char *report = malloc(length);
    jbyteArray error;
    if (report) {
        snprintf(report, length, "%s%s%s%s", pfx, description, trace ? "\n" : "", trace ? trace : "");
        error = bytes(env, report, strlen(report));
        free(report);
    } else error = bytes(env, description, strlen(description));
    JS_FreeCString(ctx, message);
    JS_FreeCString(ctx, trace);
    JS_FreeValue(ctx, stack);
    return error;
}

static int interrupt_script(JSRuntime *rt, void *opaque) {
    (void)rt;
    ScriptHost *host = opaque;
    jboolean stopped = (*host->env)->CallBooleanMethod(host->env, host->host, host->stopped);
    if ((*host->env)->ExceptionCheck(host->env)) {
        (*host->env)->ExceptionClear(host->env);
        return 1;
    }
    return stopped;
}

static JSValue host_call(JSContext *ctx, JSValueConst self, int argc, JSValueConst *argv) {
    ScriptHost *host = JS_GetContextOpaque(ctx);
    JNIEnv *env = host->env;
    if (interrupt_script(JS_GetRuntime(ctx), host)) return JS_ThrowInternalError(ctx, "Script interrompido");
    if (argc != 2) return JS_ThrowTypeError(ctx, "Comando e argumentos obrigatórios");
    const char *op = JS_ToCString(ctx, argv[0]);
    size_t length;
    const char *args = JS_ToCStringLen(ctx, &length, argv[1]);
    if (!op || !args) {
        JS_FreeCString(ctx, op); JS_FreeCString(ctx, args);
        return JS_EXCEPTION;
    }
    // Operations are ASCII identifiers; all user content crosses JNI as UTF-8 bytes.
    jstring operation = (*env)->NewStringUTF(env, op);
    jbyteArray input = bytes(env, args, length);
    JS_FreeCString(ctx, op); JS_FreeCString(ctx, args);
    if (!operation || !input) return JS_ThrowOutOfMemory(ctx);
    jbyteArray output = (*env)->CallObjectMethod(env, host->host, host->invoke, operation, input);
    (*env)->DeleteLocalRef(env, operation);
    (*env)->DeleteLocalRef(env, input);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionClear(env);
        return JS_ThrowInternalError(ctx, "Falha na operação nativa");
    }
    if (!output) return JS_ThrowInternalError(ctx, "Resposta nativa ausente");
    jsize size = (*env)->GetArrayLength(env, output);
    jbyte *data = (*env)->GetByteArrayElements(env, output, NULL);
    JSValue value = data ? JS_NewStringLen(ctx, (const char *)data, size) : JS_EXCEPTION;
    if (data) (*env)->ReleaseByteArrayElements(env, output, data, JNI_ABORT);
    (*env)->DeleteLocalRef(env, output);
    return value;
}

static JSValue evaluate(JNIEnv *env, JSContext *ctx, jbyteArray source, const char *filename) {
    jsize length = (*env)->GetArrayLength(env, source);
    // JS_Eval requires a trailing zero even though it accepts a length.
    char *data = js_malloc(ctx, (size_t)length + 1);
    if (!data) return JS_ThrowOutOfMemory(ctx);
    (*env)->GetByteArrayRegion(env, source, 0, length, (jbyte *)data);
    data[length] = 0;
    JSValue value = JS_Eval(ctx, data, length, filename, JS_EVAL_TYPE_GLOBAL);
    js_free(ctx, data);
    return value;
}

JNIEXPORT jbyteArray JNICALL
Java_app_esenho_scripting_NativeScriptRuntime_execute(JNIEnv *env, jobject self,
        jbyteArray bootstrap, jbyteArray source, jobject hostObject) {
    JSRuntime *rt = JS_NewRuntime();
    if (!rt) return bytes(env, "Sem memória para JavaScript", strlen("Sem memória para JavaScript"));
    JS_SetMemoryLimit(rt, 64 * 1024 * 1024);
    JS_SetMaxStackSize(rt, 512 * 1024);
    JSContext *ctx = JS_NewContext(rt);
    if (!ctx) { JS_FreeRuntime(rt); return bytes(env, "Sem memória", strlen("Sem memória")); }
    jclass cls = (*env)->GetObjectClass(env, hostObject);
    ScriptHost host = {
        .env = env,
        .host = hostObject,
        .invoke = (*env)->GetMethodID(env, cls, "invoke", "(Ljava/lang/String;[B)[B"),
        .stopped = (*env)->GetMethodID(env, cls, "shouldStop", "()Z"),
        .rejection_count = 0,
    };
    (*env)->DeleteLocalRef(env, cls);
    JS_SetContextOpaque(ctx, &host);
    JS_SetInterruptHandler(rt, interrupt_script, &host);
    JS_SetHostPromiseRejectionTracker(rt, track_promise_rejection, &host);
    JSValue global = JS_GetGlobalObject(ctx);
    JS_SetPropertyStr(ctx, global, "__esenhoHost", JS_NewCFunction(ctx, host_call, "__esenhoHost", 2));
    JS_FreeValue(ctx, global);
    JSValue value = evaluate(env, ctx, bootstrap, "esenho-api.js");
    if (!JS_IsException(value)) {
        JS_FreeValue(ctx, value);
        value = evaluate(env, ctx, source, "script.js");
    }
    // Also drain native Promise jobs for standard JS behavior.
    if (!JS_IsException(value)) {
        JSContext *jobContext;
        int result;
        while ((result = JS_ExecutePendingJob(rt, &jobContext)) > 0) {}
        if (result < 0) {
            JS_FreeValue(ctx, value);
            value = JS_EXCEPTION;
        }
    }
    jbyteArray error = NULL;
    if (JS_IsException(value)) {
        JSValue exception = JS_GetException(ctx);
        error = format_exception(env, ctx, exception, NULL);
        JS_FreeValue(ctx, exception);
    } else if (host.rejection_count > 0) {
        error = format_exception(env, ctx, host.rejections[0].reason, "UnhandledPromiseRejection: ");
    }
    for (int i = 0; i < host.rejection_count; ++i) {
        JS_FreeValue(ctx, host.rejections[i].promise);
        JS_FreeValue(ctx, host.rejections[i].reason);
    }
    JS_FreeValue(ctx, value);
    JS_FreeContext(ctx);
    JS_FreeRuntime(rt);
    return error;
}
