/**
 * Lossless PNG read/write (libpng16 + stb_image_write.h) and
 * Android-compatible .esenho (format 9 ZIP + DEFLATE/STORE) archive I/O via zlib.
 */

#include "esenho_core.h"
#include "quickjs.h"

/* stbi_write_png is already compiled inside src/svg/quadro_svg.c. */
#include "stb_image_write.h"

#include <png.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <zlib.h>

/* ── PNG Writer (zero extra dep) ── */
EC_API int32_t ec_save_png_rgba(const char *path, const uint32_t *rgba_pixels, int32_t w, int32_t h) {
    if (!path || !rgba_pixels || w <= 0 || h <= 0) return 0;
    return stbi_write_png(path, w, h, 4, rgba_pixels, w * 4) ? 1 : 0;
}

EC_API int32_t ec_save_active_layer_png(const char *path) {
    int32_t idx = ec_layer_get_active();
    return ec_save_png_rgba(path, ec_layer_get_pixels(idx), ec_layer_get_width(idx), ec_layer_get_height(idx));
}

EC_API int32_t ec_save_composite_png(const char *path) {
    ec_force_composite();
    return ec_save_png_rgba(path, ec_render(), ec_get_width(), ec_get_height());
}

/* ── PNG Reader (libpng16, handles Android Bitmap PNG outputs) ── */
static int ec_decode_png_mem(const uint8_t *data, size_t size, uint32_t **out_px, int32_t *out_w, int32_t *out_h) {
    png_image img;
    memset(&img, 0, sizeof(img));
    img.version = PNG_IMAGE_VERSION;
    if (!png_image_begin_read_from_memory(&img, data, size)) return 0;
    img.format = PNG_FORMAT_RGBA;
    size_t bytes = PNG_IMAGE_SIZE(img);
    uint8_t *buf = (uint8_t *)malloc(bytes);
    if (!buf) { png_image_free(&img); return 0; }
    if (!png_image_finish_read(&img, NULL, buf, 0, NULL)) {
        free(buf);
        png_image_free(&img);
        return 0;
    }
    *out_px = (uint32_t *)buf;
    *out_w = (int32_t)img.width;
    *out_h = (int32_t)img.height;
    png_image_free(&img);
    return 1;
}

static int ec_encode_png_mem(const uint32_t *rgba, int32_t w, int32_t h, uint8_t **out_data, size_t *out_len) {
    png_image img;
    memset(&img, 0, sizeof(img));
    img.version = PNG_IMAGE_VERSION;
    img.width = (png_uint_32)w;
    img.height = (png_uint_32)h;
    img.format = PNG_FORMAT_RGBA;
    png_alloc_size_t cap = 0;
    if (!png_image_write_to_memory(&img, NULL, &cap, 0, rgba, 0, NULL)) return 0;
    uint8_t *buf = (uint8_t *)malloc((size_t)cap);
    if (!buf) { png_image_free(&img); return 0; }
    if (!png_image_write_to_memory(&img, buf, &cap, 0, rgba, 0, NULL)) {
        free(buf);
        png_image_free(&img);
        return 0;
    }
    png_image_free(&img);
    *out_data = buf;
    *out_len = (size_t)cap;
    return 1;
}

EC_API int32_t ec_load_png_rgba(const char *path, uint32_t **out_pixels, int32_t *out_w, int32_t *out_h) {
    if (!path || !out_pixels || !out_w || !out_h) return 0;
    FILE *f = fopen(path, "rb");
    if (!f) return 0;
    fseek(f, 0, SEEK_END);
    long sz = ftell(f);
    fseek(f, 0, SEEK_SET);
    if (sz <= 0) { fclose(f); return 0; }
    uint8_t *raw = (uint8_t *)malloc((size_t)sz);
    if (!raw) { fclose(f); return 0; }
    size_t n = fread(raw, 1, (size_t)sz, f);
    fclose(f);
    int ok = ec_decode_png_mem(raw, n, out_pixels, out_w, out_h);
    free(raw);
    return ok;
}

/* ── Minimal ZIP Reader/Writer (STORE + raw DEFLATE via zlib) ── */
static void ec_put_u16(uint8_t *p, uint16_t v) { p[0] = v & 0xffu; p[1] = (v >> 8) & 0xffu; }
static void ec_put_u32(uint8_t *p, uint32_t v) {
    p[0] = v & 0xffu; p[1] = (v >> 8) & 0xffu; p[2] = (v >> 16) & 0xffu; p[3] = (v >> 24) & 0xffu;
}
static uint16_t ec_get_u16(const uint8_t *p) { return (uint16_t)p[0] | ((uint16_t)p[1] << 8); }
static uint32_t ec_get_u32(const uint8_t *p) {
    return (uint32_t)p[0] | ((uint32_t)p[1] << 8) | ((uint32_t)p[2] << 16) | ((uint32_t)p[3] << 24);
}

typedef struct {
    char name[128];
    uint32_t crc;
    uint32_t comp_size;
    uint32_t raw_size;
    uint32_t offset;
    uint16_t method;
} ec_zip_cd_t;

typedef struct {
    FILE *f;
    ec_zip_cd_t *entries;
    size_t count;
} ec_zip_writer_t;

static int ec_zip_add(ec_zip_writer_t *zw, const char *name, const uint8_t *data, size_t len) {
    uint32_t offset = (uint32_t)ftell(zw->f);
    uint32_t crc = (uint32_t)crc32(0L, data, (uInt)len);

    uLongf comp_cap = compressBound((uLong)len) + 16;
    uint8_t *comp = (uint8_t *)malloc((size_t)comp_cap);
    uint16_t method = 0;
    const uint8_t *payload = data;
    size_t payload_len = len;
    if (comp) {
        z_stream zs;
        memset(&zs, 0, sizeof(zs));
        if (deflateInit2(&zs, Z_DEFAULT_COMPRESSION, Z_DEFLATED, -MAX_WBITS, 8, Z_DEFAULT_STRATEGY) == Z_OK) {
            zs.next_in = (Bytef *)data;
            zs.avail_in = (uInt)len;
            zs.next_out = comp;
            zs.avail_out = (uInt)comp_cap;
            if (deflate(&zs, Z_FINISH) == Z_STREAM_END && zs.total_out < len) {
                method = 8;
                payload = comp;
                payload_len = (size_t)zs.total_out;
            }
            deflateEnd(&zs);
        }
    }

    uint16_t nlen = (uint16_t)strlen(name);
    uint8_t lfh[30];
    memset(lfh, 0, sizeof(lfh));
    ec_put_u32(lfh + 0, 0x04034b50u);
    ec_put_u16(lfh + 4, 20);
    ec_put_u16(lfh + 8, method);
    ec_put_u32(lfh + 14, crc);
    ec_put_u32(lfh + 18, (uint32_t)payload_len);
    ec_put_u32(lfh + 22, (uint32_t)len);
    ec_put_u16(lfh + 26, nlen);
    fwrite(lfh, 1, 30, zw->f);
    fwrite(name, 1, nlen, zw->f);
    fwrite(payload, 1, payload_len, zw->f);
    free(comp);

    ec_zip_cd_t *next = (ec_zip_cd_t *)realloc(zw->entries, (zw->count + 1) * sizeof(ec_zip_cd_t));
    if (!next) return 0;
    zw->entries = next;
    ec_zip_cd_t *e = &zw->entries[zw->count++];
    memset(e, 0, sizeof(*e));
    snprintf(e->name, sizeof(e->name), "%s", name);
    e->crc = crc;
    e->comp_size = (uint32_t)payload_len;
    e->raw_size = (uint32_t)len;
    e->offset = offset;
    e->method = method;
    return 1;
}

static void ec_zip_finish(ec_zip_writer_t *zw) {
    uint32_t cd_offset = (uint32_t)ftell(zw->f);
    for (size_t i = 0; i < zw->count; i++) {
        ec_zip_cd_t *e = &zw->entries[i];
        uint16_t nlen = (uint16_t)strlen(e->name);
        uint8_t cd[46];
        memset(cd, 0, sizeof(cd));
        ec_put_u32(cd + 0, 0x02014b50u);
        ec_put_u16(cd + 4, 20);
        ec_put_u16(cd + 6, 20);
        ec_put_u16(cd + 10, e->method);
        ec_put_u32(cd + 16, e->crc);
        ec_put_u32(cd + 20, e->comp_size);
        ec_put_u32(cd + 24, e->raw_size);
        ec_put_u16(cd + 28, nlen);
        ec_put_u32(cd + 42, e->offset);
        fwrite(cd, 1, 46, zw->f);
        fwrite(e->name, 1, nlen, zw->f);
    }
    uint32_t cd_size = (uint32_t)ftell(zw->f) - cd_offset;
    uint8_t eocd[22];
    memset(eocd, 0, sizeof(eocd));
    ec_put_u32(eocd + 0, 0x06054b50u);
    ec_put_u16(eocd + 8, (uint16_t)zw->count);
    ec_put_u16(eocd + 10, (uint16_t)zw->count);
    ec_put_u32(eocd + 12, cd_size);
    ec_put_u32(eocd + 16, cd_offset);
    fwrite(eocd, 1, 22, zw->f);
    free(zw->entries);
    fclose(zw->f);
}

typedef struct {
    char name[128];
    uint8_t *data;
    size_t len;
} ec_zip_entry_t;

static int ec_zip_read_all(const uint8_t *buf, size_t size, ec_zip_entry_t **out_entries, size_t *out_count) {
    /* Locate End of Central Directory (last 64KB + 22) */
    if (size < 22) return 0;
    size_t min_pos = size > 65557 ? size - 65557 : 0;
    size_t eocd = size - 22;
    while (1) {
        if (ec_get_u32(buf + eocd) == 0x06054b50u) break;
        if (eocd == min_pos) return 0;
        eocd--;
    }
    uint16_t count = ec_get_u16(buf + eocd + 10);
    uint32_t cd_off = ec_get_u32(buf + eocd + 16);
    if (cd_off >= size) return 0;

    ec_zip_entry_t *entries = (ec_zip_entry_t *)calloc(count, sizeof(ec_zip_entry_t));
    if (!entries) return 0;

    size_t pos = cd_off;
    size_t got = 0;
    for (uint16_t i = 0; i < count; i++) {
        if (pos + 46 > size || ec_get_u32(buf + pos) != 0x02014b50u) break;
        uint16_t method = ec_get_u16(buf + pos + 10);
        uint32_t comp_sz = ec_get_u32(buf + pos + 20);
        uint32_t raw_sz = ec_get_u32(buf + pos + 24);
        uint16_t nlen = ec_get_u16(buf + pos + 28);
        uint16_t elen = ec_get_u16(buf + pos + 30);
        uint16_t clen = ec_get_u16(buf + pos + 32);
        uint32_t lfh_off = ec_get_u32(buf + pos + 42);
        if (pos + 46 + nlen + elen + clen > size || lfh_off + 30 > size) break;

        size_t copy_n = nlen < 127 ? nlen : 127;
        memcpy(entries[got].name, buf + pos + 46, copy_n);
        entries[got].name[copy_n] = '\0';
        pos += 46 + nlen + elen + clen;

        if (ec_get_u32(buf + lfh_off) != 0x04034b50u) continue;
        uint16_t lnlen = ec_get_u16(buf + lfh_off + 26);
        uint16_t lelen = ec_get_u16(buf + lfh_off + 28);
        size_t data_off = lfh_off + 30 + lnlen + lelen;
        if (data_off + comp_sz > size) continue;

        uint8_t *out = (uint8_t *)malloc(raw_sz + 1);
        if (!out) continue;
        int ok = 0;
        if (method == 0 && comp_sz == raw_sz) {
            memcpy(out, buf + data_off, raw_sz);
            ok = 1;
        } else if (method == 8) {
            z_stream zs;
            memset(&zs, 0, sizeof(zs));
            if (inflateInit2(&zs, -MAX_WBITS) == Z_OK) {
                zs.next_in = (Bytef *)(buf + data_off);
                zs.avail_in = comp_sz;
                zs.next_out = out;
                zs.avail_out = raw_sz;
                if (inflate(&zs, Z_FINISH) == Z_STREAM_END) ok = 1;
                inflateEnd(&zs);
            }
        }
        if (ok) {
            out[raw_sz] = '\0';
            entries[got].data = out;
            entries[got].len = raw_sz;
            got++;
        } else {
            free(out);
        }
    }
    *out_entries = entries;
    *out_count = got;
    return 1;
}

static void ec_zip_free_all(ec_zip_entry_t *entries, size_t count) {
    for (size_t i = 0; i < count; i++) free(entries[i].data);
    free(entries);
}

static const ec_zip_entry_t *ec_zip_find(const ec_zip_entry_t *entries, size_t count, const char *name) {
    for (size_t i = 0; i < count; i++) {
        if (strcmp(entries[i].name, name) == 0) return &entries[i];
    }
    return NULL;
}

/* ── .esenho Project Archive Save/Load (Format 9, Android EsenhoProjectIO.kt compatible) ── */
EC_API int32_t ec_save_project_esenho(const char *path, const char *layer_names_json) {
    (void)layer_names_json;
    if (!path) return 0;
    int32_t w = ec_get_width(), h = ec_get_height();
    if (w <= 0 || h <= 0) return 0;

    int32_t order_n = ec_layer_get_order_count();
    int32_t ids[64];
    int32_t count = 0;
    int32_t active_id = ec_layer_get_active();
    int32_t active_pos = 0;
    for (int32_t i = 0; i < order_n && count < 64; i++) {
        int32_t id = ec_layer_get_order(i);
        if (id >= 3) {
            if (id == active_id) active_pos = count;
            ids[count++] = id;
        }
    }
    if (count == 0) return 0;

    FILE *f = fopen(path, "wb");
    if (!f) return 0;
    ec_zip_writer_t zw = { f, NULL, 0 };

    char meta[16384];
    size_t pos = (size_t)snprintf(meta, sizeof(meta),
        "{\"format\":9,\"width\":%d,\"height\":%d,\"active\":%d,\"layers\":[", w, h, active_pos);
    for (int32_t i = 0; i < count; i++) {
        int32_t id = ids[i];
        pos += (size_t)snprintf(meta + pos, sizeof(meta) - pos,
            "%s{\"name\":\"Camada %d\",\"opacity\":%u,\"visible\":%s,\"blend\":%d,\"alphaLock\":%s,\"clipping\":%s}",
            i > 0 ? "," : "", i + 1,
            (unsigned)ec_layer_get_opacity(id),
            ec_layer_get_visible(id) ? "true" : "false",
            ec_layer_get_blend_mode(id),
            ec_layer_get_alpha_lock(id) ? "true" : "false",
            ec_layer_get_clipping(id) ? "true" : "false");
    }
    pos += (size_t)snprintf(meta + pos, sizeof(meta) - pos,
        "],\"fps\":12,\"currentFrame\":0,\"currentTick\":0,\"loop\":true,\"onionEnabled\":false,"
        "\"onionPrevious\":1,\"onionNext\":1,\"onionOpacity\":0.35,\"onionPrevTint\":-16711936,"
        "\"onionNextTint\":-65536,\"animationTracks\":[],\"rasterGroups\":[],\"rasterGroupOrder\":[],"
        "\"guides\":[],\"snapAllVisibleGuides\":false,\"snapGuideIndices\":[],\"selectionOp\":\"REPLACE\","
        "\"wandTolerance\":32,\"wandContiguous\":true,\"transformMode\":\"SCALE\","
        "\"transformInterpolation\":\"NEAREST\",\"transformLockAspect\":true,\"vectorGuides\":[],\"rulerGuides\":[]}");

    ec_zip_add(&zw, "project.json", (const uint8_t *)meta, pos);

    for (int32_t i = 0; i < count; i++) {
        int32_t id = ids[i];
        uint8_t *png = NULL;
        size_t png_len = 0;
        if (ec_encode_png_mem(ec_layer_get_pixels(id), ec_layer_get_width(id), ec_layer_get_height(id), &png, &png_len)) {
            char ename[64];
            snprintf(ename, sizeof(ename), "layers/%d.png", i);
            ec_zip_add(&zw, ename, png, png_len);
            free(png);
        }
    }
    ec_zip_finish(&zw);
    return 1;
}

EC_API int32_t ec_load_project_esenho(const char *path) {
    if (!path) return 0;
    FILE *f = fopen(path, "rb");
    if (!f) return 0;
    fseek(f, 0, SEEK_END);
    long sz = ftell(f);
    fseek(f, 0, SEEK_SET);
    if (sz <= 0) { fclose(f); return 0; }
    uint8_t *raw = (uint8_t *)malloc((size_t)sz);
    if (!raw) { fclose(f); return 0; }
    size_t read_n = fread(raw, 1, (size_t)sz, f);
    fclose(f);

    ec_zip_entry_t *entries = NULL;
    size_t ecount = 0;
    if (!ec_zip_read_all(raw, read_n, &entries, &ecount)) {
        free(raw);
        return 0;
    }
    free(raw);

    const ec_zip_entry_t *meta = ec_zip_find(entries, ecount, "project.json");
    if (!meta) { ec_zip_free_all(entries, ecount); return 0; }

    JSRuntime *rt = JS_NewRuntime();
    JSContext *ctx = rt ? JS_NewContext(rt) : NULL;
    if (!ctx) { if (rt) JS_FreeRuntime(rt); ec_zip_free_all(entries, ecount); return 0; }

    JSValue json = JS_ParseJSON(ctx, (const char *)meta->data, meta->len, "project.json");
    int32_t ok = 0;
    if (!JS_IsException(json) && JS_IsObject(json)) {
        int32_t w = 0, h = 0, active = 0;
        JSValue wv = JS_GetPropertyStr(ctx, json, "width");
        JSValue hv = JS_GetPropertyStr(ctx, json, "height");
        JSValue av = JS_GetPropertyStr(ctx, json, "active");
        JS_ToInt32(ctx, &w, wv);
        JS_ToInt32(ctx, &h, hv);
        JS_ToInt32(ctx, &active, av);
        JS_FreeValue(ctx, wv); JS_FreeValue(ctx, hv); JS_FreeValue(ctx, av);

        JSValue layers = JS_GetPropertyStr(ctx, json, "layers");
        uint32_t lcount = 0;
        if (JS_IsArray(ctx, layers)) {
            JSValue lv = JS_GetPropertyStr(ctx, layers, "length");
            JS_ToUint32(ctx, &lcount, lv);
            JS_FreeValue(ctx, lv);
        }
        if (w > 0 && h > 0 && lcount > 0 && lcount <= 64) {
            ec_init(w, h);
            int32_t created[64];
            int32_t have = 0;
            for (int32_t i = 0; i < ec_layer_get_order_count() && have < 64; i++) {
                int32_t id = ec_layer_get_order(i);
                if (id >= 3) created[have++] = id;
            }
            while (have < (int32_t)lcount) {
                int32_t nid = ec_layer_add();
                if (nid < 0) break;
                created[have++] = nid;
            }
            for (uint32_t i = 0; i < lcount && (int32_t)i < have; i++) {
                int32_t lid = created[i];
                ec_layer_clear(lid);
                char ename[64];
                snprintf(ename, sizeof(ename), "layers/%u.png", i);
                const ec_zip_entry_t *pe = ec_zip_find(entries, ecount, ename);
                if (pe) {
                    uint32_t *px = NULL;
                    int32_t pw = 0, ph = 0;
                    if (ec_decode_png_mem(pe->data, pe->len, &px, &pw, &ph)) {
                        uint32_t *dst = ec_layer_get_pixels(lid);
                        int32_t dw = ec_layer_get_width(lid), dh = ec_layer_get_height(lid);
                        int32_t cw = pw < dw ? pw : dw;
                        int32_t ch = ph < dh ? ph : dh;
                        if (dst) {
                            for (int32_t y = 0; y < ch; y++) {
                                memcpy(dst + (size_t)y * dw, px + (size_t)y * pw, (size_t)cw * 4);
                            }
                        }
                        free(px);
                    }
                }
                JSValue item = JS_GetPropertyUint32(ctx, layers, i);
                if (JS_IsObject(item)) {
                    int32_t opacity = 255, blend = 0;
                    JSValue ov = JS_GetPropertyStr(ctx, item, "opacity");
                    JSValue bv = JS_GetPropertyStr(ctx, item, "blend");
                    JSValue vv = JS_GetPropertyStr(ctx, item, "visible");
                    JSValue al = JS_GetPropertyStr(ctx, item, "alphaLock");
                    JSValue cl = JS_GetPropertyStr(ctx, item, "clipping");
                    if (JS_IsNumber(ov)) JS_ToInt32(ctx, &opacity, ov);
                    if (JS_IsNumber(bv)) JS_ToInt32(ctx, &blend, bv);
                    int32_t vis = JS_IsBool(vv) ? JS_ToBool(ctx, vv) : 1;
                    int32_t lock = JS_IsBool(al) ? JS_ToBool(ctx, al) : 0;
                    int32_t clip = JS_IsBool(cl) ? JS_ToBool(ctx, cl) : 0;
                    ec_layer_set_opacity(lid, (uint32_t)(opacity < 0 ? 0 : (opacity > 255 ? 255 : opacity)));
                    ec_layer_set_visible(lid, vis);
                    ec_layer_set_blend_mode(lid, blend);
                    ec_layer_set_alpha_lock(lid, lock);
                    ec_layer_set_clipping(lid, clip);
                    JS_FreeValue(ctx, ov); JS_FreeValue(ctx, bv);
                    JS_FreeValue(ctx, vv); JS_FreeValue(ctx, al); JS_FreeValue(ctx, cl);
                }
                JS_FreeValue(ctx, item);
            }
            if (active >= 0 && active < have) ec_layer_select(created[active]);
            ec_force_composite();
            ok = 1;
        }
        JS_FreeValue(ctx, layers);
    } else if (JS_IsException(json)) {
        JS_FreeValue(ctx, JS_GetException(ctx));
    }
    JS_FreeValue(ctx, json);
    JS_FreeContext(ctx);
    JS_FreeRuntime(rt);
    ec_zip_free_all(entries, ecount);
    return ok;
}
