package com.nettacker.android.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val MatrixGreen = Color(0xFF00FF41)
val MatrixGreenDim = Color(0xFF0A7A1E)
val MatrixGreenDark = Color(0xFF003B0F)
val TerminalBg = Color(0xFF050A05)
val TerminalBorder = Color(0xFF14391A)
val SurfaceDark = Color(0xFF0B120C)
val SurfaceCard = Color(0xFF101A12)
val TextPrimary = Color(0xFFE6F5E8)
val TextSecondary = Color(0xFF8FB596)
val ErrorRed = Color(0xFFFF5C5C)
val WarnAmber = Color(0xFFFFC857)

private val DarkColors = darkColorScheme(
    primary = MatrixGreen,
    onPrimary = Color.Black,
    primaryContainer = MatrixGreenDark,
    onPrimaryContainer = MatrixGreen,
    secondary = MatrixGreenDim,
    onSecondary = Color.Black,
    background = Color(0xFF050805),
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = TextSecondary,
    outline = TerminalBorder,
    error = ErrorRed,
    onError = Color.Black
)

private val AppTypography = Typography(
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.sp, lineHeight = 17.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 20.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, fontWeight = FontWeight.Medium)
)

val MonoStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp)

@Composable
fun NettackerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        typography = AppTypography,
        content = content
    )
}
