package com.tarc1n.fisherman.data

import com.tarc1n.fisherman.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val tagName: String,
    val versionName: String,
    val body: String,
    val releaseUrl: String
)

@Serializable
private data class GitHubReleaseResponse(
    @SerialName("tag_name") val tagName: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false
)

object AppVersionComparator {

    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        val withoutPrefix = if (trimmed.startsWith("v", ignoreCase = true)) {
            trimmed.substring(1)
        } else {
            trimmed
        }
        return withoutPrefix
            .substringBefore('-')
            .substringBefore('+')
            .trim()
    }

    private fun parseComponents(raw: String): List<Int>? {
        val normalized = normalize(raw)
        if (normalized.isEmpty()) return null
        val parts = normalized.split('.')
        val parsed = ArrayList<Int>(parts.size)
        for (part in parts) {
            if (part.isEmpty()) return null
            val num = part.toIntOrNull() ?: return null
            if (num < 0) return null
            parsed.add(num)
        }
        return parsed
    }

    fun isNewer(remoteTag: String, currentVersion: String): Boolean {
        val remote = parseComponents(remoteTag) ?: return false
        val current = parseComponents(currentVersion) ?: return false
        val maxLen = maxOf(remote.size, current.size)
        for (i in 0 until maxLen) {
            val r = remote.getOrElse(i) { 0 }
            val c = current.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }
}

class AppUpdateChecker {

    private val json by lazy { Json { ignoreUnknownKeys = true } }
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    suspend fun checkLatestRelease(
        currentVersion: String = BuildConfig.VERSION_NAME
    ): AppUpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "fisherman-android")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val rawBody = response.body?.string().orEmpty()
                if (rawBody.isBlank()) return@withContext null
                val release = json.decodeFromString<GitHubReleaseResponse>(rawBody)
                if (release.draft || release.prerelease) return@withContext null
                val tag = release.tagName.trim()
                if (tag.isEmpty() || !AppVersionComparator.isNewer(tag, currentVersion)) {
                    return@withContext null
                }
                val url = release.htmlUrl.ifBlank { DEFAULT_RELEASES_URL }
                AppUpdateInfo(
                    tagName = tag,
                    versionName = AppVersionComparator.normalize(tag),
                    body = release.body.trim(),
                    releaseUrl = url
                )
            }
        }.getOrNull()
    }

    companion object {
        private const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/tarc1n/fisherman/releases/latest"
        private const val DEFAULT_RELEASES_URL =
            "https://github.com/tarc1n/fisherman/releases/latest"
    }
}
