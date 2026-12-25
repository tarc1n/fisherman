package com.tarc1n.fisherman.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.tarc1n.fisherman.chess.CapturedPieceEvent
import com.tarc1n.fisherman.chess.ChessBoard
import com.tarc1n.fisherman.chess.Move
import com.tarc1n.fisherman.chess.Piece
import com.tarc1n.fisherman.chess.PieceTracker
import com.tarc1n.fisherman.chess.Square
import com.tarc1n.fisherman.chess.TrackedPiece
import com.tarc1n.fisherman.data.BoardAnimationMode
import com.tarc1n.fisherman.data.BoardThemeId
import com.tarc1n.fisherman.ui.theme.palette
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private val AmberHighlight = Color(0xFFF59E0B)
private val SelectedSquareOverlay = Color(0x664CAF50)
private val BestArrowColor = Color(0xD92E7D32)

/**
 * Interactive playable board for Manual Coach Mode.
 * Supports tap-to-move, drag-to-move, legal move dots/rings, best-move arrows,
 * and promotion callbacks when a pawn reaches the back rank.
 */
@Composable
fun InteractivePlayBoard(
    fen: String,
    lastMoveFrom: Int?,
    lastMoveTo: Int?,
    bestMoveUci: String?,
    showBestMoveArrow: Boolean,
    flipped: Boolean,
    boardTheme: BoardThemeId,
    animationMode: BoardAnimationMode,
    onMovePlayed: (Move, Boolean) -> Unit,
    onPromotionRequired: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
    trackedPieces: List<TrackedPiece>? = null,
    waitingCaptures: List<CapturedPieceEvent> = emptyList(),
    fadingCaptures: List<CaptureFlightItem> = emptyList(),
    onFadingCaptureComplete: (Long) -> Unit = {},
    fastAnimation: Boolean = false,
    shape: Shape = RoundedCornerShape(20.dp)
) {
    val palette = boardTheme.palette()
    val haptic = LocalHapticFeedback.current

    val board = remember(fen) { ChessBoard.fromFen(fen) }
    val legalMoves = remember(fen) { board.generateLegalMoves() }
    val pieces = trackedPieces ?: remember(fen) { PieceTracker.fromFen(fen) }

    var selectedSquare by remember(fen) { mutableIntStateOf(-1) }
    var draggingSquare by remember { mutableIntStateOf(-1) }
    var dragPosition by remember { mutableStateOf(Offset.Zero) }
    var pendingSnapTarget by remember { mutableIntStateOf(-1) }

    val legalFromSelected = remember(selectedSquare, legalMoves) {
        if (selectedSquare < 0) emptyList() else legalMoves.filter { it.from == selectedSquare }
    }

    val bestArrow = remember(bestMoveUci, showBestMoveArrow) {
        if (!showBestMoveArrow || bestMoveUci.isNullOrBlank() || bestMoveUci.length < 4) null
        else {
            val from = Square.fromAlgebraic(bestMoveUci.substring(0, 2))
            val to = Square.fromAlgebraic(bestMoveUci.substring(2, 4))
            if (from != null && to != null && from != to) from to to else null
        }
    }

    val currentBoard by rememberUpdatedState(board)
    val currentLegalMoves by rememberUpdatedState(legalMoves)
    val currentOnMove by rememberUpdatedState(onMovePlayed)
    val currentOnPromo by rememberUpdatedState(onPromotionRequired)

    fun tryMove(from: Int, to: Int, wasDragged: Boolean): Boolean {
        val matching = currentLegalMoves.filter { it.from == from && it.to == to }
        if (matching.isEmpty()) return false
        val hasPromotion = matching.any { it.promotion != null }
        if (hasPromotion) {
            haptic.tap()
            currentOnPromo(from, to)
        } else {
            val move = matching.first()
            if (wasDragged) {
                pendingSnapTarget = to
            }
            haptic.confirm()
            currentOnMove(move, wasDragged)
        }
        selectedSquare = -1
        return true
    }

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(palette.darkSquare)
    ) {
        val sqSize = maxWidth / 8f
        val sqPx = with(LocalDensity.current) { sqSize.toPx() }
        val boardPx = sqPx * 8f

        fun offsetToSquare(offset: Offset): Int? {
            if (offset.x < 0f || offset.y < 0f || offset.x >= boardPx || offset.y >= boardPx) return null
            val col = (offset.x / sqPx).toInt().coerceIn(0, 7)
            val row = (offset.y / sqPx).toInt().coerceIn(0, 7)
            val file = if (flipped) 7 - col else col
            val rank = if (flipped) row else 7 - row
            return Square.of(file, rank)
        }

        // Gesture layer
        val gestureModifier = Modifier
            .fillMaxSize()
            .pointerInput(flipped, sqPx) {
                detectTapGestures { offset ->
                    val sq = offsetToSquare(offset) ?: return@detectTapGestures
                    if (selectedSquare >= 0 && tryMove(selectedSquare, sq, wasDragged = false)) {
                        return@detectTapGestures
                    }
                    val piece = currentBoard.pieceAt(sq)
                    if (piece != null && piece.color == currentBoard.sideToMove) {
                        haptic.tap()
                        selectedSquare = if (selectedSquare == sq) -1 else sq
                    } else {
                        selectedSquare = -1
                    }
                }
            }
            .pointerInput(flipped, sqPx) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        val sq = offsetToSquare(startOffset) ?: return@detectDragGestures
                        val piece = currentBoard.pieceAt(sq)
                        if (piece != null && piece.color == currentBoard.sideToMove) {
                            haptic.tap()
                            selectedSquare = sq
                            draggingSquare = sq
                            dragPosition = startOffset
                        }
                    },
                    onDrag = { change, _ ->
                        if (draggingSquare >= 0) {
                            change.consume()
                            dragPosition = change.position
                        }
                    },
                    onDragEnd = {
                        if (draggingSquare >= 0) {
                            val targetSq = offsetToSquare(dragPosition)
                            val fromSq = draggingSquare
                            draggingSquare = -1
                            if (targetSq != null && targetSq != fromSq) {
                                tryMove(fromSq, targetSq, wasDragged = true)
                            }
                        }
                    },
                    onDragCancel = {
                        draggingSquare = -1
                    }
                )
            }

        // 1. Squares + highlights + legal dots
        Canvas(
            modifier = gestureModifier.zIndex(0f)
        ) {
            val cellPx = size.width / 8f
            for (rank in 0..7) {
                for (file in 0..7) {
                    val sq = Square.of(file, rank)
                    val isLight = (file + rank) % 2 == 1
                    val isLast = sq == lastMoveFrom || sq == lastMoveTo
                    val color = when {
                        isLast && isLight -> palette.highlightLight
                        isLast && !isLight -> palette.highlightDark
                        isLight -> palette.lightSquare
                        else -> palette.darkSquare
                    }
                    val col = if (flipped) 7 - file else file
                    val row = if (flipped) rank else 7 - rank
                    drawRect(
                        color = color,
                        topLeft = Offset(col * cellPx, row * cellPx),
                        size = Size(cellPx + 0.5f, cellPx + 0.5f)
                    )
                    if (sq == selectedSquare) {
                        drawRect(
                            color = SelectedSquareOverlay,
                            topLeft = Offset(col * cellPx, row * cellPx),
                            size = Size(cellPx + 0.5f, cellPx + 0.5f)
                        )
                    }
                }
            }

            // Legal move hints
            val drawnTargets = HashSet<Int>()
            for (move in legalFromSelected) {
                if (!drawnTargets.add(move.to)) continue
                val tf = Square.file(move.to)
                val tr = Square.rank(move.to)
                val col = if (flipped) 7 - tf else tf
                val row = if (flipped) tr else 7 - tr
                val center = Offset((col + 0.5f) * cellPx, (row + 0.5f) * cellPx)
                val isCapture = move.isCapture || move.isEnPassant || board.pieceAt(move.to) != null
                if (isCapture) {
                    drawCircle(
                        color = Color(0x55000000),
                        radius = cellPx * 0.43f,
                        center = center,
                        style = Stroke(width = cellPx * 0.085f)
                    )
                } else {
                    drawCircle(
                        color = Color(0x4D000000),
                        radius = cellPx * 0.16f,
                        center = center
                    )
                }
            }
        }

        // 1.5. Victims waiting for the incoming lifted capturer to land before launching off the board
        for (ev in waitingCaptures) {
            key(ev.ply, ev.square) {
                val vFile = Square.file(ev.square)
                val vRank = Square.rank(ev.square)
                val vCol = if (flipped) 7 - vFile else vFile
                val vRow = if (flipped) vRank else 7 - vRank
                Image(
                    painter = painterResource(ev.piece.drawableRes()),
                    contentDescription = null,
                    modifier = Modifier
                        .zIndex(0.8f)
                        .size(sqSize)
                        .graphicsLayer {
                            translationX = sqPx * vCol
                            translationY = sqPx * vRow
                        }
                        .padding(sqSize * 0.055f)
                )
            }
        }

        // 1.6. Reduced-mode basic fade-out captures behind the incoming gliding capturer
        val currentOnFadingComplete by rememberUpdatedState(onFadingCaptureComplete)
        for (flight in fadingCaptures) {
            key(flight.id) {
                val ev = flight.event
                val vFile = Square.file(ev.square)
                val vRank = Square.rank(ev.square)
                val vCol = if (flipped) 7 - vFile else vFile
                val vRow = if (flipped) vRank else 7 - vRank
                val fadeAlpha = remember { Animatable(1f) }
                LaunchedEffect(Unit) {
                    fadeAlpha.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                    )
                    currentOnFadingComplete(flight.id)
                }
                Image(
                    painter = painterResource(ev.piece.drawableRes()),
                    contentDescription = null,
                    modifier = Modifier
                        .zIndex(0.8f)
                        .size(sqSize)
                        .graphicsLayer {
                            translationX = sqPx * vCol
                            translationY = sqPx * vRow
                            alpha = fadeAlpha.value
                        }
                        .padding(sqSize * 0.055f)
                )
            }
        }

        // 2. Pieces keyed by stable TrackedPiece ID, translated & lifted in the draw phase
        var boardReady by remember { mutableStateOf(false) }
        SideEffect { boardReady = true }

        for (item in pieces) {
            key(item.id) {
                val file = Square.file(item.square)
                val rank = Square.rank(item.square)
                val col = if (flipped) 7 - file else file
                val row = if (flipped) rank else 7 - rank
                val isMovingPiece = lastMoveTo != null && item.square == lastMoveTo
                val isDragged = item.square == draggingSquare
                val targetX = sqPx * col
                val targetY = sqPx * row

                val isRestored = remember {
                    boardReady && !fastAnimation && animationMode != BoardAnimationMode.DISABLED
                }
                val appearAlpha = remember { Animatable(if (isRestored) 0f else 1f) }
                var isAppearing by remember { mutableStateOf(isRestored) }

                LaunchedEffect(Unit) {
                    if (isRestored) {
                        val waitMs = if (animationMode == BoardAnimationMode.REDUCED) 80L else 110L
                        val fadeMs = if (animationMode == BoardAnimationMode.REDUCED) 100 else 120
                        delay(waitMs)
                        appearAlpha.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = fadeMs, easing = FastOutSlowInEasing)
                        )
                        isAppearing = false
                    }
                }

                val animX = remember { Animatable(targetX) }
                val animY = remember { Animatable(targetY) }
                val liftScale = remember { Animatable(1f) }
                var prevSquare by remember { mutableIntStateOf(item.square) }
                var isLifted by remember { mutableStateOf(false) }

                LaunchedEffect(item.square, flipped, sqPx, animationMode) {
                    val movedSquare = item.square != prevSquare
                    prevSquare = item.square
                    when {
                        movedSquare && item.square == pendingSnapTarget -> {
                            pendingSnapTarget = -1
                            isLifted = false
                            liftScale.snapTo(1f)
                            animX.snapTo(targetX)
                            animY.snapTo(targetY)
                        }
                        animationMode == BoardAnimationMode.DISABLED -> {
                            isLifted = false
                            liftScale.snapTo(1f)
                            animX.snapTo(targetX)
                            animY.snapTo(targetY)
                            appearAlpha.snapTo(1f)
                            isAppearing = false
                        }
                        movedSquare && !fastAnimation && animationMode == BoardAnimationMode.REDUCED -> {
                            isLifted = false
                            liftScale.snapTo(1f)
                            val glide = tween<Float>(durationMillis = 180, easing = FastOutSlowInEasing)
                            coroutineScope {
                                launch { animX.animateTo(targetX, glide) }
                                launch { animY.animateTo(targetY, glide) }
                            }
                        }
                        movedSquare && !fastAnimation -> {
                            isLifted = true
                            // Beat 1: pronounced grab/lift scale-up while still on the origin square
                            liftScale.animateTo(
                                targetValue = 1.24f,
                                animationSpec = tween(durationMillis = 65, easing = FastOutSlowInEasing)
                            )
                            // Beat 2 & 3: glide to destination and settle back to original size on landing
                            coroutineScope {
                                launch {
                                    animX.animateTo(
                                        targetValue = targetX,
                                        animationSpec = tween(durationMillis = 195, easing = FastOutSlowInEasing)
                                    )
                                }
                                launch {
                                    animY.animateTo(
                                        targetValue = targetY,
                                        animationSpec = tween(durationMillis = 195, easing = FastOutSlowInEasing)
                                    )
                                }
                                launch {
                                    delay(130L)
                                    liftScale.animateTo(
                                        targetValue = 1.0f,
                                        animationSpec = tween(durationMillis = 75, easing = FastOutSlowInEasing)
                                    )
                                }
                            }
                            isLifted = false
                        }
                        movedSquare && fastAnimation -> {
                            isLifted = false
                            liftScale.snapTo(1f)
                            val fastSpring = spring<Float>(dampingRatio = 0.9f, stiffness = 760f)
                            coroutineScope {
                                launch { animX.animateTo(targetX, fastSpring) }
                                launch { animY.animateTo(targetY, fastSpring) }
                            }
                        }
                        else -> {
                            isLifted = false
                            liftScale.snapTo(1f)
                            animX.snapTo(targetX)
                            animY.snapTo(targetY)
                        }
                    }
                }

                val zOrder = when {
                    isLifted || isMovingPiece -> 2f
                    isAppearing -> 0.5f
                    else -> 1f
                }

                Image(
                    painter = painterResource(item.piece.drawableRes()),
                    contentDescription = null,
                    modifier = Modifier
                        .zIndex(zOrder)
                        .size(sqSize)
                        .graphicsLayer {
                            val s = liftScale.value
                            val liftFrac = ((s - 1f) / 0.24f).coerceIn(0f, 1f)
                            translationX = animX.value
                            translationY = animY.value - sqPx * 0.06f * liftFrac
                            scaleX = s
                            scaleY = s
                            alpha = if (isDragged) 0f else appearAlpha.value
                        }
                        .padding(sqSize * 0.055f)
                )
            }
        }

        // 2.5 Dragged piece floating under finger
        if (draggingSquare >= 0) {
            val dragged = board.pieceAt(draggingSquare)
            if (dragged != null) {
                Image(
                    painter = painterResource(dragged.drawableRes()),
                    contentDescription = null,
                    modifier = Modifier
                        .zIndex(4f)
                        .size(sqSize)
                        .graphicsLayer {
                            translationX = dragPosition.x - sqPx / 2f
                            translationY = dragPosition.y - sqPx / 2f
                            scaleX = 1.18f
                            scaleY = 1.18f
                        }
                        .padding(sqSize * 0.04f)
                )
            }
        }

        // 3. Best move arrow from live Stockfish PV1
        if (bestArrow != null) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(2.5f)
            ) {
                drawMoveArrow(bestArrow.first, bestArrow.second, flipped, size.width / 8f, BestArrowColor)
            }
        }

        // 4. Coordinates
        for (i in 0..7) {
            val fileLabel = if (flipped) ('h' - i).toString() else ('a' + i).toString()
            val rankLabel = if (flipped) (1 + i).toString() else (8 - i).toString()
            val bottomSquareIsLight = if (flipped) (7 - i) % 2 == 1 else i % 2 == 0
            val leftSquareIsLight = if (flipped) (7 + i) % 2 == 1 else (7 - i) % 2 == 1

            Text(
                text = rankLabel,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = if (leftSquareIsLight) palette.darkSquare else palette.lightSquare,
                modifier = Modifier
                    .zIndex(2f)
                    .align(Alignment.TopStart)
                    .padding(start = 3.dp, top = (sqSize * i) + 2.dp)
            )
            Text(
                text = fileLabel,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = if (bottomSquareIsLight) palette.darkSquare else palette.lightSquare,
                modifier = Modifier
                    .zIndex(2f)
                    .align(Alignment.BottomStart)
                    .padding(start = (sqSize * (i + 1)) - 8.dp, bottom = 1.dp)
            )
        }
    }
}

/**
 * Editable chessboard used by Board Editor (and future Vision verification screen).
 * Tap or drag-paint squares with the selected piece (or null to erase), and highlights
 * any low-confidence scanned squares in amber.
 */
@Composable
fun EditableChessBoard(
    squares: List<Piece?>,
    selectedPiece: Piece?,
    flipped: Boolean,
    boardTheme: BoardThemeId,
    lowConfidenceSquares: Set<Int>,
    onSquareAction: (square: Int, isToggleTap: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp)
) {
    val palette = boardTheme.palette()
    val haptic = LocalHapticFeedback.current
    val currentOnAction by rememberUpdatedState(onSquareAction)
    var lastPaintedSquare by remember { mutableIntStateOf(-1) }

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(palette.darkSquare)
    ) {
        val sqSize = maxWidth / 8f
        val sqPx = with(LocalDensity.current) { sqSize.toPx() }
        val boardPx = sqPx * 8f

        fun offsetToSquare(offset: Offset): Int? {
            if (offset.x < 0f || offset.y < 0f || offset.x >= boardPx || offset.y >= boardPx) return null
            val col = (offset.x / sqPx).toInt().coerceIn(0, 7)
            val row = (offset.y / sqPx).toInt().coerceIn(0, 7)
            val file = if (flipped) 7 - col else col
            val rank = if (flipped) row else 7 - row
            return Square.of(file, rank)
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(0f)
                .pointerInput(flipped, sqPx, selectedPiece) {
                    detectTapGestures { offset ->
                        val sq = offsetToSquare(offset) ?: return@detectTapGestures
                        haptic.tap()
                        currentOnAction(sq, true)
                    }
                }
                .pointerInput(flipped, sqPx, selectedPiece) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            val sq = offsetToSquare(offset) ?: return@detectDragGestures
                            lastPaintedSquare = sq
                            haptic.tap()
                            currentOnAction(sq, false)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val sq = offsetToSquare(change.position) ?: return@detectDragGestures
                            if (sq != lastPaintedSquare) {
                                lastPaintedSquare = sq
                                currentOnAction(sq, false)
                            }
                        },
                        onDragEnd = { lastPaintedSquare = -1 },
                        onDragCancel = { lastPaintedSquare = -1 }
                    )
                }
        ) {
            val cellPx = size.width / 8f
            for (rank in 0..7) {
                for (file in 0..7) {
                    val sq = Square.of(file, rank)
                    val isLight = (file + rank) % 2 == 1
                    val col = if (flipped) 7 - file else file
                    val row = if (flipped) rank else 7 - rank
                    drawRect(
                        color = if (isLight) palette.lightSquare else palette.darkSquare,
                        topLeft = Offset(col * cellPx, row * cellPx),
                        size = Size(cellPx + 0.5f, cellPx + 0.5f)
                    )
                    if (sq in lowConfidenceSquares) {
                        val stroke = cellPx * 0.09f
                        drawRect(
                            color = AmberHighlight.copy(alpha = 0.25f),
                            topLeft = Offset(col * cellPx, row * cellPx),
                            size = Size(cellPx + 0.5f, cellPx + 0.5f)
                        )
                        drawRect(
                            color = AmberHighlight,
                            topLeft = Offset(col * cellPx + stroke / 2f, row * cellPx + stroke / 2f),
                            size = Size(cellPx - stroke, cellPx - stroke),
                            style = Stroke(width = stroke)
                        )
                    }
                }
            }
        }

        for (sq in 0..63) {
            val piece = squares.getOrNull(sq) ?: continue
            val file = Square.file(sq)
            val rank = Square.rank(sq)
            val col = if (flipped) 7 - file else file
            val row = if (flipped) rank else 7 - rank
            Image(
                painter = painterResource(piece.drawableRes()),
                contentDescription = null,
                modifier = Modifier
                    .zIndex(1f)
                    .size(sqSize)
                    .graphicsLayer {
                        translationX = sqPx * col
                        translationY = sqPx * row
                    }
                    .padding(sqSize * 0.055f)
            )
        }

        for (i in 0..7) {
            val fileLabel = if (flipped) ('h' - i).toString() else ('a' + i).toString()
            val rankLabel = if (flipped) (1 + i).toString() else (8 - i).toString()
            val bottomSquareIsLight = if (flipped) (7 - i) % 2 == 1 else i % 2 == 0
            val leftSquareIsLight = if (flipped) (7 + i) % 2 == 1 else (7 - i) % 2 == 1

            Text(
                text = rankLabel,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = if (leftSquareIsLight) palette.darkSquare else palette.lightSquare,
                modifier = Modifier
                    .zIndex(2f)
                    .align(Alignment.TopStart)
                    .padding(start = 3.dp, top = (sqSize * i) + 2.dp)
            )
            Text(
                text = fileLabel,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = if (bottomSquareIsLight) palette.darkSquare else palette.lightSquare,
                modifier = Modifier
                    .zIndex(2f)
                    .align(Alignment.BottomStart)
                    .padding(start = (sqSize * (i + 1)) - 8.dp, bottom = 1.dp)
            )
        }
    }
}

private fun DrawScope.drawMoveArrow(
    fromSq: Int,
    toSq: Int,
    flipped: Boolean,
    cellPx: Float,
    color: Color
) {
    val ff = Square.file(fromSq)
    val fr = Square.rank(fromSq)
    val tf = Square.file(toSq)
    val tr = Square.rank(toSq)

    val fc = if (flipped) 7 - ff else ff
    val fRow = if (flipped) fr else 7 - fr
    val tc = if (flipped) 7 - tf else tf
    val tRow = if (flipped) tr else 7 - tr

    val start = Offset((fc + 0.5f) * cellPx, (fRow + 0.5f) * cellPx)
    val end = Offset((tc + 0.5f) * cellPx, (tRow + 0.5f) * cellPx)
    val dx = end.x - start.x
    val dy = end.y - start.y
    val angle = atan2(dy, dx)
    val headLength = cellPx * 0.34f
    val headHalfWidth = cellPx * 0.22f

    val lineEnd = Offset(
        end.x - cos(angle) * (headLength * 0.72f),
        end.y - sin(angle) * (headLength * 0.72f)
    )
    drawLine(
        color = color,
        start = start,
        end = lineEnd,
        strokeWidth = cellPx * 0.14f,
        cap = StrokeCap.Round
    )
    val path = Path().apply {
        moveTo(end.x, end.y)
        lineTo(
            end.x - headLength * cos(angle) + headHalfWidth * sin(angle),
            end.y - headLength * sin(angle) - headHalfWidth * cos(angle)
        )
        lineTo(
            end.x - headLength * cos(angle) - headHalfWidth * sin(angle),
            end.y - headLength * sin(angle) + headHalfWidth * cos(angle)
        )
        close()
    }
    drawPath(path, color = color)
}
