// Tipografía del centro multimedia local.
// Bricolage Grotesque para titulares, Manrope para todo lo demás, monoespaciada
// del sistema para nombres de archivo (es lo que deja leer un S01E02 de un vistazo).
//
// Requiere la dependencia de Downloadable Fonts:
//   implementation("androidx.compose.ui:ui-text-google-fonts:<versión>")
// y en res/values/font_certs.xml los certificados del proveedor de Google Fonts.
// Si prefieres empaquetar los .ttf, sustituye los FontFamily por Font(R.font.…).

package com.example.mediateca.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

private val provider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs,
)

private val bricolage = GoogleFont("Bricolage Grotesque")
private val manrope = GoogleFont("Manrope")

val DisplayFamily = FontFamily(
    Font(googleFont = bricolage, fontProvider = provider, weight = FontWeight.Bold),
    Font(googleFont = bricolage, fontProvider = provider, weight = FontWeight.ExtraBold),
)

val BodyFamily = FontFamily(
    Font(googleFont = manrope, fontProvider = provider, weight = FontWeight.Normal),
    Font(googleFont = manrope, fontProvider = provider, weight = FontWeight.Medium),
    Font(googleFont = manrope, fontProvider = provider, weight = FontWeight.SemiBold),
    Font(googleFont = manrope, fontProvider = provider, weight = FontWeight.Bold),
    Font(googleFont = manrope, fontProvider = provider, weight = FontWeight.ExtraBold),
)

val MonoFamily = FontFamily.Monospace

/** Titular de la primera apertura. */
val DisplayXl = TextStyle(
    fontFamily = DisplayFamily, fontWeight = FontWeight.ExtraBold,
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

/** Números que cambian en vivo (tiempos del reproductor): sin salto de ancho. */
val TimeText = TextStyle(
    fontFamily = BodyFamily, fontWeight = FontWeight.Bold,
    fontSize = 12.sp, lineHeight = 16.sp,
)

val MediatecaTypography = Typography(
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
