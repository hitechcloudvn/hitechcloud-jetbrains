package vn.hitechcloud.jetbrains.mcp

import vn.hitechcloud.jetbrains.api.Endpoints
import vn.hitechcloud.jetbrains.api.Json
import java.nio.file.Path

/**
 * Pure helpers that build MCP client configuration for JetBrains AI Assistant and Junie.
 * Real tokens are never written: files rely on OAuth sign-in, clipboard snippets use a placeholder.
 */
object McpConfig {
    const val SERVER_NAME = "hitechcloud"
    const val TOKEN_PLACEHOLDER = "Bearer hbuat_..."

    /** Where the configuration goes. */
    enum class Target {
        /** `.junie/mcp/mcp.json` in the project root. */
        JUNIE_PROJECT,

        /** `~/.junie/mcp/mcp.json`. */
        JUNIE_USER,

        /** Settings | Tools | AI Assistant | Model Context Protocol (MCP): paste JSON. */
        AI_ASSISTANT,
    }

    fun serverEntry(url: String = Endpoints.MCP_URL, withTokenPlaceholder: Boolean = false): Map<String, Any?> {
        val entry = linkedMapOf<String, Any?>("url" to url)
        if (withTokenPlaceholder) entry["headers"] = mapOf("Authorization" to TOKEN_PLACEHOLDER)
        return entry
    }

    /** JSON accepted by the AI Assistant "New MCP Server" dialog and by Junie `mcp.json`. */
    fun snippet(url: String = Endpoints.MCP_URL, withTokenPlaceholder: Boolean = false): String =
        pretty(mapOf("mcpServers" to mapOf(SERVER_NAME to serverEntry(url, withTokenPlaceholder))))

    fun junieFile(target: Target, projectRoot: Path?, userHome: Path): Path? = when (target) {
        Target.JUNIE_PROJECT -> projectRoot?.resolve(".junie")?.resolve("mcp")?.resolve("mcp.json")
        Target.JUNIE_USER -> userHome.resolve(".junie").resolve("mcp").resolve("mcp.json")
        Target.AI_ASSISTANT -> null
    }

    sealed class MergeResult {
        data class Changed(val text: String, val added: Boolean) : MergeResult()

        data object Unchanged : MergeResult()

        data class Invalid(val reason: String) : MergeResult()
    }

    /**
     * Adds or updates the `hitechcloud` entry under `mcpServers` in an existing `mcp.json`.
     * Other servers and top-level keys are preserved; files that are not plain JSON are left alone.
     */
    fun merge(existing: String?, url: String = Endpoints.MCP_URL): MergeResult {
        val entry = serverEntry(url)
        if (existing.isNullOrBlank()) {
            return MergeResult.Changed(pretty(mapOf("mcpServers" to mapOf(SERVER_NAME to entry))), added = true)
        }
        val parsed = try {
            Json.parse(existing)
        } catch (_: Json.ParseException) {
            return MergeResult.Invalid("not-json")
        }
        val document = parsed as? Map<*, *> ?: return MergeResult.Invalid("not-object")
        val rawServers = document["mcpServers"]
        if (rawServers != null && rawServers !is Map<*, *>) return MergeResult.Invalid("servers-not-object")
        val servers = LinkedHashMap<String, Any?>()
        (rawServers as? Map<*, *>)?.forEach { (k, v) -> servers[k.toString()] = v }
        val previous = servers[SERVER_NAME]
        if (previous != null && Json.stringify(previous) == Json.stringify(entry)) return MergeResult.Unchanged
        servers[SERVER_NAME] = entry
        val updated = LinkedHashMap<String, Any?>()
        document.forEach { (k, v) -> updated[k.toString()] = v }
        updated["mcpServers"] = servers
        return MergeResult.Changed(pretty(updated), added = previous == null)
    }

    private fun pretty(value: Any?): String = Json.stringify(value, indent = 2) + "\n"
}
