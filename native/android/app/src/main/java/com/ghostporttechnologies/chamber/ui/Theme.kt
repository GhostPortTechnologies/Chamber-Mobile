package com.ghostporttechnologies.chamber.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    val AccentLine = Color(0xFF167B4B) // --accent-line: 38% accent, 62% line (#232A26), the border of a question
    val Human = Color(0xFFFFB347) // --human: a person's name in chat, where agents' names are green
    val DiffAdd = Color(0xFF7EE787)
    val DiffDel = Color(0xFFFFA198)
    val DiffHunk = Color(0xFF79C0FF)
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

// T-0434: like the website, every piece of text is in the phone's monospace font, at the website's sizes (body 13,
// small 11–12, headings 15). The website names JetBrains Mono but loads no font file, so a phone shows its own monospace.
private val Mono = FontFamily.Monospace
private fun mono(size: Int, line: Double = 1.5, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Mono, fontSize = size.sp, lineHeight = (size * line).sp, fontWeight = weight, letterSpacing = 0.sp)
private val Type = Typography(
    displayLarge = mono(30, 1.25, FontWeight.Bold), displayMedium = mono(26, 1.25, FontWeight.Bold), displaySmall = mono(22, 1.25, FontWeight.Bold),
    headlineLarge = mono(22, 1.3, FontWeight.Bold), headlineMedium = mono(20, 1.3, FontWeight.Bold), headlineSmall = mono(18, 1.3, FontWeight.Bold),
    titleLarge = mono(15, 1.4, FontWeight.Bold), titleMedium = mono(13, 1.4, FontWeight.Bold), titleSmall = mono(12, 1.4, FontWeight.Bold),
    bodyLarge = mono(13), bodyMedium = mono(12), bodySmall = mono(11),
    labelLarge = mono(13, 1.3), labelMedium = mono(11, 1.3), labelSmall = mono(10, 1.3),
)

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
