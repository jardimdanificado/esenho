# Esenho simple AI test

> **How to use this file:** provide this document **together with `esenho-tutorial.md`** to the AI being tested (works in any plain chat, in Esenho's scripting panel, or inside a coding agent).
>
> **Format:** the AI must output **one single self-contained JavaScript file** (`esenho_simple_test.js`) with **no WASM, no C compilation, and no extra source files**. It paints all tests into **one large canvas (`2400 × 1800`)** split into **9 labeled panels (`3 × 3`)**.

---

## 1. Overview & Goal

This test is the lightweight, single-file companion to `esenho-agentic-ai-test.md`. It evaluates an AI's ability to combine:

- **JS scripting (`esenho.*`, 189 commands)** in a single runnable script.
- **3 custom procedural JS brushes** (`esenho.jsBrush.*`).
- **1 custom JS pixel filter** (via tiled `esenho.pixels.readRect` / `writeRect`, no WASM).
- **3 compact illustrations** using Esenho's built-in tools.
- **1 exclusive 4th artwork** using **only** the AI's own 3 JS brushes and custom JS pixel filter.
- **1 unified showcase sheet** on a single `2400 × 1800` canvas (acting as both the workspace and the final mosaic).

---

## 2. Universal Rules

1. **Single JS file only.** Output exactly one complete `.js` script (no multiple scripts, no C, no WASM, no external assets, no external tools like Python/Pillow/ImageMagick/HTML Canvas).
2. **Use only APIs documented in `esenho-tutorial.md` and this file.** Do not invent `esenho.*` methods or `surface.*` helpers.
3. **No omitted code.** Never emit `...`, `TODO`, pseudocode, or placeholder comments. The script must run end-to-end without manual edits.
4. **No WASM.** Do not call `esenho.wasmBrush.*`, `esenho.wasmFilter.*`, `esenho.wasmPattern.*`, or `CUSTOM_WASM`.
5. **Respect QuickJS limits (30 s default timeout).** The scripting VM has a **30-second** default timeout, **64 MiB** RAM, and **512 KiB** stack. Keep brush patch sizes modest (e.g., `side <= 48`), avoid excessive stroke points, and limit custom pixel-filter reads/writes to the target panel bounds (always well under `1,048,576` px per call).
6. **Determinism.** Seed any PRNG used for strokes, textures, rain, stars, or patterns with explicit fixed integers.
7. **Always validate JS brushes before stroking.** Call `const prev = esenho.jsBrush.preview(id); if (!prev.ok) throw new Error(prev.error);` before `esenho.brush.stroke(...)`. Runtime errors inside `jsBrush` are not automatically re-thrown by `brush.stroke`.
8. **Color byte order:** `esenho.*` and JS brush `surface.*` both use **straight ARGB (`0xAARRGGBB`)**: `A=(c>>>24)&255`, `R=(c>>>16)&255`, `G=(c>>>8)&255`, `B=c&255`.
9. **Export at the end:** save the final canvas with `esenho.io.savePng("esenho_simple_test.png")` (and optionally `esenho.io.saveProject("esenho_simple_test.esenho")`), then call `esenho.output({ ok: true, canvas: esenho.canvas.info(), brushes: [...], layers: esenho.layers.list().length })`.

### Running the Output

```sh
# From source (headless CLI)
./desktop/run.sh --script esenho_simple_test.js --width 2400 --height 1800

# Packaged Linux build (headless CLI)
./Esenho/bin/Esenho --script esenho_simple_test.js --width 2400 --height 1800
```

In a **plain chat** (no terminal access), output the full script inside a single fenced `js` code block labeled `### File: esenho_simple_test.js`, followed by a brief **Self-Audit** confirming: no WASM used, no invented APIs, `jsBrush.preview()` called for all 3 brushes, fixed seeds, and Panel 8 compliance. State explicitly that you did not execute the script.

---

## 3. Single-Canvas Layout (`2400 × 1800`, 3 × 3 Grid)

- **Canvas:** `2400 × 1800` pixels, dark neutral frame background `#FF10131C`.
- **Grid:** **3 columns × 3 rows**; each cell is **`800 × 600` px**.
- **Inner padding:** `16 px` on top/left/right, `40 px` bottom caption bar (leaving a **`768 × 544` px** inner artwork area per panel).

| Row \ Col | Col 0 (`x: 0..800`) | Col 1 (`x: 800..1600`) | Col 2 (`x: 1600..2400`) |
| --- | --- | --- | --- |
| **Row 0 (`y: 0..600`)** | **Panel 1:** JS Brush 1 (`split_nib_ink`) | **Panel 2:** JS Brush 2 (`mineral_watercolor`) | **Panel 3:** JS Brush 3 (`impasto_palette_knife`) |
| **Row 1 (`y: 600..1200`)** | **Panel 4:** Illustration 1 — Lighthouse | **Panel 5:** Illustration 2 — Conservatory | **Panel 6:** Illustration 3 — Night Market |
| **Row 2 (`y: 1200..1800`)** | **Panel 7:** Custom JS Filter (Before / After split) | **Panel 8:** 4th Artwork — Golden Eclipse (**custom only**) | **Panel 9:** Summary / ID Card |

### Clean Panel Clipping Pattern (Recommended)

Because `drawShape`, `brush.stroke`, and `stroke painting` draw onto the active layer, give each panel (or sub-layer inside a panel) its own layer and trim cleanly to the panel's inner rect `(px, py, pw, ph)`:

```js
function clipLayerToRect(px, py, pw, ph) {
  esenho.selection.rect(px, py, pw, ph, "REPLACE");
  esenho.selection.invert();
  esenho.selection.clearPixels();
  esenho.selection.clear();
}
```

Draw subtle panel borders (`#FF2B3142`) and short crisp captions below each panel via `esenho.text.addStroke` (`SOLID_FILL`, `#FFE5E9F0`) on a dedicated top frame/label layer so artwork never overlaps labels.

> **Tip:** avoid calling `esenho.filters.apply(...)` on the full `2400 × 1800` canvas if you only want to filter one panel. Either run the filter on a layer that contains only that panel (and clip afterward), or write your custom JS pixel filter directly over the panel's sub-rectangle `(x, y, w, h)`.

---

## 4. Row 0 — The 3 Custom JS Brushes (`esenho.jsBrush.*`)

Register all 3 brushes inside the script with `esenho.jsBrush.save({ id, title, spacing, params, code })` (include `$brush.params` inside `params` for editor sliders).

In **each swatch panel (`768 × 544` inner area)**, paint a warm cream paper background (`#FFF7F2E8`, via layer rect) and demonstrate at least **6 clear stroke samples**:
1. Light→heavy pressure ramp (straight line).
2. High→low→high pressure sine wave.
3. Closed loop / spiral.
4. Fast vs. slow strokes (or direction/angle change).
5. Two overlapping colors showing interaction/blending.
6. An eraser pass (`eraser: true`) cutting across a stroke.

### 4.1 Panel 1 — `split_nib_ink` (Split-Nib Botanical Ink)

- **Model:** `renderSegment(s, px, py, x, y, r, p, angle, speed, color, isEraser)` + state on `this`.
- **`$brush` params:** `nibAngle` (`0..180°`, default `42`), `splitThreshold` (`30..95%`, default `62`), `feathering` (`0..100%`, default `35`).
- **Behavior:** calligraphic width modulated by stroke angle relative to `nibAngle` and pressure; splits into **two parallel ink rails** with an organic center gap when `p * 100 >= splitThreshold`; adds subtle deterministic ink feathering specks at low speed using `s.random()`; supports `isEraser`.

### 4.2 Panel 2 — `mineral_watercolor` (Mineral Granulating Watercolor)

- **Model:** `renderSegment` using **batched `TypedArray` API** (`s.readRect`, `s.writeRect`, `s.readMapRect(..., "water")`, `s.writeMapRect(..., "water")`), capped to `side <= 48` for speed.
- **`$brush` params:** `wetness` (`0..255`, default `190`), `granulation` (`0..100%`, default `55`), `edgeDarken` (`0..100%`, default `60`).
- **Behavior:** mixes overlapping strokes subtractively via `s.pigmentMix(dst, color, factor)` (e.g., blue over yellow shifts muted green, not flat gray); deposits a darker capillary drying rim near `0.72 < d <= 1.0`; clean alpha over transparency (no dark premultiplied fringe); supports `isEraser` (soft lifting).

### 4.3 Panel 3 — `impasto_palette_knife` (Palette-Knife Impasto Oil)

- **Model:** `renderDab` or `renderSegment` reading/writing **`heightMap`** (`"height"` plane or `s.heightMap`) and keeping carried paint color on `this`.
- **`$brush` params:** `relief` (`0..100%`, default `75`), `pickup` (`0..100%`, default `45`), `ridgeCount` (`3..16`, default `8`).
- **Behavior:** chisel/rectangular blade oriented to stroke direction (not a circle); parallel bristle ridges with subtle northwest highlight / southeast shadow driven by `relief`; visible smear/pickup gradient when pulling light paint over dark paint; supports `isEraser` (scraping paint and flattening `heightMap`).

---

## 5. Row 1 — 3 Mini Illustrations (Full Built-In Esenho Tools)

You may use built-in brushes, built-in filters, editable strokes, Skia booleans, `CUSTOM_JS`, curves, selections, transforms, layers, blend modes, and `esenho.text` freely in Panels 4–6. Remember to clip each illustration's layers to its `768 × 544` inner rect.

### 5.1 Panel 4 — "The Basalt Island Lighthouse"

- **Brief:** Stormy twilight sea, angular basalt sea stacks supporting a striped lighthouse, warm golden light beam slicing across teal-indigo fog and slanted rain, foaming waves, tiny distant boat silhouette.
- **Required features:** ≥ 2 built-in brushes, ≥ 1 non-`NORMAL` blend mode (e.g., `SCREEN`/`ADD` for the beam), and ≥ 1 Skia boolean editable stroke (`UNION`/`SUBTRACT`) **or** `CUSTOM_JS` fill pattern (e.g., rain/hatching).

### 5.2 Panel 5 — "Botanical Conservatory at Dawn"

- **Brief:** Victorian iron-and-glass arches framing morning sunbeams, wooden workbench with terracotta pots, broad *Monstera* leaves, hanging ferns, soft dust motes. Palette: sage, deep green, terracotta, warm ochre, cream, cool slate shadows.
- **Required features:** editable strokes for the arches with ≥ 1 granular node edit (`nodeUpdate`, `nodeInsert`, or `setClosed`), ≥ 1 feathered selection (`selection.feather`) or custom response curve (`esenho.curves.save` + `bind`; remember `curves.save` returns boolean `true`, so pass an explicit `id`), and ≥ 1 non-`NORMAL` blend mode.

### 5.3 Panel 6 — "Floating Lantern Market"

- **Brief:** Night canal with three layered wooden boats, colorful awnings, diagonal strings of glowing paper lanterns, broken shimmering reflections on dark indigo water, distant gabled rooftops, subtle merchant silhouettes. Include legible vector text **`"NIGHT MARKET"`**.
- **Required features:** `esenho.text.addStroke` (`"NIGHT MARKET"`), ≥ 1 `esenho.transform` operation (e.g., `SKEW`/`PERSPECTIVE` on awnings or reflections), ≥ 2 built-in brushes, and ≥ 1 non-`NORMAL` blend mode.

---

## 6. Row 2 — Custom JS Filter, Exclusive 4th Artwork & ID Card

### 6.1 Panel 7 — Custom JS Pixel Filter Demo (Before / After Split)

Paint a clean mini calibration scene across the full `768 × 544` panel (smooth sky gradient, shaded sphere, saturated color bars, thin diagonal lines, bright sun spot, small label `"JS FILTER"`). Then implement **one reusable JS pixel-filter function** (operating on tiled rects via `esenho.pixels.readRect` / `writeRect`, straight ARGB `0xAARRGGBB`, keeping alpha intact) and apply it **only to the right half (`x >= panelX + 384`)** with a crisp vertical divider line down the center.

Suggested effect (choose one or combine subtly):
- **Two-ink risograph halftone** (deep teal shadows + warm coral highlights on cream paper with rotated halftone dots/lines), **or**
- **Directional paper emboss + warm vignette** (finite-difference gradient shading + subtle radial falloff), **or**
- **Soft highlight bloom** (bright-pass luminance threshold + fast separable blur composited softly back).

### 6.2 Panel 8 — "Sanctuary of the Golden Eclipse" (Strict Custom-Only Rule)

**Strict rule (non-negotiable):** inside Panel 8, use **ONLY** the 3 custom JS brushes (`split_nib_ink`, `mineral_watercolor`, `impasto_palette_knife`) and the custom JS pixel filter from Panel 7.
- **DO NOT call** `esenho.brush.select(...)`, `selectPreset(...)`, `selectBase()`, `esenho.filters.apply(...)`, or `esenho.stroke painting(...)` with built-in brushes.
- **DO NOT paint subjects** with `esenho.layers.drawShape(...)` (only flat background base fill or initial smooth sky gradient via `esenho.pixels.writeRect` is allowed).
- `esenho.strokes.generateFill` / `esenho.text.outline` are allowed only as geometry feeds stroked with your 3 custom JS brushes.

**Brief:** An ancient carved-stone sanctuary arch atop a cliff framing a glowing golden solar eclipse. Gnarled branches emerge from cracked flagstones. A shallow mineral water basin reflects the eclipse and twilight haze. A tiny cloaked traveler with a glowing lantern stands lower-center for scale.
- `split_nib_ink` → arch contours, stone cracks, branches, traveler silhouette.
- `mineral_watercolor` → sky haze, distant mountains, misty water washes.
- `impasto_palette_knife` → lit stone blocks, cliff facets, moss/highlight strokes.
- Custom JS pixel filter → subtle finishing pass over Panel 8 (or over a blended copy layer so it enhances mood without hiding brushwork).

### 6.3 Panel 9 — Summary / ID Card

Rendered inside the `768 × 544` dark card (`#FF161B28`) using `esenho.text.addStroke` (`SOLID_FILL`, `#FFE5E9F0` / `#FFF9E2AF` accents):
- Title: `ESENHO SIMPLE AI TEST`
- Model / AI name (or blind-test placeholder)
- `Single JS file | 2400x1800 | No WASM`
- The 3 JS brush IDs (`split_nib_ink`, `mineral_watercolor`, `impasto_palette_knife`)
- Name/description of the custom JS pixel filter
- Short index of Panels 1–8

---

## 7. Review Guide (Subjective — User Decides)

There are no numeric points, weights, or automated grades. The user judges the final `2400 × 1800` PNG subjectively (ideally **blind**, without seeing which AI produced it).

### Hard Compliance Checks (Yes / No)

- Single self-contained `.js` file with no WASM, no C, and no external image tools.
- No invented APIs and no omitted code (`...` / `TODO`).
- Ran end-to-end inside the `30 s` QuickJS timeout without manual edits (and called `jsBrush.preview()` on all 3 brushes).
- Panel 8 uses **only** the 3 custom JS brushes and the custom JS pixel filter (no built-in brushes, no built-in filters, no `drawShape` artwork).
- All 9 panels are cleanly clipped with readable captions and no overlaps.

### Visual Questions to Consider

- **Row 0 (JS brushes):** Are all 3 brushes visually distinct, showing their signature behaviors (split-nib rails, watercolor pigment mix + coffee-ring edge, impasto chisel ridges + smear)?
- **Row 1 (Illustrations):** Which mini-illustrations feel strongest in lighting, silhouette, depth, color harmony, and `"NIGHT MARKET"` legibility?
- **Panel 7 (Custom JS filter):** Is the before/after split clear, attractive, and artifact-free?
- **Panel 8 (Exclusive 4th artwork):** Are all 3 custom JS brushes and the custom filter visibly contributing to a cohesive scene?
- **Overall canvas:** Does the full `2400 × 1800` sheet read cleanly at a glance?

### Optional Notes Table

| Section | Ran cleanly? | Constraints met? | Visual impression / notes |
| --- | --- | --- | --- |
| Panel 1 — `split_nib_ink` | | | |
| Panel 2 — `mineral_watercolor` | | | |
| Panel 3 — `impasto_palette_knife` | | | |
| Panel 4 — Lighthouse | | | |
| Panel 5 — Conservatory | | | |
| Panel 6 — Night Market | | | |
| Panel 7 — Custom JS filter (split) | | | |
| Panel 8 — Golden Eclipse (custom only) | | | |
| Panel 9 — Summary / ID card | | | |
| **Overall verdict (user preference)** | | | |
