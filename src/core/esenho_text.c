/**
 * Vector text outline generator backed by stb_truetype.
 *
 * Place stb_truetype.h in src/core/vendor/stb_truetype.h (or anywhere on the
 * compiler include path) to enable TrueType glyph contour extraction.
 */

#include "esenho_core.h"

#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#if defined(__has_include) && __has_include("stb_truetype.h")
#define EC_HAS_STB_TRUETYPE 1
#define STB_TRUETYPE_IMPLEMENTATION
#include "stb_truetype.h"
#else
#define EC_HAS_STB_TRUETYPE 0
#endif

static void set_text_err(char *buf, size_t cap, const char *msg) {
    if (buf && cap > 0) snprintf(buf, cap, "%s", msg ? msg : "Text error");
}

#if EC_HAS_STB_TRUETYPE

static uint8_t *g_font_data = NULL;
static size_t g_font_size = 0;
static stbtt_fontinfo g_font_info;
static int g_font_loaded = 0;

EC_API int32_t ec_guide_text_has_backend(void) {
    return 1;
}

EC_API void ec_guide_text_unload_font(void) {
    free(g_font_data);
    g_font_data = NULL;
    g_font_size = 0;
    g_font_loaded = 0;
}

EC_API int32_t ec_guide_text_load_font_mem(const uint8_t *ttf_data, size_t size) {
    if (!ttf_data || size < 16) return 0;
    uint8_t *copy = (uint8_t *)malloc(size);
    if (!copy) return 0;
    memcpy(copy, ttf_data, size);
    stbtt_fontinfo info;
    if (!stbtt_InitFont(&info, copy, stbtt_GetFontOffsetForIndex(copy, 0))) {
        free(copy);
        return 0;
    }
    ec_guide_text_unload_font();
    g_font_data = copy;
    g_font_size = size;
    g_font_info = info;
    g_font_loaded = 1;
    return 1;
}

EC_API int32_t ec_guide_text_load_font(const char *ttf_path) {
    if (!ttf_path || !ttf_path[0]) return 0;
    FILE *f = fopen(ttf_path, "rb");
    if (!f) return 0;
    fseek(f, 0, SEEK_END);
    long sz = ftell(f);
    fseek(f, 0, SEEK_SET);
    if (sz <= 0 || sz > 64L * 1024L * 1024L) { fclose(f); return 0; }
    uint8_t *buf = (uint8_t *)malloc((size_t)sz);
    if (!buf) { fclose(f); return 0; }
    size_t n = fread(buf, 1, (size_t)sz, f);
    fclose(f);
    int32_t ok = (n == (size_t)sz) ? ec_guide_text_load_font_mem(buf, n) : 0;
    free(buf);
    return ok;
}

static uint32_t next_utf8(const char **p) {
    const unsigned char *s = (const unsigned char *)*p;
    if (!*s) return 0;
    if (*s < 0x80u) { (*p)++; return *s; }
    if ((*s & 0xE0u) == 0xC0u && s[1]) {
        uint32_t cp = ((uint32_t)(*s & 0x1Fu) << 6) | (s[1] & 0x3Fu);
        *p += 2;
        return cp;
    }
    if ((*s & 0xF0u) == 0xE0u && s[1] && s[2]) {
        uint32_t cp = ((uint32_t)(*s & 0x0Fu) << 12) | ((uint32_t)(s[1] & 0x3Fu) << 6) | (s[2] & 0x3Fu);
        *p += 3;
        return cp;
    }
    if ((*s & 0xF8u) == 0xF0u && s[1] && s[2] && s[3]) {
        uint32_t cp = ((uint32_t)(*s & 0x07u) << 18) | ((uint32_t)(s[1] & 0x3Fu) << 12)
                    | ((uint32_t)(s[2] & 0x3Fu) << 6) | (s[3] & 0x3Fu);
        *p += 4;
        return cp;
    }
    (*p)++;
    return 0xFFFDu;
}

static int push_pt(ec_stroke_pt_t **pts, int32_t *len, int32_t *cap, float x, float y) {
    if (*len >= *cap) {
        int32_t ncap = (*cap == 0) ? 32 : (*cap * 2);
        ec_stroke_pt_t *next = (ec_stroke_pt_t *)realloc(*pts, (size_t)ncap * sizeof(ec_stroke_pt_t));
        if (!next) return 0;
        *pts = next;
        *cap = ncap;
    }
    (*pts)[(*len)++] = (ec_stroke_pt_t){ x, y, 1.0f };
    return 1;
}

static int flush_contour(ec_guide_polyline_list_t *out, int32_t *out_cap,
                         ec_stroke_pt_t *pts, int32_t len) {
    if (len < 2) return 1;
    if (out->count >= *out_cap) {
        int32_t ncap = (*out_cap == 0) ? 16 : (*out_cap * 2);
        ec_guide_polyline_t *next = (ec_guide_polyline_t *)realloc(
            out->lines, (size_t)ncap * sizeof(ec_guide_polyline_t));
        if (!next) return 0;
        out->lines = next;
        *out_cap = ncap;
    }
    ec_stroke_pt_t *copy = (ec_stroke_pt_t *)malloc((size_t)len * sizeof(ec_stroke_pt_t));
    if (!copy) return 0;
    memcpy(copy, pts, (size_t)len * sizeof(ec_stroke_pt_t));
    out->lines[out->count].points = copy;
    out->lines[out->count].count = len;
    out->count++;
    return 1;
}

EC_API int32_t ec_guide_text_to_polylines(
    const char *utf8_text,
    float x,
    float y,
    float size_px,
    float flatness,
    ec_guide_polyline_list_t *out,
    char *err_buf,
    size_t err_cap
) {
    if (out) *out = (ec_guide_polyline_list_t){0};
    if (err_buf && err_cap > 0) err_buf[0] = '\0';
    if (!g_font_loaded) {
        set_text_err(err_buf, err_cap, "No TrueType font loaded");
        return 0;
    }
    if (!utf8_text || !out || size_px <= 0.0f) return 0;
    if (flatness <= 0.0f) flatness = 0.5f;

    float scale = stbtt_ScaleForPixelHeight(&g_font_info, size_px);
    int ascent = 0, descent = 0, line_gap = 0;
    stbtt_GetFontVMetrics(&g_font_info, &ascent, &descent, &line_gap);
    float baseline = y + (float)ascent * scale;
    float line_h = (float)(ascent - descent + line_gap) * scale;
    float pen_x = x;

    int32_t out_cap = 0;
    ec_stroke_pt_t *cur = NULL;
    int32_t cur_len = 0, cur_cap = 0;
    const char *p = utf8_text;
    uint32_t prev_cp = 0;

    while (*p) {
        uint32_t cp = next_utf8(&p);
        if (cp == '\n') {
            pen_x = x;
            baseline += line_h;
            prev_cp = 0;
            continue;
        }
        if (cp == '\r') continue;
        if (prev_cp) {
            pen_x += (float)stbtt_GetCodepointKernAdvance(&g_font_info, (int)prev_cp, (int)cp) * scale;
        }
        int advance = 0, lsb = 0;
        stbtt_GetCodepointHMetrics(&g_font_info, (int)cp, &advance, &lsb);

        stbtt_vertex *verts = NULL;
        int nverts = stbtt_GetCodepointShape(&g_font_info, (int)cp, &verts);
        float px = 0.0f, py = 0.0f;
        for (int i = 0; i < nverts; i++) {
            stbtt_vertex v = verts[i];
            float vx = pen_x + (float)v.x * scale;
            float vy = baseline - (float)v.y * scale;
            if (v.type == STBTT_vmove) {
                if (cur_len > 0) flush_contour(out, &out_cap, cur, cur_len);
                cur_len = 0;
                push_pt(&cur, &cur_len, &cur_cap, vx, vy);
            } else if (v.type == STBTT_vline) {
                push_pt(&cur, &cur_len, &cur_cap, vx, vy);
            } else if (v.type == STBTT_vcurve) {
                float cx = pen_x + (float)v.cx * scale;
                float cy = baseline - (float)v.cy * scale;
                int steps = (int)ceilf((hypotf(cx - px, cy - py) + hypotf(vx - cx, vy - cy)) / flatness);
                if (steps < 2) steps = 2;
                if (steps > 32) steps = 32;
                for (int s = 1; s <= steps; s++) {
                    float t = (float)s / (float)steps;
                    float it = 1.0f - t;
                    float bx = it * it * px + 2.0f * it * t * cx + t * t * vx;
                    float by = it * it * py + 2.0f * it * t * cy + t * t * vy;
                    push_pt(&cur, &cur_len, &cur_cap, bx, by);
                }
            } else if (v.type == STBTT_vcubic) {
                float cx1 = pen_x + (float)v.cx * scale;
                float cy1 = baseline - (float)v.cy * scale;
                float cx2 = pen_x + (float)v.cx1 * scale;
                float cy2 = baseline - (float)v.cy1 * scale;
                int steps = (int)ceilf((hypotf(cx1 - px, cy1 - py) + hypotf(cx2 - cx1, cy2 - cy1) + hypotf(vx - cx2, vy - cy2)) / flatness);
                if (steps < 3) steps = 3;
                if (steps > 48) steps = 48;
                for (int s = 1; s <= steps; s++) {
                    float t = (float)s / (float)steps;
                    float it = 1.0f - t;
                    float bx = it * it * it * px + 3.0f * it * it * t * cx1 + 3.0f * it * t * t * cx2 + t * t * t * vx;
                    float by = it * it * it * py + 3.0f * it * it * t * cy1 + 3.0f * it * t * t * cy2 + t * t * t * vy;
                    push_pt(&cur, &cur_len, &cur_cap, bx, by);
                }
            }
            px = vx;
            py = vy;
        }
        if (cur_len > 0) {
            flush_contour(out, &out_cap, cur, cur_len);
            cur_len = 0;
        }
        stbtt_FreeShape(&g_font_info, verts);
        pen_x += (float)advance * scale;
        prev_cp = cp;
    }
    free(cur);
    return 1;
}

#else

EC_API int32_t ec_guide_text_has_backend(void) { return 0; }
EC_API int32_t ec_guide_text_load_font(const char *ttf_path) { (void)ttf_path; return 0; }
EC_API int32_t ec_guide_text_load_font_mem(const uint8_t *ttf_data, size_t size) { (void)ttf_data; (void)size; return 0; }
EC_API void ec_guide_text_unload_font(void) {}
EC_API int32_t ec_guide_text_to_polylines(
    const char *utf8_text, float x, float y, float size_px, float flatness,
    ec_guide_polyline_list_t *out, char *err_buf, size_t err_cap
) {
    (void)utf8_text; (void)x; (void)y; (void)size_px; (void)flatness;
    if (out) *out = (ec_guide_polyline_list_t){0};
    set_text_err(err_buf, err_cap, "stb_truetype.h not found (place in src/core/vendor/stb_truetype.h)");
    return 0;
}

#endif
