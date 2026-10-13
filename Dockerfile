# Backend FleetSync (Spring Boot 4, Java 21). Construcción en dos etapas.
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
# En Windows el checkout puede dejar mvnw con CRLF.
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -q -B dependency:go-offline
COPY src src
RUN ./mvnw -q -B package -DskipTests

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S fleetsync && adduser -S fleetsync -G fleetsync \
    && mkdir -p /app/uploads && chown fleetsync:fleetsync /app/uploads
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
USER fleetsync
ENV UPLOAD_DIR=/app/uploads \
    SPRING_PROFILES_ACTIVE=prod \
    DOCKER_COMPOSE_ENABLED=false
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=5 \
    CMD wget -qO- http://localhost:8080/actuator/health | grep -q '"UP"' || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
