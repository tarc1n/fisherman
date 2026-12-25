package com.tarc1n.fisherman.vision

import com.tarc1n.fisherman.chess.Square
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pure-Kotlin chess legality cleanup and coordinate mapping shared by both
 * 3D (`ChessCam v6`) and 2D tile classifier board models.
 *
 * Input probabilities always have shape `[64 * 13]` in `a8..h1` row-major order
 * (`idx = (7 - rank) * 8 + file`) with class order `".PNBRQKpnbrqk"`.
 */
object BoardSanityRules {

    const val CLASSES = ".PNBRQKpnbrqk"
    const val NUM_SQUARES = 64
    const val NUM_CLASSES = 13

    const val IDX_EMPTY = 0
    const val IDX_WHITE_PAWN = 1
    const val IDX_WHITE_ROOK = 4
    const val IDX_WHITE_KING = 6
    const val IDX_BLACK_PAWN = 7
    const val IDX_BLACK_ROOK = 10
    const val IDX_BLACK_KING = 12

    fun resolve(
        probs: FloatArray,
        source: VisionSourceMode,
        lowConfThreshold: Float = 0.85f
    ): VisionBoardResult {
        require(probs.size >= NUM_SQUARES * NUM_CLASSES) {
            "Expected ${NUM_SQUARES * NUM_CLASSES} probabilities, got ${probs.size}"
        }

        val chosen = IntArray(NUM_SQUARES)
        val chosenProb = FloatArray(NUM_SQUARES)
        val overridden = BooleanArray(NUM_SQUARES)

        // 1. Initial argmax per square + raw plausibility stats before repair.
        var rawNonEmpty = 0
        var rawWhiteKings = 0
        var rawBlackKings = 0
        for (i in 0 until NUM_SQUARES) {
            val base = i * NUM_CLASSES
            var bestClass = 0
            var bestP = probs[base]
            for (c in 1 until NUM_CLASSES) {
                val p = probs[base + c]
                if (p > bestP) {
                    bestP = p
                    bestClass = c
                }
            }
            chosen[i] = bestClass
            chosenProb[i] = bestP.coerceIn(0f, 1f)
            if (bestClass != IDX_EMPTY) rawNonEmpty++
            if (bestClass == IDX_WHITE_KING) rawWhiteKings++
            if (bestClass == IDX_BLACK_KING) rawBlackKings++
        }
        val rawKingsOk = rawWhiteKings == 1 && rawBlackKings == 1

        // 2. Pawns cannot stand on rank 8 (idx 0..7) or rank 1 (idx 56..63).
        for (i in 0 until NUM_SQUARES) {
            if (isBackRank(i) && isPawn(chosen[i])) {
                val alt = bestAlternative(probs, i, allowPawns = false, allowWhiteKing = true, allowBlackKing = true)
                chosen[i] = alt
                chosenProb[i] = probs[i * NUM_CLASSES + alt].coerceIn(0f, 1f)
                overridden[i] = true
            }
        }

        // 3. Enforce exactly one White King and one Black King using highest king logits/probs.
        enforceSingleKing(probs, chosen, chosenProb, overridden, IDX_WHITE_KING)
        enforceSingleKing(probs, chosen, chosenProb, overridden, IDX_BLACK_KING)

        // 4. Build FEN placement (`ranks 8..1`) and infer plausible castling flags.
        val placement = buildPlacement(chosen)
        val castling = inferCastling(chosen)
        val fen = "$placement w $castling - 0 1"

        // 5. Remap `a8..h1` confidences into Fisherman's `Square.of(file, rank)` (`a1=0..h8=63`).
        val sqConfidences = FloatArray(NUM_SQUARES)
        val lowConfSquares = HashSet<Int>()
        var confSum = 0f
        for (idx in 0 until NUM_SQUARES) {
            val rTop = idx / 8
            val file = idx % 8
            val rank = 7 - rTop
            val sq = Square.of(file, rank)
            val p = chosenProb[idx]
            sqConfidences[sq] = p
            confSum += p
            if (overridden[idx] || p < lowConfThreshold) {
                lowConfSquares.add(sq)
            }
        }

        return VisionBoardResult(
            fen = fen,
            placement = placement,
            confidences = sqConfidences,
            lowConfidenceSquares = lowConfSquares,
            meanConfidence = confSum / NUM_SQUARES,
            source = source,
            isPlausible = rawNonEmpty >= 2 && rawKingsOk,
            nonEmptyCount = rawNonEmpty
        )
    }

    private fun enforceSingleKing(
        probs: FloatArray,
        chosen: IntArray,
        chosenProb: FloatArray,
        overridden: BooleanArray,
        kingClass: Int
    ) {
        val currentKings = (0 until NUM_SQUARES).filter { chosen[it] == kingClass }
        when {
            currentKings.size == 1 -> return
            currentKings.isEmpty() -> {
                val otherKing = if (kingClass == IDX_WHITE_KING) IDX_BLACK_KING else IDX_WHITE_KING
                var bestSq = -1
                var bestP = -1f
                for (i in 0 until NUM_SQUARES) {
                    if (chosen[i] == otherKing) continue
                    val p = probs[i * NUM_CLASSES + kingClass]
                    if (p > bestP) {
                        bestP = p
                        bestSq = i
                    }
                }
                if (bestSq >= 0) {
                    chosen[bestSq] = kingClass
                    chosenProb[bestSq] = bestP.coerceIn(0f, 1f)
                    overridden[bestSq] = true
                }
            }
            else -> {
                val keepSq = currentKings.maxByOrNull { probs[it * NUM_CLASSES + kingClass] } ?: return
                for (sq in currentKings) {
                    if (sq == keepSq) continue
                    val alt = bestAlternative(
                        probs = probs,
                        sqIdx = sq,
                        allowPawns = !isBackRank(sq),
                        allowWhiteKing = kingClass != IDX_WHITE_KING,
                        allowBlackKing = kingClass != IDX_BLACK_KING
                    )
                    chosen[sq] = alt
                    chosenProb[sq] = probs[sq * NUM_CLASSES + alt].coerceIn(0f, 1f)
                    overridden[sq] = true
                }
            }
        }
    }

    private fun bestAlternative(
        probs: FloatArray,
        sqIdx: Int,
        allowPawns: Boolean,
        allowWhiteKing: Boolean,
        allowBlackKing: Boolean
    ): Int {
        val base = sqIdx * NUM_CLASSES
        var bestClass = IDX_EMPTY
        var bestP = -1f
        for (c in 0 until NUM_CLASSES) {
            if (!allowPawns && isPawn(c)) continue
            if (!allowWhiteKing && c == IDX_WHITE_KING) continue
            if (!allowBlackKing && c == IDX_BLACK_KING) continue
            val p = probs[base + c]
            if (p > bestP) {
                bestP = p
                bestClass = c
            }
        }
        return bestClass
    }

    private fun buildPlacement(chosen: IntArray): String = buildString {
        for (r in 0..7) {
            if (r > 0) append('/')
            var empty = 0
            for (c in 0..7) {
                val cls = chosen[r * 8 + c]
                if (cls == IDX_EMPTY) {
                    empty++
                } else {
                    if (empty > 0) {
                        append(empty)
                        empty = 0
                    }
                    append(CLASSES[cls])
                }
            }
            if (empty > 0) append(empty)
        }
    }

    private fun inferCastling(chosen: IntArray): String = buildString {
        // Rank 1: a1=56, e1=60, h1=63. Rank 8: a8=0, e8=4, h8=7.
        if (chosen[60] == IDX_WHITE_KING) {
            if (chosen[63] == IDX_WHITE_ROOK) append('K')
            if (chosen[56] == IDX_WHITE_ROOK) append('Q')
        }
        if (chosen[4] == IDX_BLACK_KING) {
            if (chosen[7] == IDX_BLACK_ROOK) append('k')
            if (chosen[0] == IDX_BLACK_ROOK) append('q')
        }
        if (isEmpty()) append('-')
    }

    private fun isBackRank(idx: Int): Boolean = idx < 8 || idx >= 56

    private fun isPawn(cls: Int): Boolean = cls == IDX_WHITE_PAWN || cls == IDX_BLACK_PAWN

    /**
     * Rotates an 8x8 `[64 * 13]` probability tensor in `a8..h1` order by `quarterTurnsCw` * 90° clockwise.
     */
    fun rotateProbs(probs: FloatArray, quarterTurnsCw: Int): FloatArray {
        val turns = ((quarterTurnsCw % 4) + 4) % 4
        if (turns == 0) return probs.copyOf()
        val out = FloatArray(NUM_SQUARES * NUM_CLASSES)
        for (r in 0..7) {
            for (c in 0..7) {
                val (nr, nc) = when (turns) {
                    1 -> c to (7 - r)
                    2 -> (7 - r) to (7 - c)
                    else -> (7 - c) to r
                }
                val srcBase = (r * 8 + c) * NUM_CLASSES
                val dstBase = (nr * 8 + nc) * NUM_CLASSES
                System.arraycopy(probs, srcBase, out, dstBase, NUM_CLASSES)
            }
        }
        return out
    }

    /**
     * Computes Pearson correlation between square background luminances (`a8..h1` order) and
     * canonical chessboard color (`a8/h1` = +1 light, `a1/h8` = -1 dark).
     *
     * Prefers confident empty squares (`argmax == EMPTY && p >= 0.65f`) when at least 12 exist,
     * otherwise falls back to all valid finite samples. Positive correlation (`>= +0.25f`) allows
     * only `{0, 2}` quarter turns; negative (`<= -0.25f`) allows only `{1, 3}` quarter turns.
     */
    fun computeSquareColorParity(luminances64: FloatArray, probs: FloatArray): Float {
        if (luminances64.size < NUM_SQUARES || probs.size < NUM_SQUARES * NUM_CLASSES) return 0f
        val emptyLums = ArrayList<Float>(NUM_SQUARES)
        val emptyCols = ArrayList<Float>(NUM_SQUARES)
        val allLums = ArrayList<Float>(NUM_SQUARES)
        val allCols = ArrayList<Float>(NUM_SQUARES)

        for (idx in 0 until NUM_SQUARES) {
            val lum = luminances64[idx]
            if (!lum.isFinite() || lum < 0f) continue
            val r = idx / 8
            val c = idx % 8
            val col = if ((r + c) % 2 == 0) 1f else -1f
            allLums.add(lum)
            allCols.add(col)

            val base = idx * NUM_CLASSES
            var bestClass = 0
            var bestP = probs[base]
            for (k in 1 until NUM_CLASSES) {
                if (probs[base + k] > bestP) {
                    bestP = probs[base + k]
                    bestClass = k
                }
            }
            if (bestClass == IDX_EMPTY && bestP >= 0.65f) {
                emptyLums.add(lum)
                emptyCols.add(col)
            }
        }

        val useLums = if (emptyLums.size >= 12) emptyLums else allLums
        val useCols = if (emptyLums.size >= 12) emptyCols else allCols
        if (useLums.size < 12) return 0f

        val meanL = useLums.average().toFloat()
        val meanC = useCols.average().toFloat()
        var cov = 0f
        var varL = 0f
        var varC = 0f
        for (i in useLums.indices) {
            val dl = useLums[i] - meanL
            val dc = useCols[i] - meanC
            cov += dl * dc
            varL += dl * dl
            varC += dc * dc
        }
        return if (varL > 0f && varC > 0f) cov / sqrt(varL * varC) else 0f
    }

    /**
     * Determines the best clockwise quarter-turn rotation so White pawns march upward toward rank 8.
     *
     * When [squareColorParity] is strong (`|parity| >= 0.25f`), restricts candidates to parity-valid
     * rotations (`{0, 2}` or `{1, 3}`) to permanently eliminate 90°/270° endgame flips. When pawns
     * are scarce or absent, prefers the parity-valid rotation whose rank 8 -> rank 1 axis points
     * downward in screen space (White nearest the bottom edge), then falls back to ChessCam's
     * `(64, 2)` orientation vector.
     */
    fun inferOrientationQuarterTurns(
        probs: FloatArray,
        orientation: FloatArray,
        centers: List<SquareCenter>? = null,
        squareColorParity: Float = 0f
    ): Int {
        val allowedTurns = when {
            squareColorParity >= PARITY_LOCK_THRESHOLD -> intArrayOf(0, 2)
            squareColorParity <= -PARITY_LOCK_THRESHOLD -> intArrayOf(1, 3)
            else -> intArrayOf(0, 1, 2, 3)
        }

        var bestTurns = allowedTurns.first()
        var bestScore = Float.NEGATIVE_INFINITY
        var foundPawnSignal = false

        for (turns in allowedTurns) {
            val rotated = rotateProbs(probs, turns)
            var wSum = 0f
            var wCnt = 0f
            var bSum = 0f
            var bCnt = 0f
            var backRankPawnPenalty = 0f
            for (r in 0..7) {
                val rank = 7 - r // 0 (bottom) .. 7 (top)
                for (c in 0..7) {
                    val base = (r * 8 + c) * NUM_CLASSES
                    val wp = rotated[base + IDX_WHITE_PAWN]
                    val bp = rotated[base + IDX_BLACK_PAWN]
                    if (r == 0 || r == 7) {
                        if (wp > 0.5f) backRankPawnPenalty += wp * 10f
                        if (bp > 0.5f) backRankPawnPenalty += bp * 10f
                    }
                    if (wp > 0.5f) {
                        wSum += rank * wp
                        wCnt += wp
                    }
                    if (bp > 0.5f) {
                        bSum += rank * bp
                        bCnt += bp
                    }
                }
            }
            if (wCnt >= 0.5f && bCnt >= 0.5f) {
                foundPawnSignal = true
                val score = (bSum / bCnt) - (wSum / wCnt) - backRankPawnPenalty
                if (score > bestScore) {
                    bestScore = score
                    bestTurns = turns
                }
            }
        }
        if (foundPawnSignal && abs(bestScore) > 0.35f) {
            return bestTurns
        }

        // Fallback 1: pick the parity-valid turn whose rotated rank 8 -> rank 1 vector points most downward.
        if (centers != null && centers.size == NUM_SQUARES) {
            var bestDy = Float.NEGATIVE_INFINITY
            var bestGeomTurns = allowedTurns.first()
            for (turns in allowedTurns) {
                val dy = when (turns) {
                    0 -> (centers[56].y - centers[0].y) + (centers[63].y - centers[7].y)
                    2 -> (centers[0].y - centers[56].y) + (centers[7].y - centers[63].y)
                    1 -> (centers[63].y - centers[56].y) + (centers[7].y - centers[0].y)
                    else -> (centers[56].y - centers[63].y) + (centers[0].y - centers[7].y)
                }
                if (dy.isFinite() && dy > bestDy) {
                    bestDy = dy
                    bestGeomTurns = turns
                }
            }
            if (bestDy > 0f) {
                return bestGeomTurns
            }
        }

        // Fallback 2: use mean ChessCam orientation vector clamped to allowedTurns.
        if (orientation.size >= NUM_SQUARES * 2) {
            var ox = 0f
            var oy = 0f
            for (i in 0 until NUM_SQUARES) {
                ox += orientation[i * 2]
                oy += orientation[i * 2 + 1]
            }
            val ax = abs(ox)
            val ay = abs(oy)
            if (ax + ay > 1f) {
                val raw = when {
                    ay >= ax && oy < 0f -> 2
                    ax > ay && ox > 0f -> 1
                    ax > ay && ox < 0f -> 3
                    else -> 0
                }
                if (raw in allowedTurns) return raw
            }
        }
        return allowedTurns.first()
    }

    /**
     * Returns true when rank 8 sits clearly below rank 1 in screen coordinates
     * (meaning Black was nearest the bottom edge of the camera view).
     */
    fun isBlackNearestCamera(alignedCenters: List<SquareCenter>): Boolean {
        if (alignedCenters.size != NUM_SQUARES) return false
        val y0 = alignedCenters[0].y
        val y7 = alignedCenters[7].y
        val y56 = alignedCenters[56].y
        val y63 = alignedCenters[63].y
        if (!y0.isFinite() || !y7.isFinite() || !y56.isFinite() || !y63.isFinite()) return false
        val rank8Y = (y0 + y7) * 0.5f
        val rank1Y = (y56 + y63) * 0.5f
        return (rank8Y - rank1Y) > 0.10f
    }

    private const val PARITY_LOCK_THRESHOLD = 0.25f
}
