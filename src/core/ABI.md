# Esenho Wagnostic Core ABI

Platform-agnostic, zero-Java, zero-JNI C11 core inspired by [wagnostic](https://github.com/jardimdanificado/wagnostic).

Header: [esenho_core.h](../include/esenho_core.h)
Library: `bin/core/libesenho_wagnostic.so` (**4.8 MB**, **180 `ec_*` exports**, **0 JNI symbols**)
Runtime deps: `libpng16.so.16`, `libz.so.1`, `libm.so.6`, `libc.so.6`.

---

## Conventions & Pixel Formats

- **Deterministic math**: compiled with `-fno-math-errno -ffp-contract=off` (`src/quadro.c` at `-O2`, rest at `-O3`).
- **Default framebuffer pixel format (`ec_state_t`)**: straight RGBA little-endian `uint32_t`:
  - `R = p & 0xFF` (`r_bits=8, r_shift=0`)
  - `G = (p >> 8) & 0xFF` (`g_bits=8, g_shift=8`)
  - `B = (p >> 16) & 0xFF` (`b_bits=8, b_shift=16`)
  - `A = (p >> 24) & 0xFF` (`a_bits=8, a_shift=24`)
- **ARGB functions**: functions explicitly named `*_argb` take `A<<24 | R<<16 | G<<8 | B`.
- **JS brush colors**: JS callbacks receive/pass ARGB (`0xAARRGGBB`); host swaps R/B at the boundary.
- **Clip mask (`ec_select_*` / `clipMask`)**: binary `0` (clipped) or `1` (unclipped).
- **Visibility**: only `EC_API` symbols (`ec_*`) are exported (`-fvisibility=hidden`).

### Constants
| Name | Value |
| --- | ---: |
| `EC_MAX_CURVE_POINTS` | `32` |
| `EC_MAX_CURVE_BINDINGS` | `64` |
| `EC_MAX_DIRTY_RECTS` | `32` |
| `EC_MAX_UNDO_DEPTH` | `24` |
| `EC_MAX_CHOICE_OPTIONS` | `32` |
| `EC_MAX_PALETTE_COLORS` | `256` |

---

## Modules (`src/core/`)

| File | Responsibility |
| --- | --- |
| `esenho_core.c` | Engine lifecycle, layers, undo/redo, 106 brushes, 97 filters, selection, affine shapes, SVG, GIF, guide replay |
| `esenho_curves.c` | Exact port of `BrushResponseCurve`, `BrushCurveInputs`, `BrushParameterScope`, `BrushPresetAliases`, `BrushCurveRuntime` |
| `esenho_transform.c` | Exact software inverse-homography (`double`) for `NEAREST`, premultiplied `BILINEAR`, and 2-triangle `DISTORT` |
| `esenho_guides.c` | Exact Kotlin `XorWowRandom` + 17 non-JS `BrushFillPattern` generators + `ec_guide_apply_fill_polylines` |
| `esenho_guide_js.c` | `VectorGuideJsPattern.kt`-compatible QuickJS fill evaluator (timeout + `12000` pt cap + `auto_clip`) |
| `esenho_collections.c` | Pixel clipboard, layer groups, color palettes, custom preset catalog, polygon booleans (`quadro_boolean.h`) |
| `esenho_text.c` | TrueType glyph contour extraction via vendored `vendor/stb_truetype.h` v1.28 (explicit `.ttf` input) |
| `esenho_presets.c` | `BrushPresetModels.kt` JSON loader via QuickJS `JS_ParseJSON` |
| `esenho_io.c` | Lossless PNG read/write (`libpng16` + `stbi_write_png`) and `.esenho` format 9 ZIP (`zlib`) |
| `esenho_js_bridge.c` | Zero-JNI QuickJS procedural brush host (generated from `android/app/src/main/cpp/esenho_js_brush.c`) |

---

## State View

```c
typedef struct { int32_t x, y, w, h; } ec_rect_t;

typedef struct {
    uint32_t width, height;
    uint32_t r_bits, r_shift, g_bits, g_shift, b_bits, b_shift, a_bits, a_shift;
    uint32_t *pixels;                        /* core-owned composite framebuffer */
    uint32_t dirty_count;
    ec_rect_t dirty_rects[EC_MAX_DIRTY_RECTS];
    int32_t active_layer, surface, symmetry, stroke_replay;
    int32_t can_undo, can_redo;
    uint64_t ticks_ms;
    char brush_id[64];
} ec_state_t;
```

---

## Function Reference (180 `ec_*` exports)

### 1. Engine Lifecycle & State
- `void ec_init(int32_t width, int32_t height)` — initializes canvas and resets layers cleanly (`ec_reset_layers_clean`).
- `void ec_resize(int32_t width, int32_t height)`
- `void ec_get_state(ec_state_t *out)`
- `int32_t ec_get_width(void)` / `int32_t ec_get_height(void)`
- `uint32_t *ec_render(void)` — composites and returns RGBA framebuffer pointer.
- `void ec_force_composite(void)`
- `void ec_set_surface(int32_t surface)` / `int32_t ec_get_surface(void)`
- `void ec_canvas_flip_h(void)` / `void ec_canvas_flip_v(void)`
- `uint32_t ec_pick_color(int32_t x, int32_t y, int32_t sample_composite)`

### 2. Layers
- `int32_t ec_layer_add(void)`
- `void ec_layer_select(int32_t idx)` / `int32_t ec_layer_get_active(void)`
- `void ec_layer_clear(int32_t idx)` / `void ec_layer_delete(int32_t idx)`
- `int32_t ec_layer_duplicate(int32_t idx)` / `int32_t ec_layer_merge_down(int32_t idx)`
- `void ec_layer_set_opacity(int32_t idx, uint32_t opacity)` / `uint8_t ec_layer_get_opacity(int32_t idx)`
- `void ec_layer_set_visible(int32_t idx, int32_t visible)` / `uint8_t ec_layer_get_visible(int32_t idx)`
- `void ec_layer_set_blend_mode(int32_t idx, int32_t mode)` / `int32_t ec_layer_get_blend_mode(int32_t idx)`
- `void ec_layer_set_alpha_lock(int32_t idx, int32_t locked)` / `int32_t ec_layer_get_alpha_lock(int32_t idx)`
- `void ec_layer_set_clipping(int32_t idx, int32_t clipping)` / `int32_t ec_layer_get_clipping(int32_t idx)`
- `void ec_layer_flip_h(int32_t idx)` / `void ec_layer_flip_v(int32_t idx)`
- `void ec_layer_adjust_hsv(int32_t idx, int32_t d_hue, int32_t d_sat, int32_t d_val)`
- `int32_t ec_layer_move_up(int32_t idx)` / `int32_t ec_layer_move_down(int32_t idx)`
- `int32_t ec_layer_resize(int32_t idx, int32_t w, int32_t h, int32_t resample)`
- `int32_t ec_layer_get_order_count(void)` / `int32_t ec_layer_get_order(int32_t pos)`
- `uint32_t *ec_layer_get_pixels(int32_t idx)` / `int32_t ec_layer_get_width(int32_t idx)` / `int32_t ec_layer_get_height(int32_t idx)`

### 3. Undo / Redo
- `uint64_t ec_push_undo(void)`
- `uint64_t ec_undo(void)` / `uint64_t ec_redo(void)`
- `int32_t ec_can_undo(void)` / `int32_t ec_can_redo(void)`

### 4. Brushes, Shapes & Strokes (106 native/studio brushes)
- `int32_t ec_brush_count(void)` / `const char *ec_brush_id(int32_t idx)` / `const char *ec_brush_info(int32_t idx)`
- `int32_t ec_brush_select(const char *brush_id)` / `void ec_brush_reset(void)`
- `void ec_brush_set_size(float size)` / `void ec_brush_set_type(int32_t type)` / `void ec_brush_set_shape(int32_t shape)`
- `void ec_brush_set_param(int32_t param_id, int32_t val)` / `void ec_brush_set_plugin_param(int32_t param_idx, int32_t val)`
- `void ec_brush_set_pressure_map(int32_t min_pct, int32_t max_pct, int32_t curve, float gamma)`
- `void ec_brush_set_procedural_spacing(float spacing)` / `void ec_brush_set_procedural_opacity(float opacity)`
- `void ec_brush_set_symmetry(int32_t mode)` (`0`=off, `1`=V, `2`=H, `3`=both, `4`=radial 8-way)
- `int32_t ec_select_shape(const char *shape_name)` / `int32_t ec_select_texture(const char *tex_name)`
- `void ec_set_stroke_replay(int32_t enabled)`
- `void ec_stroke_ext(int32_t state, float x0, float y0, float x1, float y1, uint32_t color, int32_t eraser, int32_t pressure_milli, int32_t tilt_x, int32_t tilt_y, float explicit_dt)` — `state`: `0`=begin, `1`=move, `2`=end. Pass `explicit_dt >= 0` for deterministic replay.
- `void ec_stroke_ext_curved(ec_curve_runtime_t *rt, int32_t state, float x0, float y0, float x1, float y1, uint32_t argb_color, uint32_t quadro_color, int32_t eraser, int32_t pressure_milli, int32_t tilt_x, int32_t tilt_y, double seconds, float explicit_dt)`
- `void ec_draw_affine_shape(float x0, float y0, float x1, float y1, const float matrix6[6], int32_t is_ellipse, int32_t erase, uint32_t color)` — `matrix6` is column-pair affine `[m0, m1, m2, m3, m4, m5]` (`dx = m0*x + m2*y + m4`, `dy = m1*x + m3*y + m5`).
- `int32_t ec_guide_stroke(uint32_t *out_pixels, int32_t w, int32_t h, uint32_t color, uint32_t seed, int32_t surface, const char *brush_id, const float *points_xypm, int32_t point_float_count, const int32_t *changes_ipv, int32_t change_int_count, int32_t apply_x, int32_t apply_y, int32_t clip, int32_t replace, const uint32_t *clip_pixels, int32_t eraser, int32_t brush_type)`

### 5. Filters (97 native filters)
- `int32_t ec_filter_count(void)`
- `const char *ec_filter_id(int32_t idx)` / `const char *ec_filter_info(int32_t idx)`
- `int32_t ec_apply_filter(const char *filter_id, int32_t p1, int32_t p2)`

### 6. Parameter Scope & Preset Aliases
- `int32_t ec_param_scope_is_common(int32_t id)`
- `void ec_param_scope_owner(const char *brush_id, int32_t id, char *out, size_t cap)`
- `int32_t ec_param_scope_matches(const char *stored_owner, const char *stored_name, const char *brush_id, int32_t id, const char *current_name)`
- `const char *ec_preset_canonical_id(const char *id)`
- `int32_t ec_preset_is_alias(const char *id)`
- `void ec_preset_canonical_tool_id(const char *id, char *out, size_t cap)`

### 7. Response Curves & Runtime
Enums: `ec_curve_interp_t` (`LINEAR`, `SMOOTH`, `STEPS`), `ec_curve_input_t` (21 inputs), `ec_target_kind_t` (`SLIDER`, `SWITCH`, `CHOICE`).
Structs: `ec_curve_t`, `ec_curve_inputs_t`, `ec_curve_target_t`, `ec_curve_binding_t`, `ec_curve_slot_t`, `ec_curve_runtime_t`.
- `int32_t ec_curve_init(ec_curve_t *out, const float *xs, const float *ys, int32_t count, ec_curve_interp_t interpolation)`
- `float ec_curve_value_at(const ec_curve_t *curve, float input)`
- `float ec_curve_map_output(float output, float low, float high, float min_val, float max_val, int32_t discrete)`
- `int32_t ec_curve_input_from_name(const char *name, ec_curve_input_t *out)`
- `ec_curve_interp_t ec_curve_interp_from_name(const char *name)`
- `void ec_curve_inputs_init(ec_curve_inputs_t *in)`
- `void ec_curve_inputs_set_canvas_color(ec_curve_inputs_t *in, float w, float h, uint32_t argb)`
- `void ec_curve_inputs_set_guide(ec_curve_inputs_t *in, float progress, float line_index_norm, float total_length, float curvature, float bounds_x, float bounds_y)`
- `void ec_curve_inputs_clear_guide(ec_curve_inputs_t *in)`
- `void ec_curve_inputs_begin/event(ec_curve_inputs_t *in, float x, float y, float pressure, float tilt_x, float tilt_y, double seconds)`
- `void ec_curve_inputs_dab(ec_curve_inputs_t *in, float x, float y)`
- `float ec_curve_inputs_value(const ec_curve_inputs_t *in, ec_curve_input_t input, float scale, int32_t repeat, int32_t salt)`
- `float ec_curve_binding_evaluate(const ec_curve_binding_t *binding, const ec_curve_inputs_t *inputs, float base_value)`
- `void ec_curve_runtime_init/clear_bindings/end(ec_curve_runtime_t *rt)`
- `int32_t ec_curve_runtime_add_binding(ec_curve_runtime_t *rt, const ec_curve_binding_t *binding)`
- `void ec_curve_runtime_begin(ec_curve_runtime_t *rt, float x, float y, float pressure, int32_t tilt_x, int32_t tilt_y, double seconds, uint32_t argb_color, int32_t is_preset_classic, const char *active_brush_id)`
- `void ec_curve_runtime_event(ec_curve_runtime_t *rt, float x, float y, float pressure, int32_t tilt_x, int32_t tilt_y, double seconds, uint32_t argb_color)`
- `void ec_curve_runtime_apply_at(ec_curve_runtime_t *rt, float x, float y, uint32_t argb_color)`

### 8. Software Transform Engine
Enums: `ec_transform_interp_t` (`NEAREST`, `BILINEAR`), `ec_transform_mode_t` (`PROJECTIVE`, `DISTORT`).
Struct: `ec_mat3_t { float v[9]; }` (row-major).
- `int32_t ec_mat3_poly_to_poly(const float *src_xy, const float *dst_xy, int32_t point_count, ec_mat3_t *out)`
- `int32_t ec_mat3_invert(const ec_mat3_t *m, ec_mat3_t *out)`
- `uint32_t ec_interpolate_premultiplied_argb(uint32_t p00, uint32_t p10, uint32_t p01, uint32_t p11, float w00, float w10, float w01, float w11)`
- `int32_t ec_transform_warp_argb(const uint32_t *src_pixels, int32_t src_w, int32_t src_h, const float dst_pts[8], ec_transform_mode_t mode, ec_transform_interp_t interp, uint32_t *dst_pixels, int32_t dst_w, int32_t dst_h)`
- `int32_t ec_transform_warp_rgba(...)` — identical contract on straight RGBA pixels.

### 9. Water Physics & Selection
- `void ec_dry_all_water(void)` / `void ec_step_water_diffusion(int32_t steps)`
- `void ec_select_rect(int32_t x, int32_t y, int32_t w, int32_t h, int32_t op_mode)`
- `void ec_select_ellipse(int32_t cx, int32_t cy, int32_t rx, int32_t ry, int32_t op_mode)` — takes center + radii.
- `void ec_select_lasso(const int32_t *points_xy, int32_t point_count, int32_t op_mode)`
- `void ec_select_all(int32_t op_mode)` / `void ec_select_clear(void)` / `void ec_select_invert(void)`
- `void ec_select_feather(int32_t radius)`
- `int32_t ec_select_wand(int32_t layer_idx, int32_t seed_x, int32_t seed_y, int32_t tolerance, int32_t contiguous, int32_t op_mode)`
- `int32_t ec_select_get_info(int32_t out_words[6])` — `[active, x, y, w, h, has_mask]`.
- `int32_t ec_select_get_mask(uint8_t *out_mask, uint32_t max_bytes)`
- `void ec_select_apply_mask(const uint8_t *mask, int32_t x, int32_t y, int32_t w, int32_t h, int32_t op_mode)`
- `void ec_clear_selected_pixels(void)` / `int32_t ec_fill_selection(uint32_t rgba_color)`

### 10. QuickJS Procedural Brushes
Limits struct (`ec_js_brush_limits_t`): `memory_limit_bytes` (16 MiB), `max_stack_bytes` (384 KiB), `open_timeout_ms` (150), `segment_timeout_ms` (50), `param_timeout_ms` (15), `pixel_budget` (2M), `min_spacing` (0.02), `max_spacing` (1.0), `min_step_px` (1.5), `max_source_bytes` (262144).

C API:
- `void ec_js_brush_set_limits(const ec_js_brush_limits_t *limits)`
- `void ec_js_brush_get_limits(ec_js_brush_limits_t *out)`
- `void ec_js_brush_reset_limits(void)`
- `const char *ec_js_brush_begin(const char *source, const char *params_json, float spacing)`
- `void ec_js_brush_set_param(const char *name, int32_t value)`
- `const char *ec_js_brush_segment(int32_t phase, float x, float y, float pressure, int32_t tilt_x, int32_t tilt_y, uint32_t color, int32_t erase, float explicit_dt)`
- `void ec_js_brush_cancel(void)`
- `const char *ec_js_brush_preview(const char *source, const char *params_json, uint32_t *out_argb_200x140, int32_t out_len)`
- `int32_t ec_guide_stroke_js(...)` — private QuickJS VM guide replay (buffers up to `2048x2048`).

JS brush callbacks:
- `strokeBegin(s, x, y, radius, pressure, angle, speed, color, eraser)` (optional)
- `renderDab(s, x, y, radius, pressure, angle, speed, color, eraser)` (required unless `renderSegment` is provided)
- `renderSegment(s, prevX, prevY, x, y, radius, pressure, angle, speed, color, eraser)` (optional; owns spacing & symmetry)
- `strokeEnd(s, x, y, radius, pressure, angle, speed, color, eraser)` (optional)

JS `surface` (`s`) API:
- **Drawing**: `setPixel`, `blendPixel`, `fillCircle(x,y,r,col[,a,mode,cov,pig])`, `strokeLine(x0,y0,x1,y1,w,col[,a,mode,cov,pig])`, `blendDab(x,y,col[,a,mode,cov,pig])`, `applyDabBlend`, `pigmentMix`, `mixCoverage`
- **Sampling**: `getPixel`, `tip`, `dualTip`, `texture`, `water`, `heightMap`, `contact`, `random`, `clipMask(x,y)`
- **Coverage planes**: `coverageTag`, `coverageOriginal`, `coverageMask`, `coverageSubpixel`, `coverageGeneration`
- **Batch `TypedArray`**: `readRect(x,y,w,h[,dst,plane])`, `writeRect(x,y,w,h,src[,plane,mode,cov,pig])`, `readMapRect(x,y,w,h[,dst,plane])` (`plane`: `"water"`, `"height"`, `"mask"`, read-only `"clip"`), `writeMapRect`
- **Scratch & realism**: `snapshotToScratch`, `readScratch`, `writeScratch`, `realismNoise`, `realismPressure`, `realismCoverage`, `setMaterialState`, `s.config` (49 fields), `s.realism` (20 ints), `s.materialState`
- **State / outputs**: `previousX`, `previousY`, `clipX`, `clipY`, `clipWidth`, `clipHeight`, `hasClipMask`, `randomState`, `setRandomState(u32)`, `trajectoryDeg`, `setTrajectoryDeg(deg)`, `budgetRemaining`, `minStepPx`, `minSpacing`, `maxSpacing`, `params`.

### 11. Vector Guides, Booleans & JS Patterns
- `void ec_xorwow_init(ec_xorwow_t *rng, int32_t seed)` / `uint32_t ec_xorwow_next_u32(ec_xorwow_t *rng)` / `float ec_xorwow_next_float(ec_xorwow_t *rng)`
- `int32_t ec_guide_generate_fill(const ec_guide_poly_t *polys, int32_t poly_count, const ec_guide_fill_config_t *cfg, ec_guide_polyline_list_t *out)` — 17 `ec_fill_pattern_t` modes.
- `int32_t ec_guide_generate_fill_js(const ec_guide_poly_t *polys, int32_t poly_count, const char *js_code, const ec_guide_fill_config_t *cfg, int32_t auto_clip, int32_t timeout_ms, ec_guide_polyline_list_t *out, char *err_buf, size_t err_cap)`
- `void ec_guide_free_polylines(ec_guide_polyline_list_t *list)`
- `int32_t ec_guide_apply_fill_polylines(const ec_guide_polyline_list_t *list, int32_t w, int32_t h, uint32_t color, uint32_t seed, int32_t surface, const char *brush_id, float size_px, int32_t hardness, int32_t opacity, int32_t flow, int32_t spacing)`
- `int32_t ec_guide_boolean(ec_bool_op_t op, const float *subj_xy, int32_t subj_count, const float *clip_xy, int32_t clip_count, float *out_xy, int32_t max_out_points)` — `EC_BOOL_UNION/INTERSECT/DIFFERENCE/XOR` (via `quadro_boolean.h`).
- `int32_t ec_guide_poly_to_selection(const float *xy, int32_t point_count, int32_t op_mode)`

### 12. Vector Text Outlines (`stb_truetype.h`)
Caller supplies `.ttf` explicitly (no OS font scanning):
- `int32_t ec_guide_text_has_backend(void)` — returns `1` when compiled with `src/core/vendor/stb_truetype.h`.
- `int32_t ec_guide_text_load_font(const char *ttf_path)`
- `int32_t ec_guide_text_load_font_mem(const uint8_t *ttf_data, size_t size)`
- `void ec_guide_text_unload_font(void)`
- `int32_t ec_guide_text_to_polylines(const char *utf8_text, float x, float y, float size_px, float flatness, ec_guide_polyline_list_t *out, char *err_buf, size_t err_cap)`

### 13. Clipboard, Groups, Palettes & Custom Presets
- **Clipboard**: `ec_clipboard_copy/cut(layer_idx, use_selection)`, `ec_clipboard_paste(dst_layer_idx, x, y)`, `ec_clipboard_clear()`, `ec_clipboard_has_data()`, `ec_clipboard_info(&w, &h, &ox, &oy)`.
- **Groups** (`ec_group_info_t`): `ec_group_count`, `ec_group_create(name, parent_id)`, `ec_group_set(id, name_opt, parent_id_opt, visible_opt, opacity_opt, expanded_opt)`, `ec_group_remove`, `ec_group_move`, `ec_group_assign_layer`, `ec_group_get_layer_group`, `ec_group_get_info`, `ec_group_clear_all`.
- **Palettes** (`ec_palette_info_t`): `ec_palette_count`, `ec_palette_create`, `ec_palette_select`, `ec_palette_get_active`, `ec_palette_remove`, `ec_palette_add_color`, `ec_palette_remove_color`, `ec_palette_get_info`, `ec_palette_get_colors`, `ec_palette_clear_all`.
- **Custom Brush Presets** (`ec_brush_preset_entry_t`): `ec_brush_preset_count`, `ec_brush_preset_save(name, category, preset_json)`, `ec_brush_preset_get`, `ec_brush_preset_find`, `ec_brush_preset_remove`, `ec_brush_preset_clear_all`.

### 14. I/O, Presets JSON, SVG & GIF
- `int32_t ec_brush_apply_preset_json(const char *json_utf8, size_t json_len, ec_curve_runtime_t *rt_opt, uint32_t *out_rgba_color_opt, int32_t *out_has_color_opt)`
- `int32_t ec_save_png_rgba(const char *path, const uint32_t *rgba_pixels, int32_t w, int32_t h)`
- `int32_t ec_load_png_rgba(const char *path, uint32_t **out_pixels, int32_t *out_w, int32_t *out_h)`
- `int32_t ec_save_active_layer_png(const char *path)` / `int32_t ec_save_composite_png(const char *path)`
- `int32_t ec_save_project_esenho(const char *path, const char *layer_names_json)` / `int32_t ec_load_project_esenho(const char *path)`
- `int32_t ec_export_gif_layers(const char *path, const int32_t *layer_ids, int32_t count, int32_t delay_ms, int32_t loop_count)`
- `int32_t ec_render_svg_to_rgba(const char *svg_utf8, size_t svg_len, uint32_t *out_rgba, int32_t w, int32_t h, float scale)`

---

## Minimal C Example

```c
#include "esenho_core.h"

int main(void) {
    ec_init(512, 512);
    ec_brush_select("bristle_oil");
    ec_brush_set_size(24.0f);
    ec_brush_set_symmetry(4);

    uint32_t color = 0xFFFF7043u; /* A<<24 | B<<16 | G<<8 | R */
    ec_stroke_ext(0, 120, 256, 120, 256, color, 0, 800, 0, 0, 0.016f);
    ec_stroke_ext(1, 120, 256, 390, 256, color, 0, 900, 0, 0, 0.016f);
    ec_stroke_ext(2, 390, 256, 390, 256, color, 0, 700, 0, 0, 0.016f);

    ec_apply_filter("bloom", 40, 20);
    ec_save_composite_png("out.png");
    return 0;
}
```

```bash
gcc -O2 -Isrc/include app.c -Lbin/core -Wl,-rpath,'$ORIGIN/bin/core' -lesenho_wagnostic -lm -o app
```

---

## Build

```bash
# Native shared library (zero Java)
cmake -S src/core -B bin/core -DCMAKE_BUILD_TYPE=Release
cmake --build bin/core -j$(nproc)

# WebAssembly branch (requires wasi-sdk or Emscripten)
cmake -S src/core -B bin/wasm -DESENHO_WASM=ON -DCMAKE_TOOLCHAIN_FILE=$WASI_SDK/share/cmake/wasi-sdk.cmake
cmake --build bin/wasm -j$(nproc)
```

---

## Known Boundaries & Rollback Safety
- **Out of core scope**: animation timeline/cels/onion-skin (only `ec_export_gif_layers` is exposed), WebM (`MediaCodec`), OS/UI panels & gestures, Skia anti-aliased `drawPath`, and `.esbrush` bundle loader.
- **Scripting host**: removed from `src/core/` in commit `62ded18` (only QuickJS procedural brushes and JS guide patterns remain).
- **Boolean edge cases**: `ec_guide_boolean` wraps `quadro_boolean.h` (fixed-point 256×, max 256 vertices); degenerate curves can differ from Skia `path.op`.
- **Android/Desktop hosts** are untouched until explicitly switched to `libesenho_wagnostic.so`.
