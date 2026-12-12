package com.bieniucieniu.cookbook.features.photos

import aws.sdk.kotlin.services.s3.createBucket
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import kotlin.test.assertContentEquals
import kotlin.test.assertNull

/** [S3PhotoStorage] against SeaweedFS (the production store) with the production client settings. */
class PhotoStorageTest {
    @Test
    fun putGetDelete() = runBlocking {
        GenericContainer("chrislusf/seaweedfs:latest")
            .withCommand("server", "-s3", "-s3.port=8333", "-ip.bind=0.0.0.0")
            .withExposedPorts(8333)
            .waitingFor(Wait.forListeningPort())
            .use { seaweed ->
                seaweed.start()
                val endpoint = "http://${seaweed.host}:${seaweed.getMappedPort(8333)}"
                // No identities configured: SeaweedFS accepts any signed request.
                val config = S3Config(endpoint, "cookbook", "cookbook", "cookbook")
                S3ClientFactory().s3Client(config).use { client ->
                    retry { client.createBucket { bucket = "cookbook" } }
                    val storage = S3PhotoStorage(client, config)
                    val bytes = byteArrayOf(1, 2, 3, 4)
                    retry { storage.put("photos/abc", bytes, "image/png") }
                    assertContentEquals(bytes, storage.get("photos/abc"))
                    storage.delete("photos/abc")
                    assertNull(storage.get("photos/abc"))
                    storage.delete("photos/missing")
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
}
