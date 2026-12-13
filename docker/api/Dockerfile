# syntax=docker/dockerfile:1
# The API is a JVM jar, so it is built once on the build platform and copied into a
# per-architecture JRE image. QEMU only runs the runtime stage's user setup on arm64.

FROM --platform=$BUILDPLATFORM eclipse-temurin:25-jdk AS build

ARG GRADLE_VERSION=9.8.2

RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl unzip \
    && rm -rf /var/lib/apt/lists/* \
    && curl -fsSL "https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip" -o /tmp/gradle.zip \
    && unzip -q /tmp/gradle.zip -d /opt \
    && ln -s "/opt/gradle-${GRADLE_VERSION}/bin/gradle" /usr/local/bin/gradle \
    && rm /tmp/gradle.zip

WORKDIR /src

COPY settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle/libs.versions.toml gradle/libs.versions.toml
COPY apps/api apps/api
COPY packages/workos packages/workos

RUN gradle :apps:api:shadowJar --no-daemon -Pcookbook.mobile=false \
    && test -f apps/api/build/libs/api.jar

FROM eclipse-temurin:25-jre

RUN groupadd --system --gid 65532 cookbook \
    && useradd --system --uid 65532 --gid 65532 --home-dir /app --no-create-home --shell /usr/sbin/nologin cookbook

WORKDIR /app

COPY --from=build --chown=65532:65532 /src/apps/api/build/libs/api.jar /app/api.jar

USER 65532:65532

EXPOSE 8080

# The heap follows the container memory limit. Serial GC keeps the footprint small on the Pi.
# Netty needs Unsafe and native access on JDK 24+.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError --enable-native-access=ALL-UNNAMED --sun-misc-unsafe-memory-access=allow"

ENTRYPOINT ["java", "-jar", "/app/api.jar"]
