# syntax=docker/dockerfile:1
#
# Spring Boot API image (hld.md 2.2): Java 25, small JRE base, non-root user,
# built for ARM64 (Graviton) in CI: docker build --platform linux/arm64 api/
#
# Build context is api/. Tests are the separate "API test + build" CI job, so
# the image build skips them; deploy.yml must only push after that job passes.

FROM eclipse-temurin:25-jdk-alpine AS build
WORKDIR /src

# The cache mount keeps the Gradle distribution and dependency jars between
# local builds (`gradlew dependencies` would only resolve metadata, not jars).
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
COPY src src
RUN --mount=type=cache,target=/root/.gradle ./gradlew bootJar --no-daemon -q \
 && cp "$(find build/libs -name '*.jar' ! -name '*-plain.jar')" app.jar \
 && java -Djarmode=tools -jar app.jar extract --layers --destination extracted


FROM eclipse-temurin:25-jre-alpine

# RDS CA bundle for sslmode=verify-full (DB_URL from infra/modules/api).
# pgjdbc reads ~/.postgresql/root.crt by default.
ADD --chmod=444 https://truststore.pki.rds.amazonaws.com/global/global-bundle.pem /home/app/.postgresql/root.crt

RUN addgroup -S app && adduser -S -G app -h /home/app app \
 && chown -R app:app /home/app

WORKDIR /app
# One layer per change rate: libraries rarely change, application code every build.
COPY --from=build /src/extracted/dependencies/ ./
COPY --from=build /src/extracted/spring-boot-loader/ ./
COPY --from=build /src/extracted/snapshot-dependencies/ ./
COPY --from=build /src/extracted/application/ ./

USER app
EXPOSE 8080

# Fargate: size the heap from the task's memory, leaving room for the rest of the JVM.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
