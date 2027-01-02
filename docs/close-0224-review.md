# Verificação independente da 0.22.4

2027-01-02, 03:58 UTC. Esta sessão recebeu o brief original de fechamento e encontrou outra execução do mesmo trabalho ativa: runner PID 47505, brief `/tmp/esenho-orq2.md`, log `~/workspace/codex-briefs/esenho-orq2.log`.

Para evitar edição concorrente, esta sessão passa a revisar evidências e deixa a outra execução responsável pelo código, commit e publicação do APK. Não houve mudança de código nesta sessão. O ESTADO.md inicialmente criado aqui foi substituído pelo estado inicial da outra execução; este registro preserva os resultados já obtidos.

## Resultados conferidos nesta sessão

- Base Git `ce9ab84`, package.json em 0.22.4 sem commit. O patch já foi incrementado nesta rodada; não incrementar de novo para fechar 0.22.4.
- Capturas abertas e examinadas: `desktop/build/ui-unified-brush-wide.png`, `ui-unified-selected-wide.png`, `ui-unified-brush-narrow.png`, `ui-unified-interface-narrow.png`.
- A janela larga mostra um único pincel e a barra de seleção ao selecionar uma pincelada. O menu estreito não mostra barra/painel de traços ou categoria de guias.
- A captura estreita antiga ainda tem o documento cortado à esquerda. Ela não valida o reenquadramento corrigido nem o fluxo de seleção estreito.
- O ajuste herdado em CompactBarsTest chama `resetView` após estabilizar o layout e verifica coordenadas antes de emitir eventos. O teste mantém `recordedStrokes().size == 1`.
- A reprodução headless herdada (`desktop/build/viewport-fix-validation/esenho-viewport-regression.log`) documenta x=-6,875 antes de resetView e exatamente uma pincelada editável após resetView nas larguras 1000 e 360. Ainda falta repetir nesta sessão.
- Nova tentativa Xvfb nesta sessão falhou ao criar listeners UNIX: `desktop/build/close-0224-xvfb.log`. A shell executou mesmo sem servidor, portanto `DISPLAY_READY` não prova display funcional. O smoke não está verde.
- Assinatura do APK `esenho-v0.22.4-arm64.apk` verificada com apksigner: v2 válida, certificado CN=Esenho; SHA-256 do certificado `321396ed7d7520923c7d332cef633ee718b0986268d02564fab8ad1a98147827`.
- aapt: package `com.jardimdanificado.esenho`, versionName 0.22.4, versionCode 22004; bibliotecas somente em `lib/arm64-v8a/`.
- APK da raiz idêntico a `android/app/build/outputs/apk/release/app-release.apk`. SHA-256 `9b0756d7fd88429f8f3d88072add3692f3412f515c8297277d153eee7e85ed02`.
- O artefato ainda não existia em `~/workspace/your_files/` às 03:56 UTC.
- `npm test` em execução nesta sessão, log `desktop/build/close-0224-npm-test.log`.
- Também abertas e examinadas: `ui-unified-color-wide.png`, `ui-unified-nodes-wide.png`, `ui-unified-appearance-wide.png` e `ui-unified-gesture-wide.png`. A recoloração aparece no canvas, o menu de nós abre sobre a barra de seleção, e aparência/dinâmica usam os controles contextuais existentes. Sem nova barra de traços.
- Detectadas duas execuções de npm em paralelo neste checkout (PIDs 48749 e 49132 às 03:58). Os nomes `close-0224-*` também foram usados pela outra sessão, portanto o log npm pode conter saída sobreposta. O código de saída da sessão específica será o critério; evitar novos builds/testes concorrentes no mesmo diretório.
- Às 04:00 UTC, esta sessão repetiu a reprodução headless com o runner já compilado: `VIEWPORT_REGRESSION_EXIT=0`; exatamente um objeto editável após reenquadramento em 1000 e 360 px. Log exclusivo: `desktop/build/original-review-0224-viewport.log`.
- Certificado do APK 0.22.4 idêntico ao do APK 0.22.3, conferido com apksigner. Nenhum arquivo de `android/app/src/main` tem data posterior ao APK herdado (indício de atualidade; não substitui rebuild).
- Revisão do novo teste permanente: havia duas chamadas de `strokeViewportTest(context)` em SmokeTest.kt, antes do engine principal e após interactionRegressionTest. Achado registrado no ESTADO.md para a execução responsável remover a duplicação.
- Duplicação removida pela execução responsável, conferido no diff às 04:03 UTC. A chamada restante ocorre antes de construir o engine principal.
- Atualizado `desktop/README.md` para o fluxo atual: pincel normal, seleção no canvas, barra de seleção, parâmetros do traço e comandos de verificação. Retiradas instruções obsoletas de um espaço Vetor e de um sistema de guias/painéis separados. Isso não altera as fontes em compilação.

## Prioridade após fechar

Concluir a validação do fluxo de pincel unificado em largura estreita antes de retomar timelapse/export. Não ampliar funcionalidades enquanto a entrega atual ainda não tem validação visual após a correção.
