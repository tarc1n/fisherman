package com.tarc1n.fisherman

import com.tarc1n.fisherman.ai.CommentaryStreamTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentaryStreamTrackerTest {

    @Test
    fun tracksSummaryAndMoveMilestonesIncrementally() {
        val step1 = "[SUMMARY]\nWhite seized the initiative early."
        val snap1 = CommentaryStreamTracker.inspect(step1, totalPlies = 20)
        assertTrue(snap1.summaryStarted)
        assertFalse(snap1.summaryDone)
        assertEquals(0, snap1.completedMoves)
        assertEquals(null, snap1.activeMovePly)
        assertTrue(snap1.latestSnippet.contains("seized the initiative"))

        val step2 = """
            [SUMMARY]
            White seized the initiative early.
            [/SUMMARY]
            [MOVE 1]
            Claims the center immediately.
            [/MOVE]
            [MOVE 2]
            Solid reply contesting e4.
            [/MOVE]
            [MOVE 3]
            Develops the knight toward the center
        """.trimIndent()
        val snap2 = CommentaryStreamTracker.inspect(step2, totalPlies = 20)
        assertTrue(snap2.summaryDone)
        assertEquals(2, snap2.completedMoves)
        assertEquals(3, snap2.activeMovePly)
        assertTrue(snap2.latestSnippet.contains("Develops the knight"))
    }
}
