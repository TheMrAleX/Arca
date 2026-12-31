package com.themralex.arca.player

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Test

class RecoveryTest {
    @Test
    fun busyVideoDecoderIsRetriedOnlyOnce() {
        val code = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
        assertEquals(Recovery.RETRY_DECODER, recoveryFor(code, false, false, false))
        assertEquals(Recovery.NONE, recoveryFor(code, false, false, true))
    }

    @Test
    fun audioOutputFailureFallsBackToFfmpeg() {
        val code = PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED
        assertEquals(Recovery.AUDIO_FFMPEG, recoveryFor(code, true, true, false))
        assertEquals(Recovery.NONE, recoveryFor(code, true, false, false))
    }

    @Test
    fun unsupportedVideoFormatIsNotRetried() {
        val code = PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
        assertEquals(Recovery.NONE, recoveryFor(code, false, false, false))
    }
}
