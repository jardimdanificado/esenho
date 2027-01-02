# Pixels ao reabrir projetos — diagnóstico de 2027-01-02

Base: `dff01d3`, versão 0.22.5. Esta rodada modifica somente o teste e a
documentação. O APK 0.22.5 entregue permanece intacto. A falha exata de
reabertura continua aberta; nenhuma tolerância foi acrescentada ao teste.

## Resultado

O fluxo Compose de desenho, seleção, mover, escala, cor, duplicação, nós,
aparência, exclusão e undo/redo chega à reabertura nas larguras 1000 e 360.
A compilação do teste termina com exit 0. O teste Compose termina com exit 1
porque a imagem reaberta não é idêntica à imagem anterior.

| Largura da UI | Pixels nativos alterados na camada de tinta | Pixels alterados no display | Maior diferença por canal do display |
| --- | ---: | ---: | ---: |
| 1000 | 3478 | 3315 | 1 |
| 360 | 915 | 824 | 1 |

O documento tem 320 × 240 pixels em ambos os casos. Salvar não modifica os
pixels nativos. Após reabrir, o alfa, o fundo e os metadados das pinceladas
permanecem iguais. Todas as alterações do RGB nativo correspondem exatamente
à conversão abaixo, sem qualquer divergência da previsão.

## Causa confirmada no runtime desktop

O Quadro mantém RGB sem premultiplicação. `nativeLayerGetBitmap` converte esse
RGB em bytes premultiplicados de 8 bits antes de `EsenhoProjectIO.capture`
salvar o PNG. Na leitura, o Bitmap é convertido de volta para RGB sem
premultiplicação por `nativeLayerDrawBitmap`.

Para canal `c` e alfa `a > 0`, as conversões inteiras são:

```text
p = (c * a + 127) / 255
c_reaberto = min(255, (p * 255 + a / 2) / a)
```

As divisões são inteiras. Em `(96, 76)` no caso de 1000 px, o ARGB nativo
`09d13b50` vira `09c63955`, exatamente como previsto. A alteração de RGB pode
ser maior que 1 quando o alfa é baixo; o limite observado de 1 refere-se
apenas ao display composto sobre o fundo branco destes projetos.

Os PNGs exportados das camadas antes/depois são iguais porque a própria
exportação aplica a premultiplicação que descarta essa precisão. Portanto,
igualdade desses PNGs não prova igualdade do RGB interno. A coleta direta
usa `nativePickColor(x, y, 0)`, que lê a camada nativa sem passar pelo Bitmap.

O importador EESO restaura os objetos e seu estado-base, mas mantém o cache
de pixels carregado do PNG para os objetos atuais sem migração. Isso explica
por que a igualdade dos metadados não restaura a precisão perdida no cache.

## Evidências e reprodução

Os artefatos ficam em `desktop/build/round-reopen/` e no ZIP de entrega:

- `raw-validation/compile.log`, `compile.exit`, `ui.log`, `ui.exit` e
  `provenance.json`: compilação direta do teste atual sobre as classes de
  barra verificadas da 0.22.5 e runtime instalado da 0.22.4. Não é um build
  integral nem uma execução em dispositivo Android.
- `raw-validation/captures/`: PNGs de display e camadas antes de salvar,
  depois de salvar e depois de reabrir; projetos `.esenho`; JSONs; pixels
  nativos `.argb` em ordem de linhas, 320 × 240 inteiros ARGB de 32 bits,
  big endian, sem cabeçalho.
- `pixel-analysis-final.json`: comparações exatas, exemplos e hashes.
- `visual-inspection.json`: capturas abertas e inspecionadas visualmente.

O sinalizador JVM `-Desenho.uiPixelDiagnostics=true` habilita a coleta nativa
no teste. A camada ativa é restaurada após cada leitura. Sem esse sinalizador,
o teste salva os PNGs de diagnóstico e mantém a asserção exata de reabertura.

O runner preservado na entrega usa lock, heartbeat, limite de 600 segundos
por etapa e reutiliza o resultado da mesma fonte. Não repetir o `npm test`
da 0.22.5: o resultado completo aprovado já está registrado em `ESTADO.md`.
O analisador pode ser reexecutado sem compilar:

```sh
python3 desktop/build/round-reopen/analyze-pixels.py
```

O watchdog local independente concluiu e removeu seu marcador. O template
de cron não foi instalado: este sandbox não tem `crontab` nem escrita nos
diretórios do host. O monitor local não sobrevive a reinício da VM.

## Limites e próximo trabalho

A causa foi demonstrada para estes dois fluxos no runtime desktop; não houve
validação em dispositivo Android. Corrigir exige preservar os pixels sem
premultiplicação no arquivo/cache ou avaliar replay determinístico do log,
incluindo camadas achatadas e pincéis com limitações de replay. Essa mudança
de persistência deve ser uma rodada própria com cobertura de formatos antigos,
transparência e repetidas reaberturas. O diagnóstico não aprova o smoke completo.

APK preservado: `esenho-v0.22.5-arm64.apk`, SHA-256
`da60aee78455ba9474c585ad98ca2581f70058a6a4b7ae00eaa85c4e4416220c`.
