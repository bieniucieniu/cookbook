package com.bieniucieniu.cookbook.mobile.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.bieniucieniu.cookbook.mobile.cache.CookbookCache

actual class CacheDriverFactory {
    actual fun create(): SqlDriver = NativeSqliteDriver(CookbookCache.Schema, "cookbook-cache.db")
}
