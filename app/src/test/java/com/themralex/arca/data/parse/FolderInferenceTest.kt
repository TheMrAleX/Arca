package com.themralex.arca.data.parse

import com.themralex.arca.data.parse.FolderKind.AUTO
import com.themralex.arca.data.parse.FolderKind.SERIES
import org.junit.Assert.assertEquals
import org.junit.Test

private class Case(val id: String, val kind: FolderKind, val files: List<Pair<String, String>>, val rules: Map<String, NameParser.DirRule> = emptyMap())
private fun f(vararg p: Pair<String, String>) = p.toList()

/** "A:" se aplica solo, "P:" se propone, "M" película, "N" no es episodio. */
private val corpus = listOf(
  // --- conjunto de hermanos
  Case("c24-c27 carpeta con nombre", AUTO, (24..27).map { "Puerto Norte/c$it.mkv" to "P:Puerto Norte|?|$it" }),
  Case("c24-c27 carpeta genérica", AUTO, (24..27).map { "Download/c$it.mkv" to "N" }),
  Case("pegado S02E10", AUTO, (10..12).map { "Download/CYBRPNKEDGRNN22S02E$it.mkv" to "A:CYBRPNKEDGRNN22|2|$it" }),
  Case("101/102 con carpeta", SERIES, (101..104).map { "Puerto Norte/$it.mkv" to "P:Puerto Norte|1|${it - 100}" }),
  Case("absoluta 001-004", SERIES, (1..4).map { "Aang/%03d.mkv".format(it) to "P:Aang|1|$it" }),
  Case("anime con grupo y v2", AUTO, f("Frieren/[Grp] Frieren - 05 [1080p].mkv" to "P:Frieren|1|5", "Frieren/[Grp] Frieren - 06v2 [1080p].mkv" to "P:Frieren|1|6", "Frieren/[Grp] Frieren - 07 [1080p].mkv" to "P:Frieren|1|7")),
  Case("temporada en carpeta", SERIES, (1..3).map { "Aang/Temporada 2/0$it.mkv" to "A:Aang|2|$it" }),
  Case("hueco al inicio de temporada", SERIES, (5..9).map { "Aang/Temporada 2/0$it.mkv" to "A:Aang|2|$it" }),
  // --- especiales y dobles
  Case("especiales", SERIES, f("Aang/Specials/01.mkv" to "A:Aang|0|1", "Aang/S00E02.mkv" to "A:Aang|0|2", "Aang/Aang - OVA 1.mkv" to "P:Aang|0|1")),
  Case("doble con S y E", SERIES, f("Aang/Aang.S01E01E02.mkv" to "A:Aang|1|1-2", "Aang/Aang S01E03-E04.mkv" to "A:Aang|1|3-4")),
  Case("doble 01-02 en temporada", SERIES, f("Aang/Temporada 1/01-02.mkv" to "A:Aang|1|1-2", "Aang/Temporada 1/03-04.mkv" to "A:Aang|1|3-4")),
  Case("duplicados", AUTO, f("Aang/Aang.S01E01.720p.mkv" to "A:Aang|1|1", "Aang/Aang.S01E01.1080p.x265.mkv" to "A:Aang|1|1")),
  Case("nombre + número al final (con 5.1 y H.265)", SERIES, f("Aang/Temporada 1/Aang 01 DDP 5.1 H.265.mkv" to "A:Aang|1|1", "Aang/Temporada 1/Aang 02 DDP 5.1 H.265.mkv" to "A:Aang|1|2")),
  // --- mezcladas y genéricas
  Case("dos series en una carpeta", AUTO, (1..3).map { "Download/Naruto - 0$it.mkv" to "P:Naruto|1|$it" } + (4..6).map { "Download/Bleach - 0$it.mkv" to "P:Bleach|1|$it" }),
  Case("números pelados en Download", AUTO, (1..4).map { "Download/$it.mp4" to "N" }),
  Case("Capitulo N en Pelis", AUTO, (1..3).map { "Pelis/Capitulo $it.mp4" to "N" }),
  Case("carpeta mezclada", AUTO, f("Cosas/Aang.S01E01.mkv" to "A:Aang|1|1", "Cosas/Interestelar (2014).mkv" to "M", "Cosas/video boda.mp4" to "N")),
  // --- negativos
  Case("saga de películas con guion", AUTO, (1..3).map { "Rocky/Rocky - $it.mkv" to "P:Rocky|1|$it" }),
  Case("saga sin año", AUTO, (1..3).map { "Saga/Saw $it.mkv" to "M" }),
  Case("saga numerada delante con año", AUTO, f("Rocky/1 Rocky (1976).mkv" to "M", "Rocky/2 Rocky II (1979).mkv" to "M", "Rocky/3 Rocky III (1982).mkv" to "M")),
  Case("títulos con número", AUTO, f("Pelis/Apollo 13.mkv" to "M", "Pelis/District 9.mkv" to "M", "Pelis/300.mkv" to "M")),
  Case("rally 4x100", AUTO, f("Pelis/Final 4x100 relevos.mp4" to "N")),
  Case("cámara WhatsApp", AUTO, (1..3).map { "Download/VID-20240101-WA000$it.mp4" to "N" }),
  Case("resolución 1920x1080", AUTO, f("Pelis/Demo 1920x1080.mp4" to "N")),
  // --- correcciones manuales
  Case("regla de carpeta y archivo ajeno", SERIES, f("Aang/31.mkv" to "A:Aang|2|1", "Aang/32.mkv" to "A:Aang|2|2", "Aang/Rocky 33.mkv" to "N"), mapOf("Aang" to NameParser.DirRule(2, 30, "Aang"))),
)

class FolderInferenceTest {

    private fun video(path: String) = path.split("/").let { FolderInference.Video(path, it.last(), it.dropLast(1)) }

    private fun run(paths: List<String>, kind: FolderKind = AUTO, rules: Map<String, NameParser.DirRule> = emptyMap(), groups: List<FolderInference.GroupRule> = emptyList()) =
        FolderInference.resolve(paths.map(::video), kind, "Videos", dirRules = rules, groupRules = groups)

    private fun auto(p: ParseResult) = p.kind == ParsedKind.EPISODE && p.title != null && p.confidence >= 80

    private fun ok(exp: String, p: ParseResult): Boolean {
        if (exp == "M") return p.kind == ParsedKind.MOVIE
        if (exp == "N") return p.kind != ParsedKind.EPISODE || p.title == null
        val (t, s, e) = exp.substring(2).split("|")
        val want = e.split("-").map { it.toInt() }
        return p.kind == ParsedKind.EPISODE && auto(p) == exp.startsWith("A") && NameParser.key(p.title ?: "") == NameParser.key(t) &&
            (s == "?" || p.season == s.toInt()) && p.episode == want[0] && p.episodeEnd == want.getOrNull(1)
    }

    @Test fun corpus() {
        val bad = corpus.flatMap { c ->
            val exp = c.files.toMap()
            run(exp.keys.toList(), c.kind, c.rules).filterNot { ok(exp.getValue(it.key), it.value) }
                .map { "${c.id}: ${it.key} esperado ${exp[it.key]} → ${it.value}" }
        }
        assertEquals(emptyList<String>(), bad)
    }

    @Test fun orderDoesNotMatter() {
        val random = java.util.Random(1)
        val all = corpus.flatMap { c -> c.files.map { it.first } }.distinct()
        for (paths in corpus.map { c -> c.files.map { it.first } } + listOf(all)) {
            val base = run(paths)
            repeat(100) { assertEquals(base, run(paths.toMutableList().also { java.util.Collections.shuffle(it, random) })) }
        }
    }

    @Test fun confirmedGroupAppliesToNewFilesOnly() {
        val rule = FolderInference.GroupRule("Frieren", "", NameParser.DirRule(2, 0, "Frieren"))
        val r = run(listOf("Frieren/Frieren - 04.mkv", "Frieren/Bleach - 05.mkv"), groups = listOf(rule))
        val mine = r.getValue("Frieren/Frieren - 04.mkv")
        assertEquals(100, mine.confidence)
        assertEquals(2, mine.season)
        assertEquals(4, mine.episode)
        assertEquals("Bleach", r.getValue("Frieren/Bleach - 05.mkv").title)
    }

    @Test fun longRunOfTheShowFolderIsApplied() {
        val short = run((1..12).map { "Frieren/$it.mkv" }).values
        assertEquals(0, short.count(::auto))
        val long = run((1..13).map { "Frieren/$it.mkv" }).values
        assertEquals(13, long.count(::auto))
    }

    @Test fun rulePatternRoundTrip() {
        val p = FolderInference.rulePattern("primary:Series/A", "naruto#sp")
        assertEquals("primary:Series/A" to "naruto#sp", FolderInference.parsePattern(p))
    }
}
