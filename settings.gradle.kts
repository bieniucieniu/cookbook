rootProject.name = "cookbook"

pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("com.google")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("androidx")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("com.google")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("androidx")
            }
        }
        mavenCentral()
    }
}

include(":apps:api")
include(":packages:workos")
include(":packages:s3")

// Mobile modules need an Android SDK (installed via IDEA / Android Studio, found through
// ANDROID_HOME or sdk.dir in local.properties). Without one they are left out so the
// server build still works. `-Pcookbook.mobile=false` (or `true`) overrides the detection,
// e.g. to build only the API on a machine that has an SDK.
val mobileOverride: Boolean? = providers.gradleProperty("cookbook.mobile").orNull?.toBooleanStrict()
val androidSdkDir: String? = System.getenv("ANDROID_HOME")?.takeIf { it.isNotBlank() }
    ?: System.getenv("ANDROID_SDK_ROOT")?.takeIf { it.isNotBlank() }
    ?: settingsDir.resolve("local.properties").takeIf { it.isFile }?.let { file ->
        java.util.Properties().apply { file.inputStream().use(::load) }.getProperty("sdk.dir")
    }
val hasAndroidSdk = androidSdkDir != null && file(androidSdkDir).isDirectory
if (mobileOverride ?: hasAndroidSdk) {
    include(":packages:api-client")
    include(":apps:mobile:shared")
    include(":apps:mobile:androidApp")
} else if (mobileOverride == false) {
    logger.lifecycle("cookbook.mobile=false: skipping mobile modules")
} else {
    logger.lifecycle("No Android SDK found (ANDROID_HOME or local.properties sdk.dir): skipping mobile modules")
}
