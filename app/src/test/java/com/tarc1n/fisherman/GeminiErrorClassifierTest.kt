package com.tarc1n.fisherman

import com.tarc1n.fisherman.ai.GeminiErrorClassifier
import com.tarc1n.fisherman.data.GeminiErrorKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiErrorClassifierTest {

    @Test
    fun detectsHardDailyQuotaExhaustionAndRetryHint() {
        val failure = GeminiErrorClassifier.classify(
            statusCode = 429,
            apiMessage = "You exceeded your current quota. Quota exceeded for metric: generate_content_free_tier_requests, limit: 20. Please retry in 34.2s.",
            model = "gemini-2.5-flash"
        )
        assertEquals(GeminiErrorKind.QUOTA_EXCEEDED, failure.kind)
        assertTrue(failure.isHardQuotaExhausted)
        assertEquals(35, failure.retryAfterSeconds)
    }

    @Test
    fun detectsShortTransientRateLimitAsRetryable() {
        val failure = GeminiErrorClassifier.classify(
            statusCode = 429,
            apiMessage = "Rate limit exceeded. Please retry in 5.2s.",
            model = "gemini-2.5-flash"
        )
        assertEquals(GeminiErrorKind.QUOTA_EXCEEDED, failure.kind)
        assertFalse(failure.isHardQuotaExhausted)
        assertEquals(6, failure.retryAfterSeconds)
    }

    @Test
    fun classifiesOverloadAuthAndModelNotFound() {
        val overload = GeminiErrorClassifier.classify(503, "High demand", null, "gemini-2.5-flash")
        assertEquals(GeminiErrorKind.MODEL_OVERLOADED, overload.kind)

        val auth = GeminiErrorClassifier.classify(403, "API key not valid", null, "gemini-2.5-flash")
        assertEquals(GeminiErrorKind.AUTH_ERROR, auth.kind)

        val notFound = GeminiErrorClassifier.classify(404, null, null, "gemini-old")
        assertEquals(GeminiErrorKind.MODEL_NOT_FOUND, notFound.kind)
        assertTrue(notFound.message.contains("gemini-old"))
    }
}
