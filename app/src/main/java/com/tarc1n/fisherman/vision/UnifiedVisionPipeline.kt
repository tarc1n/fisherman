package com.tarc1n.fisherman.vision

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable

/**
 * Offline 3D board -> 2D diagram coordinator shared by the live camera scanner,
 * gallery picker, and Android image share intents.
 *
 * All models are bundled inside `assets/vision/`, so board scanning works offline out of the box.
 */
class UnifiedVisionPipeline(context: Context) : Closeable {

    data class LiveFrameOutcome(
        val status: LiveScanUiStatus,
        val auto2DResult: VisionBoardResult? = null
    )

    private val appContext = context.applicationContext
    private val lock = Any()
    @Volatile
    private var closed = false
    private var chessCam: ChessCamInterpreter? = null
    private var recognizer2D: BoardRecognizer2D? = null

    private var last2DProbeMs = 0L
    private var pending2DResult: VisionBoardResult? = null
    private var pending2DAtMs = 0L

    fun resetLiveState() {
        last2DProbeMs = 0L
        pending2DResult = null
        pending2DAtMs = 0L
    }

    private fun ensureChessCam(): ChessCamInterpreter = synchronized(lock) {
        if (closed) throw CancellationException("UnifiedVisionPipeline closed")
        val existing = chessCam
        if (existing != null) return existing
        val created = ChessCamInterpreter.fromAsset(appContext.assets)
        chessCam = created
        return created
    }

    private fun ensureRecognizer2D(): BoardRecognizer2D = synchronized(lock) {
        if (closed) throw CancellationException("UnifiedVisionPipeline closed")
        val existing = recognizer2D
        if (existing != null) return existing
        val created = BoardRecognizer2D.loadFromAssets(appContext.assets)
        recognizer2D = created
        return created
    }

    suspend fun analyzeSingleImage(bitmap: Bitmap): VisionBoardResult? = withContext(Dispatchers.Default) {
        if (closed) return@withContext null

        val cam = ensureChessCam()
        val pass1 = cam.runSinglePass(bitmap)
        if (MultiAngleFusion.isPlausibleBoardFrame(pass1)) {
            val refined = cam.runTwoPass(bitmap)
            if (MultiAngleFusion.isPlausibleBoardFrame(refined)) {
                val lums = sampleSquareLuminances(bitmap, refined.centers)
                val parity = BoardSanityRules.computeSquareColorParity(lums, refined.probs)
                val turns = BoardSanityRules.inferOrientationQuarterTurns(
                    probs = refined.probs,
                    orientation = refined.orientation,
                    centers = refined.centers,
                    squareColorParity = parity
                )
                val oriented = BoardSanityRules.rotateProbs(refined.probs, turns)
                val result3D = BoardSanityRules.resolve(oriented, VisionSourceMode.THREE_D)
                val alignedCenters = MultiAngleFusion.rotateCenters(refined.centers, turns)
                val blackPov = BoardSanityRules.isBlackNearestCamera(alignedCenters)
                if (refined.medianUncertainty > MultiAngleFusion.MONITOR_2D_UNC_THRESHOLD ||
                    result3D.meanConfidence < MultiAngleFusion.MONITOR_2D_CONF_THRESHOLD
                ) {
                    val gray = bitmapToGray(bitmap)
                    val rec = ensureRecognizer2D()
                    val hough2D = rec.recognize(gray, requirePlausible = false)
                    val candidate2D = hough2D ?: MultiAngleFusion.extrapolateOuterQuad(refined.centers)?.let { quad ->
                        rec.recognizeFromQuad(
                            gray,
                            quad[0] * gray.width, quad[1] * gray.height,
                            quad[2] * gray.width, quad[3] * gray.height,
                            quad[4] * gray.width, quad[5] * gray.height,
                            quad[6] * gray.width, quad[7] * gray.height
                        )
                    }
                    if (candidate2D != null && candidate2D.isPlausible &&
                        candidate2D.meanConfidence >= result3D.meanConfidence
                    ) {
                        return@withContext candidate2D
                    }
                }
                return@withContext result3D.copy(scannedFromBlackPov = blackPov)
            }
        }

        // Automatically switch to 2D board pipeline for flat screenshots or printed book diagrams.
        val gray = bitmapToGray(bitmap)
        ensureRecognizer2D().recognize(gray, requirePlausible = false)
    }

    suspend fun analyzeLiveFrame(
        bitmap: Bitmap,
        fusion: MultiAngleFusion,
        motion: DeviceMotionSnapshot? = null
    ): LiveFrameOutcome = withContext(Dispatchers.Default) {
        if (closed) {
            return@withContext LiveFrameOutcome(
                status = LiveScanUiStatus(
                    hasBoardLock = false,
                    source = VisionSourceMode.THREE_D,
                    fusedConfidence = 0f,
                    angleDiversity = 0f,
                    progress = 0f,
                    frameCount = 0,
                    overlayCenters = emptyList(),
                    lowConfidenceCount = 64,
                    readyToCapture = false
                )
            )
        }

        val now = SystemClock.elapsedRealtime()
        val cam = ensureChessCam()
        val frame = cam.runTwoPass(bitmap)
        val parity = if (MultiAngleFusion.isPlausibleBoardFrame(frame)) {
            BoardSanityRules.computeSquareColorParity(
                sampleSquareLuminances(bitmap, frame.centers),
                frame.probs
            )
        } else 0f
        val status = fusion.addFrame(frame, now, squareColorParity = parity, motion = motion)

        // For 2D monitor screens locked by ChessCam at elevated uncertainty or moderate confidence,
        // run full Hough-based 2D recognition first (quad fallback second) before 3D captures.
        if (fusion.shouldTryWarped2D(now) && now - last2DProbeMs >= TWO_D_PROBE_COOLDOWN_MS) {
            last2DProbeMs = now
            val gray = bitmapToGray(bitmap)
            val rec = ensureRecognizer2D()
            val hough2D = rec.recognize(gray, requirePlausible = true)
            val candidate2D = hough2D ?: MultiAngleFusion.extrapolateOuterQuad(frame.centers)?.let { quad ->
                rec.recognizeFromQuad(
                    gray,
                    quad[0] * gray.width, quad[1] * gray.height,
                    quad[2] * gray.width, quad[3] * gray.height,
                    quad[4] * gray.width, quad[5] * gray.height,
                    quad[6] * gray.width, quad[7] * gray.height
                )
            }
            if (candidate2D != null && candidate2D.isPlausible &&
                candidate2D.meanConfidence >= WARPED_2D_LIVE_ACCEPT_CONF &&
                (candidate2D.meanConfidence >= status.fusedConfidence - 0.02f || fusion.lastMedianUncertainty() > 0.020f)
            ) {
                return@withContext confirmOrStage2D(candidate2D, status, now)
            }
        }

        // When uncertainty stays high across several consecutive frames, probe 2D board recognition.
        if (fusion.shouldProbe2D() && now - last2DProbeMs >= TWO_D_PROBE_COOLDOWN_MS) {
            last2DProbeMs = now
            val gray = bitmapToGray(bitmap)
            val result2D = ensureRecognizer2D().recognize(gray, requirePlausible = true)
            if (result2D != null && result2D.isPlausible && result2D.nonEmptyCount >= 2 &&
                result2D.meanConfidence >= TWO_D_LIVE_ACCEPT_CONF
            ) {
                return@withContext confirmOrStage2D(result2D, status, now)
            }
            pending2DResult = null
            pending2DAtMs = 0L
        }

        // Hold off 3D auto-capture if a valid 2D board read is awaiting its confirming frame.
        if (pending2DResult != null && (now - pending2DAtMs) <= PENDING_2D_TTL_MS) {
            return@withContext LiveFrameOutcome(
                status = status.copy(
                    source = VisionSourceMode.TWO_D,
                    progress = maxOf(status.progress, 0.65f),
                    readyToCapture = false
                )
            )
        }

        LiveFrameOutcome(status = status)
    }

    private fun confirmOrStage2D(
        result2D: VisionBoardResult,
        baseStatus: LiveScanUiStatus,
        now: Long
    ): LiveFrameOutcome {
        val prev = pending2DResult
        val confirmed = prev != null &&
            (now - pending2DAtMs) <= PENDING_2D_TTL_MS &&
            countMatchingSquares(prev.placement, result2D.placement) >= MIN_2D_CONFIRM_MATCHES
        if (confirmed) {
            pending2DResult = null
            pending2DAtMs = 0L
            val prevProbs = prev.probsA8ToH1
            val currProbs = result2D.probsA8ToH1
            val final2D = if (prevProbs != null && currProbs != null && prevProbs.size == currProbs.size) {
                val fusedProbs = FloatArray(currProbs.size) { (prevProbs[it] + currProbs[it]) * 0.5f }
                BoardSanityRules.resolve(fusedProbs, VisionSourceMode.TWO_D).copy(
                    scannedFromBlackPov = result2D.scannedFromBlackPov
                )
            } else {
                if (result2D.meanConfidence >= prev.meanConfidence) result2D else prev
            }
            return LiveFrameOutcome(
                status = baseStatus.copy(
                    hasBoardLock = true,
                    source = VisionSourceMode.TWO_D,
                    fusedConfidence = final2D.meanConfidence,
                    progress = 1f,
                    lowConfidenceCount = final2D.lowConfidenceSquares.size,
                    readyToCapture = true
                ),
                auto2DResult = final2D
            )
        }
        pending2DResult = result2D
        pending2DAtMs = now
        return LiveFrameOutcome(
            status = baseStatus.copy(
                hasBoardLock = true,
                source = VisionSourceMode.TWO_D,
                fusedConfidence = result2D.meanConfidence,
                progress = maxOf(baseStatus.progress, 0.58f),
                lowConfidenceCount = result2D.lowConfidenceSquares.size,
                readyToCapture = false
            ),
            auto2DResult = null
        )
    }

    override fun close() {
        val camToClose = synchronized(lock) {
            closed = true
            val c = chessCam
            chessCam = null
            recognizer2D = null
            c
        }
        runCatching { camToClose?.close() }
    }

    private fun sampleSquareLuminances(bitmap: Bitmap, centers: List<SquareCenter>): FloatArray {
        val out = FloatArray(BoardSanityRules.NUM_SQUARES) { Float.NaN }
        if (centers.size < BoardSanityRules.NUM_SQUARES) return out
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return out
        for (i in 0 until BoardSanityRules.NUM_SQUARES) {
            val c = centers[i]
            if (!c.x.isFinite() || !c.y.isFinite()) continue
            val px = (c.x * w).toInt()
            val py = (c.y * h).toInt()
            if (px !in 0 until w || py !in 0 until h) continue
            var sum = 0f
            var count = 0
            val y0 = (py - 1).coerceAtLeast(0)
            val y1 = (py + 1).coerceAtMost(h - 1)
            val x0 = (px - 1).coerceAtLeast(0)
            val x1 = (px + 1).coerceAtMost(w - 1)
            for (y in y0..y1) {
                for (x in x0..x1) {
                    val col = bitmap.getPixel(x, y)
                    val r = (col shr 16) and 0xFF
                    val g = (col shr 8) and 0xFF
                    val b = col and 0xFF
                    sum += 0.299f * r + 0.587f * g + 0.114f * b
                    count++
                }
            }
            if (count > 0) out[i] = sum / count
        }
        return out
    }

    private fun bitmapToGray(bitmap: Bitmap): GridDetector2D.GrayImage {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        val scaled = if (maxSide > 1024) {
            val ratio = 1024f / maxSide.toFloat()
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * ratio).toInt().coerceAtLeast(1),
                (bitmap.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else bitmap
        return try {
            val w = scaled.width
            val h = scaled.height
            val pixels = IntArray(w * h)
            scaled.getPixels(pixels, 0, w, 0, 0, w, h)
            GridDetector2D.argbToGray(pixels, w, h)
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    companion object {
        private const val TWO_D_PROBE_COOLDOWN_MS = 450L
        private const val TWO_D_LIVE_ACCEPT_CONF = 0.84f
        private const val WARPED_2D_LIVE_ACCEPT_CONF = 0.84f
        private const val PENDING_2D_TTL_MS = 2500L
        private const val MIN_2D_CONFIRM_MATCHES = 56

        internal fun countMatchingSquares(placementA: String, placementB: String): Int {
            val a = expandPlacement(placementA)
            val b = expandPlacement(placementB)
            if (a.length != 64 || b.length != 64) return 0
            var matches = 0
            for (i in 0 until 64) {
                if (a[i] == b[i]) matches++
            }
            return matches
        }

        private fun expandPlacement(placement: String): String = buildString(64) {
            for (ch in placement) {
                when {
                    ch == '/' -> Unit
                    ch in '1'..'8' -> repeat(ch - '0') { append('.') }
                    else -> append(ch)
                }
            }
        }
    }
}
