plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.ksp)
    alias(libs.plugins.micronautLibrary)
}

group = "com.bieniucieniu.cookbook"
version = "1.0.0"

kotlin {
    jvmToolchain(25)
}

micronaut {
    version(libs.versions.micronaut.get())
    testRuntime("junit5")
    processing {
        incremental(false)
        annotations("com.bieniucieniu.cookbook.workos.*")
    }
}

dependencies {
    // Serde introspections are generated at compile time: no reflection, so the client works in a native image.
    ksp(libs.micronaut.injectKotlin)
    ksp(libs.micronaut.serdeProcessor)

    api(libs.micronaut.httpClient)
    api(libs.micronaut.serdeApi)
    implementation(libs.micronaut.reactor)
    implementation(libs.kotlinx.coroutinesReactor)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutinesTest)
    testRuntimeOnly(libs.micronaut.serdeJackson)
    testRuntimeOnly(libs.junit.jupiterEngine)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // Netty probes sun.misc.Unsafe and native access on JDK 24+; allow both instead of logging stack traces.
    jvmArgs("--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow")
}
