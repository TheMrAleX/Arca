package com.themralex.arca.ui.util

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import java.text.Normalizer

/** Búsqueda tolerante a mayúsculas, acentos y separadores de nombre de archivo. */
object Match {

    /** Pliega carácter a carácter (misma longitud que la entrada) para poder resaltar. */
    fun fold(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            val base = Normalizer.normalize(ch.toString(), Normalizer.Form.NFD).firstOrNull() ?: ch
            val c = base.lowercaseChar()
            sb.append(if (c == '.' || c == '_') ' ' else c)
        }
        return sb.toString()
    }

    fun contains(text: String, query: String): Boolean {
        val q = fold(query).trim()
        return q.isNotEmpty() && fold(text).contains(q)
    }

    /** Todas las palabras de la búsqueda aparecen, en cualquier orden. */
    fun containsWords(text: String, query: String): Boolean {
        val t = fold(text)
        val words = fold(query).split(' ').filter { it.isNotBlank() }
        return words.isNotEmpty() && words.all { t.contains(it) }
    }

    fun highlight(text: String, query: String, color: Color): AnnotatedString {
        val t = fold(text)
        val words = fold(query).split(' ').filter { it.isNotBlank() }.sortedByDescending { it.length }
        val marks = BooleanArray(text.length)
        for (w in words) {
            var i = t.indexOf(w)
            while (i >= 0) {
                for (k in i until (i + w.length).coerceAtMost(text.length)) marks[k] = true
                i = t.indexOf(w, i + w.length)
            }
        }
        return buildAnnotatedString {
            var i = 0
            while (i < text.length) {
                val on = marks[i]
                var j = i
                while (j < text.length && marks[j] == on) j++
                if (on) withStyle(SpanStyle(color = color)) { append(text.substring(i, j)) } else append(text.substring(i, j))
                i = j
            }
        }
    }

    /** Distancia de edición normalizada entre 0 (igual) y 1. */
    fun distance(a: String, b: String): Float {
        val x = fold(a).trim()
        val y = fold(b).trim()
        if (x.isEmpty() || y.isEmpty()) return 1f
        val prev = IntArray(y.length + 1) { it }
        val cur = IntArray(y.length + 1)
        for (i in 1..x.length) {
            cur[0] = i
            for (j in 1..y.length) {
                val cost = if (x[i - 1] == y[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            cur.copyInto(prev)
        }
        return prev[y.length].toFloat() / maxOf(x.length, y.length)
    }

    /** Lo más parecido a la búsqueda, comparando también con el principio del título. */
    fun <T> closest(query: String, items: List<T>, title: (T) -> String): T? {
        if (query.isBlank()) return null
        return items.map { item ->
            val t = title(item)
            val whole = distance(query, t)
            val prefix = distance(query, t.take(query.length + 2))
            item to minOf(whole, prefix + 0.05f)
        }.filter { it.second < 0.42f }.minByOrNull { it.second }?.first
    }
}
