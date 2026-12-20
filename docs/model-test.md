# Teste de modelos — Esenho headless (para o orquestrador)

Você é o orquestrador. Só os dois blocos abaixo mudam por teste. Cole este arquivo para você, com os blocos preenchidos.

## Modelos (um por linha: nome = provider/modelID)
- Ember 1.1 = opencode/muse-ember-1.1-free
- Hy4 Flash = opencode/hy4-flash-free
- Savant SubQ = opencode/subq-savant-1.4-free
- Iceman = opencode/iceman-free
- DeepSeek 4.1 Flash = tokenharbor/deepseek-v4.1-flash:free
- MiMo 2.6 Flash = tokenharbor/mimo-v2.6-flash:free
- Qwen = nvidia/qwen/qwen4-35b-a3b
- Inkling Mini = nvidia/thinkingmachines/inkling-2-mini

## Assunto (prompt exato para cada modelo)
generate a PNG of a pelican riding a bike, use Esenho scripting capabilities exclusively

## Protocolo (fixo, não editar por teste)
1. Resolva cada modelo com a ferramenta models. Effort = maior variante disponível (`max` > `xhigh` > `high` > ...); sem variante, omita `#variante`. Lance um subagent `general` por modelo, todos em paralelo, background.
2. Cada subagent trabalha isolado em `results/<slug>/` (`<slug>` = nome minúsculo, espaços→`-`). Saídas: `results/<slug>/pelican-bike.png` + `results/<slug>/pelican.js`. Nunca edite outros dirs, tutorial ou código Esenho.
3. Subagent lê primeiro o tutorial: `docs/esenho-tutorial.md` (ou `esenho-tutorial-compact.md` se existir). Respeita gotchas (ordem ARGB, transparência do layer em `canvas.create`, limite Array puro em `writeRect`, etc.).
4. Headless somente, nunca GUI: `./desktop/run.sh --script <pelican.js absoluto> --width 1080 --height 1080 --timeout 120000` (fallback: `./Esenho/bin/Esenho --script ...`).
5. Desenho só via JS Esenho (`esenho.*`). Nada de Python/Pillow/ImageMagick/SVG/gerador externo para arte; shell só para rodar Esenho e inspecionar arquivos.
6. Itere: gerar → ver PNG com read → corrigir → rodar de novo, até o assunto ficar claramente reconhecível. Se modelo não enxerga imagem, verificar por pixel-probe (`loadImageToLayer`+`pickColor`) e relatar limitação.
7. Falhas: cite erro exato. Quota/sem plano → repetir variante `:free` do mesmo provider, depois `opencode/...-free`; relate troca. Erro transitório de screening → manter PNG válido em disco, sem retry que sobrescreva.
8. Relatório do subagent: caminho/dimensões do PNG, caminho do script, nº de iterações, o que desenhou, erros exatos.
9. Você, orquestrador, ao final: veja todos os PNGs, tabela por modelo (reconhecível? composição/fidelidade, iterações, erros, effort usado), ranking curto. Terse.
