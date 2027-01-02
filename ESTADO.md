# Estado do Esenho — v0.22.4 entregue

Atualizado em 2027-01-02 (UTC).

## Situação para retomar

**v0.22.4 commitada e APK entregue.** HEAD conferido: `02bc2af` (`one brush, no stroke bar`); `package.json` em `0.22.4`. O APK da raiz e o de `/home/hatch/workspace/your_files/` têm o mesmo SHA-256. A informação anterior de que o commit e a entrega ainda estavam pendentes ficou superada.

Esta rodada consolida documentação e validação do pincel único. Não altera código de produto, versão nem formato de projeto; não requer outro APK. Há uma alteração no teste de viewport para produzir capturas reais do canvas sem display. O smoke completo dos menus Compose após a correção de câmera continua pendente por bloqueio de sockets do sandbox. Nenhum push.

## Regras de produto e de entrega

- Um único pincel; sem guia, barra, painel ou categoria separados de traços. Edição no canvas e na barra de seleção existente.
- Capturas precisam ser abertas e inspecionadas; distinguir canvas sem display de interface completa.
- Um commit simples por rodada; sem push. Incrementar patch uma vez quando houver nova rodada de produto. Esta rodada de teste/documentação mantém `0.22.4`.
- `.git` e `/home/hatch/workspace/your_files/` são somente leitura neste sandbox: **o Muse precisa commitar esta rodada e copiar as evidências**. Não tentar elevação, outro checkout ou contornar as montagens.

## Decisão de próximos passos

**Timelapse/export da antiga fase 5 fica adiado.** A prioridade agora é consolidar o desenho e a edição pelo pincel normal. Não retomar automaticamente planos históricos de guias ou painéis removidos.

1. **Executado nesta rodada:** reconciliar estado/entrega com o Git e o APK reais, repetir verificações, gerar e olhar capturas do reenquadramento em 1000/360 e esclarecer o escopo histórico da documentação.
2. **Próxima ação de validação:** em ambiente com servidor gráfico, executar o smoke completo e abrir capturas novas de pincel, seleção, transformação, cor, nós e aparência em 1000/360. O Muse pode executar os comandos abaixo; a decisão de projeto permanece esta.
3. **Próxima rodada de produto, depois da validação:** priorizar regressões concretas do fluxo desenhar → selecionar → editar → desfazer/refazer → salvar/reabrir, especialmente no Android estreito. Registrar o problema observado e o comportamento correto antes de alterar código. Não criar outra ferramenta ou UI separada para resolver essas regressões.
4. Reavaliar timelapse/export apenas após esse fluxo estar validado. A existência de replay interno não comprova cobertura de todos os pincéis, fidelidade temporal ou exportação de vídeo pronta.

## Trabalho desta rodada

- `StrokeViewportTest.kt` mantém a reprodução da câmera herdada e a exigência de exatamente uma pincelada editável em cada largura. Agora renderiza o canvas compartilhado e grava `desktop/build/viewport-regression-1000.png` e `viewport-regression-360.png`.
- `desktop/README.md` explica essas capturas e seu limite: sem barras, menus ou pop-ups Compose.
- `docs/stroke-object-prototype.md` agora começa pelo fluxo real da 0.22.4. Os relatos das fases 2–4 foram preservados como históricos, inclusive os nomes de UI já removidos; não são instruções para restaurá-los.
- Este estado substitui o diário anterior contraditório. O histórico completo continua no Git e a revisão antiga está em `docs/close-0224-review.md`, datada e referente à situação anterior ao commit.

## Verificações desta rodada

- **Viewport: exit 0.** Teste atualizado compilado diretamente com Kotlin em cache e executado contra o runtime desktop existente da 0.22.4 e JNI real, com diretórios XDG isolados. Reproduziu início em x=313,125 na largura larga e x=-6,875 na estreita antes do reset; após reenquadrar, exatamente uma pincelada editável nas duas larguras. Isso não equivale a rebuild integral do desktop. Log: `desktop/build/round-0224-consolidation/viewport.log`; código de saída: `viewport.exit`.
- **npm test: exit 0.** Geração e verificações de catálogos/pincéis, replay nativo/JNI, persistência/migração, 18 suítes Kotlin do editor e **232 testes E2E aprovados, zero falhas**. Log exclusivo `desktop/build/round-0224-consolidation/npm-test.log`; código de saída em `npm-test.exit`.
- **Captura da UI completa: bloqueada.** Nova tentativa de Xvfb terminou com exit 1, `Cannot establish any listening sockets`. Log: `desktop/build/round-0224-consolidation/xvfb.log`. Não repetir a mesma tentativa neste sandbox nem anunciar aprovação do smoke Compose.
- `git diff --check`: exit 0 após as alterações finais.

## Capturas abertas e inspecionadas

**Novas, desta rodada:** `desktop/build/viewport-regression-1000.png` (1000×800) e `viewport-regression-360.png` (360×800). Nas duas, documento inteiro enquadrado, margens visíveis e pincelada azul contínua dentro do documento. São capturas do canvas pelo renderizador compartilhado, **sem a interface Compose**; validam visualmente o reenquadramento do teste, não seus menus.

**Anteriores, também abertas nesta rodada:** `desktop/build/ui-unified-selected-wide.png`, `ui-unified-appearance-wide.png` e `ui-unified-interface-narrow.png`. Mostram seleção/aparência na UI existente e menu estreito sem os controles removidos. A estreita ainda mostra o documento cortado da câmera antiga. Não usar essas imagens como prova da UI corrigida.

## APK conferido

- Artefato pronto: `/home/hatch/workspace/esenho/esenho-v0.22.4-arm64.apk`.
- Entrega já existente e idêntica: `/home/hatch/workspace/your_files/esenho-v0.22.4-arm64.apk`.
- Pacote `com.jardimdanificado.esenho`; versão `0.22.4`; código `22004`; assinatura v2 válida, CN=Esenho; somente ABI `arm64-v8a`, conferida com `aapt`.
- SHA-256 do APK: `9b0756d7fd88429f8f3d88072add3692f3412f515c8297277d153eee7e85ed02`.
- SHA-256 do certificado: `321396ed7d7520923c7d332cef633ee718b0986268d02564fab8ad1a98147827`.
- Assinatura verificada novamente com `apksigner` do SDK 34. Log: `desktop/build/round-0224-consolidation/apk-verification.log`. Nenhum APK novo foi compilado ou entregue nesta rodada de teste/documentação.

## Passagem para o Muse

Após os checks finais, fazer **um commit simples** com os quatro arquivos desta rodada:

```sh
git add ESTADO.md desktop/README.md docs/stroke-object-prototype.md desktop/src/main/kotlin/app/esenho/desktop/StrokeViewportTest.kt
git commit -m 'consolida validação do pincel único'
```

As alterações já estão no checkout. O patch de referência está em `desktop/build/round-0224-consolidation/round.patch` e a mensagem em `COMMIT_MESSAGE.txt`, na mesma pasta. Não reaplicar o patch sobre este checkout já alterado. Nenhum commit novo foi criado aqui, pois `.git` é somente leitura.

Copiar as duas imagens novas para `your_files`, preservando o APK 0.22.4 já entregue:

```sh
cp desktop/build/viewport-regression-1000.png desktop/build/viewport-regression-360.png /home/hatch/workspace/your_files/
```

O pacote `desktop/build/round-0224-consolidation/esenho-v0.22.4-validacao.zip` reúne estado, patch, mensagem, capturas e logs finais para o Muse copiar também. O APK verificado da raiz está pronto para recópia se necessário. Não fazer push.

Para a validação gráfica pendente, usar dados temporários e executar em sequência, em ambiente com X11 funcional:

```sh
XDG_DATA_HOME="$(mktemp -d /tmp/esenho-ui-data-XXXXXX)" XDG_CACHE_HOME="$(mktemp -d /tmp/esenho-ui-cache-XXXXXX)" xvfb-run -a ./desktop/run.sh --ui-smoke-test
```

Conferir exit 0 e abrir `desktop/build/ui-unified-*.png`, com atenção à seleção e aos menus na largura estreita. A compilação normal pelo Gradle é necessária para incluir o teste atualizado no smoke geral.
