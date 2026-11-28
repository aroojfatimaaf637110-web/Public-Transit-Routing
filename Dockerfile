FROM eclipse-temurin:21-jdk

WORKDIR /app

COPY TransitServer.java .
COPY index.html .

RUN javac TransitServer.java

EXPOSE 8080

CMD ["sh", "-c", "java TransitServer"]