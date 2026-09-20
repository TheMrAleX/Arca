package com.themralex.arca.data.parse

import java.text.Normalizer
import java.util.Calendar

/**
 * Reconocimiento de nombres de archivo (SPEC §6).
 *
 * Todo es puro Kotlin, sin Android, para poder probarlo con JUnit.
 * El nombre del fichero manda; las carpetas que lo contienen dan contexto
 * (título de la serie y temporada) cuando el nombre no dice nada.
 */

enum class FolderKind { MOVIES, SERIES, MIXED, AUTO }

enum class ParsedKind { MOVIE, EPISODE, UNKNOWN, IGNORED }

/** Cómo leer un número compacto de tres cifras ("S101", "102", "Cap.102"). */
enum class CompactReading {
    /** 1 cifra de temporada + 2 de episodio: 101 = T1·E01. */
    SEE,
    /** 2 cifras de temporada + 1 de episodio: 101 = T10·E1. */
    SSE,
}

data class ParseResult(
    val kind: ParsedKind,
    /** Título de la película o de la serie. */
    val title: String? = null,
    val year: Int? = null,
    val season: Int? = null,
    val episode: Int? = null,
    /** Último episodio si el archivo trae varios (S01E01E02). */
    val episodeEnd: Int? = null,
    val episodeTitle: String? = null,
    /** 0-100. */
    val confidence: Int = 0,
    /** Motivo legible cuando la confianza es baja. */
    val reason: String? = null,
    /** Token compacto ambiguo tal como aparece ("S101"), para las reglas de carpeta. */
    val compactToken: String? = null,
    /** Número compacto sin prefijo (101), para reinterpretarlo. */
    val compactNumber: Int? = null,
    /** Lectura alternativa de un token compacto. */
    val altSeason: Int? = null,
    val altEpisode: Int? = null,
    /** Año detectado aunque no sea película (para «parece una película de 2021»). */
    val yearHint: Int? = null,
    /** La temporada la puso la carpeta ("2/31.mkv"), no el nombre del archivo. */
    val seasonFromFolder: Boolean = false,
    /** Número de episodio tal cual viene en el nombre, antes de renumerar. */
    val rawEpisode: Int? = null,
)

object NameParser {

    val VIDEO_EXTENSIONS = setOf(
        "mkv", "mp4", "m4v", "avi", "mov", "webm", "ts", "m2ts", "mts", "wmv",
        "flv", "mpg", "mpeg", "3gp", "ogv", "vob", "divx", "rmvb",
    )
    val SUBTITLE_EXTENSIONS = setOf("srt", "ass", "ssa", "vtt", "ttml")
    val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

    private val IGNORED_DIRS = setOf(
        "extras", "extra", "featurettes", "behind the scenes", "behindthescenes",
        "deleted scenes", "trailers", "trailer", "samples", "sample", "muestras",
        "interviews", "shorts", "bonus",
    )

    /**
     * Marcas que solo aparecen en la cola técnica del nombre: todo lo que va detrás
     * de la primera de ellas es basura ("… 1080p WEB-DL x264-GRP").
     */
    private const val STRONG =
        "\\d{3,4}[pi]|4k|8k|uhd|bluray|blu-ray|bdrip|brrip|bdremux|bd|web-dl|webdl|web dl|webrip|hdtv|hdrip|" +
            "dvdrip|dvdr|dvd5|dvd9|remux|microhd|tvrip|x26[45]|h ?26[45]|h\\.26[45]|hevc|xvid|divx|av1|avc|vp9|" +
            "10bit|10 bit|8bit|hdr10\\+?|hdr10plus|hdr|dovi|dolby vision|sdr|dts-hd|dts|e-?ac3|ac3|aac2?|ddp?5?|" +
            "truehd|atmos|flac|opus|amzn|dsnp|hmax|atvp|nf"
    private val strongRegex = Regex("(?i)(?<![\\p{L}\\p{N}])($STRONG)(?![\\p{L}\\p{N}])")

    /** Marcas de idioma y edición: se quitan solo si quedan al final del título. */
    private const val WEAK =
        "esp|spa|spanish|castellano|cast|lat|latino|vose|vos|dual|multi|subs|subbed|sub|eng|english|" +
            "proper|repack|extended|internal|limited|unrated|uncut|directors cut|imax|remastered|complete|" +
            "5\\.1|7\\.1|2\\.0|5 1|7 1|2 0"
    private val weakTailRegex = Regex("(?i)(?:[\\s\\-]+)($WEAK)$")
    /** El trozo es solo una marca ("Latino", "Dual"): no es título de episodio. */
    private val weakOnlyRegex = Regex("(?i)^($WEAK)$")

    /** Para buscar números: todas las marcas, estén donde estén. */
    private val junkRegex = Regex("(?i)(?<![\\p{L}\\p{N}])($STRONG|$WEAK)(?![\\p{L}\\p{N}])")

    private val maxYear = Calendar.getInstance().get(Calendar.YEAR) + 1

    // ---- patrones de episodio, por orden de confianza (SPEC §6.2) ----

    private val reSxxEyy = Regex(
        "(?i)(?<![\\p{L}\\p{N}])S(\\d{1,2})[ ._-]?E(\\d{1,3})(?:[ ._-]?(?:E|-E?)(\\d{1,3}))?(?!\\d)"
    )
    private val reNxNN = Regex("(?i)(?<![\\p{L}\\p{N}])(\\d{1,2})x(\\d{2,3})(?:[-x](\\d{2,3}))?(?!\\d)")
    private val reSpaced = Regex("(?i)(?<![\\p{L}\\p{N}])(?:S|Season|Temp(?:orada)?\\.?)\\s*(\\d{1,2})\\s*(?:E|Ep(?:isod(?:e|io))?\\.?|Cap(?:[ií]tulo)?\\.?)\\s*(\\d{1,3})(?!\\d)")
    private val reTemporadaCap = Regex(
        "(?i)Temporada\\s*(\\d{1,2}).{0,40}?(?:Cap(?:[ií]tulo)?|Episodio|Ep)\\.?\\s*(\\d{1,3})(?!\\d)"
    )
    /** "Cap.102" / "Capitulo 102" de tres o cuatro cifras: convención española de temporada+episodio. */
    private val reCapCompact = Regex("(?i)(?<![\\p{L}])Cap(?:[ií]tulo)?\\.?\\s*(\\d{3,4})(?!\\d)")
    /** "S101", "S1010". */
    private val reSCompact = Regex("(?i)(?<![\\p{L}\\p{N}])S(\\d{3,4})(?!\\d)")
    /** "E02", "Ep 2", "Episodio 2", "Cap 7", "Capítulo 7". */
    private val reEpisodeOnly = Regex(
        "(?i)(?<![\\p{L}\\p{N}])(?:E|Ep|Episod(?:e|io)|Cap(?:[ií]tulo)?)\\.?\\s*(\\d{1,3})(?!\\d)"
    )
    /** "Titulo - 07" (estilo anime / numeración absoluta). */
    private val reDashNumber = Regex("\\s-\\s(\\d{1,3})(?:v\\d)?(?:\\s|$)")
    /** Número compacto suelto de tres cifras: "102". */
    private val reBareCompact = Regex("(?<![\\p{L}\\p{N}])(\\d)(\\d{2})(?![\\p{L}\\p{N}])")
    private val reYear = Regex("(?<![\\p{N}])((?:19|20)\\d{2})(?![\\p{N}])")
    private val reParenYear = Regex("[(\\[]((?:19|20)\\d{2})[)\\]]")
    private val reSeasonDir = Regex(
        "(?i)^(?:season|temporada|temp|series|serie|staffel|saison|libro|book|parte|part|vol|volumen|volume|s|t)\\.?\\s*[._-]?\\s*(\\d{1,2})(?:\\D.*)?$"
    )
    private val reSpecialsDir = Regex("(?i)^(specials|especiales|season 0+|temporada 0+)$")
    /** Carpeta que es solo un número: "1", "02". Muy común para temporadas. */
    private val reNumberDir = Regex("^\\s*(\\d{1,2})\\s*$")
    private val reOnlyNumber = Regex("^\\s*(\\d{1,3})\\s*$")
    private val reLeadingNumber = Regex("^\\s*(\\d{1,3})(?:\\s*[-.]\\s*|\\s+)(.*)$")

    fun extension(name: String): String = name.substringAfterLast('.', "").lowercase()
    fun baseName(name: String): String = if ('.' in name) name.substringBeforeLast('.') else name

    fun isVideo(name: String) = extension(name) in VIDEO_EXTENSIONS
    fun isSubtitle(name: String) = extension(name) in SUBTITLE_EXTENSIONS
    fun isImage(name: String) = extension(name) in IMAGE_EXTENSIONS

    /** Nombres que se ignoran siempre (SPEC §6.4). */
    fun isHidden(name: String) = name.startsWith(".")

    fun isIgnoredDir(name: String) = name.trim().lowercase() in IGNORED_DIRS

    fun isSample(name: String): Boolean {
        val b = baseName(name).lowercase()
        return Regex("(?<![a-z])(sample|muestra)(?![a-z])").containsMatchIn(b)
    }

    /** Número de temporada si la carpeta es del tipo "Temporada 1", "Season 02", "S1", "Libro 2" o "3". */
    fun seasonFromDir(dir: String): Int? {
        val d = dir.trim()
        if (reSpecialsDir.matches(d)) return 0
        reNumberDir.matchEntire(d)?.let { return it.groupValues[1].toInt() }
        return reSeasonDir.find(d)?.groupValues?.get(1)?.toIntOrNull()
    }

    // Precompiladas: se usan con cada archivo. Ojo: el motor de Android (ICU) exige escapar «}».
    private val reBracket = Regex("\\[([^\\]]*)\\]")
    private val reBracketKeep = Regex("(?i)cap|temporada|episodio|s\\d{1,2}e\\d|\\d{1,2}x\\d{2}")
    private val reBraces = Regex("\\{[^}]*\\}")
    private val reDigitDot = Regex("(?<=\\d)\\.(?=\\d(?!\\d{2}))")
    private val reSpaces = Regex("\\s+")
    private val reGroupTail = Regex("(?<=\\S)-[A-Za-z0-9]{2,12}$")
    private val reEmptyParens = Regex("\\(\\s*\\)")

    /** Puntos y guiones bajos a espacios, sin corchetes ni llaves. */
    fun normalizeSeparators(s: String): String {
        var r = s
        // [Grupo] al principio, [1080p] al final y cualquier otro bloque entre corchetes o llaves,
        // salvo los que llevan el episodio: "[Cap.102]", "[1x02]".
        r = r.replace(reBracket) { m ->
            val inner = m.groupValues[1]
            if (reBracketKeep.containsMatchIn(inner)) " $inner " else " "
        }
        r = r.replace(reBraces, " ")
        // Los puntos entre dígitos son de versión/audio (5.1), no separadores.
        r = r.replace(reDigitDot, "#DOT#")
        r = r.replace('.', ' ').replace('_', ' ')
        r = r.replace("#DOT#", ".")
        return r.replace(reSpaces, " ").trim()
    }

    /** Limpia un trozo de nombre para usarlo como título. */
    fun cleanTitle(raw: String): String {
        var r = normalizeSeparators(raw)
        // Grupo al final: "x264-GRP".
        r = r.replace(reGroupTail, "")
        strongRegex.find(r)?.let { r = r.substring(0, it.range.first) }
        r = r.replace(reEmptyParens, " ").replace(reSpaces, " ").trim()
        while (true) {
            val m = weakTailRegex.find(r) ?: break
            if (m.range.first == 0) break
            r = r.substring(0, m.range.first).trim()
        }
        r = r.trim(' ', '-', '–', '—', ':', ',', '(', '+', '#', '.')
        if (r.endsWith(")") && !r.contains("(")) r = r.dropLast(1)
        return r.replace(reSpaces, " ").trim()
    }

    /** Clave de comparación: minúsculas, sin acentos ni signos. */
    fun key(s: String): String {
        val n = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
        return n.replace(Regex("[^a-z0-9]+"), " ").trim()
    }

    private fun titleOrNull(s: String?): String? = s?.let { cleanTitle(it) }?.takeIf { t -> t.any { it.isLetterOrDigit() } }

    private fun plausibleYear(y: Int) = y in 1900..maxYear

    /** Título y año de un nombre de carpeta: "Astillas de Cristal (2022)". */
    fun titleFromDir(dir: String): Pair<String, Int?> {
        val norm = normalizeSeparators(dir)
        val paren = reParenYear.findAll(dir).lastOrNull()
        if (paren != null) {
            val y = paren.groupValues[1].toInt()
            if (plausibleYear(y)) {
                val before = dir.substring(0, paren.range.first)
                return (titleOrNull(before) ?: cleanTitle(norm)) to y
            }
        }
        val years = reYear.findAll(norm).filter { it.range.first > 0 && plausibleYear(it.groupValues[1].toInt()) }.toList()
        val y = years.lastOrNull()
        if (y != null) {
            val t = titleOrNull(norm.substring(0, y.range.first))
            if (t != null) return t to y.groupValues[1].toInt()
        }
        return cleanTitle(norm) to null
    }

    /**
     * @param fileName nombre con extensión.
     * @param dirs carpetas desde la raíz vigilada (excluida) hasta el padre del archivo.
     * @param kind lo que el usuario dijo que contiene la carpeta vigilada.
     * @param rootName nombre de la carpeta vigilada (último recurso para el título de la serie).
     * @param compactRule regla guardada por el usuario para los números compactos de esta carpeta.
     */
    fun parse(
        fileName: String,
        dirs: List<String>,
        kind: FolderKind,
        rootName: String? = null,
        compactRule: CompactReading? = null,
        ignoreSamples: Boolean = true,
    ): ParseResult {
        if (isHidden(fileName)) return ParseResult(ParsedKind.IGNORED, reason = "Archivo oculto")
        if (ignoreSamples) {
            if (isSample(fileName)) return ParseResult(ParsedKind.IGNORED, reason = "Ignorado por la regla de muestras")
            if (dirs.any { isIgnoredDir(it) }) return ParseResult(ParsedKind.IGNORED, reason = "Ignorado: carpeta de extras")
        }

        val base = baseName(fileName)
        val norm = normalizeSeparators(base)

        // Contexto de carpeta: temporada y título de la serie.
        val seasonDirIndex = dirs.indexOfLast { seasonFromDir(it) != null }
        val dirSeason = if (seasonDirIndex >= 0) seasonFromDir(dirs[seasonDirIndex]) else null
        val showDir: String? = when {
            seasonDirIndex > 0 -> dirs[seasonDirIndex - 1]
            seasonDirIndex == 0 -> rootName?.takeIf { kind != FolderKind.MOVIES }
            dirs.isNotEmpty() -> dirs.last()
            else -> null
        }
        val showFromDir = showDir?.let { titleFromDir(it) }

        val yearHint = reParenYear.find(base)?.groupValues?.get(1)?.toInt()
            ?: reYear.findAll(norm).map { it.groupValues[1].toInt() }.filter { plausibleYear(it) }.lastOrNull()

        if (kind == FolderKind.MOVIES) return parseMovie(base, norm, dirs)

        val ep = findEpisode(norm, dirSeason, compactRule)

        if (ep != null) {
            val fileTitle = titleOrNull(norm.substring(0, ep.start))?.let { stripTrailingYear(it) }
            // La carpeta de la serie manda sobre el nombre del fichero (suele estar más limpia)
            // cuando hay carpeta de temporada, cuando la carpeta es de series o cuando ambos coinciden.
            val useDir = showFromDir != null && (
                fileTitle == null || seasonDirIndex >= 0 || kind == FolderKind.SERIES ||
                    key(showFromDir.first).let { dk ->
                        val fk = key(fileTitle)
                        dk.isNotEmpty() && (fk.startsWith(dk) || dk.startsWith(fk))
                    }
                )
            var title = if (useDir) showFromDir!!.first else fileTitle
            var showYear = if (useDir) showFromDir!!.second else null
            if (title == null && kind != FolderKind.MOVIES) title = rootName?.let { titleFromDir(it).first }

            val epTitle = titleOrNull(norm.substring(ep.end))?.takeIf { t ->
                t.length >= 2 && t.any { it.isLetter() } && !reOnlyNumber.matches(t) && !weakOnlyRegex.matches(t)
            }

            var conf = ep.confidence
            var reason = ep.reason
            if (title == null) {
                conf = minOf(conf, 40)
                reason = "No sé de qué serie es"
            }
            // Un archivo suelto en la raíz de una carpeta de series sin nombre de serie claro es dudoso.
            val season = ep.season
            if (season == null) {
                return ParseResult(
                    ParsedKind.UNKNOWN, title = title, episode = ep.episode, confidence = 30,
                    reason = "Veo el episodio ${ep.episode} pero no la temporada", yearHint = yearHint,
                )
            }
            return ParseResult(
                kind = ParsedKind.EPISODE,
                title = title,
                year = showYear,
                season = season,
                episode = ep.episode,
                episodeEnd = ep.episodeEnd,
                episodeTitle = epTitle,
                confidence = conf,
                reason = reason,
                compactToken = ep.compactToken,
                compactNumber = ep.compactNumber,
                altSeason = ep.altSeason,
                altEpisode = ep.altEpisode,
                yearHint = yearHint,
                seasonFromFolder = ep.seasonFromFolder,
                rawEpisode = ep.episode,
            )
        }

        // Sin patrón de episodio.
        return when (kind) {
            FolderKind.SERIES -> {
                val t = titleOrNull(norm)
                ParseResult(
                    ParsedKind.UNKNOWN,
                    title = t?.let { stripTrailingYear(it) },
                    confidence = 0,
                    reason = if (yearHint != null) "Sin coincidencia · parece una película de $yearHint"
                    else "Sin temporada ni episodio en el nombre",
                    yearHint = yearHint,
                )
            }
            else -> {
                // MIXED / AUTO: si parece película (tiene año) se toma como película.
                val m = parseMovie(base, norm, dirs)
                if (m.year != null) m.copy(confidence = minOf(m.confidence, 88))
                else m.copy(confidence = 60, reason = "No sé si es una película o un episodio")
            }
        }
    }

    private fun stripTrailingYear(t: String): String {
        val m = Regex("\\s*\\(?((?:19|20)\\d{2})\\)?$").find(t) ?: return t
        val rest = t.substring(0, m.range.first).trim()
        return if (rest.isNotEmpty()) rest else t
    }

    private fun parseMovie(base: String, norm: String, dirs: List<String>): ParseResult {
        // "Título (Año)" es el caso limpio.
        val paren = reParenYear.findAll(base).lastOrNull()
        if (paren != null) {
            val y = paren.groupValues[1].toInt()
            val t = titleOrNull(base.substring(0, paren.range.first))
            if (plausibleYear(y) && t != null) {
                return ParseResult(ParsedKind.MOVIE, title = t, year = y, confidence = 96, yearHint = y)
            }
        }
        // Año de cuatro cifras como frontera; nunca el primer token (1917, 2001...).
        val years = reYear.findAll(norm).filter { it.range.first > 0 && plausibleYear(it.groupValues[1].toInt()) }.toList()
        for (y in years.asReversed()) {
            val t = titleOrNull(norm.substring(0, y.range.first))
            if (t != null) {
                val yr = y.groupValues[1].toInt()
                return ParseResult(ParsedKind.MOVIE, title = t, year = yr, confidence = 94, yearHint = yr)
            }
        }
        // Sin año: nombre limpio entero. Si el fichero se llama "movie.mkv" o similar, la carpeta.
        val t = titleOrNull(norm)
        val generic = t == null || key(t) in setOf("movie", "pelicula", "video", "film") || reOnlyNumber.matches(t)
        if (generic && dirs.isNotEmpty()) {
            val (dt, dy) = titleFromDir(dirs.last())
            return ParseResult(ParsedKind.MOVIE, title = dt, year = dy, confidence = if (dy != null) 90 else 80, yearHint = dy)
        }
        if (t == null) return ParseResult(ParsedKind.UNKNOWN, confidence = 0, reason = "El nombre no dice nada")
        // Si la carpeta que la contiene tiene el mismo título y un año, se lo prestamos.
        if (dirs.isNotEmpty()) {
            val (dt, dy) = titleFromDir(dirs.last())
            if (dy != null && key(dt) == key(t)) return ParseResult(ParsedKind.MOVIE, title = dt, year = dy, confidence = 92, yearHint = dy)
        }
        return ParseResult(ParsedKind.MOVIE, title = t, confidence = 82)
    }

    private data class EpMatch(
        val start: Int,
        val end: Int,
        val season: Int?,
        val episode: Int,
        val episodeEnd: Int? = null,
        val confidence: Int,
        val reason: String? = null,
        val compactToken: String? = null,
        val compactNumber: Int? = null,
        val altSeason: Int? = null,
        val altEpisode: Int? = null,
        val seasonFromFolder: Boolean = false,
    )

    /** Quita marcas de calidad dejando el texto del mismo largo (para no mover los índices). */
    private fun maskJunk(s: String): String {
        var r = junkRegex.replace(s) { m -> " ".repeat(m.value.length) }
        // Grupo final "-GRP".
        r = Regex("(?<=\\S)-[A-Za-z0-9]{2,12}$").replace(r) { m -> " ".repeat(m.value.length) }
        // Años: no son episodios.
        r = reYear.replace(r) { m -> " ".repeat(m.value.length) }
        return r
    }

    private fun findEpisode(norm: String, dirSeason: Int?, rule: CompactReading?): EpMatch? {
        reSxxEyy.find(norm)?.let { m ->
            val s = m.groupValues[1].toInt()
            val e = m.groupValues[2].toInt()
            val e2 = m.groupValues[3].toIntOrNull()?.takeIf { it > e }
            return EpMatch(m.range.first, m.range.last + 1, s, e, e2, 98)
        }
        reNxNN.find(norm)?.let { m ->
            val s = m.groupValues[1].toInt()
            val e = m.groupValues[2].toInt()
            val e2 = m.groupValues[3].toIntOrNull()?.takeIf { it > e }
            return EpMatch(m.range.first, m.range.last + 1, s, e, e2, 95)
        }
        reTemporadaCap.find(norm)?.let { m ->
            return EpMatch(m.range.first, m.range.last + 1, m.groupValues[1].toInt(), m.groupValues[2].toInt(), null, 95)
        }
        reSpaced.find(norm)?.let { m ->
            return EpMatch(m.range.first, m.range.last + 1, m.groupValues[1].toInt(), m.groupValues[2].toInt(), null, 93)
        }

        val masked = maskJunk(norm)

        reCapCompact.find(masked)?.let { m -> compact(m, m.groupValues[1], dirSeason, rule, 70, "Cap.")?.let { return it } }
        reSCompact.find(masked)?.let { m -> compact(m, m.groupValues[1], dirSeason, rule, 62, "S")?.let { return it } }

        reEpisodeOnly.find(masked)?.let { m ->
            val e = m.groupValues[1].toInt()
            return if (dirSeason != null) EpMatch(m.range.first, m.range.last + 1, dirSeason, e, null, 90, seasonFromFolder = true)
            else EpMatch(m.range.first, m.range.last + 1, null, e, null, 40)
        }

        // Solo un número dentro de carpeta de temporada: "07.mkv", "07 - El invitado.mkv".
        if (dirSeason != null) {
            reOnlyNumber.find(masked)?.let { m ->
                return EpMatch(m.range.first, m.range.last + 1, dirSeason, m.groupValues[1].toInt(), null, 85, seasonFromFolder = true)
            }
            reLeadingNumber.find(masked)?.let { m ->
                val g = m.groups[1]!!
                return EpMatch(g.range.first, g.range.last + 1, dirSeason, g.value.toInt(), null, 80, seasonFromFolder = true)
            }
            reDashNumber.find(masked)?.let { m ->
                val g = m.groups[1]!!
                return EpMatch(m.range.first, g.range.last + 1, dirSeason, g.value.toInt(), null, 82, seasonFromFolder = true)
            }
        }

        reBareCompact.find(masked)?.let { m ->
            compact(m, m.groupValues[1] + m.groupValues[2], dirSeason, rule, 55, "")?.let { return it }
        }

        reDashNumber.find(masked)?.let { m ->
            val g = m.groups[1]!!
            return EpMatch(m.range.first, g.range.last + 1, 1, g.value.toInt(), null, 60,
                reason = "«${g.value}» parece un episodio; asumo temporada 1")
        }
        return null
    }

    /**
     * Lee un número compacto ("101" = T1·E01 o T10·E1). Devuelve null si ninguna de las dos
     * lecturas se sostiene —"100" sería T1·E00 o T10·E0, y el episodio 0 no existe—: entonces
     * el número es lo que parece, el episodio 100 de una numeración corrida.
     */
    private fun compact(
        m: MatchResult,
        digits: String,
        dirSeason: Int?,
        rule: CompactReading?,
        baseConfidence: Int,
        prefix: String,
    ): EpMatch? {
        val n = digits.toInt()
        val token = prefix + digits
        if (n % 100 == 0) return null
        if (digits.length == 4) {
            // 1010 = T10·E10: única lectura razonable.
            return EpMatch(m.range.first, m.range.last + 1, n / 100, n % 100, null, maxOf(baseConfidence, 85), compactToken = token, compactNumber = n)
        }
        val see = (n / 100) to (n % 100)        // 101 -> T1·E01
        val sse = (n / 10) to (n % 10)          // 101 -> T10·E1
        if (rule != null) {
            val (s, e) = if (rule == CompactReading.SEE) see else sse
            return EpMatch(m.range.first, m.range.last + 1, s, e, null, 100, compactToken = token, compactNumber = n)
        }
        if (dirSeason != null && dirSeason == see.first) {
            return EpMatch(m.range.first, m.range.last + 1, see.first, see.second, null, 92, compactToken = token, compactNumber = n)
        }
        // E0 no existe: si la lectura T10·E0 es imposible, solo queda T1·E10.
        if (sse.second == 0) {
            return EpMatch(m.range.first, m.range.last + 1, see.first, see.second, null, maxOf(baseConfidence, 80), compactToken = token, compactNumber = n)
        }
        return EpMatch(
            m.range.first, m.range.last + 1, see.first, see.second, null, baseConfidence,
            reason = "«$token» puede ser T${see.first}·E${"%02d".format(see.second)} o T${sse.first}·E${sse.second}",
            compactToken = token, compactNumber = n, altSeason = sse.first, altEpisode = sse.second,
        )
    }

    /**
     * Resuelve la ambigüedad de los números compactos mirando al resto de la carpeta (SPEC §6.2):
     * si hay S101, S102 … S110, todo es temporada 1.
     *
     * @param numbers los números compactos de tres cifras de un mismo grupo (misma serie y carpeta).
     * @return la lectura que da menos temporadas distintas, o null si no hay datos para decidir.
     */
    fun resolveCompactGroup(numbers: List<Int>): CompactReading? {
        val distinct = numbers.distinct()
        if (distinct.size < 2) return null
        if (distinct.any { it % 10 == 0 }) return CompactReading.SEE
        val seasonsSee = distinct.map { it / 100 }.distinct().size
        val seasonsSse = distinct.map { it / 10 }.distinct().size
        return when {
            seasonsSee < seasonsSse -> CompactReading.SEE
            seasonsSse < seasonsSee -> CompactReading.SSE
            // Empate (S101..S104 vale como T1 o T10): diez temporadas o más es raro.
            else -> CompactReading.SEE
        }
    }

    /** ¿El texto es solo un número? ("70", "112"). */
    fun looksNumeric(s: String): Boolean = reOnlyNumber.matches(s.trim())

    /**
     * Número suelto de un nombre que no dice nada más: "70.mp4", "InuYasha - 100 Latino.mp4",
     * "100 - El pozo.mkv". Null si el nombre ya trae temporada y episodio (S01E02, 1x02,
     * Cap.102) o si no hay un número claro. Sirve para leer una carpeta entera de golpe.
     */
    fun plainNumber(fileName: String): Int? {
        val norm = normalizeSeparators(baseName(fileName))
        if (reSxxEyy.containsMatchIn(norm) || reNxNN.containsMatchIn(norm) ||
            reSpaced.containsMatchIn(norm) || reTemporadaCap.containsMatchIn(norm)
        ) return null
        val masked = maskJunk(norm).trim()
        if (reCapCompact.containsMatchIn(masked) || reSCompact.containsMatchIn(masked)) return null
        val digits = reOnlyNumber.find(masked)?.groupValues?.get(1)
            ?: reDashNumber.find(masked)?.groupValues?.get(1)
            ?: reLeadingNumber.matchEntire(masked)?.groupValues?.get(1)
            ?: return null
        return digits.toIntOrNull()?.takeIf { it in 1..999 }
    }

    /** El nombre es solo un número: "70.mp4". */
    fun isOnlyNumber(fileName: String): Boolean = looksNumeric(normalizeSeparators(baseName(fileName)))

    /**
     * ¿Los números sueltos de una carpeta son la numeración corrida de una serie (estilo anime,
     * 70 … 138)? Lo son si hay tres o más, casi no se repiten y van seguidos, con huecos cortos.
     */
    fun isPlainNumbering(numbers: List<Int>): Boolean {
        val distinct = numbers.filter { it in 1..999 }.distinct().sorted()
        if (distinct.size < 3) return false
        if (distinct.size * 4 < numbers.size * 3) return false
        return distinct.last() - distinct.first() + 1 <= distinct.size * 2
    }

    /** Confianza con la que se dan por buenos los episodios releídos de una carpeta numerada. */
    private const val PLAIN_CONFIDENCE = 86

    /**
     * Número que se puede releer como episodio de una numeración corrida. Solo de archivos que
     * el nombre no supo colocar, o que únicamente encajaban como número compacto: lo que ya
     * está reconocido con confianza (S01E02, 1x02, Cap.102) no se toca.
     */
    private fun reinterpretable(name: String, p: ParseResult, sure: Int): Int? {
        val bareCompact = p.compactNumber != null && p.compactToken == p.compactNumber.toString()
        val open = when (p.kind) {
            // Un año por medio ("1 Rocky (1976)") es señal de película, no de capítulo numerado.
            ParsedKind.UNKNOWN -> p.yearHint == null
            ParsedKind.EPISODE -> p.confidence < sure || bareCompact
            // Como película solo si el archivo es un número pelado ("70.mp4") y no hay año por medio.
            ParsedKind.MOVIE -> p.year == null && p.yearHint == null && isOnlyNumber(name)
            ParsedKind.IGNORED -> false
        }
        return if (open) plainNumber(name) else null
    }

    /**
     * Relee de una vez una carpeta numerada de corrido (estilo anime: "70.mp4" … "138.mp4",
     * "InuYasha - 100 Latino.mp4"): mirando los números de todos sus archivos se ve que son
     * episodios seguidos y no temporada+episodio compactos (el 100 no es T1·E00).
     *
     * @param files nombre y lectura de cada archivo de una misma carpeta, en orden.
     * @param dirName carpeta que los contiene (da el título y, si es de temporada, la temporada).
     * @param fallbackTitle título de reserva (la carpeta vigilada) si nadie más lo dice.
     * @param sure confianza a partir de la cual un archivo ya se considera bien reconocido.
     * @return por posición en [files], la lectura corregida. Vacío si la carpeta no va así.
     */
    fun plainNumberingFixes(
        files: List<Pair<String, ParseResult>>,
        dirName: String?,
        fallbackTitle: String,
        sure: Int = 80,
    ): Map<Int, ParseResult> {
        val candidates = files.withIndex().mapNotNull { (i, f) ->
            reinterpretable(f.first, f.second, sure)?.let { i to it }
        }
        if (!isPlainNumbering(candidates.map { it.second })) return emptyMap()
        val season = dirName?.let { seasonFromDir(it) }
        // Título: el que traen los archivos que lo dicen ("InuYasha - 100"); si no, el de la carpeta.
        val titles = candidates.mapNotNull { files[it.first].second.title }.filterNot { looksNumeric(it) }
        val title = titles.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            ?: titleFromDir(dirName ?: fallbackTitle).first
        if (title.isBlank() || looksNumeric(title)) return emptyMap()
        return candidates.associate { (i, n) ->
            i to files[i].second.copy(
                kind = ParsedKind.EPISODE, title = title, season = season ?: 1, episode = n, episodeEnd = null,
                confidence = PLAIN_CONFIDENCE, reason = null, compactToken = null, compactNumber = null,
                altSeason = null, altEpisode = null, rawEpisode = n, seasonFromFolder = season != null,
            )
        }
    }

    data class EpRef(val show: String, val season: Int, val episode: Int, val seasonFromFolder: Boolean)

    /** Cuánto restar a los episodios de una temporada; `sure` si lo confirma la temporada anterior. */
    data class Renumber(val offset: Int, val sure: Boolean)

    /**
     * Numeración seguida entre temporadas: la carpeta 2 trae del 31 al 60 porque la 1 acaba en
     * el 30. Seguro si la temporada anterior termina justo donde empieza esta. Si no está la
     * anterior pero la carpeta es una temporada con números seguidos que no empiezan en 1, se
     * propone igualmente (como duda) para que lo confirmes con un toque.
     */
    fun absoluteOffsets(eps: List<EpRef>): Map<Pair<String, Int>, Renumber> {
        val out = HashMap<Pair<String, Int>, Renumber>()
        for ((show, list) in eps.groupBy { it.show }) {
            val bySeason = list.groupBy { it.season }
            for ((season, cur) in bySeason) {
                if (season < 2) continue
                val nums = cur.map { it.episode }.distinct().sorted()
                val min = nums.first()
                if (min <= 1) continue
                val prev = bySeason[season - 1]
                if (prev != null) {
                    val prevMax = prev.maxOf { it.episode }
                    if (min == prevMax + 1) out[show to season] = Renumber(prevMax, sure = true)
                } else if (cur.all { it.seasonFromFolder } && nums.size >= 3 && (nums.last() - min + 1) <= nums.size * 3 / 2 + 1) {
                    out[show to season] = Renumber(min - 1, sure = false)
                }
            }
        }
        return out
    }

    private val reEpToken = Regex("(?i)(?<![\\p{L}])(?:e|ep|cap|capitulo|capítulo|episodio|episode)\\s*\\.?\\s*(\\d{1,3})(?![\\p{N}])")
    private val reLooseNumber = Regex("(?<![\\p{L}\\p{N}])(\\d{1,3})(?![\\p{L}\\p{N}])")

    /** El número de episodio más probable de un nombre que no casa con ningún patrón ("Aang 31.mkv"). */
    fun numberHint(fileName: String): Int? {
        val norm = normalizeSeparators(baseName(fileName))
        reEpToken.find(norm)?.let { return it.groupValues[1].toInt() }
        return reLooseNumber.find(norm)?.groupValues?.get(1)?.toInt()
    }

    /** Regla aprendida de una corrección: en esta carpeta, el número N es la temporada S, episodio N − offset. */
    data class DirRule(val season: Int, val offset: Int, val title: String) {
        fun encode() = "$season|$offset|$title"

        companion object {
            const val PREFIX = "dir:"
            fun decode(s: String): DirRule? {
                val p = s.split('|', limit = 3)
                if (p.size < 3) return null
                return DirRule(p[0].toIntOrNull() ?: return null, p[1].toIntOrNull() ?: return null, p[2])
            }
        }
    }

    /** Idioma de un subtítulo externo: "Serie.S01E01.es.srt", "Serie.S01E01.spa.forced.srt". */
    fun subtitleInfo(subName: String, videoBase: String): Pair<String?, Boolean>? {
        val sb = baseName(subName)
        if (!sb.startsWith(videoBase, ignoreCase = true)) return null
        val rest = sb.substring(videoBase.length).trim('.', '_', '-', ' ').lowercase()
        if (rest.isEmpty()) return null to false
        val parts = rest.split('.', '_', '-', ' ').filter { it.isNotBlank() }
        val forced = parts.any { it == "forced" || it == "forzados" || it == "forzado" }
        val lang = parts.firstOrNull { Languages.normalize(it) != null }?.let { Languages.normalize(it) }
        return lang to forced
    }
}

/** Idiomas: códigos ISO 639 a etiqueta corta y nombre. */
object Languages {
    private val map = mapOf(
        "es" to "es", "spa" to "es", "esp" to "es", "español" to "es", "espanol" to "es", "spanish" to "es",
        "castellano" to "es", "cast" to "es", "lat" to "es-419", "latino" to "es-419", "es-419" to "es-419", "es-mx" to "es-419",
        "en" to "en", "eng" to "en", "english" to "en", "ingles" to "en", "inglés" to "en",
        "fr" to "fr", "fre" to "fr", "fra" to "fr", "french" to "fr",
        "de" to "de", "ger" to "de", "deu" to "de", "german" to "de",
        "it" to "it", "ita" to "it", "italian" to "it",
        "pt" to "pt", "por" to "pt", "pt-br" to "pt-BR", "portuguese" to "pt",
        "ja" to "ja", "jpn" to "ja", "japanese" to "ja",
        "ko" to "ko", "kor" to "ko", "korean" to "ko",
        "zh" to "zh", "chi" to "zh", "zho" to "zh", "chinese" to "zh",
        "ru" to "ru", "rus" to "ru", "russian" to "ru",
        "ca" to "ca", "cat" to "ca", "catalan" to "ca", "català" to "ca",
        "eu" to "eu", "baq" to "eu", "eus" to "eu", "gl" to "gl", "glg" to "gl",
        "nl" to "nl", "dut" to "nl", "nld" to "nl", "pl" to "pl", "pol" to "pl",
        "sv" to "sv", "swe" to "sv", "tr" to "tr", "tur" to "tr", "ar" to "ar", "ara" to "ar",
    )
    private val names = mapOf(
        "es" to "Español", "es-419" to "Español latino", "en" to "English", "fr" to "Français",
        "de" to "Deutsch", "it" to "Italiano", "pt" to "Português", "pt-BR" to "Português (BR)",
        "ja" to "日本語", "ko" to "한국어", "zh" to "中文", "ru" to "Русский", "ca" to "Català",
        "eu" to "Euskara", "gl" to "Galego", "nl" to "Nederlands", "pl" to "Polski", "sv" to "Svenska",
        "tr" to "Türkçe", "ar" to "العربية",
    )

    fun normalize(code: String?): String? {
        if (code == null) return null
        val c = code.trim().lowercase()
        if (c.isEmpty() || c == "und" || c == "unknown") return null
        return map[c] ?: map[c.substringBefore('-')]
    }

    /** "ES", "EN", "LAT"... */
    fun short(code: String?): String {
        val n = normalize(code) ?: return code?.takeIf { it.isNotBlank() && it != "und" }?.uppercase()?.take(3) ?: "?"
        return if (n == "es-419") "LAT" else n.substringBefore('-').uppercase()
    }

    fun displayName(code: String?): String {
        val n = normalize(code) ?: return code?.takeIf { it.isNotBlank() && it != "und" } ?: "Desconocido"
        return names[n] ?: n
    }

    private val spanish = mapOf(
        "es" to "Español", "es-419" to "Español latino", "en" to "Inglés", "fr" to "Francés", "de" to "Alemán",
        "it" to "Italiano", "pt" to "Portugués", "pt-BR" to "Portugués (Brasil)", "ja" to "Japonés", "ko" to "Coreano",
        "zh" to "Chino", "ru" to "Ruso", "ca" to "Catalán", "eu" to "Euskera", "gl" to "Gallego", "nl" to "Neerlandés",
        "pl" to "Polaco", "sv" to "Sueco", "tr" to "Turco", "ar" to "Árabe",
    )

    /** Nombre en español, para los textos de la app ("Español · luego inglés"). */
    fun spanishName(code: String?): String = normalize(code)?.let { spanish[it] ?: displayName(it) } ?: "Desconocido"
}
