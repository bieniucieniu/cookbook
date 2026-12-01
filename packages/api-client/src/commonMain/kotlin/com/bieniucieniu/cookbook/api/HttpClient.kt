package com.bieniucieniu.cookbook.api

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/** JSON settings for the generated models: unknown fields are ignored, so a newer API stays readable. */
val CookbookJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    explicitNulls = false
}

/** Installs what the generated client needs on a caller-built [HttpClient]. */
fun HttpClientConfig<*>.installCookbookDefaults() {
    install(ContentNegotiation) { json(CookbookJson) }
    expectSuccess = false
}

/**
 * An [HttpClient] on the platform engine (Android on Android, Darwin on iOS) with
 * [installCookbookDefaults]. The caller owns it and closes it.
 */
expect fun defaultHttpClient(block: HttpClientConfig<*>.() -> Unit = {}): HttpClient
