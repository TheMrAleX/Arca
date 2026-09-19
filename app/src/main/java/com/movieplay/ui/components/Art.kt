package com.movieplay.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.collectAsState
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import com.movieplay.ui.theme.AppTheme
import com.movieplay.ui.theme.DisplayFamily
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Pares oscuro→más oscuro de los marcadores del diseño; cada título cae siempre en el mismo. */
private val Placeholders = listOf(
    0xFF4C3A70 to 0xFF1A2233, 0xFF1C3A38 to 0xFF0A1413, 0xFF2A3326 to 0xFF0E1210,
    0xFF22304C to 0xFF0B1018, 0xFF4C301E to 0xFF17100A, 0xFF3A1E4C to 0xFF12080F,
    0xFF2E2E36 to 0xFF101013, 0xFF24404C to 0xFF0C1418, 0xFF1E3A4C to 0xFF0B1116,
    0xFF4A2323 to 0xFF150C0C, 0xFF33203C to 0xFF110A14, 0xFF22384C to 0xFF0A1014,
    0xFF3F2A1C to 0xFF140D08, 0xFF2C2540 to 0xFF0E0C14, 0xFF1F3340 to 0xFF0A1014,
    0xFF3C3420 to 0xFF12100A, 0xFF1E4046 to 0xFF0A1416, 0xFF24423E to 0xFF0A1413,
).map { (a, b) -> Color(a) to Color(b) }

fun placeholderColors(seed: String): Pair<Color, Color> = Placeholders[abs(seed.lowercase().hashCode()) % Placeholders.size]

/** Degradado lineal con ángulo CSS (0° = hacia arriba, 90° = hacia la derecha). */
fun Modifier.cssGradient(deg: Float, from: Color, to: Color): Modifier = drawBehind {
    val rad = Math.toRadians(deg.toDouble())
    val dx = sin(rad).toFloat()
    val dy = -cos(rad).toFloat()
    val half = (abs(size.width * dx) + abs(size.height * dy)) / 2
    val c = Offset(size.width / 2, size.height / 2)
    drawRect(Brush.linearGradient(listOf(from, to), c - Offset(dx, dy) * half, c + Offset(dx, dy) * half))
}

/** Rutas de miniatura propias (absolutas) o URIs de SAF. */
fun artModel(s: String?): Any? = when {
    s == null -> null
    s.startsWith("/") -> File(s)
    else -> s
}

/**
 * Carátula con el fallback del diseño: si no hay imagen, degradado de la paleta con el
 * título compuesto encima. Si la imagen es un fotograma (no un póster) se superpone
 * también el título sobre un velo, porque un fotograma no dice qué película es.
 */
@Composable
fun ArtBox(
    title: String,
    poster: String?,
    frame: String?,
    modifier: Modifier = Modifier,
    radius: Dp = 10.dp,
    titleSize: TextUnit = 13.sp,
    gradientDeg: Float = 160f,
    borderAlpha: Float = 0.07f,
    titleAlign: Alignment = Alignment.BottomStart,
    titlePadding: Dp = 10.dp,
    showTitle: Boolean = true,
    /** Desenfoque de la imagen (0 = nítida). Se pide en pequeño, así que no se lee ni sin RenderEffect. */
    blur: Dp = 0.dp,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val (a, b) = remember(title) { placeholderColors(title) }
    val shape = RoundedCornerShape(radius)
    val src = poster ?: frame
    val blurred = blur > 0.dp && src != null
    val ctx = LocalContext.current
    val model = remember(src, blurred) {
        when {
            src == null -> null
            blurred -> ImageRequest.Builder(ctx).data(artModel(src)).size(if (Build.VERSION.SDK_INT < 31) 12 else 80).build()
            else -> artModel(src)
        }
    }
    val painter = rememberAsyncImagePainter(model)
    val state by painter.state.collectAsState()
    val loaded = src != null && state is AsyncImagePainter.State.Success
    val isFrame = poster == null && frame != null
    Box(
        modifier
            .clip(shape)
            .cssGradient(gradientDeg, a, b)
            .border(1.dp, Color.White.copy(alpha = borderAlpha), shape),
    ) {
        if (src != null) {
            androidx.compose.foundation.Image(
                painter = painter, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
                    .then(if (blurred && Build.VERSION.SDK_INT >= 31) Modifier.blur(blur, BlurredEdgeTreatment(shape)) else Modifier),
            )
            // Un velo suave para que lo desenfocado no cante y el play siga leyéndose.
            if (blurred) Box(Modifier.fillMaxSize().background(Color(0xFF080A0D).copy(alpha = 0.28f)))
        }
        if (showTitle && (!loaded || isFrame)) {
            if (loaded) {
                val top = titleAlign == Alignment.TopStart
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            if (top) listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent, Color.Transparent)
                            else listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.7f)),
                        ),
                    ),
                )
            }
            Text(
                title,
                style = TextStyle(
                    fontFamily = DisplayFamily, fontWeight = FontWeight.Bold, fontSize = titleSize,
                    lineHeight = titleSize * 1.08f, letterSpacing = (-0.01).em,
                ),
                color = Color.White.copy(alpha = 0.92f),
                maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(titleAlign).padding(titlePadding),
            )
        }
        overlay()
    }
}

/** Las dos manchas de color de la paleta del título: el fondo cuando no hay foto. */
@Composable
private fun paletteBlobs(seed: String): Modifier {
    val bg = AppTheme.colors.bg
    val (a, _) = remember(seed) { placeholderColors(seed) }
    val (c, _) = remember(seed) { placeholderColors(seed.reversed() + "x") }
    return Modifier.drawBehind {
        drawRect(bg)
        drawCircle(
            Brush.radialGradient(listOf(a.copy(alpha = 0.95f), Color.Transparent), Offset(size.width * 0.25f, size.height * 0.2f), size.width * 0.9f),
            size.width * 0.9f, Offset(size.width * 0.25f, size.height * 0.2f),
        )
        drawCircle(
            Brush.radialGradient(listOf(c.copy(alpha = 0.8f), Color.Transparent), Offset(size.width * 0.9f, size.height * 0.35f), size.width * 0.7f),
            size.width * 0.7f, Offset(size.width * 0.9f, size.height * 0.35f),
        )
    }
}

/**
 * Una carátula vertical usada como fondo de cabecera: nítida y centrada, tan alta como el
 * hueco, con los lados y la parte de abajo fundidos hacia el fondo de la app. Para el arte
 * de temporada, que en TMDB solo existe en vertical.
 */
@Composable
fun PosterHero(image: String?, seed: String, modifier: Modifier = Modifier, height: Dp = 420.dp) {
    val bg = AppTheme.colors.bg
    Box(modifier.fillMaxWidth().height(height)) {
        Box(Modifier.fillMaxSize().then(paletteBlobs(seed)))
        if (image != null) {
            AsyncImage(
                model = artModel(image), contentDescription = null, contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.align(Alignment.TopCenter).fillMaxHeight().aspectRatio(2f / 3f),
            )
            // Los laterales de la carátula se deshacen en el fondo, que no llega a los bordes.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(
                        0f to bg, 0.16f to bg.copy(alpha = 0.55f), 0.30f to Color.Transparent,
                        0.70f to Color.Transparent, 0.84f to bg.copy(alpha = 0.55f), 1f to bg,
                    ),
                ),
            )
        }
        // Y por abajo, como el resto de cabeceras, para que el texto se lea.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to bg.copy(alpha = 0.30f), 0.38f to Color.Transparent,
                    0.74f to bg.copy(alpha = 0.88f), 1f to bg,
                ),
            ),
        )
    }
}

/**
 * El fondo difuminado: la carátula escalada, desenfocada y velada hacia `bg`.
 * Sin imagen, dos manchas de color de la paleta del título, como en los HTML.
 */
@Composable
fun Backdrop(
    image: String?,
    seed: String,
    modifier: Modifier = Modifier,
    height: Dp = 470.dp,
    horizontal: Boolean = false,
    /** Foto de fondo de verdad (TMDB o fanart.jpg): se ve nítida, como la portada de Netflix. */
    sharp: Boolean = false,
) {
    val bg = AppTheme.colors.bg
    val ctx = LocalContext.current
    Box(modifier.fillMaxWidth().height(height)) {
        Box(Modifier.fillMaxSize().then(paletteBlobs(seed)))
        if (image != null && sharp) {
            AsyncImage(
                model = artModel(image), contentDescription = null, contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize(),
            )
        } else if (image != null) {
            val lowRes = Build.VERSION.SDK_INT < 31
            val req = remember(image) {
                ImageRequest.Builder(ctx).data(artModel(image)).size(if (lowRes) 24 else 200).build()
            }
            AsyncImage(
                model = req, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
                    .then(if (lowRes) Modifier else Modifier.blur(AppTheme.sizes.backdropBlur, BlurredEdgeTreatment.Rectangle)),
                alpha = 0.9f,
            )
        }
        if (horizontal) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(0f to bg.copy(alpha = 0.96f), 0.45f to bg.copy(alpha = 0.72f), 1f to bg.copy(alpha = 0.25f)),
                ),
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0.55f to Color.Transparent, 1f to bg),
                ),
            )
        } else if (sharp && image != null) {
            // Nítida arriba y fundida con el fondo abajo, donde va el texto.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to bg.copy(alpha = 0.35f), 0.18f to bg.copy(alpha = 0.05f), 0.45f to bg.copy(alpha = 0.25f),
                        0.72f to bg.copy(alpha = 0.85f), 1f to bg,
                    ),
                ),
            )
        } else {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to bg.copy(alpha = 0.30f), 0.38f to bg.copy(alpha = 0.42f),
                        0.76f to bg.copy(alpha = 0.90f), 1f to bg,
                    ),
                ),
            )
        }
    }
}
