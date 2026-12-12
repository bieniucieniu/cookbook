package com.bieniucieniu.cookbook.features.photos

import com.bieniucieniu.cookbook.app.ApiVersion
import com.bieniucieniu.cookbook.core.http.ApiException
import com.bieniucieniu.cookbook.core.http.ErrorBody
import com.bieniucieniu.cookbook.features.auth.actor
import com.bieniucieniu.cookbook.features.auth.orLoginRequired
import com.bieniucieniu.cookbook.features.recipes.domain.PhotoCreated
import com.bieniucieniu.cookbook.features.recipes.domain.PhotoUpload
import io.micronaut.http.HttpResponse
import io.micronaut.http.HttpStatus
import io.micronaut.http.MediaType
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Part
import io.micronaut.http.annotation.Post
import io.micronaut.http.annotation.Status
import io.micronaut.http.multipart.CompletedFileUpload
import io.micronaut.security.annotation.Secured
import io.micronaut.security.authentication.Authentication
import io.micronaut.security.rules.SecurityRule
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.parameters.RequestBody
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag

@Controller(ApiVersion.V1)
@Secured(SecurityRule.IS_ANONYMOUS)
@Tag(name = "photos")
class PhotoController(private val photos: PhotoService) {
    @Post("/photos", consumes = [MediaType.MULTIPART_FORM_DATA])
    @Status(HttpStatus.CREATED)
    @Secured(SecurityRule.IS_AUTHENTICATED)
    @Operation(operationId = "uploadPhoto")
    @RequestBody(
        required = true,
        description = "Multipart field file. jpeg, png, or webp.",
        content = [Content(mediaType = MediaType.MULTIPART_FORM_DATA, schema = Schema(implementation = PhotoUpload::class))],
    )
    @ApiResponse(responseCode = "201", description = "Stored photo")
    @ApiResponse(
        responseCode = "400",
        description = "Rejected photo",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorBody::class))],
    )
    @ApiResponse(
        responseCode = "401",
        description = "Login required",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorBody::class))],
    )
    suspend fun upload(@Part("file") file: CompletedFileUpload?, authentication: Authentication?): PhotoCreated {
        val actor = authentication.actor().orLoginRequired()
        val upload = file ?: throw ApiException(HttpStatus.BAD_REQUEST, listOf("file is required"))
        val contentType = upload.contentType.map { it.toString() }.orElse(null)
        return photos.upload(actor, upload.bytes, contentType)
    }

    @Get("/photos/{id}")
    @Operation(operationId = "getPhoto")
    @ApiResponse(responseCode = "200", description = "Photo bytes")
    @ApiResponse(
        responseCode = "400",
        description = "Bad id",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorBody::class))],
    )
    @ApiResponse(
        responseCode = "404",
        description = "Missing photo",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorBody::class))],
    )
    suspend fun getPhoto(id: Long, authentication: Authentication?): HttpResponse<ByteArray> {
        val photo = photos.read(authentication.actor(), id)
        return HttpResponse.ok(photo.bytes).contentType(MediaType.of(photo.contentType))
    }
}
