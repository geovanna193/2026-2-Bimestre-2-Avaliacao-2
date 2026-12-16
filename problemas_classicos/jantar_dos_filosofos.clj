(ns jantar-dos-filosofos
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
(-main)