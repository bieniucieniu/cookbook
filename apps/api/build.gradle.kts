plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kotlinAllopen)
    alias(libs.plugins.ksp)
    alias(libs.plugins.micronautApplication)
    alias(libs.plugins.shadow)
}

group = "com.bieniucieniu.cookbook"
version = "1.0.0"

kotlin {
    jvmToolchain(25)
}

micronaut {
    version(libs.versions.micronaut.get())
    runtime("netty")
    testRuntime("junit5")
    processing {
        incremental(false)
        annotations("com.bieniucieniu.cookbook.*")
    }
}

application {
    mainClass.set("com.bieniucieniu.cookbook.app.ApplicationKt")
}

ksp {
    // The OpenAPI document is generated at build time and served as /api/v1/swagger/documentation.json.
    arg("micronaut.openapi.json.format", "true")
    arg("micronaut.openapi.filename", "documentation")
}

allOpen {
    annotation("io.micronaut.aop.Around")
    annotation("io.micronaut.http.annotation.Controller")
    annotation("jakarta.inject.Singleton")
    annotation("io.micronaut.transaction.annotation.Transactional")
}

dependencies {
    ksp(libs.micronaut.injectKotlin)
    ksp(libs.micronaut.serdeProcessor)
    ksp(libs.micronaut.dataProcessor)
    ksp(libs.micronaut.openapi)
    kspTest(libs.micronaut.injectKotlin)
    kspTest(libs.micronaut.serdeProcessor)

    implementation(libs.micronaut.httpServerNetty)
    implementation(libs.micronaut.httpClient)
    implementation(libs.micronaut.serdeJackson)
    implementation(libs.micronaut.kotlinRuntime)
    implementation(libs.micronaut.reactor)
    implementation(libs.kotlinx.coroutinesCore)
    implementation(libs.kotlinx.coroutinesReactor)
    implementation(libs.micronaut.dataR2dbc)
    implementation(libs.micronaut.r2dbcCore)
    implementation(libs.micronaut.flyway)
    implementation(libs.micronaut.security)
    compileOnly(libs.micronaut.openapiAnnotations)
    implementation(project(":packages:workos"))
    implementation(libs.aws.s3)

    runtimeOnly(libs.r2dbc.postgresql)
    runtimeOnly(libs.r2dbc.pool)
    runtimeOnly(libs.postgresql)
    runtimeOnly(libs.flyway.postgresql)
    runtimeOnly(libs.logback.classic)

    testImplementation(libs.micronaut.testJunit5)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutinesTest)
    // Postgres for the database tests (needs Docker).
    testImplementation(libs.testcontainers.postgresql)
    testRuntimeOnly(libs.junit.jupiterEngine)
}

// Netty probes sun.misc.Unsafe and native access on JDK 24+; allow both instead of logging stack traces.
val nettyJvmArgs = listOf("--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow")

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    jvmArgs(nettyJvmArgs)
}

tasks.named<JavaExec>("run") {
    jvmArgs(nettyJvmArgs)
}

tasks.named<com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar>("shadowJar") {
    archiveFileName.set("api.jar")
    mergeServiceFiles()
}

// GraalVM native image: `gradle :apps:api:nativeCompile` (needs a GraalVM JDK 25 as JAVA_HOME or GRAALVM_HOME),
// binary at build/native/nativeCompile/api. docker/api/Dockerfile.native builds it in a container.
graalvmNative {
    binaries.named("main") {
        imageName.set("api")
        buildArgs.addAll(
            // Portable machine code: the arm64 image also runs on the Raspberry Pi (ARMv8.0).
            "-march=compatibility",
            // Everything but glibc is linked in (zlib included), so the runtime image only needs a new enough glibc.
            "--static-nolibc",
            // Netty loads native code; same as the JVM's flag, without it every start logs a warning.
            "--enable-native-access=ALL-UNNAMED",
            "-H:+ReportExceptionStackTraces",
        )
    }
}
