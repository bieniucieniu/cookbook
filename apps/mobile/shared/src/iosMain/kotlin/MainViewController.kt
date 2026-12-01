package com.bieniucieniu.cookbook.mobile

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.window.ComposeUIViewController
import com.bieniucieniu.cookbook.mobile.auth.AuthLauncher
import com.bieniucieniu.cookbook.mobile.auth.TokenStore
import com.bieniucieniu.cookbook.mobile.data.CacheDriverFactory
import com.bieniucieniu.cookbook.mobile.platform.PhotoPicker
import com.bieniucieniu.cookbook.mobile.platform.TimerAlerts
import com.bieniucieniu.cookbook.mobile.ui.glass.LocalNativeGlassFactory
import com.bieniucieniu.cookbook.mobile.ui.glass.NativeGlassFactory
import org.koin.dsl.module
import platform.UIKit.UIViewController

private val iosPlatformModule = module {
    single { TokenStore() }
    single { AuthLauncher() }
    single { CacheDriverFactory() }
    single { TimerAlerts() }
    single { PhotoPicker() }
}

/** iOS entry point, called from Swift (`ContentView.swift`) with the SwiftUI glass factory. */
@Suppress("FunctionName", "unused")
fun MainViewController(glass: NativeGlassFactory): UIViewController = ComposeUIViewController {
    CompositionLocalProvider(LocalNativeGlassFactory provides glass) {
        App(iosPlatformModule)
    }
}
