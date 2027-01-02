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
