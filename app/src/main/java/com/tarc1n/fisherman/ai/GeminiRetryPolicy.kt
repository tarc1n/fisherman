package com.tarc1n.fisherman.ai

/**
 * Retry classification and backoff scheduling for transient Google AI API errors
 * (e.g. 503 high demand, 429 rate limit, 5xx gateway errors, and temporary network failures).
 */
object GeminiRetryPolicy {

    private val RETRYABLE_HTTP_CODES = setOf(408, 429, 500, 502, 503, 504)
    private const val BASE_DELAY_MS = 2_000L
    private const val MAX_DELAY_MS = 15_000L
    private const val MIN_RETRY_AFTER_MS = 1_000L
    private const val MAX_JITTER_MS = 600L

    fun isRetryableHttpCode(code: Int): Boolean = code in RETRYABLE_HTTP_CODES

    /**
     * Computes backoff delay in milliseconds for [retryNumber] (1-based: 1 -> 2s, 2 -> 4s, 3 -> 8s).
     * Honors a numeric `Retry-After` header (in seconds) when present and valid.
     */
    fun computeDelayMillis(
        retryNumber: Int,
        retryAfterHeader: String? = null,
        jitterMillis: Long = 0L
    ): Long {
        val headerSeconds = retryAfterHeader?.trim()?.toLongOrNull()
        if (headerSeconds != null && headerSeconds > 0L) {
            return (headerSeconds * 1_000L).coerceIn(MIN_RETRY_AFTER_MS, MAX_DELAY_MS)
        }
        val shift = (retryNumber - 1).coerceIn(0, 4)
        val exponential = BASE_DELAY_MS * (1L shl shift)
        val jitter = jitterMillis.coerceIn(0L, MAX_JITTER_MS)
        return (exponential + jitter).coerceAtMost(MAX_DELAY_MS)
    }
}
