# Esenho na vertical

Plano para o editor Android. A primeira experiência a avaliar é pintar com o celular em pé, trocar de cor e pincel, corrigir um traço e continuar no mesmo ponto. A orientação da janela guia a interface, independentemente do formato da obra.

## O que preservar

- O desenho ocupa toda a largura. O cabeçalho reúne documento, desfazer, refazer, scripts e menu. As ferramentas ficam perto da mão, embaixo.
- Manter o Gruvbox Dark, ícones familiares, cantos discretos e amarelo para o estado ativo. Combinar o destaque com fundo preenchido ou marca de seleção. A cor do documento continua independente do tema.
- Manter o arrasto direto nos parâmetros fixados, o toque para abrir os ajustes e a possibilidade de desenhar com os ajustes rápidos abertos.
- Preservar favoritos, recentes, disposição das barras, ordem dos parâmetros e acesso a recursos avançados. Quem já organizou o editor deve poder continuar trabalhando como antes.

## Ponto de partida

Na configuração inicial do código Android, cabeçalho, parâmetros, ferramentas, cores e pincéis medem 40 dp cada. Seleção, transformação, guias, camadas e animação podem acrescentar faixas. Ao abrir um painel inferior, as barras cedem espaço. A descrição de 80 dp em `INTERFACE.md` corresponde a outra organização.

| Janela útil em retrato | Desenho hoje | Desenho com faixa combinada | Ganho em altura |
| --- | ---: | ---: | ---: |
| 320 × 568 dp | 368 dp | 408 dp | 40 dp |
| 360 × 720 dp | 520 dp | 560 dp | 40 dp |
| 412 × 892 dp | 692 dp | 732 dp | 40 dp |

Estimativas para pintura com as duas coleções visíveis, sem painéis e sem barras extras. A janela útil já desconta as áreas do sistema. Os valores medem a área disponível para desenhar. O tamanho do documento e o zoom permanecem iguais.

## 1. Primeira entrega para teste

Manter o cabeçalho e a ordem das faixas inferiores. Alterar apenas a disposição das duas coleções, oferecendo **Juntas** e **Separadas** em um único lugar no menu de interface. Começar com adesão voluntária nas instalações existentes.

| De cima para baixo | Conteúdo na proposta | Altura |
| --- | --- | ---: |
| Cabeçalho | Documento e ações gerais | 40 dp |
| Desenho | Toda a largura restante, com zoom e centro preservados | Flexível |
| Parâmetros | Ajustes, tamanho e opacidade ou os controles fixados pelo artista | 40 dp |
| Ferramentas | Mesma ordem e rolagem da versão atual | 40 dp |
| Coleções | Cor atual e amostras à esquerda, biblioteca e pincéis à direita | 40 dp |

- [ ] Reutilizar as listas de `WorkspaceQuickShelf.kt` com rolagem independente. A cor atual e a biblioteca ficam fixas no início de cada grupo. Dar a largura toda à única coleção visível e devolver a faixa ao desenho se ambas estiverem ocultas.
- [ ] Prototipar com três amostras e um preset visíveis a 360 dp. Em 320 dp, reduzir a quantidade visível antes de reduzir alvos de toque. Manter o acesso direto à paleta e à biblioteca. Oferecer a troca entre favoritos e recentes de cada coleção em seu respectivo menu.
- [ ] Salvar a disposição em `NativePainterActivity.kt` separadamente da visibilidade e do conteúdo. Voltar a **Separadas** deve recuperar as duas listas e suas posições. Não alterar os comandos de scripts que mostram ou ocultam cada coleção.
- [ ] Comparar as duas opções no mesmo desenho. Trocar entre duas cores e dois pincéis, ajustar tamanho e opacidade, apagar e desfazer. Contar toques, rolagens e erros com dedo e caneta. Se os favoritos usados em sequência ficarem difíceis de alcançar, manter **Separadas** como padrão e oferecer **Juntas** como opção.

## 2. Ferramentas e contexto

Testar esta etapa separadamente para distinguir o ganho de espaço do custo de mudar atalhos conhecidos.

- [ ] Em `Workspace.kt`, manter pincel e borracha no início e testar conta-gotas ao lado deles. Agrupar seleção, formas e guias por família, exibindo a última ferramenta escolhida. Um toque a ativa e a seta abre as alternativas. Manter a faixa completa disponível.
- [ ] Em `WorkspaceProperties`, reservar largura suficiente para ler nome e valor dos parâmetros. Quando faltar espaço, levar o excedente para **Rápidos** com indicador de quantidade. Manter a ordem salva e não desafixar itens automaticamente.
- [ ] Em `NativePainterActivity.kt`, testar uma única faixa contextual no lugar das coleções durante seleção, transformação ou edição de nós. Priorizar a transformação pendente, com confirmar e cancelar sempre visíveis. Ao terminar, restaurar o contexto anterior e a posição das listas. Se as coleções estiverem ocultas, mostrar só a faixa necessária durante a operação.
- [ ] Distinguir as ferramentas de edição da lista de guias. Respeitar faixas que o artista fixou, inclusive camadas e animação. A meta de 160 dp vale para a pintura básica. Não limitar uma timeline aberta a uma linha.
- [ ] Separar as ações da ferramenta das preferências de interface no menu de três pontos. Manter efeitos, scripts e trackpad acessíveis. Verificar se a ação de opções corresponde à ferramenta indicada.

## 3. Painéis em retrato

- [ ] Usar a relação entre largura e altura da janela para decidir a posição do painel. Hoje, a partir de 700 dp de largura, o painel pode ir para a lateral mesmo em retrato. Testar o painel embaixo também em 800 × 1280 dp, mantendo a escolha lateral disponível em telas largas.
- [ ] Preservar a alça de redimensionamento e os tamanhos existentes antes de ajustá-los. Verificar se abrir cor, camadas e efeitos e voltar preserva zoom, centro, ferramenta e seleção. Garantir acesso aos comandos de uma transformação pendente antes de ceder espaço a um painel.
- [ ] Com teclado aberto, manter o campo em edição e a ação de concluir visíveis. Testar hexadecimal, nome da camada e scripts. Conferir o retorno ao desenho com o botão Voltar e com navegação por gestos.

## Critérios de decisão

1. Em 360 × 720 dp úteis, a opção combinada deixa 560 dp para desenhar. O pincel e a borracha continuam a um toque na posição inicial. Ajustar tamanho por arrasto não abre o painel.
2. Em 320 dp de largura, o texto ampliado, os nomes longos e quatro parâmetros fixados não causam sobreposição. Validar áreas de toque vizinhas, leitores de tela e uso com as duas mãos, alternadamente.
3. Conseguir selecionar, transformar, cancelar e voltar à pintura, além de editar uma guia e retornar ao pincel, sem perder estados ou acumular faixas abertas automaticamente.
4. Reabrir o app com preferências antigas e novas. Verificar cores e pincéis juntos, separados, apenas um visível e ambos ocultos. Conferir o desktop que compartilha os componentes e fazer uma passagem em paisagem para detectar regressões.
5. Registrar capturas e resultados no aparelho antes de adotar um novo padrão. Atualizar `INTERFACE.md` com o comportamento aprovado em cada entrega.
