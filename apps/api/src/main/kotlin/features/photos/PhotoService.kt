package com.bieniucieniu.cookbook.features.photos

import com.bieniucieniu.cookbook.app.ApiVersion
import com.bieniucieniu.cookbook.core.http.ApiException
import com.bieniucieniu.cookbook.features.auth.Actor
import com.bieniucieniu.cookbook.features.auth.nowSeconds
import com.bieniucieniu.cookbook.features.auth.randomBytes
import com.bieniucieniu.cookbook.features.recipes.RecipeAction
import com.bieniucieniu.cookbook.features.recipes.RecipeRepository
import com.bieniucieniu.cookbook.features.recipes.denial
import com.bieniucieniu.cookbook.features.recipes.domain.PhotoCreated
import com.bieniucieniu.cookbook.features.recipes.photoObjectKey
import io.micronaut.http.HttpStatus
import io.micronaut.context.annotation.Context
import io.micronaut.context.annotation.Parallel

class PhotoBytes(val bytes: ByteArray, val contentType: String)

@Context
@Parallel
class PhotoService(
    private val recipes: RecipeRepository,
    private val storage: PhotoStorage,
    private val photos: PhotoConfig,
) {
    suspend fun upload(actor: Actor, bytes: ByteArray, contentType: String?): PhotoCreated {
        val rejection = photoRejection(bytes.size, contentType, photos.maxBytes)
        if (rejection != null) throw ApiException(HttpStatus.BAD_REQUEST, listOf(rejection))
        val type = imageContentType(contentType)!!
        val storageKey = randomBytes(16).toHexString()
        val id = recipes.insertPhoto(actor.userId, storageKey, type, nowSeconds())
        try {
            storage.put(photoObjectKey(storageKey), bytes, type)
        } catch (_: StorageException) {
            recipes.deletePhoto(id)
            throw ApiException(HttpStatus.BAD_GATEWAY, listOf("photo storage failed"))
        }
        return PhotoCreated(id, "${ApiVersion.V1}/photos/$id")
    }

    suspend fun read(actor: Actor?, id: Long): PhotoBytes {
        val photo = recipes.photo(id) ?: throw notFound()
        if (photo.recipeId == null) {
            if (actor?.userId != photo.ownerId) throw notFound()
        } else {
            val recipe = recipes.recipe(photo.recipeId) ?: throw notFound()
            if (recipes.denial(actor?.userId, recipe, RecipeAction.Read) != null) throw notFound()
        }
        val stored = try {
            storage.get(photoObjectKey(photo.storageKey))
        } catch (_: StorageException) {
            throw ApiException(HttpStatus.BAD_GATEWAY, listOf("photo storage failed"))
        } ?: throw notFound()
        return PhotoBytes(stored, photo.contentType)
    }

    private fun notFound() = ApiException(HttpStatus.NOT_FOUND, listOf("photo not found"))
}
