package com.tarc1n.fisherman.data

import com.tarc1n.fisherman.engine.MoveClassifier
import kotlinx.serialization.Serializable

@Serializable
enum class MoveClassification(
    val displayName: String,
    val badge: String,
    val isCritical: Boolean
) {
    BOOK("Book", "BK", false),
    BEST("Best", "★", false),
    GREAT("Great", "!", false),
    EXCELLENT("Excellent", "✓", false),
    GOOD("Good", "○", false),
    INACCURACY("Inaccuracy", "?!", true),
    MISTAKE("Mistake", "?", true),
    BLUNDER("Blunder", "??", true)
}

/**
 * Always normalized to White's perspective:
 * - positive cp / mate = White is better
 * - negative cp / mate = Black is better
 */
@Serializable
data class EngineEval(
    val cp: Int? = null,
    val mate: Int? = null,
    val depth: Int = 0,
    val bestMoveUci: String = "",
    val bestLineUci: List<String> = emptyList(),
    val bestLineSan: List<String> = emptyList()
) {
    fun formatDisplay(): String {
        mate?.let { m ->
            return if (m > 0) "M$m" else "-M${kotlin.math.abs(m)}"
        }
        val pawns = (cp ?: 0) / 100.0
        return when {
            pawns > 0.0 -> String.format(java.util.Locale.US, "+%.1f", pawns)
            pawns < 0.0 -> String.format(java.util.Locale.US, "%.1f", pawns)
            else -> "0.0"
        }
    }

    /** Clamped -1.0 (Black winning) .. +1.0 (White winning) for UI bars/graphs. */
    fun toBarFraction(): Float {
        mate?.let { return if (it > 0) 1f else 0f }
        val clampedCp = (cp ?: 0).coerceIn(-1000, 1000)
        // Smooth sigmoid-like mapping to 0f..1f where 0.5f is equal
        val whiteWin = 0.5 + 0.5 * (2.0 / (1.0 + kotlin.math.exp(-0.00368208 * clampedCp)) - 1.0)
        return whiteWin.toFloat().coerceIn(0.03f, 0.97f)
    }
}

@Serializable
data class AnalyzedMove(
    val ply: Int,
    val moveNumber: Int,
    val isWhiteMove: Boolean,
    val san: String,
    val uci: String,
    val from: Int,
    val to: Int,
    val fenBefore: String,
    val fenAfter: String,
    val evalBefore: EngineEval,
    val evalAfter: EngineEval,
    val winPercentBefore: Double,
    val winPercentAfter: Double,
    val winLoss: Double,
    val accuracy: Double,
    val classification: MoveClassification,
    val bestMoveSan: String,
    val bestMoveUci: String,
    val bestLineSan: List<String>,
    val refutationLineSan: List<String>,
    val isCapture: Boolean,
    val isCheck: Boolean,
    val isCheckmate: Boolean,
    val aiCommentary: String = ""
) {
    fun moveLabel(): String = if (isWhiteMove) "$moveNumber. $san" else "$moveNumber... $san"
}

@Serializable
data class AnalyzedGame(
    val id: String,
    val title: String,
    val whitePlayer: String,
    val blackPlayer: String,
    val event: String,
    val date: String,
    val result: String,
    val opening: String,
    val initialFen: String,
    val rawPgn: String,
    val stockfishDepth: Int,
    val whiteAccuracy: Double,
    val blackAccuracy: Double,
    val moves: List<AnalyzedMove>,
    val aiSummary: String = "",
    val aiRawDump: String = "",
    val aiModel: String = "",
    val engineName: String = "Stockfish (NNUE)",
    val nnueNetwork: String = "nn-f12a5c2e781c.nnue",
    val engineElapsedMs: Long = 0L,
    val evaluationMode: EvaluationMode = EvaluationMode.STATIC,
    val analyzedAtMillis: Long = System.currentTimeMillis()
) {
    fun accuracyFor(colorWhite: Boolean, flavor: AccuracyFlavor): Double =
        if (moves.isNotEmpty()) {
            MoveClassifier.computePlayerAccuracy(moves, colorWhite, flavor)
        } else {
            if (colorWhite) whiteAccuracy else blackAccuracy
        }

    fun countByClassification(colorWhite: Boolean, classification: MoveClassification): Int =
        moves.count { it.isWhiteMove == colorWhite && it.classification == classification }

    fun hasAiCommentary(): Boolean = aiSummary.isNotBlank() || moves.any { it.aiCommentary.isNotBlank() }

    fun displayOpening(): String {
        val clean = opening.trim()
        if (clean.isNotBlank() && clean != "?" && !clean.equals("Chess Game", ignoreCase = true)) {
            return clean
        }
        val ecoUrlMatch = Regex("""\[ECOUrl\s+"([^"]+)"\]""", RegexOption.IGNORE_CASE).find(rawPgn)
        if (ecoUrlMatch != null) {
            val parsed = com.tarc1n.fisherman.engine.GameAnalyzer.extractOpeningFromEcoUrl(ecoUrlMatch.groupValues[1])
            if (parsed.isNotBlank()) return parsed
        }
        return ""
    }

    fun achievedDepthRange(): Triple<Int, Double, Int>? {
        val depths = moves.mapNotNull { it.evalAfter.depth.takeIf { d -> d > 0 } }
        if (depths.isEmpty()) return null
        return Triple(depths.min(), depths.average(), depths.max())
    }

    fun averageCentipawnLoss(colorWhite: Boolean): Int? {
        val sideMoves = moves.filter { it.isWhiteMove == colorWhite }
        if (sideMoves.isEmpty()) return null
        val totalLoss = sideMoves.sumOf { move ->
            val before = move.evalBefore.cp?.coerceIn(-1000, 1000)
                ?: move.evalBefore.mate?.let { if (it > 0) 1000 else -1000 }
                ?: 0
            val after = move.evalAfter.cp?.coerceIn(-1000, 1000)
                ?: move.evalAfter.mate?.let { if (it > 0) 1000 else -1000 }
                ?: 0
            if (colorWhite) (before - after).coerceAtLeast(0) else (after - before).coerceAtLeast(0)
        }
        return kotlin.math.round(totalLoss.toDouble() / sideMoves.size).toInt()
    }
}

@Serializable
enum class AppLanguage(val code: String, val nativeName: String) {
    ENGLISH("en", "English"),
    TURKISH("tr", "Türkçe")
}

@Serializable
enum class BoardThemeId(val displayName: String) {
    WALNUT("Walnut"),
    EMERALD("Emerald"),
    SLATE("Slate"),
    TERRACOTTA("Terracotta")
}

@Serializable
enum class CoachingTone(
    val displayName: String,
    val instruction: String,
    val showInOnboarding: Boolean = true
) {
    COACH(
        "Club Coach",
        "Clear, instructive, practical club-coach tone. Focus on candidate moves, tactics, and positional themes."
    ),
    FRIENDLY(
        "Friendly",
        "Warm, encouraging, accessible tone ideal for improving players. Avoid overly obscure jargon."
    ),
    BLUNT_GM(
        "Blunt GM",
        "Direct, sharp, witty grandmaster tone. Call out blunders honestly without sugarcoating, while staying educational."
    ),
    MITTENS(
        "Mittens",
        "Deliver minimalist, deadpan, understated existential commentary—calm, coldly predatory, and quietly menacing—in the spirit of Friedrich Nietzsche, J. Robert Oppenheimer, Vincent van Gogh, and Jean-Pierre Melville's Le Samouraï, channeling their mood without naming them directly. Vary sentence openings and rhythm aggressively; do NOT repeat a '[Piece], ...' template or recycle clichés (void, abyss, shadows, ruin, silence, cold) across consecutive moves. Let quiet moves and forced endgame or mating sequences tighten into razor-short, chilling 2–6 word punches as checkmate closes in (instead of padded prose). Never sacrifice chess clarity for the bit: every tactical and positional explanation must remain concrete, razor-sharp, and 100% grounded in Stockfish's verified lines.",
        showInOnboarding = false
    )
}

@Serializable
data class GeminiModelInfo(
    val id: String,
    val displayName: String,
    val description: String = ""
)

@Serializable
enum class EvaluationMode {
    STATIC,
    DYNAMIC
}

@Serializable
enum class AccuracyFlavor {
    LICHESS,
    CHESS_COM,
    CLASSIC_ACPL
}

@Serializable
enum class PlaybackSpeed(val multiplier: Float) {
    SLOWER(0.75f),
    DEFAULT(1.0f),
    FASTER(1.5f)
}

@Serializable
enum class BoardAnimationMode {
    FULL,
    REDUCED,
    DISABLED
}

@Serializable
enum class EngineVariant {
    LITE,
    FULL
}

@Serializable
enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

@Serializable
data class UserSettings(
    val geminiModel: String = com.tarc1n.fisherman.ai.GeminiClient.DEFAULT_MODEL,
    val stockfishDepth: Int = 14,
    val evaluationMode: EvaluationMode = EvaluationMode.DYNAMIC,
    val accuracyFlavor: AccuracyFlavor = AccuracyFlavor.LICHESS,
    val engineVariant: EngineVariant = EngineVariant.LITE,
    val engineVersionName: String = "Stockfish 18 Lite (NNUE)",
    val engineNnueName: String = "nn-37f18f62d772.nnue",
    val useCustomEngine: Boolean = false,
    val boardTheme: BoardThemeId = BoardThemeId.EMERALD,
    val coachingTone: CoachingTone = CoachingTone.COACH,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val hasApiKey: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val recommendedDepth: Int? = null,
    val benchmarkNps: Long? = null,
    val cachedModels: List<GeminiModelInfo> = emptyList(),
    val dynamicPlayback: Boolean = true,
    val playbackSpeed: PlaybackSpeed = PlaybackSpeed.DEFAULT,
    val boardAnimationMode: BoardAnimationMode = BoardAnimationMode.FULL,
    val appTheme: AppThemeMode = AppThemeMode.SYSTEM,
    val notifyAppUpdates: Boolean = true
)

enum class GeminiErrorKind {
    USER_SWITCH,
    QUOTA_EXCEEDED,
    MODEL_OVERLOADED,
    AUTH_ERROR,
    MODEL_NOT_FOUND,
    NETWORK_OR_OTHER
}

@Serializable
data class ModelUsageStats(
    val modelId: String,
    val dateKey: String,
    val requestsToday: Int = 0,
    val promptTokensToday: Long = 0,
    val outputTokensToday: Long = 0,
    val quotaHitToday: Boolean = false
)

enum class AiConnectionState {
    CONNECTING,
    THINKING,
    STREAMING,
    RETRYING
}

enum class AnalysisStage {
    IDLE,
    PARSING_PGN,
    RUNNING_STOCKFISH,
    GENERATING_COMMENTARY,
    AI_RECOVERABLE_ERROR,
    DONE,
    ERROR
}

data class AnalysisProgress(
    val stage: AnalysisStage = AnalysisStage.IDLE,
    val currentPly: Int = 0,
    val totalPlies: Int = 0,
    val currentMoveLabel: String = "",
    val currentEvalDisplay: String = "0.0",
    val statusMessage: String = "",
    val errorMessage: String? = null,
    val engineName: String = "Stockfish (NNUE)",
    val engineDepth: Int = 0,
    val evaluationMode: EvaluationMode = EvaluationMode.STATIC,
    val lastReachedDepth: Int = 0,
    val aiCompletedMoves: Int = 0,
    val aiTotalMoves: Int = 0,
    val aiStreamPreview: String = "",
    val aiIsThinking: Boolean = false,
    val aiConnectionState: AiConnectionState = AiConnectionState.CONNECTING,
    val aiRetryAttempt: Int = 0,
    val aiRetryMax: Int = 0,
    val aiStatusDetail: String = "",
    val errorKind: GeminiErrorKind? = null,
    val failedModelId: String? = null,
    val retryHintSeconds: Int? = null,
    val savedGameId: String? = null
) {
    val fraction: Float
        get() = when (stage) {
            AnalysisStage.IDLE -> 0f
            AnalysisStage.PARSING_PGN -> 0.02f
            AnalysisStage.RUNNING_STOCKFISH -> {
                if (totalPlies <= 0) 0.04f
                else 0.02f + 0.63f * (currentPly.toFloat() / totalPlies.toFloat()).coerceIn(0f, 1f)
            }
            AnalysisStage.GENERATING_COMMENTARY -> {
                if (aiTotalMoves > 0) {
                    0.65f + 0.34f * (aiCompletedMoves.toFloat() / aiTotalMoves.toFloat()).coerceIn(0f, 1f)
                } else 0.70f
            }
            AnalysisStage.AI_RECOVERABLE_ERROR -> 0.65f
            AnalysisStage.DONE -> 1f
            AnalysisStage.ERROR -> 0f
        }
}
