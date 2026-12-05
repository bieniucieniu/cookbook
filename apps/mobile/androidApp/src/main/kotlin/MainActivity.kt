package com.bieniucieniu.cookbook.mobile

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.bieniucieniu.cookbook.mobile.app.DeepLinks
import com.bieniucieniu.cookbook.mobile.auth.AuthRedirects
import com.bieniucieniu.cookbook.mobile.data.ApiOriginStore
import com.bieniucieniu.cookbook.mobile.platform.AndroidHost

/**
 * Hosts the shared Compose UI. `singleTask` with the `cookbook://auth` intent filter, so the
 * Custom Tab's login redirect comes back here through [onNewIntent]. `cookbook://recipes/…`
 * links go to [DeepLinks].
 */
class MainActivity : ComponentActivity() {
    private val platform by lazy { androidPlatformModule(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        AndroidHost.attach(this)
        AuthRedirects.deliver(intent?.data)
        // A recreated activity has already handled its launch link.
        if (savedInstanceState == null) intent?.data?.let { DeepLinks.open(it.toString()) }
        // Debug builds can switch the API origin in Settings.
        val apiOriginStore = if (BuildConfig.DEBUG) ApiOriginStore(this) else null
        setContent { App(platform, apiUrl = BuildConfig.API_URL, apiOriginStore = apiOriginStore) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        AuthRedirects.deliver(intent.data)
        intent.data?.let { DeepLinks.open(it.toString()) }
    }

    override fun onResume() {
        super.onResume()
        AuthRedirects.resumed()
    }
}
