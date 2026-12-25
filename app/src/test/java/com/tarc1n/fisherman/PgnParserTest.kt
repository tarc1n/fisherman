package com.tarc1n.fisherman

import com.tarc1n.fisherman.chess.PgnParser
import com.tarc1n.fisherman.data.GameRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PgnParserTest {

    @Test
    fun parsesMorphyOperaGame() {
        val parsed = PgnParser.parse(GameRepository.OPERA_GAME_PGN)
        assertEquals("Paul Morphy", parsed.headers["White"])
        assertEquals("1-0", parsed.result)
        assertEquals(33, parsed.plies.size)
        assertEquals("e4", parsed.plies.first().san)
        assertEquals("Rd8#", parsed.plies.last().san)
        assertTrue(parsed.plies.last().isCheckmate)
    }

    @Test
    fun stripsCommentsVariationsAndNags() {
        val noisy = """
            [Event "Test"]
            [Result "1-0"]

            1. e4 {Best by test} e5 (1... c5 2. Nf3 (2. Nc3 Nc6)) $1 2. Nf3 Nc6 3. Bb5! 1-0
        """.trimIndent()
        val parsed = PgnParser.parse(noisy)
        assertEquals(listOf("e4", "e5", "Nf3", "Nc6", "Bb5"), parsed.plies.map { it.san })
    }

    @Test
    fun supportsCustomStartingFen() {
        val fenPgn = """
            [FEN "4k3/8/8/8/8/8/4P3/4K3 w - - 0 1"]
            1. e4 Kd7 2. e5 1/2-1/2
        """.trimIndent()
        val parsed = PgnParser.parse(fenPgn)
        assertEquals(3, parsed.plies.size)
        assertEquals("e4", parsed.plies[0].san)
        assertEquals("1/2-1/2", parsed.result)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsIllegalMoveInPgn() {
        PgnParser.parse("1. e4 e5 2. Ke5")
    }
}
