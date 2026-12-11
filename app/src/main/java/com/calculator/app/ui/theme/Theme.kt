package com.calculator.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

@Immutable
data class CalcPalette(
    val bg: Color,
    val keyNumber: Color, val keyNumberText: Color,
    val keyOp: Color, val keyOpText: Color,
    val keyAc: Color, val keyAcText: Color,
    val keyEq: Color, val keyEqText: Color,
    val keySci: Color, val keySciText: Color,
    val accent: Color, val displayText: Color, val secondaryText: Color, val error: Color,
)

/** Premium dark warm-brown look (default). */
val DarkPalette = CalcPalette(
    bg = Color(0xFF1C130E),
    keyNumber = Color(0xFF2E211A), keyNumberText = Color(0xFFF1DFC6),
    keyOp = Color(0xFFC2681F), keyOpText = Color(0xFFFFF1DC),
    keyAc = Color(0xFF5A2A20), keyAcText = Color(0xFFFFA98A),
    keyEq = Color(0xFFF3E6D3), keyEqText = Color(0xFF2A1A10),
    keySci = Color(0xFF261A14), keySciText = Color(0xFFD9C4A5),
    accent = Color(0xFFE8914A), displayText = Color(0xFFF6E8D2),
    secondaryText = Color(0xFFB59B80), error = Color(0xFFFF8A75),
)

val LightPalette = CalcPalette(
    bg = Color(0xFFFBF3E8),
    keyNumber = Color(0xFFEFE0CC), keyNumberText = Color(0xFF3A2416),
    keyOp = Color(0xFFC9722A), keyOpText = Color(0xFFFFFFFF),
    keyAc = Color(0xFFF4C9B8), keyAcText = Color(0xFF8A2B14),
    keyEq = Color(0xFF3A2416), keyEqText = Color(0xFFFBF3E8),
    keySci = Color(0xFFF3E7D6), keySciText = Color(0xFF5A4030),
    accent = Color(0xFFB4560F), displayText = Color(0xFF2B1A0F),
    secondaryText = Color(0xFF7A604A), error = Color(0xFFB3261E),
)

val LocalCalcPalette = staticCompositionLocalOf { DarkPalette }

@Composable
fun CalculatorTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) {
        darkColorScheme(
            primary = p.keyOp, onPrimary = p.keyOpText, secondary = p.accent,
            background = p.bg, onBackground = p.displayText, surface = p.bg, onSurface = p.displayText,
            surfaceVariant = p.keyNumber, onSurfaceVariant = p.secondaryText, error = p.error,
            outline = p.secondaryText.copy(alpha = 0.5f),
        )
    } else {
        lightColorScheme(
            primary = p.keyOp, onPrimary = p.keyOpText, secondary = p.accent,
            background = p.bg, onBackground = p.displayText, surface = p.bg, onSurface = p.displayText,
            surfaceVariant = p.keyNumber, onSurfaceVariant = p.secondaryText, error = p.error,
            outline = p.secondaryText.copy(alpha = 0.5f),
        )
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val c = WindowCompat.getInsetsController(window, view)
                c.isAppearanceLightStatusBars = !dark
                c.isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(LocalCalcPalette provides p) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
