# Phase 4 — historical inventory before implementation

This is the pre-implementation acceptance checklist for **0.22.2**. Its
`Pending` entries and retired source names describe the starting point, not the
current implementation. Guides and the constraint-adapter design have since
been removed. The current trajectory-object mappings, verification evidence and
limits are in the [Phase 4 feature inventory](stroke-object-prototype.md#phase-4-feature-inventory).

Historical sources (deleted/renamed during Phase 4): `nativeengine/VectorGuideModels.kt`, `VectorGuideController.kt`,
`VectorGuideApplicator.kt`, `VectorGuideSnap.kt`, `VectorGuideSvgExporter.kt`,
`VectorGuideJsPattern.kt`, `VectorGuideWasmPattern.kt`, `Guide*.kt`,
`EsenhoEngine.kt`, `EsenhoProjectIO.kt`, and the pre-change UI in
`VectorGuideControls.kt`, `GuidesCompactBar.kt`, `GuideBehaviorPresets.kt`,
`GuideSelectionAppearance.kt`, `Workspace.kt`, `NativePainterActivity.kt`.

| Existing feature | Required stroke-object mapping | Verification status |
| --- | --- | --- |
| Path identity, name, visibility, lock, geometry-only lock | Persistent object identity and object properties; **Sem tinta** on any object | Pending |
| Guide overlay and selected/unselected wireframe; auxiliaries; hide while drawing; large handles | Trajectory display settings and object editing feedback | Pending |
| Freehand vector draw with source pressure and event time | Create an editable trajectory object retaining captured samples | Pending |
| Stabilization, final smoothing, simplification, repeat simplification | Object trajectory fitting settings, retained and re-applicable | Pending |
| Tension, adaptive sampling, preserve corners, manual node spacing, correct ends | Trajectory fitting parameters on the object | Pending |
| Bézier pen; independent handles; angular/smooth/symmetric/linear node types | Object trajectory node editing | Pending |
| Anchor/handle/segment drag; double-tap insertion; midpoint insertion; delete nodes | Object trajectory topology editing; ink sample endpoints keep segment semantics | Pending |
| Multi-node selection, marquee, additive selection, select all/clear; keyboard shortcuts | Node selection on objects | Pending |
| Open/closed paths, pen finish/close/continue; auto-close dwell/seam handling | Object path topology and continuation | Pending |
| Continue from either open endpoint; join radius; restore original gesture; adjustment confirm/cancel/default | Object trajectory continuation and fitting session | Pending |
| Line, rectangle, ellipse, polygon side count, star point count/inner radius | Create trajectory objects from editable geometric parameters | Pending |
| Text outlines, size, font family, bold, italic, custom fonts | Create trajectory objects from text outlines and preserve editing capability | Pending |
| Move, scale, rotate, corner picking, group bounds, width scaling | Object/group transforms | Pending |
| Select several paths, additive/marquee/long-press selection | Object multiselection | Pending |
| Duplicate, rename, remove, show/hide all | Object commands | Pending |
| Compound contours, even-odd holes; combine; union/subtract/intersect/exclude | Compound trajectory objects and boolean object commands | Pending |
| Refine smooth, simplify, push, local radius/strength/pressure influence/corner protection | Object trajectory refinement | Pending |
| Redraw a section with preview/confirm/cancel | Object trajectory replacement | Pending |
| Cut, split, join; endpoint snapping and appearance choice | Object topology operations with retained style | Pending |
| Local width painting/refinement, width knots and interpolation, extension on continuation | Editable object width profile | Pending |
| Pressure Real/Fixa/Velocidade | Retained object dynamics, baked when ink is enabled/reapplied | Pending |
| Fixed pressure, minimum/maximum, inversion, influence, bidirectional smoothing | Retained object dynamics parameters | Pending |
| Natural/Uniforme/Crescente/Decrescente/Duas pontas/Centro fino | Object width dynamics, separate from pressure | Pending |
| Start/end taper length and amount; closed-path taper suppression | Object width dynamics | Pending |
| Behavior presets: save, replace, apply, delete, persisted defaults | Object trajectory behavior presets | Pending |
| Draw along path; all-visible or selected trajectories; nearest curve/contour snapping | Snap the next painted stroke to object trajectories | Pending |
| Cartesian/isometric grid, step, subdivisions, display; snap painting to grid | Canvas/object editing grid settings | Pending |
| Editing snap: grid, bounds/center, other objects, angle, tolerance and feedback lines | Object editing snap | Pending |
| Historical ruler/canvas paths | Migrate to trajectory objects, retaining snap participation | Pending |
| Stroke apply, reverse direction, scale thickness | Enable/reapply ink on the same object with current brush | Pending |
| Brush-filled hatch with spacing, angle, overshoot, jitter, seed, clipping | Recorded editable fill object using retained trajectory and fill parameters | Pending |
| Parallel/cross/triple/diamond hatch, inset/outline, concentric circles, radial rays | Fill-object pattern parameters | Pending |
| Brick/dot/cross grid, organic weave, stippling, scribble, zigzag, wavy flow, spiral | Fill-object pattern parameters | Pending |
| Custom JS pattern editor, preview, saved script; WASM load/name/base64 | Fill-object generators, retained and editable | Pending |
| Solid fill, current color and opacity, compound holes | Recorded editable fill object | Pending |
| Lens filter ID, parameters, editable boundary, alpha lock, neighborhood outside boundary | Recorded replayable lens object evaluated in layer order | Pending |
| Apply multiple selected paths, keep/remove source | Object batch apply/duplication semantics with undo | Pending |
| Stored brush appearance: color, size, opacity, flow, brush/tool, surface, seed | Object ink parameters and trajectory display appearance | Pending |
| Brush engine/plugin parameters; assets by name/custom ID; JS brush definition; curves | Retain full object appearance and current replay boundary explicitly | Pending |
| Pressure response curve/range, curve metrics progress/index/length/curvature/bounds | Object inking dynamics and curve inputs | Pending |
| Eraser/smudge/blend; backdrop-aware appearance; brush restore | Object tool semantics with ordered replay | Pending |
| Copy/paste appearance; last brush restore; selection does not change active brush | Object appearance commands | Pending |
| Convert path area to selection: replace/add/subtract/intersect | Object area selection commands | Pending |
| Folders, membership, visibility, ordering in layer list | Groups containing stroke objects | Pending |
| SVG export of curves, solid fill and supported hatches; skipped-object count | Object trajectory SVG export | Pending |
| ZIP JSON, legacy guides/rulers, EESO constraint adapter; source samples/style/profile/folders | Read old schemas; write new object model without guide collections | Pending |
| Undo/redo, folder membership, selection, pixels/water/height | Atomic object edits and ordered replay history | Pending |

No feature is waived. Unsupported behavior must be identified with concrete
evidence; a deferred implementation is not proof of impossibility.
