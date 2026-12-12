package com.bieniucieniu.cookbook.support

import org.testcontainers.postgresql.PostgreSQLContainer

/** One Postgres container for the whole test run (Docker required). Flyway migrates it on context start. */
object TestDatabase {
    private val container: PostgreSQLContainer by lazy {
        PostgreSQLContainer("postgres:17-alpine").apply { start() }
    }

    /** `postgresql://host:port/db` in the same shape as DATABASE_URL. */
    val url: String get() = "postgresql://${container.host}:${container.firstMappedPort}/${container.databaseName}"

    fun properties(): Map<String, String> = mapOf(
        "r2dbc.datasources.default.url" to "r2dbc:pool:$url",
        "r2dbc.datasources.default.username" to container.username,
        "r2dbc.datasources.default.password" to container.password,
        "flyway.datasources.default.url" to "jdbc:$url",
        "flyway.datasources.default.user" to container.username,
        "flyway.datasources.default.password" to container.password,
    )

    /** A fresh empty database on the same server, for tests that need their own schema. */
    fun freshDatabase(name: String): Map<String, String> {
        container.createConnection("").use { it.createStatement().execute("CREATE DATABASE $name") }
        val url = "postgresql://${container.host}:${container.firstMappedPort}/$name"
        return mapOf(
            "r2dbc.datasources.default.url" to "r2dbc:pool:$url",
            "r2dbc.datasources.default.username" to container.username,
            "r2dbc.datasources.default.password" to container.password,
            "flyway.datasources.default.url" to "jdbc:$url",
            "flyway.datasources.default.user" to container.username,
            "flyway.datasources.default.password" to container.password,
        )
    }

    val username: String get() = container.username
    val password: String get() = container.password
}
