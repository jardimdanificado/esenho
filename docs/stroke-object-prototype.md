# 0.22 stroke-object prototype (on 0.21.119)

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
