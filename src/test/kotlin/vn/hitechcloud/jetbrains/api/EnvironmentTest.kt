package vn.hitechcloud.jetbrains.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class EnvironmentTest {
    @Test
    fun precedenceIsOverrideThenEnvThenPreset() {
        assertEquals("https://x.example/api", BaseUrl.resolve("https://x.example/api/", "https://env.example", "ote"))
        assertEquals("https://env.example", BaseUrl.resolve(" ", "https://env.example/", "ote"))
        assertEquals("https://ote.hitechcloud.vn/api", BaseUrl.resolve(null, null, "OTE"))
        assertEquals("https://api.hitechcloud.vn/api", BaseUrl.resolve(null, null, "unknown"))
    }

    @Test
    fun rejectsUnsupportedScheme() {
        assertThrows(IllegalArgumentException::class.java) { BaseUrl.resolve("ftp://x.example", null, null) }
    }

    @Test
    fun buildsUrlsAndStripsApiPrefix() {
        assertEquals("https://api.hitechcloud.vn/details", BaseUrl.build("https://api.hitechcloud.vn/", "/api/details"))
        assertEquals("https://api.hitechcloud.vn/service", BaseUrl.build("https://api.hitechcloud.vn", "service"))
        assertEquals("https://api.hitechcloud.vn/", BaseUrl.build("https://api.hitechcloud.vn", "/api"))
        assertEquals(
            "https://api.hitechcloud.vn/token?refresh_token=a%20b%26c",
            BaseUrl.build("https://api.hitechcloud.vn", "/token", mapOf("refresh_token" to "a b&c", "skip" to null)),
        )
    }
}
