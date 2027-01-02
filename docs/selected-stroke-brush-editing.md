# Edição de pincel dos traços selecionados (0.22.8)

Com Mover, Nós, Refino local ou outra ferramenta de edição ativa, selecionar
um traço carrega seu pincel capturado nos controles comuns. Trocar preset,
cor, tamanho, opacidade, fluxo, resposta de pressão, parâmetros procedurais,
superfície ou curvas aplica a alteração aos objetos selecionados compatíveis.
Cada objeto preserva sua geometria, seed e propriedades não alteradas.
Objetos bloqueados são ignorados. Preenchimentos sólidos aceitam cor e
opacidade; controles de pincel não se aplicam a eles.

O log retido é atualizado e reproduzido na ordem original: o desenho existente
muda imediatamente, inclusive quando há operações posteriores. Desfazer/refazer
restaura pixels e propriedades. Ajustes repetidos do mesmo slider em até 600 ms
compartilham uma entrada de histórico; trocar seleção encerra esse agrupamento.
Falha do replay restaura o estado anterior pelo mecanismo transacional existente.
Pincéis sem gravação portátil continuam sujeitos às limitações do motor.

Pincel normal e desenho livre mantêm configurações independentes para novos
traços. Sair da edição usando Pincel limpa a seleção. Carregar um projeto não
substitui o pincel corrente por um pincel de objeto.

A barra começa com Pincel, Borracha, Smudge e Blend, antes de Mover e Nós.
Os modos Suavizar, Simplificar, Redesenhar, Empurrar, Engrossar, Afinar, Cortar e
Unir ficam dentro de **Refino local**. O controle **Suavização e correção do
traço** mantém os ajustes gerais de geometria, sem repetir os modos locais.

O contorno e as alças pertencem à seleção atual. O cache da seleção antiga de
pinceladas gravadas é limpo ao selecionar objetos ou desselecionar. Objetos
editáveis usam somente seu contorno atual; o preview legado não é desenhado
por cima deles nem quando os auxiliares estão ocultos. Isso corrige o retângulo
vermelho que permanecia na tela, sem modificar os pixels do documento.

A entrega final 0.22.8 reúne estes ajustes com a exportação da fase 5. As
validações finais, capturas reais de 1000/360 px e APK ficam em
`desktop/build/final-0228/`. A compilação Android usa as fontes Kotlin/Java
atuais, R8 e o JNI arm64 conferido por hash; não equivale a execução em aparelho.
