package com.tarc1n.fisherman.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tarc1n.fisherman.chess.ChessBoard
import com.tarc1n.fisherman.chess.FenValidationError
import com.tarc1n.fisherman.chess.Piece
import com.tarc1n.fisherman.chess.PieceColor
import com.tarc1n.fisherman.chess.PieceType
import com.tarc1n.fisherman.chess.Square
import com.tarc1n.fisherman.data.BoardThemeId
import com.tarc1n.fisherman.ui.components.AppIcons
import com.tarc1n.fisherman.ui.components.EditableChessBoard
import com.tarc1n.fisherman.ui.components.confirm
import com.tarc1n.fisherman.ui.components.drawableRes
import com.tarc1n.fisherman.ui.components.reject
import com.tarc1n.fisherman.ui.components.tap
import com.tarc1n.fisherman.ui.components.toggle
import com.tarc1n.fisherman.ui.i18n.LocalAppStrings

private val WHITE_PALETTE = listOf(
    Piece(PieceColor.WHITE, PieceType.KING),
    Piece(PieceColor.WHITE, PieceType.QUEEN),
    Piece(PieceColor.WHITE, PieceType.ROOK),
    Piece(PieceColor.WHITE, PieceType.BISHOP),
    Piece(PieceColor.WHITE, PieceType.KNIGHT),
    Piece(PieceColor.WHITE, PieceType.PAWN)
)

private val BLACK_PALETTE = listOf(
    Piece(PieceColor.BLACK, PieceType.KING),
    Piece(PieceColor.BLACK, PieceType.QUEEN),
    Piece(PieceColor.BLACK, PieceType.ROOK),
    Piece(PieceColor.BLACK, PieceType.BISHOP),
    Piece(PieceColor.BLACK, PieceType.KNIGHT),
    Piece(PieceColor.BLACK, PieceType.PAWN)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoardEditorScreen(
    initialFen: String,
    initialLowConfidenceSquares: Set<Int> = emptySet(),
    isFromScan: Boolean = false,
    initialFlipped: Boolean = false,
    boardTheme: BoardThemeId,
    onBack: () -> Unit,
    onOpenCoach: (fen: String) -> Unit
) {
    val strings = LocalAppStrings.current
    val cs = strings.coach
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val startBoard = remember(initialFen) {
        ChessBoard.parseFlexibleFen(initialFen) ?: ChessBoard.fromFen(ChessBoard.STARTING_FEN)
    }

    var squares by remember(initialFen) { mutableStateOf(startBoard.boardSnapshot()) }
    var sideToMove by remember(initialFen) { mutableStateOf(startBoard.sideToMove) }
    var castleWK by remember(initialFen) { mutableStateOf(startBoard.castleWK) }
    var castleWQ by remember(initialFen) { mutableStateOf(startBoard.castleWQ) }
    var castleBK by remember(initialFen) { mutableStateOf(startBoard.castleBK) }
    var castleBQ by remember(initialFen) { mutableStateOf(startBoard.castleBQ) }
    var lowConfSquares by remember(initialFen, initialLowConfidenceSquares) {
        mutableStateOf(initialLowConfidenceSquares)
    }
    var selectedPiece by remember { mutableStateOf<Piece?>(Piece(PieceColor.WHITE, PieceType.PAWN)) }
    var flipped by remember(initialFen, initialFlipped) { mutableStateOf(initialFlipped) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var feedbackIsError by remember { mutableStateOf(false) }

    val validation = remember(squares, sideToMove) {
        ChessBoard.validatePosition(squares, sideToMove)
    }

    val currentFen = remember(squares, sideToMove, castleWK, castleWQ, castleBK, castleBQ) {
        ChessBoard.buildFen(squares, sideToMove, castleWK, castleWQ, castleBK, castleBQ)
    }

    val validationMessage = when (validation.error) {
        FenValidationError.MISSING_WHITE_KING -> cs.fenErrMissingWhiteKing
        FenValidationError.MISSING_BLACK_KING -> cs.fenErrMissingBlackKing
        FenValidationError.MULTIPLE_WHITE_KINGS -> cs.fenErrMultipleWhiteKings
        FenValidationError.MULTIPLE_BLACK_KINGS -> cs.fenErrMultipleBlackKings
        FenValidationError.PAWN_ON_BACK_RANK -> cs.fenErrPawnBackRank
        FenValidationError.TOO_MANY_PAWNS -> cs.fenErrTooManyPawns
        FenValidationError.TOO_MANY_PIECES -> cs.fenErrTooManyPieces
        FenValidationError.OPPONENT_IN_CHECK -> cs.fenErrOpponentInCheck
        FenValidationError.INVALID_FORMAT -> cs.fenErrInvalidFormat
        null -> null
    }

    fun applyBoard(board: ChessBoard) {
        squares = board.boardSnapshot()
        sideToMove = board.sideToMove
        castleWK = board.castleWK
        castleWQ = board.castleWQ
        castleBK = board.castleBK
        castleBQ = board.castleBQ
        lowConfSquares = emptySet()
        feedbackMessage = null
        feedbackIsError = false
    }

    fun onSquareAction(sq: Int, isToggleTap: Boolean) {
        val next = squares.toMutableList()
        next[sq] = when {
            selectedPiece == null -> null
            isToggleTap && next[sq] == selectedPiece -> null
            else -> selectedPiece
        }
        squares = next
        if (sq in lowConfSquares) {
            lowConfSquares = lowConfSquares - sq
        }
        feedbackMessage = null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (isFromScan) strings.vision.confirmBoardTitle else cs.boardEditorTitle
                        )
                        if (isFromScan) {
                            Text(
                                text = strings.vision.confirmBoardSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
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

            val boardSection: @Composable (Modifier) -> Unit = { mod ->
                EditableChessBoard(
                    squares = squares,
                    selectedPiece = selectedPiece,
                    flipped = flipped,
                    boardTheme = boardTheme,
                    lowConfidenceSquares = lowConfSquares,
                    onSquareAction = ::onSquareAction,
                    modifier = mod
                )
            }

            val controlsSection: @Composable (Modifier) -> Unit = { mod ->
                Column(
                    modifier = mod,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                haptic.toggle(!flipped)
                                flipped = !flipped
                            },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(AppIcons.FlipCameraAndroid, null, Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.flipBoard,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                haptic.tap()
                                val rotated = rotateSquares90Cw(squares)
                                squares = rotated
                                lowConfSquares = lowConfSquares.map { rotateSquareIndex90Cw(it) }.toSet()
                                val wk = Piece(PieceColor.WHITE, PieceType.KING)
                                val wr = Piece(PieceColor.WHITE, PieceType.ROOK)
                                val bk = Piece(PieceColor.BLACK, PieceType.KING)
                                val br = Piece(PieceColor.BLACK, PieceType.ROOK)
                                if (castleWK && (rotated[Square.of(4, 0)] != wk || rotated[Square.of(7, 0)] != wr)) {
                                    castleWK = false
                                }
                                if (castleWQ && (rotated[Square.of(4, 0)] != wk || rotated[Square.of(0, 0)] != wr)) {
                                    castleWQ = false
                                }
                                if (castleBK && (rotated[Square.of(4, 7)] != bk || rotated[Square.of(7, 7)] != br)) {
                                    castleBK = false
                                }
                                if (castleBQ && (rotated[Square.of(4, 7)] != bk || rotated[Square.of(0, 7)] != br)) {
                                    castleBQ = false
                                }
                                feedbackMessage = null
                            },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(AppIcons.RotateRight, null, Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = cs.rotateBoardLabel,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (lowConfSquares.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFFFFF3CD),
                            contentColor = Color(0xFF5C4200),
                            border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.ErrorOutline,
                                    contentDescription = null,
                                    tint = Color(0xFFD97706),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = cs.lowConfidenceBanner,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }

                    // Piece palette
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PaletteRow(
                                pieces = WHITE_PALETTE,
                                selectedPiece = selectedPiece,
                                onSelect = {
                                    haptic.tap()
                                    selectedPiece = it
                                }
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BLACK_PALETTE.forEach { piece ->
                                    PalettePieceButton(
                                        piece = piece,
                                        selected = selectedPiece == piece,
                                        onClick = {
                                            haptic.tap()
                                            selectedPiece = piece
                                        }
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selectedPiece == null) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    border = if (selectedPiece == null) {
                                        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                                    } else {
                                        null
                                    },
                                    modifier = Modifier
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            haptic.tap()
                                            selectedPiece = null
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Backspace,
                                            contentDescription = cs.eraserLabel,
                                            tint = if (selectedPiece == null) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = cs.eraserLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Position settings
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = cs.sideToMoveLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SegmentedButton(
                                    selected = sideToMove == PieceColor.WHITE,
                                    onClick = {
                                        haptic.toggle(true)
                                        sideToMove = PieceColor.WHITE
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                                ) { Text(cs.whiteLabel) }
                                SegmentedButton(
                                    selected = sideToMove == PieceColor.BLACK,
                                    onClick = {
                                        haptic.toggle(false)
                                        sideToMove = PieceColor.BLACK
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                                ) { Text(cs.blackLabel) }
                            }

                            Text(
                                text = cs.castlingRightsLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilterChip(
                                    selected = castleWK,
                                    onClick = {
                                        haptic.toggle(!castleWK)
                                        castleWK = !castleWK
                                    },
                                    label = { Text("W O-O") }
                                )
                                FilterChip(
                                    selected = castleWQ,
                                    onClick = {
                                        haptic.toggle(!castleWQ)
                                        castleWQ = !castleWQ
                                    },
                                    label = { Text("W O-O-O") }
                                )
                                FilterChip(
                                    selected = castleBK,
                                    onClick = {
                                        haptic.toggle(!castleBK)
                                        castleBK = !castleBK
                                    },
                                    label = { Text("B O-O") }
                                )
                                FilterChip(
                                    selected = castleBQ,
                                    onClick = {
                                        haptic.toggle(!castleBQ)
                                        castleBQ = !castleBQ
                                    },
                                    label = { Text("B O-O-O") }
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                AssistChip(
                                    onClick = {
                                        haptic.tap()
                                        applyBoard(ChessBoard.fromFen(ChessBoard.STARTING_FEN))
                                    },
                                    label = { Text(cs.startPositionLabel) },
                                    leadingIcon = { Icon(AppIcons.RestartAlt, null, Modifier.size(16.dp)) }
                                )
                                AssistChip(
                                    onClick = {
                                        haptic.tap()
                                        applyBoard(ChessBoard.fromFen(ChessBoard.EMPTY_FEN))
                                    },
                                    label = { Text(cs.clearBoardLabel) },
                                    leadingIcon = { Icon(AppIcons.DeleteOutline, null, Modifier.size(16.dp)) }
                                )
                                AssistChip(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val pasted = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                        val parsed = ChessBoard.parseFlexibleFen(pasted)
                                        if (parsed != null) {
                                            haptic.confirm()
                                            applyBoard(parsed)
                                        } else {
                                            haptic.reject()
                                            feedbackMessage = cs.invalidFenError
                                            feedbackIsError = true
                                        }
                                    },
                                    label = { Text(cs.pasteFenLabel) },
                                    leadingIcon = { Icon(AppIcons.ContentPaste, null, Modifier.size(16.dp)) }
                                )
                                AssistChip(
                                    onClick = {
                                        haptic.tap()
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("FEN", currentFen))
                                        feedbackMessage = cs.fenCopiedLabel
                                        feedbackIsError = false
                                    },
                                    label = { Text(cs.copyFenLabel) },
                                    leadingIcon = { Icon(AppIcons.ContentCopy, null, Modifier.size(16.dp)) }
                                )
                            }

                            if (feedbackMessage != null) {
                                Text(
                                    text = feedbackMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (feedbackIsError) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                )
                            }
                        }
                    }

                    if (validationMessage != null) {
                        Text(
                            text = validationMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }

                    Button(
                        onClick = {
                            haptic.confirm()
                            onOpenCoach(currentFen)
                        },
                        enabled = validation.isValid,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Icon(AppIcons.ArrowTrend, null, Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(cs.openCoachModeBtn, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }

            if (isTabletLandscape) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .navigationBarsPadding(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        boardSection(Modifier.fillMaxHeight().widthIn(max = 580.dp))
                    }
                    controlsSection(
                        Modifier
                            .weight(1f)
                            .widthIn(max = 520.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 12.dp)
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .navigationBarsPadding()
                        .padding(bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    boardSection(Modifier.fillMaxWidth().widthIn(max = 520.dp))
                    controlsSection(Modifier.fillMaxWidth().widthIn(max = 520.dp))
                }
            }
        }
    }
}

@Composable
private fun PaletteRow(
    pieces: List<Piece>,
    selectedPiece: Piece?,
    onSelect: (Piece) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        pieces.forEach { piece ->
            PalettePieceButton(
                piece = piece,
                selected = selectedPiece == piece,
                onClick = { onSelect(piece) }
            )
        }
    }
}

@Composable
private fun PalettePieceButton(
    piece: Piece,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(5.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = Color.Transparent,
            shape = RoundedCornerShape(10.dp),
            border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
            modifier = Modifier.fillMaxSize()
        ) {
            Image(
                painter = painterResource(piece.drawableRes()),
                contentDescription = piece.toFenChar().toString(),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(2.dp)
            )
        }
    }
}

internal fun rotateSquareIndex90Cw(sq: Int): Int {
    val file = sq % 8
    val rank = sq / 8
    return Square.of(rank, 7 - file)
}

internal fun rotateSquares90Cw(squares: List<Piece?>): List<Piece?> {
    val out = MutableList<Piece?>(64) { null }
    for (sq in 0 until minOf(64, squares.size)) {
        out[rotateSquareIndex90Cw(sq)] = squares[sq]
    }
    return out
}
