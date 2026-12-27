# Shilp backend — Spring Boot 3.3 / Java 21
# Build: docker build -t shilp-backend ./backend
# Run:   docker run -e JWT_SECRET=... -e SPRING_DATASOURCE_URL=... -p 8080:8080 shilp-backend
# Profile defaults to prod (fail-fast without JWT_SECRET). Set
# SPRING_PROFILES_ACTIVE=dev only for local development.

FROM maven:3.9.6-eclipse-temurin-21-alpine AS builder
WORKDIR /workspace
COPY pom.xml settings.xml ./
# Warm the dependency cache before copying sources. settings.xml routes
# Central through Google's mirror (repo.maven.apache.org 429s build IPs).
RUN mvn -B -q -s settings.xml dependency:go-offline || true
COPY src ./src
RUN mvn -B -s settings.xml clean package -DskipTests || \
    (sleep 20 && mvn -B -s settings.xml package -DskipTests)

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S spring && adduser -S spring -G spring
USER spring:spring
COPY --from=builder /workspace/target/*.jar app.jar
EXPOSE 8080
ENV SPRING_PROFILES_ACTIVE=prod \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0"
HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/actuator/health | grep -q '"status":"UP"' || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
