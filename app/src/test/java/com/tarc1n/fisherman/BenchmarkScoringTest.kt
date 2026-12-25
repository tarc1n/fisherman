package com.tarc1n.fisherman

import com.tarc1n.fisherman.engine.StockfishEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BenchmarkScoringTest {

    @Test
    fun recommendsDepthTiersFromElapsedAndNps() {
        assertEquals(18, StockfishEngine.recommendDepth(elapsedMillis = 280L, nps = 1_500_000L).first)
        assertEquals(16, StockfishEngine.recommendDepth(elapsedMillis = 650L, nps = 750_000L).first)
        assertEquals(14, StockfishEngine.recommendDepth(elapsedMillis = 1200L, nps = 350_000L).first)
        assertEquals(12, StockfishEngine.recommendDepth(elapsedMillis = 3200L, nps = 120_000L).first)
    }

    @Test
    fun dynamicNodeBudgetIsPositiveAndMonotonic() {
        var prev = 0L
        for (depth in 10..22) {
            val budget = StockfishEngine.dynamicNodeBudget(depth)
            assertTrue("Budget for depth $depth should be positive", budget > 0L)
            assertTrue("Budget should not decrease from $prev to $budget at depth $depth", budget >= prev)
            prev = budget
        }
    }
}
