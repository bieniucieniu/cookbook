package com.bieniucieniu.cookbook.mobile.feature.editor

import kotlinx.serialization.Serializable

/** `/recipes/new` ([id] null) and `/recipes/:id/edit` on the web, with Save. */
@Serializable
data class Editor(val id: Long? = null)

/** "Can be made with" for one ingredient of the editor's draft. Pushed over [Editor]; shares its view model. */
@Serializable
data class EditorMaker(val editorId: Long? = null, val ingredientId: Long)

/** "Goes well with" for the editor's draft. Pushed over [Editor]; shares its view model. */
@Serializable
data class EditorLinks(val editorId: Long? = null)
