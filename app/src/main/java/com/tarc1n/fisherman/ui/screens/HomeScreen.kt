package com.tarc1n.fisherman.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tarc1n.fisherman.R
import com.tarc1n.fisherman.data.AccuracyFlavor
import com.tarc1n.fisherman.data.AnalyzedGame
import com.tarc1n.fisherman.data.AppLanguage
import com.tarc1n.fisherman.data.MoveClassification
import com.tarc1n.fisherman.ui.MainTab
import com.tarc1n.fisherman.ui.components.AppIcons
import com.tarc1n.fisherman.ui.components.confirm
import com.tarc1n.fisherman.ui.components.reject
import com.tarc1n.fisherman.ui.components.tap
import com.tarc1n.fisherman.ui.components.toggle
import com.tarc1n.fisherman.ui.i18n.LocalAppStrings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    games: List<AnalyzedGame>,
    gamesLoaded: Boolean = true,
    accuracyFlavor: AccuracyFlavor = AccuracyFlavor.LICHESS,
    activeTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    onImportClick: () -> Unit,
    onOpenGame: (String) -> Unit,
    onDeleteGame: (String) -> Unit,
    settingsContent: @Composable (PaddingValues) -> Unit
) {
    val strings = LocalAppStrings.current

    Scaffold { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "mainTabSwap",
                modifier = Modifier.fillMaxSize()
            ) { tab ->
                when (tab) {
                    MainTab.HISTORY -> {
                        if (games.isEmpty() && !gamesLoaded) {
                            Box(modifier = Modifier.fillMaxSize())
                        } else if (games.isEmpty()) {
                            EmptyLibraryHero(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 24.dp)
                                    .padding(bottom = 104.dp)
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 8.dp,
                                    bottom = 112.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(games, key = { it.id }) { game ->
                                    GameHistoryCard(
                                        game = game,
                                        accuracyFlavor = accuracyFlavor,
                                        onClick = { onOpenGame(game.id) },
                                        onDelete = { onDeleteGame(game.id) },
                                        modifier = Modifier.widthIn(max = 680.dp)
                                    )
                                }
                            }
                        }
                    }

                    MainTab.SETTINGS -> {
                        settingsContent(
                            PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = 112.dp
                            )
                        )
                    }
                }
            }

            // Subtle bottom fade scrim so scrolling content dissolves cleanly behind the button group
            val bgColor = MaterialTheme.colorScheme.background
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.38f to bgColor.copy(alpha = 0.88f),
                            1f to bgColor
                        )
                    )
                    .navigationBarsPadding()
                    .padding(top = 24.dp, bottom = 16.dp, start = 20.dp, end = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                MainMenuButtonGroup(
                    activeTab = activeTab,
                    onHistoryClick = { onSelectTab(MainTab.HISTORY) },
                    onAnalyzeClick = onImportClick,
                    onSettingsClick = { onSelectTab(MainTab.SETTINGS) }
                )
            }
        }
    }
}

@Composable
private fun MainMenuButtonGroup(
    activeTab: MainTab,
    onHistoryClick: () -> Unit,
    onAnalyzeClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    val historyInteraction = remember { MutableInteractionSource() }
    val analyzeInteraction = remember { MutableInteractionSource() }
    val settingsInteraction = remember { MutableInteractionSource() }

    ButtonGroup(
        overflowIndicator = { menuState ->
            ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
        },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        customItem(
            buttonGroupContent = {
                SideCapsuleButton(
                    icon = AppIcons.History,
                    contentDescription = strings.historyLabel,
                    selected = activeTab == MainTab.HISTORY,
                    onClick = {
                        haptic.toggle(true)
                        onHistoryClick()
                    },
                    interactionSource = historyInteraction,
                    modifier = Modifier.animateWidth(historyInteraction)
                )
            },
            menuContent = {}
        )

        customItem(
            buttonGroupContent = {
                Button(
                    onClick = {
                        haptic.confirm()
                        onAnalyzeClick()
                    },
                    shape = RoundedCornerShape(50),
                    interactionSource = analyzeInteraction,
                    contentPadding = PaddingValues(horizontal = 34.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .animateWidth(analyzeInteraction)
                        .height(64.dp)
                        .widthIn(min = 176.dp)
                ) {
                    Text(
                        text = strings.analyzeShort,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            },
            menuContent = {}
        )

        customItem(
            buttonGroupContent = {
                SideCapsuleButton(
                    icon = Icons.Rounded.Settings,
                    contentDescription = strings.settings,
                    selected = activeTab == MainTab.SETTINGS,
                    onClick = {
                        haptic.toggle(true)
                        onSettingsClick()
                    },
                    interactionSource = settingsInteraction,
                    modifier = Modifier.animateWidth(settingsInteraction)
                )
            },
            menuContent = {}
        )
    }
}

@Composable
private fun SideCapsuleButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    OutlinedIconButton(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        interactionSource = interactionSource,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        colors = IconButtonDefaults.outlinedIconButtonColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        modifier = modifier.size(width = 50.dp, height = 64.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun EmptyLibraryHero(
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(116.dp)
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.ic_fisherman_logo),
                contentDescription = null,
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onPrimaryContainer),
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = strings.emptyHeroTitle,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = strings.emptyHeroSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 520.dp)
        )
    }
}

@Composable
private fun GameHistoryCard(
    game: AnalyzedGame,
    accuracyFlavor: AccuracyFlavor = AccuracyFlavor.LICHESS,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    val whiteBlunders = game.countByClassification(true, MoveClassification.BLUNDER)
    val blackBlunders = game.countByClassification(false, MoveClassification.BLUNDER)
    val totalBlunders = whiteBlunders + blackBlunders
    val totalBest = game.moves.count {
        it.classification == MoveClassification.BEST || it.classification == MoveClassification.GREAT
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable {
                haptic.tap()
                onClick()
            },
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = game.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val shortDate = remember(game.analyzedAtMillis, strings.language) {
                        val locale = if (strings.language == AppLanguage.TURKISH) {
                            Locale.forLanguageTag("tr-TR")
                        } else {
                            Locale.US
                        }
                        val pattern = if (strings.language == AppLanguage.TURKISH) "d MMMM" else "MMMM d"
                        SimpleDateFormat(pattern, locale).format(Date(game.analyzedAtMillis))
                    }
                    val openingLabel = remember(game.opening, game.rawPgn) {
                        game.displayOpening()
                    }
                    Text(
                        text = listOfNotNull(
                            strings.movesCount(game.moves.size),
                            openingLabel.takeIf { it.isNotBlank() },
                            shortDate.takeIf { it.isNotBlank() }
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = game.result,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                IconButton(
                    onClick = {
                        haptic.reject()
                        onDelete()
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.DeleteOutline,
                        contentDescription = strings.deleteGame,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AccuracyBadge(value = game.accuracyFor(true, accuracyFlavor), isLight = true)
                AccuracyBadge(value = game.accuracyFor(false, accuracyFlavor), isLight = false)
                Spacer(modifier = Modifier.weight(1f))
                if (totalBlunders > 0) {
                    MetricChip(
                        text = "$totalBlunders ??",
                        bg = Color(0xFFFCDADC),
                        fg = Color(0xFF7D1120)
                    )
                }
                MetricChip(
                    text = "$totalBest ★",
                    bg = Color(0xFFD6F3E5),
                    fg = Color(0xFF0A472D)
                )
                if (game.hasAiCommentary()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.AutoAwesome,
                            contentDescription = strings.aiChip,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccuracyBadge(value: Double, isLight: Boolean) {
    val dotColor = if (isLight) Color(0xFFF4F5F2) else Color(0xFF1E2221)
    val dotBorder = if (isLight) Color(0xFF8C918E) else Color(0xFFB5BAB7)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(dotColor)
                .border(width = 1.dp, color = dotBorder, shape = CircleShape)
        )
        Text(
            text = String.format(Locale.US, "%.0f%%", value),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun MetricChip(text: String, bg: Color, fg: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = fg,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}
