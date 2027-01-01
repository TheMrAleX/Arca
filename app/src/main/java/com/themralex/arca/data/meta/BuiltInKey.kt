package com.themralex.arca.data.meta

import com.themralex.arca.BuildConfig
import java.security.MessageDigest

/**
 * Clave de TMDB que trae la app. No se guarda en ajustes, no se enseña y no viaja en las
 * copias de seguridad: solo la usa el cliente de TMDB cuando no hay una clave propia.
 */
object BuiltInKey {
    val value: String by lazy {
        val mask = MessageDigest.getInstance("SHA-256").digest("arca:tmdb".toByteArray())
        val packed = BuildConfig.TMDB_KEY
        String(ByteArray(packed.size) { i -> (packed[i].toInt() xor mask[i % mask.size].toInt()).toByte() })
    }
}
