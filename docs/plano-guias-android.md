# Evolução das guias no Esenho para Android

As caixas marcadas indicam recursos implementados. A validação no aparelho fica registrada separadamente.

O artista escolhe um pincel, ativa **Renderizar** e desenha com **Traço vetorial**. Ao levantar a caneta, pode corrigir a curva e afinar as pontas. Ao esconder os nós, vê a pintura que vai exportar. A guia continua disponível para orientar o desenho e para aplicar o traço na camada ativa.

O trabalho fica nas guias, no canvas e nos controles existentes. Ficam fora do escopo outro aplicativo, espaço de trabalho, tipo de camada, pilha de efeitos e rigging.

## Ordem de entrega

| Etapa | Primeiro resultado que o artista pode testar | Depende de |
| --- | --- | --- |
| 1. Aparência | Mover uma curva pintada, reabrir o projeto e exportar a imagem | Guias existentes |
| 2. Pincel | Ajustar o último traço sem perder o gesto original | Captura do gesto antes de simplificar |
| 3. Edição local | Corrigir um trecho com a caneta sem mover nó por nó | Geometria e pressão da etapa 2 |
| 4. Uso diário | Reutilizar ajustes e editar várias guias de uma vez | Propriedades definidas nas etapas anteriores |

Cada etapa entrega um fluxo utilizável. A primeira versão para avaliação termina em **1A**. Os padrões abaixo são propostas para testar no aparelho.

## 1. Aparência própria

### 1A. Uma pincelada visível do desenho à exportação

- [x] Ativar **Renderizar traço** nos parâmetros da guia ou no inspetor de camadas. Na ferramenta Traço, **Renderizar novos traços** usa a aparência do pincel atual. Ambas as opções começam desligadas.
- [x] Guardar os parâmetros, curvas, referências de ponta e textura, cor, tamanho, opacidade, fluxo e semente do pincel paramétrico. **Atualizar do pincel atual** substitui essa cópia explicitamente. Imagens personalizadas ainda dependem dos arquivos locais do dispositivo.
- [x] Renderizar em uma superfície isolada. Reutilizar a amostragem da curva e as métricas de progresso, comprimento e curvatura.
- [x] Compor as aparências visíveis acima da pintura raster, na ordem das guias, respeitando a visibilidade das pastas. Compartilhar a composição entre tela e exportação de imagem. Manter nós, alças, linhas auxiliares e prévia técnica de hachura exclusivos da tela.
- [x] Separar **ocultar linhas e nós**, **desligar aparência** e **ocultar objeto**. A primeira opção limpa a tela, a segunda preserva a guia de construção e a terceira esconde ambas as partes.
- [x] Salvar os campos opcionais no projeto, duplicar com aparência independente e registrar uma ação por edição concluída. Os controles de tamanho, opacidade e fluxo confirmam o valor ao soltar.
- [x] Preservar **Aplicar na camada** com o pincel atual nas guias comuns. Para uma guia renderizada, aplicar a aparência guardada e desligar sua renderização após sucesso, mantendo a guia editável. Desfazer restaura pixels e aparência juntos.

O teste `strokeAllBrushesTest` do editor desktop compara os pixels de uma pincelada paramétrica com os da aplicação raster. Também cobre mudança do pincel global, deslocamento, reabertura, PNG, duplicação, visibilidade, bloqueio de alfa e desfazer/refazer. A interação com caneta e o consumo de memória em documentos grandes ainda precisam de validação em aparelho Android.

**Teste de entrega.** Desenhar um traço semitransparente, trocar o pincel global, mover um nó, ocultar auxiliares, salvar, reabrir e exportar em PNG. Conferir cor, textura, transparência e ausência do traço antigo. Aplicar sobre uma camada transparente no topo e desfazer. A opacidade deve permanecer igual, sem traço duplicado. Em camadas inferiores, vale a ordem de composição da camada de destino.

### 1B. Ampliar as aparências

- [x] Incluir preenchimento sólido e hachura com os padrões existentes. O sólido usa cor e opacidade. A hachura usa o pincel guardado e permite ajustar espaçamento, ângulo e variação, sortear uma semente e recortar a tinta nas bordas e nos vazados.
- [x] Adicionar **Inverter direção** e **Escalar espessura** ao traço e à hachura. As duas opções começam desligadas. A escala usa a média geométrica dos fatores horizontal e vertical ou o único eixo disponível em linhas retas horizontais e verticais. Transformar parte dos nós mantém a espessura. Ao continuar pela primeira ponta, a caneta e o traço livre preservam a ordem dos nós anteriores.
- [x] Manter borracha, smudge e lente como operações aplicadas à camada. Indicar a limitação de captura para pincéis não paramétricos e manter disponível a aplicação comum. O preenchimento sólido independe do pincel ativo.

O teste `strokeAllBrushesTest` gerou imagens dos 18 padrões e comparou os pixels antes e depois de aplicar um sólido e uma hachura com vazados. Também verificou recorte das pontas, semente fixa em fórmulas com `Math.random()`, duplicação, reabertura, inversão de um traço afilado, continuação pelas duas ferramentas, cancelamento e histórico. A avaliação de pincéis de plugins C e JS e os testes com caneta física continuam pendentes.

**Teste de entrega.** Duplicar uma hachura, editar a cópia e reabrir o projeto. O original mantém a mesma distribuição e continua editável.

## 2. Pincel de guias e ajuste do último traço

### 2A. Preservar o gesto e controlar a curva

- [x] Guardar posição, tempo relativo e pressão antes da estabilização e do descarte por distância, incluindo as amostras históricas do Android e o ponto de soltura. Salvar encaixes, ajustes e nós Bézier separadamente do gesto original.
- [x] Separar estabilização durante o gesto de suavização final. Manter tensão, espaçamento manual e fechamento automático. Acrescentar simplificação, amostragem adaptativa, preservação de cantos e correção das extremidades.
- [x] Preservar mudanças de pressão mesmo em trechos retos com poucos nós. Usar distância ao longo da curva para relacionar pressão e geometria.
- [x] Oferecer **Ajustar último traço** no popup **Traço**. A prévia mostra a curva e a quantidade de nós. Confirmar registra uma edição. Cancelar ou fechar descarta a prévia. **Usar como padrão** altera os próximos traços da sessão.
- [x] Após edição manual de nós, usar a geometria editada nas correções seguintes. **Retomar gesto original** permite recuperar as amostras anteriores à edição. Guias antigas de contorno único usam a curva existente.

O teste `strokeSourceTest` cobre uma reta com pico de pressão reduzida a dois nós, cantos, curvas curtas, prévia, cancelamento, histórico, edição de nós, recuperação do gesto, continuação e reabertura. A captura em lote do Android e a resposta durante o ajuste de curvas longas ainda precisam de validação com caneta física.

**Teste de entrega.** Desenhar uma linha com canto, uma curva curta e uma reta com pico de pressão. Aumentar a simplificação, voltar ao valor inicial e comparar com a primeira versão, inclusive após reabrir. Mover um nó e conferir que ajustar a espessura preserva essa correção.

### 2B. Pressão, pontas e continuidade

- [x] Oferecer pressão real, fixa ou simulada por velocidade, com mínimo, máximo, influência, inversão e suavização independente. Reaproveitar as curvas dinâmicas do pincel e evitar aplicar a mesma resposta à pressão duas vezes.
- [x] Controlar comprimento e intensidade do afinamento em cada ponta. Oferecer perfis natural, uniforme, crescente, decrescente, duas pontas e centro fino. Em contornos fechados, desativar o afinamento das extremidades.
- [x] Oferecer **Novo traço** e **Continuar** com tolerância de união em unidades de tela, indicação da extremidade candidata e preferência lembrada. Preservar o comportamento atual de continuação como padrão inicial. Em **Novo traço**, nunca unir por proximidade.
- [x] Mostrar a prévia do pincel durante o gesto. Na soltura, atualizar a curva final sem duplicar a última marca. Permitir ocultar os auxiliares durante o desenho.

O perfil **Uniforme** desliga a resposta simples de tamanho à pressão, preservando pressão para fluxo e opacidade e as curvas explícitas do pincel. Os comprimentos de afinamento são frações do traço completo e permanecem independentes quando as regiões das pontas se sobrepõem.

O teste `strokeInputDynamicsTest` cobre pressão fixa, velocidade, limites, inversão e suavização; preservação das amostras ao trocar perfis; edição manual de nós, reabertura e aplicação na camada. Compara a prévia com o resultado da soltura, verifica cancelamento, continuação por ambas as pontas e separação de novos traços em zoom de 0,5 e 4. Também compara os pixels do perfil uniforme na guia e na camada, convertendo o formato de alfa, e verifica que a pressão do pincel volta ao estado anterior após a aplicação.

O comando `./desktop/run.sh --stroke-ui-test` abre o editor Kotlin Desktop e usa eventos de mouse para desenhar, abrir o popup e alterar pressão e perfil. Os controles são localizados pela árvore de acessibilidade; cancelamento, confirmação e desfazer são verificados em janelas de 1440 e 560 pixels de largura. Capturas ficam em `desktop/build/ui-stroke-*.png`. Em 15/12/2026 passaram esse teste, `--smoke-test`, `make test-brush-curves`, `make test-brush-jni` e `:app:assembleDebug`. A interação com caneta e dedo no Android e o desempenho da prévia em traços longos continuam pendentes de validação em aparelho.

**Teste de entrega.** Desenhar hachuras próximas em dois níveis de zoom, continuar uma curva por cada ponta e testar o afinamento em linhas curtas. Repetir com caneta e dedo. Verificar que a troca de perfil preserva a pressão gravada.

## 3. Edição artística local

Usar a seleção existente para delimitar as guias afetadas. Começar com uma guia selecionada. Compartilhar raio, intensidade e influência da pressão entre as ferramentas em que esses controles fizerem sentido.

- [x] **Suavizar e simplificar** apenas dentro da região pincelada, preservando os limites e os cantos protegidos. Entrega 3A descrita abaixo.
- [x] **Espessura** para engrossar e afinar localmente, mantendo a pressão original e a trajetória. Entrega 3B descrita abaixo.
- [x] **Empurrar** para deslocar nós e alças com influência decrescente até a borda do pincel. Entrega 3C descrita abaixo.
- [x] **Redesenhar trecho**, inicialmente em traços abertos, para substituir o intervalo entre dois pontos da mesma curva. Destacar o trecho antes de confirmar e preservar o restante. Entrega 3D descrita abaixo.
- [x] **Cortar e unir** para remover um intervalo ou ligar extremidades abertas. Preservar a aparência nas partes cortadas. Se duas guias tiverem aparências diferentes, mostrar qual será usada antes da união. Entrega 3E descrita abaixo.

**Teste de entrega.** Corrigir uma curva ao lado de outra, cortar um contorno fechado e unir dois segmentos. Conferir que guias vizinhas e bloqueadas permanecem intactas. Cancelar e desfazer cada gesto, verificando alças, pressão e aparência.

### 3A. Refino local entregue

A ferramenta **Refinar**, na barra existente, oferece Suavizar e Simplificar com raio em dp, intensidade, influência da pressão e proteção de cantos. Atua em exatamente uma guia selecionada, visível, desbloqueada e com contorno único; aceita contornos abertos e fechados. O cursor mantém o tamanho na tela ao trocar o zoom e permanece visível com as linhas e os nós ocultos.

A suavização desloca âncoras e suas alças juntas, preservando os tipos dos nós e as extremidades abertas. A simplificação remove nós apenas quando as curvas e suas alças cabem numa faixa estreita em torno do segmento resultante; preserva ao menos três nós nos contornos fechados. Curvas com alças afastadas do segmento são conservadas. Ambas exigem que os dois segmentos envolvidos, incluindo os pontos de controle, caibam inteiramente no pincel. Por isso, regiões com nós muito espaçados podem exigir raio maior.

Durante o gesto, a pintura e as linhas usam uma prévia; a geometria do documento só muda ao soltar, em uma única ação de desfazer. Cancelar ou trocar de ferramenta descarta a prévia. As amostras de pressão e a aparência são conservadas; em guias antigas com pressão variável nos nós, uma fonte de pressão é capturada antes da simplificação. A exportação usa a guia confirmada.

O teste `strokeRefinementTest`, executado por `./desktop/run.sh --smoke-test`, verifica isolamento da seleção, limites do pincel, cantos, alças simétricas, pressão, cancelamento, desfazer/refazer, serialização, contornos fechados, intensidade zero e equivalência de zoom e de eventos agrupados. O comando `./desktop/run.sh --stroke-ui-test` exercita suavização e redução de nós com eventos de mouse no Kotlin Desktop, em janelas de 1440 e 560 pixels. Capturas ficam em `desktop/build/ui-stroke-refine-*.png`. Em 15/12/2026 passaram esses testes e `:app:assembleDebug`. Caneta e dedo no Android e desempenho em guias longas continuam pendentes de validação em aparelho.

### 3B. Espessura local entregue

O popup **Refino local** inclui Engrossar e Afinar, compartilhando raio, intensidade e influência da pressão. Atua em uma guia selecionada, visível, desbloqueada, no modo Traço e com contorno único. Aceita duas âncoras, extremidades abertas e contornos fechados. A pressão do gesto controla a intensidade quando habilitada; a trajetória, as alças, a aparência e a pressão gravada da guia são preservadas.

A correção é um perfil de tamanho ao longo do comprimento da guia, salvo separadamente dos nós e das amostras originais. Tem influência decrescente até a borda do pincel. Na intensidade máxima, uma passagem dobra ou reduz à metade o tamanho na região central; novos gestos acumulam o efeito entre 10% e 400% do tamanho original. A renderização respeita os limites do tamanho do pincel. A prévia usa o perfil sem alterar o documento, cancelar o descarta e soltar registra uma única ação de desfazer. A exportação usa apenas alterações confirmadas.

O perfil é aplicado depois das curvas de tamanho e dos perfis de pontas, tanto na pintura da guia quanto na aplicação na camada. Pontos extras de renderização preservam correções estreitas em zoom alto. Inverter a direção da pintura conserva a correção no mesmo trecho da guia. Continuar por qualquer ponta remapeia o perfil para o trecho existente e faz a extensão retornar à espessura natural. Projetos antigos sem esse campo continuam usando espessura natural.

O teste `strokeWidthTest`, incluído em `--smoke-test`, verifica pixels, pressão independente, nós intactos, isolamento da seleção, cancelamento, desfazer/refazer, reabertura do projeto, limites, contorno fechado, zoom, raio pequeno, inversão de direção, continuação e equivalência com a aplicação na camada. `--stroke-ui-test` verifica Engrossar e Afinar com eventos de mouse em janelas de 1440 e 560 pixels; capturas em `desktop/build/ui-stroke-width-*.png`. Em 15/12/2026 passaram os testes do motor, a interface Kotlin Desktop e a compilação Android com `:app:assembleDebug`. Caneta e dedo em aparelho e desempenho em guias longas continuam pendentes.

### 3C. Empurrar entregue

O popup **Refino local** oferece Empurrar com os mesmos controles de raio, intensidade, influência da pressão e proteção de cantos. Arrastar desloca âncoras e suas duas alças na direção do gesto, com força decrescente até a borda. Preserva quantidade e tipos dos nós, pressão gravada, aparência e perfil de espessura. Aceita uma guia selecionada, visível, desbloqueada e com contorno único, incluindo extremidades abertas com apenas duas âncoras. A proteção de cantos também alcança a emenda dos contornos fechados.

O gesto avança em passos de distância fixa no espaço da tela, conservando a sobra entre eventos; atualizar a prévia ou manter a caneta parada não acumula deslocamento. Cada alteração exige que os segmentos vizinhos e seus pontos de controle, antes e depois, caibam no mesmo círculo visitado pelo pincel. Isso preserva a geometria fora da região tocada, mas pode exigir raio maior em guias com âncoras ou alças muito distantes. Durante o arraste, apenas a prévia muda; soltar registra uma ação de desfazer. Cancelar ou trocar de ferramenta descarta a prévia, e a exportação usa a geometria confirmada.

O teste `strokePushTest`, incluído em `--smoke-test`, verifica direção, queda da força, limites da região, alças simétricas, pressão e espessura preservadas, seleção indisponível, cancelamento, intensidade zero, desfazer/refazer, reabertura de projeto, pixels da prévia e exportação, zoom e equivalência de eventos densos ou esparsos. `--stroke-ui-test` exercita o controle Empurrar e o arraste com eventos de mouse em janelas de 1440 e 560 pixels; capturas em `desktop/build/ui-stroke-push-*.png`. Em 15/12/2026 passaram o smoke test, a interface Kotlin Desktop e a compilação Android com `:app:assembleDebug`. Caneta e dedo no Android e desempenho em guias longas continuam pendentes de validação em aparelho.

### 3D. Redesenho de trecho em traços abertos

O popup **Refino local** oferece Redesenhar. O artista começa perto de um ponto da curva, desenha a correção e termina perto de outro ponto da mesma guia. O controle **Encaixe** define a tolerância em dp; intensidade, influência da pressão e proteção de cantos ficam ocultas nesse modo. Atua em um traço aberto selecionado, visível, desbloqueado e com contorno único, inclusive quando há apenas duas âncoras. Contornos fechados ficam para uma ampliação posterior.

Os dois encaixes podem ficar no meio de segmentos Bézier. A divisão conserva exatamente a geometria das partes externas e suas alças; apenas o intervalo destacado é substituído pelo gesto ajustado com o algoritmo de curva existente. É possível desenhar em ambos os sentidos. A curva candidata aparece na pintura, o trecho antigo fica destacado em azul e a nova trajetória, em vermelho, inclusive com os auxiliares ocultos. Ao soltar, os botões **Confirmar trecho** e **Cancelar trecho** aparecem na barra. A exportação e o projeto continuam usando a guia confirmada até a aceitação. Confirmar registra uma ação de desfazer; cancelar, trocar de ferramenta, trocar a seleção ou usar desfazer durante a prévia a descarta.

O gesto original, sua pressão e seus ajustes continuam disponíveis nos dados anteriores do traço. A fonte editada remapeia as amostras e interpola a pressão nos dois encaixes; a pressão da caneta usada para corrigir não substitui a gravada. As dinâmicas permanecem configuradas, incluindo velocidade e suavização, que são recalculadas sobre essa fonte editada. O perfil de espessura local é remapeado para conservar os trechos externos e acompanhar o comprimento da substituição. O formato de projeto permanece o existente, sem novos campos.

O teste `strokeRedrawTest`, incluído em `--smoke-test`, verifica cortes dentro de um único Bézier, conservação das partes externas, pressão e espessura local, prévia isolada da exportação, confirmação, cancelamento, seleção indisponível, direção, zoom, eventos densos ou esparsos, desfazer/refazer e reabertura do projeto. `--stroke-ui-test` exercita o redesenho e os dois botões com eventos reais de mouse em janelas de 1440 e 560 pixels; capturas em `desktop/build/ui-stroke-redraw-*.png`. Em 15/12/2026 passaram o smoke test, a interface Kotlin Desktop e a compilação Android com `:app:assembleDebug`. Caneta e dedo em aparelho Android e desempenho em curvas longas continuam pendentes de validação.

### 3E. Cortar e unir pontas

O popup **Refino local** inclui Cortar e Unir pontas, com tolerância de **Encaixe** em dp. Cortar atua em uma guia selecionada, visível, desbloqueada, no modo Traço e com contorno único. Arrastar entre dois pontos marca o intervalo a remover, inclusive no interior de um segmento Bézier. Em traços abertos, restam uma ou duas guias; selecionar o traço inteiro permite removê-lo. Em contornos fechados, é removido o menor arco e o restante vira um traço aberto, inclusive quando o corte atravessa a emenda original. Os segmentos preservados mantêm exatamente sua geometria e suas alças.

Unir pontas aceita uma ou duas guias abertas selecionadas nas mesmas condições. Arrastar de uma extremidade à outra acrescenta uma ligação reta, sem deslocar as partes existentes. Aceita as quatro combinações de pontas; unir as extremidades de uma única guia fecha o contorno. A barra mostra de qual guia vem a aparência da união. No popup **Aparência da união**, o artista pode escolher qualquer uma das duas guias e conferir o pincel e a cor na prévia. A aparência escolhida é usada no resultado inteiro. A guia que recebeu o início do gesto fornece o nome, a posição na lista e a pasta do resultado.

Ao soltar, Cortar e Unir pontas aguardam confirmação pelos botões da barra. Cancelar, trocar a seleção, trocar de ferramenta ou usar desfazer descarta a prévia. Tela e auxiliares mostram os pedaços ou a ligação candidata; a exportação e o projeto usam apenas a versão confirmada. Cada operação confirmada registra um único desfazer, incluindo criação ou remoção de guias, associação às pastas e restauração da seleção das duas guias ao desfazer uma união. Guias vizinhas permanecem intactas.

As partes cortadas conservam o pincel e a cor capturados. Pressão por velocidade, suavização e demais respostas de pressão são avaliadas antes da operação e guardadas como pressão editável na nova fonte do traço. Os perfis de pontas e a espessura local são incorporados ao perfil de largura de cada parte, evitando criar novo afinamento nas bordas do corte. Esse perfil aceita largura zero para conservar pontas já afiladas; a ferramenta de espessura continua respeitando seus limites de edição. Os pedaços e as uniões passam a usar essa pressão avaliada, sem recalcular a velocidade anterior. Desfazer recupera os dados originais completos. A distribuição aleatória das marcas, o início da textura e curvas de pincel dependentes do progresso podem mudar, pois cada resultado é renderizado como um novo traço.

O teste `strokeTopologyTest`, incluído em `--smoke-test`, verifica cortes abertos e fechados, emenda, conservação exata das partes Bézier, pressão e pontas preservadas, união pelas quatro combinações de extremidades, pontas coincidentes, ordem de sobreposição, escolha de aparência, fechamento, isolamento de seleção, prévia e exportação, cancelamento, pastas, seleção no histórico, reabertura de projeto e zoom. `--stroke-ui-test` exercita Cortar e Unir pontas com eventos reais de mouse em janelas de 1440 e 560 pixels, incluindo a escolha de aparência e os botões de confirmação; capturas em `desktop/build/ui-stroke-cut-*.png` e `desktop/build/ui-stroke-join-*.png`. Em 15/12/2026 passaram o smoke test, a interface Kotlin Desktop e a compilação Android com `:app:assembleDebug`. Caneta e dedo no Android e desempenho em guias longas continuam pendentes de validação em aparelho.

## 4. Uso diário e interface

- [x] Organizar o popup existente em Desenho, Pressão e espessura, Extremidades, Comportamento, Aparência e Visualização. Exibir controles relevantes conforme a ferramenta. Deixar as opções avançadas recolhidas. Entrega 4A descrita abaixo.
- [x] Mostrar nós apenas da seleção e permitir selecionar pela pintura visível durante a edição. Durante o desenho, tocar sobre outra pincelada deve seguir o comportamento de traço escolhido. Entrega 4B descrita abaixo.
- [x] Copiar e colar aparência, reaplicar o último pincel, repetir a simplificação e bloquear só a geometria. Manter o bloqueio integral existente. Entrega 4C descrita abaixo.
- [x] Editar várias guias em uma ação. Mostrar valores mistos, alterar apenas as propriedades tocadas e respeitar bloqueios. Entrega 4D descrita abaixo.
- [x] Salvar presets de comportamento do pincel de guias separadamente da aparência. Trocar a estabilização ou o perfil de pontas permite conservar a cor e o pincel escolhidos. Entrega 4E descrita abaixo.

**Teste de entrega.** Selecionar três guias de cores distintas, alterar só a espessura e desfazer uma vez. Reutilizar o comportamento do pincel em outro projeto. Conferir o popup em tela pequena com o teclado aberto.

### 4A. Organização dos controles

O popup **Pincel vetorial** usa seis seções: Desenho, Pressão e espessura, Extremidades, Comportamento, Aparência e Visualização. Uma seção fica aberta por vez; clicar novamente no título a recolhe. Desenho começa aberto, com estabilizador, suavização final e simplificação. **Avançados** começa recolhido e reúne tensão, amostragem adaptativa, preservação de cantos e espaçamento manual. Na seção de pressão, os limites, a influência e a inversão também ficam em Avançados. Abrir ou recolher os controles conserva todos os valores.

O perfil de espessura fica junto da pressão; os comprimentos das pontas e a correção das extremidades ficam em Extremidades. Fechar o caminho oculta os controles de perfil e de pontas, conservando seus valores para quando o traço voltar a ser aberto. Comportamento reúne Novo traço, Continuar, raio de união e fechamento. Aparência reúne a renderização dos próximos traços e a identificação do pincel atual com sua cor. Visualização reúne linhas e nós e a opção de ocultar as guias durante o gesto. Ao ajustar um traço existente, ficam disponíveis apenas as opções relevantes à prévia; a aparência dos próximos traços e a continuação ficam ocultas. Retomar gesto original e Usar como padrão ficam nos avançados de Desenho.

No **Refino local**, raio e intensidade permanecem visíveis; influência da pressão e proteção de cantos ficam em Avançados. Redesenhar, Cortar e Unir pontas continuam mostrando apenas o encaixe e as instruções pertinentes. As opções com chave aceitam clique ou toque na linha inteira, e os títulos informam seu estado expandido ou recolhido para a acessibilidade. A rolagem permanece no popup existente.

O comando `--stroke-ui-test` verifica as seções, a abertura dos avançados, controles condicionais de traços abertos e fechados, cliques nas linhas, conservação dos valores e isolamento do documento e do histórico. Exercita janelas de 1440 e 560 pixels de largura e uma janela de 560 × 520 para verificar rolagem com pouca altura. Capturas ficam em `desktop/build/ui-stroke-sections-*.png`. Em 15/12/2026 passaram esse teste, o smoke test do motor e a compilação Android com `:app:assembleDebug`. A validação com teclado virtual, toque e caneta em aparelho Android continua pendente.

### 4B. Seleção pela pintura

Nas ferramentas **Editar Nós** e **Mover/Escalar/Rotacionar**, tocar na pintura seleciona a guia, incluindo a largura do pincel, o preenchimento sólido e as marcas da hachura. A seleção usa o alfa da imagem renderizada em cache. Primeiro considera a tinta sob o toque, da guia superior para a inferior; depois aceita uma margem de 3 dp. Vazados e espaços transparentes permitem selecionar a pintura de baixo. Guias bloqueadas, ocultas ou dentro de pastas ocultas são ignoradas.

Com os auxiliares visíveis, âncoras e alças continuam editáveis e as guias sem aparência mantêm a seleção pelo caminho e pelo interior real de contornos fechados. Os nós aparecem apenas nas guias selecionadas. Ocultar linhas e nós também desliga a interação com essas alças e a seleção de nós por retângulo; a pintura continua selecionável. Tocar no vazio limpa a seleção simples. Selecionar e pequenos movimentos involuntários não alteram o documento nem acrescentam ações ao histórico. Na transformação, arrastar a tinta move a guia em uma única ação de desfazer, inclusive fora dos limites da linha central.

Durante **Traço Vetorial**, tocar em outra pincelada segue **Novo traço** ou **Continuar**. Novo traço sempre cria outra guia. Continuar escolhe a extremidade aberta elegível mais próxima dentro da tolerância de tela; em empate, usa a guia superior. Tocar no corpo da curva começa outro traço. O refino local continua limitado à seleção existente.

O teste `strokePickingTest`, incluído em `--smoke-test`, cobre tinta espessa, sobreposição, vazados, hachuras, alfa zero, bloqueios, pastas, auxiliares ocultos, geometria e pincel preservados, histórico, zoom entre 0,05 e 40 e densidades de 1 e 3. Também verifica Novo traço, Continuação, desempate e exclusão de pontas indisponíveis. `--stroke-ui-test` usa eventos reais de mouse no Kotlin Desktop e verifica pixels das capturas para conferir os nós apenas na seleção, a seleção pela borda pintada com auxiliares visíveis e ocultos, movimento, desfazer e toque no vazio em janelas de 1440 e 560 pixels. Capturas ficam em `desktop/build/ui-stroke-picking-*.png`. Em 15/12/2026 passaram o smoke test, a suíte completa da interface e `:app:assembleDebug`. Caneta e dedo em aparelho Android continuam pendentes.

Para conter o consumo de memória durante a validação, os testes Desktop usam uma execução por checkout, compilação sem daemons persistentes, heap de 1 GiB e limite de 15 minutos para a JVM dos testes. O heap não inclui a memória nativa. Desktop e Android devem ser validados em sequência. Detalhes em `desktop/README.md`.

### 4C. Atalhos e bloqueio da geometria

Os menus existentes de ações das guias oferecem **Copiar aparência**, **Colar aparência**, **Reaplicar último pincel** e **Repetir simplificação** para uma guia selecionada. A cópia conserva modo de pintura, pincel, cor e parâmetros de hachura em uma captura independente na sessão; pode ser colada em outro documento. A colagem preserva nós, pressão, espessura local, nome e bloqueios. Reaplicar usa o último pincel guardado em uma guia, conservando direção e escala de espessura do destino. O pincel raster atual fica intacto. Cada alteração efetiva registra uma ação de desfazer; copiar não cria histórico.

Repetir simplificação usa o último valor positivo confirmado no desenho ou no ajuste de um traço. Preserva as outras configurações do destino e a fonte original de pressão. Cancelar uma prévia não substitui esse valor. O comando fica indisponível quando a seleção não admite ajuste.

**Bloquear geometria** impede editar nós e alças, transformar, continuar, suavizar, simplificar, empurrar, redesenhar, cortar e unir. A guia continua selecionável e aceita alterações de aparência e de espessura local. O bloqueio integral existente continua disponível separadamente. O novo bloqueio tem desfazer/refazer, é preservado na duplicação e no projeto; arquivos antigos começam com a geometria desbloqueada. Bloquear cancela o gesto ou ajuste em andamento.

O teste `strokeDailyActionsTest` cobre cópias independentes, isolamento do pincel raster, repetição da simplificação, proteção da geometria, espessura local, cancelamento de gesto, histórico, duplicação, reabertura e compatibilidade com projetos antigos. A suíte `--stroke-ui-test` verifica os comandos e seus estados habilitados com eventos reais de mouse em janelas larga e estreita; capturas em `desktop/build/ui-stroke-daily-*.png`. Em 15/12/2026 passaram ambos e a compilação Android com `:app:assembleDebug`. Caneta e dedo em aparelho Android continuam pendentes.

### 4D. Aparência da seleção

O popup de parâmetros e o inspetor exibem **Aparência (N guias)** quando há seleção múltipla. Tamanho, opacidade e fluxo mostram **Misto** quando os valores diferem. As cores aparecem em amostras e os controles de renderização, direção e escala de espessura usam estado misto. Cada controle altera somente a propriedade tocada, preservando pincéis, cores, curvas, geometria, pressão, modos de aplicação e hachuras das demais guias.

Guias com bloqueio integral são ignoradas e sua quantidade fica indicada. O bloqueio apenas de geometria permite editar a aparência. Tamanho, fluxo, direção e escala afetam pinceladas e hachuras; opacidade e cor também afetam sólidos. Borracha, smudge e lente ficam fora dessas alterações. Ativar a renderização captura o pincel paramétrico atual somente nas guias que ainda não têm aparência. Cada alteração efetiva cria uma ação de desfazer, preservando a seleção; repetir o mesmo valor não acrescenta histórico.

`strokeSelectionAppearanceTest`, incluído no smoke test Kotlin Desktop, verifica isolamento dos campos e do pincel global, bloqueios, sólidos, ausência de alterações redundantes, desfazer/refazer e reabertura do projeto. `--stroke-ui-test` verifica três cores distintas, valores mistos, edições consecutivas de tamanho e bloqueios nas janelas larga e estreita. As capturas ficam em `desktop/build/ui-stroke-selection-*.png`. Toque, caneta e teclado virtual no aparelho Android continuam pendentes de validação.

### 4E. Presets de comportamento

O popup **Pincel vetorial** oferece **Presets de comportamento** para salvar uma configuração com nome, escolhê-la, atualizá-la e excluí-la. O nome recebe `*` quando os ajustes atuais diferem do preset escolhido. Salvar ou atualizar permite cancelar sem alterar a biblioteca; nomes vazios ou repetidos não são aceitos. Falhas de gravação mantêm o estado anterior e mostram uma mensagem.

O mesmo seletor inclui seis opções em **Prontos do Esenho**: **Esboço livre**, com estabilização leve e pressão real; **Contorno suave**, com curvas mais estáveis, afinamento nas extremidades e continuação; **Linha uniforme**, com pressão fixa e perfil uniforme; **Duas pontas**, com largura reduzida nas extremidades; **Pressão por velocidade**, que afina o traço ao acelerar; e **Contorno fechado**, que fecha o caminho com pressão fixa. Cada opção mostra uma descrição ao ser escolhida. Nenhuma é aplicada automaticamente ao iniciar o aplicativo.

Os originais não podem ser atualizados nem excluídos. **Salvar cópia…** abre o diálogo com um nome sugerido e guarda os ajustes atuais como preset personalizado. A seção **Personalizados** mantém a atualização e a exclusão existentes. Apenas os personalizados entram no arquivo da biblioteca; IDs reservados dos originais são ignorados na leitura, impedindo que dados salvos os substituam.

Cada preset guarda estabilização, suavização, simplificação, tensão, amostragem, preservação de cantos, espaçamento, correção das extremidades, fechamento, pressão, perfil e afinamento das pontas, além de Novo traço/Continuar e raio de união. Cor, pincel, parâmetros raster, renderização dos próximos traços e opções de visualização permanecem independentes. Escolher um preset altera os próximos traços; não reaplica a configuração nas guias existentes e não cria histórico de documento. O seletor fica oculto durante o ajuste de um traço, onde confirmar e cancelar continuam controlando a prévia.

A biblioteca usa o armazenamento atômico existente, em `esenho_stroke_behavior_presets.json`, separado dos projetos e dos presets raster. Fica disponível ao abrir outro projeto ou reiniciar o aplicativo no mesmo dispositivo. A leitura ignora entradas inválidas individualmente, remove IDs duplicados e limita os valores aos intervalos dos controles. Não acrescenta recursos de ponta, textura ou cor ao arquivo do preset.

`strokeBehaviorPresetTest`, incluído no smoke test Kotlin Desktop, verifica os seis originais, proteção contra alteração, cópias personalizadas, persistência, reabertura, desenho com cada comportamento, isolamento da aparência e do histórico, cancelamento de gestos e ajustes, atualização, exclusão e leitura de dados inválidos. A suíte de interface escolhe um original, confere sua descrição e a proteção dos comandos, cancela e salva uma cópia, escolhe o comportamento, cancela e confirma uma atualização e exclui o preset, em janelas de 1440 e 560 pixels. Capturas em `desktop/build/ui-stroke-presets-*.png`. Teclado virtual, caneta, toque e medições de desempenho no aparelho Android continuam pendentes de validação.

## Integração e verificação

| Área | Ponto de partida no Android | Atenção durante a implementação |
| --- | --- | --- |
| Dados e projeto | `StrokeModels.kt`, `EsenhoProjectIO.kt` | Campos opcionais, recursos do pincel e abertura de arquivos antigos |
| Gesto | `StrokeController.kt` | Capturar antes de `fitSmoothBezierNodes`, tratar cancelamento e continuação |
| Pintura | `StrokeRenderer.kt`, `BrushCurveRuntime.kt` | Separar a geração das marcas da escrita na camada ativa |
| Composição | `EsenhoEngine.kt`, `EsenhoCanvasView.kt`, `NativeExportDialog.kt` | Testar resolução integral e prévia reduzida. Conferir também exportação por script e quadros que usam a composição |
| Interface | `StrokeControls.kt`, `StrokesCompactBar.kt`, `LayerDrawer.kt` | Compartilhar os mesmos valores entre barra, popup e propriedades da guia |

### Verificações em cada entrega

- [ ] Comparar um projeto antigo e outro sem guias antes e depois da mudança. Conferir desenho raster, encaixe, seleção, aplicação e exportação.
- [x] Automatizar casos de geometria, pressão e serialização com gestos gravados. Para o motor, verificar repetibilidade, isolamento da camada e transparência. Usar `make test-brush-curves` e `make test-brush-jni` como regressão complementar.
- [ ] Medir no mesmo aparelho tempo por quadro, memória, tamanho do projeto e custo de desfazer com 1, 50 e 200 traços. Registrar a referência antes das mudanças. O histórico atual serializa a lista de guias por edição. Evitar replicar amostras e texturas imutáveis a cada ajuste.
- [ ] Reutilizar o resultado de guias inalteradas. Ao mover um traço, atualizar a região antiga e a nova, incluindo a largura do pincel. Evitar um bitmap do documento inteiro por guia. Testar zoom, rotação, recorte e redimensionamento.

**Verificação automatizada ao concluir 4E.** Passaram `./desktop/test.sh --strokes`, `make test-brush-curves`, `make test-brush-jni` e `:app:assembleDebug` com JDK 17. A suíte Kotlin Desktop cobre o motor e a interface em janelas de 1440 × 960, 560 × 900 e 560 × 520, com dados temporários. O APK gerado identifica a versão `0.21.19-debug`. As comparações manuais indicadas acima e os testes de caneta, toque, teclado virtual e desempenho em aparelho Android continuam abertos.

**Verificação dos presets prontos.** Passaram novamente `./desktop/test.sh --strokes` e `:app:assembleDebug` com JDK 17. O APK identifica `0.21.21-debug`. Os testes cobrem os seis comportamentos, compatibilidade da biblioteca personalizada e escolha/cópia pela interface. Os builds foram sequenciais, sem daemons persistentes; a conferência final não encontrou processos Java restantes. A validação física de caneta e toque no Android continua pendente.

**Primeiro passo técnico.** Reproduzir uma curva paramétrica semitransparente em uma superfície isolada e comparar com a mesma curva aplicada em uma camada vazia. Verificar se os pixels coincidem e se a camada ativa, o pincel e o histórico ficaram intactos. Esse teste orienta a implementação de 1A.
