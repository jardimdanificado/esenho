# Cache exato de pixels — formato 12 (0.22.6)

O projeto passa a preservar os bytes RGBA sem premultiplicação do Quadro.
Isso corrige o arredondamento documentado em `reopen-pixel-investigation.md`:
o cache deixa de passar por Bitmap/PNG ao salvar e reabrir camadas normais.
A forma, o RGB, o alfa e a imagem composta devem permanecer exatamente iguais.

Cada camada no `project.json` declara `pixelEncoding`:

- `rgba8-straight`: `layers/N.rgba` obrigatório, sem cabeçalho, linhas de cima
  para baixo e pixels da esquerda para direita, quatro bytes R, G, B, A por
  pixel. Comprimento exato `width × height × 4`. Inclui RGB sob alfa zero.
  O ZIP comprime esses bytes. JNI serializa os canais explicitamente,
  independentemente da ordem de bytes da CPU. O carregamento substitui o cache
  inteiro, sem mistura source-over nem conversão para Bitmap.
- `png`: representação usada quando o snapshot já fornece Bitmap consolidado,
  inclusive durante transformação ativa. Mantém o comportamento anterior de
  consolidar a transformação e não exportar seus objetos editáveis. A precisão
  perdida no próprio fluxo de transformação/Bitmap não é recuperada por esta
  correção; o próximo salvamento normal preserva o cache que foi carregado.

O PNG continua presente em todas as camadas como representação de imagem.
Os objetos EESO, seus checkpoints, parâmetros e metadados mantêm seu formato.
A restauração do cache não depende de refazer pinceladas, incluindo pincéis
com limitações de replay e camadas já consolidadas.

Antes de inicializar o documento, o leitor valida a codificação e o comprimento
de todos os caches declarados. Cache obrigatório ausente ou de tamanho incorreto
produz erro; não há fallback silencioso para o PNG arredondado. Essa verificação
não torna transacional todo o carregador de projetos: outros erros posteriores
continuam sujeitos ao comportamento anterior.

O leitor continua aceitando formatos 1 a 11 pelo caminho PNG anterior. Não há
como recuperar RGB já descartado por uma versão anterior, mas salvar esse
projeto no formato 12 evita novos arredondamentos de cache. Versões até 0.22.5
não abrem o formato 12: use a versão nova para projetos salvos por ela.

O cache adicional aumenta o uso de memória do snapshot e pode aumentar o ZIP;
a compressão depende do desenho. A mudança não altera limites de documento,
exportação de imagens, UI ou timelapse.

## Validação desta rodada

O fluxo Compose passou inteiro em 1000 e 360 px: ferramentas diretas,
desenho, seleção sem tinta adicional, mover, escala, cor, duplicação, nós,
aparência, exclusão, undo/redo e salvar/reabrir. A comparação independente dos
arquivos de diagnóstico encontrou **zero pixels nativos e zero pixels de
display alterados**, antes/depois de salvar e depois de reabrir, nas duas
larguras; os JSONs dos objetos também permaneceram idênticos. A asserção exata
foi mantida. Evidência: `pixel-exact-verification.json` e `captures/`.

`ProjectPixelsTest.kt` cobre todos os alfas 0..255, RGB sob alfa zero,
comprimento inválido/índice inexistente no JNI, três ciclos de reabertura,
snapshot sem EESO, caches obrigatórios ausentes/curtos/longos/codificação
inválida rejeitados antes de substituir o documento, fixtures PNG-only com
formatos 1..11, estabilização após snapshot de transformação ativa e três
ciclos para pencil, real_sable_wash, watercolor e smudge com igualdade de
RGBA/display/metadados. As suítes existentes de migração e objetos também
passaram; a asserção antiga de formato 11 foi atualizada para 12 com checagem
de `pixelEncoding` por camada.

O `npm test` completo desta versão passou uma vez: 19 suítes Kotlin,
verificações nativas/JNI e 232 E2E, zero falhas/cancelados/pulados.
`npm-verification.json` registra contagens e hash das fontes.
Quatro capturas reais foram abertas e inspecionadas, incluindo reabertura em
1000/360 e popup de suavização em 360. O popup cabe inteiro e os controles
permanecem legíveis; `visual-inspection.json` registra observações e hashes.

São verificações no runtime desktop. O Compose usa as classes atuais de IO,
bridge e teste sobre a barra validada 0.22.5 e runtime/dependências instalados,
com JNI atual priorizado também nos recursos nativos do classpath. A suíte
Kotlin compila o editor compartilhado atual integralmente sem Compose.
A proveniência do APK, sua verificação e a ausência de teste em aparelho
Android constam em `STATUS-PARA-MUSE.md`, `apk-verification.json` e `ESTADO.md`.
