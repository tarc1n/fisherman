package com.tarc1n.fisherman.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tarc1n.fisherman.chess.ChessBoard
import com.tarc1n.fisherman.chess.Move
import com.tarc1n.fisherman.chess.Piece
import com.tarc1n.fisherman.chess.PieceColor
import com.tarc1n.fisherman.chess.PieceType
import com.tarc1n.fisherman.chess.Square
import com.tarc1n.fisherman.data.BoardAnimationMode
import com.tarc1n.fisherman.data.BoardThemeId
import com.tarc1n.fisherman.data.EngineEval
import com.tarc1n.fisherman.ui.ManualCoachUiState
import com.tarc1n.fisherman.ui.components.AppIcons
import com.tarc1n.fisherman.ui.components.CaptureFlightItem
import com.tarc1n.fisherman.ui.components.CaptureFlightPhase
import com.tarc1n.fisherman.ui.components.FusedBoardFrame
import com.tarc1n.fisherman.ui.components.InteractivePlayBoard
import kotlin.random.Random
import com.tarc1n.fisherman.ui.components.confirm
import com.tarc1n.fisherman.ui.components.drawableRes
import com.tarc1n.fisherman.ui.components.tap
import com.tarc1n.fisherman.ui.components.toggle
import com.tarc1n.fisherman.ui.i18n.LocalAppStrings

@Composable
fun ManualCoachScreen(
    coachState: ManualCoachUiState,
    boardTheme: BoardThemeId,
    animationMode: BoardAnimationMode,
    engineName: String,
    hasApiKey: Boolean,
    onBack: () -> Unit,
    onPlayMove: (Move) -> Unit,
    onPlayUciMove: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onReset: () -> Unit,
    onJumpToNode: (Int) -> Unit,
    onReturnToMainLine: () -> Unit,
    onEditPosition: (fen: String) -> Unit,
    onExplainPosition: () -> Unit,
    onCancelExplanation: () -> Unit,
    onAddApiKey: () -> Unit
) {
    val strings = LocalAppStrings.current
    val cs = strings.coach
    val haptic = LocalHapticFeedback.current

    var flipped by remember { mutableStateOf(false) }
    var showBestArrow by remember { mutableStateOf(true) }
    var pendingPromo by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var showMissingKeyDialog by remember { mutableStateOf(false) }

    val currNode = coachState.history.currentNode
    val rootFen = coachState.history.nodes[coachState.history.rootId]?.fen ?: currNode.fen
    val currBoard = remember(currNode.fen) { ChessBoard.fromFen(currNode.fen) }
    val displayLine = remember(coachState.history) { coachState.history.activeDisplayLine() }
    val moveListState = rememberLazyListState()

    var activeFlights by remember(rootFen) { mutableStateOf<List<CaptureFlightItem>>(emptyList()) }
    var nextFlightId by remember(rootFen) { mutableLongStateOf(0L) }
    var prevNodeId by remember(rootFen) { mutableIntStateOf(currNode.id) }
    var lastMoveWasDragged by remember(rootFen) { mutableStateOf(false) }

    LaunchedEffect(animationMode) {
        if (animationMode == BoardAnimationMode.DISABLED) {
            activeFlights = emptyList()
        }
    }

    LaunchedEffect(currNode.id) {
        if (currNode.id == prevNodeId) return@LaunchedEffect
        val wasDragged = lastMoveWasDragged
        lastMoveWasDragged = false

        val forwardPath = coachState.history.forwardPathBetween(prevNodeId, currNode.id, maxDepth = 4)
        if (forwardPath != null) {
            val collected = forwardPath.mapNotNull { node ->
                node.snapshot.capture?.let { cap -> node to cap }
            }
            if (collected.isNotEmpty() && animationMode != BoardAnimationMode.DISABLED) {
                val waitForImpact = (animationMode == BoardAnimationMode.FULL && forwardPath.size == 1 && !wasDragged)
                val newItems = collected.mapIndexed { idx, (node, ev) ->
                    val col = if (flipped) 7 - Square.file(ev.square) else Square.file(ev.square)
                    val direction = when {
                        col == 0 -> 1f
                        col == 7 -> -1f
                        Random.nextBoolean() -> 1f
                        else -> -1f
                    }
                    val stagger = if (animationMode == BoardAnimationMode.FULL && collected.size > 1) {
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
                        },
                        nodeId = node.id
                    )
                }
                activeFlights = (activeFlights + newItems).takeLast(32)
            }
        } else {
            val ancestors = coachState.history.ancestorIds(currNode.id)
            activeFlights = activeFlights.filter { it.nodeId == -1 || it.nodeId in ancestors }
        }
        prevNodeId = currNode.id
    }

    val currentIndex = remember(displayLine, currNode.id) {
        displayLine.indexOfFirst { it.id == currNode.id }.coerceAtLeast(0)
    }
    LaunchedEffect(currentIndex) {
        if (displayLine.isNotEmpty()) {
            moveListState.animateScrollToItem(currentIndex)
        }
    }

    val snapshot = coachState.liveAnalysis?.takeIf { it.fen == currNode.fen }
    val topEval = snapshot?.terminalEval ?: snapshot?.lines?.firstOrNull()?.eval ?: EngineEval(cp = 0)
    val bestMoveUci = snapshot?.lines?.firstOrNull()?.movesUci?.firstOrNull()
    val isTerminal = snapshot?.terminalEval != null
    val isCheckmate = isTerminal && currBoard.isInCheck()
    val isStalemate = isTerminal && !currBoard.isInCheck()
    val explanationStale = coachState.aiExplanation.isNotBlank() && coachState.explainedFen != currNode.fen

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(cs.manualCoachTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (snapshot != null && snapshot.depth > 0) {
                                "${strings.depthReadout(snapshot.depth)} • $engineName"
                            } else {
                                engineName
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            haptic.tap()
                            onBack()
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            haptic.toggle(!showBestArrow)
                            showBestArrow = !showBestArrow
                        },
                        colors = if (showBestArrow) {
                            IconButtonDefaults.iconButtonColors(
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            IconButtonDefaults.iconButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    ) {
                        Icon(AppIcons.ArrowTrend, contentDescription = cs.toggleBestArrowLabel)
                    }
                    IconButton(
                        onClick = {
                            haptic.toggle(!flipped)
                            flipped = !flipped
                        }
                    ) {
                        Icon(AppIcons.FlipCameraAndroid, contentDescription = strings.flipBoard)
                    }
                    IconButton(
                        onClick = {
                            haptic.tap()
                            onEditPosition(currNode.fen)
                        }
                    ) {
                        Icon(AppIcons.Edit, contentDescription = cs.editPositionLabel)
                    }
                }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isTabletLandscape = maxWidth > maxHeight && maxWidth >= 600.dp

            val boardPanel: @Composable (Modifier) -> Unit = { mod ->
                FusedBoardFrame(
                    eval = topEval,
                    snapshot = currNode.snapshot,
                    currentPly = currNode.ply,
                    flipped = flipped,
                    animationMode = animationMode,
                    activeFlights = activeFlights,
                    onFlightPhaseChange = { id, phase ->
                        activeFlights = activeFlights.map {
                            if (it.id == id) it.copy(phase = phase) else it
                        }
                    },
                    onFlightComplete = { id ->
                        activeFlights = activeFlights.filterNot { it.id == id }
                    },
                    modifier = mod
                ) { waitingCaptures, fadingCaptures, boardMod ->
                    InteractivePlayBoard(
                        fen = currNode.fen,
                        lastMoveFrom = currNode.fromSquare,
                        lastMoveTo = currNode.toSquare,
                        bestMoveUci = bestMoveUci,
                        showBestMoveArrow = showBestArrow,
                        flipped = flipped,
                        boardTheme = boardTheme,
                        animationMode = animationMode,
                        onMovePlayed = { move, wasDragged ->
                            lastMoveWasDragged = wasDragged
                            onPlayMove(move)
                        },
                        onPromotionRequired = { from, to -> pendingPromo = from to to },
                        trackedPieces = currNode.snapshot.pieces,
                        waitingCaptures = waitingCaptures,
                        fadingCaptures = fadingCaptures,
                        onFadingCaptureComplete = { id ->
                            activeFlights = activeFlights.filterNot { it.id == id }
                        },
                        shape = RectangleShape,
                        modifier = boardMod
                    )
                }
            }

            val navControlsBar: @Composable () -> Unit = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            haptic.tap()
                            onReset()
                        },
                        enabled = coachState.history.canUndo,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Icon(AppIcons.RestartAlt, null, Modifier.size(18.dp))
                    }
                    FilledTonalButton(
                        onClick = {
                            haptic.tap()
                            onUndo()
                        },
                        enabled = coachState.history.canUndo,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Icon(AppIcons.Undo, null, Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(cs.undoMoveLabel)
                    }
                    FilledTonalButton(
                        onClick = {
                            haptic.tap()
                            onRedo()
                        },
                        enabled = coachState.history.canRedo,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Text(cs.redoMoveLabel)
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(AppIcons.Redo, null, Modifier.size(18.dp))
                    }
                }
            }

            val moveStrip: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LazyRow(
                        state = moveListState,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(displayLine, key = { it.id }) { node ->
                            val isSelected = node.id == currNode.id
                            val label = node.moveSan ?: "Start"
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = when {
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    !node.isMainLine -> MaterialTheme.colorScheme.tertiaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                contentColor = when {
                                    isSelected -> MaterialTheme.colorScheme.onPrimary
                                    !node.isMainLine -> MaterialTheme.colorScheme.onTertiaryContainer
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        haptic.tap()
                                        onJumpToNode(node.id)
                                    }
                            ) {
                                Text(
                                    text = if (node.ply == 0) label else "${(node.ply + 1) / 2}.${if (node.ply % 2 == 0) ".. " else " "}$label",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    if (coachState.history.isOnSideline) {
                        AssistChip(
                            onClick = {
                                haptic.tap()
                                onReturnToMainLine()
                            },
                            label = { Text(cs.backToMainLineLabel) },
                            leadingIcon = { Icon(AppIcons.Undo, null, Modifier.size(16.dp)) }
                        )
                    }
                }
            }

            val candidateLinesCard: @Composable () -> Unit = {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = cs.candidateLinesTitle,
                                style = MaterialTheme.typography.titleSmall
                            )
                            if (coachState.engineAnalyzing && !isTerminal) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        when {
                            coachState.engineError != null -> Text(
                                text = coachState.engineError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            isCheckmate -> Text(
                                text = cs.checkmateLabel,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            isStalemate -> Text(
                                text = cs.stalemateLabel,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            snapshot == null || snapshot.lines.isEmpty() -> Text(
                                text = if (coachState.engineAnalyzing) cs.analyzingPosition else cs.noCandidateLines,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            else -> snapshot.lines.forEach { line ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            val firstUci = line.movesUci.firstOrNull() ?: return@clickable
                                            haptic.confirm()
                                            lastMoveWasDragged = false
                                            onPlayUciMove(firstUci)
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ) {
                                            Text(
                                                text = line.eval.formatDisplay(),
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                        Text(
                                            text = line.movesSan.joinToString(" "),
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val aiCoachCard: @Composable () -> Unit = {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = if (coachState.aiExplaining) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                    } else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = strings.coachNotesLabel,
                                style = MaterialTheme.typography.titleSmall
                            )
                        }

                        if (coachState.aiExplanation.isNotBlank()) {
                            Text(
                                text = coachState.aiExplanation,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (explanationStale && !coachState.aiExplaining) {
                                Text(
                                    text = cs.explainPositionStaleNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else if (!coachState.aiExplaining && coachState.aiError == null) {
                            Text(
                                text = cs.explainPositionPlaceholder,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (coachState.aiError != null) {
                            Text(
                                text = coachState.aiError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        if (coachState.aiExplaining) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = cs.explainingPositionLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = {
                                    haptic.tap()
                                    onCancelExplanation()
                                }) {
                                    Text(strings.cancel)
                                }
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (!hasApiKey) {
                                        haptic.tap()
                                        showMissingKeyDialog = true
                                    } else {
                                        haptic.confirm()
                                        onExplainPosition()
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(AppIcons.AutoAwesome, null, Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(cs.explainPositionBtn)
                            }
                        }
                    }
                }
            }

            if (isTabletLandscape) {
                val outerHPad = 20.dp
                val verticalPad = 10.dp
                val paneGap = 20.dp
                val maxBoardFromHeight = (maxHeight - verticalPad * 2 - 42.dp).coerceAtLeast(240.dp)
                val maxBoardFromWidth = ((maxWidth - outerHPad * 2 - paneGap) * 0.52f).coerceAtLeast(240.dp)
                val boardWidth = minOf(maxBoardFromHeight, maxBoardFromWidth, 580.dp)

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = outerHPad, vertical = verticalPad)
                        .navigationBarsPadding(),
                    horizontalArrangement = Arrangement.spacedBy(paneGap),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .width(boardWidth)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        boardPanel(Modifier.width(boardWidth))
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        moveStrip()
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            candidateLinesCard()
                            aiCoachCard()
                        }
                        navControlsBar()
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp)
                        .navigationBarsPadding()
                        .padding(bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(max = 560.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        boardPanel(Modifier.fillMaxWidth())
                        moveStrip()
                        candidateLinesCard()
                        aiCoachCard()
                    }
                    Box(modifier = Modifier.widthIn(max = 560.dp)) {
                        navControlsBar()
                    }
                }
            }
        }
    }

    pendingPromo?.let { (from, to) ->
        val promoColor = currBoard.sideToMove
        val choices = listOf(
            PieceType.QUEEN to cs.queenLabel,
            PieceType.ROOK to cs.rookLabel,
            PieceType.BISHOP to cs.bishopLabel,
            PieceType.KNIGHT to cs.knightLabel
        )
        AlertDialog(
            onDismissRequest = { pendingPromo = null },
            title = { Text(cs.choosePromotionTitle) },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    choices.forEach { (type, label) ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    haptic.confirm()
                                    pendingPromo = null
                                    val matching = currBoard.generateLegalMoves()
                                        .firstOrNull { it.from == from && it.to == to && it.promotion == type }
                                    if (matching != null) {
                                        lastMoveWasDragged = false
                                        onPlayMove(matching)
                                    }
                                }
                                .padding(8.dp)
                        ) {
                            Image(
                                painter = painterResource(Piece(promoColor, type).drawableRes()),
                                contentDescription = label,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingPromo = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showMissingKeyDialog) {
        AlertDialog(
            onDismissRequest = { showMissingKeyDialog = false },
            title = { Text(strings.apiKeyNeededTitle) },
            text = { Text(strings.apiKeyNeededMessage) },
            confirmButton = {
                Button(onClick = {
                    showMissingKeyDialog = false
                    onAddApiKey()
                }) {
                    Text(strings.addApiKeyBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = { showMissingKeyDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}
