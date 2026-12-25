package com.tarc1n.fisherman

import com.tarc1n.fisherman.chess.CapturedPieceEvent
import com.tarc1n.fisherman.chess.Piece
import com.tarc1n.fisherman.chess.PieceColor
import com.tarc1n.fisherman.chess.PieceTracker
import com.tarc1n.fisherman.chess.PieceType
import com.tarc1n.fisherman.chess.Square
import com.tarc1n.fisherman.data.AnalyzedMove
import com.tarc1n.fisherman.data.EngineEval
import com.tarc1n.fisherman.data.MoveClassification
import com.tarc1n.fisherman.ui.components.CaptureFlightItem
import com.tarc1n.fisherman.ui.components.CapturedTrayLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PieceTrackerCaptureTest {

    private fun move(
        ply: Int,
        isWhite: Boolean,
        fromAlg: String,
        toAlg: String,
        uci: String = fromAlg + toAlg,
        san: String = uci
    ) = AnalyzedMove(
        ply = ply,
        moveNumber = (ply + 1) / 2,
        isWhiteMove = isWhite,
        san = san,
        uci = uci,
        from = Square.fromAlgebraic(fromAlg)!!,
        to = Square.fromAlgebraic(toAlg)!!,
        fenBefore = "",
        fenAfter = "",
        evalBefore = EngineEval(cp = 0),
        evalAfter = EngineEval(cp = 0),
        winPercentBefore = 50.0,
        winPercentAfter = 50.0,
        winLoss = 0.0,
        accuracy = 100.0,
        classification = MoveClassification.BEST,
        bestMoveSan = san,
        bestMoveUci = uci,
        bestLineSan = emptyList(),
        refutationLineSan = emptyList(),
        isCapture = false,
        isCheck = false,
        isCheckmate = false
    )

    @Test
    fun normalCaptureAndEqualTradeKeepOptionBListsAndZeroAdvantage() {
        val start = PieceTracker.initialSnapshot("rnbqkbnr/ppp1pppp/8/3p4/2P5/8/PP1PPPPP/RNBQKBNR w KQkq - 0 2")
        assertEquals(0, start.whiteMaterialAdvantage)
        assertNull(start.capture)

        // 2. cxd5
        val afterWhiteCapture = PieceTracker.advanceSnapshot(start, move(3, true, "c4", "d5", san = "cxd5"))
        val ev1 = afterWhiteCapture.capture
        assertNotNull(ev1)
        assertEquals(PieceType.PAWN, ev1!!.piece.type)
        assertEquals(PieceColor.BLACK, ev1.piece.color)
        assertEquals(Square.fromAlgebraic("d5"), ev1.square)
        assertEquals(PieceColor.WHITE, ev1.capturedBy)
        assertEquals(listOf(PieceType.PAWN), afterWhiteCapture.capturedByWhite)
        assertEquals(emptyList<PieceType>(), afterWhiteCapture.capturedByBlack)
        assertEquals(1, afterWhiteCapture.whiteMaterialAdvantage)

        // 2... exd5 (equal trade — both captured pawns stay in Option B)
        val start2 = PieceTracker.initialSnapshot("rnbqkbnr/ppp2ppp/8/3Pp3/8/8/PP1PPPPP/RNBQKBNR b KQkq - 0 2")
            .copy(capturedByWhite = afterWhiteCapture.capturedByWhite)
        val afterBlackRecapture = PieceTracker.advanceSnapshot(start2, move(4, false, "e5", "d5", san = "exd5"))
        val ev2 = afterBlackRecapture.capture
        assertNotNull(ev2)
        assertEquals(PieceType.PAWN, ev2!!.piece.type)
        assertEquals(PieceColor.WHITE, ev2.piece.color)
        assertEquals(PieceColor.BLACK, ev2.capturedBy)
        assertEquals(listOf(PieceType.PAWN), afterBlackRecapture.capturedByWhite)
        assertEquals(listOf(PieceType.PAWN), afterBlackRecapture.capturedByBlack)
        assertEquals(0, afterBlackRecapture.whiteMaterialAdvantage)
    }

    @Test
    fun enPassantCapturesAdjacentPawnSquare() {
        val fen = "rnbqkbnr/ppp1pppp/8/3Pp3/8/8/PPP1PPPP/RNBQKBNR w KQkq e6 0 2"
        val start = PieceTracker.initialSnapshot(fen)
        val afterEp = PieceTracker.advanceSnapshot(start, move(3, true, "d5", "e6", san = "dxe6"))
        val ev = afterEp.capture
        assertNotNull(ev)
        assertEquals(PieceType.PAWN, ev!!.piece.type)
        assertEquals(PieceColor.BLACK, ev.piece.color)
        assertEquals(Square.fromAlgebraic("e5"), ev.square)
        assertEquals(PieceColor.WHITE, ev.capturedBy)
        assertEquals(listOf(PieceType.PAWN), afterEp.capturedByWhite)
        assertEquals(1, afterEp.whiteMaterialAdvantage)
    }

    @Test
    fun capturedListsAreSortedQueenRookBishopKnightPawn() {
        val fen = "3rkbnr/8/8/8/4q3/8/8/R3K3 w - - 0 1"
        val start = PieceTracker.initialSnapshot(fen)
        val s1 = PieceTracker.advanceSnapshot(start, move(1, true, "a1", "a8", san = "Ra8"))
        // White captures pawn, knight, bishop, rook, queen in reverse order
        val customFen = "4k3/8/8/p1n1b1r1/q7/8/8/R3K3 w - - 0 1"
        val snap0 = PieceTracker.initialSnapshot(customFen)
        val snap1 = PieceTracker.advanceSnapshot(
            snap0.copy(capturedByWhite = listOf(PieceType.PAWN, PieceType.KNIGHT, PieceType.BISHOP, PieceType.ROOK)),
            move(1, true, "a1", "a4", san = "Rxa4")
        )
        assertEquals(
            listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT, PieceType.PAWN),
            snap1.capturedByWhite
        )
        assertNull(s1.capture)
    }

    @Test
    fun promotionIncreasesMaterialAdvantageByEight() {
        val fen = "4k3/P7/8/8/8/8/8/4K3 w - - 0 1"
        val start = PieceTracker.initialSnapshot(fen)
        assertEquals(1, start.whiteMaterialAdvantage)

        val afterPromo = PieceTracker.advanceSnapshot(
            start,
            move(1, true, "a7", "a8", uci = "a7a8q", san = "a8=Q")
        )
        assertNull(afterPromo.capture)
        assertEquals(9, afterPromo.whiteMaterialAdvantage)
        assertEquals(start.capturedByWhite, afterPromo.capturedByWhite)
    }

    @Test
    fun whiteTrayLayoutInsertsHigherPriorityAtLeftAndShiftsExistingPawn() {
        val before = CapturedTrayLayout.computeStripLayout(
            orderedPieces = listOf(PieceType.PAWN),
            assignOrdinalsRightToLeft = false
        )
        assertEquals(20f, before.totalWidthDp, 0.01f)
        assertEquals(0, before.slots[0].ordinal)
        assertEquals(0f, before.slots[0].offsetXDp, 0.01f)

        val afterRook = CapturedTrayLayout.computeStripLayout(
            orderedPieces = listOf(PieceType.ROOK, PieceType.PAWN),
            assignOrdinalsRightToLeft = false
        )
        assertEquals(0, CapturedTrayLayout.insertionSlotIndex(listOf(PieceType.ROOK, PieceType.PAWN), PieceType.ROOK, false))
        assertEquals(0f, afterRook.slots[0].offsetXDp, 0.01f)
        assertEquals(PieceType.PAWN, afterRook.slots[1].type)
        assertEquals(0, afterRook.slots[1].ordinal)
        assertEquals(22f, afterRook.slots[1].offsetXDp, 0.01f)
        assertEquals(42f, afterRook.totalWidthDp, 0.01f)

        val twoPawns = listOf(PieceType.PAWN, PieceType.PAWN)
        val afterSecondPawn = CapturedTrayLayout.computeStripLayout(twoPawns, assignOrdinalsRightToLeft = false)
        assertEquals(1, CapturedTrayLayout.insertionSlotIndex(twoPawns, PieceType.PAWN, false))
        assertEquals(0, afterSecondPawn.slots[0].ordinal)
        assertEquals(1, afterSecondPawn.slots[1].ordinal)
        assertEquals(0f, afterSecondPawn.slots[0].offsetXDp, 0.01f)
        assertEquals(8f, afterSecondPawn.slots[1].offsetXDp, 0.01f)
    }

    @Test
    fun blackMirroredTrayLayoutAnchorsOuterRightAndCompactsAtNinePieces() {
        val mirroredRookPawn = listOf(PieceType.PAWN, PieceType.ROOK)
        val layout = CapturedTrayLayout.computeStripLayout(mirroredRookPawn, assignOrdinalsRightToLeft = true)
        assertEquals(1, CapturedTrayLayout.insertionSlotIndex(mirroredRookPawn, PieceType.ROOK, true))
        assertEquals(22f, layout.slots[1].offsetXDp, 0.01f)
        assertEquals(0, layout.slots[0].ordinal)

        val twoPawns = listOf(PieceType.PAWN, PieceType.PAWN)
        val pawnLayout = CapturedTrayLayout.computeStripLayout(twoPawns, assignOrdinalsRightToLeft = true)
        assertEquals(0, CapturedTrayLayout.insertionSlotIndex(twoPawns, PieceType.PAWN, true))
        assertEquals(1, pawnLayout.slots[0].ordinal)
        assertEquals(0, pawnLayout.slots[1].ordinal)

        val ninePawns = List(9) { PieceType.PAWN }
        val compact = CapturedTrayLayout.computeStripLayout(ninePawns, assignOrdinalsRightToLeft = false)
        assertEquals(5f, compact.slots[1].offsetXDp - compact.slots[0].offsetXDp, 0.01f)
        assertEquals(60f, compact.totalWidthDp, 0.01f)
    }

    @Test
    fun concurrentMultiFlightHelpersAssignDistinctSlotsAndHoldCounts() {
        val list = listOf(PieceType.ROOK, PieceType.PAWN, PieceType.PAWN, PieceType.PAWN)
        val afterHold = CapturedTrayLayout.removePiecesByCounts(
            list,
            mapOf(PieceType.PAWN to 2, PieceType.ROOK to 1)
        )
        assertEquals(listOf(PieceType.PAWN), afterHold)

        val f1 = CaptureFlightItem(
            id = 1L,
            event = CapturedPieceEvent(2, Piece(PieceColor.BLACK, PieceType.PAWN), 20, PieceColor.WHITE),
            direction = -1f
        )
        val f2 = CaptureFlightItem(
            id = 2L,
            event = CapturedPieceEvent(4, Piece(PieceColor.BLACK, PieceType.PAWN), 21, PieceColor.WHITE),
            direction = 1f
        )
        val f3 = CaptureFlightItem(
            id = 3L,
            event = CapturedPieceEvent(6, Piece(PieceColor.BLACK, PieceType.ROOK), 56, PieceColor.WHITE),
            direction = 1f
        )
        val whiteTargets = CapturedTrayLayout.assignTargetSlotIndices(
            orderedPieces = list,
            activeFlightsForSide = listOf(f1, f2, f3),
            isBlackMirrored = false
        )
        assertEquals(2, whiteTargets[1L])
        assertEquals(3, whiteTargets[2L])
        assertEquals(0, whiteTargets[3L])

        val whiteHidden = CapturedTrayLayout.computeHiddenIndices(
            orderedPieces = list,
            phase2Counts = mapOf(PieceType.PAWN to 2, PieceType.ROOK to 1),
            isBlackMirrored = false
        )
        assertEquals(setOf(0, 2, 3), whiteHidden)

        // Black mirrored: P P P R
        val blackList = listOf(PieceType.PAWN, PieceType.PAWN, PieceType.PAWN, PieceType.ROOK)
        val bf1 = f1.copy(event = f1.event.copy(capturedBy = PieceColor.BLACK))
        val bf2 = f2.copy(event = f2.event.copy(capturedBy = PieceColor.BLACK))
        val bf3 = f3.copy(event = f3.event.copy(capturedBy = PieceColor.BLACK))
        val blackTargets = CapturedTrayLayout.assignTargetSlotIndices(
            orderedPieces = blackList,
            activeFlightsForSide = listOf(bf1, bf2, bf3),
            isBlackMirrored = true
        )
        assertEquals(1, blackTargets[1L])
        assertEquals(0, blackTargets[2L])
        assertEquals(3, blackTargets[3L])

        val blackHidden = CapturedTrayLayout.computeHiddenIndices(
            orderedPieces = blackList,
            phase2Counts = mapOf(PieceType.PAWN to 2, PieceType.ROOK to 1),
            isBlackMirrored = true
        )
        assertEquals(setOf(0, 1, 3), blackHidden)
    }
}
