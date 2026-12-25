package com.tarc1n.fisherman.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tarc1n.fisherman.R
import com.tarc1n.fisherman.chess.PieceTracker
import com.tarc1n.fisherman.chess.PlySnapshot
import com.tarc1n.fisherman.chess.Square
import com.tarc1n.fisherman.data.AccuracyFlavor
import com.tarc1n.fisherman.data.AnalysisProgress
import com.tarc1n.fisherman.data.AnalysisStage
import com.tarc1n.fisherman.data.AnalyzedGame
import com.tarc1n.fisherman.data.AnalyzedMove
import com.tarc1n.fisherman.data.AppLanguage
import com.tarc1n.fisherman.data.BoardAnimationMode
import com.tarc1n.fisherman.data.BoardThemeId
import com.tarc1n.fisherman.data.EngineEval
import com.tarc1n.fisherman.data.EvaluationMode
import com.tarc1n.fisherman.data.ModelUsageStats
import com.tarc1n.fisherman.data.MoveClassification
import com.tarc1n.fisherman.data.PlaybackSpeed
import com.tarc1n.fisherman.data.UserSettings
import com.tarc1n.fisherman.engine.PlaybackTiming
import com.tarc1n.fisherman.ui.components.AppIcons
import com.tarc1n.fisherman.ui.components.CaptureFlightItem
import com.tarc1n.fisherman.ui.components.CaptureFlightPhase
import com.tarc1n.fisherman.ui.components.EvalGraph
import com.tarc1n.fisherman.ui.components.ExpressiveGradeBadge
import com.tarc1n.fisherman.ui.components.FusedBoardPanel
import com.tarc1n.fisherman.ui.components.InlineAnalysisPanel
import com.tarc1n.fisherman.ui.components.MoveCommentaryCard
import com.tarc1n.fisherman.ui.components.SmoothBottomSheet
import com.tarc1n.fisherman.ui.components.chessMove
import com.tarc1n.fisherman.ui.components.confirm
import com.tarc1n.fisherman.ui.components.lightTick
import com.tarc1n.fisherman.ui.components.tap
import com.tarc1n.fisherman.ui.components.tick
import com.tarc1n.fisherman.ui.components.toggle
import com.tarc1n.fisherman.ui.components.visual
import com.tarc1n.fisherman.ui.i18n.AppStrings
import com.tarc1n.fisherman.ui.i18n.LocalAppStrings
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GameReviewScreen(
    game: AnalyzedGame,
    boardTheme: BoardThemeId,
    progress: AnalysisProgress,
    settings: UserSettings,
    todayUsage: List<ModelUsageStats>,
    modelsLoading: Boolean,
    onBack: () -> Unit,
    onGenerateAi: () -> Unit,
    onRefreshModels: () -> Unit,
    onSwitchModelAndRetry: (gameId: String, newModelId: String) -> Unit,
    onDismissAiError: (gameId: String) -> Unit,
    onInterruptForModelSwitch: () -> Unit,
    onCancelAnalysis: () -> Unit,
    onDynamicPlaybackChange: (Boolean) -> Unit,
    onPlaybackSpeedChange: (PlaybackSpeed) -> Unit
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    var currentPly by remember(game.id) { mutableIntStateOf(0) }
    var flipped by remember { mutableStateOf(false) }
    var autoPlaying by remember { mutableStateOf(false) }
    var showSummarySheet by remember { mutableStateOf(false) }
    var showPlaybackSettings by remember { mutableStateOf(false) }
    val playbackProgress = remember { Animatable(1f) }
    val stripState = rememberLazyListState()

    val isAnalyzingThisGame = progress.savedGameId == game.id &&
        progress.stage != AnalysisStage.IDLE &&
        progress.stage != AnalysisStage.DONE
    val isEngineRunning = isAnalyzingThisGame && (
        progress.stage == AnalysisStage.PARSING_PGN ||
            progress.stage == AnalysisStage.RUNNING_STOCKFISH
        )

    var wasAnalyzing by remember(game.id) { mutableStateOf(isAnalyzingThisGame) }
    var isRewinding by remember(game.id) { mutableStateOf(false) }
    var isScrubbingGraph by remember(game.id) { mutableStateOf(false) }
    var activeFlights by remember(game.id) { mutableStateOf<List<CaptureFlightItem>>(emptyList()) }
    var nextFlightId by remember(game.id) { mutableLongStateOf(0L) }
    val boardAnimationMode = settings.boardAnimationMode

    LaunchedEffect(boardAnimationMode) {
        if (boardAnimationMode == BoardAnimationMode.DISABLED) {
            activeFlights = emptyList()
        }
    }

    // Incrementally advance the piece & capture snapshot timeline in O(1) per new move.
    val snapshotTimeline = remember(game.id, game.initialFen) {
        ArrayList<PlySnapshot>().apply {
            add(PieceTracker.initialSnapshot(game.initialFen))
        }
    }
    while (snapshotTimeline.size <= game.moves.size) {
        val nextMove = game.moves[snapshotTimeline.size - 1]
        snapshotTimeline.add(PieceTracker.advanceSnapshot(snapshotTimeline.last(), nextMove))
    }

    fun spawnCapturesInRange(fromPly: Int, toPly: Int) {
        if (boardAnimationMode == BoardAnimationMode.DISABLED) return
        val start = fromPly.coerceAtLeast(0)
        val end = toPly.coerceAtMost(snapshotTimeline.lastIndex)
        val span = end - start
        if (span <= 0 || span > 4) return
        val collected = ArrayList<com.tarc1n.fisherman.chess.CapturedPieceEvent>()
        for (p in (start + 1)..end) {
            snapshotTimeline[p].capture?.let { collected.add(it) }
        }
        if (collected.isEmpty()) return
        val limited = if (collected.size > 20) collected.takeLast(20) else collected
        val waitForImpact = (boardAnimationMode == BoardAnimationMode.FULL && span == 1 && !isRewinding)
        val newItems = limited.mapIndexed { idx, ev ->
            val col = if (flipped) 7 - Square.file(ev.square) else Square.file(ev.square)
            val direction = when {
                col == 0 -> 1f
                col == 7 -> -1f
                Random.nextBoolean() -> 1f
                else -> -1f
            }
            val stagger = if (boardAnimationMode == BoardAnimationMode.FULL && limited.size > 1) {
                idx * 35L
            } else {
                0L
            }
            CaptureFlightItem(
                id = ++nextFlightId,
                event = ev,
                direction = direction,
                impactDelayMs = if (waitForImpact) 195L else 0L,
                staggerDelayMs = stagger,
                phase = if (waitForImpact) {
                    CaptureFlightPhase.WAITING_FOR_IMPACT
                } else {
                    CaptureFlightPhase.KNOCK_OFF
                }
            )
        }
        activeFlights = (activeFlights + newItems).takeLast(32)
    }

    // Follow newly analyzed moves live on the board during Stage 1 (with capture flights!).
    LaunchedEffect(isEngineRunning, game.moves.size) {
        if (isEngineRunning && game.moves.isNotEmpty()) {
            spawnCapturesInRange(currentPly, game.moves.size)
            currentPly = game.moves.size
            haptic.chessMove(game.moves.last())
        }
    }

    // Trigger fast reverse-playback rewind to move 0 when analysis finishes (do not cancel flights).
    LaunchedEffect(isAnalyzingThisGame) {
        if (wasAnalyzing && !isAnalyzingThisGame && currentPly > 0) {
            if (boardAnimationMode == BoardAnimationMode.DISABLED) {
                currentPly = 0
                stripState.scrollToItem(0)
            } else {
                isRewinding = true
            }
        }
        wasAnalyzing = isAnalyzingThisGame
    }

    LaunchedEffect(isRewinding) {
        if (isRewinding) {
            val startPly = currentPly.coerceAtLeast(1)
            delay(180L)
            val stepMs = (1_400L / startPly).coerceIn(30L, 75L)
            while (isRewinding && currentPly > 0) {
                currentPly--
                if (currentPly == 0) {
                    haptic.tick()
                } else if (currentPly % 3 == 0) {
                    haptic.lightTick()
                }
                delay(stepMs)
            }
            isRewinding = false
            stripState.animateScrollToItem(0)
        }
    }

    val safePly = currentPly.coerceIn(0, game.moves.size)
    val currentMove: AnalyzedMove? = if (safePly in 1..game.moves.size) {
        game.moves[safePly - 1]
    } else null

    val currentFen = currentMove?.fenAfter ?: game.initialFen
    val currentSnapshot = snapshotTimeline[safePly.coerceIn(0, snapshotTimeline.lastIndex)]
    val currentEval: EngineEval = currentMove?.evalAfter
        ?: game.moves.firstOrNull()?.evalBefore
        ?: EngineEval()

    fun goToPly(target: Int) {
        isRewinding = false
        val prev = currentPly.coerceIn(0, game.moves.size)
        val clamped = target.coerceIn(0, game.moves.size)
        if (clamped != currentPly) {
            spawnCapturesInRange(prev, clamped)
            currentPly = clamped
            val m = if (clamped in 1..game.moves.size) game.moves[clamped - 1] else null
            haptic.chessMove(m)
        }
    }

    LaunchedEffect(
        autoPlaying,
        safePly,
        isAnalyzingThisGame,
        isRewinding,
        settings.dynamicPlayback,
        settings.playbackSpeed
    ) {
        if (!autoPlaying || isAnalyzingThisGame || isRewinding || game.moves.isEmpty()) {
            playbackProgress.snapTo(1f)
            return@LaunchedEffect
        }
        if (safePly == 0) {
            goToPly(1)
            return@LaunchedEffect
        }
        val dwellMs = PlaybackTiming.computeDwellMillis(
            move = currentMove,
            dynamicEnabled = settings.dynamicPlayback,
            speed = settings.playbackSpeed
        )
        playbackProgress.snapTo(0f)
        playbackProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = dwellMs.toInt().coerceAtLeast(1),
                easing = LinearEasing
            )
        )
        if (safePly >= game.moves.size) {
            autoPlaying = false
        } else {
            goToPly(safePly + 1)
        }
    }

    LaunchedEffect(safePly, isRewinding, isEngineRunning, game.moves.size) {
        if (!isRewinding && game.moves.isNotEmpty()) {
            val targetIdx = (safePly - 1).coerceAtLeast(0)
            if (isEngineRunning || safePly == 0) {
                stripState.scrollToItem(targetIdx)
            } else {
                stripState.animateScrollToItem(targetIdx)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = {
                        haptic.tap()
                        if (isAnalyzingThisGame) onCancelAnalysis() else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                    }
                },
                title = {
                    Column {
                        Text(
                            text = game.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = if (isEngineRunning) {
                            "${strings.depthReadout(game.stockfishDepth)} • ${game.moves.size} / ${progress.totalPlies}"
                        } else {
                            listOfNotNull(
                                game.displayOpening().takeIf { it.isNotBlank() },
                                game.result.takeIf { it.isNotBlank() && it != "*" }
                            ).joinToString(" • ")
                        }
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = {
                        val next = !flipped
                        haptic.toggle(next)
                        flipped = next
                    }) {
                        Icon(AppIcons.FlipCameraAndroid, contentDescription = strings.flipBoard)
                    }
                    if (!isEngineRunning) {
                        IconButton(onClick = {
                            haptic.tap()
                            showSummarySheet = true
                        }) {
                            Icon(AppIcons.Summarize, contentDescription = strings.gameSummary)
                        }
                    }
                }
            )
        }
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val isHorizontal = maxWidth > maxHeight && maxWidth >= 600.dp

            val handlePrev: () -> Unit = {
                autoPlaying = false
                if (safePly == 0) haptic.tap() else goToPly(safePly - 1)
            }
            val handleFirst: () -> Unit = {
                autoPlaying = false
                haptic.confirm()
                isRewinding = false
                currentPly = 0
            }
            val handleNext: () -> Unit = {
                autoPlaying = false
                if (safePly == game.moves.size) haptic.tap() else goToPly(safePly + 1)
            }
            val handleLast: () -> Unit = {
                autoPlaying = false
                haptic.confirm()
                isRewinding = false
                spawnCapturesInRange(safePly, game.moves.size)
                currentPly = game.moves.size
            }
            val handleTogglePlay: () -> Unit = {
                if (game.moves.isEmpty()) {
                    haptic.tap()
                } else {
                    val next = !autoPlaying
                    haptic.toggle(next)
                    if (next && (safePly == 0 || safePly >= game.moves.size)) {
                        isRewinding = false
                        spawnCapturesInRange(0, 1)
                        currentPly = 1
                    }
                    autoPlaying = next
                }
            }

            if (isHorizontal) {
                val outerHPad = if (maxWidth >= 840.dp) 24.dp else 16.dp
                val paneGap = if (maxWidth >= 840.dp) 24.dp else 16.dp
                val verticalPad = 8.dp
                val boardChromeHeight = 56.dp // 28dp captured tray + 4dp spacer + 24dp EvalBar
                val availHeight = (maxHeight - verticalPad * 2).coerceAtLeast(220.dp)
                val maxBoardFromHeight = (availHeight - boardChromeHeight).coerceAtLeast(180.dp)
                val maxBoardFromWidth = ((maxWidth - outerHPad * 2 - paneGap) * 0.56f).coerceAtLeast(220.dp)
                val boardWidth = minOf(maxBoardFromHeight, maxBoardFromWidth)
                val rightPaneWidth = maxWidth - outerHPad * 2 - paneGap - boardWidth
                val isLargeControls = rightPaneWidth >= 380.dp

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = outerHPad, vertical = verticalPad),
                    horizontalArrangement = Arrangement.spacedBy(paneGap),
                    verticalAlignment = Alignment.Top
                ) {
                    // Left pane: captured tray + fused EvalBar & ChessBoard (always fits viewport height)
                    Box(
                        modifier = Modifier
                            .width(boardWidth)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        FusedBoardPanel(
                            fen = currentFen,
                            eval = currentEval,
                            lastMove = currentMove,
                            snapshot = currentSnapshot,
                            currentPly = safePly,
                            flipped = flipped,
                            boardTheme = boardTheme,
                            showBestMoveArrow = !isRewinding,
                            fastAnimation = isRewinding,
                            animationMode = boardAnimationMode,
                            activeFlights = activeFlights,
                            onFlightPhaseChange = { id, phase ->
                                activeFlights = activeFlights.map {
                                    if (it.id == id) it.copy(phase = phase) else it
                                }
                            },
                            onFlightComplete = { id ->
                                activeFlights = activeFlights.filterNot { it.id == id }
                            },
                            modifier = Modifier.width(boardWidth)
                        )
                    }

                    // Right pane: Move strip -> scrollable commentary / analysis -> docked EvalGraph & playback controls
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (game.moves.isNotEmpty()) {
                            MovePillStrip(
                                moves = game.moves,
                                safePly = safePly,
                                autoPlaying = autoPlaying,
                                playbackProgress = playbackProgress,
                                stripState = stripState,
                                onSelectPly = { ply ->
                                    autoPlaying = false
                                    goToPly(ply)
                                }
                            )
                        }

                        val rightScrollState = rememberScrollState()
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            AnimatedContent(
                                targetState = isAnalyzingThisGame,
                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                label = "rightPanelSwap",
                                modifier = Modifier.fillMaxSize()
                            ) { analyzing ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rightScrollState)
                                ) {
                                    if (analyzing) {
                                        InlineAnalysisPanel(
                                            progress = progress,
                                            settings = settings,
                                            todayUsage = todayUsage,
                                            modelsLoading = modelsLoading,
                                            onRefreshModels = onRefreshModels,
                                            onSwitchModelAndRetry = onSwitchModelAndRetry,
                                            onOpenWithoutAi = onDismissAiError,
                                            onInterruptForModelSwitch = onInterruptForModelSwitch,
                                            onCancel = onCancelAnalysis,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    } else {
                                        MoveCommentaryCard(
                                            move = currentMove,
                                            gameSummary = game.aiSummary,
                                            hasAiCommentary = game.hasAiCommentary(),
                                            onGenerateAiClick = onGenerateAi
                                        )
                                    }
                                }
                            }
                        }

                        if (!isAnalyzingThisGame) {
                            if (game.moves.isNotEmpty()) {
                                val hoverElevation by animateDpAsState(
                                    targetValue = if (isScrubbingGraph) 6.dp else 0.dp,
                                    label = "horizGraphElevation"
                                )
                                val borderColor by animateColorAsState(
                                    targetValue = if (isScrubbingGraph) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                    } else {
                                        Color.Transparent
                                    },
                                    label = "horizGraphBorder"
                                )
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    shadowElevation = hoverElevation,
                                    tonalElevation = if (isScrubbingGraph) 4.dp else 0.dp,
                                    border = BorderStroke(1.dp, borderColor),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    EvalGraph(
                                        moves = game.moves,
                                        currentPly = safePly,
                                        onSelectPly = {
                                            autoPlaying = false
                                            goToPly(it)
                                        },
                                        onScrubbingChange = { scrubbing ->
                                            isScrubbingGraph = scrubbing
                                        },
                                        modifier = Modifier.height(60.dp)
                                    )
                                }
                            }

                            PlaybackControlBar(
                                isLarge = isLargeControls,
                                autoPlaying = autoPlaying,
                                onOpenSettings = {
                                    haptic.tap()
                                    showPlaybackSettings = true
                                },
                                onPrev = handlePrev,
                                onFirst = handleFirst,
                                onNext = handleNext,
                                onLast = handleLast,
                                onTogglePlay = handleTogglePlay,
                                playEnabled = game.moves.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            } else {
                // Vertical / portrait layout — keep original full-width margins
                val isLargeControls = maxWidth >= 600.dp
                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
                        val reviewScrollState = rememberScrollState()
                        val density = LocalDensity.current
                        var boxRootY by remember { mutableFloatStateOf(0f) }
                        var boxHeightPx by remember { mutableFloatStateOf(0f) }
                        var slotYInBox by remember { mutableFloatStateOf(0f) }
                        var slotMeasured by remember(game.id) { mutableStateOf(false) }

                        LaunchedEffect(isScrubbingGraph) {
                            if (isScrubbingGraph) {
                                reviewScrollState.animateScrollTo(0)
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clipToBounds()
                                .onGloballyPositioned { coords ->
                                    boxRootY = coords.positionInRoot().y
                                    boxHeightPx = coords.size.height.toFloat()
                                }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(reviewScrollState)
                                    .padding(horizontal = 14.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Captured-pieces tray + fused EvalBar & Chessboard with two-phase capture animation
                                FusedBoardPanel(
                                    fen = currentFen,
                                    eval = currentEval,
                                    lastMove = currentMove,
                                    snapshot = currentSnapshot,
                                    currentPly = safePly,
                                    flipped = flipped,
                                    boardTheme = boardTheme,
                                    showBestMoveArrow = !isRewinding,
                                    fastAnimation = isRewinding,
                                    animationMode = boardAnimationMode,
                                    activeFlights = activeFlights,
                                    onFlightPhaseChange = { id, phase ->
                                        activeFlights = activeFlights.map {
                                            if (it.id == id) it.copy(phase = phase) else it
                                        }
                                    },
                                    onFlightComplete = { id ->
                                        activeFlights = activeFlights.filterNot { it.id == id }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                // Auto-scrolling Move Pill Strip
                                if (game.moves.isNotEmpty()) {
                                    MovePillStrip(
                                        moves = game.moves,
                                        safePly = safePly,
                                        autoPlaying = autoPlaying,
                                        playbackProgress = playbackProgress,
                                        stripState = stripState,
                                        onSelectPly = { ply ->
                                            autoPlaying = false
                                            goToPly(ply)
                                        }
                                    )
                                }

                                // Combined bottom area: Inline analysis/AI progress OR finished commentary & eval graph
                                AnimatedContent(
                                    targetState = isAnalyzingThisGame,
                                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                                    label = "bottomPanelSwap"
                                ) { analyzing ->
                                    if (analyzing) {
                                        InlineAnalysisPanel(
                                            progress = progress,
                                            settings = settings,
                                            todayUsage = todayUsage,
                                            modelsLoading = modelsLoading,
                                            onRefreshModels = onRefreshModels,
                                            onSwitchModelAndRetry = onSwitchModelAndRetry,
                                            onOpenWithoutAi = onDismissAiError,
                                            onInterruptForModelSwitch = onInterruptForModelSwitch,
                                            onCancel = onCancelAnalysis,
                                            modifier = Modifier.navigationBarsPadding()
                                        )
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            MoveCommentaryCard(
                                                move = currentMove,
                                                gameSummary = game.aiSummary,
                                                hasAiCommentary = game.hasAiCommentary(),
                                                onGenerateAiClick = onGenerateAi
                                            )

                                            // Placeholder reserves the EvalGraph slot in scroll flow; the actual
                                            // EvalGraph renders as a hovering sibling in the parent Box so scrubbing
                                            // keeps it pinned in view while the board scrolls cleanly to top.
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(52.dp)
                                                    .onGloballyPositioned { coords ->
                                                        slotYInBox = coords.positionInRoot().y - boxRootY
                                                        slotMeasured = true
                                                    }
                                            )
                                        }
                                    }
                                }
                            }

                            if (!isAnalyzingThisGame && game.moves.isNotEmpty()) {
                                val graphHeightPx = with(density) { 52.dp.toPx() }
                                val hoverY = (boxHeightPx - graphHeightPx - with(density) { 8.dp.toPx() }).coerceAtLeast(0f)
                                val hoverBlend by animateFloatAsState(
                                    targetValue = if (isScrubbingGraph) 1f else 0f,
                                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                                    label = "graphHoverBlend"
                                )
                                val hoverElevation by animateDpAsState(
                                    targetValue = if (isScrubbingGraph) 10.dp else 0.dp,
                                    label = "graphHoverElevation"
                                )
                                val hoverScale by animateFloatAsState(
                                    targetValue = if (isScrubbingGraph) 1.02f else 1f,
                                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                                    label = "graphHoverScale"
                                )
                                val borderColor by animateColorAsState(
                                    targetValue = if (isScrubbingGraph) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                    } else {
                                        Color.Transparent
                                    },
                                    label = "graphHoverBorder"
                                )
                                val currentY = slotYInBox + (hoverY - slotYInBox) * hoverBlend

                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp)
                                        .graphicsLayer {
                                            alpha = if (slotMeasured) 1f else 0f
                                            translationY = currentY
                                            scaleX = hoverScale
                                            scaleY = hoverScale
                                        },
                                    shape = RoundedCornerShape(16.dp),
                                    shadowElevation = hoverElevation,
                                    tonalElevation = if (isScrubbingGraph) 4.dp else 0.dp,
                                    border = BorderStroke(1.dp, borderColor),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    EvalGraph(
                                        moves = game.moves,
                                        currentPly = safePly,
                                        onSelectPly = {
                                            autoPlaying = false
                                            goToPly(it)
                                        },
                                        onScrubbingChange = { scrubbing ->
                                            isScrubbingGraph = scrubbing
                                        },
                                        modifier = Modifier.height(52.dp)
                                    )
                                }
                            }
                        }

                        // Docked playback control bar shown when review controls are active
                        if (!isAnalyzingThisGame) {
                            PlaybackControlBar(
                                isLarge = isLargeControls,
                                autoPlaying = autoPlaying,
                                onOpenSettings = {
                                    haptic.tap()
                                    showPlaybackSettings = true
                                },
                                onPrev = handlePrev,
                                onFirst = handleFirst,
                                onNext = handleNext,
                                onLast = handleLast,
                                onTogglePlay = handleTogglePlay,
                                playEnabled = game.moves.isNotEmpty(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                }
            }
        }
    }

    if (showSummarySheet && !isEngineRunning) {
        GameSummarySheet(
            game = game,
            accuracyFlavor = settings.accuracyFlavor,
            onDismiss = { showSummarySheet = false },
            onJumpToPly = { ply ->
                showSummarySheet = false
                goToPly(ply)
            },
            onRegenerateAi = {
                showSummarySheet = false
                onGenerateAi()
            }
        )
    }

    if (showPlaybackSettings && !isAnalyzingThisGame) {
        PlaybackSettingsSheet(
            dynamicPlayback = settings.dynamicPlayback,
            playbackSpeed = settings.playbackSpeed,
            onDynamicPlaybackChange = onDynamicPlaybackChange,
            onPlaybackSpeedChange = onPlaybackSpeedChange,
            onDismiss = { showPlaybackSettings = false }
        )
    }
    }
}

@Composable
private fun MovePillStrip(
    moves: List<AnalyzedMove>,
    safePly: Int,
    autoPlaying: Boolean,
    playbackProgress: Animatable<Float, *>,
    stripState: LazyListState,
    onSelectPly: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        state = stripState,
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(horizontal = 2.dp)
    ) {
        itemsIndexed(moves, key = { _, m -> m.ply }) { idx, move ->
            val selected = safePly == move.ply
            val vis = move.classification.visual()
            if (selected) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectPly(idx + 1) }
                ) {
                    // Base layer (unfilled pill surface + dark/light text)
                    Row(
                        modifier = Modifier
                            .heightIn(min = 28.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = move.moveLabel(),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (move.classification.isCritical || move.classification == MoveClassification.GREAT) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = move.classification.badge,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = vis.color
                            )
                        }
                    }
                    // Inverted foreground layer clipped left-to-right in draw phase
                    Row(
                        modifier = Modifier
                            .matchParentSize()
                            .heightIn(min = 28.dp)
                            .drawWithContent {
                                val fraction = if (autoPlaying) playbackProgress.value.coerceIn(0f, 1f) else 1f
                                clipRect(right = size.width * fraction) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = move.moveLabel(),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        if (move.classification.isCritical || move.classification == MoveClassification.GREAT) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = move.classification.badge,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            } else {
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectPly(idx + 1) },
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 28.dp)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = move.moveLabel(),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (move.classification.isCritical || move.classification == MoveClassification.GREAT) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = move.classification.badge,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = vis.color
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaybackControlBar(
    isLarge: Boolean,
    autoPlaying: Boolean,
    onOpenSettings: () -> Unit,
    onPrev: () -> Unit,
    onFirst: () -> Unit,
    onNext: () -> Unit,
    onLast: () -> Unit,
    onTogglePlay: () -> Unit,
    playEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val controlHeight = if (isLarge) 56.dp else 52.dp
    val iconSize = if (isLarge) 22.dp else 20.dp
    val gap = if (isLarge) 8.dp else 6.dp
    val labelStyle = if (isLarge) {
        MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
    } else {
        MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedIconButton(
            onClick = onOpenSettings,
            modifier = Modifier.size(controlHeight),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = strings.playbackSettingsTitle,
                modifier = Modifier.size(iconSize)
            )
        }

        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .height(controlHeight)
                .clip(RoundedCornerShape(50))
                .combinedClickable(
                    onClick = onPrev,
                    onLongClick = onFirst
                )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = AppIcons.ChevronLeft,
                    contentDescription = strings.previousMove,
                    modifier = Modifier.size(iconSize)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = strings.previousShort,
                    style = labelStyle,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .height(controlHeight)
                .clip(RoundedCornerShape(50))
                .combinedClickable(
                    onClick = onNext,
                    onLongClick = onLast
                )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = AppIcons.ChevronRight,
                    contentDescription = strings.nextMove,
                    modifier = Modifier.size(iconSize)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = strings.nextShort,
                    style = labelStyle,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Button(
            onClick = onTogglePlay,
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .height(controlHeight)
                .widthIn(min = if (isLarge) 124.dp else 100.dp),
            contentPadding = PaddingValues(horizontal = if (isLarge) 20.dp else 16.dp),
            enabled = playEnabled
        ) {
            Icon(
                imageVector = if (autoPlaying) AppIcons.Pause else Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(iconSize)
            )
            Spacer(modifier = Modifier.width(if (isLarge) 6.dp else 4.dp))
            Text(
                text = if (autoPlaying) strings.pause else strings.play,
                style = labelStyle,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun PlaybackSettingsSheet(
    dynamicPlayback: Boolean,
    playbackSpeed: PlaybackSpeed,
    onDynamicPlaybackChange: (Boolean) -> Unit,
    onPlaybackSpeedChange: (PlaybackSpeed) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    val scrollState = rememberScrollState()

    SmoothBottomSheet(
        onDismiss = onDismiss,
        scrollState = scrollState
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = strings.playbackSettingsTitle,
                style = MaterialTheme.typography.headlineSmall
            )

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = strings.dynamicPlaybackLabel,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = strings.dynamicPlaybackSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = dynamicPlayback,
                        onCheckedChange = {
                            haptic.toggle(it)
                            onDynamicPlaybackChange(it)
                        }
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.playbackSpeedLabel,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = strings.playbackSpeedMultiplierLabel(playbackSpeed),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    val speeds = PlaybackSpeed.entries
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        speeds.forEachIndexed { index, speed ->
                            SegmentedButton(
                                selected = playbackSpeed == speed,
                                onClick = {
                                    if (playbackSpeed != speed) {
                                        haptic.toggle(true)
                                        onPlaybackSpeedChange(speed)
                                    }
                                },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = speeds.size
                                ),
                                icon = {},
                                label = {
                                    Text(
                                        text = strings.playbackSpeedName(speed),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }

                    Text(
                        text = strings.playbackSpeedSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = strings.holdStepHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun GameSummarySheet(
    game: AnalyzedGame,
    accuracyFlavor: AccuracyFlavor = AccuracyFlavor.LICHESS,
    onDismiss: () -> Unit,
    onJumpToPly: (Int) -> Unit,
    onRegenerateAi: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val appName = stringResource(R.string.app_name)
    val haptic = LocalHapticFeedback.current
    val scrollState = rememberScrollState()
    var showRawDump by remember { mutableStateOf(false) }
    var copiedFeedback by remember { mutableStateOf(false) }

    LaunchedEffect(copiedFeedback) {
        if (copiedFeedback) {
            delay(1800L)
            copiedFeedback = false
        }
    }

    SmoothBottomSheet(
        onDismiss = onDismiss,
        scrollState = scrollState
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = strings.gameSummary,
                style = MaterialTheme.typography.headlineMedium
            )

            // 1. Accuracy Card with explanation and move quality breakdown
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = strings.accuracySection,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = strings.accuracyExplanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val whiteBest = game.countByClassification(true, MoveClassification.BEST) +
                            game.countByClassification(true, MoveClassification.GREAT)
                        val blackBest = game.countByClassification(false, MoveClassification.BEST) +
                            game.countByClassification(false, MoveClassification.GREAT)

                        PlayerAccuracyColumn(
                            isWhite = true,
                            playerName = game.whitePlayer,
                            accuracy = game.accuracyFor(true, accuracyFlavor),
                            bestCount = whiteBest,
                            mistakeCount = game.countByClassification(true, MoveClassification.MISTAKE),
                            blunderCount = game.countByClassification(true, MoveClassification.BLUNDER),
                            modifier = Modifier.weight(1f)
                        )
                        PlayerAccuracyColumn(
                            isWhite = false,
                            playerName = game.blackPlayer,
                            accuracy = game.accuracyFor(false, accuracyFlavor),
                            bestCount = blackBest,
                            mistakeCount = game.countByClassification(false, MoveClassification.MISTAKE),
                            blunderCount = game.countByClassification(false, MoveClassification.BLUNDER),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 2. Key Turning Points (right below Accuracy)
            val keyMoments = game.moves.filter {
                it.classification == MoveClassification.BLUNDER || it.classification == MoveClassification.MISTAKE
            }
            if (keyMoments.isNotEmpty()) {
                Text(strings.keyTurningPoints, style = MaterialTheme.typography.titleSmall)
                keyMoments.take(8).forEach { m ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                haptic.tap()
                                onJumpToPly(m.ply)
                            },
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ExpressiveGradeBadge(classification = m.classification, size = 26.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${m.moveLabel()} • ${strings.bestPrefix}: ${m.bestMoveSan}",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = "${m.evalBefore.formatDisplay()} → ${m.evalAfter.formatDisplay()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 3. AI Commentary Section (with Generate button directly below)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = AppIcons.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.aiSummarySection,
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                Text(
                    text = game.aiSummary.ifBlank { strings.noSummaryYet },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (game.aiSummary.isNotBlank()) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Button(
                    onClick = {
                        haptic.confirm()
                        onRegenerateAi()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(AppIcons.AutoAwesome, null, Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (game.hasAiCommentary()) strings.refreshCommentary else strings.generateAiCommentary)
                }
                if (game.hasAiCommentary() || game.aiRawDump.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                haptic.confirm()
                                val textToCopy = formatFullAiCommentary(game, strings)
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(
                                    ClipData.newPlainText(
                                        "$appName AI Commentary",
                                        textToCopy
                                    )
                                )
                                copiedFeedback = true
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (copiedFeedback) Icons.Rounded.Check else AppIcons.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (copiedFeedback) strings.copiedLabel else strings.copyFullText,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (game.aiRawDump.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    val next = !showRawDump
                                    haptic.toggle(next)
                                    showRawDump = next
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (showRawDump) strings.hideText else strings.fullText,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (showRawDump && game.aiRawDump.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${strings.aiCommentaryTextTitle} (${game.aiModel})",
                                style = MaterialTheme.typography.labelMedium
                            )
                            IconButton(
                                onClick = {
                                    haptic.confirm()
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("$appName AI Commentary", game.aiRawDump))
                                    copiedFeedback = true
                                }
                            ) {
                                Icon(AppIcons.ContentCopy, contentDescription = strings.copyFullText, modifier = Modifier.size(18.dp))
                            }
                        }
                        Text(
                            text = game.aiRawDump,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 4. Analysis Details Section (own header + full technical breakdown)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.analysisDetailsSection,
                    style = MaterialTheme.typography.titleSmall
                )
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DetailSpecRow(
                            label = strings.engineSpecLabel,
                            value = game.engineName
                        )
                        DetailSpecRow(
                            label = strings.nnueNetworkLabel,
                            value = game.nnueNetwork
                        )
                        DetailSpecRow(
                            label = strings.evaluationModeHeader,
                            value = strings.evaluationModeName(game.evaluationMode)
                        )
                        val depthRange = game.achievedDepthRange()
                        val depthDetail = if (game.evaluationMode == EvaluationMode.DYNAMIC && depthRange != null) {
                            strings.dynamicDepthSummary(game.stockfishDepth, depthRange.second, depthRange.third)
                        } else {
                            strings.evalDepthValue(game.stockfishDepth)
                        }
                        DetailSpecRow(
                            label = strings.evalDepthSpecLabel,
                            value = depthDetail
                        )
                        DetailSpecRow(
                            label = strings.positionsEvaluatedLabel,
                            value = strings.positionsEvaluatedValue(game.moves.size)
                        )
                        val whiteAcpl = game.averageCentipawnLoss(true)
                        val blackAcpl = game.averageCentipawnLoss(false)
                        if (whiteAcpl != null && blackAcpl != null) {
                            DetailSpecRow(
                                label = strings.avgCentipawnLossLabel,
                                value = strings.acplPairValue(whiteAcpl, blackAcpl)
                            )
                        }
                        DetailSpecRow(
                            label = strings.accuracyStyleSection,
                            value = strings.accuracyFlavorName(accuracyFlavor)
                        )
                        if (game.engineElapsedMs > 0L) {
                            DetailSpecRow(
                                label = strings.engineTimeLabel,
                                value = String.format(Locale.US, "%.1fs", game.engineElapsedMs / 1000.0)
                            )
                        }
                        DetailSpecRow(
                            label = strings.aiModelDetailLabel,
                            value = game.aiModel.ifBlank { strings.notGeneratedLabel }
                        )
                        if (game.hasAiCommentary()) {
                            val commentedCount = game.moves.count { it.aiCommentary.isNotBlank() }
                            DetailSpecRow(
                                label = strings.coverageLabel,
                                value = strings.coverageValue(commentedCount, game.moves.size)
                            )
                        }
                        val dateLocale = if (strings.language == AppLanguage.TURKISH) {
                            Locale.forLanguageTag("tr-TR")
                        } else {
                            Locale.US
                        }
                        val formattedDate = remember(game.analyzedAtMillis, strings.language) {
                            val pattern = if (strings.language == AppLanguage.TURKISH) {
                                "d MMMM yyyy • HH:mm"
                            } else {
                                "MMMM d, yyyy • HH:mm"
                            }
                            SimpleDateFormat(pattern, dateLocale)
                                .format(Date(game.analyzedAtMillis))
                        }
                        DetailSpecRow(
                            label = strings.analyzedAtLabel,
                            value = formattedDate
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerAccuracyColumn(
    isWhite: Boolean,
    playerName: String,
    accuracy: Double,
    bestCount: Int,
    mistakeCount: Int,
    blunderCount: Int,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (isWhite) Color(0xFFF4F5F2) else Color(0xFF1F2322))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        )
                )
                Text(
                    text = playerName,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = fmtAcc(accuracy),
                style = MaterialTheme.typography.headlineMedium
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                QualityCountRow(label = strings.bestMovesLabel, count = bestCount)
                QualityCountRow(label = strings.mistakesLabel, count = mistakeCount)
                QualityCountRow(label = strings.blundersLabel, count = blunderCount)
            }
        }
    }
}

@Composable
private fun QualityCountRow(label: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun DetailSpecRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun fmtAcc(value: Double): String = String.format(Locale.US, "%.1f%%", value)

private fun formatFullAiCommentary(game: AnalyzedGame, strings: AppStrings): String = buildString {
    val header = buildList {
        add(game.title)
        if (game.result.isNotBlank() && game.result != "*") add(game.result)
    }.joinToString(" • ")
    appendLine(header)
    if (game.aiModel.isNotBlank()) {
        appendLine("${strings.modelSpecLabel}: ${game.aiModel}")
    }
    if (game.aiSummary.isNotBlank()) {
        appendLine()
        appendLine(strings.gameOverview)
        appendLine(game.aiSummary.trim())
    }
    val commentedMoves = game.moves.filter { it.aiCommentary.isNotBlank() }
    if (commentedMoves.isNotEmpty()) {
        appendLine()
        for (m in commentedMoves) {
            appendLine("${m.moveLabel()} (${strings.classificationName(m.classification)}): ${m.aiCommentary.trim()}")
        }
    } else if (game.aiRawDump.isNotBlank()) {
        appendLine()
        appendLine(game.aiRawDump.trim())
    }
}.trimEnd()
