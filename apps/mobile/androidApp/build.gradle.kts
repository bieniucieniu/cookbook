import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

/**
 * API origin baked into the app, or a comma-separated list of them: the first is the default, and
 * debug builds offer all of them as presets in Settings. Precedence: `-Pcookbook.apiUrl=…` (or ~/.gradle/gradle.properties),
 * then `cookbook.apiUrl` in the gitignored root local.properties, then the emulator's host alias.
 * Physical Android device over USB: set it to `http://localhost:8080` and run
 * `adb reverse tcp:8080 tcp:8080`. See docs/AGENTS.md (Mobile: running on a device).
 */
val apiUrl: String = providers.gradleProperty("cookbook.apiUrl").orNull
    ?: rootProject.file("local.properties").takeIf { it.isFile }
        ?.let { file -> Properties().apply { file.inputStream().use(::load) }.getProperty("cookbook.apiUrl") }
    ?: "http://10.0.2.2:8080"

android {
    namespace = "com.bieniucieniu.cookbook.mobile"
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "com.bieniucieniu.cookbook.mobile"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0.0"
        buildConfigField("String", "API_URL", "\"${apiUrl.split(',').joinToString(",") { it.trim().trimEnd('/') }}\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(project(":apps:mobile:shared"))
    implementation(libs.androidx.activityCompose)
    implementation(libs.koin.core)
}
