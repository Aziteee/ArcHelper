package com.archelper.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ArcBg = Color(0xFF0F0E1D)
val ArcSurface = Color(0xFF17152B)
val ArcSurfaceVariant = Color(0xFF221F3E)
val ArcCardBorder = Color(0xFF393464)
val ArcPrimary = Color(0xFF9B87FF)
val ArcSecondary = Color(0xFF6BE4FF)
val ArcGold = Color(0xFFFFD166)
val ArcGreen = Color(0xFF5CE0A0)
val ArcRed = Color(0xFFFF6B8B)
val ArcTextPrimary = Color(0xFFF3F1FF)
val ArcTextSecondary = Color(0xFFB2ACD6)

fun difficultyColor(diff: String): Color = when (diff.uppercase()) {
    "PST" -> Color(0xFF38B2CE)
    "PRS" -> Color(0xFF7CB342)
    "FTR" -> Color(0xFF9C27B0)
    "BYD" -> Color(0xFFC62828)
    "ETR" -> Color(0xFF7E6BC4)
    "INS" -> Color(0xFFD4A017)
    else -> Color(0xFF7A759E)
}

private val ArcDarkColorScheme = darkColorScheme(
    primary = ArcPrimary,
    onPrimary = Color(0xFF160E36),
    primaryContainer = Color(0xFF34276E),
    onPrimaryContainer = Color(0xFFE7E0FF),
    secondary = ArcSecondary,
    onSecondary = Color(0xFF002630),
    secondaryContainer = Color(0xFF144252),
    onSecondaryContainer = Color(0xFFC9F5FF),
    tertiary = ArcGold,
    background = ArcBg,
    onBackground = ArcTextPrimary,
    surface = ArcSurface,
    onSurface = ArcTextPrimary,
    surfaceVariant = ArcSurfaceVariant,
    onSurfaceVariant = ArcTextSecondary,
    outline = ArcCardBorder,
    error = ArcRed
)

@Composable
fun ArcHelperTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ArcDarkColorScheme,
        content = content
    )
}
