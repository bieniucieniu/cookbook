package com.bieniucieniu.cookbook.mobile.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.browser.customtabs.CustomTabsIntent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

private val random = SecureRandom()

actual fun secureRandomBytes(size: Int): ByteArray = ByteArray(size).also(random::nextBytes)

/** AES-GCM key in the Android Keystore; the encrypted token sits in private SharedPreferences. */
actual class TokenStore(context: Context) {
    private val prefs = context.getSharedPreferences("cookbook_auth", Context.MODE_PRIVATE)

    actual fun read(): String? {
        val stored = prefs.getString(KEY_TOKEN, null) ?: return null
        return try {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_SIZE))
            cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE).decodeToString()
        } catch (_: Exception) {
            // Key gone (restore to a new device, cleared credentials): sign in again.
            prefs.edit().remove(KEY_TOKEN).apply()
            null
        }
    }

    actual fun write(token: String?) {
        if (token == null) {
            prefs.edit().remove(KEY_TOKEN).apply()
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val sealed = cipher.iv + cipher.doFinal(token.encodeToByteArray())
        prefs.edit().putString(KEY_TOKEN, Base64.encodeToString(sealed, Base64.NO_WRAP)).apply()
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "cookbook_session"
        const val KEY_TOKEN = "session"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
    }
}

/**
 * Hand-off between the Custom Tab and [AuthLauncher]. `MainActivity` (singleTask, with a
 * `cookbook://auth` intent filter) calls [deliver] with the redirect and [resumed] on resume.
 */
object AuthRedirects {
    private var pending: CompletableDeferred<String?>? = null

    fun deliver(uri: Uri?) {
        if (uri?.scheme == CALLBACK_SCHEME) pending?.complete(uri.toString())
    }

    /** Back in the app with no redirect: the tab was closed, so stop waiting. */
    fun resumed() {
        val waiting = pending ?: return
        // onNewIntent runs before onResume, so a real redirect has already completed it.
        if (!waiting.isCompleted) waiting.complete(null)
    }

    internal suspend fun await(launch: () -> Unit): String? {
        val deferred = CompletableDeferred<String?>()
        pending = deferred
        try {
            launch()
            // Ignore the resume the launch itself may cause before the tab is up.
            delay(300.milliseconds)
            return withTimeoutOrNull(10.minutes) { deferred.await() }
        } finally {
            pending = null
        }
    }
}

actual class AuthLauncher(private val context: Context) {
    actual suspend fun authenticate(url: String, callbackScheme: String): String? = AuthRedirects.await {
        val tab = CustomTabsIntent.Builder().setShowTitle(true).build()
        tab.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        tab.launchUrl(context, Uri.parse(url))
    }
}
