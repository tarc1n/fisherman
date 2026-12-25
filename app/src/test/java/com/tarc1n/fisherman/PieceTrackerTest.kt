package com.tarc1n.fisherman

import com.tarc1n.fisherman.chess.ChessBoard
import com.tarc1n.fisherman.chess.PgnParser
import com.tarc1n.fisherman.chess.PieceColor
import com.tarc1n.fisherman.chess.PieceTracker
import com.tarc1n.fisherman.chess.PieceType
import com.tarc1n.fisherman.chess.Square
import com.tarc1n.fisherman.data.AnalyzedMove
import com.tarc1n.fisherman.data.EngineEval
import com.tarc1n.fisherman.data.GameRepository
import com.tarc1n.fisherman.data.MoveClassification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PieceTrackerTest {

    private fun toDummyMoves(pgn: String): Pair<String, List<AnalyzedMove>> {
        val parsed = PgnParser.parse(pgn)
        val moves = parsed.plies.map { p ->
            AnalyzedMove(
                ply = p.ply,
                moveNumber = p.moveNumber,
                isWhiteMove = p.isWhiteMove,
                san = p.san,
                uci = p.uci,
                from = p.from,
                to = p.to,
                fenBefore = p.fenBefore,
                fenAfter = p.fenAfter,
                evalBefore = EngineEval(),
                evalAfter = EngineEval(),
                winPercentBefore = 50.0,
                winPercentAfter = 50.0,
                winLoss = 0.0,
                accuracy = 100.0,
                classification = MoveClassification.GOOD,
                bestMoveSan = p.san,
                bestMoveUci = p.uci,
                bestLineSan = emptyList(),
                refutationLineSan = emptyList(),
                isCapture = p.isCapture,
                isCheck = p.isCheck,
                isCheckmate = p.isCheckmate
            )
        }
        return parsed.initialFen to moves
    }

    @Test
    fun normalMoveAndCastlingPreservePieceIds() {
        val pgn = "1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 4. Ba4 Nf6 5. O-O *"
        val (initialFen, moves) = toDummyMoves(pgn)
        val timeline = PieceTracker.buildTimeline(initialFen, moves)

        // Check e2 pawn keeps same ID after 1. e4
        val e2Id = timeline[0].first { it.square == Square.fromAlgebraic("e2")!! }.id
        val e4Piece = timeline[1].first { it.square == Square.fromAlgebraic("e4")!! }
        assertEquals(e2Id, e4Piece.id)

        // Check White king & h1 rook keep their exact IDs after 5. O-O
        val kingIdBefore = timeline[8].first { it.square == Square.fromAlgebraic("e1")!! }.id
        val rookIdBefore = timeline[8].first { it.square == Square.fromAlgebraic("h1")!! }.id
        val afterCastle = timeline[9]
        assertEquals(kingIdBefore, afterCastle.first { it.square == Square.fromAlgebraic("g1")!! }.id)
        assertEquals(rookIdBefore, afterCastle.first { it.square == Square.fromAlgebraic("f1")!! }.id)
    }

    @Test
    fun enPassantRemovesCapturedPawnAndPromotionKeepsId() {
        val epPgn = """
            [FEN "rnbqkbnr/ppp1pppp/8/3pP3/8/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 2"]
            1. exd6 *
        """.trimIndent()
        val (epFen, epMoves) = toDummyMoves(epPgn)
        val epTimeline = PieceTracker.buildTimeline(epFen, epMoves)
        val whitePawnId = epTimeline[0].first { it.square == Square.fromAlgebraic("e5")!! }.id
        val afterEp = epTimeline[1]
        assertEquals(whitePawnId, afterEp.first { it.square == Square.fromAlgebraic("d6")!! }.id)
        assertTrue(afterEp.none { it.square == Square.fromAlgebraic("d5")!! })

        val promoPgn = """
            [FEN "7k/P7/8/8/8/8/8/7K w - - 0 1"]
            1. a8=Q+ *
        """.trimIndent()
        val (promoFen, promoMoves) = toDummyMoves(promoPgn)
        val promoTimeline = PieceTracker.buildTimeline(promoFen, promoMoves)
        val pawnId = promoTimeline[0].first { it.square == Square.fromAlgebraic("a7")!! }.id
        val promoted = promoTimeline[1].first { it.square == Square.fromAlgebraic("a8")!! }
        assertEquals(pawnId, promoted.id)
        assertEquals(PieceType.QUEEN, promoted.piece.type)
        assertEquals(PieceColor.WHITE, promoted.piece.color)
    }

    @Test
    fun operaGameTimelineMatchesFenOnEveryPly() {
        val (initialFen, moves) = toDummyMoves(GameRepository.OPERA_GAME_PGN)
        val timeline = PieceTracker.buildTimeline(initialFen, moves)
        assertEquals(moves.size + 1, timeline.size)

        moves.forEachIndexed { idx, move ->
            val tracked = timeline[idx + 1]
            val board = ChessBoard.fromFen(move.fenAfter)
            val expectedCount = (0..63).count { board.pieceAt(it) != null }
            assertEquals("Piece count mismatch at ply ${move.ply}", expectedCount, tracked.size)
            for (tp in tracked) {
                val expected = board.pieceAt(tp.square)
                assertNotNull("Expected piece at ${Square.toAlgebraic(tp.square)} at ply ${move.ply}", expected)
                assertEquals(expected, tp.piece)
            }
        }
    }

    @Test
    fun incrementalAdvanceMatchesFullTimeline() {
        val (initialFen, moves) = toDummyMoves(GameRepository.OPERA_GAME_PGN)
        val full = PieceTracker.buildTimeline(initialFen, moves)

        var current = PieceTracker.fromFen(initialFen)
        assertEquals(full[0], current)
        moves.forEachIndexed { idx, move ->
            current = PieceTracker.advance(current, move)
            assertEquals("Mismatch at ply ${move.ply}", full[idx + 1], current)
        }
    }
}
