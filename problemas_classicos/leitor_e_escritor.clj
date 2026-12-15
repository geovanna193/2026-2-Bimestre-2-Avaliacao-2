;; Problema dos leitores e escritores
;; Execute com: clojure leitor_escritor.clj

(import '(java.util.concurrent.locks ReentrantReadWriteLock))

(def trava (ReentrantReadWriteLock.))
(def dados (atom "Versão inicial"))

(defn como-thread [f]
  (Thread. (reify Runnable (run [_] (f)))))

(defn com-trava [lock f]
  (.lock lock)
  (try
    (f)
    (finally (.unlock lock))))

(defn leitor [id]
  (dotimes [_ 3]
    (com-trava (.readLock trava)
               (fn []
                 (println (str "Leitor " id " leu: " @dados))
                 (Thread/sleep (+ 150 (rand-int 300)))))
    (Thread/sleep (+ 100 (rand-int 250)))))

(defn escritor [id]
  (dotimes [versao 2]
    (com-trava (.writeLock trava)
               (fn []
                 (let [novo (str "Atualizado pelo escritor " id
                                 " (alteração " (inc versao) ")")]
                   (reset! dados novo)
                   (println (str "Escritor " id " gravou: " novo))
                   (Thread/sleep (+ 250 (rand-int 350))))))
    (Thread/sleep (+ 150 (rand-int 300)))))

(defn -main []
  (let [leitores (for [id (range 1 4)]
                   (como-thread #(leitor id)))
        escritores (for [id (range 1 3)]
                     (como-thread #(escritor id)))
        threads (concat leitores escritores)]
    (doseq [t threads] (.start t))
    (doseq [t threads] (.join t))
    (println (str "Simulação encerrada. Conteúdo final: " @dados))))

(-main)