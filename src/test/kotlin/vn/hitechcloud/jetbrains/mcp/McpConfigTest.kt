package vn.hitechcloud.jetbrains.mcp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.hitechcloud.jetbrains.api.Json
import vn.hitechcloud.jetbrains.auth.CredentialCodec
import vn.hitechcloud.jetbrains.api.Credentials
import java.nio.file.Path

class McpConfigTest {
    @Test
    fun snippetHasNoSecret() {
        val text = McpConfig.snippet()
        assertEquals(mapOf("mcpServers" to mapOf("hitechcloud" to mapOf("url" to "https://mcp.hitechcloud.vn/mcp"))), Json.parse(text))
        assertFalse(text.contains("Authorization"))
        assertTrue(McpConfig.snippet(withTokenPlaceholder = true).contains("Bearer hbuat_..."))
    }

    @Test
    fun mergePreservesOtherServersAndKeys() {
        val existing = """{"mcpServers":{"other":{"command":"x"}},"extra":true}"""
        val result = McpConfig.merge(existing) as McpConfig.MergeResult.Changed
        assertTrue(result.added)
        val doc = Json.parse(result.text) as Map<*, *>
        assertEquals(true, doc["extra"])
        assertEquals(setOf("other", "hitechcloud"), (doc["mcpServers"] as Map<*, *>).keys)
        assertEquals(McpConfig.MergeResult.Unchanged, McpConfig.merge(result.text))
    }

    @Test
    fun mergeUpdatesOldEntryAndRejectsBadFiles() {
        val updated = McpConfig.merge("""{"mcpServers":{"hitechcloud":{"url":"https://old"}}}""") as McpConfig.MergeResult.Changed
        assertFalse(updated.added)
        assertTrue(McpConfig.merge("// comment\n{}") is McpConfig.MergeResult.Invalid)
        assertTrue(McpConfig.merge("[]") is McpConfig.MergeResult.Invalid)
        assertTrue(McpConfig.merge("""{"mcpServers":[]}""") is McpConfig.MergeResult.Invalid)
        assertTrue(McpConfig.merge("  ") is McpConfig.MergeResult.Changed)
    }

    @Test
    fun junieLocations() {
        val home = Path.of("/home/u")
        assertEquals(Path.of("/p/.junie/mcp/mcp.json"), McpConfig.junieFile(McpConfig.Target.JUNIE_PROJECT, Path.of("/p"), home))
        assertEquals(Path.of("/home/u/.junie/mcp/mcp.json"), McpConfig.junieFile(McpConfig.Target.JUNIE_USER, null, home))
        assertEquals(null, McpConfig.junieFile(McpConfig.Target.JUNIE_PROJECT, null, home))
    }

    @Test
    fun credentialCodecRoundTrips() {
        listOf(Credentials.PersonalToken("hbuat_x"), Credentials.Session("jwt", "r"), Credentials.Session("jwt", null)).forEach {
            val (user, secret) = CredentialCodec.encode(it)
            assertEquals(it, CredentialCodec.decode(user, secret))
        }
        assertEquals(null, CredentialCodec.decode("other", "x"))
        assertEquals(null, CredentialCodec.decode("pat", ""))
    }
}
