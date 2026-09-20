package com.themralex.arca.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lo que se quita de «Continuar» tiene que quedarse quitado hasta que vuelvas a darle al play. */
class ContinueTest {

    private fun progress(at: Long, pos: Long = 600_000, watched: Boolean = false) =
        Progress(positionMs = pos, durationMs = 2_400_000, watched = watched, updatedAt = at)

    private fun movie(id: Long, p: Progress?) = Movie(
        id = id, title = "Película $id", year = null, plot = null, genres = emptyList(),
        posterUri = null, fanartUri = null, thumbPath = null, addedAt = 0, folderId = 1,
        parentDocId = "d", fileName = "$id.mkv", relPath = "$id.mkv", size = 0, durationMs = 2_400_000,
        width = 1920, height = 1080, hdr = null, videoCodec = null, audio = emptyList(), subs = emptyList(),
        progress = p,
    )

    private fun episode(id: Long, number: Int, p: Progress?) = Episode(
        id = id, showId = 1, season = 1, number = number, numberEnd = null, title = null, addedAt = 0,
        folderId = 1, thumbPath = null, fileName = "$number.mkv", size = 0, durationMs = 1_200_000,
        width = 1920, height = 1080, hdr = null, videoCodec = null, audio = emptyList(), subs = emptyList(),
        progress = p,
    )

    private fun show(vararg eps: Episode) = Show(
        id = 1, title = "La Serie", yearStart = null, yearEnd = null, plot = null, genres = emptyList(),
        posterUri = null, fanartUri = null, addedAt = 0, episodes = eps.toList(), titleKey = "la serie",
    )

    @Test fun movieLeavesContinueAndComesBackWhenPlayedAgain() {
        val m = movie(10, progress(at = 100))
        assertEquals(1, Library(movies = listOf(m), loaded = true).continueAll.size)
        val hidden = mapOf(ContinueItem.movieKey(10) to 200L)
        assertTrue(Library(movies = listOf(m), loaded = true, hiddenContinue = hidden).continueAll.isEmpty())
        // Vuelves a verla: reaparece.
        val again = movie(10, progress(at = 300))
        assertEquals(1, Library(movies = listOf(again), loaded = true, hiddenContinue = hidden).continueAll.size)
    }

    @Test fun hidingAShowHidesItsNextEpisodeToo() {
        // El primero visto y el segundo sin empezar: «Continuar» enseña el segundo.
        val s = show(
            episode(1, 1, progress(at = 100, watched = true)),
            episode(2, 2, null),
        )
        assertEquals(2L, Library(shows = listOf(s), loaded = true).continueAll.single().fileId)
        // Quitarlo esconde la serie entera, no solo ese episodio.
        val hidden = mapOf(ContinueItem.showKey("la serie") to 200L)
        assertTrue(Library(shows = listOf(s), loaded = true, hiddenContinue = hidden).continueAll.isEmpty())
        // Hasta que vuelves a ver algo de ella.
        val played = show(
            episode(1, 1, progress(at = 100, watched = true)),
            episode(2, 2, progress(at = 300)),
        )
        assertEquals(2L, Library(shows = listOf(played), loaded = true, hiddenContinue = hidden).continueAll.single().fileId)
    }
}
