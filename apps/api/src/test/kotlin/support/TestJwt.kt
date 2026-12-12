package com.bieniucieniu.cookbook.support

import com.bieniucieniu.cookbook.features.auth.base64Url
import com.bieniucieniu.cookbook.features.mcp.buildJsonArray
import com.bieniucieniu.cookbook.features.mcp.buildJsonObject
import io.micronaut.json.JsonMapper
import io.micronaut.json.tree.JsonNode
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.Signature
import java.security.interfaces.RSAPublicKey

/** RS256 keys, JWKS documents, and signed JWTs for the MCP auth tests. */
object TestJwt {
    val json: JsonMapper = JsonMapper.createDefault()

    fun keyPair(): KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

    /** JWK integers: unsigned big-endian, no leading zero byte. */
    private fun unsigned(value: BigInteger): ByteArray {
        val bytes = value.toByteArray()
        return if (bytes.size > 1 && bytes[0] == 0.toByte()) bytes.copyOfRange(1, bytes.size) else bytes
    }

    fun jwks(pair: KeyPair, kid: String): JsonNode {
        val key = pair.public as RSAPublicKey
        return buildJsonObject {
            put("keys", buildJsonArray {
                add(buildJsonObject {
                    put("kty", "RSA")
                    put("use", "sig")
                    put("alg", "RS256")
                    put("kid", kid)
                    put("n", base64Url(unsigned(key.modulus)))
                    put("e", base64Url(unsigned(key.publicExponent)))
                })
            })
        }
    }

    fun text(node: JsonNode): String = String(json.writeValueAsBytes(node))

    fun sign(key: PrivateKey, claims: JsonNode, kid: String = "k1", alg: String = "RS256"): String {
        val header = base64Url(text(buildJsonObject { put("alg", alg); put("kid", kid); put("typ", "JWT") }).encodeToByteArray())
        val payload = base64Url(text(claims).encodeToByteArray())
        val signature = Signature.getInstance("SHA256withRSA").run {
            initSign(key)
            update("$header.$payload".encodeToByteArray())
            sign()
        }
        return "$header.$payload.${base64Url(signature)}"
    }
}
