package com.themralex.arca.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.themralex.arca.data.model.ContinueItem
import com.themralex.arca.data.model.Library
import com.themralex.arca.data.model.Movie
import com.themralex.arca.data.model.Show
import com.themralex.arca.data.scan.ScanState
import com.themralex.arca.ui.LocalContainer
import com.themralex.arca.ui.Nav
import com.themralex.arca.ui.isLandscape
import com.themralex.arca.ui.components.AppLogo
import com.themralex.arca.ui.components.AppName
import com.themralex.arca.ui.components.AppSheet
import com.themralex.arca.ui.components.Avatar
import com.themralex.arca.ui.components.Backdrop
import com.themralex.arca.ui.components.ContinueCard
import com.themralex.arca.ui.components.EmptyState
import com.themralex.arca.ui.components.GlassPill
import com.themralex.arca.ui.components.NoteCard
import com.themralex.arca.ui.components.Overline
import com.themralex.arca.ui.components.PosterCard
import com.themralex.arca.ui.components.PrimaryPill
import com.themralex.arca.ui.components.ProgressLine
import com.themralex.arca.ui.components.ScanBanner
import com.themralex.arca.ui.components.SectionHeader
import com.themralex.arca.ui.components.SettingsGroup
import com.themralex.arca.ui.components.SettingsRow
import com.themralex.arca.ui.components.SheetContent
import com.themralex.arca.ui.components.glassStyle
import com.themralex.arca.ui.components.label
import com.themralex.arca.ui.components.rememberAddFolder
import com.themralex.arca.ui.theme.AppIcons
import com.themralex.arca.ui.theme.AppTheme
import com.themralex.arca.ui.theme.DisplayL
import com.themralex.arca.ui.theme.OverlineText
import com.themralex.arca.ui.theme.onArt
import com.themralex.arca.ui.theme.TimeText
import com.themralex.arca.ui.util.Fmt
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch

/** Lo que enseña el héroe: lo último que se reprodujo o, si no hay nada, lo último añadido. */
private data class Hero(
    val overline: String,
    val title: String,
    val subline: String?,
    val image: String?,
    val fileId: Long?,
    val progress: Float?,
    val left: String?,
    val right: String?,
    val playLabel: String,
    val movieId: Long? = null,
    val showId: Long? = null,
    /** La imagen es un fondo de verdad (TMDB o fanart.jpg): se ve nítida. */
    val sharp: Boolean = false,
    /** Sinopsis corta bajo los botones. */
    val description: String? = null,
)

private fun heroOf(lib: Library): Hero? {
    val cont = lib.continueAll.firstOrNull()
    if (cont != null) return when (cont) {
        is ContinueItem.MovieItem -> {
            val m = cont.movie
            val p = m.progress!!
            Hero(
                "Por donde lo dejaste", m.title,
                listOfNotNull(m.year?.toString(), m.genres.take(2).joinToString(", ").ifEmpty { null }, m.quality).joinToString(" · "),
                m.backdrop, m.id, p.fraction, Fmt.remaining(p.remainingMs), "${Fmt.clock(p.positionMs)} / ${Fmt.clock(p.durationMs)}",
                "Reanudar", movieId = m.id, sharp = m.fanartUri != null, description = m.plot,
            )
        }
        is ContinueItem.EpisodeItem -> {
            val e = cont.episode
            val p = e.progress
            val resuming = p?.inProgress == true
            Hero(
                if (resuming) "Por donde lo dejaste" else "Sigue con", cont.show.title,
                (if (resuming) "" else "Siguiente · ") + e.longLabel(),
                cont.show.backdrop ?: e.thumbPath, e.id,
                if (resuming) p!!.fraction else null,
                if (resuming) Fmt.remaining(p!!.remainingMs) else e.effectiveDurationMs.takeIf { it > 0 }?.let { Fmt.duration(it) },
                if (resuming) "${Fmt.clock(p!!.positionMs)} / ${Fmt.clock(p.durationMs)}" else null,
                if (resuming) "Reanudar" else "Ver ${e.code}", showId = cont.show.id, sharp = cont.show.fanartUri != null,
                description = e.plot ?: cont.show.plot,
            )
        }
    }
    // Nada a medias: lo último que ha llegado a la biblioteca.
    val m = lib.movies.maxByOrNull { it.addedAt }
    val s = lib.shows.maxByOrNull { it.newestAdded }
    return when {
        m == null && s == null -> null
        s == null || (m != null && m.addedAt >= s.newestAdded) -> Hero(
            "Recién añadido", m!!.title, m.meta(withYear = true), m.backdrop, m.id, null, null, null, "Reproducir", movieId = m.id,
            sharp = m.fanartUri != null, description = m.plot,
        )
        else -> {
            val target = s.resumeTarget
            Hero(
                "Recién añadido", s.title, s.longMeta(), s.backdrop, target?.id, null, null, null,
                target?.let { "Ver ${it.code}" } ?: "Reproducir", showId = s.id, sharp = s.fanartUri != null, description = s.plot,
            )
        }
    }
}

@Composable
fun HomeScreen(nav: Nav) {
    val c = LocalContainer.current
    val lib by c.repo.library.collectAsStateWithLifecycle()
    val folders by c.repo.folders.collectAsStateWithLifecycle()
    val scan by c.scanner.state.collectAsStateWithLifecycle()
    val profile by c.repo.currentProfile.collectAsStateWithLifecycle()
    var menuFor by remember { mutableStateOf<ContinueItem?>(null) }

    if (!lib.loaded) {
        Box(Modifier.fillMaxSize())
        return
    }
    val hero = remember(lib) { heroOf(lib) }
    if (hero == null) {
        HomeEmpty(nav, folders.isEmpty(), scan)
        return
    }
    val landscape = isLandscape()
    if (landscape) HomeLandscape(nav, lib, hero, scan, folders.size) { menuFor = it }
    else HomePortrait(nav, lib, hero, scan, folders.size, profile?.name ?: "", profile?.color ?: 0xFF3A3F6BL) { menuFor = it }

    menuFor?.let { item ->
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        AppSheet(onDismiss = { menuFor = null }) {
            val title = when (item) {
                is ContinueItem.MovieItem -> item.movie.title
                is ContinueItem.EpisodeItem -> "${item.show.title} · ${item.episode.seasonCode}"
            }
            SheetContent(title) {
                SettingsGroup {
                    SettingsRow("Ver ficha", divider = false, icon = AppIcons.Info, onClick = {
                        menuFor = null
                        when (item) {
                            is ContinueItem.MovieItem -> nav.movie(item.movie.id)
                            is ContinueItem.EpisodeItem -> nav.show(item.show.id)
                        }
                    })
                    SettingsRow("Marcar como visto", icon = AppIcons.Check, onClick = {
                        menuFor = null
                        scope.launch { c.repo.setWatched(listOf(item.fileId), true) }
                    })
                    SettingsRow("Quitar de «Continuar»", icon = AppIcons.Close, onClick = {
                        menuFor = null
                        scope.launch { c.repo.removeFromContinue(item) }
                    })
                }
            }
        }
    }
}

// ------------------------------------------------------------------ vertical

@Composable
private fun HomePortrait(
    nav: Nav, lib: Library, hero: Hero, scan: ScanState, folderCount: Int,
    avatarName: String, avatarColor: Long, onMenu: (ContinueItem) -> Unit,
) {
    val scroll = rememberScrollState()
    val headerHaze = rememberHazeState()
    val top = statusTop()
    val scrolled by animateFloatAsState(if (scroll.value > 120) 1f else 0f, label = "hdr")
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().hazeSource(headerHaze).verticalScroll(scroll)) {
            Box {
                Backdrop(hero.image, hero.title, height = 470.dp + top - 44.dp, sharp = hero.sharp)
                Column(Modifier.padding(top = top + 48.dp + 76.dp).padding(horizontal = 16.dp)) {
                    HeroBlock(nav, hero, Modifier.fillMaxWidth(), primaryText = "Detalles")
                }
            }
            HomeSections(nav, lib, onMenu, landscape = false)
            LibraryStatus(nav, scan, folderCount, Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp))
            Spacer(Modifier.height(bottomBarSpace()))
        }
        // Cabecera: flota sobre el fondo y al desplazar se vuelve barra de cristal.
        Box(
            Modifier.fillMaxWidth()
                .then(if (scrolled > 0f) Modifier.hazeEffect(headerHaze, glassStyle(AppTheme.colors.bg.copy(alpha = 0.72f))) { alpha = scrolled } else Modifier)
                .drawBehind {
                    if (scrolled > 0f) drawLine(Color.White.copy(alpha = 0.07f * scrolled), Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                },
        ) {
            Row(
                Modifier.padding(top = top).height(48.dp).padding(horizontal = 16.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppLogo()
                Spacer(Modifier.width(10.dp))
                AppName()
                Spacer(Modifier.weight(1f))
                Avatar(avatarName, avatarColor, size = 30.dp, fontSize = 12f, onClick = nav::profiles)
            }
        }
    }
}

@Composable
private fun HeroBlock(nav: Nav, hero: Hero, modifier: Modifier = Modifier, primaryText: String, compact: Boolean = false) {
    val c = AppTheme.colors
    Column(modifier) {
        Text(hero.overline.uppercase(), style = OverlineText.copy(fontSize = 10.5.sp, letterSpacing = 0.17.em).onArt(), color = c.accent)
        Spacer(Modifier.height(9.dp))
        Text(
            hero.title,
            style = (if (compact) DisplayL.copy(fontSize = 36.sp, lineHeight = 36.sp, letterSpacing = (-0.028).em) else DisplayL).onArt(),
            color = c.textHi, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (!hero.subline.isNullOrEmpty()) {
            Spacer(Modifier.height(9.dp))
            Text(hero.subline, style = label(12.5f, if (compact) 600 else 500).onArt(), color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (hero.progress != null) {
            Spacer(Modifier.height(14.dp))
            ProgressLine(hero.progress, Modifier.then(if (compact) Modifier.width(330.dp) else Modifier))
        }
        if (hero.left != null || hero.right != null) {
            Spacer(Modifier.height(7.dp))
            Row(Modifier.then(if (compact) Modifier.width(330.dp) else Modifier.fillMaxWidth())) {
                Text(hero.left ?: "", style = label(if (compact) 11f else 11.5f, 600).onArt(), color = c.textMuted, modifier = Modifier.weight(1f))
                if (hero.right != null) Text(hero.right, style = TimeText.copy(fontSize = if (compact) 11.sp else 11.5.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold).onArt(), color = c.textMuted)
            }
        }
        Spacer(Modifier.height(if (compact) 15.dp else 16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryPill(hero.playLabel, { hero.fileId?.let { nav.play(it) } }, icon = AppIcons.Play, height = if (compact) 46.dp else 48.dp, enabled = hero.fileId != null)
            GlassPill(
                primaryText,
                {
                    hero.movieId?.let(nav::movie)
                    hero.showId?.let(nav::show)
                },
                icon = AppIcons.Info, height = if (compact) 46.dp else 48.dp, fontSize = if (compact) 13.5f else 14f,
            )
        }
        if (!hero.description.isNullOrBlank()) {
            Text(
                hero.description, style = label(13f, 500).copy(lineHeight = 19.sp).onArt(), color = Color(0xFFB9BFC8),
                maxLines = if (compact) 2 else 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 14.dp),
            )
        }
    }
}

/** Secciones Películas y Series: fila «Continuar» + catálogo. */
@Composable
private fun HomeSections(nav: Nav, lib: Library, onMenu: (ContinueItem) -> Unit, landscape: Boolean) {
    val movies = remember(lib) { lib.movies.sortedByDescending { it.addedAt } }
    val shows = remember(lib) { lib.shows.sortedByDescending { it.newestAdded } }
    val cardW = if (landscape) 148.dp else 176.dp
    val start = if (landscape) 32.dp else 16.dp
    if (movies.isNotEmpty()) {
        Spacer(Modifier.height(26.dp))
        SectionHeader("Películas", Modifier.padding(start = start - 16.dp), onAction = { nav.library(0) })
        if (lib.continueMovies.isNotEmpty() && !landscape) {
            SubRow("Continuar", start) {
                items(lib.continueMovies, key = { it.fileId }) { item ->
                    MovieContinue(nav, item, cardW, onMenu)
                }
            }
        }
        SubRow("Todo el catálogo · ${Fmt.plural(movies.size, "título", "títulos").uppercase()}", start) {
            items(movies, key = { it.id }) { m -> MoviePoster(nav, m) }
        }
    }
    if (shows.isNotEmpty()) {
        Spacer(Modifier.height(26.dp))
        SectionHeader("Series", Modifier.padding(start = start - 16.dp), onAction = { nav.library(1) })
        if (lib.continueShows.isNotEmpty() && !landscape) {
            SubRow("Continuar", start) {
                items(lib.continueShows, key = { it.fileId }) { item -> EpisodeContinue(nav, item, cardW, onMenu) }
            }
        }
        SubRow("Todo el catálogo · ${Fmt.plural(shows.size, "serie", "series").uppercase()}", start) {
            items(shows, key = { it.id }) { s ->
                PosterCard(s.title, s.posterUri, s.art, s.meta(), { nav.show(s.id) }, watched = s.finished)
            }
        }
    }
}

@Composable
private fun SubRow(title: String, start: Dp, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Overline(title, Modifier.padding(start = start, top = 14.dp, end = 16.dp))
    LazyRow(
        Modifier.padding(top = 10.dp), contentPadding = PaddingValues(horizontal = start),
        horizontalArrangement = Arrangement.spacedBy(12.dp), content = content,
    )
}

@Composable
private fun MoviePoster(nav: Nav, m: Movie) {
    PosterCard(
        m.title, m.posterUri, m.thumbPath, m.meta(), { nav.movie(m.id) },
        progress = m.progress?.takeIf { it.inProgress }?.fraction, watched = m.progress?.watched == true,
    )
}

@Composable
private fun MovieContinue(nav: Nav, item: ContinueItem.MovieItem, width: Dp, onMenu: (ContinueItem) -> Unit, showTitleOnArt: Boolean = true) {
    val m = item.movie
    ContinueCard(
        artTitle = m.title, image = m.thumbPath ?: m.fanartUri ?: m.posterUri, title = m.title,
        subtitle = Fmt.remaining(m.progress!!.remainingMs), progress = m.progress.fraction,
        onClick = { nav.play(m.id) }, onLongClick = { onMenu(item) }, width = width,
    )
}

@Composable
private fun EpisodeContinue(nav: Nav, item: ContinueItem.EpisodeItem, width: Dp, onMenu: (ContinueItem) -> Unit) {
    val e = item.episode
    val p = e.progress
    ContinueCard(
        artTitle = item.show.title, image = e.thumbPath ?: item.show.fanartUri, title = e.displayTitle,
        subtitle = if (p?.inProgress == true) Fmt.remaining(p.remainingMs) else "Siguiente episodio",
        progress = if (p?.inProgress == true) p.fraction else 0f,
        onClick = { nav.play(e.id) }, onLongClick = { onMenu(item) }, width = width,
        badge = "T${e.season} · ${e.code}",
        blur = if (e.hidden && e.thumbPath != null) 14.dp else 0.dp,
    )
}

@Composable
private fun LibraryStatus(nav: Nav, scan: ScanState, folderCount: Int, modifier: Modifier = Modifier) {
    val c = LocalContainer.current
    if (scan.running) {
        ScanBanner(scan, c.scanner::pause, c.scanner::resume, modifier.clip(RoundedCornerShape(14.dp)).then(Modifier))
        return
    }
    val folders by c.repo.folders.collectAsStateWithLifecycle()
    val last = folders.maxOfOrNull { it.lastScan } ?: 0L
    val theme = AppTheme.colors
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.09f), shape).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(theme.accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(AppIcons.Folder, null, tint = theme.accent, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(Fmt.plural(folderCount, "carpeta vigilada", "carpetas vigiladas"), style = label(13f, 700), color = theme.textPrimary)
            val detail = buildList {
                add("Última exploración ${Fmt.ago(last)}")
                if (scan.lastNewTitles > 0) add(Fmt.plural(scan.lastNewTitles, "título nuevo", "títulos nuevos"))
            }.joinToString(" · ")
            Text(detail, style = label(11.5f, 500), color = theme.textMuted, modifier = Modifier.padding(top = 3.dp))
        }
        Spacer(Modifier.width(8.dp))
        GlassPill("Explorar", { c.scanner.start(); nav.folders() }, height = 36.dp, fontSize = 12f)
    }
}

// ------------------------------------------------------------------ horizontal

@Composable
private fun HomeLandscape(nav: Nav, lib: Library, hero: Hero, scan: ScanState, folderCount: Int, onMenu: (ContinueItem) -> Unit) {
    val scroll = rememberScrollState()
    val top = statusTop()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val h = maxHeight
        Box(Modifier.graphicsLayer { translationY = -scroll.value * 0.4f }) {
            Backdrop(hero.image, hero.title, height = h, horizontal = true, sharp = hero.sharp)
        }
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            HeroBlock(nav, hero, Modifier.padding(start = 32.dp, top = top + 16.dp).widthIn(max = 430.dp), primaryText = if (hero.showId != null) "Episodios" else "Detalles", compact = true)
            if (lib.continueAll.isNotEmpty()) {
                Overline("Continuar viendo", Modifier.padding(start = 32.dp, top = 22.dp))
                LazyRow(
                    Modifier.padding(top = 10.dp), contentPadding = PaddingValues(horizontal = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(lib.continueAll, key = { it.fileId }) { item ->
                        when (item) {
                            is ContinueItem.MovieItem -> MovieContinue(nav, item, 148.dp, onMenu)
                            is ContinueItem.EpisodeItem -> EpisodeContinue(nav, item, 148.dp, onMenu)
                        }
                    }
                }
            }
            HomeSections(nav, lib, onMenu, landscape = true)
            LibraryStatus(nav, scan, folderCount, Modifier.padding(start = 32.dp, end = 32.dp, top = 22.dp))
            Spacer(Modifier.height(bottomBarSpace()))
        }
        // Al desplazar, un velo para que el contenido no se mezcle con la barra de estado.
        Box(
            Modifier.fillMaxWidth().height(top)
                .graphicsLayer { alpha = (scroll.value / 64f).coerceIn(0f, 1f) }
                .background(AppTheme.colors.bg.copy(alpha = 0.92f)),
        )
    }
}

// ------------------------------------------------------------------ vacío

@Composable
private fun HomeEmpty(nav: Nav, noFolders: Boolean, scan: ScanState) {
    val c = LocalContainer.current
    val add = rememberAddFolder()
    val top = statusTop()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = top)) {
        Row(Modifier.height(48.dp).padding(horizontal = 16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AppLogo(); Spacer(Modifier.width(10.dp)); AppName()
        }
        if (scan.running || scan.paused) {
            ScanBanner(scan, c.scanner::pause, c.scanner::resume, Modifier.padding(16.dp))
        }
        Spacer(Modifier.height(if (scan.running) 40.dp else 110.dp))
        if (noFolders) {
            EmptyState(
                "Aquí no hay nada todavía",
                "No has añadido ninguna carpeta. En cuanto lo hagas, tus películas y tus series aparecerán aquí solas, con su portada y su progreso.",
                action = "Añadir una carpeta", onAction = add,
            )
        } else {
            EmptyState(
                if (scan.running) "Buscando en tus carpetas" else "Todavía no hay títulos",
                if (scan.running) "Estoy leyendo los nombres de tus archivos. Lo que vaya reconociendo aparecerá aquí sin que hagas nada."
                else "He mirado en tus carpetas y no he reconocido ningún vídeo. Revisa qué hay en ellas o añade otra.",
                action = if (scan.running) null else "Añadir otra carpeta", onAction = add,
                link = "Ver mis carpetas", onLink = nav::folders,
            )
        }
        Spacer(Modifier.height(30.dp))
        if (!noFolders && !scan.running) {
            NoteCard(
                "Si hay archivos que no reconozco, están en «Revisar coincidencias».",
                Modifier.padding(horizontal = 16.dp), icon = AppIcons.Question, link = "Ver", onLink = { nav.review() },
            )
        }
        Spacer(Modifier.height(bottomBarSpace()))
    }
}
