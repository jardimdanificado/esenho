# Showcase Completo do Esenho Wagnostic Core

6 programas em C11 exercitando a capacidade real de `libesenho_wagnostic.so` — todos os **106 pincéis**, todos os **97 filtros**, todas as **10 superfícies físicas**, todos os **17 preenchimentos vetoriais**, **QuickJS** completo, **booleanas**, **tipografia TrueType**, **transformações de perspectiva**, **6 blend modes**, **clipping/alpha lock**, **curvas de resposta**, **SVG**, **GIF animado de 24 quadros** e roundtrip **`.esenho`**.

## Executar

```sh
cd examples/core
make run
```

## Programas e saídas (`examples/core/out/`)

| Programa | O que demonstra | Saídas |
| --- | --- | --- |
| `01_brush_gallery_all_106.c` | Todos os 106 pincéis com curva S (pressão+inclinação+fundo adaptativo), 10 superfícies (`ORIGINAL..WOOD`), 8 pontas e 8 texturas procedurais | `01_brush_gallery.png`, `01_surfaces_and_textures.png` |
| `02_filter_gallery_all_97.c` | Cena-mestre (aurora + sol + montanhas + impasto), todos os 97 filtros com parâmetros reais de `ec_filter_info`, 2 pipelines cinematográficos | `02_master_scene.png`, `02_all_97_filters.png`, `02_graded_master.png`, `02_watercolor_pipeline.png` |
| `03_studio_illustration_layers.c` | Ilustração `NOITE COSMICA` (1024×720): grupos aninhados, paleta, 6 blend modes, clipping, alpha lock, HSV, undo/redo, difusão de água, simetria radial 8×, curvas de resposta (`ec_stroke_ext_curved`), preset JSON, GIF breakdown e `.esenho` | `03_cosmic_night.png`, `03_layers_breakdown.gif`, `03_cosmic_night.esenho` |
| `04_selection_clipboard_transform.c` | Seleção (lasso+feather, máscara procedural stencil, wand, subtract), clipboard com alpha lock, presets customizados, cubo 3D em perspectiva (`PROJECTIVE`+`BILINEAR` vs `DISTORT`+`NEAREST`) | `04_selection_mask_lab.png`, `04_perspective_cube.png` |
| `05_guides_booleans_text_js_brushes.c` | 17 fills em estrelas/anéis even-odd, 2 padrões QuickJS (`moire` + `lissajous` + timeout guard), 4 booleanas em polígono complexo, tipografia TTF (`stb_truetype`), 2 pincéis QuickJS completos (`pigmentMix`, `realism*`, `water` map, `renderSegment`) + `ec_guide_stroke_js` | `05_all_17_fills.png`, `05_js_patterns.png`, `05_booleans.png`, `05_vector_text.png`, `05_js_brushes_showcase.png` |
| `06_animation_svg_io_showcase.c` | SVG complexo 512×512, verificação byte-a-byte PNG, GIF animado de 24 quadros com órbita/anéis afins/Lissajous/`bloom`, `.esenho` roundtrip | `06_svg_emblem.png`, `06_aurora_planet.gif`, `06_active_frame.png`, `06_animation.esenho` |
