# Brushes no Android

O Android compila os plugins em C pelo NDK. O mesmo fonte de um plugin pode
ser compilado para WASM. Nesse caso o host precisa reconhecer a versão da API
e montar o contexto na memória linear do módulo. O APK dispensa esse runtime.

## Presets e motores

O campo `engine` identifica o motor. Presets antigos sem motor ou com `classic`,
`default`, `dynamic` ou `mypaint` usam `parametric`. O código de pintura está em
[parametric.c](../src/plugins/brushes/parametric.c). Os presets continuam
guardando tamanho, ponta, textura, material e curvas.

Salvar um brush procedural como preset cria uma variante com `engine` igual ao
ID do plugin. `plugin_state.parameters` guarda valores por ID e `params` mantém
a representação posicional antiga. Defina `id` estável para cada parâmetro do
plugin antes de mudar o nome exibido. Na ausência de `id`, o nome é a chave.
O favorito e as curvas de `preset:<id>` são independentes de `brush:<id>`.

## Plugins C

Plugins antigos continuam usando `w_brush_render_dab`. Para processar um
segmento inteiro, declare `contextVersion` igual a `2` no JSON de
`w_brush_get_info` e exporte `w_brush_render_segment(w_brush_context_t *ctx)`.
O gerador `node scripts/generate-native-plugins.js` produz o registro nativo.

Consulte [quadro_brush_context.h](../src/include/quadro_brush_context.h) para os
campos e unidades. Confira `version`, `bytes` e `state_bytes` antes de usar o
contexto. `phase` vale 0 no início, 1 no movimento e 2 no fim. O fim pode trazer
um último deslocamento. O host zera `state` no início e preserva seus dados
durante o traço. Os ponteiros dos buffers só valem na chamada atual.

O plugin controla espaçamento, simetria, fluxo e resposta à pressão. Respeite
os limites da imagem, `w_brush_clipped` e `alpha_locked`. Informe a região
alterada com `w_brush_dirty` usando limites inclusivos. Para aleatoriedade
reproduzível use `w_brush_random`. O replay vetorial nativo de pintura guarda
a configuração do motor paramétrico. Plugins arbitrários e JS ainda não têm
replay vetorial equivalente.

## Editor de brushes JS

O editor avalia uma expressão que retorna um objeto. Cada traço tem uma
instância QuickJS e pode manter estado em `this`. `renderDab` é obrigatório.
`strokeBegin` e `strokeEnd` são opcionais e recebem os mesmos argumentos.
O exemplo aceita `{"alpha":0.6}` no campo de parâmetros JSON.

```js
({
  strokeBegin() { this.index = 0 },
  renderDab(s, x, y, radius, pressure, angle, speed, color, isEraser) {
    const r = Math.max(1, radius * pressure)
    const offset = (this.index++ % 2 ? 1 : -1) * r * 0.3
    s.fillCircle(x, y + offset, r * 0.5, color, s.params.alpha ?? 0.6)
  }
})
```

O adaptador nativo interpola as marcas e aplica simetria, opacidade, fluxo e
borracha. A prévia executa uma marca em uma superfície isolada de 200 × 140.

| Operações em `s` | Uso |
| --- | --- |
| `getPixel(x,y)`, `setPixel(x,y,color)`, `blendPixel(x,y,color,alpha)` | Cor ARGB de 32 bits e alfa de 0 a 1 |
| `fillCircle(x,y,r,color,alpha)`, `strokeLine(x0,y0,x1,y1,width,color,alpha)` | Geometria em pixels |
| `water(x,y[,value])`, `heightMap(x,y[,value])` | Leitura e escrita dos mapas de 0 a 255 |
| `tip(x,y)`, `dualTip(x,y)`, `texture(x,y)` | Amostra em coordenadas do recurso |
| `contact(x,y)`, `random()` | Contato com a superfície e aleatoriedade do motor |
| `tiltX`, `tiltY`, `distance`, `elapsed`, `dt`, `copy`, `surfaceId` | Inclinação, distância em pixels, tempos em segundos, cópia de simetria e superfície |

O JS tem acesso aos mapas e às funções da tabela. O modelo completo de
materiais e as máscaras internas de cobertura continuam em C. O runtime limita
memória a 16 MiB e usa um orçamento de 50 ms por segmento, com até dois milhões
de operações incluindo os pixels das áreas processadas. Para automação do
aplicativo, consulte a [API de scripting](android-scripting.md).

## Verificação

`make test-parametric` compara os renders com a referência anterior à extração.
`make test-native` cobre o contexto e a pintura nativa. `make test-brush-jni`
exercita os plugins e o QuickJS via JNI local. `make test-brush-curves` cobre
as curvas e a persistência dos modelos Kotlin.
