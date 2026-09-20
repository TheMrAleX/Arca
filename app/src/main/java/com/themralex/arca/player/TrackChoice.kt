package com.themralex.arca.player

/**
 * Pista de audio o subtítulos elegida para un archivo, tal como se guarda en `progress`:
 * "idioma|f|id" (f = forzados). El id de la pista en el contenedor distingue entre varias del
 * mismo idioma; el idioma sirve de repuesto si el id ya no está. Los valores antiguos ("spa",
 * "spa|f") se siguen leyendo.
 */
data class TrackChoice(val lang: String?, val forced: Boolean = false, val id: String? = null) {
    fun encode(): String = listOf(lang ?: "und", if (forced) "f" else "", id ?: "").joinToString("|")

    /** La misma pista si sigue ahí; si no, la primera del mismo idioma (y mismo «forzados»). */
    fun <T> pick(options: List<T>, lang: (T) -> String?, forced: (T) -> Boolean, id: (T) -> String?): T? =
        options.firstOrNull { this.id != null && id(it) == this.id && lang(it) == this.lang }
            ?: options.firstOrNull { lang(it) == this.lang && forced(it) == this.forced }

    companion object {
        const val OFF = "off"

        fun decode(s: String?): TrackChoice? {
            if (s.isNullOrBlank() || s == OFF) return null
            val p = s.split('|')
            return TrackChoice(
                lang = p[0].takeIf { it.isNotEmpty() && it != "und" },
                forced = p.getOrNull(1) == "f",
                id = p.drop(2).joinToString("|").ifEmpty { null },
            )
        }

        /**
         * Con subtítulos externos, Media3 antepone a cada id el índice de su fuente ("0:3",
         * "1:ext:12"); se quita para que el id no cambie según haya o no externos.
         */
        fun normalizeId(id: String?): String? = id?.replaceFirst(Regex("^\\d+:"), "")
    }
}
