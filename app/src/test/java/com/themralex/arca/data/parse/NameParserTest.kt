package com.themralex.arca.data.parse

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

    @Test fun plainNumbersOfAnimeFolder() {
        // Carpeta con los capítulos numerados de corrido, con y sin nombre delante.
        assertEquals(70, NameParser.plainNumber("70.mp4"))
        assertEquals(112, NameParser.plainNumber("112.mp4"))
        assertEquals(100, NameParser.plainNumber("InuYasha - 100 Latino.mp4"))
        assertEquals(98, NameParser.plainNumber("InuYasha - 98 Latino.mp4"))
        assertEquals(7, NameParser.plainNumber("07 - El invitado.mkv"))
        // Lo que ya se reconoce bien no se toca.
        assertNull(NameParser.plainNumber("Serie.S01E02.mkv"))
        assertNull(NameParser.plainNumber("La casa 1x02.avi"))
        assertNull(NameParser.plainNumber("La Serie [HDTV 720p][Cap.102].mkv"))
        assertNull(NameParser.plainNumber("Serie Temporada 1 Capitulo 2.mkv"))
        assertNull(NameParser.plainNumber("Interestelar (2014) 1080p.mkv"))
    }

    @Test fun plainNumberingNeedsAConsecutiveRun() {
        assertTrue(NameParser.isPlainNumbering((70..126).toList() + (133..138).toList()))
        assertTrue(NameParser.isPlainNumbering(listOf(1, 2, 3, 4, 5)))
        assertTrue(!NameParser.isPlainNumbering(listOf(3, 7)))
        assertTrue(!NameParser.isPlainNumbering(listOf(1, 50, 200)))
        assertTrue(!NameParser.isPlainNumbering(listOf(2, 2, 2, 3)))
    }

    @Test fun hundredIsNotEpisodeZero() {
        // "100" no puede ser T1·E00 ni T10·E0: es el episodio 100.
        val dash = ep("InuYasha - 100 Latino.mp4")
        assertEquals(100, dash.episode)
        val cap = ep("La Serie [HDTV 720p][Cap.100].mkv")
        assertEquals(100, cap.episode)
        // Y los compactos de siempre siguen igual.
        assertEp(ep("La Serie [HDTV 720p][Cap.102].mkv"), "La Serie", 1, 2, minConf = 70)
        assertEp(ep("La Serie [HDTV 720p][Cap.110].mkv"), "La Serie", 1, 10, minConf = 70)
    }

    @Test fun inuyashaFolderIsOneRunOfEpisodes() {
        // Carpeta real: unos capítulos se llaman solo con su número y otros llevan el nombre delante.
        val names = ((70..97) + (112..126) + (133..138)).map { "$it.mp4" } +
            (98..111).map { "InuYasha - $it Latino.mp4" }
        val parsed = names.map { it to NameParser.parse(it, listOf("InuYasha"), FolderKind.SERIES, "Series") }
        val fixes = NameParser.plainNumberingFixes(parsed, "InuYasha", "Series")
        assertEquals(names.size, fixes.size)
        for ((i, r) in fixes) {
            assertEquals(ParsedKind.EPISODE, r.kind)
            assertEquals("InuYasha", r.title)
            assertEquals(1, r.season)
            assertEquals(NameParser.plainNumber(names[i]), r.episode)
            assertTrue("confianza ${r.confidence} en ${names[i]}", r.confidence >= 80)
        }
        val byName = fixes.mapKeys { names[it.key] }
        assertEquals(70, byName["70.mp4"]!!.episode)
        assertEquals(112, byName["112.mp4"]!!.episode)
        assertEquals(100, byName["InuYasha - 100 Latino.mp4"]!!.episode)   // antes: T1·E00
        assertEquals(101, byName["InuYasha - 101 Latino.mp4"]!!.episode)   // antes: T1·E01
        assertEquals(110, byName["InuYasha - 110 Latino.mp4"]!!.episode)
        // "Latino" es una marca de idioma, no el título del episodio.
        assertNull(byName["InuYasha - 100 Latino.mp4"]!!.episodeTitle)
    }

    @Test fun plainNumberingWinsOverTheCompactReading() {
        // El escáner primero resuelve los compactos de la carpeta y luego la relee entera:
        // lo segundo manda, porque 112 aquí es el episodio 112 y no T1·E12.
        val names = ((70..97) + (112..126)).map { "$it.mp4" } + (98..111).map { "InuYasha - $it Latino.mp4" }
        val parsed = names.map { it to NameParser.parse(it, listOf("InuYasha"), FolderKind.SERIES, "Series") }.toMutableList()
        assertEquals(CompactReading.SEE, NameParser.resolveCompactGroup(parsed.mapNotNull { it.second.compactNumber }))
        for (i in parsed.indices) {
            val n = parsed[i].second.compactNumber ?: continue
            parsed[i] = parsed[i].first to parsed[i].second.copy(season = n / 100, episode = n % 100, confidence = 88)
        }
        val fixes = NameParser.plainNumberingFixes(parsed, "InuYasha", "Series")
        assertEquals(names.size, fixes.size)
        assertEquals(112, fixes[names.indexOf("112.mp4")]!!.episode)
        assertEquals(105, fixes[names.indexOf("InuYasha - 105 Latino.mp4")]!!.episode)
    }

    @Test fun plainNumberingLeavesGoodFoldersAlone() {
        fun fixes(names: List<String>, dirs: List<String>) = NameParser.plainNumberingFixes(
            names.map { it to NameParser.parse(it, dirs, FolderKind.SERIES, "Series") }, dirs.last(), "Series",
        )
        // Nombres completos: no se tocan.
        assertTrue(fixes((1..10).map { "Astillas de Cristal S02E%02d.mkv".format(it) }, listOf("Astillas de Cristal")).isEmpty())
        // Compactos con prefijo (S101…): siguen siendo cosa de la regla de carpeta.
        assertTrue(fixes((1..8).map { "La Serie S10$it.mkv" }, listOf("La Serie")).isEmpty())
        // Carpeta de temporada con números sueltos: ya se entendía bien.
        assertTrue(fixes((1..12).map { "%02d.mkv".format(it) }, listOf("Serie", "Temporada 2")).isEmpty())
        // Cuatro películas numeradas con su año: siguen siendo películas.
        assertTrue(fixes(listOf("1 Rocky (1976).mkv", "2 Rocky II (1979).mkv", "3 Rocky III (1982).mkv"), listOf("Rocky")).isEmpty())
    }

    @Test fun plainNumberingInsideASeasonFolder() {
        // "Temporada 2" con 31..60 sueltos y sin más pistas: episodios de la 2, no compactos.
        val names = (31..60).map { "$it.mp4" }
        val parsed = names.map { it to NameParser.parse(it, listOf("Aang", "Temporada 2"), FolderKind.SERIES, "Series") }
        val fixes = NameParser.plainNumberingFixes(parsed, "Temporada 2", "Series")
        // Los de dos cifras ya los coloca la carpeta; los de tres (100+) no aparecen aquí.
        assertTrue(fixes.isEmpty())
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
