package com.themralex.arca.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.themralex.arca.data.db.FileEntity
import com.themralex.arca.data.model.Episode
import com.themralex.arca.data.model.Movie
import com.themralex.arca.data.model.Show
import com.themralex.arca.data.model.TrackInfo
import com.themralex.arca.data.parse.Languages
import com.themralex.arca.ui.LocalContainer
import com.themralex.arca.ui.Nav
import com.themralex.arca.ui.isLandscape
import com.themralex.arca.ui.components.AppSheet
import com.themralex.arca.ui.components.AppSwitch
import com.themralex.arca.ui.components.ArtPickerSheet
import com.themralex.arca.ui.components.ArtBox
import com.themralex.arca.ui.components.Backdrop
import com.themralex.arca.ui.components.EmptyState
import com.themralex.arca.ui.components.EpisodeRow
import com.themralex.arca.ui.components.metaLangName
import com.themralex.arca.ui.components.rememberMetaFlow
import com.themralex.arca.ui.components.MetaStatusCard
import com.themralex.arca.ui.components.MetaDownloadButton
import com.themralex.arca.ui.components.MetaFlow
import com.themralex.arca.ui.components.FileInfoSheet
import com.themralex.arca.ui.components.GlassPill
import com.themralex.arca.ui.components.PosterCard
import com.themralex.arca.ui.components.PosterHero
import com.themralex.arca.ui.components.PrimaryPill
import com.themralex.arca.ui.components.ProgressLine
import com.themralex.arca.ui.components.RoundIcon
import com.themralex.arca.ui.components.SettingsGroup
import com.themralex.arca.ui.components.Overline
import com.themralex.arca.ui.components.SettingsRow
import com.themralex.arca.ui.components.SheetContent
import com.themralex.arca.ui.components.label
import com.themralex.arca.ui.components.onClick
import com.themralex.arca.ui.theme.AppIcons
import com.themralex.arca.ui.theme.AppTheme
import com.themralex.arca.ui.theme.DisplayM
import com.themralex.arca.ui.theme.DisplayS
import com.themralex.arca.ui.theme.MonoText
import com.themralex.arca.ui.util.Fmt
import kotlinx.coroutines.launch

// ------------------------------------------------------------------ cabecera común

@Composable
private fun DetailTopBar(nav: Nav, onInfo: (() -> Unit)? = null, meta: MetaFlow? = null, onMore: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = statusTop()).height(44.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIcon(AppIcons.Back, "Volver", nav::back, size = 40.dp, iconSize = 18.dp, glass = true, tint = AppTheme.colors.textPrimary)
        Spacer(Modifier.weight(1f))
        if (meta != null) {
            MetaDownloadButton(meta)
            Spacer(Modifier.width(8.dp))
        }
        if (onInfo != null) {
            RoundIcon(AppIcons.Info, "Información del archivo", onInfo, size = 40.dp, iconSize = 18.dp, glass = true, tint = AppTheme.colors.textPrimary)
            Spacer(Modifier.width(8.dp))
        }
        RoundIcon(AppIcons.More, "Más opciones", onMore, size = 40.dp, iconSize = 18.dp, glass = true, tint = AppTheme.colors.textPrimary)
    }
}

@Composable
private fun DetailHeader(
    title: String, poster: String?, frame: String?, posterW: Dp,
    lines: @Composable () -> Unit,
) {
    Row(verticalAlignment = Alignment.Bottom) {
        ArtBox(
            title, poster, frame,
            Modifier.size(posterW, posterW * 1.5f).shadow(18.dp, RoundedCornerShape(12.dp), ambientColor = Color.Black, spotColor = Color.Black),
            radius = 12.dp, titleSize = if (posterW > 110.dp) 16.sp else 15.sp, titlePadding = 11.dp, borderAlpha = 0.10f,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = DisplayM.copy(fontSize = if (posterW > 110.dp) 27.sp else 26.sp, lineHeight = 28.sp), color = AppTheme.colors.textHi, maxLines = 3, overflow = TextOverflow.Ellipsis)
            lines()
        }
    }
}

@Composable
private fun Chip(text: String) {
    Text(
        text, style = label(11f, 700), color = Color(0xFFD6DAE0),
        modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.11f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun NotFound(nav: Nav) {
    Column(Modifier.fillMaxSize()) {
        DetailTopBar(nav) {}
        Spacer(Modifier.height(120.dp))
        EmptyState("Ya no está aquí", "Este título ha desaparecido de la biblioteca: quizá se movió o se borró el archivo.", action = null)
    }
}

// ------------------------------------------------------------------ película

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MovieScreen(nav: Nav, id: Long) {
    val c = LocalContainer.current
    val lib by c.repo.library.collectAsStateWithLifecycle()
    val movie = lib.movieById[id]
    val file by remember(id) { c.repo.db.files().flow(id) }.collectAsState(null)
    val extSubs by remember(id) { c.repo.db.files().subtitlesFlow(id) }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    var art by remember { mutableStateOf(false) }
    if (movie == null) {
        if (lib.loaded) NotFound(nav)
        return
    }
    val p = movie.progress
    val theme = AppTheme.colors
    val metaFlow = rememberMetaFlow(movie.metaKey, movie.title) { lang, tmdbId, q -> c.meta.downloadMovie(movie, lang, tmdbId, q) }
    val sameFolder = remember(lib, id) {
        lib.movies.filter { it.id != id && it.folderId == movie.folderId && it.parentDocId == movie.parentDocId }
            .ifEmpty { lib.movies.filter { it.id != id && it.folderId == movie.folderId } }
            .sortedBy { it.title }.take(20)
    }
    val landscape = isLandscape()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box {
                Backdrop(movie.backdrop, movie.title, height = 420.dp, sharp = movie.fanartUri != null)
                Column(
                    Modifier.padding(top = statusTop() + 44.dp + if (landscape) 24.dp else 120.dp).padding(horizontal = 16.dp)
                        .then(if (landscape) Modifier.widthIn(max = 640.dp) else Modifier),
                ) {
                    DetailHeader(movie.title, movie.posterUri, movie.thumbPath, 116.dp) {
                        val line = listOfNotNull(
                            movie.year?.toString(),
                            movie.effectiveDurationMs.takeIf { it > 0 }?.let { Fmt.durationLong(it) },
                            listOfNotNull(movie.quality, movie.hdr?.let { if (it == "HDR10") "HDR" else it }).joinToString(" ").ifEmpty { null },
                        ).joinToString(" · ")
                        if (line.isNotEmpty()) Text(line, style = label(12f, 600), color = theme.textSecondary, modifier = Modifier.padding(top = 9.dp))
                        if (movie.genres.isNotEmpty()) {
                            FlowRow(Modifier.padding(top = 11.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                movie.genres.take(3).forEach { Chip(it) }
                            }
                        }
                    }
                    MetaStatusCard(metaFlow, Modifier.padding(top = 16.dp))
                    if (p != null && p.inProgress) {
                        Spacer(Modifier.height(20.dp))
                        ProgressLine(p.fraction)
                        Row(Modifier.fillMaxWidth().padding(top = 7.dp)) {
                            Text("Te quedaste en ${Fmt.clock(p.positionMs)}", style = label(11.5f, 600), color = theme.textMuted, modifier = Modifier.weight(1f))
                            Text(Fmt.remaining(p.remainingMs), style = label(11.5f, 600), color = theme.textMuted)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        val watched = p?.watched == true
                        when {
                            p?.inProgress == true -> {
                                PrimaryPill("Reanudar", { nav.play(id) }, icon = AppIcons.Play)
                                GlassPill("Desde el inicio", { nav.play(id, fromStart = true) }, fontSize = 13f)
                            }
                            watched -> PrimaryPill("Volver a ver", { nav.play(id, fromStart = true) }, icon = AppIcons.Play)
                            else -> PrimaryPill("Reproducir", { nav.play(id, fromStart = true) }, icon = AppIcons.Play)
                        }
                        RoundIcon(
                            AppIcons.Check, if (watched) "Marcar como no vista" else "Marcar como vista",
                            { scope.launch { c.repo.setWatched(listOf(id), !watched) } },
                            size = 48.dp, iconSize = 19.dp, glass = !watched,
                            tint = if (watched) theme.onAccent else theme.textPrimary,
                            modifier = if (watched) Modifier.clip(CircleShape).background(theme.success) else Modifier,
                        )
                    }
                    if (!movie.plot.isNullOrBlank()) {
                        Text(
                            movie.plot, style = label(13f, 500).copy(lineHeight = 19.5.sp), color = Color(0xFFB9BFC8),
                            modifier = Modifier.padding(top = 20.dp),
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    TechSheet(file, movie.audio, movie.subs, extSubs)
                }
            }
            if (sameFolder.isNotEmpty()) {
                Text(
                    "De la misma carpeta", style = DisplayS.copy(fontSize = 17.sp), color = theme.textPrimary,
                    modifier = Modifier.padding(start = 16.dp, top = 18.dp),
                )
                LazyRow(
                    Modifier.padding(top = 12.dp), contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(sameFolder, key = { it.id }) { m ->
                        PosterCard(m.title, m.posterUri, m.thumbPath, m.meta(), { nav.movie(m.id) })
                    }
                }
            }
            Spacer(Modifier.height(navBottom() + 24.dp))
        }
        DetailTopBar(nav, onInfo = { info = true }, meta = metaFlow.takeIf { movie.metaLang == null || it.progress?.running == true }) { menu = true }
    }
    if (info) FileInfoSheet(id, { info = false }, onFix = { info = false; nav.review(fileId = id) })
    if (menu) {
        AppSheet({ menu = false }) {
            MenuSheet(movie.title) {
                val watched = p?.watched == true
                MenuGroup("Mi progreso", first = true) {
                    SettingsRow(if (watched) "Marcar como no vista" else "Marcar como vista", divider = false, icon = AppIcons.Check, onClick = {
                        menu = false; scope.launch { c.repo.setWatched(listOf(id), !watched) }
                    })
                    if (p?.inProgress == true) SettingsRow("Quitar de «Continuar»", icon = AppIcons.Close, onClick = {
                        menu = false; scope.launch { c.repo.removeFromContinue(id) }
                    })
                }
                MenuGroup("Carátulas y datos") {
                    MetaMenuRows(metaFlow, movie.metaLang) { menu = false }
                    SettingsRow("Cambiar carátula o fondo", icon = AppIcons.Image, onClick = { menu = false; art = true })
                }
                MenuGroup("El archivo") {
                    SettingsRow("Información del archivo", divider = false, icon = AppIcons.Info, onClick = { menu = false; info = true })
                    SettingsRow("Ver la carpeta", icon = AppIcons.Folder, onClick = { menu = false; nav.folder(movie.folderId) })
                    SettingsRow("Corregir identificación", icon = AppIcons.Edit, onClick = { menu = false; nav.review(fileId = id) })
                    SettingsRow("Ocultar de la biblioteca", icon = AppIcons.EyeOff, subtitle = "El archivo no se toca; solo deja de salir aquí", onClick = {
                        menu = false; scope.launch { c.repo.hideFile(id); nav.back() }
                    })
                }
            }
        }
    }
    if (art) ArtPickerSheet(movie.metaKey, isTv = false) { art = false }
}

/** Ficha técnica: lo que un reproductor local debe enseñar y los demás esconden. */
@Composable
fun TechSheet(file: FileEntity?, audio: List<TrackInfo>, subs: List<TrackInfo>, extSubs: List<FileEntity>, modifier: Modifier = Modifier) {
    if (file == null) return
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(AppTheme.colors.surface).border(1.dp, AppTheme.colors.border, shape)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TechRow("Archivo", file.name, mono = true)
        val video = if (!file.probed) "Analizando…" else listOfNotNull(
            file.videoCodec?.let { if (file.bitDepth > 8) "$it ${file.bitDepth} bits" else it },
            file.hdr,
            if (file.width > 0) "${file.width}×${file.height}" else null,
            Fmt.size(file.size),
        ).joinToString(" · ")
        TechRow("Vídeo", video)
        if (file.probed) {
            TechRow("Audio", audio.joinToString(" · ") { t -> t.shortAudio + (t.codec?.let { " ($it)" } ?: "") }.ifEmpty { "Sin pistas de audio" })
            val subsText = (subs.map { t -> Languages.short(t.lang) + if (t.forced) " forzados" else "" } +
                extSubs.map { s -> Languages.short(s.subtitleLang) + (if (s.subtitleForced) " forzados" else "") + " (.${s.name.substringAfterLast('.')})" })
                .joinToString(" · ").ifEmpty { "Ninguno" }
            TechRow("Subs", subsText)
            if (file.durationMs > 0) TechRow("Duración", Fmt.clock(file.durationMs))
        }
    }
}

@Composable
private fun TechRow(k: String, v: String, mono: Boolean = false) {
    Row {
        Text(
            k.uppercase(), style = label(10.5f, 800).copy(letterSpacing = 0.08.em), color = Color(0xFF7E8691),
            modifier = Modifier.width(74.dp).padding(top = 1.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            v, style = if (mono) MonoText.copy(fontSize = 11.sp, color = Color(0xFFD6DAE0)) else label(11.5f, 600), color = Color(0xFFD6DAE0),
            maxLines = if (mono) 2 else 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
    }
}

// ------------------------------------------------------------------ serie

@Composable
fun ShowScreen(nav: Nav, id: Long) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val lib by c.repo.library.collectAsStateWithLifecycle()
    val settings by c.prefs.settings.collectAsStateWithLifecycle()
    val show = lib.showById[id]
    val scope = rememberCoroutineScope()
    var art by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var epSheetId by remember { mutableStateOf<Long?>(null) }
    var infoFor by remember { mutableStateOf<Long?>(null) }
    if (show == null) {
        if (lib.loaded) NotFound(nav)
        return
    }
    val theme = AppTheme.colors
    val metaFlow = rememberMetaFlow(show.metaKey, show.title) { lang, tmdbId, q -> c.meta.downloadShow(show, lang, tmdbId, q) }
    var plotOpen by rememberSaveable { mutableStateOf(false) }
    val target = show.resumeTarget
    var season by rememberSaveable(id) { mutableIntStateOf(target?.season ?: show.seasons.firstOrNull() ?: 1) }
    if (season !in show.seasons && show.seasons.isNotEmpty()) season = show.seasons.first()
    var descending by rememberSaveable { mutableStateOf(false) }
    val eps = show.episodes.filter { it.season == season }.let { if (descending) it.reversed() else it }
    val landscape = isLandscape()

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box {
                // El fondo sigue a la temporada que miras. TMDB solo tiene carátula vertical por
                // temporada, así que va nítida y centrada, fundida por los lados con el fondo.
                val seasonPoster = show.seasonPosters[season]?.takeIf { settings.seasonArt }
                Crossfade(seasonPoster, animationSpec = tween(320), label = "hero") { poster ->
                    if (poster != null) PosterHero(poster, show.title, height = 420.dp)
                    else Backdrop(show.backdrop, show.title, height = 420.dp, sharp = show.fanartUri != null)
                }
                Column(
                    Modifier.padding(top = statusTop() + 44.dp + if (landscape) 24.dp else 104.dp).padding(horizontal = 16.dp)
                        .then(if (landscape) Modifier.widthIn(max = 640.dp) else Modifier),
                ) {
                    DetailHeader(show.title, show.posterUri, show.art, 104.dp) {
                        Text(show.longMeta(), style = label(12f, 600), color = theme.textSecondary, modifier = Modifier.padding(top = 9.dp))
                        val progressLine = when {
                            show.finished -> "Vista entera"
                            show.started -> "${show.watchedCount} de ${show.episodes.size} vistos · ${Fmt.remainingLower(show.remainingMs)}"
                            else -> show.remainingMs.takeIf { it > 0 }?.let { "Sin empezar · ${Fmt.duration(it)} en total" } ?: "Sin empezar"
                        }
                        Text(progressLine, style = label(11.5f, 500), color = Color(0xFF9BA2AC), modifier = Modifier.padding(top = 10.dp))
                    }
                    MetaStatusCard(metaFlow, Modifier.padding(top = 16.dp))
                    if (!show.plot.isNullOrBlank()) {
                        Text(
                            show.plot, style = label(13f, 500).copy(lineHeight = 19.5.sp), color = Color(0xFFB9BFC8),
                            maxLines = if (plotOpen) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 16.dp).clip(RoundedCornerShape(8.dp)).onClick { plotOpen = !plotOpen },
                        )
                    }
                    if (target != null) {
                        Spacer(Modifier.height(18.dp))
                        ResumeRow(show, target) { nav.play(target.id, fromStart = !(target.progress?.inProgress ?: false)) }
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(show.seasons) { s -> SeasonChip("T$s", s == season) { season = s } }
                        }
                        Spacer(Modifier.width(8.dp))
                        RoundIcon(
                            AppIcons.Sort, "Ordenar episodios", { descending = !descending }, size = 38.dp, iconSize = 17.dp,
                            tint = theme.textSecondary,
                            modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.07f)).border(1.dp, Color.White.copy(alpha = 0.11f), CircleShape),
                        )
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.Bottom) {
                        Text("Temporada $season", style = DisplayS.copy(fontSize = 17.sp), color = theme.textPrimary, modifier = Modifier.weight(1f))
                        val total = eps.sumOf { it.effectiveDurationMs }
                        Text(
                            listOfNotNull(Fmt.plural(eps.size, "episodio", "episodios"), total.takeIf { it > 0 }?.let { Fmt.duration(it) }).joinToString(" · "),
                            style = label(11.5f, 600), color = theme.textFaint,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        eps.forEach { e ->
                            EpisodeRow(
                                show.title, e, onClick = { nav.play(e.id, fromStart = e.watched) },
                                onMore = { epSheetId = e.id }, highlight = e.id == show.nextUp?.id, showOverview = true,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(navBottom() + 24.dp))
        }
        DetailTopBar(nav, meta = metaFlow.takeIf { show.metaLang == null || it.progress?.running == true }) { menu = true }
    }

    if (menu) {
        AppSheet({ menu = false }) {
            MenuSheet(show.title) {
                MenuGroup("Mi progreso", first = true) {
                    SettingsRow(if (show.finished) "Marcar serie como no vista" else "Marcar serie como vista", divider = false, icon = AppIcons.Check, onClick = {
                        menu = false; scope.launch { c.repo.setWatched(show.episodes.map { it.id }, !show.finished) }
                    })
                    val seasonEps = show.episodes.filter { it.season == season }
                    val seasonDone = seasonEps.all { it.watched }
                    SettingsRow(if (seasonDone) "Marcar T$season como no vista" else "Marcar T$season como vista", icon = AppIcons.Check, onClick = {
                        menu = false; scope.launch { c.repo.setWatched(seasonEps.map { it.id }, !seasonDone) }
                    })
                }
                MenuGroup("Carátulas y datos") {
                    MetaMenuRows(metaFlow, show.metaLang) { menu = false }
                    show.episodeSourceUrl?.let { url ->
                        SettingsRow(
                            "Wikipedia en español", icon = AppIcons.Info,
                            subtitle = "Títulos y sinopsis · CC BY-SA",
                            onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } },
                        )
                    }
                    show.episodeStructureUrl?.let { url ->
                        SettingsRow(
                            "TVmaze", icon = AppIcons.Info,
                            subtitle = "Orden de temporadas · CC BY-SA",
                            onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } },
                        )
                    }
                    SettingsRow("Cambiar carátula o fondo", icon = AppIcons.Image, onClick = { menu = false; art = true })
                }
                MenuGroup("Cómo se ve") {
                    SettingsRow(
                        "Sin spoilers en esta serie", divider = false, icon = AppIcons.EyeOff,
                        subtitle = "Esconde foto, título y sinopsis de lo que aún no has visto",
                        trailing = {
                            AppSwitch(settings.spoiler.on(show.titleKey), { v: Boolean ->
                                // Si coincide con el ajuste general, la serie deja de llevarse aparte.
                                scope.launch { c.prefs.setSpoilerShow(show.titleKey, v.takeIf { it != settings.spoilerFree }) }
                            })
                        },
                    )
                }
                MenuGroup("Los archivos") {
                    SettingsRow("Ver la carpeta", divider = false, icon = AppIcons.Folder, onClick = {
                        menu = false; show.episodes.firstOrNull()?.let { nav.folder(it.folderId) }
                    })
                }
            }
        }
    }
    if (art) ArtPickerSheet(show.metaKey, isTv = true) { art = false }
    infoFor?.let { fid -> FileInfoSheet(fid, { infoFor = null }, onFix = { infoFor = null; nav.review(fileId = fid) }) }
    show.episodes.firstOrNull { it.id == epSheetId }?.let { e ->
        EpisodeSheet(
            show, e, onDismiss = { epSheetId = null },
            onPlay = { fromStart -> epSheetId = null; nav.play(e.id, fromStart) },
            onWatched = { scope.launch { c.repo.setWatched(listOf(e.id), !e.watched) } },
            onWatchedUntil = { scope.launch { c.repo.setWatched((show.episodes.takeWhile { it.id != e.id } + e).map { it.id }, true) } },
            onInfo = { epSheetId = null; infoFor = e.id },
            onFix = { epSheetId = null; nav.review(fileId = e.id) },
        )
    }
}

/** Detalle de un episodio: foto grande, sinopsis, reproducir y lo que se puede hacer con él. */
@Composable
private fun EpisodeSheet(
    show: Show,
    episode: Episode,
    onDismiss: () -> Unit,
    onPlay: (fromStart: Boolean) -> Unit,
    onWatched: () -> Unit,
    onWatchedUntil: () -> Unit,
    onInfo: () -> Unit,
    onFix: () -> Unit,
) {
    val c = AppTheme.colors
    // «Sin spoilers» esconde foto, título y sinopsis; desde aquí se pueden enseñar si se quiere.
    var revealed by remember(episode.id) { mutableStateOf(false) }
    val hidden = episode.hidden && !revealed
    val e = if (revealed) episode.reveal() else episode
    val p = e.progress
    val resuming = p?.inProgress == true
    AppSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            ArtBox(
                "${show.title} ${e.code}", null, e.thumbPath,
                Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)).onClick { onPlay(!resuming) },
                radius = 14.dp, gradientDeg = 150f, borderAlpha = 0.08f, showTitle = false,
                blur = if (hidden) 28.dp else 0.dp,
            ) {
                com.themralex.arca.ui.components.PlayBubble(54.dp, Modifier.align(Alignment.Center))
                if (resuming) ProgressLine(p!!.fraction, Modifier.align(Alignment.BottomStart), height = 4.dp, track = Color.White.copy(alpha = 0.22f), rounded = false)
            }
            Text(
                "${show.title} · T${e.season} · ${e.code}".uppercase(), style = com.themralex.arca.ui.theme.OverlineText, color = c.accent,
                modifier = Modifier.padding(top = 16.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(e.displayTitle, style = DisplayM.copy(fontSize = 22.sp, lineHeight = 25.sp), color = c.textHi, modifier = Modifier.padding(top = 6.dp))
            val meta = listOfNotNull(
                e.effectiveDurationMs.takeIf { it > 0 }?.let { Fmt.durationLong(it) }, e.quality,
                e.audio.firstOrNull()?.shortAudio, if (e.watched) "Visto" else null,
            ).joinToString(" · ")
            if (meta.isNotEmpty()) Text(meta, style = label(12f, 600), color = c.textMuted, modifier = Modifier.padding(top = 6.dp))
            if (resuming) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    Text("Te quedaste en ${Fmt.clock(p!!.positionMs)}", style = label(11.5f, 600), color = c.textMuted, modifier = Modifier.weight(1f))
                    Text(Fmt.remaining(p.remainingMs), style = label(11.5f, 600), color = c.resume)
                }
            }
            if (hidden) {
                Text(
                    "Aún no lo has visto: escondo su foto, su título y su sinopsis.",
                    style = label(13f, 500).copy(lineHeight = 19.sp), color = c.textMuted, modifier = Modifier.padding(top = 12.dp),
                )
            }
            e.plot?.takeIf { it.isNotBlank() }?.let { plot ->
                Text(plot, style = label(13.5f, 500).copy(lineHeight = 20.sp), color = Color(0xFFC2C8D0), modifier = Modifier.padding(top = 12.dp))
            }
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    resuming -> {
                        PrimaryPill("Reanudar", { onPlay(false) }, Modifier.weight(1f), icon = AppIcons.Play)
                        GlassPill("Desde el inicio", { onPlay(true) }, fontSize = 13f)
                    }
                    e.watched -> PrimaryPill("Volver a ver", { onPlay(true) }, Modifier.weight(1f), icon = AppIcons.Play)
                    else -> PrimaryPill("Reproducir", { onPlay(true) }, Modifier.weight(1f), icon = AppIcons.Play)
                }
            }
            Spacer(Modifier.height(6.dp))
            MenuGroup("Mi progreso") {
                if (hidden) SettingsRow("Enséñamelo de todos modos", divider = false, icon = AppIcons.Eye, onClick = { revealed = true })
                SettingsRow(
                    if (e.watched) "Marcar como no visto" else "Marcar como visto",
                    divider = hidden, icon = AppIcons.Check, onClick = onWatched,
                )
                SettingsRow("Marcar como visto hasta aquí", icon = AppIcons.History, onClick = onWatchedUntil)
            }
            MenuGroup("El archivo") {
                SettingsRow("Información del archivo", divider = false, icon = AppIcons.Info, subtitle = e.fileName, onClick = onInfo)
                SettingsRow("Corregir temporada o episodio", icon = AppIcons.Edit, onClick = onFix)
            }
        }
    }
}

@Composable
private fun SeasonChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    Box(
        Modifier.height(38.dp).clip(CircleShape)
            .background(if (selected) c.accent else Color.White.copy(alpha = 0.07f))
            .border(1.dp, if (selected) c.accent else Color.White.copy(alpha = 0.11f), CircleShape)
            .onClick(onClick = onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = label(13f, if (selected) 800 else 700), color = if (selected) c.onAccent else c.textMuted)
    }
}

@Composable
private fun ResumeRow(show: Show, e: Episode, onClick: () -> Unit) {
    val c = AppTheme.colors
    val p = e.progress
    val resuming = p?.inProgress == true
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape).onClick(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
            Icon(AppIcons.Play, null, tint = c.onAccent, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            val verb = when {
                resuming -> "Reanudar"
                show.finished -> "Volver a ver"
                show.started -> "Seguir con"
                else -> "Empezar"
            }
            Text("$verb T${e.season} · ${e.code}", style = label(13.5f, 800).copy(letterSpacing = (-0.01).em), color = c.textPrimary)
            val detail = when {
                resuming -> "${e.displayTitle} — ${Fmt.remainingLower(p!!.remainingMs)}"
                e.effectiveDurationMs > 0 -> "${e.displayTitle} — ${Fmt.duration(e.effectiveDurationMs)}"
                else -> e.displayTitle
            }
            Text(detail, style = label(11.5f, 500), color = c.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
        }
        Icon(AppIcons.ChevronRight, null, tint = c.textMuted, modifier = Modifier.size(16.dp))
    }
}

/**
 * El menú «⋮» de una ficha: mismo sitio de siempre, pero por temas. Lleva su propio scroll
 * porque con los grupos ya no siempre cabe de una vez en pantallas cortas.
 */
@Composable
private fun MenuSheet(title: String, content: @Composable ColumnScope.() -> Unit) {
    SheetContent(title) {
        Column(Modifier.verticalScroll(rememberScrollState()), content = content)
    }
}

/** Un tema del menú: su rótulo y la tarjeta con sus filas. */
@Composable
private fun MenuGroup(title: String, first: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Overline(title, Modifier.padding(top = if (first) 0.dp else 16.dp, bottom = 8.dp))
    SettingsGroup(content = content)
}

/** Filas del menú «⋮» para los metadatos de internet. */
@Composable
private fun MetaMenuRows(flow: MetaFlow, lang: String?, close: () -> Unit) {
    SettingsRow(
        if (lang == null) "Descargar carátulas y datos" else "Volver a descargar los datos",
        divider = false, icon = AppIcons.Download, subtitle = lang?.let { "Ahora en ${metaLangName(it).lowercase()}" },
        onClick = { close(); flow.start() },
    )
    SettingsRow("Buscar en TMDB con otro nombre", icon = AppIcons.Search, onClick = { close(); flow.searchManually() })
    if (lang != null) SettingsRow("Cambiar el idioma de los datos", icon = AppIcons.Refresh, onClick = { close(); flow.chooseLanguage() })
}
