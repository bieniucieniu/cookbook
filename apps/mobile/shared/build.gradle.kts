plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.sqldelight)
}

group = "com.bieniucieniu.cookbook"
version = "1.0.0"

kotlin {
    android {
        namespace = "com.bieniucieniu.cookbook.mobile.shared"
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()
        withHostTest {}
        androidResources { enable = true }
    }
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    compilerOptions {
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            "androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi",
            "kotlinx.coroutines.ExperimentalCoroutinesApi",
        )
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        val commonMain = getByName("commonMain") {
            dependencies {
                implementation(project(":packages:api-client"))
                implementation(libs.compose.runtime)
                implementation(libs.compose.foundation)
                implementation(libs.compose.ui)
                implementation(libs.compose.material3)
                implementation(libs.compose.componentsResources)
                implementation(libs.compose.adaptive)
                implementation(libs.compose.adaptiveLayout)
                implementation(libs.compose.adaptiveNavigation)
                implementation(libs.jetbrains.navigationCompose)
                implementation(libs.jetbrains.lifecycleViewmodelCompose)
                implementation(libs.jetbrains.lifecycleRuntimeCompose)
                implementation(libs.kotlinx.coroutinesCore)
                implementation(libs.kotlinx.serializationJson)
                implementation(libs.koin.core)
                implementation(libs.koin.compose)
                implementation(libs.koin.composeViewmodel)
                implementation(libs.store5)
                implementation(libs.sqldelight.coroutines)
                implementation(libs.coil.compose)
                implementation(libs.coil.networkKtor3)
                implementation(libs.markdown.rendererM3)
                implementation(libs.kotlincrypto.sha2)
            }
        }
        getByName("androidMain") {
            dependsOn(commonMain)
            dependencies {
                implementation(libs.sqldelight.androidDriver)
                implementation(libs.androidx.browser)
                implementation(libs.androidx.activityCompose)
            }
        }
        val iosMain = create("iosMain") {
            dependsOn(commonMain)
            dependencies {
                implementation(libs.sqldelight.nativeDriver)
            }
        }
        getByName("iosArm64Main").dependsOn(iosMain)
        getByName("iosSimulatorArm64Main").dependsOn(iosMain)

        val commonTest = getByName("commonTest") {
            dependencies {
                implementation(libs.kotlin.test)
                implementation(libs.kotlinx.coroutinesTest)
            }
        }
        getByName("androidHostTest") {
            dependsOn(commonTest)
            dependencies {
                implementation(libs.sqldelight.sqliteDriver)
            }
        }
        val iosTest = create("iosTest") { dependsOn(commonTest) }
        getByName("iosArm64Test").dependsOn(iosTest)
        getByName("iosSimulatorArm64Test").dependsOn(iosTest)
    }
}

sqldelight {
    databases {
        create("CookbookCache") {
            packageName.set("com.bieniucieniu.cookbook.mobile.cache")
        }
    }
}

compose.resources {
    packageOfResClass = "com.bieniucieniu.cookbook.mobile.resources"
    publicResClass = false
}
