package com.tarc1n.fisherman

import com.tarc1n.fisherman.data.AccuracyFlavor
import com.tarc1n.fisherman.data.AnalyzedMove
import com.tarc1n.fisherman.data.EngineEval
import com.tarc1n.fisherman.data.MoveClassification
import com.tarc1n.fisherman.engine.MoveClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveClassifierTest {

    @Test
    fun equalPositionGivesFiftyPercentWin() {
        val win = MoveClassifier.toWhiteWinPercent(EngineEval(cp = 0))
        assertEquals(50.0, win, 0.1)
    }

    @Test
    fun mateScoresMapToExtremes() {
        assertEquals(100.0, MoveClassifier.toWhiteWinPercent(EngineEval(mate = 3)), 0.01)
        assertEquals(0.0, MoveClassifier.toWhiteWinPercent(EngineEval(mate = -2)), 0.01)
        assertEquals(100.0, MoveClassifier.toMoverWinPercent(EngineEval(mate = -2), isWhiteMove = false), 0.01)
    }

    @Test
    fun detectsBestAndBlunderCorrectly() {
        val before = EngineEval(cp = 30, bestMoveUci = "g1f3")
        val afterBest = EngineEval(cp = 35)
        val bestRes = MoveClassifier.classifyMove(
            ply = 12,
            playedUci = "g1f3",
            evalBefore = before,
            evalAfter = afterBest,
            isWhiteMove = true,
            isCheckmate = false
        )
        assertEquals(MoveClassification.BEST, bestRes.classification)
        assertEquals(100.0, bestRes.accuracy, 0.01)

        val afterBlunder = EngineEval(cp = -450)
        val blunderRes = MoveClassifier.classifyMove(
            ply = 12,
            playedUci = "h2h3",
            evalBefore = before,
            evalAfter = afterBlunder,
            isWhiteMove = true,
            isCheckmate = false
        )
        assertEquals(MoveClassification.BLUNDER, blunderRes.classification)
        assertTrue(blunderRes.winLoss > 20.0)
        assertTrue(blunderRes.accuracy < 40.0)
    }

    @Test
    fun detectsWalkingIntoMateAsBlunder() {
        val res = MoveClassifier.classifyMove(
            ply = 20,
            playedUci = "f2f3",
            evalBefore = EngineEval(cp = 0, bestMoveUci = "d2d4"),
            evalAfter = EngineEval(mate = -2),
            isWhiteMove = true,
            isCheckmate = false
        )
        assertEquals(MoveClassification.BLUNDER, res.classification)
    }

    @Test
    fun droppedForcedMateIsNeverExcellentOrGood() {
        val m9ToWinning = MoveClassifier.classifyMove(
            ply = 79,
            playedUci = "g4f6",
            evalBefore = EngineEval(mate = 9, bestMoveUci = "d5d6"),
            evalAfter = EngineEval(cp = 1410),
            isWhiteMove = true,
            isCheckmate = false
        )
        assertEquals(MoveClassification.INACCURACY, m9ToWinning.classification)
        assertTrue(m9ToWinning.accuracy < 80.0)

        val m2ToWinning = MoveClassifier.classifyMove(
            ply = 51,
            playedUci = "g4f6",
            evalBefore = EngineEval(mate = 2, bestMoveUci = "d5d6"),
            evalAfter = EngineEval(cp = 800),
            isWhiteMove = true,
            isCheckmate = false
        )
        assertEquals(MoveClassification.MISTAKE, m2ToWinning.classification)

        val m5ToEqual = MoveClassifier.classifyMove(
            ply = 51,
            playedUci = "g4f6",
            evalBefore = EngineEval(mate = 5, bestMoveUci = "d5d6"),
            evalAfter = EngineEval(cp = 50),
            isWhiteMove = true,
            isCheckmate = false
        )
        assertEquals(MoveClassification.BLUNDER, m5ToEqual.classification)
    }

    @Test
    fun blunderHeavyGameScoresRealisticallyAcrossFlavors() {
        val moves = mutableListOf<AnalyzedMove>()
        fun addPair(idx: Int, wBefore: Int, wAfter: Int, wBest: Boolean = true, bBefore: Int = wAfter, bAfter: Int = wAfter) {
            val wEvalBefore = EngineEval(cp = wBefore, bestMoveUci = if (wBest) "e2e4" else "d2d4")
            val wEvalAfter = EngineEval(cp = wAfter)
            val wCls = MoveClassifier.classifyMove(
                ply = idx * 2 + 1,
                playedUci = "e2e4",
                evalBefore = wEvalBefore,
                evalAfter = wEvalAfter,
                isWhiteMove = true,
                isCheckmate = false
            )
            moves.add(
                AnalyzedMove(
                    ply = idx * 2 + 1, moveNumber = idx + 1, isWhiteMove = true, san = "e4", uci = "e2e4",
                    from = 12, to = 28, fenBefore = "", fenAfter = "",
                    evalBefore = wEvalBefore, evalAfter = wEvalAfter,
                    winPercentBefore = wCls.winPercentBefore, winPercentAfter = wCls.winPercentAfter,
                    winLoss = wCls.winLoss, accuracy = wCls.accuracy, classification = wCls.classification,
                    bestMoveSan = "e4", bestMoveUci = wEvalBefore.bestMoveUci,
                    bestLineSan = emptyList(), refutationLineSan = emptyList(),
                    isCapture = false, isCheck = false, isCheckmate = false
                )
            )
            val bEvalBefore = EngineEval(cp = bBefore, bestMoveUci = "e7e5")
            val bEvalAfter = EngineEval(cp = bAfter)
            val bCls = MoveClassifier.classifyMove(
                ply = idx * 2 + 2,
                playedUci = "e7e5",
                evalBefore = bEvalBefore,
                evalAfter = bEvalAfter,
                isWhiteMove = false,
                isCheckmate = false
            )
            moves.add(
                AnalyzedMove(
                    ply = idx * 2 + 2, moveNumber = idx + 1, isWhiteMove = false, san = "e5", uci = "e7e5",
                    from = 52, to = 36, fenBefore = "", fenAfter = "",
                    evalBefore = bEvalBefore, evalAfter = bEvalAfter,
                    winPercentBefore = bCls.winPercentBefore, winPercentAfter = bCls.winPercentAfter,
                    winLoss = bCls.winLoss, accuracy = bCls.accuracy, classification = bCls.classification,
                    bestMoveSan = "e5", bestMoveUci = "e7e5",
                    bestLineSan = emptyList(), refutationLineSan = emptyList(),
                    isCapture = false, isCheck = false, isCheckmate = false
                )
            )
        }

        // 35 clean White moves + 1 mistake + 4 blunders (~65+ ACPL)
        for (i in 0 until 35) addPair(i, 20, 20, wBest = true)
        addPair(35, 20, -140, wBest = false) // mistake
        addPair(36, 120, -350, wBest = false) // blunder
        addPair(37, 150, -400, wBest = false) // blunder
        addPair(38, 100, -500, wBest = false) // blunder
        addPair(39, 50, -600, wBest = false) // blunder

        val wLichess = MoveClassifier.computePlayerAccuracy(moves, forWhite = true, flavor = AccuracyFlavor.LICHESS)
        val wChessCom = MoveClassifier.computePlayerAccuracy(moves, forWhite = true, flavor = AccuracyFlavor.CHESS_COM)
        val wClassic = MoveClassifier.computePlayerAccuracy(moves, forWhite = true, flavor = AccuracyFlavor.CLASSIC_ACPL)

        assertTrue("Expected Lichess < 80, got $wLichess", wLichess < 80.0)
        assertTrue("Expected Chess.com-style < 80, got $wChessCom", wChessCom < 80.0)
        assertTrue("Expected Classic < 85, got $wClassic", wClassic < 85.0)

        // Black played all best moves -> ~100% across all flavors
        assertTrue(MoveClassifier.computePlayerAccuracy(moves, forWhite = false, flavor = AccuracyFlavor.LICHESS) > 99.0)
        assertTrue(MoveClassifier.computePlayerAccuracy(moves, forWhite = false, flavor = AccuracyFlavor.CHESS_COM) > 99.0)
        assertTrue(MoveClassifier.computePlayerAccuracy(moves, forWhite = false, flavor = AccuracyFlavor.CLASSIC_ACPL) > 99.0)
    }
}
