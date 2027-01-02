# Esenho 0.22.8 — fechamento concluído em 2027-01-02

Produto, testes finais, APK assinado arm64 e screenshots conferidos. Commits e cópia externa estão preparados para o Muse no host; não foram executados neste sandbox, onde `.git` e `/home/hatch/workspace/your_files` são somente leitura. **Sem push.**

## Escopo e versão

Base `a386d9c` (0.22.6). A rodada reúne exportação escalada e timelapse por replay, Refino local em um único acesso, Smudge/Blend antes de Mover/Nós, edição de pincel/propriedades da seleção com replay e limpeza completa do contorno ao desselecionar. `package.json` está em **0.22.8**, Android versionCode **22008**. O plano de commits preserva os patches intermediários 0.22.7 e 0.22.8; existe somente um APK final desta entrega.

## Validação final

- **21 suítes compartilhadas aprovadas**, em uma execução final exit 0: edição do pincel selecionado, replay/export, pixels de projeto, modelos/migração, objetos, presets, restauração, comandos, dinâmica, edição, picking, refino e geometria; cobertura de 106 pincéis nativos.
- **Compose completo aprovado em 1000 e 360 px**, exit 0: desenho, seleção, movimento/escala, edição de pincel, cor, duplicação, nós, aparência, exclusão, undo/redo, salvar/reabrir e diálogo de exportação.
- Comparações **exatas** de RGBA nativo/display/metadados ao salvar/reabrir, sem tolerância. Canvas com auxiliares ocultos e canvas desselecionado são idênticos; os controles aparecem na seleção ativa.
- Provas C/JNI finais e sete grupos de regressão previamente aprovados reutilizados com hashes conferidos. E2E **232/232**, zero falhas/pulados. Não afirmar chamada única nova de `npm test`: os grupos foram executados separadamente; modelos e UI atuais foram revalidados.
- Oito screenshots finais abertos e inspecionados nesta sessão: Refino local, canvas desselecionado, seleção editada e timelapse nas larguras 1000/360; controles e ação ZIP legíveis. Hashes/notas em `desktop/build/final-0228/visual-inspection.json`.

Resultados: `validation-summary.json`, `pixel-exact-verification.json`, `shared-editor-result.json`, `ui-validation-result.json` e logs em `desktop/build/final-0228/`. Tentativas anteriores que falharam ficam como histórico; não representam os resultados finais.

## APK final

- Arquivo: `esenho-v0.22.8-arm64.apk` (também incluído no pacote de entrega).
- AppId `com.jardimdanificado.esenho`; versão **0.22.8 / 22008**; somente **arm64-v8a**, ELF AArch64.
- **7.122.114 bytes**; SHA-256 `f7d25ef1922ccd73b050b2fe71bedae7b4c1151986db6fd3163d9104be8a30d8`.
- Assinaturas **v2/v3 válidas**, mesmo certificado da 0.22.5: SHA-256 `321396ed7d7520923c7d332cef633ee718b0986268d02564fab8ad1a98147827`. Integridade ZIP, alinhamento e símbolos JNI/DEX RGBA/replay conferidos.
- Compilação offline das 88 fontes Android Kotlin/Java aprovada, seguida de recompilação do único `EsenhoCanvasView.kt` alterado ao corrigir o contorno; as outras 87 fontes foram conferidas por hash. **DEX integral novo via R8**, recursos relinkados, JNI arm64 final conferido. Não foi build Gradle; dependências/recursos/configuração release já resolvidos foram reutilizados. `android-provenance.json`, `android-full-compiled-sources.json` e `apk-verification.json` documentam a cadeia. Não recompilar o APK aprovado.

A UI desktop usa fontes atuais sobre runtime Compose já instalado; aliases ABI encaminham nomes internos Kotlin `$esenho_desktop` para corpos `$main`. Fonte da ferramenta e hashes antes/depois estão no pacote. O APK Android e os testes compartilhados não usam esses aliases. Sem validação em aparelho Android físico, caneta/toque ou integração de janela AWT/X11 nesta rodada.

## Commits e cópia para o Muse

Entrega em **`desktop/build/final-0228/`**:

- `esenho-v0.22.8-entrega-muse.zip`: APK, fontes, quatro patches, projetos, screenshots, logs, hashes, proveniência e finalizador.
- `entrega.sha256` e `PACKAGE-MANIFEST.json`: hashes dos artefatos e de cada entrada.
- `final-checks.json`: resultado da conferência final do pacote/finalizador. Não confundir com logs históricos de falha.
- Quatro commits locais preparados: produto/export 0.22.7; edição/seleção/versão 0.22.8; testes; documentação/estado. Patches reconstruídos byte a byte a partir da base; mensagens em `*-COMMIT_MESSAGE.txt`.

Conferir no checkout atual:

```bash
bash desktop/build/final-0228/MUSE-FINALIZAR.sh --check
```

O Muse deve executar **no host**, depois da conferência, para criar os quatro commits e copiar APK/ZIP para `/home/hatch/workspace/your_files`, com comparação de hashes:

```bash
bash desktop/build/final-0228/MUSE-FINALIZAR.sh
```

O finalizador é retomável após commits parciais, confere base/staging/fontes/pacote e registra os hashes reais em `MUSE-COMMIT-*.txt`, `MUSE-COMMIT-FINAL.txt` e `MUSE-GIT-STATUS.txt`. **Nenhum commit ou cópia externa realizado aqui; nenhum push.** Não executar finalizadores antigos das rodadas 0227/0228.

## Encerramento

Runners finais encerrados; watchdog específico local desativado ao fechar. Cron nunca instalado (indisponível neste ambiente); nenhum monitor desta rodada sobrevive reboot. Watchdog geral do host preservado. Histórico anterior arquivado em `desktop/build/final-0228/HISTORICO-ESTADO.md` e incluído no pacote. Não repetir testes/builds já aprovados sem mudança ou nova falha.
