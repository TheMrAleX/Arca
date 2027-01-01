package com.themralex.arca.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.themralex.arca.data.meta.BuiltInKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

enum class DecoderMode { HARDWARE, SOFTWARE }

/** Qué hacer con las series numeradas de corrido (1 … 138) que TMDB reparte en temporadas. */
enum class AbsoluteMode { ASK, DATA, RENUMBER }

enum class SubtitleSize(val label: String, val scale: Float) { S("S", 0.8f), M("M", 1f), L("L", 1.3f) }

data class Settings(
    val onboarded: Boolean = false,
    val scanOnOpen: Boolean = true,
    val ignoreSamples: Boolean = true,
    val resume: Boolean = true,
    /** Segundos que se vuelve atrás al continuar un vídeo. Cero = el punto exacto. */
    val resumeRewindSeconds: Int = 3,
    val autoNext: Boolean = true,
    /** La rayita de progreso abajo del todo cuando los controles están escondidos. */
    val playerProgressBar: Boolean = true,
    /** Esconde foto, título y sinopsis de los episodios que aún no has visto. */
    val spoilerFree: Boolean = false,
    /** Series que lo llevan puesto o quitado a mano (por `titleKey`); el resto sigue a [spoilerFree]. */
    val spoilerShows: Map<String, Boolean> = emptyMap(),
    /** En la ficha de una serie, el fondo cambia a la carátula de la temporada que miras. */
    val seasonArt: Boolean = true,
    /** Lo quitado a mano de «Continuar»: clave → cuándo se quitó. Vuelve si le das al play. */
    val continueHidden: Map<String, Long> = emptyMap(),
    /** Qué hacer, en general, con las series numeradas de corrido. */
    val absoluteMode: AbsoluteMode = AbsoluteMode.ASK,
    /** Lo contestado para cada serie (`titleKey` → renumerar); manda sobre [absoluteMode]. */
    val absoluteShows: Map<String, Boolean> = emptyMap(),
    val decoder: DecoderMode = DecoderMode.HARDWARE,
    /** Códigos ISO 639-1 por orden de preferencia. */
    val languages: List<String> = listOf("es", "en"),
    val subtitleSize: SubtitleSize = SubtitleSize.M,
    val skipSeconds: Int = 10,
    val profileId: Long = 0,
    /** Clave de la API de TMDB (v3 o token v4). Vacía = no se pueden descargar metadatos. */
    val tmdbKey: String = "",
    /** Idioma preferido de los metadatos ("es-ES", "en-US"); null = preguntar la primera vez. */
    val metaLang: String? = null,
    val loaded: Boolean = false,
) {
    /** La que se usa al pedir datos: la tuya si la pusiste; si no, la incluida. No mostrarla. */
    val tmdbEffectiveKey: String get() = tmdbKey.ifBlank { BuiltInKey.value }

    val spoiler: SpoilerRules get() = SpoilerRules(spoilerFree, spoilerShows)

    /**
     * Cómo tratar una serie numerada de corrido: true = renumerarla en temporadas,
     * false = dejar tu lista y usar el reparto solo para los datos, null = hay que preguntar.
     */
    fun absoluteFor(titleKey: String): Boolean? = absoluteShows[titleKey] ?: when (absoluteMode) {
        AbsoluteMode.ASK -> null
        AbsoluteMode.DATA -> false
        AbsoluteMode.RENUMBER -> true
    }
}

/** Qué series esconden lo que aún no has visto: el ajuste general y lo cambiado serie a serie. */
data class SpoilerRules(val all: Boolean = false, val byShow: Map<String, Boolean> = emptyMap()) {
    fun on(titleKey: String): Boolean = byShow[titleKey] ?: all
}

/** Los conjuntos de series marcadas se guardan como "1:clave" (sí) y "0:clave" (no). */
private fun decodeFlags(set: Set<String>?): Map<String, Boolean> = set.orEmpty().mapNotNull { entry ->
    val key = entry.substringAfter(':', "")
    key.takeIf { it.isNotBlank() && (entry.startsWith("1:") || entry.startsWith("0:")) }?.to(entry.startsWith("1:"))
}.toMap()

private fun withFlag(set: Set<String>?, key: String, v: Boolean?): Set<String> {
    val rest = set.orEmpty().filterNot { it.substringAfter(':', "") == key }.toSet()
    return if (v == null) rest else rest + "${if (v) "1" else "0"}:$key"
}

class Prefs(private val context: Context, scope: CoroutineScope) {
    private object K {
        val onboarded = booleanPreferencesKey("onboarded")
        val scanOnOpen = booleanPreferencesKey("scan_on_open")
        val ignoreSamples = booleanPreferencesKey("ignore_samples")
        val resume = booleanPreferencesKey("resume")
        val resumeRewindSeconds = intPreferencesKey("resume_rewind_seconds")
        val autoNext = booleanPreferencesKey("auto_next")
        val playerProgressBar = booleanPreferencesKey("player_progress_bar")
        val spoilerFree = booleanPreferencesKey("spoiler_free")
        // "1:titleKey" = puesto a mano en esa serie; "0:titleKey" = quitado a mano.
        val spoilerShows = stringSetPreferencesKey("spoiler_shows")
        val seasonArt = booleanPreferencesKey("season_art")
        // "<momento>|<clave>".
        val continueHidden = stringSetPreferencesKey("continue_hidden")
        val absoluteMode = stringPreferencesKey("absolute_mode")
        val absoluteShows = stringSetPreferencesKey("absolute_shows")
        val decoder = stringPreferencesKey("decoder")
        val languages = stringPreferencesKey("languages")
        val subtitleSize = stringPreferencesKey("subtitle_size")
        val skipSeconds = intPreferencesKey("skip_seconds")
        val profileId = longPreferencesKey("profile_id")
        val tmdbKey = stringPreferencesKey("tmdb_key")
        val metaLang = stringPreferencesKey("meta_lang")
    }

    val settings: StateFlow<Settings> = context.dataStore.data.map { p ->
        Settings(
            onboarded = p[K.onboarded] ?: false,
            scanOnOpen = p[K.scanOnOpen] ?: true,
            ignoreSamples = p[K.ignoreSamples] ?: true,
            resume = p[K.resume] ?: true,
            resumeRewindSeconds = p[K.resumeRewindSeconds] ?: 3,
            autoNext = p[K.autoNext] ?: true,
            playerProgressBar = p[K.playerProgressBar] ?: true,
            spoilerFree = p[K.spoilerFree] ?: false,
            spoilerShows = decodeFlags(p[K.spoilerShows]),
            seasonArt = p[K.seasonArt] ?: true,
            continueHidden = p[K.continueHidden].orEmpty().mapNotNull { entry ->
                val at = entry.substringBefore('|').toLongOrNull()
                val key = entry.substringAfter('|', "")
                if (at == null || key.isBlank()) null else key to at
            }.toMap(),
            absoluteMode = p[K.absoluteMode]?.let { runCatching { AbsoluteMode.valueOf(it) }.getOrNull() } ?: AbsoluteMode.ASK,
            absoluteShows = decodeFlags(p[K.absoluteShows]),
            decoder = p[K.decoder]?.let { runCatching { DecoderMode.valueOf(it) }.getOrNull() } ?: DecoderMode.HARDWARE,
            languages = p[K.languages]?.split(',')?.filter { it.isNotBlank() } ?: listOf("es", "en"),
            subtitleSize = p[K.subtitleSize]?.let { runCatching { SubtitleSize.valueOf(it) }.getOrNull() } ?: SubtitleSize.M,
            skipSeconds = p[K.skipSeconds] ?: 10,
            profileId = p[K.profileId] ?: 0,
            tmdbKey = p[K.tmdbKey].orEmpty(),
            metaLang = p[K.metaLang]?.takeIf { it.isNotBlank() },
            loaded = true,
        )
    }.stateIn(scope, SharingStarted.Eagerly, Settings())

    suspend fun awaitLoaded(): Settings = settings.first { it.loaded }

    suspend fun setOnboarded(v: Boolean) = context.dataStore.edit { it[K.onboarded] = v }
    suspend fun setScanOnOpen(v: Boolean) = context.dataStore.edit { it[K.scanOnOpen] = v }
    suspend fun setIgnoreSamples(v: Boolean) = context.dataStore.edit { it[K.ignoreSamples] = v }
    suspend fun setResume(v: Boolean) = context.dataStore.edit { it[K.resume] = v }
    suspend fun setResumeRewindSeconds(v: Int) = context.dataStore.edit { it[K.resumeRewindSeconds] = v.coerceIn(0, 10) }
    suspend fun setAutoNext(v: Boolean) = context.dataStore.edit { it[K.autoNext] = v }
    suspend fun setPlayerProgressBar(v: Boolean) = context.dataStore.edit { it[K.playerProgressBar] = v }
    suspend fun setSpoilerFree(v: Boolean) = context.dataStore.edit { it[K.spoilerFree] = v }

    /** [v] a null: esa serie vuelve a seguir el ajuste general. */
    suspend fun setSpoilerShow(titleKey: String, v: Boolean?) = context.dataStore.edit { p ->
        p[K.spoilerShows] = withFlag(p[K.spoilerShows], titleKey, v)
    }

    suspend fun setSeasonArt(v: Boolean) = context.dataStore.edit { it[K.seasonArt] = v }

    /** [at] a null lo devuelve a «Continuar». */
    suspend fun setContinueHidden(key: String, at: Long?) = context.dataStore.edit { p ->
        val rest = p[K.continueHidden].orEmpty().filterNot { it.substringAfter('|', "") == key }.toSet()
        p[K.continueHidden] = if (at == null) rest else rest + "$at|$key"
    }

    /** El ajuste general manda: al cambiarlo se olvidan las respuestas dadas serie a serie. */
    suspend fun setAbsoluteMode(v: AbsoluteMode) = context.dataStore.edit {
        it[K.absoluteMode] = v.name
        it.remove(K.absoluteShows)
    }

    /** Lo contestado para una serie: true = renumerar, false = solo los datos, null = olvidarlo. */
    suspend fun setAbsoluteShow(titleKey: String, v: Boolean?) = context.dataStore.edit { p ->
        p[K.absoluteShows] = withFlag(p[K.absoluteShows], titleKey, v)
    }
    suspend fun setDecoder(v: DecoderMode) = context.dataStore.edit { it[K.decoder] = v.name }
    suspend fun setLanguages(v: List<String>) = context.dataStore.edit { it[K.languages] = v.joinToString(",") }
    suspend fun setSubtitleSize(v: SubtitleSize) = context.dataStore.edit { it[K.subtitleSize] = v.name }
    suspend fun setSkipSeconds(v: Int) = context.dataStore.edit { it[K.skipSeconds] = v }
    suspend fun setProfileId(v: Long) = context.dataStore.edit { it[K.profileId] = v }
    suspend fun setTmdbKey(v: String) = context.dataStore.edit { it[K.tmdbKey] = v.trim() }
    suspend fun setMetaLang(v: String?) = context.dataStore.edit { if (v == null) it.remove(K.metaLang) else it[K.metaLang] = v }

    /**
     * Vuelca de golpe los ajustes de una copia de seguridad. No toca [K.onboarded] ni el perfil
     * en uso: eso es de este teléfono, no de la copia.
     */
    suspend fun restore(c: Backup.SettingsCopy) = context.dataStore.edit { p ->
        p[K.scanOnOpen] = c.scanOnOpen
        p[K.ignoreSamples] = c.ignoreSamples
        p[K.resume] = c.resume
        p[K.resumeRewindSeconds] = c.resumeRewindSeconds
        p[K.autoNext] = c.autoNext
        p[K.playerProgressBar] = c.playerProgressBar
        p[K.spoilerFree] = c.spoilerFree
        p[K.seasonArt] = c.seasonArt
        p[K.absoluteMode] = c.absoluteMode
        p[K.decoder] = c.decoder
        p[K.languages] = c.languages.joinToString(",")
        p[K.subtitleSize] = c.subtitleSize
        p[K.skipSeconds] = c.skipSeconds
        if (c.tmdbKey.isNotBlank() && c.tmdbKey != BuiltInKey.value) p[K.tmdbKey] = c.tmdbKey
        if (c.metaLang != null) p[K.metaLang] = c.metaLang
    }

    /** Lo contestado para cada serie: lo de la copia se añade, sin pisar lo que ya dijiste aquí. */
    suspend fun mergeAbsoluteShows(v: Map<String, Boolean>) = mergeFlags(K.absoluteShows, v)

    suspend fun mergeSpoilerShows(v: Map<String, Boolean>) = mergeFlags(K.spoilerShows, v)

    private suspend fun mergeFlags(key: Preferences.Key<Set<String>>, v: Map<String, Boolean>) {
        if (v.isEmpty()) return
        context.dataStore.edit { p ->
            val mine = decodeFlags(p[key])
            p[key] = (v + mine).entries.map { "${if (it.value) "1" else "0"}:${it.key}" }.toSet()
        }
    }
}
