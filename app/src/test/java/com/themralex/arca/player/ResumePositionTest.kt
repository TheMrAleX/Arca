package com.themralex.arca.player

import org.junit.Assert.assertEquals
import org.junit.Test

class ResumePositionTest {
    @Test fun rewindsByTheChosenAmount() {
        assertEquals(57_000L, resumeStartPosition(60_000L, 3))
        assertEquals(50_000L, resumeStartPosition(60_000L, 10))
    }

    @Test fun immediateKeepsTheSavedPosition() {
        assertEquals(60_000L, resumeStartPosition(60_000L, 0))
    }

    @Test fun neverSeeksBeforeTheBeginning() {
        assertEquals(0L, resumeStartPosition(2_000L, 3))
        assertEquals(0L, resumeStartPosition(2_000L, 10))
        assertEquals(2_000L, resumeStartPosition(2_000L, -5))
    }
}
