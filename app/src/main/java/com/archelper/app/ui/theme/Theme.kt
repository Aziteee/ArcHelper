package com.archelper.app.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.archelper.app.core.data.ThemeMode

@Immutable
data class ArcExtraColors(
    val isDark: Boolean,
    val success: Color,
    val gold: Color,
    val pure: Color,
    val far: Color,
    val lost: Color
)

val LocalArcColors = staticCompositionLocalOf {
    ArcExtraColors(
        isDark = false,
        success = Color(0xFF15803D),
        gold = Color(0xFFB45309),
        pure = Color(0xFF7B2CBF),
        far = Color(0xFFD97706),
        lost = Color(0xFFDC2626)
    )
}

private val LightExtraColors = ArcExtraColors(
    isDark = false,
    success = Color(0xFF15803D),
    gold = Color(0xFFA16207),
    pure = Color(0xFF7B2CBF),
    far = Color(0xFFD97706),
    lost = Color(0xFFDC2626)
)

private val DarkExtraColors = ArcExtraColors(
    isDark = true,
    success = Color(0xFF5CE0A0),
    gold = Color(0xFFFFD166),
    pure = Color(0xFFD09BFF),
    far = Color(0xFFFFCA28),
    lost = Color(0xFFFF6B8B)
)

fun difficultyColor(diff: String, isDark: Boolean = true): Color = when (diff.uppercase()) {
    "PST" -> if (isDark) Color(0xFF38B2CE) else Color(0xFF0E7490)
    "PRS" -> if (isDark) Color(0xFF7CB342) else Color(0xFF4D7C0F)
    "FTR" -> if (isDark) Color(0xFFAB47BC) else Color(0xFF7E22CE)
    "BYD" -> if (isDark) Color(0xFFEF5350) else Color(0xFFB91C1C)
    "ETR" -> if (isDark) Color(0xFF9575CD) else Color(0xFF6D28D9)
    "INS" -> if (isDark) Color(0xFFD4A017) else Color(0xFFA16207)
    else -> if (isDark) Color(0xFF7A759E) else Color(0xFF5A5670)
}

private val ArcLightColorScheme = lightColorScheme(
    primary = Color(0xFF5B4BDB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE5DEFF),
    onPrimaryContainer = Color(0xFF190B5C),
    secondary = Color(0xFF006780),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFBBE9FF),
    onSecondaryContainer = Color(0xFF001F28),
    tertiary = Color(0xFF8C5A00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDEA8),
    onTertiaryContainer = Color(0xFF2C1900),
    background = Color(0xFFF7F6FC),
    onBackground = Color(0xFF1A1924),
    surface = Color(0xFFFBF9FF),
    onSurface = Color(0xFF1A1924),
    surfaceVariant = Color(0xFFE7E3F3),
    onSurfaceVariant = Color(0xFF5A5670),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2EFFA),
    surfaceContainer = Color(0xFFECE8F6),
    surfaceContainerHigh = Color(0xFFE5E0F2),
    surfaceContainerHighest = Color(0xFFDFD9ED),
    outline = Color(0xFF7A7592),
    outlineVariant = Color(0xFFCCC6DF),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

private val ArcDarkColorScheme = darkColorScheme(
    primary = Color(0xFF9B87FF),
    onPrimary = Color(0xFF160E36),
    primaryContainer = Color(0xFF34276E),
    onPrimaryContainer = Color(0xFFE7E0FF),
    secondary = Color(0xFF6BE4FF),
    onSecondary = Color(0xFF002630),
    secondaryContainer = Color(0xFF144252),
    onSecondaryContainer = Color(0xFFC9F5FF),
    tertiary = Color(0xFFFFD166),
    onTertiary = Color(0xFF2D1E00),
    tertiaryContainer = Color(0xFF4E3700),
    onTertiaryContainer = Color(0xFFFFE6B0),
    background = Color(0xFF0F0E1D),
    onBackground = Color(0xFFF3F1FF),
    surface = Color(0xFF17152B),
    onSurface = Color(0xFFF3F1FF),
    surfaceVariant = Color(0xFF221F3E),
    onSurfaceVariant = Color(0xFFB2ACD6),
    surfaceContainerLowest = Color(0xFF121024),
    surfaceContainerLow = Color(0xFF19172F),
    surfaceContainer = Color(0xFF1E1B37),
    surfaceContainerHigh = Color(0xFF252242),
    surfaceContainerHighest = Color(0xFF2E2A50),
    outline = Color(0xFF5D578A),
    outlineVariant = Color(0xFF393464),
    error = Color(0xFFFF6B8B),
    onError = Color(0xFF3D0011),
    errorContainer = Color(0xFF5D1326),
    onErrorContainer = Color(0xFFFFD9E0)
)

fun isDarkThemeActive(context: Context, themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> {
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

fun resolveColorScheme(
    context: Context,
    darkTheme: Boolean,
    dynamicColor: Boolean
): ColorScheme = when {
    dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    darkTheme -> ArcDarkColorScheme
    else -> ArcLightColorScheme
}

fun resolveExtraColors(darkTheme: Boolean): ArcExtraColors =
    if (darkTheme) DarkExtraColors else LightExtraColors

@Composable
fun ArcHelperTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = resolveColorScheme(context, darkTheme, dynamicColor)
    val extraColors = resolveExtraColors(darkTheme)

    CompositionLocalProvider(LocalArcColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
