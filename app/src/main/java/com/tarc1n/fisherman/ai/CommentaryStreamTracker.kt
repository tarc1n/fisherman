package com.tarc1n.fisherman.ai

data class StreamProgressSnapshot(
    val summaryStarted: Boolean,
    val summaryDone: Boolean,
    val completedMoves: Int,
    val activeMovePly: Int?,
    val latestSnippet: String,
    val isThinking: Boolean = false
)

/**
 * Inspects partially streamed Gemini text dump output to report live move counts
 * and a clean preview snippet during SSE streaming.
 */
object CommentaryStreamTracker {

    private val SUMMARY_OPEN_REGEX = Regex("""\[SUMMARY]""", RegexOption.IGNORE_CASE)
    private val SUMMARY_CLOSE_REGEX = Regex("""\[/SUMMARY]""", RegexOption.IGNORE_CASE)
    private val MOVE_OPEN_REGEX = Regex("""\[MOVE\s+(\d+)]""", RegexOption.IGNORE_CASE)
    private val MOVE_CLOSE_REGEX = Regex("""\[/MOVE]""", RegexOption.IGNORE_CASE)

    fun inspect(accumulatedText: String, totalPlies: Int): StreamProgressSnapshot {
        val summaryStarted = SUMMARY_OPEN_REGEX.containsMatchIn(accumulatedText)
        val summaryDone = SUMMARY_CLOSE_REGEX.containsMatchIn(accumulatedText)
        val completedMoves = MOVE_CLOSE_REGEX.findAll(accumulatedText).count().coerceAtMost(totalPlies)

        val lastMoveMatch = MOVE_OPEN_REGEX.findAll(accumulatedText).lastOrNull()
        val activeMovePly = lastMoveMatch?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, totalPlies.coerceAtLeast(1))

        val rawSnippet = when {
            lastMoveMatch != null -> {
                accumulatedText.substring(lastMoveMatch.range.last + 1)
                    .substringBefore("[/MOVE]")
            }
            summaryStarted -> {
                val sumOpen = SUMMARY_OPEN_REGEX.find(accumulatedText)!!
                accumulatedText.substring(sumOpen.range.last + 1)
                    .substringBefore("[/SUMMARY]")
            }
            else -> accumulatedText
        }

        val cleanedSnippet = rawSnippet
            .replace(Regex("""\[/?[A-Z0-9\s]+]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .let { if (it.length > 96) it.take(93).trimEnd() + "…" else it }

        return StreamProgressSnapshot(
            summaryStarted = summaryStarted,
            summaryDone = summaryDone,
            completedMoves = completedMoves,
            activeMovePly = activeMovePly,
            latestSnippet = cleanedSnippet
        )
    }
}
