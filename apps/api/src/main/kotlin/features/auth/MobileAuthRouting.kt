package com.bieniucieniu.cookbook.features.auth

import com.bieniucieniu.cookbook.app.ApiVersion
import com.bieniucieniu.cookbook.core.http.ErrorBody
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpResponse
import io.micronaut.http.annotation.Body
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Post
import io.micronaut.http.annotation.QueryValue
import io.micronaut.security.annotation.Secured
import io.micronaut.security.rules.SecurityRule
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import java.net.URI

/** Native app login. Separate from the web routes so each route has one behaviour. */
@Controller(ApiVersion.V1)
@Secured(SecurityRule.IS_ANONYMOUS)
@Tag(name = "auth")
class MobileAuthController(private val mobile: MobileAuthService) {
    @Get("/auth/mobile/login")
    @Operation(
        operationId = "mobileLogin",
        description = "Start a native app login in the system browser. Query `code_challenge` is the app's S256 PKCE " +
            "challenge (base64url SHA-256 of its code verifier). Redirects to WorkOS AuthKit.",
    )
    @ApiResponse(responseCode = "302", description = "Redirect to WorkOS")
    @ApiResponse(
        responseCode = "400",
        description = "Missing or malformed challenge",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorBody::class))],
    )
    @ApiResponse(
        responseCode = "503",
        description = "WorkOS is not configured",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorBody::class))],
    )
    suspend fun login(@QueryValue("code_challenge") codeChallenge: String?): HttpResponse<*> =
        HttpResponse.redirect<Any>(URI.create(mobile.loginUrl(codeChallenge)))

    @Get("/auth/mobile/callback")
    @Operation(
        operationId = "mobileAuthCallback",
        description = "Exchange the AuthKit code and redirect to $MOBILE_RETURN_URL with a one-time code.",
    )
    @ApiResponse(responseCode = "302", description = "Redirect to the app")
    @ApiResponse(
        responseCode = "400",
        description = "Missing or expired login",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorBody::class))],
    )
    @ApiResponse(
        responseCode = "503",
        description = "WorkOS is not configured",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorBody::class))],
    )
    suspend fun callback(request: HttpRequest<*>): HttpResponse<*> =
        HttpResponse.redirect<Any>(URI.create(mobile.callback(request)))

    @Post("/auth/mobile/token")
    @Operation(
        operationId = "mobileToken",
        description = "Trade the one-time code and the app's code verifier for a bearer session token.",
    )
    @io.swagger.v3.oas.annotations.parameters.RequestBody(
        required = true,
        description = "One-time code and code verifier",
    )
    @ApiResponse(
        responseCode = "200",
        description = "Session token",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = MobileTokenResponse::class))],
    )
    @ApiResponse(
        responseCode = "400",
        description = "Unknown, used, expired, or mismatched code",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorBody::class))],
    )
    suspend fun token(@Body body: MobileTokenRequest): MobileTokenResponse = mobile.token(body)

    @Post("/auth/mobile/logout")
    @Operation(operationId = "mobileLogout", description = "Delete the bearer session.")
    @ApiResponse(responseCode = "204", description = "Logged out")
    @ApiResponse(
        responseCode = "401",
        description = "No session",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorBody::class))],
    )
    suspend fun logout(request: HttpRequest<*>): HttpResponse<Unit> {
        mobile.logout(request)
        return HttpResponse.noContent()
    }
}
