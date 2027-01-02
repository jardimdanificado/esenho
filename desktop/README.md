# Esenho para Linux

O editor desktop usa os painéis Compose, o motor Kotlin, os projetos `.esenho`, os pincéis/filtros C e o runtime QuickJS da versão Android. A interface mantém o tema Gruvbox, os painéis de pincéis, cores, camadas, animação, efeitos, seleção, transformação e scripts.

A adaptação está em `src/main/kotlin/app/esenho/desktop`. `prepare-sources.py` gera as fontes JVM a partir das fontes Android durante a compilação. Não edite `build/generated/editor`: alterações nos painéis e no motor devem continuar nas fontes compartilhadas do Android. Serviços de desktop substituem armazenamento Android, seleção de arquivos, bitmaps, eventos de entrada e exportação de vídeo. Nenhuma WebView ou versão web é usada.

## Executar

Requisitos de compilação: Linux, JDK 17, Node.js, Python 3, CMake 3.22 ou superior e compilador C. O wrapper Gradle do repositório baixa as dependências na primeira execução. Os scripts usam `JAVA_HOME` ou o JDK 17 instalado para este projeto.

```sh
./desktop/run.sh
```

FFmpeg deve estar no `PATH` para exportar WebP e WebM. PNG, JPEG, GIF e importação de WebP funcionam sem FFmpeg. Os arquivos são escolhidos em diálogos nativos do sistema.

Os dados do editor ficam em `$XDG_DATA_HOME/esenho` ou `~/.local/share/esenho`; o cache fica em `$XDG_CACHE_HOME/esenho` ou `~/.cache/esenho`. Preferências, pincéis personalizados, paletas, scripts e o autosave ficam separados dos dados do Android.

## Desenhar e editar (0.22.5)

Use o pincel normal para desenhar. Cada pincelada conserva um registro editável no motor; não é preciso trocar de espaço ou escolher outro pincel para editá-la.

Na barra principal, **Mover no canvas** seleciona e transforma a pincelada; **Editar nós no canvas** ativa a edição direta das âncoras e alças, mesmo sem seleção prévia. Com o pincel ativo, também é possível manter o contato sobre a pincelada para selecioná-la. A barra de seleção oferece **Mover, escalar ou girar**, **Editar nós**, **Recolorir seleção**, **Duplicar seleção**, **Apagar seleção** e **Aparência da seleção**. **Deselecionar** ou **Voltar a pintar** encerra a edição.

Em **Editar nós**, arraste âncoras e alças no canvas. Dois cliques (dois toques no Android) no contorno inserem um nó. O menu permite escolher o tipo do nó, selecionar todos, inserir um nó no meio ou remover nós. A aparência da seleção altera a pincelada existente.

Os parâmetros fixados mostram nome e valor. Arraste para ajustar ou toque para abrir o slider e digitar um valor; **Enter** ou sair do campo confirma a edição. O botão de pincéis nessa mesma barra abre o seletor de pincéis e presets; as abas Rápidos, Completo e Curvas continuam disponíveis nesse painel. A barra separada de pincéis foi removida.

Camadas têm seu gerenciador e controles de visibilidade, ordem, opacidade e edição. As amostras de cor têm rolagem horizontal. A edição de pinceladas usa o canvas e a barra de seleção; não há barra, painel ou categoria de guias/traços separados.

Para exercitar as barras em janelas de 1000 e 360 pontos de largura, use `./desktop/run.sh --compact-bars-test` com `XDG_DATA_HOME` e `XDG_CACHE_HOME` temporários. Para desenhar com o pincel normal e selecionar, transformar, recolorir e editar a pincelada, use `./desktop/run.sh --stroke-menu-test`. As capturas ficam em `desktop/build/ui-compact-*.png` e `desktop/build/ui-unified-*.png`.

## Parâmetros e aparência

O botão **Suavização e correção do traço**, na barra principal, abre estabilização, suavização final, simplificação e continuidade para o pincel normal. **Suavizar**, **Simplificar**, **Redesenhar**, **Empurrar**, **Engrossar**, **Afinar**, **Cortar** e **Unir pontas** são ferramentas diretas da mesma barra. Com uma correção ativa, esse botão ajusta raio, intensidade e opções do refino. As ferramentas também ficam acessíveis por rolagem horizontal em telas estreitas. Os mesmos parâmetros continuam disponíveis nos ajustes de dinâmica do pincel. **Aparência da seleção** reúne os ajustes da pincelada selecionada. O motor conserva a aparência capturada para reproduzir as edições; as referências a pontas e texturas pessoais continuam dependendo dos arquivos locais.

## Entrada

- Botão esquerdo: ferramenta atual. Botão direito: borracha.
- Botão central e arraste: deslocar a tela.
- Roda: zoom no cursor. Shift + roda: girar a tela.
- `B`, `E`, `I`, `H`: pincel, borracha, conta-gotas e mover tela, com o canvas focado.
- `0`: reenquadrar a tela, com o canvas focado.
- `Ctrl+Z`, `Ctrl+Shift+Z` ou `Ctrl+Y`: desfazer/refazer, com o canvas focado.
- `Ctrl+N`, `Ctrl+O`, `Ctrl+S`, `Ctrl+E`: novo projeto, abrir, salvar e exportar.
- `F6`, `F7`, `F8`, `F9`: camadas, animação, scripts e efeitos.
- `Esc`: fechar o painel ou cancelar a interação de script atual.

Quando as bibliotecas de desenvolvimento X11/XInput2 estão disponíveis na compilação, o pacote inclui um leitor de pressão, inclinação e borracha da caneta. Esses dados dependem dos valuadores expostos pelo servidor X11/XWayland. Sem esses dados, o editor aceita o apontador com pressão constante. A integração com uma mesa digitalizadora física ainda precisa ser validada; Wayland pode não expor os valuadores ao XWayland.

## Pacote com Java incluído

```sh
./desktop/package.sh
```

O resultado é `desktop/build/Esenho-linux.tar.gz`. Extraia o arquivo e execute `Esenho/bin/Esenho`. O pacote contém o runtime Java e as bibliotecas nativas; FFmpeg continua sendo uma dependência externa para exportar WebP/WebM. O pacote atende à arquitetura e às bibliotecas de sistema da máquina onde foi compilado.

## Verificação

```sh
./desktop/test.sh
./desktop/test.sh --ui
./desktop/test.sh --headless-ui
./desktop/test.sh --strokes
```

Os testes usam uma pasta temporária para preservar os dados pessoais. Verificam transparência no JNI, traços, undo/redo, camadas, seleção, gravação/reabertura de projetos, animação, imagens PNG/JPEG/WebP, GIF/WebM, aplicação de filtro, homografia e execução de scripts com acesso ao editor. A verificação de UI abre uma janela, desenha por eventos de mouse e grava os buffers do próprio aplicativo em `desktop/build/ui-*.png`.

As execuções de teste por `run.sh` aceitam uma instância por checkout, compilam sem daemon persistente do Gradle e usam o compilador Kotlin no mesmo processo. A JVM dos testes tem heap máximo de 1 GiB e limite de execução de 15 minutos; falhas encerram o processo com código diferente de zero. O limite de heap não inclui as alocações do motor nativo. Os comandos `flock` e `timeout` devem estar disponíveis. Execute as validações Desktop e Android em sequência para reduzir o pico de memória.

`test.sh --strokes` executa o smoke test e os testes de interação das pinceladas no Kotlin Desktop com dados temporários. O smoke geral de UI também exercita as barras e o fluxo unificado nas larguras 1000 e 360. Os modos diretos de `run.sh` podem escrever preferências locais; use diretórios XDG temporários para isolar os testes. As capturas da interface Compose exigem um servidor gráfico funcional; examine as imagens e confira o código de saída antes de considerar uma execução validada.

O smoke sem display também reproduz a câmera herdada de um documento maior e exige uma única pincelada editável após reenquadrar em 1000 e 360 px. Ele grava o canvas real em `desktop/build/viewport-regression-1000.png` e `viewport-regression-360.png`. Essas imagens não incluem barras, menus ou pop-ups Compose; os controles são exercitados pelos modos de UI.

`test.sh --headless-ui` acrescenta uma validação da **interface Compose sem janela**, usando renderização por software. O modo direto é `./desktop/run.sh --headless-ui-test` (use diretórios XDG temporários). Compõe a mesma tela do editor, envia eventos ao roteamento de ponteiro Compose e verifica o pincel normal, seleção por contato longo, movimento/escala, cor, duplicação, nós, aparência, exclusão, desfazer/refazer e salvar/reabrir em 1000 e 360 px. As capturas com barras e pop-ups ficam em `desktop/build/headless-ui/*-{1000,360}.png`, junto aos projetos reabertos pelo teste. A busca de controles usa a árvore semântica e exige limites visíveis antes do clique; o deslocamento horizontal da seleção e a edição do campo hexadecimal usam ações semânticas. Esse modo complementa o smoke de janela: não cobre integração AWT/X11, janelas nativas, seletor de arquivos, mesa digitalizadora ou Android físico.

A paridade é obtida pelo reaproveitamento das fontes. Isso não substitui uma validação manual de cada opção dos painéis, de dispositivos físicos e de outras distribuições Linux.

## Bancada anterior

O benchmark do núcleo continua disponível, sem GPU ou interface do editor:

```sh
./desktop/run.sh --benchmark 4096 4096 1000
./desktop/run.sh --benchmark 2048 2048 300 partial dynamic
./desktop/run.sh --benchmark 2048 2048 300 full dynamic
```

Para abrir somente a bancada Swing anterior, use `./desktop/benchmark.sh`, com dimensões opcionais. O modo `full` força a cópia/recomposição completa para comparação; o benchmark também compara os pixels da renderização parcial com a completa.

## Projetos e compatibilidade

O projeto `.esenho` guarda os dados necessários à edição e à renderização. A documentação técnica de objetos, persistência e limites de reprodução está em [stroke-object-prototype.md](../docs/stroke-object-prototype.md); as seções com versões anteriores são registros históricos.

As instruções antigas de um espaço Vetor separado e de painéis de objetos/guias não descrevem a interface 0.22.4. O fluxo atual usa o pincel normal e a barra de seleção descritos acima.
