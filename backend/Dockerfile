# Stage 1: Build with Maven & Java 21
FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder
WORKDIR /workspace

COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -DskipTests clean package

# Stage 2: Minimal Non-Root Runtime Image
FROM eclipse-temurin:21.0.6_7-jre-alpine
WORKDIR /app

RUN addgroup -S appgroup && adduser -S -u 1001 -G appgroup appuser \
    && mkdir -p /var/log/securepay \
    && chown -R appuser:appgroup /app /var/log/securepay

COPY --from=builder --chown=appuser:appgroup /workspace/target/*.jar /app/app.jar

USER appuser
EXPOSE 8080

ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
