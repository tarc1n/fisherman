package com.tarc1n.fisherman.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.tarc1n.fisherman.ai.GeminiClient
import com.tarc1n.fisherman.engine.StockfishEngine
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts the user's BYOK Google AI API key using Android Keystore (AES-256-GCM)
 * and persists non-secret app preferences alongside it.
 */
class SecureKeyStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json by lazy { Json { ignoreUnknownKeys = true } }

    @Volatile
    private var cachedApiKey: String? = null

    fun hasApiKey(): Boolean =
        !prefs.getString(KEY_API_CIPHERTEXT, null).isNullOrEmpty() &&
            !prefs.getString(KEY_API_IV, null).isNullOrEmpty()

    fun saveApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            clearApiKey()
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))

        cachedApiKey = trimmed
        prefs.edit()
            .putString(KEY_API_CIPHERTEXT, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .putString(KEY_API_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
            .apply()
    }

    fun getApiKey(): String {
        cachedApiKey?.let { return it }
        val ctEncoded = prefs.getString(KEY_API_CIPHERTEXT, null) ?: return "".also { cachedApiKey = it }
        val ivEncoded = prefs.getString(KEY_API_IV, null) ?: return "".also { cachedApiKey = it }
        val decrypted = runCatching {
            val ct = Base64.decode(ctEncoded, Base64.NO_WRAP)
            val iv = Base64.decode(ivEncoded, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrDefault("")
        cachedApiKey = decrypted
        return decrypted
    }

    fun clearApiKey() {
        cachedApiKey = ""
        prefs.edit()
            .remove(KEY_API_CIPHERTEXT)
            .remove(KEY_API_IV)
            .apply()
    }

    /**
     * Reads only primitive SharedPreferences values with zero Android Keystore IPC
     * and zero JSON deserialization for fast cold-start initialization.
     */
    fun loadFastSettings(): UserSettings {
        val model = prefs.getString(KEY_MODEL, GeminiClient.DEFAULT_MODEL) ?: GeminiClient.DEFAULT_MODEL
        val depth = prefs.getInt(KEY_DEPTH, 14).coerceIn(10, 22)
        val evalModeName = prefs.getString(KEY_EVAL_MODE, EvaluationMode.DYNAMIC.name)
        val evaluationMode = runCatching {
            EvaluationMode.valueOf(evalModeName ?: EvaluationMode.DYNAMIC.name)
        }.getOrDefault(EvaluationMode.DYNAMIC)
        val flavorName = prefs.getString(KEY_ACCURACY_FLAVOR, AccuracyFlavor.LICHESS.name)
        val accuracyFlavor = runCatching {
            AccuracyFlavor.valueOf(flavorName ?: AccuracyFlavor.LICHESS.name)
        }.getOrDefault(AccuracyFlavor.LICHESS)
        val engineVariantName = prefs.getString(KEY_ENGINE_VARIANT, EngineVariant.LITE.name)
        val engineVariant = runCatching {
            EngineVariant.valueOf(engineVariantName ?: EngineVariant.LITE.name)
        }.getOrDefault(EngineVariant.LITE)
        val defaultEngineName = if (engineVariant == EngineVariant.FULL) {
            StockfishEngine.FULL_ENGINE_NAME
        } else {
            StockfishEngine.LITE_ENGINE_NAME
        }
        val defaultNnueName = if (engineVariant == EngineVariant.FULL) {
            StockfishEngine.FULL_NNUE_NAME
        } else {
            StockfishEngine.LITE_NNUE_NAME
        }
        val engineVersionName = prefs.getString(KEY_ENGINE_NAME, defaultEngineName)
            ?.takeIf { it.isNotBlank() } ?: defaultEngineName
        val engineNnueName = prefs.getString(KEY_ENGINE_NNUE, defaultNnueName)
            ?.takeIf { it.isNotBlank() } ?: defaultNnueName
        val useCustomEngine = prefs.getBoolean(KEY_USE_CUSTOM_ENGINE, false)
        val themeName = prefs.getString(KEY_BOARD_THEME, BoardThemeId.EMERALD.name)
        val toneName = prefs.getString(KEY_TONE, CoachingTone.COACH.name)
        val defaultLang = if (Locale.getDefault().language.equals("tr", ignoreCase = true)) {
            AppLanguage.TURKISH
        } else {
            AppLanguage.ENGLISH
        }
        val langName = prefs.getString(KEY_LANGUAGE, null)
        val language = if (langName != null) {
            runCatching { AppLanguage.valueOf(langName) }.getOrDefault(defaultLang)
        } else {
            defaultLang
        }
        val theme = runCatching { BoardThemeId.valueOf(themeName ?: "") }.getOrDefault(BoardThemeId.EMERALD)
        val tone = runCatching { CoachingTone.valueOf(toneName ?: "") }.getOrDefault(CoachingTone.COACH)
        val onboardingDone = prefs.getBoolean(KEY_ONBOARDING_DONE, false)
        val recDepth = if (prefs.contains(KEY_RECOMMENDED_DEPTH)) {
            prefs.getInt(KEY_RECOMMENDED_DEPTH, 14)
        } else null
        val nps = if (prefs.contains(KEY_BENCHMARK_NPS)) {
            prefs.getLong(KEY_BENCHMARK_NPS, 0L).takeIf { it > 0L }
        } else null
        val dynamicPlayback = prefs.getBoolean(KEY_DYNAMIC_PLAYBACK, true)
        val playbackSpeedName = prefs.getString(KEY_PLAYBACK_SPEED, PlaybackSpeed.DEFAULT.name)
        val playbackSpeed = runCatching {
            PlaybackSpeed.valueOf(playbackSpeedName ?: PlaybackSpeed.DEFAULT.name)
        }.getOrDefault(PlaybackSpeed.DEFAULT)
        val boardAnimName = prefs.getString(KEY_BOARD_ANIMATION_MODE, BoardAnimationMode.FULL.name)
        val boardAnimationMode = runCatching {
            BoardAnimationMode.valueOf(boardAnimName ?: BoardAnimationMode.FULL.name)
        }.getOrDefault(BoardAnimationMode.FULL)
        val appThemeName = prefs.getString(KEY_APP_THEME, AppThemeMode.SYSTEM.name)
        val appTheme = runCatching {
            AppThemeMode.valueOf(appThemeName ?: AppThemeMode.SYSTEM.name)
        }.getOrDefault(AppThemeMode.SYSTEM)
        val notifyAppUpdates = prefs.getBoolean(KEY_NOTIFY_APP_UPDATES, true)
        return UserSettings(
            geminiModel = model,
            stockfishDepth = depth,
            evaluationMode = evaluationMode,
            accuracyFlavor = accuracyFlavor,
            engineVariant = engineVariant,
            engineVersionName = engineVersionName,
            engineNnueName = engineNnueName,
            useCustomEngine = useCustomEngine,
            boardTheme = theme,
            coachingTone = tone,
            language = language,
            hasApiKey = hasApiKey(),
            onboardingCompleted = onboardingDone,
            recommendedDepth = recDepth,
            benchmarkNps = nps,
            cachedModels = emptyList(),
            dynamicPlayback = dynamicPlayback,
            playbackSpeed = playbackSpeed,
            boardAnimationMode = boardAnimationMode,
            appTheme = appTheme,
            notifyAppUpdates = notifyAppUpdates
        )
    }

    fun loadCachedModels(): List<GeminiModelInfo> {
        val cachedModelsJson = prefs.getString(KEY_CACHED_MODELS, null)
        return if (!cachedModelsJson.isNullOrBlank()) {
            runCatching { json.decodeFromString<List<GeminiModelInfo>>(cachedModelsJson) }
                .getOrDefault(emptyList())
        } else emptyList()
    }

    fun loadSettings(): UserSettings = loadFastSettings().copy(cachedModels = loadCachedModels())

    fun saveSettings(settings: UserSettings) {
        prefs.edit()
            .putString(KEY_MODEL, settings.geminiModel.trim().ifEmpty { GeminiClient.DEFAULT_MODEL })
            .putInt(KEY_DEPTH, settings.stockfishDepth.coerceIn(10, 22))
            .putString(KEY_EVAL_MODE, settings.evaluationMode.name)
            .putString(KEY_ACCURACY_FLAVOR, settings.accuracyFlavor.name)
            .putString(KEY_ENGINE_VARIANT, settings.engineVariant.name)
            .putString(KEY_ENGINE_NAME, settings.engineVersionName)
            .putString(KEY_ENGINE_NNUE, settings.engineNnueName)
            .putBoolean(KEY_USE_CUSTOM_ENGINE, settings.useCustomEngine)
            .putString(KEY_BOARD_THEME, settings.boardTheme.name)
            .putString(KEY_TONE, settings.coachingTone.name)
            .putString(KEY_LANGUAGE, settings.language.name)
            .putBoolean(KEY_DYNAMIC_PLAYBACK, settings.dynamicPlayback)
            .putString(KEY_PLAYBACK_SPEED, settings.playbackSpeed.name)
            .putString(KEY_BOARD_ANIMATION_MODE, settings.boardAnimationMode.name)
            .putString(KEY_APP_THEME, settings.appTheme.name)
            .putBoolean(KEY_NOTIFY_APP_UPDATES, settings.notifyAppUpdates)
            .apply()
    }

    fun setOnboardingCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING_DONE, completed).apply()
    }

    fun saveBenchmark(recommendedDepth: Int, nps: Long) {
        prefs.edit()
            .putInt(KEY_RECOMMENDED_DEPTH, recommendedDepth.coerceIn(8, 22))
            .putLong(KEY_BENCHMARK_NPS, nps)
            .apply()
    }

    fun saveEngineInfo(engineName: String, nnueNetwork: String) {
        prefs.edit()
            .putString(KEY_ENGINE_NAME, engineName)
            .putString(KEY_ENGINE_NNUE, nnueNetwork)
            .apply()
    }

    fun saveCachedModels(models: List<GeminiModelInfo>) {
        prefs.edit()
            .putString(KEY_CACHED_MODELS, json.encodeToString(models))
            .apply()
    }

    fun getLastDismissedUpdateTag(): String? =
        prefs.getString(KEY_LAST_DISMISSED_UPDATE_TAG, null)?.takeIf { it.isNotBlank() }

    fun markUpdateTagDismissed(tagName: String) {
        prefs.edit().putString(KEY_LAST_DISMISSED_UPDATE_TAG, tagName.trim()).apply()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "fisherman_api_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFS_NAME = "fisherman_secure_prefs"
        private const val KEY_API_CIPHERTEXT = "api_key_ct"
        private const val KEY_API_IV = "api_key_iv"
        private const val KEY_MODEL = "gemini_model"
        private const val KEY_DEPTH = "stockfish_depth"
        private const val KEY_EVAL_MODE = "evaluation_mode"
        private const val KEY_ACCURACY_FLAVOR = "accuracy_flavor"
        private const val KEY_ENGINE_VARIANT = "engine_variant"
        private const val KEY_ENGINE_NAME = "engine_version_name"
        private const val KEY_ENGINE_NNUE = "engine_nnue_name"
        private const val KEY_USE_CUSTOM_ENGINE = "use_custom_engine"
        private const val KEY_BOARD_THEME = "board_theme"
        private const val KEY_TONE = "coaching_tone"
        private const val KEY_LANGUAGE = "app_language"
        private const val KEY_ONBOARDING_DONE = "onboarding_completed"
        private const val KEY_RECOMMENDED_DEPTH = "recommended_depth"
        private const val KEY_BENCHMARK_NPS = "benchmark_nps"
        private const val KEY_CACHED_MODELS = "cached_gemini_models"
        private const val KEY_DYNAMIC_PLAYBACK = "dynamic_playback"
        private const val KEY_PLAYBACK_SPEED = "playback_speed"
        private const val KEY_BOARD_ANIMATION_MODE = "board_animation_mode"
        private const val KEY_APP_THEME = "app_theme"
        private const val KEY_NOTIFY_APP_UPDATES = "notify_app_updates"
        private const val KEY_LAST_DISMISSED_UPDATE_TAG = "last_dismissed_update_tag"
    }
}
