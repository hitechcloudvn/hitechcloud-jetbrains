package vn.hitechcloud.jetbrains.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class JsonTest {
    @Test
    fun parsesNestedDocument() {
        val value = Json.parse("""{"a": [1, 2.5, -3e2, true, false, null], "b": {"c": "x\"y\u00e9\n"}, "d": 12345678901234}""") as Map<*, *>
        assertEquals(listOf(1L, 2.5, -300.0, true, false, null), value["a"])
        assertEquals(mapOf("c" to "x\"yé\n"), value["b"])
        assertEquals(12345678901234L, value["d"])
    }

    @Test
    fun keepsKeyOrderAndRoundTrips() {
        val text = """{"z":1,"a":[{"k":"v"}],"m":null,"s":"ạ\t"}"""
        assertEquals(text, Json.stringify(Json.parse(text)))
    }

    @Test
    fun prettyPrints() {
        assertEquals("{\n  \"a\": [\n    1,\n    2\n  ],\n  \"b\": {}\n}", Json.stringify(mapOf("a" to listOf(1, 2), "b" to emptyMap<String, Any>()), 2))
    }

    @Test
    fun escapesControlCharacters() {
        assertEquals("\"\\u0001\\b\"", Json.stringify("\u0001\b"))
        assertEquals("1.5", Json.stringify(1.5))
        assertEquals("3", Json.stringify(3.0))
    }

    @Test
    fun rejectsInvalidJson() {
        listOf("", "{", "[1,]", "{\"a\" 1}", "tru", "01", "1.", "\"abc", "{} x", "[\"\u0001\"]").forEach { bad ->
            assertThrows(bad, Json.ParseException::class.java) { Json.parse(bad) }
        }
    }

    @Test
    fun rejectsDeepNesting() {
        assertThrows(Json.ParseException::class.java) { Json.parse("[".repeat(300) + "]".repeat(300)) }
    }

    @Test
    fun parsesNullLiteral() {
        assertNull(Json.parse(" null "))
    }
}
