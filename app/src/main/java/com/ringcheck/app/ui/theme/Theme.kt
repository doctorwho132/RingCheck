package com.ringcheck.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.ringcheck.app.domain.RiskLevel

private val LightColors = lightColorScheme(
    primary = Color(0xFF0D47A1),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE8FF),
    onPrimaryContainer = Color(0xFF001B3F),
    secondary = Color(0xFF00695C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC8F3EC),
    onSecondaryContainer = Color(0xFF00201C),
    background = Color(0xFFF6F8FC),
    surface = Color.White,
    surfaceVariant = Color(0xFFEAF0F9),
    onSurface = Color(0xFF0F172A),
    onSurfaceVariant = Color(0xFF475569)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF90CAF9),
    onPrimary = Color(0xFF002E69),
    primaryContainer = Color(0xFF0B3B82),
    onPrimaryContainer = Color(0xFFDCE8FF),
    secondary = Color(0xFF80CBC4),
    onSecondary = Color(0xFF003731),
    secondaryContainer = Color(0xFF005048),
    onSecondaryContainer = Color(0xFFC8F3EC),
    background = Color(0xFF0B1120),
    surface = Color(0xFF111827),
    surfaceVariant = Color(0xFF1E293B),
    onSurface = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF94A3B8)
)

data class RiskPalette(
    val accent: Color,
    val container: Color,
    val onContainer: Color
)

@Composable
fun riskPaletteFor(riskLevel: RiskLevel): RiskPalette {
    val dark = isSystemInDarkTheme()
    return when (riskLevel) {
        RiskLevel.HIGH -> if (dark) {
            RiskPalette(Color(0xFFEF4444), Color(0xFF450A0A), Color(0xFFFECACA))
        } else {
            RiskPalette(Color(0xFFDC2626), Color(0xFFFEE2E2), Color(0xFF991B1B))
        }
        RiskLevel.MEDIUM -> if (dark) {
            RiskPalette(Color(0xFFF59E0B), Color(0xFF451A03), Color(0xFFFDE68A))
        } else {
            RiskPalette(Color(0xFFD97706), Color(0xFFFEF3C7), Color(0xFF92400E))
        }
        RiskLevel.CAUTION -> if (dark) {
            RiskPalette(Color(0xFFA855F7), Color(0xFF3B0764), Color(0xFFE9D5FF))
        } else {
            RiskPalette(Color(0xFF7E22CE), Color(0xFFF3E8FF), Color(0xFF581C87))
        }
        RiskLevel.SAFE -> if (dark) {
            RiskPalette(Color(0xFF22C55E), Color(0xFF052E16), Color(0xFFBBF7D0))
        } else {
            RiskPalette(Color(0xFF16A34A), Color(0xFFDCFCE7), Color(0xFF166534))
        }
        RiskLevel.UNKNOWN -> if (dark) {
            RiskPalette(Color(0xFF38BDF8), Color(0xFF082F49), Color(0xFFBAE6FD))
        } else {
            RiskPalette(Color(0xFF0284C7), Color(0xFFE0F2FE), Color(0xFF075985))
        }
    }
}

@Composable
fun RingCheckTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
