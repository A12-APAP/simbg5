# syntax=docker/dockerfile:1
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY gradlew settings.gradle build.gradle gradle.properties lombok.config ./
COPY gradle gradle
# Shared Gradle cache across builds; "locked" lets parallel builds take turns instead of clashing.
RUN --mount=type=cache,target=/root/.gradle,sharing=locked ./gradlew --no-daemon dependencies > /dev/null
COPY src src
RUN --mount=type=cache,target=/root/.gradle,sharing=locked ./gradlew --no-daemon bootJar

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 simbg
WORKDIR /app
COPY --from=build /workspace/build/libs/simbg5.jar app.jar
USER simbg
EXPOSE 8085
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
