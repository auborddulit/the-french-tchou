package io.github.auborddulit.tchou.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.auborddulit.tchou.data.Accent
import io.github.auborddulit.tchou.data.ThemeMode

/** Police du titre « The French Tchou » (Outfit, SIL Open Font License, voir licences/). */
val Outfit = androidx.compose.ui.text.font.FontFamily(
    androidx.compose.ui.text.font.Font(io.github.auborddulit.tchou.R.font.outfit_light, FontWeight.Light),
    androidx.compose.ui.text.font.Font(io.github.auborddulit.tchou.R.font.outfit_bold, FontWeight.Bold),
)

/** Les 4 teintes d'une couleur d'accent : accent, fond doux, texte doux, texte sur l'accent. */
@Immutable
data class AccentTones(val accent: Color, val soft: Color, val softText: Color, val onAccent: Color)

private fun tones(accent: Accent, dark: Boolean): AccentTones {
    fun t(a: Long, s: Long, st: Long, on: Long) = AccentTones(Color(a), Color(s), Color(st), Color(on))
    return when (accent) {
        Accent.SYSTEM, Accent.SARCELLE -> if (dark) t(0xFF4FD1C1, 0xFF123230, 0xFF7EE3D6, 0xFF06201D) else t(0xFF0F6E66, 0xFFE2F0EE, 0xFF0B5750, 0xFFFFFFFF)
        Accent.BLEU -> if (dark) t(0xFF8AB4F8, 0xFF1A2A44, 0xFFAFCBFA, 0xFF0A1F44) else t(0xFF1D5FC2, 0xFFE3ECFA, 0xFF164A98, 0xFFFFFFFF)
        Accent.VIOLET -> if (dark) t(0xFFD0BCFF, 0xFF2B2340, 0xFFE0D2FF, 0xFF21005D) else t(0xFF6750A4, 0xFFEDE7F6, 0xFF4F378B, 0xFFFFFFFF)
        Accent.FRAMBOISE -> if (dark) t(0xFFFFAFD2, 0xFF3B1C2B, 0xFFFFC9E0, 0xFF3E0021) else t(0xFFB0306A, 0xFFF9E3EE, 0xFF8C2654, 0xFFFFFFFF)
        // Cuivre : orange doux, texte blanc lisible sur les boutons en clair (≈ 4,5:1).
        Accent.CUIVRE -> if (dark) t(0xFFF0A060, 0xFF3A2614, 0xFFFFC896, 0xFF3A1A00) else t(0xFFB95E12, 0xFFFBEBDC, 0xFF7A3A08, 0xFFFFFFFF)
        Accent.VERT -> if (dark) t(0xFF8FD694, 0xFF1B3020, 0xFFB0E5B3, 0xFF0A2E0F) else t(0xFF2E7D32, 0xFFE4F2E5, 0xFF22602A, 0xFFFFFFFF)
        Accent.ARDOISE -> if (dark) t(0xFFB5C3D6, 0xFF222A35, 0xFFCBD6E4, 0xFF1A2330) else t(0xFF44546A, 0xFFE6EAF0, 0xFF34404F, 0xFFFFFFFF)
    }
}

/** Couleur d'une pastille de la palette (pour l'écran Réglages). */
fun accentSwatch(accent: Accent, dark: Boolean): Color = tones(accent, dark).accent

@Immutable
data class TchouColors(
    val bg: Color, val surface: Color, val text: Color, val muted: Color, val faded: Color, val border: Color,
    val accent: Color, val accentSoft: Color, val accentText: Color, val onAccent: Color,
    val dark: Boolean,
) {
    /** Retards et suppressions : rouge d'erreur officiel de Material 3, quel que soit l'accent. */
    val late: Color get() = if (dark) Color(0xFFF2B8B5) else Color(0xFFB3261E)
}

val LocalTchou = staticCompositionLocalOf {
    TchouColors(
        Color(0xFFF4F6F5), Color.White, Color(0xFF14181A), Color(0xFF566064), Color(0xFF8A9397), Color(0xFFDFE3E1),
        Color(0xFF0F6E66), Color(0xFFE2F0EE), Color(0xFF0B5750), Color.White, false,
    )
}

private val typography = Typography(
    headlineLarge = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 15.sp),
    bodySmall = TextStyle(fontSize = 13.sp),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun TchouTheme(mode: ThemeMode, accent: Accent, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    var t = tones(accent, dark)
    // « Système » : couleur du thème Android (Material You) quand le téléphone en fournit une.
    if (accent == Accent.SYSTEM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val ctx = LocalContext.current
        val dyn: ColorScheme = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        t = AccentTones(dyn.primary, dyn.primaryContainer, dyn.onPrimaryContainer, dyn.onPrimary)
    }
    val c = if (dark) TchouColors(
        Color(0xFF0F1214), Color(0xFF1A1F22), Color(0xFFECEFEE), Color(0xFFA3ADB0), Color(0xFF6F7A7E), Color(0xFF2A3134),
        t.accent, t.soft, t.softText, t.onAccent, true,
    ) else TchouColors(
        Color(0xFFF4F6F5), Color.White, Color(0xFF14181A), Color(0xFF566064), Color(0xFF8A9397), Color(0xFFDFE3E1),
        t.accent, t.soft, t.softText, t.onAccent, false,
    )
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = c.accent, onPrimary = c.onAccent,
        primaryContainer = c.accentSoft, onPrimaryContainer = c.accentText,
        secondary = c.accent, onSecondary = c.onAccent,
        secondaryContainer = c.accentSoft, onSecondaryContainer = c.accentText,
        background = c.bg, onBackground = c.text,
        surface = c.surface, onSurface = c.text,
        surfaceVariant = c.surface, onSurfaceVariant = c.muted,
        surfaceContainer = c.surface, surfaceContainerHigh = c.surface, surfaceContainerHighest = c.surface,
        surfaceContainerLow = c.surface, surfaceContainerLowest = c.surface,
        outline = c.border, outlineVariant = c.border,
    )
    // Icônes de la barre d'état et de la barre de navigation : sombres en thème clair, claires en thème sombre,
    // même quand le thème est forcé à l'inverse de celui du téléphone.
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        androidx.compose.runtime.SideEffect {
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalTchou provides c) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
