/**
 * Pure C11 clipboard, layer groups, color palettes, custom brush preset
 * catalog, and vector guide boolean helpers (zero Java/JNI).
 */

#include "esenho_core.h"
#include "quadro_boolean.h"
#include "quadro_brush_plugin.h"

#include <stdlib.h>
#include <string.h>

/* ── Pixel Clipboard ── */

typedef struct {
    uint32_t *pixels;
    int32_t w;
    int32_t h;
    int32_t origin_x;
    int32_t origin_y;
} ec_clipboard_t;

static ec_clipboard_t g_clip = {0};

EC_API void ec_clipboard_clear(void) {
    free(g_clip.pixels);
    g_clip = (ec_clipboard_t){0};
}

EC_API int32_t ec_clipboard_has_data(void) {
    return (g_clip.pixels && g_clip.w > 0 && g_clip.h > 0) ? 1 : 0;
}

EC_API int32_t ec_clipboard_info(int32_t *out_w, int32_t *out_h, int32_t *out_origin_x, int32_t *out_origin_y) {
    if (!ec_clipboard_has_data()) return 0;
    if (out_w) *out_w = g_clip.w;
    if (out_h) *out_h = g_clip.h;
    if (out_origin_x) *out_origin_x = g_clip.origin_x;
    if (out_origin_y) *out_origin_y = g_clip.origin_y;
    return 1;
}

static int32_t clipboard_capture(int32_t layer_idx, int32_t use_selection, int32_t cut) {
    if (layer_idx < 0) layer_idx = ec_layer_get_active();
    uint32_t *src = ec_layer_get_pixels(layer_idx);
    int32_t lw = ec_layer_get_width(layer_idx);
    int32_t lh = ec_layer_get_height(layer_idx);
    if (!src || lw <= 0 || lh <= 0) return 0;

    int32_t sx = 0, sy = 0, sw = lw, sh = lh;
    int32_t sel_info[6] = {0};
    int32_t has_sel = 0, has_mask = 0;
    uint8_t *mask = NULL;
    if (use_selection && ec_select_get_info(sel_info) && sel_info[0]) {
        has_sel = 1;
        sx = sel_info[1];
        sy = sel_info[2];
        sw = sel_info[3];
        sh = sel_info[4];
        has_mask = sel_info[5] != 0;
        if (sx < 0) { sw += sx; sx = 0; }
        if (sy < 0) { sh += sy; sy = 0; }
        if (sx + sw > lw) sw = lw - sx;
        if (sy + sh > lh) sh = lh - sy;
        if (sw <= 0 || sh <= 0) return 0;
        if (has_mask) {
            uint32_t mbytes = (uint32_t)sel_info[3] * (uint32_t)sel_info[4];
            mask = (uint8_t *)malloc(mbytes);
            if (!mask) return 0;
            if (!ec_select_get_mask(mask, mbytes)) {
                free(mask);
                return 0;
            }
        }
    }

    uint32_t *buf = (uint32_t *)calloc((size_t)sw * (size_t)sh, sizeof(uint32_t));
    if (!buf) {
        free(mask);
        return 0;
    }

    int32_t mask_ox = sx - sel_info[1];
    int32_t mask_oy = sy - sel_info[2];
    int32_t mask_w = sel_info[3];
    for (int32_t row = 0; row < sh; row++) {
        for (int32_t col = 0; col < sw; col++) {
            int32_t inside = 1;
            if (has_sel && has_mask) {
                inside = mask[(size_t)(row + mask_oy) * mask_w + (col + mask_ox)] != 0;
            }
            if (!inside) continue;
            size_t sidx = (size_t)(sy + row) * lw + (sx + col);
            buf[(size_t)row * sw + col] = src[sidx];
            if (cut) src[sidx] = 0u;
        }
    }
    free(mask);
    ec_clipboard_clear();
    g_clip.pixels = buf;
    g_clip.w = sw;
    g_clip.h = sh;
    g_clip.origin_x = sx;
    g_clip.origin_y = sy;
    if (cut) ec_force_composite();
    return 1;
}

EC_API int32_t ec_clipboard_copy(int32_t layer_idx, int32_t use_selection) {
    return clipboard_capture(layer_idx, use_selection, 0);
}

EC_API int32_t ec_clipboard_cut(int32_t layer_idx, int32_t use_selection) {
    return clipboard_capture(layer_idx, use_selection, 1);
}

EC_API int32_t ec_clipboard_paste(int32_t dst_layer_idx, int32_t x, int32_t y) {
    if (!ec_clipboard_has_data()) return 0;
    if (dst_layer_idx < 0) dst_layer_idx = ec_layer_get_active();
    uint32_t *dst = ec_layer_get_pixels(dst_layer_idx);
    int32_t lw = ec_layer_get_width(dst_layer_idx);
    int32_t lh = ec_layer_get_height(dst_layer_idx);
    if (!dst || lw <= 0 || lh <= 0) return 0;
    int32_t alpha_lock = ec_layer_get_alpha_lock(dst_layer_idx);

    for (int32_t row = 0; row < g_clip.h; row++) {
        int32_t dy = y + row;
        if (dy < 0 || dy >= lh) continue;
        for (int32_t col = 0; col < g_clip.w; col++) {
            int32_t dx = x + col;
            if (dx < 0 || dx >= lw) continue;
            uint32_t sp = g_clip.pixels[(size_t)row * g_clip.w + col];
            if ((sp >> 24) == 0u) continue;
            size_t didx = (size_t)dy * lw + dx;
            uint32_t dp = dst[didx];
            if (alpha_lock && (dp >> 24) == 0u) continue;
            uint32_t out = w_brush_blend_over(sp, dp, 255u);
            dst[didx] = alpha_lock ? ((dp & 0xff000000u) | (out & 0x00ffffffu)) : out;
        }
    }
    ec_force_composite();
    return 1;
}

/* ── Layer Groups ── */

#define EC_MAX_GROUPS 128
#define EC_MAX_LAYER_ASSIGN 512

typedef struct {
    int32_t layer_id;
    int32_t group_id;
} ec_layer_group_map_t;

static ec_group_info_t g_groups[EC_MAX_GROUPS];
static int32_t g_group_count = 0;
static int32_t g_next_group_id = 1;
static ec_layer_group_map_t g_layer_groups[EC_MAX_LAYER_ASSIGN];
static int32_t g_layer_group_count = 0;

static int32_t find_group_index(int32_t id) {
    for (int32_t i = 0; i < g_group_count; i++) {
        if (g_groups[i].id == id) return i;
    }
    return -1;
}

EC_API void ec_group_clear_all(void) {
    g_group_count = 0;
    g_layer_group_count = 0;
    g_next_group_id = 1;
}

EC_API int32_t ec_group_count(void) {
    return g_group_count;
}

EC_API int32_t ec_group_create(const char *name, int32_t parent_id) {
    if (g_group_count >= EC_MAX_GROUPS) return -1;
    ec_group_info_t *g = &g_groups[g_group_count++];
    memset(g, 0, sizeof(*g));
    g->id = g_next_group_id++;
    g->parent_id = (parent_id > 0 && find_group_index(parent_id) >= 0) ? parent_id : 0;
    g->visible = 1;
    g->expanded = 1;
    g->opacity = 255;
    if (name && name[0]) {
        strncpy(g->name, name, sizeof(g->name) - 1);
    } else {
        strncpy(g->name, "Group", sizeof(g->name) - 1);
    }
    return g->id;
}

EC_API int32_t ec_group_set(
    int32_t id, const char *name_opt, int32_t parent_id_opt,
    int32_t visible_opt, int32_t opacity_opt, int32_t expanded_opt
) {
    int32_t idx = find_group_index(id);
    if (idx < 0) return 0;
    ec_group_info_t *g = &g_groups[idx];
    if (name_opt) {
        strncpy(g->name, name_opt, sizeof(g->name) - 1);
        g->name[sizeof(g->name) - 1] = '\0';
    }
    if (parent_id_opt >= 0) {
        if (parent_id_opt == 0 || (parent_id_opt != id && find_group_index(parent_id_opt) >= 0)) {
            g->parent_id = parent_id_opt;
        }
    }
    if (visible_opt >= 0) g->visible = visible_opt ? 1 : 0;
    if (opacity_opt >= 0) g->opacity = opacity_opt > 255 ? 255 : opacity_opt;
    if (expanded_opt >= 0) g->expanded = expanded_opt ? 1 : 0;
    return 1;
}

EC_API int32_t ec_group_remove(int32_t id) {
    int32_t idx = find_group_index(id);
    if (idx < 0) return 0;
    int32_t parent = g_groups[idx].parent_id;
    for (int32_t i = idx; i + 1 < g_group_count; i++) {
        g_groups[i] = g_groups[i + 1];
    }
    g_group_count--;
    for (int32_t i = 0; i < g_group_count; i++) {
        if (g_groups[i].parent_id == id) g_groups[i].parent_id = parent;
    }
    for (int32_t i = 0; i < g_layer_group_count; i++) {
        if (g_layer_groups[i].group_id == id) g_layer_groups[i].group_id = parent;
    }
    return 1;
}

EC_API int32_t ec_group_move(int32_t id, int32_t delta) {
    int32_t idx = find_group_index(id);
    if (idx < 0 || delta == 0) return 0;
    int32_t target = idx + delta;
    if (target < 0) target = 0;
    if (target >= g_group_count) target = g_group_count - 1;
    if (target == idx) return 1;
    ec_group_info_t item = g_groups[idx];
    if (target > idx) {
        for (int32_t i = idx; i < target; i++) g_groups[i] = g_groups[i + 1];
    } else {
        for (int32_t i = idx; i > target; i--) g_groups[i] = g_groups[i - 1];
    }
    g_groups[target] = item;
    return 1;
}

EC_API int32_t ec_group_assign_layer(int32_t layer_id, int32_t group_id) {
    if (layer_id < 0) return 0;
    if (group_id > 0 && find_group_index(group_id) < 0) return 0;
    for (int32_t i = 0; i < g_layer_group_count; i++) {
        if (g_layer_groups[i].layer_id == layer_id) {
            g_layer_groups[i].group_id = group_id > 0 ? group_id : 0;
            return 1;
        }
    }
    if (group_id <= 0) return 1;
    if (g_layer_group_count >= EC_MAX_LAYER_ASSIGN) return 0;
    g_layer_groups[g_layer_group_count++] = (ec_layer_group_map_t){ layer_id, group_id };
    return 1;
}

EC_API int32_t ec_group_get_layer_group(int32_t layer_id) {
    for (int32_t i = 0; i < g_layer_group_count; i++) {
        if (g_layer_groups[i].layer_id == layer_id) return g_layer_groups[i].group_id;
    }
    return 0;
}

EC_API int32_t ec_group_get_info(int32_t index, ec_group_info_t *out) {
    if (!out || index < 0 || index >= g_group_count) return 0;
    *out = g_groups[index];
    return 1;
}

/* ── Color Palettes ── */

#define EC_MAX_PALETTES 64

typedef struct {
    int32_t id;
    int32_t color_count;
    char name[64];
    uint32_t colors[EC_MAX_PALETTE_COLORS];
} ec_palette_t;

static ec_palette_t g_palettes[EC_MAX_PALETTES];
static int32_t g_palette_count = 0;
static int32_t g_next_palette_id = 1;
static int32_t g_active_palette_id = 0;

static int32_t find_palette_index(int32_t id) {
    for (int32_t i = 0; i < g_palette_count; i++) {
        if (g_palettes[i].id == id) return i;
    }
    return -1;
}

EC_API void ec_palette_clear_all(void) {
    g_palette_count = 0;
    g_next_palette_id = 1;
    g_active_palette_id = 0;
}

EC_API int32_t ec_palette_count(void) {
    return g_palette_count;
}

EC_API int32_t ec_palette_create(const char *name) {
    if (g_palette_count >= EC_MAX_PALETTES) return -1;
    ec_palette_t *p = &g_palettes[g_palette_count++];
    memset(p, 0, sizeof(*p));
    p->id = g_next_palette_id++;
    if (name && name[0]) {
        strncpy(p->name, name, sizeof(p->name) - 1);
    } else {
        strncpy(p->name, "Palette", sizeof(p->name) - 1);
    }
    if (g_active_palette_id == 0) g_active_palette_id = p->id;
    return p->id;
}

EC_API int32_t ec_palette_select(int32_t id) {
    if (find_palette_index(id) < 0) return 0;
    g_active_palette_id = id;
    return 1;
}

EC_API int32_t ec_palette_get_active(void) {
    return g_active_palette_id;
}

EC_API int32_t ec_palette_remove(int32_t id) {
    int32_t idx = find_palette_index(id);
    if (idx < 0) return 0;
    for (int32_t i = idx; i + 1 < g_palette_count; i++) {
        g_palettes[i] = g_palettes[i + 1];
    }
    g_palette_count--;
    if (g_active_palette_id == id) {
        g_active_palette_id = g_palette_count > 0 ? g_palettes[0].id : 0;
    }
    return 1;
}

EC_API int32_t ec_palette_add_color(int32_t id, uint32_t rgba_color) {
    int32_t idx = find_palette_index(id);
    if (idx < 0) return -1;
    ec_palette_t *p = &g_palettes[idx];
    if (p->color_count >= EC_MAX_PALETTE_COLORS) return -1;
    p->colors[p->color_count] = rgba_color;
    return p->color_count++;
}

EC_API int32_t ec_palette_remove_color(int32_t id, int32_t color_index) {
    int32_t idx = find_palette_index(id);
    if (idx < 0) return 0;
    ec_palette_t *p = &g_palettes[idx];
    if (color_index < 0 || color_index >= p->color_count) return 0;
    for (int32_t i = color_index; i + 1 < p->color_count; i++) {
        p->colors[i] = p->colors[i + 1];
    }
    p->color_count--;
    return 1;
}

EC_API int32_t ec_palette_get_info(int32_t index, ec_palette_info_t *out) {
    if (!out || index < 0 || index >= g_palette_count) return 0;
    out->id = g_palettes[index].id;
    out->color_count = g_palettes[index].color_count;
    memcpy(out->name, g_palettes[index].name, sizeof(out->name));
    return 1;
}

EC_API int32_t ec_palette_get_colors(int32_t id, uint32_t *out_colors, int32_t max_count) {
    int32_t idx = find_palette_index(id);
    if (idx < 0 || !out_colors || max_count <= 0) return 0;
    int32_t n = g_palettes[idx].color_count;
    if (n > max_count) n = max_count;
    memcpy(out_colors, g_palettes[idx].colors, (size_t)n * sizeof(uint32_t));
    return n;
}

/* ── In-Memory Custom Brush Preset Catalog ── */

#define EC_MAX_PRESETS 256

typedef struct {
    int32_t id;
    char name[64];
    char category[64];
    char *json;
} ec_preset_slot_t;

static ec_preset_slot_t g_presets[EC_MAX_PRESETS];
static int32_t g_preset_count = 0;
static int32_t g_next_preset_id = 1;

static char *dup_cstr(const char *s) {
    if (!s) s = "{}";
    size_t n = strlen(s) + 1;
    char *out = (char *)malloc(n);
    if (out) memcpy(out, s, n);
    return out;
}

EC_API void ec_brush_preset_clear_all(void) {
    for (int32_t i = 0; i < g_preset_count; i++) free(g_presets[i].json);
    g_preset_count = 0;
    g_next_preset_id = 1;
}

EC_API int32_t ec_brush_preset_count(void) {
    return g_preset_count;
}

EC_API int32_t ec_brush_preset_save(const char *name, const char *category, const char *preset_json) {
    if (!preset_json || g_preset_count >= EC_MAX_PRESETS) return -1;
    char *copy = dup_cstr(preset_json);
    if (!copy) return -1;
    ec_preset_slot_t *s = &g_presets[g_preset_count++];
    memset(s, 0, sizeof(*s));
    s->id = g_next_preset_id++;
    strncpy(s->name, (name && name[0]) ? name : "Custom Brush", sizeof(s->name) - 1);
    strncpy(s->category, (category && category[0]) ? category : "Custom", sizeof(s->category) - 1);
    s->json = copy;
    return s->id;
}

EC_API int32_t ec_brush_preset_get(int32_t index, ec_brush_preset_entry_t *out) {
    if (!out || index < 0 || index >= g_preset_count) return 0;
    out->id = g_presets[index].id;
    memcpy(out->name, g_presets[index].name, sizeof(out->name));
    memcpy(out->category, g_presets[index].category, sizeof(out->category));
    out->json = g_presets[index].json;
    return 1;
}

EC_API int32_t ec_brush_preset_find(int32_t id, ec_brush_preset_entry_t *out) {
    if (!out) return 0;
    for (int32_t i = 0; i < g_preset_count; i++) {
        if (g_presets[i].id == id) return ec_brush_preset_get(i, out);
    }
    return 0;
}

EC_API int32_t ec_brush_preset_remove(int32_t id) {
    for (int32_t i = 0; i < g_preset_count; i++) {
        if (g_presets[i].id != id) continue;
        free(g_presets[i].json);
        for (int32_t j = i; j + 1 < g_preset_count; j++) g_presets[j] = g_presets[j + 1];
        g_preset_count--;
        return 1;
    }
    return 0;
}

/* ── Vector Guide Booleans & Selection Conversion ── */

EC_API int32_t ec_guide_boolean(
    ec_bool_op_t op,
    const float *subj_xy, int32_t subj_count,
    const float *clip_xy, int32_t clip_count,
    float *out_xy, int32_t max_out_points
) {
    if (!subj_xy || !clip_xy || !out_xy || subj_count < 3 || clip_count < 3 || max_out_points < 3) {
        return 0;
    }
    enum { SCALE = 256, MAX_PTS = 256 };
    int32_t s_i[MAX_PTS * 2], c_i[MAX_PTS * 2], o_i[MAX_PTS * 2];
    int32_t sn = subj_count > MAX_PTS ? MAX_PTS : subj_count;
    int32_t cn = clip_count > MAX_PTS ? MAX_PTS : clip_count;
    int32_t mn = max_out_points > MAX_PTS ? MAX_PTS : max_out_points;
    for (int32_t i = 0; i < sn * 2; i++) s_i[i] = (int32_t)(subj_xy[i] * SCALE);
    for (int32_t i = 0; i < cn * 2; i++) c_i[i] = (int32_t)(clip_xy[i] * SCALE);
    int32_t count = w_polygon_clip((int32_t)op, s_i, sn, c_i, cn, o_i, mn);
    for (int32_t i = 0; i < count * 2; i++) out_xy[i] = (float)o_i[i] / (float)SCALE;
    return count;
}

EC_API int32_t ec_guide_boolean_multi(
    ec_bool_op_t op,
    const float *subj_xy, int32_t subj_count,
    const float *clip_xy, int32_t clip_count,
    ec_guide_polyline_list_t *out
) {
    if (out) *out = (ec_guide_polyline_list_t){0};
    if (!subj_xy || !clip_xy || !out || subj_count < 3 || clip_count < 3) return 0;
    enum { SCALE = 256, MAX_PTS = 256, MAX_OUT_PTS = 512, MAX_CONTOURS = 32 };
    int32_t s_i[MAX_PTS * 2], c_i[MAX_PTS * 2], o_i[MAX_OUT_PTS * 2], counts[MAX_CONTOURS];
    int32_t sn = subj_count > MAX_PTS ? MAX_PTS : subj_count;
    int32_t cn = clip_count > MAX_PTS ? MAX_PTS : clip_count;
    for (int32_t i = 0; i < sn * 2; i++) s_i[i] = (int32_t)(subj_xy[i] * SCALE);
    for (int32_t i = 0; i < cn * 2; i++) c_i[i] = (int32_t)(clip_xy[i] * SCALE);
    int32_t n_contours = w_polygon_clip_multi(
        (int32_t)op, s_i, sn, c_i, cn, o_i, MAX_OUT_PTS, counts, MAX_CONTOURS
    );
    if (n_contours <= 0) return 0;
    ec_guide_polyline_t *lines = (ec_guide_polyline_t *)calloc((size_t)n_contours, sizeof(ec_guide_polyline_t));
    if (!lines) return 0;
    int32_t off = 0;
    for (int32_t c = 0; c < n_contours; c++) {
        int32_t k = counts[c];
        ec_stroke_pt_t *pts = (ec_stroke_pt_t *)malloc((size_t)k * sizeof(ec_stroke_pt_t));
        if (!pts) {
            out->lines = lines;
            out->count = c;
            ec_guide_free_polylines(out);
            return 0;
        }
        for (int32_t i = 0; i < k; i++) {
            pts[i].x = (float)o_i[(off + i) * 2] / (float)SCALE;
            pts[i].y = (float)o_i[(off + i) * 2 + 1] / (float)SCALE;
            pts[i].pressure = 1.0f;
        }
        lines[c].points = pts;
        lines[c].count = k;
        off += k;
    }
    out->lines = lines;
    out->count = n_contours;
    return n_contours;
}

EC_API int32_t ec_guide_poly_to_selection(const float *xy, int32_t point_count, int32_t op_mode) {
    if (!xy || point_count < 3) return 0;
    int32_t *pts = (int32_t *)malloc((size_t)point_count * 2u * sizeof(int32_t));
    if (!pts) return 0;
    for (int32_t i = 0; i < point_count * 2; i++) {
        pts[i] = (int32_t)(xy[i] + (xy[i] >= 0.0f ? 0.5f : -0.5f));
    }
    ec_select_lasso(pts, point_count, op_mode);
    free(pts);
    return 1;
}
