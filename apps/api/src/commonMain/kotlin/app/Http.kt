package com.bieniucieniu.cookbook.app

import com.bieniucieniu.cookbook.features.photos.S3Config
import com.bieniucieniu.cookbook.s3.S3Client
import io.ktor.client.HttpClient
import com.bieniucieniu.cookbook.lib.utils.httpEngine
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import org.koin.core.module.dsl.onClose
import org.koin.core.module.dsl.onOptions
import org.koin.dsl.module

val httpModule = module {
    single {
        HttpClient(httpEngine) {
            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys = true
                        explicitNulls = false
                    },
                )
            }
        }
    }.onOptions {
        // Koin closes on ApplicationStopping, before our own subscribers run.
        onClose { it?.close() }
    }
    single {
        val config = get<S3Config>()
        S3Client(
            http = get(),
            endpoint = config.endpoint,
            accessKey = config.accessKey,
            secretKey = config.secretKey,
        )
    }
}
