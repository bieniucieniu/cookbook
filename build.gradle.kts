plugins {
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.sqldelight) apply false
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidKmpLibrary) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.openapiGenerator) apply false
}

tasks.register("test") {
    group = "verification"
    description = "Run native tests in all modules (api-client on the iOS simulator when mobile modules are included)"
    dependsOn(
        ":packages:workos:nativeTest",
        ":packages:s3:nativeTest",
        ":apps:api:nativeTest",
    )
    // Present only when an Android SDK is configured (see settings.gradle.kts).
    if (findProject(":packages:api-client") != null) {
        dependsOn(":packages:api-client:iosSimulatorArm64Test")
        dependsOn(":apps:mobile:shared:iosSimulatorArm64Test")
    }
}
