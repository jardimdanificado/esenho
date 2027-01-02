# Estado do Esenho — 0.22.5 preparada para entrega ao Muse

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

## Commit e cópia — ação final do Muse no host

**Ainda pendentes:** o sandbox mantém `.git` e `/home/hatch/workspace/your_files` somente leitura. Não contornar nem anunciar commit/cópia realizados.

Entrega revisável em `desktop/build/round-0225/`:

- `esenho-v0.22.5-entrega-muse.zip` + `entrega.sha256`: APK, capturas, projetos, logs, fontes alteradas, patches, proveniência e instruções.
- Patches 01 produto/versão, 02 testes/documentação e 03 estado final, com mensagens de commit.
- `MUSE-FINALIZAR.sh`: confere base/staging/hashes, cria 3 commits locais pequenos e copia APK/ZIP para `/home/hatch/workspace/your_files`, comparando bytes. Usa o checkout atual; não reaplicar patches sobre as mesmas alterações. Não compila, não roda npm, não faz push.

Executar no host: `bash /home/hatch/workspace/esenho/desktop/build/round-0225/MUSE-FINALIZAR.sh`. O script acrescenta os commits/cópia reais ao estado e grava o hash final em `MUSE-COMMIT-FINAL.txt`.

Watchdog específico desta rodada nunca foi instalado (cron externo sem escrita); definição local removida no fechamento. Watchdog geral do host preservado. Sem processos de build/teste deste fechamento pendentes.
