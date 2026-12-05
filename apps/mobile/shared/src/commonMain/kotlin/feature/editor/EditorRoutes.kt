package com.bieniucieniu.cookbook.mobile.feature.editor

import kotlinx.serialization.Serializable

/** `/recipes/new` ([id] null) and `/recipes/:id/edit` on the web: a cover with Save. */
@Serializable
data class Editor(val id: Int? = null)
