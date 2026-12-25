package com.tarc1n.fisherman.vision

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * LiteRT (`org.tensorflow.lite.Interpreter`) wrapper for `ChessCam MobileNetV4 v6 INT8`.
 *
 * Input: `uint8 [1, 320, 320, 4]` RGBA.
 * Outputs (matched by shape):
 * - `[1, 64, 13]` piece probabilities (`a8..h1`, classes `".PNBRQKpnbrqk"`)
 * - `[1, 64, 3]` square centers `(x, y)` in `[0, 1]` + uncertainty std
 * - `[1, 64, 2]` orientation vectors
 */
class ChessCamInterpreter private constructor(
    private val interpreter: Interpreter
) : Closeable {

    constructor(modelFile: File) : this(createFileInterpreter(modelFile))

    private val inputBuffer: ByteBuffer
    private val pixelsBuffer = IntArray(INPUT_SIZE * INPUT_SIZE)

    private val probsIndex: Int
    private val centersIndex: Int
    private val orientIndex: Int

    private val outputBuffers: Map<Int, Any>
    private val outputMeta: Map<Int, TensorMeta>

    @Volatile
    private var closed = false

    private data class TensorMeta(
        val dataType: DataType,
        val scale: Float,
        val zeroPoint: Int,
        val elementCount: Int
    )

    init {
        interpreter.allocateTensors()

        inputBuffer = ByteBuffer.allocateDirect(INPUT_SIZE * INPUT_SIZE * 4)
            .order(ByteOrder.nativeOrder())

        var pIdx = -1
        var cIdx = -1
        var oIdx = -1
        val metas = HashMap<Int, TensorMeta>()
        val outs = HashMap<Int, Any>()

        for (i in 0 until interpreter.outputTensorCount) {
            val t = interpreter.getOutputTensor(i)
            val shape = t.shape()
            val q = t.quantizationParams()
            val elemCount = shape.fold(1) { acc, v -> acc * v }
            val dt = t.dataType()
            metas[i] = TensorMeta(dt, q.scale, q.zeroPoint, elemCount)
            val byteSize = elemCount * if (dt == DataType.FLOAT32) 4 else 1
            outs[i] = ByteBuffer.allocateDirect(byteSize).order(ByteOrder.nativeOrder())

            val last = shape.lastOrNull() ?: -1
            if (shape.size == 3 && shape[1] == 64) {
                when (last) {
                    13 -> pIdx = i
                    3 -> cIdx = i
                    2 -> oIdx = i
                }
            }
        }

        require(pIdx >= 0 && cIdx >= 0 && oIdx >= 0) {
            "Unexpected ChessCam output tensor layout (probs=$pIdx, centers=$cIdx, orient=$oIdx)"
        }
        probsIndex = pIdx
        centersIndex = cIdx
        orientIndex = oIdx
        outputBuffers = outs
        outputMeta = metas
    }

    @Synchronized
    fun runSinglePass(bitmap: Bitmap): ChessCamFrameResult {
        if (closed) throw CancellationException("ChessCamInterpreter closed")
        val scaled = if (bitmap.width == INPUT_SIZE && bitmap.height == INPUT_SIZE) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true)
        }
        try {
            return invokeScaled(scaled)
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    @Synchronized
    fun runTwoPass(bitmap: Bitmap): ChessCamFrameResult {
        if (closed) throw CancellationException("ChessCamInterpreter closed")
        val pass1 = runSinglePass(bitmap)
        if (pass1.medianUncertainty > MultiAngleFusion.MAX_MED_UNC || pass1.validCount < 40) {
            return pass1
        }
        val crop = computeCropRect(pass1.centers, bitmap.width, bitmap.height, margin = 0.12f)
            ?: return pass1
        val cw = crop.width
        val ch = crop.height
        if (cw >= bitmap.width * 0.92f && ch >= bitmap.height * 0.92f) {
            return pass1
        }
        val cropped = Bitmap.createBitmap(bitmap, crop.x, crop.y, cw, ch)
        return try {
            val pass2 = runSinglePass(cropped)
            if (pass2.validCount >= pass1.validCount - 2 &&
                pass2.medianUncertainty <= pass1.medianUncertainty + 0.02f
            ) {
                // Remap pass2 centers back into original bitmap normalized coordinates for UI overlay.
                val mappedCenters = pass2.centers.map { c ->
                    SquareCenter(
                        x = (crop.x + c.x * cw) / bitmap.width.toFloat(),
                        y = (crop.y + c.y * ch) / bitmap.height.toFloat(),
                        uncertainty = c.uncertainty
                    )
                }
                pass2.copy(centers = mappedCenters)
            } else {
                pass1
            }
        } finally {
            cropped.recycle()
        }
    }

    private fun invokeScaled(bitmap320: Bitmap): ChessCamFrameResult {
        bitmap320.getPixels(pixelsBuffer, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        inputBuffer.rewind()
        for (px in pixelsBuffer) {
            inputBuffer.put(((px shr 16) and 0xFF).toByte()) // R
            inputBuffer.put(((px shr 8) and 0xFF).toByte())  // G
            inputBuffer.put((px and 0xFF).toByte())          // B
            inputBuffer.put(((px ushr 24) and 0xFF).toByte()) // A
        }
        inputBuffer.rewind()

        outputBuffers.values.forEach { (it as ByteBuffer).rewind() }
        if (closed) throw CancellationException("ChessCamInterpreter closed")
        val t0 = SystemClock.elapsedRealtime()
        interpreter.runForMultipleInputsOutputs(arrayOf(inputBuffer), outputBuffers)
        val elapsedMs = SystemClock.elapsedRealtime() - t0

        val probs = readFloatTensor(probsIndex)
        ensureSoftmaxNormalized(probs)
        val centersRaw = readFloatTensor(centersIndex)
        val orient = readFloatTensor(orientIndex)

        val centers = ArrayList<SquareCenter>(64)
        val uncs = FloatArray(64)
        var validCount = 0
        for (i in 0 until 64) {
            val cx = centersRaw[i * 3]
            val cy = centersRaw[i * 3 + 1]
            val u = centersRaw[i * 3 + 2]
            centers.add(SquareCenter(cx, cy, u))
            uncs[i] = u
            if (cx.isFinite() && cy.isFinite() && u.isFinite() &&
                u < 0.6f && cx in -0.1f..1.1f && cy in -0.1f..1.1f
            ) {
                validCount++
            }
        }
        uncs.sort()
        val medUnc = (uncs[31] + uncs[32]) * 0.5f

        return ChessCamFrameResult(
            probs = probs,
            centers = centers,
            orientation = orient,
            validCount = validCount,
            medianUncertainty = medUnc,
            inferenceMs = elapsedMs
        )
    }

    private fun readFloatTensor(index: Int): FloatArray {
        val meta = outputMeta.getValue(index)
        val buf = outputBuffers.getValue(index) as ByteBuffer
        buf.rewind()
        val out = FloatArray(meta.elementCount)
        when (meta.dataType) {
            DataType.FLOAT32 -> buf.asFloatBuffer().get(out)
            DataType.UINT8 -> {
                val scale = if (meta.scale != 0f) meta.scale else 1f
                for (i in out.indices) {
                    val v = buf.get().toInt() and 0xFF
                    out[i] = (v - meta.zeroPoint) * scale
                }
            }
            DataType.INT8 -> {
                val scale = if (meta.scale != 0f) meta.scale else 1f
                for (i in out.indices) {
                    val v = buf.get().toInt()
                    out[i] = (v - meta.zeroPoint) * scale
                }
            }
            else -> buf.asFloatBuffer().get(out)
        }
        return out
    }

    private fun ensureSoftmaxNormalized(probs: FloatArray) {
        var needsSoftmax = false
        for (i in 0 until 64) {
            val base = i * 13
            var sum = 0f
            for (c in 0 until 13) sum += probs[base + c]
            if (sum < 0.90f || sum > 1.10f) {
                needsSoftmax = true
                break
            }
        }
        if (!needsSoftmax) return

        for (i in 0 until 64) {
            val base = i * 13
            var maxV = Float.NEGATIVE_INFINITY
            for (c in 0 until 13) if (probs[base + c] > maxV) maxV = probs[base + c]
            var sum = 0f
            for (c in 0 until 13) {
                val e = exp((probs[base + c] - maxV).toDouble()).toFloat()
                probs[base + c] = e
                sum += e
            }
            val inv = if (sum > 0f) 1f / sum else 0f
            for (c in 0 until 13) probs[base + c] *= inv
        }
    }

    private data class CropRect(val x: Int, val y: Int, val width: Int, val height: Int)

    private fun computeCropRect(
        centers: List<SquareCenter>,
        w: Int,
        h: Int,
        margin: Float
    ): CropRect? {
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var count = 0
        for (c in centers) {
            if (c.x.isFinite() && c.y.isFinite() && c.uncertainty.isFinite() &&
                c.uncertainty < 0.6f && c.x in -0.1f..1.1f && c.y in -0.1f..1.1f
            ) {
                minX = min(minX, c.x)
                maxX = max(maxX, c.x)
                minY = min(minY, c.y)
                maxY = max(maxY, c.y)
                count++
            }
        }
        if (count < 20) return null
        val spanX = maxX - minX
        val spanY = maxY - minY
        if (spanX < 0.1f || spanY < 0.1f) return null
        val pad = max(spanX, spanY) * margin
        val x0 = ((minX - pad).coerceIn(0f, 1f) * w).toInt()
        val y0 = ((minY - pad).coerceIn(0f, 1f) * h).toInt()
        val x1 = ((maxX + pad).coerceIn(0f, 1f) * w).toInt()
        val y1 = ((maxY + pad).coerceIn(0f, 1f) * h).toInt()
        val cw = (x1 - x0).coerceAtLeast(1)
        val ch = (y1 - y0).coerceAtLeast(1)
        if (cw < 32 || ch < 32) return null
        return CropRect(x0, y0, min(cw, w - x0), min(ch, h - y0))
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        runCatching { interpreter.close() }
    }

    companion object {
        const val INPUT_SIZE = 320
        const val ASSET_CHESSCAM = "vision/chesscam-mobilenetv4-320-v6-cal-int8.tflite"

        private fun defaultOptions(): Interpreter.Options =
            Interpreter.Options()
                .setNumThreads(4)
                .setUseXNNPACK(true)

        private fun createFileInterpreter(modelFile: File): Interpreter =
            Interpreter(modelFile, defaultOptions())

        fun fromAsset(
            assets: AssetManager,
            assetPath: String = ASSET_CHESSCAM
        ): ChessCamInterpreter {
            val buffer: ByteBuffer = runCatching {
                assets.openFd(assetPath).use { fd ->
                    FileInputStream(fd.fileDescriptor).use { fis ->
                        fis.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
                    }
                }
            }.getOrElse {
                val bytes = assets.open(assetPath).use { it.readBytes() }
                ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).apply {
                    put(bytes)
                    rewind()
                }
            }
            return ChessCamInterpreter(Interpreter(buffer, defaultOptions()))
        }
    }
}
