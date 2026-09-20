// Tipografía del centro multimedia local.
// Bricolage Grotesque para titulares, Manrope para todo lo demás, monoespaciada
// del sistema para nombres de archivo (es lo que deja leer un S01E02 de un vistazo).
//
// Las fuentes van empaquetadas (res/font, fuentes variables) en lugar de Downloadable
// Fonts: la app tiene que verse igual sin conexión (SPEC §1.5).

package com.themralex.arca.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.themralex.arca.R

@OptIn(ExperimentalTextApi::class)
private fun bricolage(weight: Int, opsz: Float) = Font(
    R.font.bricolage,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight),
        FontVariation.Setting("opsz", opsz),
    ),
)

@OptIn(ExperimentalTextApi::class)
private fun manrope(weight: Int) = Font(
    R.font.manrope,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val DisplayFamily = FontFamily(
    bricolage(600, 24f),
    bricolage(700, 24f),
    bricolage(800, 36f),
)

/** Titulares muy grandes (héroe, TV): óptico de 72. */
val DisplayLargeFamily = FontFamily(
    bricolage(700, 72f),
    bricolage(800, 72f),
)

val BodyFamily = FontFamily(
    manrope(400),
    manrope(500),
    manrope(600),
    manrope(700),
    manrope(800),
)

val MonoFamily = FontFamily.Monospace

/** Titular de la primera apertura. */
val DisplayXl = TextStyle(
    fontFamily = DisplayLargeFamily, fontWeight = FontWeight.ExtraBold,
    fontSize = 40.sp, lineHeight = 40.sp, letterSpacing = (-0.032).em,
)

/** Héroe «Por donde lo dejaste». En TV sube a 64.sp. */
val DisplayL = TextStyle(
    fontFamily = DisplayFamily, fontWeight = FontWeight.ExtraBold,
    fontSize = 34.sp, lineHeight = 35.sp, letterSpacing = (-0.025).em,
)

/** Título de pantalla y de ficha. */
val DisplayM = TextStyle(
    fontFamily = DisplayFamily, fontWeight = FontWeight.ExtraBold,
    fontSize = 25.sp, lineHeight = 26.sp, letterSpacing = (-0.025).em,
)

/** Cabecera de sección: «Películas», «Series». */
val DisplayS = TextStyle(
    fontFamily = DisplayFamily, fontWeight = FontWeight.Bold,
    fontSize = 19.sp, lineHeight = 22.sp, letterSpacing = (-0.02).em,
)

val BodyText = TextStyle(
    fontFamily = BodyFamily, fontWeight = FontWeight.Medium,
    fontSize = 14.sp, lineHeight = 21.sp,
)

val LabelText = TextStyle(
    fontFamily = BodyFamily, fontWeight = FontWeight.Bold,
    fontSize = 13.5.sp, lineHeight = 18.sp,
)

/** Texto de botón primario. */
val LabelStrong = TextStyle(
    fontFamily = BodyFamily, fontWeight = FontWeight.ExtraBold,
    fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.01).em,
)

val CaptionText = TextStyle(
    fontFamily = BodyFamily, fontWeight = FontWeight.Medium,
    fontSize = 11.5.sp, lineHeight = 16.sp,
)

/** Etiqueta de sección en mayúsculas: «CONTINUAR», «TODO EL CATÁLOGO». */
val OverlineText = TextStyle(
    fontFamily = BodyFamily, fontWeight = FontWeight.ExtraBold,
    fontSize = 10.sp, lineHeight = 13.sp, letterSpacing = 0.15.em,
)

/** Nombres de archivo y rutas. Siempre monoespaciada. */
val MonoText = TextStyle(
    fontFamily = MonoFamily, fontWeight = FontWeight.SemiBold,
    fontSize = 11.5.sp, lineHeight = 16.sp,
)

/** Números que cambian en vivo (tiempos del reproductor): cifras tabulares, sin salto de ancho. */
val TimeText = TextStyle(
    fontFamily = BodyFamily, fontWeight = FontWeight.Bold,
    fontSize = 12.sp, lineHeight = 16.sp, fontFeatureSettings = "tnum",
)

/**
 * Sombra para el texto que va encima de una imagen (héroe, nombre de la app).
 * Sin ella, un fondo claro —nieve, desierto, un plano sobreexpuesto— se come las letras.
 */
val OnArtShadow = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 3f), blurRadius = 20f)

/** El mismo estilo, pero legible sobre imagen. */
fun TextStyle.onArt(): TextStyle = copy(shadow = OnArtShadow)

val AppTypography = Typography(
    displayLarge = DisplayXl,
    displayMedium = DisplayL,
    headlineLarge = DisplayM,
    headlineSmall = DisplayS,
    bodyLarge = BodyText,
    bodyMedium = BodyText,
    labelLarge = LabelStrong,
    labelMedium = LabelText,
    bodySmall = CaptionText,
    labelSmall = OverlineText,
)
