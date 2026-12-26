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

The timings exclude the editor view, Android bitmap locks, GPU uploads and device frame time. `CanvasHost.kt:72–84` still locks and posts the software surface on a redraw. Android visuals, full UI workflows, WASM runtime plugins and arbitrary third-party brush parameters were not exercised end to end. Full and dirty compositor timings varied between runs. The largest measured savings came from skipping redundant work.
