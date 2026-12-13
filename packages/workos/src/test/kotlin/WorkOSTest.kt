package com.bieniucieniu.cookbook.workos

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.micronaut.context.ApplicationContext
import io.micronaut.http.client.HttpClient
import io.micronaut.json.JsonMapper
import java.net.InetSocketAddress
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorkOSTest {
    private val context = ApplicationContext.run()
    private val json = context.getBean(JsonMapper::class.java)
    private var server: HttpServer? = null

    /** What the fake WorkOS saw. */
    private class Seen(var method: String = "", var path: String = "", var query: String? = null, var body: String = "", var authorization: String? = null)

    private class Reply(val status: Int, val body: String, val headers: Map<String, String> = emptyMap())

    @AfterTest
    fun close() {
        server?.stop(0)
        context.close()
    }

    @Test
    fun pkceChallengeMatchesRfc7636() {
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            pkceS256("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
        )
    }

    @Test
    fun authorizationUrlCarriesAuthKitAndPkce() {
        val workos = offline()
        val issued = workos.userManagement.getAuthorizationUrlWithPKCE(
            AuthorizationUrlOptions(redirectUri = "http://localhost:3000/api/auth/callback", state = "state-1"),
        )
        assertTrue(issued.url.startsWith("https://api.workos.com/user_management/authorize?"))
        assertTrue(issued.url.contains("client_id=client_test"))
        assertTrue(issued.url.contains("redirect_uri=http%3A%2F%2Flocalhost%3A3000%2Fapi%2Fauth%2Fcallback"))
        assertTrue(issued.url.contains("provider=authkit"))
        assertTrue(issued.url.contains("state=state-1"))
        assertTrue(issued.url.contains("code_challenge=${issued.codeChallenge}"))
        assertTrue(issued.url.contains("code_challenge_method=S256"))
        assertEquals("state-1", issued.state)
        assertEquals(issued.codeChallenge, pkceS256(issued.codeVerifier))
    }

    @Test
    fun logoutUrlNamesTheSession() {
        val url = offline().userManagement.getLogoutUrl(LogoutUrlOptions("session_1", "http://localhost:3000/"))
        assertEquals(
            "https://api.workos.com/user_management/sessions/logout?session_id=session_1&return_to=http%3A%2F%2Flocalhost%3A3000%2F",
            url,
        )
    }

    @Test
    fun ssoAuthorizationUrlNamesTheOrganization() {
        val url = offline().sso.getAuthorizationUrl(
            SsoAuthorizationUrlOptions(redirectUri = "http://localhost:3000/callback", organization = "org_1", state = "sso-state"),
        )
        assertTrue(url.startsWith("https://api.workos.com/sso/authorize?"))
        assertTrue(url.contains("organization=org_1"))
        assertTrue(url.contains("state=sso-state"))
    }

    @Test
    fun organizationMembershipCreatePostsThePair() = runTest {
        val seen = Seen()
        val workos = client(seen) {
            Reply(200, """{"id":"om_1","user_id":"user_1","organization_id":"org_1","status":"active","role":{"slug":"member"}}""")
        }
        val membership = workos.organizationMembership.create("user_1", "org_1", "member")
        assertEquals("POST", seen.method)
        assertEquals("/user_management/organization_memberships", seen.path)
        assertTrue(seen.body.contains("\"user_id\":\"user_1\""))
        assertTrue(seen.body.contains("\"role_slug\":\"member\""))
        assertEquals("om_1", membership.id)
        assertEquals("member", membership.role?.slug)
    }

    @Test
    fun listDecodesAPageAndSendsTheQuery() = runTest {
        val seen = Seen()
        val workos = client(seen) {
            Reply(200, """{"data":[{"id":"org_1","name":"Acme","domains":[]}],"list_metadata":{"before":null,"after":"org_2"},"object":"list"}""")
        }
        val page = workos.organizations.list(limit = 5, order = PaginationOrder.Desc, domains = listOf("a.com", "b.com"))
        assertEquals("/organizations", seen.path)
        assertTrue(seen.query!!.contains("limit=5"))
        assertTrue(seen.query!!.contains("order=desc"))
        assertTrue(seen.query!!.contains("domains=a.com%2Cb.com") || seen.query!!.contains("domains=a.com,b.com"))
        assertEquals(listOf(Organization("org_1", "Acme")), page.data)
        assertEquals("org_2", page.listMetadata.after)
        assertNull(page.listMetadata.before)
    }

    @Test
    fun eventsKeepTheirFreeFormData() = runTest {
        val workos = client(Seen()) {
            Reply(200, """{"data":[{"id":"event_1","event":"user.created","created_at":"2026-01-01T00:00:00Z","data":{"id":"user_1","email":"a@b.c"}}],"list_metadata":{}}""")
        }
        val event = workos.events.list(listOf("user.created")).data.single()
        assertEquals("user.created", event.event)
        assertEquals("a@b.c", event.data?.get("email")?.stringValue)
    }

    @Test
    fun hmacSha256MatchesRfc4231() {
        val key = ByteArray(20) { 0x0b }
        assertEquals(
            "b0344c61d8db38535ca8afceaf0bf12b881dc200c9833da726e9376c2e32cff7",
            hmacSha256(key, "Hi There".encodeToByteArray()).toHexString(),
        )
    }

    @Test
    fun webhookAcceptsAMatchingSignature() {
        val payload = """{"id":"event_1","event":"user.created"}"""
        val secret = "whsec"
        val timestamp = 1_700_000_000L
        val signature = hmacSha256Hex(secret, "$timestamp.$payload")
        val event = Webhook(json).constructEvent(
            payload = payload,
            signatureHeader = "t=$timestamp, v1=$signature",
            secret = secret,
            nowSeconds = timestamp,
        )
        assertEquals("event_1", event.get("id")?.stringValue)
    }

    @Test
    fun webhookRejectsABadSignature() {
        assertFailsWith<SignatureVerificationException> {
            Webhook(json).constructEvent("{}", "t=1, v1=00", "secret", nowSeconds = 1)
        }
    }

    @Test
    fun authenticateWithCodePostsGrant() = runTest {
        val seen = Seen()
        val workos = client(seen) {
            // email_verified and the rest of the user are left out: defaults fill them, unknown fields are skipped.
            Reply(
                200,
                """{"user":{"id":"user_1","email":"a@b.c","first_name":"Ada","last_name":"Lovelace","object":"user","metadata":{}},"access_token":"header.${payload()}.sig","refresh_token":"refresh","authentication_method":"GoogleOAuth"}""",
            )
        }
        val result = workos.userManagement.authenticateWithCode(code = "code-1", codeVerifier = "verifier-1")
        assertEquals("/user_management/authenticate", seen.path)
        assertTrue(seen.body.contains("\"grant_type\":\"authorization_code\""))
        assertTrue(seen.body.contains("\"code\":\"code-1\""))
        assertTrue(seen.body.contains("\"code_verifier\":\"verifier-1\""))
        assertTrue(seen.body.contains("\"client_id\":\"client_test\""))
        assertTrue(!seen.body.contains("ip_address"), "null fields are left out")
        assertEquals("Bearer sk_test", seen.authorization)
        assertEquals("a@b.c", result.user.email)
        assertEquals("Ada", result.user.firstName)
        assertEquals(false, result.user.emailVerified)
        assertEquals("GoogleOAuth", result.authenticationMethod)
        assertEquals("session_1", sessionIdFromAccessToken(result.accessToken))
    }

    @Test
    fun revokeSessionAcceptsAnEmptyBody() = runTest {
        val seen = Seen()
        client(seen) { Reply(200, "") }.userManagement.revokeSession("session_1")
        assertEquals("/user_management/sessions/revoke", seen.path)
        assertTrue(seen.body.contains("\"session_id\":\"session_1\""))
    }

    @Test
    fun unauthorizedBecomesTypedException() = runTest {
        val workos = client(Seen()) {
            Reply(401, """{"message":"bad key","code":"invalid_api_key"}""", mapOf("X-Request-ID" to "req_1"))
        }
        val error = assertFailsWith<UnauthorizedException> { workos.userManagement.get("user_1") }
        assertEquals("bad key", error.message)
        assertEquals("invalid_api_key", error.code)
        assertEquals("req_1", error.requestId)
    }

    @Test
    fun rateLimitCarriesRetryAfter() = runTest {
        val workos = client(Seen()) { Reply(429, """{"message":"slow down"}""", mapOf("Retry-After" to "30")) }
        val error = assertFailsWith<RateLimitException> { workos.organizations.get("org_1") }
        assertEquals(30L, error.retryAfterSeconds)
    }

    @Test
    fun oauthErrorUsesItsDescription() = runTest {
        val workos = client(Seen()) {
            Reply(400, """{"error":"invalid_grant","error_description":"The code has expired."}""")
        }
        val error = assertFailsWith<BadRequestException> { workos.userManagement.authenticateWithCode("old") }
        assertEquals("The code has expired.", error.message)
        assertEquals("invalid_grant", error.code)
    }

    @Test
    fun unreachableServerIsATransportError() = runTest {
        val workos = WorkOS("sk_test", "client_test", http(), json, apiBaseUrl = "http://127.0.0.1:1")
        assertFailsWith<TransportException> { workos.userManagement.get("user_1") }
    }

    @Test
    fun apiKeyIsRequiredForServerCalls() = runTest {
        val workos = WorkOS(clientId = "client_test", httpClient = http(), json = json)
        assertFailsWith<ApiKeyRequiredException> { workos.userManagement.get("user_1") }
    }

    private fun http(): HttpClient = context.getBean(HttpClient::class.java)

    private fun offline(): WorkOS = WorkOS("sk_test", "client_test", http(), json, secureBytes = { size -> ByteArray(size) { 7 } })

    private fun client(seen: Seen, reply: () -> Reply): WorkOS {
        val stub = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        stub.createContext("/") { exchange: HttpExchange ->
            seen.method = exchange.requestMethod
            seen.path = exchange.requestURI.rawPath
            seen.query = exchange.requestURI.rawQuery
            seen.body = exchange.requestBody.readBytes().decodeToString()
            seen.authorization = exchange.requestHeaders.getFirst("Authorization")
            val answer = reply()
            val bytes = answer.body.encodeToByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            answer.headers.forEach { (name, value) -> exchange.responseHeaders.add(name, value) }
            exchange.sendResponseHeaders(answer.status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
            if (bytes.isNotEmpty()) exchange.responseBody.use { it.write(bytes) }
            exchange.close()
        }
        stub.start()
        server = stub
        return WorkOS(
            apiKey = "sk_test",
            clientId = "client_test",
            httpClient = http(),
            json = json,
            apiBaseUrl = "http://127.0.0.1:${stub.address.port}",
            secureBytes = { size -> ByteArray(size) { 7 } },
        )
    }

    private fun payload(): String = base64Url("""{"sid":"session_1"}""".encodeToByteArray())
}
