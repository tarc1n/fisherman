package com.tarc1n.fisherman.vision

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import android.content.res.AssetManager
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp

/**
 * Pure-Kotlin evaluator for the fused 5-layer 2D chess tile CNN (`chess-tiles-v2.onnx` /
 * `chess-tiles-print-v1.onnx`). Parses the ONNX protobuf float32 initializers directly so we
 * avoid shipping the ~18 MB ONNX Runtime native library alongside LiteRT.
 *
 * Input: `[64, 1024]` float32 (`0..1`), row-major `32x32` tiles in `a1..h8` order.
 * Output: `[64, 13]` softmax probabilities in class order `"1KQRBNPkqrbnp"`.
 */
class TileNet2D private constructor(
    private val conv1W: FloatArray,
    private val conv1B: FloatArray,
    private val conv2W: FloatArray,
    private val conv2B: FloatArray,
    private val conv3W: FloatArray,
    private val conv3B: FloatArray,
    private val fc1W: FloatArray,
    private val fc1B: FloatArray,
    private val fc2W: FloatArray,
    private val fc2B: FloatArray
) {

    suspend fun predictTiles(tiles: FloatArray): FloatArray = coroutineScope {
        val out = FloatArray(64 * 13)
        val chunkSize = 16
        (0 until 4).map { chunk ->
            async(Dispatchers.Default) {
                val start = chunk * chunkSize
                val end = minOf(64, start + chunkSize)
                val scratch = ScratchBuffers()
                for (t in start until end) {
                    inferSingleTile(tiles, t * 1024, out, t * 13, scratch)
                }
            }
        }.awaitAll()
        out
    }

    fun predictTilesSync(tiles: FloatArray): FloatArray {
        val out = FloatArray(64 * 13)
        val scratch = ScratchBuffers()
        for (t in 0 until 64) {
            inferSingleTile(tiles, t * 1024, out, t * 13, scratch)
        }
        return out
    }

    private class ScratchBuffers {
        val p1 = FloatArray(32 * 16 * 16)
        val p2 = FloatArray(64 * 8 * 8)
        val p3 = FloatArray(64 * 4 * 4)
        val h1 = FloatArray(256)
        val c1 = FloatArray(32 * 32)
        val c2 = FloatArray(16 * 16)
        val c3 = FloatArray(8 * 8)
        val logits = FloatArray(13)
    }

    private fun inferSingleTile(
        input: FloatArray,
        inOffset: Int,
        output: FloatArray,
        outOffset: Int,
        s: ScratchBuffers
    ) {
        // Layer 1: Conv(1->32, 3x3, pad=1) + ReLU + MaxPool2d(2) -> [32, 16, 16]
        convReluPool(input, inOffset, 1, 32, 32, 32, conv1W, conv1B, s.c1, s.p1)
        // Layer 2: Conv(32->64, 3x3, pad=1) + ReLU + MaxPool2d(2) -> [64, 8, 8]
        convReluPool(s.p1, 0, 32, 64, 16, 16, conv2W, conv2B, s.c2, s.p2)
        // Layer 3: Conv(64->64, 3x3, pad=1) + ReLU + MaxPool2d(2) -> [64, 4, 4]
        convReluPool(s.p2, 0, 64, 64, 8, 8, conv3W, conv3B, s.c3, s.p3)

        // Layer 4: FC(1024 -> 256) + ReLU
        for (o in 0 until 256) {
            var sum = fc1B[o]
            val wBase = o * 1024
            for (i in 0 until 1024) {
                sum += s.p3[i] * fc1W[wBase + i]
            }
            s.h1[o] = if (sum > 0f) sum else 0f
        }

        // Layer 5: FC(256 -> 13) + Softmax
        var maxLogit = Float.NEGATIVE_INFINITY
        for (o in 0 until 13) {
            var sum = fc2B[o]
            val wBase = o * 256
            for (i in 0 until 256) {
                sum += s.h1[i] * fc2W[wBase + i]
            }
            s.logits[o] = sum
            if (sum > maxLogit) maxLogit = sum
        }
        var expSum = 0f
        for (o in 0 until 13) {
            val e = exp((s.logits[o] - maxLogit).toDouble()).toFloat()
            output[outOffset + o] = e
            expSum += e
        }
        val inv = if (expSum > 0f) 1f / expSum else 0f
        for (o in 0 until 13) {
            output[outOffset + o] *= inv
        }
    }

    private fun convReluPool(
        input: FloatArray,
        inOffset: Int,
        inChannels: Int,
        outChannels: Int,
        h: Int,
        w: Int,
        weights: FloatArray,
        biases: FloatArray,
        convPlane: FloatArray,
        poolOut: FloatArray
    ) {
        val hw = h * w
        val ph = h / 2
        val pw = w / 2
        val pHw = ph * pw

        for (oc in 0 until outChannels) {
            val bias = biases[oc]
            convPlane.fill(bias)
            val ocWBase = oc * inChannels * 9

            for (ic in 0 until inChannels) {
                val icInBase = inOffset + ic * hw
                val wBase = ocWBase + ic * 9
                val k00 = weights[wBase]
                val k01 = weights[wBase + 1]
                val k02 = weights[wBase + 2]
                val k10 = weights[wBase + 3]
                val k11 = weights[wBase + 4]
                val k12 = weights[wBase + 5]
                val k20 = weights[wBase + 6]
                val k21 = weights[wBase + 7]
                val k22 = weights[wBase + 8]

                for (y in 0 until h) {
                    val outRow = y * w
                    val ym1 = y - 1
                    val yp1 = y + 1
                    val rowTop = icInBase + ym1 * w
                    val rowMid = icInBase + y * w
                    val rowBot = icInBase + yp1 * w

                    for (x in 0 until w) {
                        var sum = 0f
                        if (ym1 >= 0) {
                            if (x > 0) sum += input[rowTop + x - 1] * k00
                            sum += input[rowTop + x] * k01
                            if (x + 1 < w) sum += input[rowTop + x + 1] * k02
                        }
                        if (x > 0) sum += input[rowMid + x - 1] * k10
                        sum += input[rowMid + x] * k11
                        if (x + 1 < w) sum += input[rowMid + x + 1] * k12
                        if (yp1 < h) {
                            if (x > 0) sum += input[rowBot + x - 1] * k20
                            sum += input[rowBot + x] * k21
                            if (x + 1 < w) sum += input[rowBot + x + 1] * k22
                        }
                        convPlane[outRow + x] += sum
                    }
                }
            }

            // ReLU + 2x2 MaxPool into output tensor [outChannels, ph, pw].
            val pBase = oc * pHw
            for (py in 0 until ph) {
                val r0 = (py * 2) * w
                val r1 = r0 + w
                val outRow = pBase + py * pw
                for (px in 0 until pw) {
                    val c0 = px * 2
                    var m = convPlane[r0 + c0]
                    val a = convPlane[r0 + c0 + 1]
                    val b = convPlane[r1 + c0]
                    val d = convPlane[r1 + c0 + 1]
                    if (a > m) m = a
                    if (b > m) m = b
                    if (d > m) m = d
                    poolOut[outRow + px] = if (m > 0f) m else 0f
                }
            }
        }
    }

    companion object {
        const val TILE_LABELS = "1KQRBNPkqrbnp"

        private val EXPECTED_SIZES = mapOf(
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

        fun load(file: File): TileNet2D = load(file.readBytes())

        fun load(assets: AssetManager, assetPath: String): TileNet2D =
            assets.open(assetPath).use { load(it.readBytes()) }

        fun load(onnxBytes: ByteArray): TileNet2D {
            val tensors = parseOnnxFloatInitializers(onnxBytes)
            fun req(name: String): FloatArray {
                val arr = tensors[name]
                    ?: throw IllegalArgumentException("Missing ONNX tensor: $name")
                val expected = EXPECTED_SIZES[name]
                if (expected != null && arr.size != expected) {
                    throw IllegalArgumentException("Tensor $name size ${arr.size} != $expected")
                }
                return arr
            }
            return TileNet2D(
                conv1W = req("net.conv1.weight"),
                conv1B = req("net.conv1.bias"),
                conv2W = req("net.conv2.weight"),
                conv2B = req("net.conv2.bias"),
                conv3W = req("net.conv3.weight"),
                conv3B = req("net.conv3.bias"),
                fc1W = req("net.fc1.weight"),
                fc1B = req("net.fc1.bias"),
                fc2W = req("net.fc2.weight"),
                fc2B = req("net.fc2.bias")
            )
        }

        internal fun parseOnnxFloatInitializers(buf: ByteArray): Map<String, FloatArray> {
            val out = HashMap<String, FloatArray>()
            iterFields(buf, 0, buf.size) { field, wireType, start, end, _ ->
                // ModelProto.graph = field 7 (length-delimited)
                if (field == 7 && wireType == 2) {
                    iterFields(buf, start, end) { gf, gwt, gs, ge, _ ->
                        // GraphProto.initializer = field 5 (length-delimited TensorProto)
                        if (gf == 5 && gwt == 2) {
                            var name = ""
                            var dataType = 0
                            var rawStart = -1
                            var rawEnd = -1
                            val inlineFloats = ArrayList<Float>()
                            iterFields(buf, gs, ge) { tf, twt, ts, te, varint ->
                                when (tf) {
                                    2 -> if (twt == 0) dataType = varint.toInt() // data_type
                                    4 -> { // float_data (repeated float, packed or unpacked)
                                        if (twt == 5 && te - ts == 4) {
                                            inlineFloats.add(
                                                ByteBuffer.wrap(buf, ts, 4).order(ByteOrder.LITTLE_ENDIAN).float
                                            )
                                        } else if (twt == 2) {
                                            val fb = ByteBuffer.wrap(buf, ts, te - ts).order(ByteOrder.LITTLE_ENDIAN)
                                            while (fb.remaining() >= 4) inlineFloats.add(fb.float)
                                        }
                                    }
                                    8 -> if (twt == 2) name = String(buf, ts, te - ts, Charsets.UTF_8)
                                    9 -> if (twt == 2) {
                                        rawStart = ts
                                        rawEnd = te
                                    }
                                }
                            }
                            if (name.isNotEmpty() && dataType == 1) { // FLOAT = 1
                                if (rawStart >= 0 && rawEnd >= rawStart) {
                                    val count = (rawEnd - rawStart) / 4
                                    val arr = FloatArray(count)
                                    ByteBuffer.wrap(buf, rawStart, count * 4)
                                        .order(ByteOrder.LITTLE_ENDIAN)
                                        .asFloatBuffer()
                                        .get(arr)
                                    out[name] = arr
                                } else if (inlineFloats.isNotEmpty()) {
                                    out[name] = inlineFloats.toFloatArray()
                                }
                            }
                        }
                    }
                }
            }
            return out
        }

        private inline fun iterFields(
            buf: ByteArray,
            start: Int,
            end: Int,
            onField: (field: Int, wireType: Int, valStart: Int, valEnd: Int, varint: Long) -> Unit
        ) {
            var pos = start
            while (pos < end) {
                val tagRes = readVarint(buf, pos, end)
                val tag = tagRes.first
                pos = tagRes.second
                val field = (tag ushr 3).toInt()
                val wireType = (tag and 0x7L).toInt()
                when (wireType) {
                    0 -> {
                        val vRes = readVarint(buf, pos, end)
                        pos = vRes.second
                        onField(field, wireType, pos, pos, vRes.first)
                    }
                    1 -> {
                        val next = (pos + 8).coerceAtMost(end)
                        onField(field, wireType, pos, next, 0L)
                        pos = next
                    }
                    2 -> {
                        val lRes = readVarint(buf, pos, end)
                        val len = lRes.first.toInt()
                        pos = lRes.second
                        val next = (pos + len).coerceAtMost(end)
                        onField(field, wireType, pos, next, 0L)
                        pos = next
                    }
                    5 -> {
                        val next = (pos + 4).coerceAtMost(end)
                        onField(field, wireType, pos, next, 0L)
                        pos = next
                    }
                    else -> return
                }
            }
        }

        private fun readVarint(buf: ByteArray, start: Int, end: Int): Pair<Long, Int> {
            var result = 0L
            var shift = 0
            var pos = start
            while (pos < end) {
                val b = buf[pos++].toInt() and 0xFF
                result = result or ((b and 0x7F).toLong() shl shift)
                if ((b and 0x80) == 0) return result to pos
                shift += 7
                if (shift > 63) break
            }
            return result to pos
        }
    }
}
