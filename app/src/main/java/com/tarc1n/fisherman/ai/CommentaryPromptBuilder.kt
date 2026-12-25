package com.tarc1n.fisherman.ai

import com.tarc1n.fisherman.chess.ChessBoard
import com.tarc1n.fisherman.chess.PieceColor
import com.tarc1n.fisherman.chess.PieceType
import com.tarc1n.fisherman.chess.Square
import com.tarc1n.fisherman.data.AnalyzedGame
import com.tarc1n.fisherman.data.AppLanguage
import com.tarc1n.fisherman.data.CoachingTone
import com.tarc1n.fisherman.data.EngineEval
import com.tarc1n.fisherman.data.MoveClassification
import com.tarc1n.fisherman.engine.MultiPvLine
import kotlin.math.abs

/**
 * Builds a single comprehensive prompt feeding Stockfish-verified analysis
 * to Gemini and requesting a structured text dump covering EVERY move.
 */
object CommentaryPromptBuilder {

    fun build(
        game: AnalyzedGame,
        tone: CoachingTone,
        language: AppLanguage = AppLanguage.ENGLISH
    ): String {
        val sb = StringBuilder(4096)

        sb.appendLine("You are an expert chess commentator writing natural language analysis for an app.")
        sb.appendLine("Every move below has ALREADY been verified by Stockfish (depth ${game.stockfishDepth}).")
        sb.appendLine("Trust Stockfish's evaluations, classifications, and lines as 100% ground truth. Do NOT invent illegal moves or contradict the engine.")
        sb.appendLine()
        sb.appendLine("Coaching voice: ${tone.instruction}")
        if (language == AppLanguage.TURKISH) {
            sb.appendLine("Output language: Write the ENTIRE [SUMMARY] and EVERY [MOVE <ply>] commentary in natural, idiomatic Turkish (Türkçe). Keep standard algebraic chess notation (e.g., Nf3, Bxf7+, O-O) and the exact XML-like tags [SUMMARY], [/SUMMARY], [MOVE <ply>], [/MOVE] unchanged.")
        } else {
            sb.appendLine("Output language: Write the [SUMMARY] and every [MOVE <ply>] commentary in clear English.")
        }
        sb.appendLine()
        sb.appendLine("=== STRICT OUTPUT FORMAT ===")
        sb.appendLine("Output ONE plain-text dump with exact tags below and nothing else (no markdown code fences):")
        sb.appendLine()
        sb.appendLine("[SUMMARY]")
        if (tone == CoachingTone.MITTENS) {
            sb.appendLine("Do NOT write a normal chess recap, turning-point breakdown, or practical lesson. Instead, write 2-4 deeply unsettling, deadpan existential sentences meant to provoke quiet dread—meditating on the futility of struggle, the inevitability of ruin, time erasing every move into silence, and the hollow illusion of victory or defeat—subtly haunted by this game's outcome without citing move numbers, notation, or chess advice, and without naming any philosophers or authors.")
        } else {
            sb.appendLine("Write 2-3 concise sentences summarizing the game's arc, the key turning point, and one concrete lesson.")
        }
        sb.appendLine("[/SUMMARY]")
        sb.appendLine()
        sb.appendLine("Then include EXACTLY ONE block for EVERY ply from [MOVE 1] to [MOVE ${game.moves.size}]:")
        sb.appendLine("[MOVE <ply>]")
        sb.appendLine("<commentary text>")
        sb.appendLine("[/MOVE]")
        sb.appendLine()
        sb.appendLine("=== COMMENTARY LENGTH & CONTENT RULES ===")
        sb.appendLine("- For BOOK, BEST, GREAT, EXCELLENT, and GOOD moves: STRICTLY ONE crisp sentence (a punchy one-liner explaining the move's idea).")
        sb.appendLine("- For INACCURACY moves: 1-2 sentences briefly noting the downside and mentioning Stockfish's better alternative.")
        sb.appendLine("- For MISTAKE and BLUNDER moves: 2-4 sentences concretely explaining (1) the actual tactical or positional flaw (hung/trapped piece, pin, fork, weakened king, or forced mate) shown in the refutation line rather than merely reciting the eval drop or vague phrases like 'collapses the position', and (2) WHAT Stockfish's best move was and why it was better (using the best line).")
        sb.appendLine("- Always match piece names strictly to the SAN letter (K=King, Q=Queen, R=Rook, B=Bishop, N=Knight, no letter=Pawn).")
        sb.appendLine("- Do NOT start a move's commentary by repeating the move number or notation — the app already displays it as a header (BAD: '4... Bg4 pins the knight.' / GOOD: 'Pins the knight to the queen behind it.').")
        sb.appendLine("- Evaluations are always from White's perspective (+ favors White, - favors Black, M# = forced mate).")
        sb.appendLine()
        sb.appendLine("=== GAME METADATA ===")
        sb.appendLine("White: ${game.whitePlayer} (Accuracy: ${formatPct(game.whiteAccuracy)})")
        sb.appendLine("Black: ${game.blackPlayer} (Accuracy: ${formatPct(game.blackAccuracy)})")
        sb.appendLine("Result: ${game.result}")
        if (game.event.isNotBlank()) sb.appendLine("Event: ${game.event}")
        if (game.opening.isNotBlank()) sb.appendLine("Opening: ${game.opening}")
        sb.appendLine()
        sb.appendLine("=== VERIFIED STOCKFISH MOVE LEDGER (${game.moves.size} plies) ===")

        for (move in game.moves) {
            val side = if (move.isWhiteMove) "White" else "Black"
            sb.append("PLY ${move.ply} | ${move.moveLabel()} ($side) | ")
            sb.append("${move.classification.name} | ")
            sb.append("Eval: ${move.evalBefore.formatDisplay()} -> ${move.evalAfter.formatDisplay()}")

            if (move.classification == MoveClassification.INACCURACY ||
                move.classification == MoveClassification.MISTAKE ||
                move.classification == MoveClassification.BLUNDER
            ) {
                sb.append(" | BestMove: ${move.bestMoveSan}")
                if (move.bestLineSan.isNotEmpty()) {
                    sb.append(" | BestLine: ${move.bestLineSan.joinToString(" ")}")
                }
                if (move.refutationLineSan.isNotEmpty()) {
                    sb.append(" | AfterPlayed: ${move.refutationLineSan.joinToString(" ")}")
                }
            } else if (move.classification == MoveClassification.GREAT && move.bestLineSan.size > 1) {
                sb.append(" | EngineLine: ${move.bestLineSan.joinToString(" ")}")
            }
            sb.appendLine()
        }

        sb.appendLine()
        sb.appendLine("Begin output now with [SUMMARY].")
        return sb.toString()
    }

    fun buildPositionExplanation(
        fen: String,
        sideToMove: PieceColor,
        lines: List<MultiPvLine>,
        recentMovesSan: List<String>,
        tone: CoachingTone,
        language: AppLanguage = AppLanguage.ENGLISH
    ): String {
        val sb = StringBuilder(1024)
        val sideLabel = if (sideToMove == PieceColor.WHITE) "White" else "Black"

        sb.appendLine("You are an expert chess coach explaining a single position clearly and concisely.")
        sb.appendLine("Treat Stockfish's candidate lines below as 100% ground truth. Do NOT invent illegal moves or contradict the engine.")
        sb.appendLine()
        sb.appendLine("Coaching voice: ${tone.instruction}")
        if (language == AppLanguage.TURKISH) {
            sb.appendLine("Output language: Write the ENTIRE explanation in natural, idiomatic Turkish (Türkçe). Keep standard algebraic chess notation (e.g., Nf3, Bxf7+, O-O) unchanged.")
        } else {
            sb.appendLine("Output language: Write the explanation in clear English.")
        }
        sb.appendLine()
        sb.appendLine("=== FORMAT ===")
        sb.appendLine("Write 3-5 concise plain-text sentences (no markdown code fences, no bullet lists, no XML tags).")
        sb.appendLine("Explain who stands better and why, the main threat or plan, and briefly compare the top candidate moves using SAN notation.")
        sb.appendLine("Evaluations are from White's perspective (+ favors White, - favors Black, M# = forced mate).")
        sb.appendLine("Always respect exact piece ownership from the White/Black piece lists above and never attribute one side's pieces or advantage to the opponent.")
        sb.appendLine()
        sb.appendLine("FEN: $fen")
        sb.appendLine("Side to move: $sideLabel")
        val board = ChessBoard.parseFlexibleFen(fen)
        if (board != null) {
            val summary = summarizeMaterialAndPieces(board)
            sb.appendLine("White pieces: ${summary.whitePieces}")
            sb.appendLine("Black pieces: ${summary.blackPieces}")
            sb.appendLine(summary.materialLine)
        }
        val topEval = lines.firstOrNull()?.eval
        if (topEval != null) {
            sb.appendLine("Evaluation summary: ${describeAdvantage(topEval)}")
            val mate = topEval.mate
            val cp = topEval.cp ?: 0
            val whiteClearlyWinning = (mate != null && mate > 0) || (mate == null && cp >= 80)
            val blackClearlyWinning = (mate != null && mate < 0) || (mate == null && cp <= -80)
            if (sideToMove == PieceColor.BLACK && whiteClearlyWinning) {
                sb.appendLine("Important: It is Black to move, but WHITE is winning. The candidate moves below start with Black's best defensive tries, NOT a winning attack by Black.")
            } else if (sideToMove == PieceColor.WHITE && blackClearlyWinning) {
                sb.appendLine("Important: It is White to move, but BLACK is winning. The candidate moves below start with White's best defensive tries, NOT a winning attack by White.")
            }
        }
        if (recentMovesSan.isNotEmpty()) {
            sb.appendLine("Recent moves: ${recentMovesSan.takeLast(10).joinToString(" ")}")
        }
        if (lines.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("=== STOCKFISH TOP LINES ===")
            for (line in lines) {
                val sideTag = shortSideTag(line.eval)
                val formattedMoves = formatNumberedPvLine(line.movesSan, sideToMove)
                sb.appendLine("#${line.rank}: ${line.eval.formatDisplay()} ($sideTag, d${line.eval.depth}) | $formattedMoves")
            }
        }
        return sb.toString()
    }

    internal data class BoardMaterialSummary(
        val whitePieces: String,
        val blackPieces: String,
        val materialLine: String
    )

    internal fun summarizeMaterialAndPieces(board: ChessBoard): BoardMaterialSummary {
        val whiteNonPawns = ArrayList<Pair<Int, String>>()
        val blackNonPawns = ArrayList<Pair<Int, String>>()
        val whitePawns = ArrayList<String>()
        val blackPawns = ArrayList<String>()
        var whiteMat = 0
        var blackMat = 0

        for (sq in 0..63) {
            val piece = board.pieceAt(sq) ?: continue
            val alg = Square.toAlgebraic(sq)
            val value = when (piece.type) {
                PieceType.QUEEN -> 9
                PieceType.ROOK -> 5
                PieceType.BISHOP -> 3
                PieceType.KNIGHT -> 3
                PieceType.PAWN -> 1
                PieceType.KING -> 0
            }
            val order = when (piece.type) {
                PieceType.KING -> 0
                PieceType.QUEEN -> 1
                PieceType.ROOK -> 2
                PieceType.BISHOP -> 3
                PieceType.KNIGHT -> 4
                PieceType.PAWN -> 5
            }
            val label = when (piece.type) {
                PieceType.KING -> "K$alg"
                PieceType.QUEEN -> "Q$alg"
                PieceType.ROOK -> "R$alg"
                PieceType.BISHOP -> "B$alg"
                PieceType.KNIGHT -> "N$alg"
                PieceType.PAWN -> alg
            }
            if (piece.color == PieceColor.WHITE) {
                whiteMat += value
                if (piece.type == PieceType.PAWN) whitePawns.add(alg) else whiteNonPawns.add(order to label)
            } else {
                blackMat += value
                if (piece.type == PieceType.PAWN) blackPawns.add(alg) else blackNonPawns.add(order to label)
            }
        }

        fun formatSide(nonPawns: MutableList<Pair<Int, String>>, pawns: MutableList<String>): String {
            nonPawns.sortWith(compareBy({ it.first }, { it.second }))
            pawns.sort()
            val parts = nonPawns.map { it.second }.toMutableList()
            if (pawns.isNotEmpty()) {
                parts.add("pawns: ${pawns.joinToString(", ")}")
            }
            return if (parts.isEmpty()) "none" else parts.joinToString(", ")
        }

        val diff = whiteMat - blackMat
        val materialLine = when {
            diff > 0 -> "Material: White is up +$diff points"
            diff < 0 -> "Material: Black is up +${-diff} points"
            else -> "Material: Equal"
        }

        return BoardMaterialSummary(
            whitePieces = formatSide(whiteNonPawns, whitePawns),
            blackPieces = formatSide(blackNonPawns, blackPawns),
            materialLine = materialLine
        )
    }

    internal fun describeAdvantage(eval: EngineEval): String {
        val mate = eval.mate
        if (mate != null) {
            return when {
                mate > 0 -> "White has forced checkmate in $mate"
                mate < 0 -> "Black has forced checkmate in ${abs(mate)}"
                else -> "Checkmate on the board"
            }
        }
        val cp = eval.cp ?: 0
        val display = eval.formatDisplay()
        return when {
            cp >= 300 -> "White is completely winning ($display for White)"
            cp >= 150 -> "White has a clear advantage ($display for White)"
            cp >= 50 -> "White is slightly better ($display for White)"
            cp <= -300 -> "Black is completely winning ($display for Black)"
            cp <= -150 -> "Black has a clear advantage ($display for Black)"
            cp <= -50 -> "Black is slightly better ($display for Black)"
            else -> "The position is roughly equal ($display)"
        }
    }

    internal fun shortSideTag(eval: EngineEval): String {
        val mate = eval.mate
        if (mate != null) {
            return when {
                mate > 0 -> "White mates"
                mate < 0 -> "Black mates"
                else -> "Checkmate"
            }
        }
        val cp = eval.cp ?: 0
        return when {
            cp >= 200 -> "White winning"
            cp >= 50 -> "White better"
            cp <= -200 -> "Black winning"
            cp <= -50 -> "Black better"
            else -> "Equal"
        }
    }

    internal fun formatNumberedPvLine(movesSan: List<String>, sideToMove: PieceColor): String {
        if (movesSan.isEmpty()) return ""
        val sb = StringBuilder()
        var moveNum = 1
        var isWhite = sideToMove == PieceColor.WHITE
        for ((idx, san) in movesSan.withIndex()) {
            if (idx > 0) sb.append(' ')
            if (idx == 0 && !isWhite) {
                sb.append("$moveNum... ").append(san)
                moveNum++
                isWhite = true
            } else if (isWhite) {
                sb.append("$moveNum. ").append(san)
                isWhite = false
            } else {
                sb.append(san)
                moveNum++
                isWhite = true
            }
        }
        return sb.toString()
    }

    private fun formatPct(value: Double): String =
        String.format(java.util.Locale.US, "%.1f%%", value)
}
