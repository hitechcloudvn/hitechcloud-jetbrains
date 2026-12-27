package vn.hitechcloud.jetbrains.api

/** Non-2xx response from the HiTechCloud User API. */
class ApiException(
    val status: Int,
    message: String,
    val body: Any?,
    val retryAfterMs: Long? = null,
) : Exception(message) {
    val isUnauthorized: Boolean get() = status == 401
    val isNotFound: Boolean get() = status == 404
    val isRateLimited: Boolean get() = status == 429
}

/** The request never produced an HTTP response (DNS, TLS, timeout, connection reset). */
class NetworkException(message: String, cause: Throwable? = null) : Exception(message, cause)

object ErrorMessages {
    private val KEYS = listOf("error", "message", "msg", "error_description", "detail")

    /** Picks a readable message from the usual error shapes of the User API. */
    fun extract(body: Any?, fallback: String): String {
        when (body) {
            is String -> if (body.isNotBlank()) return body.trim().take(500)
            is Map<*, *> -> {
                for (key in KEYS) {
                    val text = flatten(body[key])
                    if (!text.isNullOrBlank()) return text
                }
            }
        }
        return fallback
    }

    private fun flatten(value: Any?): String? = when (value) {
        is String -> value
        is List<*> -> value.mapNotNull { flatten(it) }.filter { it.isNotBlank() }.joinToString("; ").ifBlank { null }
        is Map<*, *> -> KEYS.firstNotNullOfOrNull { flatten(value[it]) }
        else -> null
    }
}
