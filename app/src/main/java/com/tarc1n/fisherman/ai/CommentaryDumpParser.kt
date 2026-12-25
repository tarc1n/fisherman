package com.tarc1n.fisherman.ai

/**
 * Separates Gemini's single full-game text dump into a summary and per-ply commentary.
 */
data class ParsedCommentary(
    val summary: String,
    val moveComments: Map<Int, String>,
    val rawDump: String,
    val promptTokens: Long = 0L,
    val outputTokens: Long = 0L
)

object CommentaryDumpParser {

    private val SUMMARY_REGEX = Regex(
        """\[SUMMARY]\s*(.*?)\s*\[/SUMMARY]""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    private val MOVE_BLOCK_REGEX = Regex(
        """\[MOVE\s+(\d+)]\s*(.*?)\s*\[/MOVE]""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    // Fallback when closing [/MOVE] tags are omitted or formatted as "**MOVE 12:**" / "[Move 12]"
    private val FALLBACK_HEADER_REGEX = Regex(
        """(?m)^(?:\*\*|#+)?\s*\[?MOVE\s+(\d+)]?\s*:?\s*(?:\*\*)?\s*""",
        RegexOption.IGNORE_CASE
    )

    fun parse(rawResponse: String): ParsedCommentary {
        val cleaned = rawResponse
            .trim()
            .removePrefix("```text")
            .removePrefix("```markdown")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val summary = SUMMARY_REGEX.find(cleaned)
            ?.groupValues?.get(1)
            ?.let(::normalizeText)
            .orEmpty()

        val comments = linkedMapOf<Int, String>()

        for (match in MOVE_BLOCK_REGEX.findAll(cleaned)) {
            val ply = match.groupValues[1].toIntOrNull() ?: continue
            val text = normalizeText(match.groupValues[2])
            if (text.isNotEmpty()) {
                comments[ply] = text
            }
        }

        // Resilient fallback if the model skipped [/MOVE] closing tags.
        if (comments.isEmpty()) {
            val matches = FALLBACK_HEADER_REGEX.findAll(cleaned).toList()
            for (i in matches.indices) {
                val ply = matches[i].groupValues[1].toIntOrNull() ?: continue
                val start = matches[i].range.last + 1
                val end = if (i + 1 < matches.size) matches[i + 1].range.first else cleaned.length
                val text = normalizeText(
                    cleaned.substring(start, end)
                        .replace(Regex("""\[/MOVE]""", RegexOption.IGNORE_CASE), "")
                )
                if (text.isNotEmpty()) {
                    comments[ply] = text
                }
            }
        }

        return ParsedCommentary(
            summary = summary,
            moveComments = comments,
            rawDump = cleaned
        )
    }

    private fun normalizeText(raw: String): String =
        raw.replace(Regex("""\s*\n\s*"""), " ")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
}
