package com.themralex.arca.data.model

import com.themralex.arca.data.db.EpisodeRow
import com.themralex.arca.data.db.MetaEntity
import com.themralex.arca.data.db.MovieRow
import com.themralex.arca.data.db.ShowEntity
import com.themralex.arca.data.parse.Languages
import com.themralex.arca.data.parse.NameParser
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Pista de audio o subtítulo tal como la ve el extractor. */
@Serializable
data class TrackInfo(
    val lang: String? = null,
    val codec: String? = null,
    val channels: Int = 0,
    val forced: Boolean = false,
    val label: String? = null,
    val external: Boolean = false,
) {
    /** "ES 5.1", "EN 2.0". */
    val shortAudio: String
        get() = buildString {
            append(Languages.short(lang))
            channelsLabel?.let { append(' '); append(it) }
        }

    val channelsLabel: String?
        get() = when (channels) {
            0 -> null
            1 -> "1.0"
            2 -> "2.0"
            6 -> "5.1"
            8 -> "7.1"
            else -> "$channels ch"
        }
}

object Tracks {
    private val json = Json { ignoreUnknownKeys = true }
    fun encode(list: List<TrackInfo>): String = json.encodeToString(list)
    fun decode(s: String?): List<TrackInfo> =
        if (s.isNullOrBlank()) emptyList() else runCatching { json.decodeFromString<List<TrackInfo>>(s) }.getOrDefault(emptyList())
}

data class Progress(
    val positionMs: Long,
    val durationMs: Long,
    val watched: Boolean,
    val updatedAt: Long,
) {
    val fraction: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val remainingMs: Long get() = (durationMs - positionMs).coerceAtLeast(0)
    val inProgress: Boolean get() = !watched && positionMs > 5_000
}

private fun progressOf(pos: Long?, dur: Long?, watched: Boolean?, at: Long?, fileDur: Long): Progress? =
    if (at == null) null else Progress(pos ?: 0, (dur ?: 0).takeIf { it > 0 } ?: fileDur, watched == true, at)

fun qualityLabel(width: Int, height: Int): String? = when {
    width >= 3200 || height >= 2000 -> "4K"
    width >= 1800 || height >= 1000 -> "1080p"
    width >= 1200 || height >= 700 -> "720p"
    width > 0 -> "SD"
    else -> null
}

data class Movie(
    val id: Long,
    val title: String,
    val year: Int?,
    val plot: String?,
    val genres: List<String>,
    val posterUri: String?,
    val fanartUri: String?,
    val thumbPath: String?,
    val addedAt: Long,
    val folderId: Long,
    val parentDocId: String,
    val fileName: String,
    val relPath: String,
    val size: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val hdr: String?,
    val videoCodec: String?,
    val audio: List<TrackInfo>,
    val subs: List<TrackInfo>,
    val progress: Progress?,
    /** Clave estable de sus metadatos descargados: "movie:<título>|<año>". */
    val metaKey: String = "",
    /** Título y año según tus archivos (para buscar en TMDB sin arrastrar lo ya descargado). */
    val fileTitle: String = "",
    val fileYear: Int? = null,
    /** Idioma de los metadatos de TMDB si ya se descargaron. */
    val metaLang: String? = null,
) {
    val quality: String? get() = qualityLabel(width, height)
    val is4k: Boolean get() = quality == "4K"
    /** Imagen principal: carátula si la hay, si no el fotograma. */
    val art: String? get() = posterUri ?: thumbPath
    val backdrop: String? get() = fanartUri ?: posterUri ?: thumbPath
    val lastPlayed: Long get() = progress?.updatedAt ?: 0
    val effectiveDurationMs: Long get() = durationMs.takeIf { it > 0 } ?: progress?.durationMs ?: 0

    companion object {
        fun from(r: MovieRow) = Movie(
            id = r.id, title = r.title, year = r.year, plot = r.plot,
            genres = r.genres?.split('|')?.filter { it.isNotBlank() } ?: emptyList(),
            posterUri = r.posterUri, fanartUri = r.fanartUri, thumbPath = r.thumbPath, addedAt = r.addedAt,
            folderId = r.folderId, parentDocId = r.parentDocId, fileName = r.fileName, relPath = r.relPath,
            size = r.size, durationMs = r.durationMs, width = r.width, height = r.height, hdr = r.hdr,
            videoCodec = r.videoCodec, audio = Tracks.decode(r.audioTracks), subs = Tracks.decode(r.subtitleTracks),
            progress = progressOf(r.posMs, r.progDurMs, r.watched, r.lastPlayed, r.durationMs),
            metaKey = "movie:" + NameParser.key(r.title) + "|" + (r.year ?: ""),
            fileTitle = r.title, fileYear = r.year,
        )
    }

    /** Lo descargado de TMDB: textos en el idioma elegido; las imágenes locales (poster.jpg) mandan. */
    fun withMeta(m: MetaEntity?): Movie = if (m == null) this else copy(
        title = m.title ?: title,
        plot = m.overview ?: plot,
        genres = m.genres?.split('|')?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() } ?: genres,
        // Lo que hayas elegido a mano manda; si no, tu archivo; si no, lo de TMDB.
        posterUri = m.posterPick ?: posterUri ?: m.posterPath,
        fanartUri = m.backdropPick ?: fanartUri ?: m.backdropPath,
        year = year ?: m.year,
        metaLang = m.lang,
    )
}

data class Episode(
    val id: Long,
    val showId: Long,
    val season: Int,
    val number: Int,
    val numberEnd: Int?,
    val title: String?,
    val addedAt: Long,
    val folderId: Long,
    val thumbPath: String?,
    val fileName: String,
    val size: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val hdr: String?,
    val videoCodec: String?,
    val audio: List<TrackInfo>,
    val subs: List<TrackInfo>,
    val progress: Progress?,
    /** Sinopsis del episodio (TMDB). */
    val overview: String? = null,
    /** «Sin spoilers» y aún sin empezar: foto, título y sinopsis no se enseñan. */
    val hidden: Boolean = false,
) {
    val quality: String? get() = qualityLabel(width, height)
    val lastPlayed: Long get() = progress?.updatedAt ?: 0
    val watched: Boolean get() = progress?.watched == true
    val effectiveDurationMs: Long get() = durationMs.takeIf { it > 0 } ?: progress?.durationMs ?: 0

    /** "E04", "E01-E02". */
    val code: String get() = "E%02d".format(number) + (numberEnd?.let { "-E%02d".format(it) } ?: "")
    /** "T2 · E04". */
    val seasonCode: String get() = "T$season · $code"
    val displayTitle: String get() = title?.takeIf { !hidden } ?: "Episodio $number"
    /** Fotograma del episodio, salvo que esté oculto para no destripar la trama. */
    val image: String? get() = thumbPath?.takeIf { !hidden }
    /** Sinopsis, salvo que esté oculta para no destripar la trama. */
    val plot: String? get() = overview?.takeIf { !hidden }

    /** El mismo episodio con lo oculto a la vista: al reproducirlo ya no hay nada que destripar. */
    fun reveal(): Episode = if (hidden) copy(hidden = false) else this

    companion object {
        fun from(r: EpisodeRow) = Episode(
            id = r.id, showId = r.showId, season = r.season, number = r.number, numberEnd = r.numberEnd,
            title = r.title, addedAt = r.addedAt, folderId = r.folderId, thumbPath = r.thumbPath,
            fileName = r.fileName, size = r.size, durationMs = r.durationMs, width = r.width, height = r.height,
            hdr = r.hdr, videoCodec = r.videoCodec, audio = Tracks.decode(r.audioTracks),
            subs = Tracks.decode(r.subtitleTracks),
            progress = progressOf(r.posMs, r.progDurMs, r.watched, r.lastPlayed, r.durationMs),
        )
    }
}

data class Show(
    val id: Long,
    val title: String,
    val yearStart: Int?,
    val yearEnd: Int?,
    val plot: String?,
    val genres: List<String>,
    val posterUri: String?,
    val fanartUri: String?,
    val addedAt: Long,
    /** Ordenados por temporada y número. */
    val episodes: List<Episode>,
    val titleKey: String = "",
    /** Idioma de los metadatos de TMDB si ya se descargaron. */
    val metaLang: String? = null,
    /** Título y año según tus archivos (para buscar en TMDB sin arrastrar lo ya descargado). */
    val fileTitle: String = "",
    val fileYear: Int? = null,
    /** Carátula propia de cada temporada, si se descargó. */
    val seasonPosters: Map<Int, String> = emptyMap(),
    /** Crédito y enlaces de las fuentes alternativas de episodios, cuando se usaron. */
    val episodeSource: String? = null,
    val episodeSourceUrl: String? = null,
    val episodeStructureUrl: String? = null,
) {
    val metaKey: String get() = "tv:$titleKey"
    fun episodeKey(season: Int, number: Int) = "ep:$titleKey|$season|$number"
    fun seasonKey(season: Int) = "season:$titleKey|$season"

    val seasons: List<Int> get() = episodes.map { it.season }.distinct().sorted()
    val watchedCount: Int get() = episodes.count { it.watched }
    val lastPlayed: Long get() = episodes.maxOfOrNull { it.lastPlayed } ?: 0
    val remainingMs: Long
        get() = episodes.filter { !it.watched }.sumOf { e -> e.progress?.takeIf { it.inProgress }?.remainingMs ?: e.effectiveDurationMs }
    val art: String? get() = posterUri ?: episodes.firstNotNullOfOrNull { it.image }
    val backdrop: String? get() = fanartUri ?: posterUri ?: nextUp?.image ?: art
    val yearsLabel: String?
        get() = when {
            yearStart == null -> null
            yearEnd == null || yearEnd == yearStart -> "$yearStart"
            else -> "$yearStart–$yearEnd"
        }
    val newestAdded: Long get() = episodes.maxOfOrNull { it.addedAt } ?: addedAt

    /**
     * El episodio por el que seguir: el último que tocaste si aún no lo has visto entero, o el
     * siguiente al último visto. Null si la serie no se ha empezado o ya está terminada.
     *
     * Ojo con el «si aún no lo has visto»: abrir un episodio y salir a los dos segundos deja
     * fila de progreso con el tiempo a cero, que no cuenta como «a medias». Mirar solo eso
     * hacía que cada vez que lo abrías saltara al siguiente.
     */
    val nextUp: Episode?
        get() {
            val last = episodes.filter { it.progress != null }.maxByOrNull { it.lastPlayed } ?: return null
            if (!last.watched) return last
            val idx = episodes.indexOf(last)
            return episodes.drop(idx + 1).firstOrNull { !it.watched }
        }

    /** A qué reanudar o empezar desde la ficha: siguiente pendiente, o el primero. */
    val resumeTarget: Episode?
        get() = nextUp ?: episodes.firstOrNull { !it.watched } ?: episodes.firstOrNull()

    val started: Boolean get() = episodes.any { it.progress != null }
    val finished: Boolean get() = episodes.isNotEmpty() && episodes.all { it.watched }

    companion object {
        fun from(s: ShowEntity, eps: List<Episode>) = Show(
            id = s.id, title = s.title, yearStart = s.yearStart, yearEnd = s.yearEnd, plot = s.plot,
            genres = s.genres?.split('|')?.filter { it.isNotBlank() } ?: emptyList(),
            posterUri = s.posterUri, fanartUri = s.fanartUri, addedAt = s.addedAt,
            episodes = eps.sortedWith(compareBy({ it.season }, { it.number })),
            titleKey = s.titleKey,
            fileTitle = s.title, fileYear = s.yearStart,
        )
    }

    /**
     * Esconde lo que destripa la trama de los episodios que aún no has visto: su foto, su
     * título y su sinopsis. Lo empezado y lo visto se enseña tal cual.
     */
    fun hideSpoilers(): Show = copy(episodes = episodes.map { e ->
        e.copy(hidden = !e.watched && e.progress?.inProgress != true)
    })

    /** Mezcla la ficha de la serie y la de cada episodio descargadas de TMDB. */
    fun withMeta(meta: Map<String, MetaEntity>): Show {
        val tv = meta[metaKey]
        val eps = episodes.map { e ->
            val m = meta[episodeKey(e.season, e.number)] ?: return@map e
            e.copy(title = m.title ?: e.title, thumbPath = m.stillPath ?: e.thumbPath, overview = m.overview)
        }
        val posters = seasons.mapNotNull { s -> meta[seasonKey(s)]?.posterPath?.let { s to it } }.toMap()
        if (tv == null) return copy(episodes = eps, seasonPosters = posters)
        return copy(
            title = tv.title ?: title,
            plot = tv.overview ?: plot,
            genres = tv.genres?.split('|')?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() } ?: genres,
            posterUri = tv.posterPick ?: posterUri ?: tv.posterPath,
            fanartUri = tv.backdropPick ?: fanartUri ?: tv.backdropPath,
            yearStart = yearStart ?: tv.year,
            yearEnd = yearEnd ?: tv.yearEnd,
            episodes = eps,
            seasonPosters = posters,
            metaLang = tv.lang,
            episodeSource = tv.episodeSource,
            episodeSourceUrl = tv.episodeSourceUrl,
            episodeStructureUrl = tv.episodeStructureUrl,
        )
    }
}

/** Un elemento de «Continuar»: una película a medias o el episodio por el que va una serie. */
sealed interface ContinueItem {
    val fileId: Long
    val lastPlayed: Long
    val progress: Progress?

    /** Con qué se esconde de «Continuar»: la película, o la serie entera. */
    val continueKey: String

    data class MovieItem(val movie: Movie) : ContinueItem {
        override val fileId get() = movie.id
        override val lastPlayed get() = movie.lastPlayed
        override val progress get() = movie.progress
        override val continueKey get() = movieKey(movie.id)
    }

    data class EpisodeItem(val show: Show, val episode: Episode) : ContinueItem {
        override val fileId get() = episode.id
        override val lastPlayed get() = maxOf(episode.lastPlayed, show.lastPlayed)
        override val progress get() = episode.progress
        // La serie entera: esconder solo el episodio no sirve de nada, vuelve con el siguiente.
        override val continueKey get() = showKey(show.titleKey)
    }

    companion object {
        fun movieKey(fileId: Long) = "m:$fileId"
        fun showKey(titleKey: String) = "s:$titleKey"
    }
}

data class Library(
    val movies: List<Movie> = emptyList(),
    val shows: List<Show> = emptyList(),
    val loaded: Boolean = false,
    /** Lo quitado a mano de «Continuar»: clave → cuándo se quitó. */
    val hiddenContinue: Map<String, Long> = emptyMap(),
) {
    val movieById: Map<Long, Movie> by lazy { movies.associateBy { it.id } }
    val showById: Map<Long, Show> by lazy { shows.associateBy { it.id } }
    val isEmpty: Boolean get() = movies.isEmpty() && shows.isEmpty()

    /** Sigue escondido mientras no hayas vuelto a darle al play. */
    private fun shown(item: ContinueItem) = (hiddenContinue[item.continueKey] ?: 0L) < item.lastPlayed

    val continueMovies: List<ContinueItem.MovieItem> by lazy {
        movies.filter { it.progress?.inProgress == true }.map { ContinueItem.MovieItem(it) }
            .filter { shown(it) }.sortedByDescending { it.lastPlayed }
    }
    val continueShows: List<ContinueItem.EpisodeItem> by lazy {
        shows.mapNotNull { s -> s.nextUp?.let { ContinueItem.EpisodeItem(s, it) } }
            .filter { shown(it) }.sortedByDescending { it.lastPlayed }
    }
    val continueAll: List<ContinueItem> by lazy {
        (continueMovies + continueShows).sortedByDescending { it.lastPlayed }
    }
}
