package com.tarc1n.fisherman.ai

import com.tarc1n.fisherman.chess.PieceColor
import com.tarc1n.fisherman.data.AnalyzedGame
import com.tarc1n.fisherman.data.AppLanguage
import com.tarc1n.fisherman.data.CoachingTone
import com.tarc1n.fisherman.data.GeminiErrorKind
import com.tarc1n.fisherman.data.GeminiModelInfo
import com.tarc1n.fisherman.engine.MultiPvLine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Google AI (Gemini) REST client supporting:
 * - SSE streaming (`streamGenerateContent?alt=sse`) for live move-by-move progress
 * - Token usage metadata capture for local daily usage tracking
 * - Structured error classification with fail-fast on exhausted daily quotas
 * - Exponential-backoff retries for transient overload / network / short rate limits
 */
class GeminiClient {

    private val json by lazy { Json { ignoreUnknownKeys = true } }
    private val mediaType by lazy { "application/json; charset=utf-8".toMediaType() }

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    data class RetryEvent(
        val attempt: Int,
        val maxAttempts: Int,
        val delaySeconds: Int?,
        val kind: GeminiErrorKind?
    )

    private data class StreamedResult(
        val text: String,
        val promptTokens: Long,
        val outputTokens: Long
    )

    data class PositionExplanation(
        val text: String,
        val promptTokens: Long,
        val outputTokens: Long
    )

    suspend fun fetchAvailableModels(
        apiKey: String,
        onStatusUpdate: ((String) -> Unit)? = null
    ): Result<List<GeminiModelInfo>> = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return@withContext Result.failure(
                IllegalArgumentException("Enter your Google AI API key first.")
            )
        }

        val collected = ArrayList<RawGeminiModel>()
        var pageToken: String? = null
        var pages = 0

        while (pages < 5) {
            pages++
            val url = buildString {
                append("https://generativelanguage.googleapis.com/v1beta/models?pageSize=100")
                if (!pageToken.isNullOrBlank()) {
                    append("&pageToken=").append(java.net.URLEncoder.encode(pageToken, "UTF-8"))
                }
            }
            val request = Request.Builder()
                .url(url)
                .addHeader("x-goog-api-key", trimmedKey)
                .get()
                .build()

            val bodyResult = executeWithRetries(
                maxAttempts = 3,
                retryActionLabel = "Loading models",
                onStatusUpdate = onStatusUpdate
            ) {
                executeRawRequest(request)
            }

            val body = bodyResult.getOrElse { return@withContext Result.failure(it) }
            val root = try {
                json.parseToJsonElement(body).jsonObject
            } catch (e: Exception) {
                return@withContext Result.failure(e)
            }

            val modelsArray = root["models"]?.jsonArray
            if (modelsArray != null) {
                for (elem in modelsArray) {
                    val obj = elem.jsonObject
                    val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val displayName = obj["displayName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val desc = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val methods = obj["supportedGenerationMethods"]?.jsonArray
                        ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                        .orEmpty()
                    val inputLimit = obj["inputTokenLimit"]?.jsonPrimitive?.intOrNull
                    val outputLimit = obj["outputTokenLimit"]?.jsonPrimitive?.intOrNull
                    collected.add(RawGeminiModel(name, displayName, desc, methods, inputLimit, outputLimit))
                }
            }

            val nextToken = root["nextPageToken"]?.jsonPrimitive?.contentOrNull
            if (nextToken.isNullOrBlank()) break
            pageToken = nextToken
        }

        val filtered = GeminiModelFilter.filterAndSort(collected)
        if (filtered.isEmpty()) {
            Result.failure(IllegalStateException("No compatible Gemini text models were returned for this key."))
        } else {
            Result.success(filtered)
        }
    }

    suspend fun testKey(
        apiKey: String,
        model: String,
        onStatusUpdate: ((String) -> Unit)? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Enter your Google AI API key first."))
        }
        val cleanModel = model.trim().ifEmpty { DEFAULT_MODEL }
        val payload = buildTestKeyPayload(cleanModel)

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent"
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", trimmedKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toRequestBody(mediaType))
            .build()

        val bodyResult = executeWithRetries(
            maxAttempts = 3,
            retryActionLabel = "Testing connection",
            onStatusUpdate = onStatusUpdate
        ) {
            executeRawRequest(request, cleanModel)
        }

        val body = bodyResult.getOrElse { return@withContext Result.failure(it) }
        return@withContext try {
            val text = extractVisibleTextFromGenerateContent(body, json)
            Result.success(text.ifEmpty { "Connected" })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun generateCommentary(
        apiKey: String,
        model: String,
        game: AnalyzedGame,
        tone: CoachingTone,
        language: AppLanguage = AppLanguage.ENGLISH,
        onStatusUpdate: ((String) -> Unit)? = null,
        onRetryEvent: ((RetryEvent) -> Unit)? = null,
        onStreamProgress: ((StreamProgressSnapshot) -> Unit)? = null
    ): Result<ParsedCommentary> = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return@withContext Result.failure(
                GeminiApiException(
                    GeminiApiFailure(
                        kind = GeminiErrorKind.AUTH_ERROR,
                        statusCode = null,
                        message = "Missing Google AI API key. Add your key in Settings."
                    )
                )
            )
        }
        val cleanModel = model.trim().ifEmpty { DEFAULT_MODEL }
        val prompt = CommentaryPromptBuilder.build(game, tone, language)
        val payload = buildCommentaryPayload(cleanModel, prompt)

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:streamGenerateContent?alt=sse"
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", trimmedKey)
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "text/event-stream")
            .post(payload.toRequestBody(mediaType))
            .build()

        val streamResult = executeWithRetries(
            maxAttempts = 4,
            retryActionLabel = "Generating AI commentary",
            onStatusUpdate = onStatusUpdate,
            onRetryEvent = onRetryEvent
        ) {
            executeStreamingRequest(
                request = request,
                model = cleanModel,
                totalPlies = game.moves.size,
                onStreamProgress = onStreamProgress
            )
        }

        streamResult.mapCatching { streamed ->
            if (streamed.text.isBlank()) {
                throw IllegalStateException("AI returned an empty response.")
            }
            val parsed = CommentaryDumpParser.parse(streamed.text)
            if (parsed.moveComments.isEmpty() && parsed.summary.isBlank()) {
                throw IllegalStateException("AI returned an unexpected format. You can inspect the full text or retry.")
            }
            parsed.copy(
                promptTokens = streamed.promptTokens,
                outputTokens = streamed.outputTokens
            )
        }
    }

    suspend fun explainPosition(
        apiKey: String,
        model: String,
        fen: String,
        sideToMove: PieceColor,
        lines: List<MultiPvLine>,
        recentMovesSan: List<String>,
        tone: CoachingTone,
        language: AppLanguage = AppLanguage.ENGLISH,
        onPartialText: ((String) -> Unit)? = null
    ): Result<PositionExplanation> = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return@withContext Result.failure(
                GeminiApiException(
                    GeminiApiFailure(
                        kind = GeminiErrorKind.AUTH_ERROR,
                        statusCode = null,
                        message = "Missing Google AI API key. Add your key in Settings."
                    )
                )
            )
        }
        val cleanModel = model.trim().ifEmpty { DEFAULT_MODEL }
        val prompt = CommentaryPromptBuilder.buildPositionExplanation(
            fen = fen,
            sideToMove = sideToMove,
            lines = lines,
            recentMovesSan = recentMovesSan,
            tone = tone,
            language = language
        )
        val payload = buildCommentaryPayload(cleanModel, prompt)
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:streamGenerateContent?alt=sse"
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", trimmedKey)
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "text/event-stream")
            .post(payload.toRequestBody(mediaType))
            .build()

        var lastPartialEmit = 0L
        val result = executeWithRetries(
            maxAttempts = 3,
            retryActionLabel = "Explaining position",
            onStatusUpdate = null
        ) {
            executeStreamingTextRequest(
                request = request,
                model = cleanModel,
                onTextDelta = { textSoFar ->
                    if (onPartialText != null) {
                        val now = System.currentTimeMillis()
                        if (now - lastPartialEmit >= 80L) {
                            lastPartialEmit = now
                            onPartialText(textSoFar)
                        }
                    }
                }
            )
        }

        result.map { streamed ->
            PositionExplanation(
                text = streamed.text.trim(),
                promptTokens = streamed.promptTokens,
                outputTokens = streamed.outputTokens
            )
        }
    }

    private suspend fun executeStreamingTextRequest(
        request: Request,
        model: String,
        onTextDelta: (String) -> Unit
    ): Result<StreamedResult> {
        currentCoroutineContext().ensureActive()
        val call = client.newCall(request)
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) {
                client.dispatcher.executorService.execute {
                    runCatching { call.cancel() }
                }
            }
        }
        return try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    val apiMessage = extractErrorMessage(body)
                    val retryAfter = response.header("Retry-After")
                    val failure = GeminiErrorClassifier.classify(
                        statusCode = response.code,
                        apiMessage = apiMessage ?: body.take(200),
                        retryAfterHeader = retryAfter,
                        model = model
                    )
                    return Result.failure(GeminiApiException(failure))
                }

                val accumulated = StringBuilder(512)
                var promptTokens = 0L
                var candidatesTokens = 0L
                var thoughtsTokens = 0L
                var blockReason: String? = null
                var finishReason: String? = null

                val reader = response.body?.byteStream()?.bufferedReader(Charsets.UTF_8)
                    ?: return Result.failure(IOException("Empty response stream."))

                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = reader.readLine() ?: break
                    if (!line.startsWith("data:")) continue
                    val data = line.removePrefix("data:").trim()
                    if (data.isEmpty() || data == "[DONE]") continue

                    val root = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull()
                        ?: continue

                    root["usageMetadata"]?.jsonObject?.let { usage ->
                        usage["promptTokenCount"]?.jsonPrimitive?.longOrNull?.let { promptTokens = it }
                        usage["candidatesTokenCount"]?.jsonPrimitive?.longOrNull?.let { candidatesTokens = it }
                        usage["thoughtsTokenCount"]?.jsonPrimitive?.longOrNull?.let { thoughtsTokens = it }
                    }
                    root["promptFeedback"]
                        ?.jsonObject?.get("blockReason")?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.isNotBlank() }
                        ?.let { blockReason = it }

                    val candidates = root["candidates"]?.jsonArray
                    if (candidates.isNullOrEmpty()) continue
                    val firstCandidate = candidates[0].jsonObject
                    firstCandidate["finishReason"]?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.isNotBlank() }
                        ?.let { finishReason = it }

                    val parts = firstCandidate["content"]?.jsonObject?.get("parts")?.jsonArray ?: continue
                    var appended = false
                    for (p in parts) {
                        val obj = p.jsonObject
                        val isThought = obj["thought"]?.jsonPrimitive?.booleanOrNull == true
                        val t = obj["text"]?.jsonPrimitive?.contentOrNull
                        if (!t.isNullOrEmpty() && !isThought) {
                            accumulated.append(t)
                            appended = true
                        }
                    }
                    if (appended) {
                        onTextDelta(accumulated.toString())
                    }
                }

                val totalOutputTokens = candidatesTokens + thoughtsTokens
                if (accumulated.isBlank()) {
                    return Result.failure(
                        IllegalStateException(
                            buildEmptyResponseMessage(
                                blockReason = blockReason,
                                finishReason = finishReason,
                                thoughtsTokens = thoughtsTokens
                            )
                        )
                    )
                }

                Result.success(
                    StreamedResult(
                        text = accumulated.toString(),
                        promptTokens = promptTokens,
                        outputTokens = totalOutputTokens
                    )
                )
            }
        } catch (ce: CancellationException) {
            client.dispatcher.executorService.execute { runCatching { call.cancel() } }
            throw ce
        } catch (e: IOException) {
            client.dispatcher.executorService.execute { runCatching { call.cancel() } }
            if (!currentCoroutineContext().isActive) {
                throw CancellationException("Request cancelled", e)
            }
            Result.failure(
                GeminiApiException(
                    GeminiApiFailure(
                        kind = GeminiErrorKind.NETWORK_OR_OTHER,
                        statusCode = null,
                        message = "Network error contacting Google AI: ${e.message}"
                    )
                )
            )
        } catch (e: Exception) {
            client.dispatcher.executorService.execute { runCatching { call.cancel() } }
            if (!currentCoroutineContext().isActive) {
                throw CancellationException("Request cancelled", e)
            }
            Result.failure(e)
        } finally {
            cancelHandle?.dispose()
        }
    }

    private suspend fun executeStreamingRequest(
        request: Request,
        model: String,
        totalPlies: Int,
        onStreamProgress: ((StreamProgressSnapshot) -> Unit)?
    ): Result<StreamedResult> {
        currentCoroutineContext().ensureActive()
        val call = client.newCall(request)
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        return try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    val apiMessage = extractErrorMessage(body)
                    val retryAfter = response.header("Retry-After")
                    val failure = GeminiErrorClassifier.classify(
                        statusCode = response.code,
                        apiMessage = apiMessage ?: body.take(200),
                        retryAfterHeader = retryAfter,
                        model = model
                    )
                    return Result.failure(GeminiApiException(failure))
                }

                val accumulated = StringBuilder(4096)
                var promptTokens = 0L
                var candidatesTokens = 0L
                var thoughtsTokens = 0L
                var lastCompletedMoves = -1
                var lastActivePly: Int? = null
                var lastSummaryDone = false
                var lastEmitTime = 0L
                var blockReason: String? = null
                var finishReason: String? = null

                val reader = response.body?.byteStream()?.bufferedReader(Charsets.UTF_8)
                    ?: return Result.failure(IOException("Empty response stream."))

                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = reader.readLine() ?: break
                    if (!line.startsWith("data:")) continue
                    val data = line.removePrefix("data:").trim()
                    if (data.isEmpty() || data == "[DONE]") continue

                    val root = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull()
                        ?: continue

                    root["usageMetadata"]?.jsonObject?.let { usage ->
                        usage["promptTokenCount"]?.jsonPrimitive?.longOrNull?.let { promptTokens = it }
                        usage["candidatesTokenCount"]?.jsonPrimitive?.longOrNull?.let { candidatesTokens = it }
                        usage["thoughtsTokenCount"]?.jsonPrimitive?.longOrNull?.let { thoughtsTokens = it }
                    }

                    root["promptFeedback"]
                        ?.jsonObject?.get("blockReason")?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.isNotBlank() }
                        ?.let { blockReason = it }

                    val candidates = root["candidates"]?.jsonArray
                    if (candidates.isNullOrEmpty()) {
                        continue
                    }

                    val firstCandidate = candidates[0].jsonObject
                    firstCandidate["finishReason"]?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.isNotBlank() }
                        ?.let { finishReason = it }

                    val parts = firstCandidate["content"]?.jsonObject?.get("parts")?.jsonArray
                    var appended = false
                    var sawThought = false
                    if (parts != null) {
                        for (p in parts) {
                            val obj = p.jsonObject
                            val isThought = obj["thought"]?.jsonPrimitive?.booleanOrNull == true
                            val t = obj["text"]?.jsonPrimitive?.contentOrNull
                            if (!t.isNullOrEmpty()) {
                                if (isThought) {
                                    sawThought = true
                                } else {
                                    accumulated.append(t)
                                    appended = true
                                }
                            }
                        }
                    }

                    if (onStreamProgress != null && (appended || sawThought)) {
                        val now = System.currentTimeMillis()
                        if (appended) {
                            val snapshot = CommentaryStreamTracker.inspect(accumulated.toString(), totalPlies)
                            val changedMilestone = snapshot.completedMoves != lastCompletedMoves ||
                                snapshot.activeMovePly != lastActivePly ||
                                snapshot.summaryDone != lastSummaryDone
                            if (changedMilestone || now - lastEmitTime >= 220L) {
                                lastCompletedMoves = snapshot.completedMoves
                                lastActivePly = snapshot.activeMovePly
                                lastSummaryDone = snapshot.summaryDone
                                lastEmitTime = now
                                onStreamProgress(snapshot.copy(isThinking = false))
                            }
                        } else if (sawThought && accumulated.isEmpty() && now - lastEmitTime >= 400L) {
                            lastEmitTime = now
                            onStreamProgress(
                                StreamProgressSnapshot(
                                    summaryStarted = false,
                                    summaryDone = false,
                                    completedMoves = 0,
                                    activeMovePly = null,
                                    latestSnippet = "",
                                    isThinking = true
                                )
                            )
                        }
                    }
                }

                val totalOutputTokens = candidatesTokens + thoughtsTokens
                if (accumulated.isBlank()) {
                    return Result.failure(
                        IllegalStateException(
                            buildEmptyResponseMessage(
                                blockReason = blockReason,
                                finishReason = finishReason,
                                thoughtsTokens = thoughtsTokens
                            )
                        )
                    )
                }

                Result.success(
                    StreamedResult(
                        text = accumulated.toString(),
                        promptTokens = promptTokens,
                        outputTokens = totalOutputTokens
                    )
                )
            }
        } catch (ce: CancellationException) {
            call.cancel()
            throw ce
        } catch (e: IOException) {
            call.cancel()
            if (!currentCoroutineContext().isActive) {
                throw CancellationException("Request cancelled", e)
            }
            Result.failure(
                GeminiApiException(
                    GeminiApiFailure(
                        kind = GeminiErrorKind.NETWORK_OR_OTHER,
                        statusCode = null,
                        message = "Network error contacting Google AI: ${e.message}"
                    )
                )
            )
        } catch (e: Exception) {
            call.cancel()
            if (!currentCoroutineContext().isActive) {
                throw CancellationException("Request cancelled", e)
            }
            Result.failure(e)
        } finally {
            cancelHandle?.dispose()
        }
    }

    private suspend fun <T> executeWithRetries(
        maxAttempts: Int,
        retryActionLabel: String,
        onStatusUpdate: ((String) -> Unit)?,
        onRetryEvent: ((RetryEvent) -> Unit)? = null,
        block: suspend () -> Result<T>
    ): Result<T> {
        var attempt = 1
        while (true) {
            currentCoroutineContext().ensureActive()
            if (attempt > 1) {
                if (onRetryEvent != null) {
                    onRetryEvent(RetryEvent(attempt, maxAttempts, delaySeconds = null, kind = null))
                } else {
                    onStatusUpdate?.invoke("$retryActionLabel ($attempt/$maxAttempts)…")
                }
            }

            val result = try {
                block()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Result.failure(e)
            }

            if (result.isSuccess) return result

            val err = result.exceptionOrNull()
            val failure = (err as? GeminiApiException)?.failure
            val retryable = if (failure != null) {
                when (failure.kind) {
                    GeminiErrorKind.USER_SWITCH,
                    GeminiErrorKind.AUTH_ERROR,
                    GeminiErrorKind.MODEL_NOT_FOUND -> false
                    GeminiErrorKind.QUOTA_EXCEEDED -> !failure.isHardQuotaExhausted
                    GeminiErrorKind.MODEL_OVERLOADED -> true
                    GeminiErrorKind.NETWORK_OR_OTHER -> failure.statusCode == null || GeminiRetryPolicy.isRetryableHttpCode(failure.statusCode)
                }
            } else {
                err is IOException
            }

            if (!retryable || attempt >= maxAttempts) {
                return result
            }

            val retryHeader = failure?.retryAfterSeconds?.toString()
            val jitter = Random.nextLong(0L, 450L)
            val delayMs = GeminiRetryPolicy.computeDelayMillis(
                retryNumber = attempt,
                retryAfterHeader = retryHeader,
                jitterMillis = jitter
            )
            val seconds = ((delayMs + 500L) / 1_000L).coerceAtLeast(1L).toInt()
            if (onRetryEvent != null) {
                onRetryEvent(
                    RetryEvent(
                        attempt = attempt + 1,
                        maxAttempts = maxAttempts,
                        delaySeconds = seconds,
                        kind = failure?.kind
                    )
                )
            } else {
                val reason = when (failure?.kind) {
                    GeminiErrorKind.MODEL_OVERLOADED -> "Model busy (503)"
                    GeminiErrorKind.QUOTA_EXCEEDED -> "Rate limited (429)"
                    else -> failure?.statusCode?.let { "Error ($it)" } ?: "Temporary network issue"
                }
                onStatusUpdate?.invoke("$reason — retrying in ${seconds}s (${attempt + 1}/$maxAttempts)…")
            }
            delay(delayMs)
            attempt++
        }
    }

    private suspend fun executeRawRequest(request: Request, modelForErrors: String? = null): Result<String> {
        currentCoroutineContext().ensureActive()
        val call = client.newCall(request)
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        return try {
            call.execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val apiMessage = extractErrorMessage(body)
                    val retryAfter = response.header("Retry-After")
                    val failure = GeminiErrorClassifier.classify(
                        statusCode = response.code,
                        apiMessage = apiMessage ?: body.take(200),
                        retryAfterHeader = retryAfter,
                        model = modelForErrors
                    )
                    return Result.failure(GeminiApiException(failure))
                }
                Result.success(body)
            }
        } catch (ce: CancellationException) {
            call.cancel()
            throw ce
        } catch (e: IOException) {
            call.cancel()
            if (!currentCoroutineContext().isActive) {
                throw CancellationException("Request cancelled", e)
            }
            Result.failure(
                GeminiApiException(
                    GeminiApiFailure(
                        kind = GeminiErrorKind.NETWORK_OR_OTHER,
                        statusCode = null,
                        message = "Network error contacting Google AI: ${e.message}"
                    )
                )
            )
        } catch (e: Exception) {
            call.cancel()
            if (!currentCoroutineContext().isActive) {
                throw CancellationException("Request cancelled", e)
            }
            Result.failure(e)
        } finally {
            cancelHandle?.dispose()
        }
    }

    private fun extractErrorMessage(body: String): String? = runCatching {
        json.parseToJsonElement(body)
            .jsonObject["error"]
            ?.jsonObject?.get("message")
            ?.jsonPrimitive?.contentOrNull
    }.getOrNull()

    companion object {
        const val DEFAULT_MODEL = "gemini-3.5-flash-lite"

        private val GEMINI_4_PREFIXES = listOf(
            "gemini-4",
            "gemini-helium",
            "gemini-hydrogen",
            "gemini-neon",
            "gemini-carbon",
            "gemini-argon"
        )

        internal fun isGemini4Model(model: String): Boolean {
            val lower = model.trim().removePrefix("models/").lowercase()
            return GEMINI_4_PREFIXES.any { lower.startsWith(it) }
        }

        internal fun supportsThinkingLevel(model: String): Boolean {
            val lower = model.trim().removePrefix("models/").lowercase()
            return isGemini4Model(lower) || lower.startsWith("gemini-3")
        }

        internal fun thinkingLevelFor(model: String, isKeyTest: Boolean): String? {
            if (!supportsThinkingLevel(model)) return null
            val lower = model.trim().removePrefix("models/").lowercase()
            val isHelium = lower == "gemini-helium" ||
                lower.startsWith("gemini-helium-") ||
                lower.startsWith("gemini-4-helium")
            return if (isKeyTest && isHelium) "MINIMAL" else "LOW"
        }

        internal fun buildTestKeyPayload(model: String): String {
            val isG4 = isGemini4Model(model)
            val thinkingLevel = thinkingLevelFor(model, isKeyTest = true)
            return buildJsonObject {
                putJsonArray("contents") {
                    addJsonObject {
                        putJsonArray("parts") {
                            addJsonObject {
                                put("text", "Reply with exactly: Ready")
                            }
                        }
                    }
                }
                putJsonObject("generationConfig") {
                    put("maxOutputTokens", if (isG4) 1024 else 16)
                    if (!isG4) {
                        put("temperature", 0.0)
                    }
                    if (thinkingLevel != null) {
                        putJsonObject("thinkingConfig") {
                            put("thinkingLevel", thinkingLevel)
                        }
                    }
                }
            }.toString()
        }

        internal fun buildCommentaryPayload(model: String, prompt: String): String {
            val isG4 = isGemini4Model(model)
            val thinkingLevel = thinkingLevelFor(model, isKeyTest = false)
            return buildJsonObject {
                putJsonArray("contents") {
                    addJsonObject {
                        putJsonArray("parts") {
                            addJsonObject {
                                put("text", prompt)
                            }
                        }
                    }
                }
                putJsonObject("generationConfig") {
                    if (!isG4) {
                        put("temperature", 0.45)
                    }
                    put("maxOutputTokens", if (isG4) 65536 else 8192)
                    if (thinkingLevel != null) {
                        putJsonObject("thinkingConfig") {
                            put("thinkingLevel", thinkingLevel)
                        }
                    }
                }
            }.toString()
        }

        internal fun extractVisibleTextFromGenerateContent(body: String, json: Json): String {
            val root = json.parseToJsonElement(body).jsonObject
            val parts = root["candidates"]?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray
                ?: return ""
            return parts.mapNotNull { elem ->
                val obj = elem.jsonObject
                if (obj["thought"]?.jsonPrimitive?.booleanOrNull == true) {
                    null
                } else {
                    obj["text"]?.jsonPrimitive?.contentOrNull
                }
            }.joinToString("\n").trim()
        }

        internal fun buildEmptyResponseMessage(
            blockReason: String?,
            finishReason: String?,
            thoughtsTokens: Long
        ): String = when {
            !blockReason.isNullOrBlank() -> "No commentary returned ($blockReason)."
            !finishReason.isNullOrBlank() && thoughtsTokens > 0L ->
                "AI returned an empty response (finishReason: $finishReason, thought tokens: $thoughtsTokens)."
            !finishReason.isNullOrBlank() ->
                "AI returned an empty response (finishReason: $finishReason)."
            thoughtsTokens > 0L ->
                "AI returned an empty response (thought tokens: $thoughtsTokens)."
            else -> "AI returned an empty response."
        }
    }
}
