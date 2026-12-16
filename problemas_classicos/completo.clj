(ns completo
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
(-main)