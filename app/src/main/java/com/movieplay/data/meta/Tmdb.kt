package com.movieplay.data.meta

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.intOrNull
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Fallo con un mensaje que se puede enseñar tal cual. */
class TmdbException(val userMessage: String, cause: Throwable? = null) : Exception(userMessage, cause)

data class SearchHit(
    val id: Long,
    val title: String,
    val original: String?,
    val year: Int?,
    val overview: String?,
    val posterPath: String?,
)

/**
 * Cliente mínimo de la API de TMDB (v3). Acepta la clave v3 («api_key») o el token de
 * lectura v4 («eyJ…», va en la cabecera). Síncrono: llamar desde Dispatchers.IO.
 */
class Tmdb(private val key: String) {
    private val json = Json { ignoreUnknownKeys = true }
    private val bearer = key.startsWith("eyJ")

    private fun get(path: String, params: Map<String, String?> = emptyMap()): JsonObject {
        val q = params.filterValues { it != null }.toMutableMap()
        if (!bearer) q["api_key"] = key
        val query = q.entries.joinToString("&") { "${it.key}=${URLEncoder.encode(it.value, "UTF-8")}" }
        val c = URL("$API$path?$query").openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        c.setRequestProperty("Accept", "application/json")
        if (bearer) c.setRequestProperty("Authorization", "Bearer $key")
        try {
            when (val code = c.responseCode) {
                in 200..299 -> return json.parseToJsonElement(c.inputStream.bufferedReader().use { it.readText() }).jsonObject
                401 -> throw TmdbException("La clave de TMDB no es válida. Revísala en Ajustes → Metadatos de internet.")
                404 -> throw TmdbException("TMDB no tiene esa ficha.")
                429 -> throw TmdbException("TMDB pide ir más despacio. Prueba otra vez en un minuto.")
                else -> throw TmdbException("TMDB ha respondido con un error ($code).")
            }
        } catch (e: IOException) {
            throw TmdbException("No hay conexión con TMDB. Revisa el wifi o los datos.", e)
        } finally {
            c.disconnect()
        }
    }

    fun searchTv(query: String, year: Int?, lang: String): List<SearchHit> =
        get("/search/tv", mapOf("query" to query, "language" to lang, "first_air_date_year" to year?.toString()))
            .arr("results").map { it.jsonObject }.map { o ->
                SearchHit(o.long("id") ?: 0, o.str("name") ?: "", o.str("original_name"), o.str("first_air_date").year(), o.str("overview"), o.str("poster_path"))
            }.filter { it.id > 0 }

    fun searchMovie(query: String, year: Int?, lang: String): List<SearchHit> =
        get("/search/movie", mapOf("query" to query, "language" to lang, "year" to year?.toString()))
            .arr("results").map { it.jsonObject }.map { o ->
                SearchHit(o.long("id") ?: 0, o.str("title") ?: "", o.str("original_title"), o.str("release_date").year(), o.str("overview"), o.str("poster_path"))
            }.filter { it.id > 0 }

    fun tv(id: Long, lang: String): JsonObject = get("/tv/$id", mapOf("language" to lang))

    /** Null si la temporada no existe en TMDB (numeración distinta a la tuya). */
    fun season(id: Long, n: Int, lang: String): JsonObject? = try {
        get("/tv/$id/season/$n", mapOf("language" to lang))
    } catch (e: TmdbException) {
        if (e.userMessage.startsWith("TMDB no tiene")) null else throw e
    }

    fun movie(id: Long, lang: String): JsonObject = get("/movie/$id", mapOf("language" to lang))

    /** Descarga una imagen a [dest]. Tamaños: w300 (fotogramas), w500 (carátulas), w1280 (fondos). */
    fun download(path: String, size: String, dest: File): Boolean {
        val c = URL("$IMAGES$size$path").openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 30_000
        return try {
            if (c.responseCode !in 200..299) return false
            val tmp = File(dest.parentFile, dest.name + ".part")
            c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            tmp.renameTo(dest)
        } catch (e: IOException) {
            false
        } finally {
            c.disconnect()
        }
    }

    companion object {
        private const val API = "https://api.themoviedb.org/3"
        private const val IMAGES = "https://image.tmdb.org/t/p/"
    }
}

// ------------------------------------------------------------------ ayudas JSON

fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.content?.takeIf { it.isNotBlank() }
fun JsonObject.long(k: String): Long? = (this[k] as? JsonPrimitive)?.longOrNull
fun JsonObject.int(k: String): Int? = (this[k] as? JsonPrimitive)?.intOrNull
fun JsonObject.arr(k: String): List<JsonElement> = (this[k] as? JsonArray) ?: emptyList()
fun JsonObject.obj(k: String): JsonObject? = this[k] as? JsonObject
fun String?.year(): Int? = this?.take(4)?.toIntOrNull()
