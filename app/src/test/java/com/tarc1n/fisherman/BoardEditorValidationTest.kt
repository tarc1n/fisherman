package com.tarc1n.fisherman

import com.tarc1n.fisherman.chess.ChessBoard
import com.tarc1n.fisherman.chess.FenValidationError
import com.tarc1n.fisherman.chess.Piece
import com.tarc1n.fisherman.chess.PieceColor
import com.tarc1n.fisherman.chess.PieceType
import com.tarc1n.fisherman.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardEditorValidationTest {

    @Test
    fun startingPositionIsValid() {
        val board = ChessBoard.fromFen(ChessBoard.STARTING_FEN)
        val res = ChessBoard.validatePosition(board.boardSnapshot(), PieceColor.WHITE)
        assertTrue(res.isValid)
        assertNull(res.error)
    }

    @Test
    fun detectsMissingAndDuplicateKings() {
        val empty = List<Piece?>(64) { null }
        assertEquals(
            FenValidationError.MISSING_WHITE_KING,
            ChessBoard.validatePosition(empty, PieceColor.WHITE).error
        )

        val onlyWhiteKing = empty.toMutableList().apply {
            this[Square.of(4, 0)] = Piece(PieceColor.WHITE, PieceType.KING)
        }
        assertEquals(
            FenValidationError.MISSING_BLACK_KING,
            ChessBoard.validatePosition(onlyWhiteKing, PieceColor.WHITE).error
        )

        val twoWhiteKings = onlyWhiteKing.toMutableList().apply {
            this[Square.of(3, 0)] = Piece(PieceColor.WHITE, PieceType.KING)
            this[Square.of(4, 7)] = Piece(PieceColor.BLACK, PieceType.KING)
        }
        assertEquals(
            FenValidationError.MULTIPLE_WHITE_KINGS,
            ChessBoard.validatePosition(twoWhiteKings, PieceColor.WHITE).error
        )
    }

    @Test
    fun detectsPawnOnBackRankAndOpponentInCheck() {
        val pawnRank1 = List<Piece?>(64) { null }.toMutableList().apply {
            this[Square.of(4, 0)] = Piece(PieceColor.WHITE, PieceType.KING)
            this[Square.of(4, 7)] = Piece(PieceColor.BLACK, PieceType.KING)
            this[Square.of(0, 0)] = Piece(PieceColor.WHITE, PieceType.PAWN)
        }
        assertEquals(
            FenValidationError.PAWN_ON_BACK_RANK,
            ChessBoard.validatePosition(pawnRank1, PieceColor.WHITE).error
        )

        // White queen attacking Black king, yet it's White to move (invalid).
        val opponentInCheck = List<Piece?>(64) { null }.toMutableList().apply {
            this[Square.of(4, 0)] = Piece(PieceColor.WHITE, PieceType.KING)
            this[Square.of(4, 7)] = Piece(PieceColor.BLACK, PieceType.KING)
            this[Square.of(4, 5)] = Piece(PieceColor.WHITE, PieceType.QUEEN)
        }
        assertEquals(
            FenValidationError.OPPONENT_IN_CHECK,
            ChessBoard.validatePosition(opponentInCheck, PieceColor.WHITE).error
        )
        // Same position IS legal when Black is to move.
        assertTrue(ChessBoard.validatePosition(opponentInCheck, PieceColor.BLACK).isValid)
    }

    @Test
    fun buildFenSanitizesImpossibleCastlingFlags() {
        val squares = List<Piece?>(64) { null }.toMutableList().apply {
            this[Square.of(4, 0)] = Piece(PieceColor.WHITE, PieceType.KING)
            this[Square.of(7, 0)] = Piece(PieceColor.WHITE, PieceType.ROOK)
            this[Square.of(4, 7)] = Piece(PieceColor.BLACK, PieceType.KING)
            // Missing a1, a8, h8 rooks
        }
        val fen = ChessBoard.buildFen(
            squares = squares,
            sideToMove = PieceColor.WHITE,
            castleWK = true,
            castleWQ = true,
            castleBK = true,
            castleBQ = true
        )
        assertEquals("4k3/8/8/8/8/8/8/4K2R w K - 0 1", fen)
    }

    @Test
    fun parseFlexibleFenAcceptsPlacementOnlyAndRejectsGarbage() {
        val placementOnly = ChessBoard.parseFlexibleFen("4k3/8/8/8/8/8/8/4K2R")
        assertNotNull(placementOnly)
        assertEquals(PieceColor.WHITE, placementOnly!!.sideToMove)
        assertEquals("4k3/8/8/8/8/8/8/4K2R w - - 0 1", placementOnly.toFen())

        assertNull(ChessBoard.parseFlexibleFen(""))
        assertNull(ChessBoard.parseFlexibleFen("not a fen"))
    }
}
