package com.bieniucieniu.cookbook.core.health

import com.bieniucieniu.cookbook.app.ApiVersion
import io.micronaut.http.MediaType
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Produces
import io.micronaut.security.annotation.Secured
import io.micronaut.security.rules.SecurityRule
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag

/** Liveness only: no database or session lookup, so probes stay green while Postgres restarts. */
@Controller(ApiVersion.V1)
@Secured(SecurityRule.IS_ANONYMOUS)
@Tag(name = "meta")
class HealthController {
    @Get
    @Produces(MediaType.TEXT_PLAIN)
    @Operation(operationId = "getRoot")
    @ApiResponse(responseCode = "200", description = "Greeting")
    fun root(): String = "Hello, Micronaut!"

    @Get("/health")
    @Produces(MediaType.TEXT_PLAIN)
    @Operation(operationId = "getHealth")
    @ApiResponse(responseCode = "200", description = "Liveness")
    fun health(): String = "ok"
}
