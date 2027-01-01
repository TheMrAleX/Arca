package com.themralex.arca.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.room.withTransaction
import com.themralex.arca.data.db.AppDatabase
import com.themralex.arca.data.db.FileEntity
import com.themralex.arca.data.db.FileKind
import com.themralex.arca.data.db.FileStatus
import com.themralex.arca.data.db.FolderEntity
import com.themralex.arca.data.db.FolderRuleEntity
import com.themralex.arca.data.db.ProfileEntity
import com.themralex.arca.data.db.ProgressEntity
import com.themralex.arca.data.db.SearchHistoryEntity
import com.themralex.arca.data.model.ContinueItem
import com.themralex.arca.data.model.Episode
import com.themralex.arca.data.model.Library
import com.themralex.arca.data.model.Movie
import com.themralex.arca.data.model.Show
import com.themralex.arca.data.parse.CompactReading
import com.themralex.arca.data.parse.FolderKind
import com.themralex.arca.data.parse.FolderInference
import com.themralex.arca.data.parse.NameParser
import com.themralex.arca.data.scan.MediaProbe
import com.themralex.arca.data.scan.Saf
import com.themralex.arca.data.scan.Scanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

/** Watched al 90 % (SPEC §7). */
const val WATCHED_FRACTION = 0.90f

@OptIn(ExperimentalCoroutinesApi::class)
class Repository(
    private val context: Context,
    val db: AppDatabase,
    val prefs: Prefs,
    val scanner: Scanner,
    val probe: MediaProbe,
    val backup: BackupManager,
    private val scope: CoroutineScope,
) {
    val profileId: StateFlow<Long> = prefs.settings.map { it.profileId }.distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, 0)

    val profiles = db.profiles().all().stateIn(scope, SharingStarted.Eagerly, emptyList())

    val currentProfile: StateFlow<ProfileEntity?> = combine(profiles, profileId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }.stateIn(scope, SharingStarted.Eagerly, null)

    val folders: StateFlow<List<FolderEntity>> = db.folders().all().stateIn(scope, SharingStarted.Eagerly, emptyList())
    val folderStats = db.folders().stats().stateIn(scope, SharingStarted.Eagerly, emptyList())
    val reviewCount = db.files().reviewCount().stateIn(scope, SharingStarted.Eagerly, 0)

    val library: StateFlow<Library> = currentProfile.flatMapLatest { profile ->
        val pid = profile?.id ?: 0
        val visible = profile?.visibleFolders?.split(',')?.mapNotNull { it.toLongOrNull() }?.toSet()
        val prefsForLibrary = prefs.settings.map { it.spoiler to it.continueHidden }.distinctUntilChanged()
        combine(db.library().movies(pid), db.library().episodes(pid), db.library().shows(), db.meta().all(), prefsForLibrary) { m, e, s, meta, p ->
            val (spoilerRules, hidden) = p
            // Lo escondido de «Continuar» es de cada perfil.
            val hiddenContinue = hidden.filterKeys { it.startsWith("$pid|") }.mapKeys { it.key.removePrefix("$pid|") }
            val metaByKey = meta.associateBy { it.key }
            val movies = m.map { Movie.from(it) }.filter { visible == null || it.folderId in visible }.map { it.withMeta(metaByKey[it.metaKey]) }
            val eps = e.map { Episode.from(it) }.filter { visible == null || it.folderId in visible }.groupBy { it.showId }
            val shows = s.mapNotNull { show ->
                eps[show.id]?.let { Show.from(show, it).withMeta(metaByKey) }
                    ?.let { if (spoilerRules.on(it.titleKey)) it.hideSpoilers() else it }
            }
            Library(movies = movies, shows = shows, loaded = true, hiddenContinue = hiddenContinue)
        }
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, Library())

    suspend fun ensureProfile() {
        val all = db.profiles().allNow()
        val id = if (all.isEmpty()) db.profiles().insert(ProfileEntity(name = "Principal", color = 0xFF3A3F6BL))
        else all.firstOrNull { it.id == prefs.settings.value.profileId }?.id ?: all.first().id
        if (prefs.settings.value.profileId != id) prefs.setProfileId(id)
    }

    // ------------------------------------------------------------------ carpetas

    suspend fun addFolder(tree: Uri, kind: FolderKind): Long = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val existing = db.folders().byUri(tree.toString())
        val id = if (existing != null) {
            db.folders().update(existing.copy(kind = kind, unavailable = false)); existing.id
        } else {
            db.folders().insert(
                FolderEntity(treeUri = tree.toString(), displayPath = Saf.displayPath(tree), name = Saf.displayName(tree), kind = kind)
            )
        }
        scanner.start()
        id
    }

    suspend fun setFolderKind(id: Long, kind: FolderKind) {
        db.folders().setKind(id, kind)
        scanner.start(id)
    }

    suspend fun removeFolder(id: Long) = withContext(Dispatchers.IO) {
        val f = db.folders().get(id) ?: return@withContext
        db.withTransaction {
            db.files().deleteFolder(id)
            db.rules().deleteFolder(id)
            db.folders().delete(id)
        }
        runCatching {
            context.contentResolver.releasePersistableUriPermission(Uri.parse(f.treeUri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        scanner.rebuildLibrary()
    }

    fun folderFiles(folderId: Long): Flow<List<FileEntity>> = db.files().inFolderFlow(folderId)
    fun reviewFiles(folderId: Long?): Flow<List<FileEntity>> = db.files().review(folderId)

    // ------------------------------------------------------------------ progreso

    suspend fun progress(fileId: Long): ProgressEntity? = db.progress().get(profileId.value, fileId)

    // Leer y escribir la fila en una transacción: el progreso y la elección de pistas se guardan
    // a la vez desde el reproductor, y sin ella uno pisaba al otro con su copia vieja.

    suspend fun saveProgress(fileId: Long, positionMs: Long, durationMs: Long) = db.withTransaction {
        val pid = profileId.value
        val old = db.progress().get(pid, fileId)
        val watched = durationMs > 0 && positionMs >= durationMs * WATCHED_FRACTION
        db.progress().upsert(
            (old ?: ProgressEntity(pid, fileId, 0, durationMs, false, 0)).copy(
                positionMs = if (watched) 0 else positionMs,
                durationMs = durationMs,
                watched = watched || (old?.watched == true && positionMs < 5_000),
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    /** Pistas elegidas para el archivo; crea la fila si aún no hay progreso guardado. */
    suspend fun saveTrackChoice(fileId: Long, audioLang: String?, subtitleChoice: String?, subtitleDelayMs: Long) = db.withTransaction {
        val pid = profileId.value
        val now = System.currentTimeMillis()
        val old = db.progress().get(pid, fileId) ?: ProgressEntity(pid, fileId, 0, 0, false, now)
        db.progress().upsert(
            old.copy(audioLang = audioLang, subtitleChoice = subtitleChoice, subtitleDelayMs = subtitleDelayMs, updatedAt = now),
        )
    }

    /** La última elección de pistas guardada entre estos archivos (los demás episodios de una serie). */
    suspend fun lastTrackChoice(fileIds: Collection<Long>): ProgressEntity? {
        val ids = fileIds.toSet()
        return db.progress().forProfile(profileId.value)
            .filter { it.fileId in ids && (it.audioLang != null || it.subtitleChoice != null) }
            .maxByOrNull { it.updatedAt }
    }

    suspend fun setWatched(fileIds: List<Long>, watched: Boolean) {
        val pid = profileId.value
        val now = System.currentTimeMillis()
        val rows = fileIds.mapIndexed { i, id ->
            val old = db.progress().get(pid, id)
            (old ?: ProgressEntity(pid, id, 0, 0, false, now)).copy(
                watched = watched, positionMs = 0,
                // Conserva el orden para que «siguiente episodio» se calcule bien.
                updatedAt = now + i,
            )
        }
        db.progress().upsertAll(rows)
    }

    /**
     * Quita algo de «Continuar» sin tocar el archivo: se esconde hasta que vuelvas a darle al
     * play y, si estaba a medias, se olvida por dónde ibas. De una serie se esconde la serie
     * entera: borrar solo el episodio no sirve, porque vuelve sola con el siguiente.
     */
    suspend fun removeFromContinue(item: ContinueItem) {
        val pid = profileId.value
        if (item is ContinueItem.MovieItem || item.progress?.inProgress == true) db.progress().delete(pid, item.fileId)
        prefs.setContinueHidden("$pid|${item.continueKey}", System.currentTimeMillis())
    }

    /** Lo mismo desde la ficha de una película. */
    suspend fun removeFromContinue(fileId: Long) {
        val pid = profileId.value
        db.progress().delete(pid, fileId)
        prefs.setContinueHidden("$pid|${ContinueItem.movieKey(fileId)}", System.currentTimeMillis())
    }

    // ------------------------------------------------------------------ correcciones

    /** Acepta la conjetura del escáner tal cual. */
    suspend fun acceptGuess(ids: List<Long>) = withContext(Dispatchers.IO) {
        val files = db.files().getMany(ids)
        db.files().updateAll(files.map { f ->
            val kind = if (f.kind == FileKind.UNKNOWN) FileKind.MOVIE else f.kind
            f.copy(
                manualKind = kind, manualTitle = f.guessTitle ?: NameParser.baseName(f.name), manualYear = f.guessYear ?: f.yearHint,
                manualSeason = f.guessSeason, manualEpisode = f.guessEpisode,
                status = FileStatus.IDENTIFIED, reason = null,
            )
        })
        scanner.rebuildLibrary()
    }

    /** Archivos dudosos que el escáner leyó juntos, como hermanos de una misma carpeta. */
    data class GroupProposal(val folderId: Long, val parentDocId: String, val group: String, val files: List<FileEntity>) {
        val id: String get() = "$folderId|$parentDocId|$group"
    }

    fun groupProposals(pending: List<FileEntity>): List<GroupProposal> = pending
        .filter {
            it.status == FileStatus.DOUBTFUL && it.kind == FileKind.EPISODE && it.confidence == FolderInference.MEDIUM &&
                it.compactToken == null && it.rawEpisode != null && it.guessEpisode != null && it.guessTitle != null
        }
        .groupBy { f ->
            val root = folders.value.firstOrNull { it.id == f.folderId }?.name.orEmpty()
            val group = FolderInference.groupKey(f.name, f.relPath.split('/').dropLast(1), root).orEmpty()
            Triple(f.folderId, f.parentDocId, group)
        }
        .map { (k, files) -> GroupProposal(k.first, k.second, k.third, files.sortedWith(compareBy({ it.guessEpisode }, { it.relPath }))) }
        .sortedBy { it.id }

    /** Acepta la propuesta entera y guarda la regla para lo que llegue después. */
    suspend fun acceptGroup(p: GroupProposal, title: String, season: Int, firstEpisode: Int) = withContext(Dispatchers.IO) {
        val files = db.files().getMany(p.files.map { it.id }).filter { it.manualKind == null }
        val shift = firstEpisode - (p.files.firstOrNull()?.guessEpisode ?: return@withContext)
        db.withTransaction {
            db.files().updateAll(files.map { f ->
                f.copy(
                    manualKind = FileKind.EPISODE, manualTitle = title.trim(), manualSeason = season,
                    manualEpisode = f.guessEpisode!! + shift, manualYear = null, status = FileStatus.IDENTIFIED, reason = null,
                )
            })
            val sample = p.files.first()
            val rule = NameParser.DirRule(season, sample.rawEpisode!! - (sample.guessEpisode!! + shift), title.trim())
            db.rules().upsert(
                FolderRuleEntity(folderId = p.folderId, pattern = FolderInference.rulePattern(p.parentDocId, p.group), interpretation = rule.encode()),
            )
        }
        scanner.rebuildLibrary()
    }

    suspend fun identifyEpisode(fileId: Long, show: String, season: Int, episode: Int, applyRule: Boolean) = withContext(Dispatchers.IO) {
        val f = db.files().get(fileId) ?: return@withContext
        db.files().update(
            f.copy(
                manualKind = FileKind.EPISODE, manualTitle = show.trim(), manualSeason = season, manualEpisode = episode,
                manualYear = null, status = FileStatus.IDENTIFIED, reason = null,
            )
        )
        if (applyRule && f.compactNumber != null && f.compactNumber < 1000) {
            val n = f.compactNumber
            val reading = if (n / 100 == season && n % 100 == episode) CompactReading.SEE else CompactReading.SSE
            db.rules().upsert(FolderRuleEntity(folderId = f.folderId, pattern = Scanner.RULE_COMPACT3, interpretation = reading.name))
            scanner.start(f.folderId)
        } else {
            scanner.rebuildLibrary()
        }
    }

    suspend fun identifyMovie(fileId: Long, title: String, year: Int?) = withContext(Dispatchers.IO) {
        val f = db.files().get(fileId) ?: return@withContext
        db.files().update(
            f.copy(
                manualKind = FileKind.MOVIE, manualTitle = title.trim(), manualYear = year,
                manualSeason = null, manualEpisode = null, status = FileStatus.IDENTIFIED, reason = null,
            )
        )
        scanner.rebuildLibrary()
    }

    suspend fun hideFile(fileId: Long) = withContext(Dispatchers.IO) {
        val f = db.files().get(fileId) ?: return@withContext
        db.files().update(f.copy(hidden = true))
        scanner.rebuildLibrary()
    }

    /** Elige esta versión entre duplicados. */
    suspend fun preferVersion(fileId: Long) = withContext(Dispatchers.IO) {
        val f = db.files().get(fileId) ?: return@withContext
        fun key(x: FileEntity) = listOf(
            Scanner.effectiveKind(x), NameParser.key(Scanner.effectiveTitle(x) ?: ""),
            Scanner.effectiveSeason(x), Scanner.effectiveEpisode(x),
        )
        val siblings = db.files().inFolder(f.folderId).filter { it.preferred && it.id != f.id && key(it) == key(f) }
        db.files().updateAll(siblings.map { it.copy(preferred = false) })
        db.files().update(f.copy(preferred = true))
        scanner.start(f.folderId)
    }

    /**
     * Lo que una corrección enseña sobre el resto de su carpeta. Con una sola corrección ya se
     * puede deducir la regla (temporada fija y «número del archivo − desfase»); cada corrección
     * que coincide la refuerza y, si tus correcciones se contradicen, no se propone nada.
     */
    data class DirSuggestion(
        val folderId: Long,
        val parentDocId: String,
        val dirName: String,
        val rule: NameParser.DirRule,
        /** Archivo → episodio que le tocaría. */
        val targets: List<Pair<FileEntity, Int>>,
        /** Correcciones tuyas en esa carpeta que encajan con la regla (incluida la última). */
        val agreeing: Int,
    )

    private fun rawNumber(f: FileEntity): Int? = f.rawEpisode ?: f.guessEpisode ?: NameParser.numberHint(f.name)

    suspend fun suggestForDir(fileId: Long): DirSuggestion? = withContext(Dispatchers.IO) {
        val f = db.files().get(fileId) ?: return@withContext null
        if (f.manualKind != FileKind.EPISODE) return@withContext null
        val season = f.manualSeason ?: return@withContext null
        val episode = f.manualEpisode ?: return@withContext null
        val title = f.manualTitle ?: return@withContext null
        val raw = rawNumber(f) ?: return@withContext null
        val rule = NameParser.DirRule(season, raw - episode, title)
        val dir = db.files().inFolder(f.folderId).filter {
            it.parentDocId == f.parentDocId && !it.hidden && it.kind != FileKind.SUBTITLE && it.kind != FileKind.IGNORED
        }
        fun fits(x: FileEntity): Boolean? {
            val r = rawNumber(x) ?: return null
            return x.manualSeason == rule.season && r - (x.manualEpisode ?: return null) == rule.offset &&
                NameParser.key(x.manualTitle ?: "") == NameParser.key(title)
        }
        val corrected = dir.filter { it.manualKind == FileKind.EPISODE }
        val agree = corrected.count { fits(it) == true }
        val disagree = corrected.count { fits(it) == false }
        if (disagree > 0 && disagree >= agree) return@withContext null
        val targets = dir.filter { it.id != f.id && it.manualKind == null }.mapNotNull { x ->
            val r = rawNumber(x) ?: return@mapNotNull null
            val e = r - rule.offset
            if (e < 0) return@mapNotNull null
            val same = Scanner.effectiveKind(x) == FileKind.EPISODE && Scanner.effectiveSeason(x) == rule.season &&
                Scanner.effectiveEpisode(x) == e && NameParser.key(Scanner.effectiveTitle(x) ?: "") == NameParser.key(title)
            if (same) null else x to e
        }.sortedBy { it.second }
        if (targets.isEmpty()) return@withContext null
        val dirName = f.relPath.substringBeforeLast('/', "").substringAfterLast('/').ifEmpty {
            folders.value.firstOrNull { it.id == f.folderId }?.name ?: "esta carpeta"
        }
        DirSuggestion(f.folderId, f.parentDocId, dirName, rule, targets, agree)
    }

    /** Guarda la regla para esa subcarpeta (también para lo que llegue después) y vuelve a explorar. */
    suspend fun applyDirSuggestion(s: DirSuggestion) = withContext(Dispatchers.IO) {
        db.rules().upsert(
            FolderRuleEntity(folderId = s.folderId, pattern = NameParser.DirRule.PREFIX + s.parentDocId, interpretation = s.rule.encode()),
        )
        scanner.start(s.folderId)
    }

    /** Lista de títulos de serie conocidos, para el selector de Revisar coincidencias. */
    fun showTitles(): List<String> = library.value.shows.map { it.title }.sorted()

    /** Borra miniaturas extraídas; se regeneran en la siguiente exploración. */
    suspend fun clearThumbCache() = withContext(Dispatchers.IO) {
        probe.clearThumbs()
        db.files().clearThumbs()
        scanner.rebuildLibrary()
    }

    // ------------------------------------------------------------------ búsqueda

    val recentSearches = db.search().recent().stateIn(scope, SharingStarted.Eagerly, emptyList())
    val allVideos: StateFlow<List<FileEntity>> = db.files().videos().stateIn(scope, SharingStarted.Lazily, emptyList())

    suspend fun addSearch(q: String) {
        if (q.isNotBlank()) db.search().add(SearchHistoryEntity(q.trim(), System.currentTimeMillis()))
    }

    suspend fun clearSearches() = db.search().clear()

    // ------------------------------------------------------------------ perfiles

    suspend fun addProfile(name: String, color: Long): Long = db.profiles().insert(ProfileEntity(name = name, color = color))
    suspend fun renameProfile(p: ProfileEntity, name: String) = db.profiles().update(p.copy(name = name))
    suspend fun updateProfile(p: ProfileEntity) = db.profiles().update(p)
    suspend fun switchProfile(id: Long) = prefs.setProfileId(id)
    fun watchedCount(profileId: Long) = db.progress().watchedCount(profileId)
    fun inProgressCount(profileId: Long) = db.progress().inProgressCount(profileId)
    suspend fun deleteProfile(id: Long) {
        if (profiles.value.size <= 1) return
        db.profiles().delete(id)
        if (profileId.value == id) prefs.setProfileId(profiles.value.first { it.id != id }.id)
    }

    // ------------------------------------------------------------------ copia de seguridad

    /**
     * Escribe la copia. [parts] decide qué va además del progreso: las carpetas vigiladas, lo
     * corregido en «Revisar coincidencias» y los ajustes.
     */
    suspend fun exportBackup(target: Uri, parts: Set<BackupPart>): Backup? {
        val b = backup.build(parts, profileId.value, currentProfile.value?.name ?: "", appLabel())
        return if (backup.write(target, b)) b else null
    }

    suspend fun readBackup(source: Uri): Backup? = backup.read(source)

    suspend fun applyBackup(b: Backup, parts: Set<BackupPart>): BackupResult {
        val r = backup.apply(b, parts, profileId.value)
        if (!r.failed) scanner.rebuildLibrary()
        return r
    }

    /**
     * La carpeta que el usuario acaba de volver a conceder: se añade como cualquier otra y se
     * vuelve a marcar lo que estaba aparcado para ella, que se aplicará al acabar de explorarla.
     */
    suspend fun restoreFolder(tree: Uri, from: Backup.Folder): Long {
        val kind = runCatching { FolderKind.valueOf(from.kind) }.getOrDefault(FolderKind.AUTO)
        backup.rekey(from, tree.toString())
        return addFolder(tree, kind)
    }

    private fun appLabel(): String = "${context.getString(com.themralex.arca.R.string.app_name)} ${com.themralex.arca.BuildConfig.VERSION_NAME}"

    fun exportFileName(): String {
        val name = context.getString(com.themralex.arca.R.string.app_name).lowercase()
        val d = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date())
        return "$name-$d.json"
    }
}
