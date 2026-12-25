package com.tarc1n.fisherman.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tarc1n.fisherman.data.AnalyzedMove
import com.tarc1n.fisherman.ui.i18n.LocalAppStrings

/**
 * Expressive move commentary card showing move grade badge, eval delta,
 * best-move suggestion chip, and Gemini's separated commentary for this ply.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoveCommentaryCard(
    move: AnalyzedMove?,
    gameSummary: String,
    hasAiCommentary: Boolean,
    onGenerateAiClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        val current = move
        if (current == null) {
            Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = AppIcons.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.gameOverview,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = gameSummary.ifBlank { strings.overviewPlaceholder },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!hasAiCommentary) {
                        Spacer(modifier = Modifier.height(12.dp))
                        FilledTonalButton(onClick = {
                            haptic.confirm()
                            onGenerateAiClick()
                        }) {
                            Icon(
                                imageVector = AppIcons.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.generateAiCommentary)
                        }
                    }
                }
            } else {
                val vis = current.classification.visual()
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ExpressiveGradeBadge(
                                classification = current.classification,
                                size = 34.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = current.moveLabel(),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = strings.classificationName(current.classification),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = vis.color,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Eval delta pill
                        Text(
                            text = "${current.evalBefore.formatDisplay()} → ${current.evalAfter.formatDisplay()}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    if (current.classification.isCritical && current.bestMoveSan.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${strings.bestPrefix}: ${current.bestMoveSan}",
                                style = MaterialTheme.typography.labelMedium,
                                color = vis.onContainerColor,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(vis.containerColor)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                            if (current.bestLineSan.size > 1) {
                                Text(
                                    text = current.bestLineSan.take(4).joinToString(" "),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    val commentary = current.aiCommentary
                    if (commentary.isNotBlank()) {
                        Text(
                            text = commentary,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    } else if (!hasAiCommentary) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = strings.noAiCommentaryYet,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FilledTonalButton(onClick = {
                                haptic.confirm()
                                onGenerateAiClick()
                            }) {
                                Icon(
                                    imageVector = AppIcons.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.generateAiCommentary)
                            }
                        }
                    } else {
                        Text(
                            text = strings.noNoteForMove,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
