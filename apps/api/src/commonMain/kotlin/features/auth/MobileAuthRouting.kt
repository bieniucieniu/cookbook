package com.bieniucieniu.cookbook.features.auth

import com.bieniucieniu.cookbook.core.http.ErrorBody
import io.ktor.http.HttpStatusCode
import io.ktor.openapi.jsonSchema
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondRedirect
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.openapi.describe
import io.ktor.server.routing.post
import io.ktor.utils.io.ExperimentalKtorApi
import org.koin.ktor.ext.inject

/** Native app login. Separate from the web routes so each route has one behaviour. */
@OptIn(ExperimentalKtorApi::class)
fun Route.configureMobileAuthRouting() {
    val mobile: MobileAuthService by inject()

    get("/auth/mobile/login") {
        call.respondRedirect(mobile.loginUrl(call.request.queryParameters["code_challenge"]))
    }.describe {
        operationId = "mobileLogin"
        tag("auth")
        description = "Start a native app login in the system browser. Query `code_challenge` is the app's S256 PKCE " +
            "challenge (base64url SHA-256 of its code verifier). Redirects to WorkOS AuthKit."
        responses {
            HttpStatusCode.Found { description = "Redirect to WorkOS" }
            HttpStatusCode.BadRequest { description = "Missing or malformed challenge"; schema = jsonSchema<ErrorBody>() }
            HttpStatusCode.ServiceUnavailable { description = "WorkOS is not configured"; schema = jsonSchema<ErrorBody>() }
        }
    }

    get("/auth/mobile/callback") {
        call.respondRedirect(mobile.callback(call))
    }.describe {
        operationId = "mobileAuthCallback"
        tag("auth")
        description = "Exchange the AuthKit code and redirect to $MOBILE_RETURN_URL with a one-time code."
        responses {
            HttpStatusCode.Found { description = "Redirect to the app" }
            HttpStatusCode.BadRequest { description = "Missing or expired login"; schema = jsonSchema<ErrorBody>() }
            HttpStatusCode.ServiceUnavailable { description = "WorkOS is not configured"; schema = jsonSchema<ErrorBody>() }
        }
    }

    post("/auth/mobile/token") {
        call.respond(mobile.token(call.receive<MobileTokenRequest>()))
    }.describe {
        operationId = "mobileToken"
        tag("auth")
        description = "Trade the one-time code and the app's code verifier for a bearer session token."
        requestBody {
            required = true
            description = "One-time code and code verifier"
            schema = jsonSchema<MobileTokenRequest>()
        }
        responses {
            HttpStatusCode.OK { description = "Session token"; schema = jsonSchema<MobileTokenResponse>() }
            HttpStatusCode.BadRequest { description = "Unknown, used, expired, or mismatched code"; schema = jsonSchema<ErrorBody>() }
        }
    }

    post("/auth/mobile/logout") {
        mobile.logout(call)
        call.respond(HttpStatusCode.NoContent)
    }.describe {
        operationId = "mobileLogout"
        tag("auth")
        description = "Delete the bearer session."
        responses {
            HttpStatusCode.NoContent { description = "Logged out" }
            HttpStatusCode.Unauthorized { description = "No session"; schema = jsonSchema<ErrorBody>() }
        }
    }
}
