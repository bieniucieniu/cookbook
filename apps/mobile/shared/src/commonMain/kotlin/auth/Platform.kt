package com.bieniucieniu.cookbook.mobile.auth

/** Cryptographically secure random bytes: `SecureRandom` on Android, `arc4random_buf` on iOS. */
expect fun secureRandomBytes(size: Int): ByteArray

/**
 * Where the session token lives: Keychain on iOS, an Android Keystore key wrapping
 * SharedPreferences on Android. Never in the cache database.
 */
expect class TokenStore {
    fun read(): String?
    fun write(token: String?)
}

/**
 * Opens [url] in the system browser session (ASWebAuthenticationSession / Custom Tabs) and returns
 * the callback URL once the browser lands on [callbackScheme]`://…`, or null if the person closed it.
 */
expect class AuthLauncher {
    suspend fun authenticate(url: String, callbackScheme: String): String?
}
