package com.tarc1n.fisherman

import com.tarc1n.fisherman.ai.CommentaryDumpParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentaryDumpParserTest {

    @Test
    fun parsesTaggedSummaryAndAllMoves() {
        val dump = """
            ```text
            [SUMMARY]
            White dominated the center and converted after Black hung a rook on move 12.
            [/SUMMARY]

            [MOVE 1]
            Classic opening move seizing the center.
            [/MOVE]

            [MOVE 2]
            Solid reply contesting e4 immediately.
            [/MOVE]

            [MOVE 12]
            This blunders the exchange because Rxd7 wins cleanly. Better was Be7, keeping the position solid.
            [/MOVE]
            ```
        """.trimIndent()

        val parsed = CommentaryDumpParser.parse(dump)
        assertTrue(parsed.summary.contains("dominated the center"))
        assertEquals(3, parsed.moveComments.size)
        assertEquals("Classic opening move seizing the center.", parsed.moveComments[1])
        assertEquals("Solid reply contesting e4 immediately.", parsed.moveComments[2])
        assertTrue(parsed.moveComments[12]!!.contains("Better was Be7"))
    }

    @Test
    fun parsesFallbackWithoutClosingMoveTags() {
        val loose = """
            [SUMMARY]
            Sharp tactical fight.
            [/SUMMARY]

            **MOVE 1:** Strong central pawn push.
            **MOVE 2:** Equalizes the center.
        """.trimIndent()

        val parsed = CommentaryDumpParser.parse(loose)
        assertEquals("Sharp tactical fight.", parsed.summary)
        assertEquals(2, parsed.moveComments.size)
        assertEquals("Strong central pawn push.", parsed.moveComments[1])
        assertEquals("Equalizes the center.", parsed.moveComments[2])
    }
}
