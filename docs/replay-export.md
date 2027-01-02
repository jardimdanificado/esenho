# Exportação escalada e timelapse — 0.22.7

O diálogo **Exportar criação** oferece PNG, JPEG, WebP, SVG e Timelapse.
PNG/JPEG/WebP e Timelapse usam escalas de 50%, 100%, 200% e 400%.
As dimensões apresentadas correspondem ao arquivo de saída; SVG mantém sua
exportação de contornos/preenchimentos, independente dessas escalas.
JPEG recebe fundo branco. PNG preserva a transparência do documento.

## Sequência PNG

Timelapse gera um **ZIP**, com PNGs em `frames/0000.png` etc. e
`manifest.json`. Não gera vídeo MP4. O usuário escolhe 12, 24 ou 30 fps e
um limite de 30, 60 ou 120 quadros. Para N operações retidas, a sequência
contém no máximo N+1 quadros, incluindo a base inicial e o resultado final.
Os prefixos intermediários são distribuídos uniformemente no log.
Uma criação inteiramente consolidada gera um único quadro.

O manifesto `esenho-png-sequence-1` informa dimensões, escala, fps, duração
(`frameCount / fps`), total de operações e a lista de arquivos/prefixos.
`order: retained-log` indica a ordem **atual das operações retidas**;
`flattenedContent: initial-base` indica conteúdo consolidado já visível no
primeiro quadro. Isso não é um histórico completo dos gestos: operações
desfeitas, descartadas, ocultas ou consolidadas não são reconstituídas.
As propriedades atuais de visibilidade, opacidade e composição das camadas
são respeitadas. Reordenar/editar objetos muda o replay exportado.

## Renderização e limites

O render usa camadas temporárias, snapshots de pincel e os checkpoints
nativos. Geometria e tamanho do pincel são escalados para a resolução de
saída; conteúdo sem replay disponível usa reamostragem raster por vizinho
mais próximo. Escalar esse conteúdo não recupera detalhes ausentes.
Um checkpoint incompatível com os pixels/mapas atuais usa a camada raster
como base, sem consolidar ou reescrever o log do documento aberto.

A exportação exige traço e transformação concluídos e roda na thread de
desenho. Não altera pixels, mapas de material, log ou histórico de undo do
editor. A codificação recebe imagem/arquivo temporário de propriedade da
exportação; falha ou cancelamento libera esses recursos.

Cada imagem tem no máximo 8192 px por dimensão e 4.194.304 pixels.
O orçamento estimado da superfície temporária é de 128 MiB, considerando
as camadas; a sequência permite até 120 quadros e 33.554.432 pixels somados.
O diálogo informa quando é necessário reduzir escala ou quadros.
Renderizar uma sequência grande pode bloquear temporariamente a interface.

## Evidências da rodada

Logs, resultados, capturas reais Compose de 1000/360 px, inspeção visual,
proveniência e verificações do APK ficam em `desktop/build/round-0227/`.
O fechamento registra as verificações efetivamente concluídas em `ESTADO.md`
e `STATUS-PARA-MUSE.md`; não pressupõe teste em aparelho Android.

A entrega consolidada da fase 5 e dos pedidos posteriores é a **0.22.8**;
suas evidências finais e o finalizador único para Muse ficam em
`desktop/build/final-0228/`. As provas nativas anteriores são reaproveitadas
somente mediante igualdade dos hashes de fontes e bibliotecas.
