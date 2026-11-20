# syntax=docker/dockerfile:1
# ---- Compilación ----------------------------------------------------------
FROM eclipse-temurin:25-jdk AS compilacion
WORKDIR /src
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q dependency:go-offline
COPY src/ src/
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q package -DskipTests \
    && java -Djarmode=tools -jar target/backend-*.jar extract --layers --launcher --destination target/capas

# ---- Ejecución ------------------------------------------------------------
FROM eclipse-temurin:25-jre
RUN groupadd --system app && useradd --system --gid app --home /app app
WORKDIR /app
COPY --from=compilacion /src/target/capas/dependencies/ ./
COPY --from=compilacion /src/target/capas/spring-boot-loader/ ./
COPY --from=compilacion /src/target/capas/snapshot-dependencies/ ./
COPY --from=compilacion /src/target/capas/application/ ./
USER app
EXPOSE 8080
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -Duser.timezone=UTC -Duser.language=es"
# La comprobación de salud se define en docker-compose (/actuator/health/readiness).
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
