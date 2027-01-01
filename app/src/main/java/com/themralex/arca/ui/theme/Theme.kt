// Tema del centro multimedia local.
//
// Se usa un CompositionLocal propio (AppTheme) en vez de MaterialTheme a secas
// porque la paleta tiene dos acentos con significados distintos —accent = lo que
// puedes tocar, resume = dónde te quedaste— y eso no cabe en los roles de Material.
// MaterialTheme se rellena igualmente para que los componentes de Material que uses
// no desentonen.

package com.themralex.arca.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/* ---------------------------------------------------------------- colores --- */

@Immutable
data class AppColors(
    val bg: Color = Color(0xFF0A0B0E),
    val bgPlayer: Color = Color(0xFF060809),

    /** Tarjetas y filas de lista. Va sobre bg. */
    val surface: Color = Color.White.copy(alpha = 0.045f),
    /** Elemento seleccionado o destacado. */
    val surfaceRaised: Color = Color.White.copy(alpha = 0.06f),
    /** Hoja inferior: opaca, no translúcida. */
    val surfaceSheet: Color = Color(0xFF15181D),
    /** Controles sobre imagen; acompáñalo siempre de desenfoque. */
    val surfaceGlass: Color = Color.White.copy(alpha = 0.10f),
    /** Barra inferior y cabecera fija. */
    val navBar: Color = Color(0xFF0C0E12).copy(alpha = 0.78f),

    val border: Color = Color.White.copy(alpha = 0.08f),
    val borderStrong: Color = Color.White.copy(alpha = 0.14f),

    val textHi: Color = Color(0xFFFFFFFF),
    val textPrimary: Color = Color(0xFFF4F5F7),
    val textSecondary: Color = Color(0xFFC2C8D0),
    val textMuted: Color = Color(0xFFA8AEB8),
    val textFaint: Color = Color(0xFF8A919B),
    val textDisabled: Color = Color(0xFF6E7681),

    /** Lo que puedes tocar: botón primario, pestaña activa, foco de mando. */
    val accent: Color = Color(0xFF8B9CFF),
    val onAccent: Color = Color(0xFF0A0B0E),
    /** Dónde te quedaste: progreso, «quedan N min», avisos de pendiente. */
    val resume: Color = Color(0xFFFF9E7A),
    /** Identificado, visto, correcto. */
    val success: Color = Color(0xFF6FE3C4),

    /* Tonos de Ajustes: solo orientan (qué apartado es cuál), nunca indican estado ni acción.
       Son saturados para que el icono blanco se lea encima y la luz ambiental tenga color. */
    val tonePlayback: Color = Color(0xFF7C5CFF),
    val toneAudio: Color = Color(0xFF1E8BF0),
    val toneDetails: Color = Color(0xFFE8458B),
    val toneScan: Color = Color(0xFF1FA766),
    val toneOnline: Color = Color(0xFFE58A12),
    val toneStorage: Color = Color(0xFF0E9F9A),
    val toneNeutral: Color = Color(0xFF5B6575),
)

/* ----------------------------------------------------------------- formas --- */

@Immutable
data class AppRadius(
    val poster: Dp = 10.dp,
    val thumb: Dp = 12.dp,
    val card: Dp = 14.dp,
    val cardLarge: Dp = 18.dp,
    val sheet: Dp = 24.dp,
    val pill: Dp = 999.dp,
)

@Immutable
data class AppSpacing(
    /** Margen lateral de pantalla en teléfono. */
    val screenH: Dp = 16.dp,
    val screenHWide: Dp = 24.dp,
    val screenHTv: Dp = 64.dp,
    val listGap: Dp = 10.dp,
    val sectionGap: Dp = 24.dp,
    val cardPad: Dp = 14.dp,
)

@Immutable
data class AppSizes(
    /** Ninguna zona tocable baja de aquí. */
    val touchMin: Dp = 44.dp,
    val rowHeight: Dp = 48.dp,
    val bottomNav: Dp = 74.dp,
    val sideRail: Dp = 76.dp,
    val posterRowW: Dp = 92.dp,
    val posterRowH: Dp = 138.dp,
    val posterGridW: Dp = 112.dp,
    val posterGridH: Dp = 168.dp,
    val continueCardW: Dp = 176.dp,
    val continueCardH: Dp = 99.dp,
    val episodeThumbW: Dp = 108.dp,
    val episodeThumbH: Dp = 61.dp,
    val progressBar: Dp = 4.dp,
    val progressOnThumb: Dp = 3.dp,
    /** Desenfoque del fondo tomado de la carátula. */
    val backdropBlur: Dp = 64.dp,
    /** Desenfoque de los controles de cristal. */
    val glassBlur: Dp = 20.dp,
    /** Contorno de foco de mando en Android TV. */
    val focusRing: Dp = 3.dp,
    val focusRingGap: Dp = 4.dp,
)

/* ------------------------------------------------------------- provisión --- */

val LocalAppColors = staticCompositionLocalOf { AppColors() }
val LocalAppRadius = staticCompositionLocalOf { AppRadius() }
val LocalAppSpacing = staticCompositionLocalOf { AppSpacing() }
val LocalAppSizes = staticCompositionLocalOf { AppSizes() }

object AppTheme {
    val colors: AppColors
        @Composable get() = LocalAppColors.current
    val radius: AppRadius
        @Composable get() = LocalAppRadius.current
    val spacing: AppSpacing
        @Composable get() = LocalAppSpacing.current
    val sizes: AppSizes
        @Composable get() = LocalAppSizes.current
}

@Composable
fun AppTheme(
    content: @Composable () -> Unit,
) {
    val colors = AppColors()
    CompositionLocalProvider(
        LocalAppColors provides colors,
        LocalAppRadius provides AppRadius(),
        LocalAppSpacing provides AppSpacing(),
        LocalAppSizes provides AppSizes(),
    ) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = colors.accent,
                onPrimary = colors.onAccent,
                secondary = colors.resume,
                onSecondary = colors.onAccent,
                background = colors.bg,
                onBackground = colors.textPrimary,
                surface = colors.bg,
                onSurface = colors.textPrimary,
                surfaceVariant = colors.surfaceRaised,
                onSurfaceVariant = colors.textMuted,
                outline = colors.borderStrong,
            ),
            typography = AppTypography,
            content = content,
        )
    }
}
