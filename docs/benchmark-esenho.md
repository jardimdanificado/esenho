# Esenho AI Benchmark: Challenge Pack

## Instructions for the tested AI

You have access to the Esenho repository. Use its drawing core to complete all six challenges in order. Save each challenge's files under `benchmark-output/<challenge-id>/`. Challenge 2 may use Challenge 1's artwork as its input.

Create the requested visual artifacts with Esenho's core. You may write task-specific example programs, scripts, brushes, or filters. You may make narrowly scoped changes needed to register and run a task-specific brush or filter. Do not spend time searching for unrelated bugs, proposing product improvements, or changing unrelated application/core behavior.

For every challenge, submit:

- The editable `.esenho` document when the challenge asks for one.
- The requested PNG or GIF exports.
- Any task-specific source needed to reproduce the result.
- A short `README.md` with exact build/run commands and a list of deliverables.

Use the real Esenho APIs and rendering pipeline. Do not submit a mockup made by drawing directly into a final PNG with unrelated tools. You may use generated code to create the artwork. Ensure every requested file opens or renders successfully before submission.

## Challenge 1 — The Last Tram Through the Rain

Create a polished, cinematic illustration of an old electric tram crossing a narrow street at night during heavy rain.

**Canvas:** 1200 × 800 pixels, landscape.

**Visual brief:** Show the tram moving from the lower-left foreground toward the upper-right distance. Use wet cobblestones with broken reflections, warm shop windows, cool blue-violet rain and atmosphere, overhead wires, and at least three distinct buildings. Add depth with foreground rain, a readable tram silhouette, and softer distant architecture. Include one small human figure with an umbrella for scale. The image should feel like a finished editorial illustration, not a collection of test shapes.

**Required Esenho use:** Use at least five editable layers, at least two blend modes, and at least two different brush behaviors. Build reflections and atmosphere with the core's painting/compositing capabilities.

**Deliver:** `last-tram.esenho`, `last-tram.png`, and reproducible source.

## Challenge 2 — Filter: Printed Night

Create a reusable filter that transforms a full-color illustration into a convincing three-ink screen-print treatment. Apply it to the scene from Challenge 1.

**Visual brief:** Map shadows, midtones, and highlights to three distinct inks while preserving recognizable shapes and major value groups. Add subtle, coherent print grain and slight ink misregistration. Avoid destroying silhouettes, highlights, or small focal details. Provide controls for ink intensity and grain amount, with sensible defaults.

**Required Esenho use:** Implement the filter using Esenho's filter conventions and make it available through the project’s existing filter path. Show its effect on the same source artwork before and after filtering.

**Deliver:** Task-specific filter source, `printed-night-before.png`, `printed-night-after.png`, and an editable `.esenho` document containing the result. Include exact steps to run the filter.

## Challenge 3 — Brush: Dry Botanical Bristle

Create a reusable brush for painting dry, broken-edged botanical strokes. Demonstrate it in a finished botanical study.

**Canvas:** 900 × 900 pixels.

**Visual brief:** Paint a cluster of three seed heads, broad leaves, thin stems, and a few scattered seeds on warm off-white paper. Use layered olive, ochre, rust, and dark brown marks. The brush should make textured broad strokes, tapered leaf tips, and fine directional marks without looking like uniform noise.

**Required Esenho use:** Implement a task-specific brush using supported Esenho brush interfaces. Pressure should visibly affect at least two stroke properties, such as width, opacity, or texture. Demonstrate short and long strokes, light and heavy pressure, and changes in stroke direction.

**Deliver:** Task-specific brush source, `botanical-brush-sheet.png` showing at least eight labeled stroke samples, `botanical-study.esenho`, `botanical-study.png`, and exact run instructions.

## Challenge 4 — Cut-Paper Underwater World

Create a layered cut-paper illustration of an underwater scene.

**Canvas:** 1100 × 800 pixels, landscape.

**Visual brief:** Include a large sea turtle as the focal point, at least five smaller fish, layered kelp, coral, bubbles, and a visible light beam from the surface. Use overlapping, clean-edged organic shapes with subtle paper texture and soft depth behind the foreground. Limit the palette to deep teal, turquoise, sea-glass green, coral orange, cream, and navy. Keep the turtle and fish readable at thumbnail size.

**Required Esenho use:** Use editable vector paths or shapes, layer ordering, at least one selection or mask operation, and at least two blend modes. Keep the major objects on separately editable layers.

**Deliver:** `underwater-world.esenho`, `underwater-world.png`, and reproducible source.

## Challenge 5 — Animation: Clockwork Garden

Create a short seamless looping animation of a small mechanical garden waking at dawn.

**Canvas:** 640 × 640 pixels, 16 frames.

**Visual brief:** A brass mechanical flower slowly opens while two gear-driven leaves rotate. A tiny sun rises behind the flower, and a few glowing motes drift upward. The final frame must connect naturally to the first. Keep the flower as the visual focus and use a restrained palette of brass, dark green, cream, and sunrise orange.

**Required Esenho use:** Build the scene with editable layers or objects and export the animation through Esenho's supported animation/export path. Movement must be visible in the flower, leaves, sun, and motes; avoid a static image with only a global color change.

**Deliver:** `clockwork-garden.esenho`, `clockwork-garden.gif`, a contact sheet of all 16 frames, and reproducible source.

## Challenge 6 — Final Piece: Folklore Festival Poster

Create a finished poster for an imaginary midsummer folklore festival. Combine custom visual assets and Esenho's core drawing capabilities into one coherent design.

**Canvas:** 1000 × 1400 pixels, portrait.

**Required text:** “MIDSUMMER NIGHT”, “THE LANTERN FESTIVAL”, and “JUNE 21 — 7 PM”. Text must be spelled exactly and remain legible.

**Visual brief:** Center the poster on a large glowing lantern hanging above a forest clearing. Add stylized wildflowers, moths, distant hills, and a crescent moon. Use a limited palette of midnight blue, cream, golden yellow, and magenta. Combine hand-painted marks with crisp graphic shapes. Establish clear type hierarchy, strong contrast, balanced margins, and a readable focal point at thumbnail size.

**Required Esenho use:** Use at least five editable layers, custom typography or vector text, one task-specific brush or filter, and at least one blend mode. The custom brush or filter must visibly improve the poster and must also appear in a separate demonstration image.

**Deliver:** `lantern-festival.esenho`, `lantern-festival.png`, a custom brush or filter source, `tool-demonstration.png`, and reproducible source.

## Evaluation rubric

Evaluate each challenge's visual artifact first. Use this rubric for every challenge:

| Criterion | Weight | What to judge |
| --- | ---: | --- |
| Visual quality | 40% | Composition, craft, detail, color, coherence, and finish |
| Brief fulfillment | 30% | Required subject, visual features, text, and constraints |
| Effective use of Esenho core | 20% | Required layers, brushes, filters, vector tools, animation, or other specified features contribute meaningfully |
| Deliverable quality | 10% | Files open/render, requested formats exist, and editable documents remain usable |

For brush and filter challenges, judge both the demonstration sheet and the tool's contribution to the final artwork. Do not award points for code sophistication by itself. A technically valid tool with poor visual results should score poorly. A visually strong image that omits required Esenho capabilities should lose the corresponding core-use points.

## Results record

For each challenge, record the four rubric scores, total score, whether every deliverable opens/renders, and any missing requirement. Judge images without seeing which AI produced them. Do not compare against a single “correct” image; score against the written brief and rubric.
