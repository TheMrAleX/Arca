package com.themralex.arca.ui.util

import java.util.Locale
import kotlin.math.roundToInt

/** Formatos de tiempo y tamaño tal como aparecen en el diseño (español, sin abreviaturas raras). */
object Fmt {

    /** "0:29:06". El diseño usa siempre horas, también en episodios cortos. */
    fun clock(ms: Long): String {
        val s = (ms.coerceAtLeast(0) / 1000)
        return "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60)
    }

    /** "29:06" o "1:02:10": reloj compacto para el reproductor vertical. */
    fun clockShort(ms: Long): String {
        val s = (ms.coerceAtLeast(0) / 1000)
        return if (s >= 3600) clock(ms) else "%d:%02d".format(s / 60, s % 60)
    }

    /** "1 h 38", "51 min", "1 h". */
    fun duration(ms: Long): String {
        val totalMin = (ms / 60_000.0).roundToInt()
        val h = totalMin / 60
        val m = totalMin % 60
        return when {
            h == 0 -> "$m min"
            m == 0 -> "$h h"
            else -> "$h h %02d".format(m)
        }
    }

    /** "1 h 52 min", "48 min": en las fichas. */
    fun durationLong(ms: Long): String {
        val d = duration(ms)
        return if (d.contains(" h ")) "$d min" else d
    }

    /** "Quedan 22 min", "Quedan 1 h 05". */
    fun remaining(ms: Long): String = if (ms < 60_000) "Queda menos de 1 min" else "Quedan ${duration(ms)}"

    fun remainingLower(ms: Long): String = remaining(ms).replaceFirstChar { it.lowercase() }

    /** "2,4 GB", "412 MB". */
    fun size(bytes: Long): String {
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1 -> String.format(ES, "%.1f GB", gb)
            mb >= 1 -> "${mb.roundToInt()} MB"
            kb >= 1 -> "${kb.roundToInt()} KB"
            else -> "$bytes B"
        }
    }

    /** "1 084" con espacio fino, como en el diseño. */
    fun count(n: Int): String {
        val s = n.toString()
        if (s.length <= 4) return s
        return s.reversed().chunked(3).joinToString(" ").reversed()
    }

    /** "hace 5 min", "hace 2 h", "ayer", "hace 3 días". */
    fun ago(ts: Long, now: Long = System.currentTimeMillis()): String {
        if (ts <= 0) return "nunca"
        val d = (now - ts).coerceAtLeast(0) / 1000
        return when {
            d < 60 -> "hace un momento"
            d < 3600 -> "hace ${d / 60} min"
            d < 86_400 -> "hace ${d / 3600} h"
            d < 2 * 86_400 -> "ayer"
            d < 30 * 86_400 -> "hace ${d / 86_400} días"
            else -> "hace ${d / (30 * 86_400)} meses"
        }
    }

    /** "1,0×", "1,25×". */
    fun speed(v: Float): String {
        val s = if ((v * 10).roundToInt() * 10 == (v * 100).roundToInt()) String.format(ES, "%.1f", v) else String.format(ES, "%.2f", v)
        return "$s×"
    }

    /** "−0,2 s", "+1,5 s", "0,0 s". */
    fun delay(ms: Long): String {
        val s = String.format(ES, "%.1f", kotlin.math.abs(ms) / 1000.0)
        return when {
            ms < 0 -> "−$s s"
            ms > 0 -> "+$s s"
            else -> "$s s"
        }
    }

    fun plural(n: Int, one: String, many: String) = if (n == 1) "$n $one" else "${count(n)} $many"

    private val ES = Locale.forLanguageTag("es-ES")
}
