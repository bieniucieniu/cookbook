package com.bieniucieniu.cookbook.mobile.platform

import androidx.compose.runtime.Composable

/** Keeps the screen on while in composition: cook mode, like the web's wake lock. */
@Composable
expect fun KeepScreenOn()

/**
 * System notifications for cook timers, scheduled when a timer starts so they fire in the
 * background too. Android: AlarmManager + a notification channel. iOS: UNUserNotificationCenter.
 */
expect class TimerAlerts {
    fun requestPermission()
    fun schedule(id: String, title: String, atMillis: Long)
    fun cancel(id: String)
}

/**
 * Picks one image and returns it re-encoded as JPEG of at most [maxBytes] (the API's
 * `PHOTO_MAX_BYTES`, 5 MiB). Null when the person cancels.
 */
expect class PhotoPicker {
    suspend fun pickJpeg(maxBytes: Int = 5 * 1024 * 1024): ByteArray?
}
