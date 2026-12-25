package com.tarc1n.fisherman.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.tarc1n.fisherman.data.AnalyzedMove
import com.tarc1n.fisherman.data.MoveClassification

/**
 * Semantic haptic feedback helpers mapped to Material / Compose tactile constants.
 */
fun HapticFeedback.tap() = performHapticFeedback(HapticFeedbackType.ContextClick)

fun HapticFeedback.confirm() = performHapticFeedback(HapticFeedbackType.Confirm)

fun HapticFeedback.reject() = performHapticFeedback(HapticFeedbackType.Reject)

fun HapticFeedback.toggle(selected: Boolean = true) =
    performHapticFeedback(if (selected) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)

fun HapticFeedback.tick() = performHapticFeedback(HapticFeedbackType.SegmentTick)

fun HapticFeedback.lightTick() = performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)

fun HapticFeedback.thresholdCross() =
    performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)

fun HapticFeedback.gestureEnd() = performHapticFeedback(HapticFeedbackType.GestureEnd)

fun HapticFeedback.chessMove(move: AnalyzedMove?) {
    val type = when {
        move == null -> HapticFeedbackType.SegmentTick
        move.isCheckmate -> HapticFeedbackType.Confirm
        move.classification == MoveClassification.BLUNDER -> HapticFeedbackType.Reject
        move.isCheck || move.isCapture || move.classification == MoveClassification.MISTAKE ->
            HapticFeedbackType.ContextClick
        else -> HapticFeedbackType.SegmentFrequentTick
    }
    performHapticFeedback(type)
}
