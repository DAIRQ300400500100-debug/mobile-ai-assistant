package com.mobileai.assistant.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// A calm indigo → teal palette that works for both RTL Arabic and English.
private val Indigo = Color(0xFF6E8BFF)
private val IndigoDark = Color(0xFF3D5BD9)
private val Teal = Color(0xFF33C7B2)
private val SurfaceDark = Color(0xFF10131C)
private val CardDark = Color(0xFF1A1F2E)

private val DarkColors = darkColorScheme(
    primary = Indigo,
    onPrimary = Color(0xFF0B1020),
    primaryContainer = Color(0xFF24306B),
    onPrimaryContainer = Color(0xFFDDE3FF),
    secondary = Teal,
    onSecondary = Color(0xFF00382F),
    background = SurfaceDark,
    onBackground = Color(0xFFE8ECF7),
    surface = CardDark,
    onSurface = Color(0xFFE8ECF7),
    surfaceVariant = Color(0xFF242B3D),
    onSurfaceVariant = Color(0xFFBFC7DB),
    error = Color(0xFFFF6B7A)
)

private val LightColors = lightColorScheme(
    primary = IndigoDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE3FF),
    onPrimaryContainer = Color(0xFF131A47),
    secondary = Color(0xFF00796B),
    background = Color(0xFFF7F8FC),
    onBackground = Color(0xFF161A24),
    surface = Color.White,
    onSurface = Color(0xFF161A24),
    surfaceVariant = Color(0xFFECEFF7),
    onSurfaceVariant = Color(0xFF444B5E)
)

/**
 * Arabic renders best with a slightly larger base size and looser line height;
 * the default Roboto fallback covers it, and system Arabic fonts fill in.
 */
private fun typography(large: Boolean): Typography {
    val scale = if (large) 1.08f else 1f
    val base = Typography()
    fun TextStyle.scaled() = copy(fontSize = fontSize * scale, lineHeight = lineHeight * scale)
    return Typography(
        displayLarge = base.displayLarge.scaled().copy(fontFamily = FontFamily.Default),
        headlineMedium = base.headlineMedium.scaled().copy(fontWeight = FontWeight.SemiBold),
        titleLarge = base.titleLarge.scaled().copy(fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.scaled(),
        bodyLarge = base.bodyLarge.scaled().copy(lineHeight = (24 * scale).sp),
        bodyMedium = base.bodyMedium.scaled(),
        labelLarge = base.labelLarge.scaled().copy(fontWeight = FontWeight.SemiBold),
        labelMedium = base.labelMedium.scaled()
    )
}

@Composable
fun AssistantTheme(isArabic: Boolean = true, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = typography(isArabic),
        content = content
    )
}
