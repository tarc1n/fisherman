package com.tarc1n.fisherman.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.tarc1n.fisherman.data.BoardThemeId

private val LightColors = lightColorScheme(
    primary = Color(0xFF1D5B4E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFA7F1DB),
    onPrimaryContainer = Color(0xFF00211A),
    secondary = Color(0xFF4B635B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCDE9DE),
    onSecondaryContainer = Color(0xFF072019),
    tertiary = Color(0xFF8F4E1E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDCC7),
    onTertiaryContainer = Color(0xFF311300),
    background = Color(0xFFF6F7F4),
    onBackground = Color(0xFF171D1B),
    surface = Color(0xFFF6F7F4),
    onSurface = Color(0xFF171D1B),
    surfaceVariant = Color(0xFFDBE5DF),
    onSurfaceVariant = Color(0xFF3F4945),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F2EE),
    surfaceContainer = Color(0xFFEAEDE8),
    surfaceContainerHigh = Color(0xFFE4E7E2),
    surfaceContainerHighest = Color(0xFFDFE2DC)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8CD5BF),
    onPrimary = Color(0xFF00382E),
    primaryContainer = Color(0xFF005144),
    onPrimaryContainer = Color(0xFFA7F1DB),
    secondary = Color(0xFFB2CCC2),
    onSecondary = Color(0xFF1D352E),
    secondaryContainer = Color(0xFF344C44),
    onSecondaryContainer = Color(0xFFCDE9DE),
    tertiary = Color(0xFFFFB787),
    onTertiary = Color(0xFF512400),
    tertiaryContainer = Color(0xFF723707),
    onTertiaryContainer = Color(0xFFFFDCC7),
    background = Color(0xFF0F1513),
    onBackground = Color(0xFFDEE4E0),
    surface = Color(0xFF0F1513),
    onSurface = Color(0xFFDEE4E0),
    surfaceVariant = Color(0xFF3F4945),
    onSurfaceVariant = Color(0xFFBFC9C3),
    surfaceContainerLowest = Color(0xFF0A0F0D),
    surfaceContainerLow = Color(0xFF171D1B),
    surfaceContainer = Color(0xFF1B211F),
    surfaceContainerHigh = Color(0xFF262C29),
    surfaceContainerHighest = Color(0xFF303633)
)

data class BoardPalette(
    val lightSquare: Color,
    val darkSquare: Color,
    val highlightLight: Color,
    val highlightDark: Color,
    val arrowColor: Color
)

fun BoardThemeId.palette(): BoardPalette = when (this) {
    BoardThemeId.EMERALD -> BoardPalette(
        lightSquare = Color(0xFFEEEED2),
        darkSquare = Color(0xFF6B945E),
        highlightLight = Color(0xFFF6F28D),
        highlightDark = Color(0xFFB8C94F),
        arrowColor = Color(0xD910B981)
    )
    BoardThemeId.WALNUT -> BoardPalette(
        lightSquare = Color(0xFFF0D9B5),
        darkSquare = Color(0xFFB58863),
        highlightLight = Color(0xFFF7E48E),
        highlightDark = Color(0xFFC9A648),
        arrowColor = Color(0xD914B8A6)
    )
    BoardThemeId.SLATE -> BoardPalette(
        lightSquare = Color(0xFFDEE4EA),
        darkSquare = Color(0xFF6E8296),
        highlightLight = Color(0xFFB8E1F5),
        highlightDark = Color(0xFF5FA3C9),
        arrowColor = Color(0xD922C55E)
    )
    BoardThemeId.TERRACOTTA -> BoardPalette(
        lightSquare = Color(0xFFF4E4D7),
        darkSquare = Color(0xFFB36A53),
        highlightLight = Color(0xFFFCE09B),
        highlightDark = Color(0xFFD69A4B),
        arrowColor = Color(0xD910B981)
    )
}

@Composable
fun FishermanTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        typography = FishermanTypography,
        content = content
    )
}
