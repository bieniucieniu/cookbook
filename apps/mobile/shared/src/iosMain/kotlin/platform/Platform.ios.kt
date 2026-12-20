@file:OptIn(ExperimentalForeignApi::class)

package com.bieniucieniu.cookbook.mobile.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIApplication
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.posix.memcpy
import kotlin.coroutines.resume

@Composable
actual fun KeepScreenOn() {
    DisposableEffect(Unit) {
        UIApplication.sharedApplication.idleTimerDisabled = true
        onDispose { UIApplication.sharedApplication.idleTimerDisabled = false }
    }
}

actual class TimerAlerts {
    private val center get() = UNUserNotificationCenter.currentNotificationCenter()

    actual fun requestPermission() {
        center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { _, _ -> }
    }

    actual fun schedule(id: String, title: String, atMillis: Long) {
        val seconds = (atMillis / 1000.0) - NSDate().timeIntervalSince1970
        if (seconds <= 0) return
        val content = UNMutableNotificationContent().apply {
            setTitle(title)
            setSound(UNNotificationSound.defaultSound)
        }
        val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(seconds, repeats = false)
        center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier(id, content, trigger), null)
    }

    actual fun cancel(id: String) {
        center.removePendingNotificationRequestsWithIdentifiers(listOf(id))
    }
}

private fun topViewController(): UIViewController? {
    val window = UIApplication.sharedApplication.connectedScenes.firstNotNullOfOrNull { scene ->
        (scene as? UIWindowScene)?.windows?.firstNotNullOfOrNull { (it as? UIWindow)?.takeIf { w -> w.isKeyWindow() } }
    }
    var top = window?.rootViewController
    while (top?.presentedViewController != null) top = top.presentedViewController
    return top
}

actual class PhotoPicker {
    // PHPickerViewController holds its delegate weakly.
    private var delegate: PickerDelegate? = null

    actual suspend fun pickJpeg(maxBytes: Int): ByteArray? {
        val image = pickImage() ?: return null
        // Resizing and re-encoding take hundreds of ms; keep them off the main thread.
        return withContext(Dispatchers.Default) { jpeg(image, maxBytes) }
    }

    private suspend fun pickImage(): UIImage? = suspendCancellableCoroutine { continuation ->
        val configuration = PHPickerConfiguration().apply {
            setFilter(PHPickerFilter.imagesFilter)
            setSelectionLimit(1)
        }
        val picker = PHPickerViewController(configuration)
        val handler = PickerDelegate { image ->
            delegate = null
            if (continuation.isActive) continuation.resume(image)
        }
        delegate = handler
        picker.delegate = handler
        val presenter = topViewController()
        if (presenter == null) {
            continuation.resume(null)
            return@suspendCancellableCoroutine
        }
        presenter.presentViewController(picker, animated = true, completion = null)
    }

    /** Downscale to at most 2560 pt on the long side, then lower JPEG quality until it fits. */
    private fun jpeg(image: UIImage, maxBytes: Int): ByteArray? {
        val (width, height) = image.size.useContents { width to height }
        val scale = minOf(1.0, 2560.0 / maxOf(width, height))
        val target = CGSizeMake(width * scale, height * scale)
        val resized = UIGraphicsImageRenderer(size = target).imageWithActions { _ ->
            image.drawInRect(CGRectMake(0.0, 0.0, width * scale, height * scale))
        }
        var quality = 0.9
        while (quality >= 0.4) {
            val data = UIImageJPEGRepresentation(resized, quality) ?: return null
            if (data.length.toInt() <= maxBytes) return data.toByteArray()
            quality -= 0.1
        }
        return null
    }
}

private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    val out = ByteArray(size)
    if (size > 0) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

private class PickerDelegate(private val done: (UIImage?) -> Unit) : NSObject(), PHPickerViewControllerDelegateProtocol {
    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        val result = didFinishPicking.firstOrNull() as? PHPickerResult
        if (result == null) {
            done(null)
            return
        }
        result.itemProvider.loadDataRepresentationForTypeIdentifier("public.image") { data, _ ->
            val image = data?.let { UIImage(data = it) }
            dispatch_async(dispatch_get_main_queue()) { done(image) }
        }
    }
}
