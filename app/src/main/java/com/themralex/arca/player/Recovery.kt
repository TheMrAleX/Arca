package com.themralex.arca.player

import androidx.media3.common.PlaybackException

/** Qué intentar por cuenta propia antes de enseñar un error. */
internal enum class Recovery { NONE, RETRY_DECODER, AUDIO_FFMPEG }

/** Fallos que pueden deberse a un decodificador ocupado y no al formato. */
private val TransientDecoderErrors = setOf(
    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FAILED,
    PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED,
)

private val AudioErrors = TransientDecoderErrors + setOf(
    PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
    PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
    PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
)

internal fun recoveryFor(
    errorCode: Int,
    isAudio: Boolean,
    canUseFfmpegAudio: Boolean,
    alreadyRetried: Boolean,
): Recovery = when {
    isAudio && canUseFfmpegAudio && errorCode in AudioErrors -> Recovery.AUDIO_FFMPEG
    !alreadyRetried && errorCode in TransientDecoderErrors -> Recovery.RETRY_DECODER
    else -> Recovery.NONE
}
