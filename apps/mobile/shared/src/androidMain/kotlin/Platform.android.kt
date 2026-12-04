package com.bieniucieniu.cookbook.mobile

import android.content.Context
import com.bieniucieniu.cookbook.mobile.auth.AuthLauncher
import com.bieniucieniu.cookbook.mobile.auth.TokenStore
import com.bieniucieniu.cookbook.mobile.data.CacheDriverFactory
import com.bieniucieniu.cookbook.mobile.platform.PhotoPicker
import com.bieniucieniu.cookbook.mobile.platform.TimerAlerts
import org.koin.core.module.Module
import org.koin.dsl.module

/** Android pieces of the app graph. `MainActivity` passes this to `App`. */
fun androidPlatformModule(context: Context): Module {
    return module {
        val app = context.applicationContext
        single { TokenStore(app) }
        single { AuthLauncher(app) }
        single { CacheDriverFactory(app) }
        single { TimerAlerts(app) }
        single { PhotoPicker(app) }
    }
}
