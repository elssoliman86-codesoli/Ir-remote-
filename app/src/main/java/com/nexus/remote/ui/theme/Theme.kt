package com.nexus.remote.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Exact palette from the design brief. */
object NexusColors {
    val Background = Color(0xFF090D14)
    val Surface = Color(0xFF111927)
    val Key = Color(0xFF202B3A)
    val KeyTop = Color(0xFF2B394C)
    val KeyBottom = Color(0xFF18212E)
    val Accent = Color(0xFF398BFF)
    val Text = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFF9AA7B8)
    val Power = Color(0xFFE54848)
    val Good = Color(0xFF3DDC97)
    val Warn = Color(0xFFFFB547)
}

/** Remote themes the user can pick. The power button always stays red. */
enum class RemoteTheme(val id: String, val label: String, val accent: Color) {
    NEXUS("NEXUS", "Electric Blue", Color(0xFF398BFF)),
    AURORA("AURORA", "Aurora Green", Color(0xFF2FD5A0)),
    AMBER("AMBER", "Amber", Color(0xFFFFA630)),
    VIOLET("VIOLET", "Violet", Color(0xFF9D7BFF)),
    ROSE("ROSE", "Rose", Color(0xFFFF6B9A));

    companion object {
        fun fromId(id: String?): RemoteTheme = values().firstOrNull { it.id == id } ?: NEXUS
    }
}

private val NexusFont = FontFamily.SansSerif

private val NexusTypography = Typography(
    displayLarge = TextStyle(fontFamily = NexusFont, fontWeight = FontWeight.Light, fontSize = 96.sp, letterSpacing = (-2).sp),
    headlineLarge = TextStyle(fontFamily = NexusFont, fontWeight = FontWeight.Bold, fontSize = 32.sp),
    headlineMedium = TextStyle(fontFamily = NexusFont, fontWeight = FontWeight.Bold, fontSize = 26.sp),
    titleLarge = TextStyle(fontFamily = NexusFont, fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
    titleMedium = TextStyle(fontFamily = NexusFont, fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
    bodyLarge = TextStyle(fontFamily = NexusFont, fontSize = 16.sp),
    bodyMedium = TextStyle(fontFamily = NexusFont, fontSize = 14.sp),
    labelLarge = TextStyle(fontFamily = NexusFont, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = 0.4.sp),
    labelMedium = TextStyle(fontFamily = NexusFont, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.6.sp)
)

@Composable
fun NexusTheme(content: @Composable () -> Unit) {
    // The brief asks for a single premium dark identity, so the system light/dark setting is deliberately ignored.
    val scheme = darkColorScheme(
        primary = NexusColors.Accent,
        onPrimary = Color.White,
        secondary = NexusColors.Accent,
        background = NexusColors.Background,
        onBackground = NexusColors.Text,
        surface = NexusColors.Surface,
        onSurface = NexusColors.Text,
        surfaceVariant = NexusColors.Key,
        onSurfaceVariant = NexusColors.TextSecondary,
        surfaceContainer = NexusColors.Surface,
        surfaceContainerHigh = NexusColors.Key,
        surfaceContainerHighest = NexusColors.Key,
        error = NexusColors.Power,
        outline = NexusColors.TextSecondary.copy(alpha = 0.4f),
        outlineVariant = NexusColors.Key
    )
    MaterialTheme(colorScheme = scheme, typography = NexusTypography, content = content)
}
