FROM clojure:temurin-17-tools-deps-alpine

ENV LANG=C.UTF-8

WORKDIR /usr/src/app

COPY deps.edn .
RUN clojure -P

COPY src ./src
COPY test ./test

CMD ["clojure", "-M:test"]