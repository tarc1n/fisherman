package com.tarc1n.fisherman.engine

import android.app.ActivityManager
import android.content.Context
import com.tarc1n.fisherman.chess.ParsedPgn
import com.tarc1n.fisherman.data.AccuracyFlavor
import com.tarc1n.fisherman.data.AnalysisProgress
import com.tarc1n.fisherman.data.AnalysisStage
import com.tarc1n.fisherman.data.AnalyzedGame
import com.tarc1n.fisherman.data.AnalyzedMove
import com.tarc1n.fisherman.data.EngineEval
import com.tarc1n.fisherman.data.EngineVariant
import com.tarc1n.fisherman.data.EvaluationMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.coroutineContext

/**
 * Orchestrates 100% deterministic full-game on-device Stockfish analysis using
 * a pool of independent single-threaded workers (1 thread, 16 MB hash each),
 * clearing hash before each position and emitting live moves strictly in ply order.
 */
class GameAnalyzer(private val context: Context) {

    suspend fun analyze(
        parsedPgn: ParsedPgn,
        rawPgn: String,
        depth: Int,
        evaluationMode: EvaluationMode = EvaluationMode.STATIC,
        accuracyFlavor: AccuracyFlavor = AccuracyFlavor.LICHESS,
        engineVariant: EngineVariant = EngineVariant.LITE,
        gameId: String = UUID.randomUUID().toString(),
        onProgress: (AnalysisProgress) -> Unit,
        onMoveAnalyzed: (AnalyzedMove, AnalysisProgress) -> Unit = { _, _ -> }
    ): AnalyzedGame {
        val totalPlies = parsedPgn.plies.size
        val dynamicBoost = evaluationMode == EvaluationMode.DYNAMIC
        val fens = List(totalPlies + 1) { idx ->
            if (idx == 0) parsedPgn.initialFen else parsedPgn.plies[idx - 1].fenAfter
        }

        val workerCount = computeWorkerCount(context, fens.size)
        val workers = Collections.synchronizedList(mutableListOf<StockfishEngine>())

        try {
            onProgress(
                AnalysisProgress(
                    stage = AnalysisStage.RUNNING_STOCKFISH,
                    currentPly = 0,
                    totalPlies = totalPlies,
                    currentMoveLabel = "Starting position",
                    statusMessage = "Starting engine…",
                    engineDepth = depth,
                    evaluationMode = evaluationMode
                )
            )

            // Spawn and initialize all independent 1-thread workers in parallel.
            val readyWorkers = coroutineScope {
                (0 until workerCount).map {
                    async(Dispatchers.IO) {
                        val engine = StockfishEngine(context, engineVariant)
                        workers.add(engine)
                        engine.start(threads = 1, hashMb = WORKER_HASH_MB)
                        engine
                    }
                }.awaitAll()
            }

            val engineName = readyWorkers.firstOrNull()?.engineName ?: StockfishEngine.BUNDLED_ENGINE_NAME
            val nnueNetwork = readyWorkers.firstOrNull()?.nnueNetwork ?: StockfishEngine.BUNDLED_NNUE_NAME
            val startNanos = System.nanoTime()

            onProgress(
                AnalysisProgress(
                    stage = AnalysisStage.RUNNING_STOCKFISH,
                    currentPly = 0,
                    totalPlies = totalPlies,
                    currentMoveLabel = "Starting position",
                    statusMessage = "Starting engine…",
                    engineName = engineName,
                    engineDepth = depth,
                    evaluationMode = evaluationMode
                )
            )

            val nextPosIndex = AtomicInteger(0)
            val evals = arrayOfNulls<EngineEval>(fens.size)
            val emitMutex = Mutex()
            var emittedPlies = 0
            val analyzedMoves = ArrayList<AnalyzedMove>(totalPlies)

            coroutineScope {
                readyWorkers.forEach { worker ->
                    launch(Dispatchers.IO) {
                        while (true) {
                            coroutineContext.ensureActive()
                            val posIdx = nextPosIndex.getAndIncrement()
                            if (posIdx >= fens.size) break

                            val eval = worker.evaluateFen(
                                fen = fens[posIdx],
                                depth = depth,
                                dynamicBoost = dynamicBoost,
                                clearHashBeforeSearch = true
                            )

                            emitMutex.withLock {
                                evals[posIdx] = eval
                                while (
                                    emittedPlies < totalPlies &&
                                    evals[emittedPlies] != null &&
                                    evals[emittedPlies + 1] != null
                                ) {
                                    val plyIndex = emittedPlies
                                    val ply = parsedPgn.plies[plyIndex]
                                    val prevEval = evals[plyIndex]!!
                                    val evalAfter = evals[plyIndex + 1]!!

                                    val cls = MoveClassifier.classifyMove(
                                        ply = ply.ply,
                                        playedUci = ply.uci,
                                        evalBefore = prevEval,
                                        evalAfter = evalAfter,
                                        isWhiteMove = ply.isWhiteMove,
                                        isCheckmate = ply.isCheckmate
                                    )

                                    val bestMoveSan = prevEval.bestLineSan.firstOrNull() ?: ply.san
                                    val analyzedMove = AnalyzedMove(
                                        ply = ply.ply,
                                        moveNumber = ply.moveNumber,
                                        isWhiteMove = ply.isWhiteMove,
                                        san = ply.san,
                                        uci = ply.uci,
                                        from = ply.from,
                                        to = ply.to,
                                        fenBefore = ply.fenBefore,
                                        fenAfter = ply.fenAfter,
                                        evalBefore = prevEval,
                                        evalAfter = evalAfter,
                                        winPercentBefore = cls.winPercentBefore,
                                        winPercentAfter = cls.winPercentAfter,
                                        winLoss = cls.winLoss,
                                        accuracy = cls.accuracy,
                                        classification = cls.classification,
                                        bestMoveSan = bestMoveSan,
                                        bestMoveUci = prevEval.bestMoveUci,
                                        bestLineSan = prevEval.bestLineSan,
                                        refutationLineSan = evalAfter.bestLineSan,
                                        isCapture = ply.isCapture,
                                        isCheck = ply.isCheck,
                                        isCheckmate = ply.isCheckmate
                                    )
                                    analyzedMoves.add(analyzedMove)
                                    emittedPlies++

                                    val nextPly = parsedPgn.plies.getOrNull(plyIndex + 1)
                                    val nextLabel = nextPly?.let {
                                        if (it.isWhiteMove) "${it.moveNumber}. ${it.san}" else "${it.moveNumber}... ${it.san}"
                                    } ?: analyzedMove.moveLabel()

                                    val batchedProgress = AnalysisProgress(
                                        stage = AnalysisStage.RUNNING_STOCKFISH,
                                        currentPly = ply.ply,
                                        totalPlies = totalPlies,
                                        currentMoveLabel = nextLabel,
                                        currentEvalDisplay = evalAfter.formatDisplay(),
                                        statusMessage = "Depth $depth • Move ${ply.ply} of $totalPlies",
                                        engineName = engineName,
                                        engineDepth = depth,
                                        evaluationMode = evaluationMode,
                                        lastReachedDepth = evalAfter.depth,
                                        savedGameId = gameId
                                    )
                                    onMoveAnalyzed(analyzedMove, batchedProgress)
                                }
                            }
                        }
                    }
                }
            }

            val elapsedMs = ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(1L)

            val whiteAcc = MoveClassifier.computePlayerAccuracy(
                analyzedMoves,
                forWhite = true,
                flavor = accuracyFlavor
            )
            val blackAcc = MoveClassifier.computePlayerAccuracy(
                analyzedMoves,
                forWhite = false,
                flavor = accuracyFlavor
            )

            val white = parsedPgn.headers["White"]?.takeIf { it.isNotBlank() } ?: "White"
            val black = parsedPgn.headers["Black"]?.takeIf { it.isNotBlank() } ?: "Black"
            val opening = extractOpeningFromHeaders(parsedPgn.headers)
            val event = extractEventFromHeaders(parsedPgn.headers, white, black)

            return AnalyzedGame(
                id = gameId,
                title = "$white vs $black",
                whitePlayer = white,
                blackPlayer = black,
                event = event,
                date = parsedPgn.headers["Date"]?.takeIf { it.isNotBlank() && it != "????.??.??" } ?: "",
                result = parsedPgn.result,
                opening = opening,
                initialFen = parsedPgn.initialFen,
                rawPgn = rawPgn.trim(),
                stockfishDepth = depth,
                whiteAccuracy = whiteAcc,
                blackAccuracy = blackAcc,
                moves = analyzedMoves,
                engineName = engineName,
                nnueNetwork = nnueNetwork,
                engineElapsedMs = elapsedMs,
                evaluationMode = evaluationMode
            )
        } finally {
            withContext(NonCancellable) {
                val snapshot = synchronized(workers) { workers.toList() }
                snapshot.forEach { it.sendStopImmediate() }
                snapshot.forEach { it.stop() }
            }
        }
    }

    private fun computeWorkerCount(context: Context, positionCount: Int): Int {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val ramMb = if (am != null) {
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            info.totalMem / (1024L * 1024L)
        } else {
            4096L
        }
        val ramCap = if (ramMb < 3500L) 2 else 4
        val coresCap = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, ramCap)
        return coresCap.coerceAtMost(positionCount.coerceAtLeast(1))
    }

    companion object {
        private const val WORKER_HASH_MB = 16
        private val MOVE_SEQ_SUFFIX_REGEX = Regex("""-\d+\..*""")
        private val MULTI_SPACE_REGEX = Regex("""\s+""")

        fun extractOpeningFromEcoUrl(url: String): String {
            val idx = url.indexOf("/openings/", ignoreCase = true)
            if (idx < 0) return ""
            val slug = url.substring(idx + "/openings/".length)
                .substringBefore('?')
                .substringBefore('#')
                .trim()
                .trim('/')
            if (slug.isBlank()) return ""
            val withoutMoves = MOVE_SEQ_SUFFIX_REGEX.replace(slug, "")
            return withoutMoves
                .replace('-', ' ')
                .replace('_', ' ')
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
        }

        fun extractOpeningFromHeaders(headers: Map<String, String>): String {
            val explicit = headers["Opening"]?.trim().orEmpty()
            if (explicit.isNotBlank() && explicit != "?" && !explicit.equals("Chess Game", ignoreCase = true)) {
                return explicit
            }
            val ecoUrl = headers["ECOUrl"]?.trim().orEmpty()
            if (ecoUrl.isNotBlank()) {
                val parsed = extractOpeningFromEcoUrl(ecoUrl)
                if (parsed.isNotBlank()) return parsed
            }
            val eco = headers["ECO"]?.trim().orEmpty()
            if (eco.isNotBlank() && eco != "?") {
                return "ECO $eco"
            }
            return ""
        }

        fun extractEventFromHeaders(
            headers: Map<String, String>,
            white: String,
            black: String
        ): String {
            val raw = headers["Event"]?.trim().orEmpty()
            if (raw.isBlank() ||
                raw == "?" ||
                raw.equals("Imported Game", ignoreCase = true) ||
                raw.equals("Live Chess", ignoreCase = true)
            ) {
                return ""
            }
            val normalized = raw.replace(MULTI_SPACE_REGEX, " ").lowercase(java.util.Locale.US)
            val w = white.trim().lowercase(java.util.Locale.US)
            val b = black.trim().lowercase(java.util.Locale.US)
            val duplicateMatchups = setOf(
                "$w vs $b",
                "$w vs. $b",
                "$b vs $w",
                "$b vs. $w"
            )
            return if (normalized in duplicateMatchups) "" else raw
        }
    }
}
