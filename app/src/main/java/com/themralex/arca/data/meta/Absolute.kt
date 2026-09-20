package com.themralex.arca.data.meta

/** Un tramo de la numeración corrida: "la temporada 4 son los episodios 82 a 110". */
data class SeasonRange(val season: Int, val first: Int, val last: Int) {
    val count: Int get() = last - first + 1
}

/**
 * Series numeradas de corrido (típico del anime): tus archivos van 1, 2, 3 … 138 y TMDB las
 * reparte en temporadas. Aquí se traduce de una numeración a la otra.
 *
 * Kotlin puro, sin Android ni red: los datos los trae quien llame.
 */
object Absolute {

    /** Tramos a partir de los episodios que TMDB da a cada temporada (la 0, especiales, no cuenta). */
    fun ranges(counts: List<Pair<Int, Int>>): List<SeasonRange> {
        var n = 0
        return counts.filter { it.first > 0 && it.second > 0 }.sortedBy { it.first }.map { (season, c) ->
            SeasonRange(season, n + 1, n + c).also { n += c }
        }
    }

    /** Cuántos episodios tiene la serie entera según TMDB. */
    fun total(ranges: List<SeasonRange>): Int = ranges.lastOrNull()?.last ?: 0

    /** De número corrido a (temporada, episodio); null si se sale de lo que TMDB conoce. */
    fun map(n: Int, ranges: List<SeasonRange>): Pair<Int, Int>? =
        ranges.firstOrNull { n in it.first..it.last }?.let { it.season to (n - it.first + 1) }

    /**
     * ¿Los episodios que tienes van numerados de corrido? Lo están si alguno pasa del final de
     * su temporada en TMDB y, aun así, todos caben en el total de la serie.
     *
     * @param have tus episodios agrupados por la temporada en que están ahora.
     */
    fun looksAbsolute(have: Map<Int, List<Int>>, ranges: List<SeasonRange>): Boolean {
        if (ranges.size < 2) return false
        val numbers = have.values.flatten()
        if (numbers.isEmpty()) return false
        val beyond = have.any { (season, eps) ->
            val r = ranges.firstOrNull { it.season == season }
            r == null || eps.any { it > r.count }
        }
        return beyond && numbers.all { it in 1..total(ranges) }
    }

    /** "1:27,2:27,3:27" ⇄ lista de (temporada, episodios). Se guarda con la ficha de la serie. */
    fun encodeCounts(counts: List<Pair<Int, Int>>): String = counts.joinToString(",") { "${it.first}:${it.second}" }

    fun decodeCounts(s: String?): List<Pair<Int, Int>> = s.orEmpty().split(',').mapNotNull { part ->
        val p = part.split(':')
        val season = p.getOrNull(0)?.trim()?.toIntOrNull()
        val count = p.getOrNull(1)?.trim()?.toIntOrNull()
        if (season == null || count == null) null else season to count
    }
}
