package com.tarc1n.fisherman.engine

import android.content.Context
import android.util.Log
import com.tarc1n.fisherman.chess.ChessBoard
import com.tarc1n.fisherman.chess.PieceColor
import com.tarc1n.fisherman.data.EngineEval
import com.tarc1n.fisherman.data.EngineVariant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter

/**
 * Manages either the bundled lightweight Stockfish Lite (small NNUE embedded) or
 * the optional Stockfish Full binary paired with its downloaded NNUE network file.
 *
 * All returned [EngineEval] scores are strictly normalized to White's perspective.
 */
class StockfishEngine(
    private val context: Context,
    private val variant: EngineVariant = EngineVariant.LITE
) {

    private val mutex = Mutex()
    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var reader: BufferedReader? = null
    private var started = false

    @Volatile
    var engineName: String = if (variant == EngineVariant.FULL) FULL_ENGINE_NAME else LITE_ENGINE_NAME
        private set

    @Volatile
    var nnueNetwork: String = if (variant == EngineVariant.FULL) FULL_NNUE_NAME else LITE_NNUE_NAME
        private set

    private val evalFileRegex = Regex("""option name EvalFile type string default (\S+)""")

    private val cpRegex = Regex("""\bscore cp (-?\d+)""")
    private val mateRegex = Regex("""\bscore mate (-?\d+)""")
    private val depthRegex = Regex("""\bdepth (\d+)""")
    private val nodesRegex = Regex("""\bnodes (\d+)""")
    private val npsRegex = Regex("""\bnps (\d+)""")
    private val multipvRegex = Regex("""\bmultipv (\d+)""")
    private val pvRegex = Regex("""\bpv (.+)$""")

    suspend fun runDeviceBenchmark(): DeviceBenchmarkResult = withContext(Dispatchers.IO) {
        try {
            start()
            val startNanos = System.nanoTime()
            var latestNps = 0L

            mutex.withLock {
                if (!started || process?.isAlive != true) {
                    throw IllegalStateException("Engine is not running")
                }
                sendLocked("position fen $BENCHMARK_FEN")
                sendLocked("go depth 14")
                val r = reader ?: throw IllegalStateException("Engine reader unavailable")
                while (true) {
                    val line = r.readLine()
                        ?: throw IllegalStateException("Engine exited during speed test")
                    if (line.startsWith("info ")) {
                        val parsedNps = npsRegex.find(line)?.groupValues?.get(1)?.toLongOrNull()
                        if (parsedNps != null && parsedNps > 0L) {
                            latestNps = parsedNps
                        }
                    } else if (line.startsWith("bestmove ")) {
                        break
                    }
                }
            }

            val elapsedMs = ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(1L)
            val (recDepth, summary) = recommendDepth(elapsedMs, latestNps)
            Log.i(TAG, "Benchmark: ${elapsedMs}ms, nps=$latestNps -> depth $recDepth ($summary)")
            DeviceBenchmarkResult(
                depth14Millis = elapsedMs,
                nps = latestNps,
                recommendedDepth = recDepth,
                summary = summary,
                engineName = engineName,
                nnueNetwork = nnueNetwork
            )
        } finally {
            sendStopImmediate()
            stop()
        }
    }

    suspend fun start(threads: Int? = null, hashMb: Int = 64) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (started && process?.isAlive == true) return@withLock
            stopLocked()

            val (binaryPath, activeVariant, externalNnue) = resolveBinaryAndNetwork()
            Log.i(TAG, "Starting Stockfish ($activeVariant) from: $binaryPath")
            val pb = ProcessBuilder(binaryPath).redirectErrorStream(true)
            if (externalNnue != null) {
                pb.directory(externalNnue.parentFile)
            }
            val proc = pb.start()

            process = proc
            writer = BufferedWriter(OutputStreamWriter(proc.outputStream))
            reader = BufferedReader(InputStreamReader(proc.inputStream))

            if (activeVariant == EngineVariant.FULL) {
                engineName = FULL_ENGINE_NAME
                nnueNetwork = FULL_NNUE_NAME
            } else {
                engineName = LITE_ENGINE_NAME
                nnueNetwork = LITE_NNUE_NAME
            }

            sendLocked("uci")
            readUntilLocked { line ->
                if (line.startsWith("id name ")) {
                    val formatted = formatEngineName(line.removePrefix("id name ").trim())
                    engineName = if (activeVariant == EngineVariant.LITE && !formatted.contains("lite", ignoreCase = true)) {
                        formatted.replace("(NNUE)", "Lite (NNUE)")
                    } else {
                        formatted
                    }
                } else if (activeVariant == EngineVariant.FULL) {
                    evalFileRegex.find(line)?.groupValues?.get(1)?.let { file ->
                        if (file.isNotBlank()) nnueNetwork = file
                    }
                }
                line.trim() == "uciok"
            }

            if (externalNnue != null) {
                sendLocked("setoption name EvalFile value ${externalNnue.absolutePath}")
            }

            val cores = Runtime.getRuntime().availableProcessors()
            val effectiveThreads = (threads ?: (cores / 2)).coerceIn(1, 4)
            val effectiveHash = hashMb.coerceIn(8, 128)
            sendLocked("setoption name Threads value $effectiveThreads")
            sendLocked("setoption name Hash value $effectiveHash")
            sendLocked("setoption name MultiPV value 1")
            sendLocked("isready")
            readUntilLocked { it.trim() == "readyok" }
            started = true
            Log.i(TAG, "Stockfish ready (variant=$activeVariant, threads=$effectiveThreads, hash=${effectiveHash}MB)")
        }
    }

    suspend fun evaluateFen(
        fen: String,
        depth: Int,
        dynamicBoost: Boolean = false,
        clearHashBeforeSearch: Boolean = false
    ): EngineEval = withContext(Dispatchers.IO) {
        // Short-circuit terminal positions without querying Stockfish.
        val board = ChessBoard.fromFen(fen)
        val legalMoves = board.generateLegalMoves()
        if (legalMoves.isEmpty()) {
            return@withContext if (board.isInCheck()) {
                // Side to move is checkmated.
                val whiteMate = if (board.sideToMove == PieceColor.WHITE) -1 else 1
                EngineEval(mate = whiteMate, depth = depth)
            } else {
                EngineEval(cp = 0, depth = depth)
            }
        }

        val whiteToMove = board.sideToMove == PieceColor.WHITE

        mutex.withLock {
            if (!started || process?.isAlive != true) {
                throw IllegalStateException("Stockfish engine is not running")
            }

            if (clearHashBeforeSearch) {
                sendLocked("ucinewgame")
                sendLocked("isready")
                readUntilLocked { it.trim() == "readyok" }
            }

            // Pass 1: guaranteed deterministic search to the exact user-selected depth.
            val (pass1Eval, pass1Nodes) = runSearchLocked(fen, "go depth $depth", whiteToMove, board)

            if (!dynamicBoost) return@withLock pass1Eval

            // Pass 2 (Dynamic mode only): deterministic node-budget boost (no wall-clock movetime)
            // so faster positions like endgames reach higher depth identically across every run.
            val maxBoostDepth = (depth + 6).coerceAtMost(26)
            val budget = dynamicNodeBudget(depth)
            if (pass1Eval.mate == null && depth < maxBoostDepth && pass1Nodes < (budget * 3L / 4L)) {
                val extraNodes = (budget - pass1Nodes).coerceAtLeast(budget / 4L)
                val (pass2Eval, _) = runSearchLocked(
                    fen,
                    "go depth $maxBoostDepth nodes $extraNodes",
                    whiteToMove,
                    board
                )
                if (pass2Eval.depth >= pass1Eval.depth && pass2Eval.bestMoveUci.isNotBlank()) {
                    return@withLock pass2Eval
                }
            }
            pass1Eval
        }
    }

    private fun runSearchLocked(
        fen: String,
        goCommand: String,
        whiteToMove: Boolean,
        board: ChessBoard
    ): Pair<EngineEval, Long> {
        sendLocked("position fen $fen")
        sendLocked(goCommand)

        var bestCpWhite: Int? = null
        var bestMateWhite: Int? = null
        var bestDepth = 0
        var lastNodes = 0L
        var bestLineUci: List<String> = emptyList()
        var bestMoveUci = ""

        val r = reader ?: throw IllegalStateException("Stockfish reader unavailable")
        while (true) {
            val line = r.readLine()
                ?: throw IllegalStateException("Stockfish process exited unexpectedly")
            if (line.startsWith("info ")) {
                val parsedNodes = nodesRegex.find(line)?.groupValues?.get(1)?.toLongOrNull()
                if (parsedNodes != null && parsedNodes > lastNodes) {
                    lastNodes = parsedNodes
                }
                if (line.contains(" score ")) {
                    val parsedDepth = depthRegex.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                    val rawCp = cpRegex.find(line)?.groupValues?.get(1)?.toIntOrNull()
                    val rawMate = mateRegex.find(line)?.groupValues?.get(1)?.toIntOrNull()
                    val pvTokens = pvRegex.find(line)?.groupValues?.get(1)
                        ?.trim()
                        ?.split(Regex("\\s+"))
                        ?.filter { it.isNotBlank() }
                        ?: emptyList()

                    if (parsedDepth >= bestDepth && (rawCp != null || rawMate != null)) {
                        bestDepth = parsedDepth
                        // Negate side-to-move score when Black is to move so White is always positive.
                        val sign = if (whiteToMove) 1 else -1
                        if (rawMate != null) {
                            bestMateWhite = if (rawMate == 0) 0 else rawMate * sign
                            bestCpWhite = null
                        } else if (rawCp != null) {
                            bestCpWhite = rawCp * sign
                            bestMateWhite = null
                        }
                        if (pvTokens.isNotEmpty()) {
                            bestLineUci = pvTokens.take(6)
                        }
                    }
                }
            } else if (line.startsWith("bestmove ")) {
                val token = line.split(Regex("\\s+")).getOrNull(1).orEmpty()
                bestMoveUci = if (token == "(none)") "" else token
                break
            }
        }

        val finalLineUci = if (bestLineUci.isNotEmpty()) {
            bestLineUci
        } else if (bestMoveUci.isNotEmpty()) {
            listOf(bestMoveUci)
        } else {
            emptyList()
        }

        val finalLineSan = board.uciLineToSan(finalLineUci, maxPlies = 6)

        val eval = EngineEval(
            cp = bestCpWhite,
            mate = bestMateWhite,
            depth = bestDepth,
            bestMoveUci = bestMoveUci.ifEmpty { finalLineUci.firstOrNull().orEmpty() },
            bestLineUci = finalLineUci,
            bestLineSan = finalLineSan
        )
        return eval to lastNodes
    }

    /**
     * Streams live MultiPV evaluations for Manual Coach Mode.
     * Clamps MultiPV to the number of legal moves and short-circuits terminal positions.
     */
    suspend fun analyzeFenMultiPv(
        fen: String,
        multiPv: Int = 3,
        maxDepth: Int = 18,
        onUpdate: (LiveAnalysisSnapshot) -> Unit
    ) = withContext(Dispatchers.IO) {
        val board = ChessBoard.fromFen(fen)
        val legalMoves = board.generateLegalMoves()
        if (legalMoves.isEmpty()) {
            val terminalEval = if (board.isInCheck()) {
                val whiteMate = if (board.sideToMove == PieceColor.WHITE) -1 else 1
                EngineEval(mate = whiteMate, depth = 0)
            } else {
                EngineEval(cp = 0, depth = 0)
            }
            onUpdate(
                LiveAnalysisSnapshot(
                    fen = fen,
                    depth = 0,
                    lines = emptyList(),
                    isComplete = true,
                    terminalEval = terminalEval
                )
            )
            return@withContext
        }

        val effectiveMultiPv = multiPv.coerceIn(1, legalMoves.size)
        val whiteToMove = board.sideToMove == PieceColor.WHITE
        val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause != null) sendStopImmediate()
        }

        try {
            if (!started || process?.isAlive != true) {
                start()
            }
            mutex.withLock {
                coroutineContext.ensureActive()
                if (!started || process?.isAlive != true) {
                    throw IllegalStateException("Stockfish engine is not running")
                }
                sendLocked("setoption name MultiPV value $effectiveMultiPv")
                sendLocked("isready")
                readUntilLocked { it.trim() == "readyok" }

                coroutineContext.ensureActive()
                sendLocked("position fen $fen")
                sendLocked("go depth $maxDepth")

                val pvMap = linkedMapOf<Int, MultiPvLine>()
                var highestDepth = 0
                var lastEmitMs = 0L

                val r = reader ?: throw IllegalStateException("Stockfish reader unavailable")
                while (true) {
                    coroutineContext.ensureActive()
                    val line = r.readLine()
                        ?: throw IllegalStateException("Stockfish process exited unexpectedly")
                    if (line.startsWith("info ") && line.contains(" score ")) {
                        val parsedDepth = depthRegex.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                        val pvRank = multipvRegex.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                        val rawCp = cpRegex.find(line)?.groupValues?.get(1)?.toIntOrNull()
                        val rawMate = mateRegex.find(line)?.groupValues?.get(1)?.toIntOrNull()
                        val pvTokens = pvRegex.find(line)?.groupValues?.get(1)
                            ?.trim()
                            ?.split(Regex("\\s+"))
                            ?.filter { it.isNotBlank() }
                            ?.take(6)
                            ?: emptyList()

                        if ((rawCp != null || rawMate != null) && pvTokens.isNotEmpty()) {
                            val sign = if (whiteToMove) 1 else -1
                            val eval = if (rawMate != null) {
                                EngineEval(
                                    mate = if (rawMate == 0) 0 else rawMate * sign,
                                    depth = parsedDepth,
                                    bestMoveUci = pvTokens.first(),
                                    bestLineUci = pvTokens
                                )
                            } else {
                                EngineEval(
                                    cp = rawCp!! * sign,
                                    depth = parsedDepth,
                                    bestMoveUci = pvTokens.first(),
                                    bestLineUci = pvTokens
                                )
                            }
                            val sanTokens = board.uciLineToSan(pvTokens, maxPlies = 6)
                            val finalEval = eval.copy(bestLineSan = sanTokens)
                            if (parsedDepth >= highestDepth) highestDepth = parsedDepth
                            val existing = pvMap[pvRank]
                            if (existing == null || parsedDepth >= existing.eval.depth) {
                                pvMap[pvRank] = MultiPvLine(
                                    rank = pvRank,
                                    eval = finalEval,
                                    movesUci = pvTokens,
                                    movesSan = sanTokens
                                )
                            }
                            val now = System.currentTimeMillis()
                            if (pvRank == effectiveMultiPv || now - lastEmitMs >= 120L) {
                                lastEmitMs = now
                                coroutineContext.ensureActive()
                                onUpdate(
                                    LiveAnalysisSnapshot(
                                        fen = fen,
                                        depth = highestDepth,
                                        lines = pvMap.values.sortedBy { it.rank },
                                        isComplete = false
                                    )
                                )
                            }
                        }
                    } else if (line.startsWith("bestmove ")) {
                        onUpdate(
                            LiveAnalysisSnapshot(
                                fen = fen,
                                depth = highestDepth,
                                lines = pvMap.values.sortedBy { it.rank },
                                isComplete = true
                            )
                        )
                        break
                    }
                }
            }
        } finally {
            cancelHandle?.dispose()
        }
    }

    fun sendStopImmediate() {
        runCatching {
            writer?.apply {
                write("stop\n")
                flush()
            }
        }
    }

    suspend fun stop() = withContext(Dispatchers.IO) {
        mutex.withLock { stopLocked() }
    }

    private fun stopLocked() {
        started = false
        runCatching {
            writer?.apply {
                write("stop\n")
                write("quit\n")
                flush()
            }
        }
        runCatching { writer?.close() }
        runCatching { reader?.close() }
        runCatching { process?.destroy() }
        runCatching { process?.destroyForcibly() }
        writer = null
        reader = null
        process = null
    }

    private fun sendLocked(cmd: String) {
        val w = writer ?: throw IllegalStateException("Stockfish writer unavailable")
        w.write(cmd)
        w.write("\n")
        w.flush()
    }

    private fun readUntilLocked(predicate: (String) -> Boolean) {
        val r = reader ?: throw IllegalStateException("Stockfish reader unavailable")
        while (true) {
            val line = r.readLine()
                ?: throw IllegalStateException("Stockfish terminated while initializing")
            if (predicate(line)) return
        }
    }

    private fun resolveBinaryAndNetwork(): Triple<String, EngineVariant, File?> {
        val nativeDir = context.applicationInfo.nativeLibraryDir
        val engineManager = EngineManager(context)
        val fullLib = File(nativeDir, "libstockfish_full.so")
        val liteLib = File(nativeDir, "libstockfish_lite.so")

        if (variant == EngineVariant.FULL && fullLib.exists() && engineManager.isFullEngineDownloaded()) {
            if (!fullLib.canExecute()) fullLib.setExecutable(true, true)
            return Triple(fullLib.absolutePath, EngineVariant.FULL, engineManager.fullEngineFile())
        }

        val target = when {
            liteLib.exists() -> liteLib
            else -> throw IllegalStateException(
                "Stockfish binary not found at ${liteLib.absolutePath}. Ensure libstockfish_lite.so is packaged for arm64-v8a."
            )
        }
        if (!target.canExecute()) target.setExecutable(true, true)
        return Triple(target.absolutePath, EngineVariant.LITE, null)
    }

    companion object {
        private const val TAG = "StockfishEngine"
        const val LITE_ENGINE_NAME = "Stockfish 18 Lite (NNUE)"
        const val LITE_NNUE_NAME = "nn-37f18f62d772.nnue"
        const val FULL_ENGINE_NAME = "Stockfish 19 (NNUE)"
        const val FULL_NNUE_NAME = "nn-1a298aa575a0.nnue"
        const val BUNDLED_ENGINE_NAME = LITE_ENGINE_NAME
        const val BUNDLED_NNUE_NAME = LITE_NNUE_NAME
        private const val BENCHMARK_FEN =
            "r1bq1rk1/pp2bppp/2n1pn2/2pp4/2PP4/2NBPN2/PP3PPP/R1BQ1RK1 w - - 0 8"
        private val devDateRegex = Regex("""dev-(\d{4})(\d{2})(\d{2})""", RegexOption.IGNORE_CASE)

        fun recommendDepth(elapsedMillis: Long, nps: Long): Pair<Int, String> = when {
            elapsedMillis < 350L || nps >= 1_200_000L -> 18 to "Very fast device"
            elapsedMillis < 800L || nps >= 600_000L -> 16 to "Fast device"
            elapsedMillis < 1800L || nps >= 250_000L -> 14 to "Balanced speed"
            else -> 12 to "Quick & power-saving"
        }

        fun dynamicNodeBudget(depth: Int): Long = when {
            depth <= 12 -> 80_000L
            depth <= 14 -> 180_000L
            depth <= 16 -> 320_000L
            depth <= 18 -> 500_000L
            depth <= 20 -> 900_000L
            else -> 1_400_000L
        }

        fun formatEngineName(raw: String): String {
            val cleaned = raw.trim().replace(Regex("\\s+"), " ")
            if (cleaned.isEmpty()) return "Stockfish (NNUE)"
            devDateRegex.find(cleaned)?.let { match ->
                val (year, month, day) = match.destructured
                return "Stockfish dev ($year-$month-$day)"
            }
            if (cleaned.contains("dev-", ignoreCase = true)) {
                return "Stockfish NNUE (dev)"
            }
            return if (cleaned.contains("nnue", ignoreCase = true)) {
                cleaned
            } else {
                "$cleaned (NNUE)"
            }
        }
    }
}

data class DeviceBenchmarkResult(
    val depth14Millis: Long,
    val nps: Long,
    val recommendedDepth: Int,
    val summary: String,
    val engineName: String = StockfishEngine.BUNDLED_ENGINE_NAME,
    val nnueNetwork: String = StockfishEngine.BUNDLED_NNUE_NAME
)

data class MultiPvLine(
    val rank: Int,
    val eval: EngineEval,
    val movesUci: List<String>,
    val movesSan: List<String>
)

data class LiveAnalysisSnapshot(
    val fen: String,
    val depth: Int,
    val lines: List<MultiPvLine>,
    val isComplete: Boolean,
    val terminalEval: EngineEval? = null
)
