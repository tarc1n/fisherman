package com.tarc1n.fisherman

import com.tarc1n.fisherman.ai.GeminiModelFilter
import com.tarc1n.fisherman.ai.RawGeminiModel
import com.tarc1n.fisherman.data.GeminiModelInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiModelFilterTest {

    @Test
    fun filtersNonTextModelsIncludesGemma4AndSortsLatestFirst() {
        val raw = listOf(
            RawGeminiModel("models/text-embedding-004", "Embedding 004", supportedGenerationMethods = listOf("embedContent")),
            RawGeminiModel("models/gemini-2.0-flash", "Gemini 2.0 Flash", supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/gemini-2.5-pro", "Gemini 2.5 Pro", supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/gemini-2.5-flash", "Gemini 2.5 Flash", supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/gemini-2.5-flash-image", "Gemini Image", supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/gemini-3.0-flash", "Gemini 3.0 Flash", supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite", supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/gemini-argon", "Gemini Argon", supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/gemini-carbon", "Gemini Carbon", supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/gemini-neon", "Gemini Neon", supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/gemini-4-hydrogen", "Gemini 4 Hydrogen", supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/gemini-helium", "Gemini Helium", supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/gemini-2.5-flash-001", "Gemini 2.5 Flash 001", supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/gemini-2.5-pro-preview-tts", "Gemini TTS", supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/gemini-2.5-audio", "Gemini Audio", supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/gemini-2.5-custom", "Gemini Video Tool", description = "Video generation model", supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/gemini-2.5-tiny-out", "Gemini Tiny", outputTokenLimit = 64, supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/imagen-3.0-generate-002", "Imagen 3", supportedGenerationMethods = listOf("predict")),
            RawGeminiModel("models/gemma-3-27b-it", "Gemma 3 27B IT", supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/gemma-4-26b-a4b-it", "Gemma 4 26B A4B IT", supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/gemma-4-31b-it", "Gemma 4 31B IT", supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/gemma-4-31b-pt", "Gemma 4 31B PT", supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/paligemma-2-10b", "PaliGemma 2", supportedGenerationMethods = listOf("generateContent")),
            RawGeminiModel("models/shieldgemma-2", "ShieldGemma 2", supportedGenerationMethods = listOf("generateContent"))
        )

        val filtered = GeminiModelFilter.filterAndSort(raw)
        val ids = filtered.map { it.id }

        assertEquals(
            listOf(
                "gemini-helium",
                "gemini-4-hydrogen",
                "gemini-neon",
                "gemini-carbon",
                "gemini-argon",
                "gemini-3.5-flash-lite",
                "gemini-3.0-flash",
                "gemini-2.5-flash",
                "gemini-2.5-flash-001",
                "gemini-2.5-pro",
                "gemini-2.0-flash",
                "gemma-4-31b-it",
                "gemma-4-26b-a4b-it",
                "gemma-3-27b-it"
            ),
            ids
        )

        assertFalse(ids.any {
            it.contains("image") || it.contains("tts") || it.contains("embedding") ||
                it.contains("audio") || it.contains("custom") || it.contains("tiny-out") ||
                it.endsWith("-pt") || it.contains("paligemma") || it.contains("shieldgemma")
        })
        assertEquals("gemini-3.5-flash-lite", GeminiModelFilter.pickDefaultModel(filtered))

        val without35Lite = filtered.filterNot { it.id == "gemini-3.5-flash-lite" }
        assertEquals("gemini-3.0-flash", GeminiModelFilter.pickDefaultModel(without35Lite))
    }

    @Test
    fun filterCachedRemovesStaleNonTextModels() {
        val cached = listOf(
            GeminiModelInfo("gemini-2.5-flash", "Gemini 2.5 Flash"),
            GeminiModelInfo("gemini-2.5-flash-speech", "Speech Model"),
            GeminiModelInfo("gemini-2.5-custom", "Custom", "Image generation helper"),
            GeminiModelInfo("gemma-4-31b-it", "Gemma 4 31B IT")
        )
        val cleaned = GeminiModelFilter.filterCached(cached).map { it.id }
        assertTrue(cleaned == listOf("gemini-2.5-flash", "gemma-4-31b-it"))
    }
}
