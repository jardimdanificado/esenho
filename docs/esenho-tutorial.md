# Esenho tutorial

This tutorial documents **everything** available in **Esenho** for automation, plugin authoring, and built-in assets across Android and Desktop (including headless CLI):

1. Full **JS scripting API** (`esenho.*`, **189 commands**).
2. Vector guide **fill and hatch patterns** in **JS** (`CUSTOM_JS`) and **WASM** (`CUSTOM_WASM`).
3. Using and writing **JS procedural brushes** (`esenho_js_brush.c`).
4. Using and writing **WASM brushes** (`w_brush_render_dab` and `contextVersion: 2` `w_brush_render_segment`).
5. Using **built-in filters**, writing **custom JS pixel filters**, and writing **WASM filters** (`w_filter_apply`).
6. Complete reference of **all built-in contents**: **106 brushes**, **97 filters**, **79 curated presets**, **21 tip shapes**, **24 grain textures**, **19 fill patterns**, **5 JS pattern presets**, **3 JS brush presets**, **10 drawing surfaces**, **5 color palettes**, **9 response curves**, **20 realism parameters**, **6 guide behavior presets**, and **parametric brush parameter IDs**.

> **Transparency note on JS filters:** Esenho does **not** currently expose a dedicated JS filter-plugin runtime (unlike `jsBrush` and `CUSTOM_JS`). Native filter plugins are written in C and/or compiled to **WASM** (`wasmFilter`). In pure JS, you build custom filters either by chaining the 97 built-in filters via `esenho.filters.apply(...)` or by reading/writing pixel tiles via `esenho.pixels.readRect` / `writeRect`. Both approaches are covered in Section 9.

> **Language note on built-in catalog labels:** Some built-in titles, palette names, parameter labels, and preset names in the codebase retain their original Portuguese strings. They are preserved verbatim in the tables below so they match what the runtime returns.

Related docs and headers:

- [docs/scripting.md](scripting.md)
- [docs/android-brushes.md](android-brushes.md)
- [docs/filtros.md](filtros.md)
- [src/include/quadro.h](../src/include/quadro.h), [src/include/quadro_brush_plugin.h](../src/include/quadro_brush_plugin.h), [src/include/quadro_brush_context.h](../src/include/quadro_brush_context.h), [src/include/quadro_pattern_plugin.h](../src/include/quadro_pattern_plugin.h), [src/include/esenho_surface.h](../src/include/esenho_surface.h)

---

## Table of Contents

- [1. Overview & Architecture](#1-overview--architecture)
- [2. Running JS Scripts (`esenho.*`)](#2-running-js-scripts-esenho)
- [3. Data Formats & Core Enums](#3-data-formats--core-enums)
- [4. Complete `esenho.*` Scripting Reference (189 Commands)](#4-complete-esenho-scripting-reference-189-commands)
- [5. End-to-End JS Scripting Recipe](#5-end-to-end-js-scripting-recipe)
- [6. Fill & Hatch Patterns (JS & WASM)](#6-fill--hatch-patterns-js--wasm)
- [7. JS Procedural Brushes (`esenho_js_brush.c`)](#7-js-procedural-brushes-esenho_js_brushc)
- [8. WASM Brushes (`wasm32` / `wasm3`)](#8-wasm-brushes-wasm32--wasm3)
- [9. Filters: Built-in, JS (via Pixels) & WASM](#9-filters-built-in-js-via-pixels--wasm)
- [10. Complete Built-in Content Catalogs](#10-complete-built-in-content-catalogs)
  - [10.1 Parametric Brush Parameter IDs](#101-parametric-brush-parameter-ids)
  - [10.2 Realism Parameters (20)](#102-realism-parameters-20)
  - [10.3 Curated Brush Presets (79)](#103-curated-brush-presets-79)
  - [10.4 Native / Studio / WASM Brushes (106)](#104-native--studio--wasm-brushes-106)
  - [10.5 Built-in Filters (97)](#105-built-in-filters-97)
  - [10.6 Fill / Hatch Patterns (19) & JS Pattern Presets (5)](#106-fill--hatch-patterns-19--js-pattern-presets-5)
  - [10.7 JS Brush Presets (3)](#107-js-brush-presets-3)
  - [10.8 Tip Shapes (21) & Grain Textures (24)](#108-tip-shapes-21--grain-textures-24)
  - [10.9 Drawing Surfaces (10)](#109-drawing-surfaces-10)
  - [10.10 Built-in Color Palettes (5)](#1010-built-in-color-palettes-5)
  - [10.11 Built-in Response Curves (9) & Procedural Bindings](#1011-built-in-response-curves-9--procedural-bindings)
  - [10.12 Built-in Guide Behavior Presets (6)](#1012-built-in-guide-behavior-presets-6)
- [11. Building, Testing & Troubleshooting Checklist](#11-building-testing--troubleshooting-checklist)

---

## 1. Overview & Architecture

Esenho embeds two sandboxed runtimes in its native core (shared by Android and Desktop):

| Feature | Runtime | Implementation | Script API |
| --- | --- | --- | --- |
| Editor automation | QuickJS (via JNI JSON) | `EsenhoScriptEngine.kt` | `esenho.*` (189 commands) |
| Vector fill/hatch pattern (JS) | Isolated QuickJS VM | `VectorGuideJsPattern.kt` | `esenho.guides.evalJsPattern`, `CUSTOM_JS` |
| Vector fill/hatch pattern (WASM) | `wasm3` | `esenho_wasm_plugin.c` / `VectorGuideWasmPattern.kt` | `esenho.wasmPattern.*`, `esenho.guides.evalWasmPattern`, `CUSTOM_WASM` |
| Procedural brush (JS) | Direct C QuickJS VM | `esenho_js_brush.c` | `esenho.jsBrush.*` |
| Procedural brush (WASM) | `wasm3` | `esenho_wasm_plugin.c` / `WasmPlugin.kt` | `esenho.wasmBrush.*` |
| Layer filter (WASM) | `wasm3` | `esenho_wasm_plugin.c` | `esenho.wasmFilter.*` |
| Custom filter (JS) | QuickJS + `esenho.pixels` | `EsenhoScriptEngine.kt` | `esenho.pixels.readRect` / `writeRect` |

### Critical Byte-Order Rule (Colors)

Check this table before writing any pixel-manipulation code:

| Environment | `uint32_t` layout | Channel extraction |
| --- | --- | --- |
| Scripting `esenho.*` & JS brush `surface.*` | **ARGB** (`0xAARRGGBB`) | `A=(c>>>24)&255`, `R=(c>>>16)&255`, `G=(c>>>8)&255`, `B=c&255` |
| C/WASM framebuffers (`w_filter_apply`, `w_brush_render_*`) | **RGBA bytes / ABGR little-endian** (`0xAABBGGRR`) | `R=p&255`, `G=(p>>8)&255`, `B=(p>>16)&255`, `A=(p>>24)&255` |

In C/WASM, prefer `w_color_get_r/g/b/a(c)` and `w_color_pack(r, g, b, a)` from `quadro_brush_plugin.h`. In JS brushes, `esenho_js_brush.c` automatically calls `swap_rb` at the boundary, so all `surface.*` APIs consistently use `0xAARRGGBB`.

---

## 2. Running JS Scripts (`esenho.*`)

### Desktop (from source)

```sh
./desktop/run.sh --script my_script.js --width 800 --height 600
./desktop/run.sh --eval 'esenho.output(esenho.canvas.info())'
```

### Packaged Linux build (`make linux`)

```sh
./Esenho/bin/Esenho --script my_script.js --width 800 --height 600
./Esenho/bin/Esenho --eval 'esenho.output(esenho.commands().length)'
```

### CLI flags

| Flag | Description |
| --- | --- |
| `--script <file.js>` | Executes a UTF-8 JS file (mutually exclusive with `--eval`). |
| `--eval <code.js>` | Executes inline JS code (mutually exclusive with `--script`). |
| `--width <N>` | Initial canvas width in pixels (default `1080`). |
| `--height <N>` | Initial canvas height in pixels (default `1920`). |
| `--timeout <MS>` | Script timeout in milliseconds (CLI default `120000`). |

### Headless behavior & exit codes

- `Main.kt` sets `java.awt.headless=true` automatically for `--script` / `--eval` (no X11/DISPLAY required).
- `esenho.canvas.create(w, h, bg)` replaces the initial resolution immediately.
- `esenho.output(value)` serializes `value` as JSON and prints it to `stdout` when the script exits.
- JS and command errors throw real `Error` instances with stack traces, print to `stderr`, and exit with code `1` (invalid flags or missing files exit with code `2`).
- Standard `Promise` microtasks are drained before exit. Unhandled rejections are tracked (`JS_SetHostPromiseRejectionTracker`) and fail with `UnhandledPromiseRejection: ...` (exit code `1`).

### Kotlin host (Android & Desktop)

```kotlin
val result = EsenhoScriptEngine.execute(engine, source, timeoutMs = 30_000L)
if (!result.ok) {
    // result.error contains the error message / stack trace
} else {
    // result.outputJson contains the JSON passed to esenho.output(...)
}
```

### Scripting VM limits

- Memory limit: `64 MiB`
- Stack limit: `512 KiB`
- Default timeout: `30s` Kotlin UI host / `120s` CLI default (configurable via `--timeout MS`, cooperative host `shouldStop()` check)
- JNI envelope: JSON (`{"ok": true, "value": ...}` / `{"ok": false, "error": ...}`). Use `esenho.batch(...)` to bundle many commands into a single JNI crossing.

---

## 3. Data Formats & Core Enums

### Colors

Every color argument in `esenho.*` accepts:

- Hex string: `"#RRGGBB"` or `"#AARRGGBB"`
- 32-bit ARGB integer (signed or unsigned): `0xFFFF3366`, `-52378`
- Object: `{ r, g, b, a? }` (channels `0..255`, `a` defaults to `255`)

### Points

- Stroke (`brush.stroke`): `[x, y, pressure?, tiltX?, tiltY?]` or `{ x, y, pressure?, tiltX?, tiltY? }` (`pressure` defaults to `0.85`).
- Selection (`selection.lasso`, `selection.brushMask`): `[x, y]` or `{ x, y }` (integers).

### Core enums

| Field | Values |
| --- | --- |
| `tool` (`ToolMode`) | `BRUSH`, `ERASER`, `SMUDGE`, `BLEND`, `FILL`, `LASSO_FILL`, `EYEDROPPER`, `LINE`, `RECTANGLE`, `ELLIPSE`, `SELECT_RECT`, `SELECT_LASSO`, `SELECT_ELLIPSE`, `SELECT_BRUSH_MASK`, `SELECT_WAND`, `PAN`, `TRANSFORM`, `ERASE_RECTANGLE`, `ERASE_ELLIPSE` |
| `blendMode` (`LayerBlendMode`) | `NORMAL` (`0`), `MULTIPLY` (`1`), `SCREEN` (`2`), `OVERLAY` (`3`), `DODGE` (`4`), `ADD` (`5`) |
| `symmetry` (`SymmetryMode`) | `OFF` (`0`), `MIRROR_X` (`1`), `MIRROR_Y` (`2`), `QUAD` (`3`), `RADIAL` (`4`) |
| `op` (`SelectionOp`) | `REPLACE` (`0`), `ADD` (`1`), `SUB` (`2`), `INTERSECT` (`3`) |
| `transform.mode` | `SCALE`, `DISTORT`, `PERSPECTIVE`, `SKEW` |
| `transform.interpolation` | `NEAREST`, `BILINEAR` |
| `transform.handle` | `NONE`, `TOP_LEFT`, `TOP`, `TOP_RIGHT`, `RIGHT`, `BOTTOM_RIGHT`, `BOTTOM`, `BOTTOM_LEFT`, `LEFT`, `ROTATION`, `BODY` |
| `guide.mode` | `STROKE`, `BRUSH_FILL`, `SOLID_FILL`, `LENS_FILTER` |
| `guide.fill.pattern` | `PARALLEL`, `CROSSHATCH`, `TRIPLE_HATCH`, `DIAMOND_HATCH`, `CONTOUR_INSET`, `CONTOUR_OUTLINE`, `CONCENTRIC_CIRCLES`, `RADIAL_RAYS`, `BRICK_GRID`, `DOT_GRID`, `CROSS_STIPPLE`, `ORGANIC_WEAVE`, `STIPPLING`, `SCRIBBLE`, `ZIGZAG`, `WAVY_FLOW`, `SPIRAL`, `CUSTOM_JS`, `CUSTOM_WASM` |
| `guide.boolean.op` | `UNION`, `SUBTRACT`, `INTERSECT`, `EXCLUDE` |
| `node.type` | `CORNER`, `SMOOTH`, `SYMMETRIC`, `LINEAR` |
| `ruler.axis` | `HORIZONTAL`, `VERTICAL` |
| `export format` | `PNG` (default quality `100`), `JPEG`/`JPG` (`95`), `WEBP` (`95`) |

---

## 4. Complete `esenho.*` Scripting Reference (189 Commands)

### Root / Meta (4 + `call`)

| Method | Description |
| --- | --- |
| `esenho.call(op, args?)` | Invoke any command by raw name (e.g. `"canvas.info"`). |
| `esenho.commands()` | Sorted array of all 189 command names. |
| `esenho.state()` | Snapshot: `canvas`, `brush`, `selection`, `transform`, `canUndo`, `canRedo`, and catalog counts. |
| `esenho.output(value)` | Set JSON value printed to `stdout` / `ScriptResult.outputJson`. |
| `esenho.batch(ops)` | Execute `["cmd", args]` or `{ cmd, args }` entries in one JNI crossing. |

### `esenho.canvas` (10)

| Method | Description |
| --- | --- |
| `info()` | `{ width, height, activeLayer, surface, surfaceName }` |
| `create(width, height, background?)` | Replace document (`background` defaults to white). |
| `resize(width, height, resample?)` | Resize canvas (`resample` defaults to `true`). |
| `cropToSelection()` | Crop canvas to active selection bounds. |
| `clear()` | Clear the canvas. |
| `flipH()` / `flipV()` | Flip canvas horizontally / vertically. |
| `pickColor(x, y)` | Sample composite color as `{ argb, hex, r, g, b, a }`. |
| `surface()` | Active surface index/name plus `surfaces` array. |
| `setSurface(surface)` | Select drawing surface by index or name (see Section 10.9). |

### `esenho.layers` (20)

| Method | Description |
| --- | --- |
| `list()` | All layers (`id`, `name`, `opacity`, `visible`, `blendMode`, `alphaLock`, `clipping`). |
| `active()` | Active layer metadata. |
| `add()` | Add layer and return its `id`. |
| `duplicate(id?)` | Duplicate layer (defaults to active). |
| `delete(id?)` | Delete layer. |
| `select(id)` | Set active layer. |
| `rename(id, name)` | Rename layer. |
| `clear()` | Clear active layer pixels. |
| `mergeDown(id?)` | Merge layer down. |
| `moveUp(id?)` / `moveDown(id?)` | Reorder layer in stack. |
| `setOpacity(id, opacity)` | Opacity `0..255` (undoable). |
| `setVisible(id, visible)` | Boolean visibility. |
| `setBlendMode(id, mode)` | `LayerBlendMode` name or id `0..5`. |
| `setAlphaLock(id, locked)` | Alpha lock toggle. |
| `setClipping(id, clipping)` | Clipping mask toggle. |
| `flipH(id?)` / `flipV(id?)` | Flip layer horizontally / vertically. |
| `adjustHsv(hue, saturation, value)` | Adjust HSV on active layer (`saturation`/`value` in `%`, default `100`). |
| `drawShape(opts)` | Draw/erase primitive shape (details below). |

`layers.drawShape(opts)` variants:

- `type: "line"` → `{ type, x0, y0, x1, y1, color? }`
- `type: "rect"` → `{ type, x, y, width, height, color?, erase? }` or affine `{ type, x0, y0, x1, y1, matrix: [9 floats], color?, erase? }`
- `type: "circle"` → `{ type, cx, cy, radius, color? }`
- `type: "ellipse"` → `{ type, cx, cy, rx, ry, color?, erase? }` or affine `{ type, x0, y0, x1, y1, matrix: [9 floats], color?, erase? }`
- `type: "grid"` → `{ type, step, color? }`

### `esenho.history` (4)

| Method | Description |
| --- | --- |
| `canUndo()` / `canRedo()` | Undo/redo availability booleans. |
| `undo()` / `redo()` | Undo or redo last operation (pixels, filters, guides, node edits). |

### `esenho.brush` (22)

| Method | Description |
| --- | --- |
| `info()` | Active brush state (`id`, `name`, `tool`, `size`, `opacity`, `hardness`, `smooth`, `symmetry`, `color`). |
| `list()` | All 106 built-in native/studio brushes and their `params`. |
| `presets()` | Full preset catalog (79 curated + custom). |
| `select(id)` | Select native/studio brush by `id` (Section 10.4). |
| `selectPreset(id)` | Select preset by `id` (Section 10.3). |
| `selectBase()` | Switch back to base parametric brush. |
| `reset()` | Reset current preset parameters to defaults. |
| `setTool(tool)` | Select `ToolMode`. |
| `setColor(color)` | Set drawing color. |
| `setSize(size)` | Brush size in pixels. |
| `setOpacity(opacity)` | Opacity `0.0..1.0`. |
| `setHardness(hardness)` | Hardness (`Int`). |
| `setSmooth(smooth)` | Smoothing (`Int`). |
| `setSymmetry(mode)` | `SymmetryMode` name or id `0..4`. |
| `setShape(name)` | Tip shape name (Section 10.8). |
| `setTexture(name)` | Grain texture name (Section 10.8). |
| `setParam(id, value)` | Set parametric/realism parameter by numeric `id` (Sections 10.1 & 10.2). |
| `getParam(id)` | Read parametric/realism parameter by numeric `id`. |
| `setPluginParam(index, value)` | Set native/studio plugin parameter by 0-based `index`. |
| `setPressure(curve, min, max)` | Pressure response (`curve` default `"linear"`, `min: 0`, `max: 100`). |
| `stroke(points, opts?)` | Full stroke in one JNI call (`opts`: `{ color?, tool?, eraser? }`). |
| `strokeLine(x0, y0, x1, y1, opts?)` | Interpolated straight stroke (`opts`: `{ steps?=16, pressure?=0.85, tiltX?, tiltY?, color?, tool?, eraser? }`). |

### `esenho.curves` (8)

| Method | Description |
| --- | --- |
| `inputs()` | Returns all 21 response curve input IDs (listed below). |
| `list()` | Saved and built-in curves (Section 10.11). |
| `bindings()` | Active bindings on current brush or guide. |
| `save(curve)` | Save curve `{ id?, name, interpolation?, points: [[x, y], ...] }`. Returns `true`/`false` (**not** the curve object); pass an explicit `id` if you will call `curves.bind({ curveId })` right away. |
| `delete(id)` | Delete saved curve (built-ins are protected). |
| `bind(binding)` | `{ target: { id, name, min, max, kind, options?, owner? }, curveId, input?, scale?, repeat?, low?, high?, enabled? }` |
| `unbind(targetId)` | Remove binding for `targetId`. |
| `reset()` | Clear bindings on active brush/guide. |

All 21 exact `input` IDs: `pressure`, `speed`, `distance`, `time`, `tilt`, `direction`, `noise`, `pos_x`, `pos_y`, `radial_center`, `color_r`, `color_g`, `color_b`, `color_a`, `color_luma`, `guide_progress`, `guide_index`, `guide_length`, `guide_curvature`, `guide_bounds_x`, `guide_bounds_y`.

### `esenho.filters` (2)

| Method | Description |
| --- | --- |
| `list()` | All 97 built-in filters with parameter names, ranges, units, and defaults (Section 10.5). |
| `apply(id, p1?, p2?)` | Apply filter to active layer (omitted `p1`/`p2` use defaults). |

### `esenho.selection` (12)

| Method | Description |
| --- | --- |
| `info()` | `{ active, hasMask, bounds: { x, y, w, h } \| null }` |
| `rect(x, y, w, h, op?)` | Rectangular selection. |
| `ellipse(cx, cy, rx, ry, op?)` | Elliptical selection. |
| `lasso(points, op?)` | Polygon selection. |
| `brushMask(points, radius, op?)` | Stroke-based mask selection. |
| `wand(x, y, tolerance?, contiguous?, op?)` | Magic wand on active layer. |
| `all(op?)` | Select entire canvas. |
| `clear()` / `invert()` | Clear or invert selection. |
| `feather(radius)` | Binary `0/1` box majority filter (`radius` clamped `1..16`), **not** soft alpha feathering. |
| `clearPixels()` | Erase selected pixels. |
| `fill(color?)` | Fill selection flat (no AA/soft fade; defaults to current color). |

> **Important (`selection.feather`):** `w_select_feather` (`src/quadro.c:3862-3889`) outputs a hard binary mask (`(sum * 2) >= count ? 1 : 0`), and `fillSelection` paints uniform flat color where `mask[i] != 0`. Calling `feather` on an ellipse produces a hard-edged stepped/octagonal shape, not a soft glow. For soft radial glows or halos, paint concentric low-opacity brush strokes or composite opaque `alpha = 255` pixels via `pixels.readRect` + `pixels.writeRect`.

> **Important (`canvas.create` & straight RGBA):** `esenho.canvas.create(w, h, bg)` paints `bg` on layer 0, leaving `activeLayer` transparent (`#00000000`) — fill your target layer explicitly before `readRect` compositing. `src/quadro.c` stores straight RGBA while Android/Desktop `Bitmap`s expose premultiplied RGBA; `esenho_jni.c` converts cleanly at the JNI boundary (`premul_rgba_pixel` / `unpremul_rgba_pixel`), so semi-transparent `pixels.writeRect` and `pixels.readRect` preserve exact straight ARGB colors (within 8-bit rounding).

### `esenho.transform` (17)

| Method | Description |
| --- | --- |
| `info()` | `{ active, mode, interpolation, lockAspect, canUndo, canRedo, dstPts }` |
| `begin(selectionOnly?)` | Start layer or selection transform. |
| `setMode(mode)` | `SCALE`, `DISTORT`, `PERSPECTIVE`, `SKEW`. |
| `setInterpolation(interpolation)` | `NEAREST`, `BILINEAR`. |
| `setLockAspect(locked)` | Aspect-ratio lock toggle. |
| `translate(dx, dy)` | Translate transform. |
| `scale(sx, sy, px?, py?)` | Scale around pivot (defaults to center). |
| `rotate(degrees, px?, py?)` | Rotate in degrees around pivot (defaults to center). |
| `moveHandle(handle, dx, dy, opts?)` | Move corner/edge handle (`opts`: `{ lockAspect?, freeCorner? }`). |
| `flipH()` / `flipV()` | Flip active transform. |
| `rotate90()` | Rotate 90°. |
| `reset()` / `center()` | Reset or center on canvas. |
| `fit(margin?)` | Fit to canvas (`margin` defaults to `0.05`). |
| `commit()` / `cancel()` | Commit or discard transform. |

### `esenho.guides` (32)

| Method | Description |
| --- | --- |
| `list()` / `get(id)` / `selected()` | Read vector guides as full JSON objects. |
| `select(id, additive?)` | Select guide (`null` clears selection). |
| `add(guide)` | Add guide from full `VectorGuideObject` JSON. |
| `rectangle(cx, cy, width, height, opts?)` | Create rectangle (`opts`: `name`, `mode`, `fill`, `appearance`). |
| `ellipse(cx, cy, rx, ry, opts?)` | Create ellipse guide. |
| `polygon(cx, cy, radius, sides?, opts?)` | Create regular polygon (`sides` defaults to `6`). |
| `star(cx, cy, outerR, innerR, points?, opts?)` | Create star (`points` defaults to `5`). |
| `remove(id)` / `duplicate(id)` / `rename(id, name)` | Lifecycle operations. |
| `setVisible(id, visible)` / `setLocked(id, locked)` | Visibility and lock toggles. |
| `setPaint(id, opts)` | Update `mode`, `fill`, `appearance`, or `lens`. **Warning:** `fill` replaces the entire `fillConfig` (no partial merge). |
| `generateFill(id)` | Generate polylines `[[x, y, pressure], ...]` for current pattern. |
| `combine(ids, op)` | Skia boolean op (`UNION`, `SUBTRACT`, `INTERSECT`, `EXCLUDE`). |
| `compound()` | Combine selected guides into a compound path. |
| `selectArea(id, op?)` | Convert guide area into raster selection. |
| `apply(id, keepGuide?)` / `applySelected(keepGuide?)` | Rasterize guide(s) onto active layer (`keepGuide` defaults to `true`). |
| `evalJsPattern(id, opts?)` | Evaluate `CUSTOM_JS` pattern (`opts`: `{ script?, autoClip?, timeoutMs? }`). |
| `evalWasmPattern(id, opts?)` | Evaluate `CUSTOM_WASM` pattern (`opts`: `{ path?, wasmBase64?, autoClip? }`). |
| `rulers()` / `addRuler(axis, position)` / `removeRuler(id)` / `clearRulers()` | Ruler guides. |
| `nodeUpdate(id, index, patch, subPathIndex?)` | Edit node (`x`, `y`, `pressure`, `inX`, `inY`, `outX`, `outY`, `type`, `moveHandles?`). Undoable. |
| `nodeInsert(id, index, node, subPathIndex?)` | Insert `VectorGuideNode` at `index`. |
| `nodeRemove(id, index, subPathIndex?)` | Remove node (keeps ≥ 3 closed / ≥ 2 open). |
| `setClosed(id, closed)` | Open or close main contour. |
| `move(id, dx, dy)` | Translate all nodes and subpaths. |

### `esenho.pixels` (4)

| Method | Description |
| --- | --- |
| `get(x, y, layerId?)` | Read straight ARGB pixel `{ argb, hex, r, g, b, a }` (composite if `layerId` omitted). |
| `set(x, y, color, opts?)` | Write pixel (`opts`: `{ layerId?, blend? }`; `blend` defaults to `false`, overwriting even alpha `0`). |
| `readRect(x, y, width, height, layerId?)` | Read rect (max `1_048_576` px) → `{ x, y, width, height, pixels: [...] }`. |
| `writeRect(x, y, width, height, pixels, opts?)` | Write straight ARGB ints or hex strings (max `1_048_576` px, undoable; `blend` defaults to `false` and replaces pixels via a full-layer bitmap copy + undo snapshot per call). |

### `esenho.text` (4)

| Method | Description |
| --- | --- |
| `fonts()` | Font families discovered on the host OS (`VectorFont`). |
| `measure(text, opts?)` | Measured width in px (`opts`: `{ size?, family?, weight?, style? }`). |
| `outline(text, opts?)` | Closed double-contour glyph border polygons `[[[x, y], ...], ...]` (AWT baseline at `y = 0`). |
| `addGuide(opts)` | Create vector text guide `{ text, size?, family?, weight?, style?, x?, y? }` (`evenOdd: true`, `(x, y)` = **baseline**). |

> **Text placement & contour notes:** `VectorFont` uses AWT `createGlyphVector().outline` (`desktop/src/main/kotlin/app/esenho/desktop/graphics/VectorFont.kt`).
> - `(x, y)` is the **baseline**, not the top-left corner. Glyphs extend upward to roughly `y - 0.75 * size` and descenders down to `y + 0.22 * size`. To place text inside a box `[top, bottom]`, use `y = top + size * 0.78` and check `esenho.text.measure(text, opts)` for horizontal centering (`x = cx - width * 0.5`).
> - `text.outline` returns **closed double-contour glyph outlines**, not single-stroke cursive centerlines. Stroking it with a thick calligraphy brush fills the glyph interior into solid blobs; for handwritten script effects, author explicit centerline strokes instead.
> - Quadratic/cubic outline segments are sampled at endpoints only, so huge curves may show slight polygonal chords.
> - For `SOLID_FILL` guides (`guides.setPaint(id, { mode: "SOLID_FILL" })`), call `esenho.brush.setColor(color)` before `setPaint` / `addGuide` (or while the guide is selected) so `appearance.color` captures the intended color.

### `esenho.clipboard` (4)

| Method | Description |
| --- | --- |
| `hasData()` | Whether selection clipboard contains pixels. |
| `copy()` / `cut()` / `paste()` | Copy, cut, or paste selection on active layer. |

### `esenho.groups` (9)

| Method | Description |
| --- | --- |
| `list()` | List groups (`id`, `name`, `collapsed`, `visible`, `parentId`, `layerIds`, `childGroupIds`, `vectorGuideIds`). |
| `create(name?)` / `rename(id, name)` / `delete(id)` | Group CRUD. |
| `move(id, delta)` | Reorder group. |
| `moveLayer(layerId, groupId)` | Assign layer to group (`null` ungroups). |
| `moveGuide(guideId, groupId)` | Assign guide to group (`null` ungroups). |
| `nest(groupId, parentId)` | Nest group (`null` moves to root). |
| `toggleVisible(id)` | Toggle group visibility. |

### `esenho.palettes` (6)

| Method | Description |
| --- | --- |
| `list()` / `active()` | List all palettes or return active palette (Section 10.10). |
| `create(name)` / `delete(id)` | Create or delete custom palette. |
| `addColor(color, paletteId?)` | Add color (defaults to active palette). |
| `removeColor(index, paletteId?)` | Remove color by index. |

### `esenho.presets` (5)

| Method | Description |
| --- | --- |
| `list()` | Full preset catalog (Section 10.3). |
| `exportJson()` | Export active brush settings as JSON string. |
| `importJson(json)` | Import preset JSON compatible with active brush. |
| `saveCustom(name, category?, replace?)` | Save custom preset (`replace: false` creates new; `true` updates matching name). |
| `deleteCustom(id)` | Delete custom preset. |

### `esenho.jsBrush` (5)

| Method | Description |
| --- | --- |
| `list()` | List saved JS procedural brushes. |
| `save(def)` | Save `{ id?, title?, code?, spacing?, params? }`. |
| `select(id)` / `delete(id)` | Activate or delete JS brush. |
| `preview(id)` | Validate & render `200×140` preview → `{ ok, error }`. Call **once after `save()`**, not inside draw loops. |

### `esenho.wasmBrush` (8)

| Method | Description |
| --- | --- |
| `hasBackend()` | `true` when compiled with `ESENHO_WASM3=ON`. |
| `list()` | List loaded WASM brushes. |
| `inspect(path)` | Validate `.wasm` brush and return `w_brush_get_info()` JSON. |
| `loadFile(path, opts?)` | Load `.wasm` brush (auto-reads `<name>.brush.json` sidecar; override via `opts.manifest`). |
| `select(id)` / `delete(id)` | Activate or unload WASM brush. |
| `setParam(index, value)` | Set plugin parameter on active WASM brush. |
| `preview(id)` | Render `320×88` preview → `{ ok, error, width, height }`. |

### `esenho.wasmFilter` (2)

| Method | Description |
| --- | --- |
| `inspect(path)` | Validate `.wasm` filter and return `w_plugin_get_info()` JSON. |
| `applyFile(path, p1?, p2?)` | Apply `.wasm` filter to active layer (omitted `p1`/`p2` use defaults). |

### `esenho.wasmPattern` (2)

| Method | Description |
| --- | --- |
| `inspect(path)` | Validate `.wasm` pattern (`w_pattern_generate`) and return `w_pattern_get_info()` JSON. |
| `applyToGuide(id, path, opts?)` | Embed `.wasm` on guide `id` in `BRUSH_FILL` / `CUSTOM_WASM` mode (`opts`: `{ spacing?, angleDeg?, overshoot?, jitter?, seed?, autoClip?, name? }`; preserves omitted fields). |

### `esenho.water` (2)

| Method | Description |
| --- | --- |
| `dry()` | Dry all wet-paint simulation buffers. |
| `diffuse(steps?)` | Advance wet-paint diffusion (`steps` defaults to `1`). |

### `esenho.io` (7)

| Method | Description |
| --- | --- |
| `savePng(path)` | Save composite image as PNG. |
| `saveLayerPng(path, layerId?)` | Save single layer as PNG. |
| `exportImage(path, format?, quality?)` | Export composite (`PNG`, `JPEG`, `WEBP`). |
| `exportLayer(path, layerId?, format?, quality?)` | Export single layer (`PNG`, `JPEG`, `WEBP`). |
| `loadImageToLayer(path, addNewLayer?)` | Load image onto a layer (`addNewLayer` defaults to `true`). |
| `saveProject(path)` / `loadProject(path)` | Save or load editable `.esenho` archive. |

---

## 5. End-to-End JS Scripting Recipe

```js
esenho.canvas.create(800, 600, "#FF181825");

// Background layer with grid
const bg = esenho.layers.active().id;
esenho.layers.rename(bg, "Background");
esenho.layers.drawShape({ type: "grid", step: 40, color: "#FF2A2A3D" });

// Artwork layer with Skia boolean vector guides
const art = esenho.layers.add();
esenho.layers.rename(art, "Artwork");
const a = esenho.guides.ellipse(360, 300, 150, 110, { name: "A" });
const b = esenho.guides.star(460, 300, 130, 60, 6, { name: "B" });
const merged = esenho.guides.combine([a.id, b.id], "UNION");
esenho.guides.remove(a.id);
esenho.guides.remove(b.id);

esenho.guides.setPaint(merged.id, {
  mode: "BRUSH_FILL",
  fill: { pattern: "CROSSHATCH", spacing: 10, angleDeg: 35, jitter: 0.15, seed: 42, autoClip: true },
});
esenho.brush.select("graphite_pencil");
esenho.brush.setColor("#FFF9E2AF");
esenho.brush.setSize(6);
esenho.guides.apply(merged.id, true);

// Vector text guide
const fonts = esenho.text.fonts();
const title = esenho.text.addGuide({
  text: "ESENHO",
  size: 72,
  family: fonts[0] || undefined,
  x: 240,
  y: 520,
});
esenho.guides.setPaint(title.id, { mode: "SOLID_FILL" });
esenho.brush.setColor("#FF89B4FA");
esenho.guides.apply(title.id, true);

// Custom response curve (pressure -> Size id=1)
// curves.save() returns boolean true, so pass an explicit id when binding right away.
const curveId = "custom_s";
esenho.curves.save({
  id: curveId,
  name: "Custom S",
  interpolation: "smooth",
  points: [[0, 0], [0.25, 0.15], [0.75, 0.85], [1, 1]],
});
esenho.curves.bind({
  target: { id: 1, name: "Size", min: 1, max: 100, kind: "slider" },
  curveId,
  input: "pressure",
  low: 0.1,
  high: 1.0,
});

// Post-process and export
esenho.filters.apply("bloom", 170, 8);
esenho.io.exportImage("/tmp/demo.png", "PNG");
esenho.io.saveProject("/tmp/demo.esenho");
esenho.output({ ok: true, commands: esenho.commands().length, layers: esenho.layers.list().length });
```

---

## 6. Fill & Hatch Patterns (JS & WASM)

Vector guide patterns run in `BRUSH_FILL` mode and generate **polylines** (`[[[x, y, pressure?], ...]]`) that are then painted along each path.

`VectorGuideFillConfig` fields:

| Field | Type | Default | Notes |
| --- | --- | --- | --- |
| `pattern` | string | `"PARALLEL"` | Any of the 19 `BrushFillPattern` values (Section 10.6) |
| `spacing` | float | `12` | Clamped to `2..200` px |
| `angleDeg` | float | `45` | Degrees |
| `overshoot` | float | `0` | Clamped to `-20..100` |
| `jitter` | float | `0` | Clamped to `0..1` |
| `seed` | int | `1337` | Deterministic seed |
| `customScript` | string | sine waves | Used by `CUSTOM_JS` |
| `customWasmBase64` | string | `""` | Embedded `.wasm` bytes used by `CUSTOM_WASM` |
| `customWasmName` | string | `""` | Display label in UI |
| `autoClip` | bool | `true` | Clips polylines inside the guide contour |

### 6.1 Writing JS Patterns (`CUSTOM_JS`)

Execution environment (`VectorGuideJsPattern.kt`):

- Inputs:
  - `bounds`: `{ left, top, right, bottom, width, height, cx, cy }`
  - `params`: `{ spacing, angle, jitter, seed }`
- `Math.random()` is deterministically seeded from `params.seed`.
- Return an array of polylines: `[[[x, y, pressure?], ...]]` or `[{ x, y, pressure? }, ...]`.
- Limits: default timeout `350 ms` (overridable in `evalJsPattern`), max `12000` points (`MAX_TOTAL_POINTS`). Pressure is clamped to `[0.05, 1.0]`; non-finite points are dropped.

```js
const g = esenho.guides.ellipse(400, 300, 180, 120, {
  mode: "BRUSH_FILL",
  fill: {
    pattern: "CUSTOM_JS",
    spacing: 12,
    angleDeg: 20,
    jitter: 0.25,
    seed: 99,
    autoClip: true,
    customScript: `
      const lines = [];
      const rad = (params.angle * Math.PI) / 180;
      const step = Math.max(4, params.spacing);
      for (let y = bounds.top; y <= bounds.bottom; y += step) {
        const pts = [];
        for (let x = bounds.left - 10; x <= bounds.right + 10; x += 6) {
          const wob = (Math.random() - 0.5) * params.jitter * 6;
          const dy = Math.sin(x * 0.06 + rad) * (step * 0.35) + wob;
          const p = 0.4 + 0.6 * (0.5 + 0.5 * Math.cos(x * 0.04));
          pts.push([x, y + dy, p]);
        }
        lines.push(pts);
      }
      return lines;
    `,
  },
});

const check = esenho.guides.evalJsPattern(g.id);
if (check.error) throw new Error(check.error);

esenho.brush.select("dip_pen");
esenho.brush.setColor("#FF222233");
esenho.guides.apply(g.id, true);
```

### 6.2 Writing WASM Patterns (`CUSTOM_WASM`)

ABI defined in [src/include/quadro_pattern_plugin.h](../src/include/quadro_pattern_plugin.h):

```c
typedef struct {
    float left, top, right, bottom;
    float width, height, cx, cy;
    float spacing, angle_deg, jitter;
    uint32_t seed;
} w_pattern_input_t; // Exact 48-byte layout
```

Exports:

- **Required:** `int32_t w_pattern_generate(const w_pattern_input_t *in, float *out_pts, int32_t max_points, int32_t *out_counts, int32_t max_polys)`
  - Writes packed `[x, y, pressure]` triples into `out_pts` (capacity `max_points * 3` floats).
  - Writes each polyline's point count into `out_counts[i]`.
  - Returns number of polylines written (`0..max_polys`), or negative on error.
- **Optional:**
  - `const char *w_pattern_get_info(void)` — JSON metadata string (e.g. `{"id":"wave","title":"Wave WASM"}`).
  - `uint32_t w_wasm_heap_base(void)` — 16-byte-aligned `&__heap_base` (defaults to `65536`).

Host safety limits (`esenho_wasm_plugin.c`):

- Max `.wasm` size: `8 MiB`
- Max linear memory: `32 MiB`
- Deterministic gas limit: `50,000,000,000` units (`c_m3Limit_GasUnits`)
- Max points / polylines: `12000`
- Strict signature verification (`5 i32 -> i32` and `() -> i32`), `heap_base` overflow guard, `NaN`/Inf point filtering, and pressure clamping to `[0.05, 1.0]`.
- Saved inline inside `.esenho` projects via `customWasmBase64` (portable across Android and Desktop).

#### Complete C example (`wave_pattern.c`)

```c
#include "quadro_pattern_plugin.h"

extern unsigned char __heap_base;

__attribute__((export_name("w_wasm_heap_base")))
uint32_t w_wasm_heap_base(void) {
    return ((uint32_t)(uintptr_t)&__heap_base + 15u) & ~15u;
}

__attribute__((export_name("w_pattern_get_info")))
const char *w_pattern_get_info(void) {
    return "{\"id\":\"wave_pattern\",\"title\":\"Diagonal Wave WASM\"}";
}

static uint32_t rng_next(uint32_t *s) {
    *s = (*s) * 1664525u + 1013904223u;
    return *s;
}

static float approx_sin(float x) {
    /* Freestanding parabolic sine approximation in [-pi, pi] */
    const float pi = 3.14159265f;
    while (x > pi) x -= 2.0f * pi;
    while (x < -pi) x += 2.0f * pi;
    float y = 1.27323954f * x - 0.405284735f * x * (x < 0.0f ? -x : x);
    return 0.225f * (y * (y < 0.0f ? -y : y) - y) + y;
}

__attribute__((export_name("w_pattern_generate")))
int32_t w_pattern_generate(
    const w_pattern_input_t *in,
    float *out_pts, int32_t max_points,
    int32_t *out_counts, int32_t max_polys
) {
    float step = in->spacing < 4.0f ? 4.0f : in->spacing;
    uint32_t rng = in->seed;
    int32_t polys = 0, used = 0;

    for (float y = in->top; y <= in->bottom && polys < max_polys; y += step) {
        int32_t count = 0;
        float amp = step * 0.35f;
        float phase = (float)(rng_next(&rng) & 255u) * 0.025f;

        for (float x = in->left; x <= in->right && used < max_points; x += 8.0f) {
            float jitter_y = (((float)(rng_next(&rng) & 1023u) / 1023.0f) - 0.5f) * in->jitter * step;
            out_pts[used * 3 + 0] = x;
            out_pts[used * 3 + 1] = y + approx_sin(x * 0.05f + phase) * amp + jitter_y;
            out_pts[used * 3 + 2] = 0.85f;
            used++;
            count++;
        }
        if (count > 0) out_counts[polys++] = count;
    }
    return polys;
}
```

#### Compile & run

```sh
clang --target=wasm32 -O2 -ffreestanding -nostdlib -mno-simd128 \
  -fno-math-errno -ffp-contract=off \
  -Isrc/include \
  -Wl,--no-entry -Wl,--gc-sections \
  -Wl,--export-if-defined=w_pattern_get_info \
  -Wl,--export-if-defined=w_pattern_generate \
  -Wl,--export-if-defined=w_wasm_heap_base \
  wave_pattern.c -o wave_pattern.wasm
```

```js
esenho.canvas.create(600, 400, "#FFFFFFFF");
const info = esenho.wasmPattern.inspect("wave_pattern.wasm");
const g = esenho.guides.ellipse(300, 200, 220, 140, { mode: "BRUSH_FILL" });

// Preview without mutating the guide:
const test = esenho.guides.evalWasmPattern(g.id, { path: "wave_pattern.wasm", autoClip: true });
if (test.error) throw new Error(test.error);

// Embed on the guide and rasterize:
esenho.wasmPattern.applyToGuide(g.id, "wave_pattern.wasm", {
  spacing: 12,
  jitter: 0.2,
  seed: 123,
  autoClip: true,
});
esenho.brush.select("graphite_pencil");
esenho.brush.setColor("#FF1E1E2E");
esenho.guides.apply(g.id, true);
esenho.io.savePng("/tmp/pattern_wasm.png");
```

In the app UI (Android & Desktop), select `Cálculo WASM` in the `BRUSH_FILL` pattern dropdown and tap **Carregar .wasm**.

#### Painting a pattern with a `wasmBrush`

`guides.apply` currently paints guides with native or `jsBrush` engines (`nativeGuideStroke` does not accept WASM brush modules). Workaround:

```js
const lines = esenho.guides.generateFill(g.id);
esenho.wasmBrush.loadFile("bin/wasm-plugins/brushes/ballpoint_pen.wasm");
esenho.wasmBrush.select("ballpoint_pen");
esenho.brush.setColor("#FF112233");
esenho.brush.setSize(6);
for (const poly of lines) {
  if (poly.length >= 2) esenho.brush.stroke(poly);
}
```

---

## 7. JS Procedural Brushes (`esenho_js_brush.c`)

JS brushes execute in a dedicated QuickJS VM per stroke (`android/app/src/main/cpp/esenho_js_brush.c`). Source must be a **JS expression evaluating to an object** containing `renderDab` and/or `renderSegment` (plus optional `strokeBegin` / `strokeEnd`).

### 7.1 Quick start

```js
const jb = esenho.jsBrush.save({
  id: "my_js_brush",
  title: "My JS Brush",
  spacing: 0.12, // clamped to 0.02..1.0
  params: { alpha: 0.7 },
  code: `({
    strokeBegin(s, x, y) { this.i = 0; },
    renderDab(s, x, y, radius, pressure, angle, speed, color, isEraser) {
      const r = Math.max(1, radius * (0.25 + 0.75 * pressure));
      const shift = (this.i++ % 2 === 0 ? 1 : -1) * r * 0.25;
      s.fillCircle(x, y + shift, r * 0.6, color, s.params.alpha ?? 0.7);
    },
    strokeEnd(s, x, y) {}
  })`,
});

// Call preview() ONCE after save() (never inside stroke loops)!
// Runtime JS errors inside jsBrush are not auto-rethrown by brush.stroke().
const prev = esenho.jsBrush.preview(jb.id);
if (!prev.ok) throw new Error(prev.error);

esenho.jsBrush.select(jb.id);
esenho.brush.setColor("#FFFF5500");
esenho.brush.setSize(24);
esenho.brush.stroke([[40, 120, 0.4], [180, 90, 1.0], [320, 140, 0.6]]);
```

Preview runs one stamp in an isolated `200 × 140` buffer (`radius = 35`, `pressure = 0.85`). Calling `preview()` repeatedly inside render/stroke helpers wastes budget and can trigger `50 ms` per-segment timeouts under load.

### 7.2 Callback signatures

| Callback | Required | Signature |
| --- | --- | --- |
| `strokeBegin` | No | `strokeBegin(s, x, y, radius, pressure, angle, speed, color, isEraser)` |
| `renderDab` | One of these | `renderDab(s, x, y, radius, pressure, angle, speed, color, isEraser)` (9 args) |
| `renderSegment` | One of these | `renderSegment(s, prevX, prevY, x, y, radius, pressure, angle, speed, color, isEraser)` (11 args) |
| `strokeEnd` | No | `strokeEnd(s, x, y, radius, pressure, angle, speed, color, isEraser)` |

- `esenho.brush.setSize(px)` sets the **diameter**. The `radius` (`r`) passed to every callback is **`size * 0.5`**.
- `surface.fillCircle(x, y, r, ...)` takes a **radius** `r`; `surface.strokeLine(x0, y0, x1, y1, width, ...)` takes the full **width** (`radius = width * 0.5`).
- With `renderDab`, the C host interpolates dabs using `spacing` (min `1.5 px`) and applies **symmetry** automatically.
- With `renderSegment`, you receive the full segment `(prevX, prevY) -> (x, y)` once with **no automatic interpolation and no automatic symmetry**; handle both yourself if needed.
- `this` persists for the whole stroke. Inside vector guides, each contour gets a fresh VM seeded with the guide's random seed (`s.random()` and `Math.random()`).
- In your own JS helper math (like `lerpColor`), always **parse hex strings to integers before bit-shifting** — `"#FFF1C98B" >>> 16` evaluates to `0` in JS and silently turns colors black.

### 7.3 Declaring editor controls & presets (`$brush`)

Put `$brush` inside `params`. All other keys remain accessible in `s.params`:

```json
{
  "$brush": {
    "params": [
      { "id": "count", "label": "Particles", "min": 1, "max": 32, "default": 6, "unit": "" },
      { "id": "pattern", "label": "Distribution", "type": "select", "options": ["Ring", "Disk"] },
      { "id": "jitter", "label": "Jitter", "type": "toggle", "default": 1 }
    ],
    "editor": {
      "groups": [
        { "id": "basic", "label": "Stroke", "controls": [1, 2, 4, 5, "color"] }
      ]
    },
    "presets": {
      "defaults": { "size": 20, "parameters": { "count": 6 } },
      "default": "dense",
      "items": [
        { "id": "dense", "name": "Dense Ring", "parameters": { "count": 18, "pattern": 0 } }
      ]
    }
  }
}
```

Parameter types: `slider` (default), `toggle` (`0`/`1`), `select` (0-based index), `color` (24-bit RGB integer). Use `hidden: true` to hide a parameter without breaking existing presets.

### 7.4 Complete `surface` (`s`) API

#### Drawing, sampling & maps

| Method | Description |
| --- | --- |
| `getPixel(x, y)` | Read straight ARGB `0xAARRGGBB` (`0` out of bounds). |
| `setPixel(x, y, color, alpha?)` | Set pixel respecting `clip`, `alphaLocked`, `opacity`, `flow`, and `eraser`. |
| `blendPixel(x, y, color, alpha?)` | Blend over existing pixel. |
| `fillCircle(x, y, r, color, alpha?, mode?, useCoverage?, usePigment?)` | Anti-aliased circle; optional args enable dab blend (`0..5`), coverage tracking, and subtractive pigment mix. |
| `strokeLine(x0, y0, x1, y1, width, color, alpha?, mode?, useCoverage?, usePigment?)` | Anti-aliased line segment of thickness `width`. |
| `blendDab(x, y, color, alpha?, mode?, useCoverage?, usePigment?)` | Single-pixel extended pipeline (`mode = -1` uses `config.dabBlend`, `usePigment = -1` uses `config.pigmentMode`). |
| `water(x, y[, value])` | Read or write water map (`0..255`). |
| `heightMap(x, y[, value])` | Read or write impasto/relief map (`0..255`). |
| `tip(x, y)` / `dualTip(x, y)` / `texture(x, y)` | Sample primary tip, dual tip, or texture (ARGB). |
| `contact(x, y)` | Surface physical contact factor (`0..1`). |
| `clipMask(x, y)` | Clip mask value (`0` if clipped, `1` or mask byte). |
| `random()` | Engine deterministic PRNG in `[0, 1)`. |

#### Coverage, blending & realism helpers

| Method | Description |
| --- | --- |
| `coverageTag(x, y[, uint32])` | Read/write `tags` plane. |
| `coverageOriginal(x, y[, argb])` | Read/write original pixel plane (ARGB). |
| `coverageMask(x, y[, uint8])` | Read/write coverage mask (`0..255`). |
| `coverageSubpixel(x, y[, uint32])` | Read/write `subpixels` plane. |
| `mixCoverage(before, after, amount01)` | Coverage mix between two ARGB colors. |
| `applyDabBlend(mode, src, dst)` | Apply dab blend mode `0..5` (`NORMAL..ADD`). |
| `pigmentMix(paint, other, amount01)` | Kubelka-Munk subtractive mix (`src/include/esenho_pigment.h`) with cyan×yellow green boost; clamps `amount01` to `0..1`, **preserves `paint`'s alpha byte** (including `0`). Pass opaque RGB (`0xFF...`) or set alpha explicitly after mixing. Blue + yellow yields green/olive; complementary pairs (e.g. blue + orange) cancel toward dark gray/black. |
| `realismNoise(x, y[, seed])` | Deterministic realism noise. |
| `realismPressure(pressure, curve)` | Evaluate realism pressure curve. |
| `realismCoverage(u, v, dx, dy, x, y, moisture)` | Evaluate bristle/paper/deposition coverage (`0..1`). |
| `setMaterialState(obj)` | Update `materialState` (`lastX`, `lastY`, `distance`, `contact`, `bendX`, `bendY`, `wear`, `tangentX`, `tangentY`, `seed`, `started`). |
| `setRandomState(uint32)` | Set stroke PRNG state. |
| `setTrajectoryDeg(deg)` | Set persistent trajectory heading (`trajectoryDeg`). |

#### High-performance `TypedArray` batch API

| Method | Description |
| --- | --- |
| `readRect(x, y, w, h[, dstUint32Array, plane])` | Read into `Uint32Array`. `plane`: `"target"` (default), `"tip"`, `"dualTip"`, `"texture"`, `"original"`, `"tags"`, `"subpixels"`, `"scratch"`. |
| `writeRect(x, y, w, h, srcUint32Array[, plane, mode, useCoverage, usePigment])` | Write to `"target"`, `"original"`, `"tags"`, `"subpixels"`, or `"scratch"`. For `"target"`, `mode`: `"replace"` (default), `"blend"`, `"dab"`, `"coverage"`, or integer blend mode `0..5`. |
| `readMapRect(x, y, w, h[, dstUint8Array, plane])` | Read 8-bit plane (`"water"` default, `"height"`, `"mask"`, `"clip"`). |
| `writeMapRect(x, y, w, h, srcUint8Array[, plane])` | Write 8-bit plane (`"water"`, `"height"`, `"mask"`). |
| `snapshotToScratch(x, y, w, h)` | Copy target region into native `scratch` buffer (returns pixel count). |
| `readScratch(offset, countOrUint32Array)` | Read from `scratch` as `Uint32Array` (ARGB). |
| `writeScratch(offset, srcUint32Array)` | Write into `scratch` (ARGB). |

#### Read-only properties on `s`

- Dimensions: `width`, `height`, `tipWidth`, `tipHeight`, `dualTipWidth`, `dualTipHeight`, `textureWidth`, `textureHeight`, `scratchPixels`
- Clip bounds: `clipX`, `clipY`, `clipWidth`, `clipHeight`, `hasClipMask`
- Kinematics / state: `previousX`, `previousY`, `tiltX`, `tiltY`, `distance`, `elapsed`, `dt`, `directionDeg`, `trajectoryDeg`, `speed`, `phase`, `pressureMilli`, `eraser`, `alphaLocked`, `surfaceId`, `copy`, `coverageGeneration`, `randomState`, `budgetRemaining`, `minStepPx`, `minSpacing`, `maxSpacing`, `realismEnabled`, `realismCoverageEnabled`
- Nested objects:
  - `s.params` — user JSON parameters
  - `s.config` — mirror of `w_brush_config_t` (`type`, `shape`, `size`, `opacity`, `hardness`, `flow`, `spacing`, `angle`, `roundness`, `scatter`, `smudgeStrength`, `wetness`, `grain`, `tolerance`, `texMode`, `texAngle`, `texScale`, `smooth`, `midpoint`, `texContrast`, `autoRotate`, `velocity`, `taperIn`, `taperOut`, `fade`, `sizeJitter`, `angleJitter`, `opacityJitter`, `colorJitter`, `dabBlend`, `subpixel`, `depletion`, `colorPickup`, `dualShape`, `dualSize`, `dualSpacing`, `symmetry`, `pressureSize`, `pressureFlow`, `tiltAngle`, `buildup`, `water`, `bleed`, `granulation`, `fringe`, `pigmentMode`, `impasto`, `dryingRate`, `texScaleWithSize`)
  - `s.materialState` — physical state (`lastX`, `lastY`, `distance`, `contact`, `bendX`, `bendY`, `wear`, `tangentX`, `tangentY`, `seed`, `started`)
  - `s.realism` — 20-element integer array (Section 10.2)

### 7.5 Default limits (`esenho_js_brush.c`)

- Memory: `16 MiB` | Stack: `384 KiB`
- Open timeout: `150 ms` | Segment timeout: `50 ms` | Param timeout: `15 ms`
- Pixel/op budget per segment: `2,000,000`
- Max source / params JSON size: `256 KiB`
- Spacing: `0.02..1.0` (min step `1.5 px`)

### 7.6 Advanced example: `renderSegment` + `TypedArray` + pigment mixing

```js
const def = esenho.jsBrush.save({
  id: "batch_watercolor",
  title: "Batch Watercolor",
  spacing: 0.1,
  params: {
    "$brush": {
      params: [
        { id: "wet", label: "Water", min: 0, max: 255, default: 180, unit: "" },
        { id: "mix", label: "Mix", min: 0, max: 100, default: 45, unit: "%" },
      ],
    },
  },
  code: `({
    renderSegment(s, px, py, x, y, r, p, angle, speed, color, isEraser) {
      const side = Math.max(4, Math.min(64, Math.ceil(r * 2)));
      const x0 = Math.floor(x - side * 0.5);
      const y0 = Math.floor(y - side * 0.5);
      const buf = s.readRect(x0, y0, side, side);
      const water = s.readMapRect(x0, y0, side, side, null, "water");
      const mix = (s.params.mix ?? 45) * 0.01 * p;
      const wet = s.params.wet ?? 180;
      const rr = side * 0.5;

      for (let row = 0; row < side; row++) {
        for (let col = 0; col < side; col++) {
          const dx = col + 0.5 - rr;
          const dy = row + 0.5 - rr;
          const d = Math.hypot(dx, dy) / rr;
          if (d > 1) continue;
          const idx = row * side + col;
          const fall = (1 - d * d) * mix;
          const dst = buf[idx];
          const mixed = (dst >>> 24) > 0 && !isEraser
            ? s.pigmentMix(dst, color, fall)
            : color;
          const a = Math.round(fall * 255);
          buf[idx] = (a << 24) | (mixed & 0x00FFFFFF);
          if (wet > water[idx]) water[idx] = Math.round(wet * (1 - d * 0.5));
        }
      }
      // usePigment=false here because we already ran s.pigmentMix() above.
      s.writeRect(x0, y0, side, side, buf, "target", "coverage", true, false);
      s.writeMapRect(x0, y0, side, side, water, "water");
    }
  })`,
});

const check = esenho.jsBrush.preview(def.id);
if (!check.ok) throw new Error(check.error);
esenho.jsBrush.select(def.id);
esenho.brush.setSize(28);
esenho.brush.setColor("#FF2266CC");
esenho.brush.stroke([[40, 80, 0.7], [220, 120, 1.0]]);
```

---

## 8. WASM Brushes (`wasm32` / `wasm3`)

All 106 built-in C brushes compile unchanged to freestanding `wasm32` modules (zero imports, no libc).

### 8.1 Compiling built-ins & loading in JS

```sh
# Builds bin/wasm-plugins/brushes/*.wasm, filters/*.wasm, and manifest.json
make wasm-plugins

# Run without built-in C plugins (embedded wasm3 stays ON)
ESENHO_BUILTIN_PLUGINS=OFF ESENHO_WASM3=ON ./desktop/run.sh --script my_script.js
make linux-bare
make apk-bare
```

```js
if (!esenho.wasmBrush.hasBackend()) throw new Error("wasm3 backend disabled");

const path = "bin/wasm-plugins/brushes/particle_spray.wasm";
const info = esenho.wasmBrush.inspect(path);
const loaded = esenho.wasmBrush.loadFile(path); // auto-loads <name>.brush.json sidecar if present

esenho.wasmBrush.select(loaded.id);
esenho.wasmBrush.setParam(0, 60); // Particle Density
const prev = esenho.wasmBrush.preview(loaded.id);
if (!prev.ok) throw new Error(prev.error);

esenho.brush.setColor("#FFCC3344");
esenho.brush.setSize(22);
esenho.brush.stroke([[30, 80, 0.8], [160, 60, 1.0], [290, 95, 0.7]]);
```

### 8.2 Writing a WASM Brush — Model 1 (`w_brush_render_dab`)

Recognized exports (`esenho_wasm_plugin.c`):

- **Required (at least one):** `w_brush_render_dab` or `w_brush_render_segment`
- **Recommended / optional:**
  - `w_brush_get_info(void) -> const char *` (JSON: `id`/`name`, `title`, `category`, `spacing`, `minRadius`, `maxRadius`, `inputs`, `params`, `previewInk`, `contextVersion`)
  - `w_brush_init(int32_t canvas_w, int32_t canvas_h)`
  - `w_brush_set_param(int32_t param_idx, int32_t value)`
  - `w_brush_set_context(int copy, float tilt_x, float tilt_y, uint8_t *height_map, float coverage)`
  - `w_brush_set_seed(uint32_t seed)`
  - `w_brush_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser)`
  - `w_brush_stroke_end(void)`
  - `w_wasm_set_surface(int32_t surface)`
  - `w_wasm_heap_base(void) -> uint32_t`

> **Performance tip:** If `"inputs"` is omitted from `w_brush_get_info()`, the host assumes the brush uses every input (`pressure`, `tilt`, `angle`, `speed`, `heightMap`, `surface`). Declare only the inputs you actually read to avoid extra memory copies.

#### Complete C example (`ring_spray.c`)

```c
#include "quadro.h"
#include "quadro_brush_plugin.h"

int esenho_surface = 0;
extern unsigned char __heap_base;

W_EXPORT void w_wasm_set_surface(int32_t surface) { esenho_surface = surface; }
W_EXPORT uint32_t w_wasm_heap_base(void) { return ((uint32_t)(uintptr_t)&__heap_base + 15u) & ~15u; }
W_EXPORT void w_brush_set_seed(uint32_t seed) { w_brush_srand(seed); }

static int g_dots = 16;
static int g_alpha = 70;

W_EXPORT const char *w_brush_get_info(void) {
    return "{"
        "\"id\":\"ring_spray\","
        "\"title\":\"Ring Spray WASM\","
        "\"category\":\"WASM\","
        "\"spacing\":0.08,"
        "\"minRadius\":4,"
        "\"maxRadius\":120,"
        "\"inputs\":[\"size\",\"pressure\",\"color\",\"spacing\",\"params\"],"
        "\"params\":["
            "{\"id\":\"dots\",\"name\":\"Dots\",\"min\":4,\"max\":64,\"default\":16,\"unit\":\"\"},"
            "{\"id\":\"alpha\",\"name\":\"Opacity\",\"min\":10,\"max\":100,\"default\":70,\"unit\":\"%\"}"
        "]"
    "}";
}

W_EXPORT void w_brush_init(int32_t w, int32_t h) {
    (void)w; (void)h;
    w_brush_srand(0x12345678u);
}

W_EXPORT void w_brush_set_param(int32_t idx, int32_t val) {
    if (idx == 0) g_dots = val < 4 ? 4 : (val > 64 ? 64 : val);
    else if (idx == 1) g_alpha = val < 10 ? 10 : (val > 100 ? 100 : val);
}

W_EXPORT void w_brush_stroke_begin(float x, float y, float p, float tx, float ty, uint32_t c, int32_t er) {
    (void)p; (void)tx; (void)ty; (void)c; (void)er;
    w_brush_srand((uint32_t)(x * 911.0f + y * 353.0f));
}

W_EXPORT void w_brush_stroke_end(void) {}

W_EXPORT void w_brush_render_dab(
    uint32_t *pixels, int32_t cw, int32_t ch,
    float cx, float cy, float radius, float pressure,
    float angle_deg, float speed, uint32_t color, int32_t is_eraser
) {
    (void)angle_deg; (void)speed;
    if (!pixels || cw <= 0 || ch <= 0 || radius <= 0.0f || pressure <= 0.0f) return;

    float r_eff = radius * (0.4f + 0.6f * pressure);
    uint32_t alpha = (uint32_t)((float)g_alpha * 2.55f * pressure);
    if (alpha > 255u) alpha = 255u;

    for (int i = 0; i < g_dots; i++) {
        float ox = w_brush_rand_symf() * r_eff;
        float oy = w_brush_rand_symf() * r_eff;
        float d2 = ox * ox + oy * oy;
        if (d2 > r_eff * r_eff || d2 < r_eff * r_eff * 0.25f) continue;

        int px = (int)(cx + ox);
        int py = (int)(cy + oy);
        if ((uint32_t)px >= (uint32_t)cw || (uint32_t)py >= (uint32_t)ch) continue;

        uint32_t *dst = &pixels[(size_t)py * (size_t)cw + (size_t)px];
        *dst = is_eraser ? w_brush_erase(*dst, color, alpha) : w_brush_blend_over(color, *dst, alpha);
    }
}
```

#### Compile with `clang --target=wasm32`

```sh
clang --target=wasm32 -O2 -ffreestanding -nostdlib -mno-simd128 \
  -fno-math-errno -ffp-contract=off \
  -DESENHO_NATIVE_MATERIALS -DESENHO_EXTERNAL_PARAMETRIC \
  -Isrc/include -Isrc/plugins -Isrc/plugins/brushes \
  -Wl,--no-entry -Wl,--gc-sections \
  -Wl,--export-if-defined=w_brush_get_info \
  -Wl,--export-if-defined=w_brush_init \
  -Wl,--export-if-defined=w_brush_set_param \
  -Wl,--export-if-defined=w_brush_set_context \
  -Wl,--export-if-defined=w_brush_set_seed \
  -Wl,--export-if-defined=w_brush_stroke_begin \
  -Wl,--export-if-defined=w_brush_stroke_end \
  -Wl,--export-if-defined=w_brush_render_dab \
  -Wl,--export-if-defined=w_brush_render_segment \
  -Wl,--export-if-defined=w_wasm_set_surface \
  -Wl,--export-if-defined=w_wasm_heap_base \
  ring_spray.c -o ring_spray.wasm
```

> **Zero imports required:** Modules must pass `WebAssembly.Module.imports(mod).length === 0`. Do not call libc/libm; use inline helpers from `quadro_brush_plugin.h`.

### 8.3 Writing a WASM Brush — Model 2 (`contextVersion: 2`, `w_brush_render_segment`)

Declare `"contextVersion": 2` in `w_brush_get_info()` and export:

```c
W_EXPORT void w_brush_render_segment(w_brush_context_t *ctx) {
    if (!ctx || ctx->version != W_BRUSH_CONTEXT_VERSION || ctx->bytes < sizeof(*ctx)) return;
    /* ctx->phase: 0=begin, 1=move, 2=end (may carry a final segment) */
    /* ctx->target, ctx->tip, ctx->dual_tip, ctx->texture (wframebuffer_t) */
    /* ctx->water, ctx->height (uint8_t*), ctx->coverage, ctx->clip_mask */
    /* ctx->state (4096 bytes zeroed on begin, preserved through end) */
    /* Use w_brush_random(ctx), respect w_brush_clipped(ctx, x, y) and ctx->alpha_locked */
    /* Report all modified bounds inclusively via w_brush_dirty(ctx, x0, y0, x1, y1) */
}
```

Production reference: [src/plugins/brushes/parametric.c](../src/plugins/brushes/parametric.c).

### 8.4 Runtime limits for WASM brushes

- Max `.wasm` file size: `8 MiB`
- Max linear memory: `96 MiB` | Stack: `256 KiB`
- Gas per `info`/`init`/`param`/`stroke_begin`/`stroke_end`: `500,000,000`
- Gas per segment/dab: `50,000,000,000`

---

## 9. Filters: Built-in, JS (via Pixels) & WASM

### 9.1 Using the 97 built-in filters

```js
const list = esenho.filters.list();
esenho.output({ total: list.length, sample: list[0] });

// Omitting p1/p2 uses each filter's built-in defaults:
esenho.filters.apply("grayscale", 100, 0);
esenho.filters.apply("bloom", 160, 8);
esenho.filters.apply("crosshatch", 7, 100);
```

### 9.2 Writing custom JS filters (via `esenho.pixels`)

Because there is no dedicated JS filter-plugin ABI, write custom JS filters in **horizontal tiles** so each call stays well below the `1,048,576` pixel cap (e.g. `262,144` px per tile) while participating in undo history:

```js
function applyJsFilter(layerId, fn) {
  const { width, height } = esenho.canvas.info();
  const tileH = Math.max(1, Math.floor(262144 / Math.max(1, width)));

  for (let y = 0; y < height; y += tileH) {
    const h = Math.min(tileH, height - y);
    const rect = esenho.pixels.readRect(0, y, width, h, layerId);
    const out = new Array(rect.pixels.length);

    for (let row = 0; row < h; row++) {
      for (let col = 0; col < width; col++) {
        const idx = row * width + col;
        const p = rect.pixels[idx];
        const a = (p >>> 24) & 255;
        if (a === 0) {
          out[idx] = p;
          continue;
        }
        const r = (p >>> 16) & 255;
        const g = (p >>> 8) & 255;
        const b = p & 255;
        const [nr, ng, nb, na] = fn(r, g, b, a, col, y + row);
        out[idx] = (((na & 255) << 24) | ((nr & 255) << 16) | ((ng & 255) << 8) | (nb & 255)) >>> 0;
      }
    }
    esenho.pixels.writeRect(0, y, width, h, out, { layerId, blend: false });
  }
}

const clamp = (v) => (v < 0 ? 0 : v > 255 ? 255 : Math.round(v));
const layer = esenho.layers.active().id;
applyJsFilter(layer, (r, g, b, a) => {
  const t = (0.299 * r + 0.587 * g + 0.114 * b) / 255;
  return [clamp(20 + t * 235), clamp(35 + t * 185), clamp(90 + t * 60), a];
});
```

For convolution / blur / edge filters, read a `radius`-pixel apron around each tile and write back only the interior rows.

### 9.3 Using WASM filters

```js
const info = esenho.wasmFilter.inspect("bin/wasm-plugins/filters/invert.wasm");
esenho.output(info);

// Applies with automatic undo snapshot; omitted p1/p2 use defaults from w_plugin_get_info():
esenho.wasmFilter.applyFile("bin/wasm-plugins/filters/invert.wasm", 100, 0);
```

### 9.4 Writing a WASM filter in C

Required exports (`esenho_wasm_plugin.c`):

- `w_wasm_set_layer(uint32_t ptr, int32_t w, int32_t h)` — points `g_layer` to linear memory.
- `w_filter_apply(int32_t p1, int32_t p2)` — modifies `g_layer.pixels` in place.
- `w_wasm_heap_base(void) -> uint32_t` — 16-byte-aligned `&__heap_base` (defaults to `65536`).

Recommended optional export:

- `w_plugin_get_info(void) -> const char *` — JSON with `title`, `params` (up to 2 params `p1`, `p2`), and `workspaceImages` (`1..4`, default `3`).

#### Contiguous workspace layout (`workspaceImages`)

Starting at `heap_base`, the host reserves `workspaceImages` buffers of `w * h * 4` bytes each:

- `pixels = g_layer.pixels` (active layer copied in before, copied back after)
- `scratch1 = pixels + (w * h)` (zeroed; present when `workspaceImages >= 2`)
- `scratch2 = pixels + 2 * (w * h)` (zeroed; present when `workspaceImages >= 3`)
- `scratch3 = pixels + 3 * (w * h)` (zeroed; present when `workspaceImages >= 4`)

Set `"workspaceImages": 1` for per-pixel filters to cut memory usage by 3× on large canvases.

#### Complete C example (`box_tint.c`)

```c
#include "quadro.h"

extern unsigned char __heap_base;

W_EXPORT void w_wasm_set_layer(uint32_t ptr, int32_t w, int32_t h) {
    g_layer.pixels = (uint32_t *)(uintptr_t)ptr;
    g_layer.width = w;
    g_layer.height = h;
}

W_EXPORT uint32_t w_wasm_heap_base(void) {
    return ((uint32_t)(uintptr_t)&__heap_base + 15u) & ~15u;
}

W_EXPORT const char *w_plugin_get_info(void) {
    return "{"
        "\"title\":\"Box Blur + Tint\","
        "\"workspaceImages\":2,"
        "\"params\":["
            "{\"name\":\"Radius\",\"min\":0,\"max\":8,\"default\":2,\"unit\":\"px\"},"
            "{\"name\":\"Warmth\",\"min\":0,\"max\":100,\"default\":40,\"unit\":\"%\"}"
        "]"
    "}";
}

static inline uint32_t clamp255(int v) {
    return v < 0 ? 0u : (v > 255 ? 255u : (uint32_t)v);
}

W_EXPORT void w_filter_apply(int32_t p1, int32_t p2) {
    wframebuffer_t *fb = w_get_layer();
    if (!fb || !fb->pixels || fb->width <= 0 || fb->height <= 0) return;

    int w = fb->width, h = fb->height, total = w * h;
    int radius = p1 < 0 ? 0 : (p1 > 8 ? 8 : p1);
    int warmth = p2 < 0 ? 0 : (p2 > 100 ? 100 : p2);

    uint32_t *pixels = fb->pixels;
    uint32_t *tmp = pixels + total; /* workspaceImages: 2 */

    /* C/WASM pixel order: 0xAABBGGRR (R=byte0, G=byte1, B=byte2, A=byte3) */
    for (int y = 0; y < h; y++) {
        for (int x = 0; x < w; x++) {
            uint32_t sr = 0, sg = 0, sb = 0, sa = 0, count = 0;
            for (int dy = -radius; dy <= radius; dy++) {
                int sy = y + dy;
                if ((uint32_t)sy >= (uint32_t)h) continue;
                for (int dx = -radius; dx <= radius; dx++) {
                    int sx = x + dx;
                    if ((uint32_t)sx >= (uint32_t)w) continue;
                    uint32_t p = pixels[(size_t)sy * (size_t)w + (size_t)sx];
                    sr += p & 0xFFu;
                    sg += (p >> 8) & 0xFFu;
                    sb += (p >> 16) & 0xFFu;
                    sa += (p >> 24) & 0xFFu;
                    count++;
                }
            }
            if (!count) { tmp[(size_t)y * (size_t)w + (size_t)x] = 0; continue; }
            int r = (int)(sr / count) + (warmth * 35) / 100;
            int g = (int)(sg / count) + (warmth * 12) / 100;
            int b = (int)(sb / count) - (warmth * 25) / 100;
            uint32_t a = sa / count;
            tmp[(size_t)y * (size_t)w + (size_t)x] =
                (a << 24) | (clamp255(b) << 16) | (clamp255(g) << 8) | clamp255(r);
        }
    }
    for (int i = 0; i < total; i++) pixels[i] = tmp[i];
}
```

#### Compile & apply

```sh
clang --target=wasm32 -O2 -ffreestanding -nostdlib -mno-simd128 \
  -fno-math-errno -ffp-contract=off \
  -Isrc/include -Isrc/plugins \
  -Wl,--no-entry -Wl,--gc-sections \
  -Wl,--export-if-defined=w_plugin_get_info \
  -Wl,--export-if-defined=w_filter_apply \
  -Wl,--export-if-defined=w_wasm_set_layer \
  -Wl,--export-if-defined=w_wasm_heap_base \
  box_tint.c -o box_tint.wasm
```

```js
esenho.canvas.create(256, 256, "#FF181825");
esenho.layers.drawShape({ type: "rect", x: 48, y: 48, width: 160, height: 160, color: "#FF4488CC" });
esenho.wasmFilter.applyFile("box_tint.wasm", 3, 50);
esenho.io.savePng("/tmp/box_tint.png");
```

#### Runtime limits for WASM filters

- Max `.wasm` file size: `8 MiB`
- Max linear memory: `96 MiB` (must hold `heap_base + w * h * 4 * workspaceImages`)
- Stack: `256 KiB`
- Gas limit: `1,000,000,000,000` units

---

## 10. Complete Built-in Content Catalogs

All tables below are generated directly from the live repository metadata (`esenho_native_metadata.json`, `src/include/builtin_textures.h`, `src/include/esenho_surface.h`, `EsenhoEngine.kt`, `VectorGuideModels.kt`, `VectorGuideJsPattern.kt`, `JsProceduralBrush.kt`, and `GuideBehaviorPreset.kt`).

### 10.1 Parametric Brush Parameter IDs

Use with `esenho.brush.setParam(id, value)`, `esenho.brush.getParam(id)`, and `esenho.curves.bind({ target: { id, ... } })`.

| ID | Field in `w_brush_config_t` | Range / Values |
| ---: | --- | --- |
| `1` | `size` | Radius in px (`1..512`) |
| `2` | `opacity` | `0..100` % |
| `3` | `hardness` | `0..100` % |
| `4` | `flow` | `0..100` % |
| `5` | `spacing` | `1..500` % of size (procedural clamps `2..100`) |
| `6` | `angle` | `0..359` ° |
| `7` | `roundness` | `1..100` % |
| `8` | `scatter` | `0..200` % |
| `9` | `tolerance` | `0..255` (flood fill) |
| `10` | `smudge_strength` | `0..100` % |
| `11` | `wetness` | `0..100` % |
| `12` | `grain` | `0..100` % |
| `13` | `tex_mode` | `0`=off, `1`=paper, `2`=canvas, `3`=noise, `4`=dots, `5`=grid, `6`=grunge, `7`=hatch |
| `14` | `shape` | Tip shape ID (`0`=circle, `1`=square, `2`=chisel, or texture ID) |
| `15` | `type` | Tool mode (`W_MODE_DRAW`, `SMUDGE`, `BLEND`, `FILL`, `LASSO_FILL`) |
| `16` | `tex_angle` | `0..359` ° |
| `17` | `tex_scale` | `1..500` % |
| `19` | `smooth` | `0..100` % stroke smoothing |
| `20` | `midpoint` | `0..100` % bezier midpoint ratio (default `50`) |
| `21` | `tex_contrast` | `0..200` % grain contrast (default `100`) |
| `22` | `auto_rotate` | `0`/`1` (follow stroke direction) |
| `23` | `velocity` | `0..100` % velocity dynamics |
| `24` | `taper_in` | `0..500` px |
| `25` | `taper_out` | `0..500` px |
| `26` | `fade` | `0`=off, `1..5000` px |
| `27` | `size_jitter` | `0..100` % |
| `28` | `angle_jitter` | `0..360` ° |
| `29` | `opacity_jitter` | `0..100` % |
| `30` | `color_jitter` | `0..100` % |
| `31` | `dab_blend` | `0`=normal, `1`=multiply, `2`=screen, `3`=overlay, `4`=dodge, `5`=add |
| `32` | `subpixel` | `0`/`1` |
| `33` | `depletion` | `0..100` % |
| `34` | `color_pickup` | `0..100` % |
| `39` | `pressure_size` | `0`/`1` |
| `40` | `pressure_flow` | `0`/`1` |
| `41` | `tilt_angle` | `0`/`1` |
| `42` | `buildup` | `0`=opacity ceiling, `1`=continuous accumulation |
| `50` | `water` | `0..100` % |
| `51` | `bleed` | `0..100` % |
| `52` | `granulation` | `0..100` % |
| `53` | `fringe` | `0..100` % (coffee-ring edge darkening) |
| `54` | `pigment_mode` | `0`=digital RGB, `1`=subtractive pigment |
| `55` | `impasto` | `0..100` % 3D relief thickness |
| `56` | `drying_rate` | `0..100` % |
| `57` | `tex_scale_with_size` | `0`=fixed, `1`=scale with brush size |

### 10.2 Realism Parameters (20)

Shared across parametric and compatible engines via `esenho.brush.setParam(id, value)` (IDs `58..77`).

| ID | Key | Label (verbatim) | Group | Range | Default |
| ---: | --- | --- | --- | --- | --- |
| `58` | `realism_flexibility` | Flexibilidade da ponta | Ponta | `0..100%` | `0` |
| `59` | `realism_recovery` | Atraso da deformação | Ponta | `0..100%` | `0` |
| `60` | `realism_bristle_count` | Quantidade de cerdas | Cerdas | `0..48` | `0` |
| `61` | `realism_bristle_spread` | Separação das cerdas | Cerdas | `0..100%` | `0` |
| `62` | `realism_bristle_irregularity` | Irregularidade das cerdas | Cerdas | `0..100%` | `0` |
| `63` | `realism_size_variation` | Variação contínua de tamanho | Variação contínua | `0..100%` | `0` |
| `64` | `realism_flow_variation` | Variação contínua de fluxo | Variação contínua | `0..100%` | `0` |
| `65` | `realism_pigment_variation` | Variação contínua de pigmento | Variação contínua | `0..100%` | `0` |
| `66` | `realism_variation_length` | Comprimento da variação | Variação contínua | `1..200px` | `40` |
| `67` | `realism_paper_response` | Resposta ao relevo do papel | Papel e atrito | `0..100%` | `0` |
| `68` | `realism_paper_depth` | Profundidade do papel | Papel e atrito | `0..100%` | `0` |
| `69` | `realism_friction` | Atrito e arraste | Papel e atrito | `0..100%` | `0` |
| `70` | `realism_deposition_profile` | Perfil de deposição | Deposição e desgaste | `0..4` | `0` Options: 0=Uniforme, 1=Centro carregado, 2=Bordas carregadas, 3=Ponta dividida, 4=Irregular orgânico. |
| `71` | `realism_deposition_strength` | Intensidade do perfil | Deposição e desgaste | `0..100%` | `0` |
| `72` | `realism_tip_wear` | Desgaste da ponta | Deposição e desgaste | `0..100%` | `0` |
| `73` | `realism_pressure_size` | Curva de pressão: tamanho | Pressão independente | `25..300%` | `100` |
| `74` | `realism_pressure_flow` | Curva de pressão: fluxo | Pressão independente | `25..300%` | `100` |
| `75` | `realism_pressure_opacity` | Curva de pressão: opacidade | Pressão independente | `25..300%` | `100` |
| `76` | `realism_pressure_deformation` | Curva de pressão: deformação | Pressão independente | `25..300%` | `100` |
| `77` | `realism_pressure_opacity_enabled` | Pressão controla opacidade | Pressão independente | `0..1` | `0` (toggle) |

### 10.3 Curated Brush Presets (79)

All built-in presets run on the `parametric` engine. Select with `esenho.brush.selectPreset("<id>")`.

| ID | Name | Category | Shape | Size | Opacity | Flow | Spacing | Texture | Flags | Description |
| --- | --- | --- | --- | ---: | ---: | ---: | ---: | --- | --- | --- |
| `pencil` | HB Pencil | sketch | `circle` | 4 | 88% | 48% | 4% | `none` | — | Versatile graphite pencil with organic paper tooth bite and tilt shading |
| `soft_pencil` | 6B Graphite | sketch | `charcoal` | 9 | 85% | 55% | 5% | `none` | — | Dark soft graphite stick with deep tooth bite, tilt shading and grit jitter |
| `mech_pencil` | 0.5mm Mechanical | sketch | `circle` | 2 | 98% | 65% | 3% | `none` | — | Crisp 0.5mm technical draft pencil for fine details and clean hatching |
| `blue_pencil` | Blue Col-Erase | sketch | `circle` | 5 | 68% | 48% | 4% | `none` | — | Classic non-photo blue animation sketching pencil with multiply overlay |
| `conte` | Conté Sanguine | sketch | `square` | 14 | 85% | 58% | 5% | `none` | — | Traditional French conté crayon with dry mineral bite and edge drag |
| `washi_sketch` | Washi Graphite | sketch | `bristle` | 7 | 80% | 52% | 5% | `none` | — | Organic handmade Japanese washi paper grain sketching with fibrous tooth |
| `studio_inker` | Studio Inker | ink | `round` | 6 | 100% | 100% | 3% | `none` | — | Smooth studio inker with streamline curve stabilization and tapered ends |
| `inker` | Studio Inker | ink | `circle` | 6 | 100% | 100% | 3% | `none` | — | Smooth studio inker with streamline curve stabilization and tapered ends |
| `gpen` | Manga G-Pen | ink | `circle` | 8 | 100% | 100% | 3% | `none` | — | Dynamic mangaka dip nib with extreme pressure flare and velocity sensitivity |
| `dry_ink` | Dry Ink | ink | `dry_brush` | 12 | 92% | 85% | 4% | `none` | — | Textured dry brush ink with bristle scrape tooth and trajectory tracking |
| `fountain` | Calligraphy Chisel | ink | `chisel` | 10 | 100% | 100% | 2% | `none` | — | Traditional 45-degree edged chisel nib for blackletter and italic calligraphy |
| `brush_pen` | Brush Pen | ink | `dagger` | 16 | 95% | 95% | 4% | `none` | — | Flexible Japanese fude calligraphy brush pen with speed and pressure dynamics |
| `precision_liner` | Precision Technical Liner | ink | `circle` | 4 | 100% | 100% | 2% | `none` | — | Streamline stabilizer for pixel-perfect lineart without wobbles |
| `solid_vector` | Solid Vector (Clean Line) | ink | `round` | 3 | 100% | 100% | 1% | `none` | — | Crisp uniform vector-compatible outline stroke with zero jitter |
| `oil_impasto` | Oil Impasto Knife | paint | `chisel` | 28 | 100% | 90% | 4% | `none` | pigment, impasto:45, wet:28 | Thick 3D paint relief ridges with directional lighting and physical pigment mixing |
| `oil` | Classic Oil Paint | paint | `fan` | 28 | 100% | 95% | 5% | `none` | pigment, impasto:28, wet:38 | Luminous oil paint blending on primed linen canvas with subtle impasto |
| `acrylic` | Wet Acrylic | paint | `bristle` | 24 | 98% | 95% | 4% | `none` | pigment, wet:24 | Rich bristle acrylic with active color pickup, smooth wet blending and subtle linen grain |
| `wet_acrylic` | Wet Acrylic Paint | paint | `bristle` | 32 | 95% | 90% | 4% | `none` | pigment, smudge:25, wet:38 | Creamy wet acrylic with bristle tip definition and responsive color blending |
| `gouache` | Matte Gouache | paint | `circle` | 20 | 100% | 88% | 4% | `none` | pigment, wet:18 | Opaque physical matte gouache with subtractive pigment mixing and velvety paper finish |
| `palette_knife` | Palette Knife | paint | `chisel` | 32 | 100% | 100% | 5% | `none` | pigment, impasto:55, wet:30 | Angular painting knife for bold directional impasto planes and clean scraping |
| `watercolor` | Watercolor Wash | paint | `circle` | 36 | 38% | 30% | 5% | `none` | pigment, water:75, wet:80 | Translucent watery wash with organic bleeding, edge fringe and subtractive pigment mixing |
| `watercolor_granulating` | Granulating Ultramarine Wash | paint | `circle` | 42 | 42% | 34% | 5% | `none` | pigment, water:80 | Heavy physical pigment settling into paper texture valleys with vivid edge darkening |
| `wet_on_wet_bloom` | Wet-on-Wet Bloom | paint | `circle` | 50 | 30% | 28% | 6% | `none` | pigment, water:95 | Intense water saturation that blooms and diffuses deeply into pre-existing wet areas |
| `sumie_wash` | Sumi-e Ink Wash | paint | `circle` | 32 | 48% | 38% | 4% | `none` | water:70 | Traditional East Asian ink wash with water diffusion across rice paper fibers |
| `clear_water_wash` | Clear Water Wash | paint | `circle` | 48 | 0% | 100% | 5% | `none` | water:100 | Pure water wash with zero pigment to wet the paper for wet-on-wet techniques |
| `marker` | Art Marker (Copic Style) | marker | `chisel` | 26 | 55% | 65% | 4% | `none` | pigment | Chisel alcohol art marker with authentic multiply layer stacking and subtle fiber bleed |
| `brush_marker` | Brush Marker | marker | `oval` | 18 | 60% | 70% | 4% | `none` | — | Flexible brush-tip alcohol marker for dynamic blending, shading and illustration |
| `highlighter` | Fluo Highlighter | marker | `chisel` | 38 | 28% | 100% | 4% | `none` | — | Wide chisel fluorescent highlighter with transparent multiply ink |
| `charcoal` | Vine Charcoal | charcoal | `charcoal` | 24 | 80% | 42% | 7% | `none` | — | Soft willow vine charcoal with expressive paper tooth drag and tilt shading |
| `hard_charcoal` | Compressed Charcoal | charcoal | `square` | 14 | 95% | 65% | 5% | `none` | — | Intense deep black compressed charcoal stick for crisp dark shadows |
| `pastel` | Chalk Pastel | charcoal | `charcoal` | 20 | 90% | 68% | 6% | `none` | — | Dry powdery chalk pastel settling into irregular fine paper tooth |
| `charcoal_soft` | Soft Charcoal Grit | charcoal | `charcoal` | 28 | 85% | 48% | 8% | `none` | — | Expressive soft charcoal grit with responsive pressure flow and tilt angle |
| `soft_airbrush` | Soft Airbrush | airbrush | `soft_round` | 55 | 70% | 12% | 4% | `none` | — | Radial feathered airbrush with continuous density buildup and subtle micro-grain |
| `airbrush` | Soft Airbrush | airbrush | `soft_round` | 55 | 70% | 12% | 4% | `none` | — | Radial feathered airbrush with continuous density buildup and subtle micro-grain |
| `hard_airbrush` | Flow Airbrush | airbrush | `soft_round` | 36 | 80% | 22% | 4% | `none` | — | Focused airbrush nozzle with speed and pressure dynamics for controlled shading |
| `spray` | Aerosol Spray | airbrush | `splatter` | 48 | 75% | 28% | 20% | `none` | — | Dispersed aerosol spray can with random droplet splatters and grain dispersion |
| `pixel` | Pixel Pencil | fx | `square` | 1 | 100% | 100% | 100% | `none` | — | 1px aliased precision pencil for pixel art, icon design and sprite work |
| `halftone` | Manga Screentone 60L | fx | `circle` | 36 | 100% | 100% | 5% | `manga_dots (grain 0)` | — | Authentic fixed-pitch manga screentone 60L dot screen with pressure flow shading |
| `crosshatch` | Crosshatch Shading | fx | `circle` | 36 | 100% | 100% | 5% | `crosshatch_fine (grain 0)` | — | Fine vintage crosshatch pen shading for comics, editorial art and engraving |
| `neon_glow` | Neon Glow / Laser | fx | `soft_round` | 32 | 90% | 85% | 4% | `none` | — | Luminous additive glow brush for lasers, magic spell effects and cyber neon highlights |
| `paper_texture` | Paper Grain Brush | texture | `circle` | 28 | 85% | 90% | 6% | `paper (grain 65)` | — | Textured brush with natural paper pulp grain |
| `canvas_texture` | Canvas Weave Brush | texture | `circle` | 32 | 90% | 95% | 6% | `canvas (grain 55)` | — | Textured brush with woven artist canvas surface |
| `sponge_fx` | Sea Sponge Porous | texture | `splatter` | 44 | 80% | 75% | 14% | `sponge (grain 0)` | — | Porous natural sea sponge for foliage, rock moss and organic decorative textures |
| `grunge_distress` | Grunge Distress | texture | `splatter` | 45 | 85% | 80% | 10% | `grunge (grain 8)` | — | Heavy weathering, distress grit and chipped paint overlay texture |
| `stucco_plaster` | Stucco Plaster Wall | texture | `square` | 40 | 85% | 80% | 8% | `rough_plaster (grain 0)` | — | Textured masonry plaster wall and architectural stucco plaster finish |
| `tree_bark_brush` | Tree Bark Grain | texture | `dry_brush` | 38 | 90% | 85% | 8% | `bark (grain 0)` | — | Rough organic furrowed tree bark grain with trajectory tracking |
| `cracked_mud` | Cracked Mud Earth | texture | `circle` | 42 | 92% | 95% | 9% | `cracked_earth (grain 0)` | — | Dry polygonal lakebed mud and baked clay crack fissures |
| `vintage_engraving` | Vintage Engraving | texture | `oval` | 35 | 100% | 100% | 5% | `engraving_lines (grain 0)` | — | Classic copperplate and woodcut parallel engraving lines for vintage illustration |
| `smudge` | Finger Smudge | blend | `soft_round` | 32 | 100% | 100% | 4% | `none` | smudge:45 | Soft fingertip smudging of existing pigment without adding a surface pattern |
| `blend` | Paint Blender | blend | `circle` | 28 | 100% | 100% | 4% | `none` | smudge:55, wet:85 | Colorless oily paint blender for smoothing gradient transitions on canvas |
| `rake_blend` | Bristle Smear | blend | `rake` | 34 | 100% | 100% | 4% | `none` | smudge:55 | Multi-strand bristle rake for painterly dry brush smearing and scraping |
| `hard_eraser` | Vinyl Eraser | eraser | `circle` | 18 | 100% | 100% | 3% | `none` | eraser | Sharp clean vinyl eraser for crisp deletions, cutouts and precise highlights |
| `soft_eraser` | Kneaded Eraser | eraser | `soft_round` | 34 | 45% | 25% | 4% | `none` | eraser | Soft malleable kneaded rubber eraser for gentle tone lifting and soft highlights |
| `textured_eraser` | Grunge Eraser | eraser | `splatter` | 28 | 100% | 75% | 8% | `none` | eraser | Organic textured eraser for weathering, distressing, chalk lifting and scuff marks |
| `tech_pen` | Technical Pen | sketch | `circle` | 2 | 100% | 100% | 2% | `none` | — | Uniform technical drafting pen with high smoothing for blueprints and schematics |
| `airbrush_continuous` | Continuous Airbrush | airbrush | `circle` | 48 | 45% | 50% | 5% | `none` | — | Continuous time-based airbrush spray with soft radial falloff and buildup |
| `calligraphy_chisel_dyn` | Calligraphy Chisel | ink | `chisel` | 20 | 100% | 100% | 4% | `none` | — | Elliptical chisel calligraphy nib with pressure response and tilt angle |
| `streamline_inker_dyn` | Streamline Inker | ink | `circle` | 10 | 100% | 100% | 3% | `none` | — | Stabilized lineart inker for clean comic inks with smooth entry taper |
| `charcoal_expressive_dyn` | Expressive Charcoal | charcoal | `charcoal` | 26 | 90% | 85% | 6% | `none` | — | Speed- and pressure-reactive charcoal stick with textured paper tooth |
| `wet_acrylic_smudge` | Wet Acrylic Smudge | paint | `circle` | 36 | 95% | 85% | 5% | `none` | smudge:75, wet:70 | Wet acrylic pigment drag and smear blending with pressure response |
| `salt_bloom_wash` | Salt Bloom Wash | paint | `soft_round` | 48 | 55% | 35% | 8% | `salt_bloom (grain 0)` | pigment, water:85 | Decorative watercolor wash with crystalline salt bloom patterns and drying rings |
| `wood_grain` | Wood Grain | texture | `circle` | 38 | 80% | 85% | 7% | `wood (grain 0)` | — | Seamless natural timber and wood grain surface with directional flow |
| `sandpaper_grit` | Sandpaper Grit | texture | `charcoal` | 30 | 90% | 85% | 8% | `sandpaper (grain 0)` | — | Abrasive mineral sandpaper tooth for coarse dry shading and grit textures |
| `crackle_fissure` | Crackle Fissure | texture | `circle` | 40 | 90% | 90% | 10% | `crackle (grain 0)` | — | Weathered antique varnish crackle and baked ceramic porcelain crazing |
| `marble_veins` | Marble Veins | texture | `circle` | 36 | 75% | 75% | 6% | `marble (grain 0)` | — | Organic metamorphic stone and polished marble mineral veins |
| `denim_fabric` | Denim Twill Fabric | texture | `circle` | 34 | 90% | 90% | 6% | `denim (grain 0)` | — | Diagonal 2/1 twill weave denim cloth textile surface texture |
| `real_flex_ink` | Pena Flexível | ink | `circle` | 12 | 95% | 85% | 4% | `none` | — | Pena elástica com abertura por pressão e recuperação gradual da ponta. |
| `real_sable_wash` | Aquarela de Marta | paint | `soft_round` | 42 | 65% | 35% | 4% | `none` | pigment, water:65, wet:15 | Cerdas suaves, carga variável e contato com papel sensível à pressão e água. |
| `real_dry_bristle` | Cerdas Secas | paint | `circle` | 30 | 90% | 85% | 4% | `none` | — | Cerdas separadas e irregulares com falhas contínuas ao longo do traço. |
| `real_conte_relief` | Conté sobre Papel Rugoso | sketch | `square` | 18 | 90% | 65% | 4% | `none` | — | Pigmento seco que alcança o relevo do papel conforme a pressão. |
| `real_charcoal_worn` | Carvão Desgastável | sketch | `circle` | 22 | 85% | 65% | 4% | `none` | — | Carvão que perde definição e ganha uma face larga durante o uso. |
| `real_edge_marker` | Marcador com Bordas Carregadas | ink | `circle` | 24 | 75% | 85% | 4% | `none` | — | Deposição concentrada nas bordas com pequenas variações contínuas. |
| `real_split_nib` | Pena de Ponta Dividida | ink | `circle` | 16 | 98% | 85% | 4% | `none` | — | Ponta dividida com deformação elástica e duas faixas de deposição. |
| `real_organic_gouache` | Guache Orgânico | paint | `circle` | 32 | 95% | 85% | 4% | `none` | pigment, impasto:12 | Guache com distribuição irregular de pigmento e marcas de cerdas. |
| `curves_ink_s` | Pena · Pressão em S | ink | `circle` | 22 | 95% | 85% | 4% | `none` | — | Uma curva em S abre a ponta e outra curva suaviza a flexibilidade conforme a pressão. |
| `curves_distance_ribbon` | Fita · Ondulação por Distância | paint | `circle` | 24 | 95% | 85% | 4% | `none` | — | A distância repete a ondulação da largura e alterna o perfil de deposição em patamares. |
| `curves_speed_dry` | Seco · Velocidade | paint | `circle` | 28 | 95% | 80% | 4% | `none` | — | A mesma curva inversa reduz tamanho e fluxo ao acelerar o gesto. |
| `curves_tilt_charcoal` | Carvão · Inclinação | sketch | `circle` | 22 | 95% | 75% | 4% | `none` | — | A inclinação amplia a marca e achata sua face com duas respostas reutilizáveis. |
| `curves_time_airbrush` | Aerógrafo · Pulso Temporal | airbrush | `circle` | 36 | 95% | 50% | 4% | `none` | — | Fluxo pulsante e opacidade ondulante por tempo, inclusive ao segurar a ponta parada. |

### 10.4 Native / Studio / WASM Brushes (106)

Select with `esenho.brush.select("<id>")` and tweak via `esenho.brush.setPluginParam(<index>, <value>)` (or load as `.wasm` from `bin/wasm-plugins/brushes/<id>.wasm` after `make wasm-plugins`).

| ID | Title | Category | Spacing | ABI | Plugin Params (`index:name`) |
| --- | --- | --- | ---: | --- | --- |
| `aurora_borealis` | Aurora Borealis Curtains | Atmospheric | 0.05 | v1 dab | `0:Curtain Height` [id=Curtain Height] (20..150px, default 80), `1:Solar Wind Flutter` [id=Solar Wind Flutter] (10..100%, default 60), `2:Nitrogen Violet` [id=Nitrogen Violet] (0..100%, default 50), `3:Ray Density` [id=Ray Density] (10..100%, default 75) |
| `ballpoint_pen` | Caneta esferográfica | Inking | 0.06 | v1 dab | `0:Fluxo` [id=Fluxo] (0..100%, default 80), `1:Falhas da esfera` [id=Falhas da esfera] (0..100%, default 46), `2:Estrias` [id=Estrias] (0..100%, default 72), `3:Acúmulo` [id=Acúmulo] (0..100%, default 39) |
| `bioluminescence_jellyfish` | Bioluminescent Medusa | Abyssal Bio | 0.06 | v1 dab | `0:Tentacle Length` [id=Tentacle Length] (20..150px, default 70), `1:Luciferin Glow` [id=Luciferin Glow] (20..100%, default 85), `2:Bell Undulation` [id=Bell Undulation] (10..100%, default 60), `3:Umbrella Clarity` [id=Umbrella Clarity] (20..100%, default 75) |
| `biomimetic_gecko_setae` | Gecko Adhesion Setae | Biomimetics | 0.05 | v1 dab | `0:Setae Density` [id=Setae Density] (20..100%, default 75), `1:Spatula Spread` [id=Spatula Spread] (10..100%, default 60), `2:Adhesion Grip` [id=Adhesion Grip] (20..100%, default 85), `3:Shear Rake Angle` [id=Shear Rake Angle] (0..60deg, default 30) |
| `blending_stump` | Esfuminho | Sketch | 0.06 | v1 dab | `0:Intensidade` [id=Intensidade] (0..100%, default 69), `1:Coleta` [id=Coleta] (0..100%, default 76), `2:Retenção` [id=Retenção] (0..100%, default 71) |
| `bristle_oil` | Bristle Oil Paint | Paint | 0.03 | v1 dab | `0:Bristle Count` [id=Bristle Count] (6..32bristles, default 18), `1:Depletion Rate` [id=Depletion Rate] (0..100%, default 35), `2:Wet Color Mix` [id=Wet Color Mix] (0..100%, default 40), `3:Stiffness` [id=Stiffness] (10..100%, default 60) |
| `calligraphy_cap` | Spray caligráfico | Airbrush | 0.05 | v1 dab | `0:Vazão` [id=Vazão] (0..100%, default 94), `1:Distância` [id=Distância] (0..100%, default 86), `2:Névoa` [id=Névoa] (0..100%, default 45), `3:Gotículas` [id=Gotículas] (0..100%, default 59), `4:Ângulo` [id=Ângulo] (0..180°, default 130), `5:Abertura do leque` [id=Abertura do leque] (8..80%, default 25) |
| `calligraphy_ribbon` | Calligraphy Ribbon Nib | Inking | 0.04 | v1 dab | `0:Nib Angle` [id=Nib Angle] (0..180deg, default 45), `1:Flatness` [id=Flatness] (50..98%, default 85), `2:Ink Flow` [id=Ink Flow] (20..100%, default 90), `3:Follow Stroke (0=off, 1=on)` [id=Follow Stroke (0=off, 1=on)] (0..1, default 0) |
| `caustic_water_sunlight` | Underwater Sun Caustics | Aquatic | 0.05 | v1 dab | `0:Wave Frequency` [id=Wave Frequency] (20..120%, default 60), `1:Focus Sharpness` [id=Focus Sharpness] (20..100%, default 75), `2:Prism Dispersion` [id=Prism Dispersion] (0..100%, default 65), `3:Deep Water Attenuation` [id=Deep Water Attenuation] (10..100%, default 70) |
| `cellular_automata_brians_brain` | Brian's Brain Automaton | Complexity | 0.05 | v1 dab | `0:Simulation Steps` [id=Simulation Steps] (1..5gen, default 2), `1:Spark Injection` [id=Spark Injection] (10..100%, default 75), `2:Firing Glow` [id=Firing Glow] (20..100%, default 90), `3:Refractory Hue` [id=Refractory Hue] (0..100%, default 50) |
| `charcoal_chalk` | Charcoal & Rough Chalk | Sketch | 0.05 | v1 dab | `0:Paper Roughness` [id=Paper Roughness] (20..100%, default 65), `1:Grain Cell Scale` [id=Grain Cell Scale] (1..4px, default 2), `2:Valley Penetration` [id=Valley Penetration] (20..100%, default 80), `3:Crumble Texture` [id=Crumble Texture] (0..100%, default 30) |
| `chisel_marker` | Marcador chanfrado a álcool | Paint | 0.06 | v1 dab | `0:Fluxo de tinta` [id=Fluxo de tinta] (0..100%, default 79), `1:Ângulo da ponta` [id=Ângulo da ponta] (0..180°, default 145), `2:Espessura da ponta` [id=Espessura da ponta] (8..60%, default 25), `3:Absorção do papel` [id=Absorção do papel] (0..100%, default 62), `4:Fibras do feltro` [id=Fibras do feltro] (0..100%, default 20), `5:Desgaste da carga` [id=Desgaste da carga] (0..100%, default 12) |
| `chromatic_holo_warp` | Molten Mercury Holograph | Optics & Liquid | 0.05 | v1 dab | `0:Molten Smear` [id=Molten Smear] (0..100%, default 70), `1:Chromatic Aberration` [id=Chromatic Aberration] (0..100%, default 60), `2:Holo Iridescence` [id=Holo Iridescence] (0..100%, default 80), `3:Metallic Specular` [id=Metallic Specular] (0..100%, default 75) |
| `colored_pencil` | Layered Colored Pencil | Sketch | 0.07 | v1 dab | `0:Paper Tooth` [id=Paper Tooth] (0..100%, default 45), `1:Pigment Load` [id=Pigment Load] (0..100%, default 72), `2:Point Hardness` [id=Point Hardness] (0..100%, default 35), `3:Paper Grain Scale` [id=Paper Grain Scale] (1..8px, default 2) |
| `crystal_birefringence_calcite` | Calcite Double Refraction | Mineral Optics | 0.05 | v1 dab | `0:Ray Split Distance` [id=Ray Split Distance] (2..30px, default 12), `1:Optic Axis Angle` [id=Optic Axis Angle] (0..180deg, default 45), `2:Polarization Split` [id=Polarization Split] (10..100%, default 80), `3:Cleavage Gloss` [id=Cleavage Gloss] (10..100%, default 65) |
| `crystal_growth_dendrite` | Hexagonal Ice Dendrite | Crystalline | 0.06 | v1 dab | `0:Branch Density` [id=Branch Density] (2..8axes, default 5), `1:Facet Sharpness` [id=Facet Sharpness] (10..100%, default 65), `2:Ice Opacity` [id=Ice Opacity] (20..100%, default 85), `3:Prism Shimmer` [id=Prism Shimmer] (0..100%, default 70) |
| `dip_pen` | Flexible Dip Pen | Inking | 0.04 | v1 dab | `0:Ink Flow` [id=Ink Flow] (0..100%, default 85), `1:Nib Angle` [id=Nib Angle] (0..180deg, default 45), `2:Nib Flexibility` [id=Nib Flexibility] (0..100%, default 70), `3:Paper Feathering` [id=Paper Feathering] (0..100%, default 18) |
| `double_load` | Pincel de carga dupla | Paint | 0.05 | v1 dab | `0:Carga de tinta` [id=Carga de tinta] (0..100%, default 96), `1:Flexibilidade` [id=Flexibilidade] (0..100%, default 42), `2:Separação das cerdas` [id=Separação das cerdas] (0..100%, default 32), `3:Ângulo` [id=Ângulo] (0..180°, default 110), `4:Segunda cor · R` [id=Segunda cor · R] (0..255, default 255), `5:Segunda cor · G` [id=Segunda cor · G] (0..255, default 181), `6:Segunda cor · B` [id=Segunda cor · B] (0..255, default 49), `7:Transição` [id=Transição] (0..100%, default 46) |
| `dragon_scale_armor` | Dragon Scale Armor | Creature FX | 0.05 | v1 dab | `0:Scale Pitch` [id=Scale Pitch] (6..28px, default 12), `1:3D Relief Depth` [id=3D Relief Depth] (20..100%, default 75), `2:Dorsal Ridge` [id=Dorsal Ridge] (10..100%, default 70), `3:Reptilian Sheen` [id=Reptilian Sheen] (10..100%, default 60) |
| `dry_flat_brush` | Dry Bristle Brush | Paint | 0.07 | v1 dab | `0:Paint Load` [id=Paint Load] (0..100%, default 80), `1:Bristle Separation` [id=Bristle Separation] (0..100%, default 65), `2:Color Pickup` [id=Color Pickup] (0..100%, default 12), `3:Paint Depletion` [id=Paint Depletion] (0..100%, default 55) |
| `dry_marker` | Marcador de feltro seco | Paint | 0.06 | v1 dab | `0:Fluxo de tinta` [id=Fluxo de tinta] (0..100%, default 90), `1:Ângulo da ponta` [id=Ângulo da ponta] (0..180°, default 160), `2:Espessura da ponta` [id=Espessura da ponta] (8..60%, default 21), `3:Absorção do papel` [id=Absorção do papel] (0..100%, default 16), `4:Fibras do feltro` [id=Fibras do feltro] (0..100%, default 88), `5:Desgaste da carga` [id=Desgaste da carga] (0..100%, default 78) |
| `drying_pigment` | Drying Pigment | Paint Physics | 0.05 | v1 dab | `0:Drying Texture` [id=Drying Texture] (0..100%, default 65), `1:Edge Deposit` [id=Edge Deposit] (0..100%, default 72), `2:Paper Grain` [id=Paper Grain] (0..100%, default 42), `3:Pigment Load` [id=Pigment Load] (10..100%, default 78) |
| `electric_discharge_kirlian` | Kirlian Corona Bio-Aura | Bio-Electrical | 0.05 | v1 dab | `0:Corona Reach` [id=Corona Reach] (10..120%, default 65), `1:Streamer Density` [id=Streamer Density] (20..100%, default 75), `2:Ozone Violet Glow` [id=Ozone Violet Glow] (20..100%, default 85), `3:Spark Energy` [id=Spark Energy] (20..100%, default 80) |
| `fat_cap` | Spray Fat Cap | Airbrush | 0.07 | v1 dab | `0:Vazão` [id=Vazão] (0..100%, default 100), `1:Distância` [id=Distância] (0..100%, default 97), `2:Névoa` [id=Névoa] (0..100%, default 58), `3:Gotículas` [id=Gotículas] (0..100%, default 74) |
| `felt_marker` | Translucent Chisel Marker | Paint | 0.08 | v1 dab | `0:Ink Flow` [id=Ink Flow] (0..100%, default 70), `1:Nib Angle` [id=Nib Angle] (0..180deg, default 45), `2:Nib Width Ratio` [id=Nib Width Ratio] (10..100%, default 30), `3:Paper Feathering` [id=Paper Feathering] (0..100%, default 12) |
| `ferroelectric_domain_walls` | Ferroelectric Domain Walls | Solid State | 0.05 | v1 dab | `0:Domain Pitch` [id=Domain Pitch] (4..24px, default 10), `1:Wall Angle` [id=Wall Angle] (45..180deg, default 90), `2:Barkhausen Jitter` [id=Barkhausen Jitter] (10..100%, default 65), `3:Polarization Contrast` [id=Polarization Contrast] (20..100%, default 80) |
| `ferrofluid_magnetic` | Ferrofluid Magnetic Spikes | Magnetic Physics | 0.05 | v1 dab | `0:Magnetic Field` [id=Magnetic Field] (20..100%, default 75), `1:Spike Sharpness` [id=Spike Sharpness] (10..100%, default 80), `2:Surface Tension` [id=Surface Tension] (10..100%, default 50), `3:Metallic Specular` [id=Metallic Specular] (20..100%, default 90) |
| `fiber_optic_strands` | Illuminated Fiber Optics | Optics | 0.05 | v1 dab | `0:Fiber Count` [id=Fiber Count] (8..36fibers, default 24), `1:Core Brightness` [id=Core Brightness] (20..100%, default 90), `2:Chromatic Leakage` [id=Chromatic Leakage] (0..100%, default 65), `3:Bundle Spread` [id=Bundle Spread] (10..100%, default 70) |
| `fluid_smoke_swirl` | Navier-Stokes Fluid Swirl | Fluid Dynamics | 0.05 | v1 dab | `0:Vorticity Swirl` [id=Vorticity Swirl] (0..100%, default 65), `1:Fluid Viscosity` [id=Fluid Viscosity] (0..100%, default 20), `2:Turbulence` [id=Turbulence] (0..100%, default 50), `3:Dye Density` [id=Dye Density] (10..100%, default 80) |
| `fountain_pen` | Caneta-tinteiro | Inking | 0.05 | v1 dab | `0:Fluxo` [id=Fluxo] (0..100%, default 92), `1:Flexão da pena` [id=Flexão da pena] (0..100%, default 85), `2:Absorção` [id=Absorção] (0..100%, default 40), `3:Alimentação capilar` [id=Alimentação capilar] (0..100%, default 75), `4:Ângulo` [id=Ângulo] (0..180°, default 147) |
| `fractal_lightning` | Lichtenberg Lightning Bolt | Physical Simulation | 0.08 | v1 dab | `0:Voltage Branching` [id=Voltage Branching] (1..10depth, default 5), `1:Arc Jitter / Chaos` [id=Arc Jitter / Chaos] (10..100%, default 65), `2:Core Intensity` [id=Core Intensity] (20..100%, default 90), `3:Ground Attraction` [id=Ground Attraction] (0..100%, default 70) |
| `glitch_datamosh_matrix` | Datamosh Glitch Matrix | Digital FX | 0.06 | v1 dab | `0:Macroblock Size` [id=Macroblock Size] (4..24px, default 8), `1:Mosh Vector Drift` [id=Mosh Vector Drift] (10..100%, default 60), `2:Chroma Aberration` [id=Chroma Aberration] (0..100%, default 75), `3:Bit-Crush Quantize` [id=Bit-Crush Quantize] (0..100%, default 50) |
| `gouache_flat` | Gouache Flat Brush | Paint | 0.07 | v1 dab | `0:Paint Load` [id=Paint Load] (0..100%, default 95), `1:Bristle Separation` [id=Bristle Separation] (0..100%, default 25), `2:Color Pickup` [id=Color Pickup] (0..100%, default 18), `3:Paint Depletion` [id=Paint Depletion] (0..100%, default 18) |
| `graphite_grade` | Grafite 4H a 8B | Sketch | 0.06 | v1 dab | `0:Grafite 4H (-4) a 8B (+8)` [id=Grafite 4H (-4) a 8B (+8)] (-4..8, default 2), `1:Textura do papel` [id=Textura do papel] (0..100%, default 78), `2:Desgaste da ponta` [id=Desgaste da ponta] (0..100%, default 58), `3:Ângulo` [id=Ângulo] (0..180°, default 115) |
| `graphite_pencil` | Graphite Pencil HB–6B | Sketch | 0.07 | v1 dab | `0:Paper Tooth` [id=Paper Tooth] (0..100%, default 55), `1:Graphite Load` [id=Graphite Load] (0..100%, default 78), `2:Lead Hardness` [id=Lead Hardness] (0..100%, default 55), `3:Paper Grain Scale` [id=Paper Grain Scale] (1..8px, default 2) |
| `graphite_side` | Lápis deitado | Sketch | 0.05 | v1 dab | `0:Grafite 4H (-4) a 8B (+8)` [id=Grafite 4H (-4) a 8B (+8)] (-4..8, default 5), `1:Textura do papel` [id=Textura do papel] (0..100%, default 78), `2:Desgaste da ponta` [id=Desgaste da ponta] (0..100%, default 58), `3:Ângulo` [id=Ângulo] (0..180°, default 115) |
| `gravitational_lens_einstein` | Einstein Gravitational Lens | Relativity | 0.05 | v1 dab | `0:Einstein Radius` [id=Einstein Radius] (10..100%, default 55), `1:Mass Compactness` [id=Mass Compactness] (20..100%, default 75), `2:Photon Sphere Glow` [id=Photon Sphere Glow] (10..100%, default 80), `3:Gravitational Redshift` [id=Gravitational Redshift] (0..100%, default 65) |
| `gravity_drip` | Gravity Drip Paint | Paint Physics | 0.04 | v1 dab | `0:Drip Length` [id=Drip Length] (4..100px, default 36), `1:Gravity` [id=Gravity] (0..100%, default 85), `2:Paint Load` [id=Paint Load] (10..100%, default 72), `3:Drip Spread` [id=Drip Spread] (0..100%, default 35) |
| `height_relief` | Accumulating Height Relief | Impasto | 0.04 | v1 dab | `0:Relief Depth` [id=Relief Depth] (1..100%, default 65), `1:Sculpt Softness` [id=Sculpt Softness] (0..100%, default 48), `2:Light Direction` [id=Light Direction] (0..359deg, default 315), `3:Surface Grain` [id=Surface Grain] (0..100%, default 20) |
| `holographic_interference` | Diffraction Rainbow Foil | Optics | 0.05 | v1 dab | `0:Film Thickness` [id=Film Thickness] (20..150nm, default 65), `1:Grating Frequency` [id=Grating Frequency] (20..120%, default 70), `2:Iridescence Saturation` [id=Iridescence Saturation] (20..100%, default 85), `3:Foil Reflectivity` [id=Foil Reflectivity] (0..100%, default 60) |
| `holographic_stereogram` | Autostereogram Lenticular | Holography | 0.05 | v1 dab | `0:Lenticular Pitch` [id=Lenticular Pitch] (3..16px, default 6), `1:Parallax Disparity` [id=Parallax Disparity] (10..100%, default 70), `2:Channel Contrast` [id=Channel Contrast] (20..100%, default 80), `3:Depth Layer` [id=Depth Layer] (1..4plane, default 2) |
| `impasto_knife` | Espátula de pintura | Paint | 0.06 | v1 dab | `0:Carga de tinta` [id=Carga de tinta] (0..100%, default 72), `1:Raspagem` [id=Raspagem] (0..100%, default 65), `2:Relevo` [id=Relevo] (0..100%, default 86), `3:Ângulo` [id=Ângulo] (0..180°, default 125) |
| `impasto_oil` | Óleo com cerdas e relevo | Paint | 0.06 | v1 dab | `0:Carga de tinta` [id=Carga de tinta] (0..100%, default 92), `1:Flexibilidade` [id=Flexibilidade] (0..100%, default 61), `2:Separação das cerdas` [id=Separação das cerdas] (0..100%, default 59), `3:Mistura` [id=Mistura] (0..100%, default 55), `4:Relevo` [id=Relevo] (0..100%, default 82), `5:Cerdas` [id=Cerdas] (4..48, default 29) |
| `iridescent_soap_bubble` | Iridescent Soap Bubbles | Optics | 0.06 | v1 dab | `0:Film Iridescence` [id=Film Iridescence] (20..100%, default 85), `1:Membrane Clarity` [id=Membrane Clarity] (20..100%, default 70), `2:Specular Glint` [id=Specular Glint] (20..100%, default 80), `3:Color Rings` [id=Color Rings] (1..8bands, default 4) |
| `kneaded_eraser` | Borracha limpa-tipos | Sketch | 0.08 | v1 dab | `0:Remoção` [id=Remoção] (0..100%, default 56), `1:Textura do papel` [id=Textura do papel] (0..100%, default 74), `2:Aderência` [id=Aderência] (0..100%, default 38) |
| `lichen_symbiosis` | Symbiotic Lichen Colony | Botanical | 0.05 | v1 dab | `0:Lobe Scale` [id=Lobe Scale] (4..24px, default 10), `1:Algal Vibrance` [id=Algal Vibrance] (20..100%, default 75), `2:Apothecia Discs` [id=Apothecia Discs] (0..100%, default 50), `3:Cortex Texture` [id=Cortex Texture] (10..100%, default 65) |
| `liquid_mercury_chrome` | Molten Liquid Mercury | Fluid Metal | 0.05 | v1 dab | `0:Reflectivity` [id=Reflectivity] (30..100%, default 90), `1:Meniscus Bulge` [id=Meniscus Bulge] (10..100%, default 65), `2:Fresnel Rim` [id=Fresnel Rim] (10..100%, default 80), `3:Horizon Contrast` [id=Horizon Contrast] (10..100%, default 75) |
| `liquify_warp` | Liquify Warp | Distort | 0.05 | v1 dab | `0:Mode (0:Push 1:Bloat 2:Pinch 3:CW 4:CCW)` [id=Mode (0:Push 1:Bloat 2:Pinch 3:CW 4:CCW)] (0..4, default 0), `1:Strength` [id=Strength] (5..100%, default 55), `2:Falloff` [id=Falloff] (10..100%, default 70), `3:Pressure Sensitivity` [id=Pressure Sensitivity] (0..1, default 1) |
| `magma_crust_tectonic` | Volcanic Magma Fissures | Geology | 0.05 | v1 dab | `0:Fissure Width` [id=Fissure Width] (20..100%, default 60), `1:Magma Heat` [id=Magma Heat] (20..100%, default 85), `2:Crust Roughness` [id=Crust Roughness] (10..100%, default 70), `3:Glow Radiance` [id=Glow Radiance] (10..100%, default 75) |
| `magnetohydrodynamic_dynamo` | Planetary Geodynamo Plasma | Geophysics | 0.05 | v1 dab | `0:Helical Columns` [id=Helical Columns] (1..8coils, default 4), `1:Magnetic Flux Density` [id=Magnetic Flux Density] (20..100%, default 75), `2:Toroidal Field Mix` [id=Toroidal Field Mix] (10..90%, default 60), `3:Induction Radiance` [id=Induction Radiance] (20..100%, default 85) |
| `metamaterial_invisibility` | Metamaterial Invisibility Cloak | Metamaterials | 0.05 | v1 dab | `0:Cloaking Radius` [id=Cloaking Radius] (20..100%, default 65), `1:Negative Index N` [id=Negative Index N] (10..100%, default 75), `2:Evanescent Glow` [id=Evanescent Glow] (10..100%, default 80), `3:Transmittance` [id=Transmittance] (30..100%, default 90) |
| `meteor_shower_bolide` | Hypersonic Meteor Bolide | Astronomy | 0.05 | v1 dab | `0:Ionization Trail` [id=Ionization Trail] (20..150px, default 75), `1:Fireball Heat` [id=Fireball Heat] (20..100%, default 90), `2:Spallation Sparks` [id=Spallation Sparks] (10..100%, default 65), `3:Shock Cone Width` [id=Shock Cone Width] (10..100%, default 60) |
| `moire_interference_silk` | Woven Silk Moiré Waves | Textiles | 0.05 | v1 dab | `0:Weave Pitch` [id=Weave Pitch] (2..10px, default 4), `1:Twist Angle` [id=Twist Angle] (1..25deg, default 8), `2:Silk Luster` [id=Silk Luster] (20..100%, default 85), `3:Moiré Contrast` [id=Moiré Contrast] (20..100%, default 75) |
| `mycelium_hyphae` | Bioluminescent Mycelium | Living Simulation | 0.05 | v1 dab | `0:Active Spores` [id=Active Spores] (16..64tips, default 32), `1:Chemotaxis Attraction` [id=Chemotaxis Attraction] (10..100%, default 70), `2:Branching Rate` [id=Branching Rate] (10..100%, default 60), `3:Bioluminescent Glow` [id=Bioluminescent Glow] (20..100%, default 85) |
| `nebula_stellar_birth` | Cosmic Stellar Cradle | Cosmic | 0.05 | v1 dab | `0:Gas Cloud Density` [id=Gas Cloud Density] (20..100%, default 75), `1:Dark Dust Lanes` [id=Dark Dust Lanes] (10..100%, default 60), `2:Protostar Sparks` [id=Protostar Sparks] (0..100stars, default 50), `3:O-III Teal vs H-Alpha` [id=O-III Teal vs H-Alpha] (10..100%, default 70) |
| `neon_cyber_circuit` | Cybernetic PCB Traces | Cyberpunk | 0.05 | v1 dab | `0:Trace Width` [id=Trace Width] (1..5px, default 2), `1:Via Pad Density` [id=Via Pad Density] (10..100%, default 65), `2:Neon Radiance` [id=Neon Radiance] (20..100%, default 85), `3:Grid Pitch` [id=Grid Pitch] (4..16px, default 8) |
| `neon_glow` | Neon Glow & Plasma | Special FX | 0.05 | v1 dab | `0:Core Intensity` [id=Core Intensity] (20..100%, default 80), `1:Glow Spread` [id=Glow Spread] (10..100%, default 50), `2:Additive Luminosity` [id=Additive Luminosity] (20..100%, default 75), `3:Color Saturation` [id=Color Saturation] (20..100%, default 90) |
| `origami_kaleido` | Poincare Origami Kaleidoscope | Sacred Geometry | 0.05 | v1 dab | `0:Symmetry Fold (N)` [id=Symmetry Fold (N)] (4..16folds, default 8), `1:Hyperbolic Warp` [id=Hyperbolic Warp] (0..100%, default 65), `2:Origami Crease` [id=Origami Crease] (0..90deg, default 45), `3:Crystal Bloom` [id=Crystal Bloom] (0..100%, default 70) |
| `parametric` | Paramétrico | Paint | 0.10 | v2 segment | — |
| `particle_spray` | Particle Airbrush Splatter | Airbrush | 0.05 | v1 dab | `0:Particle Density` [id=Particle Density] (10..80part, default 35), `1:Splatter Jitter` [id=Splatter Jitter] (0..100%, default 30), `2:Droplet Size` [id=Droplet Size] (1..4px, default 2), `3:Flow Accumulation` [id=Flow Accumulation] (10..100%, default 70) |
| `peacock_feather_barbules` | Peacock Feather Eyespot | Photonic Bio | 0.05 | v1 dab | `0:Eyespot Diameter` [id=Eyespot Diameter] (20..100%, default 65), `1:Barbule Density` [id=Barbule Density] (20..100%, default 75), `2:Photonic Vibrance` [id=Photonic Vibrance] (20..100%, default 85), `3:Bronze Halo` [id=Bronze Halo] (10..100%, default 70) |
| `pixel_dither` | Pixel Dither Shading | Pixel Art | 0.05 | v1 dab | `0:Pixel Grid Size` [id=grid] (1..8px, default 1), `1:Bayer Matrix (0=2x2,1=4x4,2=8x8)` [id=matrix] (0..2, default 1), `2:Density Bias` [id=Density Bias] (0..100%, default 50), `3:Contrast` [id=Contrast] (20..150%, default 100) |
| `plasma_ball_arc` | Tesla Plasma Globe | Electrical | 0.06 | v1 dab | `0:Streamer Count` [id=Streamer Count] (2..12filaments, default 6), `1:Filament Jitter` [id=Filament Jitter] (10..100%, default 70), `2:Electrode Glow` [id=Electrode Glow] (20..100%, default 85), `3:Touch Hotspot` [id=Touch Hotspot] (10..100%, default 80) |
| `poster_marker` | Marcador de cartazismo | Paint | 0.06 | v1 dab | `0:Fluxo de tinta` [id=Fluxo de tinta] (0..100%, default 100), `1:Ângulo da ponta` [id=Ângulo da ponta] (0..180°, default 168), `2:Espessura da ponta` [id=Espessura da ponta] (8..60%, default 15), `3:Absorção do papel` [id=Absorção do papel] (0..100%, default 24), `4:Fibras do feltro` [id=Fibras do feltro] (0..100%, default 10), `5:Desgaste da carga` [id=Desgaste da carga] (0..100%, default 6) |
| `powder_pastel` | Pastel seco em pó | Sketch | 0.07 | v1 dab | `0:Carga de pó` [id=Carga de pó] (0..100%, default 83), `1:Granulação` [id=Granulação] (0..100%, default 78), `2:Mistura` [id=Mistura] (0..100%, default 44), `3:Ângulo` [id=Ângulo] (0..180°, default 119) |
| `prismatic_refract_kaleidoscope` | Specular Mirror Kaleidoscope | Geometric Optics | 0.05 | v1 dab | `0:Mirror Slices` [id=Mirror Slices] (3..12folds, default 6), `1:Chamber Zoom` [id=Chamber Zoom] (50..200%, default 100), `2:Seam Bevel Glow` [id=Seam Bevel Glow] (0..100%, default 70), `3:Mirror Rotation` [id=Mirror Rotation] (0..100%, default 45) |
| `quantum_chroma_tunnel` | Quantum Event Horizon Lensing | Astrophysics VFX | 0.05 | v1 dab | `0:Singularity Mass` [id=Singularity Mass] (10..100%, default 60), `1:Accretion Plasma` [id=Accretion Plasma] (0..100%, default 80), `2:Spacetime Vortex` [id=Spacetime Vortex] (0..100%, default 70), `3:Doppler Beaming` [id=Doppler Beaming] (0..100%, default 50) |
| `quantum_probability_cloud` | Quantum Probability Orbital | Quantum Physics | 0.05 | v1 dab | `0:Orbital Type (0=s,1=p,2=d,3=hyb)` [id=Orbital Type (0=s,1=p,2=d,3=hyb)] (0..3, default 2), `1:Cloud Density` [id=Cloud Density] (20..100%, default 75), `2:Stochastic Hits` [id=Stochastic Hits] (0..100dots, default 40), `3:Phase Glow` [id=Phase Glow] (10..100%, default 80) |
| `radioactive_cloud_chamber` | Wilson Cloud Chamber | Nuclear Physics | 0.05 | v1 dab | `0:Particle Rate` [id=Particle Rate] (2..15tracks, default 6), `1:Alpha vs Beta Mix` [id=Alpha vs Beta Mix] (10..90%, default 50), `2:Vapor Density` [id=Vapor Density] (20..100%, default 80), `3:Bragg Peak Bloom` [id=Bragg Peak Bloom] (20..100%, default 75) |
| `reaction_diffusion` | Turing Reaction-Diffusion | Organic Simulation | 0.05 | v1 dab | `0:Pattern Type (0=Coral 1=Spots 2=Mitosis 3=Waves)` [id=Pattern Type (0=Coral 1=Spots 2=Mitosis 3=Waves)] (0..3mode, default 0), `1:Simulation Speed` [id=Simulation Speed] (1..10iter, default 6), `2:Pattern Scale` [id=Pattern Scale] (10..100%, default 50), `3:Seed Deposition` [id=Seed Deposition] (10..100%, default 75) |
| `rollerball_pen` | Caneta rollerball | Inking | 0.06 | v1 dab | `0:Fluxo` [id=Fluxo] (0..100%, default 88), `1:Absorção` [id=Absorção] (0..100%, default 70), `2:Textura do papel` [id=Textura do papel] (0..100%, default 18), `3:Acúmulo` [id=Acúmulo] (0..100%, default 72) |
| `sand_dune_ripples` | Desert Sand Dune Ripples | Sedimentary | 0.05 | v1 dab | `0:Ripple Pitch` [id=Ripple Pitch] (4..24px, default 10), `1:Slope Relief` [id=Slope Relief] (20..100%, default 75), `2:Grain Texture` [id=Grain Texture] (10..100%, default 60), `3:Dune Warmth` [id=Dune Warmth] (20..100%, default 80) |
| `sand_sim` | Falling Sand Physics | Special FX | 0.05 | v1 dab | `0:Grain Density` [id=Grain Density] (10..100grãos, default 50), `1:Gravity Tumble` [id=Gravity Tumble] (0..80px, default 35), `2:Shade Variation` [id=Shade Variation] (0..60%, default 25), `3:Tumble Spread` [id=Tumble Spread] (10..100%, default 40) |
| `sign_painter` | Pincel de letrista | Paint | 0.05 | v1 dab | `0:Carga de tinta` [id=Carga de tinta] (0..100%, default 96), `1:Flexibilidade` [id=Flexibilidade] (0..100%, default 67), `2:Separação das cerdas` [id=Separação das cerdas] (0..100%, default 22), `3:Ângulo` [id=Ângulo] (0..180°, default 163) |
| `skinny_cap` | Spray Skinny Cap | Airbrush | 0.05 | v1 dab | `0:Vazão` [id=Vazão] (0..100%, default 96), `1:Distância` [id=Distância] (0..100%, default 49), `2:Névoa` [id=Névoa] (0..100%, default 38), `3:Gotículas` [id=Gotículas] (0..100%, default 44) |
| `slime_mold_physarum` | Physarum Slime Bio-Network | Bio-Simulation | 0.05 | v1 dab | `0:Vein Density` [id=Vein Density] (20..100%, default 70), `1:Peristaltic Pulse` [id=Peristaltic Pulse] (10..100%, default 65), `2:Chemotactic Reach` [id=Chemotactic Reach] (10..100%, default 80), `3:Vein Viscosity` [id=Vein Viscosity] (10..100%, default 60) |
| `smoke_ring_vortex` | Toroidal Vortex Smoke Ring | Fluid Dynamics | 0.05 | v1 dab | `0:Ring Diameter` [id=Ring Diameter] (20..100%, default 60), `1:Torus Thickness` [id=Torus Thickness] (10..80%, default 35), `2:Vortex Swirl` [id=Vortex Swirl] (10..100%, default 75), `3:Dissipation` [id=Dissipation] (10..100%, default 50) |
| `soft_pastel` | Soft Pastel Stick | Sketch | 0.08 | v1 dab | `0:Paper Tooth` [id=Paper Tooth] (0..100%, default 65), `1:Chalk Load` [id=Chalk Load] (0..100%, default 90), `2:Stick Hardness` [id=Stick Hardness] (0..100%, default 20), `3:Paper Grain Scale` [id=Paper Grain Scale] (1..8px, default 3) |
| `solar_flare_prominence` | Solar Coronal Prominence | Heliophysics | 0.05 | v1 dab | `0:Loop Arch Height` [id=Loop Arch Height] (20..150px, default 80), `1:Plasma Heat` [id=Plasma Heat] (20..100%, default 90), `2:Flux Filaments` [id=Flux Filaments] (2..12tubes, default 6), `3:Footpoint Kernel` [id=Footpoint Kernel] (20..100%, default 85) |
| `sonoluminescence_bubble` | Sonoluminescence Flash | Acousto-Optics | 0.05 | v1 dab | `0:Acoustic Frequency` [id=Acoustic Frequency] (20..120%, default 60), `1:Flash Brilliance` [id=Flash Brilliance] (20..100%, default 90), `2:Bubble Density` [id=Bubble Density] (10..100%, default 50), `3:Shock Rings` [id=Shock Rings] (10..100%, default 70) |
| `soundwave_cymatics` | Chladni Acoustic Cymatics | Acoustics | 0.05 | v1 dab | `0:Harmonic Mode M` [id=Harmonic Mode M] (1..8mode, default 3), `1:Harmonic Mode N` [id=Harmonic Mode N] (1..8mode, default 5), `2:Nodal Sharpness` [id=Nodal Sharpness] (20..100%, default 80), `3:Plate Damping` [id=Plate Damping] (10..100%, default 65) |
| `studio_airbrush` | Aerógrafo profissional | Airbrush | 0.04 | v1 dab | `0:Vazão` [id=Vazão] (0..100%, default 62), `1:Distância` [id=Distância] (0..100%, default 90), `2:Névoa` [id=Névoa] (0..100%, default 38), `3:Gotículas` [id=Gotículas] (0..100%, default 14) |
| `sumi_ink` | Sumi-e de cerdas | Inking | 0.04 | v1 dab | `0:Carga de tinta` [id=Carga de tinta] (0..100%, default 88), `1:Flexibilidade` [id=Flexibilidade] (0..100%, default 85), `2:Separação das cerdas` [id=Separação das cerdas] (0..100%, default 52), `3:Desgaste da carga` [id=Desgaste da carga] (0..100%, default 72), `4:Dispersão` [id=Dispersão] (0..100%, default 68) |
| `superfluid_helium_vortices` | Superfluid Quantum Vortices | Quantum Fluid | 0.05 | v1 dab | `0:Vortex Lattice Pitch` [id=Vortex Lattice Pitch] (6..28px, default 12), `1:Singularity Sharpness` [id=Singularity Sharpness] (20..100%, default 85), `2:Quantum Circulation` [id=Quantum Circulation] (10..100%, default 70), `3:Condensate Coherence` [id=Condensate Coherence] (20..100%, default 80) |
| `supernova_shockwave` | Supernova Shockwave | Astrophysics | 0.06 | v1 dab | `0:Shock Sharpness` [id=Shock Sharpness] (20..100%, default 80), `1:RT Instability Fingers` [id=RT Instability Fingers] (4..24lobes, default 12), `2:Ejecta Turbulence` [id=Ejecta Turbulence] (10..100%, default 65), `3:Synchrotron Glow` [id=Synchrotron Glow] (10..100%, default 75) |
| `thermal_pyro` | Blackbody Pyro Heat | Thermodynamics | 0.05 | v1 dab | `0:Ignition Heat` [id=Ignition Heat] (20..100%, default 80), `1:Heat Diffusion` [id=Heat Diffusion] (10..100%, default 60), `2:Carbon Charring` [id=Carbon Charring] (10..100%, default 70), `3:Ember Sparks` [id=Ember Sparks] (0..100%, default 75) |
| `topographic_contour_isolines` | Topographic Contour Isolines | Cartography | 0.05 | v1 dab | `0:Contour Interval` [id=Contour Interval] (3..20px, default 8), `1:Terrain Roughness` [id=Terrain Roughness] (10..100%, default 60), `2:Line Sharpness` [id=Line Sharpness] (20..100%, default 85), `3:Slope Shading` [id=Slope Shading] (0..100%, default 50) |
| `voronoi_mosaic` | Voronoi Crystal Stained Glass | Cellular Geometry | 0.06 | v1 dab | `0:Cell Density` [id=Cell Density] (6..48cells, default 20), `1:Border Thickness` [id=Border Thickness] (1..10px, default 3), `2:3D Facet Bevel` [id=3D Facet Bevel] (0..100%, default 70), `3:Border Style (0=Lead 1=Gold 2=Frost)` [id=Border Style (0=Lead 1=Gold 2=Frost)] (0..2mode, default 0) |
| `watercolor_bleed` | Watercolor Bleed Wash | Watercolor | 0.05 | v1 dab | `0:Water Load` [id=Water Load] (10..100%, default 70), `1:Coffee-Ring Fringe` [id=Coffee-Ring Fringe] (0..100%, default 55), `2:Granulation` [id=Granulation] (0..100%, default 40), `3:Bleed Spread` [id=Bleed Spread] (0..50%, default 25) |
| `wax_crayon` | Wax Crayon | Sketch | 0.08 | v1 dab | `0:Paper Tooth` [id=Paper Tooth] (0..100%, default 50), `1:Wax Load` [id=Wax Load] (0..100%, default 85), `2:Stick Hardness` [id=Stick Hardness] (0..100%, default 65), `3:Paper Grain Scale` [id=Paper Grain Scale] (1..8px, default 3) |
| `worn_crayon` | Giz de cera com desgaste | Sketch | 0.06 | v1 dab | `0:Carga de cera` [id=Carga de cera] (0..100%, default 94), `1:Atrito` [id=Atrito] (0..100%, default 82), `2:Desgaste` [id=Desgaste] (0..100%, default 84), `3:Ângulo` [id=Ângulo] (0..180°, default 136), `4:Arraste de cor` [id=Arraste de cor] (0..100%, default 28) |
| `xray_radiography_bone` | Skeletal X-Ray Radiography | Medical FX | 0.05 | v1 dab | `0:Bone Radiopacity` [id=Bone Radiopacity] (20..100%, default 85), `1:Soft Tissue Envelope` [id=Soft Tissue Envelope] (10..100%, default 60), `2:Emulsion Grain` [id=Emulsion Grain] (0..100%, default 45), `3:Fluoroscopy Invert` [id=Fluoroscopy Invert] (0..1, default 0) |
| `rigger` | Rigger · filete longo | Paint | 0.05 | v1 dab | `0:Carga` [id=Carga] (0..100%, default 92), `1:Flexibilidade` [id=Flexibilidade] (0..100%, default 86), `2:Abertura` [id=Abertura] (0..100%, default 34), `3:Coesão capilar` [id=Coesão capilar] (0..100%, default 84), `4:Feixes de cerdas` [id=Feixes de cerdas] (2..48, default 12), `5:Mistura na ponta` [id=Mistura na ponta] (0..100%, default 25) |
| `filbert` | Língua de gato · Filbert | Paint | 0.05 | v1 dab | `0:Carga` [id=Carga] (0..100%, default 87), `1:Flexibilidade` [id=Flexibilidade] (0..100%, default 58), `2:Abertura` [id=Abertura] (0..100%, default 81), `3:Coesão capilar` [id=Coesão capilar] (0..100%, default 64), `4:Feixes de cerdas` [id=Feixes de cerdas] (2..48, default 32), `5:Mistura na ponta` [id=Mistura na ponta] (0..100%, default 42) |
| `natural_fan` | Leque natural | Paint | 0.05 | v1 dab | `0:Carga` [id=Carga] (0..100%, default 72), `1:Flexibilidade` [id=Flexibilidade] (0..100%, default 48), `2:Abertura` [id=Abertura] (0..100%, default 97), `3:Coesão capilar` [id=Coesão capilar] (0..100%, default 63), `4:Feixes de cerdas` [id=Feixes de cerdas] (2..48, default 28), `5:Mistura na ponta` [id=Mistura na ponta] (0..100%, default 35) |
| `worn_flat` | Trincha desgastada | Paint | 0.05 | v1 dab | `0:Carga` [id=Carga] (0..100%, default 63), `1:Flexibilidade` [id=Flexibilidade] (0..100%, default 32), `2:Abertura` [id=Abertura] (0..100%, default 94), `3:Coesão capilar` [id=Coesão capilar] (0..100%, default 26), `4:Feixes de cerdas` [id=Feixes de cerdas] (2..48, default 38), `5:Mistura na ponta` [id=Mistura na ponta] (0..100%, default 38) |
| `pinstriping` | Pinstriping · espada | Paint | 0.05 | v1 dab | `0:Carga` [id=Carga] (0..100%, default 98), `1:Flexibilidade` [id=Flexibilidade] (0..100%, default 97), `2:Abertura` [id=Abertura] (0..100%, default 50), `3:Coesão capilar` [id=Coesão capilar] (0..100%, default 92), `4:Feixes de cerdas` [id=Feixes de cerdas] (2..48, default 18), `5:Mistura na ponta` [id=Mistura na ponta] (0..100%, default 14) |
| `rake_brush` | Pincel pente | Paint | 0.05 | v1 dab | `0:Carga` [id=Carga] (0..100%, default 94), `1:Flexibilidade` [id=Flexibilidade] (0..100%, default 40), `2:Abertura` [id=Abertura] (0..100%, default 95), `3:Coesão capilar` [id=Coesão capilar] (0..100%, default 18), `4:Feixes de cerdas` [id=Feixes de cerdas] (2..48, default 8), `5:Mistura na ponta` [id=Mistura na ponta] (0..100%, default 29) |
| `mop_brush` | Mop · ponta macia | Paint | 0.05 | v1 dab | `0:Carga` [id=Carga] (0..100%, default 100), `1:Flexibilidade` [id=Flexibilidade] (0..100%, default 69), `2:Abertura` [id=Abertura] (0..100%, default 91), `3:Coesão capilar` [id=Coesão capilar] (0..100%, default 78), `4:Feixes de cerdas` [id=Feixes de cerdas] (2..48, default 36), `5:Mistura na ponta` [id=Mistura na ponta] (0..100%, default 48) |
| `splatter_brush` | Escova de respingos | Paint | 0.24 | v1 dab | `0:Carga` [id=Carga] (0..100%, default 85), `1:Viscosidade` [id=Viscosidade] (0..100%, default 40), `2:Dispersão` [id=Dispersão] (0..100%, default 88), `3:Impulso` [id=Impulso] (0..100%, default 70) |
| `silverpoint` | Ponta de prata | Paint | 0.05 | v1 dab | `0:Depósito de metal` [id=Depósito de metal] (0..100%, default 72), `1:Abrasividade` [id=Abrasividade] (0..100%, default 61), `2:Polimento` [id=Polimento] (0..100%, default 76), `3:Tom metálico` [id=Tom metálico] (0..100%, default 85) |
| `technical_pen` | Caneta técnica capilar | Paint | 0.07 | v1 dab | `0:Carga` [id=Carga] (0..100%, default 94), `1:Capilaridade` [id=Capilaridade] (0..100%, default 65), `2:Absorção` [id=Absorção] (0..100%, default 45), `3:Mistura na ponta` [id=Mistura na ponta] (0..100%, default 7) |
| `sea_sponge` | Esponja natural | Paint | 0.22 | v1 dab | `0:Carga` [id=Carga] (0..100%, default 83), `1:Porosidade` [id=Porosidade] (0..100%, default 66), `2:Compressão` [id=Compressão] (0..100%, default 58), `3:Mistura na ponta` [id=Mistura na ponta] (0..100%, default 53) |
| `screen_squeegee` | Rodo de serigrafia | Paint | 0.06 | v1 dab | `0:Carga` [id=Carga] (0..100%, default 95), `1:Passo da malha (px)` [id=Passo da malha (px)] (2..14, default 4), `2:Filamentos` [id=Filamentos] (0..100%, default 49), `3:Mistura na ponta` [id=Mistura na ponta] (0..100%, default 23), `4:Ângulo do rodo` [id=Ângulo do rodo] (0..180°, default 73) |
| `oil_stick` | Bastão de tinta oleosa | Paint | 0.07 | v1 dab | `0:Carga` [id=Carga] (0..100%, default 84), `1:Maciez` [id=Maciez] (0..100%, default 58), `2:Espessura` [id=Espessura] (0..100%, default 44), `3:Mistura na ponta` [id=Mistura na ponta] (0..100%, default 46) |
| `pigment_putty` | Massa pigmentada | Paint | 0.08 | v1 dab | `0:Carga` [id=Carga] (0..100%, default 92), `1:Plasticidade` [id=Plasticidade] (0..100%, default 78), `2:Espessura` [id=Espessura] (0..100%, default 86), `3:Mistura na ponta` [id=Mistura na ponta] (0..100%, default 68) |

Sidecar manifests in `src/plugins/brushes/`: `parametric.brush.json`, `pixel_dither.brush.json` (defines presets `fine` and `blocks`).

### 10.5 Built-in Filters (97)

Apply with `esenho.filters.apply("<id>", p1?, p2?)` (or load as `.wasm` from `bin/wasm-plugins/filters/<id>.wasm` after `make wasm-plugins`).

| ID | Title | Parameters |
| --- | --- | --- |
| `anamorphic` | Flare anamórfico | `p1`: Comprimento (4..240px, default 90); `p2`: Limiar de luz (80..250, default 180) |
| `bilateral` | Suavização bilateral | `p1`: Raio (1..4px, default 3); `p2`: Tolerância de cor (1..100, default 25) |
| `black_point` | Ponto preto | `p1`: Ponto preto (0..200, default 25) |
| `bleach_bypass` | Bleach bypass | `p1`: Contraste (0..100%, default 50); `p2`: Dessaturação (0..100%, default 65) |
| `bloom` | Bloom Glow | `p1`: Luma Threshold (80..240, default 160); `p2`: Glow Radius (2..30px, default 8) |
| `blur` | Blur | `p1`: Radius (1..40px, default 5); `p2`: Passes (1..5, default 1) |
| `brightness` | Brightness | `p1`: Delta (-100..100, default 30) |
| `brushed_metal` | Metal escovado | `p1`: Escovação (0..100%, default 70); `p2`: Direção (0..179°, default 0) |
| `channel_mixer` | Misturar canais | `p1`: Rotação RGB (0..100%, default 50); `p2`: Monocromático (0..100%, default 0) |
| `chromatic` | Chromatic Aberration | `p1`: Shift Radius (1..40px, default 8); `p2`: Mode (0=Radial, 1=Hori) (0..1, default 0) |
| `cmyk_print` | Impressão CMYK | `p1`: Retícula (2..20px, default 7); `p2`: Desregistro (0..12px, default 1) |
| `color_balance` | Balanço de cores | `p1`: Vermelho / ciano (-100..100, default 20); `p2`: Azul / amarelo (-100..100, default -15) |
| `colorize` | Colorizar | `p1`: Matiz (0..359°, default 200); `p2`: Saturação (0..100%, default 65) |
| `contour_map` | Mapa de altitude | `p1`: Faixas de altitude (3..32, default 12); `p2`: Largura tonal das curvas (1..100, default 35) |
| `contrast` | Contrast | `p1`: Factor (-80..80, default 30) |
| `crackle` | Craquelado | `p1`: Tamanho das células (8..120px, default 38); `p2`: Profundidade das fissuras (0..100%, default 65) |
| `cross_process` | Processo cruzado | `p1`: Intensidade (0..100%, default 75); `p2`: Calor (-50..50, default 10) |
| `crosshatch` | Hachura cruzada | `p1`: Espaçamento (3..24px, default 7); `p2`: Mistura (0..100%, default 100) |
| `cyanotype` | Cianotipia | `p1`: Contraste (0..150%, default 40); `p2`: Textura do papel (0..60%, default 15) |
| `diffraction_star` | Estrelas de difração | `p1`: Comprimento (4..160px, default 48); `p2`: Limiar de luz (80..250, default 185) |
| `dither` | Dither | `p1`: Luma Bias (-64..64, default 0); `p2`: Invert (0..1, default 0) |
| `duotone` | Duotone Gradient | `p1`: Palette (0=Cyber, 1=Synth, 2=Matrix, 3=Gold) (0..3, default 0); `p2`: Contrast (50..200, default 110) |
| `edge` | Edge Detect | `p1`: Sensitivity (5..150, default 30); `p2`: Paper Sketch (0..1, default 0) |
| `emboss` | 3D Emboss | `p1`: Relief Depth (1..10, default 2); `p2`: Light Angle (0..3) (0..3, default 0) |
| `engraving` | Gravura | `p1`: Espaçamento (2..24px, default 6); `p2`: Mistura (0..100%, default 100) |
| `exposure` | Exposição | `p1`: Exposição (-300..300EV × 100, default 50) |
| `fade` | Desbotar | `p1`: Intensidade (0..100%, default 35) |
| `film_grain` | Grão de película | `p1`: Intensidade (0..100%, default 24); `p2`: Tamanho do grão (1..6px, default 1) |
| `fisheye` | Fisheye Lens | `p1`: Lens Power (-50..50) (-50..50, default 25); `p2`: Zoom % (50..200, default 100) |
| `fog` | Névoa atmosférica | `p1`: Densidade (0..100%, default 45); `p2`: Atmosfera: 0=fria, 1=quente (0..1, default 0) |
| `frosted_glass` | Frosted Glass | `p1`: Refraction Jitter (2..25px, default 8); `p2`: Dispersion Softness (1..5, default 2) |
| `gamma` | Gama | `p1`: Gama (20..300%, default 130) |
| `glitch` | VHS Glitch | `p1`: Jitter Intensity (5..50, default 20); `p2`: Chroma Split (1..30px, default 10) |
| `grayscale` | Grayscale | `p1`: Intensity (0..100%, default 100); `p2`: Mode (0=Luma,1=Avg,2=Light) (0..2, default 0) |
| `halation` | Halation de filme | `p1`: Raio (1..48px, default 12); `p2`: Intensidade (0..200%, default 100) |
| `halftone_dot` | Halftone Screen Dots | `p1`: Dot Cell Size (3..24px, default 6); `p2`: Invert (0=Dark, 1=Light) (0..1, default 0) |
| `high_pass` | Passa-altas | `p1`: Raio (1..16px, default 4); `p2`: Ganho (0..300%, default 100) |
| `highlights` | Altas luzes | `p1`: Ajuste (-100..100%, default -30) |
| `impasto_lighting` | Luz sobre impasto | `p1`: Relevo (0..200%, default 100); `p2`: Direção da luz (0..359°, default 315) |
| `ink_bleed` | Tinta que sangra | `p1`: Raio (1..12px, default 4); `p2`: Mistura (0..100%, default 65) |
| `invert` | Invert | `p1`: Intensity (0..100%, default 100); `p2`: Channel (0=All,1=R,2=G,3=B) (0..3, default 0) |
| `iridescence` | Filme iridescente | `p1`: Mistura (0..100%, default 60); `p2`: Deslocamento de cor (0..359°, default 30) |
| `kaleidoscope` | Kaleidoscope Lens | `p1`: Sectors (3..12) (3..12, default 6); `p2`: Angle Offset ° (0..180, default 0) |
| `kuwahara` | Oil Painting (Kuwahara) | `p1`: Brush Size (2..8px, default 3); `p2`: Variance Bias (0..10, default 0) |
| `lens_flare` | Flare com fantasmas | `p1`: Intensidade (0..150%, default 70); `p2`: Raio dos fantasmas (1..30%, default 10) |
| `lenticular` | Lente lenticular | `p1`: Largura das tiras (2..40px, default 8); `p2`: Deslocamento (0..100px, default 18) |
| `light_leak` | Vazamento de luz | `p1`: Intensidade (0..100%, default 65); `p2`: Borda: 0=esq, 1=dir, 2=cima, 3=baixo (0..3, default 0) |
| `lith_print` | Revelação lith | `p1`: Grão nas sombras (0..100%, default 35); `p2`: Calor (0..100%, default 55) |
| `marble` | Veios de mármore | `p1`: Mistura (0..100%, default 75); `p2`: Escala dos veios (8..140px, default 50) |
| `maximum` | Máximo (clarear) | `p1`: Raio (1..5px, default 2) |
| `median` | Mediana | `p1`: Raio (1..2px, default 1) |
| `minimum` | Mínimo (escurecer) | `p1`: Raio (1..5px, default 2) |
| `mirror` | Espelho simétrico | `p1`: Eixo: 0=X, 1=Y, 2=XY (0..2, default 0); `p2`: Origem: 0=início, 1=fim (0..1, default 0) |
| `moire` | Interferência moiré | `p1`: Período das grades (2..40px, default 8); `p2`: Ângulo entre grades (1..89°, default 8) |
| `motion_blur` | Desfoque de movimento | `p1`: Distância (0..100px, default 20); `p2`: Ângulo (0..359°, default 0) |
| `night_vision` | Visão noturna | `p1`: Ganho (50..500%, default 220); `p2`: Ruído (0..100%, default 25) |
| `noise` | Noise | `p1`: Amount (1..100, default 25); `p2`: Monochrome (0..1, default 0) |
| `oil_paint` | Pintura a óleo | `p1`: Raio (1..4px, default 3); `p2`: Faixas tonais (2..8, default 6) |
| `oxidized_copper` | Cobre oxidado | `p1`: Pátina (0..100%, default 65); `p2`: Escala das manchas (8..160px, default 45) |
| `pencil` | Desenho a lápis | `p1`: Raio (1..16px, default 4); `p2`: Traço (25..300%, default 140) |
| `photocopy` | Fotocópia de toner | `p1`: Limiar (20..240, default 145); `p2`: Falhas de toner (0..100%, default 35) |
| `pigment_granulation` | Granulação de pigmento | `p1`: Intensidade (0..150%, default 85); `p2`: Escala (2..40px, default 8) |
| `pinch` | Pinçar / inflar | `p1`: Força (-100..100%, default 60); `p2`: Área (10..100%, default 90) |
| `pixel_sort` | Pixel sorting | `p1`: Comprimento dos trechos (4..128px, default 48); `p2`: Limiar de luminosidade (0..250, default 80) |
| `pixelate` | Pixelate | `p1`: Block Size (2..64px, default 8) |
| `posterize` | Posterizar | `p1`: Níveis por canal (2..32, default 5) |
| `prism` | Refração prismática | `p1`: Dispersão (0..60px, default 12); `p2`: Direção (0..359°, default 30) |
| `radial_blur` | Desfoque de rotação | `p1`: Ângulo (0..45°, default 12); `p2`: Mistura (0..100%, default 100) |
| `rain_glass` | Vidro com gotas | `p1`: Distância entre gotas (12..120px, default 42); `p2`: Refração (0..100%, default 40) |
| `ripple` | Water Ripple Lens | `p1`: Wave Frequency (5..60, default 20); `p2`: Amplitude (1..30px, default 8) |
| `risograph` | Risografia de duas tintas | `p1`: Retícula (2..18px, default 6); `p2`: Desregistro (0..16px, default 3) |
| `rust` | Ferrugem | `p1`: Cobertura (0..100%, default 65); `p2`: Escala da corrosão (8..160px, default 50) |
| `saturation` | Saturação | `p1`: Saturação (-100..100%, default 30) |
| `scanline` | CRT Scanlines | `p1`: Scanline Darkness % (10..80, default 40); `p2`: RGB Phosphor Mask (0..1, default 1) |
| `sepia` | Sepia | `p1`: Intensity (0..100%, default 100) |
| `shadows` | Sombras | `p1`: Ajuste (-100..100%, default 40) |
| `sharpen` | Sharpen (Unsharp Mask) | `p1`: Amount % (10..200, default 80); `p2`: Threshold (0..50, default 5) |
| `slit_scan` | Slit-scan em faixas | `p1`: Deslocamento (0..140px, default 40); `p2`: Altura das faixas (1..32px, default 4) |
| `solarize` | Solarize (Sabattier) | `p1`: Inflection Level (30..220, default 128); `p2`: Mode (0=RGB, 1=Luma) (0..1, default 0) |
| `split_tone` | Tonalização dividida | `p1`: Matiz das sombras (0..359°, default 220); `p2`: Matiz das luzes (0..359°, default 40) |
| `stained_glass` | Vitral de vidro | `p1`: Tamanho das peças (8..100px, default 30); `p2`: Largura do chumbo (1..8px, default 2) |
| `swirl` | Swirl Vortex | `p1`: Twist Angle ° (-360..360, default 90); `p2`: Radius % (10..100, default 80) |
| `temperature` | Temperatura | `p1`: Calor (-100..100%, default 25) |
| `thermal` | Thermal Vision | `p1`: Contrast Boost (50..200, default 100); `p2`: Palette (0=Ironbow, 1=Neon) (0..1, default 0) |
| `threshold` | Threshold | `p1`: Cutoff Level (1..255, default 128); `p2`: Invert (0..1, default 0) |
| `tilt_shift` | Miniatura (tilt-shift) | `p1`: Raio (1..24px, default 10); `p2`: Faixa em foco (0..90%, default 25) |
| `tint` | Matiz verde/magenta | `p1`: Magenta (-100..100%, default 20) |
| `underwater` | Submerso | `p1`: Profundidade (0..100%, default 70); `p2`: Luz cáustica (0..100%, default 45) |
| `unsharp_mask` | Máscara de nitidez | `p1`: Raio (1..16px, default 3); `p2`: Intensidade (0..300%, default 120) |
| `vibrance` | Vibração | `p1`: Vibração (-100..100%, default 40) |
| `vignette` | Vignette Lens | `p1`: Inner Radius % (10..90, default 50); `p2`: Darkness % (10..100, default 70) |
| `water_foam` | Water & Shore Foam | `p1`: Foam Reach (2..60px, default 18); `p2`: Wave & Sparkle (1..30px, default 12) |
| `watercolor_paper` | Papel aquarela | `p1`: Textura (0..100%, default 55); `p2`: Escala das fibras (2..30px, default 8) |
| `wave` | Ondas XY | `p1`: Amplitude (0..80px, default 12); `p2`: Comprimento (8..300px, default 80) |
| `weave` | Trama de tecido | `p1`: Tamanho (2..32px, default 6); `p2`: Relevo (0..80, default 25) |
| `white_point` | Ponto branco | `p1`: Ponto branco (55..255, default 225) |
| `zoom_blur` | Desfoque de zoom | `p1`: Distância (0..80%, default 20); `p2`: Mistura (0..100%, default 100) |

### 10.6 Fill / Hatch Patterns (19) & JS Pattern Presets (5)

All `BrushFillPattern` enum values (`VectorGuideModels.kt`):

| Enum Value | UI Label (verbatim) | Notes |
| --- | --- | --- |
| `PARALLEL` | Linhas Paralelas | Parallel hatching lines at `angleDeg` |
| `CROSSHATCH` | Hachura Cruzada | Orthogonal double hatch (`angleDeg`, `angleDeg + 90`) |
| `TRIPLE_HATCH` | Hachura Tripla | Three-way hatch (`0°`, `+60°`, `+120°`) |
| `DIAMOND_HATCH` | Losangos | Diamond hatch (`+30°`, `-30°`) |
| `CONTOUR_INSET` | Contorno Interno | Repeated inward-scaled contours |
| `CONTOUR_OUTLINE` | Contorno Duplo | Double contour outline |
| `CONCENTRIC_CIRCLES` | Círculos Concêntricos | Clipped concentric rings around bounds center |
| `RADIAL_RAYS` | Raios Radiais | Rays radiating from center |
| `BRICK_GRID` | Tijolos | Staggered brick-bond hatching |
| `DOT_GRID` | Grade de Pontos | Rotated single-point dot grid |
| `CROSS_STIPPLE` | Cruzinhas | Randomized rotated cross marks |
| `ORGANIC_WEAVE` | Trama Orgânica | Wavy crosshatch weave |
| `STIPPLING` | Pontilhismo | Seeded stipple dots |
| `SCRIBBLE` | Rabisco | Continuous seeded scribble path |
| `ZIGZAG` | Zigue-zague | Connected alternating-direction hatch lines |
| `WAVY_FLOW` | Ondulado | Sinusoidal hatch lines |
| `SPIRAL` | Espiral | Archimedean spiral clipped to guide |
| `CUSTOM_JS` | Cálculo JS | User JS pattern evaluated in isolated QuickJS VM |
| `CUSTOM_WASM` | Cálculo WASM | User `wasm32` pattern evaluated in embedded `wasm3` |

All 5 built-in `JS_PATTERN_PRESETS` (`VectorGuideJsPattern.kt`):

| Preset Name (verbatim) | Description |
| --- | --- |
| `Ondas Senoidais` | `DEFAULT_CUSTOM_PATTERN_JS`: horizontal sine waves across `bounds` |
| `Rosa Polar` | Polar rose curve with petal count derived from `params.spacing` |
| `Curva de Lissajous` | Lissajous curve (`a=3, b=4`) with phase from `params.angle` |
| `Espiral de Fermat` | Fermat spiral (`r = k * sqrt(t)`) scaled by `params.spacing` |
| `Interferência / Moiré` | Phase-shifted vertical sine lines creating moiré interference |

### 10.7 JS Brush Presets (3)

All built-in `JS_BRUSH_PRESETS` (`JsProceduralBrush.kt`):

| Preset Name (verbatim) | Behavior |
| --- | --- |
| `Partículas Orgânicas` | `DEFAULT_JS_BRUSH_CODE`: ring of `surface.params.count ?? 6` soft circles rotated by stroke `angle` |
| `Caligrafia Angular` | Angled nib stroke using `surface.strokeLine` at `angle + 35°` |
| `Spray Pontilhista` | Uniform disk scatter using `surface.random()` and `surface.fillCircle` |

### 10.8 Tip Shapes (21) & Grain Textures (24)

Embedded in `src/include/builtin_textures.h` (total 45 bit-exact assets). Pass names to `esenho.brush.setShape("<name>")` or `esenho.brush.setTexture("<name>")`.

#### Tip shapes (21)

| Name | Resolution |
| --- | --- |
| `bristle` | 64×64 |
| `calligraphy` | 64×64 |
| `charcoal` | 64×64 |
| `charcoal_tip` | 64×64 |
| `chisel` | 64×64 |
| `circle` | 64×64 |
| `cloud` | 64×64 |
| `dagger` | 64×64 |
| `diamond` | 64×64 |
| `dry_brush` | 64×64 |
| `fan` | 64×64 |
| `oval` | 64×64 |
| `pixel` | 64×64 |
| `rake` | 64×64 |
| `soft` | 64×64 |
| `soft_round` | 64×64 |
| `splatter` | 64×64 |
| `square` | 64×64 |
| `star` | 64×64 |
| `stipple` | 64×64 |
| `triangle` | 64×64 |

#### Grain textures (24)

| Name | Resolution |
| --- | --- |
| `bark` | 256×256 |
| `canvas` | 256×256 |
| `charcoal_tooth` | 256×256 |
| `cracked_earth` | 256×256 |
| `crackle` | 256×256 |
| `crosshatch_fine` | 16×16 |
| `denim` | 64×64 |
| `dry_scrape` | 256×256 |
| `engraving_lines` | 32×32 |
| `grunge` | 256×256 |
| `linen` | 256×256 |
| `manga_dots` | 32×32 |
| `marble` | 256×256 |
| `paper` | 256×256 |
| `pastel_board` | 256×256 |
| `rough_plaster` | 256×256 |
| `salt_bloom` | 256×256 |
| `sandpaper` | 256×256 |
| `spatter_drops` | 256×256 |
| `sponge` | 128×128 |
| `stipple_noise` | 128×128 |
| `washi` | 256×256 |
| `watercolor` | 256×256 |
| `wood` | 256×256 |

### 10.9 Drawing Surfaces (10)

Select with `esenho.canvas.setSurface(indexOrName)` (`src/include/esenho_surface.h`, `EsenhoEngine.kt`).

| Index | Enum | UI Name (verbatim) | Absorption |
| ---: | --- | --- | ---: |
| `0` | `ORIGINAL` | Original | `0.36` |
| `1` | `BRISTOL` | Bristol liso | `0.09` |
| `2` | `SULFITE` | Sulfite | `0.42` |
| `3` | `KRAFT` | Kraft | `0.62` |
| `4` | `NEWSPRINT` | Papel jornal | `0.94` |
| `5` | `PASTEL_PAPER` | Papel pastel | `0.52` |
| `6` | `COTTON` | Tela de algodão | `0.31` |
| `7` | `LINEN` | Tela de linho | `0.24` |
| `8` | `CARDBOARD` | Papelão | `0.79` |
| `9` | `WOOD` | Madeira | `0.47` |

### 10.10 Built-in Color Palettes (5)

Defined in `ColorPaletteModel.getDefaultPalettes()` (`EsenhoEngine.kt`):

| ID | Name (verbatim) | Colors (ARGB Hex) |
| --- | --- | --- |
| `classic` | Clássico | `#FFFFFFFF`, `#FF000000`, `#FFE63946`, `#FFF4A261`, `#FFE9C46A`, `#FF2A9D8F`, `#FF264653`, `#FF457B9D`, `#FF9C27B0`, `#FFE91E63` |
| `skin` | Pele | `#FFFFDFC4`, `#FFF0D5BE`, `#FFEECEB3`, `#FFE1B899`, `#FFCEAB93`, `#FFB68B68`, `#FF966847`, `#FF654321`, `#FF3D2314` |
| `cyberpunk` | Cyberpunk | `#FF00FFCC`, `#FFFF0055`, `#FF7928CA`, `#FF0070F3`, `#FFF5A623`, `#FF50E3C2`, `#FFFF007F`, `#FF00F0FF`, `#FF7000FF` |
| `pastel` | Pastel | `#FFFFB3BA`, `#FFFFDFBA`, `#FFFFFFBA`, `#FFBAFFC9`, `#FFBAE1FF`, `#FFE8BAFF`, `#FFC5BAFF`, `#FFFFBAED` |
| `manga` | Manga | `#FF1A1A24`, `#FF2E3440`, `#FF4C566A`, `#FFD8DEE9`, `#FFECEFF4`, `#FF88C0D0`, `#FFBF616A`, `#FFA3BE8C` |

### 10.11 Built-in Response Curves (9) & Procedural Bindings

Defined in `src/brush_curves_data.json`:

| ID | Name (verbatim) | Interpolation | Points `[x, y]` |
| --- | --- | --- | --- |
| `curve_linear` | Linear | `linear` | `[[0, 0], [1, 1]]` |
| `curve_soft` | Pressão Suave | `smooth` | `[[0, 0], [0.18, 0.42], [0.5, 0.78], [1, 1]]` |
| `curve_firm` | Pressão Firme | `smooth` | `[[0, 0], [0.4, 0.1], [0.7, 0.46], [1, 1]]` |
| `curve_s` | Resposta em S | `smooth` | `[[0, 0], [0.25, 0.08], [0.75, 0.92], [1, 1]]` |
| `curve_pulse` | Pulso | `smooth` | `[[0, 0.05], [0.18, 1], [0.5, 0.12], [0.82, 1], [1, 0.05]]` |
| `curve_wave` | Ondulação | `smooth` | `[[0, 0.5], [0.25, 1], [0.5, 0.5], [0.75, 0], [1, 0.5]]` |
| `curve_steps` | Três Patamares | `steps` | `[[0, 0.1], [0.33, 0.5], [0.66, 1], [1, 1]]` |
| `curve_valley` | Vale | `smooth` | `[[0, 1], [0.5, 0.1], [1, 1]]` |
| `curve_inverse` | Inversa | `linear` | `[[0, 1], [1, 0]]` |

Default `proceduralCurveBindings` shipped in `esenho_native_metadata.json`:

```json
{
  "graphite_pencil": [
    {
      "target": {
        "id": 10001,
        "name": "Graphite Load",
        "min": 0,
        "max": 100,
        "kind": "slider",
        "options": [],
        "owner": "wasm:graphite_pencil"
      },
      "curveId": "curve_soft",
      "input": "pressure",
      "low": 0.2,
      "high": 0.95,
      "scale": 200,
      "repeat": false,
      "enabled": true
    }
  ]
}
```

### 10.12 Built-in Guide Behavior Presets (6)

Defined in `GuideBehaviorPreset.builtIns` (`GuideBehaviorPreset.kt`, protected originals):

| ID | Name (verbatim) | `continueStroke` | `joinRadius` | Key settings | Description (verbatim) |
| --- | --- | --- | ---: | --- | --- |
| `guide:builtin:sketch` | Esboço livre | `false` | `18` | stab `0.1`, smooth `0.05`, simp `0.02`, adaptive, corners, min pressure `0.1` | Resposta leve, com cantos e variações da pressão da caneta. |
| `guide:builtin:outline` | Contorno suave | `true` | `18` | stab `0.5`, smooth `0.3`, simp `0.12`, start/end taper | Curvas estáveis, pontas suaves e continuação pelas extremidades. |
| `guide:builtin:uniform` | Linha uniforme | `true` | `18` | stab `0.35`, smooth `0.15`, simp `0.08`, `FIXED` pressure, `UNIFORM` profile | Espessura constante, sem afinamento nas pontas. |
| `guide:builtin:tips` | Duas pontas | `false` | `18` | stab `0.3`, smooth `0.2`, simp `0.1`, `TIPS` profile | Traços independentes, finos nas pontas e largos no centro. |
| `guide:builtin:speed` | Pressão por velocidade | `false` | `18` | stab `0.25`, smooth `0.15`, simp `0.08`, `SPEED` pressure | O traço afina ao acelerar; útil com mouse ou dedo. |
| `guide:builtin:closed` | Contorno fechado | `false` | `18` | stab `0.3`, smooth `0.2`, simp `0.1`, `closed: true`, `FIXED`/`UNIFORM` | Fecha cada caminho com pressão constante e cantos preservados. |

---

## 11. Building, Testing & Troubleshooting Checklist

### Verification commands

```sh
# Full desktop smoke suite (scripting, guides, JS brushes, WASM brushes/filters/patterns)
./desktop/test.sh

# Build all 106 brushes & 97 filters to bin/wasm-plugins/
make wasm-plugins

# Native C, parametric reference, JNI, and response-curve test suites
make test-native
make test-parametric
make test-brush-jni
make test-brush-curves
```

### Troubleshooting checklist

| Symptom | Likely cause | Fix |
| --- | --- | --- |
| Red and blue channels swapped | Mixed ARGB (`0xAARRGGBB`) with ABGR (`0xAABBGGRR`) | Use `0xAARRGGBB` in JS; in C/WASM use `R=p&255`, `B=(p>>16)&255`, or `w_color_get_*`/`w_color_pack`. |
| WASM module rejected on inspect/load | Libc/libm imports or missing required export | Compile with `-ffreestanding -nostdlib -mno-simd128` and export `w_wasm_heap_base` + required entry point. |
| Invalid `w_pattern_generate` signature error | Wrong argument count or float return type | Must be `(const w_pattern_input_t*, float*, int32_t, int32_t*, int32_t) -> int32_t`. |
| `jsBrush` `brush.stroke` paints nothing silently | Runtime error inside `renderDab`/`renderSegment` | Call `esenho.jsBrush.preview(id)` first and inspect `prev.ok` / `prev.error`. |
| `guides.setPaint` reset `spacing`/`customScript` | `fill` in `setPaint` replaces the whole object | Pass all desired `fill` fields, or use `esenho.wasmPattern.applyToGuide` (which merges). |
| `pixels.readRect`/`writeRect` fails on large canvas | Rect exceeded `1,048,576` pixels | Process in horizontal tiles (Section 9.2). |
| WASM filter exceeds memory limit | Default `workspaceImages: 3` × canvas size > `96 MiB` | Set `"workspaceImages": 1` (or `2`) in `w_plugin_get_info()`. |
| `guides.apply` ignores active `wasmBrush` | `nativeGuideStroke` only accepts native or `jsBrush` | Iterate `esenho.guides.generateFill(id)` and call `esenho.brush.stroke(poly)` with the `wasmBrush` selected. |
| `selection.feather` produces hard octagon/steps | `w_select_feather` is a binary `0/1` majority filter (`1..16`), not soft alpha | Use concentric low-opacity brush strokes or radial alpha via `pixels.writeRect(..., { blend: true })` (on a separate layer or composited via `readRect`). |
| `text.addGuide` clips top or turns into black blobs | `(x, y)` is AWT baseline; `text.outline` returns closed double borders | Place with `y = top + size * 0.78`; never feed `text.outline` into a thick calligraphy brush for script lettering. |
| `pigmentMix` returns alpha `0` or near-black mix | `paint` had alpha `0`, or complementary colors (e.g. blue + orange) cancelled | Pass opaque `0xFF...` RGB to `pigmentMix`, apply alpha afterward, and test green mixing with blue + yellow. |
| `jsBrush.preview()` hits `50 ms` timeout mid-draw | `preview()` called inside stroke/draw helper loops | Call `esenho.jsBrush.preview(id)` once immediately after `save()`. |
| Pure `#FF000000` black fills from JS helper | Helper bit-shifted hex string (`"#FFF1C98B" >>> 16 === 0`) | Parse hex strings to uint32 ARGB before any bitwise channel extraction. |
