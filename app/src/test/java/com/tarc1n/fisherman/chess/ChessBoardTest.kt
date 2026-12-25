package com.tarc1n.fisherman.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessBoardTest {

    @Test
    fun startingPositionHasTwentyLegalMoves() {
        val board = ChessBoard.fromFen(ChessBoard.STARTING_FEN)
        assertEquals(20, board.generateLegalMoves().size)
        assertEquals(ChessBoard.STARTING_FEN, board.toFen())
    }

    @Test
    fun castlingAndEnPassantWorkCorrectly() {
        val epBoard = ChessBoard.fromFen("rnbqkbnr/ppp1pppp/8/3pP3/8/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 2")
        val epMove = epBoard.parseSan("exd6")
        assertTrue(epMove.isEnPassant)
        assertTrue(epMove.isCapture)
        val afterEp = epBoard.applyMove(epMove)
        assertEquals(null, afterEp.pieceAt(Square.fromAlgebraic("d5")!!))
        assertEquals(Piece(PieceColor.WHITE, PieceType.PAWN), afterEp.pieceAt(Square.fromAlgebraic("d6")!!))

        val castleBoard = ChessBoard.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        val ks = castleBoard.parseSan("O-O")
        assertTrue(ks.isCastleKingside)
        val afterKs = castleBoard.applyMove(ks)
        assertEquals(Piece(PieceColor.WHITE, PieceType.KING), afterKs.pieceAt(Square.fromAlgebraic("g1")!!))
        assertEquals(Piece(PieceColor.WHITE, PieceType.ROOK), afterKs.pieceAt(Square.fromAlgebraic("f1")!!))
    }

    @Test
    fun castlingBlockedWhenCrossingAttackedSquare() {
        val board = ChessBoard.fromFen("4r3/8/8/8/8/8/8/R3K2R w KQ - 0 1")
        val legal = board.generateLegalMoves()
        assertFalse("Cannot castle kingside if king is in check", legal.any { it.isCastleKingside })
        assertFalse("Cannot castle queenside if king is in check", legal.any { it.isCastleQueenside })

        val throughCheck = ChessBoard.fromFen("5r2/8/8/8/8/8/8/R3K2R w KQ - 0 1")
        val legal2 = throughCheck.generateLegalMoves()
        assertFalse("Cannot castle through f1 attack", legal2.any { it.isCastleKingside })
        assertTrue("Queenside castling should remain legal", legal2.any { it.isCastleQueenside })
    }

    @Test
    fun promotionAndCheckmateDetected() {
        val promoBoard = ChessBoard.fromFen("7k/P7/8/8/8/8/8/7K w - - 0 1")
        val move = promoBoard.parseSan("a8=Q+")
        assertEquals(PieceType.QUEEN, move.promotion)
        assertEquals("a8=Q+", promoBoard.toSan(move))

        val mateBoard = ChessBoard.fromFen("rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3")
        assertTrue(mateBoard.isCheckmate())
        assertFalse(mateBoard.isStalemate())
    }

    @Test
    fun uciLineConvertsToCleanSan() {
        val board = ChessBoard.fromFen(ChessBoard.STARTING_FEN)
        val san = board.uciLineToSan(listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5"))
        assertEquals(listOf("e4", "e5", "Nf3", "Nc6", "Bb5"), san)

        val parsed = board.parseUci("e2e4")
        assertNotNull(parsed)
    }
}
