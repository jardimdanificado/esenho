# Esenho na vertical

Plano para o editor Android. Manter a organização atual como padrão durante os estudos. A bancada de pintura só demonstrou uma parte do trabalho. Antes de escolher uma nova disposição, avaliar os fluxos que precisam de mais de um conjunto de controles ao mesmo tempo. A orientação da janela guia a interface, independentemente do formato da obra.

## O que preservar

- O desenho ocupa toda a largura. Desfazer e refazer têm posição estável. As ferramentas ficam perto da mão, embaixo. Documento, scripts e menu continuam acessíveis mesmo quando a disposição muda.
- Manter o Gruvbox Dark, ícones familiares, cantos discretos e amarelo para o estado ativo. Combinar o destaque com fundo preenchido ou marca de seleção. A cor do documento continua independente do tema.
- Manter o arrasto direto nos parâmetros fixados, o toque para abrir os ajustes e a possibilidade de desenhar com os ajustes rápidos abertos.
- Preservar favoritos, recentes, disposição das barras, ordem dos parâmetros e acesso a recursos avançados. Quem já organizou o editor deve poder continuar trabalhando como antes.

## Ponto de partida

Na configuração inicial do código Android, cabeçalho, parâmetros, ferramentas, cores e pincéis medem 40 dp cada. Seleção, transformação, guias, camadas e animação podem acrescentar faixas. Ao abrir um painel inferior, as barras cedem espaço. A descrição de 80 dp em `INTERFACE.md` corresponde a outra organização.

## 1. Verificar o que precisa ficar acessível

O editor tem 19 modos em `ToolMode`, 10 ferramentas de guia além de `NONE` em `VectorGuideTool` e uma ação para criar texto. A contagem exclui presets, efeitos e comandos. Reduzir a interface a quatro atalhos sem definir onde ficam os demais deixa o plano incompleto.

| Trabalho | Acesso que deve permanecer durante a tarefa | Onde abrir o restante | Situação na prévia |
| --- | --- | --- | --- |
| Pintura | Pincel, borracha, cor, parâmetros fixados e camada ativa | Biblioteca, favoritos, recentes, ajustes completos, curvas e scripts rápidos | Um pincel, borracha de traços, paleta e dois parâmetros |
| Animação | Instante global e navegação por quadros enquanto se pinta ou troca de camada | Reprodução, FPS, exposição, duplicação, ordem, transparência de quadros e repetição | Seis instantes, três exposições fixas, reprodução e velocidade |
| Camadas | Camada ativa, visibilidade e posição na animação | Lista completa, grupos, ordem, mesclagem, opacidade, alfa e recorte | Três camadas, seleção e visibilidade |
| Seleção e transformação | Seleção preservada, modo, aplicar e cancelar | Modos de seleção, tolerância, operações de área, interpolação, rotação e espelhamento | Apenas deslocamento de uma célula inteira |
| Guias | Guia e nós selecionados, ferramenta de edição, cor, pincel e camada de destino | Lista, múltipla seleção, encaixe, grade, réguas, formas, texto, operações booleanas e aplicação | Pendente |
| Formas e navegação | Ferramenta ativa e retorno ao último pincel | Formas de desenho e apagamento, preenchimentos, conta-gotas, deslocamento e trackpad | Pendente |
| Efeitos e scripts | Destino, prévia, confirmação, cancelamento e retorno à obra | Painel redimensionável, editor, seleção de pivôs e teclado | Pendente |
| Projeto | Desfazer e refazer em posição estável | Documento, tela, simetria, importar, salvar e exportar | Histórico de traços e deslocamentos |

### Teste de animação com camadas

Na proposta, a linha do tempo pode ficar fixa. O espaço de edição abaixo dela alterna entre pintura, camadas, movimento e reprodução. É possível recolher esse espaço e continuar pintando. Enquanto uma transformação estiver pendente, manter Aplicar e Cancelar à vista. Os quatro botões da prévia cobrem somente este teste. A navegação completa continua em aberto.

O exemplo tem seis instantes. O Sol muda a cada instante, as Nuvens a cada dois e o Farol dura os seis. No instante 3, trocar do Sol para as Nuvens seleciona o quadro 2 dessa camada. O relógio continua no instante 3. Um traço nas Nuvens aparece nos instantes 3 e 4.

O motor Android já mantém o instante ao selecionar uma camada. Há uma diferença importante quando existe uma transformação pendente. `EsenhoEngine.selectLayer` a aplica, enquanto `restoreFrame` e `setCurrentFrameDuration` a cancelam. `NativePainterActivity.chooseTool` também pode cancelá-la. A prévia testa uma decisão explícita antes da troca. **Aplicar** confirma e prossegue, **Descartar** restaura e prossegue, **Continuar editando** mantém o destino original. Para integrar ao app, verificar também mudança de ferramenta, reprodução, Voltar e comandos de script. Preservar o comportamento documentado de automações sem abrir diálogos inesperados.

| Janela útil simulada | Altura livre com painel aberto | Altura livre com painel recolhido |
| --- | ---: | ---: |
| 320 × 568 | 280 | 420 |
| 360 × 720 | 432 | 572 |
| 412 × 892 | 604 | 744 |

Medidas do protótipo em pixels CSS, com cabeçalho de 48, linha do tempo de 48, painel de 140 e navegação de 52. Em 320 × 568 o painel aberto deixa menos da metade da altura para desenhar. A prévia reenquadra a obra ao recolher o painel. No Android, testar a preservação de zoom e centro. A comparação de espaço com o app atual precisa usar o mesmo projeto com animação e camadas abertas.

Foram verificados no navegador o deslocamento horizontal, as três decisões ao sair, o histórico, a pintura por exposição, a troca de camada, a reprodução e a altura dos painéis. O exemplo simula os dados em memória. Falta testar a implementação nativa, o toque, a caneta, as áreas do sistema e o desempenho em projetos grandes.

### Próximas provas antes de escolher o desenho da interface

- [ ] Editar três nós, trocar pincel e cor, abrir a lista de guias, confirmar a camada de destino e aplicar. A seleção dos nós deve sobreviver às consultas. Desfazer deve retirar somente a aplicação.
- [ ] Usar a varinha, ajustar a tolerância, transformar uma área e cancelar. Comparar máscara, pixels e histórico. Repetir a partir de uma imagem importada.
- [ ] Alternar entre dois favoritos, ajustar quatro parâmetros fixados e uma curva, escolher uma cor recente e continuar pintando no mesmo instante. Conferir se o acesso à borracha exige abrir o painel recolhido.
- [ ] Navegar por 30 camadas e 100 quadros com durações variadas. Conferir rolagem, nomes longos, mudança de duração, posição após desfazer e seleção de uma camada bloqueada.
- [ ] Abrir o teclado no editor de scripts, marcar um pivô na obra, voltar ao código e depois à pintura. Cancelar uma prévia de efeito e conferir o destino original.

Comparar cada fluxo com as faixas atuais usando o mesmo desenho e zoom. Registrar toques, rolagens, mudanças de pegada e perdas de contexto. Uma tarefa frequente que exija reabrir painéis a cada troca indica que o comando precisa permanecer acessível. Preservar as faixas independentes para esse fluxo até verificar outra solução.

## 2. Ferramentas e contexto

Testar esta etapa separadamente para distinguir o ganho de espaço do custo de mudar atalhos conhecidos.

- [ ] Em `Workspace.kt`, manter pincel e borracha no início e testar conta-gotas ao lado deles. Agrupar seleção, formas e guias por família, exibindo a última ferramenta escolhida. Um toque a ativa e a seta abre as alternativas. Manter a faixa completa disponível.
- [ ] Em `WorkspaceProperties`, reservar largura suficiente para ler nome e valor dos parâmetros. Quando faltar espaço, levar o excedente para **Rápidos** com indicador de quantidade. Manter a ordem salva e não desafixar itens automaticamente.
- [ ] Em `NativePainterActivity.kt`, testar uma única faixa contextual no lugar das coleções durante seleção, transformação ou edição de nós. Priorizar a transformação pendente, com confirmar e cancelar sempre visíveis. Ao terminar, restaurar o contexto anterior e a posição das listas. Se as coleções estiverem ocultas, mostrar só a faixa necessária durante a operação.
- [ ] Distinguir as ferramentas de edição da lista de guias. Respeitar faixas que o artista fixou, inclusive camadas e animação. Permitir expandir a linha do tempo para as operações de edição.
- [ ] Separar as ações da ferramenta das preferências de interface no menu de três pontos. Manter efeitos, scripts e trackpad acessíveis. Verificar se a ação de opções corresponde à ferramenta indicada.

## 3. Painéis em retrato

- [ ] Usar a relação entre largura e altura da janela para decidir a posição do painel. Hoje, a partir de 700 dp de largura, o painel pode ir para a lateral mesmo em retrato. Testar o painel embaixo também em 800 × 1280 dp, mantendo a escolha lateral disponível em telas largas.
- [ ] Preservar a alça de redimensionamento e os tamanhos existentes antes de ajustá-los. Verificar se abrir cor, camadas e efeitos e voltar preserva zoom, centro, ferramenta e seleção. Garantir acesso aos comandos de uma transformação pendente antes de ceder espaço a um painel.
- [ ] Com teclado aberto, manter o campo em edição e a ação de concluir visíveis. Testar hexadecimal, nome da camada e scripts. Conferir o retorno ao desenho com o botão Voltar e com navegação por gestos.

## Critérios de decisão

1. Em 360 × 720 dp úteis, medir o espaço de desenho livre com os controles visíveis e recolhidos. O pincel e a borracha ficam a um toque na posição inicial. Ajustar tamanho por arrasto não abre o painel.
2. Em 320 dp de largura, o texto ampliado, os nomes longos e quatro parâmetros fixados não causam sobreposição. Validar áreas de toque vizinhas, leitores de tela e uso com as duas mãos, alternadamente.
3. Conseguir selecionar, transformar, cancelar e voltar à pintura, além de editar uma guia e retornar ao pincel, sem perder estados ou acumular faixas abertas automaticamente.
4. Reabrir o app com preferências antigas e novas. Verificar cores e pincéis juntos, separados, apenas um visível e ambos ocultos. Conferir o desktop que compartilha os componentes e fazer uma passagem em paisagem para detectar regressões.
5. Registrar capturas e resultados no aparelho antes de adotar um novo padrão. Atualizar `INTERFACE.md` com o comportamento aprovado em cada entrega.
