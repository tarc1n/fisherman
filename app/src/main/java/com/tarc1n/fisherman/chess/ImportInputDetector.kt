package com.tarc1n.fisherman.chess

sealed interface DetectedImport {
    data object Empty : DetectedImport
    data class ValidFen(val normalizedFen: String) : DetectedImport
    data class ValidPgn(val pgn: String) : DetectedImport
    data object Invalid : DetectedImport
}

/**
 * Classifies text pasted into the Import Game box as Empty, ValidFen, ValidPgn, or Invalid.
 */
object ImportInputDetector {

    fun detect(raw: String): DetectedImport {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return DetectedImport.Empty

        // Try FEN first for single-line inputs without PGN header brackets.
        if (!trimmed.contains('\n') && !trimmed.contains('[')) {
            val board = ChessBoard.parseFlexibleFen(trimmed)
            if (board != null && ChessBoard.validatePosition(board.boardSnapshot(), board.sideToMove).isValid) {
                return DetectedImport.ValidFen(board.toFen())
            }
        }

        val parsed = runCatching { PgnParser.parse(trimmed) }.getOrNull()
        if (parsed != null && parsed.plies.isNotEmpty()) {
            return DetectedImport.ValidPgn(trimmed)
        }

        return DetectedImport.Invalid
    }
}
