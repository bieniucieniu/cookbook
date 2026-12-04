package com.bieniucieniu.cookbook.mobile.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ApiOriginTest {
    @Test
    fun normalizesOrigins() {
        assertEquals("https://cookbook.kurwidolek.com", normalizeOrigin(" https://cookbook.kurwidolek.com/ "))
        assertEquals("http://10.0.2.2:8080", normalizeOrigin("http://10.0.2.2:8080"))
        assertEquals("http://my-mac.local:8080", normalizeOrigin("http://my-mac.local:8080/"))
        assertEquals("https://example.com", normalizeOrigin("https://example.com:443"))
    }

    @Test
    fun rejectsNonOrigins() {
        assertNull(normalizeOrigin("not-a-url"))
        assertNull(normalizeOrigin("cookbook.kurwidolek.com"))
        assertNull(normalizeOrigin("ftp://example.com"))
        assertNull(normalizeOrigin("https://example.com/api"))
        assertNull(normalizeOrigin(""))
    }
}
