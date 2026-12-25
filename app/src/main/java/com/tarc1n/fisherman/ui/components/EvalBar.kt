package com.tarc1n.fisherman.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tarc1n.fisherman.data.EngineEval

/**
 * Spring-animated horizontal evaluation bar showing Stockfish's White-perspective eval.
 */
@Composable
fun EvalBar(
    eval: EngineEval,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    animate: Boolean = true
) {
    val targetFraction = eval.toBarFraction()
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "evalFraction"
    )
    val barFraction = if (animate) animatedFraction else targetFraction
    val whiteAhead = targetFraction >= 0.5f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(24.dp)
            .clip(shape)
            .background(Color(0xFF232528))
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(barFraction)
                .background(Color(0xFFF3F4F0))
        )

        Text(
            text = eval.formatDisplay(),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.sp
            ),
            color = if (whiteAhead) Color(0xFF1A1D1B) else Color(0xFFF3F4F0),
            modifier = Modifier
                .align(if (whiteAhead) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = 10.dp)
        )
    }
}
