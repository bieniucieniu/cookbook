package com.bieniucieniu.cookbook.api

import com.bieniucieniu.cookbook.api.client.apis.AllergensApi
import com.bieniucieniu.cookbook.api.client.apis.AuthApi
import com.bieniucieniu.cookbook.api.client.apis.IngredientsApi
import com.bieniucieniu.cookbook.api.client.apis.MetaApi
import com.bieniucieniu.cookbook.api.client.apis.PhotosApi
import com.bieniucieniu.cookbook.api.client.apis.RecipesApi
import com.bieniucieniu.cookbook.api.client.apis.ToolsApi
import io.ktor.client.HttpClient

/**
 * Entry point to the generated cookbook API client (`build/generated/openapi`, from
 * `openapi/cookbook-v1.json`). [baseUrl] is the API origin without the version prefix;
 * generated paths already start with `/api/v1`. [httpClient] is caller-owned: this class
 * does not close it. Build it with [defaultHttpClient] or install [installCookbookDefaults].
 */
class CookbookApi(baseUrl: String, httpClient: HttpClient) {
    private val origin = baseUrl.trimEnd('/')

    val meta: MetaApi = MetaApi(origin, httpClient)
    val auth: AuthApi = AuthApi(origin, httpClient)
    val recipes: RecipesApi = RecipesApi(origin, httpClient)
    val ingredients: IngredientsApi = IngredientsApi(origin, httpClient)
    val tools: ToolsApi = ToolsApi(origin, httpClient)
    val allergens: AllergensApi = AllergensApi(origin, httpClient)
    val photos: PhotosApi = PhotosApi(origin, httpClient)
}
