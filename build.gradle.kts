plugins {
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.sqldelight) apply false
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidKmpLibrary) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.openapiGenerator) apply false
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.kotlinAllopen) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.micronautApplication) apply false
    alias(libs.plugins.micronautLibrary) apply false
    alias(libs.plugins.shadow) apply false
}

tasks.register("test") {
    group = "verification"
    description = "Run the API and WorkOS client tests (and api-client / mobile on the iOS simulator when mobile modules are included)"
    dependsOn(":apps:api:test")
    dependsOn(":packages:workos:test")
    // Present only when an Android SDK is configured (see settings.gradle.kts).
    if (findProject(":packages:api-client") != null) {
        dependsOn(":packages:api-client:iosSimulatorArm64Test")
        dependsOn(":apps:mobile:shared:iosSimulatorArm64Test")
    }
}
