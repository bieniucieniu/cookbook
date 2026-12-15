package com.bieniucieniu.cookbook.features.auth

import com.bieniucieniu.cookbook.core.http.mapped
import io.micronaut.core.annotation.Introspected
import io.micronaut.data.annotation.Query
import io.micronaut.data.model.query.builder.sql.Dialect
import io.micronaut.data.r2dbc.annotation.R2dbcRepository
import io.micronaut.data.repository.GenericRepository
import jakarta.inject.Singleton

@Introspected
data class LocalUser(
    val id: Long,
    val workosUserId: String,
    val email: String,
    val firstName: String,
    val lastName: String,
)

@Introspected
data class LocalSession(
    val userId: Long,
    val expiresAt: Long,
    val workosSessionId: String?,
)

@Introspected
data class AuthAttempt(
    val state: String,
    val codeVerifier: String,
    val expiresAt: Long,
)

@Introspected
data class MobileAuthAttempt(
    val state: String,
    val codeVerifier: String,
    val clientChallenge: String,
    val expiresAt: Long,
)

@Introspected
data class MobileHandoff(
    val userId: Long,
    val workosSessionId: String?,
    val clientChallenge: String,
    val expiresAt: Long,
)

@R2dbcRepository(dialect = Dialect.POSTGRES)
interface AuthQueries : GenericRepository<LocalUser, Long> {
    @Query(
        """
        INSERT INTO users (workos_user_id, email, first_name, last_name)
        VALUES (:workosUserId, :email, :firstName, :lastName)
        ON CONFLICT (workos_user_id) DO UPDATE SET
          email = EXCLUDED.email,
          first_name = EXCLUDED.first_name,
          last_name = EXCLUDED.last_name
        RETURNING id
        """,
    )
    suspend fun upsertUser(workosUserId: String, email: String, firstName: String, lastName: String): Long

    @Query(
        """
        SELECT id, workos_user_id, email, first_name, last_name
        FROM users
        WHERE lower(email) = lower(CAST(:email AS TEXT))
        """,
    )
    suspend fun userByEmail(email: String): LocalUser?

    @Query("SELECT id, workos_user_id, email, first_name, last_name FROM users WHERE id = :id")
    suspend fun userById(id: Long): LocalUser?

    @Query(
        """
        INSERT INTO sessions (user_id, token_hash, workos_session_id, expires_at)
        VALUES (:userId, :tokenHash, :workosSessionId, :expiresAt)
        """,
    )
    suspend fun insertSession(userId: Long, tokenHash: String, workosSessionId: String?, expiresAt: Long): Long

    @Query("SELECT user_id, expires_at, workos_session_id FROM sessions WHERE token_hash = :tokenHash")
    suspend fun sessionByHash(tokenHash: String): LocalSession?

    @Query("DELETE FROM sessions WHERE token_hash = :tokenHash")
    suspend fun deleteSession(tokenHash: String): Long

    @Query(
        """
        INSERT INTO auth_attempts (state, code_verifier, expires_at)
        VALUES (:state, :codeVerifier, :expiresAt)
        """,
    )
    suspend fun insertAttempt(state: String, codeVerifier: String, expiresAt: Long): Long

    @Query("SELECT state, code_verifier, expires_at FROM auth_attempts WHERE state = :state")
    suspend fun attemptByState(state: String): AuthAttempt?

    @Query("DELETE FROM auth_attempts WHERE state = :state")
    suspend fun deleteAttempt(state: String): Long

    @Query(
        """
        INSERT INTO mobile_auth_attempts (state, code_verifier, client_challenge, expires_at)
        VALUES (:state, :codeVerifier, :clientChallenge, :expiresAt)
        """,
    )
    suspend fun insertMobileAttempt(state: String, codeVerifier: String, clientChallenge: String, expiresAt: Long): Long

    @Query(
        """
        SELECT state, code_verifier, client_challenge, expires_at
        FROM mobile_auth_attempts
        WHERE state = :state
        """,
    )
    suspend fun mobileAttemptByState(state: String): MobileAuthAttempt?

    @Query("DELETE FROM mobile_auth_attempts WHERE state = :state")
    suspend fun deleteMobileAttempt(state: String): Long

    @Query(
        """
        INSERT INTO mobile_auth_handoffs (code_hash, user_id, workos_session_id, client_challenge, expires_at)
        VALUES (:codeHash, :userId, :workosSessionId, :clientChallenge, :expiresAt)
        """,
    )
    suspend fun insertMobileHandoff(
        codeHash: String,
        userId: Long,
        workosSessionId: String?,
        clientChallenge: String,
        expiresAt: Long,
    ): Long

    @Query(
        """
        SELECT user_id, workos_session_id, client_challenge, expires_at
        FROM mobile_auth_handoffs
        WHERE code_hash = :codeHash
        """,
    )
    suspend fun mobileHandoffByHash(codeHash: String): MobileHandoff?

    @Query("DELETE FROM mobile_auth_handoffs WHERE code_hash = :codeHash")
    suspend fun deleteMobileHandoff(codeHash: String): Long
}

@Singleton
class AuthRepository(private val queries: AuthQueries, private val sessions: SessionCache) {
    suspend fun upsertUser(workosUserId: String, email: String, firstName: String, lastName: String): LocalUser {
        val id = mapped { queries.upsertUser(workosUserId, email, firstName, lastName) }
        return LocalUser(id, workosUserId, email, firstName, lastName)
    }

    suspend fun userByEmail(email: String): LocalUser? = queries.userByEmail(email)

    suspend fun userById(id: Long): LocalUser? = queries.userById(id)

    suspend fun insertSession(userId: Long, tokenHash: String, workosSessionId: String?, expiresAt: Long) {
        mapped { queries.insertSession(userId, tokenHash, workosSessionId, expiresAt) }
    }

    /** Served from [SessionCache] when fresh; misses are not cached, so a new session is seen at once. */
    suspend fun session(tokenHash: String): LocalSession? =
        sessions.get(tokenHash) ?: queries.sessionByHash(tokenHash)?.also { sessions.put(tokenHash, it) }

    suspend fun deleteSession(tokenHash: String) {
        sessions.invalidate(tokenHash)
        queries.deleteSession(tokenHash)
    }

    suspend fun insertAttempt(state: String, codeVerifier: String, expiresAt: Long) {
        mapped { queries.insertAttempt(state, codeVerifier, expiresAt) }
    }

    suspend fun attempt(state: String): AuthAttempt? = queries.attemptByState(state)

    suspend fun deleteAttempt(state: String) {
        queries.deleteAttempt(state)
    }

    suspend fun insertMobileAttempt(state: String, codeVerifier: String, clientChallenge: String, expiresAt: Long) {
        mapped { queries.insertMobileAttempt(state, codeVerifier, clientChallenge, expiresAt) }
    }

    suspend fun mobileAttempt(state: String): MobileAuthAttempt? = queries.mobileAttemptByState(state)

    suspend fun deleteMobileAttempt(state: String) {
        queries.deleteMobileAttempt(state)
    }

    suspend fun insertMobileHandoff(
        codeHash: String,
        userId: Long,
        workosSessionId: String?,
        clientChallenge: String,
        expiresAt: Long,
    ) {
        mapped { queries.insertMobileHandoff(codeHash, userId, workosSessionId, clientChallenge, expiresAt) }
    }

    suspend fun mobileHandoff(codeHash: String): MobileHandoff? = queries.mobileHandoffByHash(codeHash)

    suspend fun deleteMobileHandoff(codeHash: String) {
        queries.deleteMobileHandoff(codeHash)
    }
}
