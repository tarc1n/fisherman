package com.tarc1n.fisherman

import com.tarc1n.fisherman.chess.ChessBoard
import com.tarc1n.fisherman.chess.FenValidationError
import com.tarc1n.fisherman.chess.PieceColor
import com.tarc1n.fisherman.chess.Square
import com.tarc1n.fisherman.vision.BoardSanityRules
import com.tarc1n.fisherman.vision.ChessCamFrameResult
import com.tarc1n.fisherman.vision.DeviceMotionSnapshot
import com.tarc1n.fisherman.vision.GridDetector2D
import com.tarc1n.fisherman.vision.BoardRecognizer2D
import com.tarc1n.fisherman.vision.TileNet2D
import com.tarc1n.fisherman.vision.MultiAngleFusion
import com.tarc1n.fisherman.vision.SquareCenter
import com.tarc1n.fisherman.vision.UnifiedVisionPipeline
import com.tarc1n.fisherman.vision.VisionSourceMode
import com.tarc1n.fisherman.ui.screens.rotateSquareIndex90Cw
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class VisionPipelineTest {

    private fun emptyProbs(): FloatArray {
        val probs = FloatArray(64 * 13)
        for (i in 0 until 64) probs[i * 13] = 1f
        return probs
    }

    private fun setSquare(probs: FloatArray, a8Idx: Int, cls: Int, conf: Float) {
        val base = a8Idx * 13
        for (c in 0 until 13) probs[base + c] = 0f
        probs[base + cls] = conf
        probs[base + BoardSanityRules.IDX_EMPTY] = (1f - conf).coerceAtLeast(0f)
    }

    private fun makeUniformCenters(unc: Float = 0.01f, perspectiveFactor: Float = 0f): List<SquareCenter> =
        List(64) { idx ->
            val r = idx / 8
            val c = idx % 8
            // Top ranks contract while bottom ranks widen to simulate real camera perspective tilt.
            val rowScale = 1f + (if (r < 4) -perspectiveFactor else perspectiveFactor)
            val x = 0.5f + (c - 3.5f) * 0.1f * rowScale
            val y = 0.1f + r * 0.1f
            SquareCenter(x, y, unc)
        }

    @Test
    fun boardSanityRepairsKingsBackRankPawnsAndMapsCoordinates() {
        val probs = emptyProbs()
        // Place White rook on a1 (idx 56), White pawn illegally on e8 (idx 4),
        // two White kings (e1 idx 60 strong, d2 idx 51 weaker), and NO Black king.
        setSquare(probs, 56, BoardSanityRules.IDX_WHITE_ROOK, 0.98f)
        setSquare(probs, 4, BoardSanityRules.IDX_WHITE_PAWN, 0.90f)
        // Make Black king slightly likely on g8 (idx 6) so missing-king repair picks it.
        probs[6 * 13 + BoardSanityRules.IDX_BLACK_KING] = 0.35f
        probs[6 * 13 + BoardSanityRules.IDX_EMPTY] = 0.65f

        setSquare(probs, 60, BoardSanityRules.IDX_WHITE_KING, 0.97f)
        setSquare(probs, 51, BoardSanityRules.IDX_WHITE_KING, 0.62f)
        setSquare(probs, 51, BoardSanityRules.IDX_WHITE_KING, 0.62f)

        val result = BoardSanityRules.resolve(probs, VisionSourceMode.THREE_D)
        assertEquals(1, result.placement.count { it == 'K' })
        assertEquals(1, result.placement.count { it == 'k' })
        // Rank 8 must not contain any pawn.
        val rank8 = result.placement.split('/').first()
        assertFalse(rank8.contains('P') || rank8.contains('p'))
        // White rook mapped to Fisherman's Square.fromAlgebraic("a1") == 0.
        assertEquals(0.98f, result.confidences[Square.fromAlgebraic("a1")!!], 1e-4f)
        // Overridden squares (e8 pawn, d2 extra king, g8 inserted black king) flagged low confidence.
        assertTrue(Square.fromAlgebraic("e8")!! in result.lowConfidenceSquares)
        assertTrue(Square.fromAlgebraic("d2")!! in result.lowConfidenceSquares)
        assertTrue(Square.fromAlgebraic("g8")!! in result.lowConfidenceSquares)
    }

    @Test
    fun rotateProbsHandlesQuarterTurnsAndInversion() {
        val probs = emptyProbs()
        // Put White king at a8 (r=0, c=0).
        setSquare(probs, 0, BoardSanityRules.IDX_WHITE_KING, 0.99f)
        val rot90 = BoardSanityRules.rotateProbs(probs, 1)
        // 90 CW moves (0,0) -> (0,7) = h8 (idx 7).
        assertTrue(rot90[7 * 13 + BoardSanityRules.IDX_WHITE_KING] > 0.9f)
        val rot180 = BoardSanityRules.rotateProbs(probs, 2)
        // 180 moves (0,0) -> (7,7) = h1 (idx 63).
        assertTrue(rot180[63 * 13 + BoardSanityRules.IDX_WHITE_KING] > 0.9f)
        val rot360 = BoardSanityRules.rotateProbs(rot180, 2)
        assertTrue(rot360[0 * 13 + BoardSanityRules.IDX_WHITE_KING] > 0.9f)
    }

    @Test
    fun multiAngleFusionGatesHighUncertaintyStabilizesRotationAndAutoCaptures() {
        val fusion = MultiAngleFusion()
        val base = emptyProbs()
        setSquare(base, 60, BoardSanityRules.IDX_WHITE_KING, 0.98f)
        setSquare(base, 4, BoardSanityRules.IDX_BLACK_KING, 0.98f)
        setSquare(base, 52, BoardSanityRules.IDX_WHITE_PAWN, 0.97f)
        setSquare(base, 12, BoardSanityRules.IDX_BLACK_PAWN, 0.97f)

        // Feed 6 high-uncertainty frames -> triggers 2D probe, never locks 3D.
        repeat(6) {
            val status = fusion.addFrame(
                ChessCamFrameResult(
                    probs = base,
                    centers = makeUniformCenters(unc = 0.18f),
                    orientation = FloatArray(128),
                    validCount = 64,
                    medianUncertainty = 0.18f,
                    inferenceMs = 4
                )
            )
            assertFalse(status.hasBoardLock)
        }
        assertTrue(fusion.shouldProbe2D())
        assertNull(fusion.finalizeResult())

        // Now feed valid 3D frames with small parallax skew + one 180-degree rotated frame.
        // Auto-capture must wait for BOTH MIN_AUTO_CAPTURE_FRAMES (10) AND MIN_FUSION_DURATION_MS (1600ms).
        fusion.reset()
        val t0 = 10_000L
        var lastStatus = fusion.addFrame(
            ChessCamFrameResult(base, makeUniformCenters(0.01f, perspectiveFactor = 0f), FloatArray(128), 64, 0.01f, 4),
            nowMs = t0
        )
        assertTrue(lastStatus.hasBoardLock)
        assertFalse(lastStatus.readyToCapture)

        val rotated180 = BoardSanityRules.rotateProbs(base, 2)
        // First 9 follow-up frames spanning only 900ms must NOT trigger capture yet.
        for (i in 1..9) {
            val tilt = 0.01f * i
            val probs = if (i == 2) rotated180 else base
            lastStatus = fusion.addFrame(
                ChessCamFrameResult(probs, makeUniformCenters(0.01f, perspectiveFactor = tilt), FloatArray(128), 64, 0.01f, 4),
                nowMs = t0 + i * 100L
            )
            assertFalse("Must wait for AF/fusion duration at frame $i", lastStatus.readyToCapture)
        }
        // Once elapsed >= 1600ms with >= 10 frames and parallax, auto-capture fires cleanly.
        lastStatus = fusion.addFrame(
            ChessCamFrameResult(base, makeUniformCenters(0.01f, perspectiveFactor = 0.10f), FloatArray(128), 64, 0.01f, 4),
            nowMs = t0 + 1700L
        )
        assertTrue(lastStatus.fusedConfidence >= MultiAngleFusion.AUTO_CAPTURE_CONFIDENCE)
        assertTrue(lastStatus.readyToCapture)
        val finalRes = fusion.finalizeResult()
        assertNotNull(finalRes)
        assertEquals("4k3/4p3/8/8/8/8/4P3/4K3", finalRes!!.placement)
    }

    @Test
    fun rejectsNoiseDotCloudsEmptyBoardsAndClearsStaleLock() {
        // Clumped/jumbled dot cloud (simulates wooden desk / covered lens).
        val clumped = List(64) { idx ->
            SquareCenter(
                x = 0.45f + ((idx * 17) % 13) * 0.01f,
                y = 0.45f + ((idx * 29) % 11) * 0.01f,
                uncertainty = 0.02f
            )
        }
        assertFalse(MultiAngleFusion.isPlausibleBoardGrid(clumped))

        // Valid tilted 8x8 grid passes.
        assertTrue(MultiAngleFusion.isPlausibleBoardGrid(makeUniformCenters(0.02f, perspectiveFactor = 0.08f)))

        // All-empty frame is rejected even with clean grid.
        val fusion = MultiAngleFusion()
        val emptyFrame = ChessCamFrameResult(
            emptyProbs(), makeUniformCenters(0.01f), FloatArray(128), 64, 0.01f, 4
        )
        assertFalse(MultiAngleFusion.isPlausibleBoardFrame(emptyFrame))
        assertFalse(fusion.addFrame(emptyFrame).hasBoardLock)

        // Lock-loss reset: lock on valid monitor-style frame (0.88 conf), then feed 4 rejected frames.
        val monitor = emptyProbs()
        setSquare(monitor, 60, BoardSanityRules.IDX_WHITE_KING, 0.88f)
        setSquare(monitor, 4, BoardSanityRules.IDX_BLACK_KING, 0.88f)
        val validMonitorFrame = ChessCamFrameResult(
            monitor, makeUniformCenters(0.025f), FloatArray(128), 64, 0.025f, 4
        )
        assertTrue(fusion.addFrame(validMonitorFrame).hasBoardLock)

        val badFrame = ChessCamFrameResult(
            monitor, clumped, FloatArray(128), 64, 0.12f, 4
        )
        repeat(3) {
            val st = fusion.addFrame(badFrame)
            assertTrue(st.overlayCenters.isEmpty())
        }
        val afterLoss = fusion.addFrame(badFrame)
        assertFalse(afterLoss.hasBoardLock)
        assertEquals(0f, afterLoss.progress, 1e-4f)
        assertNull(fusion.finalizeResult())
    }

    @Test
    fun quadWarpAndStrict2DPlausibilityWorkCleanly() = runBlocking {
        // Build synthetic checkerboard and extract via slightly tilted quad.
        val size = 320
        val boardStart = 32
        val tilePx = 32
        val pixels = IntArray(size * size) { 0xFFFFFFFF.toInt() }
        for (r in 0..7) {
            for (c in 0..7) {
                val color = if ((r + c) % 2 == 0) 0xFFEEEEEE.toInt() else 0xFF444444.toInt()
                val y0 = boardStart + r * tilePx
                val x0 = boardStart + c * tilePx
                for (y in y0 until y0 + tilePx) {
                    for (x in x0 until x0 + tilePx) {
                        pixels[y * size + x] = color
                    }
                }
            }
        }
        val gray = GridDetector2D.argbToGray(pixels, size, size)
        val quadTiles = GridDetector2D.extractTilesFromQuad(
            gray,
            32f, 32f,
            288f, 32f,
            32f, 288f,
            288f, 288f
        )
        assertEquals(64 * 1024, quadTiles.size)
        // a1 (tile 0) dark, a8 (tile 56) light.
        assertTrue(quadTiles[0 * 1024 + 512] < quadTiles[56 * 1024 + 512])

        // Empty synthetic board with real weights (if present) must be rejected under requirePlausible = true.
        val v2 = File(
            "src/main/assets/vision/chess-tiles-v2.onnx"
        )
        val pr = File(
            "src/main/assets/vision/chess-tiles-print-v1.onnx"
        )
        if (v2.exists() && pr.exists()) {
            val rec = BoardRecognizer2D.loadFromFiles(v2, pr)
            assertNull(rec.recognize(gray, requirePlausible = true))
        }
    }

    @Test
    fun readTogetherPreservesPrimaryConfidenceWhenBothAgreeAndTriggersMonitorRouting() {
        val p1 = emptyProbs()
        val p2 = emptyProbs()
        // Tile 0: both agree on class 1 (White king in tile CNN order), p1 is more confident (0.90 vs 0.60).
        p1[0] = 0.05f; p1[1] = 0.90f; p1[2] = 0.05f
        p2[0] = 0.20f; p2[1] = 0.60f; p2[2] = 0.20f
        // Tile 1: disagree (p1 -> class 1 @ 0.55, p2 -> class 2 @ 0.80) -> average used.
        val b1 = 13
        p1[b1] = 0f; p1[b1 + 1] = 0.55f; p1[b1 + 2] = 0.45f
        p2[b1] = 0f; p2[b1 + 1] = 0.20f; p2[b1 + 2] = 0.80f

        val combined = BoardRecognizer2D.combineWithReadTogether(p1, p2)
        assertEquals(0.90f, combined[1], 1e-4f)
        assertEquals(0.375f, combined[b1 + 1], 1e-4f)
        assertEquals(0.625f, combined[b1 + 2], 1e-4f)

        // Monitor-style frames (med_unc = 0.030, meanP ~ 0.89) trigger early 2D routing after 3 frames.
        val monitorProbs = emptyProbs()
        setSquare(monitorProbs, 60, BoardSanityRules.IDX_WHITE_KING, 0.88f)
        setSquare(monitorProbs, 4, BoardSanityRules.IDX_BLACK_KING, 0.88f)
        val monitorFusion = MultiAngleFusion()
        repeat(3) {
            monitorFusion.addFrame(
                ChessCamFrameResult(monitorProbs, makeUniformCenters(0.030f), FloatArray(128), 64, 0.030f, 4),
                nowMs = 1000L + it * 100L
            )
        }
        assertTrue(monitorFusion.shouldTryWarped2D(1200L))

        // Crisp 3D OTB frames (med_unc = 0.010, meanP ~ 0.99) stay on the 3D path.
        val otbProbs = emptyProbs()
        setSquare(otbProbs, 60, BoardSanityRules.IDX_WHITE_KING, 0.99f)
        setSquare(otbProbs, 4, BoardSanityRules.IDX_BLACK_KING, 0.99f)
        val otbFusion = MultiAngleFusion()
        repeat(3) {
            otbFusion.addFrame(
                ChessCamFrameResult(otbProbs, makeUniformCenters(0.010f), FloatArray(128), 64, 0.010f, 4),
                nowMs = 1000L + it * 100L
            )
        }
        assertFalse(otbFusion.shouldTryWarped2D(1200L))
    }

    @Test
    fun deadZoneFramesTrigger2DProbeAndPlacementMatchingWorks() {
        val probs = emptyProbs()
        setSquare(probs, 60, BoardSanityRules.IDX_WHITE_KING, 0.88f)
        setSquare(probs, 4, BoardSanityRules.IDX_BLACK_KING, 0.88f)
        val fusion = MultiAngleFusion()
        // med_unc = 0.06 sits inside the old 0.045..0.08 dead zone -> must still trigger shouldProbe2D() after 4 frames.
        val deadZoneFrame = ChessCamFrameResult(
            probs, makeUniformCenters(0.06f), FloatArray(128), 64, 0.06f, 4
        )
        repeat(3) {
            fusion.addFrame(deadZoneFrame, nowMs = 1000L + it * 100L)
            assertFalse(fusion.shouldProbe2D())
        }
        fusion.addFrame(deadZoneFrame, nowMs = 1400L)
        assertTrue(fusion.shouldProbe2D())

        val fenA = "2qr2k1/1b3ppp/p2p2n1/1p5Q/3R4/2P3B1/PP3PPP/5NK1"
        val fenTwoDiff = "2qr2k1/1b3ppp/p2p2n1/1p5Q/3R4/2P3B1/PP3PPP/5N2" // 1 diff
        val fenUnrelated = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR"
        assertEquals(64, UnifiedVisionPipeline.countMatchingSquares(fenA, fenA))
        assertEquals(63, UnifiedVisionPipeline.countMatchingSquares(fenA, fenTwoDiff))
        assertTrue(UnifiedVisionPipeline.countMatchingSquares(fenA, fenUnrelated) < 56)
    }

    @Test
    fun gridDetector2DFindsSyntheticCheckerboardAndExtractsTiles() {
        val size = 320
        val boardStart = 32
        val tilePx = 32
        val pixels = IntArray(size * size) { 0xFFFFFFFF.toInt() }
        for (r in 0..7) {
            for (c in 0..7) {
                val color = if ((r + c) % 2 == 0) 0xFFEEEEEE.toInt() else 0xFF444444.toInt()
                val y0 = boardStart + r * tilePx
                val x0 = boardStart + c * tilePx
                for (y in y0 until y0 + tilePx) {
                    for (x in x0 until x0 + tilePx) {
                        pixels[y * size + x] = color
                    }
                }
            }
        }
        val gray = GridDetector2D.argbToGray(pixels, size, size)
        val candidates = GridDetector2D.detectCandidates(gray)
        assertTrue("Expected at least one board candidate", candidates.isNotEmpty())
        val box = candidates.first()
        assertTrue(abs(box.x0 - boardStart) < 12f)
        assertTrue(abs(box.y0 - boardStart) < 12f)
        assertTrue(abs(box.x1 - (boardStart + 256)) < 12f)
        assertTrue(abs(box.y1 - (boardStart + 256)) < 12f)

        val tiles = GridDetector2D.extractTiles(gray, box)
        assertEquals(64 * 1024, tiles.size)
        // a1 (tile 0) is dark, a8 (tile 56) is light.
        assertTrue(tiles[0 * 1024 + 512] < tiles[56 * 1024 + 512])
    }

    @Test
    fun gridDetector2DRecoversFromEdgeLineAndDiagonalTileShift() {
        val size = 400
        val boardX = 48
        val boardY = 56
        val tilePx = 36
        val boardSpan = tilePx * 8
        val pixels = IntArray(size * size) { 0xFF1A1A1A.toInt() }
        // Bright header strip mimicking video player chrome above the board.
        for (y in 0..40) {
            for (x in 0 until size) {
                pixels[y * size + x] = 0xFFEAEAEA.toInt()
            }
        }
        for (r in 0..7) {
            for (c in 0..7) {
                val color = if ((r + c) % 2 == 0) 0xFFEEEEEE.toInt() else 0xFF444444.toInt()
                val y0 = boardY + r * tilePx
                val x0 = boardX + c * tilePx
                for (y in y0 until y0 + tilePx) {
                    for (x in x0 until x0 + tilePx) {
                        pixels[y * size + x] = color
                    }
                }
            }
        }
        val gray = GridDetector2D.argbToGray(pixels, size, size)
        val trueBox = GridDetector2D.BoardCorners(
            boardX.toFloat(),
            boardY.toFloat(),
            (boardX + boardSpan).toFloat(),
            (boardY + boardSpan).toFloat()
        )
        val shiftedUpLeft = GridDetector2D.BoardCorners(12f, 20f, 300f, 308f)
        val shiftedDownRight = GridDetector2D.BoardCorners(84f, 92f, 372f, 380f)

        val fixedUpLeft = GridDetector2D.repairTileShift(gray, shiftedUpLeft)
        val fixedDownRight = GridDetector2D.repairTileShift(gray, shiftedDownRight)
        for (fixed in listOf(fixedUpLeft, fixedDownRight)) {
            assertTrue("Expected x0≈$boardX got ${fixed.x0}", abs(fixed.x0 - trueBox.x0) < 4f)
            assertTrue("Expected y0≈$boardY got ${fixed.y0}", abs(fixed.y0 - trueBox.y0) < 4f)
            assertTrue("Expected x1≈${trueBox.x1} got ${fixed.x1}", abs(fixed.x1 - trueBox.x1) < 4f)
            assertTrue("Expected y1≈${trueBox.y1} got ${fixed.y1}", abs(fixed.y1 - trueBox.y1) < 4f)
        }

        val overhanging = GridDetector2D.BoardCorners(-12f, -12f, 276f, 276f)
        val trueBd = GridDetector2D.boardness(gray, trueBox)
        val overhangBd = GridDetector2D.boardness(gray, overhanging)
        assertTrue(
            "Expected overhanging boardness ($overhangBd) < true boardness ($trueBd) - 0.15",
            overhangBd < trueBd - 0.15f
        )

        val candidates = GridDetector2D.detectCandidates(gray)
        assertTrue("Expected at least one board candidate", candidates.isNotEmpty())
        val top = candidates.first()
        assertTrue("Expected top x0≈$boardX got ${top.x0}", abs(top.x0 - trueBox.x0) < 8f)
        assertTrue("Expected top y0≈$boardY got ${top.y0}", abs(top.y0 - trueBox.y0) < 8f)
        assertTrue("Expected top x1≈${trueBox.x1} got ${top.x1}", abs(top.x1 - trueBox.x1) < 8f)
        assertTrue("Expected top y1≈${trueBox.y1} got ${top.y1}", abs(top.y1 - trueBox.y1) < 8f)
    }

    @Test
    fun candidateScoring2DPrefersHigherBoardnessAndBothKings() {
        val trueCandidate = BoardRecognizer2D.scoreCandidate(
            meanConf = 0.87f,
            boardness = 0.84f,
            hasBothKings = true,
            plausible = true
        )
        val shiftedCandidate = BoardRecognizer2D.scoreCandidate(
            meanConf = 0.89f,
            boardness = 0.54f,
            hasBothKings = false,
            plausible = true
        )
        assertTrue(trueCandidate > shiftedCandidate)
    }

    @Test
    fun squareColorParityBlocks90DegreeEndgameRotation() {
        // Reproduce Board #2 endgame: White pawn f5 (r=3, c=5 -> idx 29),
        // Black pawns d6 (r=2, c=3 -> idx 19) and e7 (r=1, c=4 -> idx 12).
        val probs = emptyProbs()
        setSquare(probs, 29, BoardSanityRules.IDX_WHITE_PAWN, 0.95f)
        setSquare(probs, 19, BoardSanityRules.IDX_BLACK_PAWN, 0.95f)
        setSquare(probs, 12, BoardSanityRules.IDX_BLACK_PAWN, 0.95f)
        setSquare(probs, 59, BoardSanityRules.IDX_WHITE_KING, 0.95f)
        setSquare(probs, 3, BoardSanityRules.IDX_BLACK_KING, 0.95f)

        // Canonical luminances: a8/h1 light (220), a1/h8 dark (40).
        val canonicalLums = FloatArray(64) { idx ->
            val r = idx / 8
            val c = idx % 8
            if ((r + c) % 2 == 0) 220f else 40f
        }
        val parity = BoardSanityRules.computeSquareColorParity(canonicalLums, probs)
        assertTrue("Expected positive canonical parity, got $parity", parity > 0.9f)

        val turnsCanonical = BoardSanityRules.inferOrientationQuarterTurns(
            probs = probs,
            orientation = FloatArray(128),
            centers = makeUniformCenters(),
            squareColorParity = parity
        )
        assertEquals("Canonical parity must block 90°/270° rotation", 0, turnsCanonical)

        // 90°-rotated luminances must restrict to {1, 3}.
        val rotatedLums = FloatArray(64) { idx ->
            val r = idx / 8
            val c = idx % 8
            if ((r + c) % 2 == 0) 40f else 220f
        }
        val negParity = BoardSanityRules.computeSquareColorParity(rotatedLums, probs)
        assertTrue("Expected negative rotated parity, got $negParity", negParity < -0.9f)
        val turnsRotated = BoardSanityRules.inferOrientationQuarterTurns(
            probs = probs,
            orientation = FloatArray(128),
            centers = makeUniformCenters(),
            squareColorParity = negParity
        )
        assertTrue("Negative parity must select 1 or 3 turns, got $turnsRotated", turnsRotated == 1 || turnsRotated == 3)

        // Pawnless endgame with upright centers and canonical parity must select 0 turns.
        val pawnless = emptyProbs()
        setSquare(pawnless, 60, BoardSanityRules.IDX_WHITE_KING, 0.96f)
        setSquare(pawnless, 4, BoardSanityRules.IDX_BLACK_KING, 0.96f)
        val turnsPawnless = BoardSanityRules.inferOrientationQuarterTurns(
            probs = pawnless,
            orientation = FloatArray(128),
            centers = makeUniformCenters(),
            squareColorParity = parity
        )
        assertEquals(0, turnsPawnless)
    }

    @Test
    fun warpedCenterDotGridIsRejectedByPlausibilityCheck() {
        // Simulate Photo #3: center squares (r=3..4, c=3..4) bunched/warped tightly together.
        val warped = makeUniformCenters(unc = 0.015f).toMutableList()
        warped[3 * 8 + 3] = SquareCenter(0.49f, 0.44f, 0.015f)
        warped[3 * 8 + 4] = SquareCenter(0.50f, 0.44f, 0.015f)
        warped[4 * 8 + 3] = SquareCenter(0.48f, 0.45f, 0.015f)
        warped[4 * 8 + 4] = SquareCenter(0.50f, 0.45f, 0.015f)
        warped[2 * 8 + 3] = SquareCenter(0.45f, 0.43f, 0.015f)
        warped[2 * 8 + 4] = SquareCenter(0.52f, 0.43f, 0.015f)
        assertFalse("Bunched center grid must be rejected", MultiAngleFusion.isPlausibleBoardGrid(warped))
    }

    @Test
    fun gyroMotionBlurGatingAndObliqueWeightingWorkInFusion() {
        val fusion = MultiAngleFusion()
        val base = FloatArray(64 * 13)
        // Give empty squares realistic overhead confidence (0.88f) so meanConf < 0.94f triggers the tilt hint.
        for (i in 0 until 64) {
            base[i * 13 + BoardSanityRules.IDX_EMPTY] = 0.88f
            base[i * 13 + BoardSanityRules.IDX_WHITE_PAWN] = 0.12f
        }
        setSquare(base, 60, BoardSanityRules.IDX_WHITE_KING, 0.88f)
        setSquare(base, 4, BoardSanityRules.IDX_BLACK_KING, 0.88f)
        setSquare(base, 52, BoardSanityRules.IDX_WHITE_PAWN, 0.88f)
        setSquare(base, 12, BoardSanityRules.IDX_BLACK_PAWN, 0.88f)

        val stillOverhead = DeviceMotionSnapshot(
            angularSpeedRadPerSec = 0.05f,
            pitchFromHorizontalDeg = 82f,
            azimuthDeg = 10f,
            hasGyro = true,
            hasTilt = true
        )
        val first = fusion.addFrame(
            ChessCamFrameResult(base, makeUniformCenters(0.015f), FloatArray(128), 64, 0.015f, 4),
            nowMs = 1000L,
            squareColorParity = 0.9f,
            motion = stillOverhead
        )
        assertTrue(first.hasBoardLock)
        assertEquals(1, first.frameCount)
        assertTrue("Expected steep overhead hint at 82°", first.isSteepOverhead)

        // Fast pan frame (> MAX_ANGULAR_SPEED_RAD_S) must be skipped without losing lock or incrementing count.
        val blurryPan = DeviceMotionSnapshot(
            angularSpeedRadPerSec = 2.4f,
            pitchFromHorizontalDeg = 50f,
            azimuthDeg = 35f,
            hasGyro = true,
            hasTilt = true
        )
        val skipped = fusion.addFrame(
            ChessCamFrameResult(base, makeUniformCenters(0.015f), FloatArray(128), 64, 0.015f, 4),
            nowMs = 1200L,
            squareColorParity = 0.9f,
            motion = blurryPan
        )
        assertTrue(skipped.hasBoardLock)
        assertEquals("Blurry pan frame should not increment frameCount", 1, skipped.frameCount)

        // Oblique angle must receive strictly higher weight than steep overhead angle.
        val oblique = DeviceMotionSnapshot(
            angularSpeedRadPerSec = 0.05f,
            pitchFromHorizontalDeg = 50f,
            azimuthDeg = 10f,
            hasGyro = true,
            hasTilt = true
        )
        assertTrue(
            MultiAngleFusion.computeTiltWeight(oblique) > MultiAngleFusion.computeTiltWeight(stillOverhead)
        )
    }

    @Test
    fun rotateSquareIndex90CwMapsCornersCorrectly() {
        val a8 = Square.fromAlgebraic("a8")!!
        val h8 = Square.fromAlgebraic("h8")!!
        val h1 = Square.fromAlgebraic("h1")!!
        val a1 = Square.fromAlgebraic("a1")!!
        assertEquals(h8, rotateSquareIndex90Cw(a8))
        assertEquals(h1, rotateSquareIndex90Cw(h8))
        assertEquals(a1, rotateSquareIndex90Cw(h1))
        assertEquals(a8, rotateSquareIndex90Cw(a1))
    }

    @Test
    fun validatePositionRejectsIllegalPawnAndPieceCounts() {
        // Valid starting position (8 pawns, 16 pieces each) passes.
        val start = ChessBoard.fromFen(ChessBoard.STARTING_FEN)
        assertTrue(ChessBoard.validatePosition(start.boardSnapshot(), PieceColor.WHITE).isValid)

        // 9 White pawns -> TOO_MANY_PAWNS.
        val ninePawns = ChessBoard.fromFen("4k3/8/8/PPPP4/PPPP4/P7/8/4K3 w - - 0 1")
        val pawnCheck = ChessBoard.validatePosition(ninePawns.boardSnapshot(), PieceColor.WHITE)
        assertFalse(pawnCheck.isValid)
        assertEquals(FenValidationError.TOO_MANY_PAWNS, pawnCheck.error)

        // 17 White pieces (<= 8 pawns) -> TOO_MANY_PIECES.
        val seventeenPieces = ChessBoard.fromFen("4k3/8/8/8/QQQQQQQQ/QQQQQQQQ/8/4K3 w - - 0 1")
        val pieceCheck = ChessBoard.validatePosition(seventeenPieces.boardSnapshot(), PieceColor.WHITE)
        assertFalse(pieceCheck.isValid)
        assertEquals(FenValidationError.TOO_MANY_PIECES, pieceCheck.error)
    }

    @Test
    fun isBlackNearestCameraDetectsInvertedBoardView() {
        val normalCenters = makeUniformCenters()
        assertFalse(BoardSanityRules.isBlackNearestCamera(normalCenters))

        val flippedCenters = MultiAngleFusion.rotateCenters(normalCenters, 2)
        assertTrue(BoardSanityRules.isBlackNearestCamera(flippedCenters))
    }

    @Test
    fun orientation2DDetectsBlackAtBottom() {
        val probs = emptyProbs()
        // White pawns high (rank 7 -> idx 8), Black pawns low (rank 2 -> idx 48).
        setSquare(probs, 8, BoardSanityRules.IDX_WHITE_PAWN, 0.99f)
        setSquare(probs, 48, BoardSanityRules.IDX_BLACK_PAWN, 0.99f)
        assertTrue(BoardRecognizer2D.isBlackAtBottom(probs))

        val normal = emptyProbs()
        setSquare(normal, 48, BoardSanityRules.IDX_WHITE_PAWN, 0.99f)
        setSquare(normal, 8, BoardSanityRules.IDX_BLACK_PAWN, 0.99f)
        assertFalse(BoardRecognizer2D.isBlackAtBottom(normal))
    }

    @Test
    fun tileNet2DParsesBundledWeightsAndOutputsValidSoftmax() {
        val realFile = File(
            "src/main/assets/vision/chess-tiles-v2.onnx"
        )
        val onnxBytes = if (realFile.exists()) realFile.readBytes() else buildMinimalSyntheticOnnx()
        val net = TileNet2D.load(onnxBytes)
        val dummyTiles = FloatArray(64 * 1024) { 0.5f }
        val probs = net.predictTilesSync(dummyTiles)
        assertEquals(64 * 13, probs.size)
        for (t in 0 until 64) {
            var sum = 0f
            for (c in 0 until 13) {
                val p = probs[t * 13 + c]
                assertTrue(p in 0f..1f)
                sum += p
            }
            assertEquals(1f, sum, 1e-4f)
        }
    }

    private fun buildMinimalSyntheticOnnx(): ByteArray {
        val specs = listOf(
            "net.conv1.weight" to 32 * 1 * 3 * 3,
            "net.conv1.bias" to 32,
            "net.conv2.weight" to 64 * 32 * 3 * 3,
            "net.conv2.bias" to 64,
            "net.conv3.weight" to 64 * 64 * 3 * 3,
            "net.conv3.bias" to 64,
            "net.fc1.weight" to 256 * 1024,
            "net.fc1.bias" to 256,
            "net.fc2.weight" to 13 * 256,
            "net.fc2.bias" to 13
        )
        val graphOut = ByteArrayOutputStream()
        for ((name, count) in specs) {
            val tensor = ByteArrayOutputStream()
            // data_type (field 2, varint) = 1 (FLOAT)
            writeVarint(tensor, (2 shl 3) or 0)
            writeVarint(tensor, 1)
            // name (field 8, length-delimited)
            val nameBytes = name.toByteArray(Charsets.UTF_8)
            writeVarint(tensor, (8 shl 3) or 2)
            writeVarint(tensor, nameBytes.size)
            tensor.write(nameBytes)
            // raw_data (field 9, length-delimited)
            val raw = ByteBuffer.allocate(count * 4).order(ByteOrder.LITTLE_ENDIAN).array()
            writeVarint(tensor, (9 shl 3) or 2)
            writeVarint(tensor, raw.size)
            tensor.write(raw)
            val tb = tensor.toByteArray()
            writeVarint(graphOut, (5 shl 3) or 2)
            writeVarint(graphOut, tb.size)
            graphOut.write(tb)
        }
        val gb = graphOut.toByteArray()
        val modelOut = ByteArrayOutputStream()
        writeVarint(modelOut, (7 shl 3) or 2)
        writeVarint(modelOut, gb.size)
        modelOut.write(gb)
        return modelOut.toByteArray()
    }

    private fun writeVarint(out: ByteArrayOutputStream, value: Int) {
        var v = value
        while ((v and 0x7F.inv()) != 0) {
            out.write((v and 0x7F) or 0x80)
            v = v ushr 7
        }
        out.write(v and 0x7F)
    }
}
