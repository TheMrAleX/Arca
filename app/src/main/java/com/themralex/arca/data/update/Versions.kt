package com.themralex.arca.data.update

/** Compara versiones «X.Y.Z» (con o sin «v» delante). */
fun isNewer(remote: String, local: String): Boolean {
    fun parts(v: String) = v.removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    val r = parts(remote)
    val l = parts(local)
    for (i in 0 until maxOf(r.size, l.size)) {
        val d = r.getOrElse(i) { 0 } - l.getOrElse(i) { 0 }
        if (d != 0) return d > 0
    }
    return false
}

/** El APK de la primera arquitectura que admita el teléfono; si no hay, el universal. */
fun pickApk(names: List<String>, abis: List<String>): String? =
    abis.firstNotNullOfOrNull { abi -> names.firstOrNull { it.endsWith("-$abi.apk") } }
        ?: names.firstOrNull { it.endsWith("-universal.apk") }
