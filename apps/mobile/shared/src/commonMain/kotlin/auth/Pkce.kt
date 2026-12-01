package com.bieniucieniu.cookbook.mobile.auth

import org.kotlincrypto.hash.sha2.SHA256
import kotlin.io.encoding.Base64

private val base64Url = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

/** An RFC 7636 S256 pair. The verifier stays in memory; only the challenge leaves the app first. */
data class Pkce(val verifier: String, val challenge: String) {
    companion object {
        fun create(): Pkce = fromVerifier(base64Url.encode(secureRandomBytes(32)))

        fun fromVerifier(verifier: String): Pkce =
            Pkce(verifier, base64Url.encode(SHA256().digest(verifier.encodeToByteArray())))
    }
}
