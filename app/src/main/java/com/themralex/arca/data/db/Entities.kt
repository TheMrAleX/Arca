package com.themralex.arca.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.themralex.arca.data.parse.FolderKind

/** Carpeta vigilada: un árbol del Storage Access Framework con permiso de lectura persistente. */
@Entity(tableName = "folders", indices = [Index(value = ["treeUri"], unique = true)])
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val treeUri: String,
    /** Ruta legible: "Interno/Series", "Tarjeta SD/Descargas". */
    val displayPath: String,
    val name: String,
    val kind: FolderKind,
    val lastScan: Long = 0,
    val addedAt: Long = System.currentTimeMillis(),
    /** El permiso del sistema se perdió (carpeta borrada, tarjeta quitada). */
    val unavailable: Boolean = false,
)

enum class FileStatus { IDENTIFIED, DOUBTFUL, UNIDENTIFIED, DUPLICATE, SUBTITLE, IGNORED }

enum class FileKind { MOVIE, EPISODE, UNKNOWN, SUBTITLE, IGNORED }

/**
 * Un archivo tal cual está en disco, con lo que el escáner dedujo de él y las correcciones
 * del usuario. Las correcciones viven aquí para sobrevivir a los reescaneos.
 */
@Entity(
    tableName = "files",
    indices = [
        Index(value = ["folderId", "documentId"], unique = true),
        Index("status"), Index("kind"), Index("parentDocId"),
    ],
)
data class FileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val folderId: Long,
    val documentId: String,
    val parentDocId: String,
    /** content:// del documento. */
    val uri: String,
    /** Ruta relativa a la carpeta vigilada, con el nombre: "Puerto Norte/Temporada 1/cap 7.avi". */
    val relPath: String,
    val name: String,
    val size: Long,
    val lastModified: Long,
    val addedAt: Long = System.currentTimeMillis(),

    // --- deducción ---
    val kind: FileKind = FileKind.UNKNOWN,
    val status: FileStatus = FileStatus.UNIDENTIFIED,
    val confidence: Int = 0,
    val reason: String? = null,
    val guessTitle: String? = null,
    val guessYear: Int? = null,
    val guessSeason: Int? = null,
    val guessEpisode: Int? = null,
    val guessEpisodeEnd: Int? = null,
    val guessEpisodeTitle: String? = null,
    val altSeason: Int? = null,
    val altEpisode: Int? = null,
    val compactToken: String? = null,
    val compactNumber: Int? = null,
    val yearHint: Int? = null,
    /** Número de episodio tal cual viene en el archivo, antes de renumerar (el «31» de la carpeta 2). */
    val rawEpisode: Int? = null,

    // --- corrección manual (manda sobre la deducción) ---
    val manualKind: FileKind? = null,
    val manualTitle: String? = null,
    val manualYear: Int? = null,
    val manualSeason: Int? = null,
    val manualEpisode: Int? = null,
    /** El usuario eligió esta versión entre duplicados. */
    val preferred: Boolean = false,
    /** Oculto a mano desde Revisar coincidencias. */
    val hidden: Boolean = false,

    // --- subtítulo externo ---
    /** Si es un subtítulo externo: el vídeo al que acompaña. */
    val subtitleOf: Long? = null,
    val subtitleLang: String? = null,
    val subtitleForced: Boolean = false,

    // --- metadatos técnicos ---
    val probed: Boolean = false,
    val durationMs: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
    /** "HEVC", "H.264", "AV1"... */
    val videoCodec: String? = null,
    val videoMime: String? = null,
    val bitDepth: Int = 8,
    /** "HDR10", "HLG", "Dolby Vision" o null. */
    val hdr: String? = null,
    /** JSON de [com.themralex.arca.data.model.TrackInfo]. */
    val audioTracks: String? = null,
    val subtitleTracks: String? = null,
    /** Fotograma extraído del propio vídeo, en disco. */
    val thumbPath: String? = null,
    /** Carátula que acompaña al archivo (poster.jpg, <nombre>.jpg). */
    val posterUri: String? = null,
    val fanartUri: String? = null,
    /** Datos de un .nfo al lado. */
    val nfoTitle: String? = null,
    val nfoYear: Int? = null,
    val nfoPlot: String? = null,
    val nfoGenres: String? = null,
)

@Entity(tableName = "movies", indices = [Index("titleKey")])
data class MovieEntity(
    /** Igual al id del archivo principal. */
    @PrimaryKey val id: Long,
    val title: String,
    val titleKey: String,
    val year: Int?,
    val plot: String?,
    val genres: String?,
    val posterUri: String?,
    val fanartUri: String?,
    val addedAt: Long,
    val folderId: Long,
    val parentDocId: String,
)

@Entity(tableName = "shows", indices = [Index(value = ["titleKey"], unique = true)])
data class ShowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val titleKey: String,
    val yearStart: Int? = null,
    val yearEnd: Int? = null,
    val plot: String? = null,
    val genres: String? = null,
    val posterUri: String? = null,
    val fanartUri: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "episodes",
    indices = [Index("showId"), Index(value = ["showId", "season", "number"])],
)
data class EpisodeEntity(
    /** Igual al id del archivo. */
    @PrimaryKey val id: Long,
    val showId: Long,
    val season: Int,
    val number: Int,
    val numberEnd: Int?,
    val title: String?,
    val addedAt: Long,
)

@Entity(tableName = "progress", primaryKeys = ["profileId", "fileId"], indices = [Index("fileId"), Index("updatedAt")])
data class ProgressEntity(
    val profileId: Long,
    val fileId: Long,
    val positionMs: Long,
    val durationMs: Long,
    val watched: Boolean,
    val updatedAt: Long,
    /** Retardo de subtítulos recordado por archivo. */
    val subtitleDelayMs: Long = 0,
    val audioLang: String? = null,
    /** "off" para sin subtítulos, o el idioma/id elegido. */
    val subtitleChoice: String? = null,
)

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** ARGB. */
    val color: Long,
    val description: String? = null,
    /** Ids de carpeta visibles separados por coma; null = todas. */
    val visibleFolders: String? = null,
)

@Entity(tableName = "folder_rules", indices = [Index(value = ["folderId", "pattern"], unique = true)])
data class FolderRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val folderId: Long,
    /** Tipo de patrón: "compact3". */
    val pattern: String,
    /** Cómo leerlo: "SEE" o "SSE". */
    val interpretation: String,
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val at: Long,
)

/**
 * Metadatos descargados de internet. Van aparte de películas/series porque esas se reconstruyen
 * en cada exploración; la clave es estable: "tv:<clave>", "ep:<clave>|T|E", "movie:<clave>|<año>".
 * Las imágenes son rutas locales (se descargan una vez y funcionan sin conexión).
 */
@Entity(tableName = "meta")
data class MetaEntity(
    @PrimaryKey val key: String,
    val tmdbId: Long? = null,
    val lang: String,
    val title: String? = null,
    val overview: String? = null,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val stillPath: String? = null,
    val genres: String? = null,
    val year: Int? = null,
    val yearEnd: Int? = null,
    val runtimeMin: Int? = null,
    /** Solo en la fila de una serie: "1:27,2:27,…", los episodios que TMDB da a cada temporada. */
    val seasonCounts: String? = null,
    /** Fuentes alternativas usadas para los episodios y enlaces necesarios para atribuirlas. */
    val episodeSource: String? = null,
    val episodeSourceUrl: String? = null,
    val episodeStructureUrl: String? = null,
    /** Carátula y fondo elegidos a mano entre los alternativos: mandan sobre todo lo demás. */
    val posterPick: String? = null,
    val backdropPick: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)
