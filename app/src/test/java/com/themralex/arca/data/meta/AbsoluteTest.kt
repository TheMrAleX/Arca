package com.themralex.arca.data.meta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AbsoluteTest {

    /** Siete temporadas al estilo de InuYasha: 167 episodios repartidos. */
    private val counts = listOf(1 to 27, 2 to 27, 3 to 27, 4 to 29, 5 to 26, 6 to 31, 7 to 0)
    private val ranges = Absolute.ranges(counts)

    @Test fun rangesAreConsecutive() {
        assertEquals(SeasonRange(1, 1, 27), ranges[0])
        assertEquals(SeasonRange(2, 28, 54), ranges[1])
        assertEquals(SeasonRange(4, 82, 110), ranges[3])
        assertEquals(167, Absolute.total(ranges))
        // Las temporadas vacías o la 0 (especiales) no entran.
        assertTrue(ranges.none { it.season == 7 || it.season == 0 })
    }

    @Test fun mapsAbsoluteToSeasonAndEpisode() {
        assertEquals(1 to 1, Absolute.map(1, ranges))
        assertEquals(1 to 27, Absolute.map(27, ranges))
        assertEquals(2 to 1, Absolute.map(28, ranges))
        assertEquals(4 to 19, Absolute.map(100, ranges))
        assertEquals(6 to 31, Absolute.map(167, ranges))
        assertNull(Absolute.map(168, ranges))
    }

    @Test fun detectsAbsoluteNumbering() {
        // Lo de la carpeta de InuYasha: todo en la temporada 1, del 70 al 138.
        assertTrue(Absolute.looksAbsolute(mapOf(1 to (70..138).toList()), ranges))
        // Una serie bien numerada no se toca.
        assertTrue(!Absolute.looksAbsolute(mapOf(1 to (1..27).toList(), 2 to (1..27).toList()), ranges))
        // Ni una con episodios que no caben en la serie.
        assertTrue(!Absolute.looksAbsolute(mapOf(1 to listOf(500)), ranges))
        // Ni sin ficha de TMDB con varias temporadas.
        assertTrue(!Absolute.looksAbsolute(mapOf(1 to listOf(100)), Absolute.ranges(listOf(1 to 27))))
    }

    @Test fun countsRoundTrip() {
        val encoded = Absolute.encodeCounts(counts)
        assertEquals(counts, Absolute.decodeCounts(encoded))
        assertEquals(emptyList<Pair<Int, Int>>(), Absolute.decodeCounts(null))
        assertEquals(emptyList<Pair<Int, Int>>(), Absolute.decodeCounts("basura"))
    }
}
