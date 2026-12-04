package com.bieniucieniu.cookbook.mobile

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.window.ComposeUIViewController
import com.bieniucieniu.cookbook.mobile.auth.AuthLauncher
import com.bieniucieniu.cookbook.mobile.auth.TokenStore
import com.bieniucieniu.cookbook.mobile.data.ApiOriginStore
import com.bieniucieniu.cookbook.mobile.data.CacheDriverFactory
import com.bieniucieniu.cookbook.mobile.platform.PhotoPicker
import com.bieniucieniu.cookbook.mobile.platform.TimerAlerts
import com.bieniucieniu.cookbook.mobile.ui.glass.LocalNativeGlassFactory
import com.bieniucieniu.cookbook.mobile.ui.glass.NativeGlassFactory
import org.koin.dsl.module
import kotlin.experimental.ExperimentalNativeApi
import platform.Foundation.NSBundle
import platform.UIKit.UIViewController

private val iosPlatformModule = module {
    single { TokenStore() }
    single { AuthLauncher() }
    single { CacheDriverFactory() }
    single { TimerAlerts() }
    single { PhotoPicker() }
}

/** The simulator shares the Mac's network. */
private const val DEFAULT_API_URL = "http://127.0.0.1:8080"

/**
 * API origin from the `CookbookApiUrl` Info.plist key, which Xcode fills from the
 * `COOKBOOK_API_URL` build setting (`iosApp/Config/Cookbook.xcconfig`, overridable in the
 * gitignored `Local.xcconfig` or on the `xcodebuild` command line).
 */
private fun apiUrl(): String {
    val value = NSBundle.mainBundle.objectForInfoDictionaryKey("CookbookApiUrl") as? String
    return value?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("$(") } ?: DEFAULT_API_URL
}

/** iOS entry point, called from Swift (`ContentView.swift`) with the SwiftUI glass factory. */
@OptIn(ExperimentalNativeApi::class)
@Suppress("FunctionName", "unused")
fun MainViewController(glass: NativeGlassFactory): UIViewController {
    val url = apiUrl()
    // Debug builds (Xcode's Debug configuration links the debug framework) can switch the API origin in Settings.
    val apiOriginStore = if (kotlin.native.Platform.isDebugBinary) ApiOriginStore() else null
    return ComposeUIViewController {
        CompositionLocalProvider(LocalNativeGlassFactory provides glass) {
            App(iosPlatformModule, apiUrl = url, apiOriginStore = apiOriginStore)
        }
    }
}
