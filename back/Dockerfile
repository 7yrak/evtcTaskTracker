# API de TaskTracker (Spring Boot, Java 21). Contexto de build: ./back
# Las pruebas corren en CI/Jenkins (mvn verify); aquí solo se empaqueta.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -B -ntp -q dependency:go-offline
COPY src ./src
RUN mvn -B -ntp -q -DskipTests package \
 && cp target/task-tracker-backend-*.jar /app.jar

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -g 10001 -S app && adduser -u 10001 -S -G app -h /app -s /sbin/nologin app
WORKDIR /app
COPY --from=build --chown=app:app /app.jar /app/app.jar
USER 10001:10001
# En contenedor la API escucha en todas las interfaces (la red interna de Compose la aísla);
# los secretos llegan solo por variables de entorno, nunca dentro de la imagen.
ENV SERVER_ADDRESS=0.0.0.0 \
    SERVER_PORT=8080 \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=3s --start-period=60s --retries=5 \
  CMD nc -z 127.0.0.1 8080 || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
