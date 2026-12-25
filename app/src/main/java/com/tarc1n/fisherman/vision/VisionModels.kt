package com.tarc1n.fisherman.vision

enum class VisionSourceMode {
    THREE_D,
    TWO_D
}

data class SquareCenter(
    val x: Float,
    val y: Float,
    val uncertainty: Float
)

data class ChessCamFrameResult(
    val probs: FloatArray,
    val centers: List<SquareCenter>,
    val orientation: FloatArray,
    val validCount: Int,
    val medianUncertainty: Float,
    val inferenceMs: Long
)

data class VisionBoardResult(
    val fen: String,
    val placement: String,
    val confidences: FloatArray,
    val lowConfidenceSquares: Set<Int>,
    val meanConfidence: Float,
    val source: VisionSourceMode,
    val isPlausible: Boolean = true,
    val nonEmptyCount: Int = 0,
    val probsA8ToH1: FloatArray? = null,
    val scannedFromBlackPov: Boolean = false
)

data class DeviceMotionSnapshot(
    val angularSpeedRadPerSec: Float = 0f,
    val pitchFromHorizontalDeg: Float = 45f,
    val azimuthDeg: Float = 0f,
    val hasGyro: Boolean = false,
    val hasTilt: Boolean = false
)

data class LiveScanUiStatus(
    val hasBoardLock: Boolean,
    val source: VisionSourceMode,
    val fusedConfidence: Float,
    val angleDiversity: Float,
    val progress: Float,
    val frameCount: Int,
    val overlayCenters: List<SquareCenter>,
    val lowConfidenceCount: Int,
    val readyToCapture: Boolean,
    val isSteepOverhead: Boolean = false
)
