package com.bieniucieniu.cookbook.features.auth

import com.bieniucieniu.cookbook.app.ApiVersion
import com.bieniucieniu.cookbook.core.http.ErrorBody
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpResponse
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Post
import io.micronaut.security.annotation.Secured
import io.micronaut.security.authentication.Authentication
import io.micronaut.security.rules.SecurityRule
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import java.net.URI

@Controller(ApiVersion.V1)
@Secured(SecurityRule.IS_ANONYMOUS)
@Tag(name = "auth")
class AuthController(private val auth: AuthService) {
    @Get("/auth/login")
    @Operation(operationId = "login", description = "Redirect to WorkOS AuthKit.")
    @ApiResponse(responseCode = "302", description = "Redirect to WorkOS")
    @ApiResponse(
        responseCode = "503",
        description = "WorkOS is not configured",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorBody::class))],
    )
    suspend fun login(): HttpResponse<*> = HttpResponse.redirect<Any>(URI.create(auth.loginUrl()))

    @Get("/auth/callback")
    @Operation(operationId = "authCallback", description = "Exchange the AuthKit code and start a local session.")
    @ApiResponse(responseCode = "302", description = "Session cookie set")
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
    suspend fun callback(request: HttpRequest<*>): HttpResponse<*> = auth.callback(request)

    @Get("/auth/me")
    @Operation(operationId = "currentUser")
    @ApiResponse(
        responseCode = "200",
        description = "Signed-in user",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = MeResponse::class))],
    )
    @ApiResponse(
        responseCode = "401",
        description = "No session",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorBody::class))],
    )
    suspend fun me(authentication: Authentication?): MeResponse = auth.me(authentication.actor())

    @Post("/auth/logout")
    @Operation(operationId = "logout", description = "Delete the local session and redirect.")
    @ApiResponse(responseCode = "302", description = "Logged out")
    suspend fun logout(request: HttpRequest<*>): HttpResponse<*> = auth.logout(request)
}
