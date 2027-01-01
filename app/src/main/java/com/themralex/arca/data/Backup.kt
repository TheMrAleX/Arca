package com.themralex.arca.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.themralex.arca.data.db.AppDatabase
import com.themralex.arca.data.db.FileEntity
import com.themralex.arca.data.db.FileKind
import com.themralex.arca.data.db.FileStatus
import com.themralex.arca.data.db.FolderEntity
import com.themralex.arca.data.db.FolderRuleEntity
import com.themralex.arca.data.db.ProgressEntity
import com.themralex.arca.data.parse.FolderInference
import com.themralex.arca.data.parse.NameParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Copia de seguridad en un archivo JSON.
 *
 * La versión 1 solo llevaba el progreso. Esta lleva además las carpetas vigiladas, lo corregido
 * a mano en «Revisar coincidencias» y los ajustes, para que cambiar de móvil —o de app, si el
 * paquete cambia de nombre— no obligue a repetirlo todo. Una copia de la versión 1 se sigue
 * leyendo tal cual: los campos nuevos se quedan vacíos.
 *
 * El permiso de una carpeta NO cabe aquí. El sistema se lo da a una app concreta (paquete + UID)
 * y no hay forma de cederlo: `takePersistableUriPermission` solo vale para quien lo pidió. Lo que
 * se guarda es a dónde apuntaba cada carpeta; al importar, el selector del sistema se abre ya
 * dentro de ella y basta con confirmar. Ver [BackupManager.initialUriFor].
 */
@Serializable
data class Backup(
    val version: Int = VERSION,
    /** Quién escribió la copia: "Arca 0.2.0". */
    val app: String = "",
    val exportedAt: Long = 0,
    val profile: String = "",
    val folders: List<Folder> = emptyList(),
    /** Progreso. El nombre del campo viene de la versión 1; no se toca. */
    val items: List<Item> = emptyList(),
    val decisions: List<Decision> = emptyList(),
    val rules: List<Rule> = emptyList(),
    /** Series numeradas de corrido: `titleKey` → renumerar en temporadas. */
    val absoluteShows: Map<String, Boolean> = emptyMap(),
    /** Series con los spoilers puestos o quitados a mano. */
    val spoilerShows: Map<String, Boolean> = emptyMap(),
    val settings: SettingsCopy? = null,
) {
    /** Una carpeta vigilada. [treeUri] es lo que hay que volver a conceder al importar. */
    @Serializable
    data class Folder(
        val treeUri: String,
        val displayPath: String,
        val name: String,
        val kind: String,
    )

    @Serializable
    data class Item(
        val name: String,
        val size: Long,
        val relPath: String,
        val positionMs: Long,
        val durationMs: Long,
        val watched: Boolean,
        val updatedAt: Long,
        val subtitleDelayMs: Long = 0,
        /** Carpeta a la que pertenecía, por su `treeUri`. Vacío en las copias de la versión 1. */
        val folder: String = "",
    )

    /** Lo corregido a mano para un archivo: tipo, título, temporada, episodio, escondido, preferido. */
    @Serializable
    data class Decision(
        val folder: String,
        val relPath: String,
        val name: String,
        val size: Long,
        val kind: String? = null,
        val title: String? = null,
        val year: Int? = null,
        val season: Int? = null,
        val episode: Int? = null,
        val hidden: Boolean = false,
        val preferred: Boolean = false,
    )

    /** Regla aprendida de una carpeta: cómo leer un «S101», o la numeración de una subcarpeta. */
    @Serializable
    data class Rule(
        val folder: String,
        val pattern: String,
        val interpretation: String,
        /**
         * Ruta de la subcarpeta dentro de la vigilada. El patrón de una regla de subcarpeta
         * lleva dentro el id que le dio el sistema; si al reinstalar no cuadra, se vuelve a
         * encontrar por aquí.
         */
        val dirPath: String = "",
    )

    /** Los ajustes que merece la pena llevarse, incluida la clave de TMDB. */
    @Serializable
    data class SettingsCopy(
        val scanOnOpen: Boolean = true,
        val ignoreSamples: Boolean = true,
        val resume: Boolean = true,
        val resumeRewindSeconds: Int = 3,
        val autoNext: Boolean = true,
        val playerProgressBar: Boolean = true,
        val spoilerFree: Boolean = false,
        val seasonArt: Boolean = true,
        val absoluteMode: String = AbsoluteMode.ASK.name,
        val decoder: String = DecoderMode.HARDWARE.name,
        val languages: List<String> = listOf("es", "en"),
        val subtitleSize: String = SubtitleSize.M.name,
        val skipSeconds: Int = 10,
        val tmdbKey: String = "",
        val metaLang: String? = null,
    ) {
        companion object {
            fun of(s: Settings) = SettingsCopy(
                scanOnOpen = s.scanOnOpen, ignoreSamples = s.ignoreSamples, resume = s.resume,
                resumeRewindSeconds = s.resumeRewindSeconds,
                autoNext = s.autoNext, playerProgressBar = s.playerProgressBar, spoilerFree = s.spoilerFree,
                seasonArt = s.seasonArt, absoluteMode = s.absoluteMode.name, decoder = s.decoder.name,
                languages = s.languages, subtitleSize = s.subtitleSize.name, skipSeconds = s.skipSeconds,
                tmdbKey = s.tmdbKey, metaLang = s.metaLang,
            )
        }
    }

    /** Lo que lleva dentro, para enseñarlo antes de importar. */
    val summary: Summary get() = Summary(items.size, folders.size, decisions.size + absoluteShows.size, rules.size, settings != null)

    data class Summary(val progress: Int, val folders: Int, val decisions: Int, val rules: Int, val settings: Boolean) {
        val empty: Boolean get() = progress == 0 && folders == 0 && decisions == 0 && rules == 0 && !settings
    }

    companion object {
        const val VERSION = 2
    }
}

/** Qué se mete en la copia y qué se saca de ella. El progreso va siempre. */
enum class BackupPart { FOLDERS, DECISIONS, SETTINGS }

/** Lo aplicado al importar, y lo que se queda esperando a que aparezca su carpeta. */
data class BackupResult(
    val progress: Int = 0,
    val decisions: Int = 0,
    /** Carpetas de la copia que todavía no están en la app: hay que dar permiso a cada una. */
    val missingFolders: List<Backup.Folder> = emptyList(),
    val failed: Boolean = false,
)

/**
 * Lee y escribe las copias, y guarda en disco lo que no se ha podido aplicar todavía porque
 * la carpeta a la que pertenece aún no se ha explorado (o ni siquiera se ha concedido).
 */
class BackupManager(
    private val context: Context,
    private val db: AppDatabase,
    private val prefs: Prefs,
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }
    private val pendingFile: File get() = File(context.filesDir, "copia-pendiente.json")
    private val lock = Mutex()

    // ------------------------------------------------------------------ exportar

    suspend fun build(parts: Set<BackupPart>, profileId: Long, profileName: String, appLabel: String): Backup =
        withContext(Dispatchers.IO) {
            val folders = db.folders().allNow()
            val treeOf = folders.associate { it.id to it.treeUri }
            val rows = db.progress().forProfile(profileId)
            val files = db.files().getMany(rows.map { it.fileId }).associateBy { it.id }
            val items = rows.mapNotNull { p ->
                val f = files[p.fileId] ?: return@mapNotNull null
                Backup.Item(
                    f.name, f.size, f.relPath, p.positionMs, p.durationMs, p.watched, p.updatedAt,
                    p.subtitleDelayMs, treeOf[f.folderId].orEmpty(),
                )
            }
            val decisions = if (BackupPart.DECISIONS in parts) decisionsOf(folders) else emptyList()
            val rules = if (BackupPart.DECISIONS in parts) rulesOf(folders) else emptyList()
            val s = prefs.settings.value
            Backup(
                app = appLabel,
                exportedAt = System.currentTimeMillis(),
                profile = profileName,
                folders = if (BackupPart.FOLDERS in parts) {
                    folders.map { Backup.Folder(it.treeUri, it.displayPath, it.name, it.kind.name) }
                } else emptyList(),
                items = items,
                decisions = decisions,
                rules = rules,
                absoluteShows = if (BackupPart.DECISIONS in parts) s.absoluteShows else emptyMap(),
                spoilerShows = if (BackupPart.DECISIONS in parts) s.spoilerShows else emptyMap(),
                settings = if (BackupPart.SETTINGS in parts) Backup.SettingsCopy.of(s) else null,
            )
        }

    private suspend fun decisionsOf(folders: List<FolderEntity>): List<Backup.Decision> = folders.flatMap { folder ->
        db.files().inFolder(folder.id)
            .filter { it.manualKind != null || it.hidden || it.preferred }
            .map { f ->
                Backup.Decision(
                    folder = folder.treeUri, relPath = f.relPath, name = f.name, size = f.size,
                    kind = f.manualKind?.name, title = f.manualTitle, year = f.manualYear,
                    season = f.manualSeason, episode = f.manualEpisode,
                    hidden = f.hidden, preferred = f.preferred,
                )
            }
    }

    private suspend fun rulesOf(folders: List<FolderEntity>): List<Backup.Rule> = folders.flatMap { folder ->
        val rules = db.rules().forFolder(folder.id)
        if (rules.isEmpty()) return@flatMap emptyList()
        // Una regla de subcarpeta se identifica por el id que le dio el proveedor de documentos.
        // Se guarda también su ruta, que es lo único que sobrevive seguro a una reinstalación.
        val dirPaths = HashMap<String, String>()
        if (rules.any { ruleDirId(it.pattern) != null }) {
            for (f in db.files().inFolder(folder.id)) {
                dirPaths.getOrPut(f.parentDocId) { f.relPath.substringBeforeLast('/', "") }
            }
        }
        rules.map { r ->
            val docId = ruleDirId(r.pattern)
            Backup.Rule(folder.treeUri, r.pattern, r.interpretation, docId?.let { dirPaths[it] }.orEmpty())
        }
    }

    suspend fun write(target: Uri, backup: Backup): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = json.encodeToString(Backup.serializer(), backup).toByteArray()
            context.contentResolver.openOutputStream(target, "wt")?.use { it.write(bytes) } ?: return@runCatching false
            true
        }.getOrElse { Log.e(TAG, "No he podido escribir la copia", it); false }
    }

    // ------------------------------------------------------------------ importar

    suspend fun read(source: Uri): Backup? = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(source)?.use { it.readBytes().decodeToString() }
                ?: return@runCatching null
            json.decodeFromString(Backup.serializer(), text).takeIf { !it.summary.empty }
        }.getOrElse { Log.w(TAG, "Eso no parece una copia", it); null }
    }

    /**
     * Mete lo que se pueda de [backup] y aparca el resto. Lo aparcado se aplica solo en cuanto
     * se explore la carpeta que le toca, así que da igual el orden: se puede importar antes o
     * después de conceder las carpetas.
     */
    suspend fun apply(backup: Backup, parts: Set<BackupPart>, profileId: Long): BackupResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val known = db.folders().allNow()
                val byTree = known.associateBy { it.treeUri }
                val byPath = known.associateBy { it.displayPath }

                if (BackupPart.SETTINGS in parts) backup.settings?.let { prefs.restore(it) }
                if (BackupPart.DECISIONS in parts) {
                    prefs.mergeAbsoluteShows(backup.absoluteShows)
                    prefs.mergeSpoilerShows(backup.spoilerShows)
                }

                // Lo que cae en una carpeta que ya está se aplica ahora mismo; lo demás espera.
                fun here(tree: String): FolderEntity? = byTree[tree]
                    ?: backup.folders.firstOrNull { it.treeUri == tree }?.let { byPath[it.displayPath] }

                val decisions = if (BackupPart.DECISIONS in parts) backup.decisions else emptyList()
                val rules = if (BackupPart.DECISIONS in parts) backup.rules else emptyList()

                var progress = 0
                var applied = 0
                val waitingItems = ArrayList<Backup.Item>()
                val waitingDecisions = ArrayList<Backup.Decision>()
                val waitingRules = ArrayList<Backup.Rule>()

                for ((tree, group) in backup.items.groupBy { it.folder }) {
                    val folder = here(tree)
                    // Las copias de la versión 1 no dicen de qué carpeta venía cada cosa: se busca
                    // por todas, y lo que no aparezca se guarda por si la carpeta llega luego.
                    if (folder == null && tree.isNotEmpty()) { waitingItems += group; continue }
                    val files = if (folder != null) db.files().inFolder(folder.id) else allFiles()
                    for (item in group) {
                        val f = match(files, item.relPath, item.name, item.size)
                        if (f == null) { waitingItems += item; continue }
                        if (applyProgress(profileId, f.id, item)) progress++
                    }
                }

                for ((tree, group) in decisions.groupBy { it.folder }) {
                    val folder = here(tree)
                    if (folder == null) { waitingDecisions += group; continue }
                    applied += applyDecisions(folder, group, waitingDecisions)
                }

                for ((tree, group) in rules.groupBy { it.folder }) {
                    val folder = here(tree)
                    if (folder == null) { waitingRules += group; continue }
                    applyRules(folder, group)
                }

                lock.withLock { park(backup.folders, waitingItems, waitingDecisions, waitingRules) }

                val missing = if (BackupPart.FOLDERS in parts) backup.folders.filter { here(it.treeUri) == null } else emptyList()
                BackupResult(progress = progress, decisions = applied, missingFolders = missing)
            }.getOrElse { Log.e(TAG, "Fallo importando", it); BackupResult(failed = true) }
        }

    /**
     * El `content://` con el que abrir el selector de carpetas ya dentro de la carpeta guardada.
     * `OpenDocumentTree` lo pasa como `EXTRA_INITIAL_URI`; el selector del sistema lo respeta a
     * partir de Android 10. Conceder sigue siendo cosa del usuario: solo le ahorra navegar.
     */
    fun initialUriFor(folder: Backup.Folder): Uri? = runCatching {
        val tree = Uri.parse(folder.treeUri)
        android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, android.provider.DocumentsContract.getTreeDocumentId(tree))
    }.getOrNull()

    /**
     * La carpeta concedida se corresponde con [from] aunque el `treeUri` no sea idéntico (puede
     * haberse señalado desde otro sitio), así que lo aparcado se vuelve a marcar con el nuevo.
     */
    suspend fun rekey(from: Backup.Folder, tree: String) = lock.withLock {
        withContext(Dispatchers.IO) {
            val p = loadPending()
            if (from.treeUri == tree) return@withContext
            savePending(
                p.copy(
                    folders = p.folders.map { if (it.treeUri == from.treeUri) it.copy(treeUri = tree) else it },
                    items = p.items.map { if (it.folder == from.treeUri) it.copy(folder = tree) else it },
                    decisions = p.decisions.map { if (it.folder == from.treeUri) it.copy(folder = tree) else it },
                    rules = p.rules.map { if (it.folder == from.treeUri) it.copy(folder = tree) else it },
                )
            )
        }
    }

    /**
     * Se llama justo después de explorar una carpeta: le pega lo que venía de una copia y estaba
     * esperando. Devuelve true si tocó alguna regla, porque eso cambia cómo se leen los nombres
     * y obliga a volver a pasar por la carpeta.
     */
    suspend fun applyPending(folder: FolderEntity): Boolean = lock.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val p = loadPending()
                if (p.summary.empty) return@runCatching false
                // Una carpeta de la copia es esta si coincide el `treeUri` o, si se señaló desde
                // otro sitio, la ruta que se enseña ("Interno/Series").
                val trees = buildSet {
                    add(folder.treeUri)
                    p.folders.filter { it.displayPath == folder.displayPath }.forEach { add(it.treeUri) }
                }
                // Lo de la versión 1 no dice de qué carpeta viene: se prueba en todas.
                val items = p.items.filter { it.folder in trees || it.folder.isEmpty() }
                val decisions = p.decisions.filter { it.folder in trees }
                val rules = p.rules.filter { it.folder in trees }
                if (items.isEmpty() && decisions.isEmpty() && rules.isEmpty()) return@runCatching false

                val profileId = prefs.settings.value.profileId
                val files = db.files().inFolder(folder.id)
                val usedItems = HashSet<Backup.Item>()
                for (item in items) {
                    val f = match(files, item.relPath, item.name, item.size) ?: continue
                    applyProgress(profileId, f.id, item)
                    usedItems += item
                }
                val stillWaiting = ArrayList<Backup.Decision>()
                applyDecisions(folder, decisions, stillWaiting)
                val touchedRules = rules.isNotEmpty()
                if (touchedRules) applyRules(folder, rules, files)

                savePending(
                    p.copy(
                        items = p.items - usedItems,
                        decisions = p.decisions - decisions.toSet() + stillWaiting,
                        rules = p.rules - rules.toSet(),
                        folders = p.folders.filterNot { it.treeUri in trees },
                    )
                )
                touchedRules
            }.getOrElse { Log.e(TAG, "Fallo aplicando lo aparcado", it); false }
        }
    }

    /** Lo que sigue esperando a que aparezca su carpeta, para poder enseñarlo y tirarlo. */
    suspend fun pending(): Backup = lock.withLock { withContext(Dispatchers.IO) { loadPending() } }

    suspend fun clearPending() = lock.withLock {
        withContext(Dispatchers.IO) { runCatching { pendingFile.delete() }; Unit }
    }

    // ------------------------------------------------------------------ detalles

    private suspend fun allFiles(): List<FileEntity> = db.folders().allNow().flatMap { db.files().inFolder(it.id) }

    /** Misma ruta gana; si no, mismo nombre y tamaño; y en último caso, mismo nombre. */
    private fun match(files: List<FileEntity>, relPath: String, name: String, size: Long): FileEntity? =
        files.firstOrNull { it.relPath == relPath && it.size == size }
            ?: files.firstOrNull { it.relPath == relPath }
            ?: files.firstOrNull { it.name == name && it.size == size }
            ?: files.firstOrNull { it.name == name }

    /** Une lo importado con lo que ya hay: gana lo más reciente. */
    private suspend fun applyProgress(profileId: Long, fileId: Long, item: Backup.Item): Boolean {
        val old = db.progress().get(profileId, fileId)
        if (old != null && old.updatedAt >= item.updatedAt) return false
        db.progress().upsert(
            ProgressEntity(
                profileId, fileId, item.positionMs, item.durationMs, item.watched, item.updatedAt,
                item.subtitleDelayMs, old?.audioLang, old?.subtitleChoice,
            )
        )
        return true
    }

    private suspend fun applyDecisions(
        folder: FolderEntity,
        decisions: List<Backup.Decision>,
        waiting: MutableList<Backup.Decision>,
    ): Int {
        if (decisions.isEmpty()) return 0
        val files = db.files().inFolder(folder.id)
        val updates = ArrayList<FileEntity>()
        for (d in decisions) {
            val f = match(files, d.relPath, d.name, d.size)
            if (f == null) { waiting += d; continue }
            updates += f.withDecision(d)
        }
        if (updates.isNotEmpty()) db.files().updateAll(updates)
        return updates.size
    }

    private suspend fun applyRules(folder: FolderEntity, rules: List<Backup.Rule>, known: List<FileEntity>? = null) {
        if (rules.isEmpty()) return
        val byDir = (known ?: db.files().inFolder(folder.id))
            .associate { it.relPath.substringBeforeLast('/', "") to it.parentDocId }
        for (r in rules) {
            db.rules().upsert(FolderRuleEntity(folderId = folder.id, pattern = remap(r, byDir), interpretation = r.interpretation))
        }
    }

    /**
     * El id que el sistema da a una subcarpeta suele ser el mismo («primary:Series/Puerto Norte»),
     * pero no está garantizado. Si la copia trae la ruta y esa ruta está explorada, manda la ruta.
     */
    private fun remap(r: Backup.Rule, byDir: Map<String, String>): String {
        val old = ruleDirId(r.pattern)
        if (old == null || r.dirPath.isEmpty()) return r.pattern
        val docId = byDir[r.dirPath] ?: return r.pattern
        val group = FolderInference.parsePattern(r.pattern)?.second
        return if (group != null) FolderInference.rulePattern(docId, group) else NameParser.DirRule.PREFIX + docId
    }

    /** Subcarpeta a la que apunta una regla, si apunta a una. */
    private fun ruleDirId(pattern: String): String? = FolderInference.parsePattern(pattern)?.first
        ?: pattern.removePrefix(NameParser.DirRule.PREFIX).takeIf { it != pattern }

    private fun FileEntity.withDecision(d: Backup.Decision): FileEntity {
        val kind = d.kind?.let { runCatching { FileKind.valueOf(it) }.getOrNull() }
        return copy(
            manualKind = kind, manualTitle = d.title, manualYear = d.year,
            manualSeason = d.season, manualEpisode = d.episode,
            hidden = d.hidden, preferred = d.preferred,
            status = if (kind != null) FileStatus.IDENTIFIED else status,
            reason = if (kind != null) null else reason,
        )
    }

    private fun loadPending(): Backup = runCatching {
        if (!pendingFile.exists()) return Backup()
        json.decodeFromString(Backup.serializer(), pendingFile.readText())
    }.getOrElse { Log.w(TAG, "Lo aparcado no se puede leer; se tira", it); Backup() }

    private fun savePending(b: Backup) {
        runCatching {
            if (b.items.isEmpty() && b.decisions.isEmpty() && b.rules.isEmpty()) pendingFile.delete()
            else pendingFile.writeText(json.encodeToString(Backup.serializer(), b))
        }.onFailure { Log.e(TAG, "No he podido guardar lo aparcado", it) }
    }

    private fun park(
        folders: List<Backup.Folder>,
        items: List<Backup.Item>,
        decisions: List<Backup.Decision>,
        rules: List<Backup.Rule>,
    ) {
        if (items.isEmpty() && decisions.isEmpty() && rules.isEmpty()) return
        val old = loadPending()
        savePending(
            Backup(
                app = old.app,
                exportedAt = System.currentTimeMillis(),
                folders = (old.folders + folders).distinctBy { it.treeUri },
                items = (old.items + items).distinct(),
                decisions = (old.decisions + decisions).distinct(),
                rules = (old.rules + rules).distinctBy { it.folder to it.pattern },
            )
        )
    }

    private companion object {
        const val TAG = "Backup"
    }
}
