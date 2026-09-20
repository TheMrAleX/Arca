package com.themralex.arca.data.scan

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.room.withTransaction
import com.themralex.arca.data.BackupManager
import com.themralex.arca.data.Prefs
import com.themralex.arca.data.db.AppDatabase
import com.themralex.arca.data.db.EpisodeEntity
import com.themralex.arca.data.db.FileEntity
import com.themralex.arca.data.db.FileKind
import com.themralex.arca.data.db.FileStatus
import com.themralex.arca.data.db.FolderEntity
import com.themralex.arca.data.db.MovieEntity
import com.themralex.arca.data.db.ShowEntity
import com.themralex.arca.data.meta.Absolute
import com.themralex.arca.data.parse.CompactReading
import com.themralex.arca.data.parse.FolderKind
import com.themralex.arca.data.parse.NameParser
import com.themralex.arca.data.parse.ParseResult
import com.themralex.arca.data.parse.ParsedKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

data class ScanState(
    val running: Boolean = false,
    val paused: Boolean = false,
    val phase: Phase = Phase.IDLE,
    val folderName: String? = null,
    val currentPath: String? = null,
    val done: Int = 0,
    val total: Int = 0,
    val newTitles: Int = 0,
    val unidentified: Int = 0,
    val lastFinished: Long = 0,
    val lastNewTitles: Int = 0,
    /** Motivo del último fallo, para enseñarlo en Carpetas en vez de callarlo. */
    val lastError: String? = null,
) {
    enum class Phase { IDLE, WALKING, PROBING }
    val fraction: Float get() = if (total > 0) done.toFloat() / total else 0f
}

/** Por encima de esta confianza el emparejamiento se acepta solo (SPEC §6.4). */
const val CONFIDENCE_THRESHOLD = 80

/**
 * Explora las carpetas vigiladas, deduce qué es cada archivo y reconstruye el catálogo.
 * Solo lee: nunca escribe en las carpetas del usuario.
 */
class Scanner(
    private val context: Context,
    private val db: AppDatabase,
    private val prefs: Prefs,
    private val probe: MediaProbe,
    private val backup: BackupManager,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(ScanState())
    val state: StateFlow<ScanState> = _state
    private var job: Job? = null
    @Volatile private var rerun = false

    /**
     * Explora todas las carpetas (o solo una). Si ya hay una exploración en marcha, se
     * apunta otra completa para cuando acabe (p. ej. se añadió una carpeta a mitad).
     */
    @Synchronized
    fun start(onlyFolder: Long? = null) {
        if (job?.isActive == true) { rerun = true; return }
        rerun = false
        val j = scope.launch(Dispatchers.IO) {
            _state.value = ScanState(running = true, phase = ScanState.Phase.WALKING)
            var newTitles = 0
            var failure: String? = null
            try {
                val before = titleCount()
                val folders = db.folders().allNow().filter { onlyFolder == null || it.id == onlyFolder }
                for (f in folders) {
                    ensureActive()
                    scanFolder(f)
                    // Lo que venía de una copia de seguridad y esperaba a esta carpeta. Si traía
                    // reglas, cambian cómo se leen los nombres, así que se vuelve a pasar por ella.
                    if (backup.applyPending(f)) scanFolder(f)
                }
                rebuildLibrary()
                newTitles = (titleCount() - before).coerceAtLeast(0)
                _state.update { it.copy(newTitles = newTitles) }
                probeAll()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Fallo explorando", e)
                failure = "${e.javaClass.simpleName}: ${e.message?.lineSequence()?.firstOrNull() ?: ""}"
            } finally {
                val paused = _state.value.paused
                _state.value = ScanState(
                    paused = paused,
                    lastFinished = if (paused) _state.value.lastFinished else System.currentTimeMillis(),
                    lastNewTitles = newTitles,
                    lastError = failure,
                )
            }
        }
        job = j
        j.invokeOnCompletion { if (rerun && !_state.value.paused) start() }
    }

    fun pause() {
        _state.update { it.copy(paused = true) }
        job?.cancel()
    }

    fun resume() {
        _state.update { it.copy(paused = false) }
        start()
    }

    private suspend fun titleCount(): Int = db.library().allMovies().size + db.library().allShows().size

    // ------------------------------------------------------------------ recorrido

    private data class Walked(
        val doc: Saf.Doc,
        val parentDocId: String,
        /** Carpetas desde la raíz (excluida) hasta el padre. */
        val dirs: List<String>,
    ) {
        val relPath: String get() = (dirs + doc.name).joinToString("/")
    }

    private class DirExtras {
        val images = HashMap<String, String>()   // nombre en minúsculas -> uri
        val nfos = HashMap<String, String>()
    }

    private suspend fun scanFolder(folder: FolderEntity) = coroutineScope {
        val tree = Uri.parse(folder.treeUri)
        val cr = context.contentResolver
        val settings = prefs.settings.value
        _state.update { it.copy(folderName = folder.name, phase = ScanState.Phase.WALKING, currentPath = folder.displayPath) }

        val rootId = runCatching { Saf.rootDocId(tree) }.getOrNull()
        val walked = ArrayList<Walked>()
        val extras = HashMap<String, DirExtras>()
        val dirNames = HashMap<String, List<String>>()
        try {
            val queue = ArrayDeque<Pair<String, List<String>>>()
            queue += rootId!! to emptyList()
            while (queue.isNotEmpty()) {
                ensureActive()
                val (dirId, dirs) = queue.removeFirst()
                dirNames[dirId] = dirs
                _state.update { it.copy(currentPath = (listOf(folder.displayPath) + dirs).joinToString("/")) }
                val ex = DirExtras()
                extras[dirId] = ex
                for (d in Saf.children(cr, tree, dirId)) {
                    if (NameParser.isHidden(d.name)) continue
                    if (d.isDir) {
                        if (settings.ignoreSamples && NameParser.isIgnoredDir(d.name)) continue
                        queue += d.id to (dirs + d.name)
                        continue
                    }
                    val ext = NameParser.extension(d.name)
                    when {
                        NameParser.isVideo(d.name) || NameParser.isSubtitle(d.name) -> walked += Walked(d, dirId, dirs)
                        NameParser.isImage(d.name) -> ex.images[d.name.lowercase()] = Saf.docUri(tree, d.id).toString()
                        ext == "nfo" -> ex.nfos[d.name.lowercase()] = Saf.docUri(tree, d.id).toString()
                    }
                }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Sin permiso para ${folder.displayPath}", e)
            db.folders().setScanned(folder.id, folder.lastScan, unavailable = true)
            return@coroutineScope
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "No se pudo recorrer ${folder.displayPath}", e)
            db.folders().setScanned(folder.id, folder.lastScan, unavailable = true)
            return@coroutineScope
        }

        val existing = db.files().inFolder(folder.id).associateBy { it.documentId }
        val rules = db.rules().forFolder(folder.id)
        val compactRule = rules.firstOrNull { it.pattern == RULE_COMPACT3 }?.let { CompactReading.valueOf(it.interpretation) }
        // Reglas aprendidas de tus correcciones, por subcarpeta: "en «2», el 31 es T2·E01".
        val dirRules = rules.filter { it.pattern.startsWith(NameParser.DirRule.PREFIX) }
            .mapNotNull { r -> NameParser.DirRule.decode(r.interpretation)?.let { r.pattern.removePrefix(NameParser.DirRule.PREFIX) to it } }
            .toMap()
        val rootName = folder.name

        // 1. Vídeos: parsear y fusionar con lo que ya había.
        val videos = walked.filter { NameParser.isVideo(it.doc.name) }
        val parsed = videos.map { w ->
            w to NameParser.parse(w.doc.name, w.dirs, folder.kind, rootName, compactRule, settings.ignoreSamples)
        }.toMutableList()

        // 2. Ambigüedad de números compactos resuelta por el resto de la carpeta.
        if (compactRule == null) {
            val groups = parsed.withIndex()
                .filter { (_, p) -> p.second.compactNumber != null && p.second.compactNumber!! < 1000 && p.second.altSeason != null }
                .groupBy { (_, p) -> p.first.parentDocId + "|" + NameParser.key(p.second.title ?: "") }
            for ((_, items) in groups) {
                // Se decide con todos los compactos del grupo, también los que no son ambiguos (S110).
                val all = parsed.filter { p ->
                    p.first.parentDocId == items.first().value.first.parentDocId &&
                        p.second.compactNumber != null && p.second.compactNumber!! < 1000 &&
                        NameParser.key(p.second.title ?: "") == NameParser.key(items.first().value.second.title ?: "")
                }.map { it.second.compactNumber!! }
                val reading = NameParser.resolveCompactGroup(all) ?: continue
                for ((idx, p) in items) {
                    val n = p.second.compactNumber!!
                    val (s, e) = if (reading == CompactReading.SEE) (n / 100) to (n % 100) else (n / 10) to (n % 10)
                    parsed[idx] = p.first to p.second.copy(
                        season = s, episode = e, confidence = 88, reason = null, altSeason = null, altEpisode = null,
                    )
                }
            }
        }

        // 2.5. Carpeta numerada de corrido (estilo anime): "70.mp4", "InuYasha - 100 Latino.mp4".
        // Se decide con la carpeta entera: si sus números van seguidos, son episodios de verdad
        // y no temporada+episodio compactos (el 100 no es T1·E00, es el episodio 100).
        if (folder.kind != FolderKind.MOVIES) for ((_, items) in parsed.withIndex().groupBy { it.value.first.parentDocId }) {
            val dirName = items.first().value.first.dirs.lastOrNull()
            val fixes = NameParser.plainNumberingFixes(
                items.map { it.value.first.doc.name to it.value.second }, dirName, rootName, CONFIDENCE_THRESHOLD,
            )
            for ((i, fixed) in fixes) {
                val at = items[i].index
                parsed[at] = parsed[at].first to fixed
            }
        }

        // 3. Numeración seguida entre temporadas: la carpeta 2 empieza en el 31 porque la 1 acaba en el 30.
        val refs = parsed.mapNotNull { (_, p) ->
            if (p.kind == ParsedKind.EPISODE && p.title != null && p.season != null && p.episode != null)
                NameParser.EpRef(NameParser.key(p.title), p.season, p.episode, p.seasonFromFolder) else null
        }
        val offsets = NameParser.absoluteOffsets(refs)
        if (offsets.isNotEmpty()) for (i in parsed.indices) {
            val (w, p) = parsed[i]
            if (p.kind != ParsedKind.EPISODE || p.title == null || p.season == null || p.episode == null) continue
            val r = offsets[NameParser.key(p.title) to p.season] ?: continue
            val e = p.episode - r.offset
            parsed[i] = w to p.copy(
                episode = e, episodeEnd = p.episodeEnd?.minus(r.offset), rawEpisode = p.episode,
                confidence = if (r.sure) maxOf(p.confidence, 88) else minOf(p.confidence, 65),
                reason = if (r.sure) null else "numeración seguida: ¿el ${p.episode} es T${p.season}·E%02d?".format(e),
            )
        }

        // 4. Lo que tú enseñaste manda sobre todo lo anterior.
        if (dirRules.isNotEmpty()) for (i in parsed.indices) {
            val (w, p) = parsed[i]
            val rule = dirRules[w.parentDocId] ?: continue
            if (p.kind == ParsedKind.IGNORED) continue
            val raw = p.rawEpisode ?: p.episode ?: NameParser.numberHint(w.doc.name) ?: continue
            val e = raw - rule.offset
            if (e < 0) continue
            parsed[i] = w to p.copy(
                kind = ParsedKind.EPISODE, title = rule.title, season = rule.season, episode = e, episodeEnd = null,
                rawEpisode = raw, confidence = 100, reason = null, altSeason = null, altEpisode = null,
            )
        }

        val now = System.currentTimeMillis()
        val keepIds = HashSet<Long>()
        val toInsert = ArrayList<FileEntity>()
        val toUpdate = ArrayList<FileEntity>()
        for ((w, p) in parsed) {
            val old = existing[w.doc.id]
            val ex = extras[w.parentDocId]
            val art = findArt(w, p, extras, dirNames, ex)
            val nfo = findNfo(w, p, extras, dirNames, ex)
            val changed = old == null || old.size != w.doc.size || old.lastModified != w.doc.lastModified
            val base = (old ?: FileEntity(
                folderId = folder.id, documentId = w.doc.id, parentDocId = w.parentDocId,
                uri = Saf.docUri(tree, w.doc.id).toString(), relPath = w.relPath, name = w.doc.name,
                size = w.doc.size, lastModified = w.doc.lastModified, addedAt = now,
            ))
            var f = applyParse(base, p).copy(
                parentDocId = w.parentDocId, relPath = w.relPath, name = w.doc.name,
                size = w.doc.size, lastModified = w.doc.lastModified,
                posterUri = art.first, fanartUri = art.second,
                nfoTitle = nfo?.title, nfoYear = nfo?.year, nfoPlot = nfo?.plot, nfoGenres = nfo?.genres,
            )
            if (changed && old != null) f = f.copy(probed = false, thumbPath = null)
            if (old == null) toInsert += f else { toUpdate += f; keepIds += old.id }
        }

        // 5. Guardar vídeos y luego enlazar los subtítulos externos.
        db.withTransaction {
            db.files().updateAll(toUpdate)
            db.files().insertAll(toInsert)
        }
        val videoRows = db.files().inFolder(folder.id).filter { it.kind != FileKind.SUBTITLE }
        val byParent = videoRows.groupBy { it.parentDocId }
        val subInsert = ArrayList<FileEntity>()
        val subUpdate = ArrayList<FileEntity>()
        for (w in walked.filter { NameParser.isSubtitle(it.doc.name) }) {
            val candidates = byParent[w.parentDocId].orEmpty()
            var link: Pair<FileEntity, Pair<String?, Boolean>>? = null
            for (v in candidates.sortedByDescending { it.name.length }) {
                val info = NameParser.subtitleInfo(w.doc.name, NameParser.baseName(v.name)) ?: continue
                link = v to info
                break
            }
            // Un único vídeo en la carpeta: el subtítulo es suyo aunque no coincida el nombre.
            if (link == null && candidates.size == 1) link = candidates[0] to (null to false)
            val old = existing[w.doc.id]
            val f = (old ?: FileEntity(
                folderId = folder.id, documentId = w.doc.id, parentDocId = w.parentDocId,
                uri = Saf.docUri(tree, w.doc.id).toString(), relPath = w.relPath, name = w.doc.name,
                size = w.doc.size, lastModified = w.doc.lastModified, addedAt = now,
            )).copy(
                kind = FileKind.SUBTITLE, status = FileStatus.SUBTITLE, confidence = 100,
                subtitleOf = link?.first?.id, subtitleLang = link?.second?.first,
                subtitleForced = link?.second?.second ?: false,
                reason = if (link == null) "Subtítulo sin vídeo" else null,
                probed = true,
            )
            if (old == null) subInsert += f else { subUpdate += f; keepIds += old.id }
        }
        val gone = existing.values.filter { it.id !in keepIds }.map { it.id }
        db.withTransaction {
            db.files().updateAll(subUpdate)
            db.files().insertAll(subInsert)
            if (gone.isNotEmpty()) db.files().deleteIds(gone)
        }
        markDuplicates(folder.id)
        db.folders().setScanned(folder.id, System.currentTimeMillis(), unavailable = false)
    }

    private fun artCandidates(base: String) = listOf("$base-poster", "$base.poster", "$base-cover", base)

    /** Carátula y fondo que acompañan al archivo. */
    private fun findArt(
        w: Walked, p: ParseResult,
        extras: Map<String, DirExtras>, dirNames: Map<String, List<String>>, ex: DirExtras?,
    ): Pair<String?, String?> {
        fun pick(e: DirExtras?, names: List<String>): String? {
            if (e == null) return null
            for (n in names) for (x in listOf("jpg", "jpeg", "png", "webp")) e.images["${n.lowercase()}.$x"]?.let { return it }
            return null
        }
        val base = NameParser.baseName(w.doc.name)
        val generic = listOf("poster", "folder", "cover", "movie")
        val fanart = listOf("fanart", "backdrop", "background", "landscape")
        return if (p.kind == ParsedKind.EPISODE) {
            // La carátula de la serie está en su carpeta (padre de la de temporada) o junto a los episodios.
            val showDirId = showDirId(w, dirNames)
            val showEx = showDirId?.let { extras[it] }
            val poster = pick(showEx, generic + "show") ?: pick(ex, generic + "show")
            val fan = pick(showEx, fanart) ?: pick(ex, fanart)
            poster to fan
        } else {
            val poster = pick(ex, artCandidates(base)) ?: pick(ex, generic)
            val fan = pick(ex, listOf("$base-fanart", "$base-backdrop") + fanart)
            poster to fan
        }
    }

    private fun showDirId(w: Walked, dirNames: Map<String, List<String>>): String? {
        // Busca el directorio cuyo camino es el del padre menos la carpeta de temporada.
        val dirs = w.dirs
        if (dirs.isEmpty()) return null
        val target = if (NameParser.seasonFromDir(dirs.last()) != null) dirs.dropLast(1) else dirs
        return dirNames.entries.firstOrNull { it.value == target }?.key
    }

    private data class Nfo(val title: String?, val year: Int?, val plot: String?, val genres: String?)

    private fun findNfo(
        w: Walked, p: ParseResult,
        extras: Map<String, DirExtras>, dirNames: Map<String, List<String>>, ex: DirExtras?,
    ): Nfo? {
        val base = NameParser.baseName(w.doc.name).lowercase()
        val uri = if (p.kind == ParsedKind.EPISODE) {
            val showEx = showDirId(w, dirNames)?.let { extras[it] }
            showEx?.nfos?.get("tvshow.nfo") ?: ex?.nfos?.get("tvshow.nfo")
        } else {
            ex?.nfos?.get("$base.nfo") ?: ex?.nfos?.get("movie.nfo")
        } ?: return null
        return runCatching {
            val text = context.contentResolver.openInputStream(Uri.parse(uri))?.use { it.readBytes().take(256 * 1024).toByteArray().decodeToString() }
                ?: return null
            fun tag(t: String) = Regex("<$t>(.*?)</$t>", RegexOption.DOT_MATCHES_ALL).find(text)?.groupValues?.get(1)?.let(::unescape)?.trim()?.takeIf { it.isNotEmpty() }
            val genres = Regex("<genre>(.*?)</genre>").findAll(text).map { unescape(it.groupValues[1]).trim() }.filter { it.isNotEmpty() }.toList()
            Nfo(
                title = tag("title"),
                year = tag("year")?.toIntOrNull() ?: tag("premiered")?.take(4)?.toIntOrNull(),
                plot = tag("plot") ?: tag("outline"),
                genres = genres.takeIf { it.isNotEmpty() }?.joinToString("|"),
            )
        }.getOrNull()
    }

    private fun unescape(s: String) = s.replace("<![CDATA[", "").replace("]]>", "")
        .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'")

    /** Aplica lo deducido a la fila, respetando las correcciones manuales. */
    private fun applyParse(f: FileEntity, p: ParseResult): FileEntity {
        val kind = when (p.kind) {
            ParsedKind.MOVIE -> FileKind.MOVIE
            ParsedKind.EPISODE -> FileKind.EPISODE
            ParsedKind.IGNORED -> FileKind.IGNORED
            ParsedKind.UNKNOWN -> FileKind.UNKNOWN
        }
        val status = when {
            f.manualKind != null -> FileStatus.IDENTIFIED
            kind == FileKind.IGNORED -> FileStatus.IGNORED
            kind == FileKind.UNKNOWN -> FileStatus.UNIDENTIFIED
            p.title == null -> FileStatus.UNIDENTIFIED
            p.confidence >= CONFIDENCE_THRESHOLD -> FileStatus.IDENTIFIED
            else -> FileStatus.DOUBTFUL
        }
        return f.copy(
            kind = kind, status = status, confidence = p.confidence, reason = p.reason,
            guessTitle = p.title, guessYear = p.year, guessSeason = p.season, guessEpisode = p.episode,
            guessEpisodeEnd = p.episodeEnd, guessEpisodeTitle = p.episodeTitle,
            altSeason = p.altSeason, altEpisode = p.altEpisode, compactToken = p.compactToken,
            compactNumber = p.compactNumber, yearHint = p.yearHint, rawEpisode = p.rawEpisode,
        )
    }

    /** Varias versiones del mismo episodio o película: se queda la preferida o la de más calidad. */
    private suspend fun markDuplicates(folderId: Long) {
        val all = db.files().inFolder(folderId)
        val candidates = all.filter { it.status == FileStatus.IDENTIFIED || it.status == FileStatus.DUPLICATE }
        val groups = candidates.groupBy { f ->
            when (effectiveKind(f)) {
                FileKind.EPISODE -> "E|" + NameParser.key(effectiveTitle(f) ?: "") + "|" + effectiveSeason(f) + "|" + effectiveEpisode(f)
                FileKind.MOVIE -> "M|" + NameParser.key(effectiveTitle(f) ?: "") + "|" + (effectiveYear(f) ?: "")
                else -> "X|" + f.id
            }
        }
        val updates = ArrayList<FileEntity>()
        for ((_, g) in groups) {
            if (g.size == 1) {
                val f = g[0]
                if (f.status == FileStatus.DUPLICATE) updates += f.copy(status = FileStatus.IDENTIFIED, reason = null)
                continue
            }
            val best = g.maxWith(compareBy<FileEntity>({ it.preferred }, { it.height }, { it.size }))
            for (f in g) {
                val st = if (f.id == best.id) FileStatus.IDENTIFIED else FileStatus.DUPLICATE
                val reason = if (st == FileStatus.DUPLICATE) "Duplicado de otra versión" else null
                if (f.status != st) updates += f.copy(status = st, reason = reason)
            }
        }
        if (updates.isNotEmpty()) db.files().updateAll(updates)
    }

    // ------------------------------------------------------------------ catálogo

    /** Reconstruye películas, series y episodios a partir de los archivos identificados. */
    suspend fun rebuildLibrary() = withContext(Dispatchers.IO) {
        val settings = prefs.settings.value
        val folders = db.folders().allNow().associateBy { it.id }
        val files = folders.keys.flatMap { db.files().inFolder(it) }
            .filter { it.status == FileStatus.IDENTIFIED && !it.hidden }

        val movies = files.filter { effectiveKind(it) == FileKind.MOVIE }.map { f ->
            val title = f.manualTitle ?: f.nfoTitle ?: f.guessTitle ?: NameParser.baseName(f.name)
            MovieEntity(
                id = f.id, title = title, titleKey = NameParser.key(title),
                year = f.manualYear ?: f.nfoYear ?: f.guessYear, plot = f.nfoPlot, genres = f.nfoGenres,
                posterUri = f.posterUri, fanartUri = f.fanartUri, addedAt = f.addedAt,
                folderId = f.folderId, parentDocId = f.parentDocId,
            )
        }

        val episodeFiles = files.filter { effectiveKind(it) == FileKind.EPISODE && effectiveSeason(it) != null && effectiveEpisode(it) != null }
        val byShow = episodeFiles.groupBy { NameParser.key(effectiveTitle(it) ?: "") }.filterKeys { it.isNotEmpty() }

        db.withTransaction {
            val oldMovies = db.library().allMovies().map { it.id }.toSet()
            val newMovieIds = movies.map { it.id }.toSet()
            db.library().deleteMovies((oldMovies - newMovieIds).toList())
            db.library().upsertMovies(movies)

            val episodes = ArrayList<EpisodeEntity>()
            for ((key, eps) in byShow) {
                val first = eps.first()
                val title = eps.firstNotNullOfOrNull { it.manualTitle } ?: eps.firstNotNullOfOrNull { it.nfoTitle }
                    ?: mostCommon(eps.mapNotNull { it.guessTitle }) ?: key
                val years = eps.mapNotNull { it.nfoYear ?: it.guessYear }
                val existing = db.library().showByKey(key)
                val show = ShowEntity(
                    id = existing?.id ?: 0, title = title, titleKey = key,
                    yearStart = years.minOrNull() ?: existing?.yearStart, yearEnd = years.maxOrNull() ?: existing?.yearEnd,
                    plot = eps.firstNotNullOfOrNull { it.nfoPlot },
                    genres = eps.firstNotNullOfOrNull { it.nfoGenres },
                    posterUri = eps.firstNotNullOfOrNull { it.posterUri },
                    fanartUri = eps.firstNotNullOfOrNull { it.fanartUri },
                    addedAt = existing?.addedAt ?: (eps.minOfOrNull { it.addedAt } ?: first.addedAt),
                )
                val showId = if (existing == null) db.library().insertShow(show) else {
                    db.library().updateShow(show); existing.id
                }
                // Serie numerada de corrido que has mandado repartir en temporadas (Ajustes o su aviso).
                val ranges = Absolute.ranges(Absolute.decodeCounts(db.meta().get("tv:$key")?.seasonCounts))
                val auto = eps.filter { it.manualKind == null }
                val renumber = settings.absoluteFor(key) == true && ranges.isNotEmpty() &&
                    Absolute.looksAbsolute(auto.groupBy({ effectiveSeason(it)!! }, { effectiveEpisode(it)!! }), ranges)
                for (f in eps) {
                    val season = effectiveSeason(f)!!
                    val number = effectiveEpisode(f)!!
                    // Lo corregido a mano se queda donde lo dejaste.
                    val at = if (renumber && f.manualKind == null) Absolute.map(number, ranges) else null
                    episodes += EpisodeEntity(
                        id = f.id, showId = showId, season = at?.first ?: season, number = at?.second ?: number,
                        numberEnd = if (f.manualEpisode != null || at != null) null else f.guessEpisodeEnd,
                        title = f.guessEpisodeTitle, addedAt = f.addedAt,
                    )
                }
            }
            val oldEps = db.library().allEpisodes().map { it.id }.toSet()
            db.library().deleteEpisodes((oldEps - episodes.map { it.id }.toSet()).toList())
            db.library().upsertEpisodes(episodes)
            db.library().deleteEmptyShows()
        }
    }

    private fun mostCommon(list: List<String>): String? = list.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    // ------------------------------------------------------------------ análisis técnico

    private suspend fun probeAll() = coroutineScope {
        val pending = db.files().unprobed() + db.files().withoutThumb()
        val unique = pending.distinctBy { it.id }
        if (unique.isEmpty()) return@coroutineScope
        _state.update { it.copy(phase = ScanState.Phase.PROBING, done = 0, total = unique.size) }
        val sem = Semaphore(3)
        unique.map { f ->
            async {
                sem.withPermit {
                    ensureActive()
                    _state.update { it.copy(currentPath = f.relPath) }
                    val updated = runCatching { probe.analyze(f) }.onFailure { Log.w(TAG, "probe ${f.name}", it) }.getOrNull()
                    val latest = db.files().get(f.id)
                    if (latest != null) {
                        db.files().update(
                            (updated ?: f).let { u ->
                                latest.copy(
                                    probed = true, durationMs = u.durationMs, width = u.width, height = u.height,
                                    videoCodec = u.videoCodec, videoMime = u.videoMime, bitDepth = u.bitDepth, hdr = u.hdr,
                                    audioTracks = u.audioTracks, subtitleTracks = u.subtitleTracks, thumbPath = u.thumbPath,
                                )
                            }
                        )
                    }
                    _state.update { it.copy(done = it.done + 1) }
                }
            }
        }.awaitAll()
        // La resolución puede cambiar qué duplicado es el mejor.
        db.folders().allNow().forEach { markDuplicates(it.id) }
        rebuildLibrary()
    }

    companion object {
        private const val TAG = "Scanner"
        const val RULE_COMPACT3 = "compact3"

        fun effectiveKind(f: FileEntity): FileKind = f.manualKind ?: f.kind
        fun effectiveTitle(f: FileEntity): String? = f.manualTitle ?: f.guessTitle
        fun effectiveYear(f: FileEntity): Int? = f.manualYear ?: f.guessYear
        fun effectiveSeason(f: FileEntity): Int? = if (f.manualKind != null) f.manualSeason else f.guessSeason
        fun effectiveEpisode(f: FileEntity): Int? = if (f.manualKind != null) f.manualEpisode else f.guessEpisode
    }
}
