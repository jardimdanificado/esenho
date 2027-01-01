# Esenho tutorial (compact)

Token-economic reference for Esenho scripting (**189 commands**), JS brushes, WASM brushes/filters/patterns, and built-in IDs. Full prose & param tables: `docs/esenho-tutorial.md`.

## 1. CLI, Limits & Byte Order
- Run (source): `./desktop/run.sh --script file.js [--width W] [--height H] [--timeout MS]` (or `--eval code`; defaults `1080x1920`, CLI timeout `120000ms`, UI timeout `30000ms`; sets `java.awt.headless=true`). Packaged Linux: `./Esenho/bin/Esenho`.
- Exit: `0` ok (`esenho.output(v)` JSON on stdout), `1` JS/cmd error or unhandled Promise rejection (stderr), `2` bad CLI/missing file.
- QuickJS scripting limits: `64 MiB` RAM, `512 KiB` stack, `30s` default UI timeout / `120s` default CLI timeout (configurable via `--timeout MS`). Use `esenho.batch([["cmd", args], ...])` to reduce JNI crossings.
- **COLOR BYTE ORDER (critical):**
  - `esenho.*` & JS brush `surface.*`: straight **ARGB** `0xAARRGGBB` (`A=(c>>>24)&255, R=(c>>>16)&255, G=(c>>>8)&255, B=c&255`).
  - C/WASM (`w_filter_apply`, `w_brush_render_dab`, `color` arg): straight **RGBA bytes / LE ABGR** `0xAABBGGRR` (`R=c&255, G=(c>>8)&255, B=(c>>16)&255, A=(c>>24)&255`).
- **Colors input (`esenho.*`):** `"#RRGGBB"`, `"#AARRGGBB"`, signed/unsigned 32-bit int, or `{r,g,b,a?}`.
- **Points:** stroke `[x,y,p?,tx?,ty?]` or `{x,y,pressure?,tiltX?,tiltY?}` (`p` def `0.85`); selection `[x,y]` or `{x,y}`.
- **Enums:**
  - `tool`: `BRUSH,ERASER,SMUDGE,BLEND,FILL,LASSO_FILL,EYEDROPPER,LINE,RECTANGLE,ELLIPSE,SELECT_RECT,SELECT_LASSO,SELECT_ELLIPSE,SELECT_BRUSH_MASK,SELECT_WAND,PAN,TRANSFORM,ERASE_RECTANGLE,ERASE_ELLIPSE`
  - `blendMode`: `NORMAL(0),MULTIPLY(1),SCREEN(2),OVERLAY(3),DODGE(4),ADD(5)`
  - `symmetry`: `OFF(0),MIRROR_X(1),MIRROR_Y(2),QUAD(3),RADIAL(4)`
  - `op` (selection): `REPLACE(0),ADD(1),SUB(2),INTERSECT(3)`
  - `transform.mode`: `SCALE,DISTORT,PERSPECTIVE,SKEW` | `interpolation`: `NEAREST,BILINEAR` | `handle`: `NONE,TOP_LEFT,TOP,TOP_RIGHT,RIGHT,BOTTOM_RIGHT,BOTTOM,BOTTOM_LEFT,LEFT,ROTATION,BODY`
  - `stroke.mode`: `STROKE,BRUSH_FILL,SOLID_FILL,LENS_FILTER` | `boolean.op`: `UNION,SUBTRACT,INTERSECT,EXCLUDE` | `node.type`: `CORNER,SMOOTH,SYMMETRIC,LINEAR` | `ruler.axis`: `HORIZONTAL,VERTICAL` | `export`: `PNG,JPEG/JPG,WEBP`
- **Critical gotchas:**
  - `esenho.curves.save(curve)` returns **boolean `true`**, NOT `{id}`! Pass explicit `id` if calling `curves.bind({ curveId })`.
  - `esenho.selection.feather(r)` is a **binary `0/1` box majority filter** (`r` clamped `1..16`, `src/quadro.c:3862-3889`), NOT soft alpha! `selection.fill` paints flat hard-edged/octagonal shapes. For soft glows use concentric translucent brush strokes or radial alpha via `pixels.writeRect(..., { blend: true })` (on a transparent layer or composited over `readRect`).
  - `esenho.canvas.create(w, h, bg)` paints `bg` on layer 0, leaving `activeLayer` transparent (`#00000000`) — fill your target layer explicitly before `readRect` compositing. (`esenho_jni.c` converts premultiplied `Bitmap` ↔ straight `quadro.c` RGBA cleanly at the JNI boundary.)
  - `esenho.text.addStroke` / `text.outline`: `(x, y)` is the **AWT baseline** (`top ≈ y - 0.75*size`, `bottom ≈ y + 0.22*size`); use `y = top + size * 0.78` and `text.measure` to avoid top/bottom clipping. `outline()` returns **closed double-contour glyph borders** (curve segments sampled at endpoints only), NOT single-stroke cursive centerlines (`addStroke` sets `evenOdd: true`).
  - `esenho.strokes.setPaint(id, { mode: "SOLID_FILL" })`: set `brush.setColor(c)` BEFORE `setPaint`/`apply` (captured into `appearance.color`). Passing `{ fill }` **replaces** the entire `fillConfig` (no partial merge).
  - Recorded editable strokes require native brushes; use `generateFill(id)` + `brush.stroke(poly)` for a WASM brush.
  - `esenho.jsBrush`: `brush.setSize(px)` sets **diameter**; callback `r` is `size * 0.5`. `s.strokeLine(..., w, ...)` takes full **width**; `s.fillCircle(..., r, ...)` takes **radius**. `renderSegment` gets NO auto-interpolation and NO auto-symmetry (unlike `renderDab`). Call `esenho.jsBrush.preview(id)` **once after `save()`**, never inside stroke loops (runtime errors aren't auto-rethrown, and repeated previews trigger `50ms` segment timeouts).
  - `s.pigmentMix(paint, other, t)`: Kubelka-Munk + cyan×yellow green boost; **preserves `paint`'s alpha byte** (including `0`!). Always pass opaque `0xFF...` RGB and apply alpha afterward. Blue+yellow -> green/olive; complementary pairs (blue+orange) cancel toward black.
  - JS helper math: never bit-shift hex strings (`"#FFF1C98B" >>> 16 === 0` yields pure black!). Parse hex strings to uint32 ARGB first.
  - `esenho.pixels.set/writeRect` default `blend:false`; `blend:false` copies/clears full layer & pushes undo **per call** (max `1_048_576` px/call).
  - `esenho.io.loadImageToLayer(path, true)` shrinks only if larger than canvas and **centers** at `(w/2, h/2)`.
  - Unhandled `Promise` rejections exit `1` (`UnhandledPromiseRejection: ...`). No dedicated JS filter-plugin VM (use tiled `pixels.readRect/writeRect`, `wasmFilter.applyFile`, or `filters.apply`).

## 2. `esenho.*` API (189 commands)
- **root (4 + `call`):** `call(op,args?)`, `commands() -> string[]`, `state()`, `output(value)`, `batch(ops)` (`["cmd",args]` or `{cmd,args}`)
- **canvas (10):** `info() -> {width,height,activeLayer,surface,surfaceName}`, `create(w,h,bg?)`, `resize(w,h,resample?=true) -> bool`, `cropToSelection() -> bool`, `clear()`, `flipH()`, `flipV()`, `pickColor(x,y) -> {argb,hex,r,g,b,a}`, `surface()`, `setSurface(idxOrName) -> idx`
- **layers (20):** `list()`, `active()`, `add() -> id`, `duplicate(id?) -> id`, `delete(id?)`, `select(id) -> id`, `rename(id,name)`, `clear()`, `mergeDown(id?)`, `moveUp(id?)`, `moveDown(id?)`, `setOpacity(id,0..255)`, `setVisible(id,bool)`, `setBlendMode(id,mode)`, `setAlphaLock(id,bool)`, `setClipping(id,bool)`, `flipH(id?)`, `flipV(id?)`, `adjustHsv(hue,sat%,val%)`, `drawShape(opts)` (`type`: `line{x0,y0,x1,y1,color?}`, `rect{x,y,width,height,color?,erase?}`, `circle{cx,cy,radius,color?}`, `ellipse{cx,cy,rx,ry,color?,erase?}`, `grid{step,color?}`; `rect/ellipse` also accept affine `{x0,y0,x1,y1,matrix:[9 floats]}`)
- **history (4):** `canUndo()`, `canRedo()`, `undo()`, `redo()`
- **brush (22):** `info()`, `list()`, `presets()`, `select(id) -> bool`, `selectPreset(id) -> bool`, `selectBase()`, `reset()`, `setTool(tool)`, `setColor(c)`, `setSize(px)`, `setOpacity(0..1)`, `setHardness(int)`, `setSmooth(int)`, `setSymmetry(mode)`, `setShape(name)`, `setTexture(name)`, `setParam(id,val)`, `getParam(id)`, `setPluginParam(idx,val)`, `setPressure(curve="linear",min=0,max=100)`, `stroke(pts,opts?)` (`opts:{color?,tool?,eraser?}`, returns count), `strokeLine(x0,y0,x1,y1,opts?)` (`opts:{steps?=16,pressure?=0.85,tiltX?,tiltY?,color?,tool?,eraser?}`)
- **curves (8):** `inputs() -> 21 ids`, `list()`, `bindings()`, `save({id?,name,interpolation?,points:[[x,y],...]}) -> bool`, `delete(id) -> bool`, `bind({target:{id,name,min,max,kind,options?,owner?},curveId,input?,scale?=200,repeat?=false,low?=0,high?=1,enabled?=true}) -> bool`, `unbind(targetId) -> bool`, `reset() -> bool`
  - 21 inputs: `pressure,speed,distance,time,tilt,direction,noise,pos_x,pos_y,radial_center,color_r,color_g,color_b,color_a,color_luma,stroke_progress,stroke_index,stroke_length,stroke_curvature,stroke_bounds_x,stroke_bounds_y`
- **filters (2):** `list()`, `apply(id,p1?,p2?) -> bool`
- **selection (12):** `info() -> {active,hasMask,bounds:{x,y,w,h}|null}`, `rect(x,y,w,h,op?)`, `ellipse(cx,cy,rx,ry,op?)`, `lasso(pts,op?)`, `brushMask(pts,radius,op?)`, `wand(x,y,tol?,contiguous?,op?)`, `all(op?)`, `clear()`, `invert()`, `feather(radius)`, `clearPixels()`, `fill(color?) -> bool`
- **transform (17):** `info()`, `begin(selectionOnly?=false) -> bool`, `setMode(mode)`, `setInterpolation(interp)`, `setLockAspect(bool)`, `translate(dx,dy)`, `scale(sx,sy,px?,py?)`, `rotate(deg,px?,py?)`, `moveHandle(handle,dx,dy,opts?)` (`{lockAspect?,freeCorner?}`), `flipH()`, `flipV()`, `rotate90()`, `reset()`, `center()`, `fit(margin?=0.05)`, `commit()`, `cancel()`
- **strokes:** `list()`, `get(id)`, `selected()`, `select(id|null,additive?)`, `add(strokeObj)`, `rectangle(cx,cy,w,h,opts?)`, `ellipse(cx,cy,rx,ry,opts?)`, `polygon(cx,cy,r,sides?=6,opts?)`, `star(cx,cy,outerR,innerR,pts?=5,opts?)`, `remove(id)`, `duplicate(id) -> g|null`, `rename(id,name)`, `setVisible(id,bool)`, `setLocked(id,bool)`, `setPaint(id,{mode?,fill?,appearance?,lens?})`, `generateFill(id) -> [[[x,y,p]]]`, `combine(ids,op) -> g|null`, `compound() -> g|null`, `selectArea(id,op?)`, `updateBrush(id) -> bool`, `updateSelectedBrushes() -> bool`, `evalJsPattern(id,{script?,autoClip?,timeoutMs?}) -> {polylines,error}`, `evalWasmPattern(id,{path?,wasmBase64?,autoClip?}) -> {polylines,error}`, `rulers()`, `addRuler(axis,pos)`, `removeRuler(id)`, `clearRulers()`, `nodeUpdate(id,idx,{x?,y?,pressure?,inX?,inY?,outX?,outY?,type?,moveHandles?},subPathIdx?)`, `nodeInsert(id,idx,nodeObj,subPathIdx?)`, `nodeRemove(id,idx,subPathIdx?)`, `setClosed(id,bool)`, `move(id,dx,dy)`
- **pixels (4):** `get(x,y,layerId?) -> {argb,hex,r,g,b,a}`, `set(x,y,color,{layerId?,blend?=false})`, `readRect(x,y,w,h,layerId?) -> {x,y,width,height,pixels}`, `writeRect(x,y,w,h,pixels,{layerId?,blend?=false})`
- **text (4):** `fonts() -> string[]`, `measure(text,{size?,family?,weight?,style?})`, `outline(text,opts?) -> [[[x,y]]]`, `addStroke({text,size?,family?,weight?,style?,x?,y?}) -> g|null`
- **clipboard (4):** `hasData()`, `copy()`, `cut()`, `paste()`
- **groups (9):** `list()`, `create(name?) -> {id,name}`, `rename(id,name)`, `move(id,delta)`, `moveLayer(layerId,groupId|null)`, `moveStroke(strokeId,groupId|null)`, `nest(groupId,parentId|null)`, `toggleVisible(id)`, `delete(id)`
- **palettes (6):** `list()`, `active()`, `create(name) -> palObj`, `delete(id)`, `addColor(color,paletteId?)`, `removeColor(idx,paletteId?)`
- **presets (5):** `list()`, `exportJson() -> str`, `importJson(json) -> obj`, `saveCustom(name,category?,replace?=false) -> obj`, `deleteCustom(id)`
- **jsBrush (5):** `list()`, `save({id?,title?,code?,spacing?=0.12,params?}) -> def`, `select(id)`, `delete(id)`, `preview(id) -> {ok,error}` (`200x140`)
- **wasmBrush (8):** `hasBackend()`, `list()`, `inspect(path)`, `loadFile(path,{manifest?}?) -> def`, `select(id)`, `delete(id)`, `setParam(idx,val)`, `preview(id) -> {ok,error,width,height}` (`320x88`)
- **wasmFilter (2):** `inspect(path)`, `applyFile(path,p1?,p2?) -> bool`
- **wasmPattern (2):** `inspect(path)`, `applyToStroke(id,path,{spacing?,angleDeg?,overshoot?,jitter?,seed?,autoClip?,name?}?) -> g`
- **water (2):** `dry()`, `diffuse(steps?=1)`
- **io (7):** `savePng(path)`, `saveLayerPng(path,layerId?)`, `exportImage(path,format?="PNG",quality?)`, `exportLayer(path,layerId?,format?,quality?)`, `loadImageToLayer(path,addNewLayer?=true) -> layerId`, `saveProject(path)`, `loadProject(path) -> canvasInfo`

## 3. `CUSTOM_JS` / `CUSTOM_WASM` Fill Patterns
- `fill` fields: `pattern`, `spacing(2..200,def 12)`, `angleDeg(45)`, `overshoot(-20..100,0)`, `jitter(0..1,0)`, `seed(1337)`, `customScript`, `customWasmBase64`, `customWasmName`, `autoClip(true)`.
- `CUSTOM_JS`: globals `bounds{left,top,right,bottom,width,height,cx,cy}`, `params{spacing,angle,jitter,seed}`, seeded `Math.random()`. Return `[[[x,y,p?]]]`. Limits: `350ms`, `12000` pts.
- `CUSTOM_WASM`: `w_pattern_input_t` (48 bytes: 8 floats bounds + `spacing,angle_deg,jitter,uint32 seed`). Export `int32_t w_pattern_generate(const w_pattern_input_t*, float *out_pts, int32_t max_pts, int32_t *out_counts, int32_t max_polys)`, optional `w_pattern_get_info() -> char*`, `w_wasm_heap_base() -> u32`. Limits: `8 MiB` file, `32 MiB` mem, `50e9` gas, `12000` pts.

## 4. JS Procedural Brushes (`esenho_js_brush.c`)
- `code` must be a JS **expression** evaluating to an object with `renderDab(s,x,y,r,p,angle,speed,color,isEraser)` and/or `renderSegment(s,px,py,x,y,r,p,angle,speed,color,isEraser)` (+ optional `strokeBegin/strokeEnd`). `this` persists per stroke.
- Limits: `16 MiB` RAM, `384 KiB` stack, `150ms` open, `50ms` segment, `2_000_000` ops/segment, `spacing 0.02..1.0` (min step `1.5px`).
- Declare editor sliders in `params.$brush.params`: `[{id,label,type?("slider"|"toggle"|"select"|"color"),min,max,default,unit?,options?}]`. Other keys in `params` are read via `s.params`.
- **`surface` (`s`) methods:**
  - Draw/read: `getPixel(x,y)`, `setPixel(x,y,c,a?)`, `blendPixel(x,y,c,a?)`, `fillCircle(x,y,r,c,a?,mode?,useCov?,usePig?)`, `strokeLine(x0,y0,x1,y1,w,c,a?,mode?,useCov?,usePig?)`, `blendDab(x,y,c,a?,mode?,useCov?,usePig?)`, `water(x,y,v?)`, `heightMap(x,y,v?)`, `tip(x,y)`, `dualTip(x,y)`, `texture(x,y)`, `contact(x,y)`, `clipMask(x,y)`, `random()`.
  - Realism/blend: `coverageTag/Original/Mask/Subpixel(x,y,v?)`, `mixCoverage(a,b,t)`, `applyDabBlend(mode,src,dst)`, `pigmentMix(a,b,t)`, `realismNoise(x,y,seed?)`, `realismPressure(p,curve)`, `realismCoverage(u,v,dx,dy,x,y,moisture)`, `setMaterialState(obj)`, `setRandomState(u32)`, `setStrokeHeadingDeg(deg)`.
  - Batch TypedArray: `readRect(x,y,w,h,dst?,plane?="target") -> Uint32Array` (`target,tip,dualTip,texture,original,tags,subpixels,scratch`); `writeRect(x,y,w,h,src,plane?="target",mode?="replace",useCov?,usePig?)` (`mode: replace|blend|dab|coverage|0..5`); `readMapRect(x,y,w,h,dst?,plane?="water") -> Uint8Array` (`water,height,mask,clip`); `writeMapRect(x,y,w,h,src,plane?="water")`; `snapshotToScratch(x,y,w,h)`; `readScratch/writeScratch`.
  - Props: `width,height,tipWidth/Height,dualTipWidth/Height,textureWidth/Height,scratchPixels,clipX/Y/Width/Height,hasClipMask,previousX/Y,tiltX/Y,distance,elapsed,dt,directionDeg,strokeHeadingDeg,speed,phase,pressureMilli,eraser,alphaLocked,surfaceId,copy,coverageGeneration,randomState,budgetRemaining,minStepPx,minSpacing,maxSpacing,realismEnabled,realismCoverageEnabled,params,config,materialState,realism[20]`.

## 5. WASM Plugins (`wasm3`, freestanding `wasm32`, **0 imports**)
- Compile flags: `clang --target=wasm32 -O2 -ffreestanding -nostdlib -mno-simd128 -fno-math-errno -ffp-contract=off -Wl,--no-entry -Wl,--gc-sections` + `-Wl,--export-if-defined=<sym>`. Never import libc/libm/memcpy/memset (use explicit loops).
- Limits: file `8 MiB`, stack `256 KiB`, mem `96 MiB` (brush/filter) / `32 MiB` (pattern); gas `500e6` (info/init/begin/end/param), `50e9` (dab/segment/pattern), `1e12` (filter).
- **Brush (`w_brush_render_dab`):** export `w_brush_render_dab(u32 *px, i32 cw, i32 ch, f32 cx, f32 cy, f32 r, f32 p, f32 angle_deg, f32 speed, u32 color, i32 is_eraser)` (or v2 `w_brush_render_segment(w_brush_context_t*)`), plus optional `w_brush_get_info() -> char*` (`id,title,category,spacing,minRadius,maxRadius,inputs,params,contextVersion`), `w_brush_init(w,h)`, `w_brush_set_param(idx,val)`, `w_brush_set_context(copy,tx,ty,height_map,cov)`, `w_brush_set_seed(u32)`, `w_brush_stroke_begin(x,y,p,tx,ty,c,er)`, `w_brush_stroke_end()`, `w_wasm_set_surface(i32)`, `w_wasm_heap_base() -> u32`. Omit unused `inputs` for speed.
- **Filter (`w_filter_apply`):** export `w_wasm_set_layer(u32 ptr, i32 w, i32 h)`, `w_filter_apply(i32 p1, i32 p2)`, `w_wasm_heap_base() -> u32`, optional `w_plugin_get_info() -> char*` (`title,workspaceImages(1..4,def 3),params:[{name,min,max,default,unit}]`). Memory at `heap_base`: `pixels`, `scratch1=px+w*h`, `scratch2=px+2*w*h`, `scratch3=px+3*w*h`. Use separable blur for large canvases.

## 6. Built-in IDs
- **Parametric params (`brush.setParam/getParam`, `curves.bind target.id`):** 1:size, 2:opacity, 3:hardness, 4:flow, 5:spacing, 6:angle, 7:roundness, 8:scatter, 9:tolerance, 10:smudge_strength, 11:wetness, 12:grain, 13:tex_mode, 14:shape, 15:type, 16:tex_angle, 17:tex_scale, 19:smooth, 20:midpoint, 21:tex_contrast, 22:auto_rotate, 23:velocity, 24:taper_in, 25:taper_out, 26:fade, 27:size_jitter, 28:angle_jitter, 29:opacity_jitter, 30:color_jitter, 31:dab_blend, 32:subpixel, 33:depletion, 34:color_pickup, 39:pressure_size, 40:pressure_flow, 41:tilt_angle, 42:buildup, 50:water, 51:bleed, 52:granulation, 53:fringe, 54:pigment_mode, 55:impasto, 56:drying_rate, 57:tex_scale_with_size
- **Realism params (`58..77`):** 58:realism_flexibility, 59:realism_recovery, 60:realism_bristle_count, 61:realism_bristle_spread, 62:realism_bristle_irregularity, 63:realism_size_variation, 64:realism_flow_variation, 65:realism_pigment_variation, 66:realism_variation_length, 67:realism_paper_response, 68:realism_paper_depth, 69:realism_friction, 70:realism_deposition_profile, 71:realism_deposition_strength, 72:realism_tip_wear, 73:realism_pressure_size, 74:realism_pressure_flow, 75:realism_pressure_opacity, 76:realism_pressure_deformation, 77:realism_pressure_opacity_enabled
- **Presets (78, `brush.selectPreset`):** pencil, soft_pencil, mech_pencil, blue_pencil, conte, washi_sketch, studio_inker, inker, gpen, dry_ink, fountain, brush_pen, precision_liner, solid_vector, oil_impasto, oil, acrylic, wet_acrylic, gouache, palette_knife, watercolor, watercolor_granulating, wet_on_wet_bloom, sumie_wash, marker, brush_marker, highlighter, charcoal, hard_charcoal, pastel, charcoal_soft, soft_airbrush, airbrush, hard_airbrush, spray, pixel, halftone, crosshatch, neon_glow, paper_texture, canvas_texture, sponge_fx, grunge_distress, stucco_plaster, tree_bark_brush, cracked_mud, vintage_engraving, smudge, blend, rake_blend, hard_eraser, soft_eraser, textured_eraser, tech_pen, airbrush_continuous, calligraphy_chisel_dyn, streamline_inker_dyn, charcoal_expressive_dyn, wet_acrylic_smudge, salt_bloom_wash, wood_grain, sandpaper_grit, crackle_fissure, marble_veins, denim_fabric, real_flex_ink, real_sable_wash, real_dry_bristle, real_conte_relief, real_charcoal_worn, real_edge_marker, real_split_nib, real_organic_gouache, curves_ink_s, curves_distance_ribbon, curves_speed_dry, curves_tilt_charcoal, curves_time_airbrush
- **Native/Studio/WASM brushes (106, `brush.select`; only `parametric` is v2 segment, rest v1 dab):** aurora_borealis, ballpoint_pen, bioluminescence_jellyfish, biomimetic_gecko_setae, blending_stump, bristle_oil, calligraphy_cap, calligraphy_ribbon, caustic_water_sunlight, cellular_automata_brians_brain, charcoal_chalk, chisel_marker, chromatic_holo_warp, colored_pencil, crystal_birefringence_calcite, crystal_growth_dendrite, dip_pen, double_load, dragon_scale_armor, dry_flat_brush, dry_marker, drying_pigment, electric_discharge_kirlian, fat_cap, felt_marker, ferroelectric_domain_walls, ferrofluid_magnetic, fiber_optic_strands, fluid_smoke_swirl, fountain_pen, fractal_lightning, glitch_datamosh_matrix, gouache_flat, graphite_grade, graphite_pencil, graphite_side, gravitational_lens_einstein, gravity_drip, height_relief, holographic_interference, holographic_stereogram, impasto_knife, impasto_oil, iridescent_soap_bubble, kneaded_eraser, lichen_symbiosis, liquid_mercury_chrome, liquify_warp, magma_crust_tectonic, magnetohydrodynamic_dynamo, metamaterial_invisibility, meteor_shower_bolide, moire_interference_silk, mycelium_hyphae, nebula_stellar_birth, neon_cyber_circuit, neon_glow, origami_kaleido, parametric, particle_spray, peacock_feather_barbules, pixel_dither, plasma_ball_arc, poster_marker, powder_pastel, prismatic_refract_kaleidoscope, quantum_chroma_tunnel, quantum_probability_cloud, radioactive_cloud_chamber, reaction_diffusion, rollerball_pen, sand_dune_ripples, sand_sim, sign_painter, skinny_cap, slime_mold_physarum, smoke_ring_vortex, soft_pastel, solar_flare_prominence, sonoluminescence_bubble, soundwave_cymatics, studio_airbrush, sumi_ink, superfluid_helium_vortices, supernova_shockwave, thermal_pyro, topographic_contour_isolines, voronoi_mosaic, watercolor_bleed, wax_crayon, worn_crayon, xray_radiography_bone, rigger, filbert, natural_fan, worn_flat, pinstriping, rake_brush, mop_brush, splatter_brush, silverpoint, technical_pen, sea_sponge, screen_squeegee, oil_stick, pigment_putty
- **Filters (97, `filters.apply`):** anamorphic, bilateral, black_point, bleach_bypass, bloom, blur, brightness, brushed_metal, channel_mixer, chromatic, cmyk_print, color_balance, colorize, contour_map, contrast, crackle, cross_process, crosshatch, cyanotype, diffraction_star, dither, duotone, edge, emboss, engraving, exposure, fade, film_grain, fisheye, fog, frosted_glass, gamma, glitch, grayscale, halation, halftone_dot, high_pass, highlights, impasto_lighting, ink_bleed, invert, iridescence, kaleidoscope, kuwahara, lens_flare, lenticular, light_leak, lith_print, marble, maximum, median, minimum, mirror, moire, motion_blur, night_vision, noise, oil_paint, oxidized_copper, pencil, photocopy, pigment_granulation, pinch, pixel_sort, pixelate, posterize, prism, radial_blur, rain_glass, ripple, risograph, rust, saturation, scanline, sepia, shadows, sharpen, slit_scan, solarize, split_tone, stained_glass, swirl, temperature, thermal, threshold, tilt_shift, tint, underwater, unsharp_mask, vibrance, vignette, water_foam, watercolor_paper, wave, weave, white_point, zoom_blur
- **Fill patterns (19):** PARALLEL, CROSSHATCH, TRIPLE_HATCH, DIAMOND_HATCH, CONTOUR_INSET, CONTOUR_OUTLINE, CONCENTRIC_CIRCLES, RADIAL_RAYS, BRICK_GRID, DOT_GRID, CROSS_STIPPLE, ORGANIC_WEAVE, STIPPLING, SCRIBBLE, ZIGZAG, WAVY_FLOW, SPIRAL, CUSTOM_JS, CUSTOM_WASM
- **Tip shapes (21):** bristle, calligraphy, charcoal, charcoal_tip, chisel, circle, cloud, dagger, diamond, dry_brush, fan, oval, pixel, rake, soft, soft_round, splatter, square, star, stipple, triangle
- **Grain textures (24):** bark, canvas, charcoal_tooth, cracked_earth, crackle, crosshatch_fine, denim, dry_scrape, engraving_lines, grunge, linen, manga_dots, marble, paper, pastel_board, rough_plaster, salt_bloom, sandpaper, spatter_drops, sponge, stipple_noise, washi, watercolor, wood
- **Surfaces (10):** 0:ORIGINAL, 1:BRISTOL, 2:SULFITE, 3:KRAFT, 4:NEWSPRINT, 5:PASTEL_PAPER, 6:COTTON, 7:LINEN, 8:CARDBOARD, 9:WOOD
- **Palettes (5):** classic, skin, cyberpunk, pastel, manga
- **Curves (9):** curve_linear, curve_soft, curve_firm, curve_s, curve_pulse, curve_wave, curve_steps, curve_valley, curve_inverse
- **Stroke behavior presets (6):** stroke:builtin:sketch, stroke:builtin:outline, stroke:builtin:uniform, stroke:builtin:tips, stroke:builtin:speed, stroke:builtin:closed

## 7. Verified Micro-Recipes
### Safe color parsing, baseline text & soft radial glow (no `selection.feather`)
```js
function parseArgb(c) {
  if (typeof c === "number") return c >>> 0;
  if (typeof c === "string") {
    const h = c.replace(/^#/, "");
    return (h.length === 6 ? (0xff000000 | parseInt(h, 16)) : parseInt(h, 16)) >>> 0;
  }
  return (((c.a ?? 255) << 24) | (c.r << 16) | (c.g << 8) | c.b) >>> 0;
}
function drawLabel(text, x, topY, size, color, align = "left") {
  const w = align === "left" ? 0 : esenho.text.measure(text, { size });
  const lx = align === "center" ? x - w * 0.5 : align === "right" ? x - w : x;
  const g = esenho.text.addStroke({ text, size, x: lx, y: topY + size * 0.78 });
  esenho.brush.setColor(color);
  esenho.strokes.setPaint(g.id, { mode: "SOLID_FILL" });
// Stroke creation and edits update the recorded operation automatically.
}
function paintRadialGlow(layerId, cx, cy, rad, color, maxA = 0.85) {
  const { width: cw, height: ch } = esenho.canvas.info();
  const c = parseArgb(color), sr = (c >>> 16) & 255, sg = (c >>> 8) & 255, sb = c & 255;
  const x0 = Math.max(0, Math.floor(cx - rad)), y0 = Math.max(0, Math.floor(cy - rad));
  const x1 = Math.min(cw, Math.ceil(cx + rad)), y1 = Math.min(ch, Math.ceil(cy + rad));
  const w = x1 - x0, th = Math.max(1, Math.floor(131072 / Math.max(1, w)));
  for (let y = y0; y < y1; y += th) {
    const hh = Math.min(th, y1 - y), arr = esenho.pixels.readRect(x0, y, w, hh, layerId).pixels;
    for (let row = 0; row < hh; row++) for (let col = 0; col < w; col++) {
      const d = Math.hypot(x0 + col - cx, y + row - cy) / rad;
      if (d >= 1) continue;
      const t = (1 - d) * (1 - d) * maxA, i = row * w + col, dp = arr[i] >>> 0;
      const dr = (dp >>> 16) & 255, dg = (dp >>> 8) & 255, db = dp & 255;
      const nr = Math.round(dr + (sr - dr) * t), ng = Math.round(dg + (sg - dg) * t), nb = Math.round(db + (sb - db) * t);
      arr[i] = (0xff000000 | (nr << 16) | (ng << 8) | nb) >>> 0;
    }
    esenho.pixels.writeRect(x0, y, w, hh, arr, { layerId, blend: true });
  }
}
```
### `jsBrush` watercolor core (`"water"` read-back, world granulation, opaque `pigmentMix`)
```js
renderSegment(s, px, py, x, y, r, p, angle, speed, color, er) {
  const side = Math.max(8, Math.min(48, Math.ceil(r * 2.2))), rr = side * 0.5;
  const steps = Math.max(1, Math.min(10, Math.ceil(Math.hypot(x - px, y - py) / Math.max(3, r * 0.6))));
  const srcOp = (0xff000000 | (color & 0xffffff)) >>> 0;
  for (let k = 1; k <= steps; k++) {
    const t = k / steps, sx = px + (x - px) * t, sy = py + (y - py) * t;
    const x0 = Math.floor(sx - rr), y0 = Math.floor(sy - rr);
    const buf = s.readRect(x0, y0, side, side), wat = s.readMapRect(x0, y0, side, side, null, "water");
    for (let row = 0; row < side; row++) for (let col = 0; col < side; col++) {
      const d = Math.hypot(col + 0.5 - rr, row + 0.5 - rr) / rr;
      if (d > 1) continue;
      const i = row * side + col, dst = buf[i] >>> 0, da = (dst >>> 24) & 255;
      if (er) {
        const na = Math.round(da * (1 - (1 - d * d) * 0.45));
        buf[i] = na ? (((na << 24) | (dst & 0xffffff)) >>> 0) : 0; wat[i] = Math.round(wat[i] * 0.65); continue;
      }
      const isWet = wat[i] > 20, g = 0.8 + s.realismNoise((x0 + col) * 0.08, (y0 + row) * 0.08) * 0.4;
      const rim = !isWet && d > 0.72 ? 1.35 : 1.0, cov = Math.min(1, (1 - d * d * (isWet ? 0.45 : 0.85)) * (0.22 + 0.35 * p) * g);
      const rgb = (da > 0 ? s.pigmentMix((0xff000000 | (dst & 0xffffff)) >>> 0, srcOp, Math.min(0.8, cov * 0.85)) : srcOp) & 0xffffff;
      const sa = Math.min(255, Math.round(cov * rim * (isWet ? 95 : 135))), oa = Math.min(255, da + Math.round((255 - da) * sa / 255));
      const f = oa ? (sa / oa) : 0, dr = (dst >>> 16) & 255, dg = (dst >>> 8) & 255, db = dst & 255;
      const nr = Math.round(dr + (((rgb >>> 16) & 255) - dr) * f), ng = Math.round(dg + (((rgb >>> 8) & 255) - dg) * f), nb = Math.round(db + ((rgb & 255) - db) * f);
      buf[i] = ((oa << 24) | (nr << 16) | (ng << 8) | nb) >>> 0;
      wat[i] = Math.max(wat[i], Math.round(180 * (1 - d * 0.35)));
    }
    s.writeRect(x0, y0, side, side, buf, "target", "replace"); s.writeMapRect(x0, y0, side, side, wat, "water");
  }
}
```
### `jsBrush` impasto core (`heightMap` `dh/dx,dh/dy` lighting + leading-edge `this.carry` smear)
```js
strokeBegin(s, x, y, r, p, a, sp, c) { this.carry = (0xff000000 | (c & 0xffffff)) >>> 0; this.loaded = false; },
renderSegment(s, px, py, x, y, r, p, angle, speed, color, er) {
  const rad = angle * Math.PI / 180, tx = Math.cos(rad), ty = Math.sin(rad), nx = -ty, ny = tx;
  const side = Math.max(10, Math.min(48, Math.ceil(r * 2.2))), rr = side * 0.5;
  const x0 = Math.floor(x - rr), y0 = Math.floor(y - rr);
  const buf = s.readRect(x0, y0, side, side), hm = s.readMapRect(x0, y0, side, side, null, "height");
  const pick = (s.params.pickup ?? 70) * 0.01;
  const ahead = s.getPixel(Math.round(x + tx * Math.max(2, r * 0.25)), Math.round(y + ty * Math.max(2, r * 0.25)));
  if (!er && (ahead >>> 24) > 30) {
    const op = (0xff000000 | (ahead & 0xffffff)) >>> 0;
    this.carry = this.loaded ? s.pigmentMix(this.carry, op, pick * 0.65) : op;
    this.loaded = true;
  } else if (!er) {
    this.carry = s.pigmentMix(this.carry, (0xff000000 | (color & 0xffffff)) >>> 0, 0.08);
  }
  const base = this.loaded ? s.pigmentMix((0xff000000 | (color & 0xffffff)) >>> 0, this.carry, pick * 0.85) : (0xff000000 | (color & 0xffffff)) >>> 0;
  const rel = (s.params.relief ?? 75) * 0.01, ridges = s.params.ridgeCount ?? 8;
  for (let row = 0; row < side; row++) for (let col = 0; col < side; col++) {
    const u = (col + 0.5 - rr) * tx + (row + 0.5 - rr) * ty, v = (col + 0.5 - rr) * nx + (row + 0.5 - rr) * ny;
    if (Math.abs(v) > r * 0.9 || Math.abs(u) > Math.max(3, r * 0.35)) continue;
    const i = row * side + col;
    if (er) { hm[i] = Math.round(hm[i] * 0.25); buf[i] = 0; continue; }
    hm[i] = Math.max(hm[i], Math.min(255, Math.round((130 + 100 * Math.cos(v / r * Math.PI * ridges)) * rel)));
  }
  for (let row = 1; row < side - 1; row++) for (let col = 1; col < side - 1; col++) {
    const u = (col + 0.5 - rr) * tx + (row + 0.5 - rr) * ty, v = (col + 0.5 - rr) * nx + (row + 0.5 - rr) * ny;
    if (er || Math.abs(v) > r * 0.9 || Math.abs(u) > Math.max(3, r * 0.35)) continue;
    const i = row * side + col, sh = Math.round(((hm[i - 1] - hm[i + 1]) + (hm[i - side] - hm[i + side])) * 0.35 * rel);
    const rr0 = Math.max(0, Math.min(255, ((base >>> 16) & 255) + sh)), gg0 = Math.max(0, Math.min(255, ((base >>> 8) & 255) + sh)), bb0 = Math.max(0, Math.min(255, (base & 255) + sh));
    buf[i] = ((0xff << 24) | (rr0 << 16) | (gg0 << 8) | bb0) >>> 0;
  }
  s.writeRect(x0, y0, side, side, buf, "target", "replace"); s.writeMapRect(x0, y0, side, side, hm, "height");
}
```
