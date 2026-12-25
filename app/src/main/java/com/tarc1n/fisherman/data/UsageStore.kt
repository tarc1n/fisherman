package com.tarc1n.fisherman.data

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate

/**
 * Tracks local daily request/token usage and quota hits per Gemini model.
 * Automatically resets counters when the calendar date changes.
 */
class UsageStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs by lazy { appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    private val json by lazy { Json { ignoreUnknownKeys = true } }

    private fun todayKey(): String = LocalDate.now().toString()

    fun loadTodayUsage(): List<ModelUsageStats> {
        val today = todayKey()
        val raw = prefs.getString(KEY_USAGE_JSON, null) ?: return emptyList()
        val parsed = runCatching {
            json.decodeFromString<List<ModelUsageStats>>(raw)
        }.getOrDefault(emptyList())
        return parsed.filter { it.dateKey == today }
            .sortedWith(compareByDescending<ModelUsageStats> { it.requestsToday }.thenBy { it.modelId })
    }

    fun recordSuccess(modelId: String, promptTokens: Long, outputTokens: Long) {
        val today = todayKey()
        val current = loadTodayUsage().toMutableList()
        val idx = current.indexOfFirst { it.modelId == modelId }
        if (idx >= 0) {
            val prev = current[idx]
            current[idx] = prev.copy(
                requestsToday = prev.requestsToday + 1,
                promptTokensToday = prev.promptTokensToday + promptTokens.coerceAtLeast(0L),
                outputTokensToday = prev.outputTokensToday + outputTokens.coerceAtLeast(0L)
            )
        } else {
            current.add(
                ModelUsageStats(
                    modelId = modelId,
                    dateKey = today,
                    requestsToday = 1,
                    promptTokensToday = promptTokens.coerceAtLeast(0L),
                    outputTokensToday = outputTokens.coerceAtLeast(0L),
                    quotaHitToday = false
                )
            )
        }
        save(current)
    }

    fun recordQuotaHit(modelId: String) {
        val today = todayKey()
        val current = loadTodayUsage().toMutableList()
        val idx = current.indexOfFirst { it.modelId == modelId }
        if (idx >= 0) {
            current[idx] = current[idx].copy(quotaHitToday = true)
        } else {
            current.add(
                ModelUsageStats(
                    modelId = modelId,
                    dateKey = today,
                    requestsToday = 0,
                    promptTokensToday = 0L,
                    outputTokensToday = 0L,
                    quotaHitToday = true
                )
            )
        }
        save(current)
    }

    private fun save(entries: List<ModelUsageStats>) {
        prefs.edit().putString(KEY_USAGE_JSON, json.encodeToString(entries)).apply()
    }

    companion object {
        private const val PREFS_NAME = "fisherman_usage_prefs"
        private const val KEY_USAGE_JSON = "daily_model_usage"
    }
}
