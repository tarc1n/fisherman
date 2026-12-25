package com.tarc1n.fisherman

import com.tarc1n.fisherman.ai.GeminiRetryPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiRetryPolicyTest {

    @Test
    fun classifiesRetryableHttpCodes() {
        for (code in listOf(408, 429, 500, 502, 503, 504)) {
            assertTrue("Expected $code to be retryable", GeminiRetryPolicy.isRetryableHttpCode(code))
        }
        for (code in listOf(400, 401, 403, 404)) {
            assertFalse("Expected $code to be non-retryable", GeminiRetryPolicy.isRetryableHttpCode(code))
        }
    }

    @Test
    fun computesExponentialBackoffAndRespectsRetryAfter() {
        assertEquals(2_000L, GeminiRetryPolicy.computeDelayMillis(retryNumber = 1, jitterMillis = 0L))
        assertEquals(4_000L, GeminiRetryPolicy.computeDelayMillis(retryNumber = 2, jitterMillis = 0L))
        assertEquals(8_000L, GeminiRetryPolicy.computeDelayMillis(retryNumber = 3, jitterMillis = 0L))
        assertEquals(15_000L, GeminiRetryPolicy.computeDelayMillis(retryNumber = 5, jitterMillis = 0L))

        assertEquals(5_000L, GeminiRetryPolicy.computeDelayMillis(retryNumber = 1, retryAfterHeader = "5"))
        assertEquals(15_000L, GeminiRetryPolicy.computeDelayMillis(retryNumber = 1, retryAfterHeader = "60"))
        assertEquals(2_350L, GeminiRetryPolicy.computeDelayMillis(retryNumber = 1, jitterMillis = 350L))
    }
}
