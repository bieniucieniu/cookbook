package com.bieniucieniu.cookbook.mobile

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.window.ComposeUIViewController
import com.bieniucieniu.cookbook.mobile.ui.glass.LocalNativeGlassFactory
import com.bieniucieniu.cookbook.mobile.ui.glass.NativeGlassFactory
import platform.UIKit.UIViewController

/** iOS entry point, called from Swift (`ContentView.swift`) with the SwiftUI glass factory. */
@Suppress("FunctionName", "unused")
fun MainViewController(glass: NativeGlassFactory): UIViewController = ComposeUIViewController {
    CompositionLocalProvider(LocalNativeGlassFactory provides glass) {
        App()
    }
}
