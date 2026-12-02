FROM maven:3.9-eclipse-temurin-25 AS build

WORKDIR /app

COPY pom.xml .
# Retry: Maven Central can return 429 during parallel CI Docker builds.
RUN for i in 1 2 3 4 5; do \
      mvn -B \
        -Daether.connector.http.retryHandler.count=5 \
        -Daether.connector.http.retryHandler.interval=2000 \
        dependency:go-offline && break; \
      echo "Maven go-offline attempt $i failed; retrying..."; \
      sleep $((i * 20)); \
      if [ "$i" -eq 5 ]; then exit 1; fi; \
    done

COPY src ./src
RUN mvn -B clean package -DskipTests \
      -Daether.connector.http.retryHandler.count=5 \
      -Daether.connector.http.retryHandler.interval=2000

FROM eclipse-temurin:25-jre-jammy

WORKDIR /app

RUN apt-get update && apt-get install -y curl && rm -rf /var/lib/apt/lists/*

RUN groupadd -r appuser && useradd -r -g appuser appuser

COPY --from=build /app/target/*.jar app.jar

RUN chown -R appuser:appuser /app

USER appuser

HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
  CMD curl -f http://localhost:8081/proposal-assistant-service/actuator/health || exit 1

EXPOSE 8081

ENTRYPOINT ["java", "-jar", "app.jar"]