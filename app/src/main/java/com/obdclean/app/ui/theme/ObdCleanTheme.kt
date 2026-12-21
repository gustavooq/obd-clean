package com.obdclean.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.obdclean.app.R

data class OemThemeTokens(
    val palette: OemPalette,
    val accent: Color,
    val accentSoft: Color,
    val uiFont: FontFamily,
    val numericFont: FontFamily,
    val isDark: Boolean
)

val LocalOemTheme = staticCompositionLocalOf {
    OemThemeTokens(
        palette = OemPalettes.Dark,
        accent = Color(OemPalettes.DEFAULT_ACCENT),
        accentSoft = Color(OemPalettes.DEFAULT_ACCENT).copy(alpha = 0.18f),
        uiFont = FontFamily.SansSerif,
        numericFont = FontFamily.SansSerif,
        isDark = true
    )
}

@Composable
fun ObdCleanTheme(
    colorMode: ThemeColorMode = ThemeColorMode.DARK,
    accentColorLong: Long = OemPalettes.DEFAULT_ACCENT,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (colorMode) {
        ThemeColorMode.DARK -> true
        ThemeColorMode.LIGHT -> false
        ThemeColorMode.AUTO -> systemDark
    }
    val palette = if (isDark) OemPalettes.Dark else OemPalettes.Light
    val accent = Color(accentColorLong)

    val uiFont = remember {
        FontFamily(
            Font(R.font.inter_regular, FontWeight.Normal),
            Font(R.font.inter_medium, FontWeight.Medium),
            Font(R.font.inter_semibold, FontWeight.SemiBold),
            Font(R.font.inter_semibold, FontWeight.Bold)
        )
    }

    val numericFont = remember {
        FontFamily(
            Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
            Font(R.font.barlow_condensed_bold, FontWeight.Bold)
        )
    }

    val typography = remember(uiFont) {
        Typography(
            headlineLarge = TextStyle(fontFamily = uiFont, fontWeight = FontWeight.SemiBold, fontSize = 28.sp),
            headlineMedium = TextStyle(fontFamily = uiFont, fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
            titleLarge = TextStyle(fontFamily = uiFont, fontWeight = FontWeight.SemiBold, fontSize = 19.sp),
            titleMedium = TextStyle(fontFamily = uiFont, fontWeight = FontWeight.Medium, fontSize = 16.sp),
            bodyLarge = TextStyle(fontFamily = uiFont, fontWeight = FontWeight.Normal, fontSize = 15.sp),
            bodyMedium = TextStyle(fontFamily = uiFont, fontWeight = FontWeight.Normal, fontSize = 13.sp),
            labelLarge = TextStyle(fontFamily = uiFont, fontWeight = FontWeight.Medium, fontSize = 14.sp),
            labelMedium = TextStyle(fontFamily = uiFont, fontWeight = FontWeight.Medium, fontSize = 12.sp)
        )
    }

    val colorScheme = remember(palette, accent, isDark) {
        if (isDark) {
            darkColorScheme(
                primary = accent,
                onPrimary = Color.White,
                background = palette.background,
                onBackground = palette.textPrimary,
                surface = palette.surface,
                onSurface = palette.textPrimary,
                surfaceVariant = palette.surfaceElevated,
                onSurfaceVariant = palette.textSecondary,
                outline = palette.border,
                error = palette.critical,
                onError = Color.White
            )
        } else {
            lightColorScheme(
                primary = accent,
                onPrimary = Color.White,
                background = palette.background,
                onBackground = palette.textPrimary,
                surface = palette.surface,
                onSurface = palette.textPrimary,
                surfaceVariant = palette.surfaceElevated,
                onSurfaceVariant = palette.textSecondary,
                outline = palette.border,
                error = palette.critical,
                onError = Color.White
            )
        }
    }

    val tokens = remember(palette, accent, uiFont, numericFont, isDark) {
        OemThemeTokens(
            palette = palette,
            accent = accent,
            accentSoft = accent.copy(alpha = if (isDark) 0.18f else 0.12f),
            uiFont = uiFont,
            numericFont = numericFont,
            isDark = isDark
        )
    }

    CompositionLocalProvider(LocalOemTheme provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}
