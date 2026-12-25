package com.tarc1n.fisherman

import com.tarc1n.fisherman.data.AnalyzedMove
import com.tarc1n.fisherman.data.EngineEval
import com.tarc1n.fisherman.data.MoveClassification
import com.tarc1n.fisherman.data.PlaybackSpeed
import com.tarc1n.fisherman.engine.PlaybackTiming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackTimingTest {

    private fun fakeMove(
        commentary: String = "",
        classification: MoveClassification = MoveClassification.BEST
    ) = AnalyzedMove(
        ply = 1,
        moveNumber = 1,
        isWhiteMove = true,
        san = "e4",
        uci = "e2e4",
        from = 12,
        to = 28,
        fenBefore = "",
        fenAfter = "",
        evalBefore = EngineEval(cp = 20),
        evalAfter = EngineEval(cp = 20),
        winPercentBefore = 51.0,
        winPercentAfter = 51.0,
        winLoss = 0.0,
        accuracy = 100.0,
        classification = classification,
        bestMoveSan = "e4",
        bestMoveUci = "e2e4",
        bestLineSan = emptyList(),
        refutationLineSan = emptyList(),
        isCapture = false,
        isCheck = false,
        isCheckmate = false,
        aiCommentary = commentary
    )

    @Test
    fun fixedModeAndBlankCommentaryScaleBySpeed() {
        val commented = fakeMove("A clear central advance that fights for control of the game.")
        assertEquals(1_250L, PlaybackTiming.computeDwellMillis(commented, false, PlaybackSpeed.DEFAULT))
        assertEquals(1_667L, PlaybackTiming.computeDwellMillis(commented, false, PlaybackSpeed.SLOWER))
        assertEquals(833L, PlaybackTiming.computeDwellMillis(commented, false, PlaybackSpeed.FASTER))

        val blank = fakeMove("   ")
        assertEquals(1_250L, PlaybackTiming.computeDwellMillis(blank, true, PlaybackSpeed.DEFAULT))
        assertEquals(1_667L, PlaybackTiming.computeDwellMillis(blank, true, PlaybackSpeed.SLOWER))
        assertEquals(833L, PlaybackTiming.computeDwellMillis(blank, true, PlaybackSpeed.FASTER))
        assertEquals(1_250L, PlaybackTiming.computeDwellMillis(null, true, PlaybackSpeed.DEFAULT))
    }

    @Test
    fun longerCommentaryGetsLongerDwellThanShortOneLiner() {
        val shortNote = fakeMove("Solid move.")
        val longNote = fakeMove(
            "This prophylactic maneuver stops the opponent from opening the kingside while preparing a slow central expansion over the next few turns."
        )
        val shortMs = PlaybackTiming.computeDwellMillis(shortNote, true, PlaybackSpeed.DEFAULT)
        val longMs = PlaybackTiming.computeDwellMillis(longNote, true, PlaybackSpeed.DEFAULT)
        assertTrue("Expected $longMs > $shortMs", longMs > shortMs)
    }

    @Test
    fun longerAgglutinativeTurkishWordsTakeMoreTime() {
        val english = fakeMove("good move here now play")
        val turkish = fakeMove("geliştiremeyeceğimiz konumlandırılmış hesaplamalarından savuşturulamayan")
        val enMs = PlaybackTiming.computeDwellMillis(english, true, PlaybackSpeed.DEFAULT)
        val trMs = PlaybackTiming.computeDwellMillis(turkish, true, PlaybackSpeed.DEFAULT)
        assertTrue("Expected Turkish $trMs > English $enMs", trMs > enMs)
    }

    @Test
    fun chessSanTokensAddOverheadOverPlainShortWords() {
        val plain = fakeMove("go to be on if")
        val withSan = fakeMove("Bxd7+ Nf6 O-O e4 Qb3")
        val plainMs = PlaybackTiming.computeDwellMillis(plain, true, PlaybackSpeed.DEFAULT)
        val sanMs = PlaybackTiming.computeDwellMillis(withSan, true, PlaybackSpeed.DEFAULT)
        assertTrue("Expected SAN $sanMs > plain $plainMs", sanMs > plainMs)
    }

    @Test
    fun mistakeAndBlunderAddBonusOverBestMove() {
        val note = "Drops control of the center after ignoring the pin."
        val bestMs = PlaybackTiming.computeDwellMillis(fakeMove(note, MoveClassification.BEST), true, PlaybackSpeed.DEFAULT)
        val mistakeMs = PlaybackTiming.computeDwellMillis(fakeMove(note, MoveClassification.MISTAKE), true, PlaybackSpeed.DEFAULT)
        val blunderMs = PlaybackTiming.computeDwellMillis(fakeMove(note, MoveClassification.BLUNDER), true, PlaybackSpeed.DEFAULT)
        assertEquals(bestMs + 500L, mistakeMs)
        assertEquals(bestMs + 500L, blunderMs)
    }

    @Test
    fun moveNumbersDoNotTriggerSentencePausesAndClampsHold() {
        val withNum = fakeMove("14. develops the piece")
        val withoutNum = fakeMove("develops the piece")
        val withNumMs = PlaybackTiming.computeDwellMillis(withNum, true, PlaybackSpeed.DEFAULT)
        val withoutNumMs = PlaybackTiming.computeDwellMillis(withoutNum, true, PlaybackSpeed.DEFAULT)
        assertEquals(withoutNumMs, withNumMs)

        val tinyMs = PlaybackTiming.computeDwellMillis(fakeMove("Ok"), true, PlaybackSpeed.DEFAULT)
        assertEquals(PlaybackTiming.MIN_DYNAMIC_MS, tinyMs)

        val hugeText = List(120) { "strategic" }.joinToString(" ") + "."
        val hugeMs = PlaybackTiming.computeDwellMillis(fakeMove(hugeText), true, PlaybackSpeed.DEFAULT)
        assertEquals(PlaybackTiming.MAX_DYNAMIC_MS, hugeMs)

        val hugeFaster = PlaybackTiming.computeDwellMillis(fakeMove(hugeText), true, PlaybackSpeed.FASTER)
        val hugeSlower = PlaybackTiming.computeDwellMillis(fakeMove(hugeText), true, PlaybackSpeed.SLOWER)
        assertEquals(6_333L, hugeFaster)
        assertEquals(12_667L, hugeSlower)
    }
}
