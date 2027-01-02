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
