package com.bieniucieniu.cookbook.features.recipes

import com.bieniucieniu.cookbook.features.recipes.domain.RecipePermission
import com.bieniucieniu.cookbook.features.recipes.domain.RecipeVisibility
import io.micronaut.http.HttpStatus

data class RecipeAcl(
    val ownerId: Long?,
    val visibility: RecipeVisibility,
    val grant: RecipePermission?,
)

enum class RecipeAction {
    Read,
    Update,
    Delete,
    Grant,
    ChangeVisibility,
}

/** Loads the actor's grant on [recipe] and returns the status [action] is denied with, or null when allowed. */
suspend fun RecipeRepository.denial(actorId: Long?, recipe: RecipeHead, action: RecipeAction): HttpStatus? {
    val grant = if (actorId == null) null else grantFor(recipe.id, actorId)
    return decide(actorId, RecipeAcl(recipe.ownerId, visibility(recipe.visibility), grant), action)
}

fun canRead(actorId: Long?, acl: RecipeAcl): Boolean =
    acl.visibility == RecipeVisibility.Public ||
        (actorId != null && (actorId == acl.ownerId || acl.grant != null))

fun decide(actorId: Long?, acl: RecipeAcl, action: RecipeAction): HttpStatus? {
    if (action == RecipeAction.Read) {
        return if (canRead(actorId, acl)) null else HttpStatus.NOT_FOUND
    }
    if (actorId == null) return HttpStatus.UNAUTHORIZED
    val allowed = when (action) {
        RecipeAction.Read -> canRead(actorId, acl)
        RecipeAction.Update -> acl.ownerId == null || actorId == acl.ownerId || acl.grant == RecipePermission.Write
        RecipeAction.Delete -> acl.ownerId == null || actorId == acl.ownerId
        RecipeAction.Grant -> acl.ownerId != null && actorId == acl.ownerId
        RecipeAction.ChangeVisibility -> acl.ownerId == null || actorId == acl.ownerId
    }
    if (allowed) return null
    return if (canRead(actorId, acl)) HttpStatus.FORBIDDEN else HttpStatus.NOT_FOUND
}
