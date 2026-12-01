package com.bieniucieniu.cookbook.mobile

import android.content.Context
import com.bieniucieniu.cookbook.mobile.auth.AuthLauncher
import com.bieniucieniu.cookbook.mobile.auth.TokenStore
import com.bieniucieniu.cookbook.mobile.data.CacheDriverFactory
import com.bieniucieniu.cookbook.mobile.platform.PhotoPicker
import com.bieniucieniu.cookbook.mobile.platform.TimerAlerts
import org.koin.core.module.Module
import org.koin.dsl.module

/** 10.0.2.2 is the Android emulator's alias for the host loopback. */
actual fun platformBaseUrl(): String = "http://10.0.2.2:8080"

/** Android pieces of the app graph. `MainActivity` passes this to `App`. */
fun androidPlatformModule(context: Context): Module {
    val app = context.applicationContext
    return module {
        single { TokenStore(app) }
        single { AuthLauncher(app) }
        single { CacheDriverFactory(app) }
        single { TimerAlerts(app) }
        single { PhotoPicker(app) }
    }
}
