package com.themralex.arca.data.scan

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.MetadataRetriever
import com.themralex.arca.data.db.FileEntity
import com.themralex.arca.data.model.TrackInfo
import com.themralex.arca.data.model.Tracks
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream

/**
 * Lee lo que hay dentro de cada vídeo con los mismos extractores que usa el reproductor
 * (así la ficha técnica dice la verdad sobre lo que se va a poder reproducir) y saca un
 * fotograma para usarlo de miniatura cuando no hay carátula.
 */
class MediaProbe(private val context: Context) {

    private val thumbDir: File get() = File(context.filesDir, "thumbs").apply { mkdirs() }

    fun thumbFile(fileId: Long) = File(thumbDir, "$fileId.jpg")

    fun cacheSize(): Long = thumbDir.listFiles()?.sumOf { it.length() } ?: 0

    fun clearThumbs() {
        thumbDir.listFiles()?.forEach { it.delete() }
    }

    @OptIn(UnstableApi::class)
    suspend fun analyze(f: FileEntity): FileEntity {
        var out = f
        if (!f.probed) {
            val item = MediaItem.fromUri(Uri.parse(f.uri))
            val result = withTimeoutOrNull(20_000) {
                MetadataRetriever.Builder(context, item).build().use { r ->
                    val groups = r.retrieveTrackGroups().await()
                    val dur = runCatching { r.retrieveDurationUs().await() }.getOrNull()
                    groups to dur
                }
            }
            if (result != null) {
                val (groups, durUs) = result
                val audio = ArrayList<TrackInfo>()
                val subs = ArrayList<TrackInfo>()
                var width = 0
                var height = 0
                var videoMime: String? = null
                var codecs: String? = null
                var bitDepth = 8
                var hdr: String? = null
                for (i in 0 until groups.length) {
                    val g = groups[i]
                    for (j in 0 until g.length) {
                        val fmt = g.getFormat(j)
                        when (g.type) {
                            C.TRACK_TYPE_VIDEO -> if (fmt.width * fmt.height > width * height) {
                                width = fmt.width; height = fmt.height
                                videoMime = fmt.sampleMimeType; codecs = fmt.codecs
                                fmt.colorInfo?.let { ci ->
                                    if (ci.lumaBitdepth != Format.NO_VALUE && ci.lumaBitdepth > 0) bitDepth = ci.lumaBitdepth
                                    hdr = when (ci.colorTransfer) {
                                        C.COLOR_TRANSFER_ST2084 -> "HDR10"
                                        C.COLOR_TRANSFER_HLG -> "HLG"
                                        else -> null
                                    }
                                }
                                if (fmt.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION) hdr = "Dolby Vision"
                                if (bitDepth == 8 && is10BitCodec(fmt.codecs)) bitDepth = 10
                            }
                            C.TRACK_TYPE_AUDIO -> audio += TrackInfo(
                                lang = fmt.language, codec = audioCodecName(fmt.sampleMimeType),
                                channels = fmt.channelCount.coerceAtLeast(0), label = fmt.label,
                            )
                            C.TRACK_TYPE_TEXT -> subs += TrackInfo(
                                lang = fmt.language, codec = textCodecName(fmt.sampleMimeType ?: fmt.codecs),
                                forced = fmt.selectionFlags and C.SELECTION_FLAG_FORCED != 0, label = fmt.label,
                            )
                        }
                    }
                }
                out = out.copy(
                    probed = true,
                    durationMs = durUs?.takeIf { it > 0 && it != C.TIME_UNSET }?.div(1000) ?: 0,
                    width = width, height = height, videoMime = videoMime,
                    videoCodec = videoCodecName(videoMime, codecs), bitDepth = bitDepth, hdr = hdr,
                    audioTracks = Tracks.encode(audio), subtitleTracks = Tracks.encode(subs),
                )
            } else {
                out = out.copy(probed = true)
            }
        }
        if (out.thumbPath == null || !File(out.thumbPath!!).exists()) {
            extractThumb(out)?.let { out = out.copy(thumbPath = it) }
        }
        return out
    }

    /** Un fotograma al 10 % (evitando negros de fundido), guardado como JPEG. */
    private fun extractThumb(f: FileEntity): String? {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(context, Uri.parse(f.uri))
            val durMs = f.durationMs.takeIf { it > 0 }
                ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val candidates = if (durMs > 0) listOf(0.12, 0.25, 0.4, 0.06).map { (durMs * it).toLong() } else listOf(5_000L)
            var best: Bitmap? = null
            for (t in candidates) {
                val bmp = frameAt(mmr, t * 1000) ?: continue
                if (best == null) best = bmp
                if (luminance(bmp) > 0.12f) { best = bmp; break }
            }
            val bmp = best ?: return null
            val file = thumbFile(f.id)
            FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 82, it) }
            file.absolutePath
        } catch (e: Exception) {
            null
        } finally {
            runCatching { mmr.release() }
        }
    }

    private fun frameAt(mmr: MediaMetadataRetriever, timeUs: Long): Bitmap? {
        return if (Build.VERSION.SDK_INT >= 27) {
            mmr.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 640, 360)
        } else {
            mmr.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let {
                val w = 640
                val h = (it.height * (w.toFloat() / it.width)).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(it, w, h, true)
            }
        }
    }

    private fun luminance(b: Bitmap): Float {
        val small = Bitmap.createScaledBitmap(b, 16, 9, true)
        var sum = 0f
        for (x in 0 until 16) for (y in 0 until 9) {
            val c = small.getPixel(x, y)
            sum += (0.299f * ((c shr 16) and 0xFF) + 0.587f * ((c shr 8) and 0xFF) + 0.114f * (c and 0xFF)) / 255f
        }
        return sum / (16 * 9)
    }

    companion object {
        fun is10BitCodec(codecs: String?): Boolean {
            val c = codecs?.lowercase() ?: return false
            // hvc1.2.* = HEVC Main 10; av01.0.xxM.10 = AV1 10 bits; vp09.02 = VP9 perfil 2.
            return c.startsWith("hvc1.2") || c.startsWith("hev1.2") ||
                Regex("^av01\\.\\d\\.\\d{2}[mh]\\.10").containsMatchIn(c) || c.startsWith("vp09.02")
        }

        fun videoCodecName(mime: String?, codecs: String?): String? = when (mime) {
            MimeTypes.VIDEO_H265 -> "HEVC"
            MimeTypes.VIDEO_H264 -> "H.264"
            MimeTypes.VIDEO_AV1 -> "AV1"
            MimeTypes.VIDEO_VP9 -> "VP9"
            MimeTypes.VIDEO_VP8 -> "VP8"
            MimeTypes.VIDEO_DOLBY_VISION -> "Dolby Vision"
            MimeTypes.VIDEO_MPEG2 -> "MPEG-2"
            MimeTypes.VIDEO_MP4V -> if (codecs?.contains("xvid", true) == true) "Xvid" else "MPEG-4"
            MimeTypes.VIDEO_H263 -> "H.263"
            MimeTypes.VIDEO_VC1 -> "VC-1"
            null -> null
            else -> mime.substringAfter('/').uppercase()
        }

        fun audioCodecName(mime: String?): String? = when (mime) {
            MimeTypes.AUDIO_AAC -> "AAC"
            MimeTypes.AUDIO_AC3 -> "AC3"
            MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC -> "E-AC3"
            MimeTypes.AUDIO_DTS -> "DTS"
            MimeTypes.AUDIO_DTS_HD -> "DTS-HD"
            MimeTypes.AUDIO_DTS_EXPRESS -> "DTS Express"
            MimeTypes.AUDIO_TRUEHD -> "TrueHD"
            MimeTypes.AUDIO_OPUS -> "Opus"
            MimeTypes.AUDIO_VORBIS -> "Vorbis"
            MimeTypes.AUDIO_FLAC -> "FLAC"
            MimeTypes.AUDIO_MPEG -> "MP3"
            MimeTypes.AUDIO_MPEG_L2 -> "MP2"
            MimeTypes.AUDIO_RAW -> "PCM"
            MimeTypes.AUDIO_AC4 -> "AC4"
            null -> null
            else -> mime.substringAfter('/').uppercase()
        }

        fun textCodecName(mime: String?): String? = when (mime) {
            MimeTypes.APPLICATION_SUBRIP -> "SRT"
            MimeTypes.TEXT_SSA -> "ASS"
            MimeTypes.TEXT_VTT -> "VTT"
            MimeTypes.APPLICATION_PGS -> "PGS"
            MimeTypes.APPLICATION_VOBSUB -> "VobSub"
            MimeTypes.APPLICATION_TTML -> "TTML"
            MimeTypes.APPLICATION_DVBSUBS -> "DVB"
            null -> null
            else -> mime.substringAfter('/').uppercase()
        }
    }
}
