package com.tarc1n.fisherman

import com.tarc1n.fisherman.chess.ChessBoard
import com.tarc1n.fisherman.chess.CoachHistoryState
import com.tarc1n.fisherman.chess.PieceColor
import com.tarc1n.fisherman.chess.PieceType
import com.tarc1n.fisherman.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachHistoryTest {

    @Test
    fun playsMainLineUndoRedoAndReset() {
        var state = CoachHistoryState.create(ChessBoard.STARTING_FEN)
        val e4 = ChessBoard.fromFen(state.currentNode.fen).parseSan("e4")
        state = state.playMove(e4)
        val e5 = ChessBoard.fromFen(state.currentNode.fen).parseSan("e5")
        state = state.playMove(e5)

        assertFalse(state.isOnSideline)
        assertEquals(listOf("e4", "e5"), state.moveHistorySanToCurrent())
        assertTrue(state.canUndo)
        assertFalse(state.canRedo)

        state = state.stepBack()
        assertEquals(listOf("e4"), state.moveHistorySanToCurrent())
        assertTrue(state.canRedo)

        state = state.stepForward()
        assertEquals(listOf("e4", "e5"), state.moveHistorySanToCurrent())

        state = state.resetToRoot()
        assertEquals(0, state.currentNode.ply)
        assertEquals(listOf("e4", "e5"), state.activeDisplayLine().mapNotNull { it.moveSan })
    }

    @Test
    fun branchesIntoSidelineWithoutLosingMainLineAndReusesExistingChild() {
        var state = CoachHistoryState.create(ChessBoard.STARTING_FEN)
        state = state.playMove(ChessBoard.fromFen(state.currentNode.fen).parseSan("e4"))
        val afterE4Id = state.currentNodeId
        state = state.playMove(ChessBoard.fromFen(state.currentNode.fen).parseSan("e5"))
        val mainLineE5Id = state.currentNodeId

        // Step back and try a sideline: 1... c5
        state = state.stepBack()
        val c5Move = ChessBoard.fromFen(state.currentNode.fen).parseSan("c5")
        state = state.playMove(c5Move)
        val sidelineC5Id = state.currentNodeId

        assertTrue(state.isOnSideline)
        assertEquals(listOf("e4", "c5"), state.moveHistorySanToCurrent())
        assertEquals(listOf(0, afterE4Id, mainLineE5Id), state.mainLineIds)

        // Playing 1... c5 again from afterE4 reuses the existing node (no duplicate child).
        state = state.stepBack()
        val countBefore = state.nodes.size
        state = state.playMove(c5Move)
        assertEquals(countBefore, state.nodes.size)
        assertEquals(sidelineC5Id, state.currentNodeId)

        // Returning to main line lands back at afterE4 and stepping forward follows e5.
        state = state.returnToMainLine()
        assertEquals(afterE4Id, state.currentNodeId)
        assertFalse(state.isOnSideline)
        state = state.stepForward()
        assertEquals(mainLineE5Id, state.currentNodeId)
        assertEquals("e5", state.currentNode.moveSan)
    }

    @Test
    fun maintainsStablePieceIdsAcrossMovesCapturesCastlingAndPromotion() {
        var state = CoachHistoryState.create(ChessBoard.STARTING_FEN)
        val initialById = state.currentNode.snapshot.pieces.associateBy { it.id }

        // 1. e4: only the e2 pawn changes square; every other piece keeps its exact ID & square.
        val e4 = ChessBoard.fromFen(state.currentNode.fen).parseSan("e4")
        state = state.playMove(e4)
        val afterE4 = state.currentNode.snapshot.pieces.associateBy { it.id }
        val movedPawnId = initialById.values.first { it.square == e4.from }.id
        assertEquals(e4.to, afterE4.getValue(movedPawnId).square)
        for ((id, tp) in initialById) {
            if (id != movedPawnId) {
                assertEquals(tp.square, afterE4.getValue(id).square)
                assertEquals(tp.piece, afterE4.getValue(id).piece)
            }
        }
        assertNull(state.currentNode.snapshot.capture)

        // 1... d5 2. exd5: capture event and capturedByWhite populated; remaining IDs unchanged.
        state = state.playMove(ChessBoard.fromFen(state.currentNode.fen).parseSan("d5"))
        val d5PawnId = state.currentNode.snapshot.pieces.first { it.square == Square.fromAlgebraic("d5") }.id
        state = state.playMove(ChessBoard.fromFen(state.currentNode.fen).parseSan("exd5"))
        val cap = state.currentNode.snapshot.capture
        assertNotNull(cap)
        assertEquals(PieceColor.BLACK, cap!!.piece.color)
        assertEquals(PieceType.PAWN, cap.piece.type)
        assertEquals(PieceColor.WHITE, cap.capturedBy)
        assertEquals(listOf(PieceType.PAWN), state.currentNode.snapshot.capturedByWhite)
        assertNull(state.currentNode.snapshot.pieces.firstOrNull { it.id == d5PawnId })
        assertEquals(
            Square.fromAlgebraic("d5"),
            state.currentNode.snapshot.pieces.first { it.id == movedPawnId }.square
        )

        // Castling preserves king and rook IDs.
        var castleState = CoachHistoryState.create("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        val whiteKingId = castleState.currentNode.snapshot.pieces.first { it.square == Square.fromAlgebraic("e1") }.id
        val h1RookId = castleState.currentNode.snapshot.pieces.first { it.square == Square.fromAlgebraic("h1") }.id
        val blackKingId = castleState.currentNode.snapshot.pieces.first { it.square == Square.fromAlgebraic("e8") }.id
        castleState = castleState.playMove(ChessBoard.fromFen(castleState.currentNode.fen).parseSan("O-O"))
        val afterCastle = castleState.currentNode.snapshot.pieces.associateBy { it.id }
        assertEquals(Square.fromAlgebraic("g1"), afterCastle.getValue(whiteKingId).square)
        assertEquals(Square.fromAlgebraic("f1"), afterCastle.getValue(h1RookId).square)
        assertEquals(Square.fromAlgebraic("e8"), afterCastle.getValue(blackKingId).square)

        // Promotion keeps piece ID and upgrades type; captures are added on top of initially missing pieces.
        var promoState = CoachHistoryState.create("4k2r/6P1/8/8/8/8/8/4K3 w k - 0 1")
        val initialRookMissing = promoState.currentNode.snapshot.capturedByWhite.count { it == PieceType.ROOK }
        val promoPawnId = promoState.currentNode.snapshot.pieces.first { it.square == Square.fromAlgebraic("g7") }.id
        val h8RookId = promoState.currentNode.snapshot.pieces.first { it.square == Square.fromAlgebraic("h8") }.id
        promoState = promoState.playMove(ChessBoard.fromFen(promoState.currentNode.fen).parseSan("gxh8=Q+"))
        val promoted = promoState.currentNode.snapshot.pieces.first { it.id == promoPawnId }
        assertEquals(Square.fromAlgebraic("h8"), promoted.square)
        assertEquals(PieceType.QUEEN, promoted.piece.type)
        assertEquals(PieceColor.WHITE, promoted.piece.color)
        assertNull(promoState.currentNode.snapshot.pieces.firstOrNull { it.id == h8RookId })
        assertEquals(PieceType.ROOK, promoState.currentNode.snapshot.capture?.piece?.type)
        assertEquals(
            initialRookMissing + 1,
            promoState.currentNode.snapshot.capturedByWhite.count { it == PieceType.ROOK }
        )
    }

    @Test
    fun computesAncestorsAndForwardPathAcrossSidelines() {
        var state = CoachHistoryState.create(ChessBoard.STARTING_FEN)
        state = state.playMove(ChessBoard.fromFen(state.currentNode.fen).parseSan("e4"))
        val n1 = state.currentNodeId
        state = state.playMove(ChessBoard.fromFen(state.currentNode.fen).parseSan("e5"))
        val n2 = state.currentNodeId
        state = state.playMove(ChessBoard.fromFen(state.currentNode.fen).parseSan("Nf3"))
        val n3 = state.currentNodeId
        state = state.playMove(ChessBoard.fromFen(state.currentNode.fen).parseSan("Nc6"))
        val n4 = state.currentNodeId
        state = state.playMove(ChessBoard.fromFen(state.currentNode.fen).parseSan("Bb5"))
        val n5 = state.currentNodeId

        assertEquals(listOf(n1, n2, n3, n4), state.forwardPathBetween(0, n4, maxDepth = 4)?.map { it.id })
        assertNull(state.forwardPathBetween(0, n5, maxDepth = 4))
        assertNull(state.forwardPathBetween(n3, n1, maxDepth = 4))
        assertNull(state.forwardPathBetween(n2, n2, maxDepth = 4))

        // Branch from n1 with c5
        state = state.jumpToNode(n1)
        state = state.playMove(ChessBoard.fromFen(state.currentNode.fen).parseSan("c5"))
        val s1 = state.currentNodeId
        assertEquals(setOf(0, n1, s1), state.ancestorIds())
        assertEquals(listOf(s1), state.forwardPathBetween(n1, s1)?.map { it.id })
        assertNull(state.forwardPathBetween(n2, s1))
        assertNull(state.forwardPathBetween(s1, n2))
    }

    @Test
    fun initialSnapshotPopulatesMissingPiecesForMidgameFen() {
        // Starting position has no missing pieces.
        val start = CoachHistoryState.create(ChessBoard.STARTING_FEN).currentNode.snapshot
        assertTrue(start.capturedByWhite.isEmpty())
        assertTrue(start.capturedByBlack.isEmpty())

        // Midgame FEN missing Black queen & 1 knight, White 2 pawns & 1 rook.
        val midFen = "r1b1kbnr/pppppppp/8/8/8/8/PPPPPP2/RNBQKBN1 w Qkq - 0 1"
        val mid = CoachHistoryState.create(midFen).currentNode.snapshot
        assertEquals(listOf(PieceType.QUEEN, PieceType.KNIGHT), mid.capturedByWhite)
        assertEquals(listOf(PieceType.ROOK, PieceType.PAWN, PieceType.PAWN), mid.capturedByBlack)

        // Promoted extra queen should clamp missing count at 0 (never negative).
        val promoFen = "4k3/8/8/8/8/8/8/3QQK2 w - - 0 1"
        val promo = CoachHistoryState.create(promoFen).currentNode.snapshot
        assertFalse(promo.capturedByBlack.contains(PieceType.QUEEN))
    }
}
