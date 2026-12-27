package vn.hitechcloud.jetbrains.api

import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/** Named User API environments. The paths are identical on every base URL. */
enum class ApiEnvironment(val baseUrl: String) {
    PRODUCTION("https://api.hitechcloud.vn/api"),
    OTE("https://ote.hitechcloud.vn/api"),
    LEGACY("https://api.hitechcloud.vn/api"),
    ;

    companion object {
        fun fromName(name: String?): ApiEnvironment? = entries.firstOrNull { it.name.equals(name?.trim(), ignoreCase = true) }
    }
}

object Endpoints {
    /** Customer portal used for "Open in browser" links. */
    const val PORTAL_URL = "https://my.hitechcloud.vn"

    /** Customer MCP server (OAuth 2.1 or personal token). */
    const val MCP_URL = "https://mcp.hitechcloud.vn/mcp"

    /** AI Hub, the customer interface for MCP tokens, skills and the AI Gateway. */
    const val AI_HUB_URL = "https://ai-hub.hitechcloud.vn"

    /** OpenAI-compatible AI Gateway. */
    const val AI_GATEWAY_URL = "https://ai-hub.hitechcloud.vn/gateway/v1"

    const val DOCS_URL = "https://developers.hitechcloud.vn"
    const val MCP_DOCS_URL = "https://developers.hitechcloud.vn/ket-noi-mcp"
}

object BaseUrl {
    /**
     * Resolves the User API base URL.
     * Precedence: explicit override > HITECHCLOUD_API_URL > named environment > production.
     * The result never ends with a slash.
     */
    fun resolve(override: String?, envVar: String?, environment: String?): String {
        val explicit = listOf(override, envVar).map { it?.trim().orEmpty() }.firstOrNull { it.isNotEmpty() }
        if (explicit != null) {
            val uri = URI(explicit)
            require(uri.scheme == "https" || uri.scheme == "http") { "Unsupported API URL protocol: ${uri.scheme}" }
            require(!uri.host.isNullOrEmpty()) { "API URL has no host: $explicit" }
            return stripTrailingSlash(explicit)
        }
        return (ApiEnvironment.fromName(environment) ?: ApiEnvironment.PRODUCTION).baseUrl
    }

    fun stripTrailingSlash(value: String): String = value.trimEnd('/')

    /**
     * Joins a base URL and a User API path. A leading `/api` prefix (as used in the OpenAPI document)
     * is removed because every base URL already points at the API root.
     */
    fun build(baseUrl: String, path: String, query: Map<String, Any?> = emptyMap()): String {
        var normalized = path.trim()
        if (!normalized.startsWith("/")) normalized = "/$normalized"
        if (normalized == "/api" || normalized.startsWith("/api/")) normalized = normalized.substring(4).ifEmpty { "/" }
        val sb = StringBuilder(stripTrailingSlash(baseUrl)).append(normalized)
        val params = query.filterValues { it != null }
        if (params.isNotEmpty()) {
            sb.append(if (normalized.contains('?')) '&' else '?')
            sb.append(params.entries.joinToString("&") { (k, v) -> "${enc(k)}=${enc(v.toString())}" })
        }
        return sb.toString()
    }

    fun enc(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20")
}
