package com.bieniucieniu.cookbook.core.database

import com.bieniucieniu.cookbook.support.TestDatabase
import io.micronaut.context.ApplicationContext
import org.junit.jupiter.api.Test
import java.sql.DriverManager
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Flyway owns the schema: it builds an empty database and refuses one it did not create. */
class MigrationTest {
    private fun connect(properties: Map<String, String>) =
        DriverManager.getConnection(
            properties.getValue("flyway.datasources.default.url"),
            TestDatabase.username,
            TestDatabase.password
        )


    @Test
    fun emptyDatabaseRunsEveryMigration() {
        val properties = TestDatabase.freshDatabase("migrate_empty")
        ApplicationContext.run(properties).use { }
        connect(properties).use { connection ->
            connection.createStatement()
                .executeQuery("SELECT version FROM flyway_schema_history ORDER BY installed_rank").use { rows ->
                val versions = generateSequence { if (rows.next()) rows.getString(1) else null }.toList()
                assertEquals(listOf("1", "2"), versions)
            }
        }
    }

    @Test
    fun unknownSchemaIsRejected() {
        val properties = TestDatabase.freshDatabase("migrate_foreign")
        connect(properties).use { it.createStatement().execute("CREATE TABLE users (id BIGSERIAL PRIMARY KEY)") }
        assertFailsWith<Exception> { ApplicationContext.run(properties).use { } }
    }
}
