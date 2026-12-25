package com.tarc1n.fisherman

import com.tarc1n.fisherman.chess.DetectedImport
import com.tarc1n.fisherman.chess.ImportInputDetector
import com.tarc1n.fisherman.data.GameRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportInputDetectorTest {

    @Test
    fun detectsEmptyAndGarbage() {
        assertEquals(DetectedImport.Empty, ImportInputDetector.detect(""))
        assertEquals(DetectedImport.Empty, ImportInputDetector.detect("   \n\t  "))
        assertEquals(DetectedImport.Invalid, ImportInputDetector.detect("hello world"))
        assertEquals(DetectedImport.Invalid, ImportInputDetector.detect("8/8/8/8/8/8/8/8 w - - 0 1"))
        assertEquals(
            DetectedImport.Invalid,
            ImportInputDetector.detect("P3k3/8/8/8/8/8/8/4K3 w - - 0 1")
        )
    }

    @Test
    fun detectsValidFenFullAndPlacementOnly() {
        val full = ImportInputDetector.detect("4kb1r/p2rqppp/5n2/1B2p1B1/4P3/1Q6/PPP2PPP/2K4R w Kk - 0 14")
        assertTrue(full is DetectedImport.ValidFen)
        assertEquals(
            "4kb1r/p2rqppp/5n2/1B2p1B1/4P3/1Q6/PPP2PPP/2K4R w Kk - 0 14",
            (full as DetectedImport.ValidFen).normalizedFen
        )

        val placementOnly = ImportInputDetector.detect("4k3/8/8/8/8/8/8/4K2R")
        assertTrue(placementOnly is DetectedImport.ValidFen)
        assertEquals(
            "4k3/8/8/8/8/8/8/4K2R w - - 0 1",
            (placementOnly as DetectedImport.ValidFen).normalizedFen
        )
    }

    @Test
    fun detectsValidPgnIncludingOperaGameAndFenHeader() {
        val simple = ImportInputDetector.detect("1. e4 e5 2. Nf3 Nc6 3. Bb5")
        assertTrue(simple is DetectedImport.ValidPgn)

        val opera = ImportInputDetector.detect(GameRepository.OPERA_GAME_PGN)
        assertTrue(opera is DetectedImport.ValidPgn)

        val withFen = ImportInputDetector.detect(
            """
            [SetUp "1"]
            [FEN "4k3/8/8/8/8/8/4R3/4K3 w - - 0 1"]

            1. Kd2+ Kd7 2. Re3
            """.trimIndent()
        )
        assertTrue(withFen is DetectedImport.ValidPgn)
    }
}
