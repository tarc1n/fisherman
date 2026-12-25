package com.tarc1n.fisherman

import com.tarc1n.fisherman.ai.CommentaryPromptBuilder
import com.tarc1n.fisherman.data.AccuracyFlavor
import com.tarc1n.fisherman.data.AnalyzedGame
import com.tarc1n.fisherman.data.AnalyzedMove
import com.tarc1n.fisherman.data.AppLanguage
import com.tarc1n.fisherman.data.AppThemeMode
import com.tarc1n.fisherman.data.BoardAnimationMode
import com.tarc1n.fisherman.data.BoardThemeId
import com.tarc1n.fisherman.data.CoachingTone
import com.tarc1n.fisherman.data.EngineEval
import com.tarc1n.fisherman.data.EvaluationMode
import com.tarc1n.fisherman.data.MoveClassification
import com.tarc1n.fisherman.data.PlaybackSpeed
import com.tarc1n.fisherman.engine.GameAnalyzer
import com.tarc1n.fisherman.engine.StockfishEngine
import com.tarc1n.fisherman.ui.i18n.EnglishStrings
import com.tarc1n.fisherman.ui.i18n.TurkishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalizationTest {

    @Test
    fun bothLocalesProvideDistinctLabelsForAllEnumsAndDepths() {
        for (cls in MoveClassification.entries) {
            assertTrue(EnglishStrings.classificationName(cls).isNotBlank())
            assertTrue(TurkishStrings.classificationName(cls).isNotBlank())
            assertNotEquals(EnglishStrings.classificationName(cls), TurkishStrings.classificationName(cls))
        }
        for (tone in CoachingTone.entries) {
            assertTrue(EnglishStrings.toneName(tone).isNotBlank())
            assertTrue(TurkishStrings.toneName(tone).isNotBlank())
            assertTrue(TurkishStrings.toneDescription(tone).isNotBlank())
        }
        for (theme in BoardThemeId.entries) {
            assertTrue(EnglishStrings.boardThemeName(theme).isNotBlank())
            assertTrue(TurkishStrings.boardThemeName(theme).isNotBlank())
        }
        for (d in 10..20) {
            assertTrue(EnglishStrings.depthTierLabel(d).isNotBlank())
            assertTrue(TurkishStrings.depthTierLabel(d).isNotBlank())
        }
        assertEquals("1 / 4", TurkishStrings.stepCounter(1, 4))
        assertEquals("1 of 4", EnglishStrings.stepCounter(1, 4))
    }

    @Test
    fun promptRequestsTurkishWhilePreservingStructuredTags() {
        val game = AnalyzedGame(
            id = "test",
            title = "A vs B",
            whitePlayer = "A",
            blackPlayer = "B",
            event = "Test",
            date = "",
            result = "*",
            opening = "",
            initialFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
            rawPgn = "1. e4 *",
            stockfishDepth = 14,
            whiteAccuracy = 90.0,
            blackAccuracy = 90.0,
            moves = emptyList()
        )
        val trPrompt = CommentaryPromptBuilder.build(game, CoachingTone.COACH, AppLanguage.TURKISH)
        assertTrue(trPrompt.contains("Turkish (Türkçe)"))
        assertTrue(trPrompt.contains("[SUMMARY]"))
        assertTrue(trPrompt.contains("[/SUMMARY]"))
        assertTrue(trPrompt.contains("[MOVE <ply>]"))
        assertTrue(trPrompt.contains("[/MOVE]"))
        assertTrue(trPrompt.contains("Do NOT start a move's commentary by repeating the move number or notation"))
    }

    @Test
    fun copyAvoidsJargonAndUsesFullMoveCounts() {
        assertEquals("17 moves", EnglishStrings.movesCount(33))
        assertEquals("17 hamle", TurkishStrings.movesCount(33))
        assertEquals("18 moves loaded", EnglishStrings.parsedMoves(36))
        assertEquals("18 hamle yüklendi", TurkishStrings.parsedMoves(36))
        assertEquals("27 models available", EnglishStrings.modelsAvailable(27))
        assertEquals("27 model mevcut", TurkishStrings.modelsAvailable(27))
        assertTrue(!EnglishStrings.googleAiKeySubtitle.contains("Keystore", ignoreCase = true))
        assertTrue(!TurkishStrings.googleAiKeySubtitle.contains("Keystore", ignoreCase = true))
        assertTrue(!EnglishStrings.speedNodesPerSec("1.2M").contains("nodes", ignoreCase = true))
        assertTrue(!TurkishStrings.speedNodesPerSec("1.2M").contains("düğüm", ignoreCase = true))
    }

    @Test
    fun formatsEngineNameAndAnalysisBadges() {
        assertEquals("Stockfish 17.1 (NNUE)", StockfishEngine.formatEngineName("Stockfish 17.1"))
        assertEquals("Stockfish dev (2026-12-01)", StockfishEngine.formatEngineName("Stockfish dev-20261201-abcdef"))
        assertEquals("Stockfish (NNUE)", StockfishEngine.formatEngineName("   "))
        assertEquals("Thorough (d18)", EnglishStrings.evalDepthValue(18))
        assertEquals("Kapsamlı (d18)", TurkishStrings.evalDepthValue(18))
        assertEquals("On-device", EnglishStrings.onDeviceBadge)
        assertEquals("Cihaz içi", TurkishStrings.onDeviceBadge)
        assertEquals("Cloud", EnglishStrings.cloudBadge)
        assertEquals("Bulut", TurkishStrings.cloudBadge)
        assertEquals("Retrying (2/4)…", EnglishStrings.statusRetrying(2, 4))
        assertEquals("Tekrar deneniyor (2/4)…", TurkishStrings.statusRetrying(2, 4))
    }

    @Test
    fun reportStringsAndAcplHelperWork() {
        assertEquals("AI Commentary", EnglishStrings.aiSummarySection)
        assertEquals("AI Yorumu", TurkishStrings.aiSummarySection)
        assertEquals(
            "AI commentary hasn't been generated. Tap the button below to get an AI overview and move-by-move notes.",
            EnglishStrings.noSummaryYet
        )
        assertEquals("34 (33 plies)", EnglishStrings.positionsEvaluatedValue(33))
        assertEquals("34 (33 yarı hamle)", TurkishStrings.positionsEvaluatedValue(33))
        assertEquals("White 12 • Black 45 cp", EnglishStrings.acplPairValue(12, 45))
        assertEquals("Beyaz 12 • Siyah 45 cp", TurkishStrings.acplPairValue(12, 45))
        assertEquals("33 / 33 plies", EnglishStrings.coverageValue(33, 33))
        assertEquals("33 / 33 yarı hamle", TurkishStrings.coverageValue(33, 33))

        val moves = listOf(
            AnalyzedMove(
                ply = 1, moveNumber = 1, isWhiteMove = true, san = "e4", uci = "e2e4",
                from = 12, to = 28, fenBefore = "", fenAfter = "",
                evalBefore = EngineEval(cp = 30), evalAfter = EngineEval(cp = 10),
                winPercentBefore = 52.0, winPercentAfter = 51.0, winLoss = 1.0, accuracy = 98.0,
                classification = MoveClassification.EXCELLENT, bestMoveSan = "e4", bestMoveUci = "e2e4",
                bestLineSan = emptyList(), refutationLineSan = emptyList(),
                isCapture = false, isCheck = false, isCheckmate = false
            ),
            AnalyzedMove(
                ply = 2, moveNumber = 1, isWhiteMove = false, san = "h5", uci = "h7h5",
                from = 55, to = 39, fenBefore = "", fenAfter = "",
                evalBefore = EngineEval(cp = 10), evalAfter = EngineEval(cp = 110),
                winPercentBefore = 49.0, winPercentAfter = 40.0, winLoss = 9.0, accuracy = 70.0,
                classification = MoveClassification.INACCURACY, bestMoveSan = "e5", bestMoveUci = "e7e5",
                bestLineSan = emptyList(), refutationLineSan = emptyList(),
                isCapture = false, isCheck = false, isCheckmate = false
            )
        )
        val game = AnalyzedGame(
            id = "acpl", title = "A vs B", whitePlayer = "A", blackPlayer = "B",
            event = "", date = "", result = "*", opening = "", initialFen = "", rawPgn = "",
            stockfishDepth = 18, whiteAccuracy = 98.0, blackAccuracy = 70.0, moves = moves
        )
        assertEquals(20, game.averageCentipawnLoss(true))
        assertEquals(100, game.averageCentipawnLoss(false))
    }

    @Test
    fun dynamicAndStaticDepthHelpersWork() {
        assertEquals("Maximum", EnglishStrings.depthTierLabel(21))
        assertEquals("Maximum", EnglishStrings.depthTierLabel(22))
        assertEquals("Maksimum", TurkishStrings.depthTierLabel(22))
        assertEquals("Static", EnglishStrings.evaluationModeName(EvaluationMode.STATIC))
        assertEquals("Dynamic", EnglishStrings.evaluationModeName(EvaluationMode.DYNAMIC))
        assertEquals("Statik", TurkishStrings.evaluationModeName(EvaluationMode.STATIC))
        assertEquals("Dinamik", TurkishStrings.evaluationModeName(EvaluationMode.DYNAMIC))
        assertEquals("Thorough (d18 → d23)", EnglishStrings.dynamicDepthReadout(18, 23))
        assertEquals("Thorough (d18+)", EnglishStrings.dynamicDepthReadout(18, 18))
        assertEquals("d18+ (avg 20.5 • max d24)", EnglishStrings.dynamicDepthSummary(18, 20.5, 24))
        assertEquals("d18+ (ort. 20.5 • maks d24)", TurkishStrings.dynamicDepthSummary(18, 20.5, 24))

        val moves = listOf(
            AnalyzedMove(
                ply = 1, moveNumber = 1, isWhiteMove = true, san = "e4", uci = "e2e4",
                from = 12, to = 28, fenBefore = "", fenAfter = "",
                evalBefore = EngineEval(cp = 20, depth = 18), evalAfter = EngineEval(cp = 20, depth = 18),
                winPercentBefore = 50.0, winPercentAfter = 50.0, winLoss = 0.0, accuracy = 100.0,
                classification = MoveClassification.BEST, bestMoveSan = "e4", bestMoveUci = "e2e4",
                bestLineSan = emptyList(), refutationLineSan = emptyList(),
                isCapture = false, isCheck = false, isCheckmate = false
            ),
            AnalyzedMove(
                ply = 2, moveNumber = 1, isWhiteMove = false, san = "e5", uci = "e7e5",
                from = 52, to = 36, fenBefore = "", fenAfter = "",
                evalBefore = EngineEval(cp = 20, depth = 18), evalAfter = EngineEval(cp = 20, depth = 24),
                winPercentBefore = 50.0, winPercentAfter = 50.0, winLoss = 0.0, accuracy = 100.0,
                classification = MoveClassification.BEST, bestMoveSan = "e5", bestMoveUci = "e7e5",
                bestLineSan = emptyList(), refutationLineSan = emptyList(),
                isCapture = false, isCheck = false, isCheckmate = false
            )
        )
        val game = AnalyzedGame(
            id = "dyn", title = "A vs B", whitePlayer = "A", blackPlayer = "B",
            event = "", date = "", result = "*", opening = "", initialFen = "", rawPgn = "",
            stockfishDepth = 18, whiteAccuracy = 100.0, blackAccuracy = 100.0, moves = moves,
            evaluationMode = EvaluationMode.DYNAMIC
        )
        val range = game.achievedDepthRange()
        assertEquals(18, range?.first)
        assertEquals(21.0, range?.second ?: 0.0, 0.01)
        assertEquals(24, range?.third)
    }

    @Test
    fun recommendedAndCustomPresetStringsWork() {
        assertEquals("Recommended", EnglishStrings.presetRecommended)
        assertEquals("Önerilen", TurkishStrings.presetRecommended)
        assertEquals("Custom", EnglishStrings.presetCustom)
        assertEquals("Özel", TurkishStrings.presetCustom)
        assertEquals("d18+ • Dynamic", EnglishStrings.engineSummaryBadge(18, EvaluationMode.DYNAMIC))
        assertEquals("d18 • Static", EnglishStrings.engineSummaryBadge(18, EvaluationMode.STATIC))
        assertEquals("d18+ • Dinamik", TurkishStrings.engineSummaryBadge(18, EvaluationMode.DYNAMIC))
        assertEquals("Depth 18+ • Dynamic", EnglishStrings.recommendedSetupLabel(18))
        assertEquals("Derinlik 18+ • Dinamik", TurkishStrings.recommendedSetupLabel(18))
    }

    @Test
    fun missingApiKeyDialogStringsWorkInBothLocales() {
        assertTrue(EnglishStrings.apiKeyNeededTitle.isNotBlank())
        assertTrue(EnglishStrings.apiKeyNeededMessage.isNotBlank())
        assertEquals("Add API Key", EnglishStrings.addApiKeyBtn)
        assertEquals("Engine Analysis Only", EnglishStrings.engineAnalysisOnlyBtn)
        assertTrue(TurkishStrings.apiKeyNeededTitle.isNotBlank())
        assertTrue(TurkishStrings.apiKeyNeededMessage.isNotBlank())
        assertEquals("API Anahtarı Ekle", TurkishStrings.addApiKeyBtn)
        assertEquals("Yalnızca Motor Analizi", TurkishStrings.engineAnalysisOnlyBtn)
    }

    @Test
    fun accuracyFlavorAndNnueStringsWorkInBothLocales() {
        assertEquals("NNUE Network", EnglishStrings.nnueNetworkLabel)
        assertEquals("NNUE Ağı", TurkishStrings.nnueNetworkLabel)
        assertEquals("Chess.com-like", EnglishStrings.accuracyFlavorName(AccuracyFlavor.CHESS_COM))
        assertEquals("Chess.com benzeri", TurkishStrings.accuracyFlavorName(AccuracyFlavor.CHESS_COM))
        for (flavor in AccuracyFlavor.entries) {
            assertTrue(EnglishStrings.accuracyFlavorName(flavor).isNotBlank())
            assertTrue(TurkishStrings.accuracyFlavorName(flavor).isNotBlank())
            assertTrue(EnglishStrings.accuracyFlavorDescription(flavor).isNotBlank())
            assertTrue(TurkishStrings.accuracyFlavorDescription(flavor).isNotBlank())
        }
    }

    @Test
    fun mittensVoiceIsHiddenFromOnboardingAndIncludedInPrompt() {
        assertTrue(!CoachingTone.MITTENS.showInOnboarding)
        assertEquals(3, CoachingTone.entries.count { it.showInOnboarding })
        assertEquals("Mittens", EnglishStrings.toneName(CoachingTone.MITTENS))
        assertEquals("Mittens", TurkishStrings.toneName(CoachingTone.MITTENS))
        assertEquals("😺", EnglishStrings.toneDescription(CoachingTone.MITTENS))
        assertEquals("😺", TurkishStrings.toneDescription(CoachingTone.MITTENS))
        val game = AnalyzedGame(
            id = "mittens",
            title = "A vs B",
            whitePlayer = "A",
            blackPlayer = "B",
            event = "Test",
            date = "",
            result = "*",
            opening = "",
            initialFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
            rawPgn = "1. e4 *",
            stockfishDepth = 14,
            whiteAccuracy = 90.0,
            blackAccuracy = 90.0,
            moves = emptyList()
        )
        val prompt = CommentaryPromptBuilder.build(game, CoachingTone.MITTENS, AppLanguage.ENGLISH)
        assertTrue(!prompt.contains("Chess.com"))
        assertTrue(!prompt.contains("Meow"))
        assertTrue(prompt.contains("without naming them directly"))
        assertTrue(prompt.contains("2–6 word punches"))
        assertTrue(prompt.contains("BAD: '4... Bg4 pins the knight.'"))
        assertTrue(prompt.contains("GOOD: 'Pins the knight to the queen behind it.'"))
        assertTrue(prompt.contains("Do NOT write a normal chess recap"))
        assertTrue(!prompt.contains("one concrete lesson"))
        assertTrue(prompt.contains("Nietzsche"))
        assertTrue(prompt.contains("Oppenheimer"))
        val coachPrompt = CommentaryPromptBuilder.build(game, CoachingTone.COACH, AppLanguage.ENGLISH)
        assertTrue(coachPrompt.contains("one concrete lesson"))
    }

    @Test
    fun playbackSettingsStringsWorkInBothLocales() {
        assertEquals("Previous", EnglishStrings.previousShort)
        assertEquals("Önceki", TurkishStrings.previousShort)
        assertEquals("Next", EnglishStrings.nextShort)
        assertEquals("Sonraki", TurkishStrings.nextShort)
        assertTrue(EnglishStrings.playbackSettingsTitle.isNotBlank())
        assertTrue(TurkishStrings.playbackSettingsTitle.isNotBlank())
        assertNotEquals(EnglishStrings.playbackSettingsTitle, TurkishStrings.playbackSettingsTitle)
        assertTrue(EnglishStrings.dynamicPlaybackLabel.isNotBlank())
        assertTrue(TurkishStrings.dynamicPlaybackLabel.isNotBlank())
        assertTrue(EnglishStrings.dynamicPlaybackSubtitle.isNotBlank())
        assertTrue(TurkishStrings.dynamicPlaybackSubtitle.isNotBlank())
        assertTrue(EnglishStrings.playbackSpeedLabel.isNotBlank())
        assertTrue(TurkishStrings.playbackSpeedLabel.isNotBlank())
        assertTrue(EnglishStrings.playbackSpeedSubtitle.isNotBlank())
        assertTrue(TurkishStrings.playbackSpeedSubtitle.isNotBlank())
        assertTrue(EnglishStrings.holdStepHint.isNotBlank())
        assertTrue(TurkishStrings.holdStepHint.isNotBlank())
        assertEquals("0.75×", EnglishStrings.playbackSpeedMultiplierLabel(PlaybackSpeed.SLOWER))
        assertEquals("1×", EnglishStrings.playbackSpeedMultiplierLabel(PlaybackSpeed.DEFAULT))
        assertEquals("1.5×", EnglishStrings.playbackSpeedMultiplierLabel(PlaybackSpeed.FASTER))
        for (speed in PlaybackSpeed.entries) {
            assertTrue(EnglishStrings.playbackSpeedName(speed).isNotBlank())
            assertTrue(TurkishStrings.playbackSpeedName(speed).isNotBlank())
            assertNotEquals(EnglishStrings.playbackSpeedName(speed), TurkishStrings.playbackSpeedName(speed))
        }
    }

    @Test
    fun generalAndBoardAnimationStringsWorkInBothLocales() {
        assertEquals("General", EnglishStrings.generalSection)
        assertEquals("Genel", TurkishStrings.generalSection)
        assertEquals("Board Animations", EnglishStrings.boardAnimationsSection)
        assertEquals("Tahta Animasyonları", TurkishStrings.boardAnimationsSection)
        for (mode in BoardAnimationMode.entries) {
            assertTrue(EnglishStrings.boardAnimationModeName(mode).isNotBlank())
            assertTrue(TurkishStrings.boardAnimationModeName(mode).isNotBlank())
            assertNotEquals(EnglishStrings.boardAnimationModeName(mode), TurkishStrings.boardAnimationModeName(mode))
            assertTrue(EnglishStrings.boardAnimationModeDescription(mode).isNotBlank())
            assertTrue(TurkishStrings.boardAnimationModeDescription(mode).isNotBlank())
        }
    }

    @Test
    fun appThemeAndReorganizedSettingsStringsWorkInBothLocales() {
        assertEquals("App Theme", EnglishStrings.appThemeSection)
        assertEquals("Uygulama Teması", TurkishStrings.appThemeSection)
        assertEquals("Commentary Persona", EnglishStrings.coachingVoiceSection)
        assertEquals("Yorumcu Kişiliği", TurkishStrings.coachingVoiceSection)
        assertEquals("Google AI", EnglishStrings.googleAiSection)
        assertEquals("Google AI", TurkishStrings.googleAiSection)
        assertTrue(EnglishStrings.usageTodayLabel.isNotBlank())
        assertTrue(TurkishStrings.usageTodayLabel.isNotBlank())
        assertNotEquals(EnglishStrings.usageTodayLabel, TurkishStrings.usageTodayLabel)
        for (mode in AppThemeMode.entries) {
            assertTrue(EnglishStrings.appThemeModeName(mode).isNotBlank())
            assertTrue(TurkishStrings.appThemeModeName(mode).isNotBlank())
            assertNotEquals(EnglishStrings.appThemeModeName(mode), TurkishStrings.appThemeModeName(mode))
        }
    }

    @Test
    fun openingAndEventHelpersFilterPlaceholdersAndParseEcoUrl() {
        assertEquals(
            "Sicilian Defense",
            GameAnalyzer.extractOpeningFromHeaders(mapOf("Opening" to "Sicilian Defense"))
        )
        assertEquals(
            "Queens Gambit Declined",
            GameAnalyzer.extractOpeningFromHeaders(
                mapOf("ECOUrl" to "https://www.chess.com/openings/Queens-Gambit-Declined-3.Nc3-Nf6")
            )
        )
        assertEquals(
            "ECO B20",
            GameAnalyzer.extractOpeningFromHeaders(mapOf("ECO" to "B20"))
        )
        assertEquals("", GameAnalyzer.extractOpeningFromHeaders(emptyMap()))
        assertEquals("", GameAnalyzer.extractOpeningFromHeaders(mapOf("Opening" to "Chess Game")))

        assertEquals("", GameAnalyzer.extractEventFromHeaders(emptyMap(), "Alice", "Bob"))
        assertEquals("", GameAnalyzer.extractEventFromHeaders(mapOf("Event" to "Imported Game"), "Alice", "Bob"))
        assertEquals("", GameAnalyzer.extractEventFromHeaders(mapOf("Event" to "Live Chess"), "Alice", "Bob"))
        assertEquals("", GameAnalyzer.extractEventFromHeaders(mapOf("Event" to "Alice vs. Bob"), "Alice", "Bob"))
        assertEquals(
            "Vs. Computer",
            GameAnalyzer.extractEventFromHeaders(mapOf("Event" to "Vs. Computer"), "Mittens", "Y29u")
        )

        val legacyGame = AnalyzedGame(
            id = "legacy",
            title = "A vs B",
            whitePlayer = "A",
            blackPlayer = "B",
            event = "Imported Game",
            date = "",
            result = "1-0",
            opening = "Chess Game",
            initialFen = "",
            rawPgn = "[ECOUrl \"https://www.chess.com/openings/French-Defense-2.d4-d5\"]\n\n1. e4 e6 *",
            stockfishDepth = 14,
            whiteAccuracy = 90.0,
            blackAccuracy = 85.0,
            moves = emptyList()
        )
        assertEquals("French Defense", legacyGame.displayOpening())
        assertEquals("", legacyGame.copy(rawPgn = "1. e4 e5 *").displayOpening())
    }

    @Test
    fun updateAndEngineVariantStringsWorkInBothLocales() {
        assertEquals("Notify on new app updates", EnglishStrings.notifyAppUpdatesLabel)
        assertTrue(TurkishStrings.notifyAppUpdatesLabel.isNotBlank())
        assertEquals("Download on GitHub", EnglishStrings.downloadOnGithub)
        assertEquals("Not Now", EnglishStrings.notNow)
        assertEquals("Don't Show Again", EnglishStrings.dontShowAgain)
        assertTrue(TurkishStrings.downloadOnGithub.isNotBlank())
        assertTrue(TurkishStrings.notNow.isNotBlank())
        assertTrue(TurkishStrings.dontShowAgain.isNotBlank())
        assertTrue(EnglishStrings.onboardingEngineTitle.isNotBlank())
        assertTrue(TurkishStrings.onboardingEngineTitle.isNotBlank())
        assertTrue(EnglishStrings.engineDepthSubtitle.contains("device", ignoreCase = true))
        assertTrue(!EnglishStrings.engineDepthSubtitle.contains("phone", ignoreCase = true))
        assertTrue(!EnglishStrings.depthSlowWarning.contains("phone", ignoreCase = true))
        assertTrue(TurkishStrings.engineDepthSubtitle.contains("cihaz", ignoreCase = true))
        assertTrue(!TurkishStrings.engineDepthSubtitle.contains("telefon", ignoreCase = true))
        assertTrue(!TurkishStrings.depthSlowWarning.contains("telefon", ignoreCase = true))
        assertTrue(EnglishStrings.downloadFullEngineBtn.contains("94 MB"))
        assertTrue(TurkishStrings.downloadFullEngineBtn.contains("94 MB"))
        assertEquals("Stockfish 18 Lite", EnglishStrings.engineLiteTitle)
        assertEquals("Stockfish 19", EnglishStrings.engineFullTitle)
        assertEquals("Commentary Persona", EnglishStrings.chooseCoachTitle)
        assertEquals("Open Google AI Studio", EnglishStrings.openGoogleAiStudio)
        assertTrue(EnglishStrings.downloadingEngineProgress(24, 94).contains("24 / 94 MB"))
        assertTrue(TurkishStrings.downloadingEngineProgress(24, 94).contains("24 / 94 MB"))
    }
}
