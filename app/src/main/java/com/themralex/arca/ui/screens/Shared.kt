package com.themralex.arca.ui.screens

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.themralex.arca.data.model.Episode
import com.themralex.arca.data.model.Movie
import com.themralex.arca.data.model.Show
import com.themralex.arca.ui.isLandscape
import com.themralex.arca.ui.util.Fmt

/** Alto de la barra de estado: el «padding-top: 44px» de los HTML. */
@Composable
fun statusTop(): Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

/** Hueco que dejar debajo del contenido de una pantalla de nivel superior. */
@Composable
fun bottomBarSpace(): Dp {
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return if (isLandscape()) nav + 16.dp else nav + 74.dp + 16.dp
}

@Composable
fun navBottom(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** Fila: "1 h 38 · 4K". Rejilla (con año): "2023 · 1 h 38". */
fun Movie.meta(withYear: Boolean = false): String {
    val dur = effectiveDurationMs.takeIf { it > 0 }?.let { Fmt.duration(it) }
    val parts = if (withYear) listOfNotNull(year?.toString(), dur) else listOfNotNull(dur, quality)
    return parts.joinToString(" · ").ifEmpty { year?.toString() ?: "Sin analizar" }
}

/** "3 temp. · 24 ep." */
fun Show.meta(): String = "${seasons.size} temp. · ${episodes.size} ep."

/** "Temporada 2 · Episodio 4 — El pozo seco". */
fun Episode.longLabel(): String = buildString {
    append("Temporada $season · Episodio $number")
    if (numberEnd != null) append("-$numberEnd")
    title?.takeIf { !hidden }?.let { append(" — $it") }
}

/** "2022–2024 · 2 temporadas · 18 episodios". */
fun Show.longMeta(): String = listOfNotNull(
    yearsLabel,
    Fmt.plural(seasons.size, "temporada", "temporadas"),
    Fmt.plural(episodes.size, "episodio", "episodios"),
).joinToString(" · ")
