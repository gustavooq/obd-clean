package com.obdclean.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class ThemeColorMode(val label: String) {
    DARK("Escuro"),
    LIGHT("Claro"),
    AUTO("Automático")
}

data class OemPalette(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val ok: Color,
    val warning: Color,
    val critical: Color,
    val cardCornerRadius: Dp = 24.dp,
    val buttonCornerRadius: Dp = 18.dp,
    val cardBorderWidth: Dp = 1.dp
)

object OemPalettes {
    val Dark = OemPalette(
        background = Color(0xFF0E1014),
        surface = Color(0xFF171A21),
        surfaceElevated = Color(0xFF1E222B),
        border = Color(0xFF2A2F3A),
        textPrimary = Color(0xFFF4F6F9),
        textSecondary = Color(0xFF9AA3B2),
        textTertiary = Color(0xFF667085),
        ok = Color(0xFF10B981),
        warning = Color(0xFFF59E0B),
        critical = Color(0xFFEF4444)
    )

    val Light = OemPalette(
        background = Color(0xFFEEF1F5),
        surface = Color(0xFFFFFFFF),
        surfaceElevated = Color(0xFFF3F6FA),
        border = Color(0xFFD6DCE6),
        textPrimary = Color(0xFF11141A),
        textSecondary = Color(0xFF556070),
        textTertiary = Color(0xFF838E9E),
        ok = Color(0xFF059669),
        warning = Color(0xFFD97706),
        critical = Color(0xFFDC2626)
    )

    const val DEFAULT_ACCENT: Long = 0xFF3B82F6L

    val accentSwatches: List<Pair<String, Long>> = listOf(
        "Azul OEM" to 0xFF3B82F6L,
        "Ciano" to 0xFF06B6D4L,
        "Âmbar" to 0xFFF59E0BL,
        "Esmeralda" to 0xFF10B981L,
        "Rubi" to 0xFFEF4444L,
        "Titânio" to 0xFF94A3B8L
    )
}
