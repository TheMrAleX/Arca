package com.themralex.arca.ui.screens

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.themralex.arca.data.db.FileEntity
import com.themralex.arca.data.db.FileKind
import com.themralex.arca.data.db.FileStatus
import com.themralex.arca.ui.LocalContainer
import com.themralex.arca.ui.Nav
import com.themralex.arca.ui.components.AppTextField
import com.themralex.arca.ui.components.BackBar
import com.themralex.arca.ui.components.CheckBox
import com.themralex.arca.ui.components.EmptyState
import com.themralex.arca.ui.components.GlassPill
import com.themralex.arca.ui.components.PrimaryPill
import com.themralex.arca.ui.components.SegmentedTabs
import com.themralex.arca.ui.components.label
import com.themralex.arca.ui.components.onClick
import com.themralex.arca.ui.theme.AppIcons
import com.themralex.arca.ui.theme.AppTheme
import com.themralex.arca.ui.theme.MonoText
import kotlinx.coroutines.launch

/** Tiene una conjetura que se puede aceptar de golpe: no es la ambigüedad de S101 y sabe qué es. */
private fun FileEntity.isSafe(): Boolean =
    status == FileStatus.DOUBTFUL && altSeason == null && guessTitle != null && confidence >= 50 &&
        (kind == FileKind.MOVIE || (kind == FileKind.EPISODE && guessSeason != null && guessEpisode != null))

private fun FileEntity.guessLabel(): String? = when {
    guessTitle == null -> null
    kind == FileKind.EPISODE && guessSeason != null && guessEpisode != null -> "$guessTitle · T$guessSeason · E%02d".format(guessEpisode)
    kind == FileKind.MOVIE || kind == FileKind.UNKNOWN -> guessTitle + ((guessYear ?: yearHint)?.let { " ($it)" } ?: "")
    else -> guessTitle
}

@Composable
fun ReviewScreen(nav: Nav, folderId: Long?, focusFileId: Long?) {
    val c = LocalContainer.current
    val pending by remember(folderId) { c.repo.reviewFiles(folderId) }.collectAsStateWithLifecycle(emptyList())
    val focused by remember(focusFileId) { focusFileId?.let { c.repo.db.files().flow(it) } ?: kotlinx.coroutines.flow.flowOf(null) }
        .collectAsStateWithLifecycle(null)
    val scope = rememberCoroutineScope()
    val skipped = remember { mutableStateListOf<Long>() }
    val done = remember { mutableStateListOf<Long>() }
    var suggestion by remember { mutableStateOf<com.themralex.arca.data.Repository.DirSuggestion?>(null) }
    var applying by remember { mutableStateOf(false) }
    // El archivo con el que se entró (aunque ya esté identificado, para corregirlo) va primero.
    val list = remember(pending, focused, skipped.size, done.size) {
        val base = (pending.filter { it.id !in skipped } + pending.filter { it.id in skipped }).filter { it.id !in done }
        val f = focused?.takeIf { it.id !in done }
        if (f != null && base.none { it.id == f.id }) listOf(f) + base else base.sortedBy { if (it.id == focusFileId) 0 else 1 }
    }
    var expanded by rememberSaveable { mutableStateOf(focusFileId ?: -1L) }
    val expandedId = if (list.any { it.id == expanded }) expanded else list.firstOrNull { it.id !in skipped }?.id ?: -1L
    val dissolved = remember { mutableStateListOf<String>() }
    val groups = c.repo.groupProposals(pending).filter { it.id !in dissolved }
    val grouped = groups.flatMap { g -> g.files.map { it.id } }.toSet()
    val singles = list.filter { it.id !in grouped || it.id == focusFileId }
    val safe = list.filter { it.isSafe() && it.id != expandedId && it.id !in grouped }
    val theme = AppTheme.colors

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = statusTop(), bottom = navBottom() + 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                BackBar("Revisar coincidencias", nav::back)
                Text(
                    when (list.size) {
                        0 -> "Nada que revisar."
                        1 -> "1 archivo cuyo nombre no supe leer del todo."
                        else -> "${list.size} archivos cuyo nombre no supe leer del todo."
                    },
                    style = label(12f, 500), color = theme.textMuted, modifier = Modifier.padding(top = 2.dp),
                )
            }
            suggestion?.let { sug ->
                item(key = "suggestion") {
                    SuggestionCard(
                        sug, applying,
                        onApply = {
                            applying = true
                            scope.launch { c.repo.applyDirSuggestion(sug); applying = false; suggestion = null }
                        },
                        onDismiss = { suggestion = null },
                    )
                }
            }
            if (list.isEmpty()) {
                item {
                    EmptyState(
                        "Todo en orden", "He sabido leer todos los nombres. Si algo sale mal en la biblioteca, puedes corregirlo desde su ficha.",
                        Modifier.padding(top = 60.dp),
                    )
                }
            }
            items(groups, key = { it.id }) { g ->
                GroupCard(
                    g,
                    onAccept = { title, season, first -> scope.launch { c.repo.acceptGroup(g, title, season, first) } },
                    onSplit = { dissolved.add(g.id) },
                )
            }
            items(singles, key = { it.id }) { f ->
                if (f.id == expandedId) {
                    ExpandedCard(
                        f,
                        onSaveEpisode = { show, s, e, rule ->
                            scope.launch {
                                c.repo.identifyEpisode(f.id, show, s, e, rule)
                                // Una corrección ya puede enseñar cómo va el resto de la carpeta.
                                suggestion = c.repo.suggestForDir(f.id)
                            }
                            done.add(f.id)
                            expanded = -1
                        },
                        onSaveMovie = { title, year -> scope.launch { c.repo.identifyMovie(f.id, title, year) }; done.add(f.id); expanded = -1 },
                        onSkip = { skipped.add(f.id); expanded = -1 },
                    )
                } else {
                    CollapsedCard(
                        f,
                        onAccept = { scope.launch { c.repo.acceptGuess(listOf(f.id)) } },
                        onFix = { expanded = f.id },
                        onHide = { scope.launch { c.repo.hideFile(f.id) } },
                    )
                }
            }
        }
        if (safe.isNotEmpty()) {
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, theme.bg.copy(alpha = 0.95f), theme.bg)))
                    .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = navBottom() + 16.dp),
            ) {
                PrimaryPill(
                    if (safe.size == 1) "Aceptar la segura" else "Aceptar las ${safe.size} seguras",
                    { scope.launch { c.repo.acceptGuess(safe.map { it.id }) } }, Modifier.fillMaxWidth(), height = 50.dp,
                )
            }
        }
    }
}

/** Propuesta de un grupo de hermanos: se edita una vez y se ve el antes y el después. */
@Composable
private fun GroupCard(
    g: com.themralex.arca.data.Repository.GroupProposal,
    onAccept: (String, Int, Int) -> Unit,
    onSplit: () -> Unit,
) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(16.dp)
    val head = g.files.first()
    var show by rememberSaveable(g.id) { mutableStateOf(head.guessTitle.orEmpty()) }
    var season by rememberSaveable(g.id) { mutableStateOf((head.guessSeason ?: 1).toString()) }
    var first by rememberSaveable(g.id) { mutableStateOf((head.guessEpisode ?: 1).toString()) }
    var all by rememberSaveable(g.id) { mutableStateOf(false) }
    val s = season.toIntOrNull()
    val e = first.toIntOrNull()
    val shift = (e ?: head.guessEpisode ?: 1) - (head.guessEpisode ?: 1)

    Column(
        Modifier.fillMaxWidth().clip(shape).background(c.accent.copy(alpha = 0.10f)).border(1.dp, c.accent.copy(alpha = 0.45f), shape).padding(14.dp),
    ) {
        Text(
            if (g.files.size == 1) "¿Es un episodio?" else "¿Estos ${g.files.size} son de la misma serie?",
            style = label(14f, 800), color = c.textPrimary,
        )
        head.reason?.let { Text(it, style = label(11.5f, 500), color = c.textMuted, modifier = Modifier.padding(top = 4.dp)) }
        FieldLabel("Serie")
        AppTextField(show, { show = it }, Modifier.fillMaxWidth(), placeholder = "Nombre de la serie")
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                FieldLabel("Temporada", top = 0.dp)
                AppTextField(season, { season = it.filter(Char::isDigit).take(3) }, Modifier.fillMaxWidth(), numeric = true)
            }
            Column(Modifier.weight(1f)) {
                FieldLabel("Primer episodio", top = 0.dp)
                AppTextField(first, { first = it.filter(Char::isDigit).take(4) }, Modifier.fillMaxWidth(), numeric = true)
            }
        }
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (if (all) g.files else g.files.take(4)).forEach { f ->
                Column {
                    Text(f.name, style = MonoText.copy(fontSize = 11.sp), color = Color(0xFFD6DAE0), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "→  ${show.ifBlank { "?" }} · T${s ?: "?"} · E${((f.guessEpisode ?: 1) + shift).toString().padStart(2, '0')}",
                        style = label(11.5f, 800), color = c.accent, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (g.files.size > 4) {
            GlassPill(if (all) "Ver menos" else "Ver los ${g.files.size}", { all = !all }, Modifier.padding(top = 8.dp), height = 34.dp, fontSize = 12f)
        }
        Text("Lo que añadas después con el mismo tipo de nombre entrará solo.", style = label(11f, 500), color = c.textFaint, modifier = Modifier.padding(top = 8.dp))
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryPill(
                "Aceptar la carpeta", { onAccept(show, s!!, e!!) },
                Modifier.weight(1f), height = 44.dp, enabled = show.isNotBlank() && s != null && e != null,
            )
            GlassPill("Una a una", onSplit, height = 44.dp, fontSize = 13f, textColor = c.textSecondary)
        }
    }
}

@Composable
private fun CollapsedCard(f: FileEntity, onAccept: () -> Unit, onFix: () -> Unit, onHide: () -> Unit) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(16.dp)
    val guess = f.guessLabel()
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.035f)).border(1.dp, c.border, shape).padding(14.dp),
    ) {
        Text(f.name, style = MonoText.copy(fontSize = 11.5.sp), color = Color(0xFFD6DAE0), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (guess != null && f.status != FileStatus.UNIDENTIFIED) {
            Row(Modifier.padding(top = 7.dp)) {
                Text(guess, style = label(12f, 600), color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text(" — ${f.confidence} %", style = label(12f, 600), color = Color(0xFF7E8691))
            }
            Row(Modifier.padding(top = 11.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassPill("Es correcto", onAccept, Modifier.weight(1f), icon = AppIcons.Check, height = 40.dp, fontSize = 12.5f)
                GlassPill("Corregir", onFix, height = 40.dp, fontSize = 12.5f, textColor = c.textMuted)
            }
        } else {
            Text(
                f.reason ?: "Sin coincidencia", style = label(12f, 500), color = c.textMuted, modifier = Modifier.padding(top = 7.dp),
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Row(Modifier.padding(top = 11.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassPill("Buscar título", onFix, Modifier.weight(1f), icon = AppIcons.Search, height = 40.dp, fontSize = 12.5f)
                GlassPill("Ocultar", onHide, height = 40.dp, fontSize = 12.5f, textColor = c.textMuted)
            }
        }
    }
}

@Composable
private fun ExpandedCard(
    f: FileEntity,
    onSaveEpisode: (String, Int, Int, Boolean) -> Unit,
    onSaveMovie: (String, Int?) -> Unit,
    onSkip: () -> Unit,
) {
    val c = AppTheme.colors
    val container = LocalContainer.current
    val lib by container.repo.library.collectAsStateWithLifecycle()
    val shows = remember(lib) { lib.shows.map { it.title }.sorted() }
    val startAsEpisode = (f.manualKind ?: f.kind) == FileKind.EPISODE || (f.kind == FileKind.UNKNOWN && f.guessSeason != null)
    var asEpisode by rememberSaveable(f.id) { mutableStateOf(startAsEpisode) }
    var show by rememberSaveable(f.id) { mutableStateOf(f.manualTitle ?: f.guessTitle ?: "") }
    var season by rememberSaveable(f.id) { mutableStateOf(((f.manualSeason ?: f.guessSeason) ?: 1).toString()) }
    var episode by rememberSaveable(f.id) { mutableStateOf(((f.manualEpisode ?: f.guessEpisode) ?: 1).let { "%02d".format(it) }) }
    var title by rememberSaveable(f.id) { mutableStateOf(f.manualTitle ?: f.nfoTitle ?: f.guessTitle ?: "") }
    var year by rememberSaveable(f.id) { mutableStateOf((f.manualYear ?: f.guessYear ?: f.yearHint)?.toString() ?: "") }
    var rule by rememberSaveable(f.id) { mutableStateOf(f.compactToken != null) }
    var menu by remember { mutableStateOf(false) }
    val folderFiles by remember(f.folderId) { container.repo.folderFiles(f.folderId) }.collectAsStateWithLifecycle(emptyList())
    val compactCount = folderFiles.count { it.compactNumber != null }
    val shape = RoundedCornerShape(16.dp)
    val border = if (f.status == FileStatus.IDENTIFIED) c.borderStrong else c.resume.copy(alpha = 0.35f)

    Column(
        Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.055f)).border(1.dp, border, shape).padding(14.dp).animateContentSize(),
    ) {
        Text(f.name, style = MonoText.copy(fontSize = 11.5.sp), color = Color(0xFFE4E7EC), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(f.relPath.substringBeforeLast('/', "").ifEmpty { "/" }, style = MonoText.copy(fontSize = 10.sp), color = c.textFaint, modifier = Modifier.padding(top = 3.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (f.status != FileStatus.IDENTIFIED) {
            Row(Modifier.padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(c.resume))
                Spacer(Modifier.width(7.dp))
                val why = f.reason ?: "no reconozco el patrón"
                Text(
                    if (f.confidence > 0) "${f.confidence} % de confianza — $why" else why.replaceFirstChar { it.uppercase() },
                    style = label(11.5f, 600), color = c.resume,
                )
            }
        }
        Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.09f)))
        Spacer(Modifier.height(12.dp))
        SegmentedTabs(listOf("Episodio", "Película"), if (asEpisode) 0 else 1, { asEpisode = it == 0 }, height = 30.dp)

        if (asEpisode) {
            FieldLabel("Serie")
            Box {
                AppTextField(
                    show, { show = it }, Modifier.fillMaxWidth(), placeholder = "Nombre de la serie",
                    trailing = if (shows.isNotEmpty()) ({
                        Icon(AppIcons.ChevronDown, "Elegir serie", tint = c.textMuted, modifier = Modifier.size(28.dp).clip(CircleShape).onClick { menu = true }.padding(7.dp))
                    }) else null,
                )
                DropdownMenu(menu, { menu = false }, containerColor = c.surfaceSheet) {
                    shows.forEach { s ->
                        DropdownMenuItem({ Text(s, style = label(13.5f, 600), color = c.textPrimary) }, { show = s; menu = false })
                    }
                }
            }
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    FieldLabel("Temporada", top = 0.dp)
                    AppTextField(season, { season = it.filter(Char::isDigit).take(3) }, Modifier.fillMaxWidth(), numeric = true)
                }
                Column(Modifier.weight(1f)) {
                    FieldLabel("Episodio", top = 0.dp)
                    AppTextField(episode, { episode = it.filter(Char::isDigit).take(4) }, Modifier.fillMaxWidth(), numeric = true)
                }
            }
            if (f.compactToken != null) {
                val pattern = if (f.compactToken.length >= 4) "S" + "E".repeat(f.compactToken.length - 1) else "S1EE"
                Row(
                    Modifier.padding(top = 13.dp).clip(RoundedCornerShape(8.dp)).onClick { rule = !rule }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CheckBox(rule, Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Leer «$pattern» así en toda la carpeta ($compactCount ${if (compactCount == 1) "archivo" else "archivos"})",
                        style = label(11.5f, 600), color = c.textSecondary,
                    )
                }
            }
        } else {
            FieldLabel("Título")
            AppTextField(title, { title = it }, Modifier.fillMaxWidth(), placeholder = "Título de la película")
            FieldLabel("Año")
            AppTextField(year, { year = it.filter(Char::isDigit).take(4) }, Modifier.width(120.dp), numeric = true, placeholder = "—")
        }

        val s = season.toIntOrNull()
        val e = episode.toIntOrNull()
        val valid = if (asEpisode) show.isNotBlank() && s != null && e != null else title.isNotBlank()
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryPill(
                "Guardar",
                { if (asEpisode) onSaveEpisode(show, s!!, e!!, rule && f.compactToken != null) else onSaveMovie(title, year.toIntOrNull()) },
                Modifier.weight(1f), height = 44.dp, enabled = valid,
            )
            GlassPill("Omitir", onSkip, height = 44.dp, fontSize = 13f, textColor = c.textSecondary)
        }
    }
}

@Composable
private fun FieldLabel(text: String, top: androidx.compose.ui.unit.Dp = 14.dp) {
    Text(
        text.uppercase(), style = label(10f, 800).copy(letterSpacing = 0.12.em), color = AppTheme.colors.textFaint,
        modifier = Modifier.padding(top = top, bottom = 6.dp),
    )
}

/** «¿Sigo así con el resto de la carpeta?»: la regla deducida, con ejemplos para fiarse de ella. */
@Composable
private fun SuggestionCard(
    s: com.themralex.arca.data.Repository.DirSuggestion,
    applying: Boolean,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(16.dp)
    val r = s.rule
    Column(
        Modifier.fillMaxWidth().clip(shape).background(c.accent.copy(alpha = 0.10f)).border(1.dp, c.accent.copy(alpha = 0.45f), shape).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(c.accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Icon(AppIcons.Refresh, null, tint = c.accent, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text("¿Sigo así con el resto de «${s.dirName}»?", style = label(14f, 800), color = c.textPrimary, modifier = Modifier.weight(1f))
        }
        val how = if (r.offset == 0) "Todo lo de esta carpeta es de ${r.title}, temporada ${r.season}"
        else "Aquí los números van seguidos: el ${r.offset + 1} es el T${r.season}·E01 de ${r.title}"
        Text(
            how + if (s.agreeing >= 2) ". Coincide con tus ${s.agreeing} correcciones." else ".",
            style = label(12.5f, 500).copy(lineHeight = 18.sp), color = c.textSecondary, modifier = Modifier.padding(top = 10.dp),
        )
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            s.targets.take(3).forEach { (f, e) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(f.name, style = MonoText.copy(fontSize = 11.sp), color = Color(0xFFD6DAE0), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Text("  →  T${r.season}·E%02d".format(e), style = label(11.5f, 800), color = c.accent)
                }
            }
            if (s.targets.size > 3) Text("…y ${s.targets.size - 3} más", style = label(11.5f, 600), color = c.textFaint)
        }
        Text(
            "También se aplicará a lo que añadas después a esta carpeta.",
            style = label(11f, 500), color = c.textFaint, modifier = Modifier.padding(top = 8.dp),
        )
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryPill(
                if (applying) "Arreglando…" else if (s.targets.size == 1) "Arreglar el otro" else "Arreglar los ${s.targets.size}",
                onApply, Modifier.weight(1f), height = 44.dp, enabled = !applying,
            )
            GlassPill("Ahora no", onDismiss, height = 44.dp, fontSize = 13f, textColor = c.textSecondary)
        }
    }
}
