package com.themralex.arca.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.themralex.arca.data.db.FileEntity
import com.themralex.arca.data.db.FileStatus
import com.themralex.arca.data.model.Episode
import com.themralex.arca.data.model.Movie
import com.themralex.arca.data.model.Show
import com.themralex.arca.ui.LocalContainer
import com.themralex.arca.ui.Nav
import com.themralex.arca.ui.components.AppTextField
import com.themralex.arca.ui.components.ArtBox
import com.themralex.arca.ui.components.Overline
import com.themralex.arca.ui.components.label
import com.themralex.arca.ui.components.onClick
import com.themralex.arca.ui.theme.AppIcons
import com.themralex.arca.ui.theme.AppTheme
import com.themralex.arca.ui.theme.DisplayS
import com.themralex.arca.ui.theme.MonoText
import com.themralex.arca.ui.util.Fmt
import com.themralex.arca.ui.util.Match
import kotlinx.coroutines.launch

private enum class Scope(val label: String) { ALL("Todo"), MOVIES("Películas"), SHOWS("Series"), FILES("Archivos") }

@Composable
fun SearchScreen(nav: Nav, initial: String) {
    val c = LocalContainer.current
    val lib by c.repo.library.collectAsStateWithLifecycle()
    val files by c.repo.allVideos.collectAsStateWithLifecycle()
    val recent by c.repo.recentSearches.collectAsStateWithLifecycle()
    val reviewCount by c.repo.reviewCount.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf(initial) }
    var scope by rememberSaveable { mutableStateOf(Scope.ALL) }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val co = rememberCoroutineScope()
    LaunchedEffect(Unit) { if (initial.isEmpty()) runCatching { focus.requestFocus() } }

    val q = query.trim()
    val movies = remember(lib, q) { if (q.isEmpty()) emptyList() else lib.movies.filter { Match.containsWords(it.title, q) }.sortedBy { it.title.length } }
    val shows = remember(lib, q) { if (q.isEmpty()) emptyList() else lib.shows.filter { Match.containsWords(it.title, q) } }
    val episodes = remember(lib, q) {
        if (q.length < 2) emptyList()
        else lib.shows.flatMap { s -> s.episodes.filter { e -> !e.hidden && e.title != null && Match.containsWords(e.title, q) }.map { s to it } }.take(30)
    }
    val matchedFiles = remember(files, q) {
        if (q.length < 2) emptyList()
        else files.filter { Match.containsWords(it.name, q) }.sortedBy { it.status != FileStatus.UNIDENTIFIED && it.status != FileStatus.DOUBTFUL }.take(30)
    }
    val showMovies = scope == Scope.ALL || scope == Scope.MOVIES
    val showShows = scope == Scope.ALL || scope == Scope.SHOWS
    val showFiles = scope == Scope.ALL || scope == Scope.FILES
    val nothing = q.isNotEmpty() &&
        (!showMovies || movies.isEmpty()) && (!showShows || (shows.isEmpty() && episodes.isEmpty())) && (!showFiles || matchedFiles.isEmpty())

    fun saveQuery(q: String) = co.launch { c.repo.addSearch(q) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = statusTop(), bottom = bottomBarSpace()),
    ) {
        item {
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                AppTextField(
                    query, { query = it }, Modifier.weight(1f).focusRequester(focus),
                    placeholder = "Título, episodio o nombre de archivo", leading = AppIcons.Search, height = 46.dp,
                    onDone = { focusManager.clearFocus(); if (q.isNotEmpty()) saveQuery(q) },
                    trailing = {
                        if (query.isNotEmpty()) {
                            Box(
                                Modifier.size(22.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).onClick { query = "" },
                                contentAlignment = Alignment.Center,
                            ) { Icon(AppIcons.Close, "Borrar búsqueda", tint = AppTheme.colors.textPrimary, modifier = Modifier.size(11.dp)) }
                        }
                    },
                )
                if (query.isNotEmpty()) {
                    Text(
                        "Cancelar", style = label(13.5f, 700), color = AppTheme.colors.textMuted,
                        modifier = Modifier.padding(start = 4.dp).clip(RoundedCornerShape(8.dp)).onClick { query = ""; focusManager.clearFocus() }.padding(8.dp),
                    )
                }
            }
            LazyRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Scope.entries) { s -> ScopeChip(s.label, s == scope) { scope = s } }
            }
        }

        if (q.isEmpty()) {
            if (recent.isNotEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                        Overline("Búsquedas recientes", Modifier.weight(1f))
                        Text(
                            "Borrar", style = label(11.5f, 700), color = AppTheme.colors.textMuted,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).onClick { co.launch { c.repo.clearSearches() } }.padding(6.dp),
                        )
                    }
                }
                items(recent, key = { "r" + it.query }) { r ->
                    Row(
                        Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(10.dp)).onClick { query = r.query },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(AppIcons.History, null, tint = AppTheme.colors.textFaint, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(r.query, style = label(13.5f, 600), color = AppTheme.colors.textSecondary)
                    }
                }
            } else {
                item {
                    Text(
                        "Busca por título de película o serie, por título de episodio o por el nombre del archivo tal cual. No distingue acentos ni mayúsculas.",
                        style = label(13f, 500).copy(lineHeight = 19.sp), color = AppTheme.colors.textFaint, modifier = Modifier.padding(top = 26.dp),
                    )
                }
            }
            return@LazyColumn
        }

        if (nothing) {
            item { NoResults(nav, q, lib.movies, lib.shows, reviewCount) { saveQuery(q) } }
            return@LazyColumn
        }

        if (showMovies && movies.isNotEmpty()) {
            item { GroupTitle("Películas", movies.size) }
            items(movies, key = { "m" + it.id }) { m -> MovieResult(m, q) { saveQuery(q); nav.movie(m.id) } }
        }
        if (showShows && shows.isNotEmpty()) {
            item { GroupTitle("Series", shows.size) }
            items(shows, key = { "s" + it.id }) { s -> ShowResult(s, q) { saveQuery(q); nav.show(s.id) } }
        }
        if (showShows && episodes.isNotEmpty()) {
            item { GroupTitle("Episodios", episodes.size) }
            items(episodes, key = { "e" + it.second.id }) { (s, e) -> EpisodeResult(s, e, q) { saveQuery(q); nav.show(s.id) } }
        }
        if (showFiles && matchedFiles.isNotEmpty()) {
            item { GroupTitle("Archivos", matchedFiles.size) }
            items(matchedFiles, key = { "f" + it.id }) { f ->
                FileResult(f, q) {
                    saveQuery(q)
                    val identified = f.status == FileStatus.IDENTIFIED || f.status == FileStatus.DUPLICATE
                    when {
                        identified && lib.movieById.containsKey(f.id) -> nav.movie(f.id)
                        identified -> lib.shows.firstOrNull { s -> s.episodes.any { it.id == f.id } }?.let { nav.show(it.id) } ?: nav.review(fileId = f.id)
                        else -> nav.review(fileId = f.id)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScopeChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    Box(
        Modifier.height(34.dp).clip(CircleShape)
            .background(if (selected) c.accent else Color.White.copy(alpha = 0.07f))
            .then(if (selected) Modifier else Modifier.border(1.dp, Color.White.copy(alpha = 0.11f), CircleShape))
            .onClick(onClick = onClick).padding(horizontal = 15.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = label(12.5f, if (selected) 800 else 700), color = if (selected) c.onAccent else c.textMuted) }
}

@Composable
private fun GroupTitle(title: String, n: Int) {
    Overline("$title · $n", Modifier.padding(top = 20.dp, bottom = 10.dp))
}

@Composable
private fun MovieResult(m: Movie, q: String, onClick: () -> Unit) {
    val c = AppTheme.colors
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(10.dp)).onClick(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        ArtBox(m.title, m.posterUri, m.thumbPath, Modifier.size(54.dp, 81.dp), radius = 8.dp, titleSize = 10.sp, titlePadding = 7.dp, borderAlpha = 0.08f)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(Match.highlight(m.title, q, c.accent), style = label(14f, 700), color = c.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(m.year?.toString(), m.effectiveDurationMs.takeIf { it > 0 }?.let { Fmt.durationLong(it) }, m.quality).joinToString(" · ")
            if (meta.isNotEmpty()) Text(meta, style = label(11.5f, 500), color = c.textMuted, modifier = Modifier.padding(top = 4.dp))
            val p = m.progress
            when {
                p?.inProgress == true -> Text("En curso · ${Fmt.remainingLower(p.remainingMs)}", style = label(11f, 600), color = c.resume, modifier = Modifier.padding(top = 5.dp))
                p?.watched == true -> Text("Vista", style = label(11f, 600), color = c.success, modifier = Modifier.padding(top = 5.dp))
                else -> Text("Sin ver", style = label(11f, 500), color = Color(0xFF7E8691), modifier = Modifier.padding(top = 5.dp))
            }
        }
    }
}

@Composable
private fun ShowResult(s: Show, q: String, onClick: () -> Unit) {
    val c = AppTheme.colors
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(10.dp)).onClick(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        ArtBox(s.title, s.posterUri, s.art, Modifier.size(54.dp, 81.dp), radius = 8.dp, titleSize = 10.sp, titlePadding = 7.dp, borderAlpha = 0.08f)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(Match.highlight(s.title, q, c.accent), style = label(14f, 700), color = c.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(s.longMeta(), style = label(11.5f, 500), color = c.textMuted, modifier = Modifier.padding(top = 4.dp))
            val next = s.nextUp
            when {
                next != null -> Text("Vas por ${next.seasonCode}", style = label(11f, 600), color = c.resume, modifier = Modifier.padding(top = 5.dp))
                s.finished -> Text("Vista entera", style = label(11f, 600), color = c.success, modifier = Modifier.padding(top = 5.dp))
            }
        }
    }
}

@Composable
private fun EpisodeResult(s: Show, e: Episode, q: String, onClick: () -> Unit) {
    val c = AppTheme.colors
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(8.dp)).onClick(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        ArtBox("${s.title} ${e.code}", null, e.image, Modifier.size(96.dp, 54.dp), radius = 8.dp, gradientDeg = 150f, borderAlpha = 0.08f, showTitle = false)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(Match.highlight(e.displayTitle, q, c.accent), style = label(13.5f, 700), color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(s.title, "T${e.season}", e.code, e.effectiveDurationMs.takeIf { it > 0 }?.let { Fmt.duration(it) }).joinToString(" · ")
            Text(meta, style = label(11.5f, 500), color = c.textMuted, modifier = Modifier.padding(top = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun FileResult(f: FileEntity, q: String, onClick: () -> Unit) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(shape).background(c.surface).border(1.dp, c.border, shape)
            .onClick(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(Color.White.copy(alpha = 0.07f)), contentAlignment = Alignment.Center) {
            Icon(AppIcons.File, null, tint = c.textMuted, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(Match.highlight(f.name, q, c.accent), style = MonoText.copy(fontSize = 12.sp), color = c.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val (text, color) = when (f.status) {
                FileStatus.UNIDENTIFIED -> "Sin coincidencia — tócalo para asignarlo" to c.resume
                FileStatus.DOUBTFUL -> "Dudoso (${f.confidence} %) — tócalo para revisarlo" to c.resume
                FileStatus.DUPLICATE -> "Otra versión de un título que ya tienes" to c.textMuted
                else -> f.relPath.substringBeforeLast('/', "").ifEmpty { "Identificado" } to c.textMuted
            }
            Text(text, style = label(11f, 600), color = color, modifier = Modifier.padding(top = 3.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun NoResults(nav: Nav, q: String, movies: List<Movie>, shows: List<Show>, reviewCount: Int, onPicked: () -> Unit) {
    val c = AppTheme.colors
    val c2 = LocalContainer.current
    val guess = remember(q, movies, shows) {
        Match.closest(q, movies.map { it.title to it as Any } + shows.map { it.title to it as Any }) { it.first }?.second
    }
    Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.05f)).border(1.dp, Color.White.copy(alpha = 0.09f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(AppIcons.NoResults, null, tint = c.textFaint, modifier = Modifier.size(24.dp)) }
        Spacer(Modifier.height(18.dp))
        Text("Nada para «$q»", style = DisplayS.copy(fontSize = 21.sp), color = c.textHi, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(10.dp))
        Text(
            "Busco en títulos, episodios y nombres de archivo. Prueba con menos palabras.",
            style = label(13f, 500).copy(lineHeight = 19.sp), color = Color(0xFF9BA2AC), textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
    if (guess != null) {
        Overline("Quizá querías decir", Modifier.padding(top = 30.dp, bottom = 12.dp))
        when (guess) {
            is Movie -> SuggestionRow(guess.title, guess.posterUri, guess.thumbPath, guess.meta(withYear = true), "Sin ver".takeIf { guess.progress == null }) { onPicked(); nav.movie(guess.id) }
            is Show -> SuggestionRow(guess.title, guess.posterUri, guess.art, guess.longMeta(), null) { onPicked(); nav.show(guess.id) }
        }
    }
    Spacer(Modifier.height(20.dp))
    if (reviewCount > 0) {
        ActionCard(AppIcons.Warning, c.resume, "Mirar entre ${Fmt.plural(reviewCount, "archivo sin identificar", "archivos sin identificar")}") { nav.review() }
        Spacer(Modifier.height(10.dp))
    }
    ActionCard(AppIcons.Refresh, c.textSecondary, "Explorar las carpetas otra vez") { c2.scanner.start(); nav.folders() }
}

@Composable
private fun SuggestionRow(title: String, poster: String?, frame: String?, meta: String, extra: String?, onClick: () -> Unit) {
    val c = AppTheme.colors
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).onClick(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        ArtBox(title, poster, frame, Modifier.size(54.dp, 81.dp), radius = 8.dp, titleSize = 10.sp, titlePadding = 7.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = label(14f, 700), color = c.textPrimary)
            Text(meta, style = label(11.5f, 500), color = c.textMuted, modifier = Modifier.padding(top = 4.dp))
            if (extra != null) Text(extra, style = label(11f, 500), color = Color(0xFF7E8691), modifier = Modifier.padding(top = 4.dp))
        }
        Icon(AppIcons.ChevronRight, null, tint = c.textDisabled, modifier = Modifier.size(15.dp))
    }
}

@Composable
fun ActionCard(icon: ImageVector, tint: Color, text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.border, shape).onClick(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(tint.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(text, style = label(13f, 700), color = c.textPrimary, modifier = Modifier.weight(1f))
        Icon(AppIcons.ChevronRight, null, tint = c.textDisabled, modifier = Modifier.size(15.dp))
    }
}
