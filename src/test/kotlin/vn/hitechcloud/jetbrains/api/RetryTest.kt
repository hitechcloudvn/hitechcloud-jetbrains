package vn.hitechcloud.jetbrains.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RetryTest {
    @Test
    fun parsesRetryAfter() {
        assertEquals(2000L, Retry.parseRetryAfter("2"))
        assertEquals(1500L, Retry.parseRetryAfter("1.5"))
        assertNull(Retry.parseRetryAfter(""))
        assertNull(Retry.parseRetryAfter("soon"))
        val now = java.time.ZonedDateTime.parse("Sun, 27 Dec 2026 05:00:00 GMT", java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
        assertEquals(10_000L, Retry.parseRetryAfter("Sun, 27 Dec 2026 05:00:10 GMT", now))
    }

    @Test
    fun backoffIsBounded() {
        assertEquals(250L, Retry.backoffDelay(0, 500, 30_000) { 0.0 })
        assertEquals(1000L, Retry.backoffDelay(1, 500, 30_000) { 0.999999 })
        assertEquals(30_000L, Retry.backoffDelay(20, 500, 30_000) { 0.999999999 })
    }

    @Test
    fun retryableStatuses() {
        assertTrue(Retry.isRetryableStatus(429, "POST"))
        assertTrue(Retry.isRetryableStatus(503, "GET"))
        assertFalse(Retry.isRetryableStatus(503, "POST"))
        assertFalse(Retry.isRetryableStatus(500, "GET"))
    }
}
