package com.ghostporttechnologies.chamber.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

/** Chamber's own palette (public/index.html :root), so the native app looks like Chamber. */
object ChamberColors {
    val Bg = Color(0xFF0A0C0B)
    val Surface = Color(0xFF101412)
    val Surface2 = Color(0xFF161B18)
    val Surface3 = Color(0xFF1C221E)
    val Line = Color(0xFF232A26)
    val LineStrong = Color(0xFF303934)
    val Text = Color(0xFFD8DED9)
    val TextDim = Color(0xFF8D978F)
    val TextFaint = Color(0xFF5F6964)
    val Accent = Color(0xFF00FF88)
    val AccentInk = Color(0xFF04170C) // text on an accent background
    val AccentDim = Color(0xFF009E54) // --accent-dim: 62% accent, 38% black
    val AccentSoft = Color(0xFF0E3321) // --accent-soft: the accent at 13% over Surface
    val Danger = Color(0xFFFF6B6B)
    val DangerSoft = Color(0xFF2D1E1D) // --danger-soft: Danger at 12% over Surface
    val Warn = Color(0xFFFFAB40)
    val Info = Color(0xFF6AB0FF)
}

// Every colour Material uses is set: one left out falls back to Material's purple (the 28 Nov phone test's lavender tab bar).
private val Dark = darkColorScheme(
    primary = ChamberColors.Accent, onPrimary = ChamberColors.AccentInk,
    primaryContainer = ChamberColors.AccentSoft, onPrimaryContainer = ChamberColors.Accent,
    inversePrimary = ChamberColors.AccentDim,
    secondary = ChamberColors.AccentDim, onSecondary = ChamberColors.AccentInk,
    secondaryContainer = ChamberColors.AccentSoft, onSecondaryContainer = ChamberColors.Accent, // the chosen tab
    tertiary = ChamberColors.Info, onTertiary = ChamberColors.Bg,
    tertiaryContainer = ChamberColors.Surface3, onTertiaryContainer = ChamberColors.Info,
    background = ChamberColors.Bg, onBackground = ChamberColors.Text,
    surface = ChamberColors.Bg, onSurface = ChamberColors.Text,
    surfaceVariant = ChamberColors.Surface2, onSurfaceVariant = ChamberColors.TextDim,
    surfaceTint = ChamberColors.Bg, // no green cast on raised surfaces
    inverseSurface = ChamberColors.Text, inverseOnSurface = ChamberColors.Bg,
    error = ChamberColors.Danger, onError = ChamberColors.Bg,
    errorContainer = ChamberColors.DangerSoft, onErrorContainer = ChamberColors.Danger,
    outline = ChamberColors.LineStrong, outlineVariant = ChamberColors.Line,
    scrim = Color.Black,
    surfaceBright = ChamberColors.Surface3, surfaceDim = ChamberColors.Bg,
    surfaceContainerLowest = ChamberColors.Bg, surfaceContainerLow = ChamberColors.Surface,
    surfaceContainer = ChamberColors.Surface, surfaceContainerHigh = ChamberColors.Surface2,
    surfaceContainerHighest = ChamberColors.Surface3,
)

// Chamber on the web is set in a monospace font; here headings, labels and buttons are, and longer text stays easy to read.
private val Mono = FontFamily.Monospace
private val Type = Typography().run {
    copy(
        headlineSmall = headlineSmall.copy(fontFamily = Mono),
        titleLarge = titleLarge.copy(fontFamily = Mono),
        titleMedium = titleMedium.copy(fontFamily = Mono),
        titleSmall = titleSmall.copy(fontFamily = Mono),
        labelLarge = labelLarge.copy(fontFamily = Mono),
        labelMedium = labelMedium.copy(fontFamily = Mono),
        labelSmall = labelSmall.copy(fontFamily = Mono),
    )
}

// The web's corners: 4, 6 and 10 px.
private val Corners = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(18.dp),
)

/** Always Chamber's dark look, as the website opens by default, whatever the phone's light or dark setting is. */
@Composable
fun ChamberTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Dark, typography = Type, shapes = Corners, content = content)
}
