FROM maven:3.9.6-eclipse-temurin-21 AS builder
WORKDIR /build
COPY pom.xml .
RUN mvn -q -DskipTests dependency:go-offline
COPY src ./src
RUN mvn -q -DskipTests package
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=builder /build/target/*.jar app.jar
RUN apt-get update >/dev/null && apt-get install -y --no-install-recommends curl >/dev/null \
    && curl -fsSL https://github.com/open-telemetry/opentelemetry-java-instrumentation/releases/download/v2.8.0/opentelemetry-javaagent.jar -o /app/opentelemetry-javaagent.jar \
    && apt-get purge -y curl >/dev/null || true
EXPOSE 8080
ENV JAVA_TOOL_OPTIONS="-javaagent:/app/opentelemetry-javaagent.jar"
ENV OTEL_SERVICE_NAME=slotqueue-api
ENV OTEL_EXPORTER_OTLP_ENDPOINT=http://slotqueue-otel:4317
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
