package com.tarc1n.fisherman.ai

import com.tarc1n.fisherman.data.GeminiModelInfo

data class RawGeminiModel(
    val name: String,
    val displayName: String,
    val description: String = "",
    val supportedGenerationMethods: List<String> = emptyList(),
    val inputTokenLimit: Int? = null,
    val outputTokenLimit: Int? = null
)

/**
 * Filters raw Google AI `/v1beta/models` results down to text-commentary Gemini
 * and Gemma models (including Gemma 4), strictly excluding non-text models, and
 * sorts Gemini newest-first followed by Gemma newest/largest-first.
 */
object GeminiModelFilter {

    private val EXCLUDED_KEYWORDS = listOf(
        "embedding",
        "imagen",
        "veo",
        "tts",
        "audio",
        "speech",
        "image",
        "video",
        "vision",
        "music",
        "lyria",
        "robotics",
        "computer-use",
        "live",
        "aqa",
        "deep-research",
        "nano-banana",
        "dialog",
        "realtime",
        "bidi",
        "transcribe",
        "shieldgemma",
        "paligemma",
        "medgemma",
        "codegemma",
        "txgemma",
        "translategemma",
        "functiongemma",
        "customtools"
    )

    private val EXCLUDED_DESC_PHRASES = listOf(
        "text-to-speech",
        "image generation",
        "video generation",
        "music generation",
        "generate images",
        "generate videos",
        "generate audio",
        "embeddings"
    )

    private val GEMINI_4_CODENAMES = listOf(
        "gemini-helium",
        "gemini-hydrogen",
        "gemini-neon",
        "gemini-carbon",
        "gemini-argon"
    )
    private val GEMINI_VERSION_REGEX = Regex("""^gemini-(\d+)(?:\.(\d+))?""", RegexOption.IGNORE_CASE)
    private val GEMMA_VERSION_REGEX = Regex("""^gemma-(\d+)(?:\.(\d+))?""", RegexOption.IGNORE_CASE)
    private val GEMMA_SIZE_REGEX = Regex("""-(\d+)b(?:-|$)""", RegexOption.IGNORE_CASE)
    private val DATED_SNAPSHOT_REGEX = Regex("""-\d{2}-\d{2}$|-\d{3}$|-\d{4,}$""")

    fun filterAndSort(rawModels: List<RawGeminiModel>): List<GeminiModelInfo> {
        val seen = LinkedHashMap<String, GeminiModelInfo>()
        for (raw in rawModels) {
            val id = raw.name.removePrefix("models/").trim()
            if (id.isEmpty()) continue
            val lower = id.lowercase()
            if (!isSupportedFamily(lower)) continue
            if (!raw.supportedGenerationMethods.any { it.equals("generateContent", ignoreCase = true) }) {
                continue
            }
            if (raw.outputTokenLimit != null && raw.outputTokenLimit < 256) continue
            if (raw.inputTokenLimit != null && raw.inputTokenLimit < 1024) continue

            val label = raw.displayName.trim().ifEmpty { id }
            val desc = raw.description.trim()
            if (isExcludedText(lower, label.lowercase(), desc.lowercase())) continue

            seen.putIfAbsent(
                id,
                GeminiModelInfo(
                    id = id,
                    displayName = label,
                    description = desc
                )
            )
        }

        return sortModels(seen.values)
    }

    /**
     * Re-applies text-only exclusions and sorting to previously cached models so
     * stale entries from older app versions disappear immediately.
     */
    fun filterCached(models: List<GeminiModelInfo>): List<GeminiModelInfo> {
        val kept = models.filter { m ->
            val lower = m.id.trim().lowercase()
            isSupportedFamily(lower) &&
                !isExcludedText(lower, m.displayName.lowercase(), m.description.lowercase())
        }
        return sortModels(kept)
    }

    fun pickDefaultModel(models: List<GeminiModelInfo>): String? {
        if (models.isEmpty()) return null
        val exactPreferred = models.firstOrNull { m ->
            m.id.equals(GeminiClient.DEFAULT_MODEL, ignoreCase = true)
        } ?: models.firstOrNull { m ->
            val l = m.id.lowercase()
            l.startsWith("${GeminiClient.DEFAULT_MODEL}-") && !isSnapshot(l)
        }
        if (exactPreferred != null) return exactPreferred.id

        // Fallback: newest stable non-lite Gemini Flash alias; otherwise first item.
        val preferred = models.firstOrNull { m ->
            val l = m.id.lowercase()
            l.startsWith("gemini-") && l.contains("flash") && !l.contains("lite") && !isSnapshot(l)
        }
        return (preferred ?: models.first()).id
    }

    private fun isSupportedFamily(lowerId: String): Boolean {
        if (lowerId.startsWith("gemini-")) return true
        if (lowerId.startsWith("gemma-")) {
            return !lowerId.endsWith("-pt")
        }
        return false
    }

    private fun isExcludedText(lowerId: String, lowerDisplay: String, lowerDesc: String): Boolean {
        if (EXCLUDED_KEYWORDS.any { lowerId.contains(it) || lowerDisplay.contains(it) }) {
            return true
        }
        if (EXCLUDED_DESC_PHRASES.any { lowerDesc.contains(it) }) {
            return true
        }
        return false
    }

    private fun sortModels(models: Iterable<GeminiModelInfo>): List<GeminiModelInfo> =
        models.sortedWith(
            compareBy<GeminiModelInfo> { familyRank(it.id) }
                .thenByDescending { versionScore(it.id).first }
                .thenByDescending { versionScore(it.id).second }
                .thenBy { tierRank(it.id) }
                .thenByDescending { gemmaSizeB(it.id) }
                .thenBy { if (isSnapshot(it.id)) 1 else 0 }
                .thenBy { it.id }
        )

    private fun familyRank(id: String): Int {
        val lower = id.lowercase()
        return if (lower.startsWith("gemini-")) 0 else 1
    }

    private fun versionScore(id: String): Pair<Int, Int> {
        val lower = id.lowercase()
        val geminiMatch = GEMINI_VERSION_REGEX.find(lower)
        if (geminiMatch != null) {
            val major = geminiMatch.groupValues[1].toIntOrNull() ?: 0
            val minor = geminiMatch.groupValues[2].toIntOrNull() ?: 0
            return major to minor
        }
        if (GEMINI_4_CODENAMES.any { lower == it || lower.startsWith("$it-") }) {
            return 4 to 0
        }
        val gemmaMatch = GEMMA_VERSION_REGEX.find(lower) ?: return 0 to 0
        val major = gemmaMatch.groupValues[1].toIntOrNull() ?: 0
        val minor = gemmaMatch.groupValues[2].toIntOrNull() ?: 0
        return major to minor
    }

    private fun gemmaSizeB(id: String): Int {
        val lower = id.lowercase()
        if (!lower.startsWith("gemma-")) return 0
        return GEMMA_SIZE_REGEX.find(lower)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }

    private fun tierRank(id: String): Int {
        val lower = id.lowercase()
        if (lower.startsWith("gemma-")) return 0
        return when {
            lower.contains("flash") && !lower.contains("lite") && !lower.contains("preview") && !lower.contains("exp") -> 0
            lower.contains("pro") && !lower.contains("preview") && !lower.contains("exp") -> 1
            lower.contains("flash") && !lower.contains("lite") -> 2
            lower.contains("pro") -> 3
            lower.contains("flash-lite") -> 4
            lower.contains("helium") -> 5
            lower.contains("hydrogen") -> 6
            lower.contains("neon") -> 7
            lower.contains("carbon") -> 8
            lower.contains("argon") -> 9
            else -> 10
        }
    }

    private fun isSnapshot(id: String): Boolean = DATED_SNAPSHOT_REGEX.containsMatchIn(id.lowercase())
}
