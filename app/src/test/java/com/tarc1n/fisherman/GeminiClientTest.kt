package com.tarc1n.fisherman

import com.tarc1n.fisherman.ai.CommentaryPromptBuilder
import com.tarc1n.fisherman.ai.GeminiClient
import com.tarc1n.fisherman.chess.PieceColor
import com.tarc1n.fisherman.data.AppLanguage
import com.tarc1n.fisherman.data.CoachingTone
import com.tarc1n.fisherman.data.EngineEval
import com.tarc1n.fisherman.engine.MultiPvLine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiClientTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun defaultModelIsGemini35FlashLite() {
        assertEquals("gemini-3.5-flash-lite", GeminiClient.DEFAULT_MODEL)
    }

    @Test
    fun detectsGemini4AndThinkingLevelSupport() {
        listOf(
            "gemini-4-hydrogen",
            "models/gemini-4-pro",
            "gemini-helium",
            "gemini-hydrogen",
            "gemini-neon",
            "gemini-carbon",
            "gemini-argon"
        ).forEach { id ->
            assertTrue("Expected Gemini 4: $id", GeminiClient.isGemini4Model(id))
            assertTrue("Expected thinkingLevel support: $id", GeminiClient.supportsThinkingLevel(id))
        }

        listOf("gemini-3.5-flash-lite", "gemini-3.0-flash").forEach { id ->
            assertFalse("Expected not Gemini 4: $id", GeminiClient.isGemini4Model(id))
            assertTrue("Expected thinkingLevel support: $id", GeminiClient.supportsThinkingLevel(id))
        }

        listOf("gemini-2.5-flash", "gemma-4-31b-it", "gemma-3-27b-it").forEach { id ->
            assertFalse("Expected not Gemini 4: $id", GeminiClient.isGemini4Model(id))
            assertFalse("Expected no thinkingLevel support: $id", GeminiClient.supportsThinkingLevel(id))
        }
    }

    @Test
    fun buildsCommentaryPayloadPerModelFamily() {
        val g4 = json.parseToJsonElement(
            GeminiClient.buildCommentaryPayload("gemini-4-hydrogen", "hi")
        ).jsonObject["generationConfig"]!!.jsonObject
        assertFalse(g4.containsKey("temperature"))
        assertEquals(65536, g4["maxOutputTokens"]!!.jsonPrimitive.int)
        assertEquals("LOW", g4["thinkingConfig"]!!.jsonObject["thinkingLevel"]!!.jsonPrimitive.content)

        val helium = json.parseToJsonElement(
            GeminiClient.buildCommentaryPayload("gemini-helium", "hi")
        ).jsonObject["generationConfig"]!!.jsonObject
        assertFalse(helium.containsKey("temperature"))
        assertEquals(65536, helium["maxOutputTokens"]!!.jsonPrimitive.int)
        assertEquals("LOW", helium["thinkingConfig"]!!.jsonObject["thinkingLevel"]!!.jsonPrimitive.content)

        val g3 = json.parseToJsonElement(
            GeminiClient.buildCommentaryPayload("gemini-3.5-flash-lite", "hi")
        ).jsonObject["generationConfig"]!!.jsonObject
        assertEquals(0.45, g3["temperature"]!!.jsonPrimitive.double, 1e-6)
        assertEquals(8192, g3["maxOutputTokens"]!!.jsonPrimitive.int)
        assertEquals("LOW", g3["thinkingConfig"]!!.jsonObject["thinkingLevel"]!!.jsonPrimitive.content)

        val g25 = json.parseToJsonElement(
            GeminiClient.buildCommentaryPayload("gemini-2.5-flash", "hi")
        ).jsonObject["generationConfig"]!!.jsonObject
        assertEquals(0.45, g25["temperature"]!!.jsonPrimitive.double, 1e-6)
        assertEquals(8192, g25["maxOutputTokens"]!!.jsonPrimitive.int)
        assertNull(g25["thinkingConfig"])

        val gemma4 = json.parseToJsonElement(
            GeminiClient.buildCommentaryPayload("gemma-4-31b-it", "hi")
        ).jsonObject["generationConfig"]!!.jsonObject
        assertEquals(0.45, gemma4["temperature"]!!.jsonPrimitive.double, 1e-6)
        assertEquals(8192, gemma4["maxOutputTokens"]!!.jsonPrimitive.int)
        assertNull(gemma4["thinkingConfig"])
    }

    @Test
    fun buildsTestKeyPayloadPerModelFamily() {
        val helium = json.parseToJsonElement(
            GeminiClient.buildTestKeyPayload("gemini-helium")
        ).jsonObject["generationConfig"]!!.jsonObject
        assertFalse(helium.containsKey("temperature"))
        assertEquals(1024, helium["maxOutputTokens"]!!.jsonPrimitive.int)
        assertEquals("MINIMAL", helium["thinkingConfig"]!!.jsonObject["thinkingLevel"]!!.jsonPrimitive.content)

        val hydrogen = json.parseToJsonElement(
            GeminiClient.buildTestKeyPayload("gemini-4-hydrogen")
        ).jsonObject["generationConfig"]!!.jsonObject
        assertFalse(hydrogen.containsKey("temperature"))
        assertEquals(1024, hydrogen["maxOutputTokens"]!!.jsonPrimitive.int)
        assertEquals("LOW", hydrogen["thinkingConfig"]!!.jsonObject["thinkingLevel"]!!.jsonPrimitive.content)

        val g3 = json.parseToJsonElement(
            GeminiClient.buildTestKeyPayload("gemini-3.5-flash-lite")
        ).jsonObject["generationConfig"]!!.jsonObject
        assertEquals(0.0, g3["temperature"]!!.jsonPrimitive.double, 1e-6)
        assertEquals(16, g3["maxOutputTokens"]!!.jsonPrimitive.int)
        assertEquals("LOW", g3["thinkingConfig"]!!.jsonObject["thinkingLevel"]!!.jsonPrimitive.content)

        val gemma4 = json.parseToJsonElement(
            GeminiClient.buildTestKeyPayload("gemma-4-31b-it")
        ).jsonObject["generationConfig"]!!.jsonObject
        assertEquals(0.0, gemma4["temperature"]!!.jsonPrimitive.double, 1e-6)
        assertEquals(16, gemma4["maxOutputTokens"]!!.jsonPrimitive.int)
        assertNull(gemma4["thinkingConfig"])
    }

    @Test
    fun extractVisibleTextSkipsThoughtParts() {
        val body = """
            {
              "candidates": [{
                "content": {
                  "parts": [
                    {"thought": true, "text": "Internal reasoning"},
                    {"text": "Ready"}
                  ]
                }
              }]
            }
        """.trimIndent()
        assertEquals("Ready", GeminiClient.extractVisibleTextFromGenerateContent(body, json))
    }

    @Test
    fun emptyResponseMessageIncludesDiagnostics() {
        assertEquals(
            "No commentary returned (SAFETY).",
            GeminiClient.buildEmptyResponseMessage("SAFETY", "MAX_TOKENS", 120L)
        )
        assertEquals(
            "AI returned an empty response (finishReason: MAX_TOKENS, thought tokens: 8192).",
            GeminiClient.buildEmptyResponseMessage(null, "MAX_TOKENS", 8192L)
        )
        assertEquals(
            "AI returned an empty response (finishReason: STOP).",
            GeminiClient.buildEmptyResponseMessage(null, "STOP", 0L)
        )
        assertEquals(
            "AI returned an empty response (thought tokens: 512).",
            GeminiClient.buildEmptyResponseMessage(null, null, 512L)
        )
        assertEquals(
            "AI returned an empty response.",
            GeminiClient.buildEmptyResponseMessage(null, null, 0L)
        )
    }

    @Test
    fun positionExplanationPromptClarifiesWinningSideAndOwnershipWhenBlackIsToMove() {
        val fen = "4k3/5N2/8/8/8/2P2B1Q/8/2R1K1N1 b - - 0 2"
        val lines = listOf(
            MultiPvLine(
                rank = 1,
                eval = EngineEval(cp = 1210, depth = 18),
                movesUci = listOf("d8f7", "h3g3", "a8c8"),
                movesSan = listOf("Nxf7", "Qg3", "Rc8")
            )
        )
        val prompt = CommentaryPromptBuilder.buildPositionExplanation(
            fen = fen,
            sideToMove = PieceColor.BLACK,
            lines = lines,
            recentMovesSan = listOf("Nxd6+", "Ke7", "Nxf7"),
            tone = CoachingTone.COACH,
            language = AppLanguage.ENGLISH
        )
        assertTrue(prompt.contains("White is completely winning (+12.1 for White)"))
        assertTrue(prompt.contains("It is Black to move, but WHITE is winning"))
        assertTrue(prompt.contains("1... Nxf7 2. Qg3 Rc8"))
        assertTrue(prompt.contains("(White winning, d18)"))
        assertTrue(prompt.contains("White pieces:"))
        assertTrue(prompt.contains("Qh3"))
        assertTrue(prompt.contains("Rc1"))
        assertTrue(prompt.contains("Material: White is up +"))
    }

    @Test
    fun positionExplanationPromptHandlesWhiteToMoveFacingMateAndEqualPositions() {
        val matePrompt = CommentaryPromptBuilder.buildPositionExplanation(
            fen = "4k3/8/8/8/8/8/8/4K2q w - - 0 1",
            sideToMove = PieceColor.WHITE,
            lines = listOf(
                MultiPvLine(
                    rank = 1,
                    eval = EngineEval(mate = -4, depth = 20),
                    movesUci = listOf("e1f1", "h1h1"),
                    movesSan = listOf("Kf1", "Qh1+")
                )
            ),
            recentMovesSan = emptyList(),
            tone = CoachingTone.COACH,
            language = AppLanguage.ENGLISH
        )
        assertTrue(matePrompt.contains("Black has forced checkmate in 4"))
        assertTrue(matePrompt.contains("It is White to move, but BLACK is winning"))
        assertTrue(matePrompt.contains("1. Kf1 Qh1+"))

        val equalPrompt = CommentaryPromptBuilder.buildPositionExplanation(
            fen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
            sideToMove = PieceColor.WHITE,
            lines = listOf(
                MultiPvLine(
                    rank = 1,
                    eval = EngineEval(cp = 10, depth = 16),
                    movesUci = listOf("e2e4", "e7e5"),
                    movesSan = listOf("e4", "e5")
                )
            ),
            recentMovesSan = emptyList(),
            tone = CoachingTone.COACH,
            language = AppLanguage.ENGLISH
        )
        assertTrue(equalPrompt.contains("roughly equal"))
        assertFalse(equalPrompt.contains("Important: It is"))
    }
}
