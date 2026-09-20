package com.themralex.arca.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.themralex.arca.data.model.Episode
import com.themralex.arca.ui.theme.AppIcons
import com.themralex.arca.ui.theme.AppTheme
import com.themralex.arca.ui.util.Fmt

/** Carátula 2:3 + línea de metadatos. 92×138 en fila, 112×168 en rejilla. */
@Composable
fun PosterCard(
    title: String,
    poster: String?,
    frame: String?,
    meta: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 92.dp,
    showTitleBelow: Boolean = false,
    badge: String? = null,
    progress: Float? = null,
    watched: Boolean = false,
) {
    Column(modifier.width(width).clip(RoundedCornerShape(10.dp)).onClick(onClick = onClick)) {
        ArtBox(
            title = title, poster = poster, frame = frame,
            modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                .shadow(12.dp, RoundedCornerShape(10.dp), ambientColor = Color.Black, spotColor = Color.Black),
            titleSize = if (width > 100.dp) 15.sp else 13.sp,
            titlePadding = if (width > 100.dp) 11.dp else 10.dp,
        ) {
            if (badge != null) {
                Text(
                    badge, style = label(9.5f, 800), color = Color(0xFFE4E7EC),
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF080A0D).copy(alpha = 0.65f)).padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            if (watched) {
                Box(
                    Modifier.align(Alignment.TopStart).padding(8.dp).size(20.dp).clip(CircleShape).background(Color(0xFF080A0D).copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(AppIcons.Check, "Vista", tint = AppTheme.colors.success, modifier = Modifier.size(12.dp)) }
            }
            if (progress != null && progress > 0f) {
                ProgressLine(
                    progress, Modifier.align(Alignment.BottomStart), height = 3.dp,
                    track = Color.White.copy(alpha = 0.2f), rounded = false,
                )
            }
        }
        if (showTitleBelow) {
            Text(
                title, style = label(12.5f, 700), color = AppTheme.colors.textPrimary, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 9.dp),
            )
        }
        if (meta != null) {
            Text(
                meta, style = label(11f, 500), color = AppTheme.colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = if (showTitleBelow) 3.dp else 8.dp),
            )
        }
    }
}

/** Botón de play redondo sobre imagen: fondo casi negro translúcido con borde claro. */
@Composable
fun PlayBubble(size: Dp = 38.dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(Color(0xFF080A0D).copy(alpha = 0.55f))
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(AppIcons.Play, "Reproducir", tint = AppTheme.colors.textPrimary, modifier = Modifier.size(size * 0.37f)) }
}

/**
 * Miniatura 16:9 de «Continuar»: play centrado, insignia `T2 · E04` si es episodio y
 * barra de progreso de 3 dp pegada al borde inferior.
 */
@Composable
fun ContinueCard(
    artTitle: String,
    image: String?,
    title: String,
    subtitle: String,
    progress: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 176.dp,
    badge: String? = null,
    onLongClick: (() -> Unit)? = null,
    /** Desenfoque de la miniatura, para lo que se esconde por spoilers. */
    blur: Dp = 0.dp,
) {
    @OptIn(ExperimentalFoundationApi::class)
    Column(
        modifier.width(width).clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        ArtBox(
            title = artTitle, poster = null, frame = image,
            modifier = Modifier.fillMaxWidth().height(width * 99f / 176f),
            radius = 12.dp, titleSize = 14.sp, gradientDeg = 150f, borderAlpha = 0.08f,
            titleAlign = Alignment.TopStart, titlePadding = 12.dp, blur = blur,
        ) {
            if (badge != null) {
                Text(
                    badge, style = label(10f, 800), color = Color(0xFFE4E7EC),
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF080A0D).copy(alpha = 0.6f)).padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
            PlayBubble(38.dp, Modifier.align(Alignment.Center))
            ProgressLine(progress, Modifier.align(Alignment.BottomStart), height = 3.dp, track = Color.White.copy(alpha = 0.2f), rounded = false)
        }
        Text(
            title, style = label(12.5f, 700), color = AppTheme.colors.textPrimary, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 9.dp),
        )
        Text(
            subtitle, style = label(11f, 500), color = AppTheme.colors.textMuted, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp),
        )
    }
}

/**
 * Fila de episodio con sus tres estados: visto, en curso, sin ver. Miniatura y título van en
 * una línea (centrados entre sí) y la sinopsis, si la hay, debajo y a todo el ancho.
 * Tocar la fila hace [onClick] (reproducir, en la ficha de la serie); «⋮» o pulsación larga,
 * [onMore] (el detalle con sus acciones). [onPlay], si se da, reproduce desde la miniatura.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EpisodeRow(
    showTitle: String,
    episode: Episode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMore: (() -> Unit)? = null,
    highlight: Boolean = false,
    /** Sinopsis debajo (en la ficha de la serie, si se descargó). */
    showOverview: Boolean = false,
    onPlay: (() -> Unit)? = null,
) {
    val c = AppTheme.colors
    val p = episode.progress
    val inProgress = p?.inProgress == true
    val watched = episode.watched
    val active = inProgress || highlight
    val shape = RoundedCornerShape(14.dp)
    val overview = episode.plot?.takeIf { showOverview && it.isNotBlank() }
    Column(
        modifier.fillMaxWidth().clip(shape)
            .background(Color.White.copy(alpha = if (active) 0.075f else 0.035f))
            .border(1.dp, Color.White.copy(alpha = if (active) 0.13f else 0.06f), shape)
            .combinedClickable(onClick = onClick, onLongClick = onMore)
            .padding(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ArtBox(
                title = "$showTitle ${episode.code}", poster = null, frame = episode.thumbPath,
                modifier = Modifier.size(if (overview != null) 124.dp else 108.dp, if (overview != null) 70.dp else 61.dp)
                    .then(if (onPlay != null) Modifier.clip(RoundedCornerShape(9.dp)).combinedClickable(onClick = onPlay) else Modifier),
                radius = 9.dp, gradientDeg = 150f, borderAlpha = 0f, showTitle = false,
                blur = if (episode.hidden) 12.dp else 0.dp,
            ) {
                if (inProgress) {
                    PlayBubble(30.dp, Modifier.align(Alignment.Center))
                    ProgressLine(p!!.fraction, Modifier.align(Alignment.BottomStart), height = 3.dp, track = Color.White.copy(alpha = 0.22f), rounded = false)
                } else if (watched) {
                    Box(
                        Modifier.align(Alignment.BottomEnd).padding(6.dp).size(18.dp).clip(CircleShape).background(Color(0xFF080A0D).copy(alpha = 0.7f)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(AppIcons.Check, "Visto", tint = c.textSecondary, modifier = Modifier.size(11.dp)) }
                } else if (episode.hidden) {
                    PlayBubble(26.dp, Modifier.align(Alignment.Center))
                    Icon(
                        AppIcons.EyeOff, "Oculto para no destriparte la serie", tint = c.textFaint,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(13.dp),
                    )
                } else if (episode.thumbPath != null && onMore != null) {
                    PlayBubble(26.dp, Modifier.align(Alignment.Center))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${episode.code} · ${episode.displayTitle}",
                    style = label(13f, if (inProgress) 800 else 700),
                    color = when {
                        inProgress -> c.textHi
                        watched -> c.textSecondary
                        else -> c.textPrimary
                    },
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                val sub = when {
                    inProgress -> Fmt.remaining(p!!.remainingMs)
                    watched -> listOfNotNull(episode.effectiveDurationMs.takeIf { it > 0 }?.let { Fmt.duration(it) }, "Visto").joinToString(" · ")
                    else -> listOfNotNull(
                        episode.effectiveDurationMs.takeIf { it > 0 }?.let { Fmt.duration(it) },
                        episode.quality, episode.audio.firstOrNull()?.shortAudio,
                    ).joinToString(" · ").ifEmpty { episode.fileName }
                }
                Text(
                    sub, style = label(11f, if (inProgress) 600 else 500),
                    color = when {
                        inProgress -> c.resume
                        watched -> Color(0xFF7E8691)
                        else -> c.textFaint
                    },
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (onMore != null) {
                RoundIcon(AppIcons.More, "Detalles y opciones", onMore, size = 36.dp, iconSize = 17.dp, tint = c.textMuted)
            }
        }
        if (overview != null) {
            Text(
                overview, style = label(12f, 500).copy(lineHeight = 17.sp), color = Color(0xFF9BA2AC),
                maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 9.dp, bottom = 2.dp),
            )
        }
    }
}
