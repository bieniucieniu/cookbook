# syntax=docker/dockerfile:1
# GraalVM native image of the API. Native image cannot cross-compile, so each architecture is built on
# its own platform (CI uses an arm64 runner instead of QEMU, which would take hours).

FROM ghcr.io/graalvm/native-image-community:25 AS build

ARG GRADLE_VERSION=9.8.2

RUN microdnf install -y unzip findutils \
    && microdnf clean all \
    && curl -fsSL "https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip" -o /tmp/gradle.zip \
    && unzip -q /tmp/gradle.zip -d /opt \
    && ln -s "/opt/gradle-${GRADLE_VERSION}/bin/gradle" /usr/local/bin/gradle \
    && rm /tmp/gradle.zip

WORKDIR /src

COPY settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle/libs.versions.toml gradle/libs.versions.toml
COPY apps/api apps/api
COPY packages/workos packages/workos

# Compile first, so the Kotlin daemon is gone before native-image takes most of the memory.
RUN gradle :apps:api:classes --no-daemon -Pcookbook.mobile=false

# Extra native-image options, e.g. --build-arg NATIVE_IMAGE_OPTIONS=-J-Xmx5g on an 8 GB Docker VM.
ARG NATIVE_IMAGE_OPTIONS=""
ENV NATIVE_IMAGE_OPTIONS=${NATIVE_IMAGE_OPTIONS}

RUN gradle :apps:api:nativeCompile --no-daemon -Pcookbook.mobile=false \
    && test -x apps/api/build/native/nativeCompile/api

# The binary links only glibc dynamically. Debian 13's glibc (2.41) is newer than the build image's
# (Oracle Linux 10, 2.39); keep it that way when bumping either. Runs as the distroless nonroot user
# (65532).
FROM gcr.io/distroless/base-debian13:nonroot

WORKDIR /app

COPY --from=build /src/apps/api/build/native/nativeCompile/api /app/api

EXPOSE 8080

# Serial GC (the only one in GraalVM CE); the default max heap is a share of the container memory limit.
ENTRYPOINT ["/app/api"]
