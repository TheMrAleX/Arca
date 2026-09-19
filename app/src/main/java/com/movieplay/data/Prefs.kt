package com.movieplay.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

enum class DecoderMode { HARDWARE, SOFTWARE }

enum class SubtitleSize(val label: String, val scale: Float) { S("S", 0.8f), M("M", 1f), L("L", 1.3f) }

data class Settings(
    val onboarded: Boolean = false,
    val scanOnOpen: Boolean = true,
    val ignoreSamples: Boolean = true,
    val resume: Boolean = true,
    val autoNext: Boolean = true,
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
)

class Prefs(private val context: Context, scope: CoroutineScope) {
    private object K {
        val onboarded = booleanPreferencesKey("onboarded")
        val scanOnOpen = booleanPreferencesKey("scan_on_open")
        val ignoreSamples = booleanPreferencesKey("ignore_samples")
        val resume = booleanPreferencesKey("resume")
        val autoNext = booleanPreferencesKey("auto_next")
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
            autoNext = p[K.autoNext] ?: true,
            decoder = p[K.decoder]?.let { runCatching { DecoderMode.valueOf(it) }.getOrNull() } ?: DecoderMode.HARDWARE,
            languages = p[K.languages]?.split(',')?.filter { it.isNotBlank() } ?: listOf("es", "en"),
            subtitleSize = p[K.subtitleSize]?.let { runCatching { SubtitleSize.valueOf(it) }.getOrNull() } ?: SubtitleSize.M,
            skipSeconds = p[K.skipSeconds] ?: 10,
            profileId = p[K.profileId] ?: 0,
            tmdbKey = p[K.tmdbKey]?.takeIf { it.isNotBlank() } ?: com.movieplay.BuildConfig.TMDB_KEY,
            metaLang = p[K.metaLang]?.takeIf { it.isNotBlank() },
            loaded = true,
        )
    }.stateIn(scope, SharingStarted.Eagerly, Settings())

    suspend fun awaitLoaded(): Settings = settings.first { it.loaded }

    suspend fun setOnboarded(v: Boolean) = context.dataStore.edit { it[K.onboarded] = v }
    suspend fun setScanOnOpen(v: Boolean) = context.dataStore.edit { it[K.scanOnOpen] = v }
    suspend fun setIgnoreSamples(v: Boolean) = context.dataStore.edit { it[K.ignoreSamples] = v }
    suspend fun setResume(v: Boolean) = context.dataStore.edit { it[K.resume] = v }
    suspend fun setAutoNext(v: Boolean) = context.dataStore.edit { it[K.autoNext] = v }
    suspend fun setDecoder(v: DecoderMode) = context.dataStore.edit { it[K.decoder] = v.name }
    suspend fun setLanguages(v: List<String>) = context.dataStore.edit { it[K.languages] = v.joinToString(",") }
    suspend fun setSubtitleSize(v: SubtitleSize) = context.dataStore.edit { it[K.subtitleSize] = v.name }
    suspend fun setSkipSeconds(v: Int) = context.dataStore.edit { it[K.skipSeconds] = v }
    suspend fun setProfileId(v: Long) = context.dataStore.edit { it[K.profileId] = v }
    suspend fun setTmdbKey(v: String) = context.dataStore.edit { it[K.tmdbKey] = v.trim() }
    suspend fun setMetaLang(v: String?) = context.dataStore.edit { if (v == null) it.remove(K.metaLang) else it[K.metaLang] = v }
}
