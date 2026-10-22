package com.themralex.arca.data.meta

import com.themralex.arca.data.db.MetaEntity
import com.themralex.arca.data.model.Episode
import com.themralex.arca.data.model.Show
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeSourcesTest {
    private val gx = mapOf(
        1 to (1..52).toList(), 2 to (1..52).toList(),
        3 to (1..52).toList(), 4 to (1..24).toList(),
    )

    @Test fun alternateStructureMustCoverLocalSeasons() {
        val tmdb = listOf(1 to 180)
        val tvmaze = listOf(1 to 52, 2 to 52, 3 to 52, 4 to 24)
        assertTrue(EpisodeSources.needsAlternative(gx, tmdb))
        assertTrue(EpisodeSources.covers(gx, tvmaze))
        assertTrue(EpisodeSources.structureScore(gx, tvmaze) > EpisodeSources.structureScore(gx, tmdb))
    }

    @Test fun goodTmdbStructureDoesNotTriggerFallback() {
        val counts = listOf(1 to 52, 2 to 52, 3 to 52, 4 to 24)
        assertFalse(EpisodeSources.needsAlternative(gx, counts))
    }

    @Test fun wikipediaEpisodeTemplatesBecomePlainText() {
        val source = """
            {{Lista de episodios
             |EpisodioNúmero=01
             |Título='''El próximo rey''' ([[Jaden Yuki|Jaden]] vs. Crowler)
             |ResumenBreve=Jaden recibe a [[Kuriboh Alado]] y llega a la academia.<ref>Fuente</ref>
            }}
            {{Lista de episodios
             |EpisodioNúmero=02
             |Título=Bienvenido a la Academia
             |ResumenBreve=Comienza el curso.
            }}
        """.trimIndent()
        val episodes = WikipediaEpisodeParser.parse(source)
        assertEquals(2, episodes.size)
        assertEquals("El próximo rey (Jaden vs. Crowler)", episodes[0].title)
        assertEquals("Jaden recibe a Kuriboh Alado y llega a la academia.", episodes[0].overview)
    }

    private fun gxWikitext() = javaClass.getResource("/wikipedia/yu-gi-oh-gx.wikitext")!!.readText()

    private fun show() = Show(
        id = 1, title = "Yu-Gi-Oh! GX", yearStart = 2004, yearEnd = 2008,
        plot = null, genres = emptyList(), posterUri = null, fanartUri = null, addedAt = 0,
        titleKey = "yu gi oh gx", fileTitle = "Yu-Gi-Oh! GX",
        episodes = gx.flatMap { (season, numbers) -> numbers.map { number ->
            Episode(
                id = (season * 100 + number).toLong(), showId = 1, season = season, number = number,
                numberEnd = null, title = null, addedAt = 0, folderId = 1, thumbPath = null,
                fileName = "$season-$number.mkv", size = 0, durationMs = 0, width = 0, height = 0,
                hdr = null, videoCodec = null, audio = emptyList(), subs = emptyList(), progress = null,
            )
        } },
    )

    private val tvmazeHttp = EpisodeHttpClient { base, _, _ ->
        if (base.endsWith("/search/shows")) {
            """[{"show":{"id":1,"name":"Yu-Gi-Oh! GX","premiered":"2004-10-06","url":"https://www.tvmaze.com/shows/1"}}]"""
        } else JsonArray(gx.flatMap { (season, numbers) -> numbers.map { number ->
            buildJsonObject {
                put("id", season * 100 + number)
                put("season", season)
                put("number", number)
                put("name", "English $season-$number")
                put("summary", "<p>English overview $season-$number</p>")
                put("airdate", "2004-10-06")
                put("runtime", 21)
            }
        } }).toString()
    }

    private fun wikipediaResponse(wikitext: String) = buildJsonObject {
        put("query", buildJsonObject {
            put("pages", JsonArray(listOf(
                buildJsonObject { put("title", "Missing page"); put("missing", true) },
                buildJsonObject {
                    put("title", "Anexo:Episodios de Yu-Gi-Oh! GX")
                    put("revisions", JsonArray(listOf(buildJsonObject {
                        put("slots", buildJsonObject {
                            put("main", buildJsonObject { put("content", wikitext) })
                        })
                    })))
                },
            )))
        })
    }.toString()

    private fun find(wikipediaHttp: EpisodeHttpClient, log: (String, Throwable?) -> Unit = { _, _ -> }) =
        EpisodeSources(tvmazeHttp, wikipediaHttp, log).find(show(), show().title, 2004, MetaDownloader.ES, listOf(1 to 180))!!

    @Test fun realGxWikitextHas180EpisodesIncludingSeasonThreeEpisodeSix() {
        val episodes = WikipediaEpisodeParser.parse(gxWikitext())
        assertEquals(180, episodes.size)
        assertEquals("Instinto Primitivo (Hassleberry vs Jim)", episodes[109].title)
        assertTrue(episodes[109].overview!!.startsWith("El grupo de Jaden se une con Jim Crocodile Cook"))
    }

    @Test fun injectedHttpAppliesRealWikitextAndKeepsTmdbAbsoluteMapping() {
        val result = find(EpisodeHttpClient { base, params, source ->
            assertEquals("https://es.wikipedia.org/w/api.php", base)
            assertEquals("Wikipedia", source)
            assertTrue(params.getValue("titles").contains("Anexo:Episodios de Yu-Gi-Oh! GX"))
            wikipediaResponse(gxWikitext())
        })
        assertEquals(180, result.episodes.size)
        assertNotNull(result.textUrl)
        assertEquals("Wikipedia en español + TVmaze", result.label)
        val episode = result.bySeasonNumber.getValue(3 to 6)
        assertEquals(110, episode.absolute)
        assertEquals(1 to 110, Absolute.map(episode.absolute, Absolute.ranges(listOf(1 to 180))))
        assertEquals("Instinto Primitivo (Hassleberry vs Jim)", episode.title)
        assertTrue(episode.overview!!.startsWith("El grupo de Jaden"))
        assertEquals(306L, episode.id)
        assertEquals(21, episode.runtimeMin)
    }

    @Test fun partialWikipediaFillsEachFieldWithoutDroppingOrShiftingEmptyEpisodes() {
        val partial = """
            {{Lista de episodios
             |Título=Solo título
             |ResumenBreve=
            }}
            {{Lista de episodios
             |Título=
             |ResumenBreve=
            }}
            {{Lista de episodios
             |Título=
             |ResumenBreve=Solo sinopsis
            }}
        """.trimIndent()
        val result = find(EpisodeHttpClient { _, _, _ -> wikipediaResponse(partial) })
        assertNotNull(result.textUrl) // Aceptar los campos disponibles aunque no alcancen el 80 %.
        assertEquals(180, result.episodes.size)
        assertEquals("Solo título", result.episodes[0].title)
        assertEquals("English overview 1-1", result.episodes[0].overview)
        assertEquals("English 1-2", result.episodes[1].title)
        assertEquals("English overview 1-2", result.episodes[1].overview)
        assertEquals("English 1-3", result.episodes[2].title)
        assertEquals("Solo sinopsis", result.episodes[2].overview)
        assertEquals("English overview 1-4", result.episodes[3].overview)
    }

    @Test fun httpAndApiFailuresAreLoggedAndKeepTvmaze() {
        for (http in listOf(
            EpisodeHttpClient { _, _, _ -> throw IOException("Wikipedia HTTP 503") },
            EpisodeHttpClient { _, _, _ -> """{"error":{"code":"maxlag","info":"Try later"}}""" },
        )) {
            val errors = mutableListOf<Throwable>()
            val result = find(http) { _, error -> if (error != null) errors += error }
            assertNull(result.textUrl)
            assertEquals("TVmaze", result.label)
            assertEquals("English 3-6", result.bySeasonNumber.getValue(3 to 6).title)
            assertEquals(1, errors.size)
            assertTrue(errors.single() is IOException)
        }
    }

    @Test fun emptyWikipediaIsRejectedWithReason() {
        val messages = mutableListOf<String>()
        val result = find(EpisodeHttpClient { _, _, _ -> wikipediaResponse("{{Lista de episodios\n|Título=\n}}") }) {
            message, _ -> messages += message
        }
        assertNull(result.textUrl)
        assertTrue(messages.any { it.contains("Rejected: no requested page contained episode text") })
    }

    @Test fun nestedTemplatesAndLinksAreCleanedWithLiteralClosingDelimiters() {
        val parsed = WikipediaEpisodeParser.parse("""
            {{Lista de episodios
             |Título={{lang|es|Un [[duelo]]}} con [[Jaden Yuki|Jaden]]
             |ResumenBreve=Un duelo.<ref name="a"/>
            }}
        """.trimIndent()).single()
        assertEquals("Un duelo con Jaden", parsed.title)
        assertEquals("Un duelo.", parsed.overview)
    }

    @Test fun detailModelReadsSavedSpanishFieldsFromLocalEpisodeKey() {
        val show = show()
        val spanish = WikipediaEpisodeParser.parse(gxWikitext())[109]
        val model = show.withMeta(mapOf(
            show.episodeKey(3, 6) to MetaEntity(
                key = show.episodeKey(3, 6), lang = MetaDownloader.ES,
                title = spanish.title, overview = spanish.overview,
            ),
        ))
        val episode = model.episodes.single { it.season == 3 && it.number == 6 }
        assertEquals(spanish.title, episode.displayTitle)
        assertEquals(spanish.overview, episode.plot)
    }

}
