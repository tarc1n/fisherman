package com.tarc1n.fisherman.engine

import com.tarc1n.fisherman.data.AccuracyFlavor
import com.tarc1n.fisherman.data.AnalyzedMove
import com.tarc1n.fisherman.data.EngineEval
import com.tarc1n.fisherman.data.MoveClassification
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Multi-flavor win-probability evaluation, move classification, and accuracy calculator.
 * Expects [EngineEval] values normalized to White's perspective.
 */
object MoveClassifier {

    /**
     * Converts a White-perspective [EngineEval] to White's expected winning percentage [0.0..100.0].
     */
    fun toWhiteWinPercent(eval: EngineEval): Double {
        eval.mate?.let { m ->
            return when {
                m > 0 -> 100.0
                m < 0 -> 0.0
                else -> 50.0
            }
        }
        val cp = (eval.cp ?: 0).coerceIn(-2000, 2000)
        return (50.0 + 50.0 * (2.0 / (1.0 + exp(-0.00368208 * cp)) - 1.0)).coerceIn(0.0, 100.0)
    }

    fun toMoverWinPercent(eval: EngineEval, isWhiteMove: Boolean): Double {
        val whiteWin = toWhiteWinPercent(eval)
        return if (isWhiteMove) whiteWin else 100.0 - whiteWin
    }

    /**
     * Lichess-style per-move accuracy [0.0..100.0] from mover win% before and after the move.
     */
    fun computeMoveAccuracy(moverWinBefore: Double, moverWinAfter: Double): Double {
        val winLoss = max(0.0, moverWinBefore - moverWinAfter)
        val raw = 103.1668 * exp(-0.04354 * winLoss) - 3.1669
        return raw.coerceIn(0.0, 100.0)
    }

    fun computeMoveAccuracyFromLoss(winLoss: Double): Double {
        val clampedLoss = max(0.0, winLoss)
        val raw = 103.1668 * exp(-0.04354 * clampedLoss) - 3.1669
        return raw.coerceIn(0.0, 100.0)
    }

    /**
     * Legacy helper using 50% mean + 50% harmonic mean so blunders pull accuracy down realistically.
     */
    fun computePlayerAccuracy(moveAccuracies: List<Double>): Double {
        if (moveAccuracies.isEmpty()) return 0.0
        val mean = moveAccuracies.average()
        val harmonic = moveAccuracies.size / moveAccuracies.sumOf { 1.0 / it.coerceAtLeast(1.0) }
        return ((mean + harmonic) / 2.0).coerceIn(0.0, 100.0)
    }

    /**
     * Computes a player's game accuracy using the selected [AccuracyFlavor].
     */
    fun computePlayerAccuracy(
        moves: List<AnalyzedMove>,
        forWhite: Boolean,
        flavor: AccuracyFlavor = AccuracyFlavor.LICHESS
    ): Double {
        if (moves.isEmpty()) return 0.0
        val playerMoves = moves.filter { it.isWhiteMove == forWhite }
        if (playerMoves.isEmpty()) return 0.0

        return when (flavor) {
            AccuracyFlavor.LICHESS -> computeLichessAccuracy(moves, forWhite)
            AccuracyFlavor.CHESS_COM -> computeChessComStyleAccuracy(playerMoves)
            AccuracyFlavor.CLASSIC_ACPL -> computeClassicAcplAccuracy(playerMoves, forWhite)
        }
    }

    private fun computeLichessAccuracy(moves: List<AnalyzedMove>, forWhite: Boolean): Double {
        val winPercents = ArrayList<Double>(moves.size + 1)
        winPercents.add(toWhiteWinPercent(moves.first().evalBefore))
        moves.forEach { winPercents.add(toWhiteWinPercent(it.evalAfter)) }

        val windowSize = (moves.size / 10).coerceIn(2, 8).coerceAtMost(winPercents.size)
        var weightedSum = 0.0
        var weightTotal = 0.0
        var harmonicDenom = 0.0
        var count = 0

        for (i in moves.indices) {
            val m = moves[i]
            if (m.isWhiteMove != forWhite) continue

            val end = (i + 1).coerceAtLeast(windowSize).coerceAtMost(winPercents.size)
            val start = (end - windowSize).coerceAtLeast(0)
            val stdDev = populationStdDev(winPercents, start, end)
            val weight = stdDev.coerceIn(0.5, 12.0)

            val moveAcc = m.accuracy.coerceIn(0.0, 100.0)
            weightedSum += moveAcc * weight
            weightTotal += weight
            harmonicDenom += 1.0 / moveAcc.coerceAtLeast(1.0)
            count++
        }

        if (count == 0 || weightTotal <= 0.0) return 0.0
        val weightedMean = weightedSum / weightTotal
        val harmonicMean = count / harmonicDenom
        return ((weightedMean + harmonicMean) / 2.0).coerceIn(0.0, 100.0)
    }

    private fun computeChessComStyleAccuracy(playerMoves: List<AnalyzedMove>): Double {
        var weightedSum = 0.0
        var weightTotal = 0.0
        var harmonicDenom = 0.0

        for (m in playerMoves) {
            val closenessWeight = 1.0 + 1.5 * (1.0 - abs(m.winPercentBefore - 50.0) / 50.0)
            val isTopMove = m.classification == MoveClassification.BEST ||
                m.classification == MoveClassification.GREAT ||
                m.isCheckmate
            val moveAcc = if (isTopMove) {
                100.0
            } else {
                val loss = effectiveWinLossForMove(m)
                (103.5 * exp(-0.048 * loss) - 3.5).coerceIn(0.0, 100.0)
            }
            weightedSum += moveAcc * closenessWeight
            weightTotal += closenessWeight
            harmonicDenom += 1.0 / moveAcc.coerceAtLeast(2.0)
        }

        if (weightTotal <= 0.0) return 0.0
        val weightedMean = weightedSum / weightTotal
        val harmonicMean = playerMoves.size / harmonicDenom
        return (0.65 * weightedMean + 0.35 * harmonicMean).coerceIn(0.0, 100.0)
    }

    private fun computeClassicAcplAccuracy(playerMoves: List<AnalyzedMove>, forWhite: Boolean): Double {
        val totalLoss = playerMoves.sumOf { move ->
            val before = move.evalBefore.cp?.coerceIn(-1000, 1000)
                ?: move.evalBefore.mate?.let { if (it > 0) 1000 else -1000 }
                ?: 0
            val after = move.evalAfter.cp?.coerceIn(-1000, 1000)
                ?: move.evalAfter.mate?.let { if (it > 0) 1000 else -1000 }
                ?: 0
            if (forWhite) (before - after).coerceAtLeast(0) else (after - before).coerceAtLeast(0)
        }
        val acpl = totalLoss.toDouble() / playerMoves.size
        return (100.0 * exp(-0.0055 * acpl)).coerceIn(0.0, 100.0)
    }

    private fun effectiveWinLossForMove(move: AnalyzedMove): Double {
        val moverHadMate = (move.evalBefore.mate ?: 0).let { if (move.isWhiteMove) it > 0 else it < 0 }
        val moverStillHasMate = (move.evalAfter.mate ?: 0).let { if (move.isWhiteMove) it > 0 else it < 0 }
        if (moverHadMate && !moverStillHasMate) {
            val mateMoves = move.evalBefore.mate?.let { abs(it) }
            val floor = if (mateMoves != null && mateMoves <= 3) 10.0 else 6.0
            return max(move.winLoss, floor)
        }
        return max(0.0, move.winLoss)
    }

    private fun populationStdDev(values: List<Double>, start: Int, end: Int): Double {
        val n = end - start
        if (n <= 1) return 0.0
        var sum = 0.0
        for (i in start until end) sum += values[i]
        val mean = sum / n
        var varianceSum = 0.0
        for (i in start until end) {
            val d = values[i] - mean
            varianceSum += d * d
        }
        return sqrt(varianceSum / n)
    }

    fun classifyMove(
        ply: Int,
        playedUci: String,
        evalBefore: EngineEval,
        evalAfter: EngineEval,
        isWhiteMove: Boolean,
        isCheckmate: Boolean
    ): ClassificationResult {
        val winBefore = toMoverWinPercent(evalBefore, isWhiteMove)
        val winAfter = toMoverWinPercent(evalAfter, isWhiteMove)
        val winLoss = max(0.0, winBefore - winAfter)

        val playedBest = playedUci.equals(evalBefore.bestMoveUci, ignoreCase = true)

        val moverHadMate = (evalBefore.mate ?: 0).let { if (isWhiteMove) it > 0 else it < 0 }
        val moverStillHasMate = (evalAfter.mate ?: 0).let { if (isWhiteMove) it > 0 else it < 0 }
        val moverMateMoves = evalBefore.mate?.let { abs(it) }
        val oppNowHasMate = (evalAfter.mate ?: 0).let { if (isWhiteMove) it < 0 else it > 0 }
        val oppAlreadyHadMate = (evalBefore.mate ?: 0).let { if (isWhiteMove) it < 0 else it > 0 }
        val droppedForcedMate = moverHadMate && !moverStillHasMate && !playedBest && !isCheckmate

        val classification = when {
            isCheckmate -> MoveClassification.BEST
            ply <= 6 && winLoss <= 2.5 -> MoveClassification.BOOK
            playedBest && winBefore <= 55.0 && winAfter >= 65.0 -> MoveClassification.GREAT
            playedBest -> MoveClassification.BEST
            !oppAlreadyHadMate && oppNowHasMate -> MoveClassification.BLUNDER
            droppedForcedMate && winLoss >= 12.0 -> MoveClassification.BLUNDER
            droppedForcedMate && ((moverMateMoves != null && moverMateMoves <= 3) || winLoss >= 5.0) ->
                MoveClassification.MISTAKE
            droppedForcedMate -> MoveClassification.INACCURACY
            winLoss <= 2.0 -> MoveClassification.EXCELLENT
            winLoss <= 5.0 -> MoveClassification.GOOD
            winLoss <= 10.0 -> MoveClassification.INACCURACY
            winLoss <= 20.0 -> MoveClassification.MISTAKE
            else -> MoveClassification.BLUNDER
        }

        // Prevent minor rounding from turning a checkmate or engine #1 move into loss,
        // and apply a realistic floor when a forced mate is dropped so badges & scores align.
        val adjustedWinLoss = when {
            isCheckmate || playedBest -> min(winLoss, 0.0)
            droppedForcedMate -> if (moverMateMoves != null && moverMateMoves <= 3) {
                max(winLoss, 10.0)
            } else {
                max(winLoss, 6.0)
            }
            else -> winLoss
        }
        val adjustedAccuracy = if (isCheckmate || playedBest) {
            100.0
        } else {
            computeMoveAccuracyFromLoss(adjustedWinLoss)
        }

        return ClassificationResult(
            classification = classification,
            winPercentBefore = winBefore,
            winPercentAfter = winAfter,
            winLoss = adjustedWinLoss,
            accuracy = adjustedAccuracy
        )
    }

    data class ClassificationResult(
        val classification: MoveClassification,
        val winPercentBefore: Double,
        val winPercentAfter: Double,
        val winLoss: Double,
        val accuracy: Double
    )
}
