@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.bieniucieniu.cookbook.mobile.auth

import kotlinx.cinterop.*
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AuthenticationServices.ASPresentationAnchor
import platform.AuthenticationServices.ASWebAuthenticationPresentationContextProvidingProtocol
import platform.AuthenticationServices.ASWebAuthenticationSession
import platform.CoreFoundation.*
import platform.Foundation.*
import platform.Security.*
import platform.UIKit.UIApplication
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.darwin.NSObject
import platform.posix.arc4random_buf
import kotlin.coroutines.resume

actual fun secureRandomBytes(size: Int): ByteArray {
    val bytes = ByteArray(size)
    bytes.usePinned { arc4random_buf(it.addressOf(0), size.toULong()) }
    return bytes
}

/** One generic-password Keychain item, readable after first unlock, never synced off the device. */
actual class TokenStore {
    actual fun read(): String? = memScoped {
        val query = query(
            kSecReturnData to kCFBooleanTrue,
            kSecMatchLimit to kSecMatchLimitOne,
        )
        val result = alloc<CFTypeRefVar>()
        val status = SecItemCopyMatching(query, result.ptr)
        CFRelease(query)
        if (status != errSecSuccess) return null
        val data = CFBridgingRelease(result.value) as? NSData ?: return null
        NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
    }

    actual fun write(token: String?) {
        val match = query()
        SecItemDelete(match)
        CFRelease(match)
        if (token == null) return
        @Suppress("CAST_NEVER_SUCCEEDS")
        val data = (token as NSString).dataUsingEncoding(NSUTF8StringEncoding) ?: return
        val value = CFBridgingRetain(data)
        val item = query(
            kSecValueData to value,
            kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
        )
        SecItemAdd(item, null)
        CFRelease(item)
        CFRelease(value)
    }

    /** Class, service, and account, plus [extra]. The caller releases the dictionary. */
    private fun query(vararg extra: Pair<CFStringRef?, CFTypeRef?>): CFMutableDictionaryRef? {
        val dictionary =
            CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        val service = CFBridgingRetain(SERVICE as NSString)
        val account = CFBridgingRetain(ACCOUNT as NSString)
        CFDictionaryAddValue(dictionary, kSecClass, kSecClassGenericPassword)
        CFDictionaryAddValue(dictionary, kSecAttrService, service)
        CFDictionaryAddValue(dictionary, kSecAttrAccount, account)
        for ([key, value] in extra) CFDictionaryAddValue(dictionary, key, value)
        // The dictionary retained them.
        CFRelease(service)
        CFRelease(account)
        return dictionary
    }

    private companion object {
        const val SERVICE = "com.bieniucieniu.cookbook.mobile"
        const val ACCOUNT = "session"
    }
}

private class WindowAnchor : NSObject(), ASWebAuthenticationPresentationContextProvidingProtocol {
    override fun presentationAnchorForWebAuthenticationSession(session: ASWebAuthenticationSession): ASPresentationAnchor {
        val scenes = UIApplication.sharedApplication.connectedScenes
        val window = scenes.firstNotNullOfOrNull { scene ->
            (scene as? UIWindowScene)?.windows?.firstNotNullOfOrNull { (it as? UIWindow)?.takeIf { w -> w.isKeyWindow() } }
        }
        return window ?: UIWindow()
    }
}

actual class AuthLauncher {
    // ASWebAuthenticationSession holds its context provider weakly.
    private val anchor = WindowAnchor()

    actual suspend fun authenticate(url: String, callbackScheme: String): String? =
        suspendCancellableCoroutine { continuation ->
            val session = ASWebAuthenticationSession(
                uRL = NSURL(string = url),
                callbackURLScheme = callbackScheme,
            ) { callback, error ->
                if (continuation.isActive) continuation.resume(if (error == null) callback?.absoluteString else null)
            }
            session.presentationContextProvider = anchor
            session.prefersEphemeralWebBrowserSession = false
            continuation.invokeOnCancellation { session.cancel() }
            if (!session.start() && continuation.isActive) continuation.resume(null)
        }
}
