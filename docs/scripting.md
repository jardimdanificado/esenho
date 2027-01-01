# JS Scripting (`esenho.*`)

Quick guide and complete cheatsheet for the **189 commands** exposed by [`EsenhoScriptEngine`](../android/app/src/main/java/app/esenho/scripting/EsenhoScriptEngine.kt) through QuickJS on Android and Desktop (including headless CLI execution), embedded `wasm3` plugin support (`wasmBrush`, `wasmFilter`, and `wasmPattern`), and the full built-in catalogs of **106 brushes** and **97 filters**.

## Running scripts

### Desktop (from source)

```sh
./desktop/run.sh --script my_script.js --width 800 --height 600
./desktop/run.sh --eval 'esenho.output(esenho.canvas.info())'
```

### Linux package (`make linux`)

```sh
./Esenho/bin/Esenho --script my_script.js --width 800 --height 600
./Esenho/bin/Esenho --eval 'esenho.output(esenho.commands().length)'
```

### CLI flags

| Flag | Description |
| --- | --- |
| `--script <file.js>` | Executes a UTF-8 script file (mutually exclusive with `--eval`). |
| `--eval <code.js>` | Executes inline JS code (mutually exclusive with `--script`). |
| `--width <N>` | Initial canvas width in pixels (default `1080`). |
| `--height <N>` | Initial canvas height in pixels (default `1920`). |
| `--timeout <MS>` | Script timeout in milliseconds (CLI default `120000`). |

### Headless behavior and exit codes

- `Main.kt` automatically sets `java.awt.headless=true` when `--script` or `--eval` is passed (no `DISPLAY` or X11 required).
- Calling `esenho.canvas.create(w, h, bg)` inside the script replaces the initial resolution immediately.
- `esenho.output(value)` serializes `value` as JSON and prints it to `stdout` when the script finishes.
- JS and command errors throw real `Error` instances with stack traces, print to `stderr`, and exit with code `1` (invalid flags or missing files exit with code `2`).
- Standard `Promise` microtasks are drained before exit; unhandled rejections fail with `UnhandledPromiseRejection: ...` (exit code `1`).

### Kotlin host (Android & Desktop)

```kotlin
val result = EsenhoScriptEngine.execute(engine, source, timeoutMs = 30_000L)
if (!result.ok) {
    // result.error contains the error message / stack trace
} else {
    // result.outputJson contains the JSON passed to esenho.output(...)
}
```

## Runtime limits and data formats

### QuickJS runtime

- Memory limit: `64 MiB`
- Stack limit: `512 KiB`
- Default timeout: `30s` Kotlin UI host / `120s` CLI default (configurable via `--timeout MS`, cooperative host `shouldStop()` check)
- Standard `Promise` support (pending microtasks are drained before exit).
- Calls cross the JNI boundary as JSON envelopes (`{"ok": true, "value": ...}` / `{"ok": false, "error": ...}`).

### Colors

Every color argument accepts any of these forms:
- Hex string: `"#RRGGBB"` or `"#AARRGGBB"`
- ARGB integer (signed or unsigned 32-bit): `0xFFFF3366`, `-52378`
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
| `stroke.mode` | `STROKE`, `BRUSH_FILL`, `SOLID_FILL`, `LENS_FILTER` |
| `stroke.fill.pattern` | `PARALLEL`, `CROSSHATCH`, `TRIPLE_HATCH`, `DIAMOND_HATCH`, `CONTOUR_INSET`, `CONTOUR_OUTLINE`, `CONCENTRIC_CIRCLES`, `RADIAL_RAYS`, `BRICK_GRID`, `DOT_GRID`, `CROSS_STIPPLE`, `ORGANIC_WEAVE`, `STIPPLING`, `SCRIBBLE`, `ZIGZAG`, `WAVY_FLOW`, `SPIRAL`, `CUSTOM_JS`, `CUSTOM_WASM` |
| `stroke.boolean.op` | `UNION`, `SUBTRACT`, `INTERSECT`, `EXCLUDE` |
| `node.type` | `CORNER`, `SMOOTH`, `SYMMETRIC`, `LINEAR` |
| `ruler.axis` | `HORIZONTAL`, `VERTICAL` |
| `export format` | `PNG` (default `quality: 100`), `JPEG`/`JPG` (`95`), `WEBP` (`95`) |

---

## Command cheatsheet (189 commands)

### Root / Meta (4 commands + `call`)

| Method | Description |
| --- | --- |
| `esenho.call(op, args?)` | Invoke any command by raw name (e.g. `"canvas.info"`). |
| `esenho.commands()` | Sorted list of all 189 command names. |
| `esenho.state()` | Full snapshot: `canvas`, `brush`, `selection`, `transform`, `canUndo`, `canRedo`, and catalog counts. |
| `esenho.output(value)` | Set the JSON value emitted to `stdout` / `ScriptResult.outputJson`. |
| `esenho.batch(ops)` | Execute an array of `["cmd", args]` or `{ cmd, args }` in a single JNI crossing. |

### `esenho.canvas` (10)

| Method | Description |
| --- | --- |
| `info()` | `{ width, height, activeLayer, surface, surfaceName }` |
| `create(width, height, background?)` | Replace document (`background` defaults to white). |
| `resize(width, height, resample?)` | Resize canvas (`resample` defaults to `true`). |
| `cropToSelection()` | Crop canvas to the active selection bounds. |
| `clear()` | Clear the canvas. |
| `flipH()` / `flipV()` | Flip canvas horizontally / vertically. |
| `pickColor(x, y)` | Sample composite color as `{ argb, hex, r, g, b, a }`. |
| `surface()` | Active surface index/name plus `surfaces` array. |
| `setSurface(surface)` | Select surface by numeric index or name. |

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
| `setOpacity(id, opacity)` | Opacity `0..255` (recorded in undo history). |
| `setVisible(id, visible)` | Boolean visibility. |
| `setBlendMode(id, mode)` | `LayerBlendMode` name or id `0..5`. |
| `setAlphaLock(id, locked)` | Alpha lock toggle. |
| `setClipping(id, clipping)` | Clipping mask toggle. |
| `flipH(id?)` / `flipV(id?)` | Flip layer horizontally / vertically. |
| `adjustHsv(hue, saturation, value)` | Adjust HSV on active layer (`saturation`/`value` are `%`, default `100`). |
| `drawShape(opts)` | `type`: `"line"`, `"rect"`, `"circle"`, `"ellipse"`, `"grid"`; supports `color`, `erase`, or `matrix` (9 floats) for affine `"rect"`/`"ellipse"` with `x0,y0,x1,y1`. |

### `esenho.history` (4)

| Method | Description |
| --- | --- |
| `canUndo()` / `canRedo()` | Undo/redo availability flags. |
| `undo()` / `redo()` | Undo or redo last operation (including guide node edits and pixel writes). |

### `esenho.brush` (22)

| Method | Description |
| --- | --- |
| `info()` | Active brush state (`id`, `name`, `tool`, `size`, `opacity`, `hardness`, `smooth`, `symmetry`, `color`). |
| `list()` | All 106 built-in native/studio brushes and their `params` metadata. |
| `presets()` | Full preset catalog (curated + custom). |
| `select(id)` | Select native/studio brush by `id`. |
| `selectPreset(id)` | Select preset by `id`. |
| `selectBase()` | Switch back to the base parametric brush. |
| `reset()` | Reset current preset parameters to defaults. |
| `setTool(tool)` | Select `ToolMode`. |
| `setColor(color)` | Set current drawing color. |
| `setSize(size)` | Brush size in pixels. |
| `setOpacity(opacity)` | Opacity `0.0..1.0`. |
| `setHardness(hardness)` | Hardness (`Int`). |
| `setSmooth(smooth)` | Smoothing (`Int`). |
| `setSymmetry(mode)` | `SymmetryMode` name or id `0..4`. |
| `setShape(name)` | Tip shape name. |
| `setTexture(name)` | Grain/paper texture name. |
| `setParam(id, value)` | Set parametric brush parameter by `id`. |
| `getParam(id)` | Read parametric brush parameter. |
| `setPluginParam(index, value)` | Set native/studio brush plugin parameter by index (see catalog below). |
| `setPressure(curve, min, max)` | Pressure response (`curve` default `"linear"`, `min: 0`, `max: 100`). |
| `stroke(points, opts?)` | Execute full stroke in one JNI call. `opts`: `{ color?, tool?, eraser? }`. |
| `strokeLine(x0, y0, x1, y1, opts?)` | Interpolated straight stroke. `opts`: `{ steps?=16, pressure?=0.85, tiltX?, tiltY?, color?, tool?, eraser? }`. |

### `esenho.curves` (8)

| Method | Description |
| --- | --- |
| `inputs()` | Lists all 21 response curve input IDs (`pressure`, `speed`, `tilt`, `stroke_progress`, etc.). |
| `list()` | Saved and built-in curves. |
| `bindings()` | Active bindings on current brush or stroke. |
| `save(curve)` | Save curve `{ id?, name, interpolation?, points: [[x, y], ...] }`. Returns `true`/`false` (**not** the curve object); pass an explicit `id` when binding right away via `curves.bind`. |
| `delete(id)` | Delete saved curve (built-ins are protected). |
| `bind(binding)` | `{ target: { id, name, min, max, kind, options?, owner? }, curveId, input?, scale?, repeat?, low?, high?, enabled? }`. |
| `unbind(targetId)` | Remove binding for `targetId`. |
| `reset()` | Clear bindings on active brush/stroke. |

### `esenho.filters` (2)

| Method | Description |
| --- | --- |
| `list()` | All 97 built-in filters with parameter names, ranges, units, and defaults. |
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
| `clear()` | Clear selection. |
| `invert()` | Invert selection. |
| `feather(radius)` | Binary `0/1` box majority filter (`radius` clamped `1..16`), **not** soft alpha feathering (`src/quadro.c:3862-3889`). |
| `clearPixels()` | Erase selected pixels. |
| `fill(color?)` | Fill selection flat (no AA/soft fade; defaults to current color). |

### `esenho.transform` (17)

| Method | Description |
| --- | --- |
| `info()` | `{ active, mode, interpolation, lockAspect, canUndo, canRedo, dstPts }`. |
| `begin(selectionOnly?)` | Start layer or selection transform. |
| `setMode(mode)` | `SCALE`, `DISTORT`, `PERSPECTIVE`, `SKEW`. |
| `setInterpolation(interpolation)` | `NEAREST`, `BILINEAR`. |
| `setLockAspect(locked)` | Aspect-ratio lock toggle. |
| `translate(dx, dy)` | Translate. |
| `scale(sx, sy, px?, py?)` | Scale (pivot defaults to current center). |
| `rotate(degrees, px?, py?)` | Rotate in degrees (pivot defaults to current center). |
| `moveHandle(handle, dx, dy, opts?)` | Move corner/edge handle (`opts`: `{ lockAspect?, freeCorner? }`). |
| `flipH()` / `flipV()` | Flip active transform. |
| `rotate90()` | Rotate 90°. |
| `reset()` / `center()` | Reset or center on canvas. |
| `fit(margin?)` | Fit to canvas (`margin` defaults to `0.05`). |
| `commit()` / `cancel()` | Commit or discard transform. |

### `esenho.strokes` (32)

| Method | Description |
| --- | --- |
| `list()` / `get(id)` / `selected()` | Read editable strokes as full JSON objects. |
| `select(id, additive?)` | Select guide (or pass `null` to clear). |
| `add(stroke)` | Add guide from full `EditableStroke` JSON. |
| `rectangle(cx, cy, width, height, opts?)` | Create rectangle guide (`opts`: `name`, `mode`, `fill`, `appearance`). |
| `ellipse(cx, cy, rx, ry, opts?)` | Create ellipse stroke. |
| `polygon(cx, cy, radius, sides?, opts?)` | Create regular polygon (`sides` defaults to `6`). |
| `star(cx, cy, outerR, innerR, points?, opts?)` | Create star (`points` defaults to `5`). |
| `remove(id)` / `duplicate(id)` / `rename(id, name)` | Stroke lifecycle operations. |
| `setVisible(id, visible)` / `setLocked(id, locked)` | Visibility and lock toggles. |
| `setPaint(id, opts)` | Update `mode`, `fill`, `appearance`, or `lens`. |
| `generateFill(id)` | Generate fill polylines `[[x, y, pressure], ...]`. |
| `combine(ids, op)` | Skia boolean op (`UNION`, `SUBTRACT`, `INTERSECT`, `EXCLUDE`). |
| `compound()` | Combine selected guides into a compound path. |
| `selectArea(id, op?)` | Convert guide area to raster selection. |
| `updateBrush(id)` / `updateSelectedBrushes()` | Update recorded stroke appearances from the active brush. Creation and geometry/style edits update paint automatically. |
| `evalJsPattern(id, opts?)` | Evaluate `CUSTOM_JS` pattern (`opts`: `{ script?, autoClip?, timeoutMs? }`). |
| `evalWasmPattern(id, opts?)` | Evaluate `CUSTOM_WASM` pattern (`opts`: `{ path?, wasmBase64?, autoClip? }`). |
| `rulers()` / `addRuler(axis, position)` / `removeRuler(id)` / `clearRulers()` | Manage ruler strokes. |
| `nodeUpdate(id, index, patch, subPathIndex?)` | Edit a single node (`x`, `y`, `pressure`, `inX`, `inY`, `outX`, `outY`, `type`, `moveHandles?`). Supports undo and geometry lock. |
| `nodeInsert(id, index, node, subPathIndex?)` | Insert a `StrokeNode` JSON object at `index`. |
| `nodeRemove(id, index, subPathIndex?)` | Remove node (keeps ≥ 3 closed / ≥ 2 open). |
| `setClosed(id, closed)` | Open or close main contour. |
| `move(id, dx, dy)` | Translate all nodes and subpaths. |

### `esenho.pixels` (4)

| Method | Description |
| --- | --- |
| `get(x, y, layerId?)` | Read straight ARGB pixel `{ argb, hex, r, g, b, a }` (composite if `layerId` omitted). |
| `set(x, y, color, opts?)` | Write pixel (`opts`: `{ layerId?, blend? }`; `blend` defaults to `false`, overwriting even alpha `0`). |
| `readRect(x, y, width, height, layerId?)` | Read rectangle (max `1_048_576` px) → `{ x, y, width, height, pixels: [...] }`. |
| `writeRect(x, y, width, height, pixels, opts?)` | Write straight ARGB ints or hex strings (max `1_048_576` px, recorded in undo history; `blend` defaults to `false` and replaces pixels via a full-layer bitmap copy + undo snapshot per call). `esenho_jni.c` converts premultiplied `Bitmap` ↔ straight `quadro.c` RGBA at the JNI boundary. |

### `esenho.text` (4)

| Method | Description |
| --- | --- |
| `fonts()` | Font families discovered from the host OS (`VectorFont`). |
| `measure(text, opts?)` | Measured width in px (`opts`: `{ size?, family?, weight?, style? }`). |
| `outline(text, opts?)` | Closed double-contour glyph border polygons `[[[x, y], ...], ...]` (AWT baseline at `y = 0`; curve segments sampled at endpoints). |
| `addStroke(opts)` | Create vector text stroke `{ text, size?, family?, weight?, style?, x?, y? }` (`evenOdd: true`, `(x, y)` = **baseline**, top `≈ y - 0.75 * size`, bottom `≈ y + 0.22 * size`). |

### `esenho.clipboard` (4)

| Method | Description |
| --- | --- |
| `hasData()` | Whether selection clipboard currently holds pixels. |
| `copy()` / `cut()` / `paste()` | Copy, cut, or paste selection on active layer. |

### `esenho.groups` (9)

| Method | Description |
| --- | --- |
| `list()` | List groups (`id`, `name`, `collapsed`, `visible`, `parentId`, `layerIds`, `childGroupIds`, `strokeObjectIds`). |
| `create(name?)` / `rename(id, name)` / `delete(id)` | Group CRUD. |
| `move(id, delta)` | Reorder group. |
| `moveLayer(layerId, groupId)` | Assign layer to group (`null` ungroups). |
| `moveStroke(strokeId, groupId)` | Assign guide to group (`null` ungroups). |
| `nest(groupId, parentId)` | Nest group inside another (`null` moves to root). |
| `toggleVisible(id)` | Toggle group visibility. |

### `esenho.palettes` (6)

| Method | Description |
| --- | --- |
| `list()` / `active()` | List all palettes or return active palette. |
| `create(name)` / `delete(id)` | Create or delete custom palette. |
| `addColor(color, paletteId?)` | Add color (defaults to active palette). |
| `removeColor(index, paletteId?)` | Remove color by index. |

### `esenho.presets` (5)

| Method | Description |
| --- | --- |
| `list()` | Full preset catalog. |
| `exportJson()` | Export active brush settings as JSON string. |
| `importJson(json)` | Import preset JSON string/object compatible with active brush. |
| `saveCustom(name, category?, replace?)` | Save custom preset (`replace: false` creates new; `replace: true` updates existing with same name). |
| `deleteCustom(id)` | Delete custom preset. |

### `esenho.jsBrush` (5)

Procedural JS brushes evaluated directly inside the C QuickJS runtime (`esenho_js_brush.c`, with `TypedArray` planes and pixel budget). See [`docs/android-brushes.md`](android-brushes.md) for the `surface` callback API.

| Method | Description |
| --- | --- |
| `list()` | List saved JS procedural brushes. |
| `save(def)` | Save `{ id?, title, code, spacing?, params? }`. |
| `select(id)` / `delete(id)` | Activate or delete JS brush. |
| `preview(id)` | Validate and render preview → `{ ok, error }`. |

> **Tip:** Call `esenho.jsBrush.preview(id)` **once after `save()`** (never inside draw/stroke loops, which wastes budget and can hit the `50 ms` per-segment limit). Runtime errors inside `jsBrushRuntime` are not automatically re-thrown by `brush.stroke`.

### `esenho.wasmBrush` (8)

Freestanding WebAssembly (`wasm32`) brushes executed by the embedded `wasm3` runtime. Both legacy `render_dab` brushes (including `w_brush_set_context`) and `contextVersion: 2` (`w_brush_render_segment`, such as `parametric.wasm`) are supported.

| Method | Description |
| --- | --- |
| `hasBackend()` | Returns `true` when compiled with `ESENHO_WASM3=ON`. |
| `list()` | Lists loaded WASM brushes. |
| `inspect(path)` | Validates a `.wasm` brush module and returns its `w_brush_get_info()` JSON. |
| `loadFile(path, opts?)` | Loads a `.wasm` brush (auto-reads `<name>.brush.json` sidecar if present; override with `opts.manifest`). |
| `select(id)` / `delete(id)` | Activate or unload a WASM brush. |
| `setParam(index, value)` | Update a plugin parameter on the selected WASM brush. |
| `preview(id)` | Renders a `320x88` preview → `{ ok, error, width, height }`. |

### `esenho.wasmFilter` (2)

Freestanding WebAssembly (`wasm32`) filters executed by the embedded `wasm3` runtime with undo support and linear memory + ewasm gas limits.

| Method | Description |
| --- | --- |
| `inspect(path)` | Validates a `.wasm` filter module and returns its `w_plugin_get_info()` JSON. |
| `applyFile(path, p1?, p2?)` | Applies a `.wasm` filter onto the active layer (omitted `p1`/`p2` use defaults from `w_plugin_get_info()`). |

### `esenho.wasmPattern` (2)

Freestanding WebAssembly (`wasm32`) stroke fill/hatch patterns (`src/include/quadro_pattern_plugin.h`) executed by the embedded `wasm3` runtime with validation, memory cap, deterministic gas limit, and `12000`-point cap.

| Method | Description |
| --- | --- |
| `inspect(path)` | Validates a `.wasm` pattern module (`w_pattern_generate`) and returns its `w_pattern_get_info()` JSON. |
| `applyToStroke(id, path, opts?)` | Embeds a `.wasm` pattern module on guide `id` in `BRUSH_FILL` / `CUSTOM_WASM` mode (`opts`: `{ spacing?, angleDeg?, overshoot?, jitter?, seed?, autoClip?, name? }`). |

#### Compiling all built-ins as `.wasm` and bare builds

```sh
# Compile all 106 built-in brushes and 97 filters to bin/wasm-plugins/
make wasm-plugins

# Desktop without built-in brushes/filters (embedded wasm3 remains ON)
ESENHO_BUILTIN_PLUGINS=OFF ESENHO_WASM3=ON ./desktop/run.sh
make linux-bare

# Android APK without built-in brushes/filters (embedded wasm3 remains ON)
make apk-bare
```

### `esenho.water` (2)

| Method | Description |
| --- | --- |
| `dry()` | Dry all wet paint simulation buffers. |
| `diffuse(steps?)` | Step wet-paint diffusion (`steps` defaults to `1`). |

### `esenho.io` (7)

| Method | Description |
| --- | --- |
| `savePng(path)` | Save composite image as PNG. |
| `saveLayerPng(path, layerId?)` | Save single layer as PNG. |
| `exportImage(path, format?, quality?)` | Export composite image as `PNG`, `JPEG`, or `WEBP`. |
| `exportLayer(path, layerId?, format?, quality?)` | Export single layer as `PNG`, `JPEG`, or `WEBP`. |
| `loadImageToLayer(path, addNewLayer?)` | Load image file onto a layer (`addNewLayer` defaults to `true`). |
| `saveProject(path)` / `loadProject(path)` | Save or load editable `.esenho` archive. |

---

## Included brushes (106)

Use `esenho.brush.select("<id>")` and `esenho.brush.setPluginParam(<index>, <value>)`. Parameter labels and ranges below are dumped directly from `esenho.brush.list()` (labels retain the built-in catalog language).

| ID | Title | Category | Spacing | Plugin params (`index:name`) |
| --- | --- | --- | ---: | --- |
| `aurora_borealis` | Aurora Borealis Curtains | Atmospheric | 0.05 | `0:Curtain Height` (20..150px, default 80), `1:Solar Wind Flutter` (10..100%, default 60), `2:Nitrogen Violet` (0..100%, default 50), `3:Ray Density` (10..100%, default 75) |
| `ballpoint_pen` | Caneta esferográfica | Inking | 0.06 | `0:Fluxo` (0..100%, default 80), `1:Falhas da esfera` (0..100%, default 46), `2:Estrias` (0..100%, default 72), `3:Acúmulo` (0..100%, default 39) |
| `bioluminescence_jellyfish` | Bioluminescent Medusa | Abyssal Bio | 0.06 | `0:Tentacle Length` (20..150px, default 70), `1:Luciferin Glow` (20..100%, default 85), `2:Bell Undulation` (10..100%, default 60), `3:Umbrella Clarity` (20..100%, default 75) |
| `biomimetic_gecko_setae` | Gecko Adhesion Setae | Biomimetics | 0.05 | `0:Setae Density` (20..100%, default 75), `1:Spatula Spread` (10..100%, default 60), `2:Adhesion Grip` (20..100%, default 85), `3:Shear Rake Angle` (0..60deg, default 30) |
| `blending_stump` | Esfuminho | Sketch | 0.06 | `0:Intensidade` (0..100%, default 69), `1:Coleta` (0..100%, default 76), `2:Retenção` (0..100%, default 71) |
| `bristle_oil` | Bristle Oil Paint | Paint | 0.03 | `0:Bristle Count` (6..32bristles, default 18), `1:Depletion Rate` (0..100%, default 35), `2:Wet Color Mix` (0..100%, default 40), `3:Stiffness` (10..100%, default 60) |
| `calligraphy_cap` | Spray caligráfico | Airbrush | 0.05 | `0:Vazão` (0..100%, default 94), `1:Distância` (0..100%, default 86), `2:Névoa` (0..100%, default 45), `3:Gotículas` (0..100%, default 59), `4:Ângulo` (0..180°, default 130), `5:Abertura do leque` (8..80%, default 25) |
| `calligraphy_ribbon` | Calligraphy Ribbon Nib | Inking | 0.04 | `0:Nib Angle` (0..180deg, default 45), `1:Flatness` (50..98%, default 85), `2:Ink Flow` (20..100%, default 90), `3:Follow Stroke (0=off, 1=on)` (0/1, default 0) |
| `caustic_water_sunlight` | Underwater Sun Caustics | Aquatic | 0.05 | `0:Wave Frequency` (20..120%, default 60), `1:Focus Sharpness` (20..100%, default 75), `2:Prism Dispersion` (0..100%, default 65), `3:Deep Water Attenuation` (10..100%, default 70) |
| `cellular_automata_brians_brain` | Brian's Brain Automaton | Complexity | 0.05 | `0:Simulation Steps` (1..5gen, default 2), `1:Spark Injection` (10..100%, default 75), `2:Firing Glow` (20..100%, default 90), `3:Refractory Hue` (0..100%, default 50) |
| `charcoal_chalk` | Charcoal & Rough Chalk | Sketch | 0.05 | `0:Paper Roughness` (20..100%, default 65), `1:Grain Cell Scale` (1..4px, default 2), `2:Valley Penetration` (20..100%, default 80), `3:Crumble Texture` (0..100%, default 30) |
| `chisel_marker` | Marcador chanfrado a álcool | Paint | 0.06 | `0:Fluxo de tinta` (0..100%, default 79), `1:Ângulo da ponta` (0..180°, default 145), `2:Espessura da ponta` (8..60%, default 25), `3:Absorção do papel` (0..100%, default 62), `4:Fibras do feltro` (0..100%, default 20), `5:Desgaste da carga` (0..100%, default 12) |
| `chromatic_holo_warp` | Molten Mercury Holograph | Optics & Liquid | 0.05 | `0:Molten Smear` (0..100%, default 70), `1:Chromatic Aberration` (0..100%, default 60), `2:Holo Iridescence` (0..100%, default 80), `3:Metallic Specular` (0..100%, default 75) |
| `colored_pencil` | Layered Colored Pencil | Sketch | 0.07 | `0:Paper Tooth` (0..100%, default 45), `1:Pigment Load` (0..100%, default 72), `2:Point Hardness` (0..100%, default 35), `3:Paper Grain Scale` (1..8px, default 2) |
| `crystal_birefringence_calcite` | Calcite Double Refraction | Mineral Optics | 0.05 | `0:Ray Split Distance` (2..30px, default 12), `1:Optic Axis Angle` (0..180deg, default 45), `2:Polarization Split` (10..100%, default 80), `3:Cleavage Gloss` (10..100%, default 65) |
| `crystal_growth_dendrite` | Hexagonal Ice Dendrite | Crystalline | 0.06 | `0:Branch Density` (2..8axes, default 5), `1:Facet Sharpness` (10..100%, default 65), `2:Ice Opacity` (20..100%, default 85), `3:Prism Shimmer` (0..100%, default 70) |
| `dip_pen` | Flexible Dip Pen | Inking | 0.04 | `0:Ink Flow` (0..100%, default 85), `1:Nib Angle` (0..180deg, default 45), `2:Nib Flexibility` (0..100%, default 70), `3:Paper Feathering` (0..100%, default 18) |
| `double_load` | Pincel de carga dupla | Paint | 0.05 | `0:Carga de tinta` (0..100%, default 96), `1:Flexibilidade` (0..100%, default 42), `2:Separação das cerdas` (0..100%, default 32), `3:Ângulo` (0..180°, default 110), `4:Segunda cor · R` (0..255, default 255), `5:Segunda cor · G` (0..255, default 181), `6:Segunda cor · B` (0..255, default 49), `7:Transição` (0..100%, default 46) |
| `dragon_scale_armor` | Dragon Scale Armor | Creature FX | 0.05 | `0:Scale Pitch` (6..28px, default 12), `1:3D Relief Depth` (20..100%, default 75), `2:Dorsal Ridge` (10..100%, default 70), `3:Reptilian Sheen` (10..100%, default 60) |
| `dry_flat_brush` | Dry Bristle Brush | Paint | 0.07 | `0:Paint Load` (0..100%, default 80), `1:Bristle Separation` (0..100%, default 65), `2:Color Pickup` (0..100%, default 12), `3:Paint Depletion` (0..100%, default 55) |
| `dry_marker` | Marcador de feltro seco | Paint | 0.06 | `0:Fluxo de tinta` (0..100%, default 90), `1:Ângulo da ponta` (0..180°, default 160), `2:Espessura da ponta` (8..60%, default 21), `3:Absorção do papel` (0..100%, default 16), `4:Fibras do feltro` (0..100%, default 88), `5:Desgaste da carga` (0..100%, default 78) |
| `drying_pigment` | Drying Pigment | Paint Physics | 0.05 | `0:Drying Texture` (0..100%, default 65), `1:Edge Deposit` (0..100%, default 72), `2:Paper Grain` (0..100%, default 42), `3:Pigment Load` (10..100%, default 78) |
| `electric_discharge_kirlian` | Kirlian Corona Bio-Aura | Bio-Electrical | 0.05 | `0:Corona Reach` (10..120%, default 65), `1:Streamer Density` (20..100%, default 75), `2:Ozone Violet Glow` (20..100%, default 85), `3:Spark Energy` (20..100%, default 80) |
| `fat_cap` | Spray Fat Cap | Airbrush | 0.07 | `0:Vazão` (0..100%, default 85), `1:Distância` (0..100%, default 97), `2:Névoa` (0..100%, default 58), `3:Gotículas` (0..100%, default 74) |
| `felt_marker` | Translucent Chisel Marker | Paint | 0.08 | `0:Ink Flow` (0..100%, default 70), `1:Nib Angle` (0..180deg, default 45), `2:Nib Width Ratio` (10..100%, default 30), `3:Paper Feathering` (0..100%, default 12) |
| `ferroelectric_domain_walls` | Ferroelectric Domain Walls | Solid State | 0.05 | `0:Domain Pitch` (4..24px, default 10), `1:Wall Angle` (45..180deg, default 90), `2:Barkhausen Jitter` (10..100%, default 65), `3:Polarization Contrast` (20..100%, default 80) |
| `ferrofluid_magnetic` | Ferrofluid Magnetic Spikes | Magnetic Physics | 0.05 | `0:Magnetic Field` (20..100%, default 75), `1:Spike Sharpness` (10..100%, default 80), `2:Surface Tension` (10..100%, default 50), `3:Metallic Specular` (20..100%, default 90) |
| `fiber_optic_strands` | Illuminated Fiber Optics | Optics | 0.05 | `0:Fiber Count` (8..36fibers, default 24), `1:Core Brightness` (20..100%, default 90), `2:Chromatic Leakage` (0..100%, default 65), `3:Bundle Spread` (10..100%, default 70) |
| `fluid_smoke_swirl` | Navier-Stokes Fluid Swirl | Fluid Dynamics | 0.05 | `0:Vorticity Swirl` (0..100%, default 65), `1:Fluid Viscosity` (0..100%, default 20), `2:Turbulence` (0..100%, default 50), `3:Dye Density` (10..100%, default 80) |
| `fountain_pen` | Caneta-tinteiro | Inking | 0.05 | `0:Fluxo` (0..100%, default 92), `1:Flexão da pena` (0..100%, default 85), `2:Absorção` (0..100%, default 40), `3:Alimentação capilar` (0..100%, default 75), `4:Ângulo` (0..180°, default 147) |
| `fractal_lightning` | Lichtenberg Lightning Bolt | Physical Simulation | 0.08 | `0:Voltage Branching` (1..10depth, default 5), `1:Arc Jitter / Chaos` (10..100%, default 65), `2:Core Intensity` (20..100%, default 90), `3:Ground Attraction` (0..100%, default 70) |
| `glitch_datamosh_matrix` | Datamosh Glitch Matrix | Digital FX | 0.06 | `0:Macroblock Size` (4..24px, default 8), `1:Mosh Vector Drift` (10..100%, default 60), `2:Chroma Aberration` (0..100%, default 75), `3:Bit-Crush Quantize` (0..100%, default 50) |
| `gouache_flat` | Gouache Flat Brush | Paint | 0.07 | `0:Paint Load` (0..100%, default 95), `1:Bristle Separation` (0..100%, default 25), `2:Color Pickup` (0..100%, default 18), `3:Paint Depletion` (0..100%, default 18) |
| `graphite_grade` | Grafite 4H a 8B | Sketch | 0.06 | `0:Grafite 4H (-4) a 8B (+8)` (-4..8, default 2), `1:Textura do papel` (0..100%, default 78), `2:Desgaste da ponta` (0..100%, default 58), `3:Ângulo` (0..180°, default 115) |
| `graphite_pencil` | Graphite Pencil HB–6B | Sketch | 0.07 | `0:Paper Tooth` (0..100%, default 55), `1:Graphite Load` (0..100%, default 78), `2:Lead Hardness` (0..100%, default 55), `3:Paper Grain Scale` (1..8px, default 2) |
| `graphite_side` | Lápis deitado | Sketch | 0.05 | `0:Grafite 4H (-4) a 8B (+8)` (-4..8, default 5), `1:Textura do papel` (0..100%, default 78), `2:Desgaste da ponta` (0..100%, default 58), `3:Ângulo` (0..180°, default 115) |
| `gravitational_lens_einstein` | Einstein Gravitational Lens | Relativity | 0.05 | `0:Einstein Radius` (10..100%, default 55), `1:Mass Compactness` (20..100%, default 75), `2:Photon Sphere Glow` (10..100%, default 80), `3:Gravitational Redshift` (0..100%, default 65) |
| `gravity_drip` | Gravity Drip Paint | Paint Physics | 0.04 | `0:Drip Length` (4..100px, default 36), `1:Gravity` (0..100%, default 85), `2:Paint Load` (10..100%, default 72), `3:Drip Spread` (0..100%, default 35) |
| `height_relief` | Accumulating Height Relief | Impasto | 0.04 | `0:Relief Depth` (1..100%, default 65), `1:Sculpt Softness` (0..100%, default 48), `2:Light Direction` (0..359deg, default 315), `3:Surface Grain` (0..100%, default 20) |
| `holographic_interference` | Diffraction Rainbow Foil | Optics | 0.05 | `0:Film Thickness` (20..150nm, default 65), `1:Grating Frequency` (20..120%, default 70), `2:Iridescence Saturation` (20..100%, default 85), `3:Foil Reflectivity` (0..100%, default 60) |
| `holographic_stereogram` | Autostereogram Lenticular | Holography | 0.05 | `0:Lenticular Pitch` (3..16px, default 6), `1:Parallax Disparity` (10..100%, default 70), `2:Channel Contrast` (20..100%, default 80), `3:Depth Layer` (1..4plane, default 2) |
| `impasto_knife` | Espátula de pintura | Paint | 0.06 | `0:Carga de tinta` (0..100%, default 72), `1:Raspagem` (0..100%, default 65), `2:Relevo` (0..100%, default 86), `3:Ângulo` (0..180°, default 125) |
| `impasto_oil` | Óleo com cerdas e relevo | Paint | 0.06 | `0:Carga de tinta` (0..100%, default 92), `1:Flexibilidade` (0..100%, default 61), `2:Separação das cerdas` (0..100%, default 59), `3:Mistura` (0..100%, default 55), `4:Relevo` (0..100%, default 82), `5:Cerdas` (4..48, default 29) |
| `iridescent_soap_bubble` | Iridescent Soap Bubbles | Optics | 0.06 | `0:Film Iridescence` (20..100%, default 85), `1:Membrane Clarity` (20..100%, default 70), `2:Specular Glint` (20..100%, default 80), `3:Color Rings` (1..8bands, default 4) |
| `kneaded_eraser` | Borracha limpa-tipos | Sketch | 0.08 | `0:Remoção` (0..100%, default 56), `1:Textura do papel` (0..100%, default 74), `2:Aderência` (0..100%, default 38) |
| `lichen_symbiosis` | Symbiotic Lichen Colony | Botanical | 0.05 | `0:Lobe Scale` (4..24px, default 10), `1:Algal Vibrance` (20..100%, default 75), `2:Apothecia Discs` (0..100%, default 50), `3:Cortex Texture` (10..100%, default 65) |
| `liquid_mercury_chrome` | Molten Liquid Mercury | Fluid Metal | 0.05 | `0:Reflectivity` (30..100%, default 90), `1:Meniscus Bulge` (10..100%, default 65), `2:Fresnel Rim` (10..100%, default 80), `3:Horizon Contrast` (10..100%, default 75) |
| `liquify_warp` | Liquify Warp | Distort | 0.05 | `0:Mode (0:Push 1:Bloat 2:Pinch 3:CW 4:CCW)` (Empurrar/Inflar/Contrair/Girar à direita/Girar à esquerda, default 0), `1:Strength` (5..100%, default 55), `2:Falloff` (10..100%, default 70), `3:Pressure Sensitivity` (0/1, default 1) |
| `magma_crust_tectonic` | Volcanic Magma Fissures | Geology | 0.05 | `0:Fissure Width` (20..100%, default 60), `1:Magma Heat` (20..100%, default 85), `2:Crust Roughness` (10..100%, default 70), `3:Glow Radiance` (10..100%, default 75) |
| `magnetohydrodynamic_dynamo` | Planetary Geodynamo Plasma | Geophysics | 0.05 | `0:Helical Columns` (1..8coils, default 4), `1:Magnetic Flux Density` (20..100%, default 75), `2:Toroidal Field Mix` (10..90%, default 60), `3:Induction Radiance` (20..100%, default 85) |
| `metamaterial_invisibility` | Metamaterial Invisibility Cloak | Metamaterials | 0.05 | `0:Cloaking Radius` (20..100%, default 65), `1:Negative Index N` (10..100%, default 75), `2:Evanescent Glow` (10..100%, default 80), `3:Transmittance` (30..100%, default 90) |
| `meteor_shower_bolide` | Hypersonic Meteor Bolide | Astronomy | 0.05 | `0:Ionization Trail` (20..150px, default 75), `1:Fireball Heat` (20..100%, default 90), `2:Spallation Sparks` (10..100%, default 65), `3:Shock Cone Width` (10..100%, default 60) |
| `moire_interference_silk` | Woven Silk Moiré Waves | Textiles | 0.05 | `0:Weave Pitch` (2..10px, default 4), `1:Twist Angle` (1..25deg, default 8), `2:Silk Luster` (20..100%, default 85), `3:Moiré Contrast` (20..100%, default 75) |
| `mycelium_hyphae` | Bioluminescent Mycelium | Living Simulation | 0.05 | `0:Active Spores` (16..64tips, default 32), `1:Chemotaxis Attraction` (10..100%, default 70), `2:Branching Rate` (10..100%, default 60), `3:Bioluminescent Glow` (20..100%, default 85) |
| `nebula_stellar_birth` | Cosmic Stellar Cradle | Cosmic | 0.05 | `0:Gas Cloud Density` (20..100%, default 75), `1:Dark Dust Lanes` (10..100%, default 60), `2:Protostar Sparks` (0..100stars, default 50), `3:O-III Teal vs H-Alpha` (10..100%, default 70) |
| `neon_cyber_circuit` | Cybernetic PCB Traces | Cyberpunk | 0.05 | `0:Trace Width` (1..5px, default 2), `1:Via Pad Density` (10..100%, default 65), `2:Neon Radiance` (20..100%, default 85), `3:Grid Pitch` (4..16px, default 8) |
| `neon_glow` | Neon Glow & Plasma | Special FX | 0.05 | `0:Core Intensity` (20..100%, default 80), `1:Glow Spread` (10..100%, default 50), `2:Additive Luminosity` (20..100%, default 75), `3:Color Saturation` (20..100%, default 90) |
| `origami_kaleido` | Poincare Origami Kaleidoscope | Sacred Geometry | 0.05 | `0:Symmetry Fold (N)` (4..16folds, default 8), `1:Hyperbolic Warp` (0..100%, default 65), `2:Origami Crease` (0..90deg, default 45), `3:Crystal Bloom` (0..100%, default 70) |
| `parametric` | Paramétrico | Paint | 0.10 | — |
| `particle_spray` | Particle Airbrush Splatter | Airbrush | 0.05 | `0:Particle Density` (10..80part, default 35), `1:Splatter Jitter` (0..100%, default 30), `2:Droplet Size` (1..4px, default 2), `3:Flow Accumulation` (10..100%, default 70) |
| `peacock_feather_barbules` | Peacock Feather Eyespot | Photonic Bio | 0.05 | `0:Eyespot Diameter` (20..100%, default 65), `1:Barbule Density` (20..100%, default 75), `2:Photonic Vibrance` (20..100%, default 85), `3:Bronze Halo` (10..100%, default 70) |
| `pixel_dither` | Pixel Dither Shading | Pixel Art | 0.05 | `0:grid` (1..8px, default 1), `1:matrix` (2x2/4x4/8x8, default 1), `2:Density Bias` (0..100%, default 50), `3:Contrast` (20..150%, default 100) |
| `plasma_ball_arc` | Tesla Plasma Globe | Electrical | 0.06 | `0:Streamer Count` (2..12filaments, default 6), `1:Filament Jitter` (10..100%, default 70), `2:Electrode Glow` (20..100%, default 85), `3:Touch Hotspot` (10..100%, default 80) |
| `poster_marker` | Marcador de cartazismo | Paint | 0.06 | `0:Fluxo de tinta` (0..100%, default 100), `1:Ângulo da ponta` (0..180°, default 168), `2:Espessura da ponta` (8..60%, default 15), `3:Absorção do papel` (0..100%, default 24), `4:Fibras do feltro` (0..100%, default 10), `5:Desgaste da carga` (0..100%, default 6) |
| `powder_pastel` | Pastel seco em pó | Sketch | 0.07 | `0:Carga de pó` (0..100%, default 83), `1:Granulação` (0..100%, default 78), `2:Mistura` (0..100%, default 44), `3:Ângulo` (0..180°, default 119) |
| `prismatic_refract_kaleidoscope` | Specular Mirror Kaleidoscope | Geometric Optics | 0.05 | `0:Mirror Slices` (3..12folds, default 6), `1:Chamber Zoom` (50..200%, default 100), `2:Seam Bevel Glow` (0..100%, default 70), `3:Mirror Rotation` (0..100%, default 45) |
| `quantum_chroma_tunnel` | Quantum Event Horizon Lensing | Astrophysics VFX | 0.05 | `0:Singularity Mass` (10..100%, default 60), `1:Accretion Plasma` (0..100%, default 80), `2:Spacetime Vortex` (0..100%, default 70), `3:Doppler Beaming` (0..100%, default 50) |
| `quantum_probability_cloud` | Quantum Probability Orbital | Quantum Physics | 0.05 | `0:Orbital Type (0=s,1=p,2=d,3=hyb)` (s/p/d/Híbrido, default 2), `1:Cloud Density` (20..100%, default 75), `2:Stochastic Hits` (0..100dots, default 40), `3:Phase Glow` (10..100%, default 80) |
| `radioactive_cloud_chamber` | Wilson Cloud Chamber | Nuclear Physics | 0.05 | `0:Particle Rate` (2..15tracks, default 6), `1:Alpha vs Beta Mix` (10..90%, default 50), `2:Vapor Density` (20..100%, default 80), `3:Bragg Peak Bloom` (20..100%, default 75) |
| `reaction_diffusion` | Turing Reaction-Diffusion | Organic Simulation | 0.05 | `0:Pattern Type (0=Coral 1=Spots 2=Mitosis 3=Waves)` (Coral/Manchas/Mitose/Ondas, default 0), `1:Simulation Speed` (1..10iter, default 6), `2:Pattern Scale` (10..100%, default 50), `3:Seed Deposition` (10..100%, default 75) |
| `rollerball_pen` | Caneta rollerball | Inking | 0.06 | `0:Fluxo` (0..100%, default 88), `1:Absorção` (0..100%, default 70), `2:Textura do papel` (0..100%, default 18), `3:Acúmulo` (0..100%, default 72) |
| `sand_dune_ripples` | Desert Sand Dune Ripples | Sedimentary | 0.05 | `0:Ripple Pitch` (4..24px, default 10), `1:Slope Relief` (20..100%, default 75), `2:Grain Texture` (10..100%, default 60), `3:Dune Warmth` (20..100%, default 80) |
| `sand_sim` | Falling Sand Physics | Special FX | 0.05 | `0:Grain Density` (10..100grãos, default 50), `1:Gravity Tumble` (0..80px, default 35), `2:Shade Variation` (0..60%, default 25), `3:Tumble Spread` (10..100%, default 40) |
| `sign_painter` | Pincel de letrista | Paint | 0.05 | `0:Carga de tinta` (0..100%, default 96), `1:Flexibilidade` (0..100%, default 67), `2:Separação das cerdas` (0..100%, default 22), `3:Ângulo` (0..180°, default 163) |
| `skinny_cap` | Spray Skinny Cap | Airbrush | 0.05 | `0:Vazão` (0..100%, default 60), `1:Distância` (0..100%, default 49), `2:Névoa` (0..100%, default 38), `3:Gotículas` (0..100%, default 44) |
| `slime_mold_physarum` | Physarum Slime Bio-Network | Bio-Simulation | 0.05 | `0:Vein Density` (20..100%, default 70), `1:Peristaltic Pulse` (10..100%, default 65), `2:Chemotactic Reach` (10..100%, default 80), `3:Vein Viscosity` (10..100%, default 60) |
| `smoke_ring_vortex` | Toroidal Vortex Smoke Ring | Fluid Dynamics | 0.05 | `0:Ring Diameter` (20..100%, default 60), `1:Torus Thickness` (10..80%, default 35), `2:Vortex Swirl` (10..100%, default 75), `3:Dissipation` (10..100%, default 50) |
| `soft_pastel` | Soft Pastel Stick | Sketch | 0.08 | `0:Paper Tooth` (0..100%, default 65), `1:Chalk Load` (0..100%, default 90), `2:Stick Hardness` (0..100%, default 20), `3:Paper Grain Scale` (1..8px, default 3) |
| `solar_flare_prominence` | Solar Coronal Prominence | Heliophysics | 0.05 | `0:Loop Arch Height` (20..150px, default 80), `1:Plasma Heat` (20..100%, default 90), `2:Flux Filaments` (2..12tubes, default 6), `3:Footpoint Kernel` (20..100%, default 85) |
| `sonoluminescence_bubble` | Sonoluminescence Flash | Acousto-Optics | 0.05 | `0:Acoustic Frequency` (20..120%, default 60), `1:Flash Brilliance` (20..100%, default 90), `2:Bubble Density` (10..100%, default 50), `3:Shock Rings` (10..100%, default 70) |
| `soundwave_cymatics` | Chladni Acoustic Cymatics | Acoustics | 0.05 | `0:Harmonic Mode M` (1..8mode, default 3), `1:Harmonic Mode N` (1..8mode, default 5), `2:Nodal Sharpness` (20..100%, default 80), `3:Plate Damping` (10..100%, default 65) |
| `studio_airbrush` | Aerógrafo profissional | Airbrush | 0.04 | `0:Vazão` (0..100%, default 70), `1:Distância` (0..100%, default 90), `2:Névoa` (0..100%, default 38), `3:Gotículas` (0..100%, default 14) |
| `sumi_ink` | Sumi-e de cerdas | Inking | 0.04 | `0:Carga de tinta` (0..100%, default 88), `1:Flexibilidade` (0..100%, default 85), `2:Separação das cerdas` (0..100%, default 52), `3:Desgaste da carga` (0..100%, default 72), `4:Dispersão` (0..100%, default 68) |
| `superfluid_helium_vortices` | Superfluid Quantum Vortices | Quantum Fluid | 0.05 | `0:Vortex Lattice Pitch` (6..28px, default 12), `1:Singularity Sharpness` (20..100%, default 85), `2:Quantum Circulation` (10..100%, default 70), `3:Condensate Coherence` (20..100%, default 80) |
| `supernova_shockwave` | Supernova Shockwave | Astrophysics | 0.06 | `0:Shock Sharpness` (20..100%, default 80), `1:RT Instability Fingers` (4..24lobes, default 12), `2:Ejecta Turbulence` (10..100%, default 65), `3:Synchrotron Glow` (10..100%, default 75) |
| `thermal_pyro` | Blackbody Pyro Heat | Thermodynamics | 0.05 | `0:Ignition Heat` (20..100%, default 80), `1:Heat Diffusion` (10..100%, default 60), `2:Carbon Charring` (10..100%, default 70), `3:Ember Sparks` (0..100%, default 75) |
| `topographic_contour_isolines` | Topographic Contour Isolines | Cartography | 0.05 | `0:Contour Interval` (3..20px, default 8), `1:Terrain Roughness` (10..100%, default 60), `2:Line Sharpness` (20..100%, default 85), `3:Slope Shading` (0..100%, default 50) |
| `voronoi_mosaic` | Voronoi Crystal Stained Glass | Cellular Geometry | 0.06 | `0:Cell Density` (6..48cells, default 20), `1:Border Thickness` (1..10px, default 3), `2:3D Facet Bevel` (0..100%, default 70), `3:Border Style (0=Lead 1=Gold 2=Frost)` (Chumbo/Ouro/Gelo, default 0) |
| `watercolor_bleed` | Watercolor Bleed Wash | Watercolor | 0.05 | `0:Water Load` (10..100%, default 70), `1:Coffee-Ring Fringe` (0..100%, default 55), `2:Granulation` (0..100%, default 40), `3:Bleed Spread` (0..50%, default 25) |
| `wax_crayon` | Wax Crayon | Sketch | 0.08 | `0:Paper Tooth` (0..100%, default 50), `1:Wax Load` (0..100%, default 85), `2:Stick Hardness` (0..100%, default 65), `3:Paper Grain Scale` (1..8px, default 3) |
| `worn_crayon` | Giz de cera com desgaste | Sketch | 0.06 | `0:Carga de cera` (0..100%, default 94), `1:Atrito` (0..100%, default 82), `2:Desgaste` (0..100%, default 84), `3:Ângulo` (0..180°, default 136), `4:Arraste de cor` (0..100%, default 28) |
| `xray_radiography_bone` | Skeletal X-Ray Radiography | Medical FX | 0.05 | `0:Bone Radiopacity` (20..100%, default 85), `1:Soft Tissue Envelope` (10..100%, default 60), `2:Emulsion Grain` (0..100%, default 45), `3:Fluoroscopy Invert` (0/1, default 0) |
| `rigger` | Rigger · filete longo | Paint | 0.05 | `0:Carga` (0..100%, default 92), `1:Flexibilidade` (0..100%, default 86), `2:Abertura` (0..100%, default 34), `3:Coesão capilar` (0..100%, default 84), `4:Feixes de cerdas` (2..48, default 12), `5:Mistura na ponta` (0..100%, default 25) |
| `filbert` | Língua de gato · Filbert | Paint | 0.05 | `0:Carga` (0..100%, default 87), `1:Flexibilidade` (0..100%, default 58), `2:Abertura` (0..100%, default 81), `3:Coesão capilar` (0..100%, default 64), `4:Feixes de cerdas` (2..48, default 32), `5:Mistura na ponta` (0..100%, default 42) |
| `natural_fan` | Leque natural | Paint | 0.05 | `0:Carga` (0..100%, default 72), `1:Flexibilidade` (0..100%, default 48), `2:Abertura` (0..100%, default 97), `3:Coesão capilar` (0..100%, default 63), `4:Feixes de cerdas` (2..48, default 28), `5:Mistura na ponta` (0..100%, default 35) |
| `worn_flat` | Trincha desgastada | Paint | 0.05 | `0:Carga` (0..100%, default 63), `1:Flexibilidade` (0..100%, default 32), `2:Abertura` (0..100%, default 94), `3:Coesão capilar` (0..100%, default 26), `4:Feixes de cerdas` (2..48, default 38), `5:Mistura na ponta` (0..100%, default 38) |
| `pinstriping` | Pinstriping · espada | Paint | 0.05 | `0:Carga` (0..100%, default 98), `1:Flexibilidade` (0..100%, default 97), `2:Abertura` (0..100%, default 50), `3:Coesão capilar` (0..100%, default 92), `4:Feixes de cerdas` (2..48, default 18), `5:Mistura na ponta` (0..100%, default 14) |
| `rake_brush` | Pincel pente | Paint | 0.05 | `0:Carga` (0..100%, default 94), `1:Flexibilidade` (0..100%, default 40), `2:Abertura` (0..100%, default 95), `3:Coesão capilar` (0..100%, default 18), `4:Feixes de cerdas` (2..48, default 8), `5:Mistura na ponta` (0..100%, default 29) |
| `mop_brush` | Mop · ponta macia | Paint | 0.05 | `0:Carga` (0..100%, default 100), `1:Flexibilidade` (0..100%, default 69), `2:Abertura` (0..100%, default 91), `3:Coesão capilar` (0..100%, default 78), `4:Feixes de cerdas` (2..48, default 36), `5:Mistura na ponta` (0..100%, default 48) |
| `splatter_brush` | Escova de respingos | Paint | 0.24 | `0:Carga` (0..100%, default 85), `1:Viscosidade` (0..100%, default 40), `2:Dispersão` (0..100%, default 88), `3:Impulso` (0..100%, default 70) |
| `silverpoint` | Ponta de prata | Paint | 0.05 | `0:Depósito de metal` (0..100%, default 72), `1:Abrasividade` (0..100%, default 61), `2:Polimento` (0..100%, default 76), `3:Tom metálico` (0..100%, default 85) |
| `technical_pen` | Caneta técnica capilar | Paint | 0.07 | `0:Carga` (0..100%, default 94), `1:Capilaridade` (0..100%, default 65), `2:Absorção` (0..100%, default 45), `3:Mistura na ponta` (0..100%, default 7) |
| `sea_sponge` | Esponja natural | Paint | 0.22 | `0:Carga` (0..100%, default 83), `1:Porosidade` (0..100%, default 66), `2:Compressão` (0..100%, default 58), `3:Mistura na ponta` (0..100%, default 53) |
| `screen_squeegee` | Rodo de serigrafia | Paint | 0.06 | `0:Carga` (0..100%, default 95), `1:Passo da malha (px)` (2..14, default 4), `2:Filamentos` (0..100%, default 49), `3:Mistura na ponta` (0..100%, default 23), `4:Ângulo do rodo` (0..180°, default 73) |
| `oil_stick` | Bastão de tinta oleosa | Paint | 0.07 | `0:Carga` (0..100%, default 84), `1:Maciez` (0..100%, default 58), `2:Espessura` (0..100%, default 44), `3:Mistura na ponta` (0..100%, default 46) |
| `pigment_putty` | Massa pigmentada | Paint | 0.08 | `0:Carga` (0..100%, default 92), `1:Plasticidade` (0..100%, default 78), `2:Espessura` (0..100%, default 86), `3:Mistura na ponta` (0..100%, default 68) |

---

## Included filters (97)

Use `esenho.filters.apply("<id>", p1?, p2?)`. Omitted parameters fall back to their built-in defaults. Entries below are dumped directly from `esenho.filters.list()` (labels retain the built-in catalog language).

| ID | Title | Params |
| --- | --- | --- |
| `anamorphic` | Flare anamórfico | `p1`: Comprimento (4..240px, default 90), `p2`: Limiar de luz (80..250, default 180) |
| `bilateral` | Suavização bilateral | `p1`: Raio (1..4px, default 3), `p2`: Tolerância de cor (1..100, default 25) |
| `black_point` | Ponto preto | `p1`: Ponto preto (0..200, default 25) |
| `bleach_bypass` | Bleach bypass | `p1`: Contraste (0..100%, default 50), `p2`: Dessaturação (0..100%, default 65) |
| `bloom` | Bloom Glow | `p1`: Luma Threshold (80..240, default 160), `p2`: Glow Radius (2..30px, default 8) |
| `blur` | Blur | `p1`: Radius (1..40px, default 5), `p2`: Passes (1..5, default 1) |
| `brightness` | Brightness | `p1`: Delta (-100..100, default 30) |
| `brushed_metal` | Metal escovado | `p1`: Escovação (0..100%, default 70), `p2`: Direção (0..179°, default 0) |
| `channel_mixer` | Misturar canais | `p1`: Rotação RGB (0..100%, default 50), `p2`: Monocromático (0..100%, default 0) |
| `chromatic` | Chromatic Aberration | `p1`: Shift Radius (1..40px, default 8), `p2`: Mode (0=Radial, 1=Hori) (0..1, default 0) |
| `cmyk_print` | Impressão CMYK | `p1`: Retícula (2..20px, default 7), `p2`: Desregistro (0..12px, default 1) |
| `color_balance` | Balanço de cores | `p1`: Vermelho / ciano (-100..100, default 20), `p2`: Azul / amarelo (-100..100, default -15) |
| `colorize` | Colorizar | `p1`: Matiz (0..359°, default 200), `p2`: Saturação (0..100%, default 65) |
| `contour_map` | Mapa de altitude | `p1`: Faixas de altitude (3..32, default 12), `p2`: Largura tonal das curvas (1..100, default 35) |
| `contrast` | Contrast | `p1`: Factor (-80..80, default 30) |
| `crackle` | Craquelado | `p1`: Tamanho das células (8..120px, default 38), `p2`: Profundidade das fissuras (0..100%, default 65) |
| `cross_process` | Processo cruzado | `p1`: Intensidade (0..100%, default 75), `p2`: Calor (-50..50, default 10) |
| `crosshatch` | Hachura cruzada | `p1`: Espaçamento (3..24px, default 7), `p2`: Mistura (0..100%, default 100) |
| `cyanotype` | Cianotipia | `p1`: Contraste (0..150%, default 40), `p2`: Textura do papel (0..60%, default 15) |
| `diffraction_star` | Estrelas de difração | `p1`: Comprimento (4..160px, default 48), `p2`: Limiar de luz (80..250, default 185) |
| `dither` | Dither | `p1`: Luma Bias (-64..64, default 0), `p2`: Invert (0..1, default 0) |
| `duotone` | Duotone Gradient | `p1`: Palette (0=Cyber, 1=Synth, 2=Matrix, 3=Gold) (0..3, default 0), `p2`: Contrast (50..200, default 110) |
| `edge` | Edge Detect | `p1`: Sensitivity (5..150, default 30), `p2`: Paper Sketch (0..1, default 0) |
| `emboss` | 3D Emboss | `p1`: Relief Depth (1..10, default 2), `p2`: Light Angle (0..3) (0..3, default 0) |
| `engraving` | Gravura | `p1`: Espaçamento (2..24px, default 6), `p2`: Mistura (0..100%, default 100) |
| `exposure` | Exposição | `p1`: Exposição (-300..300EV × 100, default 50) |
| `fade` | Desbotar | `p1`: Intensidade (0..100%, default 35) |
| `film_grain` | Grão de película | `p1`: Intensidade (0..100%, default 24), `p2`: Tamanho do grão (1..6px, default 1) |
| `fisheye` | Fisheye Lens | `p1`: Lens Power (-50..50) (-50..50, default 25), `p2`: Zoom % (50..200, default 100) |
| `fog` | Névoa atmosférica | `p1`: Densidade (0..100%, default 45), `p2`: Atmosfera: 0=fria, 1=quente (0..1, default 0) |
| `frosted_glass` | Frosted Glass | `p1`: Refraction Jitter (2..25px, default 8), `p2`: Dispersion Softness (1..5, default 2) |
| `gamma` | Gama | `p1`: Gama (20..300%, default 130) |
| `glitch` | VHS Glitch | `p1`: Jitter Intensity (5..50, default 20), `p2`: Chroma Split (1..30px, default 10) |
| `grayscale` | Grayscale | `p1`: Intensity (0..100%, default 100), `p2`: Mode (0=Luma,1=Avg,2=Light) (0..2, default 0) |
| `halation` | Halation de filme | `p1`: Raio (1..48px, default 12), `p2`: Intensidade (0..200%, default 100) |
| `halftone_dot` | Halftone Screen Dots | `p1`: Dot Cell Size (3..24px, default 6), `p2`: Invert (0=Dark, 1=Light) (0..1, default 0) |
| `high_pass` | Passa-altas | `p1`: Raio (1..16px, default 4), `p2`: Ganho (0..300%, default 100) |
| `highlights` | Altas luzes | `p1`: Ajuste (-100..100%, default -30) |
| `impasto_lighting` | Luz sobre impasto | `p1`: Relevo (0..200%, default 100), `p2`: Direção da luz (0..359°, default 315) |
| `ink_bleed` | Tinta que sangra | `p1`: Raio (1..12px, default 4), `p2`: Mistura (0..100%, default 65) |
| `invert` | Invert | `p1`: Intensity (0..100%, default 100), `p2`: Channel (0=All,1=R,2=G,3=B) (0..3, default 0) |
| `iridescence` | Filme iridescente | `p1`: Mistura (0..100%, default 60), `p2`: Deslocamento de cor (0..359°, default 30) |
| `kaleidoscope` | Kaleidoscope Lens | `p1`: Sectors (3..12) (3..12, default 6), `p2`: Angle Offset ° (0..180, default 0) |
| `kuwahara` | Oil Painting (Kuwahara) | `p1`: Brush Size (2..8px, default 3), `p2`: Variance Bias (0..10, default 0) |
| `lens_flare` | Flare com fantasmas | `p1`: Intensidade (0..150%, default 70), `p2`: Raio dos fantasmas (1..30%, default 10) |
| `lenticular` | Lente lenticular | `p1`: Largura das tiras (2..40px, default 8), `p2`: Deslocamento (0..100px, default 18) |
| `light_leak` | Vazamento de luz | `p1`: Intensidade (0..100%, default 65), `p2`: Borda: 0=esq, 1=dir, 2=cima, 3=baixo (0..3, default 0) |
| `lith_print` | Revelação lith | `p1`: Grão nas sombras (0..100%, default 35), `p2`: Calor (0..100%, default 55) |
| `marble` | Veios de mármore | `p1`: Mistura (0..100%, default 75), `p2`: Escala dos veios (8..140px, default 50) |
| `maximum` | Máximo (clarear) | `p1`: Raio (1..5px, default 2) |
| `median` | Mediana | `p1`: Raio (1..2px, default 1) |
| `minimum` | Mínimo (escurecer) | `p1`: Raio (1..5px, default 2) |
| `mirror` | Espelho simétrico | `p1`: Eixo: 0=X, 1=Y, 2=XY (0..2, default 0), `p2`: Origem: 0=início, 1=fim (0..1, default 0) |
| `moire` | Interferência moiré | `p1`: Período das grades (2..40px, default 8), `p2`: Ângulo entre grades (1..89°, default 8) |
| `motion_blur` | Desfoque de movimento | `p1`: Distância (0..100px, default 20), `p2`: Ângulo (0..359°, default 0) |
| `night_vision` | Visão noturna | `p1`: Ganho (50..500%, default 220), `p2`: Ruído (0..100%, default 25) |
| `noise` | Noise | `p1`: Amount (1..100, default 25), `p2`: Monochrome (0..1, default 0) |
| `oil_paint` | Pintura a óleo | `p1`: Raio (1..4px, default 3), `p2`: Faixas tonais (2..8, default 6) |
| `oxidized_copper` | Cobre oxidado | `p1`: Pátina (0..100%, default 65), `p2`: Escala das manchas (8..160px, default 45) |
| `pencil` | Desenho a lápis | `p1`: Raio (1..16px, default 4), `p2`: Traço (25..300%, default 140) |
| `photocopy` | Fotocópia de toner | `p1`: Limiar (20..240, default 145), `p2`: Falhas de toner (0..100%, default 35) |
| `pigment_granulation` | Granulação de pigmento | `p1`: Intensidade (0..150%, default 85), `p2`: Escala (2..40px, default 8) |
| `pinch` | Pinçar / inflar | `p1`: Força (-100..100%, default 60), `p2`: Área (10..100%, default 90) |
| `pixel_sort` | Pixel sorting | `p1`: Comprimento dos trechos (4..128px, default 48), `p2`: Limiar de luminosidade (0..250, default 80) |
| `pixelate` | Pixelate | `p1`: Block Size (2..64px, default 8) |
| `posterize` | Posterizar | `p1`: Níveis por canal (2..32, default 5) |
| `prism` | Refração prismática | `p1`: Dispersão (0..60px, default 12), `p2`: Direção (0..359°, default 30) |
| `radial_blur` | Desfoque de rotação | `p1`: Ângulo (0..45°, default 12), `p2`: Mistura (0..100%, default 100) |
| `rain_glass` | Vidro com gotas | `p1`: Distância entre gotas (12..120px, default 42), `p2`: Refração (0..100%, default 40) |
| `ripple` | Water Ripple Lens | `p1`: Wave Frequency (5..60, default 20), `p2`: Amplitude (1..30px, default 8) |
| `risograph` | Risografia de duas tintas | `p1`: Retícula (2..18px, default 6), `p2`: Desregistro (0..16px, default 3) |
| `rust` | Ferrugem | `p1`: Cobertura (0..100%, default 65), `p2`: Escala da corrosão (8..160px, default 50) |
| `saturation` | Saturação | `p1`: Saturação (-100..100%, default 30) |
| `scanline` | CRT Scanlines | `p1`: Scanline Darkness % (10..80, default 40), `p2`: RGB Phosphor Mask (0..1, default 1) |
| `sepia` | Sepia | `p1`: Intensity (0..100%, default 100) |
| `shadows` | Sombras | `p1`: Ajuste (-100..100%, default 40) |
| `sharpen` | Sharpen (Unsharp Mask) | `p1`: Amount % (10..200, default 80), `p2`: Threshold (0..50, default 5) |
| `slit_scan` | Slit-scan em faixas | `p1`: Deslocamento (0..140px, default 40), `p2`: Altura das faixas (1..32px, default 4) |
| `solarize` | Solarize (Sabattier) | `p1`: Inflection Level (30..220, default 128), `p2`: Mode (0=RGB, 1=Luma) (0..1, default 0) |
| `split_tone` | Tonalização dividida | `p1`: Matiz das sombras (0..359°, default 220), `p2`: Matiz das luzes (0..359°, default 40) |
| `stained_glass` | Vitral de vidro | `p1`: Tamanho das peças (8..100px, default 30), `p2`: Largura do chumbo (1..8px, default 2) |
| `swirl` | Swirl Vortex | `p1`: Twist Angle ° (-360..360, default 90), `p2`: Radius % (10..100, default 80) |
| `temperature` | Temperatura | `p1`: Calor (-100..100%, default 25) |
| `thermal` | Thermal Vision | `p1`: Contrast Boost (50..200, default 100), `p2`: Palette (0=Ironbow, 1=Neon) (0..1, default 0) |
| `threshold` | Threshold | `p1`: Cutoff Level (1..255, default 128), `p2`: Invert (0..1, default 0) |
| `tilt_shift` | Miniatura (tilt-shift) | `p1`: Raio (1..24px, default 10), `p2`: Faixa em foco (0..90%, default 25) |
| `tint` | Matiz verde/magenta | `p1`: Magenta (-100..100%, default 20) |
| `underwater` | Submerso | `p1`: Profundidade (0..100%, default 70), `p2`: Luz cáustica (0..100%, default 45) |
| `unsharp_mask` | Máscara de nitidez | `p1`: Raio (1..16px, default 3), `p2`: Intensidade (0..300%, default 120) |
| `vibrance` | Vibração | `p1`: Vibração (-100..100%, default 40) |
| `vignette` | Vignette Lens | `p1`: Inner Radius % (10..90, default 50), `p2`: Darkness % (10..100, default 70) |
| `water_foam` | Water & Shore Foam | `p1`: Foam Reach (2..60px, default 18), `p2`: Wave & Sparkle (1..30px, default 12) |
| `watercolor_paper` | Papel aquarela | `p1`: Textura (0..100%, default 55), `p2`: Escala das fibras (2..30px, default 8) |
| `wave` | Ondas XY | `p1`: Amplitude (0..80px, default 12), `p2`: Comprimento (8..300px, default 80) |
| `weave` | Trama de tecido | `p1`: Tamanho (2..32px, default 6), `p2`: Relevo (0..80, default 25) |
| `white_point` | Ponto branco | `p1`: Ponto branco (55..255, default 225) |
| `zoom_blur` | Desfoque de zoom | `p1`: Distância (0..80%, default 20), `p2`: Mistura (0..100%, default 100) |

---

## Examples

### 1. Basic illustration + PNG/JPEG export

```js
esenho.canvas.create(512, 512, "#FF181825");

const star = esenho.strokes.star(256, 256, 160, 70, 5, {
  name: "Star",
  mode: "BRUSH_FILL",
  fill: { pattern: "CROSSHATCH", spacing: 10, angleDeg: 35 },
});
esenho.brush.select("graphite_pencil");
esenho.brush.setColor("#FFF9E2AF");
// Stroke creation and edits update the recorded operation automatically.

esenho.filters.apply("bloom", 40, 20);
esenho.io.exportImage("/tmp/star.png", "PNG");
esenho.io.exportImage("/tmp/star.jpg", "JPEG", 92);
esenho.output({ layers: esenho.layers.list().length, exported: true });
```

### 2. Custom procedural JS brush

```js
const jb = esenho.jsBrush.save({
  id: "script_dots",
  title: "Script Dots",
  spacing: 0.15,
  code: `({
    renderDab(s, x, y, r, p, a, sp, color) {
      s.fillCircle(x, y, Math.max(1, r * p), color, 0.8);
    }
  })`,
});
const prev = esenho.jsBrush.preview(jb.id);
if (!prev.ok) throw new Error(prev.error);

esenho.jsBrush.select(jb.id);
esenho.brush.setColor("#FFFF5500");
esenho.brush.setSize(18);
esenho.brush.stroke([[40, 40, 0.8], [180, 90, 1.0]]);
```

### 3. Granular guide node editing

```js
const g = esenho.strokes.rectangle(200, 200, 120, 80, { name: "Shape" });
esenho.strokes.nodeUpdate(g.id, 0, {
  x: g.nodes[0].x - 20,
  type: "SMOOTH",
  outX: g.nodes[0].x + 20,
  outY: g.nodes[0].y - 30,
});
esenho.strokes.nodeInsert(g.id, 2, { x: 260, y: 200, type: "LINEAR" });
esenho.strokes.move(g.id, 10, 5);
```

### 4. Direct pixel gradient

```js
esenho.canvas.create(64, 64, "#00000000");
const layer = esenho.layers.active().id;
const pixels = [];
for (let y = 0; y < 64; y++) {
  for (let x = 0; x < 64; x++) {
    pixels.push((0xff << 24) | ((x * 4) << 16) | (0x40 << 8) | (y * 4));
  }
}
esenho.pixels.writeRect(0, 0, 64, 64, pixels, { layerId: layer, blend: false });
esenho.io.saveLayerPng("/tmp/gradient.png", layer);
```

### 5. Single-crossing batch call

```js
const res = esenho.batch([
  ["canvas.info", {}],
  { cmd: "brush.list", args: {} },
  { cmd: "filters.list", args: {} },
]);
esenho.output({
  canvas: res[0],
  brushes: res[1].length,
  filters: res[2].length,
});
```

## Currently out of scope

- Animation timeline / cels.
- SVG, GIF, or WebM export (the app currently supports `PNG`, `JPEG`, and `WEBP`).
- Built-in script editor UI inside the app.
- Arbitrary text file I/O.
- `createBrushTip` / `createGrainTexture` and `copy/pasteStrokeAppearance` script commands.
