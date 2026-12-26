# syntax=docker/dockerfile:1.7
#
# jWar — multi-stage build:
#   1. frontend-builder  : Node 20, builds the Vite production bundle.
#   2. backend-builder   : JDK 17, copies the bundle as Spring static
#                          resources, builds the Spring Boot fat jar.
#   3. runtime           : JRE 17, non-root user, healthcheck on /api/health.
#
# Optional `runtime-native` target (FR-014 in spec 011) is intentionally
# omitted from v1 — add later once GraalVM build is stabilized.

############################################
# Stage 1: frontend-builder
############################################
FROM node:20-alpine AS frontend-builder

WORKDIR /build

# Cache npm install layer
COPY frontend/package*.json ./
RUN npm ci --no-audit --no-fund

# Build frontend
COPY frontend/ ./
# Build-time switches of the SPA (see specs/013-dev-playable/contract.md):
#   VITE_AUTH_MODE  firebase (default) | guest
#   VITE_BASE_PATH  path prefix the SPA is served under, with trailing slash (default /)
ARG VITE_AUTH_MODE=firebase
ARG VITE_BASE_PATH=/
ENV VITE_AUTH_MODE=${VITE_AUTH_MODE} VITE_BASE_PATH=${VITE_BASE_PATH}
# Vite defaults to ./dist; we deliberately override outDir so a stand-alone
# `docker build` produces the bundle in a known location regardless of how
# `vite.config.ts` is configured by the frontend agent.
RUN npx vite build --outDir dist --emptyOutDir

############################################
# Stage 2: backend-builder
############################################
FROM eclipse-temurin:17.0.21_9-jdk-alpine@sha256:efefbce46b0d79073a3a676d91ac6c4bf370d348af18e388bbf7482543d7866a AS backend-builder

# Gradle wrapper needs bash; alpine ships only ash. The wrapper works with
# ash too, but install bash + curl for diagnostics anyway.
RUN apk add --no-cache bash curl

WORKDIR /build

# Copy the gradle wrapper and configuration first so the Gradle dependency
# resolution layer is cached when only source files change.
COPY jwar-server/gradlew jwar-server/gradlew.bat ./
COPY jwar-server/gradle ./gradle
COPY jwar-server/settings.gradle jwar-server/build.gradle jwar-server/gradle.properties ./
COPY jwar-server/jwarsv-core/build.gradle ./jwarsv-core/
COPY jwar-server/jwarsv-sboot/build.gradle ./jwarsv-sboot/

# Pre-warm the dependency cache (best-effort; ignore failure if offline)
RUN chmod +x ./gradlew && ./gradlew --no-daemon --version

# Copy full source
COPY jwar-server/ ./

# Embed the production frontend bundle as Spring Boot static resources.
COPY --from=frontend-builder /build/dist ./jwarsv-sboot/src/main/resources/static

# Build the fat jar
RUN ./gradlew --no-daemon :jwarsv-sboot:bootJar -x test

############################################
# Stage 3: runtime
############################################
FROM eclipse-temurin:17.0.21_9-jre-alpine@sha256:e2ba4e947bd5e236a9866fbdda03e4936036cb9e9d16ea0d84d103d6634a5c21 AS runtime

# `curl` is needed by HEALTHCHECK; `tini` for proper signal handling.
RUN apk add --no-cache curl tini \
    && addgroup -S jwar \
    && adduser -S -G jwar -h /app jwar

WORKDIR /app

COPY --from=backend-builder --chown=jwar:jwar /build/jwarsv-sboot/build/libs/*.jar /app/app.jar

USER jwar

EXPOSE 8080

# CVE-2026-114938 (HotSpot Base64 decode intrinsic, AVX-512 VBMI path): official
# workaround while the base image is below Temurin 17.0.21.1. Remove both -XX flags
# together with the base-image bump that brings the fixed JDK.
ENV SPRING_PROFILES_ACTIVE=docker \
    JAVA_OPTS="-XX:+UnlockDiagnosticVMOptions -XX:-UseBASE64Intrinsics -XX:+UseG1GC -XX:MaxRAMPercentage=75 -Dserver.shutdown=graceful"

HEALTHCHECK --interval=15s --timeout=5s --start-period=45s --retries=4 \
    CMD curl -fsS http://localhost:8080/api/health || exit 1

ENTRYPOINT ["/sbin/tini", "--", "sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
