package com.bieniucieniu.cookbook.mobile.platform

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.MainThread
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.bieniucieniu.cookbook.mobile.platform.AndroidHost.pending
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
actual fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

/**
 * Activity-bound pieces (photo picker, notification permission). `MainActivity` calls [attach] in
 * `onCreate`, before it is started, as activity result contracts require.
 *
 * Threading: main thread only, no locks. [attach] runs in `onCreate`, the activity result
 * callbacks arrive on main, and [pick] / [requestNotifications] are called from view model
 * scopes (`Dispatchers.Main`). `synchronized` would not help: [pick] suspends on `await()`,
 * which cannot sit inside a lock. A call off the main thread throws (see [checkMainThread]).
 * One pick at a time: a second [pick] replaces [pending] and the first never completes.
 */
object AndroidHost {
    private var pending: CompletableDeferred<Uri?>? = null
    internal var pickImage: (() -> Unit)? = null
    internal var requestNotifications: (() -> Unit)? = null

    @MainThread
    fun attach(activity: ComponentActivity) {
        val picker = activity.registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            pending?.complete(uri)
        }
        pickImage = {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        val permission = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
        requestNotifications = {
            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    activity,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    @MainThread
    internal suspend fun pick(): Uri? {
        val launch = pickImage ?: return null
        val deferred = CompletableDeferred<Uri?>()
        pending = deferred
        launch()
        return deferred.await().also { pending = null }
    }


}

actual class TimerAlerts(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    actual fun requestPermission() {
        AndroidHost.requestNotifications?.invoke()
    }

    actual fun schedule(id: String, title: String, atMillis: Long) {
        ensureChannel(context)
        // Inexact but allowed in doze; no exact-alarm permission needed for a kitchen timer alert.
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, intent(id, title))
    }

    actual fun cancel(id: String) {
        alarms.cancel(intent(id, ""))
    }

    private fun intent(id: String, title: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        id.hashCode(),
        Intent(context, TimerReceiver::class.java)
            .setAction(ACTION)
            .putExtra(EXTRA_ID, id)
            .putExtra(EXTRA_TITLE, title),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    internal companion object {
        const val ACTION = "com.bieniucieniu.cookbook.mobile.TIMER"
        const val EXTRA_ID = "id"
        const val EXTRA_TITLE = "title"
        const val CHANNEL = "timers"

        fun ensureChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)

            if (manager.getNotificationChannel(CHANNEL) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL,
                        "Cooking timers",
                        NotificationManager.IMPORTANCE_HIGH
                    )
                )
            }
        }
    }
}

/** Posts the "Timer done" notification. Declared in the shared module's manifest. */
class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TimerAlerts.ACTION) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        TimerAlerts.ensureChannel(context)
        val id = intent.getStringExtra(TimerAlerts.EXTRA_ID) ?: return
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val notification = NotificationCompat.Builder(context, TimerAlerts.CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(intent.getStringExtra(TimerAlerts.EXTRA_TITLE) ?: "Timer done")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(launch?.let { PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE) })
            .build()
        context.getSystemService(NotificationManager::class.java).notify(id.hashCode(), notification)
    }
}

actual class PhotoPicker(private val context: Context) {
    actual suspend fun pickJpeg(maxBytes: Int): ByteArray? {
        val uri = AndroidHost.pick() ?: return null
        return withContext(Dispatchers.IO) { reencode(uri, maxBytes) }
    }

    /** Downscale to at most 2560 px on the long side, then lower JPEG quality until it fits. */
    private fun reencode(uri: Uri, maxBytes: Int): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2560) sample *= 2
        val bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        var quality = 90
        while (true) {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (out.size() <= maxBytes || quality <= 40) return out.toByteArray().takeIf { it.size <= maxBytes }
            quality -= 10
        }
    }
}
