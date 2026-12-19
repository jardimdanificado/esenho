#ifndef ESENHO_QUICKJS_BINDING_H
#define ESENHO_QUICKJS_BINDING_H

typedef struct JSContext JSContext;

#if defined(_WIN32)
#define ESENHO_QJS_API __declspec(dllexport)
#else
#define ESENHO_QJS_API __attribute__((visibility("default")))
#endif

ESENHO_QJS_API void ec_qjs_install(JSContext *ctx);

#endif
