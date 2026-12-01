package com.bieniucieniu.cookbook.mobile.data

import android.content.Context
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.bieniucieniu.cookbook.mobile.cache.CookbookCache

actual class CacheDriverFactory(private val context: Context) {
    actual fun create(): SqlDriver = AndroidSqliteDriver(CookbookCache.Schema, context, "cookbook-cache.db")
}
