# Stroke objects — Phase 3 editing UI (0.22.0, uncommitted)

Phase 3 builds on the Phase 2 format and replay boundary documented below.
Project format **10**, EESO **v1**, and the app version remain unchanged.

## UI entry points and semantics

Open **… → Pinceladas da camada**, then tap an editable row. Consolidated rows
remain visible as **Consolidada na base · não editável** and cannot be selected
or edited. The panel follows the existing non-modal anchored-panel pattern,
uses Material icons, 48 dp action/row/slider targets, and scrolls its controls.
The list runs from the first to the last operation in the layer's replay log.

- **Aplicar cor** writes the current color to every sample and the row swatch,
  then replays the layer. The palette icon opens the existing **ColorStudioModal**
  to choose the current color; choosing a color alone does not edit an object.
  Any object containing an eraser sample shows a Material eraser-related icon
  and **Borracha: não recebe cor.** Recolor is disabled and also refused natively.
  Smudge/blend tools retain their existing color-pickup behavior; replacing their
  input color does not guarantee a visible flat-color result.
- **Escala da trajetória**, **25%–400%**, transforms both coordinate pairs of
  every sample around the selected object's bounds center. During interaction
  only the cached bounds rectangle changes; release performs one full replay.
  The rectangle is an approximate geometric preview, not an ink preview.
  Brush thickness stays unchanged; use **Multiplicar tamanho** separately.
- **Antes / Depois** moves the selected object one editable operation earlier /
  later in its own layer, then replays in that order. These are log-order
  controls, independent of the document's layer-order controls. No list drag
  pattern existed in this panel, so reorder uses buttons.
- **Duplicar após original** deep-copies all samples and snapshots, inserting
  the copy immediately after its source in replay order (visually above it).
  The copy is selected and can immediately be moved by canvas drag or 1 px
  arrow buttons. It initially overlaps its source; it has independent storage.
- **Multiplicar tamanho**, **25%–400%**, and **Multiplicar opacidade**,
  **0%–400%**, multiply the current effective per-sample core/host values.
  They replay once on release and reset their displayed multiplier to **100%**.
  Modified size is clamped to **1–100** and core size is rounded to an integer;
  modified opacity is clamped to **0–100%** (integer percent in the core).
  Curves' sample-to-sample variation survives multiplication until clamped.
  These are successive edits of the current snapshots, not a retained original
  plus an absolute modifier: multiplying zero opacity cannot recover old ink;
  use undo to recover values lost to zero, rounding or clamping.
- **Excluir**, canvas dragging, 1 px arrows and **Voltar a pintar** remain
  available. Invisible/off-canvas objects retain a bounds fallback for selection.

Each applied command or completed slider gesture uses one normal undo entry;
undo/redo restores pixels, ordered objects and material maps together. Neutral
move/scale/parameter gestures do not add an undo entry. Active painting,
selection or a raster transform blocks edits. Failed native edits cancel their
pending history snapshot. Duplicate allocation/budget checks happen before log
mutation. The 16 MiB recording budget also applies to copies.

Edits are materialized directly in portable effective snapshots/sample fields,
so project saving and native history reuse EESO v1 without new optional fields.
Reordering changes stream order; duplication serializes a complete second
object. Full-layer replay starts from the existing RGBA/water/height checkpoint,
reevaluates later canvas-reading tools, and restores the active brush settings.

## Deliberate limits

**Multiselection is deferred.** Phase 2 selection, canvas drag cancellation,
bounds caching and selection-after-undo all use one global object index. A
checkmark-only extension would leave group movement and history non-atomic;
a clean implementation needs a selected-index set, group bounds, canvas gesture
changes, and a native batch transaction that replays once. Phase 3 ships the
single-object operations above without suggesting group editing is supported.

There is no background/incremental replay or continuous ink preview. Geometry
scaling does not scale brush size; no coupling toggle was added. Bounds are
renderer dirty bounds where available, so clipping, scatter, paper texture and
canvas-reading tools can make the final footprint differ from the rectangle.
All Phase 2 kernel/context, raster-consolidation and memory limits still apply.

## Validation, replay cost and files

The production JNI proof now checks recolor, both scale endpoints, both order
directions, duplication, size and opacity separately, zero opacity, and clamping
against an independently transformed fresh ordered replay. Fixtures cover
pencil, later smudge, and wet pigment; comparisons include exact RGBA, water and
height bytes, undo/redo, byte-exact portable round-trip and replay after reload.
The parameter reference edits portable core fields rather than calling the
production multiplier helper. Additional checks cover eraser refusal,
consolidated-row refusal, invalid/range inputs, order boundaries, valid bounds,
and independent movement of a duplicate. Existing cold-process persistence and
Phase 2 tests remain included.

Validation: `npm run test` passed, including all **232 E2E** cases and **30 new
reference replay cases**; `git diff --check` is clean. The production Kotlin/Compose
source invocation (78 Kotlin files, including the changed engine/UI) compiled
with cached Kotlin **1.9.24** / Compose compiler **1.5.14**, prior compiled project
dependencies, and a compile-only `R` constant stub because the cached generated
resources predate the existing logo resource. This checks source compilation;
no interactive Android/device latency or APK packaging validation is claimed.
The final panel source was also compiled separately after its last UI cleanup.

Measured with the Release desktop JNI build on this VM: **1024 × 768**, **64 HB
Pencil objects / 960 samples**, five fresh processes, no concurrent Kotlin
compile. Each operation restores the same saved log/cache before measurement.
Duplication replays **65 objects / 975 samples**. Timers include native mutation
and full-layer replay; they exclude preceding validation/copy preparation,
Kotlin/Compose work and undo/project serialization. These are host measurements,
not Android device latency. Medians and ranges:

| Operation | Median (ms) | Range (ms) |
| --- | ---: | ---: |
| Recolor | 340.172 | 324.775–417.079 |
| Scale | 341.150 | 333.339–367.946 |
| Reorder | 341.601 | 336.910–350.518 |
| Duplicate | 335.922 | 323.680–347.162 |
| Size + opacity | 329.881 | 316.579–388.915 |

The comparable Phase 2 move baseline was **352.633 ms median**. These costs
continue to justify bounds-only preview and one replay on release.

Changed files:

- `android/app/src/main/java/app/esenho/ui/components/StrokeObjectPanel.kt`:
  PT-BR row selection, color studio entry, action buttons, release-only sliders.
- `android/app/src/main/java/app/esenho/ui/NativePainterActivity.kt`,
  `EsenhoCanvasView.kt`: cached preview invalidation and scaled bounds overlay.
- `android/app/src/main/java/app/esenho/nativeengine/EsenhoEngine.kt`,
  `EsenhoNativeBridge.kt`: selection/undo commands, color conversion, JNI API.
- `android/app/src/main/cpp/esenho_stroke_document_impl.h`,
  `esenho_stroke_recorder.h`, `esenho_stroke_recorder_impl.h`: validated edits,
  deep copies, ordered replay, bounds fallback, eraser metadata and JNI.
- `src/quadro.c`, `src/include/quadro_brush_context.h`: effective core snapshot
  size/opacity mutation without changing the live tool or portable schema.
- `tests/test_stroke_replay.c`: independent replay/history/persistence fixtures
  and per-operation full-layer benchmark.
- `docs/stroke-object-prototype.md`: this Phase 3 report.

---

# Stroke objects — Phase 2 (0.22.0)

Phase 2 continues the original shadow-recorder implementation described below.
The current behavior is documented here; the Phase 1 section is historical.

## Project persistence and portable format

The `.esenho` ZIP remains project format **10**, with optional versioned stroke
extensions. `project.json` stores `editableStrokes`; each layer declares
`strokeObjectsVersion: 1` and `strokeObjectsFlattened`. Its normal
`layers/<order>.png` remains the complete rendered image. An editable layer also
has `strokes/<order>.eeso`. OFF documents omit these payloads. A pending raster
transform is saved as its visible bitmap without an obsolete stroke log.

EESO v1 is an explicit field stream, never a native struct dump:

- Magic `EESO` (`45 45 53 4f`), little-endian u32 version `1`, width, height,
  checkpoint-present flag, checkpoint flags, then the optional checkpoint.
- Checkpoint: one u32 native RGBA word per pixel, followed by four byte maps in
  order: base water, base height, current water, current height.
- u32 object count, then ordered objects: length-prefixed UTF-8 kernel/preset
  identities, surface, alpha lock/clipping, seeds, limitation flags, color,
  float bounds, sample count, and ordered samples.
- Samples retain phases, pressure/tilt, both coordinate pairs, color/eraser,
  arrival/render clocks, effective host parameters and a length-prefixed core
  snapshot. The nested core snapshot also starts with version `1`, and writes
  brush config, RNG, trajectory, surface, realism and material fields explicitly.
- Integers are fixed-width little-endian; floats are IEEE-754 binary32. Strings
  use a u32 byte length without a terminator. Native pointers, padding, process
  asset slots and layer IDs never enter the format. Built-in tip/texture slots
  resolve through stable catalog names on import.

Imports validate versions, dimensions, lengths, finite floats, sample phases,
asset names and budgets before replacing the layer log. Failed imports retain
the PNG and expose a PT-BR notice in the stroke panel. Old files without the
extension open with their pixels as a flattened base and no invented objects;
new strokes can still be recorded above that base. Unsupported or missing
advertised payloads also open flattened. No cross-version renderer or
cross-architecture floating-point identity is promised by the format version.

## UI and editing

Open the workspace overflow menu **…**:

- **Pinceladas editáveis** is ON by default. The choice is saved in workspace
  preferences for new documents and in each project. With existing objects,
  turning OFF opens **Consolidar pinceladas?**; **Cancelar** leaves them intact,
  and **Consolidar e desativar** removes all object/checkpoint data while keeping
  the bitmap. Future strokes use the raster renderer without capture. Turning
  ON starts a new editable log over the existing raster/material state.
- **Pinceladas da camada** opens a non-modal list for the active layer, with
  brush/preset name, color and consolidated-state labels. Select a row to show
  its bounds, drag on the canvas to move it, or use the Material delete/1 px
  arrow buttons. **Voltar a pintar** clears the selection. The panel stays open
  during a canvas drag; cancelled/multiple-pointer drags do not paint.

A drag previews only the bounds; releasing applies the edit. The editor restores
that layer's flattened RGBA/water/height base and replays all remaining editable
objects in their original order. Deleting the middle therefore re-evaluates
later smudge/wet strokes against the changed underlay. Moves translate both
coordinate pairs and replay the brush at those positions; they are not bitmap
translations. Surface texture and coordinate-seeded spray can consequently
change their local appearance. The current brush configuration is restored
when replay finishes. Material maps are retained separately when switching
tracked layers. Bounds previews use a cached rectangle instead of scanning the
layer on every pointer move.

Delete and move each use one normal undo step. Native history includes the
portable layer log and material maps, including the state **before the first
recorded stroke**. Undo/redo restores pixels and objects together. Turning OFF
strips object payloads from both history stacks so re-enabling and undoing
cannot resurrect discarded objects; existing bitmap undo remains available.
The toggle/flatten action itself is intentionally irreversible after confirmation.

## Limits and replay cost

- Editable replay covers the audited classic/parametric and Particle Spray
  paths. Other native kernels, selection/clipping contexts and custom assets
  without portable identities are consolidated into the raster base, with
  non-editable rows labelled **Consolidada na base**. JS/WASM, private guide
  rendering and other bypass paths are raster operations in this phase.
- Raster changes outside the log (including filters, fills, animation cel swaps,
  drying/diffusion, transforms and merged pixels) are detected by RGBA/map
  comparison before capture/list/export/edit. Prior objects are consolidated
  instead of replaying an obsolete underlay. Layer duplication keeps a flattened
  bitmap; editing layer structure/animation is not an ordered stroke operation.
  Undo of complex structural operations may retain only raster history.
- Object snapshots have a 16 MiB logical budget; material checkpoints have a
  128 MiB document budget (8 bytes per pixel per tracked layer). Reaching either
  stops capture while raster painting continues; overflow is shown in the menu
  and panel. Very large documents can therefore remain entirely raster.
  History includes payload bytes under its existing 256 MiB budget. Import,
  export and history temporarily allocate additional copies; unavailable history
  payloads fall back to the raster state.
- Re-render is synchronous, full-layer, linear in replayed samples plus a full
  checkpoint copy/hash. There is no tiling, incremental suffix cache or background
  replay. Selection/active transforms block edits. The panel shows the last
  replay duration. Native host timings below exclude Kotlin/Compose and history
  serialization, and do not establish Android device latency.

Measured on this VM with the Release desktop JNI build, no concurrent Kotlin
compile: moving the middle object on **1024 × 768**, **64 HB Pencil objects /
960 samples** replays all 64 objects in **352.633 ms median** over five
fresh-process runs (range **321.715–506.890 ms**). Individual runs:
321.715, 334.061, 395.932, 506.890, 352.633 ms. This cost makes long logs unsuitable for
continuous full-ink previews; the current UI deliberately replays on release.

## Validation and changed files

`npm run test` runs the production desktop JNI proof and the existing **232 E2E**
cases. The native proof covers portable round-trip, cold-process reload with
reordered asset allocation, malformed/truncated/version refusal, delete-middle
versus a fresh ordered replay, move versus a translated replay, raster/material
base preservation, first-stroke undo/redo, independent layer maps, OFF raster
painting and re-enable/flatten/history. Pixel and material-map comparisons are
byte-exact. `StrokeObjectsTest.kt`, wired into the desktop smoke test, additionally
covers the shared ZIP IO, project/default preferences, legacy archives and
incompatible-payload fallback.

Final validation on 2027-01-01: `npm run test` passed (including all 232 E2E),
and `git diff --check` passed. The changed Android Kotlin/Compose sources compiled
successfully with the cached Kotlin 1.9.24 / Compose compiler 1.5.14, using prior
compiled project dependencies and a compile-only resource constant stub because
the cached generated `R` predates the existing `ic_esenho_logo` resource. This
checks the changed engine/persistence/UI code, not APK resource packaging.

The full Gradle build and desktop smoke test could not run in this restricted
session: Gradle's local daemon socket fails with `SocketException: Operation not
permitted`; desktop Compose dependencies are also absent from the local cache.
The ZIP smoke fixture is wired and reviewed but was not executed here. No APK,
interactive UI, Android device latency or full desktop runtime validation is
claimed. Native persistence/replay uses the production JNI library throughout.

Files:

- `src/include/esenho_portable_io.h`, `src/include/quadro_brush_context.h`,
  `src/quadro.c`: portable field IO and core snapshot codec.
- `android/app/src/main/cpp/esenho_stroke_document_impl.h`,
  `esenho_stroke_recorder.h`, `esenho_stroke_recorder_impl.h`, `esenho_jni.c`:
  layer checkpoints, portable logs, edit/replay, JNI and native history.
- `android/app/src/main/java/app/esenho/nativeengine/EsenhoEngine.kt`,
  `EsenhoNativeBridge.kt`, `EsenhoProjectIO.kt`: editor state, preference,
  selection/edit commands and archive persistence.
- `android/app/src/main/java/app/esenho/ui/EsenhoCanvasView.kt`,
  `NativePainterActivity.kt`, `components/Workspace.kt`,
  `components/StrokeObjectPanel.kt`, `components/AnchoredWorkspacePopup.kt`:
  PT-BR entry points, confirmation, list, bounds and drag handling.
- `tests/test_stroke_replay.c`, `tests/test_stroke_replay.js`,
  `desktop/src/main/kotlin/app/esenho/desktop/StrokeObjectsTest.kt`,
  `SmokeTest.kt`: regression fixtures and benchmark.
- `docs/stroke-object-prototype.md`: this format/behavior/limits report.

---

# Phase 1: shadow-recorder prototype (historical, on 0.21.119)

Shadow recording is enabled by `ESENHO_STROKE_RECORDING` in
`android/app/src/main/cpp/esenho_stroke_recorder.h`. Set it to `0` to remove
capture, or use `esenho_stroke_recording_enable(0)` at runtime. There are no UI,
saved-document, version, commit, or push changes.

## Recording boundary and coverage

The chosen boundary is `EsenhoNativeBridge.nativeStrokeExt` in `esenho_jni.c`.
It receives the effective, smoothed/resampled stroke after `BrushCurveRuntime`
has applied its parameter changes. Both the native segment ABI (including
parametric presets) and legacy C dab ABI pass through this boundary. The
original dispatcher remains the renderer; recording surrounds it. Live strokes
are never reseeded. The existing clock reads retain their location in the
dispatcher; their actual values are saved and supplied again during replay.

There is **no single existing boundary for every brush backend**. Live JS and
external WASM use `nativeJsBrushSegment` / `nativeWasmBrushSegment` and bypass
this recorder. Private guide rendering and direct C vector/path calls also
bypass it. Those paths need a common recording adapter before the full 0.22
model can cover every stroke. All built-in native brush strokes at the chosen
boundary are recorded; unverified kernels are explicitly marked and refused by
the proof replay API.

`EsenhoEngine` supplies the selected preset/library ID when starting a curve
stroke, so a preset remains identifiable even when its kernel is `parametric`.
Native-only callers can supply an identity with
`esenho_stroke_recording_identity`; the kernel ID is always recorded separately.

## In-memory schema

`esenho_stroke_object_t` contains:

- Kernel ID and preset/library ID; target layer index and dimensions; initial
  surface, alpha lock, clipping; limitation flags.
- Initial core RNG state and the audited Particle Spray seed. Spray derives
  its seed from its first point (`x * 777 + y * 333`, with the existing zero-seed
  fallback); this is captured rather than replaced with a new seed.
- Ordered samples, including begin/move/end. Each retains both coordinate
  pairs verbatim (segment and legacy dab ABIs order them differently), raw
  pressure in thousandths, tilt, native RGBA color, eraser, monotonic arrival
  time, and the exact renderer clock value if that call reads the clock.
- Each sample has a full effective native parameter snapshot: core brush
  config, realism parameters, asset slots, surface, plus bridge size, procedural
  opacity/flow/spacing, pressure map, symmetry, speed mode, and procedural
  parameters. The first snapshot additionally restores the initial core RNG,
  material state (including accumulated wear), and prior trajectory. Subsequent
  snapshots restore parameters while allowing replay's RNG/material/heading to
  evolve normally. They do not substitute saved RNG state at every sample.

Core snapshots reuse the existing vector config capture internally. They are
opaque, process-local blobs, **not a file format**. No canvas pixels are stored.
Effective per-sample values preserve curve output without running wall-clock
curve evaluation again. Original tablet event timestamps and editable curve
definitions are not captured by this prototype.

Objects publish only on end. Cancel, resize, or init discards unfinished
capture. A 16 MiB logical allocation budget stops recording and drops the
unfinished stroke without interrupting painting; completed objects remain.
`count/get/bytes/overflowed/clear` C APIs make this state inspectable.

## Replay proof

Run `npm run test`, or, after generating native plugins,
`node tests/test_stroke_replay.js`. The harness needs CMake, a C compiler, and JDK
headers (uses `JAVA_HOME`, the project's usual local JDK, or CMake discovery).
It builds the production desktop JNI implementation, not a model renderer.

`esenho_stroke_recording_replay(index, targetLayer)` uses the same native stroke
dispatcher. It is a destructive **headless test API**, with no live UI caller.
The harness creates a new transparent native layer and blank water/height maps,
perturbs the current RNG/config/surface, then replays objects in order. Asset
slots remain available in the same process. The API checks target dimensions
and rejects unsupported records before rendering. It does not save/restore a
running editor's tool state or canvas.

128 × 96 target; fractional coordinates; varying pressure/tilt; two overlapping
strokes per paint/spray fixture; parameter and surface changes during a stroke:

| Brush / preset | Differing pixels | Differing RGBA bytes | Max channel delta | Water / height maps |
| --- | ---: | ---: | ---: | --- |
| HB Pencil (`preset:pencil`) | 0 | 0 | 0 | identical / identical |
| Particle Spray (`brush:particle_spray`) | 0 | 0 | 0 | identical / identical |
| Finger Smudge (`preset:smudge`) | 0 | 0 | 0 | identical / identical |
| Parametric `real_sable_wash` | 0 | 0 | 0 | identical / identical |
| Watercolor (`preset:watercolor`) | 0 | 0 | 0 | identical / identical |

These use actual generated catalog values. HB Pencil has grain 18 and digital
pigment mode; Watercolor supplies the additional subtractive pigment/water
coverage. Each painted stroke produces pixels. Smudge runs over two recorded
paint strokes, visibly changes them, and matches when all three objects replay
in order. Smudge alone on blank differs, as required for a canvas-reading tool.

Negative control: replacing the spray's captured clock values with one-second
intervals produces 7,511 differing pixels in the observed run. Its private
coordinate-seeded RNG is unchanged: the difference comes from speed-dependent
scatter. Replay therefore preserves the actual live timing instead of enabling
the older distance-based `nativeSetStrokeReplay` approximation.

The harness also verifies enabled/disabled HB pixel parity, completion-only
publishing, cancellation, no recursive recording, parameter changes before and
during capture, refusal of selections/unverified kernels, cap overflow without
publishing a partial stroke, and clearing/resetting the recorder.

Validation: `npm run test` passes, including this native proof and the existing
232 E2E tests. The native studio check passes for 14 brushes on 9 surfaces.
`scripts/test-brush-jni.sh` reaches an existing failure at
`BrushJniTest.java:376`: `SMUDGE failed on brush: rigger`. Building the original
`HEAD` versions of both `esenho_jni.c` and `src/quadro.c` with the same unchanged
plugin objects reproduces that exact failure. No Android APK/device run was
performed.

## Blockers and scope for full 0.22

- **Seed and private-state audit:** the catalog has 106 native kernels. Only
  parametric/classic and Particle Spray are admitted by this proof replay API.
  Legacy kernels can have translation-unit RNGs, init-time random structures,
  pigment carry, or private simulations that the current ABI cannot read back.
  Audit those states and define seed/state hooks instead of assuming a seed is
  sufficient. A lexical scan of built-in brush sources/shared brush headers
  found no libc `rand`/`srand` or direct wall-clock calls; that is not a complete
  audit of private state or external plugins.
- **Known unseeded path:** live JS does not replace QuickJS `Math.random`.
  `esenho_js_brush.c` installs deterministic `Math.random` only for private guide
  VMs. A live JS brush using `Math.random` is currently outside this proof and
  cannot be claimed deterministic. The surface RNG API has separate state.
  External WASM also needs its own code/state and timing audit.
- **Canvas dependencies:** smudge/wet replay needs all prior paint and the
  correct ordered water/height state. The test explicitly starts both maps
  blank. These maps currently belong to global native paint state; creating a
  new layer alone does not reset them. Imports, fills outside this boundary,
  filters, diffusion/drying ticks, transforms, undo/redo, layer reordering, and
  other edits are not part of this append-only stroke log. Production replay
  needs ordered operations or checkpoints including material maps.
- **Document context/assets:** selection and clipping are flagged and replay
  is refused. A kernel/layer/dimension change mid-stroke is also refused.
  Alpha lock is captured, but still depends on prior pixels. Tip/texture slots
  reference live assets, not immutable content hashes or copied asset data.
  They must remain valid; replay into another process/document is unproven.
- **Performance/lifecycle:** the observed two-stroke fixture uses 19,952 logical
  bytes for 30 samples plus two objects; smudge with its two underlay strokes
  uses 29,928 bytes. This excludes allocator overhead and the small per-kernel
  parameter cache. The prototype allocates a snapshot and grows its sample
  array on each event; production needs chunking/interning and lifecycle-aware
  retention. It shares the existing single native drawing thread assumption.
  No device latency, long-session, cross-architecture floating-point, or
  cross-version replay guarantee is established.
