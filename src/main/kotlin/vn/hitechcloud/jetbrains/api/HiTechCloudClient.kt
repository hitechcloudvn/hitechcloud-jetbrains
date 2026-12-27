package vn.hitechcloud.jetbrains.api

import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpTimeoutException
import java.time.Duration

/** Credentials sent as `Authorization: Bearer`. */
sealed class Credentials {
    abstract val token: String

    /** Personal access token (`hbuat_...`) created at my.hitechcloud.vn → API & MCP. */
    data class PersonalToken(override val token: String) : Credentials() {
        override fun toString() = "PersonalToken(***)"
    }

    /** Short-lived session from `POST /login`, refreshed with `POST /token`. */
    data class Session(override val token: String, val refresh: String? = null) : Credentials() {
        override fun toString() = "Session(***)"
    }
}

sealed class LoginResult {
    data class Ok(val credentials: Credentials.Session) : LoginResult()

    data class MfaRequired(val message: String?) : LoginResult()
}

/** Minimal HTTP transport so tests can substitute a fake. */
fun interface Transport {
    /** Returns status, lower-case header map and body text. */
    fun send(method: String, url: String, headers: Map<String, String>, body: String?, timeout: Duration): RawResponse
}

data class RawResponse(val status: Int, val headers: Map<String, String>, val body: String)

class JdkTransport(private val http: HttpClient = defaultClient()) : Transport {
    override fun send(method: String, url: String, headers: Map<String, String>, body: String?, timeout: Duration): RawResponse {
        val builder = HttpRequest.newBuilder(URI.create(url)).timeout(timeout)
        headers.forEach { (k, v) -> builder.header(k, v) }
        builder.method(method, if (body == null) HttpRequest.BodyPublishers.noBody() else HttpRequest.BodyPublishers.ofString(body))
        val response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString())
        val map = response.headers().map().mapKeys { it.key.lowercase() }.mapValues { it.value.firstOrNull().orEmpty() }
        return RawResponse(response.statusCode(), map, response.body() ?: "")
    }

    companion object {
        fun defaultClient(): HttpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build()
    }
}

/**
 * Client for the HiTechCloud User API. It has no IDE dependency so it is unit tested directly and
 * must be called from a background thread.
 */
class HiTechCloudClient(
    baseUrl: String,
    @Volatile var credentials: Credentials? = null,
    private val transport: Transport = JdkTransport(),
    private val userAgent: String = "hitechcloud-jetbrains",
    private val maxRetries: Int = 3,
    private val baseDelayMs: Long = 500,
    private val maxDelayMs: Long = 30_000,
    private val timeout: Duration = Duration.ofSeconds(30),
    private val sleep: (Long) -> Unit = { Thread.sleep(it) },
    private val random: () -> Double = { Math.random() },
    /** Called after a successful session refresh so the caller can persist the new tokens. */
    private val onCredentialsChanged: (Credentials) -> Unit = {},
) {
    val baseUrl: String = BaseUrl.stripTrailingSlash(baseUrl)
    private val refreshLock = Any()

    val hasCredentials: Boolean get() = credentials != null

    fun get(path: String, query: Map<String, Any?> = emptyMap()): Any? = request("GET", path, query = query)

    /** Sends a request, retrying 429/5xx per the retry policy and refreshing an expired session once. */
    fun request(
        method: String,
        path: String,
        query: Map<String, Any?> = emptyMap(),
        body: Any? = null,
        anonymous: Boolean = false,
        retry: Boolean = true,
    ): Any? {
        val verb = method.uppercase()
        require(verb in HTTP_METHODS) { "Unsupported method $method" }
        val url = BaseUrl.build(baseUrl, path, query)
        val retries = if (retry) maxRetries else 0
        var refreshed = false
        var attempt = 0
        while (true) {
            val usedCredentials = credentials
            val response = try {
                send(verb, url, body, if (anonymous) null else usedCredentials)
            } catch (e: IOException) {
                if (verb in Retry.IDEMPOTENT_METHODS && attempt < retries) {
                    sleep(delay(attempt++, null))
                    continue
                }
                val reason = if (e is HttpTimeoutException) "timed out" else (e.message ?: e.javaClass.simpleName)
                throw NetworkException("Request to $verb $path failed: $reason", e)
            }

            if (response.status == 401 && !refreshed && !anonymous && tryRefresh(usedCredentials)) {
                refreshed = true
                continue
            }
            if (Retry.isRetryableStatus(response.status, verb) && attempt < retries) {
                sleep(delay(attempt++, Retry.parseRetryAfter(response.headers["retry-after"])))
                continue
            }
            val parsed = readBody(response)
            if (response.status !in 200..299) {
                throw ApiException(
                    response.status,
                    ErrorMessages.extract(parsed, "HTTP ${response.status}"),
                    parsed,
                    Retry.parseRetryAfter(response.headers["retry-after"]),
                )
            }
            return parsed
        }
    }

    /**
     * `POST /login`. When the server asks for a second factor returns [LoginResult.MfaRequired];
     * call again with [code] (sent as both `code` and `mfa`).
     */
    fun login(username: String, password: String, code: String? = null): LoginResult {
        val body = linkedMapOf("username" to username, "password" to password)
        if (code != null) {
            body["code"] = code
            body["mfa"] = code
        }
        val result = try {
            request("POST", "/login", body = body, anonymous = true, retry = false)
        } catch (e: ApiException) {
            if (code == null && looksLikeMfa(e.body)) return LoginResult.MfaRequired(e.message)
            throw e
        }
        val tokens = readTokens(result)
        if (tokens != null) {
            val session = Credentials.Session(tokens.first, tokens.second)
            credentials = session
            return LoginResult.Ok(session)
        }
        if (looksLikeMfa(result)) return LoginResult.MfaRequired(ErrorMessages.extract(result, "").ifBlank { null })
        throw ApiException(200, ErrorMessages.extract(result, "Login response did not contain a token"), result)
    }

    /** `POST /token` with the stored refresh token. Returns false when no refresh is possible. */
    fun refresh(): Boolean {
        val current = credentials as? Credentials.Session ?: return false
        val refreshToken = current.refresh?.takeIf { it.isNotEmpty() } ?: return false
        val result = request(
            "POST",
            "/token",
            query = mapOf("refresh_token" to refreshToken),
            body = mapOf("refresh_token" to refreshToken),
            anonymous = true,
        )
        val tokens = readTokens(result) ?: return false
        val next = Credentials.Session(tokens.first, tokens.second ?: refreshToken)
        credentials = next
        onCredentialsChanged(next)
        return true
    }

    /** Revokes a session (best effort). Personal tokens are revoked on my.hitechcloud.vn. */
    fun logout() {
        val current = credentials
        if (current is Credentials.Session) {
            runCatching {
                request("POST", "/revoke", body = current.refresh?.let { mapOf("refresh_token" to it) })
            }
        }
        credentials = null
    }

    private fun tryRefresh(used: Credentials?): Boolean = synchronized(refreshLock) {
        // Another thread already refreshed while we waited.
        if (credentials != null && credentials != used) return true
        runCatching { refresh() }.getOrDefault(false)
    }

    private fun delay(attempt: Int, retryAfterMs: Long?): Long =
        retryAfterMs?.coerceAtMost(maxDelayMs) ?: Retry.backoffDelay(attempt, baseDelayMs, maxDelayMs, random)

    private fun send(method: String, url: String, body: Any?, auth: Credentials?): RawResponse {
        val headers = linkedMapOf("Accept" to "application/json", "User-Agent" to userAgent)
        if (auth != null) headers["Authorization"] = "Bearer ${auth.token}"
        var text: String? = null
        if (body != null && method != "GET") {
            headers["Content-Type"] = "application/json"
            text = Json.stringify(body)
        }
        return transport.send(method, url, headers, text, timeout)
    }

    private fun readBody(response: RawResponse): Any? {
        val text = response.body
        if (text.isEmpty()) return emptyMap<String, Any?>()
        return try {
            Json.parse(text)
        } catch (e: Json.ParseException) {
            if (response.status in 200..299) {
                throw NetworkException("Expected JSON from the API but received ${text.take(40)}…", e)
            }
            text
        }
    }

    companion object {
        val HTTP_METHODS = listOf("GET", "POST", "PUT", "PATCH", "DELETE")

        private val MFA_PATTERN = Regex("mfa|2fa|two[\\s_-]?factor|otp|verification[\\s_-]?code|authenticator", RegexOption.IGNORE_CASE)

        /** Heuristic: the server signals a second factor via a field name or message mentioning MFA/2FA/OTP. */
        fun looksLikeMfa(value: Any?): Boolean {
            if (value is String) return MFA_PATTERN.containsMatchIn(value)
            if (value !is Map<*, *>) return false
            for ((key, item) in value) {
                if (MFA_PATTERN.containsMatchIn(key.toString()) && item != false && item != null && item != 0L && item != 0) return true
                if (item is String && MFA_PATTERN.containsMatchIn(item)) return true
                if (item is List<*> && item.any { it is String && MFA_PATTERN.containsMatchIn(it) }) return true
            }
            return false
        }

        internal fun readTokens(value: Any?): Pair<String, String?>? {
            val map = value as? Map<*, *> ?: return null
            val token = (map["token"] as? String)?.takeIf { it.isNotEmpty() } ?: return null
            val refresh = listOf(map["refresh"], map["refresh_token"]).firstOrNull { it is String && it.isNotEmpty() } as String?
            return token to refresh
        }
    }
}
