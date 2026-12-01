import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask
import org.openapitools.generator.gradle.plugin.tasks.GenerateTask

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.openapiGenerator)
}

group = "com.bieniucieniu.cookbook"
version = "1.0.0"

/** Generated from the committed spec snapshot; refresh it with the `api-spec` devenv script. */
val generatedDir = layout.buildDirectory.dir("generated/openapi")

val openApiGenerate = tasks.named<GenerateTask>("openApiGenerate") {
    generatorName.set("kotlin")
    library.set("multiplatform")
    inputSpec.set(layout.projectDirectory.file("openapi/cookbook-v1.json").asFile.path)
    outputDir.set(generatedDir.map { it.asFile.path })
    packageName.set("com.bieniucieniu.cookbook.api.client")
    apiPackage.set("com.bieniucieniu.cookbook.api.client.apis")
    modelPackage.set("com.bieniucieniu.cookbook.api.client.models")
    cleanupOutput.set(true)
    generateApiTests.set(false)
    generateModelTests.set(false)
    generateApiDocumentation.set(false)
    generateModelDocumentation.set(false)
    configOptions.set(
        mapOf(
            "dateLibrary" to "kotlinx-datetime",
            "enumPropertyNaming" to "UPPERCASE",
            "omitGradleWrapper" to "true",
            "omitGradlePluginVersions" to "true",
        ),
    )
}

kotlin {
    android {
        namespace = "com.bieniucieniu.cookbook.api"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        withHostTest {}
    }
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        val commonMain = getByName("commonMain") {
            kotlin.srcDir(generatedDir.map { it.dir("src/commonMain/kotlin") })
            dependencies {
                api(libs.ktor.clientCore)
                implementation(libs.ktor.clientContentNegotiation)
                implementation(libs.ktor.serializationKotlinxJson)
                implementation(libs.kotlinx.serializationJson)
                implementation(libs.kotlinx.coroutinesCore)
                api(libs.kotlinx.datetime)
            }
        }
        getByName("androidMain") {
            dependsOn(commonMain)
            dependencies {
                implementation(libs.ktor.clientAndroid)
            }
        }
        val iosMain = create("iosMain") {
            dependsOn(commonMain)
            dependencies {
                implementation(libs.ktor.clientDarwin)
            }
        }
        getByName("iosArm64Main").dependsOn(iosMain)
        getByName("iosSimulatorArm64Main").dependsOn(iosMain)

        val commonTest = getByName("commonTest") {
            dependencies {
                implementation(libs.kotlin.test)
                implementation(libs.ktor.clientMock)
                implementation(libs.kotlinx.coroutinesTest)
            }
        }
        getByName("androidHostTest").dependsOn(commonTest)
        val iosTest = create("iosTest") { dependsOn(commonTest) }
        getByName("iosArm64Test").dependsOn(iosTest)
        getByName("iosSimulatorArm64Test").dependsOn(iosTest)
    }
}

tasks.withType<KotlinCompilationTask<*>>().configureEach {
    dependsOn(openApiGenerate)
}
