package vn.hitechcloud.jetbrains.api

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

/** Exercises the client against a local HTTP server (real JDK transport, no network). */
class HiTechCloudClientTest {
    private data class Seen(val method: String, val path: String, val query: String?, val auth: String?, val body: String)

    private lateinit var server: HttpServer
    private val seen = CopyOnWriteArrayList<Seen>()
    private val handlers = mutableMapOf<String, (HttpExchange, Int) -> Pair<Int, String>>()
    private val counts = mutableMapOf<String, Int>()
    private val sleeps = mutableListOf<Long>()

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { ex ->
            val body = ex.requestBody.readBytes().toString(Charsets.UTF_8)
            seen += Seen(ex.requestMethod, ex.requestURI.path, ex.requestURI.rawQuery, ex.requestHeaders.getFirst("Authorization"), body)
            val key = "${ex.requestMethod} ${ex.requestURI.path}"
            val n = (counts[key] ?: 0) + 1
            counts[key] = n
            val (status, text) = handlers[key]?.invoke(ex, n) ?: (404 to """{"error":"not found"}""")
            val bytes = text.toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
            if (bytes.isNotEmpty()) ex.responseBody.use { it.write(bytes) } else ex.close()
        }
        server.start()
    }

    @After
    fun stop() = server.stop(0)

    private fun client(credentials: Credentials? = Credentials.PersonalToken("hbuat_test"), changed: (Credentials) -> Unit = {}) = HiTechCloudClient(
        baseUrl = "http://127.0.0.1:${server.address.port}/",
        credentials = credentials,
        sleep = { sleeps += it },
        random = { 0.0 },
        onCredentialsChanged = changed,
    )

    @Test
    fun getSendsBearerAndParsesJson() {
        handlers["GET /details"] = { _, _ -> 200 to """{"client":{"id":7,"email":"a@example.com","firstname":"An","lastname":"Nguyen"}}""" }
        val details = Models.parseDetails(client().get("/api/details"))
        assertEquals("7", details.id)
        assertEquals("An Nguyen", details.fullName)
        assertEquals("Bearer hbuat_test", seen.single().auth)
    }

    @Test
    fun retriesRateLimitHonouringRetryAfter() {
        handlers["GET /service"] = { ex, n ->
            if (n == 1) {
                ex.responseHeaders.add("Retry-After", "2")
                429 to """{"error":"slow down"}"""
            } else {
                200 to """{"services":[{"id":"1","name":"VPS"}]}"""
            }
        }
        assertEquals(1, Models.parseServices(client().get("/service")).size)
        assertEquals(listOf(2000L), sleeps)
    }

    @Test
    fun doesNotRetryPostOn503() {
        handlers["POST /tickets"] = { _, _ -> 503 to """{"error":"maintenance"}""" }
        val error = assertThrows(ApiException::class.java) { client().request("POST", "/tickets", body = mapOf("subject" to "x")) }
        assertEquals(503, error.status)
        assertEquals("maintenance", error.message)
        assertEquals(1, seen.size)
        assertEquals("""{"subject":"x"}""", seen.single().body)
    }

    @Test
    fun refreshesExpiredSessionOnce() {
        val stored = mutableListOf<Credentials>()
        handlers["GET /details"] = { ex, _ ->
            if (ex.requestHeaders.getFirst("Authorization") == "Bearer new") 200 to """{"client":{"id":"1"}}""" else 401 to """{"error":"expired"}"""
        }
        handlers["POST /token"] = { _, _ -> 200 to """{"token":"new"}""" }
        val c = client(Credentials.Session("old", "r1")) { stored += it }
        c.get("/details")
        assertEquals(Credentials.Session("new", "r1"), c.credentials)
        assertEquals(listOf<Credentials>(Credentials.Session("new", "r1")), stored)
        val tokenCall = seen.first { it.path == "/token" }
        assertNull(tokenCall.auth)
        assertEquals("refresh_token=r1", tokenCall.query)
    }

    @Test
    fun personalTokenIsNotRefreshed() {
        handlers["GET /details"] = { _, _ -> 401 to """{"error":"invalid token"}""" }
        val error = assertThrows(ApiException::class.java) { client().get("/details") }
        assertTrue(error.isUnauthorized)
        assertFalse(seen.any { it.path == "/token" })
    }

    @Test
    fun loginReportsMfaThenSucceedsWithCode() {
        handlers["POST /login"] = { ex, _ ->
            val body = ex.requestBody // already consumed; inspect via seen
            body.close()
            val last = seen.last().body
            if (last.contains("\"code\"")) 200 to """{"token":"jwt","refresh":"r"}""" else 401 to """{"error":"Two-factor authentication code required"}"""
        }
        val c = client(null)
        val first = c.login("a@example.com", "pw")
        assertTrue(first is LoginResult.MfaRequired)
        val second = c.login("a@example.com", "pw", "123456")
        assertEquals(LoginResult.Ok(Credentials.Session("jwt", "r")), second)
        assertTrue(seen.last().body.contains("\"mfa\":\"123456\""))
        assertNull(seen.last().auth)
    }

    @Test
    fun wrongPasswordIsAnError() {
        handlers["POST /login"] = { _, _ -> 401 to """{"error":"Invalid credentials"}""" }
        val error = assertThrows(ApiException::class.java) { client(null).login("a@example.com", "bad") }
        assertEquals("Invalid credentials", error.message)
        assertEquals(1, seen.size)
    }

    @Test
    fun nonJsonSuccessIsANetworkError() {
        handlers["GET /details"] = { _, _ -> 200 to "<html>proxy</html>" }
        assertThrows(NetworkException::class.java) { client().get("/details") }
    }

    @Test
    fun connectionFailureIsANetworkError() {
        val port = server.address.port
        server.stop(0)
        val c = HiTechCloudClient("http://127.0.0.1:$port", sleep = {}, maxRetries = 1)
        assertThrows(NetworkException::class.java) { c.get("/details") }
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { it.start() }
    }

    @Test
    fun detectsMfaHints() {
        assertTrue(HiTechCloudClient.looksLikeMfa(mapOf("mfa_required" to true)))
        assertTrue(HiTechCloudClient.looksLikeMfa(mapOf("error" to listOf("Enter OTP"))))
        assertFalse(HiTechCloudClient.looksLikeMfa(mapOf("mfa" to false, "error" to "Invalid password")))
    }
}
