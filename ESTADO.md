# Estado da v0.22.4

Atualizado em 2027-01-02 (UTC).

## Situação para retomar

**0.22.4 ainda não fechada.** A causa do gesto fora do canvas foi reproduzida e o reenquadramento passou nas larguras 1000/360 em teste sem janela. Oito capturas anteriores foram abertas, mas faltam imagens após a correção. APK arm64 existente verificado, assinatura release válida e igual à 0.22.3. `.git` e `~/workspace/your_files/` são somente leitura nesta sessão; Xvfb e Gradle não conseguem abrir sockets locais. Commit, cópia e validação visual nova permanecem bloqueados. Compilações/testes ainda ativos são registrados abaixo; não anunciar aprovação sem exit 0. Não incrementar a versão outra vez, não iniciar timelapse/export e não fazer push.

## Objetivo
Fechar a v0.22.4 pendente: remover barra, painel e categoria de guia; manter um único pincel e edição de traço no fluxo normal. Entregar commit local e APK assinado arm64 em `~/workspace/your_files/`, sem push.

## Estado inicial
- Alterações existentes ainda serão inspecionadas e preservadas.
- Falha relatada no `--ui-smoke-test`: `recordedStrokes`, `CompactBarsTest:61`, ou timeout.
- Ambiente visual informado: `/tmp/xlibs`, `/tmp/cacerts-ui`, `xvfb-run`, Skiko SOFTWARE e trustStore via `JAVA_TOOL_OPTIONS`.

## Plano
1. Inspecionar instruções locais, alterações pendentes e receita em `~/workspace/codex-briefs/r20f-record.log`.
2. Reproduzir e diagnosticar o smoke test; corrigir a causa.
3. Executar a validação visual e abrir screenshots para inspeção.
4. Executar `npm test` e verificações necessárias à versão.
5. Gerar e verificar APK assinado arm64, copiando para `~/workspace/your_files/`.
6. Registrar resultados e criar commit simples da v0.22.4, sem push.

## Registro
- Criado este arquivo antes da investigação, conforme solicitado.

## Coordenação entre sessões (03:58 UTC)
Há uma revisão independente do brief original neste mesmo checkout. Evidências já conferidas e limitação visual estão em `docs/close-0224-review.md`. A execução de `/tmp/esenho-orq2.md` (runner PID 47505) fica responsável por alterações de código, commit e publicação; a sessão de revisão evita mutações concorrentes nesses itens. Atenção: package.json já está em 0.22.4 e não precisa de novo incremento para fechar esta versão.

### Inspeção e primeira reprodução
- Confirmada versão `0.22.4` no `package.json`, com mudanças pendentes de unificação do pincel e remoção da UI separada de traços.
- O teste já contém `resetView` após o layout e validação explícita de coordenadas. O registro anterior identificou início em `x=-6,875` na janela estreita sem esse ajuste.
- Primeira tentativa nesta sessão interrompida antes de iniciar o app: o wrapper Gradle tentou criar um lock em `/home/hatch/.gradle` e recebeu `Read-only file system`. Em investigação um cache gravável local e o ambiente Xvfb.
- `npm test` iniciado; resultado ainda pendente.

### Bloqueios confirmados nesta sessão
- Correção da observação inicial sobre Xvfb: o wrapper iniciou, mas o servidor **não** conseguiu criar listeners locais/Unix (`Cannot establish any listening sockets`). O Java terminou com `Can't connect to X11 window server`; nenhum novo screenshot foi produzido nesta sessão até aqui.
- Tentativa real de `git add ESTADO.md`: falhou com `Unable to create .../.git/index.lock: Read-only file system`. O perfil fornecido monta `.git` somente para leitura; commit neste checkout está bloqueado pelo ambiente.
- Cache Gradle copiado para `.gradle/` (ignorado pelo Git), para tentar recompilar sem escrever no cache global.
- Logs atuais: `/tmp/esenho-v0224-ui.log`, `/tmp/esenho-v0224-ui-direct.log`, `/tmp/esenho-v0224-xserver.log`, `/tmp/esenho-v0224-desktop-build.log`, `/tmp/esenho-v0224-npm.log`.

### Diagnóstico funcional e revisão visual
- Reexecutada a reprodução headless já existente: câmera herdada mapeia o começo do gesto em `[313.125, 38.4375]` na janela larga e `[-6.875, 38.4375]` na estreita. Após `resetView`, um único traço é registrado em **1000 e 360 px**, sem relaxar a asserção.
- Aberto e inspecionado `ui-unified-brush-narrow.png` (captura anterior, 03:22 UTC): confirma documento cortado à esquerda, compatível com a causa diagnosticada.
- Abertos `ui-unified-selected-wide.png` e `ui-unified-interface-narrow.png` (capturas anteriores): seleção usa a barra existente e o menu não contém a barra/painel removidos. São evidências anteriores ao ajuste de câmera; não comprovam uma execução visual corrigida.
- Adicionada regressão permanente `StrokeViewportTest.kt` ao smoke headless, reproduzindo a câmera herdada e exigindo exatamente um traço após reenquadrar nas duas larguras. A falha do smoke visual agora também informa largura e registros encontrados.
- Gradle com cache gravável continua bloqueado: `java.net.SocketException: Operation not permitted` ao criar o socket do daemon. Build Android assinado arm64 iniciado pela receita oficial `make apk-meu`; aguardando resultado.

### Verificação independente complementar (04:00 UTC)
- Outra execução da reprodução headless terminou com `VIEWPORT_REGRESSION_EXIT=0`; log `desktop/build/original-review-0224-viewport.log`.
- APK existente conferido: assinatura release v2 válida (CN=Esenho), versão 0.22.4/código 22004, somente arm64-v8a; SHA-256 `9b0756d7fd88429f8f3d88072add3692f3412f515c8297277d153eee7e85ed02`.
- Oito capturas anteriores abertas pela revisão independente, incluindo cor, nós, aparência e dinâmica; detalhes em `docs/close-0224-review.md`. A largura estreita ainda exige captura após correção.
- Próxima rodada decidida: primeiro consolidar o fluxo unificado com validação visual larga/estreita e concluir as pendências de entrega; timelapse/export fica para depois desse fechamento. Não iniciar versão nova enquanto 0.22.4 não estiver fechada.
- Preservar as regras de Jardel: bug relatado vira **Problema -> Certo literal** no brief; um pincel, edição no canvas/barra de seleção; `npm version patch` uma vez por rodada, um commit simples, APK assinado arm64, sem push.

### Achado da revisão do teste novo (04:02 UTC)
`strokeViewportTest(context)` foi acrescentado duas vezes em `SmokeTest.kt` (antes de criar o engine principal e após `interactionRegressionTest`). A segunda chamada cria outro EsenhoEngine e reinicializa o JNI global; remover a duplicação e manter só a chamada anterior à criação do engine principal antes do fechamento.

### Coordenação do checkout
- Detectado `docs/close-0224-review.md` sendo mantido por outra sessão de revisão. Preservado seu conteúdo.
- A regressão `strokeViewportTest(context)` deve ser chamada **uma vez, antes** de criar a engine principal do smoke: ela cria outra engine e reinicializa o estado JNI global. Removida uma segunda chamada que apareceu concorrentemente após `interactionRegressionTest`; naquele ponto invalidaria o documento da engine principal.
- Compilação completa atual das 131 fontes desktop/compartilhadas em andamento, saída isolada em `desktop/build/v0224-classes`, log `/tmp/esenho-v0224-kotlin.log`. Não alterar essas fontes até concluir essa validação.

### APK existente
- A reconstrução por `make apk-meu` falhou antes das tarefas do projeto: socket do daemon Gradle recusado (`Operation not permitted`, exit 2 do make).
- Já existe `esenho-v0.22.4-arm64.apk`, gerado às 00:53 UTC, e é idêntico ao `android/app/build/outputs/apk/release/app-release.apk`. Todas as fontes Android alteradas e `package.json` têm mtime anterior ao APK; isso é evidência temporal, não substitui um build reproduzido.
- SHA-256: `9b0756d7fd88429f8f3d88072add3692f3412f515c8297277d153eee7e85ed02`. `aapt`: applicationId `com.jardimdanificado.esenho`, versionName `0.22.4`, versionCode `22004`.
- O destino `~/workspace/your_files/` está fora das raízes graváveis declaradas para esta sessão (somente o checkout e `/tmp`). Não há entrega nova nesse destino nem build novo validado nesta sessão.

### Retomada quando o ambiente permitir concluir
1. Manter 0.22.4: o incremento patch desta rodada já está pendente em package.json.
2. Encerrar builds concorrentes antes de validar. Usar XDG_DATA_HOME/XDG_CACHE_HOME temporários, `/tmp/xlibs/extracted/usr/lib/x86_64-linux-gnu` em LD_LIBRARY_PATH, trustStore `/tmp/cacerts-ui` e `-Dskiko.renderApi=SOFTWARE`.
3. Executar `xvfb-run -a ./desktop/run.sh --ui-smoke-test`, conferir exit 0 e abrir capturas novas de pincel/seleção/nós/aparência nas duas larguras. Capturas anteriores não encerram essa pendência.
4. Com os checks aprovados, verificar assinatura/ABI/versão do APK e copiar `esenho-v0.22.4-arm64.apk` para `~/workspace/your_files/`.
5. Fazer um único commit simples incluindo as alterações da rodada e este estado; sem push. O perfil atual bloqueia `.git`, sockets e escrita no destino externo, então estas etapas não podem ser anunciadas como concluídas aqui.

### Evidências preservadas e checks
- Copiados os logs dos bloqueios, assinatura do APK existente e reprodução headless para `desktop/build/v0224-evidence/` (diretório de build ignorado).
- Verificação própria do APK concluída: assinatura v2 válida, certificado SHA-256 `321396ed7d7520923c7d332cef633ee718b0986268d02564fab8ad1a98147827`, somente `arm64-v8a`.
- `git diff --check` passou.
- `npm test` passou pelas verificações nativas de replay, persistência, edição de amostras/nós, aparência, histórico, compatibilidade EESO v1–v4 e benchmarks em 128×96 e 1024×768. Ainda executa a compilação da integração Kotlin; aguardar exit code final antes de chamá-lo de aprovado.
- Compilação direta completa continua ativa (CPU confirmada); detectada outra compilação paralela mantida pela sessão revisora. Não iniciar novos builds/testes duplicados.

### Documentação revisada (04:05 UTC)
A sessão de revisão independente atualizou `desktop/README.md`: fluxo do pincel único, seleção no canvas/contato prolongado, edição na barra de seleção e comandos atuais de validação. Retiradas instruções obsoletas de sistema de guias, espaços Raster/Vetor e painéis separados. Nenhuma fonte de produto ou teste foi alterada por essa revisão durante a compilação.


## Execução efetiva desta continuação (2027-01-02 UTC)

O plano foi executado até os limites de acesso desta sessão. **A versão ainda não está fechada:** smoke visual, novo build Android, cópia para `your_files` e commit encontram bloqueios concretos abaixo. Nenhum push foi executado. A versão permanece 0.22.4.

### 1. Inspeção
- Lidos este estado, as instruções de `/home/hatch/workspace/AGENTS.md`, o registro `~/workspace/codex-briefs/r20f-record.log`, a revisão independente e os scripts/fontes relevantes.
- Preservadas as alterações existentes. O antigo PID 47505 já não existe nesta continuação.

### 2. Diagnóstico e correção
- Causa reproduzida anteriormente e conferida: o teste cria documento 320×240 diretamente no engine, preserva câmera do documento 1080×1920 e depois estreita a janela. O início (80,70) passa de x=313,125 para x=-6,875; o canvas não recebe o começo do gesto.
- `exerciseStrokeMenu` já chama `resetView` depois do layout e valida cada ponto dentro do viewport. A asserção de exatamente uma pincelada permanece intacta.
- Acrescentado `desktop/src/main/kotlin/app/esenho/desktop/StrokeViewportTest.kt`, chamado pelo smoke sem display: reproduz a câmera fora da tela e emite o gesto real de mouse após o reenquadramento nas larguras 1000/360, exigindo uma única pincelada editável.
- Compilação Kotlin completa tentada via compilador em cache; processo terminou com exit 143, sem diagnóstico de compilação. Compilação incremental dos arquivos de UI/teste alterados e smoke sem display: aguardando resultado nesta execução.
- Nova tentativa de `--ui-smoke-test` com Xvfb falhou: `Cannot establish any listening sockets`; o wrapper também encontrou cache Gradle somente leitura. Lançamento Java direto falhou com `Can't connect to X11 window server using ':99'`. **Smoke visual não passou.**
- Evidências: `desktop/build/close-0224-ui-smoke.log`, `close-0224-xvfb-current.log`, `close-0224-ui-direct.log`, `close-0224-compile.log`, `close-0224-incremental-compile.log`, `close-0224-headless-smoke.log`.

### 3. Capturas abertas e inspecionadas nesta sessão
- `desktop/build/ui-unified-brush-wide.png` e `ui-unified-selected-wide.png`: pincel único e seleção no fluxo normal.
- `ui-unified-color-wide.png`, `ui-unified-nodes-wide.png`, `ui-unified-appearance-wide.png`, `ui-unified-gesture-wide.png`: cor, nós, aparência e parâmetros acessíveis no fluxo existente.
- `ui-unified-brush-narrow.png` e `ui-unified-interface-narrow.png`: menu sem painel/barra separados e canvas cortado à esquerda, coerente com a câmera antiga.
- **As oito capturas são anteriores à correção.** O sandbox impede novas capturas da UI; elas não validam o fluxo estreito após o reenquadramento.

### 4. Testes
- `npm test` executado novamente, ainda em andamento no momento deste registro; log `desktop/build/close-0224-npm-test.log`.
- `node tests/test_stroke_vocabulary.js`: exit 0, incluindo remoção de barras/painéis separados e preset convertido para tinta comum.
- `git diff --check`: exit 0.

### 5. APK
- Novo `assembleRelease -PesenhoAbis=arm64-v8a` tentado com Gradle 8.9 em cache e cache de usuário gravável: exit 1 antes de compilar, pois o daemon recebe `java.net.SocketException: Operation not permitted` ao abrir socket local. Log `desktop/build/close-0224-android-build.log`.
- APK existente `esenho-v0.22.4-arm64.apk` verificado novamente: assinatura v2 válida, certificado CN=Esenho; pacote `com.jardimdanificado.esenho`, versionName `0.22.4`, versionCode `22004`, somente `arm64-v8a`.
- SHA-256 do APK: `9b0756d7fd88429f8f3d88072add3692f3412f515c8297277d153eee7e85ed02`; idêntico a `android/app/build/outputs/apk/release/app-release.apk`.
- SHA-256 do certificado: `321396ed7d7520923c7d332cef633ee718b0986268d02564fab8ad1a98147827`.
- Nenhum arquivo de `android/app/src`, `src` ou `package.json` está mais novo que o APK; as mudanças posteriores são de testes desktop/documentação. Isso não substitui um novo build.
- Cópia tentada para `/home/hatch/workspace/your_files/esenho-v0.22.4-arm64.apk`: exit 1, `Read-only file system`. O artefato continua na raiz, **não foi entregue em `your_files`**.
- Evidências: `desktop/build/close-0224-apk-verification.log`, `close-0224-apk-copy.log`.

### 6. Commit e entrega
- `git add` e `git commit -m 'v0.22.4'` tentados: `.git/index.lock: Read-only file system`. **Commit não criado**; HEAD continua `ce9ab84`.
- Evidências: `desktop/build/close-0224-git-stage.log`, `close-0224-git-commit.log`.
- As restrições atuais permitem escrever nos arquivos do projeto, mas montam `.git` e `your_files` como somente leitura; sockets locais também são bloqueados. A política de aprovação desta sessão é `never`, portanto não há elevação disponível para concluir esses itens.
- Pendências para fechar: smoke visual com novas capturas em 1000/360, build Android, cópia do APK verificado e commit simples `v0.22.4`, em ambiente que permita essas operações. Não incrementar a versão novamente nem fazer push.
