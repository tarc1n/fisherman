package com.tarc1n.fisherman.vision

import kotlin.math.abs
import kotlin.math.hypot

/**
 * Uncertainty-weighted, normalized multi-angle probability fusion for live ChessCam v6 frames.
 *
 * Key invariants:
 * - Never sums unnormalized log-probabilities (so holding the device still cannot fake 99%).
 * - Stabilizes 4-way (`0/90/180/270`) orientation against the running consensus board.
 * - Rejects blurry/occluded/non-board frames and resets cleanly after consecutive outliers.
 * - Tracks parallax/angle diversity from `(a8, h8, a1, h1)` corner geometry spread.
 */
class MultiAngleFusion {

    private val weightedProbSum = FloatArray(BoardSanityRules.NUM_SQUARES * BoardSanityRules.NUM_CLASSES)
    private val weightSum = FloatArray(BoardSanityRules.NUM_SQUARES)

    private var acceptedFrames = 0
    private var firstAcceptedAtMs = -1L
    private var lastAcceptedAtMs = -1L
    private var consecutiveHighUncFrames = 0
    private var consecutiveRejectedFrames = 0
    private var consecutiveOutliers = 0
    private var lastFusedConfidence = 0f
    private var lastMedianUncertainty = 1f
    private var lastCenters: List<SquareCenter> = emptyList()

    private var minSpanX = Float.POSITIVE_INFINITY
    private var maxSpanX = Float.NEGATIVE_INFINITY
    private var minSkew = Float.POSITIVE_INFINITY
    private var maxSkew = Float.NEGATIVE_INFINITY
    private var minCenterX = Float.POSITIVE_INFINITY
    private var maxCenterX = Float.NEGATIVE_INFINITY
    private var minCenterY = Float.POSITIVE_INFINITY
    private var maxCenterY = Float.NEGATIVE_INFINITY

    private var parityWeightedSum = 0f
    private var parityWeightTotal = 0f
    private var lastOrientation: FloatArray = FloatArray(0)
    private var lastAlignedTurns: Int = 0
    private var lastMotion: DeviceMotionSnapshot? = null
    private var minPitchDeg = Float.POSITIVE_INFINITY
    private var maxPitchDeg = Float.NEGATIVE_INFINITY
    private var firstAzimuthDeg = Float.NaN
    private var maxAzimuthDeltaDeg = 0f

    fun reset() {
        weightedProbSum.fill(0f)
        weightSum.fill(0f)
        acceptedFrames = 0
        firstAcceptedAtMs = -1L
        lastAcceptedAtMs = -1L
        consecutiveHighUncFrames = 0
        consecutiveRejectedFrames = 0
        consecutiveOutliers = 0
        lastFusedConfidence = 0f
        lastMedianUncertainty = 1f
        lastCenters = emptyList()
        minSpanX = Float.POSITIVE_INFINITY
        maxSpanX = Float.NEGATIVE_INFINITY
        minSkew = Float.POSITIVE_INFINITY
        maxSkew = Float.NEGATIVE_INFINITY
        minCenterX = Float.POSITIVE_INFINITY
        maxCenterX = Float.NEGATIVE_INFINITY
        maxCenterY = Float.NEGATIVE_INFINITY
        minCenterY = Float.POSITIVE_INFINITY
        parityWeightedSum = 0f
        parityWeightTotal = 0f
        lastOrientation = FloatArray(0)
        lastAlignedTurns = 0
        lastMotion = null
        minPitchDeg = Float.POSITIVE_INFINITY
        maxPitchDeg = Float.NEGATIVE_INFINITY
        firstAzimuthDeg = Float.NaN
        maxAzimuthDeltaDeg = 0f
    }

    fun shouldProbe2D(): Boolean = consecutiveHighUncFrames >= HIGH_UNC_2D_TRIGGER_FRAMES

    fun lastMedianUncertainty(): Float = lastMedianUncertainty

    fun shouldTryWarped2D(nowMs: Long = System.currentTimeMillis()): Boolean =
        acceptedFrames >= MONITOR_2D_MIN_FRAMES &&
            (lastMedianUncertainty > MONITOR_2D_UNC_THRESHOLD || lastFusedConfidence < MONITOR_2D_CONF_THRESHOLD)

    fun hasUsableResult(): Boolean = acceptedFrames > 0

    fun addFrame(
        frame: ChessCamFrameResult,
        nowMs: Long = System.currentTimeMillis(),
        squareColorParity: Float = 0f,
        motion: DeviceMotionSnapshot? = null
    ): LiveScanUiStatus {
        val validGate = isPlausibleBoardFrame(frame)
        if (!validGate) {
            consecutiveRejectedFrames++
            consecutiveHighUncFrames++
            if (consecutiveRejectedFrames >= LOCK_LOSS_RESET_FRAMES) {
                val savedHighUnc = consecutiveHighUncFrames
                reset()
                consecutiveHighUncFrames = savedHighUnc
            }
            val elapsed = if (firstAcceptedAtMs >= 0L) (nowMs - firstAcceptedAtMs).coerceAtLeast(0L) else 0L
            return buildStatus(
                hasBoardLock = acceptedFrames > 0,
                overlayCenters = emptyList(),
                elapsedMs = elapsed,
                motion = motion
            )
        }

        consecutiveRejectedFrames = 0
        consecutiveHighUncFrames = 0
        lastCenters = frame.centers
        lastMotion = motion

        // Motion-blur guard: keep board lock & overlay while skipping smeared fast-pan frames.
        if (motion != null && motion.hasGyro && motion.angularSpeedRadPerSec > MAX_ANGULAR_SPEED_RAD_S) {
            val elapsed = if (firstAcceptedAtMs >= 0L) (nowMs - firstAcceptedAtMs).coerceAtLeast(0L) else 0L
            return buildStatus(
                hasBoardLock = acceptedFrames > 0,
                overlayCenters = frame.centers,
                elapsedMs = elapsed,
                motion = motion
            )
        }

        var alignedTurns = 0
        val alignedProbs = if (acceptedFrames == 0) {
            val initialTurns = BoardSanityRules.inferOrientationQuarterTurns(
                frame.probs,
                frame.orientation,
                frame.centers,
                squareColorParity
            )
            alignedTurns = initialTurns
            BoardSanityRules.rotateProbs(frame.probs, initialTurns)
        } else {
            val consensus = currentNormalizedProbs()
            val (bestTurns, agreement) = bestRotationAgreement(consensus, frame.probs)
            if (agreement < MIN_CONSENSUS_AGREEMENT) {
                consecutiveOutliers++
                if (consecutiveOutliers >= OUTLIER_RESET_LIMIT) {
                    reset()
                    val turns = BoardSanityRules.inferOrientationQuarterTurns(
                        frame.probs,
                        frame.orientation,
                        frame.centers,
                        squareColorParity
                    )
                    consecutiveOutliers = 0
                    alignedTurns = turns
                    BoardSanityRules.rotateProbs(frame.probs, turns)
                } else {
                    val elapsed = if (firstAcceptedAtMs >= 0L) (nowMs - firstAcceptedAtMs).coerceAtLeast(0L) else 0L
                    return buildStatus(
                        hasBoardLock = true,
                        overlayCenters = frame.centers,
                        elapsedMs = elapsed,
                        motion = motion
                    )
                }
            } else {
                consecutiveOutliers = 0
                alignedTurns = bestTurns
                BoardSanityRules.rotateProbs(frame.probs, bestTurns)
            }
        }

        val alignedParity = if (alignedTurns % 2 == 0) squareColorParity else -squareColorParity
        val motionWeight = if (motion?.hasGyro == true) {
            1f / (1f + motion.angularSpeedRadPerSec * 1.5f)
        } else 1f
        val tiltWeight = computeTiltWeight(motion)
        val frameSensorWeight = motionWeight * tiltWeight

        if (abs(alignedParity) > 0.05f) {
            parityWeightedSum += alignedParity * frameSensorWeight
            parityWeightTotal += frameSensorWeight
        }
        lastOrientation = frame.orientation
        lastAlignedTurns = alignedTurns

        // Accumulate uncertainty- and sensor-weighted normalized probabilities.
        for (sq in 0 until BoardSanityRules.NUM_SQUARES) {
            val unc = frame.centers.getOrNull(sq)?.uncertainty?.takeIf { it.isFinite() } ?: frame.medianUncertainty
            val w = (1f / (unc.coerceAtLeast(0.005f) + 0.02f)) * frameSensorWeight
            weightSum[sq] += w
            val base = sq * BoardSanityRules.NUM_CLASSES
            for (c in 0 until BoardSanityRules.NUM_CLASSES) {
                weightedProbSum[base + c] += alignedProbs[base + c] * w
            }
        }

        if (acceptedFrames == 0) {
            firstAcceptedAtMs = nowMs
        }
        lastAcceptedAtMs = nowMs
        lastMedianUncertainty = frame.medianUncertainty
        acceptedFrames++
        updateParallax(frame.centers)
        updateMotionDiversity(motion)

        val elapsed = (nowMs - firstAcceptedAtMs).coerceAtLeast(0L)
        return buildStatus(
            hasBoardLock = true,
            overlayCenters = frame.centers,
            elapsedMs = elapsed,
            motion = motion
        )
    }

    fun finalizeResult(): VisionBoardResult? {
        if (acceptedFrames == 0) return null
        val fused = currentNormalizedProbs()
        val meanParity = if (parityWeightTotal > 0f) parityWeightedSum / parityWeightTotal else 0f
        val alignedCenters = if (lastCenters.size == BoardSanityRules.NUM_SQUARES) {
            rotateCenters(lastCenters, lastAlignedTurns)
        } else null
        val finalTurns = BoardSanityRules.inferOrientationQuarterTurns(
            probs = fused,
            orientation = lastOrientation,
            centers = alignedCenters,
            squareColorParity = meanParity
        )
        val finalProbs = BoardSanityRules.rotateProbs(fused, finalTurns)
        val finalAlignedCenters = alignedCenters?.let { rotateCenters(it, finalTurns) }
        val blackPov = finalAlignedCenters != null &&
            BoardSanityRules.isBlackNearestCamera(finalAlignedCenters)
        return BoardSanityRules.resolve(finalProbs, VisionSourceMode.THREE_D).copy(
            scannedFromBlackPov = blackPov
        )
    }

    private fun currentNormalizedProbs(): FloatArray {
        val out = FloatArray(BoardSanityRules.NUM_SQUARES * BoardSanityRules.NUM_CLASSES)
        for (sq in 0 until BoardSanityRules.NUM_SQUARES) {
            val w = weightSum[sq]
            val base = sq * BoardSanityRules.NUM_CLASSES
            if (w <= 0f) {
                out[base] = 1f
            } else {
                val inv = 1f / w
                for (c in 0 until BoardSanityRules.NUM_CLASSES) {
                    out[base + c] = weightedProbSum[base + c] * inv
                }
            }
        }
        return out
    }

    private fun bestRotationAgreement(consensus: FloatArray, candidate: FloatArray): Pair<Int, Float> {
        var bestTurns = 0
        var bestAgreement = -1f

        val consensusArgmax = IntArray(BoardSanityRules.NUM_SQUARES)
        val consensusConf = FloatArray(BoardSanityRules.NUM_SQUARES)
        for (i in 0 until BoardSanityRules.NUM_SQUARES) {
            val base = i * BoardSanityRules.NUM_CLASSES
            var bc = 0
            var bp = consensus[base]
            for (c in 1 until BoardSanityRules.NUM_CLASSES) {
                if (consensus[base + c] > bp) {
                    bp = consensus[base + c]
                    bc = c
                }
            }
            consensusArgmax[i] = bc
            consensusConf[i] = bp
        }

        for (turns in 0..3) {
            val rotated = BoardSanityRules.rotateProbs(candidate, turns)
            var matched = 0
            var compared = 0
            for (i in 0 until BoardSanityRules.NUM_SQUARES) {
                if (consensusConf[i] < 0.70f) continue
                val base = i * BoardSanityRules.NUM_CLASSES
                var bc = 0
                var bp = rotated[base]
                for (c in 1 until BoardSanityRules.NUM_CLASSES) {
                    if (rotated[base + c] > bp) {
                        bp = rotated[base + c]
                        bc = c
                    }
                }
                if (bp < 0.55f) continue
                compared++
                if (bc == consensusArgmax[i]) matched++
            }
            val agreement = if (compared == 0) 1f else matched.toFloat() / compared.toFloat()
            if (agreement > bestAgreement) {
                bestAgreement = agreement
                bestTurns = turns
            }
        }
        return bestTurns to bestAgreement.coerceAtLeast(0f)
    }

    private fun updateParallax(centers: List<SquareCenter>) {
        if (centers.size < 64) return
        val a8 = centers[0]
        val h8 = centers[7]
        val a1 = centers[56]
        val h1 = centers[63]
        if (!isValidCenter(a8) || !isValidCenter(h8) || !isValidCenter(a1) || !isValidCenter(h1)) return

        val topWidth = hypot(h8.x - a8.x, h8.y - a8.y)
        val bottomWidth = hypot(h1.x - a1.x, h1.y - a1.y)
        val spanX = (topWidth + bottomWidth) * 0.5f
        val skew = (topWidth - bottomWidth) / maxOf(topWidth, bottomWidth, 0.01f)
        val cx = (a8.x + h8.x + a1.x + h1.x) * 0.25f
        val cy = (a8.y + h8.y + a1.y + h1.y) * 0.25f

        minSpanX = minOf(minSpanX, spanX)
        maxSpanX = maxOf(maxSpanX, spanX)
        minSkew = minOf(minSkew, skew)
        maxSkew = maxOf(maxSkew, skew)
        minCenterX = minOf(minCenterX, cx)
        maxCenterX = maxOf(maxCenterX, cx)
        minCenterY = minOf(minCenterY, cy)
        maxCenterY = maxOf(maxCenterY, cy)
    }

    private fun updateMotionDiversity(motion: DeviceMotionSnapshot?) {
        if (motion == null || !motion.hasTilt) return
        val pitch = motion.pitchFromHorizontalDeg
        if (pitch.isFinite()) {
            minPitchDeg = minOf(minPitchDeg, pitch)
            maxPitchDeg = maxOf(maxPitchDeg, pitch)
        }
        val az = motion.azimuthDeg
        if (az.isFinite()) {
            if (firstAzimuthDeg.isNaN()) {
                firstAzimuthDeg = az
            } else {
                val delta = abs(az - firstAzimuthDeg) % 360f
                val shortest = if (delta > 180f) 360f - delta else delta
                maxAzimuthDeltaDeg = maxOf(maxAzimuthDeltaDeg, shortest)
            }
        }
    }

    private fun computeAngleDiversity(): Float {
        val visualDiversity = if (acceptedFrames < 2 || !minSpanX.isFinite()) {
            0f
        } else {
            val skewDelta = abs(maxSkew - minSkew) / 0.14f
            val scaleDelta = abs(maxSpanX - minSpanX) / 0.12f
            val panDelta = hypot(maxCenterX - minCenterX, maxCenterY - minCenterY) / 0.14f
            maxOf(skewDelta, scaleDelta, panDelta * 0.85f).coerceIn(0f, 1f)
        }
        val sensorDiversity = if (minPitchDeg.isFinite()) {
            maxOf((maxPitchDeg - minPitchDeg) / 12f, maxAzimuthDeltaDeg / 18f).coerceIn(0f, 1f)
        } else 0f
        return maxOf(visualDiversity, sensorDiversity)
    }

    private fun buildStatus(
        hasBoardLock: Boolean,
        overlayCenters: List<SquareCenter>,
        elapsedMs: Long,
        motion: DeviceMotionSnapshot? = lastMotion
    ): LiveScanUiStatus {
        if (acceptedFrames == 0) {
            return LiveScanUiStatus(
                hasBoardLock = false,
                source = VisionSourceMode.THREE_D,
                fusedConfidence = 0f,
                angleDiversity = 0f,
                progress = 0f,
                frameCount = 0,
                overlayCenters = overlayCenters,
                lowConfidenceCount = 64,
                readyToCapture = false
            )
        }
        val fused = currentNormalizedProbs()
        var confSum = 0f
        var lowCount = 0
        var nonEmptyCount = 0
        for (sq in 0 until BoardSanityRules.NUM_SQUARES) {
            val base = sq * BoardSanityRules.NUM_CLASSES
            var bestClass = 0
            var best = fused[base]
            for (c in 1 until BoardSanityRules.NUM_CLASSES) {
                if (fused[base + c] > best) {
                    best = fused[base + c]
                    bestClass = c
                }
            }
            if (bestClass != BoardSanityRules.IDX_EMPTY) nonEmptyCount++
            confSum += best
            if (best < 0.85f) lowCount++
        }
        val meanConf = (confSum / BoardSanityRules.NUM_SQUARES).coerceIn(0f, 1f)
        lastFusedConfidence = meanConf
        val diversity = computeAngleDiversity()
        val timeProg = (elapsedMs.toFloat() / MIN_FUSION_DURATION_MS.toFloat()).coerceIn(0f, 1f)
        val frameProg = (acceptedFrames.toFloat() / MIN_AUTO_CAPTURE_FRAMES.toFloat()).coerceIn(0f, 1f)
        val confProg = ((meanConf - 0.72f) / (AUTO_CAPTURE_CONFIDENCE - 0.72f)).coerceIn(0f, 1f)
        val divProg = (diversity / MIN_PARALLAX_DIVERSITY).coerceIn(0f, 1f)
        val progress = (0.35f * timeProg + 0.25f * frameProg + 0.20f * confProg + 0.20f * divProg)
            .coerceIn(0f, 0.94f)

        val ready = acceptedFrames >= MIN_AUTO_CAPTURE_FRAMES &&
            elapsedMs >= MIN_FUSION_DURATION_MS &&
            nonEmptyCount >= MIN_RAW_PIECES &&
            ((meanConf >= AUTO_CAPTURE_CONFIDENCE &&
                (diversity >= MIN_PARALLAX_DIVERSITY ||
                    (acceptedFrames >= MAX_FRAMES_WITHOUT_PARALLAX && elapsedMs >= STABLE_FALLBACK_DURATION_MS))) ||
                (acceptedFrames >= STABLE_FALLBACK_FRAMES &&
                    elapsedMs >= STABLE_FALLBACK_DURATION_MS &&
                    meanConf >= STABLE_FALLBACK_CONFIDENCE))

        return LiveScanUiStatus(
            hasBoardLock = hasBoardLock,
            source = VisionSourceMode.THREE_D,
            fusedConfidence = meanConf,
            angleDiversity = diversity,
            progress = if (ready) 1f else progress,
            frameCount = acceptedFrames,
            overlayCenters = overlayCenters,
            lowConfidenceCount = lowCount,
            readyToCapture = ready,
            isSteepOverhead = motion?.hasTilt == true &&
                motion.pitchFromHorizontalDeg > 75f &&
                hasBoardLock &&
                meanConf < 0.94f
        )
    }

    private fun isValidCenter(c: SquareCenter): Boolean =
        c.x.isFinite() && c.y.isFinite() && c.uncertainty.isFinite() &&
            c.x in -0.1f..1.1f && c.y in -0.1f..1.1f && c.uncertainty < 0.6f

    companion object {
        const val MAX_MED_UNC = 0.045f
        const val MAX_P90_UNC = 0.075f
        const val MIN_VALID_SQUARES = 50
        const val MIN_BOARD_SPAN = 0.28f
        const val MIN_FRAME_MEAN_PROB = 0.78f
        const val MIN_RAW_PIECES = 2
        const val MIN_CONSENSUS_AGREEMENT = 0.75f
        const val AUTO_CAPTURE_CONFIDENCE = 0.88f
        const val STABLE_FALLBACK_CONFIDENCE = 0.84f
        const val STABLE_FALLBACK_FRAMES = 18
        const val STABLE_FALLBACK_DURATION_MS = 2400L
        const val MIN_PARALLAX_DIVERSITY = 0.30f
        const val MIN_AUTO_CAPTURE_FRAMES = 10
        const val MIN_FUSION_DURATION_MS = 1600L
        const val MAX_FRAMES_WITHOUT_PARALLAX = 18
        const val MONITOR_2D_MIN_FRAMES = 3
        const val MONITOR_2D_UNC_THRESHOLD = 0.018f
        const val MONITOR_2D_CONF_THRESHOLD = 0.93f
        const val HIGH_UNC_2D_TRIGGER_FRAMES = 4
        const val LOCK_LOSS_RESET_FRAMES = 4
        const val MAX_ANGULAR_SPEED_RAD_S = 1.35f
        private const val OUTLIER_RESET_LIMIT = 5

        internal fun computeTiltWeight(motion: DeviceMotionSnapshot?): Float {
            if (motion == null || !motion.hasTilt) return 1f
            val pitch = motion.pitchFromHorizontalDeg
            return when {
                pitch < 30f -> 1.0f
                pitch <= 68f -> 1.25f
                pitch <= 76f -> 1.25f - ((pitch - 68f) / 8f) * 0.40f
                else -> 0.70f
            }
        }

        internal fun rotateCenters(centers: List<SquareCenter>, quarterTurnsCw: Int): List<SquareCenter> {
            val turns = ((quarterTurnsCw % 4) + 4) % 4
            if (turns == 0) return centers
            val out = ArrayList<SquareCenter>(centers.size)
            repeat(64) { out.add(SquareCenter(0f, 0f, 1f)) }
            for (r in 0..7) {
                for (c in 0..7) {
                    val (nr, nc) = when (turns) {
                        1 -> c to (7 - r)
                        2 -> (7 - r) to (7 - c)
                        else -> (7 - c) to r
                    }
                    out[nr * 8 + nc] = centers[r * 8 + c]
                }
            }
            return out
        }

        fun isPlausibleBoardFrame(frame: ChessCamFrameResult): Boolean {
            if (frame.medianUncertainty > MAX_MED_UNC || frame.validCount < MIN_VALID_SQUARES) return false
            if (!isPlausibleBoardGrid(frame.centers)) return false
            if (frame.probs.size < BoardSanityRules.NUM_SQUARES * BoardSanityRules.NUM_CLASSES) return false
            var pSum = 0f
            var nonEmpty = 0
            for (sq in 0 until BoardSanityRules.NUM_SQUARES) {
                val base = sq * BoardSanityRules.NUM_CLASSES
                var bc = 0
                var bp = frame.probs[base]
                for (c in 1 until BoardSanityRules.NUM_CLASSES) {
                    val p = frame.probs[base + c]
                    if (p > bp) {
                        bp = p
                        bc = c
                    }
                }
                pSum += bp
                if (bc != BoardSanityRules.IDX_EMPTY) nonEmpty++
            }
            val meanProb = pSum / BoardSanityRules.NUM_SQUARES
            return meanProb >= MIN_FRAME_MEAN_PROB && nonEmpty >= MIN_RAW_PIECES
        }

        fun isPlausibleBoardGrid(centers: List<SquareCenter>): Boolean {
            if (centers.size != BoardSanityRules.NUM_SQUARES) return false
            val sortedUncs = FloatArray(64) { i ->
                centers[i].uncertainty.takeIf { it.isFinite() } ?: 1f
            }.apply { sort() }
            if (sortedUncs[57] > MAX_P90_UNC) return false

            var minX = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            var validCount = 0
            for (c in centers) {
                if (c.x.isFinite() && c.y.isFinite() && c.uncertainty.isFinite() &&
                    c.x in -0.1f..1.1f && c.y in -0.1f..1.1f && c.uncertainty < 0.6f
                ) {
                    if (c.x < minX) minX = c.x
                    if (c.x > maxX) maxX = c.x
                    if (c.y < minY) minY = c.y
                    if (c.y > maxY) maxY = c.y
                    validCount++
                }
            }
            if (validCount < MIN_VALID_SQUARES) return false
            if ((maxX - minX) < MIN_BOARD_SPAN || (maxY - minY) < MIN_BOARD_SPAN) return false

            var rx = 0f
            var ry = 0f
            var rCount = 0
            for (r in 0..7) {
                for (c in 0..6) {
                    val a = centers[r * 8 + c]
                    val b = centers[r * 8 + c + 1]
                    if (a.x.isFinite() && a.y.isFinite() && b.x.isFinite() && b.y.isFinite()) {
                        rx += b.x - a.x
                        ry += b.y - a.y
                        rCount++
                    }
                }
            }
            var cx = 0f
            var cy = 0f
            var cCount = 0
            for (r in 0..6) {
                for (c in 0..7) {
                    val a = centers[r * 8 + c]
                    val b = centers[(r + 1) * 8 + c]
                    if (a.x.isFinite() && a.y.isFinite() && b.x.isFinite() && b.y.isFinite()) {
                        cx += b.x - a.x
                        cy += b.y - a.y
                        cCount++
                    }
                }
            }
            if (rCount < 40 || cCount < 40) return false
            rx /= rCount
            ry /= rCount
            cx /= cCount
            cy /= cCount
            val rLen = hypot(rx, ry)
            val cLen = hypot(cx, cy)
            if (rLen < 0.03f || cLen < 0.03f) return false

            // Reject collapsed/collinear dot clouds.
            val crossNorm = abs(rx * cy - ry * cx) / (rLen * cLen)
            if (crossNorm < 0.35f) return false

            var alignedRows = 0
            val rowLens = ArrayList<Float>(rCount)
            for (r in 0..7) {
                for (c in 0..6) {
                    val a = centers[r * 8 + c]
                    val b = centers[r * 8 + c + 1]
                    val dx = b.x - a.x
                    val dy = b.y - a.y
                    val len = hypot(dx, dy)
                    if (len > 1e-4f) {
                        rowLens.add(len)
                        if (((dx * rx + dy * ry) / (len * rLen)) >= 0.75f) {
                            alignedRows++
                        }
                    }
                }
            }
            var alignedCols = 0
            val colLens = ArrayList<Float>(cCount)
            for (r in 0..6) {
                for (c in 0..7) {
                    val a = centers[r * 8 + c]
                    val b = centers[(r + 1) * 8 + c]
                    val dx = b.x - a.x
                    val dy = b.y - a.y
                    val len = hypot(dx, dy)
                    if (len > 1e-4f) {
                        colLens.add(len)
                        if (((dx * cx + dy * cy) / (len * cLen)) >= 0.75f) {
                            alignedCols++
                        }
                    }
                }
            }
            if (alignedRows * 100 < rCount * 85 || alignedCols * 100 < cCount * 85) return false

            val medRowLen = medianOf(rowLens)
            val medColLen = medianOf(colLens)
            if (medRowLen <= 1e-4f || medColLen <= 1e-4f) return false

            var regularRows = 0
            var severeRowWarps = 0
            for (len in rowLens) {
                if (len in (0.45f * medRowLen)..(1.80f * medRowLen)) regularRows++
                if (len < 0.30f * medRowLen || len > 2.20f * medRowLen) severeRowWarps++
            }
            var regularCols = 0
            var severeColWarps = 0
            for (len in colLens) {
                if (len in (0.45f * medColLen)..(1.80f * medColLen)) regularCols++
                if (len < 0.30f * medColLen || len > 2.20f * medColLen) severeColWarps++
            }
            if (severeRowWarps >= 2 || severeColWarps >= 2) return false
            return regularRows * 100 >= rowLens.size * 85 && regularCols * 100 >= colLens.size * 85
        }

        private fun medianOf(values: List<Float>): Float {
            if (values.isEmpty()) return 0f
            val arr = values.toFloatArray()
            arr.sort()
            val mid = arr.size / 2
            return if (arr.size % 2 == 1) arr[mid] else (arr[mid - 1] + arr[mid]) * 0.5f
        }

        /**
         * Extrapolates the outer board corners `[tlX, tlY, trX, trY, blX, blY, brX, brY]`
         * outward by half a square (`0.5 / 7.0`) from the `(a8, h8, a1, h1)` square centers.
         */
        fun extrapolateOuterQuad(centers: List<SquareCenter>): FloatArray? {
            if (centers.size != 64) return null
            val a8 = centers[0]
            val h8 = centers[7]
            val a1 = centers[56]
            val h1 = centers[63]
            if (!a8.x.isFinite() || !a8.y.isFinite() || !h8.x.isFinite() || !h8.y.isFinite() ||
                !a1.x.isFinite() || !a1.y.isFinite() || !h1.x.isFinite() || !h1.y.isFinite()
            ) {
                return null
            }
            val k = 0.5f / 7.0f
            val topDx = (h8.x - a8.x) * k
            val topDy = (h8.y - a8.y) * k
            val botDx = (h1.x - a1.x) * k
            val botDy = (h1.y - a1.y) * k
            val leftDx = (a1.x - a8.x) * k
            val leftDy = (a1.y - a8.y) * k
            val rightDx = (h1.x - h8.x) * k
            val rightDy = (h1.y - h8.y) * k
            return floatArrayOf(
                a8.x - topDx - leftDx, a8.y - topDy - leftDy,
                h8.x + topDx - rightDx, h8.y + topDy - rightDy,
                a1.x - botDx + leftDx, a1.y - botDy + leftDy,
                h1.x + botDx + rightDx, h1.y + botDy + rightDy
            )
        }
    }
}
