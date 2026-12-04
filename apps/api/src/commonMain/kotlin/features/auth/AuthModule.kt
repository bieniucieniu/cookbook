package com.bieniucieniu.cookbook.features.auth

import com.bieniucieniu.cookbook.workos.SecureBytes
import com.bieniucieniu.cookbook.workos.WorkOS
import dev.whyoleg.cryptography.random.CryptographyRandom
import org.koin.dsl.module

class OptionalWorkOS(val client: WorkOS?)

val authModule = module {
    single { AuthConfig.fromEnv() }
    single { AuthRepository(get(), get()) }
    single<SessionReader> { SessionService(get(), get<AuthConfig>().agentToken) }
    single {
        val config = get<AuthConfig>()
        OptionalWorkOS(
            if (!config.configured) {
                null
            } else {
                WorkOS(
                    apiKey = config.apiKey,
                    clientId = config.clientId,
                    httpClient = get(),
                    apiBaseUrl = config.apiBaseUrl,
                    secureBytes = SecureBytes { CryptographyRandom.nextBytes(it) },
                )
            },
        )
    }
    single { AuthService(config = get(), repository = get(), workos = get<OptionalWorkOS>().client) }
    single { MobileAuthService(config = get(), repository = get(), auth = get(), workos = get<OptionalWorkOS>().client) }
}
