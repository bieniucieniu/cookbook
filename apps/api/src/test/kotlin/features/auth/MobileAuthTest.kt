package com.bieniucieniu.cookbook.features.auth

import com.bieniucieniu.cookbook.features.auth.pkceS256
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MobileAuthTest {
    private val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
    private val challenge = pkceS256(verifier)

    private fun handoff(expiresAt: Long = 1_000) = MobileHandoff(
        userId = 7,
        workosSessionId = "session_1",
        clientChallenge = challenge,
        expiresAt = expiresAt,
    )

    @Test
    fun rfc7636ExampleChallengeIsValid() {
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", challenge)
        assertTrue(isPkceChallenge(challenge))
    }

    @Test
    fun malformedChallengesAreRejected() {
        assertFalse(isPkceChallenge(""))
        assertFalse(isPkceChallenge("plain-verifier"))
        assertFalse(isPkceChallenge("$challenge="))
        assertFalse(isPkceChallenge(challenge.replace('-', '+')))
    }

    @Test
    fun matchingVerifierRedeemsBeforeExpiry() {
        assertNull(handoffProblem(handoff(), verifier, now = 999))
    }

    @Test
    fun wrongVerifierIsRejected() {
        assertEquals("code verifier does not match", handoffProblem(handoff(), verifier.reversed(), now = 0))
    }

    @Test
    fun expiredCodeIsRejected() {
        assertEquals("code expired", handoffProblem(handoff(expiresAt = 1_000), verifier, now = 1_000))
    }

    @Test
    fun unknownOrUsedCodeIsRejected() {
        assertEquals("unknown or used code", handoffProblem(null, verifier, now = 0))
    }
}
