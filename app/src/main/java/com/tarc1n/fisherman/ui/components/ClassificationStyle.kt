package com.tarc1n.fisherman.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.RoundedPolygon
import com.tarc1n.fisherman.data.MoveClassification

data class ClassificationVisual(
    val color: Color,
    val onColor: Color,
    val containerColor: Color,
    val onContainerColor: Color,
    val polygon: RoundedPolygon
)

fun MoveClassification.visual(): ClassificationVisual = when (this) {
    MoveClassification.BOOK -> ClassificationVisual(
        color = Color(0xFF9C7248),
        onColor = Color.White,
        containerColor = Color(0xFFF3E7DA),
        onContainerColor = Color(0xFF4F341A),
        polygon = MaterialShapes.Cookie9Sided
    )
    MoveClassification.BEST -> ClassificationVisual(
        color = Color(0xFF21875E),
        onColor = Color.White,
        containerColor = Color(0xFFD6F3E5),
        onContainerColor = Color(0xFF0A3B26),
        polygon = MaterialShapes.SoftBurst
    )
    MoveClassification.GREAT -> ClassificationVisual(
        color = Color(0xFF0E7C86),
        onColor = Color.White,
        containerColor = Color(0xFFCFF2F5),
        onContainerColor = Color(0xFF05383D),
        polygon = MaterialShapes.Sunny
    )
    MoveClassification.EXCELLENT -> ClassificationVisual(
        color = Color(0xFF3E9142),
        onColor = Color.White,
        containerColor = Color(0xFFDCF2DC),
        onContainerColor = Color(0xFF143D16),
        polygon = MaterialShapes.Clover4Leaf
    )
    MoveClassification.GOOD -> ClassificationVisual(
        color = Color(0xFF6B846B),
        onColor = Color.White,
        containerColor = Color(0xFFE6ECE6),
        onContainerColor = Color(0xFF283628),
        polygon = MaterialShapes.Cookie6Sided
    )
    MoveClassification.INACCURACY -> ClassificationVisual(
        color = Color(0xFFC58B13),
        onColor = Color.White,
        containerColor = Color(0xFFFDF1CE),
        onContainerColor = Color(0xFF4A3100),
        polygon = MaterialShapes.Gem
    )
    MoveClassification.MISTAKE -> ClassificationVisual(
        color = Color(0xFFD9641F),
        onColor = Color.White,
        containerColor = Color(0xFFFDE3D2),
        onContainerColor = Color(0xFF561F00),
        polygon = MaterialShapes.Pill
    )
    MoveClassification.BLUNDER -> ClassificationVisual(
        color = Color(0xFFCC2E3C),
        onColor = Color.White,
        containerColor = Color(0xFFFCDADC),
        onContainerColor = Color(0xFF570812),
        polygon = MaterialShapes.Burst
    )
}

@Composable
fun ExpressiveGradeBadge(
    classification: MoveClassification,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    val vis = classification.visual()
    val fontSize = when {
        size <= 20.dp -> 8.sp
        size <= 28.dp -> 10.sp
        else -> 13.sp
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(vis.polygon.toShape())
            .background(vis.color),
        contentAlignment = Alignment.Center
    ) {
        when (classification) {
            MoveClassification.BEST -> Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = classification.displayName,
                tint = vis.onColor,
                modifier = Modifier.size(size * 0.62f)
            )
            MoveClassification.EXCELLENT -> Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = classification.displayName,
                tint = vis.onColor,
                modifier = Modifier.size(size * 0.62f)
            )
            MoveClassification.GOOD -> Icon(
                imageVector = AppIcons.RadioButtonUnchecked,
                contentDescription = classification.displayName,
                tint = vis.onColor,
                modifier = Modifier.size(size * 0.50f)
            )
            else -> Text(
                text = classification.badge,
                style = TextStyle(
                    color = vis.onColor,
                    fontSize = fontSize,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    lineHeight = fontSize,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    lineHeightStyle = LineHeightStyle(
                        alignment = LineHeightStyle.Alignment.Center,
                        trim = LineHeightStyle.Trim.Both
                    )
                ),
                maxLines = 1
            )
        }
    }
}
