FROM clojure:temurin-17-tools-deps-alpine

ENV LANG=C.UTF-8

WORKDIR /usr/src/app

COPY deps.edn .
RUN clojure -P

COPY problemas_classicos ./problemas_classicos

CMD ["clojure", "-M:utf8", "problemas_classicos/barbeiro.clj"]