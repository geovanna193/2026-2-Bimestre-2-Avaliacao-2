;; Problema do produtor e consumidor
;; Execute com: clojure produtor_consumidor.clj

(import '(java.util.concurrent ArrayBlockingQueue))

(def capacidade 3)
(def quantidade-itens 10)
(def buffer (ArrayBlockingQueue. capacidade))
(def parada :fim)

(defn como-thread [f]
  (Thread. (reify Runnable (run [_] (f)))))

(defn produtor []
  (dotimes [n quantidade-itens]
    (let [item (inc n)]
      (.put buffer item)
      (println (str "Produtor colocou: " item))
      (Thread/sleep (+ 100 (rand-int 250)))))
  (.put buffer parada)
  (println "Produtor terminou."))

(defn consumidor []
  (loop []
    (let [item (.take buffer)]
      (if (= item parada)
        (println "Consumidor recebeu o sinal de encerramento.")
        (do
          (println (str "Consumidor retirou: " item))
          (Thread/sleep (+ 250 (rand-int 450)))
          (recur))))))

(defn -main []
  (let [t-produtor (como-thread produtor)
        t-consumidor (como-thread consumidor)]
    (.start t-produtor)
    (.start t-consumidor)
    (.join t-produtor)
    (.join t-consumidor)
    (println "Simulação encerrada.")))

(-main)