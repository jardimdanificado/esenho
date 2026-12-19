# Exemplos do Esenho Wagnostic Core

Pilha de exemplos em C11 cobrindo todas as famílias de features de `libesenho_wagnostic.so` (`src/include/esenho_core.h`).

## Executar

```sh
cd examples/core
make run
```

Pré-requisito: `bin/core/libesenho_wagnostic.so` compilado:

```sh
cmake -S src/core -B bin/core -DCMAKE_BUILD_TYPE=Release
cmake --build bin/core -j$(nproc)
```

## Exemplos

| Arquivo | Features cobertas |
| --- | --- |
| `01_lifecycle_layers_undo.c` | Ciclo de vida, estado, superfícies, camadas (opacidade, visibilidade, blend, alpha lock, clipping, HSV, flip, ordem, duplicar, resize, merge, delete), undo/redo, color picker, flip do canvas |
| `02_brushes_strokes_curves.c` | Catálogo de pincéis, parâmetros, pressão, espaçamento, opacidade, simetria, shape/texture, `ec_stroke_ext`, forma afim, escopo de parâmetros, aliases de preset, curvas de resposta, `ec_stroke_ext_curved`, preset JSON, `ec_guide_stroke` |
| `03_filters_water_transform.c` | Catálogo de filtros, `ec_apply_filter`, difusão/secagem de água, `ec_mat3_poly_to_poly`, `ec_mat3_invert`, interpolação premultiplicada, `ec_transform_warp_rgba` (`PROJECTIVE` e `DISTORT`) |
| `04_selection_clipboard_collections.c` | Seleção (retângulo, elipse, laço, feather, wand, info), clipboard (copy/paste/info/clear), grupos de camadas, paletas de cores, catálogo de presets customizados |
| `05_guides_booleans_text_js.c` | `ec_xorwow_*`, `ec_guide_generate_fill`, `ec_guide_apply_fill_polylines`, `ec_guide_generate_fill_js`, booleanas (`ec_guide_boolean` + `ec_guide_poly_to_selection`), outlines de texto (`stb_truetype`, opcional via `argv[1]`), preview de pincel QuickJS |
| `06_io_svg_gif_project.c` | `ec_render_svg_to_rgba`, PNG save/load, camada ativa e composto, `ec_export_gif_layers`, projeto `.esenho` save/load |

Saídas geradas em `examples/core/out/`.
