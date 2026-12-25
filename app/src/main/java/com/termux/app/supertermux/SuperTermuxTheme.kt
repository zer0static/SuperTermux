package com.termux.app.supertermux

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = Color(0xFF3F5F72),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC3E8FD),
    onPrimaryContainer = Color(0xFF021F2D),
    secondary = Color(0xFF51606C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD4E4F2),
    onSecondaryContainer = Color(0xFF0E1D27),
    tertiary = Color(0xFF67587A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFEEDDFF),
    onTertiaryContainer = Color(0xFF221533),
    background = Color(0xFFF6F9FC),
    onBackground = Color(0xFF13171A),
    surface = Color(0xFFF6F9FC),
    onSurface = Color(0xFF13171A),
    surfaceVariant = Color(0xFFDCE4EA),
    onSurfaceVariant = Color(0xFF40484C),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA3CADF),
    onPrimary = Color(0xFF0A3547),
    primaryContainer = Color(0xFF254D5F),
    onPrimaryContainer = Color(0xFFC3E8FD),
    secondary = Color(0xFFB8C9D6),
    onSecondary = Color(0xFF23323C),
    secondaryContainer = Color(0xFF344651),
    onSecondaryContainer = Color(0xFFD4E4F2),
    tertiary = Color(0xFFD5C2E9),
    onTertiary = Color(0xFF372B47),
    tertiaryContainer = Color(0xFF4E415F),
    onTertiaryContainer = Color(0xFFEEDDFF),
    background = Color(0xFF0E1417),
    onBackground = Color(0xFFE2E8EC),
    surface = Color(0xFF0E1417),
    onSurface = Color(0xFFE2E8EC),
    surfaceVariant = Color(0xFF394146),
    onSurfaceVariant = Color(0xFFBCC8D0),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SuperTermuxTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val base = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkColors
        else -> LightColors
    }
    val colors = base.withAccent(AppState.progressPrefs.color, darkTheme)
    MaterialExpressiveTheme(
        colorScheme = colors,
        motionScheme = MotionScheme.expressive(),
        content = content,
    )
}

private fun ColorScheme.withAccent(accent: Color, dark: Boolean): ColorScheme {
    val primary = if (dark) accent else lerp(accent, Color(0xFF0B1F28), 0.45f)
    val onPrimary = if (dark) Color(0xFF07202B) else Color.White
    val primaryContainer =
        if (dark) lerp(accent, Color(0xFF071A22), 0.55f) else lerp(accent, Color.White, 0.25f)
    val onPrimaryContainer =
        if (dark) lerp(accent, Color.White, 0.75f) else Color(0xFF09202B)
    return copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
    )
}
