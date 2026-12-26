# Display cache and raster mutation audit

## What the frame was doing

`EsenhoCanvasView.kt:1744` requests the flattened document on each draw. Before this change, JNI already skipped a clean request for the same bitmap (`esenho_jni.c:1557–1622` in the original tree). Quadro already supported regional compositing (`src/quadro.c:2778` in the original tree). The dynamic and symmetry tests covered the native composite. They did not check reuse of multiple display bitmaps.

The old weak reference remembered only the last destination. Switching between full and reduced sizes repeated full bitmap copies and area reduction. Several setters and drawing commands also forced eager composites, even when reapplying unchanged settings. A read could affect the version, and a full invalidation could leave an earlier small dirty rectangle in effect.

## Cache rules

* `EsenhoEngine.kt:1613,4990–5041` keeps independent versions for the full bitmap and one reduced bitmap. Replacing a bitmap, recycling it or changing the preview divisor requires a fresh copy. Only successful copies advance the bitmap version. A clean request queries the native version and skips the bitmap JNI call.
* `src/quadro.c:526–660,2766–2796` separates pending composite work, pending host copies and whole-stroke bounds for undo and cel capture. Edits advance the 64-bit display version. Reading, picking and exporting can resolve the pending composite without consuming host changes. The legacy 32-bit epoch accessor remains available.
* `esenho_jni.c:1538–1596` uses the dirty bounds only if the destination version matches the last acknowledged copy. A bitmap that missed an edit gets a full copy from the current surface. Reduced copies include every destination pixel overlapping the source rectangle. The checkerboard makes the full composite opaque, so straight and premultiplied RGBA bytes match.
* `EsenhoCanvasView.kt:191,583,843,1036–1105,1791,1851–1962`, `EsenhoEngine.kt:183` and `VectorGuideController.kt:255–279,402,682` reuse guide geometry, preview paths, ovals, dash effects and matrix scale. The wireframe pass validates edit sessions once and avoids one-element lists. Vector paths already had geometry caches in `VectorGuideModels.kt:411,442`. Canvas guide edits replace their point lists.

## Invalidation map

Line numbers below refer to the updated tree. C engine references use `src/quadro.c` unless otherwise specified. JNI and WASM files live in `android/app/src/main/cpp`. Kotlin files live under `android/app/src/main/java/app/esenho`.

| Mutation | Display invalidation | Source |
| --- | --- | --- |
| Initial document, new document, resize, crop, resample and resize history | Reset bounds to current dimensions, refresh replaced bitmap, mark restored layers | C 805–851, 1422–1458, 1666–1755 · EsenhoEngine.kt 1758–1956, 2025–2085 |
| Create, add, restore slot, delete, duplicate, reorder, merge, attach texture, replace pixels or resize layer | Full surface. Selecting a layer only requires this if the dimensions change | C 1460–1623, 1666–1920 |
| Visibility, group visibility, opacity, clipping and blend mode | Full stack on change. Hidden-layer pixel edits update the layer epoch and become visible on reveal | C 592–600, 1626–1654, 2866–2894 |
| Clear layer, clear selected pixels, cut, selection fill, paste, bitmap import and decoded image | Layer extent, selection bounds or destination rectangle. New layers also invalidate the stack | C 1657–1663, 6400–6413 · esenho_jni.c 1842–1868, 1980–2041 · EsenhoEngine.kt 4352–4500 |
| Parametric brush, eraser, smudge, blend, symmetry, JS and segment plugins | Union of emitted segment bounds, including stroke-end writes. Dynamic and MyPaint dabs mark their footprint | C 2602–2702, 6124–6149 · esenho_wasm_plugin.c 558–590 |
| Procedural brush, eraser and tool masks | Conservative segment reach including trails, scatter and symmetry. Mycelium growth can revisit old dabs, so it uses accumulated stroke bounds. WASM tool errors also mark partial writes | esenho_jni.c 220, 988–1139 · esenho_wasm_plugin.c 918–1108 |
| Flood and lasso fill, circle, ellipse, erased shapes, raster grid, HSV, layer, texture and image draws | Full surface. Line, rectangle and affine shape use destination bounds | C 1928–2078, 2544–2596 |
| Guide fill, brush application, result replacement and lens filter | Ink or result bounds, ordinary stroke dispatch, or layer clear and bitmap draw | C 2478–2514 · esenho_jni.c 380, 451 · GuideAppearance.kt 398, 543 · VectorGuideApplicator.kt 825–826 |
| Undo, redo, stroke cancel, structural history, animation cel swaps and project restore | Changed snapshot rows in restored region. Identical rows are skipped. Structural and cel changes use layer operations, clear and bitmap draw | esenho_jni.c 739–756, 805–895 · EsenhoEngine.kt 1422, 4510 onward |
| Layer and canvas flips, native transform, floating cut, commit and cancel | Full for flips and native transform. Floating edits use clear, draw and backup restore | C 4202–4301 · esenho_jni.c 1886–1904 · EsenhoEngine.kt 5144–5344 |
| Filters, water diffusion | Full after native or WASM filter writes, or when diffusion changes pixels | C 1227–1283 · esenho_jni.c 1166–1201 · esenho_wasm_plugin.c 853 |
| Scripted vector replay, paths, text, SVG rasterization | Replay, path fill/stroke/brush and text mark full. SVG explicitly forces a composite. Scripted primitives use the same drawing functions above | C 3355–3439, 5659–6111 · src/svg/quadro_svg.c 2407 |
| Direct buffer edits, portable brush scratch clear, explicit region and force calls | Mark layer-local bounds with `w_mark_layer_dirty_rect`, document bounds with `w_mark_dirty_rect`, or all layers with `w_invalidate_layers` for unknown extents. Force and region APIs remain explicit refreshes | C 592–641, 795–802, 2782–2791 · src/esenho_brush_abi.c 478 |

Camera moves, hover, marching ants, dwell, guide-only editing, selection masks, alpha lock and drying water do not themselves change the flattened pixels. Bounds are conservative. A clipped or identical drawing command can still invalidate a region. External raw writes need an explicit mark, and plugin bounds must cover their writes.

## Measurements and verification

Medians of three alternating runs on the same host. The native cases used the same `scripts/benchmark-rendering.c:17` harness compiled at `-O3` against the original and changed engine. Run `make benchmark-rendering` for the current implementation. The stack had three populated 1024 × 1024 layers. The last case deliberately reapplies the current layer and opacity before every small edit.

| Native operation | Before | After |
| --- | ---: | ---: |
| Forced full composite | 18.058 ms | 16.537 ms |
| Cached w_render read | 2.15 ns | 2.25 ns |
| 64 × 64 dirty composite | 0.075 ms | 0.069 ms |
| Reapply layer and opacity, then 64 × 64 edit | 54.635 ms | 0.066 ms |

A separate temporary desktop JVM benchmark used the direct-buffer adapter from `tests/java/BrushJniTest.java`, the original and changed JNI libraries, and one 1024 × 1024 layer. Each result is per request. The cached check mirrors the Kotlin version comparison.

| Desktop JNI operation | Before | After |
| --- | ---: | ---: |
| Same clean bitmap | 573.97 ns | 17.39 ns |
| Alternate clean full and 512 × 512 | 2.067 ms | 48.16 ns |
| Draw 64 × 64 rectangle and refresh full bitmap | 5.3585 ms | 0.0206 ms |

`make test-native` includes `tests/test_display_cache.c`, dynamic, symmetry and viewport tests. `make test-brush-jni` checks desktop JNI pixel equality for 106 brushes, JS stroke-end writes, dirty previews, history, selection, filters and imports. Both passed. An isolated Kotlin/JVM check exercised the cache method and guide iterator with stand-ins.

The timings exclude the editor view, Android bitmap locks, GPU uploads and device frame time. In the first pass `CanvasHost.kt:72–84` still locked and posted the whole software surface on a redraw; the round 2 pass below adds partial dirty-region surface frames. Android visuals, full UI workflows, WASM runtime plugins and arbitrary third-party brush parameters were not exercised end to end. Full and dirty compositor timings varied between runs. The largest measured savings came from skipping redundant work.

## Heavy frame pass (round 2)

### Audit ranking (evidence first)

1. **Full-surface software redraw and surface post on every brush sample.** `CanvasHost` locked and posted the entire SurfaceView buffer even when the native display cache reported a small dirty rectangle. Native dirty composite for a 64 x 64 patch costs 0.079 ms while a full 1024 x 1024 composite costs 18.15 ms after this pass; a 1080 x 1920 surface has 2.07 M pixels, so each stroke sample was paying screen-sized work. This was the largest remaining per-frame cost and the highest-value device-only change.
2. **Native full composite inner loops.** The 3-layer 1024 x 1024 composite spent 29.9 ms per frame here. The normal no-clip layer path called the generic blend helper per pixel, recomputing blend mode, alpha modulation and the destination alpha that is always 255 on the opaque checkerboard; the checkerboard also recomputed parity and selected a colour per pixel. After the pass it is 18.15 ms.
3. **Reduced preview copy.** `nativeRenderDisplayBitmap` reduced dirty preview pixels then ran a per-pixel premultiply pass. `w_render()` is already the opaque checkerboard composite, so every averaged pixel has alpha 255 and premultiply is the identity. Removed.
4. **Display divisor policy.** Audited, kept unchanged. The current rule (`viewScale * divisor >= 0.5`) keeps a source texel at least half a screen pixel wide at rest, which is 2x linear supersampling and already scales with zoom. Adding a lower interaction divisor needs a second cached bitmap and a full reduction/copy when switching because `w_clear_dirty_bounds()` acknowledges edits for one bitmap only. Measured full reduction costs on this host: 1080 x 1920 to 540 x 960 is 2.7–4.3 ms and 4096 x 4096 to 1024 x 1024 is 11.5–13.6 ms per switch, before the extra bitmap memory. On large documents every pan/stroke-settle would risk a reduction hitch, so interaction density is better spent on the dirty redraw above. Rest visual output is unchanged.
5. **Compose recomposition during strokes.** Verified: `EsenhoCanvasView` brush moves call `engine.onTouchMove` and `invalidate()` only; `onStateChanged`/`refreshState` runs on gesture end or actual state commands, not per move. Engine fields are plain vars mirrored by local `remember` states, so there is no Compose read per pointer sample. No change.
6. **Touch pipeline and hot allocations.** Historical samples are already batched, the inverse matrix is cached, and snap checks are allocation-free. `CanvasHost` coalesces invalidates to one Choreographer frame. `BrushCurveRuntime.applyAt` allocated a fresh `mutableListOf<BrushCurveTarget>()` on every sample when a brush curve was active; it now reuses a member list.
7. **Overlay and guide rendering.** Paths, bounds, sampled contours, dash effects and handle scales are cached from the prior round. Grid and rulers default off; when enabled, rulers still allocate a `String` per major tick each full frame. `TransformState.draw` allocates a `Path` and `arrayOf` handles while transforming. These remain below the main surface/native costs.
8. **Native blend modes/clipping/tiling.** Normal no-clip layers are now fast; clipping masks, opacity blending with base masks, non-normal blend modes and full-composite row parallelism still use the generic path. Row-parallel/tile compositing is the main next native candidate.

### Changes

* `android/app/src/main/java/app/esenho/ui/CanvasHost.kt:41–170`: pending frame state now distinguishes full invalidates from a unioned dirty rectangle. Normal `invalidate()`/`postInvalidateOnAnimation()`/delayed invalidates force a full frame; `invalidateDirty(l, t, r, b)` calls `holder.lockCanvas(dirty)` and clips the canvas to that rectangle. New/changed/destroyed surfaces reset to a full frame.
* `android/app/src/main/java/app/esenho/ui/EsenhoCanvasView.kt:126–168,1610–1615,2245–2250`: `strokeDirtyFrame` reads the native dirty rectangle, maps it through the current transform, pads 4 screen pixels for filtering/antialiasing, and requests a partial frame. It is restricted to brush/eraser/smudge/blend moves with no selection, loupe, transform, guide draft, vector tool, shape preview, virtual cursor or pending time ticks, so animated/overlay phases never diverge between dirty and clean regions. All other invalidations stay full.
* `android/app/src/main/cpp/esenho_jni.c:1719–1731,1572–1575`: added `nativeGetDirtyRect` and removed the redundant reduced-preview premultiply loop (source display is opaque). `EsenhoNativeBridge.kt:130` exposes the dirty rect; `tests/java/BrushJniTest.java` asserts its bounds.
* `src/quadro.c:426–439,650–704,732–795`: added opaque-destination source-over blend helper, branchless normal layer loops (opaque and modulated opacity), tile-run checkerboard fill, and kept the existing WASM SIMD block. The math is identical to `blend_pixel_mode(..., dst alpha 255)`; new `tests/test_composite_parity.c` compares full and dirty composites against the original reference formula across opacity, blend mode, clipping and non-tile-aligned rectangles.
* `android/app/src/main/java/app/esenho/nativeengine/BrushCurveRuntime.kt:22,111`: reuse the changed-target list instead of allocating per apply-at.
* `scripts/benchmark-rendering.c`: added 1080 x 1920 half-resolution and dirty 32 x 32 reduction cases for the divisor audit. `Makefile` adds `test_composite_parity` to `make test-native`.

### Measurements (this machine)

Medians of three alternating runs pinned to one core, original `src/quadro.c` from `HEAD` against the changed tree, same `benchmark-rendering.c` and `-O3` compile.

| Native operation | Before | After | Gain |
| --- | ---: | ---: | ---: |
| Forced full composite, 1024 x 1024, 3 layers | 29.914 ms | 18.150 ms | 1.65x (−39%) |
| Dirty 64 x 64 composite | 0.118 ms | 0.079 ms | 1.49x (−33%) |
| Reapply layer selection + opacity, dirty 64 x 64 | 0.120 ms | 0.076 ms | 1.58x (−37%) |
| Cached `w_render` read | 3.66 ns | 3.73 ns | noise |
| Brush stroke cases (radius 4/16/64, AA on/off) | — | — | unchanged within run variance |

Device-only reasoned gains: partial surface frames reduce the software `Canvas` work, bitmap sampling, locked buffer upload and compositor damage from the full surface (for example 2.07 M pixels at 1080 x 1920) to the moved stroke bounds (typically tens of thousands of pixels for a brush dab) plus 4 px padding. The patch is pixel-identical inside the dirty rectangle because the editor paints background -> opaque document -> overlays in the same order under the clip; the previously clean pixels outside retain the last full frame. No exact device frame time can be claimed here because Android Skia and SurfaceFlinger are not part of the native benchmark. The reduced-preview premultiply removal saves one scalar pass over every reduced preview pixel; its cost is not isolated in the native benchmark, but the operation is provably an identity on the opaque display composite.

### Verification

`make test-native` (includes the new composite parity test) passed. `make test-brush-jni` passed: desktop JNI pixel equality for 106 brushes, display cache, dirty-preview and new dirty-rect bounds assertion. No Gradle/Android build was run in this pass. Kotlin changes were reviewed statically against the Android 34 API (including `SurfaceHolder.lockCanvas(Rect)`).

### Remaining bottlenecks, ranked

1. **Full-frame pan/zoom/rotate** still repaints the whole SurfaceView with software Skia. A GPU/hardware canvas or a cached screen-frame + cached dual-size preview path with independent dirty acknowledgement would be the next big win; it needs device frame-time validation. The partial-dirty `lockCanvas(Rect)` path also needs a hardware visual check across target OEM compositors.
2. **Native full composite bandwidth and parallel rows.** Normal layers are now fast, but full composites are still single-threaded scalar; row-parallel or tile-based compositing (rows are independent across layers) and explicit NEON/SSE for blend modes/clipping are next.
3. **Overlay full redraws.** Rulers/grid redraw every frame when enabled; ruler labels allocate per tick and guide edits force full frames. Caching ruler text/path geometry and dirtying old/new hover/guide bounds would help these modes.
4. **Per-stroke Compose refresh.** `onStateChanged` once per stroke still updates all workspace state; layer thumbnails/history panels could defer or derive less on stroke end.
5. **Residual Kotlin allocations.** `TransformState.draw` builds a `Path` and handle array per frame while transforming; several `mapToCanvas()` calls return `Pair`s outside the brush path.
