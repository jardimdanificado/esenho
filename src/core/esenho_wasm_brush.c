/**
 * Optional wasm3 runtime host for freestanding wasm32 brush plugins.
 *
 * Uses a fixed 32-bit pointer ABI matching `clang --target=wasm32`
 * compilation of `w_brush_context_t` from `quadro_brush_context.h`.
 *
 * Enable with CMake `-DESENHO_WASM3=ON` after placing wasm3 sources in
 * `src/core/vendor/wasm3/source/`.
 */

#include "esenho_core.h"
#include "quadro_brush_context.h"
#include "quadro_brush_realism.h"

#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

#if defined(ESENHO_WASM3) && defined(__has_include) && __has_include("wasm3.h")
#define EC_HAS_WASM3 1
#include "wasm3.h"
#else
#define EC_HAS_WASM3 0
#endif

static char g_wasm_err[512];

static void set_wasm_err(const char *msg) {
    snprintf(g_wasm_err, sizeof(g_wasm_err), "%s", msg ? msg : "wasm3 error");
}

#if EC_HAS_WASM3

typedef struct {
    uint32_t pixels_ptr;
    int32_t width;
    int32_t height;
} ec_wfb_wasm32_t;

typedef struct {
    uint32_t generation;
    uint32_t tags_ptr;
    uint32_t original_ptr;
    uint32_t subpixels_ptr;
    uint32_t mask_ptr;
} ec_wcov_wasm32_t;

typedef struct {
    uint32_t version, bytes;
    int32_t phase;
    float x, y, previous_x, previous_y;
    float pressure, tilt_x, tilt_y, direction_deg, speed;
    float distance, elapsed, dt;
    uint32_t color;
    int32_t eraser, pressure_milli, surface, alpha_locked;
    uint32_t config_ptr;
    uint32_t realism_ptr;
    uint32_t material_state_ptr;
    int32_t realism_enabled, realism_coverage_enabled;
    int32_t trajectory_deg;
    ec_wfb_wasm32_t target, tip, dual_tip, texture;
    uint32_t water_ptr, height_ptr;
    ec_wcov_wasm32_t coverage;
    int32_t clip_x, clip_y, clip_width, clip_height;
    uint32_t clip_mask_ptr;
    uint32_t scratch_ptr, scratch_pixels;
    uint32_t state_ptr;
    uint32_t state_bytes, random_state;
    int32_t dirty_x0, dirty_y0, dirty_x1, dirty_y1;
} ec_wctx_wasm32_t;

typedef struct {
    IM3Environment env;
    IM3Runtime rt;
    IM3Module mod;
    IM3Function fn;
    uint8_t *wasm_copy;
    float last_x, last_y;
    double last_time;
    uint32_t stage_base;
} ec_wasm_brush_t;

static ec_wasm_brush_t g_wb = {0};

static double wb_now_s(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (double)ts.tv_sec + (double)ts.tv_nsec * 1e-9;
}

static uint32_t wb_align8(uint32_t v) {
    return (v + 7u) & ~7u;
}

static uint32_t wb_push(uint8_t *mem, uint32_t mem_size, uint32_t *cursor, const void *src, uint32_t nbytes) {
    if (!src || nbytes == 0) return 0;
    uint32_t off = wb_align8(*cursor);
    if (off + nbytes < off || off + nbytes > mem_size) return 0;
    memcpy(mem + off, src, nbytes);
    *cursor = off + nbytes;
    return off;
}

static void render_wasm3(w_brush_context_t *c) {
    if (!g_wb.rt || !g_wb.fn || !c) return;
    uint32_t mem_size = 0;
    uint8_t *mem = m3_GetMemory(g_wb.rt, &mem_size, 0);
    if (!mem || mem_size < 4096) {
        set_wasm_err("wasm3 linear memory missing");
        return;
    }

    uint32_t cursor = g_wb.stage_base ? wb_align8(g_wb.stage_base) : 1024u;
    if (cursor >= mem_size) cursor = 1024u;

    uint32_t ctx_off = wb_align8(cursor);
    if (ctx_off + (uint32_t)sizeof(ec_wctx_wasm32_t) > mem_size) {
        set_wasm_err("wasm3 memory too small for context");
        return;
    }
    cursor = ctx_off + (uint32_t)sizeof(ec_wctx_wasm32_t);

    size_t target_bytes = (size_t)c->target.width * (size_t)c->target.height * 4u;
    size_t target_px = (size_t)c->target.width * (size_t)c->target.height;
    uint32_t cfg_off = wb_push(mem, mem_size, &cursor, c->config, (uint32_t)sizeof(w_brush_config_t));
    uint32_t real_off = c->realism ? wb_push(mem, mem_size, &cursor, c->realism, 20u * 4u) : 0;
    uint32_t mat_off = c->material_state ? wb_push(mem, mem_size, &cursor, c->material_state, (uint32_t)sizeof(w_realism_state_t)) : 0;
    uint32_t tgt_off = wb_push(mem, mem_size, &cursor, c->target.pixels, (uint32_t)target_bytes);
    uint32_t tip_off = c->tip.pixels ? wb_push(mem, mem_size, &cursor, c->tip.pixels, (uint32_t)((size_t)c->tip.width * c->tip.height * 4u)) : 0;
    uint32_t dtip_off = c->dual_tip.pixels ? wb_push(mem, mem_size, &cursor, c->dual_tip.pixels, (uint32_t)((size_t)c->dual_tip.width * c->dual_tip.height * 4u)) : 0;
    uint32_t tex_off = c->texture.pixels ? wb_push(mem, mem_size, &cursor, c->texture.pixels, (uint32_t)((size_t)c->texture.width * c->texture.height * 4u)) : 0;
    uint32_t wat_off = c->water ? wb_push(mem, mem_size, &cursor, c->water, (uint32_t)target_px) : 0;
    uint32_t hgt_off = c->height ? wb_push(mem, mem_size, &cursor, c->height, (uint32_t)target_px) : 0;
    uint32_t ctag_off = c->coverage.tags ? wb_push(mem, mem_size, &cursor, c->coverage.tags, (uint32_t)target_bytes) : 0;
    uint32_t corig_off = c->coverage.original ? wb_push(mem, mem_size, &cursor, c->coverage.original, (uint32_t)target_bytes) : 0;
    uint32_t csub_off = c->coverage.subpixels ? wb_push(mem, mem_size, &cursor, c->coverage.subpixels, (uint32_t)target_bytes) : 0;
    uint32_t cmsk_off = c->coverage.mask ? wb_push(mem, mem_size, &cursor, c->coverage.mask, (uint32_t)target_px) : 0;
    uint32_t clip_bytes = (c->clip_mask && c->clip_width > 0 && c->clip_height > 0)
        ? (uint32_t)((size_t)c->clip_width * (size_t)c->clip_height) : 0u;
    uint32_t clip_off = clip_bytes ? wb_push(mem, mem_size, &cursor, c->clip_mask, clip_bytes) : 0;
    uint32_t scr_off = (c->scratch && c->scratch_pixels > 0)
        ? wb_push(mem, mem_size, &cursor, c->scratch, c->scratch_pixels * 4u) : 0;
    uint32_t st_off = (c->state && c->state_bytes > 0)
        ? wb_push(mem, mem_size, &cursor, c->state, c->state_bytes) : 0;

    if (!tgt_off) {
        set_wasm_err("wasm3 linear memory overflow (increase module initial memory pages)");
        return;
    }

    ec_wctx_wasm32_t wctx = {
        .version = W_BRUSH_CONTEXT_VERSION,
        .bytes = (uint32_t)sizeof(ec_wctx_wasm32_t),
        .phase = c->phase,
        .x = c->x, .y = c->y, .previous_x = c->previous_x, .previous_y = c->previous_y,
        .pressure = c->pressure, .tilt_x = c->tilt_x, .tilt_y = c->tilt_y,
        .direction_deg = c->direction_deg, .speed = c->speed,
        .distance = c->distance, .elapsed = c->elapsed, .dt = c->dt,
        .color = c->color,
        .eraser = c->eraser, .pressure_milli = c->pressure_milli,
        .surface = c->surface, .alpha_locked = c->alpha_locked,
        .config_ptr = cfg_off,
        .realism_ptr = real_off,
        .material_state_ptr = mat_off,
        .realism_enabled = c->realism_enabled,
        .realism_coverage_enabled = c->realism_coverage_enabled,
        .trajectory_deg = c->trajectory_deg,
        .target = { tgt_off, c->target.width, c->target.height },
        .tip = { tip_off, c->tip.width, c->tip.height },
        .dual_tip = { dtip_off, c->dual_tip.width, c->dual_tip.height },
        .texture = { tex_off, c->texture.width, c->texture.height },
        .water_ptr = wat_off,
        .height_ptr = hgt_off,
        .coverage = { c->coverage.generation, ctag_off, corig_off, csub_off, cmsk_off },
        .clip_x = c->clip_x, .clip_y = c->clip_y,
        .clip_width = c->clip_width, .clip_height = c->clip_height,
        .clip_mask_ptr = clip_off,
        .scratch_ptr = scr_off,
        .scratch_pixels = scr_off ? c->scratch_pixels : 0u,
        .state_ptr = st_off,
        .state_bytes = st_off ? c->state_bytes : 0u,
        .random_state = c->random_state,
        .dirty_x0 = c->dirty_x0, .dirty_y0 = c->dirty_y0,
        .dirty_x1 = c->dirty_x1, .dirty_y1 = c->dirty_y1,
    };
    memcpy(mem + ctx_off, &wctx, sizeof(wctx));

    M3Result res = m3_CallV(g_wb.fn, ctx_off);
    if (res) {
        set_wasm_err(res);
        return;
    }

    memcpy(&wctx, mem + ctx_off, sizeof(wctx));
    memcpy(c->target.pixels, mem + tgt_off, target_bytes);
    if (wat_off) memcpy(c->water, mem + wat_off, target_px);
    if (hgt_off) memcpy(c->height, mem + hgt_off, target_px);
    if (ctag_off) memcpy(c->coverage.tags, mem + ctag_off, target_bytes);
    if (corig_off) memcpy(c->coverage.original, mem + corig_off, target_bytes);
    if (csub_off) memcpy(c->coverage.subpixels, mem + csub_off, target_bytes);
    if (cmsk_off) memcpy(c->coverage.mask, mem + cmsk_off, target_px);
    if (mat_off) memcpy(c->material_state, mem + mat_off, sizeof(w_realism_state_t));
    if (st_off) memcpy(c->state, mem + st_off, c->state_bytes);
    c->trajectory_deg = wctx.trajectory_deg;
    c->random_state = wctx.random_state;
    c->dirty_x0 = wctx.dirty_x0;
    c->dirty_y0 = wctx.dirty_y0;
    c->dirty_x1 = wctx.dirty_x1;
    c->dirty_y1 = wctx.dirty_y1;
}

EC_API int32_t ec_wasm_brush_has_backend(void) {
    return 1;
}

EC_API void ec_wasm_brush_cancel(void) {
    if (g_wb.rt) m3_FreeRuntime(g_wb.rt);
    if (g_wb.env) m3_FreeEnvironment(g_wb.env);
    free(g_wb.wasm_copy);
    g_wb = (ec_wasm_brush_t){0};
}

EC_API const char *ec_wasm_brush_begin(const uint8_t *wasm_bytes, size_t wasm_size, const char *entry_name) {
    ec_wasm_brush_cancel();
    g_wasm_err[0] = '\0';
    if (!wasm_bytes || wasm_size < 8) {
        set_wasm_err("Invalid WASM module");
        return g_wasm_err;
    }
    const char *fn_name = (entry_name && entry_name[0]) ? entry_name : "render_segment";
    g_wb.wasm_copy = (uint8_t *)malloc(wasm_size);
    if (!g_wb.wasm_copy) {
        set_wasm_err("Out of memory copying WASM module");
        return g_wasm_err;
    }
    memcpy(g_wb.wasm_copy, wasm_bytes, wasm_size);
    g_wb.env = m3_NewEnvironment();
    if (!g_wb.env) { ec_wasm_brush_cancel(); set_wasm_err("m3_NewEnvironment failed"); return g_wasm_err; }
    g_wb.rt = m3_NewRuntime(g_wb.env, 64 * 1024, NULL);
    if (!g_wb.rt) { ec_wasm_brush_cancel(); set_wasm_err("m3_NewRuntime failed"); return g_wasm_err; }
    M3Result res = m3_ParseModule(g_wb.env, &g_wb.mod, g_wb.wasm_copy, (uint32_t)wasm_size);
    if (res) { set_wasm_err(res); ec_wasm_brush_cancel(); return g_wasm_err; }
    res = m3_LoadModule(g_wb.rt, g_wb.mod);
    if (res) { set_wasm_err(res); ec_wasm_brush_cancel(); return g_wasm_err; }
    res = m3_FindFunction(&g_wb.fn, g_wb.rt, fn_name);
    if (res) { set_wasm_err(res); ec_wasm_brush_cancel(); return g_wasm_err; }

    IM3Global heap_g = m3_FindGlobal(g_wb.mod, "__heap_base");
    if (heap_g) {
        M3TaggedValue tv;
        if (!m3_GetGlobal(heap_g, &tv) && tv.type == c_m3Type_i32) {
            g_wb.stage_base = (uint32_t)tv.value.i32;
        }
    }
    if (g_wb.stage_base < 1024u) g_wb.stage_base = 1024u;
    return NULL;
}

EC_API const char *ec_wasm_brush_segment(
    int32_t phase, float x, float y, float pressure,
    int32_t tilt_x, int32_t tilt_y, uint32_t color, int32_t erase, float explicit_dt
) {
    if (!g_wb.rt || !g_wb.fn) {
        set_wasm_err("No active WASM brush");
        return g_wasm_err;
    }
    g_wasm_err[0] = '\0';
    double now = wb_now_s();
    double dt = (explicit_dt >= 0.0f) ? (double)explicit_dt : (now - g_wb.last_time);
    w_brush_dispatch_segment(render_wasm3, phase, x, y, g_wb.last_x, g_wb.last_y, color, erase,
                             (int32_t)(pressure * 1000.0f + 0.5f), tilt_x, tilt_y, (float)dt);
    g_wb.last_x = x;
    g_wb.last_y = y;
    g_wb.last_time = now;
    const char *err = g_wasm_err[0] ? g_wasm_err : NULL;
    if (phase == 2 || err) ec_wasm_brush_cancel();
    return err;
}

#else

EC_API int32_t ec_wasm_brush_has_backend(void) { return 0; }
EC_API const char *ec_wasm_brush_begin(const uint8_t *wasm_bytes, size_t wasm_size, const char *entry_name) {
    (void)wasm_bytes; (void)wasm_size; (void)entry_name;
    set_wasm_err("wasm3 backend not enabled (place wasm3 in src/core/vendor/wasm3 and build with -DESENHO_WASM3=ON)");
    return g_wasm_err;
}
EC_API const char *ec_wasm_brush_segment(
    int32_t phase, float x, float y, float pressure,
    int32_t tilt_x, int32_t tilt_y, uint32_t color, int32_t erase, float explicit_dt
) {
    (void)phase; (void)x; (void)y; (void)pressure; (void)tilt_x; (void)tilt_y;
    (void)color; (void)erase; (void)explicit_dt;
    set_wasm_err("wasm3 backend not enabled");
    return g_wasm_err;
}
EC_API void ec_wasm_brush_cancel(void) {}

#endif
