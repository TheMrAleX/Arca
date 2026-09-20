package com.themralex.arca.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrackChoiceTest {
    private data class T(val lang: String?, val forced: Boolean, val id: String?)

    private fun TrackChoice.pickFrom(list: List<T>) = pick(list, { it.lang }, { it.forced }, { it.id })

    @Test fun roundTrip() {
        val c = TrackChoice("spa", forced = true, id = "8")
        assertEquals(c, TrackChoice.decode(c.encode()))
        assertEquals(TrackChoice(null, id = "ext:12"), TrackChoice.decode(TrackChoice(null, id = "ext:12").encode()))
    }

    @Test fun oldValuesStillRead() {
        assertEquals(TrackChoice("spa"), TrackChoice.decode("spa"))
        assertEquals(TrackChoice("spa", forced = true), TrackChoice.decode("spa|f"))
        assertEquals(TrackChoice(null), TrackChoice.decode("und|"))
        assertNull(TrackChoice.decode("off"))
        assertNull(TrackChoice.decode(null))
    }

    @Test fun picksExactTrackAmongSameLanguage() {
        val tracks = listOf(T("spa", false, "2"), T("spa", false, "3"), T("spa", false, "4"), T("eng", false, "7"))
        assertEquals(tracks[1], TrackChoice("spa", id = "3").pickFrom(tracks))
        // El id ya no existe (o es de otro idioma): primera del mismo idioma.
        assertEquals(tracks[0], TrackChoice("spa", id = "9").pickFrom(tracks))
        assertEquals(tracks[0], TrackChoice("spa", id = "7").pickFrom(tracks))
        assertEquals(tracks[0], TrackChoice("spa").pickFrom(tracks))
        assertNull(TrackChoice("fra").pickFrom(tracks))
    }

    @Test fun forcedMustMatchWithoutId() {
        val subs = listOf(T("spa", true, "8"), T("spa", false, "9"))
        assertEquals(subs[1], TrackChoice("spa", forced = false).pickFrom(subs))
        assertEquals(subs[0], TrackChoice("spa", forced = true).pickFrom(subs))
    }

    @Test fun idsIgnoreSourcePrefix() {
        assertEquals("3", TrackChoice.normalizeId("0:3"))
        assertEquals("3", TrackChoice.normalizeId("3"))
        assertEquals("ext:12", TrackChoice.normalizeId("1:ext:12"))
        assertNull(TrackChoice.normalizeId(null))
    }
}
