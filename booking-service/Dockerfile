# ==============================================================================
# STAGE 1: BUILD STAGE (Layer-cached Maven build)
# ==============================================================================
FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder
WORKDIR /build

COPY pom.xml ./
COPY common-lib/pom.xml common-lib/pom.xml
COPY common-lib/common-core/pom.xml common-lib/common-core/pom.xml
COPY common-lib/common-spring/pom.xml common-lib/common-spring/pom.xml
COPY common-lib/common-security/pom.xml common-lib/common-security/pom.xml
COPY common-lib/common-keycloak/pom.xml common-lib/common-keycloak/pom.xml
COPY common-lib/common-kafka/pom.xml common-lib/common-kafka/pom.xml
COPY common-lib/common-storage/pom.xml common-lib/common-storage/pom.xml
COPY common-lib/common-logging/pom.xml common-lib/common-logging/pom.xml
COPY api-gateway/pom.xml api-gateway/pom.xml
COPY auth-service/pom.xml auth-service/pom.xml
COPY tour-service/pom.xml tour-service/pom.xml
COPY booking-service/pom.xml booking-service/pom.xml
COPY payment-service/pom.xml payment-service/pom.xml
COPY ai-service/pom.xml ai-service/pom.xml

RUN mvn dependency:go-offline -B -pl booking-service -am || true

COPY common-lib common-lib
COPY booking-service booking-service

RUN mvn package -B -pl booking-service -am -DskipTests

# ==============================================================================
# STAGE 2: HARDENED NON-ROOT RUNTIME STAGE
# ==============================================================================
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup

COPY --from=builder --chown=appuser:appgroup /build/booking-service/target/booking-service-*.jar app.jar

USER appuser

ENV JAVA_OPTS=""
EXPOSE 8083

HEALTHCHECK --interval=15s --timeout=5s --start-period=35s --retries=5 \
  CMD wget -qO- http://127.0.0.1:8083/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "exec java -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom $JAVA_OPTS -jar app.jar"]
