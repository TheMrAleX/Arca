package com.movieplay.data.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NameParserTest {

    private fun ep(name: String, dirs: List<String> = emptyList(), kind: FolderKind = FolderKind.SERIES, root: String? = "Series", rule: CompactReading? = null) =
        NameParser.parse(name, dirs, kind, root, rule)

    private fun movie(name: String, dirs: List<String> = emptyList()) =
        NameParser.parse(name, dirs, FolderKind.MOVIES, "Películas")

    private fun assertEp(r: ParseResult, title: String?, season: Int, episode: Int, minConf: Int = 80) {
        assertEquals("kind de $r", ParsedKind.EPISODE, r.kind)
        if (title != null) assertEquals("título de $r", title, r.title)
        assertEquals("temporada de $r", season, r.season)
        assertEquals("episodio de $r", episode, r.episode)
        assertTrue("confianza ${r.confidence} < $minConf en $r", r.confidence >= minConf)
    }

    @Test fun sxxeyy() {
        assertEp(ep("Astillas.de.Cristal.S02E04.1080p.mkv"), "Astillas de Cristal", 2, 4)
        assertEp(ep("astillas de cristal s02e05 720p WEB-DL x264-GRP.mkv"), "astillas de cristal", 2, 5)
        assertEp(ep("Puerto.Norte.S01E09.2160p.mkv"), "Puerto Norte", 1, 9)
        assertEp(ep("Serie S1 E2.mp4"), "Serie", 1, 2)
        assertEp(ep("Serie.S01.E02.mkv"), "Serie", 1, 2)
    }

    @Test fun multiEpisode() {
        val r = ep("Serie.S01E01E02.mkv")
        assertEp(r, "Serie", 1, 1)
        assertEquals(2, r.episodeEnd)
    }

    @Test fun nxnn() {
        val r = ep("Puerto Norte - 2x07 - final.mkv")
        assertEp(r, "Puerto Norte", 2, 7)
        assertEquals("final", r.episodeTitle)
        assertEp(ep("La casa 1x02.avi"), "La casa", 1, 2)
    }

    @Test fun resolutionIsNotEpisode() {
        val r = ep("Pelicula 1920x1080.mkv", kind = FolderKind.AUTO)
        assertTrue(r.kind != ParsedKind.EPISODE || r.season != 20)
    }

    @Test fun spanishTemporadaCapitulo() {
        assertEp(ep("Serie Temporada 1 Capitulo 2.mkv"), "Serie", 1, 2)
        assertEp(ep("Serie - Temporada 3 - Capítulo 10.mp4"), "Serie", 3, 10)
    }

    @Test fun capCompactInBrackets() {
        val r = ep("La Serie [HDTV 720p][Cap.102][AC3 5.1 Castellano].mkv")
        assertEquals(ParsedKind.EPISODE, r.kind)
        assertEquals("La Serie", r.title)
        assertEquals(1, r.season)
        assertEquals(2, r.episode)
    }

    @Test fun compactIsAmbiguous() {
        val r = ep("La.Serie.X.S101.1080p.x264-GRP.mkv")
        assertEquals(ParsedKind.EPISODE, r.kind)
        assertEquals("La Serie X", r.title)
        assertEquals(1, r.season)
        assertEquals(1, r.episode)
        assertEquals(10, r.altSeason)
        assertEquals(1, r.altEpisode)
        assertEquals("S101", r.compactToken)
        assertTrue(r.confidence < 80)
        assertTrue(r.reason!!.contains("T1·E01"))
    }

    @Test fun compactWithZeroEpisodeIsNotAmbiguous() {
        val r = ep("La.Serie.X.S110.mkv")
        assertEquals(1, r.season)
        assertEquals(10, r.episode)
        assertTrue(r.confidence >= 80)
    }

    @Test fun compactRule() {
        assertEp(ep("La.Serie.X.S101.mkv", rule = CompactReading.SEE), "La Serie X", 1, 1, 100)
        assertEp(ep("La.Serie.X.S101.mkv", rule = CompactReading.SSE), "La Serie X", 10, 1, 100)
    }

    @Test fun compactWithSeasonFolder() {
        assertEp(ep("La.Serie.X.S103.mkv", listOf("La Serie X", "Temporada 1")), "La Serie X", 1, 3, 90)
    }

    @Test fun compactFourDigits() {
        assertEp(ep("Serie.S1012.mkv"), "Serie", 10, 12)
    }

    @Test fun resolveGroup() {
        assertEquals(CompactReading.SEE, NameParser.resolveCompactGroup(listOf(101, 102, 103, 104)))
        assertEquals(CompactReading.SEE, NameParser.resolveCompactGroup(listOf(101, 110)))
        assertNull(NameParser.resolveCompactGroup(listOf(101)))
    }

    @Test fun folderGivesContext() {
        assertEp(ep("cap 7.avi", listOf("Puerto Norte", "Temporada 1")), "Puerto Norte", 1, 7)
        assertEp(ep("07.mkv", listOf("Puerto Norte (2023)", "Season 02")), "Puerto Norte", 2, 7)
        assertEp(ep("E03.mkv", listOf("Astillas de Cristal", "T2")), "Astillas de Cristal", 2, 3)
        assertEp(ep("05 - El invitado.mkv", listOf("Astillas", "Temporada 2")), "Astillas", 2, 5, 75)
    }

    @Test fun folderShowTitleWinsOverDirtyFileTitle() {
        assertEp(ep("astillas.de.cristal.s02e04.mkv", listOf("Astillas de Cristal")), "Astillas de Cristal", 2, 4)
    }

    @Test fun capWithoutSeasonIsUnidentified() {
        val r = ep("cap 7 final temporada.avi")
        assertTrue(r.kind != ParsedKind.EPISODE || r.confidence < 80)
    }

    @Test fun movieInSeriesFolderLooksLikeMovie() {
        val r = ep("el.faro.sin.identificar.2021.mkv")
        assertEquals(ParsedKind.UNKNOWN, r.kind)
        assertEquals(2021, r.yearHint)
        assertTrue(r.reason!!.contains("2021"))
    }

    @Test fun samplesIgnored() {
        assertEquals(ParsedKind.IGNORED, ep("sample-astillas.mkv").kind)
        assertEquals(ParsedKind.IGNORED, ep("Serie.S01E01.mkv", listOf("Serie", "Extras")).kind)
        assertEquals(ParsedKind.IGNORED, ep(".oculto.mkv").kind)
    }

    @Test fun movies() {
        val a = movie("El.Ultimo.Faro.2024.2160p.mkv")
        assertEquals("El Ultimo Faro", a.title); assertEquals(2024, a.year)
        val b = movie("Mad Max (2015) [1080p].mkv")
        assertEquals("Mad Max", b.title); assertEquals(2015, b.year)
        val c = movie("1917.2019.1080p.BluRay.x264.mkv")
        assertEquals("1917", c.title); assertEquals(2019, c.year)
        val d = movie("2001.A.Space.Odyssey.1968.mkv")
        assertEquals("2001 A Space Odyssey", d.title); assertEquals(1968, d.year)
        val e = movie("Cast.Away.2000.mkv")
        assertEquals("Cast Away", e.title)
        val f = movie("Invierno.en.Marte.2023.2160p.AV1.10bit.mkv")
        assertEquals("Invierno en Marte", f.title); assertEquals(2023, f.year)
        val g = movie("Dos Trenes.mp4")
        assertEquals("Dos Trenes", g.title); assertNull(g.year)
        val h = movie("movie.mkv", listOf("Noche de Neón (2023)"))
        assertEquals("Noche de Neón", h.title); assertEquals(2023, h.year)
        val i = movie("Charlotte's Web 1080p BluRay.mkv")
        assertEquals("Charlotte's Web", i.title)
        val j = movie("Pelicula.2019.Castellano.DUAL.mkv")
        assertEquals("Pelicula", j.title); assertEquals(2019, j.year)
    }

    @Test fun autoFolder() {
        assertEp(ep("Serie.S01E02.mkv", kind = FolderKind.AUTO, root = "Descargas"), "Serie", 1, 2)
        val m = ep("Pelicula.2020.1080p.mkv", kind = FolderKind.AUTO, root = "Descargas")
        assertEquals(ParsedKind.MOVIE, m.kind); assertEquals("Pelicula", m.title)
    }

    @Test fun seasonDirs() {
        assertEquals(1, NameParser.seasonFromDir("Temporada 1"))
        assertEquals(2, NameParser.seasonFromDir("Season 02"))
        assertEquals(3, NameParser.seasonFromDir("S3"))
        assertEquals(0, NameParser.seasonFromDir("Specials"))
        assertNull(NameParser.seasonFromDir("Puerto Norte"))
    }

    @Test fun subtitles() {
        assertEquals("es" to false, NameParser.subtitleInfo("Astillas.de.Cristal.S02E04.es.srt", "Astillas.de.Cristal.S02E04"))
        assertEquals("en" to true, NameParser.subtitleInfo("Film.eng.forced.srt", "Film"))
        assertEquals(null to false, NameParser.subtitleInfo("Film.srt", "Film"))
        assertNull(NameParser.subtitleInfo("Other.srt", "Film"))
    }

    @Test fun keys() {
        assertEquals("el ultimo faro", NameParser.key("El Último Faro"))
        assertEquals("cartografia del silencio", NameParser.key("Cartografía del Silencio!"))
    }

    @Test fun numberedSeasonDirsUnderShowRoot() {
        // Carpeta vigilada = la serie; temporadas en "1", "2"...; archivos "1x01.mkv".
        val r = NameParser.parse("2x05.mkv", listOf("2"), FolderKind.SERIES, rootName = "La Leyenda de Aang")
        assertEquals(ParsedKind.EPISODE, r.kind)
        assertEquals("La Leyenda de Aang", r.title)
        assertEquals(2, r.season)
        assertEquals(5, r.episode)
        assertTrue(r.confidence >= 80)
        val b = NameParser.parse("07.mkv", listOf("Avatar", "Libro 3 - Fuego"), FolderKind.SERIES)
        assertEquals("Avatar", b.title)
        assertEquals(3, b.season)
        assertEquals(7, b.episode)
        assertEquals(1, NameParser.seasonFromDir("1"))
        assertEquals(2, NameParser.seasonFromDir("Vol. 2"))
        assertNull(NameParser.seasonFromDir("1917"))
    }

    @Test fun absoluteNumberingAcrossSeasonFolders() {
        // Carpeta 1 con 1..30 y carpeta 2 con 31..60: la 2 empieza en el 31 → desfase 30, seguro.
        val refs = (1..30).map { NameParser.EpRef("aang", 1, it, true) } + (31..60).map { NameParser.EpRef("aang", 2, it, true) } +
            (61..81).map { NameParser.EpRef("aang", 3, it, true) }
        val off = NameParser.absoluteOffsets(refs)
        assertEquals(NameParser.Renumber(30, sure = true), off["aang" to 2])
        assertEquals(NameParser.Renumber(60, sure = true), off["aang" to 3])
        assertNull(off["aang" to 1])
        // Sin la temporada 1 delante: se propone como duda.
        val alone = NameParser.absoluteOffsets((31..60).map { NameParser.EpRef("x", 2, it, true) })
        assertEquals(NameParser.Renumber(30, sure = false), alone["x" to 2])
        // Un S02E05..E10 normal (temporada en el nombre) no se toca.
        assertTrue(NameParser.absoluteOffsets((5..10).map { NameParser.EpRef("y", 2, it, false) }).isEmpty())
        // Temporadas que empiezan en 1 tampoco.
        assertTrue(NameParser.absoluteOffsets((1..10).map { NameParser.EpRef("z", 2, it, true) }).isEmpty())
    }

    @Test fun rawEpisodeAndSeasonFromFolder() {
        val r = NameParser.parse("31.mkv", listOf("2"), FolderKind.SERIES, rootName = "Aang")
        assertEquals(31, r.rawEpisode)
        assertTrue(r.seasonFromFolder)
        val s = NameParser.parse("Aang.S02E31.mkv", emptyList(), FolderKind.SERIES)
        assertTrue(!s.seasonFromFolder)
    }

    @Test fun numberHintAndDirRule() {
        assertEquals(31, NameParser.numberHint("Aang 31.mkv"))
        assertEquals(7, NameParser.numberHint("cap 7 final temporada.avi"))
        assertEquals(12, NameParser.numberHint("Avatar - 12 - El asedio 1080p x264.mkv"))
        val rule = NameParser.DirRule(2, 30, "La Leyenda de Aang")
        assertEquals(rule, NameParser.DirRule.decode(rule.encode()))
        assertEquals(NameParser.DirRule(1, 0, "A|B"), NameParser.DirRule.decode("1|0|A|B"))
    }
}
