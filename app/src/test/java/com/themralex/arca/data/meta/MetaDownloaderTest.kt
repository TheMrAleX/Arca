package com.themralex.arca.data.meta

import org.junit.Assert.assertEquals
import org.junit.Test

class MetaDownloaderTest {
    @Test fun yearInQueryIsAFilter() {
        assertEquals("Avatar: The Last Airbender" to 2005, MetaDownloader.splitYear("Avatar: The Last Airbender (2005)"))
        assertEquals("Avatar" to 2005, MetaDownloader.splitYear("Avatar 2005"))
        assertEquals("Avatar" to 2005, MetaDownloader.splitYear("Avatar [2005]"))
        assertEquals("1917" to null, MetaDownloader.splitYear("1917"))
        assertEquals("La leyenda de Aang" to null, MetaDownloader.splitYear("La leyenda de Aang"))
    }
}
