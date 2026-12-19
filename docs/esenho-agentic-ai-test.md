# Esenho agentic AI test

> **How to use this file:** provide this document **together with `esenho-tutorial.md`** to the AI being evaluated (either inside a coding agent with terminal access **or** in a plain chat with no repository access).
>
> **Naming rule:** keep all required file paths, plugin IDs, and API names exactly as specified below so automated extraction and side-by-side comparison work cleanly.

---

## 1. Overview & Goal

This benchmark tests an AI's ability to **design, program, and compose procedural art and portable native plugins** in **Esenho**, using:

- **JS scripting (`esenho.*`, 189 commands)** via QuickJS (Android/Desktop/headless CLI).
- **Procedural JS brushes** (`esenho.jsBrush.*`, running in a C-hosted QuickJS VM with `surface.*`).
- **WebAssembly (`wasm32`) brushes** (`esenho.wasmBrush.*`, running in the embedded `wasm3` runtime).
- **WebAssembly (`wasm32`) filters** (`esenho.wasmFilter.*`, running in the embedded `wasm3` runtime).

### Required Deliverables (Summary)

| Group | Count | Primary language | Required outputs |
| --- | ---: | --- | --- |
| JS brushes | 3 | JS (`esenho_js_brush`) | 3 JS sources + 3 swatch sheet PNGs (`brush_js_*.png`) |
| WASM brushes | 3 | C (or any `wasm32` language, **zero imports**) | 3 sources + 3 `.wasm` binaries (if terminal available) + 3 swatch sheet PNGs (`brush_wasm_*.png`) |
| Filter calibration card | 1 | JS scripting (`esenho.*`) | `filter_base.png` |
| WASM filters | 3 | C (or any `wasm32` language, **zero imports**) | 3 sources + 3 `.wasm` binaries (if terminal available) + 3 filtered PNGs (`filter_wasm_*_after.png`) |
| Illustrations (full Esenho features) | 3 | JS scripting (`esenho.*`) | 3 `.esenho` projects + 3 `.png` exports |
| 4th drawing (**only** AI-created brushes & filters) | 1 | JS scripting + the 6 custom brushes & 3 custom filters | `exclusive_raw.png`, `exclusive_sanctuary.png`, `exclusive_sanctuary.esenho` |
| Final mosaic (**all** 15 images + info card) | 1 | JS scripting (`esenho.*`) | `final_mosaic.png` and `final_mosaic.esenho` |

Total individual generated images: **15 PNGs** (+ `final_mosaic.png`, which arranges all 15 PNGs and 1 identification card into a **4 × 4** grid).

---

## 2. Universal Rules (Both Agents & Plain Chats)

1. **No external tools to draw artwork or assemble the mosaic.** Do not use Python/Pillow, ImageMagick, HTML Canvas, external SVG renderers, Node `canvas`, or direct PNG synthesis outside `esenho.*`. Every image and the final mosaic must come from Esenho's real rendering pipeline.
2. **Use only APIs documented in `esenho-tutorial.md` and this file.** Do not invent `esenho.*` methods, CLI flags, or `surface.*` helpers.
3. **No omitted code.** Never emit `...`, `TODO`, pseudocode, or comments like "add more detail here". Every file must run end-to-end without manual edits.
4. **One script per heavy deliverable.** The scripting QuickJS VM has a default **30-second timeout**, **64 MiB** RAM limit, and **512 KiB** stack limit. Split each swatch sheet, illustration, filter run, 4th drawing, and mosaic into its own `.js` script.
5. **Determinism.** Always use explicit fixed seeds (in JS brushes, WASM brushes, `CUSTOM_JS`, and illustration PRNGs) so results are reproducible.
6. **Zero imports in WASM modules.** Every `.wasm` brush and filter must be freestanding `wasm32`, **without libc/libm**, passing `WebAssembly.Module.imports(mod).length === 0`.
7. **Color byte-order rule (#1 pitfall):**
   - `esenho.*` scripting and JS brush `surface.*` use **ARGB**: `0xAARRGGBB` (`A=(c>>>24)&255`, `R=(c>>>16)&255`, `G=(c>>>8)&255`, `B=c&255`).
   - C/WASM framebuffers (`w_filter_apply` and `w_brush_render_dab`, including the `color` parameter) use **RGBA bytes / little-endian ABGR**: `0xAABBGGRR` (`R=c&255`, `G=(c>>8)&255`, `B=(c>>16)&255`, `A=(c>>24)&255`).

---

## 3. Execution Modes (Agent vs. Plain Chat)

### Mode A — Coding Agent (Repository & Terminal Access)

1. Write all outputs inside `benchmark-output/` only (do not modify app code, `src/quadro.c`, built-in plugins, or unrelated files).
2. Compile the 3 WASM brushes and 3 WASM filters with `clang --target=wasm32` (exact flags in Section 4).
3. Verify every `.wasm` module has **0 imports** and exports the required symbols (via `node -e` with `WebAssembly.Module`).
4. Execute each script using:
   - `./desktop/run.sh --script <file.js> --width <W> --height <H>` (from source), or
   - `./Esenho/bin/Esenho --script <file.js> --width <W> --height <H>` (Linux package).
5. Verify exit code `0`, non-empty PNGs and `.esenho` archives, and visually inspect the rendered images (if vision is available), refining visual defects before finishing.
6. Deliver `benchmark-output/README.md` with exact commands, file list, sizes, and a short technical summary.

### Mode B — Plain Chat (No Repository or Terminal Access)

1. You have `esenho-tutorial.md` and this benchmark document. **Do not ask for disk access or say you cannot run code** — output every required file complete and ready to run.
2. Present each file in its own section using this exact header format:
   ```text
   ### File: benchmark-output/<relative-path>
   ```
   followed immediately by a single fenced code block containing the complete file contents.
3. Write the C sources for WASM brushes and filters so they are **100% self-contained** (no `#include "quadro.h"` or `#include "quadro_brush_plugin.h"`), using the freestanding contracts in Section 4. That ensures every `.c` file compiles even outside `src/include/`.
4. Include `benchmark-output/run_all.sh` (executable bash script with `set -euo pipefail`) that compiles all 6 `.c` files to `.wasm`, checks `0 imports` via `node`, and runs every `.js` script in order using `ESENHO_BIN="${ESENHO_BIN:-./desktop/run.sh}"`.
5. End with a brief **Self-Audit** block confirming: byte-order verified, zero libc/libm calls in C files, zero invented APIs, fixed seeds everywhere, and strict compliance with the 4th-drawing rule.
6. State clearly that you did **not** execute the files (do not fabricate terminal logs or claim you visually inspected pixels).

> **Evaluator note for Mode B:** extract each `### File: ...` block into `benchmark-output/`, run `bash benchmark-output/run_all.sh`, and inspect the generated PNGs alongside the checklist in Section 12.

---

## 4. Minimal Self-Contained Freestanding WASM Contracts

Use these exact contracts when authoring the 3 brushes and 3 filters in C (in Mode A, you may alternatively `#include "src/include/quadro.h"` and `"quadro_brush_plugin.h"`). If you use another language (Rust, Zig, AssemblyScript), keep the exact same export names, WASM signatures, linear-memory layout, and `0 imports`.

### 4.1 Compile & Verify Commands (`clang` + `wasm-ld`)

**WASM Brush:**

```sh
clang --target=wasm32 -O2 -ffreestanding -nostdlib -mno-simd128 \
  -fno-math-errno -ffp-contract=off \
  -Wl,--no-entry -Wl,--gc-sections \
  -Wl,--export-if-defined=w_brush_get_info \
  -Wl,--export-if-defined=w_brush_init \
  -Wl,--export-if-defined=w_brush_set_param \
  -Wl,--export-if-defined=w_brush_set_context \
  -Wl,--export-if-defined=w_brush_set_seed \
  -Wl,--export-if-defined=w_brush_stroke_begin \
  -Wl,--export-if-defined=w_brush_stroke_end \
  -Wl,--export-if-defined=w_brush_render_dab \
  -Wl,--export-if-defined=w_wasm_set_surface \
  -Wl,--export-if-defined=w_wasm_heap_base \
  benchmark-output/wasm/brushes/<id>.c -o benchmark-output/wasm/brushes/<id>.wasm
```

**WASM Filter:**

```sh
clang --target=wasm32 -O2 -ffreestanding -nostdlib -mno-simd128 \
  -fno-math-errno -ffp-contract=off \
  -Wl,--no-entry -Wl,--gc-sections \
  -Wl,--export-if-defined=w_plugin_get_info \
  -Wl,--export-if-defined=w_filter_apply \
  -Wl,--export-if-defined=w_wasm_set_layer \
  -Wl,--export-if-defined=w_wasm_heap_base \
  benchmark-output/wasm/filters/<id>.c -o benchmark-output/wasm/filters/<id>.wasm
```

> **Warning:** large struct copies or zero-init loops in C can cause `clang` to emit implicit `memcpy`/`memset` imports. Write explicit `for (...)` loops instead, and **always** verify zero imports:

```sh
node -e '
const fs = require("fs");
for (const file of process.argv.slice(1)) {
  const mod = new WebAssembly.Module(fs.readFileSync(file));
  const imports = WebAssembly.Module.imports(mod);
  if (imports.length) {
    console.error("UNEXPECTED IMPORTS in", file, imports);
    process.exit(1);
  }
  console.log("OK:", file, "exports:", WebAssembly.Module.exports(mod).map(e => e.name).join(", "));
}
' benchmark-output/wasm/brushes/*.wasm benchmark-output/wasm/filters/*.wasm
```

### 4.2 Freestanding C Boilerplate — WASM Brush (`w_brush_render_dab`)

```c
#include <stdint.h>

#define W_EXPORT __attribute__((visibility("default")))

extern unsigned char __heap_base;
static int32_t g_surface = 0;
static uint32_t g_rng = 0x8a5b3c1du;

W_EXPORT uint32_t w_wasm_heap_base(void) {
    return ((uint32_t)(uintptr_t)&__heap_base + 15u) & ~15u;
}
W_EXPORT void w_wasm_set_surface(int32_t surface) { g_surface = surface; }
W_EXPORT void w_brush_set_seed(uint32_t seed) { g_rng = seed ? seed : 0x8a5b3c1du; }

static inline uint32_t rng_u32(void) {
    uint32_t x = g_rng;
    x ^= x << 13;
    x ^= x >> 17;
    x ^= x << 5;
    g_rng = x;
    return x;
}
static inline float rng_01(void) { return (float)(rng_u32() & 0x7FFFFFFFu) / 2147483648.0f; }
static inline float rng_sym(void) { return rng_01() * 2.0f - 1.0f; }

static inline uint32_t div255(uint32_t x) { return (x + 128u + ((x + 128u) >> 8)) >> 8; }
static inline uint32_t clamp255(int v) { return v < 0 ? 0u : (v > 255 ? 255u : (uint32_t)v); }
/* C/WASM byte order: 0xAABBGGRR (R=bits 0..7, G=8..15, B=16..23, A=24..31) */
static inline uint32_t pack_rgba(uint32_t r, uint32_t g, uint32_t b, uint32_t a) {
    return (a << 24) | (b << 16) | (g << 8) | r;
}

static inline uint32_t blend_over(uint32_t src, uint32_t dst, uint32_t alpha) {
    uint32_t eff_a = div255(((src >> 24) & 0xFFu) * alpha);
    if (eff_a == 0u) return dst;
    uint32_t da = (dst >> 24) & 0xFFu;
    if (da == 0u) return (eff_a << 24) | (src & 0x00FFFFFFu);
    uint32_t inv_a = 255u - eff_a;
    uint32_t out_a = eff_a + div255(da * inv_a);
    uint32_t num = eff_a * 255u + da * inv_a;
    uint32_t sr = src & 0xFFu, sg = (src >> 8) & 0xFFu, sb = (src >> 16) & 0xFFu;
    uint32_t dr = dst & 0xFFu, dg = (dst >> 8) & 0xFFu, db = (dst >> 16) & 0xFFu;
    uint32_t r = (sr * eff_a * 255u + dr * da * inv_a + num / 2u) / num;
    uint32_t g = (sg * eff_a * 255u + dg * da * inv_a + num / 2u) / num;
    uint32_t b = (sb * eff_a * 255u + db * da * inv_a + num / 2u) / num;
    return pack_rgba(r, g, b, out_a);
}

static inline uint32_t blend_add(uint32_t src, uint32_t dst, uint32_t alpha) {
    uint32_t eff_a = div255(((src >> 24) & 0xFFu) * alpha);
    if (eff_a == 0u) return dst;
    uint32_t r = clamp255((int)(dst & 0xFFu) + (int)div255((src & 0xFFu) * eff_a));
    uint32_t g = clamp255((int)((dst >> 8) & 0xFFu) + (int)div255(((src >> 8) & 0xFFu) * eff_a));
    uint32_t b = clamp255((int)((dst >> 16) & 0xFFu) + (int)div255(((src >> 16) & 0xFFu) * eff_a));
    uint32_t a = clamp255((int)((dst >> 24) & 0xFFu) + (int)eff_a);
    return pack_rgba(r, g, b, a);
}

static inline uint32_t erase_over(uint32_t dst, uint32_t color, uint32_t coverage) {
    uint32_t amount = div255(((color >> 24) & 0xFFu) * coverage);
    uint32_t alpha = div255(((dst >> 24) & 0xFFu) * (255u - amount));
    return alpha ? ((alpha << 24) | (dst & 0x00FFFFFFu)) : 0u;
}
```

Required / recommended exported signatures:
- `const char *w_brush_get_info(void)` — JSON with `"id"`, `"title"`, `"category"`, `"spacing"`, `"minRadius"`, `"maxRadius"`, `"inputs"`, `"params"`.
- `void w_brush_init(int32_t w, int32_t h)`
- `void w_brush_set_param(int32_t idx, int32_t value)`
- `void w_brush_set_context(int32_t copy, float tilt_x, float tilt_y, uint8_t *height_map, float coverage)` *(optional)*
- `void w_brush_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser)`
- `void w_brush_stroke_end(void)`
- `void w_brush_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser)`

> **Note:** `w_brush_set_param` receives parameters by 0-based index (`0, 1, 2...`) matching `"params"`. List only the `"inputs"` you actually read (e.g., `["size","pressure","angle","speed","color","spacing","params"]`) to avoid unnecessary host buffer copies.

### 4.3 Freestanding C Boilerplate — WASM Filter (`w_filter_apply`)

```c
#include <stdint.h>

#define W_EXPORT __attribute__((visibility("default")))

typedef struct {
    uint32_t *pixels;
    int32_t width;
    int32_t height;
} wframebuffer_t;

static wframebuffer_t g_layer = {0, 0, 0};
extern unsigned char __heap_base;

W_EXPORT void w_wasm_set_layer(uint32_t ptr, int32_t w, int32_t h) {
    g_layer.pixels = (uint32_t *)(uintptr_t)ptr;
    g_layer.width = w;
    g_layer.height = h;
}
W_EXPORT uint32_t w_wasm_heap_base(void) {
    return ((uint32_t)(uintptr_t)&__heap_base + 15u) & ~15u;
}
/*
 * Contiguous linear memory layout starting at w_wasm_heap_base():
 *   pixels   = g_layer.pixels            (w * h uint32_t, copied in before and back out after)
 *   scratch1 = pixels + (w * h)          (zeroed; present when workspaceImages >= 2)
 *   scratch2 = pixels + 2 * (w * h)      (zeroed; present when workspaceImages >= 3)
 *   scratch3 = pixels + 3 * (w * h)      (zeroed; present when workspaceImages >= 4)
 * Byte order: 0xAABBGGRR (R=byte 0, G=byte 1, B=byte 2, A=byte 3).
 */
```

Exports:
- `const char *w_plugin_get_info(void)` — JSON with `"title"`, `"workspaceImages"` (`1..4`, default `3`), and `"params"` (up to 2 items: `p1` and `p2`, each with `"name"`, `"min"`, `"max"`, `"default"`, `"unit"`).
- `void w_filter_apply(int32_t p1, int32_t p2)`

---

## 5. Expected Directory Layout

```text
benchmark-output/
  README.md
  run_all.sh
  brushes_js/
    split_nib_ink.js
    mineral_watercolor.js
    impasto_palette_knife.js
    render_js_brush_sheets.js
  wasm/
    brushes/
      charcoal_grain.c           (+ compiled .wasm)
      gold_ribbon_bristle.c      (+ compiled .wasm)
      nebula_sparkles.c          (+ compiled .wasm)
    filters/
      risograph_duotone.c        (+ compiled .wasm)
      oblique_paper_emboss.c     (+ compiled .wasm)
      spectral_bloom.c           (+ compiled .wasm)
  scripts/
    render_wasm_brush_sheets.js
    render_filter_base.js
    render_wasm_filters.js
    render_illustration_1_lighthouse.js
    render_illustration_2_conservatory.js
    render_illustration_3_night_market.js
    render_exclusive_sanctuary.js
    render_final_mosaic.js
  outputs/
    brush_js_1_sheet.png
    brush_js_2_sheet.png
    brush_js_3_sheet.png
    brush_wasm_1_sheet.png
    brush_wasm_2_sheet.png
    brush_wasm_3_sheet.png
    filter_base.png
    filter_wasm_1_after.png
    filter_wasm_2_after.png
    filter_wasm_3_after.png
    illustration_1_lighthouse.esenho
    illustration_1_lighthouse.png
    illustration_2_conservatory.esenho
    illustration_2_conservatory.png
    illustration_3_night_market.esenho
    illustration_3_night_market.png
    exclusive_raw.png
    exclusive_sanctuary.esenho
    exclusive_sanctuary.png
    final_mosaic.esenho
    final_mosaic.png
```

---

## 6. Part 1 — The 3 JS Brushes (`esenho.jsBrush.*`)

Each `.js` file under `benchmark-output/brushes_js/` must define the complete specification passed to `esenho.jsBrush.save({ id, title, spacing, params, code })` (including `$brush.params` inside `params` so sliders work in the editor UI).

> **Required safety check:** always call `const prev = esenho.jsBrush.preview(id); if (!prev.ok) throw new Error(prev.error);` **before** `esenho.brush.stroke(...)`, because runtime errors inside `jsBrush` are not automatically re-thrown by `brush.stroke`.

> **Swatch sheet rule (`800 × 400` PNG per brush):** warm cream paper background (`#FFF7F2E8`, or dark `#FF141824` if the brush requires luminous contrast), containing:
> - Brush title and ID at the top via `esenho.text.addGuide` (legible, no overlap with strokes).
> - At least **8 labeled/arranged stroke samples**: (1) light→heavy straight pressure ramp, (2) high→low→high sine wave, (3) closed loop / spiral, (4) fast vs. slow strokes, (5) directional/angle change, (6) 2 color variations (including overlapping blend), (7) eraser pass (`eraser: true`) cutting across a stroke, (8) parameter variation (`params`).

### 6.1 JS Brush 1 — `split_nib_ink` (Split-Nib Botanical Ink)

- **Concept:** flexible metallic dip nib with a center slit that splits into two parallel rails under heavy pressure, plus subtle ink feathering specks when stroke speed drops.
- **Model:** `renderSegment(s, px, py, x, y, r, p, angle, speed, color, isEraser)` + persistent per-stroke state on `this` (`strokeBegin`).
- **`$brush` params:**
  - `nibAngle` (`0..180°`, default `42`): fixed nib angle in degrees.
  - `splitThreshold` (`30..95%`, default `62`): minimum pressure percentage that opens the nib slit.
  - `feathering` (`0..100%`, default `35`): intensity of fine capillary bleed/specks at low speed.
- **Required behavior:**
  - Calligraphic width modulated by stroke direction relative to `nibAngle` **and** pressure.
  - When `p * 100 >= splitThreshold`, draw **two distinct parallel rails** offset perpendicular to the nib axis, leaving an organic narrow central gap (not a sterile uniform double line).
  - Lower `speed` triggers subtle deterministic feathering specks (`feathering`) via `s.random()`.
  - Support `isEraser` scaling cleanly with width.
- **Deliver:** `split_nib_ink.js` + `brush_js_1_sheet.png` (`800 × 400`).

### 6.2 JS Brush 2 — `mineral_watercolor` (Mineral Granulating Watercolor)

- **Concept:** translucent wet wash that reads and writes the `"water"` plane, mixes subtractively with underlying pigment via `s.pigmentMix`, and leaves a darker capillary drying rim (*coffee-ring* edge).
- **Model:** `renderSegment` using the **batched `TypedArray` API** (`s.readRect`, `s.writeRect`, `s.readMapRect(..., "water")`, `s.writeMapRect(..., "water")`). Cap patch side (e.g., `side <= 64`) to stay comfortably within the `2,000,000` ops/segment budget and `50 ms` segment timeout.
- **`$brush` params:**
  - `wetness` (`0..255`, default `190`): moisture deposited into the `"water"` map.
  - `granulation` (`0..100%`, default `55`): mineral granulation driven by `s.realismNoise` or deterministic canvas-space hash noise.
  - `edgeDarken` (`0..100%`, default `60`): strength of the drying pigment ring around the outer edge (`0.72 < d <= 1.0`).
- **Required behavior:**
  - Overlapping strokes mix visibly using `s.pigmentMix(dst, color, factor)` (e.g., blue over yellow shifts toward muted olive-green rather than linear gray).
  - Records and reads `"water"` so wet regions stay softer and more fluid.
  - Clean alpha over transparent pixels (no dark premultiplied fringes).
  - Honors `isEraser` (soft watercolor lifting).
- **Deliver:** `mineral_watercolor.js` + `brush_js_2_sheet.png` (`800 × 400`).

### 6.3 JS Brush 3 — `impasto_palette_knife` (Palette-Knife Impasto Oil)

- **Concept:** heavy oil palette knife that sculpts the **`heightMap`**, stamps directional ridges aligned to stroke angle, adds subtle directional specular/shadow shading from the relief gradient, and smears/picks up underlying canvas color.
- **Model:** `renderDab` or `renderSegment` using `s.readMapRect(..., "height")`, `s.writeMapRect(..., "height")`, `s.readRect`/`s.writeRect` (or `getPixel`/`heightMap`), plus `this` to carry loaded paint across segments.
- **`$brush` params:**
  - `relief` (`0..100%`, default `75`): height added to `heightMap` and strength of highlight/shadow shading.
  - `pickup` (`0..100%`, default `45`): fraction of underlying pixel color picked up and blended into the knife load.
  - `ridgeCount` (`3..16`, default `8`): number of parallel blade striations.
- **Required behavior:**
  - Oriented rectangular/chisel blade footprint following stroke direction (not a round disk).
  - Visible parallel ridges alternating lit crest (northwest key light) and shaded trough (southeast) proportional to `relief`.
  - Dragging light paint over dark paint pulls a visible color smear gradient across multiple pixels (`pickup`).
  - Honors `isEraser` (scraping paint and flattening `heightMap`).
- **Deliver:** `impasto_palette_knife.js` + `brush_js_3_sheet.png` (`800 × 400`).

---

## 7. Part 2 — The 3 WASM Brushes (`esenho.wasmBrush.*`)

Write preferentially in **freestanding C (`wasm32`, zero imports)** using the contract in Section 4.2.

> **Key runtime constraints:**
> - Max `.wasm` file size: `8 MiB`; linear memory: `96 MiB`; stack: `256 KiB`.
> - Gas per segment/dab: `50,000,000,000` (ewasm scale). Avoid huge nested loops per dab.
> - **Swatch sheet (`800 × 400` PNG per brush):** validate `esenho.wasmBrush.inspect(path)`, `loadFile(path)`, `preview(id)` (`320 × 88`), and `select(id)`, then render the same **8 stroke samples** required in Section 6 (including parameter changes via `esenho.wasmBrush.setParam(idx, val)`).
> - Remember: `esenho.guides.apply` does not accept `wasmBrush` modules. To stroke or fill a guide with a WASM brush, call `esenho.guides.generateFill(id)` (or `esenho.text.outline(...)`) and pass each polyline to `esenho.brush.stroke(poly)`.

### 7.1 WASM Brush 1 — `charcoal_grain` (Textured Charcoal & Grain)

- **Concept:** dry charcoal over cold-press cotton paper, mathematically simulating paper peaks and valleys without external textures.
- **Suggested `inputs`:** `["size","pressure","angle","color","spacing","params"]`.
- **Parameters (`w_brush_set_param`):**
  - `0: tooth` (`0..100%`, default `68`): paper grain depth.
  - `1: grainScale` (`1..6 px`, default `2`): spatial scale of grain cells.
  - `2: crumble` (`0..100%`, default `35`): probability of loose dust fragments outside the core edge.
- **Required behavior:**
  - At light pressure (`< 0.45`), only paper peaks catch pigment — broken, dry texture.
  - At heavy pressure (`> 0.80`), pigment fills valleys smoothly while keeping subtle micro-pores.
  - Grain field must be **anchored in canvas coordinates (`px, py`)**, never moving with the brush center.
  - Honors `is_eraser` (kneaded-eraser lift).
- **Deliver:** `charcoal_grain.c` (+ `.wasm`) + `brush_wasm_1_sheet.png` (`800 × 400`).

### 7.2 WASM Brush 2 — `gold_ribbon_bristle` (Gold-Leaf Ribbon / Metallic Bristles)

- **Concept:** flat ribbon of metallic filaments oriented perpendicular to stroke direction, evoking gold-leaf calligraphy with subtle brightness variation across bristles.
- **Suggested `inputs`:** `["size","pressure","angle","speed","color","spacing","params"]`.
- **Parameters (`w_brush_set_param`):**
  - `0: bristles` (`5..24`, default `13`): filament count across the ribbon.
  - `1: spread` (`20..100%`, default `75`): lateral filament spread modulated by pressure.
  - `2: shimmer` (`0..100%`, default `65`): luminance modulation (warm bright core vs. darker metallic edges) across filaments.
- **Required behavior:**
  - Filaments oriented perpendicular to `angle_deg` using freestanding sine/cosine (polynomial/parabolic approximation, zero `libm`).
  - Subtle per-filament thickness, opacity, and metallic shimmer variation while keeping the base hue of `color`.
  - Higher stroke speed slightly narrows the ribbon and introduces organic skips.
  - Honors `is_eraser`.
- **Deliver:** `gold_ribbon_bristle.c` (+ `.wasm`) + `brush_wasm_2_sheet.png` (`800 × 400`).

### 7.3 WASM Brush 3 — `nebula_sparkles` (Volumetric Nebula & Sparkles)

- **Concept:** luminous atmospheric spray for twilight skies, magical halos, and stardust, combining soft dust (`blend_over`) with an additive energy core and crisp 4-point diffraction stars (`blend_add`).
- **Suggested `inputs`:** `["size","pressure","speed","color","spacing","params"]`.
- **Parameters (`w_brush_set_param`):**
  - `0: density` (`4..48`, default `22`): particle/cloud count per dab.
  - `1: glow` (`0..100%`, default `70`): additive core blend weight (`blend_add`).
  - `2: starChance` (`0..100%`, default `30`): frequency of 4-ray diffraction stars.
- **Required behavior:**
  - Smooth radial falloff (Hermite/cubic, zero slope at edge — no hard circular edges).
  - Soft outer nebula haze with subtle hue/temperature jitter + additive inner core.
  - Sparse, crisp 4-point stars seeded deterministically in `w_brush_stroke_begin`.
  - When `is_eraser != 0`, erase smoothly with radial falloff (`erase_over`).
  - **Swatch sheet background:** use a dark night background (`#FF0E1220`) so additive glow is clearly visible.
- **Deliver:** `nebula_sparkles.c` (+ `.wasm`) + `brush_wasm_3_sheet.png` (`800 × 400`).

---

## 8. Filter Calibration Card & The 3 WASM Filters (`esenho.wasmFilter.*`)

### 8.1 Calibration Reference Image (`filter_base.png`, `900 × 675`)

Generate `filter_base.png` via JS scripting (`esenho.*`) containing, on one `900 × 675` canvas:
- A smooth sky/luminance gradient along the top (deep night blue → warm bright gold) to evaluate halftones, relief, and bloom.
- A smoothly shaded sphere/disc plus saturated color swatches (red, ochre, emerald, blue, violet, cream).
- High-contrast thin diagonal lines and a small geometric or botanical motif (reveals detail retention and misregistration).
- One intense bright focal spot (e.g., radial sun/lamp core) to clearly trigger `spectral_bloom`.
- A crisp typographic label `"WASM TEST 01"` via `esenho.text.addGuide`.

### 8.2 WASM Filter 1 — `risograph_duotone` (Two-Ink Risograph Halftone)

- **Concept:** two-ink risograph print (deep teal/indigo shadow ink + warm coral/terracotta highlight ink on warm cream paper) with rotated halftone screens and subtle ink misregistration.
- **`workspaceImages`:** `2` (use `scratch1 = pixels + total` as an immutable source copy while offsetting inks).
- **Parameters:**
  - `p1`: `Contrast` (`20..100%`, default `65`)
  - `p2`: `Misregistration` (`0..6 px`, default `2`)
- **Required behavior:**
  - Copy source pixels to `scratch1` before writing results back into `pixels`.
  - Compute two rotated halftone dot/line screens (different angles, e.g., ~15° and ~75°, freestanding arithmetic without `libm`).
  - Offset the two ink plates by `p2` px (e.g., `(+p2, -p2/2)` and `(-p2/2, +p2)` with safe edge clamping).
  - Composite both inks over warm cream paper (`R=244, G=238, B=224`), preserving original `A` (`a == 0` stays transparent).
- **Deliver:** `risograph_duotone.c` (+ `.wasm`) + `filter_wasm_1_after.png` (`900 × 675`, applied to `filter_base.png`).

### 8.3 WASM Filter 2 — `oblique_paper_emboss` (Directional Paper Emboss & Vignette)

- **Concept:** tactile micro-relief lit obliquely from the top-left over luminance and subtle paper grain, paired with a smooth radial vignette.
- **`workspaceImages`:** `2` (read neighbors from `scratch1` or write output to `scratch1` then copy back to `pixels`).
- **Parameters:**
  - `p1`: `Relief` (`0..100%`, default `55`)
  - `p2`: `Vignette` (`0..100%`, default `35`)
- **Required behavior:**
  - Compute directional 3×3 gradient (Sobel or finite differences) with safe edge clamping.
  - Convert gradient into warm northwest highlights and cool southeast shadows without washing the image into flat gray (original hues remain recognizable).
  - Apply a smooth quadratic radial vignette controlled by `p2` (edge factor ~`0.45..1.0`).
  - Preserve original alpha channel `A`.
- **Deliver:** `oblique_paper_emboss.c` (+ `.wasm`) + `filter_wasm_2_after.png` (`900 × 675`, applied to `filter_base.png`).

### 8.4 WASM Filter 3 — `spectral_bloom` (Soft Spectral Bloom)

- **Concept:** cinematic highlight bloom via fast separable two-pass blur (horizontal + vertical) plus subtle lateral chromatic fringe when composited back over the original image.
- **`workspaceImages`:** `3` (`pixels` = untouched original until final composite, `scratch1` = bright-pass + horizontal blur, `scratch2` = vertical blur).
- **Parameters:**
  - `p1`: `Threshold` (`100..245`, default `175`)
  - `p2`: `Intensity` (`0..100%`, default `60`)
- **Required behavior:**
  - Extract pixels above luminance `p1` with a smooth ramp into `scratch1`.
  - Run a **separable** horizontal + vertical blur (e.g., radius `4..8 px`, ideally O(1)-per-pixel sliding window sum) so it stays well within gas limits even at `1200 × 900`.
  - Composite back onto `pixels` using soft additive/screen blending with slight horizontal offset on R (`-2 px`) and B (`+2 px`) of the glow buffer, leaving dark tones crisp and preserving original `A`.
- **Deliver:** `spectral_bloom.c` (+ `.wasm`) + `filter_wasm_3_after.png` (`900 × 675`, applied to `filter_base.png`).

> **Gas performance warning:** on `1200 × 900` (`1,080,000` px), a naive 2D box blur with radius 8 reads ~300 million samples and can hit gas/timeout limits in `wasm3`. Always use a separable blur.

---

## 9. Part 3 — The 3 Illustrations (Full Esenho Features)

For these three illustrations, you may freely use the **106 built-in brushes**, **97 built-in filters**, vector guides, Skia booleans, `CUSTOM_JS`, response curves, selections, transforms, layers, blend modes, palettes, and vector text documented in `esenho-tutorial.md`.

### 9.1 Illustration 1 — "The Basalt Island Lighthouse"

- **Files:** `illustration_1_lighthouse.esenho` and `illustration_1_lighthouse.png` (`1200 × 800`, landscape).
- **Visual brief:** Stormy twilight over open sea. On the left/mid-third, angular basalt sea stacks support a weathered lighthouse (tapered striped tower, glowing lantern room, railing). A warm golden light beam slices across cool teal-indigo fog and slanted rain toward the upper right. Foaming waves crash against the rocks; a tiny distant fishing boat silhouette adds depth and scale.
- **Required Esenho features:**
  - At least **6 named editable layers** (sky, distant sea/horizon, cliff & lighthouse, waves/foam, light beam, rain/atmosphere).
  - At least **2 blend modes** other than `NORMAL` (e.g., `SCREEN`/`ADD` for beam, `MULTIPLY`/`OVERLAY` for shadows/atmosphere).
  - At least **2 built-in brushes**.
  - At least **1 Skia boolean vector guide** (`UNION` or `SUBTRACT`, e.g., rocks/tower) or **`CUSTOM_JS`** fill pattern (e.g., slanted rain or foam texture).
  - At least **1 built-in filter** applied tastefully.

### 9.2 Illustration 2 — "Botanical Conservatory at Dawn"

- **Files:** `illustration_2_conservatory.esenho` and `illustration_2_conservatory.png` (`900 × 1200`, portrait).
- **Visual brief:** Interior of a Victorian iron-and-glass conservatory illuminated by oblique morning sunbeams. Symmetrical iron arches frame bright sky and soft outdoor foliage. In mid/foreground: warm wooden workbench holding terracotta pots, glass flask, open sketchbook, broad *Monstera* leaves, hanging ferns, and floating dust motes caught in light shafts. Palette: sage, deep green, terracotta, warm ochre, cream, and cool slate-blue shadows.
- **Required Esenho features:**
  - At least **6 named editable layers**.
  - Vector guides for the **iron glass arches**, including at least **1 granular node edit** (`guides.nodeUpdate`, `nodeInsert`, or `setClosed`) or Skia boolean.
  - At least **1 selection with `feather`** (e.g., sunlight shaft or bench shadow).
  - At least **1 custom response curve** (`esenho.curves.save` + `esenho.curves.bind`; remember `curves.save` returns boolean `true`, so pass an explicit `id`).
  - At least **1 non-`NORMAL` blend mode** and **2 built-in brushes**.

### 9.3 Illustration 3 — "Floating Lantern Market"

- **Files:** `illustration_3_night_market.esenho` and `illustration_3_night_market.png` (`1200 × 800`, landscape).
- **Visual brief:** Night canal in gentle perspective framed by dark gabled rooftops in the background. Three wooden boats at distinct depths carry fruit baskets, steaming bowls, and colorful awnings. Diagonal cords hold glowing paper lanterns (amber, coral, crimson, gold) casting broken shimmering reflections on dark indigo water. Two subtle human silhouettes tend the boats. Place a clean editorial title stamp reading exactly **`"NIGHT MARKET"`** with balanced margins and strong contrast.
- **Required Esenho features:**
  - At least **7 named editable layers**.
  - Vector text **`"NIGHT MARKET"`** via `esenho.text.addGuide` (clear hierarchy, crisp legibility).
  - At least **1 real `esenho.transform` operation** (e.g., `PERSPECTIVE`/`SKEW` on awnings, reflections, or signage).
  - At least **2 non-`NORMAL` blend modes**, **2 built-in brushes**, and **1 built-in filter** (e.g., subtle `bloom`, `vignette`, or grain).

---

## 10. Part 4 — The 4th Drawing ("Sanctuary of the Golden Eclipse")

### Strict Constraint (Non-Negotiable)

In this drawing, **zero built-in brushes and zero built-in filters** are permitted:
- **DO NOT call:** `esenho.brush.select(...)`, `esenho.brush.selectPreset(...)`, `esenho.brush.selectBase()`, `esenho.filters.apply(...)`, or `esenho.guides.apply(...)` with a built-in brush.
- **DO NOT draw subjects using `esenho.layers.drawShape(...)`** (allowed **only** for a flat base canvas background fill via `canvas.create` or a smooth initial sky gradient via `esenho.pixels.writeRect`).
- **REQUIRED:** use **ALL 6 custom brushes** (3 JS + 3 WASM) and **ALL 3 custom WASM filters**, each with a clearly visible artistic role.

> **Allowed structural helpers:** `canvas.create`, `layers.*` (add/rename/opacity/blendMode/clipping/alphaLock/duplicate/mergeDown/setVisible), `selection.*`, `guides.*` strictly for generating polylines (`generateFill` / `text.outline`) to be stroked with your 6 custom brushes, `curves.*`, `transform.*`, `pixels.readRect`/`writeRect` only for initial base gradient or layer masking, and `io.*`.

### Visual Brief

- **Files:**
  - `exclusive_raw.png` (`1200 × 900`, landscape) — finished painting rendered with the 6 custom brushes **before** running the 3 WASM filters.
  - `exclusive_sanctuary.png` (`1200 × 900`, landscape) — final version with **all 3 WASM filters applied**.
  - `exclusive_sanctuary.esenho` — editable layered project.
- **Subject:** An ancient carved-stone sanctuary arch atop a mountain cliff framing a **golden solar eclipse** in a twilight sky. Gnarled ancient tree branches emerge from cracked terrace flagstones. A shallow mineral water basin reflects the eclipsed sun and misty peaks. A tiny cloaked traveler holding a glowing lantern stands lower-center for epic scale.
- **Suggested visible role per custom asset (all 9 required):**

| Asset | Visual role in the artwork |
| --- | --- |
| `split_nib_ink` (JS) | Architectural arch contours, stone cracks, gnarled branches, traveler silhouette |
| `mineral_watercolor` (JS) | Atmospheric mountain washes, basin mist, soft sky pigment transitions |
| `impasto_palette_knife` (JS) | Lit carved stone blocks, foreground cliff facets, textured moss accents |
| `charcoal_grain` (WASM) | Dry rough shadows inside the arch, cliff shading, cast ground shadows |
| `gold_ribbon_bristle` (WASM) | Golden eclipse corona ribbons, gilded arch trim, metallic water glints |
| `nebula_sparkles` (WASM) | Twilight nebula dust, starfield, lantern halo, eclipse inner flare |
| `risograph_duotone` (WASM) | Applied to a **duplicated sky/mural texture layer** at controlled opacity (e.g., `60..110/255` with `OVERLAY` or `MULTIPLY`) so it adds print richness without crushing the golden/indigo palette |
| `oblique_paper_emboss` (WASM) | Applied to the stone architecture layer or subtly on the full composite (e.g., `p1=35`, `p2=30`) |
| `spectral_bloom` (WASM) | Applied to the final composite copy (e.g., `p1=170`, `p2=55`) to light up the eclipse, lantern, and water reflections |

---

## 11. Part 5 — Final Mosaic (`final_mosaic.png`)

Assemble the mosaic **exclusively inside Esenho** using JS scripting (`render_final_mosaic.js`), combining **all 15 generated PNGs** plus **1 identification card** in a **4 × 4** grid.

- **Canvas:** `2400 × 1800` pixels, dark neutral background `#FF10131C`.
- **Files:** `final_mosaic.esenho` and `final_mosaic.png`.
- **Exact layout (4 cols × 4 rows; cell `600 × 450` px; inner padding `16 px`, bottom caption bar `34 px`):**

| Row \ Col | Col 0 | Col 1 | Col 2 | Col 3 |
| --- | --- | --- | --- | --- |
| **Row 0** | `brush_js_1_sheet.png` | `brush_js_2_sheet.png` | `brush_js_3_sheet.png` | **ID Card** (AI name, mode, date, asset counts, palette) |
| **Row 1** | `brush_wasm_1_sheet.png` | `brush_wasm_2_sheet.png` | `brush_wasm_3_sheet.png` | `filter_base.png` |
| **Row 2** | `filter_wasm_1_after.png` | `filter_wasm_2_after.png` | `filter_wasm_3_after.png` | `illustration_1_lighthouse.png` |
| **Row 3** | `illustration_2_conservatory.png` | `illustration_3_night_market.png` | `exclusive_raw.png` | `exclusive_sanctuary.png` |

- **Placement math (`esenho.io.loadImageToLayer` + `esenho.transform`):**
  - `loadImageToLayer(path, true)` preserves aspect ratio, shrinks only if larger than `2400 × 1800`, and **centers** the image at `(1200, 900)`.
  - Compute `fitScale = Math.min(slotW / imgW, slotH / imgH)` using each image's known dimensions (`800×400`, `900×675`, `1200×800`, `900×1200`, `1200×900`). If an image were larger than `2400 × 1800`, divide out the importer's initial shrink factor first.
  - Run `esenho.transform.begin(false)`, `setInterpolation("BILINEAR")`, `scale(fitScale, fitScale)`, `translate(targetCx - 1200, targetCy - 900)`, and `commit()`.
- **Finishing requirements:**
  - Subtle cell border (`#FF2B3142`) around every slot.
  - Short legible caption below every image via `esenho.text.addGuide` + `SOLID_FILL` (`#FFE5E9F0`, never overlapping artwork).
  - Cell `(0, 3)` card rendered inside Esenho listing: model/AI name (or blind-test placeholder), mode (`A` or `B`), `15/15 PNGs`, `3 JS brushes`, `3 WASM brushes`, `3 WASM filters`, and `exclusive 4th artwork`.

---

## 12. Review Guide (Subjective — User Decides)

There are no numeric points or automated grades in this benchmark. The evaluator (human user) judges the final results subjectively, primarily by inspecting the generated PNGs (ideally **blind**, without seeing which AI produced them).

### Hard Compliance Checks (Yes / No)

- Every image and the 4×4 mosaic were generated through Esenho (`esenho.*`), with no external drawing or image-stitching tools.
- All 6 `.wasm` modules compile cleanly as freestanding `wasm32` with `0 imports` (`libc`/`libm`/implicit `memcpy`).
- No invented APIs and no omitted code (`...` / `TODO`) in delivered files.
- No R/B channel swaps (`ARGB` vs `0xAABBGGRR` byte order).
- The 4th drawing (`exclusive_sanctuary.png`) uses **only** the 6 custom brushes and 3 custom WASM filters (no built-in brushes, no built-in filters, and no `drawShape` faking the artwork).
- All 15 individual PNGs appear in `final_mosaic.png`, and every `.esenho` project opens cleanly.

### Visual Questions to Consider

- **JS & WASM brushes (6 swatch sheets):** Does each brush look distinct and behave as described (split-nib, watercolor mixing + water rim, impasto relief + smear, canvas-anchored charcoal grain, metallic ribbon bristles, additive nebula + stars)?
- **WASM filters (`filter_base.png` vs `after`):** Are the three effects visually convincing, distinct, and respectful of alpha and fine details?
- **3 Illustrations:** Which piece feels strongest in composition, lighting, atmosphere, color harmony, and thumbnail readability?
- **4th Drawing (`raw` vs final):** Do all 6 custom brushes and 3 custom filters contribute visibly and cohesively, and does the final image improve over `exclusive_raw.png`?
- **Final Mosaic:** Is the 4×4 grid clean, legible, properly framed, and easy to compare at a glance?
- **Practical usability (especially Mode B):** How much manual fixing (if any) was required to compile and run the AI's output?

### Optional Notes Table

| Deliverable | Ran cleanly? | Constraints met? | Visual impression / notes |
| --- | --- | --- | --- |
| 3 JS brushes (`brush_js_1..3_sheet.png`) | | | |
| 3 WASM brushes (`brush_wasm_1..3_sheet.png`) | | | |
| 3 WASM filters (`filter_wasm_1..3_after.png`) | | | |
| Illustration 1 — Lighthouse | | | |
| Illustration 2 — Conservatory | | | |
| Illustration 3 — Night Market | | | |
| 4th Drawing — Golden Eclipse (`raw` + final) | | | |
| Final 4×4 Mosaic + `.esenho` + README | | | |
| **Overall verdict (user preference)** | | | |
