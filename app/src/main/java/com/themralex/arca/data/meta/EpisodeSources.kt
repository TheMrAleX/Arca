package com.themralex.arca.data.meta

import android.util.Log
import com.themralex.arca.data.model.Show
import com.themralex.arca.data.parse.NameParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Un episodio en el orden de emisión de una fuente alternativa. */
data class SourcedEpisode(
    val id: Long,
    val season: Int,
    val number: Int,
    val absolute: Int,
    val title: String?,
    val overview: String?,
    val airDate: String?,
    val runtimeMin: Int?,
)

data class EpisodeSourceMatch(
    val episodes: List<SourcedEpisode>,
    val structureUrl: String,
    val textUrl: String?,
) {
    val bySeasonNumber: Map<Pair<Int, Int>, SourcedEpisode> = episodes.associateBy { it.season to it.number }
    val label: String get() = if (textUrl != null) "Wikipedia en español + TVmaze" else "TVmaze"
}

/**
 * Busca otra ordenación solo cuando TMDB no cubre las temporadas de los archivos. TVmaze da
 * el orden de emisión; Wikipedia en español, cuando tiene una lista compatible, rellena los
 * títulos y las sinopsis traducidos.
 */
class EpisodeSources(
    tvmazeHttp: EpisodeHttpClient = UrlEpisodeHttpClient(),
    wikipediaHttp: EpisodeHttpClient = UrlEpisodeHttpClient(),
    private val log: (String, Throwable?) -> Unit = ::logEpisodeSource,
) {
    private val tvmaze = TvMaze(tvmazeHttp)
    private val wikipedia = WikipediaEs(wikipediaHttp, log)

    fun find(show: Show, query: String, year: Int?, lang: String, tmdbCounts: List<Pair<Int, Int>>): EpisodeSourceMatch? {
        val have = show.episodes.groupBy({ it.season }, { it.number })
        if (!needsAlternative(have, tmdbCounts)) return null
        val wanted = listOf(query, show.fileTitle, show.title).filter { it.isNotBlank() }.distinct()
        val hits = wanted.flatMap { tvmaze.search(it) }.distinctBy { it.id }
            .filter { hit -> titleFits(hit.title, wanted) && (year == null || hit.year == null || kotlin.math.abs(hit.year - year) <= 2) }
            .take(4)
        val tmdbScore = structureScore(have, tmdbCounts)
        val candidates = hits.mapNotNull { hit ->
            val episodes = runCatching { tvmaze.episodes(hit.id) }.getOrNull().orEmpty()
            val counts = counts(episodes)
            episodes.takeIf { it.isNotEmpty() && covers(have, counts) && structureScore(have, counts) > tmdbScore }
                ?.let { Triple(hit, it, structureScore(have, counts)) }
        }
        val best = candidates.sortedWith(
            compareByDescending<Triple<TvMaze.ShowHit, List<SourcedEpisode>, Int>> { it.third }
                .thenByDescending { hit -> wanted.any { NameParser.key(it) == NameParser.key(hit.first.title) } },
        ).firstOrNull() ?: return null

        var episodes = best.second
        var textUrl: String? = null
        if (lang == MetaDownloader.ES) {
            log("Looking up titles=${(wanted + best.first.title).distinct()}", null)
            val wiki = runCatching { wikipedia.episodes((wanted + best.first.title).distinct()) }
                .onFailure { log("Wikipedia lookup failed", it) }.getOrNull()
            if (wiki != null) {
                var titles = 0
                var overviews = 0
                episodes = episodes.map { e ->
                    // Conservar los huecos de Wikipedia: nunca desplazar los episodios siguientes.
                    val w = wiki.episodes.getOrNull(e.absolute - 1)
                    val title = w?.title?.takeIf { it.isNotBlank() }
                    val overview = w?.overview?.takeIf { it.isNotBlank() }
                    if (title != null) titles++
                    if (overview != null) overviews++
                    e.copy(title = title ?: e.title, overview = overview ?: e.overview)
                }
                if (titles + overviews > 0) textUrl = wiki.url
                log("Overlay parsed=${wiki.episodes.size} expected=${episodes.size} titles=$titles overviews=$overviews" +
                    if (textUrl == null) "; rejected: no usable fields at local positions" else "; accepted ${wiki.url}", null)
            } else log("Rejected: Wikipedia returned no episode list", null)
        }
        return EpisodeSourceMatch(episodes, best.first.url, textUrl)
    }

    companion object {
        fun needsAlternative(have: Map<Int, List<Int>>, tmdbCounts: List<Pair<Int, Int>>): Boolean =
            !covers(have, tmdbCounts)

        fun covers(have: Map<Int, List<Int>>, counts: List<Pair<Int, Int>>): Boolean {
            val available = counts.toMap()
            return have.all { (season, numbers) -> numbers.maxOrNull()?.let { (available[season] ?: 0) >= it } ?: true }
        }

        fun structureScore(have: Map<Int, List<Int>>, counts: List<Pair<Int, Int>>): Int {
            val available = counts.toMap()
            return have.entries.sumOf { (season, numbers) ->
                val max = numbers.maxOrNull() ?: 0
                when {
                    season !in available -> -6
                    available.getValue(season) < max -> -3
                    else -> 4
                }
            }
        }

        private fun counts(episodes: List<SourcedEpisode>): List<Pair<Int, Int>> =
            episodes.groupBy { it.season }.map { (season, eps) -> season to (eps.maxOfOrNull { it.number } ?: 0) }

        private fun titleFits(title: String, wanted: List<String>): Boolean {
            val t = NameParser.key(title)
            return wanted.any { q ->
                val k = NameParser.key(q)
                k == t || (k.length >= 4 && (k.contains(t) || t.contains(k)))
            }
        }
    }
}

private class TvMaze(private val http: EpisodeHttpClient) {
    data class ShowHit(val id: Long, val title: String, val year: Int?, val url: String)

    fun search(query: String): List<ShowHit> = get("/search/shows", mapOf("q" to query)).jsonArray.mapNotNull { row ->
        val show = row.jsonObject.obj("show") ?: return@mapNotNull null
        val id = show.long("id") ?: return@mapNotNull null
        ShowHit(id, show.str("name") ?: return@mapNotNull null, show.str("premiered").year(), show.str("url") ?: "$SITE/shows/$id")
    }

    fun episodes(showId: Long): List<SourcedEpisode> = get("/shows/$showId/episodes").jsonArray.mapIndexedNotNull { i, item ->
        val o = item.jsonObject
        val season = o.int("season") ?: return@mapIndexedNotNull null
        val number = o.int("number") ?: return@mapIndexedNotNull null
        SourcedEpisode(
            id = o.long("id") ?: 0, season = season, number = number, absolute = i + 1,
            title = o.str("name"), overview = plainHtml(o.str("summary")), airDate = o.str("airdate"),
            runtimeMin = o.int("runtime"),
        )
    }

    private fun get(path: String, params: Map<String, String> = emptyMap()): JsonElement = netJson.parseToJsonElement(http.get(API + path, params, "TVmaze"))

    companion object {
        private const val API = "https://api.tvmaze.com"
        private const val SITE = "https://www.tvmaze.com"
    }
}

data class WikiEpisode(val title: String?, val overview: String?)
data class WikiEpisodeList(val episodes: List<WikiEpisode>, val url: String)

private class WikipediaEs(
    private val http: EpisodeHttpClient,
    private val log: (String, Throwable?) -> Unit,
) {
    fun episodes(titles: List<String>): WikiEpisodeList? {
        val pages = titles.flatMap { title ->
            listOf(
                "Anexo:Episodios de $title", "Anexo:Lista de episodios de $title",
                "$title/Lista de episodios", "Lista de episodios de $title",
            )
        }.distinct().take(20)
        val root = netJson.parseToJsonElement(http.get(
            API,
            mapOf(
                "action" to "query", "prop" to "revisions", "rvprop" to "content", "rvslots" to "main",
                "titles" to pages.joinToString("|"), "redirects" to "1", "format" to "json", "formatversion" to "2",
            ),
            "Wikipedia",
        )).jsonObject
        root.obj("error")?.let { error ->
            throw IOException("Wikipedia API ${error.str("code")}: ${error.str("info")}")
        }
        val found = (root.obj("query")?.get("pages") as? JsonArray).orEmpty().mapNotNull { page ->
            val p = page.jsonObject
            val content = p.arr("revisions").firstOrNull()?.jsonObject?.obj("slots")?.obj("main")?.str("content")
            if (content == null) {
                log("Rejected page=${p.str("title")}: missing revision content", null)
                return@mapNotNull null
            }
            val parsed = WikipediaEpisodeParser.parse(content)
            log("Page=${p.str("title")} chars=${content.length} parsed=${parsed.size}", null)
            if (parsed.none { it.title != null || it.overview != null }) null else Triple(p.str("title") ?: return@mapNotNull null, parsed, content.length)
        }.maxByOrNull { it.second.size } ?: run { log("Rejected: no requested page contained episode text", null); return null }
        log("Selected page=${found.first}", null)
        return WikiEpisodeList(found.second, "https://es.wikipedia.org/wiki/" + encode(found.first).replace("+", "_"))
    }

    companion object { private const val API = "https://es.wikipedia.org/w/api.php" }
}

/** Parser deliberadamente pequeño para la plantilla {{Lista de episodios}} de Wikipedia. */
object WikipediaEpisodeParser {
    fun parse(wikitext: String): List<WikiEpisode> = templates(wikitext).map { block ->
        val fields = fields(block)
        val title = fields["titulo"]?.let(::cleanWiki)
        val overview = fields["resumenbreve"]?.let(::cleanWiki)
        WikiEpisode(title, overview)
    }

    private fun templates(text: String): List<String> {
        val start = Regex("\\{\\{\\s*Lista de episodios\\b", RegexOption.IGNORE_CASE)
        val out = ArrayList<String>()
        var from = 0
        while (true) {
            val m = start.find(text, from) ?: break
            var depth = 0
            var i = m.range.first
            while (i < text.length - 1) {
                when (text.substring(i, i + 2)) {
                    "{{" -> { depth++; i += 2; continue }
                    "}}" -> {
                        depth--; i += 2
                        if (depth == 0) { out += text.substring(m.range.first, i); break }
                        continue
                    }
                }
                i++
            }
            from = i.coerceAtLeast(m.range.last + 1)
        }
        return out
    }

    private fun fields(block: String): Map<String, String> {
        val marks = Regex("(?m)^\\s*\\|\\s*([^=\\n]+?)\\s*=").findAll(block).toList()
        return marks.mapIndexed { i, m ->
            val key = NameParser.key(m.groupValues[1]).replace(" ", "")
            val end = marks.getOrNull(i + 1)?.range?.first ?: block.lastIndex + 1
            key to block.substring(m.range.last + 1, end).trim().removeSuffix("}}").trim()
        }.toMap()
    }

    private fun cleanWiki(raw: String): String? {
        var s = raw.replace(Regex("(?s)<!--.*?-->"), " ").replace(Regex("(?is)<ref\\b.*?</ref>|<ref[^>]*/>"), " ")
        repeat(4) {
            s = s.replace(Regex("\\{\\{[^{}|]+\\|([^{}]*)\\}\\}")) { match -> match.groupValues[1].substringAfterLast('|') }
        }
        s = s.replace(Regex("\\[\\[[^\\]|]+\\|([^\\]]+)\\]\\]"), "$1").replace(Regex("\\[\\[([^\\]]+)\\]\\]"), "$1")
            .replace(Regex("(?s)<[^>]+>"), " ").replace("'''", "").replace("''", "")
            .replace("&nbsp;", " ").replace("&amp;", "&").replace("&quot;", "\"")
            .replace(Regex("\\s+"), " ").trim()
        return s.takeIf { it.isNotBlank() }
    }
}

private val netJson = Json { ignoreUnknownKeys = true }

/** Transporte inyectable: las pruebas usan las respuestas de las fuentes sin red. */
fun interface EpisodeHttpClient {
    fun get(base: String, params: Map<String, String>, source: String): String
}

private fun logEpisodeSource(message: String, error: Throwable?) {
    if (error == null) Log.d("EpisodeWiki", message) else Log.w("EpisodeWiki", message, error)
}

private class UrlEpisodeHttpClient : EpisodeHttpClient {
    override fun get(base: String, params: Map<String, String>, source: String): String {
        val query = params.entries.joinToString("&") { "${encode(it.key)}=${encode(it.value)}" }
        val c = URL(base + if (query.isEmpty()) "" else "?$query").openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 25_000
        c.setRequestProperty("Accept", "application/json")
        c.setRequestProperty("User-Agent", "Arca/0.2 Android metadata client")
        try {
            val code = c.responseCode
            logEpisodeSource("$source HTTP $code", null)
            if (code !in 200..299) throw IOException("$source HTTP $code")
            val body = c.inputStream.bufferedReader().use { it.readText() }
            logEpisodeSource("$source response chars=${body.length}", null)
            return body
        } finally {
            c.disconnect()
        }
    }
}

private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

private fun plainHtml(value: String?): String? = value?.replace(Regex("(?s)<[^>]+>"), " ")
    ?.replace("&amp;", "&")?.replace("&quot;", "\"")?.replace("&#39;", "'")
    ?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotBlank() }
