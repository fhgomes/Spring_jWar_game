FROM eclipse-temurin:17.0.21_9-jdk@sha256:fbe9d94debbe24e529acfe235b98f065edea050a2dc00129b7d86261ce3248c8

ARG VERSAO="0.0.1-SNAPSHOT"

ENV APP_HOME=/app
ENV VERSION=$VERSAO

COPY jwarsv-sboot/build/libs/jwarsv-sboot-${VERSION}.jar app.jar
WORKDIR /app

EXPOSE 8080
EXPOSE 8081

# CVE-2026-114938 (HotSpot Base64 decode intrinsic, AVX-512 VBMI path): official
# workaround while the base image is below Temurin 17.0.21.1. Remove both -XX flags
# together with the base-image bump that brings the fixed JDK.
ENTRYPOINT ["java","-XX:+UnlockDiagnosticVMOptions","-XX:-UseBASE64Intrinsics","-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5083","-Djava.security.egd=file:/dev/./urandom","-Dinfo.project.version=${VERSION}","-Duser.timezone=\"-03:00\"","-jar","/app.jar"]
