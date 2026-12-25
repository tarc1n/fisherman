package com.tarc1n.fisherman.engine

import com.tarc1n.fisherman.data.AnalyzedMove
import com.tarc1n.fisherman.data.MoveClassification
import com.tarc1n.fisherman.data.PlaybackSpeed
import kotlin.math.roundToLong

object PlaybackTiming {
    const val FIXED_BASE_MS = 1_250L
    const val MIN_DYNAMIC_MS = 1_400L
    const val MAX_DYNAMIC_MS = 9_500L

    private val WHITESPACE_REGEX = Regex("\\s+")
    private val MOVE_NUMBER_REGEX = Regex("^\\d+\\.+$")
    private val SAN_REGEX = Regex(
        "^(O-O(-O)?|[KQRBN][a-h]?[1-8]?x?[a-h][1-8](=[QRBN])?[+#]?|[a-h](x[a-h])?[1-8](=[QRBN])?[+#]?)$"
    )
    private val ELLIPSIS_REGEX = Regex("\\.{2,}|…")
    private const val TRIM_PUNCTUATION = ".,!?;:()[]\"'“”‘’—–-"

    fun computeDwellMillis(
        move: AnalyzedMove?,
        dynamicEnabled: Boolean,
        speed: PlaybackSpeed
    ): Long {
        if (!dynamicEnabled || move == null || move.aiCommentary.isBlank()) {
            return (FIXED_BASE_MS / speed.multiplier).roundToLong().coerceAtLeast(300L)
        }

        var ms = 900.0
        val tokens = move.aiCommentary.trim().split(WHITESPACE_REGEX)
        for (rawToken in tokens) {
            if (rawToken.isEmpty()) continue
            val isMoveNumber = MOVE_NUMBER_REGEX.matches(rawToken)
            val core = rawToken.trim { it in TRIM_PUNCTUATION }
            if (core.isNotEmpty() && !isMoveNumber) {
                ms += maxOf(180.0, core.length * 55.0)
                if (SAN_REGEX.matches(core)) {
                    ms += 450.0
                }
            }
            if (!isMoveNumber) {
                val normalized = ELLIPSIS_REGEX.replace(rawToken, ".")
                for (ch in normalized) {
                    when (ch) {
                        '.', '!', '?' -> ms += 250.0
                        ',', ';', ':', '—', '–' -> ms += 120.0
                    }
                }
            }
        }

        if (move.classification == MoveClassification.MISTAKE ||
            move.classification == MoveClassification.BLUNDER
        ) {
            ms += 500.0
        }

        val clamped = ms.coerceIn(MIN_DYNAMIC_MS.toDouble(), MAX_DYNAMIC_MS.toDouble())
        return (clamped / speed.multiplier).roundToLong().coerceAtLeast(300L)
    }
}
