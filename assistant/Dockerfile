# syntax=docker/dockerfile:1

# Empty stage. --build-context maven=... replaces it. A plain docker build stays empty.
FROM scratch AS maven

FROM maven:3.10.2-eclipse-temurin-27 AS build

WORKDIR /app

COPY pom.xml .
# Named context "maven" is the host local repository (CI test cache or MAVEN_REPO).
# CI stores one shared repository for both services.
RUN --mount=type=bind,from=maven,source=/,target=/opt/m2-seed,ro \
    mkdir -p /root/.m2/repository \
    && seeded=0 \
    && if find /opt/m2-seed -mindepth 1 -maxdepth 1 ! -name .gitkeep | grep -q .; then \
         cp -r /opt/m2-seed/. /root/.m2/repository/; \
         find /root/.m2/repository \( -name _remote.repositories -o -name '*.lastUpdated' \) -delete; \
         seeded=1; \
       fi \
    && if [ "$seeded" -eq 1 ] && mvn -B -o dependency:go-offline; then \
         echo "Maven go-offline used the local repository"; \
       else \
         for i in 1 2 3 4 5; do \
           mvn -B \
             -Daether.connector.http.retryHandler.count=5 \
             -Daether.connector.http.retryHandler.interval=2000 \
             dependency:go-offline && break; \
           echo "Maven go-offline attempt $i failed; retrying..."; \
           sleep $((i * 20)); \
           if [ "$i" -eq 5 ]; then exit 1; fi; \
         done; \
       fi

COPY src ./src
# Retry only dependency resolution. A compile error stops on the first failure.
RUN if mvn -B -o clean package -DskipTests > /tmp/mvn-package.log 2>&1; then \
      cat /tmp/mvn-package.log; \
    else \
      cat /tmp/mvn-package.log; \
      if ! grep -Eq 'Could not transfer|Could not resolve|status code: 429|Non-resolvable|Cannot access' /tmp/mvn-package.log; then \
        exit 1; \
      fi; \
      for i in 1 2 3 4 5; do \
        if mvn -B clean package -DskipTests \
             -Daether.connector.http.retryHandler.count=5 \
             -Daether.connector.http.retryHandler.interval=2000 \
             > /tmp/mvn-package.log 2>&1; then \
          cat /tmp/mvn-package.log; \
          break; \
        fi; \
        cat /tmp/mvn-package.log; \
        if ! grep -Eq 'Could not transfer|Could not resolve|status code: 429|Non-resolvable|Cannot access' /tmp/mvn-package.log; then \
          exit 1; \
        fi; \
        echo "Maven package attempt $i failed; retrying..."; \
        sleep $((i * 20)); \
        if [ "$i" -eq 5 ]; then exit 1; fi; \
      done; \
    fi

FROM eclipse-temurin:25-jre-jammy

WORKDIR /app

RUN groupadd -r appuser && useradd -r -g appuser appuser

COPY --from=build /app/target/*.jar app.jar

RUN chown -R appuser:appuser /app

USER appuser

HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
  CMD ["bash", "-c", "exec 3<>/dev/tcp/127.0.0.1/8081 && printf 'GET /proposal-assistant-service/actuator/health HTTP/1.1\\r\\nHost: localhost\\r\\nConnection: close\\r\\n\\r\\n' >&3 && head -n 1 <&3 | grep -Eq '^HTTP/1\\.[01] 200([[:space:]]|$)'"]

EXPOSE 8081

ENTRYPOINT ["java", "-jar", "app.jar"]