(ns barbeiro
  (:import (java.util.concurrent ArrayBlockingQueue Semaphore)))

(def n-cadeiras 3)
(def total-clientes 7)

(defn nova-barbearia [cadeiras silencioso?]
  {:n-cadeiras cadeiras
   :silencioso? silencioso?
   :mutex (Object.)
   :esperando (atom 0)
   :atendidos (atom 0)
   :desistentes (atom 0)
   :cortes (atom 0)
   :max-esperando (atom 0)
   :sem-clientes (Semaphore. 0)
   :fila (ArrayBlockingQueue. (int cadeiras))})

(defn- log [b texto]
  (when-not (:silencioso? b)
    (locking *out* (println texto))))

(defn- dormir-entre [[minimo maximo]]
  (Thread/sleep (long (+ minimo (rand (- maximo minimo))))))

(defn cliente [b id]
  ;; Cada cliente recebe seus próprios semáforos.
  (let [pedido {:id id
                :sem-barbeiro (Semaphore. 0)
                :sem-corte-pronto (Semaphore. 0)}
        sentou? (locking (:mutex b)
                  (if (< @(:esperando b) (:n-cadeiras b))
                    (do
                      (.offer ^ArrayBlockingQueue (:fila b) pedido)
                      (let [agora (swap! (:esperando b) inc)]
                        (swap! (:max-esperando b) max agora)
                        (log b (format "[Cliente %d] Sentou na espera. Esperando agora: %d/%d"
                                       id agora (:n-cadeiras b))))
                      (.release ^Semaphore (:sem-clientes b))
                      true)
                    (do
                      (swap! (:desistentes b) inc)
                      (log b (format "[Cliente %d] Sala cheia (%d/%d). Foi embora!"
                                     id (:n-cadeiras b) (:n-cadeiras b)))
                      false)))]
    (when sentou?
      (.acquire ^Semaphore (:sem-barbeiro pedido))
      (log b (format "[Cliente %d] Está tendo o cabelo cortado..." id))
      (.acquire ^Semaphore (:sem-corte-pronto pedido))
      (swap! (:atendidos b) inc)
      (log b (format "[Cliente %d] Corte finalizado e saiu da barbearia." id)))))

(defn barbeiro [b tempo-corte]
  (try
    (loop []
      (when (zero? (.availablePermits ^Semaphore (:sem-clientes b)))
        (log b "[Barbeiro] Sem clientes. Dormindo..."))
      (.acquire ^Semaphore (:sem-clientes b))
      (let [pedido (locking (:mutex b)
                     (swap! (:esperando b) dec)
                     (.poll ^ArrayBlockingQueue (:fila b)))]
        (when pedido
          (log b (format "[Barbeiro] Chamou o cliente %d. Vagas livres na espera: %d/%d"
                         (:id pedido)
                         (- (:n-cadeiras b) @(:esperando b))
                         (:n-cadeiras b)))
          (.release ^Semaphore (:sem-barbeiro pedido))
          (log b (format "[Barbeiro] Cortando o cabelo do cliente %d..." (:id pedido)))
          (dormir-entre tempo-corte)
          (swap! (:cortes b) inc)
          (log b (format "[Barbeiro] Terminou o corte do cliente %d." (:id pedido)))
          (.release ^Semaphore (:sem-corte-pronto pedido)))
        (recur)))
    (catch InterruptedException _
      (log b "[Barbeiro] Encerrando o expediente."))))

(defn simular!
  [{:keys [cadeiras clientes chegada corte silencioso?]
    :or {cadeiras n-cadeiras
         clientes total-clientes
         chegada [200 800]
         corte [1200 2200]
         silencioso? false}}]
  (let [b (nova-barbearia cadeiras silencioso?)
        t-barbeiro (doto (Thread. ^Runnable #(barbeiro b corte))
                     (.setDaemon true)
                     (.start))
        t-clientes (mapv (fn [i]
                           (let [t (doto (Thread. ^Runnable #(cliente b i)) (.start))]
                             (dormir-entre chegada)
                             t))
                         (range 1 (inc clientes)))]
    (doseq [^Thread t t-clientes] (.join t))
    (.interrupt t-barbeiro)
    (.join t-barbeiro)
    {:atendidos @(:atendidos b)
     :desistentes @(:desistentes b)
     :cortes @(:cortes b)
     :max-esperando @(:max-esperando b)
     :esperando-final @(:esperando b)}))

(defn -main [& _]
  (let [resultado (simular! {})]
    (println "\n=== Resumo da simulação ===")
    (println "Clientes atendidos:" (:atendidos resultado))
    (println "Clientes que desistiram:" (:desistentes resultado))
    (println "Cortes realizados:" (:cortes resultado))
    (println "Máximo de clientes esperando:" (:max-esperando resultado))
    (println "Clientes ainda esperando:" (:esperando-final resultado))
    (println "Simulação encerrada.")))

(-main)