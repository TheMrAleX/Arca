package com.themralex.arca.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.themralex.arca.data.db.FileEntity
import com.themralex.arca.data.db.FileKind
import com.themralex.arca.data.db.FileStatus
import com.themralex.arca.data.db.FolderEntity
import com.themralex.arca.data.model.Library
import com.themralex.arca.data.scan.Scanner
import com.themralex.arca.ui.LocalContainer
import com.themralex.arca.ui.Nav
import com.themralex.arca.ui.components.AppSheet
import com.themralex.arca.ui.components.BackBar
import com.themralex.arca.ui.components.EmptyState
import com.themralex.arca.ui.components.FilterChip
import com.themralex.arca.ui.components.FolderKindSheet
import com.themralex.arca.ui.components.GlassPill
import com.themralex.arca.ui.components.Overline
import com.themralex.arca.ui.components.PrimaryPill
import com.themralex.arca.ui.components.RoundIcon
import com.themralex.arca.ui.components.ScanBanner
import com.themralex.arca.ui.components.SettingsGroup
import com.themralex.arca.ui.components.SettingsRow
import com.themralex.arca.ui.components.SheetContent
import com.themralex.arca.ui.components.label
import com.themralex.arca.ui.components.displayName
import com.themralex.arca.ui.components.onClick
import com.themralex.arca.ui.components.rememberAddFolder
import com.themralex.arca.ui.theme.AppIcons
import com.themralex.arca.ui.theme.AppTheme
import com.themralex.arca.ui.theme.MonoText
import com.themralex.arca.ui.util.Fmt
import kotlinx.coroutines.launch

/** Títulos por carpeta: películas + series con algún episodio en ella. */
private fun titlesIn(lib: Library, folderId: Long): Int =
    lib.movies.count { it.folderId == folderId } + lib.shows.count { s -> s.episodes.any { it.folderId == folderId } }

@Composable
fun FoldersScreen(nav: Nav, embedded: Boolean = false, header: (@Composable () -> Unit)? = null) {
    val c = LocalContainer.current
    val folders by c.repo.folders.collectAsStateWithLifecycle()
    val stats by c.repo.folderStats.collectAsStateWithLifecycle()
    val scan by c.scanner.state.collectAsStateWithLifecycle()
    val lib by c.repo.library.collectAsStateWithLifecycle()
    val add = rememberAddFolder()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = if (embedded) 0.dp else 16.dp, end = if (embedded) 0.dp else 16.dp,
            top = if (embedded) 0.dp else statusTop(), bottom = if (embedded) bottomBarSpace() else navBottom() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Dentro de la biblioteca la cabecera ya la pone ella: aquí no va ninguna.
        if (header != null || !embedded) {
            item {
                if (header != null) header()
                else BackBar("Carpetas", nav::back) {
                    RoundIcon(
                        AppIcons.Plus, "Añadir carpeta", add, size = 40.dp, iconSize = 18.dp, glass = true, tint = AppTheme.colors.textPrimary,
                    )
                }
            }
        }
        val pad = Modifier.padding(horizontal = if (embedded) 16.dp else 0.dp)
        if (scan.running || scan.paused) {
            item { ScanBanner(scan, c.scanner::pause, c.scanner::resume, pad.padding(top = 8.dp)) }
        }
        scan.lastError?.takeIf { !scan.running }?.let { err ->
            item {
                com.themralex.arca.ui.components.NoteCard(
                    "La última exploración se cortó por un fallo mío ($err). Lo que ya estaba sigue ahí.",
                    pad.padding(top = 8.dp), icon = AppIcons.Warning, link = "Reintentar", onLink = { c.scanner.start() },
                )
            }
        }
        if (folders.isEmpty()) {
            item {
                EmptyState(
                    "Ninguna carpeta todavía",
                    "Elige una carpeta del teléfono o de la tarjeta SD y dime si tiene películas o series. Solo leo: no muevo ni renombro nada.",
                    pad.padding(top = 60.dp), action = "Añadir una carpeta", onAction = add,
                )
            }
            return@LazyColumn
        }
        item { Overline("Carpetas vigiladas", pad.padding(top = 8.dp)) }
        items(folders, key = { it.id }) { f ->
            val st = stats.firstOrNull { it.folderId == f.id }
            val scanningThis = scan.running && scan.folderName == f.name
            FolderRow(f, titlesIn(lib, f.id), st?.doubtful?.plus(st.unidentified) ?: 0, scanningThis, pad) { nav.folder(f.id) }
        }
        item {
            Row(pad.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassPill("Añadir carpeta", add, icon = AppIcons.Plus, height = 44.dp, fontSize = 13f)
                GlassPill("Explorar todo", { c.scanner.start() }, icon = AppIcons.Refresh, height = 44.dp, fontSize = 13f, enabled = !scan.running)
            }
        }
        item {
            Text(
                "Leo los nombres de los archivos y, si hay un .nfo o una carátula (poster.jpg, folder.jpg) al lado, les hago caso antes que al nombre. " +
                    "Lo que no sé leer va a «Revisar coincidencias».",
                style = label(12f, 500).copy(lineHeight = 17.sp), color = AppTheme.colors.textFaint, modifier = pad.padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun FolderRow(f: FolderEntity, titles: Int, pending: Int, scanning: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.border, shape).onClick(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(Color.White.copy(alpha = 0.07f)), contentAlignment = Alignment.Center) {
            Icon(if (f.unavailable) AppIcons.Alert else AppIcons.Folder, null, tint = if (f.unavailable) c.resume else c.textMuted, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(f.displayPath, style = label(12.5f, 700), color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val (text, color) = when {
                f.unavailable -> "No puedo leerla: vuelve a darme permiso" to c.resume
                scanning -> "Explorando ahora…" to c.accent
                f.lastScan == 0L -> "Sin explorar todavía" to c.textFaint
                else -> buildList {
                    add(Fmt.plural(titles, "título", "títulos"))
                    if (pending > 0) add("$pending por revisar")
                    add(Fmt.ago(f.lastScan))
                }.joinToString(" · ") to c.textFaint
            }
            Text(text, style = label(11f, if (scanning) 600 else 500), color = color, modifier = Modifier.padding(top = 3.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(
            f.kind.displayName().replace("Detectar sola", "Auto"), style = label(10.5f, 800), color = c.textSecondary,
            modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).border(1.dp, Color.White.copy(alpha = 0.11f), CircleShape)
                .padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

// ------------------------------------------------------------------ carpeta en crudo

private enum class FileFilter { ALL, UNIDENTIFIED, DUPLICATES, UNWATCHED }

@Composable
fun FolderDetailScreen(nav: Nav, id: Long) {
    val c = LocalContainer.current
    val folders by c.repo.folders.collectAsStateWithLifecycle()
    val folder = folders.firstOrNull { it.id == id }
    val files by remember(id) { c.repo.folderFiles(id) }.collectAsStateWithLifecycle(emptyList())
    val lib by c.repo.library.collectAsStateWithLifecycle()
    val scan by c.scanner.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var filter by rememberSaveable { mutableStateOf(FileFilter.ALL) }
    var menu by remember { mutableStateOf(false) }
    var changeKind by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var infoFor by remember { mutableStateOf<Long?>(null) }
    if (folder == null) {
        Column(Modifier.fillMaxSize().padding(top = statusTop()).padding(horizontal = 16.dp)) { BackBar(null, nav::back) }
        return
    }
    val videos = files.filter { it.kind != FileKind.SUBTITLE }
    val pending = files.filter { (it.status == FileStatus.DOUBTFUL || it.status == FileStatus.UNIDENTIFIED) && !it.hidden }
    val dups = files.filter { it.status == FileStatus.DUPLICATE }
    val watchedIds = remember(lib) {
        (lib.movies.filter { it.progress?.watched == true }.map { it.id } + lib.shows.flatMap { s -> s.episodes.filter { it.watched }.map { it.id } }).toSet()
    }
    val byId = remember(files) { files.associateBy { it.id } }
    val shown = when (filter) {
        FileFilter.ALL -> files.sortedWith(compareBy({ it.status == FileStatus.IGNORED }, { it.relPath.lowercase() }))
        FileFilter.UNIDENTIFIED -> pending
        FileFilter.DUPLICATES -> dups
        FileFilter.UNWATCHED -> videos.filter { it.status == FileStatus.IDENTIFIED && it.id !in watchedIds }
    }
    val theme = AppTheme.colors

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = statusTop(), bottom = navBottom() + 100.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                BackBar(folder.displayPath, nav::back) { RoundIcon(AppIcons.More, "Opciones de la carpeta", { menu = true }, size = 40.dp, iconSize = 19.dp) }
                Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        folder.kind.displayName(), style = label(10.5f, 800), color = theme.accent,
                        modifier = Modifier.clip(CircleShape).background(theme.accent.copy(alpha = 0.14f))
                            .border(1.dp, theme.accent.copy(alpha = 0.3f), CircleShape).onClick { changeKind = true }.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${Fmt.plural(titlesIn(lib, id), "título", "títulos")} · ${Fmt.plural(videos.size, "archivo", "archivos")} · ${Fmt.size(videos.sumOf { it.size })}",
                        style = label(11.5f, 500), color = theme.textFaint,
                    )
                }
                LazyRow(Modifier.padding(top = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { SolidChip("Todos", filter == FileFilter.ALL) { filter = FileFilter.ALL } }
                    if (pending.isNotEmpty()) item { WarnChip("Sin identificar · ${pending.size}", filter == FileFilter.UNIDENTIFIED) { filter = FileFilter.UNIDENTIFIED } }
                    if (dups.isNotEmpty()) item { FilterChip("Duplicados · ${dups.size}", filter == FileFilter.DUPLICATES, { filter = FileFilter.DUPLICATES }) }
                    item { FilterChip("Sin ver", filter == FileFilter.UNWATCHED, { filter = FileFilter.UNWATCHED }) }
                }
                if (scan.running && scan.folderName == folder.name) ScanBanner(scan, c.scanner::pause, c.scanner::resume, Modifier.padding(bottom = 8.dp))
            }
            if (shown.isEmpty()) {
                item {
                    Text(
                        if (files.isEmpty()) "Todavía no he encontrado vídeos aquí." else "Nada en este filtro.",
                        style = label(13f, 500), color = theme.textMuted, modifier = Modifier.padding(vertical = 30.dp),
                    )
                }
            }
            items(shown, key = { it.id }) { f ->
                FileRow(f, byId, onOpen = {
                    when (f.status) {
                        FileStatus.DOUBTFUL, FileStatus.UNIDENTIFIED -> nav.review(folderId = id, fileId = f.id)
                        FileStatus.IDENTIFIED -> when {
                            lib.movieById.containsKey(f.id) -> nav.movie(f.id)
                            else -> lib.shows.firstOrNull { s -> s.episodes.any { it.id == f.id } }?.let { nav.show(it.id) }
                        }
                        FileStatus.DUPLICATE -> nav.play(f.id)
                        else -> Unit
                    }
                }, onPrefer = { scope.launch { c.repo.preferVersion(f.id) } }, onInfo = { infoFor = f.id })
            }
        }
        // Barra inferior: arreglar dudosos + volver a explorar.
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, theme.bg.copy(alpha = 0.95f), theme.bg)))
                .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = navBottom() + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (pending.isNotEmpty()) {
                PrimaryPill(
                    if (pending.size == 1) "Arreglar el dudoso" else "Arreglar los ${pending.size} dudosos",
                    { nav.review(folderId = id) }, Modifier.weight(1f), height = 50.dp,
                )
            } else {
                GlassPill("Todo identificado", {}, Modifier.weight(1f), icon = AppIcons.Check, height = 50.dp, textColor = theme.success, enabled = false)
            }
            RoundIcon(AppIcons.Refresh, "Volver a explorar", { c.scanner.start(id) }, size = 50.dp, iconSize = 20.dp, glass = true, enabled = !scan.running)
        }
    }

    if (menu) {
        AppSheet({ menu = false }) {
            SheetContent(folder.displayPath) {
                SettingsGroup {
                    SettingsRow("Cambiar qué contiene", value = folder.kind.displayName(), divider = false, icon = AppIcons.Edit, onClick = { menu = false; changeKind = true })
                    SettingsRow("Volver a explorar", icon = AppIcons.Refresh, onClick = { menu = false; c.scanner.start(id) })
                    SettingsRow("Dejar de vigilar", icon = AppIcons.Trash, titleColor = theme.resume, onClick = { menu = false; confirmRemove = true })
                }
            }
        }
    }
    infoFor?.let { fid -> com.themralex.arca.ui.components.FileInfoSheet(fid, { infoFor = null }, onFix = { infoFor = null; nav.review(folderId = id, fileId = fid) }) }
    if (changeKind) {
        FolderKindSheet(folder.displayPath, folder.kind, "Guardar y volver a explorar", { changeKind = false }) { k ->
            changeKind = false
            scope.launch { c.repo.setFolderKind(id, k) }
        }
    }
    if (confirmRemove) {
        AppSheet({ confirmRemove = false }) {
            SheetContent("¿Dejar de vigilar esta carpeta?") {
                Text(
                    "Sus títulos desaparecen de la biblioteca y su progreso se queda guardado por si la vuelves a añadir. Los archivos no se tocan.",
                    style = label(13f, 500).copy(lineHeight = 19.sp), color = theme.textSecondary,
                )
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryPill("Dejar de vigilar", {
                        confirmRemove = false
                        scope.launch { c.repo.removeFolder(id) }
                        nav.back()
                    }, Modifier.weight(1f), color = theme.resume)
                    GlassPill("Cancelar", { confirmRemove = false })
                }
            }
        }
    }
}

@Composable
private fun SolidChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    if (!selected) return FilterChip(text, false, onClick)
    Box(Modifier.height(32.dp).clip(CircleShape).background(c.accent).onClick(onClick = onClick).padding(horizontal = 13.dp), contentAlignment = Alignment.Center) {
        Text(text, style = label(12f, 800), color = c.onAccent)
    }
}

@Composable
private fun WarnChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val r = AppTheme.colors.resume
    Box(
        Modifier.height(32.dp).clip(CircleShape).background(r.copy(alpha = if (selected) 0.24f else 0.12f))
            .border(1.dp, r.copy(alpha = if (selected) 0.8f else 0.32f), CircleShape).onClick(onClick = onClick).padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = label(12f, 700), color = r) }
}

/** "T2·E04 «El pozo seco»" o "Título (2024)". */
fun FileEntity.matchLabel(): String? {
    val kind = Scanner.effectiveKind(this)
    val title = manualTitle ?: nfoTitle ?: guessTitle
    return when (kind) {
        FileKind.EPISODE -> {
            val s = Scanner.effectiveSeason(this) ?: return title
            val e = Scanner.effectiveEpisode(this) ?: return title
            "T$s·E%02d".format(e) + (guessEpisodeTitle?.takeIf { manualKind == null }?.let { " «$it»" } ?: title?.let { " · $it" } ?: "")
        }
        FileKind.MOVIE -> title?.let { t -> (manualYear ?: nfoYear ?: guessYear)?.let { "$t ($it)" } ?: t }
        else -> null
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun FileRow(f: FileEntity, byId: Map<Long, FileEntity>, onOpen: () -> Unit, onPrefer: () -> Unit, onInfo: (() -> Unit)? = null) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(12.dp)
    val doubtful = f.status == FileStatus.DOUBTFUL
    val ignored = f.status == FileStatus.IGNORED || f.hidden
    val (icon: ImageVector, tint: Color, bg: Color) = when {
        f.hidden -> Triple(AppIcons.EyeOff, c.textDisabled, Color.White.copy(alpha = 0.05f))
        f.status == FileStatus.IDENTIFIED -> Triple(AppIcons.Check, c.success, c.success.copy(alpha = 0.13f))
        doubtful -> Triple(AppIcons.Alert, c.resume, c.resume.copy(alpha = 0.15f))
        f.status == FileStatus.UNIDENTIFIED -> Triple(AppIcons.Question, c.textFaint, Color.White.copy(alpha = 0.06f))
        f.status == FileStatus.DUPLICATE -> Triple(AppIcons.Copy, c.textMuted, Color.White.copy(alpha = 0.06f))
        f.status == FileStatus.SUBTITLE -> Triple(AppIcons.Lines, c.textMuted, Color.White.copy(alpha = 0.06f))
        else -> Triple(AppIcons.Close, c.textDisabled, Color.White.copy(alpha = 0.05f))
    }
    val tech = listOfNotNull(Fmt.size(f.size), f.videoCodec).joinToString(" · ")
    val (detail, detailColor) = when {
        f.hidden -> "Oculto por ti" to Color(0xFF6E7681)
        f.status == FileStatus.IDENTIFIED -> listOfNotNull(f.matchLabel(), tech).joinToString(" · ") to Color(0xFF7E8691)
        doubtful -> if (f.altSeason != null && f.guessSeason != null)
            "Dudoso — ¿T${f.guessSeason}·E%02d o T${f.altSeason}·E${f.altEpisode}? Tócalo para decidir".format(f.guessEpisode ?: 0) to c.resume
        else "Dudoso — ${f.reason ?: "tócalo para decidir"}" to c.resume
        f.status == FileStatus.UNIDENTIFIED -> "Sin identificar · $tech" to Color(0xFF7E8691)
        f.status == FileStatus.DUPLICATE -> "Duplicado · ${listOfNotNull(f.matchLabel(), com.themralex.arca.data.model.qualityLabel(f.width, f.height), Fmt.size(f.size)).joinToString(" · ")}" to Color(0xFF7E8691)
        f.status == FileStatus.SUBTITLE -> {
            val target = f.subtitleOf?.let { byId[it] }
            "Subtítulo externo · " + (target?.let { "enlazado a ${it.matchLabel()?.substringBefore(' ') ?: it.name}" } ?: "sin vídeo al que enlazarlo") to Color(0xFF7E8691)
        }
        else -> (f.reason ?: "Ignorado por la regla de muestras") to Color(0xFF6E7681)
    }
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .then(
                if (ignored) Modifier.drawBehind {
                    drawRoundRect(
                        Color.White.copy(alpha = 0.1f), cornerRadius = CornerRadius(12.dp.toPx()),
                        style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
                    )
                } else Modifier
                    .background(if (doubtful) c.resume.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.035f))
                    .border(1.dp, if (doubtful) c.resume.copy(alpha = 0.3f) else Color.White.copy(alpha = 0.07f), shape),
            )
            .combinedClickable(onClick = onOpen, onLongClick = onInfo).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(bg), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(15.dp))
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                f.name, style = MonoText.copy(fontSize = 11.sp),
                color = when {
                    ignored -> c.textFaint
                    doubtful -> c.textPrimary
                    else -> Color(0xFFD6DAE0)
                },
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                detail, style = label(10.5f, if (doubtful) 600 else 500), color = detailColor,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
            )
        }
        when (f.status) {
            FileStatus.DOUBTFUL, FileStatus.UNIDENTIFIED -> if (!f.hidden) Icon(AppIcons.ChevronRight, null, tint = c.textDisabled, modifier = Modifier.size(15.dp))
            FileStatus.DUPLICATE -> GlassPill("Elegir", onPrefer, height = 32.dp, fontSize = 12f)
            else -> Unit
        }
    }
}
