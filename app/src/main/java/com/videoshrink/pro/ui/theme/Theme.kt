package com.videoshrink.pro.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val SlateBg = Color(0xFF0A1017)
val SlateSurface = Color(0xFF121B26)
val SlateCard = Color(0xFF182433)
val SlateBorder = Color(0xFF26364A)
val TealPrimary = Color(0xFF14B8A6)
val TealLight = Color(0xFF2DD4BF)
val TealContainer = Color(0xFF0F3D3A)
val SkyAccent = Color(0xFF38BDF8)
val SavingsGreen = Color(0xFF22C55E)
val SavingsGreenBg = Color(0xFF113323)
val AmberWarn = Color(0xFFF59E0B)
val ErrorRed = Color(0xFFEF4444)
val TextPrimary = Color(0xFFF1F5F9)
val TextMuted = Color(0xFF94A3B8)

private val AppDarkColors = darkColorScheme(
    primary = TealLight,
    onPrimary = Color(0xFF042F2E),
    primaryContainer = TealContainer,
    onPrimaryContainer = Color(0xFF99F6E4),
    secondary = SkyAccent,
    onSecondary = Color(0xFF082F49),
    secondaryContainer = Color(0xFF17324A),
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = SavingsGreen,
    background = SlateBg,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateCard,
    onSurfaceVariant = TextMuted,
    outline = SlateBorder,
    error = ErrorRed
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold
    )
)

@Composable
fun VideoShrinkTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppDarkColors,
        typography = AppTypography,
        content = content
    )
}
