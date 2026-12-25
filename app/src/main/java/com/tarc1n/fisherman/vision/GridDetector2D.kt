package com.tarc1n.fisherman.vision

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure-Kotlin gradient-peak chessboard grid detector and 64-tile extractor (MIT-licensed algorithm).
 */
object GridDetector2D {

    data class GrayImage(
        val data: FloatArray,
        val width: Int,
        val height: Int
    )

    data class BoardCorners(
        val x0: Float,
        val y0: Float,
        val x1: Float,
        val y1: Float
    )

    private const val PEAK_KEEP_RATIO = 0.2
    private const val MIN_SEQ_LEN = 7
    private const val ERR_PX = 5
    private const val MAX_CANDIDATE_SEQS = 5
    private const val BOARD_PX = 256
    private const val TILE_PX = 32
    const val TILE_INPUT_SIZE = TILE_PX * TILE_PX

    private val BLUR_RADII = intArrayOf(1, 2, 3, 4)
    private val HALF_RES_BLUR_RADII = intArrayOf(0, 1, 2)
    private const val HALF_RES_ABOVE = 1000
    private const val MAX_ASPECT_ERROR = 0.12f
    private const val MIN_BOARDNESS = 0.5f

    private val BACKGROUND_SAMPLES = arrayOf(
        0.16f to 0.16f,
        0.84f to 0.16f,
        0.16f to 0.84f,
        0.84f to 0.84f
    )

    fun argbToGray(pixels: IntArray, width: Int, height: Int): GrayImage {
        val data = FloatArray(width * height)
        for (i in 0 until width * height) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            data[i] = 0.299f * r + 0.587f * g + 0.114f * b
        }
        return GrayImage(data, width, height)
    }

    /**
     * Returns unique candidate board boxes ordered from strongest plain gradient match
     * to blurred second-look hatched/book-diagram matches and full-frame fallback.
     */
    fun detectCandidates(gray: GrayImage): List<BoardCorners> {
        val out = ArrayList<BoardCorners>()
        fun addUnique(box: BoardCorners?) {
            if (box == null) return
            val w = box.x1 - box.x0
            val h = box.y1 - box.y0
            if (w < 48f || h < 48f) return
            if (out.any { sameBox(it, box) }) return
            out.add(box)
        }

        val primary = findBoardBox(gray)
        if (primary != null) {
            val repaired = repairTileShift(gray, primary)
            val w = repaired.x1 - repaired.x0
            val h = repaired.y1 - repaired.y0
            if (w > 0f && h > 0f) {
                val aspectErr = abs(w - h) / max(w, h)
                val repairedBd = boardness(gray, repaired)
                if (aspectErr <= MAX_ASPECT_ERROR && repairedBd >= MIN_BOARDNESS) {
                    addUnique(repaired)
                    val snapped = snapCorners(gray, repaired)
                    if (boardness(gray, snapped) >= repairedBd - 0.02f) {
                        addUnique(snapped)
                    }
                }
            }
        }

        // Second look on blurred copies melts halftone hatching in printed books.
        val useHalf = max(gray.width, gray.height) > HALF_RES_ABOVE
        val workImg = if (useHalf) halve(gray) else gray
        val scale = if (useHalf) 2f else 1f
        val radii = if (useHalf) HALF_RES_BLUR_RADII else BLUR_RADII
        for (r in radii) {
            val blurred = if (r == 0) workImg else boxBlur(workImg, r)
            val found = findBoardBox(blurred) ?: continue
            val scaled = BoardCorners(
                found.x0 * scale,
                found.y0 * scale,
                found.x1 * scale,
                found.y1 * scale
            )
            val repaired = repairTileShift(gray, scaled)
            val w = repaired.x1 - repaired.x0
            val h = repaired.y1 - repaired.y0
            if (w <= 0f || h <= 0f) continue
            val aspectErr = abs(w - h) / max(w, h)
            if (aspectErr > MAX_ASPECT_ERROR) continue
            val repairedBd = boardness(gray, repaired)
            if (repairedBd >= MIN_BOARDNESS) {
                addUnique(repaired)
                val snapped = snapCorners(gray, repaired)
                if (boardness(gray, snapped) >= repairedBd - 0.02f) {
                    addUnique(snapped)
                }
            }
        }

        // Tight-crop fallback if the full square image itself is a chessboard.
        val aspectErr = abs(gray.width - gray.height).toFloat() / max(gray.width, gray.height).coerceAtLeast(1)
        if (aspectErr <= MAX_ASPECT_ERROR) {
            val full = BoardCorners(0f, 0f, gray.width.toFloat(), gray.height.toFloat())
            if (boardness(gray, full) >= MIN_BOARDNESS) {
                addUnique(full)
            }
        }

        out.sortByDescending { boardness(gray, it) }
        return out
    }

    private fun findBoardBox(img: GrayImage): BoardCorners? {
        if (img.width < 32 || img.height < 32) return null
        val gy = gradientRows(img)
        val gx = gradientCols(img)
        val houghRows = houghResponse(gy, img.width, img.height, isRows = true)
        val houghCols = houghResponse(gx, img.width, img.height, isRows = false)

        val rowSeqs = rankedPeakSequences(houghRows)
        val colSeqs = rankedPeakSequences(houghCols)

        if (rowSeqs.isNotEmpty() && colSeqs.isNotEmpty()) {
            var bestBox: BoardCorners? = null
            var bestBd = Float.NEGATIVE_INFINITY
            var bestCb = Float.NEGATIVE_INFINITY
            val rowLines = rowSeqs.first().trimmed
            val colLines = colSeqs.first().trimmed

            val rowRanges = candidateBoardExtents(rowLines, img.height)
            val colRanges = candidateBoardExtents(colLines, img.width)
            for ((y0, y1) in rowRanges) {
                for ((x0, x1) in colRanges) {
                    val w = x1 - x0
                    val h = y1 - y0
                    if (w < 32f || h < 32f) continue
                    val aspectErr = abs(w - h) / max(w, h)
                    if (aspectErr > 0.14f) continue
                    val box = BoardCorners(x0, y0, x1, y1)
                    val bd = boardness(img, box)
                    val cb = checkerboardScore(img, x0, y0, x1, y1)
                    val betterBd = bd > bestBd + 0.02f
                    val tieWithBetterCb = abs(bd - bestBd) <= 0.02f && cb > bestCb
                    if (bestBox == null || betterBd || tieWithBetterCb) {
                        bestBd = bd
                        bestCb = cb
                        bestBox = box
                    }
                }
            }
            if (bestBox != null) {
                return repairTileShift(img, repairParity(img, bestBox))
            }
        }

        if (colSeqs.isNotEmpty()) {
            return reconstructFromCandidates(img, colSeqs, isXAxis = true)
                ?.let { repairTileShift(img, repairParity(img, it)) }
        }
        if (rowSeqs.isNotEmpty()) {
            return reconstructFromCandidates(img, rowSeqs, isXAxis = false)
                ?.let { repairTileShift(img, repairParity(img, it)) }
        }
        return null
    }

    private fun candidateBoardExtents(lines: IntArray, axisLimit: Int): List<Pair<Float, Float>> {
        if (lines.size < 2) return emptyList()
        val diffs = FloatArray(lines.size - 1) { (lines[it + 1] - lines[it]).toFloat() }
        val tile = median(diffs)
        if (!(tile > 0f)) return emptyList()
        val pad = tile
        val out = ArrayList<Pair<Float, Float>>()
        fun addExtent(eA: Float, eB: Float) {
            if (eB - eA < 32f) return
            if (eA < -pad || eB > axisLimit + pad) return
            if (out.none { abs(it.first - eA) <= 2f && abs(it.second - eB) <= 2f }) {
                out.add(eA to eB)
            }
        }
        for (k in 0..lines.size - 7) {
            addExtent(lines[k] - pad, lines[k + 6] + pad)
            addExtent(lines[k].toFloat(), lines[k + 6] + 2f * pad)
            addExtent(lines[k] - 2f * pad, lines[k + 6].toFloat())
        }
        for (k in 0..lines.size - 8) {
            addExtent(lines[k].toFloat(), lines[k + 7] + pad)
            addExtent(lines[k] - pad, lines[k + 7].toFloat())
        }
        for (k in 0..lines.size - 9) {
            addExtent(lines[k].toFloat(), lines[k + 8].toFloat())
        }
        return out
    }

    private fun gradientRows(img: GrayImage): FloatArray {
        val w = img.width
        val h = img.height
        val data = img.data
        val out = FloatArray(w * h)
        for (x in 0 until w) {
            out[x] = data[w + x] - data[x]
            val last = (h - 1) * w
            out[last + x] = data[last + x] - data[last - w + x]
        }
        for (y in 1 until h - 1) {
            val row = y * w
            val prev = (y - 1) * w
            val next = (y + 1) * w
            for (x in 0 until w) {
                out[row + x] = (data[next + x] - data[prev + x]) * 0.5f
            }
        }
        return out
    }

    private fun gradientCols(img: GrayImage): FloatArray {
        val w = img.width
        val h = img.height
        val data = img.data
        val out = FloatArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            out[row] = data[row + 1] - data[row]
            out[row + w - 1] = data[row + w - 1] - data[row + w - 2]
            for (x in 1 until w - 1) {
                out[row + x] = (data[row + x + 1] - data[row + x - 1]) * 0.5f
            }
        }
        return out
    }

    private fun houghResponse(grad: FloatArray, width: Int, height: Int, isRows: Boolean): DoubleArray {
        val n = if (isRows) height else width
        val pos = DoubleArray(n)
        val neg = DoubleArray(n)
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val g = grad[row + x].toDouble()
                val i = if (isRows) y else x
                if (g > 0.0) pos[i] += g else neg[i] -= g
            }
        }
        val out = DoubleArray(n)
        for (i in 0 until n) out[i] = pos[i] * neg[i]
        return out
    }

    private fun nonmaxSuppress(arr: DoubleArray, winsize: Int = 5): DoubleArray {
        val out = arr.copyOf()
        val n = arr.size
        for (i in 0 until n) {
            var left = 0.0
            if (i > 0) {
                val start = max(0, i - winsize)
                left = Double.NEGATIVE_INFINITY
                for (k in start until i) if (arr[k] > left) left = arr[k]
            }
            var right = 0.0
            if (i < n - 2) {
                val end = min(n - 1, i + winsize)
                right = Double.NEGATIVE_INFINITY
                for (k in i + 1 until end) if (arr[k] > right) right = arr[k]
            }
            if (arr[i] < left || arr[i] <= right) out[i] = 0.0
        }
        return out
    }

    private data class CandidateSequence(
        val trimmed: IntArray,
        val full: IntArray
    )

    private fun rankedPeakSequences(hough: DoubleArray): List<CandidateSequence> {
        val suppressed = nonmaxSuppress(hough)
        var peak = Double.NEGATIVE_INFINITY
        for (v in suppressed) if (v > peak) peak = v
        if (peak <= 0.0) return emptyList()

        val posList = ArrayList<Int>()
        val valList = ArrayList<Double>()
        for (i in suppressed.indices) {
            val v = suppressed[i] / peak
            if (v >= PEAK_KEEP_RATIO) {
                posList.add(i)
                valList.add(v)
            }
        }
        val seqs = getAllSequences(posList.toIntArray())
        if (seqs.isEmpty()) return emptyList()

        val valueAt = HashMap<Int, Double>(posList.size)
        for (i in posList.indices) valueAt[posList[i]] = valList[i]

        val scored = seqs.map { seq ->
            val vals = DoubleArray(seq.size) { valueAt[seq[it]] ?: 0.0 }
            val (trimmedSeq, trimmedVals) = trimSequence(seq, vals)
            val score = if (trimmedVals.isEmpty()) 0.0 else trimmedVals.average()
            CandidateSequence(trimmedSeq, seq) to score
        }.sortedByDescending { it.second }

        val unique = ArrayList<CandidateSequence>()
        for ((cand, _) in scored) {
            if (unique.none { it.full.contentEquals(cand.full) }) {
                unique.add(cand)
            }
            if (unique.size >= MAX_CANDIDATE_SEQS) break
        }
        return unique
    }

    private fun getAllSequences(seq: IntArray): List<IntArray> {
        if (seq.size < MIN_SEQ_LEN) return emptyList()
        val seqs = ArrayList<IntArray>()
        for (i in 0 until seq.size - 1) {
            for (j in i + 1 until seq.size) {
                var duplicate = false
                for (prev in seqs) {
                    for (k in 0 until prev.size - 1) {
                        if (seq[i] == prev[k] && seq[j] == prev[k + 1]) {
                            duplicate = true
                            break
                        }
                    }
                    if (duplicate) break
                }
                if (duplicate) continue
                val d = seq[j] - seq[i]
                if (d < ERR_PX) continue
                val s = ArrayList<Int>()
                s.add(seq[i])
                s.add(seq[j])
                var n = s.last() + d
                while (true) {
                    var bestIdx = 0
                    var bestDist = Int.MAX_VALUE
                    for (k in seq.indices) {
                        val dist = abs(seq[k] - n)
                        if (dist < bestDist) {
                            bestDist = dist
                            bestIdx = k
                        }
                    }
                    if (bestDist >= ERR_PX) break
                    val found = seq[bestIdx]
                    s.add(found)
                    n = found + d
                }
                if (s.size >= MIN_SEQ_LEN) seqs.add(s.toIntArray())
            }
        }
        return seqs
    }

    private fun trimSequence(seq: IntArray, vals: DoubleArray): Pair<IntArray, DoubleArray> {
        var s = seq
        var v = vals
        if (s.size > 9) {
            while (s.size > 7) {
                if (v.first() > v.last()) {
                    s = s.copyOfRange(0, s.size - 1)
                    v = v.copyOfRange(0, v.size - 1)
                } else {
                    s = s.copyOfRange(1, s.size)
                    v = v.copyOfRange(1, v.size)
                }
            }
        }
        return s to v
    }

    fun checkerboardScore(img: GrayImage, x0: Float, y0: Float, x1: Float, y1: Float): Float {
        val w = x1 - x0
        val h = y1 - y0
        if (w <= 0f || h <= 0f) return 0f
        var score = 0f
        for (ty in 0 until 64) {
            val sy = (y0 + floor((ty * h) / 64f)).toInt()
            for (tx in 0 until 64) {
                val sx = (x0 + floor((tx * w) / 64f)).toInt()
                val px = if (sx in 0 until img.width && sy in 0 until img.height) {
                    img.data[sy * img.width + sx]
                } else 0f
                val parity = if (((tx / 8) + (ty / 8)) % 2 == 0) 1f else -1f
                score += (parity * px) / 64f
            }
        }
        return score
    }

    private fun snapCorners(img: GrayImage, box: BoardCorners): BoardCorners {
        val tile = (box.x1 - box.x0) / 8f
        val radius = max(2, (tile / 3f).roundToInt())
        var bestDx = 0
        var bestDy = 0
        var bestScore = Float.NEGATIVE_INFINITY
        fun evalAt(dx: Int, dy: Int) {
            val s = checkerboardScore(img, box.x0 + dx, box.y0 + dy, box.x1 + dx, box.y1 + dy)
            if (s > bestScore) {
                bestScore = s
                bestDx = dx
                bestDy = dy
            }
        }
        var dy = -radius
        while (dy <= radius) {
            var dx = -radius
            while (dx <= radius) {
                evalAt(dx, dy)
                dx += 2
            }
            dy += 2
        }
        val cx = bestDx
        val cy = bestDy
        for (ny in cy - 2..cy + 2) {
            for (nx in cx - 2..cx + 2) {
                evalAt(nx, ny)
            }
        }
        return BoardCorners(box.x0 + bestDx, box.y0 + bestDy, box.x1 + bestDx, box.y1 + bestDy)
    }

    private fun reconstructFromCandidates(
        img: GrayImage,
        candidates: List<CandidateSequence>,
        isXAxis: Boolean
    ): BoardCorners? {
        var best: BoardCorners? = null
        var bestScore = Float.NEGATIVE_INFINITY
        for (cand in candidates) {
            val r = reconstructSquareBoard(img, cand.full, isXAxis) ?: continue
            if (r.second > bestScore) {
                bestScore = r.second
                best = r.first
            }
        }
        return best
    }

    private fun reconstructSquareBoard(
        img: GrayImage,
        good: IntArray,
        isXAxis: Boolean
    ): Pair<BoardCorners, Float>? {
        val diffs = FloatArray(good.size - 1) { (good[it + 1] - good[it]).toFloat() }
        val tile = median(diffs)
        if (!(tile > 0f)) return null
        val axisLimit = if (isXAxis) img.width else img.height
        val extents = candidateBoardExtents(good, axisLimit)
        if (extents.isEmpty()) return null
        val limit = if (isXAxis) img.height.toFloat() else img.width.toFloat()
        val coarseStep = max(4f, (tile / 4f).roundToInt().toFloat())
        var best: BoardCorners? = null
        var bestScore = Float.NEGATIVE_INFINITY
        for ((eA, eB) in extents) {
            val span = eB - eA
            val startMin = -span * 0.25f
            val startMax = limit - span * 0.75f
            if (startMax < startMin) continue
            var coarseStart = startMin
            var coarseBestStart = Float.NaN
            var coarseBestScore = Float.NEGATIVE_INFINITY
            while (coarseStart <= startMax) {
                val box = if (isXAxis) {
                    BoardCorners(eA, coarseStart, eB, coarseStart + span)
                } else {
                    BoardCorners(coarseStart, eA, coarseStart + span, eB)
                }
                val s = boardness(img, box)
                if (s > coarseBestScore) {
                    coarseBestScore = s
                    coarseBestStart = coarseStart
                }
                coarseStart += coarseStep
            }
            if (coarseBestStart.isNaN()) continue
            val fineMin = max(startMin, coarseBestStart - coarseStep)
            val fineMax = min(startMax, coarseBestStart + coarseStep)
            var fineStart = fineMin
            while (fineStart <= fineMax) {
                val box = if (isXAxis) {
                    BoardCorners(eA, fineStart, eB, fineStart + span)
                } else {
                    BoardCorners(fineStart, eA, fineStart + span, eB)
                }
                val s = boardness(img, box)
                if (s > bestScore) {
                    bestScore = s
                    best = box
                }
                fineStart += 2f
            }
        }
        return best?.let { it to bestScore }
    }

    internal fun repairTileShift(img: GrayImage, box: BoardCorners): BoardCorners {
        var cur = box
        var curBd = boardness(img, cur)
        repeat(2) {
            val tw = (cur.x1 - cur.x0) / 8f
            val th = (cur.y1 - cur.y0) / 8f
            var best = cur
            var bestBd = curBd
            for (dy in -1..1) {
                for (dx in -1..1) {
                    if (dx == 0 && dy == 0) continue
                    val c = BoardCorners(
                        cur.x0 + dx * tw,
                        cur.y0 + dy * th,
                        cur.x1 + dx * tw,
                        cur.y1 + dy * th
                    )
                    if (c.x0 < -tw || c.y0 < -th || c.x1 > img.width + tw || c.y1 > img.height + th) {
                        continue
                    }
                    val bd = boardness(img, c)
                    if (bd > bestBd && bd > curBd + 0.03f) {
                        bestBd = bd
                        best = c
                    }
                }
            }
            if (best === cur) return cur
            cur = best
            curBd = bestBd
        }
        return cur
    }

    private fun repairParity(img: GrayImage, box: BoardCorners): BoardCorners {
        val score = checkerboardScore(img, box.x0, box.y0, box.x1, box.y1)
        if (score >= 0f) return box
        val tile = ((box.x1 - box.x0) / 8f).roundToInt().toFloat()
        var best = box
        var bestScore = score
        val shifts = arrayOf(tile to 0f, -tile to 0f, 0f to tile, 0f to -tile)
        for ((sx, sy) in shifts) {
            val c = BoardCorners(box.x0 + sx, box.y0 + sy, box.x1 + sx, box.y1 + sy)
            val s = checkerboardScore(img, c.x0, c.y0, c.x1, c.y1)
            if (s > bestScore) {
                bestScore = s
                best = c
            }
        }
        return best
    }

    fun boardness(img: GrayImage, box: BoardCorners): Float {
        val tw = (box.x1 - box.x0) / 8f
        val th = (box.y1 - box.y0) / 8f
        if (tw < 6f || th < 6f) return -1f
        val patch = max(1, (tw / 10f).roundToInt())
        val bgs = ArrayList<Float>(64)
        val cols = ArrayList<Float>(64)
        for (r in 0..7) {
            for (c in 0..7) {
                val bg = tileBackground(img, box.x0 + c * tw, box.y0 + r * th, tw, th, patch) ?: continue
                bgs.add(bg)
                cols.add(if ((r + c) % 2 == 0) 1f else -1f)
            }
        }
        if (bgs.size < 48) return -1f
        val meanBg = bgs.average().toFloat()
        val meanCol = cols.average().toFloat()
        var cov = 0f
        var varBg = 0f
        var varCol = 0f
        for (i in bgs.indices) {
            val db = bgs[i] - meanBg
            val dc = cols[i] - meanCol
            cov += db * dc
            varBg += db * db
            varCol += dc * dc
        }
        val r = if (varBg > 0f && varCol > 0f) cov / sqrt(varBg * varCol) else 0f
        if (r > 0f) {
            val covFactor = bgs.size / 64f
            return r * covFactor * covFactor
        }
        return r
    }

    private fun tileBackground(img: GrayImage, x: Float, y: Float, tw: Float, th: Float, patch: Int): Float? {
        val vals = ArrayList<Float>(4)
        for ((fx, fy) in BACKGROUND_SAMPLES) {
            val cx = (x + fx * tw).roundToInt()
            val cy = (y + fy * th).roundToInt()
            if (cx !in 0 until img.width || cy !in 0 until img.height) continue
            var sum = 0f
            var n = 0
            val yStart = max(0, cy - patch)
            val yEnd = min(img.height - 1, cy + patch)
            val xStart = max(0, cx - patch)
            val xEnd = min(img.width - 1, cx + patch)
            for (py in yStart..yEnd) {
                val row = py * img.width
                for (px in xStart..xEnd) {
                    sum += img.data[row + px]
                    n++
                }
            }
            if (n > 0) vals.add(sum / n)
        }
        return if (vals.size < 2) null else median(vals.toFloatArray())
    }

    private fun boxBlur(img: GrayImage, radius: Int): GrayImage {
        val w = img.width
        val h = img.height
        val data = img.data
        val span = (2 * radius + 1).toFloat()
        val tmp = FloatArray(w * h)
        val out = FloatArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            var acc = 0f
            for (x in -radius..radius) acc += data[row + min(w - 1, max(0, x))]
            for (x in 0 until w) {
                tmp[row + x] = acc / span
                acc += data[row + min(w - 1, x + radius + 1)] - data[row + max(0, x - radius)]
            }
        }
        for (x in 0 until w) {
            var acc = 0f
            for (y in -radius..radius) acc += tmp[min(h - 1, max(0, y)) * w + x]
            for (y in 0 until h) {
                out[y * w + x] = acc / span
                acc += tmp[min(h - 1, y + radius + 1) * w + x] - tmp[max(0, y - radius) * w + x]
            }
        }
        return GrayImage(out, w, h)
    }

    private fun halve(img: GrayImage): GrayImage {
        val w = img.width shr 1
        val h = img.height shr 1
        val out = FloatArray(w * h)
        for (y in 0 until h) {
            val top = 2 * y * img.width
            val bottom = top + img.width
            for (x in 0 until w) {
                out[y * w + x] = (
                    img.data[top + 2 * x] +
                        img.data[top + 2 * x + 1] +
                        img.data[bottom + 2 * x] +
                        img.data[bottom + 2 * x + 1]
                    ) * 0.25f
            }
        }
        return GrayImage(out, w, h)
    }

    private fun sameBox(a: BoardCorners, b: BoardCorners): Boolean =
        abs(a.x0 - b.x0) <= 1f && abs(a.y0 - b.y0) <= 1f &&
            abs(a.x1 - b.x1) <= 1f && abs(a.y1 - b.y1) <= 1f

    private fun median(arr: FloatArray): Float {
        if (arr.isEmpty()) return 0f
        val s = arr.copyOf().apply { sort() }
        val mid = s.size / 2
        return if (s.size % 2 == 1) s[mid] else (s[mid - 1] + s[mid]) * 0.5f
    }

    private fun sampleClamped(img: GrayImage, x: Int, y: Int): Float {
        val cx = x.coerceIn(0, img.width - 1)
        val cy = y.coerceIn(0, img.height - 1)
        return img.data[cy * img.width + cx]
    }

    /**
     * Extracts `[64 * 1024]` normalized grayscale tiles in `a1..h8` rank order (`tile = rank*8 + file`).
     */
    fun extractTiles(img: GrayImage, corners: BoardCorners): FloatArray {
        val cw = corners.x1 - corners.x0
        val ch = corners.y1 - corners.y0
        val board = FloatArray(BOARD_PX * BOARD_PX)
        for (ty in 0 until BOARD_PX) {
            val sy = corners.y0 + ((ty + 0.5f) * ch) / BOARD_PX - 0.5f
            val fy = floor(sy).toInt()
            val wy = sy - fy
            for (tx in 0 until BOARD_PX) {
                val sx = corners.x0 + ((tx + 0.5f) * cw) / BOARD_PX - 0.5f
                val fx = floor(sx).toInt()
                val wx = sx - fx
                val v =
                    sampleClamped(img, fx, fy) * (1f - wx) * (1f - wy) +
                        sampleClamped(img, fx + 1, fy) * wx * (1f - wy) +
                        sampleClamped(img, fx, fy + 1) * (1f - wx) * wy +
                        sampleClamped(img, fx + 1, fy + 1) * wx * wy
                board[ty * BOARD_PX + tx] = v / 255f
            }
        }

        val out = FloatArray(64 * TILE_INPUT_SIZE)
        for (rank in 0..7) {
            for (file in 0..7) {
                val tile = rank * 8 + file
                val srcY0 = (7 - rank) * TILE_PX
                val srcX0 = file * TILE_PX
                for (y in 0 until TILE_PX) {
                    val srcRow = (srcY0 + y) * BOARD_PX + srcX0
                    val dstRow = tile * TILE_INPUT_SIZE + y * TILE_PX
                    System.arraycopy(board, srcRow, out, dstRow, TILE_PX)
                }
            }
        }
        return out
    }

    /**
     * Bilinearly samples a perspective/tilted quadrilateral board into `[64 * 1024]` normalized
     * grayscale tiles in `a1..h8` rank order (`tile = rank*8 + file`).
     */
    fun extractTilesFromQuad(
        img: GrayImage,
        tlX: Float, tlY: Float,
        trX: Float, trY: Float,
        blX: Float, blY: Float,
        brX: Float, brY: Float
    ): FloatArray {
        val board = FloatArray(BOARD_PX * BOARD_PX)
        for (ty in 0 until BOARD_PX) {
            val v = (ty + 0.5f) / BOARD_PX
            val invV = 1f - v
            val leftX = tlX * invV + blX * v
            val leftY = tlY * invV + blY * v
            val rightX = trX * invV + brX * v
            val rightY = trY * invV + brY * v
            for (tx in 0 until BOARD_PX) {
                val u = (tx + 0.5f) / BOARD_PX
                val invU = 1f - u
                val sx = leftX * invU + rightX * u - 0.5f
                val sy = leftY * invU + rightY * u - 0.5f
                val fx = floor(sx).toInt()
                val fy = floor(sy).toInt()
                val wx = sx - fx
                val wy = sy - fy
                val valPx =
                    sampleClamped(img, fx, fy) * (1f - wx) * (1f - wy) +
                        sampleClamped(img, fx + 1, fy) * wx * (1f - wy) +
                        sampleClamped(img, fx, fy + 1) * (1f - wx) * wy +
                        sampleClamped(img, fx + 1, fy + 1) * wx * wy
                board[ty * BOARD_PX + tx] = valPx / 255f
            }
        }

        val out = FloatArray(64 * TILE_INPUT_SIZE)
        for (rank in 0..7) {
            for (file in 0..7) {
                val tile = rank * 8 + file
                val srcY0 = (7 - rank) * TILE_PX
                val srcX0 = file * TILE_PX
                for (y in 0 until TILE_PX) {
                    val srcRow = (srcY0 + y) * BOARD_PX + srcX0
                    val dstRow = tile * TILE_INPUT_SIZE + y * TILE_PX
                    System.arraycopy(board, srcRow, out, dstRow, TILE_PX)
                }
            }
        }
        return out
    }
}
