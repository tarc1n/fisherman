package com.tarc1n.fisherman.vision

import android.content.res.AssetManager
import java.io.File

/**
 * Dual-model 2D board recognizer combining `chess-tiles-v2` (digital boards) and
 * `chess-tiles-print-v1` (printed book diagrams) with automatic 180-degree Black-POV orientation.
 */
class BoardRecognizer2D(
    private val primaryNet: TileNet2D,
    private val printNet: TileNet2D?
) {

    suspend fun recognize(
        gray: GridDetector2D.GrayImage,
        requirePlausible: Boolean = false
    ): VisionBoardResult? {
        val candidates = GridDetector2D.detectCandidates(gray)
        if (candidates.isEmpty()) return null

        var bestResult: VisionBoardResult? = null
        var bestScore = Float.NEGATIVE_INFINITY
        var bestIsPlausible = false
        val minBoardness = if (requirePlausible) MIN_LIVE_BOARDNESS else MIN_BOARDNESS

        for (box in candidates) {
            val bd = GridDetector2D.boardness(gray, box)
            if (bd < minBoardness) continue
            val tiles = GridDetector2D.extractTiles(gray, box)
            val p1 = primaryNet.predictTiles(tiles)
            val combined = if (printNet != null) {
                val p2 = printNet.predictTiles(tiles)
                combineWithReadTogether(p1, p2)
            } else {
                p1
            }

            // Remap tile CNN (`a1..h8`, "1KQRBNPkqrbnp") -> BoardSanityRules (`a8..h1`, ".PNBRQKpnbrqk").
            val remapped = remapTileNetToBoardRules(combined)
            val (meanConf, p10Conf, hasBothKings, nonEmptyCount) = inspectStats(remapped)
            if (nonEmptyCount < 2 || meanConf < MIN_MEAN_CONFIDENCE) continue

            val plausible = ((hasBothKings && nonEmptyCount >= 2) ||
                (nonEmptyCount >= 6 && meanConf >= MIN_NO_KING_LIVE_MEAN_CONF)) &&
                p10Conf >= MIN_P10_CONFIDENCE
            if (requirePlausible) {
                if (!plausible || meanConf < MIN_LIVE_MEAN_CONFIDENCE) {
                    continue
                }
            } else {
                if (!hasBothKings && nonEmptyCount < 4) continue
            }

            // Prefer plausible boards with strong grid alignment and both kings.
            val candidateScore = scoreCandidate(meanConf, bd, hasBothKings, plausible)
            if (candidateScore > bestScore || (plausible && !bestIsPlausible)) {
                val blackAtBottom = isBlackAtBottom(remapped)
                val oriented = if (blackAtBottom) {
                    BoardSanityRules.rotateProbs(remapped, 2)
                } else {
                    remapped
                }
                bestResult = BoardSanityRules.resolve(oriented, VisionSourceMode.TWO_D).copy(
                    isPlausible = plausible,
                    nonEmptyCount = nonEmptyCount,
                    probsA8ToH1 = oriented,
                    scannedFromBlackPov = blackAtBottom
                )
                bestScore = candidateScore
                bestIsPlausible = plausible
            }
        }
        return bestResult
    }

    suspend fun recognizeFromQuad(
        gray: GridDetector2D.GrayImage,
        tlX: Float, tlY: Float,
        trX: Float, trY: Float,
        blX: Float, blY: Float,
        brX: Float, brY: Float
    ): VisionBoardResult? {
        val tiles = GridDetector2D.extractTilesFromQuad(gray, tlX, tlY, trX, trY, blX, blY, brX, brY)
        val p1 = primaryNet.predictTiles(tiles)
        val combined = if (printNet != null) {
            val p2 = printNet.predictTiles(tiles)
            combineWithReadTogether(p1, p2)
        } else {
            p1
        }
        val remapped = remapTileNetToBoardRules(combined)
        val (meanConf, p10Conf, hasBothKings, nonEmptyCount) = inspectStats(remapped)
        val plausible = ((hasBothKings && nonEmptyCount >= 2) ||
            (nonEmptyCount >= 6 && meanConf >= MIN_NO_KING_LIVE_MEAN_CONF)) &&
            p10Conf >= MIN_P10_CONFIDENCE
        if (!plausible || meanConf < MIN_QUAD_MEAN_CONFIDENCE) {
            return null
        }
        val blackAtBottom = isBlackAtBottom(remapped)
        val oriented = if (blackAtBottom) {
            BoardSanityRules.rotateProbs(remapped, 2)
        } else {
            remapped
        }
        return BoardSanityRules.resolve(oriented, VisionSourceMode.TWO_D).copy(
            isPlausible = true,
            nonEmptyCount = nonEmptyCount,
            probsA8ToH1 = oriented,
            scannedFromBlackPov = blackAtBottom
        )
    }

    private data class TileStats(
        val meanConf: Float,
        val p10Conf: Float,
        val hasBothKings: Boolean,
        val nonEmptyCount: Int
    )

    private fun inspectStats(probs: FloatArray): TileStats {
        var confSum = 0f
        val confs = FloatArray(64)
        var whiteKings = 0
        var blackKings = 0
        var nonEmpty = 0
        for (i in 0 until 64) {
            val base = i * 13
            var bc = 0
            var bp = probs[base]
            for (c in 1 until 13) {
                if (probs[base + c] > bp) {
                    bp = probs[base + c]
                    bc = c
                }
            }
            confSum += bp
            confs[i] = bp
            if (bc != BoardSanityRules.IDX_EMPTY) nonEmpty++
            if (bc == BoardSanityRules.IDX_WHITE_KING) whiteKings++
            if (bc == BoardSanityRules.IDX_BLACK_KING) blackKings++
        }
        confs.sort()
        return TileStats(
            meanConf = confSum / 64f,
            p10Conf = confs[6],
            hasBothKings = whiteKings == 1 && blackKings == 1,
            nonEmptyCount = nonEmpty
        )
    }

    companion object {
        private const val MIN_BOARDNESS = 0.48f
        private const val MIN_LIVE_BOARDNESS = 0.55f
        private const val MIN_MEAN_CONFIDENCE = 0.72f
        private const val MIN_P10_CONFIDENCE = 0.55f
        private const val MIN_NO_KING_LIVE_MEAN_CONF = 0.85f
        private const val MIN_LIVE_MEAN_CONFIDENCE = 0.84f
        private const val MIN_QUAD_MEAN_CONFIDENCE = 0.84f

        internal fun scoreCandidate(
            meanConf: Float,
            boardness: Float,
            hasBothKings: Boolean,
            plausible: Boolean
        ): Float = meanConf + 0.35f * boardness +
            (if (hasBothKings) 0.35f else 0f) +
            (if (plausible) 0.50f else 0f)

        /**
         * Ensemble combine semantics: average both models, but keep `p1`'s
         * higher confidence on any tile where both models and the average agree on the piece class.
         */
        internal fun combineWithReadTogether(p1: FloatArray, p2: FloatArray): FloatArray {
            val out = FloatArray(p1.size) { (p1[it] + p2[it]) * 0.5f }
            for (t in 0 until 64) {
                val base = t * 13
                var c1 = 0
                var c2 = 0
                var cAvg = 0
                for (c in 1 until 13) {
                    if (p1[base + c] > p1[base + c1]) c1 = c
                    if (p2[base + c] > p2[base + c2]) c2 = c
                    if (out[base + c] > out[base + cAvg]) cAvg = c
                }
                if (c1 == cAvg && c2 == cAvg && p1[base + c1] > out[base + cAvg]) {
                    System.arraycopy(p1, base, out, base, 13)
                }
            }
            return out
        }

        // Maps tile CNN class index in "1KQRBNPkqrbnp" -> BoardSanityRules index in ".PNBRQKpnbrqk".
        private val CLASS_REMAP = intArrayOf(
            0,  // '1' -> '.'
            6,  // 'K' -> 'K'
            5,  // 'Q' -> 'Q'
            4,  // 'R' -> 'R'
            3,  // 'B' -> 'B'
            2,  // 'N' -> 'N'
            1,  // 'P' -> 'P'
            12, // 'k' -> 'k'
            11, // 'q' -> 'q'
            10, // 'r' -> 'r'
            9,  // 'b' -> 'b'
            8,  // 'n' -> 'n'
            7   // 'p' -> 'p'
        )

        const val ASSET_TILE_V2 = "vision/chess-tiles-v2.onnx"
        const val ASSET_TILE_PRINT = "vision/chess-tiles-print-v1.onnx"

        fun loadFromAssets(
            assets: AssetManager,
            primaryPath: String = ASSET_TILE_V2,
            printPath: String? = ASSET_TILE_PRINT
        ): BoardRecognizer2D {
            val primary = TileNet2D.load(assets, primaryPath)
            val secondary = printPath?.let { path -> runCatching { TileNet2D.load(assets, path) }.getOrNull() }
            return BoardRecognizer2D(primary, secondary)
        }

        fun loadFromFiles(v2File: File, printFile: File?): BoardRecognizer2D {
            val primary = TileNet2D.load(v2File)
            val secondary = printFile?.takeIf { it.exists() }?.let { TileNet2D.load(it) }
            return BoardRecognizer2D(primary, secondary)
        }

        internal fun remapTileNetToBoardRules(tileProbs: FloatArray): FloatArray {
            val out = FloatArray(64 * 13)
            for (tile in 0 until 64) {
                val rank = tile / 8
                val file = tile % 8
                val rTop = 7 - rank
                val dstIdx = rTop * 8 + file
                val srcBase = tile * 13
                val dstBase = dstIdx * 13
                for (c in 0 until 13) {
                    out[dstBase + CLASS_REMAP[c]] = tileProbs[srcBase + c]
                }
            }
            return out
        }

        internal fun isBlackAtBottom(probsA8ToH1: FloatArray): Boolean {
            var wSum = 0f
            var wCnt = 0
            var bSum = 0f
            var bCnt = 0
            for (idx in 0 until 64) {
                val base = idx * 13
                var bc = 0
                var bp = probsA8ToH1[base]
                for (c in 1 until 13) {
                    if (probsA8ToH1[base + c] > bp) {
                        bp = probsA8ToH1[base + c]
                        bc = c
                    }
                }
                val rank = 8 - (idx / 8) // 8 (top) .. 1 (bottom)
                if (bc == BoardSanityRules.IDX_WHITE_PAWN) {
                    wSum += rank
                    wCnt++
                } else if (bc == BoardSanityRules.IDX_BLACK_PAWN) {
                    bSum += rank
                    bCnt++
                }
            }
            if (wCnt == 0 || bCnt == 0) return false
            return (wSum / wCnt) > (bSum / bCnt)
        }
    }
}
