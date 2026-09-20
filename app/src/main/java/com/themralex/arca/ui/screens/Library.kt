package com.themralex.arca.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.themralex.arca.data.model.Library
import com.themralex.arca.data.model.Movie
import com.themralex.arca.data.model.Show
import com.themralex.arca.ui.LocalContainer
import com.themralex.arca.ui.Nav
import com.themralex.arca.ui.isLandscape
import com.themralex.arca.ui.components.AppSheet
import com.themralex.arca.ui.components.EmptyState
import com.themralex.arca.ui.components.FilterChip
import com.themralex.arca.ui.components.NoteCard
import com.themralex.arca.ui.components.PosterCard
import com.themralex.arca.ui.components.RadioDot
import com.themralex.arca.ui.components.RoundIcon
import com.themralex.arca.ui.components.SegmentedTabs
import com.themralex.arca.ui.components.SettingsGroup
import com.themralex.arca.ui.components.SettingsRow
import com.themralex.arca.ui.components.SheetContent
import com.themralex.arca.ui.components.SwipeSections
import com.themralex.arca.ui.components.TopTitleBar
import com.themralex.arca.ui.components.label
import com.themralex.arca.ui.components.onClick
import com.themralex.arca.ui.components.rememberAddFolder
import com.themralex.arca.ui.theme.AppIcons
import com.themralex.arca.ui.theme.AppTheme
import com.themralex.arca.ui.util.Fmt

private enum class Sort(val label: String) {
    ADDED("Añadidas primero"), TITLE("Por título"), YEAR("Más recientes"), PLAYED("Vistas hace poco")
}

private enum class Picker { NONE, SORT, GENRE, YEAR }

/** Las tres secciones de la biblioteca, en el orden en que se pasan con el dedo. */
private val Tabs = listOf("Películas", "Series", "Carpetas")

@Composable
fun LibraryScreen(nav: Nav, initialTab: Int) {
    val c = LocalContainer.current
    val lib by c.repo.library.collectAsStateWithLifecycle()
    val folders by c.repo.folders.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(initialTab.coerceIn(0, Tabs.lastIndex)) }
    var unwatched by rememberSaveable { mutableStateOf(false) }
    var inProgress by rememberSaveable { mutableStateOf(false) }
    var only4k by rememberSaveable { mutableStateOf(false) }
    var genre by rememberSaveable { mutableStateOf<String?>(null) }
    var decade by rememberSaveable { mutableStateOf<Int?>(null) }
    var sort by rememberSaveable { mutableStateOf(Sort.ADDED) }
    var picker by remember { mutableStateOf(Picker.NONE) }
    val landscape = isLandscape()
    val empty = lib.loaded && lib.isEmpty
    // Sin nada que enseñar y sin carpetas no hay a dónde ir: ni pestañas ni gesto.
    val canSwitch = !empty || folders.isNotEmpty()

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(top = statusTop()).padding(horizontal = 16.dp)) {
            TopTitleBar("Biblioteca") {
                RoundIcon(AppIcons.Search, "Buscar", { nav.search() })
                if (tab < 2 && !empty) RoundIcon(AppIcons.Filter, "Ordenar", { picker = Picker.SORT })
            }
            Spacer(Modifier.height(8.dp))
            SegmentedTabs(Tabs, if (empty && tab < 2) -1 else tab, { tab = it }, enabled = canSwitch)
        }
        Spacer(Modifier.height(12.dp))
        SwipeSections(tab, { tab = it }, Tabs.size, Modifier.fillMaxWidth().weight(1f), enabled = canSwitch) { t ->
            when {
                t == 2 -> FoldersScreen(nav, embedded = true)
                empty -> EmptyLibrary(nav, folders.isEmpty())
                else -> TitleGrid(
                    nav, lib, t, landscape, unwatched, inProgress, only4k, genre, decade, sort,
                    onUnwatched = { unwatched = it; if (it) inProgress = false },
                    onInProgress = { inProgress = it; if (it) unwatched = false },
                    on4k = { only4k = it },
                    onPicker = { picker = it },
                )
            }
        }
    }

    val genres = remember(lib, tab) { genresOf(lib, tab) }
    val decades = remember(lib, tab) { decadesOf(lib, tab) }
    when (picker) {
        Picker.NONE -> Unit
        Picker.SORT -> OptionSheet("Ordenar", Sort.entries.map { it.label }, sort.ordinal, { picker = Picker.NONE }) {
            sort = Sort.entries[it]; picker = Picker.NONE
        }
        Picker.GENRE -> OptionSheet("Género", listOf("Todos") + genres, genres.indexOf(genre) + 1, { picker = Picker.NONE }) {
            genre = if (it == 0) null else genres[it - 1]; picker = Picker.NONE
        }
        Picker.YEAR -> OptionSheet("Año", listOf("Todos") + decades.map { "Años $it" }, decades.indexOf(decade) + 1, { picker = Picker.NONE }) {
            decade = if (it == 0) null else decades[it - 1]; picker = Picker.NONE
        }
    }
}

/** La rejilla de una sección: los filtros arriba y las carátulas debajo. */
@Composable
private fun TitleGrid(
    nav: Nav,
    lib: Library,
    tab: Int,
    landscape: Boolean,
    unwatched: Boolean,
    inProgress: Boolean,
    only4k: Boolean,
    genre: String?,
    decade: Int?,
    sort: Sort,
    onUnwatched: (Boolean) -> Unit,
    onInProgress: (Boolean) -> Unit,
    on4k: (Boolean) -> Unit,
    onPicker: (Picker) -> Unit,
) {
    val movies = remember(lib, tab, unwatched, inProgress, only4k, genre, decade, sort) {
        filterMovies(lib.movies, unwatched, inProgress, only4k, genre, decade, sort)
    }
    val shows = remember(lib, tab, unwatched, inProgress, genre, decade, sort) {
        filterShows(lib.shows, unwatched, inProgress, genre, decade, sort)
    }
    val genres = remember(lib, tab) { genresOf(lib, tab) }
    val decades = remember(lib, tab) { decadesOf(lib, tab) }
    val total = if (tab == 0) lib.movies.size else lib.shows.size
    val shown = if (tab == 0) movies.size else shows.size
    val noun = if (tab == 0) "películas" else "series"
    val filtered = unwatched || inProgress || only4k || genre != null || decade != null
    val countLine = when {
        !filtered -> Fmt.plural(total, if (tab == 0) "película" else "serie", noun)
        unwatched && !inProgress && !only4k && genre == null && decade == null -> "$shown sin ver de ${Fmt.count(total)} $noun"
        else -> "$shown de ${Fmt.count(total)} $noun"
    }

    LazyVerticalGrid(
        columns = if (landscape) GridCells.Adaptive(118.dp) else GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomBarSpace()),
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { FilterChip("Sin ver", unwatched, { onUnwatched(!unwatched) }) }
                    item { FilterChip("En curso", inProgress, { onInProgress(!inProgress) }) }
                    if (tab == 0) item { FilterChip("4K", only4k, { on4k(!only4k) }) }
                    if (genres.isNotEmpty()) item { FilterChip(genre ?: "Género", genre != null, { onPicker(Picker.GENRE) }, dropdown = true) }
                    if (decades.isNotEmpty()) item { FilterChip(decade?.let { "Años $it" } ?: "Año", decade != null, { onPicker(Picker.YEAR) }, dropdown = true) }
                }
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(countLine, style = label(11.5f, 600), color = AppTheme.colors.textFaint, modifier = Modifier.weight(1f))
                    Row(
                        Modifier.clip(RoundedCornerShape(8.dp)).onClick { onPicker(Picker.SORT) }.padding(vertical = 6.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(sort.label, style = label(11.5f, 700), color = AppTheme.colors.textMuted)
                        Spacer(Modifier.width(5.dp))
                        Icon(AppIcons.ChevronDown, null, tint = AppTheme.colors.textMuted, modifier = Modifier.size(11.dp))
                    }
                }
            }
        }
        if (tab == 0) {
            items(movies, key = { it.id }) { m ->
                PosterCard(
                    m.title, m.posterUri, m.thumbPath, m.meta(withYear = true), { nav.movie(m.id) },
                    width = 112.dp, modifier = Modifier.fillMaxWidth(), showTitleBelow = true,
                    badge = if (m.is4k) "4K" else null,
                    progress = m.progress?.takeIf { it.inProgress }?.fraction, watched = m.progress?.watched == true,
                )
            }
        } else {
            items(shows, key = { it.id }) { s ->
                PosterCard(
                    s.title, s.posterUri, s.art, s.meta(), { nav.show(s.id) },
                    width = 112.dp, modifier = Modifier.fillMaxWidth(), showTitleBelow = true, watched = s.finished,
                    progress = if (s.started && !s.finished) s.watchedCount.toFloat() / s.episodes.size else null,
                )
            }
        }
        if (shown == 0) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "Nada con estos filtros.", style = label(13f, 500), color = AppTheme.colors.textMuted,
                    modifier = Modifier.padding(vertical = 40.dp),
                )
            }
        }
    }
}

/** Biblioteca vacía: da igual la sección, lo que falta es lo mismo. */
@Composable
private fun EmptyLibrary(nav: Nav, noFolders: Boolean) {
    val add = rememberAddFolder()
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.weight(1f))
        EmptyState(
            "Aquí no hay nada todavía",
            if (noFolders) "No has añadido ninguna carpeta. En cuanto lo hagas, tus películas y tus series aparecerán aquí solas, con su portada y su progreso."
            else "Tus carpetas todavía no tienen nada que haya sabido reconocer. Puedes revisar los archivos uno a uno.",
            action = "Añadir una carpeta", onAction = add,
            link = "¿Cómo funciona el escaneo?", onLink = { nav.folders() },
        )
        Spacer(Modifier.weight(1f))
        NoteCard("¿Ya añadiste una y sigue vacía? Puede que aún esté explorando.", link = "Ver", onLink = nav::folders)
        Spacer(Modifier.height(bottomBarSpace() - 6.dp))
    }
}

private fun genresOf(lib: Library, tab: Int): List<String> =
    (if (tab == 0) lib.movies.flatMap { it.genres } else lib.shows.flatMap { it.genres }).groupingBy { it }.eachCount()
        .entries.sortedByDescending { it.value }.map { it.key }

private fun decadesOf(lib: Library, tab: Int): List<Int> =
    (if (tab == 0) lib.movies.mapNotNull { it.year } else lib.shows.mapNotNull { it.yearStart }).map { it / 10 * 10 }.distinct().sortedDescending()

@Composable
fun OptionSheet(title: String, options: List<String>, selected: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AppSheet(onDismiss) {
        SheetContent(title) {
            SettingsGroup {
                val scroll = rememberScrollState()
                Column(if (options.size > 8) Modifier.height(420.dp).verticalScroll(scroll) else Modifier) {
                    options.forEachIndexed { i, o ->
                        SettingsRow(o, divider = i > 0, onClick = { onPick(i) }, trailing = { RadioDot(i == selected) })
                    }
                }
            }
        }
    }
}

private fun filterMovies(
    all: List<Movie>, unwatched: Boolean, inProgress: Boolean, only4k: Boolean, genre: String?, decade: Int?, sort: Sort,
): List<Movie> = all.asSequence()
    .filter { !unwatched || (it.progress?.watched != true && it.progress?.inProgress != true) }
    .filter { !inProgress || it.progress?.inProgress == true }
    .filter { !only4k || it.is4k }
    .filter { genre == null || genre in it.genres }
    .filter { decade == null || (it.year != null && it.year / 10 * 10 == decade) }
    .let { s ->
        when (sort) {
            Sort.ADDED -> s.sortedByDescending { it.addedAt }
            Sort.TITLE -> s.sortedBy { it.title.lowercase() }
            Sort.YEAR -> s.sortedByDescending { it.year ?: 0 }
            Sort.PLAYED -> s.sortedByDescending { it.lastPlayed }
        }
    }.toList()

private fun filterShows(
    all: List<Show>, unwatched: Boolean, inProgress: Boolean, genre: String?, decade: Int?, sort: Sort,
): List<Show> = all.asSequence()
    .filter { !unwatched || !it.started }
    .filter { !inProgress || (it.started && !it.finished) }
    .filter { genre == null || genre in it.genres }
    .filter { decade == null || (it.yearStart != null && it.yearStart / 10 * 10 == decade) }
    .let { s ->
        when (sort) {
            Sort.ADDED -> s.sortedByDescending { it.newestAdded }
            Sort.TITLE -> s.sortedBy { it.title.lowercase() }
            Sort.YEAR -> s.sortedByDescending { it.yearEnd ?: it.yearStart ?: 0 }
            Sort.PLAYED -> s.sortedByDescending { it.lastPlayed }
        }
    }.toList()
