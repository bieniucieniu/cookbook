package com.bieniucieniu.cookbook.mobile.data

import android.content.Context

actual class ApiOriginStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("cookbook_debug", Context.MODE_PRIVATE)

    actual fun read(): String? = prefs.getString(KEY, null)

    actual fun write(url: String?) {
        // commit, not apply: the app graph is rebuilt from this value right after.
        prefs.edit().apply { if (url == null) remove(KEY) else putString(KEY, url) }.commit()
    }

    private companion object {
        const val KEY = "api_origin"
    }
}
