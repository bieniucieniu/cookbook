package com.bieniucieniu.cookbook.mobile.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DeepLinksTest {
    @Test
    fun webPaths() {
        assertEquals(DeepLink.Recipes(null), parseDeepLink("https://cookbook.example.com/"))
        assertEquals(DeepLink.Recipes(12), parseDeepLink("https://cookbook.example.com/recipes/12"))
        assertEquals(DeepLink.Edit(null), parseDeepLink("https://cookbook.example.com/recipes/new"))
        assertEquals(DeepLink.Edit(12), parseDeepLink("https://cookbook.example.com/recipes/12/edit"))
        assertEquals(DeepLink.Cook(12, "boil"), parseDeepLink("https://cookbook.example.com/recipes/12/boil"))
    }

    @Test
    fun appScheme() {
        assertEquals(DeepLink.Recipes(null), parseDeepLink("cookbook://recipes"))
        assertEquals(DeepLink.Recipes(7), parseDeepLink("cookbook://recipes/7"))
        assertEquals(DeepLink.Edit(7), parseDeepLink("cookbook://recipes/7/edit"))
        assertEquals(DeepLink.Cook(7, "step one"), parseDeepLink("cookbook://recipes/7/step%20one"))
    }

    @Test
    fun ignoresOthers() {
        assertNull(parseDeepLink("cookbook://auth?code=abc"))
        assertNull(parseDeepLink("https://cookbook.example.com/settings"))
        assertNull(parseDeepLink("https://cookbook.example.com/recipes/abc"))
        assertNull(parseDeepLink("https://cookbook.example.com/recipes/1/2/3"))
        assertNull(parseDeepLink("mailto:someone@example.com"))
    }
}
