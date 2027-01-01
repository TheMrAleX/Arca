package com.themralex.arca.data.meta

import android.content.Context
import android.util.Log
import com.themralex.arca.data.Prefs
import com.themralex.arca.data.db.AppDatabase
import com.themralex.arca.data.db.MetaEntity
import com.themralex.arca.data.model.Movie
import com.themralex.arca.data.model.Show
import com.themralex.arca.data.parse.NameParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.io.File
import kotlin.math.abs

/** Estado de una descarga, por ficha ("tv:…" o "movie:…"). */
data class MetaProgress(
    val running: Boolean = false,
    val text: String = "",
    val fraction: Float = 0f,
    val error: String? = null,
    val done: Boolean = false,
    /** Varias fichas posibles: que elija el usuario. */
    val candidates: List<SearchHit>? = null,
    /** La serie va numerada de corrido y hay que preguntar cómo tratarla. */
    val absolute: AbsolutePrompt? = null,
)

/**
 * Tus archivos van 1 … 138 y TMDB reparte la serie en temporadas. Todo lo que hace falta para
 * preguntarlo y, con la respuesta, seguir la descarga sin volver a buscar la ficha.
 */
data class AbsolutePrompt(
    val titleKey: String,
    val title: String,
    val tmdbId: Long,
    val lang: String,
    /** Lo que dice TMDB. */
    val seasons: Int,
    val total: Int,
    /** Lo que tienes tú. */
    val yours: Int,
    val firstNumber: Int,
    val lastNumber: Int,
    /** Un ejemplo con tus números: "el 100 es la T4 · E19". */
    val example: String?,
)

/**
 * Descarga de metadatos bajo demanda: textos en el idioma elegido y las imágenes que hacen
 * falta (carátula vertical, fondo horizontal y un fotograma por cada episodio que TIENES,
 * no de toda la serie). Todo queda en disco y funciona después sin conexión.
 */
class MetaDownloader(
    context: Context,
    private val db: AppDatabase,
    private val prefs: Prefs,
    private val scope: CoroutineScope,
    /** Para rehacer el catálogo cuando una serie pasa a repartirse en temporadas. */
    private val rebuildLibrary: suspend () -> Unit = {},
) {
    private val dir = File(context.filesDir, "meta").apply { mkdirs() }
    private val episodeSources = EpisodeSources()
    private val _state = MutableStateFlow<Map<String, MetaProgress>>(emptyMap())
    val state: StateFlow<Map<String, MetaProgress>> = _state
    private val jobs = HashMap<String, Job>()

    private fun set(key: String, p: MetaProgress?) = _state.update { if (p == null) it - key else it + (key to p) }

    fun dismiss(key: String) = set(key, null)

    private fun api(): Tmdb {
        val k = prefs.settings.value.tmdbEffectiveKey
        if (k.isBlank()) throw TmdbException("Falta la clave de TMDB.")
        return Tmdb(k)
    }

    fun cacheSize(): Long = dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }

    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        db.meta().deleteAll()
        dir.listFiles()?.forEach { it.deleteRecursively() }
    }

    // ------------------------------------------------------------------ elegir ficha

    /**
     * Las fichas que encajan con el nombre: iguales, o que lo contienen
     * ("La leyenda de Aang" → "Avatar: La leyenda de Aang"), filtradas por año si se sabe.
     */
    private fun pool(hits: List<SearchHit>, title: String, year: Int?): List<SearchHit> {
        val k = NameParser.key(title)
        fun same(h: SearchHit) = NameParser.key(h.title) == k || NameParser.key(h.original ?: "") == k
        fun contains(h: SearchHit): Boolean {
            if (k.length < 4) return false
            val a = NameParser.key(h.title)
            val b = NameParser.key(h.original ?: "")
            return a.contains(k) || k.contains(a) || (b.isNotEmpty() && (b.contains(k) || k.contains(b)))
        }
        var p = hits.filter { same(it) }.ifEmpty { hits.filter { contains(it) } }
        if (year != null) {
            val byYear = p.filter { it.year != null && abs(it.year - year) <= 1 }
            if (byYear.isNotEmpty()) p = byYear
        }
        return p
    }

    /**
     * Cuánto se parece una ficha de TMDB a lo que tienes: cada temporada tuya que existe y
     * llega a tu último episodio suma; la que no existe resta. Separa Avatar (2005, 3
     * temporadas de 20) de su remake (2024, 1 temporada de 8).
     */
    private fun structureScore(d: JsonObject, show: Show): Int {
        val seasons = d.arr("seasons").map { it.jsonObject }.associate { (it.int("season_number") ?: -1) to (it.int("episode_count") ?: 0) }
        return show.episodes.groupBy { it.season }.entries.sumOf { (s, eps) ->
            val count = seasons[s]
            val maxEp = eps.maxOf { it.number }
            when {
                count == null -> -3
                count >= maxEp -> 2
                else -> -1
            }.toInt()
        }
    }

    /** La ficha buena sin preguntar, o null si hay dudas de verdad (entonces se enseña la lista). */
    private fun chooseShow(api: Tmdb, hits: List<SearchHit>, title: String, year: Int?, show: Show, lang: String): Long? {
        if (hits.isEmpty()) return null
        val p = pool(hits, title, year)
        if (p.isEmpty()) return if (hits.size == 1) hits[0].id else null
        if (p.size == 1) return p[0].id
        val scored = p.take(4).map { h -> h to structureScore(api.tv(h.id, lang), show) }.sortedByDescending { it.second }
        return scored[0].takeIf { it.second > scored[1].second }?.first?.id
    }

    private fun chooseMovie(hits: List<SearchHit>, title: String, year: Int?): Long? {
        if (hits.isEmpty()) return null
        val p = pool(hits, title, year)
        return when {
            p.size == 1 -> p[0].id
            p.isEmpty() && hits.size == 1 -> hits[0].id
            else -> null
        }
    }

    /** Si la ficha cambia (se eligió otra), fuera las imágenes de la anterior. */
    private suspend fun dropOldImages(key: String, prefix: String, newId: Long) {
        val old = db.meta().get(key)?.tmdbId ?: return
        if (old != newId) dir.listFiles()?.filter { it.name.startsWith("$prefix${old}_") }?.forEach { it.delete() }
    }

    // ------------------------------------------------------------------ series

    fun downloadShow(show: Show, lang: String, tmdbId: Long? = null, query: String? = null) {
        val key = show.metaKey
        if (jobs[key]?.isActive == true) return
        jobs[key] = scope.launch(Dispatchers.IO) {
            try {
                runShow(show, lang, tmdbId, query)
            } catch (e: TmdbException) {
                set(key, MetaProgress(error = e.userMessage))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Metadatos de ${show.title}", e)
                set(key, MetaProgress(error = "No he podido descargar los metadatos (${e.javaClass.simpleName})."))
            }
        }
    }

    private suspend fun runShow(show: Show, lang: String, forcedId: Long?, query: String?) {
        val key = show.metaKey
        val (q, qYear) = splitYear(query ?: show.fileTitle.ifBlank { show.title })
        val year = qYear ?: show.fileYear
        set(key, MetaProgress(running = true, text = "Buscando «$q» en TMDB…"))
        val api = api()
        val id = forcedId ?: run {
            var hits = api.searchTv(q, year, lang)
            if (hits.isEmpty() && year != null) hits = api.searchTv(q, null, lang)
            val chosen = chooseShow(api, hits, q, year, show, lang)
            if (chosen == null) {
                set(key, if (hits.isEmpty()) MetaProgress(error = "No encuentro «$q» en TMDB.", candidates = emptyList())
                else MetaProgress(candidates = hits.take(8)))
                return
            }
            chosen
        }
        // Lo elegido a mano se conserva mientras sea la misma ficha de TMDB.
        val kept = db.meta().get(key)?.takeIf { it.tmdbId == id }
        dropOldImages(key, "tv", id)
        set(key, MetaProgress(running = true, text = "Descargando la ficha…", fraction = 0.05f))
        val d = api.tv(id, lang)
        val en = if (lang != EN && (d.str("overview") == null)) runCatching { api.tv(id, EN) }.getOrNull() else null

        // ¿Numeración corrida? Tus 1 … 138 contra el reparto en temporadas de TMDB.
        val counts = d.arr("seasons").map { it.jsonObject }.mapNotNull { sj ->
            val n = sj.int("season_number") ?: return@mapNotNull null
            val c = sj.int("episode_count") ?: return@mapNotNull null
            n to c
        }
        val ranges = Absolute.ranges(counts)
        val have = show.episodes.groupBy({ it.season }, { it.number })
        val absolute = Absolute.looksAbsolute(have, ranges)
        val choice = if (absolute) prefs.settings.value.absoluteFor(show.titleKey) else null
        if (absolute && choice == null) {
            set(key, absolutePrompt(show, d.str("name") ?: show.title, id, lang, ranges))
            return
        }

        // Caso inverso: tus archivos ya están bien repartidos, pero TMDB publica una sola
        // temporada (muy habitual en anime). Solo se cambia de fuente si cubre claramente
        // mejor la estructura local; un fallo de la alternativa nunca rompe la descarga.
        val alternative = if (!absolute && EpisodeSources.needsAlternative(have, counts)) {
            set(key, MetaProgress(running = true, text = "Buscando otra guía de episodios…", fraction = 0.08f))
            runCatching { episodeSources.find(show, q, year, lang, counts) }
                .onFailure { Log.w(TAG, "Fuente alternativa para ${show.title}", it) }.getOrNull()
        } else null

        // Dónde está en TMDB cada episodio tuyo y con qué claves se guarda lo que traiga.
        data class Target(val season: Int, val number: Int, val keys: List<String>, val sourced: SourcedEpisode? = null)
        val targets = show.episodes.mapNotNull { e ->
            val keys = listOf(show.episodeKey(e.season, e.number))
            if (alternative != null) {
                val sourced = alternative.bySeasonNumber[e.season to e.number]
                // TMDB puede tener los 180 capítulos en T1: se conserva su fotograma haciendo
                // la traducción por posición absoluta, aunque el texto venga de otra fuente.
                val tmdb = sourced?.let { Absolute.map(it.absolute, ranges) }
                Target(tmdb?.first ?: e.season, tmdb?.second ?: e.number, keys, sourced)
            } else if (!absolute) Target(e.season, e.number, keys)
            else Absolute.map(e.number, ranges)?.let { (s, n) ->
                // Con las dos numeraciones: cambiar de modo luego no obliga a bajar nada otra vez.
                Target(s, n, listOf(show.episodeKey(e.season, e.number), show.episodeKey(s, n)).distinct())
            }
        }

        // La ficha de cada temporada trae nombre, sinopsis y fotograma de sus episodios.
        val need = targets.map { it.season }.distinct().sorted()
        val seasons = HashMap<Int, JsonObject>()
        val seasonsEn = HashMap<Int, JsonObject>()
        val seasonArt = HashMap<Int, String>()
        for ((i, s) in need.withIndex()) {
            set(key, MetaProgress(running = true, text = "Leyendo la temporada $s…", fraction = 0.05f + 0.15f * i / need.size))
            val sj = api.season(id, s, lang) ?: continue
            seasons[s] = sj
            sj.str("poster_path")?.let { seasonArt[s] = it }
            val needsEn = lang != EN && sj.arr("episodes").map { it.jsonObject }.any { isGeneric(it.str("name")) || it.str("overview") == null }
            if (needsEn) api.season(id, s, EN)?.let { seasonsEn[s] = it }
        }

        // Imágenes: carátula, fondo y un fotograma por episodio que tengas.
        data class Img(val path: String, val size: String, val file: File)
        val imgs = ArrayList<Img>()
        val poster = d.str("poster_path")?.let { Img(it, "w500", File(dir, "tv${id}_poster.jpg")) }
        val backdrop = d.str("backdrop_path")?.let { Img(it, "w1280", File(dir, "tv${id}_backdrop.jpg")) }
        listOfNotNull(poster, backdrop).forEach { imgs += it }
        // Cada temporada tiene su propia carátula: la ficha la usa al cambiar de temporada.
        // A 780 px: de fondo de cabecera se estira a todo el ancho y a 500 se notaría blanda.
        val seasonImgs = seasonArt.mapValues { (s, path) -> Img(path, "w780", File(dir, "tv${id}_s${s}_poster780.jpg")) }
        seasonImgs.values.forEach { imgs += it }
        val epRows = ArrayList<MetaEntity>()
        var matched = 0
        for (t in targets) {
            val list = seasons[t.season]?.arr("episodes")?.map { it.jsonObject }.orEmpty()
            val listEn = seasonsEn[t.season]?.arr("episodes")?.map { it.jsonObject }.orEmpty()
            val j = list.firstOrNull { it.int("episode_number") == t.number }
            val je = listEn.firstOrNull { it.int("episode_number") == t.number }
            if (j == null && t.sourced == null) continue
            val still = j?.str("still_path")?.let { Img(it, "w500", File(dir, "tv${id}_s${t.season}e${t.number}.jpg")) }
            still?.let { imgs += it }
            val name = t.sourced?.title?.takeIf { !isGeneric(it) }
                ?: j?.str("name")?.takeIf { !isGeneric(it) }
                ?: je?.str("name")?.takeIf { !isGeneric(it) }
                ?: j?.str("name")
            matched++
            for (k in t.keys) epRows += MetaEntity(
                key = k, tmdbId = j?.long("id"), lang = lang,
                title = name, overview = t.sourced?.overview ?: j?.str("overview") ?: je?.str("overview"),
                stillPath = still?.file?.absolutePath,
                year = (t.sourced?.airDate ?: j?.str("air_date")).year(),
                runtimeMin = t.sourced?.runtimeMin ?: j?.int("runtime"),
            )
        }
        var done = 0
        val ok = HashSet<File>()
        for (img in imgs) {
            set(key, MetaProgress(running = true, text = "Descargando imágenes… ${done + 1} de ${imgs.size}", fraction = 0.2f + 0.8f * done / imgs.size.coerceAtLeast(1)))
            if (img.file.exists() && img.file.length() > 0 || api.download(img.path, img.size, img.file)) ok += img.file
            done++
        }
        fun okPath(i: Img?) = i?.file?.takeIf { it in ok }?.absolutePath
        val genres = d.arr("genres").mapNotNull { it.jsonObject.str("name") }.joinToString("|").ifEmpty { null }
        val tvRow = MetaEntity(
            key = key, tmdbId = id, lang = lang,
            title = d.str("name"), overview = d.str("overview") ?: en?.str("overview"),
            posterPath = okPath(poster), backdropPath = okPath(backdrop), genres = genres,
            year = d.str("first_air_date").year(),
            yearEnd = d.str("last_air_date").year()?.takeIf { d.str("status") in setOf("Ended", "Canceled") },
            seasonCounts = Absolute.encodeCounts(counts).ifBlank { null },
            episodeSource = alternative?.label,
            episodeSourceUrl = alternative?.textUrl,
            episodeStructureUrl = alternative?.structureUrl,
            posterPick = kept?.posterPick, backdropPick = kept?.backdropPick,
        )
        val seasonRows = seasonImgs.mapNotNull { (s, img) ->
            okPath(img)?.let { MetaEntity(key = show.seasonKey(s), tmdbId = id, lang = lang, posterPath = it) }
        }
        db.meta().upsertAll(
            listOf(tvRow) + epRows.map { r -> r.copy(stillPath = r.stillPath?.takeIf { p -> ok.any { it.absolutePath == p } }) } + seasonRows,
        )
        // Si va a repartirse en temporadas, el catálogo hay que rehacerlo con la nueva numeración.
        if (choice == true) rebuildLibrary()
        val missing = show.episodes.size - matched
        val source = alternative?.let { " Episodios: ${it.label}." }.orEmpty()
        set(key, MetaProgress(done = true, text = if (missing > 0) "Listo.$source $missing episodios siguen sin datos." else "Listo.$source"))
    }

    // ------------------------------------------------------------------ arte alternativo

    /** Las carátulas y fondos que TMDB tiene para esta ficha, para elegir otro a mano. */
    suspend fun artOptions(tmdbId: Long, isTv: Boolean, lang: String): Pair<List<ArtOption>, List<ArtOption>> =
        withContext(Dispatchers.IO) { api().images(tmdbId, isTv, lang) }

    /**
     * Baja las miniaturas de una tanda de imágenes y devuelve cada una con su archivo. Se hace
     * a mano porque en esta app las imágenes se pintan desde disco, nunca desde la red.
     */
    suspend fun artThumbs(options: List<ArtOption>, backdrop: Boolean): List<ArtOption> = withContext(Dispatchers.IO) {
        val api = api()
        val size = if (backdrop) "w300" else "w185"
        val thumbs = File(dir, "thumbs").apply { mkdirs() }
        val sem = Semaphore(4)
        coroutineScope {
            options.map { o ->
                async {
                    sem.withPermit {
                        val f = File(thumbs, size + "_" + o.path.trim('/'))
                        o.copy(thumb = f.absolutePath.takeIf { (f.exists() && f.length() > 0) || api.download(o.path, size, f) })
                    }
                }
            }.awaitAll()
        }
    }

    /**
     * Guarda la imagen elegida y la deja mandando sobre la automática. [path] a null quita la
     * elección. El archivo lleva el nombre de TMDB, así que nunca se pisa una imagen cacheada.
     */
    suspend fun pickArt(key: String, isTv: Boolean, path: String?, backdrop: Boolean) = withContext(Dispatchers.IO) {
        val row = db.meta().get(key) ?: throw TmdbException("Baja antes los datos de esta ficha.")
        val id = row.tmdbId ?: throw TmdbException("Baja antes los datos de esta ficha.")
        val file = path?.let {
            val name = (if (isTv) "tv" else "movie") + id + "_" + (if (backdrop) "backdrop" else "poster") +
                "_" + it.trim('/').substringBeforeLast('.') + ".jpg"
            File(dir, name).takeIf { f -> (f.exists() && f.length() > 0) || api().download(it, if (backdrop) "w1280" else "w500", f) }
        }
        if (path != null && file == null) throw TmdbException("No he podido descargar esa imagen.")
        val updated = if (backdrop) row.copy(backdropPick = file?.absolutePath) else row.copy(posterPick = file?.absolutePath)
        db.meta().upsertAll(listOf(updated))
    }

    /** La ficha guardada, para saber si ya hay datos y con qué id de TMDB. */
    suspend fun row(key: String): MetaEntity? = withContext(Dispatchers.IO) { db.meta().get(key) }

    // ------------------------------------------------------------------ películas

    fun downloadMovie(movie: Movie, lang: String, tmdbId: Long? = null, query: String? = null) {
        val key = movie.metaKey
        if (jobs[key]?.isActive == true) return
        jobs[key] = scope.launch(Dispatchers.IO) {
            try {
                runMovie(movie, lang, tmdbId, query)
            } catch (e: TmdbException) {
                set(key, MetaProgress(error = e.userMessage))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Metadatos de ${movie.title}", e)
                set(key, MetaProgress(error = "No he podido descargar los metadatos (${e.javaClass.simpleName})."))
            }
        }
    }

    private suspend fun runMovie(movie: Movie, lang: String, forcedId: Long?, query: String?) {
        val key = movie.metaKey
        val (q, qYear) = splitYear(query ?: movie.fileTitle.ifBlank { movie.title })
        val year = qYear ?: movie.fileYear
        set(key, MetaProgress(running = true, text = "Buscando «$q» en TMDB…"))
        val api = api()
        val id = forcedId ?: run {
            var hits = api.searchMovie(q, year, lang)
            if (hits.isEmpty() && year != null) hits = api.searchMovie(q, null, lang)
            val chosen = chooseMovie(hits, q, year)
            if (chosen == null) {
                set(key, if (hits.isEmpty()) MetaProgress(error = "No encuentro «$q» en TMDB.", candidates = emptyList())
                else MetaProgress(candidates = hits.take(8)))
                return
            }
            chosen
        }
        val kept = db.meta().get(key)?.takeIf { it.tmdbId == id }
        dropOldImages(key, "movie", id)
        set(key, MetaProgress(running = true, text = "Descargando la ficha…", fraction = 0.2f))
        val d = api.movie(id, lang)
        val en = if (lang != EN && d.str("overview") == null) runCatching { api.movie(id, EN) }.getOrNull() else null
        val poster = d.str("poster_path")?.let { File(dir, "movie${id}_poster.jpg").takeIf { f -> f.exists() || api.download(it, "w500", f) } }
        set(key, MetaProgress(running = true, text = "Descargando imágenes…", fraction = 0.6f))
        val backdrop = d.str("backdrop_path")?.let { File(dir, "movie${id}_backdrop.jpg").takeIf { f -> f.exists() || api.download(it, "w1280", f) } }
        db.meta().upsertAll(
            listOf(
                MetaEntity(
                    key = key, tmdbId = id, lang = lang, title = d.str("title"),
                    overview = d.str("overview") ?: en?.str("overview"),
                    posterPath = poster?.absolutePath, backdropPath = backdrop?.absolutePath,
                    genres = d.arr("genres").mapNotNull { it.jsonObject.str("name") }.joinToString("|").ifEmpty { null },
                    year = d.str("release_date").year(), runtimeMin = d.int("runtime"),
                    posterPick = kept?.posterPick, backdropPick = kept?.backdropPick,
                ),
            ),
        )
        set(key, MetaProgress(done = true, text = "Listo"))
    }

    /** Lo que hace falta para preguntar cómo tratar una serie numerada de corrido. */
    private fun absolutePrompt(show: Show, title: String, id: Long, lang: String, ranges: List<SeasonRange>): MetaProgress {
        val numbers = show.episodes.map { it.number }.sorted()
        val sample = numbers[numbers.size / 2]
        val where = Absolute.map(sample, ranges)
        return MetaProgress(
            absolute = AbsolutePrompt(
                titleKey = show.titleKey, title = title, tmdbId = id, lang = lang,
                seasons = ranges.size, total = Absolute.total(ranges), yours = show.episodes.size,
                firstNumber = numbers.first(), lastNumber = numbers.last(),
                example = where?.let { (s, e) -> "el $sample es la T$s · E%02d".format(e) },
            ),
        )
    }

    /** "Episodio 5", "Episode 5": TMDB lo pone cuando no hay traducción. */
    private fun isGeneric(name: String?): Boolean =
        name == null || Regex("(?i)^(episodio|episode|capítulo|capitulo|cap\\.?)\\s*\\d+$").matches(name.trim())

    companion object {
        /** "Avatar (2005)", "Avatar 2005" → ("Avatar", 2005): el año escrito es un filtro, no parte del título. */
        fun splitYear(q: String): Pair<String, Int?> {
            val m = Regex("^(.*?)[\\s._-]*[(\\[]?((?:19|20)\\d{2})[)\\]]?\\s*$").find(q.trim())
            val title = m?.groupValues?.get(1)?.trim()
            return if (m != null && !title.isNullOrBlank()) title to m.groupValues[2].toInt() else q.trim() to null
        }

        const val ES = "es-ES"
        const val EN = "en-US"
        private const val TAG = "Meta"
    }
}
