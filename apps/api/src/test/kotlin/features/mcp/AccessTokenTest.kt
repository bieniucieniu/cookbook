package com.bieniucieniu.cookbook.features.mcp

import com.bieniucieniu.cookbook.support.TestJwt
import io.micronaut.json.tree.JsonNode
import kotlinx.coroutines.test.runTest
import java.security.KeyPair
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AccessTokenTest {
    private val issuer = "https://auth.example.test"
    private val resource = "https://cookbook.example.test/api/v1/mcp"
    private val now = 1_800_000_000L

    private fun claims(
        aud: String = resource,
        iss: String = issuer,
        exp: Long = now + 300,
        sub: String = "user_01",
    ) = buildJsonObject {
        put("iss", iss)
        put("aud", aud)
        put("exp", exp)
        put("iat", now)
        put("sub", sub)
    }

    private fun verifier(set: JsonNode, fetches: MutableList<Long> = mutableListOf()) =
        AccessTokenVerifier(TestJwt.json, issuer, resource, { fetches += now; set }, { now })

    private fun sign(pair: KeyPair, claims: JsonNode, kid: String = "k1", alg: String = "RS256") =
        TestJwt.sign(pair.private, claims, kid, alg)

    @Test
    fun jwkKeyVerifiesTheJdkSignature() {
        val pair = TestJwt.keyPair()
        val jwk = TestJwt.jwks(pair, "k1").get("keys")!!.get(0)!!
        val key = assertNotNull(rsaKeyFromJwk(jwk))
        val signed = "a.b".encodeToByteArray()
        val signature = java.security.Signature.getInstance("SHA256withRSA").run {
            initSign(pair.private)
            update(signed)
            sign()
        }
        assertEquals(true, verifyRs256(key, signed, signature))
    }

    @Test
    fun acceptsAValidToken() = runTest {
        val pair = TestJwt.keyPair()
        val token = sign(pair, claims())
        assertEquals(TokenClaims("user_01", now + 300), verifier(TestJwt.jwks(pair, "k1")).verify(token))
    }

    @Test
    fun acceptsAnAudienceArray() = runTest {
        val pair = TestJwt.keyPair()
        val payload = buildJsonObject {
            put("iss", issuer)
            put("aud", buildJsonArray { add("other"); add(resource) })
            put("exp", now + 300)
            put("sub", "user_01")
        }
        assertEquals("user_01", verifier(TestJwt.jwks(pair, "k1")).verify(sign(pair, payload))?.subject)
    }

    @Test
    fun rejectsWrongAudienceIssuerOrExpiry() = runTest {
        val pair = TestJwt.keyPair()
        val check = verifier(TestJwt.jwks(pair, "k1"))
        assertNull(check.verify(sign(pair, claims(aud = "https://cookbook.example.test/api/mcp"))))
        assertNull(check.verify(sign(pair, claims(iss = "https://evil.example.test"))))
        assertNull(check.verify(sign(pair, claims(exp = now - 120))))
        assertNull(check.verify(sign(pair, claims(sub = ""))))
    }

    @Test
    fun rejectsAForeignSignatureAndOtherAlgorithms() = runTest {
        val trusted = TestJwt.keyPair()
        val stranger = TestJwt.keyPair()
        val check = verifier(TestJwt.jwks(trusted, "k1"))
        assertNull(check.verify(sign(stranger, claims())))
        assertNull(check.verify(sign(trusted, claims(), alg = "none")))
        assertNull(check.verify("not.a.jwt"))
        assertNull(check.verify("garbage"))
    }

    @Test
    fun unknownKidRefetchesAtMostOncePerMinute() = runTest {
        val pair = TestJwt.keyPair()
        val fetches = mutableListOf<Long>()
        val check = verifier(TestJwt.jwks(pair, "k1"), fetches)
        assertNull(check.verify(sign(pair, claims(), kid = "rotated")))
        assertNull(check.verify(sign(pair, claims(), kid = "rotated")))
        assertEquals(1, fetches.size)
    }
}
