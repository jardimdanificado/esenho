# Pedido do usuario (2027-01-02 01:25 -03)
Problema: mover, editar nos e ferramentas de correcao de traco ficam em
dropdown + barrinha de selecao - dois passos pra pegar a ferramenta.
Certo: essas ferramentas na barra principal como antes, direto nela, sem
vector brush separado (mesclado no pincel normal). Suavizacao/correcao de
traco acessiveis na barra.

# Regra permanente (2027-01-02 01:28 -03): VM reinicia e mata processos
1. Salvar progresso em disco com frequencia: ESTADO.md a cada passo, commits
   pequenos/frequentes (deixe prontos pro Muse commitar se .git read-only),
   nada importante so em memoria/log de processo.
2. Tarefa longa cria seu proprio watchdog (cron) pra se vigiar/acordar se
   morrer, e deleta o watchdog ao final da tarefa.

# Pedido (2027-01-02 05:12 -03): barra
Problema: ferramentas de refino local duplicadas (refino local + outro lugar);
smudge e blend depois das de vetor na barra.
Certo: refino local somente em refino local; smudge e blend antes das
ferramentas de vetor na barra.

# Pedido (2027-01-02 05:13 -03): editar traco selecionado
Problema: traco selecionado nao deixa editar pincel nem propriedades dele.
Certo: com traco(s) selecionado(s), editar brush e propriedades dos tracos
existentes, desenho atualiza (replay).

# Bug (2027-01-02 05:16 -03, screenshot workspace/user/files/1001837219_0_fvhl.jpg)
Problema: primeira selecao do traco gerou quadrado vermelho permanente no
canvas; nao da pra fazer nada com ele nem ocultar.
Certo: selecao mostra contorno/alças so enquanto selecionado; desselecionar
limpa tudo, nada permanente.
