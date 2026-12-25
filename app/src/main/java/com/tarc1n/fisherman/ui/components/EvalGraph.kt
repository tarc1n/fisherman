package com.tarc1n.fisherman.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.tarc1n.fisherman.data.AnalyzedMove
import com.tarc1n.fisherman.data.MoveClassification
import kotlin.math.roundToInt

/**
 * Scrubbable Material 3 Expressive evaluation curve across all plies.
 * Highlights blunders and mistakes with colored dots so users can jump straight to turning points.
 */
@Composable
fun EvalGraph(
    moves: List<AnalyzedMove>,
    currentPly: Int,
    onSelectPly: (Int) -> Unit,
    onScrubbingChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val bgColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val midLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val cursorColor = MaterialTheme.colorScheme.tertiary
    val currentOnSelectPly by rememberUpdatedState(onSelectPly)
    val currentOnScrubbingChange by rememberUpdatedState(onScrubbingChange)

    val totalPoints = moves.size + 1

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .pointerInput(totalPoints) {
                detectTapGestures { offset ->
                    if (totalPoints > 1) {
                        val ratio = (offset.x / size.width).coerceIn(0f, 1f)
                        currentOnSelectPly((ratio * (totalPoints - 1)).roundToInt())
                    }
                }
            }
            .pointerInput(totalPoints) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        currentOnScrubbingChange(true)
                        if (totalPoints > 1) {
                            val ratio = (offset.x / size.width).coerceIn(0f, 1f)
                            currentOnSelectPly((ratio * (totalPoints - 1)).roundToInt())
                        }
                    },
                    onDragEnd = { currentOnScrubbingChange(false) },
                    onDragCancel = { currentOnScrubbingChange(false) }
                ) { change, _ ->
                    change.consume()
                    if (totalPoints > 1) {
                        val ratio = (change.position.x / size.width).coerceIn(0f, 1f)
                        currentOnSelectPly((ratio * (totalPoints - 1)).roundToInt())
                    }
                }
            }
    ) {
        if (moves.isEmpty()) return@Canvas
        val w = size.width
        val h = size.height
        val padY = 6.dp.toPx()
        val usableH = h - padY * 2f

        // 0.0 equal center line
        drawLine(
            color = midLineColor,
            start = Offset(0f, h / 2f),
            end = Offset(w, h / 2f),
            strokeWidth = 1.dp.toPx()
        )

        val fractions = buildList {
            add(moves.first().evalBefore.toBarFraction())
            for (m in moves) add(m.evalAfter.toBarFraction())
        }

        val stepX = if (fractions.size > 1) w / (fractions.size - 1) else w
        val linePath = Path()
        val fillPath = Path()

        fractions.forEachIndexed { idx, frac ->
            val x = idx * stepX
            val y = padY + (1f - frac) * usableH
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        drawPath(path = fillPath, color = lineColor.copy(alpha = 0.22f))
        drawPath(path = linePath, color = lineColor, style = Stroke(width = 2.dp.toPx()))

        // Critical move markers (Blunder / Mistake)
        moves.forEach { move ->
            if (move.classification == MoveClassification.BLUNDER ||
                move.classification == MoveClassification.MISTAKE
            ) {
                val x = move.ply * stepX
                val y = padY + (1f - move.evalAfter.toBarFraction()) * usableH
                val dotColor = if (move.classification == MoveClassification.BLUNDER) {
                    Color(0xFFCC2E3C)
                } else {
                    Color(0xFFD9641F)
                }
                drawCircle(color = dotColor, radius = 3.5.dp.toPx(), center = Offset(x, y))
            }
        }

        // Current ply indicator
        val clampedPly = currentPly.coerceIn(0, fractions.lastIndex)
        val curX = clampedPly * stepX
        val curY = padY + (1f - fractions[clampedPly]) * usableH
        drawLine(
            color = cursorColor.copy(alpha = 0.7f),
            start = Offset(curX, 0f),
            end = Offset(curX, h),
            strokeWidth = 1.5.dp.toPx()
        )
        drawCircle(color = Color.White, radius = 5.5.dp.toPx(), center = Offset(curX, curY))
        drawCircle(color = cursorColor, radius = 3.8.dp.toPx(), center = Offset(curX, curY))
    }
}
