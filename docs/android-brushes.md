# Brushes no Android e no Linux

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

Na aba **Pincéis**, use **Presets** na linha **Paramétrico** para abrir sua
coleção. O seletor também fica disponível em **Completo**, ao tocar no nome
do preset. Ele usa a mesma lista compacta da biblioteca, com busca, filtro
por grupo e favoritos. Um toque aplica o preset. Com o fechamento automático
desativado, o seletor mantém os filtros e atualiza a prévia do traço ativo.
A busca geral, os favoritos e os recentes também abrem presets diretamente.

O botão **+** cria um preset com os padrões declarados pelo pincel. No menu,
**Salvar como preset** duplica os ajustes em uso e **Salvar alterações**
atualiza o preset pessoal selecionado. Os originais permanecem intactos.

Os presets pessoais ficam em `esenho_custom_presets.json` na pasta privada
do aplicativo. A importação e exportação pelo menu usam texto JSON. O pincel
de destino deve ter o mesmo ID. O JSON guarda os ajustes e as referências
às curvas, sem incluir o código JS, a biblioteca de curvas ou os arquivos de
imagem. Pontas e texturas pessoais precisam existir no catálogo local.

## Declaração do editor e dos presets

O aplicativo monta os controles e cuida da persistência. O pincel declara os
parâmetros, os grupos e os presets iniciais. Em C, use o JSON retornado por
`w_brush_get_info()` ou um arquivo `<id>.brush.json` ao lado do fonte. O gerador
substitui cada campo de primeiro nível presente nesse arquivo. A ordem de
`params` corresponde ao índice de `w_brush_set_param`. Um host que carrega
diretamente um módulo WASM precisa ler o arquivo complementar por conta própria.

Em JS, coloque a declaração na chave `$brush` do campo de parâmetros JSON.
As demais chaves continuam disponíveis em `surface.params`. Este exemplo
configura o pincel de partículas do editor JS. Para C, use o conteúdo do
objeto `$brush` diretamente na declaração do plugin.

```json
{
  "$brush": {
    "params": [
      {"id":"count", "label":"Partículas", "min":1, "max":32, "default":6, "unit":""},
      {"id":"pattern", "label":"Distribuição", "type":"select", "options":["Anel", "Disco"]}
    ],
    "editor": {
      "groups":[{"id":"basic", "label":"Traço", "controls":[1, 2, 4, 5, "color"]}]
    },
    "presets": {
      "defaults":{"size":20, "parameters":{"count":6}},
      "default":"dense",
      "items":[{"id":"dense", "name":"Anel denso", "parameters":{"count":18, "pattern":0}}]
    }
  }
}
```

`surface.params.count` e `surface.params.pattern` recebem os valores atuais.
O código do pincel define o efeito de cada parâmetro. O exemplo de partículas
já lê `count`. Para variar a distribuição, o autor precisa ler `pattern` em
`renderDab`. O campo `$brush` fica reservado ao editor.

| Campo | Interpretação |
| --- | --- |
| `type` | `slider` inteiro por padrão, `toggle` 0 ou 1, `select` com índice a partir de 0, `color` RGB inteiro de 24 bits |
| `group` | Grupo do parâmetro, `basic` por padrão. Os parâmetros aparecem após os controles compartilhados do grupo. |
| `hidden` | `true` oculta um parâmetro de plugin sem removê-lo de `params`; ausente ou `false` mantém o controle disponível. |
| `controls` | 1 tamanho, 2 opacidade, 4 fluxo, 5 espaçamento em porcentagem. Em C também há 19 suavização e 20 ponto médio. |
| Controles por nome | `surface`, `color`, `tip`, `texture`, `curves`, `dry` e `diffuse`. O renderizador precisa usar os recursos selecionados. |
| `presets.items` | Cada ID local é único dentro do pincel e não contém `:`. A chave `default` seleciona um desses IDs. |
| `presets.defaults` | Valores para um preset novo e para os campos omitidos pelos presets de fábrica. |
| Permissões em `presets` | `enabled`, `allowCreate`, `allowDuplicate` e `allowImport` começam ativos. `allowImport` controla as duas ações de JSON. |

Sem declaração, o aplicativo fornece os controles comuns e o gerenciador de
presets. Consulte [Pixel Dither](../src/plugins/brushes/pixel_dither.brush.json)
para dois presets locais de um plugin C. O [Paramétrico](../src/plugins/brushes/parametric.brush.json)
usa `source: "curated"` para manter os IDs históricos de [presets_data.js](../src/presets_data.js),
incluindo os aliases `inker` e `airbrush`. Os controles `pressureCurve` e
`realism` usam a configuração de pintura desse motor.

Use `hidden: true` para retirar do editor um parâmetro que o renderizador ainda
não usa. Preserve seu ID, posição, intervalo, padrão e setter: presets pessoais,
favoritos e aparências de guias continuam guardando seus valores. A lista de
parâmetros do motor mantém a ordem original, inclusive nas chamadas por índice.

No paramétrico, os controles disponíveis também dependem da configuração atual.
A dureza exige a ponta circular; ângulo, escala e contraste de textura exigem
textura ativa. Escalar a textura com o tamanho também se aplica à granulação.
Impasto aparece no modo de pintura, e umidade depende do modo de mistura ou da
resposta ao papel. Parâmetros sem consumo, como `taper_out`, ficam fora dos
controles disponíveis. Essa seleção vale para o painel completo, os parâmetros
rápidos, os controles fixados e os alvos de curvas, preservando os valores salvos.

Formas primitivas antigas `0`, `1` e `2`, inclusive como strings, são convertidas
em `circle`, `square` e `chisel`. O catálogo nativo usa esses nomes para selecionar
a ponta correspondente.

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
reproduzível use `w_brush_random`.

## Aparência das guias

O traço e a hachura das guias aceitam todos os motores de pincel integrados,
incluindo os procedurais em C e os pincéis JS. A captura guarda o motor,
seus parâmetros, cor, ponta, textura, curvas e semente de aleatoriedade.
Guias antigas sem um motor declarado continuam usando o paramétrico.

Para JS, a guia também guarda uma cópia do código, dos valores JSON e do
espaçamento. Editar ou excluir o pincel do catálogo não muda uma aparência
já capturada. O replay usa uma instância QuickJS isolada do pincel ativo;
`surface.random()` e `Math.random()` usam a semente guardada na aparência.
As mesmas restrições de memória e de execução do pincel normal se aplicam.
As referências a pontas e texturas pessoais continuam dependendo dos recursos
disponíveis no armazenamento local.

Pincéis que misturam, deformam ou apagam precisam de pixels para modificar.
Na prévia e na exportação, os efeitos usam uma cópia privada da camada ativa,
com as guias visíveis anteriores já pintadas na ordem da lista. Essa cópia
entra na composição normal das camadas, respeitando ordem, opacidade,
recorte e modo de mesclagem. A amostragem do pincel recebe os pixels da camada
de destino; cores que aparecem apenas em outras camadas não entram nela.
Ao aplicar à camada, o alvo também é o conteúdo da camada ativa. Uma borracha
ou um efeito de mistura pode não deixar marca em uma camada vazia.
Curvas que ativam mistura, umidade ou captura de cor durante o traço também
preparam esse fundo, mesmo quando o valor inicial do parâmetro é zero.
Para aplicar efeitos que dependem de outras guias, aplique primeiro as guias
anteriores na ordem da lista, tornando sua pintura parte da camada de destino.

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
de operações incluindo os pixels das áreas processadas.

## Verificação

`make test-parametric` compara os renders com a referência anterior à extração.
`make test-native` cobre o contexto e a pintura nativa. `make test-brush-jni`
exercita os plugins e o QuickJS via JNI local. `make test-brush-curves` cobre
as curvas e a persistência dos modelos Kotlin.
