package com.tarc1n.fisherman.engine

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.coroutineContext

/**
 * Manages the optional on-demand Full Stockfish NNUE network downloaded into
 * app-internal storage. The lightweight Stockfish Lite engine is bundled directly
 * in the APK so analysis works offline out of the box.
 */
class EngineManager(private val context: Context) {

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val activeCall = AtomicReference<Call?>(null)

    fun cancelActiveDownload() {
        val call = activeCall.getAndSet(null) ?: return
        client.dispatcher.executorService.execute {
            runCatching { call.cancel() }
        }
    }

    private fun enginesDir(): File = File(context.filesDir, "engines")

    fun fullEngineFile(): File = File(enginesDir(), FULL_NNUE_FILENAME)

    private fun fullEngineTempFile(): File = File(enginesDir(), "$FULL_NNUE_FILENAME.part")

    fun isFullEngineDownloaded(): Boolean {
        val f = fullEngineFile()
        return f.exists() && f.length() > MIN_VALID_FULL_BYTES
    }

    fun fullEngineSizeBytes(): Long = fullEngineFile().takeIf { it.exists() }?.length() ?: 0L

    fun deleteFullEngine() {
        runCatching { fullEngineTempFile().delete() }
        runCatching { fullEngineFile().delete() }
        cleanupLegacyNetworks()
    }

    fun cleanupLegacyNetworks() {
        runCatching {
            enginesDir().listFiles()?.forEach { f ->
                if (f.name.startsWith("nn-") && f.name != FULL_NNUE_FILENAME && f.name != "$FULL_NNUE_FILENAME.part") {
                    f.delete()
                }
            }
        }
    }

    /**
     * Downloads and SHA-256-verifies the Full Stockfish NNUE network, falling back
     * across official Stockfish mirrors. Cancelling the caller coroutine immediately
     * aborts the active HTTP socket and cleans up the partial file.
     */
    suspend fun downloadFullEngine(
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val dir = enginesDir()
        if (!dir.exists() && !dir.mkdirs()) {
            return@withContext Result.failure(IOException("Unable to create engines directory"))
        }

        val target = fullEngineFile()
        val temp = fullEngineTempFile()
        var lastError: Throwable? = null

        for (url in FULL_NNUE_MIRRORS) {
            coroutineContext.ensureActive()
            runCatching { temp.delete() }
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "fisherman-android")
                .build()
            val call = client.newCall(request)
            activeCall.set(call)
            val completionHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
                if (cause != null) cancelActiveDownload()
            }

            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code} from $url")
                    }
                    val body = response.body ?: throw IOException("Empty response body from $url")
                    val reportedTotal = body.contentLength()
                    val expectedTotal = if (reportedTotal > 0L) reportedTotal else FULL_NNUE_APPROX_BYTES
                    val digest = MessageDigest.getInstance("SHA-256")
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    var lastReported = 0L

                    if (!coroutineContext.isActive) {
                        throw CancellationException("Download cancelled")
                    }
                    onProgress(0L, expectedTotal)

                    body.byteStream().use { input ->
                        FileOutputStream(temp).use { output ->
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                if (read == 0) continue
                                output.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                downloaded += read
                                if (downloaded - lastReported >= PROGRESS_STEP_BYTES) {
                                    lastReported = downloaded
                                    if (!coroutineContext.isActive) {
                                        throw CancellationException("Download cancelled")
                                    }
                                    onProgress(downloaded, maxOf(expectedTotal, downloaded))
                                }
                            }
                            output.flush()
                        }
                    }

                    if (!coroutineContext.isActive) {
                        throw CancellationException("Download cancelled")
                    }
                    onProgress(downloaded, downloaded)

                    val shaHex = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!shaHex.startsWith(FULL_NNUE_SHA256_PREFIX, ignoreCase = true)) {
                        temp.delete()
                        throw IOException("Checksum mismatch (got ${shaHex.take(12)}, expected $FULL_NNUE_SHA256_PREFIX)")
                    }

                    if (target.exists()) target.delete()
                    if (!temp.renameTo(target)) {
                        temp.copyTo(target, overwrite = true)
                        temp.delete()
                    }
                    cleanupLegacyNetworks()
                    return@withContext Result.success(target)
                }
            } catch (e: CancellationException) {
                runCatching { temp.delete() }
                throw e
            } catch (t: Throwable) {
                runCatching { temp.delete() }
                if (coroutineContext[Job]?.isActive == false) {
                    throw CancellationException("Download cancelled", t)
                }
                lastError = t
            } finally {
                activeCall.compareAndSet(call, null)
                completionHandle?.dispose()
            }
        }

        Result.failure(lastError ?: IOException("Failed to download $FULL_NNUE_FILENAME"))
    }

    companion object {
        const val FULL_NNUE_FILENAME = "nn-1a298aa575a0.nnue"
        const val FULL_NNUE_SHA256_PREFIX = "1a298aa575a0"
        const val FULL_NNUE_APPROX_MB = 94
        private const val FULL_NNUE_APPROX_BYTES = 98_511_183L
        private const val MIN_VALID_FULL_BYTES = 50_000_000L
        private const val PROGRESS_STEP_BYTES = 256L * 1024L

        private val FULL_NNUE_MIRRORS = listOf(
            "https://github.com/official-stockfish/networks/raw/master/$FULL_NNUE_FILENAME",
            "https://tests.stockfishchess.org/api/nn/$FULL_NNUE_FILENAME"
        )
    }
}
