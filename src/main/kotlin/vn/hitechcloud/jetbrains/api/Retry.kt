package vn.hitechcloud.jetbrains.api

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

object Retry {
    val IDEMPOTENT_METHODS = setOf("GET", "HEAD", "OPTIONS", "PUT", "DELETE")

    /** Parses `Retry-After` (delta seconds or HTTP date) into milliseconds, or null when absent/invalid. */
    fun parseRetryAfter(header: String?, now: Long = System.currentTimeMillis()): Long? {
        val value = header?.trim().orEmpty()
        if (value.isEmpty()) return null
        if (Regex("""^\d+(\.\d+)?$""").matches(value)) return (value.toDouble() * 1000).roundToLong()
        return try {
            val date = ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
            maxOf(0L, date - now)
        } catch (_: Exception) {
            null
        }
    }

    /** Exponential backoff with jitter on the upper half: delay in [d/2, d]. */
    fun backoffDelay(attempt: Int, baseDelayMs: Long, maxDelayMs: Long, random: () -> Double): Long {
        val exp = min(maxDelayMs.toDouble(), baseDelayMs * 2.0.pow(attempt))
        return (exp / 2 + exp / 2 * random()).roundToLong()
    }

    /** 429 is always retryable; 502/503/504 only for idempotent methods. */
    fun isRetryableStatus(status: Int, method: String): Boolean =
        status == 429 || (status in setOf(502, 503, 504) && method.uppercase() in IDEMPOTENT_METHODS)
}
