package com.logcatviewer.mobile.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Bg = Color(0xFF0A0D13)
val BgAlt = Color(0xFF0B0F17)
val Card = Color(0xFF111621)
val CardAlt = Color(0xFF0E141D)
val Input = Color(0xFF0D131C)
val Border = Color(0xFF1D2533)
val BorderStrong = Color(0xFF2B384D)
val TextPrimary = Color(0xFFE8ECF4)
val Muted = Color(0xFF8590A5)
val MutedDim = Color(0xFF5D6779)
val Accent = Color(0xFF3B82F6)
val AccentHover = Color(0xFF4F92FF)
val Green = Color(0xFF4ADE80)
val Amber = Color(0xFFFBBF24)
val Red = Color(0xFFFF6B6B)
val Purple = Color(0xFFC792EA)
val CrashBg = Color(0xFF241016)
val CrashStartBg = Color(0xFF3A1621)
val CrashText = Color(0xFFFF9DB1)
val Continuation = Color(0xFF7F8BA1)

val LevelColors: Map<Char, Color> = mapOf(
    'V' to Color(0xFF8B94A6),
    'D' to Color(0xFF63B3FF),
    'I' to Color(0xFF54D98C),
    'W' to Color(0xFFF5C451),
    'E' to Color(0xFFFF7B7B),
    'F' to Color(0xFFFF4D6D),
    'A' to Color(0xFFC792EA),
)

fun levelColor(level: Char): Color = LevelColors[level] ?: TextPrimary

private val scheme = darkColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF17233A),
    onPrimaryContainer = Color(0xFFDCE8FF),
    secondary = Color(0xFF8AB4F8),
    onSecondary = Color(0xFF06121F),
    background = Bg,
    onBackground = TextPrimary,
    surface = Card,
    onSurface = TextPrimary,
    surfaceVariant = Input,
    onSurfaceVariant = Muted,
    surfaceContainer = CardAlt,
    surfaceContainerHigh = Card,
    outline = BorderStrong,
    outlineVariant = Border,
    error = Red,
    onError = Color.White,
    scrim = Color(0xCC000000),
)

private val typography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 20.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        letterSpacing = 0.4.sp,
    ),
)

@Composable
fun LogCatTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = scheme,
        typography = typography,
        content = content,
    )
}
