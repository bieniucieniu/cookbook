package com.bieniucieniu.cookbook.features.photos

import io.micronaut.http.HttpMethod
import io.micronaut.http.client.HttpClient
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import org.testcontainers.images.builder.Transferable
import java.net.URI
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class PhotoStorageTest {
    /** The GET example from the AWS SigV4 docs ("Signature calculations for the Authorization header"). */
    @Test
    fun signsTheAwsExample() {
        val emptyHash = SigV4.sha256Hex(ByteArray(0))
        val authorization = SigV4.authorization(
            method = "GET",
            path = "/test.txt",
            headers = mapOf(
                "Host" to "examplebucket.s3.amazonaws.com",
                "Range" to "bytes=0-9",
                "x-amz-content-sha256" to emptyHash,
                "x-amz-date" to "20130524T000000Z",
            ),
            payloadHash = emptyHash,
            amzDate = "20130524T000000Z",
            region = "us-east-1",
            accessKey = "AKIAIOSFODNN7EXAMPLE",
            secretKey = "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY",
        )
        assertEquals(
            "AWS4-HMAC-SHA256 Credential=AKIAIOSFODNN7EXAMPLE/20130524/us-east-1/s3/aws4_request, " +
                "SignedHeaders=host;range;x-amz-content-sha256;x-amz-date, " +
                "Signature=f0e8bdb87c964420e857bd35b5d6ed310bd44f0170aba48dd91039c6036bdb41",
            authorization,
        )
    }

    @Test
    fun encodesSegments() {
        assertEquals("a%20b%2Fc~-._", SigV4.encodeSegment("a b/c~-._"))
        assertEquals("%C5%BC", SigV4.encodeSegment("ż"))
    }

    /** [S3PhotoStorage] against SeaweedFS (the production store) with one identity, so signatures are checked. */
    @Test
    fun putGetDelete(): Unit = runBlocking {
        GenericContainer("chrislusf/seaweedfs:latest")
            .withCopyToContainer(Transferable.of(S3_IDENTITIES), "/etc/seaweedfs/s3.json")
            .withCommand("server", "-s3", "-s3.port=8333", "-s3.config=/etc/seaweedfs/s3.json", "-ip.bind=0.0.0.0")
            .withExposedPorts(8333)
            .waitingFor(Wait.forListeningPort())
            .use { seaweed ->
                seaweed.start()
                val endpoint = "http://${seaweed.host}:${seaweed.getMappedPort(8333)}"
                HttpClient.create(URI(endpoint).toURL()).use { client ->
                    val config = S3Config(endpoint, "cookbook", "cookbook", "cookbook")
                    val storage = S3PhotoStorage(client, config)
                    retry { storage.send(HttpMethod.PUT, "/cookbook") }
                    val bytes = byteArrayOf(1, 2, 3, 4)
                    retry { storage.put("photos/abc", bytes, "image/png") }
                    assertContentEquals(bytes, storage.get("photos/abc"))
                    storage.delete("photos/abc")
                    assertNull(storage.get("photos/abc"))
                    storage.delete("photos/missing")

                    val wrongSecret = S3PhotoStorage(client, config.copy(secretKey = "wrong"))
                    assertFailsWith<StorageException> { wrongSecret.get("photos/abc") }
                }
            }
    }

    /** The S3 gateway listens before its filer and volume servers are ready. */
    private suspend fun <T> retry(block: suspend () -> T): T {
        repeat(30) {
            try {
                return block()
            } catch (_: Exception) {
                kotlinx.coroutines.delay(500)
            }
        }
        return block()
    }

    private companion object {
        val S3_IDENTITIES = """
            {"identities": [{
              "name": "cookbook",
              "credentials": [{"accessKey": "cookbook", "secretKey": "cookbook"}],
              "actions": ["Admin", "Read", "Write", "List", "Tagging"]
            }]}
        """.trimIndent()
    }
}
