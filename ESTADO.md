# Estado do Esenho — rodada 0.22.6 em andamento

## Objetivo e retomada

- Base limpa confirmada: `f26dc28` (diagnóstico já commitado). Escolha autônoma: corrigir a precisão dos pixels ao salvar/reabrir, bloqueio comprovado no diagnóstico. Plano antigo fase 5/timelapse/export não retomado.
- Entrega pretendida: formato de projeto com cache RGBA sem premultiplicação, compatibilidade de leitura anterior, teste exato sem tolerância, screenshot aberto e inspecionado, versão 0.22.6, APK arm64 e commits locais preparados para Muse; sem push.
- Passo 1: estado/pedido/diagnóstico/fontes lidos. Delegação PTY exigida por `/home/hatch/AGENTS.md` tentada uma vez; socket de credenciais recusado por PermissionError. Log `desktop/build/round-0226/delegate-pty.log`. Continuação local sem contorno de permissões.
- Plano técnico: sidecar RGBA por camada normal e PNG de visualização/fallback; transformação ativa continua consolidada pelo fluxo existente de Bitmap. JNI exporta/importa bytes sem arredondamento e valida comprimento. Novo formato 12 declara explicitamente camadas com sidecar; ausência/corrupção não pode cair silenciosamente no PNG.
- `.git` e entrega externa somente leitura; preparar patches/finalizador para Muse. Cron indisponível na rodada anterior: verificar e registrar; monitor próprio local com lock/heartbeat/timeout durante validações, com definição de cron para host se necessário. Não alegar sobrevivência ao reboot sem cron instalado.
- Ainda não compilado/testado; APK 0.22.5 preservado.

## Histórico anterior (preservado)

# Estado do Esenho — investigação de reabertura concluída

## Entrega atual para Muse

- Base confirmada: `dff01d3`, versão 0.22.5 já commitada e APK entregue. Sem push. Nenhuma mudança de produto ou versão nesta rodada; somente teste de diagnóstico, relatório e este estado.
- Investigação concluída: perda de precisão na conversão RGB sem premultiplicação → Bitmap premultiplicado → RGB sem premultiplicação. Todos os pixels nativos alterados correspondem exatamente à fórmula nas duas larguras. Relatório: `docs/reopen-pixel-investigation.md`.
- Compilação do teste exit 0; análise exata da causa exit 0; Compose completo permanece exit 1 na asserção de reabertura (3315/824 pixels do display, delta máximo 1/canal). Falha diagnosticada, NÃO corrigida; não declarar persistência aprovada. Não houve execução nova em Android nem novo npm test.
- Capturas reais da rodada abertas e inspecionadas; popup de suavização cabe em 360 px, nós e ferramentas diretas conferidos. Evidência: `desktop/build/round-reopen/visual-inspection.json`.
- APK preservado e hash conferido: `esenho-v0.22.5-arm64.apk`, 7.101.634 bytes, SHA-256 `da60aee78455ba9474c585ad98ca2581f70058a6a4b7ae00eaa85c4e4416220c`. Não recompilar nem alterar a entrega 0.22.5.
- Entrega revisável: `desktop/build/round-reopen/esenho-v0.22.5-diagnostico-reabertura-muse.zip`, `entrega.sha256`, patches 01 teste / 02 relatório e estado, manifestos e `STATUS-PARA-MUSE.md`.
- `.git` e `your_files` continuam somente leitura no sandbox. Os dois commits incrementais e a cópia ficam prontos para Muse no host: `bash desktop/build/round-reopen/MUSE-FINALIZAR-REOPEN.sh`. O script exige a base dff01d3, valida fontes/APK/ZIP, recusa alterações extras/staging e faz commits locais/cópia sem build ou push. Não executar o finalizador antigo da 0.22.5.
- Watchdog próprio local independente concluiu exit 0 e removeu o marcador; runner/UI encerrados. Cron nunca instalado (crontab indisponível); template desativado preservado como evidência. Não há monitor ativo desta rodada; watchdog geral do host não foi alterado.
- Próximo trabalho de produto, em rodada separada: preservar RGB nativo no arquivo/cache ou avaliar replay determinístico, cobrindo transparência, camadas achatadas, pincéis com replay limitado e compatibilidade. Não reduzir a asserção para mascarar a perda.

## Registro dos passos — 2027-01-02 UTC

- Retomada confirmada: checkout limpo em `dff01d3` (`stroke tools in main bar`); usuário confirmou APK 0.22.5 entregue. A seção histórica abaixo que dizia commit/cópia pendentes está superada por essa confirmação.
- Escopo retomado do estado anterior (agora concluído): investigar a divergência de pixels ao salvar/reabrir, em rodada separada `desktop/build/round-reopen/`. Não recompilar 0.22.5 nem repetir npm aprovado sem mudança que justifique.
- Restrições vigentes: `.git` e diretório de entrega externos são somente leitura. Preparar patch/commit para Muse se necessário; sem push. `crontab` não está disponível neste sandbox e não há ferramenta de agendamento: preparar definição de cron para o host e registrar explicitamente que ela não foi instalada. Monitor local não sobrevive ao reinício da VM.
- Instrução aplicável: `/home/hatch/AGENTS.md` pede delegação via Codex CLI interativo PTY/Sol 6.1. Verificar se essa rota está disponível dentro do sandbox, sem contornar permissões.
- Passo 2: delegação PTY tentada uma vez; indisponível por `PermissionError` no socket de credenciais (log `desktop/build/round-reopen/delegate-pty.log`). Continuação local, sem contorno de permissões.
- Passo 3 concluído (evidência recuperada nesta retomada): teste Compose instrumentado para salvar displays/camadas antes de salvar, depois de salvar e depois de reabrir; mantém comparação exata. Runner `desktop/build/round-reopen/run-validation.py` com lock, reaproveitamento por hash, limite de 600 s por etapa e heartbeat em `watchdog-status.json`; esse monitor local encerra junto com o runner e não substitui cron após reboot. Logs/exit codes em disco. Somente teste modificado; produto/APK 0.22.5 intactos.

- Passo 4: retomada após interrupção; `ui.exit=1` e watchdog encerrado. Diferença confirmada: 3315 pixels em 1000 px e 824 em 360 px; análise anterior de 1000 mostra camadas idênticas, salvar sem mudanças e composição com delta máximo 1/canal. Investigação agora focada na representação/composição de pixels; APK e produto seguem intactos. `ps` não funciona neste sandbox (`fatal library error, lookup self`); verificar execução por lock/artefatos.

- Passo 5: capturas reais abertas e inspecionadas (suavização 360, antes/depois e diff amplificado 1000); controles cabem e traço preserva forma. Código confirma ponte straight RGBA → Bitmap premultiplicado → PNG → Bitmap → straight RGBA. Preparada coleta opcional de pixels nativos via conta-gotas no teste, com restauração da camada ativa; igualdade exata continua obrigatória. Nova execução isolada em `round-reopen/raw-validation/`, com runner/lock/heartbeat/timeout próprios; cron indisponível confirmado em `/usr/bin` e `/bin`, não instalado. Logs da primeira validação preservados em `first-validation/`.

- Passo 6: coleta nativa lançada com sessão local monitorada; compilação/UI em `round-reopen/raw-validation/`. Analisador `analyze-pixels.py` preparado para exigir correspondência exata de todos os pixels reabertos com a fórmula de premultiplicação/despremultiplicação, sem tolerância. Nenhuma alteração de produto/versão.

- Passo 7: watchdog local independente criado (`round-reopen/watchdog.py --loop`): verifica lock, detecta término, recusa sobreposição com possível filho órfão e relança runner interrompido quando seguro. Marcador persistente `watchdog.enabled`; template cron preparado para host, NÃO instalado por ausência de crontab/permissão externa. Remover marcador ao finalizar.

- Passo 8 concluído: compilação do teste exit 0; Compose exit 1 esperado pela asserção exata preservada. Analisador exit 0 confirma em TODOS os pixels: salvar não muda pixels nativos; reabrir altera RGB nativo de 3478 pixels (1000) / 915 (360), inteiramente previstos pela conversão straight→premul→straight (0 divergências da fórmula, alfa intacto). Display difere em 3315/824 pixels, delta máximo 1/canal; PNGs das camadas e metadados iguais. Evidências `pixel-analysis-final.json`, `raw-validation/`. Watchdog independente encerrou exit 0 e removeu o marcador; cron nunca instalado. Preparar relatório e entrega incremental para Muse, sem recompilar APK nem alterar produto.

- Passo 9: relatório durável em `docs/reopen-pixel-investigation.md`; capturas da execução nativa abertas e inspecionadas (barra 1000, suavização/nós/antes/depois 360), hashes e observações em `visual-inspection.json`. Causa confirmada no runtime desktop; nenhuma validação Android nova. Próxima etapa desta rodada: empacotar diagnóstico/patches e finalizador incremental para Muse.

- Passo 10: entrega incremental preparada para Muse com APK existente conferido, 2 patches/commits propostos, fontes, projetos, pixels nativos, capturas, relatórios e finalizador separado da entrega antiga. ZIP/manifestos/fontes/APK, patches reversíveis, sintaxe do finalizador e modo `--check` conferidos; resultados finais em `round-reopen/final-checks.json`; nenhum commit/cópia externa/push executado pelo sandbox.

## Histórico da entrega 0.22.5 (preservado)

Atualizado em 2027-01-02 UTC. Pedido: `PEDIDO-USUARIO.md`. Base Git: `825fcda` (0.22.4). Sem push.

## Resultado

- Produto 0.22.5: mover, editar nós e correções de traço diretamente na barra principal; pincel único. Ajustes de suavização/correção ancorados na barra. Workspace e versão conferidos por hash; sem alterações de persistência.
- Capturas reais Compose de 1000 e 360 px abertas e inspecionadas. Em 360, o popup de 304 px cabe inteiro, com estabilizador, suavização final, simplificação e continuidade legíveis. Nós e aparência também inspecionados. `desktop/build/round-0225/visual-inspection.json` guarda observações e hashes.
- `npm test` completo APROVADO, exit 0: 18 suítes Kotlin, verificações nativas/JNI e 232 testes E2E, 0 falhas/0 pulados. Ambiente: `JAVA_TOOL_OPTIONS='-XX:TieredStopAtLevel=1 -XX:ActiveProcessorCount=2 -XX:-UsePerfData'`, JDK17/cache explícitos. Logs `npm-test-sequential.log/.exit`; resumo `npm-verification.json`. NÃO repetir.
- APK pronto: `esenho-v0.22.5-arm64.apk`, 7.101.634 bytes, appId `com.jardimdanificado.esenho`, versão 0.22.5, código 22005. Somente arm64-v8a; ELF AArch64, ZIP e alinhamento válidos. Assinaturas v2/v3 verificadas; mesmo certificado da 0.22.4. SHA-256 `da60aee78455ba9474c585ad98ca2581f70058a6a4b7ae00eaa85c4e4416220c`. `apk-verification.json` e `apk.sha256` conferidos. NÃO recompilar.

## Limitação confirmada — smoke completo não aprovado

O teste Compose corrigido compilou (exit 0) e passou em 1000/360 por ferramentas diretas sem seleção prévia, ajustes, desenho, seleção sem tinta extra, mover, escalar, recolorir, duplicar, nós, aparência, excluir e undo/redo. **Falhou em ambas as larguras na igualdade dos pixels após salvar/reabrir** (`corrected-ui.exit=1`). Os JSONs antes/depois são idênticos byte a byte. Essa etapa já falhava na base 0.22.4; a execução atual isolou a divergência nos pixels. Não declarar persistência/smoke completo aprovado.

Logs, JSONs e projetos reproduzíveis em `desktop/build/round-0225/ui-original/captures-corrected/`; resumo `ui-verification.json`. Evidência anterior: `desktop/build/round-0224-compose/STATUS-PARA-MUSE.md`. Próxima investigação: comparar pixels antes/depois e replay do projeto `workflow-360.esenho`, sem reconstruir esta entrega nem ampliar a correção de barra silenciosamente.

## Proveniência e sequência

Gradle normal falhou por sockets bloqueados; tentativas completas desktop/Android não concluíram. APK final usa Workspace atual + 5 Java atuais compilados sobre classes release inalteradas da 0.22.4; classes WorkspaceKt antigas removidas, DEX inteiro regenerado por R8. Recursos relinkados com versão atual, JNI/dependências em cache reutilizados e hashados. `android-provenance.json` registra tudo; todos os inputs conferidos. Não foi rebuild Gradle/JVM integral nem reutilização de DEX antigo.

Desktop: Workspace/testes atuais compilados diretamente sobre runtime instalado 0.22.4; JNI recompilado pelo npm aprovado. Proveniência em `runtime-final-provenance.json` e `corrected-test-provenance.json`. O teste precisou remover um clique obsoleto que fechava o antigo popup de nós e agora limpava a seleção. Produto Android permaneceu igual.

Uma única execução npm final foi lançada após os drivers anteriores encerrarem. Uma sessão antiga iniciou o fallback Android logo depois, provocando sobreposição imprevista; não foi possível interromper a sessão por mensagem (tool recusou por approval policy never). Não houve segundo npm final nem compilação duplicada do APK/UI por este fechamento. UI corrigida executada após npm/APK; lock e reaproveitamento por hash impedem repetição. Histórico integral preservado em `desktop/build/round-0225/HISTORICO-ESTADO.md`.

## Commit e cópia 0.22.5 — histórico superado pelo commit dff01d3

**Registro anterior à confirmação de entrega (superado):** o sandbox mantém `.git` e `/home/hatch/workspace/your_files` somente leitura. Não contornar nem anunciar commit/cópia realizados.

Entrega revisável em `desktop/build/round-0225/`:

- `esenho-v0.22.5-entrega-muse.zip` + `entrega.sha256`: APK, capturas, projetos, logs, fontes alteradas, patches, proveniência e instruções.
- Patches 01 produto/versão, 02 testes/documentação e 03 estado final, com mensagens de commit.
- `MUSE-FINALIZAR.sh`: confere base/staging/hashes, cria 3 commits locais pequenos e copia APK/ZIP para `/home/hatch/workspace/your_files`, comparando bytes. Usa o checkout atual; não reaplicar patches sobre as mesmas alterações. Não compila, não roda npm, não faz push.

Comando histórico, NÃO executar nesta rodada: `bash /home/hatch/workspace/esenho/desktop/build/round-0225/MUSE-FINALIZAR.sh`. O script acrescenta os commits/cópia reais ao estado e grava o hash final em `MUSE-COMMIT-FINAL.txt`.

Watchdog específico desta rodada nunca foi instalado (cron externo sem escrita); definição local removida no fechamento. Watchdog geral do host preservado. Sem processos de build/teste deste fechamento pendentes.

- Passo 2: formato 12 + JNI RGBA implementados; versão package 0.22.6; testes adicionados para alfa 0..255, RGB oculto, três reaberturas, rejeição de caches inválidos preservando documento aberto, leitura PNG formatos 1..11 e transformação ativa consolidada. Ainda aguardam execução.
- Monitor próprio preparado: run-stages.py com lock/heartbeat/timeout/reuso por hash e watchdog.py independente. `crontab` ausente; cron NÃO instalado, definição host desativada preservada. Monitor local não sobrevive reboot.

- Validação 0.22.6: native exit 0; log/resultado persistidos em round-0226.

- Passo 3: biblioteca desktop recompilada exit 0; testes compartilhados em compilação com monitor ativo. Definidos scripts de compilação UI com sobreposição explícita das bibliotecas nativas novas (inclusive recursos do JAR) e APK com todos os Kotlin/Java atuais + JNI arm64 recompilado. Especificação do formato/limites em docs/project-pixel-cache.md.

- Validação 0.22.6: project-pixels exit 1; log/resultado persistidos em round-0226.

- Passo 4: compilação dos testes concluída. Primeira execução parou numa asserção do teste novo: índices negativos significam camada ativa na API existente. Corrigido o teste para usar índice positivo inexistente, sem alterar a API. Ampliada cobertura com snapshot sem EESO e três ciclos para pencil/real_sable_wash/watercolor/smudge. Compilar somente o teste atualizado sobre as classes de produto já compiladas; depois Compose, npm completo atual e APK. Primeira falha preservada no log project-pixels-first.log.
- Native Android: primeira tentativa falhou no cache ccache externo somente leitura. Cache redirecionado para round-0226; recompilação JNI em andamento, sem contorno de permissões.

- Validação 0.22.6: project-pixels-updated exit 1; log/resultado persistidos em round-0226.

- Passo 5: novo teste project-pixels APROVADO (RGBA/display exatos em todos os alfas, cache consolidado, antigos 1..11, transformação e 4 pincéis ×3 ciclos); migration APROVADO. stroke-objects parou apenas na asserção antiga format==11; atualizada para 12 e pixelEncoding explícito por camada. Recompilar os dois testes alterados, repetir as três suítes afetadas e continuar. Native Android recompilado com sucesso e bibliotecas novas stripped; proveniência salva.

- Validação 0.22.6: project-pixels-updated exit 0; log/resultado persistidos em round-0226.

- Passo 6: as três suítes project-pixels/migration/stroke-objects APROVADAS após atualização do teste de versão. Checkpoint 02 com todas as fontes e patches salvo. Compose atual em execução com JNI novo priorizado sobre as bibliotecas antigas empacotadas no runtime desktop.

- Passo 7: Compose 1000 px APROVADO inclusive igualdade exata após reabertura; 360 px em andamento. Capturas brush-1000 e reopened-1000 abertas e inspecionadas, observações/hashes em visual-inspection.json. Nenhum APK novo ainda.

- Validação 0.22.6: compose exit 0; log/resultado persistidos em round-0226.

- Passo 8: Compose completo APROVADO em 1000/360 px, sem reduzir asserção. Análise offline APROVADA: zero pixels nativos/display alterados ao salvar/reabrir em ambas as larguras; JSONs idênticos e arquivos no formato 12. pixel-exact-verification.json registra todas as comparações/hashes. Screenshots smoothing-360 e reopened-360 também abertos e inspecionados: popup inteiro e legível, desenho íntegro; visual-inspection.json atualizado. npm test atual iniciado uma única vez, monitor ativo.

- Passo 9: hashes de todas as fontes de produto/testes conferidos, iguais à execução aprovada das suítes e ao fluxo Compose/npm em andamento. Sintaxe dos scripts e do finalizador validada. Monitor independente reiniciado após detectar lock livre; runner/testes não foram reiniciados nem duplicados. Memória extra do snapshot documentada; sidecars comprimidos dos projetos de teste: 7116/2907 bytes para 1000/360 (614400 bytes sem compressão em cada projeto).

- Validação 0.22.6: npm-test exit 0; log/resultado persistidos em round-0226.

- Validação 0.22.6: android-native exit 0; log/resultado persistidos em round-0226.

- APK direto: android-javac: OK; log e código de saída persistidos.

- Passo 10: npm test completo APROVADO, exit 0, única execução final: 19 suítes Kotlin, verificações nativas/JNI e 232 E2E (0 falhas/cancelados/pulados). npm-verification.json salvo. NÃO repetir sem nova alteração/falha. JNI arm64 confirmado atualizado (CMake sem trabalho adicional na etapa final). APK direto com todos os Kotlin/Java atuais em compilação; sem Gradle por restrições de sockets já conhecidas.

- Passo 11: compilação Android Java aprovada; compilação integral Kotlin/Compose atual segue ativa sob timeout de 900 s por comando e monitor externo da etapa. Não há builds/testes duplicados. npm completo, comparação nativa/display e capturas já concluídos e preservados; APK e commits ainda não anunciados como prontos.

- Contingência registrada durante a espera do APK: se a compilação integral Kotlin exceder 900 s, preservar seu log/erro e usar as classes Android verificadas da 0.22.5 em round-0225/android-direct/classes, substituindo integralmente Bridge e ProjectIO (únicos Kotlin alterados conferidos contra android-source-checkpoint.json), recompilando Java e regenerando todo DEX com R8. Comparação salva em android-cached-source-comparison.json; contingência ainda NÃO usada. Não repetir npm/Compose. JNI atual precisa continuar o novo recompilado, não o antigo.

- APK direto: android-kotlin: OK; log e código de saída persistidos.

- APK direto: android-aapt-compile: OK; log e código de saída persistidos.

- APK direto: android-aapt-link: OK; log e código de saída persistidos.

- Passo 12: compilação INTEGRAL dos Kotlin Android APROVADA, exit 0, após cerca de 11 minutos; Java e aapt compile/link também exit 0. Contingência NÃO usada (script preservado somente em checkpoints/contingency-not-used.py). Todos os Kotlin/Java atuais entram no APK; classes antigas de aplicação e DEX antigos não são reutilizados. R8 completo em execução, depois alinhar/assinar/verificar.

- APK direto: android-r8: OK; log e código de saída persistidos.

- APK direto: android-zipalign: OK; log e código de saída persistidos.

- APK direto: android-sign: OK; log e código de saída persistidos.

- APK direto: apk-signature: OK; log e código de saída persistidos.

- APK direto: apk-alignment: OK; log e código de saída persistidos.

- APK direto: apk-badging: OK; log e código de saída persistidos.

- APK direto: APK 0.22.6 arm64 gerado, alinhado e assinado; conferir logs apk-signature e apk-badging e proveniência antes da entrega.

- Validação 0.22.6: android-build exit 0; log/resultado persistidos em round-0226.
