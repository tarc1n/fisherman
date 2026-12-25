package com.tarc1n.fisherman.ai

import com.tarc1n.fisherman.data.GeminiErrorKind
import java.io.IOException
import kotlin.math.ceil

data class GeminiApiFailure(
    val kind: GeminiErrorKind,
    val statusCode: Int?,
    val message: String,
    val retryAfterSeconds: Int? = null,
    val isHardQuotaExhausted: Boolean = false
)

class GeminiApiException(val failure: GeminiApiFailure) : IOException(failure.message)

/**
 * Classifies Google AI HTTP and message failures so the app can fail fast on exhausted
 * daily quotas, offer in-page model switching, and only auto-retry transient issues.
 */
object GeminiErrorClassifier {

    private val RETRY_IN_REGEX = Regex("""retry\s+in\s+(\d+(?:\.\d+)?)s""", RegexOption.IGNORE_CASE)

    fun classify(
        statusCode: Int?,
        apiMessage: String?,
        retryAfterHeader: String? = null,
        model: String? = null
    ): GeminiApiFailure {
        val rawMsg = apiMessage?.trim().orEmpty()
        val lowerMsg = rawMsg.lowercase()

        val headerSecs = retryAfterHeader?.trim()?.toIntOrNull()?.takeIf { it > 0 }
        val bodySecs = RETRY_IN_REGEX.find(rawMsg)?.groupValues?.get(1)?.toDoubleOrNull()?.let {
            ceil(it).toInt().coerceAtLeast(1)
        }
        val retryAfterSecs = headerSecs ?: bodySecs

        val mentionsQuota = lowerMsg.contains("resource_exhausted") ||
            lowerMsg.contains("quota") ||
            lowerMsg.contains("exceeded your current quota")

        val isDailyOrHardQuota = lowerMsg.contains("limit: 0") ||
            lowerMsg.contains("perday") ||
            lowerMsg.contains("per day") ||
            lowerMsg.contains("daily") ||
            lowerMsg.contains("free_tier_requests") ||
            (retryAfterSecs != null && retryAfterSecs > 20)

        return when {
            statusCode == 429 || (statusCode == null && mentionsQuota) -> {
                val friendly = rawMsg.ifBlank { "Quota or rate limit reached for ${model.orEmpty()}." }
                GeminiApiFailure(
                    kind = GeminiErrorKind.QUOTA_EXCEEDED,
                    statusCode = statusCode ?: 429,
                    message = friendly,
                    retryAfterSeconds = retryAfterSecs,
                    isHardQuotaExhausted = isDailyOrHardQuota
                )
            }
            statusCode == 503 -> {
                val friendly = rawMsg.ifBlank { "This model is currently experiencing high demand." }
                GeminiApiFailure(
                    kind = GeminiErrorKind.MODEL_OVERLOADED,
                    statusCode = 503,
                    message = friendly,
                    retryAfterSeconds = retryAfterSecs
                )
            }
            statusCode == 401 || statusCode == 403 -> {
                val friendly = rawMsg.ifBlank { "API key rejected ($statusCode). Check your key in Settings." }
                GeminiApiFailure(
                    kind = GeminiErrorKind.AUTH_ERROR,
                    statusCode = statusCode,
                    message = friendly
                )
            }
            statusCode == 404 -> {
                val friendly = if (!model.isNullOrBlank()) {
                    "Model '$model' was not found. Switch to another model."
                } else {
                    rawMsg.ifBlank { "Model not found." }
                }
                GeminiApiFailure(
                    kind = GeminiErrorKind.MODEL_NOT_FOUND,
                    statusCode = 404,
                    message = friendly
                )
            }
            statusCode == 400 -> {
                GeminiApiFailure(
                    kind = GeminiErrorKind.NETWORK_OR_OTHER,
                    statusCode = 400,
                    message = rawMsg.ifBlank { "Bad request. Check model name or API key format." }
                )
            }
            else -> {
                val label = statusCode?.let { "Google AI error ($it): " }.orEmpty()
                GeminiApiFailure(
                    kind = GeminiErrorKind.NETWORK_OR_OTHER,
                    statusCode = statusCode,
                    message = label + rawMsg.ifBlank { "Temporary connection issue." },
                    retryAfterSeconds = retryAfterSecs
                )
            }
        }
    }
}
