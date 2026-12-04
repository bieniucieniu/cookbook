package com.bieniucieniu.cookbook.mobile.data

import platform.Foundation.NSUserDefaults

actual class ApiOriginStore {
    private val defaults get() = NSUserDefaults.standardUserDefaults

    actual fun read(): String? = defaults.stringForKey(KEY)

    actual fun write(url: String?) {
        if (url == null) defaults.removeObjectForKey(KEY) else defaults.setObject(url, KEY)
    }

    private companion object {
        const val KEY = "CookbookApiOriginOverride"
    }
}
