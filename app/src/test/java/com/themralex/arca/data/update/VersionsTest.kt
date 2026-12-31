package com.themralex.arca.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionsTest {
    @Test fun comparaPorNumeros() {
        assertTrue(isNewer("v0.10.0", "0.9.9"))
        assertFalse(isNewer("0.3.0", "0.3.0"))
        assertFalse(isNewer("0.2.0", "0.3.0"))
    }

    @Test fun eligeArquitecturaOUniversal() {
        val names = listOf("Arca-1.0.0-arm64-v8a.apk", "Arca-1.0.0-universal.apk")
        assertEquals(names[0], pickApk(names, listOf("arm64-v8a", "armeabi-v7a")))
        assertEquals(names[1], pickApk(names, listOf("x86_64")))
    }
}
