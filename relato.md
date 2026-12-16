# Relato sobre a implementação de problemas clássicos de concorrência em Clojure

## Introdução

Este relato faz parte do processo avaliativo da disciplina de Sistemas Operacionais no curso superior de Tecnologia em Análise e Desenvolvimento de Sistemas, ofertado na Diretoria Acadêmica de Gestão e Tecnologia da Informação do campus Natal-Central do Instituto Federal de Educação, Ciência e Tecnologia do Rio Grande do Norte.

Tem como objetivo principal relatar a implementação, na linguagem Clojure, de dois problemas clássicos de concorrência: o **jantar dos filósofos** e o **barbeiro dorminhoco**.

O grupo de trabalho foi formado por [Nome 1], [Nome 2] e [Nome 3].

## Demonstração

[Inserir aqui o vídeo da execução (por exemplo, `atividade.webm`) ou as capturas de tela dos terminais.]
[completo.webm](https://github.com/user-attachments/assets/466be58d-a66f-4c7b-b51c-9a2d7c0038ec)


## Problemas clássicos de concorrência em Clojure

### Informações gerais

#### Por que estudar problemas clássicos de concorrência?

Quando várias tarefas (threads) rodam ao mesmo tempo e dividem recursos, surgem problemas que não aparecem em programas sequenciais:

- **Condição de corrida:** duas threads mexem no mesmo dado ao mesmo tempo e o resultado depende de quem chegou primeiro;
- **Exclusão mútua:** só uma thread pode usar certo recurso por vez (a "seção crítica");
- **Deadlock (impasse):** cada thread espera por um recurso que está com outra, e ninguém avança;
- **Starvation (inanição):** uma thread nunca consegue o recurso de que precisa;
- **Sincronização:** uma thread precisa esperar um aviso de outra para continuar.

Os problemas clássicos funcionam como "laboratórios" desses conceitos. Neste trabalho usamos dois deles:

- **Barbeiro dorminhoco:** um barbeiro atende clientes numa barbearia com um número limitado de cadeiras de espera. Se não há cliente, ele dorme; se a sala está cheia, o cliente vai embora;
- **Jantar dos filósofos:** cinco filósofos sentam numa mesa redonda, com um garfo entre cada par. Para comer, cada um precisa dos dois garfos ao seu lado. Se todos pegarem o garfo da esquerda ao mesmo tempo, ninguém consegue o da direita e todos ficam parados para sempre.

#### Quais ferramentas usamos em Clojure?

Clojure roda na JVM, então usamos diretamente as ferramentas de concorrência do Java, junto com algumas do próprio Clojure. O exemplo de referência da atividade estava em Python, e a correspondência ficou assim:

| Python (exemplo da atividade) | Clojure |
|---|---|
| `threading.Thread` | `java.lang.Thread` |
| `threading.Lock()` e `with mutex:` | `(locking mutex ...)` |
| `threading.Semaphore(n)` | `(Semaphore. n)`, com `.acquire` e `.release` |
| Variável global compartilhada | `atom`, alterado com `swap!` |
| `daemon=True` | `(.setDaemon thread true)` |
| `time.sleep(random.uniform(a, b))` | `Thread/sleep` com `rand` |
| `thread.join()` | `(.join thread)` |

Um detalhe importante: em Clojure os dados são imutáveis por padrão. Quando precisamos de um valor compartilhado que muda (como o número de clientes esperando), usamos um `atom`, que é alterado de forma segura com `swap!`.

#### Como o projeto está organizado?

```
projeto/
├── deps.edn
├── src/
│   ├── barbeiro_fiel.clj
│   ├── barbeiro.clj
│   └── jantar_filosofos.clj
├── test/
│   ├── barbeiro_test.clj
│   └── jantar_filosofos_test.clj
└── COMENTARIOS.md
```

- `barbeiro_fiel.clj`: tradução direta do código em Python da atividade;
- `barbeiro.clj`: versão com uma correção no modelo (explicada nos problemas do barbeiro) e com função `simular!`, que permite testar;
- `jantar_filosofos.clj`: solução do jantar dos filósofos;
- `COMENTARIOS.md`: explicação de cada linha do código. Os arquivos `.clj` ficaram sem comentários de propósito.

O ambiente usado foi Java 21 e Clojure 1.11.1. A execução foi feita com o JAR do Clojure no classpath, assim:

```
java -Dstdout.encoding=UTF-8 -cp clojure.jar:src clojure.main -m <namespace>
```

O `-m <namespace>` carrega o namespace indicado e chama a função `-main` dele. A opção `-Dstdout.encoding=UTF-8` faz os acentos aparecerem corretamente no terminal.

### Barbeiro dorminhoco

#### Resumo do código

O arquivo `src/barbeiro_fiel.clj` segue o código em Python da atividade. Há três "personagens" de sincronização:

- **`mutex`:** protege o contador `clientes-esperando`. Só uma thread olha ou altera esse número por vez;
- **`sem-clientes` (começa em 0):** o cliente faz `.release` para avisar que chegou; o barbeiro faz `.acquire` e, se não há ninguém, dorme;
- **`sem-barbeiro` (começa em 0):** o barbeiro faz `.release` para chamar o próximo; o cliente faz `.acquire` e espera ser chamado.

Funcionamento:

- **Cliente:** entra no `locking` e, se há cadeira livre, incrementa o contador, avisa o barbeiro e sai do mutex. Se a sala está cheia, vai embora. Depois espera ser chamado, e o corte acontece fora do mutex para não travar os outros clientes;
- **Barbeiro:** fica num laço infinito (`loop`/`recur`). Espera um cliente, atualiza o contador dentro do mutex, chama o cliente e corta o cabelo, também fora do mutex;
- **`-main`:** inicia o barbeiro como thread daemon (que termina junto com o programa), cria um cliente a cada 0,2 a 0,8 segundo, espera todos terminarem com `join` e imprime o encerramento.

```clojure
(ns barbeiro-fiel
  (:import (java.util.concurrent Semaphore)))

(def n-cadeiras 3)
(def total-clientes 7)

(def clientes-esperando (atom 0))

(def mutex (Object.))

(def ^Semaphore sem-clientes (Semaphore. 0))

(def ^Semaphore sem-barbeiro (Semaphore. 0))

(defn- dormir-uniforme [minimo maximo]
  (Thread/sleep (long (* 1000 (+ minimo (rand (- maximo minimo)))))))

(defn cliente [id-cliente]
  (let [sentou? (locking mutex
                  (if (< @clientes-esperando n-cadeiras)
                    (let [agora (swap! clientes-esperando inc)]
                      (println (format "[Cliente %d] Sentou na espera. Esperando agora: %d/%d" id-cliente agora n-cadeiras))
                      (.release sem-clientes)
                      true)
                    (do
                      (println (format "[Cliente %d] Sala cheia (%d/%d). Foi embora!" id-cliente n-cadeiras n-cadeiras))
                      false)))]
    (when sentou?
      (.acquire sem-barbeiro)
      (println (format "[Cliente %d] Está tendo o cabelo cortado..." id-cliente))
      (dormir-uniforme 1.0 2.0)
      (println (format "[Cliente %d] Corte finalizado e saiu da barbearia." id-cliente)))))

(defn barbeiro []
  (loop []
    (.acquire sem-clientes)
    (locking mutex
      (let [agora (swap! clientes-esperando dec)]
        (println (format "[Barbeiro] Chamou 1 cliente. Vagas livres na espera: %d/%d" (- n-cadeiras agora) n-cadeiras))
        (.release sem-barbeiro)))
    (println "[Barbeiro] Cortando cabelo...")
    (dormir-uniforme 1.2 2.2)
    (println "[Barbeiro] Terminou um corte.")
    (recur)))

(defn -main [& _]
  (doto (Thread. ^Runnable barbeiro)
    (.setDaemon true)
    (.start))
  (let [threads-clientes (mapv (fn [i]
                                 (let [t (doto (Thread. ^Runnable #(cliente i)) (.start))]
                                   (dormir-uniforme 0.2 0.8)
                                   t))
                               (range 1 (inc total-clientes)))]
    (doseq [^Thread t threads-clientes] (.join t)))
  (Thread/sleep 2500)
  (println "Simulação encerrada.")
  (shutdown-agents))
```

#### Execução

```
java -Dstdout.encoding=UTF-8 -cp clojure.jar:src clojure.main -m barbeiro-fiel
```

Saída do terminal (os tempos são aleatórios, então cada execução sai um pouco diferente):

```
[Cliente 1] Sentou na espera. Esperando agora: 1/3
[Barbeiro] Chamou 1 cliente. Vagas livres na espera: 3/3
[Barbeiro] Cortando cabelo...
[Cliente 1] Está tendo o cabelo cortado...
[Cliente 2] Sentou na espera. Esperando agora: 1/3
[Cliente 1] Corte finalizado e saiu da barbearia.
[Cliente 3] Sentou na espera. Esperando agora: 2/3
[Barbeiro] Terminou um corte.
[Barbeiro] Chamou 1 cliente. Vagas livres na espera: 2/3
[Barbeiro] Cortando cabelo...
[Cliente 2] Está tendo o cabelo cortado...
[Cliente 4] Sentou na espera. Esperando agora: 2/3
[Cliente 5] Sentou na espera. Esperando agora: 3/3
[Cliente 6] Sala cheia (3/3). Foi embora!
[Barbeiro] Terminou um corte.
[Barbeiro] Chamou 1 cliente. Vagas livres na espera: 1/3
[Cliente 3] Está tendo o cabelo cortado...
[Barbeiro] Cortando cabelo...
[Cliente 2] Corte finalizado e saiu da barbearia.
[Cliente 7] Sentou na espera. Esperando agora: 3/3
[Barbeiro] Terminou um corte.
[Barbeiro] Chamou 1 cliente. Vagas livres na espera: 1/3
[Cliente 4] Está tendo o cabelo cortado...
[Barbeiro] Cortando cabelo...
[Cliente 3] Corte finalizado e saiu da barbearia.
[Cliente 4] Corte finalizado e saiu da barbearia.
[Barbeiro] Terminou um corte.
[Barbeiro] Chamou 1 cliente. Vagas livres na espera: 2/3
[Cliente 5] Está tendo o cabelo cortado...
[Barbeiro] Cortando cabelo...
[Cliente 5] Corte finalizado e saiu da barbearia.
[Barbeiro] Terminou um corte.
[Barbeiro] Chamou 1 cliente. Vagas livres na espera: 3/3
[Cliente 7] Está tendo o cabelo cortado...
[Barbeiro] Cortando cabelo...
[Cliente 7] Corte finalizado e saiu da barbearia.
[Barbeiro] Terminou um corte.
Simulação encerrada.
```

Com 3 cadeiras e 7 clientes, o cliente 6 chegou com a sala cheia (3/3) e foi embora. Os demais foram atendidos.

#### Testes

Os testes ficam em `test/barbeiro_test.clj` e usam `clojure.test`. Eles rodam a versão `barbeiro.clj`, que tem a função `simular!`, e conferem:

- **Conservação:** todo cliente ou foi atendido ou desistiu (atendidos + desistentes = total), e o número de cortes do barbeiro é igual ao de atendidos;
- **Capacidade:** a sala de espera nunca passa do número de cadeiras e termina vazia;
- **Sem cadeiras:** com capacidade 0, todos desistem;
- **Cliente único:** um cliente sozinho é atendido;
- **Sala lotada:** com 1 cadeira e cortes demorados, há desistências;
- **Chegadas espaçadas:** com tempo entre as chegadas, todos são atendidos.

#### Problemas na execução

**Problema 1:** Na saída do `barbeiro_fiel`, o "Cliente 1" aparece como "Corte finalizado" antes de o barbeiro dizer "Terminou um corte", e mais adiante os clientes 3 e 4 ficam "sendo cortados" ao mesmo tempo, embora só exista um barbeiro. A causa é que, no modelo original, o cliente e o barbeiro dormem tempos aleatórios **independentes** durante o corte. **Solução:** Em `barbeiro.clj`, acrescentamos um terceiro semáforo, `sem-corte-pronto`. O barbeiro faz `.release` nele ao terminar, e o cliente só sai depois de conseguir o `.acquire`. Funcionou? Sim, o cliente agora só termina quando o barbeiro termina.

**Problema 2:** Ao rodar no terminal, os acentos apareciam como `?` (por exemplo, "Est? tendo o cabelo cortado"). **Solução:** Executar com `-Dstdout.encoding=UTF-8`. Funcionou? Sim.

**Problema 3:** Nos testes, o barbeiro ficava parado esperando cliente para sempre, e a thread dele precisava ser encerrada sem gerar erro. **Solução:** Em `simular!`, depois de todos os clientes terminarem, interrompemos a thread do barbeiro com `.interrupt` e tratamos a `InterruptedException` com um `catch` que apenas imprime o fim do expediente. Funcionou? Sim.

### Jantar dos filósofos

#### Resumo do código

O arquivo `src/jantar_filosofos.clj` tem cinco filósofos e cinco garfos. Cada garfo é um `Semaphore` com 1 permissão: pegar o garfo é `.acquire`, devolver é `.release`.

O deadlock aparece quando todos pegam primeiro o garfo da esquerda: cada um segura um garfo e espera o da direita, formando uma espera circular. Para evitar isso, usamos a **hierarquia de recursos**: todo filósofo pega primeiro o garfo de **menor número** e depois o de maior número. Na prática, só o filósofo 4 muda de ordem (pega o garfo 0 antes do 4), e isso quebra o ciclo.

Pontos principais do código:

- **`garfos-do-filosofo`:** devolve os dois garfos e a ordem em que devem ser pegos. Com a estratégia `:hierarquia` a ordem é `[menor maior]`; com a `:ingenua` é `[esquerdo direito]` (usada só para demonstrar o deadlock nos testes);
- **`filosofo`:** cada ciclo é pensar, ficar com fome, pegar os dois garfos, comer e devolver. Os `release` ficam em `finally`, para os garfos serem devolvidos mesmo se algo falhar;
- **Estado compartilhado:** um `atom` guarda quem está comendo, quantas refeições cada um fez e quantas vezes dois vizinhos comeram juntos (o que nunca deveria acontecer). As funções `comeca-a-comer` e `termina-de-comer` são puras e usadas com `swap!`;
- **`simular!`:** cria uma thread por filósofo e espera todas com um limite de tempo. Se o limite estoura, considera que houve deadlock e interrompe as threads.

```clojure
(ns jantar-filosofos
  (:import (java.util.concurrent Semaphore)))

(def n-filosofos 5)
(def refeicoes-por-filosofo 3)

(defn- log [silencioso? texto]
  (when-not silencioso?
    (locking *out* (println texto))))

(defn- dormir-entre [[minimo maximo]]
  (Thread/sleep (long (+ minimo (rand (- maximo minimo))))))

(defn garfos-do-filosofo [id n estrategia]
  (let [esquerdo id
        direito (mod (inc id) n)]
    (if (= estrategia :hierarquia)
      [(min esquerdo direito) (max esquerdo direito)]
      [esquerdo direito])))

(defn vizinhos [id n]
  (set [(mod (dec id) n) (mod (inc id) n)]))

(defn- comeca-a-comer [estado id n]
  (let [comendo (conj (:comendo estado) id)]
    (-> estado
        (assoc :comendo comendo)
        (update :violacoes + (count (filter comendo (vizinhos id n))))
        (update :max-comendo max (count comendo)))))

(defn- termina-de-comer [estado id]
  (-> estado
      (update :comendo disj id)
      (update-in [:refeicoes id] (fnil inc 0))))

(defn filosofo
  [{:keys [n garfos estado estrategia refeicoes pensar comer pausa silencioso?]} id]
  (let [[primeiro segundo] (garfos-do-filosofo id n estrategia)]
    (try
      (dotimes [_ refeicoes]
        (log silencioso? (format "[Filósofo %d] Pensando..." id))
        (dormir-entre pensar)
        (log silencioso? (format "[Filósofo %d] Com fome, tentando pegar os garfos %d e %d." id primeiro segundo))
        (.acquire ^Semaphore (garfos primeiro))
        (try
          (dormir-entre pausa)
          (.acquire ^Semaphore (garfos segundo))
          (try
            (swap! estado comeca-a-comer id n)
            (log silencioso? (format "[Filósofo %d] Comendo..." id))
            (dormir-entre comer)
            (swap! estado termina-de-comer id)
            (log silencioso? (format "[Filósofo %d] Terminou de comer e devolveu os garfos." id))
            (finally (.release ^Semaphore (garfos segundo))))
          (finally (.release ^Semaphore (garfos primeiro)))))
      (catch InterruptedException _
        (log silencioso? (format "[Filósofo %d] Interrompido (possível deadlock)." id))))))

(defn simular!
  [{:keys [n refeicoes estrategia pensar comer pausa timeout silencioso?]
    :or {n n-filosofos
         refeicoes refeicoes-por-filosofo
         estrategia :hierarquia
         pensar [200 600]
         comer [300 700]
         pausa [0 0]
         timeout 30000
         silencioso? false}}]
  (let [ctx {:n n
             :garfos (vec (repeatedly n #(Semaphore. 1)))
             :estado (atom {:comendo #{} :violacoes 0 :max-comendo 0 :refeicoes {}})
             :estrategia estrategia
             :refeicoes refeicoes
             :pensar pensar
             :comer comer
             :pausa pausa
             :silencioso? silencioso?}
        threads (mapv (fn [id]
                        (doto (Thread. ^Runnable #(filosofo ctx id))
                          (.setDaemon true)
                          (.start)))
                      (range n))
        limite (+ (System/currentTimeMillis) timeout)]
    (doseq [^Thread t threads]
      (.join t (max 1 (- limite (System/currentTimeMillis)))))
    (let [concluiu? (not-any? #(.isAlive ^Thread %) threads)]
      (when-not concluiu?
        (doseq [^Thread t threads] (.interrupt t))
        (doseq [^Thread t threads] (.join t 1000)))
      (assoc (select-keys @(:estado ctx) [:violacoes :max-comendo :refeicoes])
             :concluiu? concluiu?))))

(defn -main [& _]
  (let [r (simular! {})]
    (println "Refeições por filósofo:" (:refeicoes r))
    (println "Simulação encerrada.")))
```

#### Execução

```
java -Dstdout.encoding=UTF-8 -cp clojure.jar:src clojure.main -m jantar-filosofos
```

Saída do terminal (trecho; a execução completa tem 62 linhas e a ordem muda a cada vez):

```
[Filósofo 0] Pensando...
[Filósofo 2] Pensando...
[Filósofo 1] Pensando...
[Filósofo 3] Pensando...
[Filósofo 4] Pensando...
[Filósofo 2] Com fome, tentando pegar os garfos 2 e 3.
[Filósofo 2] Comendo...
[Filósofo 0] Com fome, tentando pegar os garfos 0 e 1.
[Filósofo 0] Comendo...
[Filósofo 3] Com fome, tentando pegar os garfos 3 e 4.
[Filósofo 4] Com fome, tentando pegar os garfos 0 e 4.
[Filósofo 1] Com fome, tentando pegar os garfos 1 e 2.
[Filósofo 2] Terminou de comer e devolveu os garfos.
[Filósofo 2] Pensando...
[Filósofo 3] Comendo...
[Filósofo 0] Terminou de comer e devolveu os garfos.
[Filósofo 0] Pensando...
[Filósofo 1] Comendo...
[Filósofo 3] Terminou de comer e devolveu os garfos.
[Filósofo 4] Comendo...
...
[Filósofo 4] Terminou de comer e devolveu os garfos.
[Filósofo 1] Terminou de comer e devolveu os garfos.
Refeições por filósofo: {2 3, 0 3, 3 3, 1 3, 4 3}
Simulação encerrada.
```

Cada um dos 5 filósofos comeu 3 vezes, e a simulação terminou sem travar.

#### Testes

Os testes ficam em `test/jantar_filosofos_test.clj` e conferem:

- **Ordem dos garfos:** a hierarquia e a estratégia ingênua devolvem a ordem esperada;
- **Mesa circular:** o filósofo 0 tem como vizinhos o 4 e o 1;
- **Sem deadlock e sem inanição:** com 20 refeições por filósofo, a simulação termina e todos comem exatamente 20 vezes;
- **Exclusão mútua:** vizinhos nunca comem ao mesmo tempo (violações = 0) e no máximo 2 comem juntos numa mesa de 5;
- **Outros tamanhos de mesa:** o mesmo vale para mesas de 2, 3 e 7 lugares;
- **Deadlock proposital:** com a estratégia ingênua e uma pausa entre pegar os dois garfos, a simulação **não termina**, o que demonstra o problema.

Resultado de todos os testes (dos dois problemas), rodados três vezes seguidas para ter mais confiança, já que erros de concorrência nem sempre aparecem na primeira execução:

```
Ran 12 tests containing 38 assertions.
0 failures, 0 errors.
```

#### Problemas na execução

**Problema 1:** Com a mesa de 2 filósofos, as threads morriam com o erro `IllegalArgumentException: Duplicate key`. Na função `vizinhos`, usávamos o literal de conjunto `#{(mod (dec id) n) (mod (inc id) n)}`, e numa mesa de 2 lugares os dois vizinhos são o mesmo filósofo, então o conjunto recebia uma chave repetida. **Solução:** Trocar o literal por `(set [...])`, que aceita elementos repetidos. Funcionou? Sim.

**Problema 2:** O teste de mesas de tamanhos diferentes passou mesmo com as threads quebradas, porque só verificava se a simulação "terminou" (threads mortas também terminam). **Solução:** Reforçar o teste para conferir também que todos os filósofos aparecem no resultado e que cada um comeu o número esperado de vezes. Funcionou? Sim, e foi assim que o erro do problema 1 foi percebido.

**Problema 3:** Para demonstrar o deadlock da estratégia ingênua, as threads travadas continuavam vivas e podiam impedir o programa de encerrar. **Solução:** Criar as threads como daemon e, quando o limite de tempo estoura, interrompê-las com `.interrupt`, tratando a `InterruptedException`. Funcionou? Sim.

## Considerações finais

**Conseguiu implementar tudo e executar?** Sim. Os dois problemas foram implementados em Clojure, executados e testados: o barbeiro dorminhoco (em uma versão fiel ao exemplo em Python e em outra com correção) e o jantar dos filósofos, com a hierarquia de recursos para evitar deadlock.

**Qual foi o aprendizado nesse trabalho?** Aprendemos, na prática, como semáforos e mutex resolvem a sincronização e a exclusão mútua, e como o deadlock acontece de verdade (conseguimos provocá-lo num teste). Também vimos que:

- um modelo de exemplo pode ter falhas: no barbeiro original, dois clientes podiam "estar cortando" ao mesmo tempo;
- um teste que passa nem sempre está certo, por isso é bom conferir **o que** o teste realmente verifica;
- erros de concorrência são intermitentes, então vale rodar os testes várias vezes;
- em Clojure, dados imutáveis e `atom` facilitam o controle do estado compartilhado, enquanto semáforos e `locking` cuidam da sincronização.
