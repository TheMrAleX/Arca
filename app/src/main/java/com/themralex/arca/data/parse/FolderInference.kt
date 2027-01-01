package com.themralex.arca.data.parse

/**
 * Inferencia por conjunto de hermanos: agrupa los archivos de una carpeta por la parte
 * constante del nombre y lee el número que cambia. Kotlin puro y determinista.
 *
 * [HIGH] se aplica solo, [MEDIUM] se propone en Revisar. Los vetos son estructurales: sin
 * temporada conocida no se llega a HIGH salvo en una tirada larga de la carpeta de la serie.
 */
object FolderInference {

    const val HIGH = 86
    const val MEDIUM = 70

    /** Con menos episodios, una serie a medio bajar no se distingue de una saga de películas. */
    const val LONG_RUN = 13

    private const val RULE_PREFIX = "grp:"

    data class Video(val id: String, val name: String, val dirs: List<String>) {
        val parent: String get() = dirs.joinToString("/")
    }

    /** Regla confirmada: los archivos de [dirId] cuyo grupo es [group] siguen [rule]. */
    data class GroupRule(val dirId: String, val group: String, val rule: NameParser.DirRule)

    fun rulePattern(dirId: String, group: String) = "$RULE_PREFIX$dirId|$group"

    /** (id de carpeta, grupo) de un patrón de regla, o null si no es de grupo. */
    fun parsePattern(pattern: String): Pair<String, String>? {
        if (!pattern.startsWith(RULE_PREFIX)) return null
        val body = pattern.removePrefix(RULE_PREFIX)
        val i = body.lastIndexOf('|')
        return if (i < 0) null else body.substring(0, i) to body.substring(i + 1)
    }

    private val reBrackets = Regex("\\[[^\\]]*]|\\([^)]*\\)")
    private val reTech = Regex(
        "(?i)(?<![\\p{L}\\p{N}])(\\d{3,4}[pi]|[48]k|x ?26[45]|h[ .]?26[45]|hevc|av1|avc|vp9|10 ?bit|8bit|" +
            "(?:ddp?\\+?|dts|aac|e?ac3)? ?[257]\\.[01]|ddp|dts|e?ac3|aac2?|web-?dl|webrip|bluray|bdrip|hdtv|dvdrip|" +
            "latino|lat|castellano|cast|dual|vose|sub|subs|esp|eng|(?:19|20)\\d\\d)(?![\\p{L}\\p{N}])"
    )
    private val reVersion = Regex("(?i)(?<=\\d)v\\d(?!\\d)")
    private val reNumber = Regex("(?<!\\d)\\d{1,3}(?!\\d)")
    private val reSpecial = Regex("(?i)(?<![\\p{L}])(ova|oav|ona|special|especial)(?![\\p{L}])")
    private val reSpaces = Regex("\\s+")
    private val episodeWords = setOf("e", "ep", "eps", "episode", "episodio", "cap", "capitulo", "chapter")

    /** Nombre troceado: texto constante, número variable y cómo venía marcado. */
    private data class Slot(val prefix: String, val number: Int, val dash: Boolean, val special: Boolean)

    private fun slot(name: String): Slot? {
        var n = NameParser.normalizeSeparators(NameParser.baseName(name).replace(reBrackets, " "))
        n = reVersion.replace(reTech.replace(n, " "), "").replace(reSpaces, " ").trim()
        val all = reNumber.findAll(n).toList()
        if (all.isEmpty()) return null
        // Número delante; si no, el último tras un guion; si no, el último.
        val m = all.first().takeIf { it.range.first == 0 }
            ?: all.lastOrNull { n.substring(0, it.range.first).trimEnd().endsWith("-") }
            ?: all.last()
        val before = n.substring(0, m.range.first).trimEnd()
        val special = reSpecial.containsMatchIn(before)
        val prefix = before.replace(reSpecial, " ").trim(' ', '-', '#', '.')
        return Slot(prefix, m.value.toInt(), before.endsWith("-"), special)
    }

    /** ¿El texto es un nombre de serie, y no "c", "cap" o "Episodio"? */
    private fun isTitle(prefix: String): Boolean {
        val k = NameParser.key(prefix)
        return k.count { it.isLetter() } >= 3 && k !in episodeWords
    }

    private data class Show(val title: String?, val season: Int?)

    private fun showOf(dirs: List<String>, rootName: String): Show {
        val i = dirs.indexOfLast { NameParser.seasonFromDir(it) != null }
        val dir = when {
            i > 0 -> dirs[i - 1]
            i == 0 -> rootName
            else -> dirs.lastOrNull() ?: rootName
        }
        val title = dir.takeUnless { NameParser.isGenericDir(it) }?.let { NameParser.titleFromDir(it).first }
            ?.takeIf { it.isNotBlank() && !NameParser.looksNumeric(it) }
        return Show(title, if (i >= 0) NameParser.seasonFromDir(dirs[i]) else null)
    }

    private fun groupOf(s: Slot, show: Show): String {
        val k = NameParser.key(s.prefix)
        val base = if (show.title != null && k == NameParser.key(show.title)) "" else k
        return if (s.special) "$base#sp" else base
    }

    /** Grupo al que pertenece un archivo dentro de su carpeta; null si no lleva número. */
    fun groupKey(name: String, dirs: List<String>, rootName: String): String? =
        slot(name)?.let { groupOf(it, showOf(dirs, rootName)) }

    /** Lo que ya se lee sin mirar a los hermanos. */
    private fun settled(p: ParseResult): Boolean {
        if (p.kind == ParsedKind.IGNORED) return true
        if (p.kind == ParsedKind.MOVIE) return p.year != null || p.yearHint != null
        if (p.kind == ParsedKind.UNKNOWN) return p.yearHint != null
        val bareNumber = p.compactNumber != null && p.compactToken == p.compactNumber.toString()
        if (p.compactToken != null && !bareNumber) return true
        return p.confidence >= 80 && (!bareNumber || p.seasonFromFolder)
    }

    /**
     * @param files nombre y lectura individual de los vídeos de UNA carpeta.
     * @return por posición en [files], solo las lecturas que cambian.
     */
    fun infer(files: List<Pair<String, ParseResult>>, dirs: List<String>, rootName: String): Map<Int, ParseResult> {
        val show = showOf(dirs, rootName)
        val open = files.indices.filter { !settled(files[it].second) }
            .mapNotNull { i -> slot(files[i].first)?.let { i to it } }
        val out = HashMap<Int, ParseResult>()
        for ((group, items) in open.groupBy { groupOf(it.second, show) }.toSortedMap()) {
            val slots = items.map { it.second }
            val numbers = slots.map { it.number }.distinct().sorted()
            val prefix = slots.map { it.prefix }.filter { isTitle(it) }.minOrNull()
            val sameAsFolder = group.removeSuffix("#sp").isEmpty()
            val title = if (prefix != null && !sameAsFolder) prefix else show.title
            val special = group.endsWith("#sp")
            val season = if (special) 0 else show.season

            // "Saw 1", "Saw 2" en una carpeta cualquiera: nada dice que sean episodios.
            val bare = slots.all { it.prefix.isEmpty() }
            val namesFolder = show.title != null && slots.all { NameParser.key(it.prefix) == NameParser.key(show.title) }
            val shortMarker = prefix == null && numbers.size >= 2
            val eligible = season != null || slots.any { it.dash } || namesFolder || shortMarker
            if (title == null || !eligible) continue

            // 101, 102… que empiezan en x01: temporada + episodio compactos.
            val hundred = numbers.first() / 100
            val compact = bare && season == null && numbers.size >= 2 && hundred > 0 &&
                numbers.first() % 100 == 1 && numbers.all { it / 100 == hundred }

            // Marcadores tipo "c24" no bastan: solo nombres pelados o con el título de la carpeta.
            val plain = slots.all { it.prefix.isEmpty() || (show.title != null && NameParser.key(it.prefix) == NameParser.key(show.title)) }
            val longRun = plain && !compact && show.title != null && numbers.size >= LONG_RUN &&
                NameParser.isPlainNumbering(slots.map { it.number })
            val high = (show.season != null && sameAsFolder && !special) || longRun

            val signals = listOfNotNull(
                if (title == show.title) "Nombre de la carpeta" else "Nombre repetido en los archivos",
                "${numbers.size} ${if (numbers.size == 1) "número" else "números"} (${numbers.first()}–${numbers.last()})",
                if (season == null) "temporada supuesta" else null,
                if (compact) "leo ${numbers.first()} como T$hundred·E01" else null,
            ).joinToString(" · ")

            for ((i, s) in items) {
                out[i] = files[i].second.copy(
                    kind = ParsedKind.EPISODE, title = title, year = null,
                    season = season ?: if (compact) hundred else 1,
                    episode = if (compact) s.number % 100 else s.number, episodeEnd = null, episodeTitle = null,
                    confidence = if (high) HIGH else MEDIUM, reason = signals,
                    compactToken = null, compactNumber = null, altSeason = null, altEpisode = null,
                    rawEpisode = s.number, seasonFromFolder = show.season != null,
                )
            }
        }
        return out
    }

    /** Una regla de carpeta no se traga archivos que dicen ser de otra cosa. */
    private fun belongs(name: String, ruleTitle: String, dirs: List<String>, rootName: String): Boolean {
        val prefix = slot(name)?.prefix?.takeIf { isTitle(it) } ?: return true
        val known = NameParser.key("$ruleTitle ${showOf(dirs, rootName).title.orEmpty()}").split(' ').toSet()
        return NameParser.key(prefix).split(' ').any { it.length >= 3 && it in known }
    }

    /**
     * Todo el reconocimiento de una carpeta vigilada: lectura por nombre, hermanos, desfase entre
     * temporadas y, por encima, las reglas que confirmaste. No depende del orden de [videos].
     *
     * @param dirIdOf id de documento de la carpeta de cada vídeo (con el que se guardan las reglas).
     */
    fun resolve(
        videos: List<Video>,
        kind: FolderKind,
        rootName: String,
        compactRule: CompactReading? = null,
        ignoreSamples: Boolean = true,
        dirRules: Map<String, NameParser.DirRule> = emptyMap(),
        groupRules: List<GroupRule> = emptyList(),
        dirIdOf: (Video) -> String = { it.parent },
    ): Map<String, ParseResult> {
        val sorted = videos.sortedBy { "${it.parent}/${it.name}\u0000${it.id}" }
        val parsed = sorted.map { NameParser.parse(it.name, it.dirs, kind, rootName, compactRule, ignoreSamples) }.toMutableList()
        val byDir = sorted.indices.groupBy { sorted[it].parent }

        if (kind != FolderKind.MOVIES) {
            // Compactos con prefijo (S101, Cap.102): los decide el conjunto.
            if (compactRule == null) for (items in byDir.values) {
                val compacts = items.filter { i -> parsed[i].compactNumber?.let { it < 1000 } == true }
                for (group in compacts.groupBy { NameParser.key(parsed[it].title ?: "") }.values) {
                    val reading = NameParser.resolveCompactGroup(group.map { parsed[it].compactNumber!! }) ?: continue
                    for (i in group.filter { parsed[it].altSeason != null }) {
                        val n = parsed[i].compactNumber!!
                        val see = reading == CompactReading.SEE
                        parsed[i] = parsed[i].copy(
                            season = if (see) n / 100 else n / 10, episode = if (see) n % 100 else n % 10,
                            confidence = 88, reason = null, altSeason = null, altEpisode = null,
                        )
                    }
                }
            }
            for (items in byDir.values) {
                val fixes = infer(items.map { sorted[it].name to parsed[it] }, sorted[items.first()].dirs, rootName)
                for ((i, fixed) in fixes) parsed[items[i]] = fixed
            }
        }

        // Numeración seguida entre temporadas.
        val offsets = NameParser.absoluteOffsets(parsed.mapNotNull { p ->
            if (p.kind == ParsedKind.EPISODE && p.title != null && p.season != null && p.episode != null)
                NameParser.EpRef(NameParser.key(p.title), p.season, p.episode, p.seasonFromFolder) else null
        })
        for (i in parsed.indices) {
            val p = parsed[i]
            if (p.kind != ParsedKind.EPISODE || p.title == null || p.season == null || p.episode == null) continue
            val r = offsets[NameParser.key(p.title) to p.season] ?: continue
            val e = p.episode - r.offset
            parsed[i] = p.copy(
                episode = e, episodeEnd = p.episodeEnd?.minus(r.offset), rawEpisode = p.episode,
                confidence = if (r.sure) maxOf(p.confidence, 88) else minOf(p.confidence, 65),
                reason = if (r.sure) null else "numeración seguida: ¿el ${p.episode} es T${p.season}·E%02d?".format(e),
            )
        }

        // Lo que confirmaste manda.
        val byGroup = groupRules.associateBy { it.dirId to it.group }
        for (i in parsed.indices) {
            val v = sorted[i]
            val p = parsed[i]
            if (p.kind == ParsedKind.IGNORED) continue
            val dirId = dirIdOf(v)
            val s = slot(v.name)
            val grouped = s?.let { byGroup[dirId to groupOf(it, showOf(v.dirs, rootName))]?.rule }
            val rule = grouped ?: dirRules[dirId]?.takeIf { belongs(v.name, it.title, v.dirs, rootName) } ?: continue
            val raw = (if (grouped != null) s.number else p.rawEpisode ?: p.episode ?: NameParser.numberHint(v.name)) ?: continue
            val e = raw - rule.offset
            if (e < 0) continue
            parsed[i] = p.copy(
                kind = ParsedKind.EPISODE, title = rule.title, season = rule.season, episode = e, episodeEnd = null,
                rawEpisode = raw, confidence = 100, reason = null, altSeason = null, altEpisode = null,
            )
        }
        return sorted.indices.associate { sorted[it].id to parsed[it] }
    }
}
