package com.themralex.arca.player

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import com.themralex.arca.container
import com.themralex.arca.data.DecoderMode
import com.themralex.arca.data.db.FileEntity
import com.themralex.arca.data.model.Episode
import com.themralex.arca.data.model.Movie
import com.themralex.arca.data.model.Show
import com.themralex.arca.data.model.qualityLabel
import com.themralex.arca.data.parse.Languages
import com.themralex.arca.data.parse.NameParser
import com.themralex.arca.data.scan.MediaProbe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

/** Qué se está reproduciendo y cómo presentarlo. */
data class NowPlaying(
    val fileId: Long?,
    val uri: Uri,
    val file: FileEntity?,
    /** "ASTILLAS DE CRISTAL · T2 · E04" o la carpeta de la película. */
    val overline: String,
    val title: String,
    /** "Temporada 2 · Episodio 4 · 51 min". */
    val subtitle: String?,
    val movie: Movie? = null,
    val show: Show? = null,
    val episode: Episode? = null,
    val next: Episode? = null,
    val upcoming: List<Episode> = emptyList(),
)

data class TrackOption(
    val key: String,
    val label: String,
    val source: String?,
    val selected: Boolean,
    val supported: Boolean,
    val lang: String?,
    val forced: Boolean,
    val shortLabel: String,
    internal val group: Tracks.Group?,
    internal val index: Int,
    /** Id de la pista en el contenedor, para recordar exactamente cuál se eligió. */
    internal val id: String? = null,
)

/** Un fallo explicado: qué ha pasado, por qué, qué se puede hacer y qué sí funciona. */
data class PlayError(
    val title: String,
    val message: String,
    val bold: String?,
    val details: String,
    val canTrySoftware: Boolean,
    val works: String?,
    val canSkipAudio: Boolean = false,
)

enum class Resize(val mode: Int, val label: String) {
    FIT(AspectRatioFrameLayout.RESIZE_MODE_FIT, "Ajustar"),
    ZOOM(AspectRatioFrameLayout.RESIZE_MODE_ZOOM, "Recortar"),
    FILL(AspectRatioFrameLayout.RESIZE_MODE_FILL, "Estirar"),
}

/** Renderer de texto con retardo: pinta los subtítulos como si el vídeo fuera por otro sitio. */
@OptIn(UnstableApi::class)
private class DelayedTextRenderer(r: Renderer, private val delayUs: AtomicLong) : ForwardingRenderer(r) {
    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
        // Retardo negativo = subtítulos más tarde (la pista del diseño: «si van adelantados, réstale»).
        super.render(positionUs + delayUs.get(), elapsedRealtimeUs)
    }
}

@OptIn(UnstableApi::class)
class PlayerModel(app: Application) : AndroidViewModel(app) {
    private val c = app.container
    private val repo = c.repo
    private val settings get() = c.prefs.settings.value

    /** Los ajustes en vivo, para lo que la pantalla tiene que mirar mientras se reproduce. */
    val prefs: kotlinx.coroutines.flow.StateFlow<com.themralex.arca.data.Settings> get() = c.prefs.settings

    var player by mutableStateOf<ExoPlayer?>(null)
        private set
    var now by mutableStateOf<NowPlaying?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var buffering by mutableStateOf(false)
        private set
    var ended by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0)
        private set
    var durationMs by mutableLongStateOf(0)
        private set
    var bufferedMs by mutableLongStateOf(0)
        private set
    var audioTracks by mutableStateOf<List<TrackOption>>(emptyList())
        private set
    var textTracks by mutableStateOf<List<TrackOption>>(emptyList())
        private set
    var subtitleDelayMs by mutableLongStateOf(0)
        private set
    var speed by mutableFloatStateOf(1f)
        private set
    var speedBoosting by mutableStateOf(false)
        private set
    var resize by mutableStateOf(Resize.FIT)
    var error by mutableStateOf<PlayError?>(null)
        private set
    var software by mutableStateOf(false)
        private set
    var videoAspect by mutableFloatStateOf(16f / 9f)
        private set
    var audioWarning by mutableStateOf<String?>(null)
    /** Aviso de siguiente episodio: segundos que quedan, o null. */
    var nextCountdown by mutableStateOf<Int?>(null)
        private set
    var nextCancelled by mutableStateOf(false)
    var subtitleScale by mutableFloatStateOf(1f)
        private set
    var videoRendererName by mutableStateOf<String?>(null)
        private set
    /** Subtítulos que tocan ahora; se pintan en una capa aparte, fuera del recuadro del vídeo. */
    var cues by mutableStateOf<List<androidx.media3.common.text.Cue>>(emptyList())
        private set

    private val delayUs = AtomicLong(0)
    /** El decodificador de audio del sistema falló con este archivo: el audio va por FFmpeg. */
    private var ffmpegAudio = false
    /** Ya se gastó el reintento automático del decodificador con este vídeo. */
    private var decoderRetried = false
    private var recoveryJob: Job? = null
    private var extraSubs = mutableListOf<MediaItem.SubtitleConfiguration>()
    private var appliedAutoPolicy = false
    private var savedChoiceApplied = false
    private var savedAudio: String? = null
    private var savedSubtitle: String? = null
    private var ticker: Job? = null
    private var lastSave = 0L
    private var speedBeforeBoost = 1f
    /** Se llama cuando termina todo y no hay nada más que ver. */
    var onFinished: (() -> Unit)? = null

    init {
        software = settings.decoder == DecoderMode.SOFTWARE
        subtitleScale = settings.subtitleSize.scale
    }

    // ------------------------------------------------------------------ montaje

    private fun buildPlayer(software: Boolean): ExoPlayer {
        val ctx: Context = getApplication()
        val rf = object : DefaultRenderersFactory(ctx) {
            override fun buildTextRenderers(
                context: Context, output: TextOutput, outputLooper: Looper, extensionRendererMode: Int, out: ArrayList<Renderer>,
            ) {
                val start = out.size
                super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, out)
                for (i in start until out.size) out[i] = DelayedTextRenderer(out[i], delayUs)
            }

            override fun buildAudioRenderers(
                context: Context, extensionRendererMode: Int, mediaCodecSelector: MediaCodecSelector, enableDecoderFallback: Boolean,
                audioSink: AudioSink, eventHandler: Handler, eventListener: AudioRendererEventListener, out: ArrayList<Renderer>,
            ) {
                // FFmpeg delante solo para el audio; el vídeo sigue por hardware.
                val mode = if (ffmpegAudio) EXTENSION_RENDERER_MODE_PREFER else extensionRendererMode
                super.buildAudioRenderers(context, mode, mediaCodecSelector, enableDecoderFallback, audioSink, eventHandler, eventListener, out)
            }
        }
        rf.setExtensionRendererMode(
            if (software) DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER else DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON,
        )
        rf.setEnableDecoderFallback(true)
        if (software) {
            rf.setMediaCodecSelector { mime, secure, tunneling ->
                val all = MediaCodecUtil.getDecoderInfos(mime, secure, tunneling)
                all.filter { it.softwareOnly }.ifEmpty { all }
            }
        } else {
            rf.setMediaCodecSelector(MediaCodecSelector.DEFAULT)
        }
        val langs = settings.languages.toTypedArray()
        val selector = DefaultTrackSelector(ctx).apply {
            setParameters(
                buildUponParameters()
                    .setPreferredAudioLanguages(*langs)
                    .setPreferredTextLanguages(*langs)
                    .setIgnoredTextSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .setSelectUndeterminedTextLanguage(false),
            )
        }
        val skip = settings.skipSeconds * 1000L
        return ExoPlayer.Builder(ctx, rf)
            .setTrackSelector(selector)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setSeekBackIncrementMs(skip)
            .setSeekForwardIncrementMs(skip)
            .build()
            .also { it.addListener(listener) }
    }

    private fun ensurePlayer(): ExoPlayer = player ?: buildPlayer(software).also {
        it.setPlaybackSpeed(speed)
        player = it
        startTicker()
    }

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
            if (!playing) saveNow()
        }

        override fun onPlaybackStateChanged(state: Int) {
            buffering = state == Player.STATE_BUFFERING
            if (state == Player.STATE_READY) {
                durationMs = player?.duration?.takeIf { it != C.TIME_UNSET } ?: 0
                error = null
            }
            if (state == Player.STATE_ENDED) onEnded()
        }

        override fun onTracksChanged(tracks: Tracks) {
            readTracks(tracks)
            applyTrackPolicy(tracks)
        }

        override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                val a = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                // Vídeos grabados en vertical que el decodificador entrega sin girar.
                val rot = videoSize.unappliedRotationDegrees
                videoAspect = if (rot == 90 || rot == 270) 1f / a else a
            }
        }

        override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
            cues = cueGroup.cues
        }

        override fun onPlayerError(e: PlaybackException) {
            saveNow()
            if (recover(e)) return
            error = explain(e)
        }
    }

    // ------------------------------------------------------------------ carga

    fun load(fileId: Long, fromStart: Boolean) {
        recoveryJob?.cancel()
        viewModelScope.launch {
            saveNow()
            val f = withContext(Dispatchers.IO) { repo.db.files().get(fileId) }
            if (f == null) {
                error = PlayError(
                    "No encuentro este vídeo", "Ya no está en la biblioteca: puede que se haya borrado o movido.", null,
                    "fileId=$fileId", canTrySoftware = false, works = null,
                )
                return@launch
            }
            val lib = repo.library.value
            val movie = lib.movieById[fileId]
            val show = lib.shows.firstOrNull { s -> s.episodes.any { it.id == fileId } }
            val ep = show?.episodes?.firstOrNull { it.id == fileId }
            val idx = show?.episodes?.indexOf(ep) ?: -1
            val upcoming = if (show != null && idx >= 0) show.episodes.drop(idx + 1).take(2) else emptyList()
            val folder = repo.folders.value.firstOrNull { it.id == f.folderId }
            val durLabel = (f.durationMs.takeIf { it > 0 })?.let { com.themralex.arca.ui.util.Fmt.duration(it) }
            now = when {
                // Lo que se está viendo ya no puede destriparse: se enseña aunque «Sin spoilers» esté puesto.
                show != null && ep != null -> ep.reveal().let { shown ->
                    NowPlaying(
                        fileId, Uri.parse(f.uri), f,
                        overline = "${show.title} · T${shown.season} · ${shown.code}".uppercase(),
                        title = shown.displayTitle,
                        subtitle = listOfNotNull("Temporada ${shown.season} · Episodio ${shown.number}", durLabel).joinToString(" · "),
                        show = show, episode = shown, next = upcoming.firstOrNull(), upcoming = upcoming,
                    )
                }
                movie != null -> NowPlaying(
                    fileId, Uri.parse(f.uri), f,
                    overline = (folder?.displayPath ?: "").uppercase(),
                    title = movie.title,
                    subtitle = listOfNotNull(movie.year?.toString(), durLabel, qualityLabel(f.width, f.height)).joinToString(" · "),
                    movie = movie,
                )
                else -> NowPlaying(
                    fileId, Uri.parse(f.uri), f, overline = (folder?.displayPath ?: "").uppercase(),
                    title = NameParser.baseName(f.name), subtitle = durLabel,
                )
            }
            val progress = repo.progress(fileId)
            // Un episodio sin elección propia hereda la del último de la serie en que se eligió.
            val choice = progress?.takeIf { it.audioLang != null || it.subtitleChoice != null }
                ?: show?.let { s -> repo.lastTrackChoice(s.episodes.map { it.id } - fileId) }
            savedAudio = choice?.audioLang
            savedSubtitle = choice?.subtitleChoice
            setDelay(progress?.subtitleDelayMs ?: 0, persist = false)
            val start = if (!fromStart && settings.resume && progress != null && !progress.watched &&
                (f.durationMs == 0L || progress.positionMs < f.durationMs - 15_000)
            ) resumeStartPosition(progress.positionMs, settings.resumeRewindSeconds) else 0L
            val subs = withContext(Dispatchers.IO) { repo.db.files().subtitlesOf(fileId) }
            extraSubs = subs.mapNotNull { s -> subtitleConfig(Uri.parse(s.uri), s.name, s.subtitleLang, s.subtitleForced, "ext:${s.id}") }.toMutableList()
            play(start)
        }
    }

    /** Vídeo abierto desde otra app: sin biblioteca, solo el archivo. */
    fun loadExternal(uri: Uri, name: String?) {
        saveNow() // La actividad es única: puede venir de otro vídeo.
        now = NowPlaying(null, uri, null, overline = "", title = name?.let { NameParser.baseName(it) } ?: "Vídeo", subtitle = null)
        extraSubs = mutableListOf()
        savedAudio = null
        savedSubtitle = null
        setDelay(0, persist = false)
        play(0)
    }

    private fun play(startMs: Long) {
        val n = now ?: return
        recoveryJob?.cancel()
        decoderRetried = false
        val p = ensurePlayer()
        appliedAutoPolicy = false
        savedChoiceApplied = false
        ended = false
        nextCountdown = null
        nextCancelled = false
        error = null
        audioWarning = null
        positionMs = startMs
        cues = emptyList()
        durationMs = n.file?.durationMs ?: 0
        // Vuelve a los idiomas preferidos: la política de «solo forzados» se decide con las pistas delante.
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .clearOverrides()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .setPreferredTextLanguages(*settings.languages.toTypedArray())
            .build()
        p.setMediaItem(mediaItem(n), startMs)
        p.prepare()
        p.playWhenReady = true
    }

    private fun mediaItem(n: NowPlaying): MediaItem = MediaItem.Builder()
        .setUri(n.uri)
        .setMediaId(n.fileId?.toString() ?: n.uri.toString())
        .setSubtitleConfigurations(extraSubs)
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(n.title).setArtist(n.show?.title ?: n.overline.lowercase().replaceFirstChar { it.uppercase() })
                .setDisplayTitle(n.title).build(),
        )
        .build()

    private fun subtitleConfig(uri: Uri, name: String, lang: String?, forced: Boolean, id: String): MediaItem.SubtitleConfiguration? {
        val mime = when (name.substringAfterLast('.', "").lowercase()) {
            "srt" -> MimeTypes.APPLICATION_SUBRIP
            "ass", "ssa" -> MimeTypes.TEXT_SSA
            "vtt" -> MimeTypes.TEXT_VTT
            "ttml", "dfxp" -> MimeTypes.APPLICATION_TTML
            else -> return null
        }
        return MediaItem.SubtitleConfiguration.Builder(uri)
            .setMimeType(mime)
            .setLanguage(lang ?: "und")
            .setSelectionFlags(if (forced) C.SELECTION_FLAG_FORCED else 0)
            .setLabel("." + name.substringAfterLast('.').lowercase())
            .setId(id)
            .build()
    }

    /** Añade un .srt/.ass elegido del teléfono y lo activa. */
    fun addExternalSubtitle(uri: Uri, name: String) {
        val p = player ?: return
        val n = now ?: return
        val lang = NameParser.subtitleInfo(name, NameParser.baseName(name).substringBeforeLast('.'))?.first
            ?: Languages.normalize(NameParser.baseName(name).substringAfterLast('.'))
        val id = "user:${System.currentTimeMillis()}"
        val cfg = subtitleConfig(uri, name, lang, false, id) ?: return
        extraSubs.add(cfg)
        pendingSelectId = id
        val pos = p.currentPosition
        p.setMediaItem(mediaItem(n), pos)
        p.prepare()
    }

    private var pendingSelectId: String? = null

    // ------------------------------------------------------------------ pistas

    private fun readTracks(tracks: Tracks) {
        val audio = ArrayList<TrackOption>()
        val text = ArrayList<TrackOption>()
        for (g in tracks.groups) {
            for (i in 0 until g.length) {
                val f = g.getTrackFormat(i)
                when (g.type) {
                    C.TRACK_TYPE_AUDIO -> {
                        val codec = MediaProbe.audioCodecName(f.sampleMimeType)
                        val ch = channels(f.channelCount)
                        val name = f.label?.takeIf { it.isNotBlank() && Languages.normalize(it) == null } ?: Languages.displayName(f.language)
                        audio += TrackOption(
                            key = "a:${f.id}", label = listOfNotNull(name, ch).joinToString(" · "),
                            source = codec, selected = g.isTrackSelected(i), supported = g.isTrackSupported(i),
                            lang = Languages.normalize(f.language), forced = false,
                            shortLabel = listOfNotNull(Languages.short(f.language), ch).joinToString(" "), group = g, index = i,
                            id = TrackChoice.normalizeId(f.id),
                        )
                    }
                    C.TRACK_TYPE_TEXT -> {
                        val forced = f.selectionFlags and C.SELECTION_FLAG_FORCED != 0
                        val external = f.id?.contains("ext:") == true || f.id?.contains("user:") == true
                        val lang = Languages.normalize(f.language)
                        val name = Languages.displayName(f.language).ifBlank { f.label ?: "Pista ${text.size + 1}" }
                        text += TrackOption(
                            key = "t:${f.id}", label = name + if (forced) " · forzados" else "",
                            source = if (external) (f.label ?: ".srt") else "embebido",
                            selected = g.isTrackSelected(i), supported = g.isTrackSupported(i),
                            lang = lang, forced = forced,
                            shortLabel = "SUB " + (Languages.short(f.language).ifBlank { "?" }), group = g, index = i,
                            id = TrackChoice.normalizeId(f.id),
                        )
                    }
                }
            }
        }
        audioTracks = audio
        textTracks = text
        audioWarning = if (audio.isNotEmpty() && audio.none { it.supported }) {
            "No puedo reproducir el audio de este archivo (${audio.first().source ?: "formato desconocido"})."
        } else null
    }

    private fun channels(n: Int): String? = when (n) {
        Format.NO_VALUE, 0 -> null
        1 -> "1.0"; 2 -> "2.0"; 6 -> "5.1"; 8 -> "7.1"
        else -> "$n ch"
    }

    /**
     * La primera vez que se ven las pistas: si hay elección guardada para el archivo (audio y
     * subtítulos, la pista exacta), se respeta; si no, si el audio ya va en el idioma preferido
     * solo se dejan forzados.
     */
    private fun applyTrackPolicy(tracks: Tracks) {
        val p = player ?: return
        if (tracks.groups.isEmpty()) return
        pendingSelectId?.let { id ->
            textTracks.firstOrNull { it.key.contains(id) }?.let { selectText(it); pendingSelectId = null; return }
        }
        if (!savedChoiceApplied) {
            savedChoiceApplied = true
            // Audio y subtítulos van en un solo cambio: con dos, el segundo se perdía.
            val b = p.trackSelectionParameters.buildUpon()
            var changed = false
            TrackChoice.decode(savedAudio)
                ?.pick(audioTracks.filter { it.supported }, { it.lang }, { it.forced }, { it.id })
                ?.takeIf { !it.selected }
                ?.let { b.overrideAudio(it); changed = true }
            val s = savedSubtitle
            if (s != null) {
                appliedAutoPolicy = true
                if (s == TrackChoice.OFF) {
                    if (textTracks.any { it.selected }) { b.overrideText(null); changed = true }
                } else {
                    TrackChoice.decode(s)
                        ?.pick(textTracks, { it.lang }, { it.forced }, { it.id })
                        ?.takeIf { !it.selected }
                        ?.let { b.overrideText(it); changed = true }
                }
            }
            if (changed) { p.trackSelectionParameters = b.build(); return }
        }
        if (!appliedAutoPolicy) {
            appliedAutoPolicy = true
            val audioLang = audioTracks.firstOrNull { it.selected }?.lang
            val preferred = settings.languages.firstOrNull()
            if (audioLang != null && audioLang == preferred) {
                p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setPreferredTextLanguages().build()
            }
        }
    }

    private fun TrackSelectionParameters.Builder.overrideAudio(t: TrackOption) = apply {
        val g = t.group ?: return@apply
        setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false).setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, t.index))
    }

    private fun TrackSelectionParameters.Builder.overrideText(t: TrackOption?) = apply {
        if (t?.group == null) clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        else setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setOverrideForType(TrackSelectionOverride(t.group.mediaTrackGroup, t.index))
    }

    fun selectAudio(t: TrackOption, persist: Boolean = true) {
        val p = player ?: return
        if (t.group == null) return
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().overrideAudio(t).build()
        if (persist) persistChoice(audio = TrackChoice(t.lang, id = t.id).encode())
    }

    fun selectText(t: TrackOption?, persist: Boolean = true) {
        val p = player ?: return
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().overrideText(t).build()
        if (persist) persistChoice(subtitle = if (t == null) TrackChoice.OFF else TrackChoice(t.lang, t.forced, t.id).encode())
    }

    private fun persistChoice(audio: String? = null, subtitle: String? = null) {
        if (audio != null) savedAudio = audio
        if (subtitle != null) savedSubtitle = subtitle
        val id = now?.fileId ?: return
        viewModelScope.launch {
            saveNow(force = true)
            repo.saveTrackChoice(id, savedAudio, savedSubtitle, subtitleDelayMs)
        }
    }

    fun changeDelay(deltaMs: Long) = setDelay(subtitleDelayMs + deltaMs, persist = true)

    private fun setDelay(ms: Long, persist: Boolean) {
        subtitleDelayMs = ms.coerceIn(-60_000, 60_000)
        delayUs.set(subtitleDelayMs * 1000)
        if (persist) persistChoice()
    }

    fun setSubtitleSize(scale: Float) {
        subtitleScale = scale
        val size = com.themralex.arca.data.SubtitleSize.entries.minBy { kotlin.math.abs(it.scale - scale) }
        viewModelScope.launch { c.prefs.setSubtitleSize(size) }
    }

    // ------------------------------------------------------------------ transporte

    fun togglePlay() {
        val p = player ?: return
        if (ended) { p.seekTo(0); ended = false }
        if (p.isPlaying) p.pause() else { if (p.playbackState == Player.STATE_IDLE) p.prepare(); p.play() }
    }

    fun pause() = player?.pause()

    fun seekTo(ms: Long) {
        val p = player ?: return
        val target = ms.coerceIn(0, (durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE))
        p.seekTo(target)
        positionMs = target
        if (ended && target < durationMs - 1000) ended = false
    }

    fun skipMs(): Long = settings.skipSeconds * 1000L

    fun seekBy(ms: Long) = seekTo((player?.currentPosition ?: positionMs) + ms)

    fun changeSpeed(v: Float) {
        speed = v
        player?.setPlaybackSpeed(v)
    }

    /** Acelera temporalmente sin reconstruir el reproductor ni cambiar sus pistas o búfer. */
    fun startSpeedBoost() {
        if (speedBoosting) return
        speedBeforeBoost = speed
        speedBoosting = true
        changeSpeed(2f)
    }

    fun stopSpeedBoost() {
        if (!speedBoosting) return
        speedBoosting = false
        changeSpeed(speedBeforeBoost)
    }

    fun cycleResize() {
        resize = Resize.entries[(resize.ordinal + 1) % Resize.entries.size]
    }

    /** Vuelve a montar el reproductor tirando de decodificadores por software. */
    fun retrySoftware() {
        val pos = player?.currentPosition ?: positionMs
        recoveryJob?.cancel()
        releasePlayer()
        software = true
        error = null
        play(pos)
    }

    /**
     * Intenta arreglar el fallo sin molestar. Audio: pasa a FFmpeg (p. ej. el Dolby del Pixel con
     * E-AC3 Atmos; se oye el 5.1 de base). Decodificador ocupado: un segundo intento tras una pausa.
     */
    private fun recover(e: PlaybackException): Boolean {
        val ex = e as? ExoPlaybackException ?: return false
        if (ex.type != ExoPlaybackException.TYPE_RENDERER) return false
        val mime = ex.rendererFormat?.sampleMimeType ?: return false
        val isAudio = MimeTypes.isAudio(mime)
        val canUseFfmpeg = isAudio && !ffmpegAudio && !software &&
            FfmpegLibrary.isAvailable() && FfmpegLibrary.supportsFormat(mime)
        val action = recoveryFor(e.errorCode, isAudio, canUseFfmpeg, decoderRetried)
        when (action) {
            Recovery.NONE -> return false
            Recovery.AUDIO_FFMPEG -> ffmpegAudio = true
            Recovery.RETRY_DECODER -> decoderRetried = true
        }
        recoveryJob?.cancel()
        // Fuera del callback: aquí dentro no se puede soltar el reproductor que avisa.
        recoveryJob = viewModelScope.launch(Dispatchers.Main) {
            if (action == Recovery.RETRY_DECODER) delay(DECODER_RETRY_DELAY_MS)
            rebuildPlayer()
        }
        return true
    }

    /** Rehace el reproductor en el mismo punto y con las mismas pistas. */
    private fun rebuildPlayer() {
        val old = player ?: return
        val n = now ?: return
        val pos = old.currentPosition
        val params = old.trackSelectionParameters
        // Se lee aquí, no al fallar: si durante la espera se salió de la app, sigue en pausa.
        val playing = old.playWhenReady
        releasePlayer()
        val p = ensurePlayer()
        p.trackSelectionParameters = params
        p.setMediaItem(mediaItem(n), pos)
        p.prepare()
        p.playWhenReady = playing
    }

    fun retry() {
        decoderRetried = false
        val pos = player?.currentPosition ?: positionMs
        error = null
        player?.let { p -> p.prepare(); p.seekTo(pos); p.play() } ?: play(pos)
    }

    fun continueWithoutAudio() {
        val p = player ?: return
        val pos = p.currentPosition
        error = null
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
        p.prepare(); p.seekTo(pos); p.play()
    }

    fun playNext() {
        val next = now?.next ?: return
        saveNow(force = true)
        load(next.id, fromStart = true)
    }

    fun cancelNext() {
        nextCancelled = true
        nextCountdown = null
    }

    private fun onEnded() {
        ended = true
        val id = now?.fileId
        val dur = player?.duration?.takeIf { it > 0 } ?: durationMs
        if (id != null && dur > 0) viewModelScope.launch { repo.saveProgress(id, dur, dur) }
        if (now?.next != null && settings.autoNext && !nextCancelled) playNext()
        else if (now?.next == null) onFinished?.invoke()
    }

    // ------------------------------------------------------------------ reloj y progreso

    private fun startTicker() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (isActive) {
                val p = player
                if (p != null) {
                    positionMs = p.currentPosition.coerceAtLeast(0)
                    bufferedMs = p.bufferedPosition.coerceAtLeast(0)
                    p.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.let { durationMs = it }
                    updateNextCountdown()
                    if (p.isPlaying && System.currentTimeMillis() - lastSave > 5_000) saveNow()
                }
                delay(if (p?.isPlaying == true) 250 else 500)
            }
        }
    }

    private fun updateNextCountdown() {
        val n = now
        if (n?.next == null || !settings.autoNext || nextCancelled || durationMs <= 0) { nextCountdown = null; return }
        val left = durationMs - positionMs
        nextCountdown = if (left in 1..20_000) ((left + 999) / 1000).toInt() else null
    }

    fun saveNow(force: Boolean = false) {
        val id = now?.fileId ?: return
        val p = player ?: return
        val pos = p.currentPosition
        val dur = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        if (!force && pos < 1_000) return
        lastSave = System.currentTimeMillis()
        c.scope.launch { repo.saveProgress(id, pos, dur) }
    }

    // ------------------------------------------------------------------ errores

    private fun explain(e: PlaybackException): PlayError {
        val f = now?.file
        val ex = e as? ExoPlaybackException
        val fmt = ex?.rendererFormat
        val isVideo = fmt?.sampleMimeType?.startsWith("video/") == true
        val isAudio = fmt?.sampleMimeType?.startsWith("audio/") == true
        val details = buildString {
            append(e.errorCodeName)
            ex?.rendererName?.let { append(" · ").append(it) }
            fmt?.let { append("\n").append(it.sampleMimeType).append(" ").append(it.codecs ?: "").append(" ${it.width}×${it.height}") }
            f?.let { append("\n").append(it.name).append(" · ").append(com.themralex.arca.ui.util.Fmt.size(it.size)) }
            e.cause?.message?.let { append("\n").append(it.take(300)) }
        }
        return when (e.errorCode) {
            in DecoderErrors -> {
                val codec = if (isAudio) MediaProbe.audioCodecName(fmt?.sampleMimeType) else
                    MediaProbe.videoCodecName(fmt?.sampleMimeType ?: f?.videoMime, fmt?.codecs) ?: f?.videoCodec ?: "un formato raro"
                val bits = f?.bitDepth?.takeIf { it > 8 && !isAudio }
                val bold = listOfNotNull(codec, bits?.let { "a $it bits" }).joinToString(" ")
                val is4k = (f?.width ?: 0) >= 3200 || (fmt?.width ?: 0) >= 3200
                val couldNotStart = e.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                    e.errorCode == PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED
                val msg = if (couldNotStart) {
                    "El decodificador de § no ha podido arrancar o el sistema se lo ha quitado. Cierra otras apps de vídeo y vuelve a intentarlo."
                } else buildString {
                    append("La pista de ${if (isAudio) "audio" else "vídeo"} va en ")
                    append("§")
                    append(if (software) " y ni por software he podido descodificarla en este teléfono." else " y este teléfono no la descodifica por hardware.")
                    if (!software && !isAudio) {
                        append(" Puedo intentarlo por software")
                        append(if (is4k) ", pero en 4K probablemente se entrecorte." else ".")
                    }
                }
                PlayError(
                    "No puedo con este vídeo", msg, bold, details,
                    canTrySoftware = !software && !isAudio,
                    works = when {
                        isVideo || !isAudio -> "El audio y los subtítulos de este archivo sí funcionan."
                        else -> "El vídeo y los subtítulos sí funcionan: puedo seguir sin sonido."
                    },
                    canSkipAudio = isAudio,
                )
            }
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
            -> PlayError(
                "No encuentro el archivo",
                "Puede que se haya movido o borrado, que la tarjeta SD no esté puesta o que la carpeta ya no me deje leerla.",
                null, details, canTrySoftware = false, works = null,
            )
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            -> PlayError(
                "No sé abrir este archivo",
                "El contenedor (§) está dañado o no lo reconozco. Si se descargó a medias, vuelve a copiarlo.",
                "." + (f?.name?.substringAfterLast('.') ?: now?.uri?.lastPathSegment?.substringAfterLast('.') ?: "?"),
                details, canTrySoftware = false, works = null,
            )
            else -> PlayError(
                "Algo ha fallado al reproducir",
                "No es un fallo que sepa explicar bien. Puedes probar otra vez; si se repite, mira los detalles técnicos.",
                null, details, canTrySoftware = !software, works = null,
            )
        }
    }

    // ------------------------------------------------------------------ fin

    private fun releasePlayer() {
        player?.let { it.removeListener(listener); it.release() }
        player = null
        ticker?.cancel()
    }

    override fun onCleared() {
        stopSpeedBoost()
        saveNow()
        releasePlayer()
    }

    private companion object {
        const val DECODER_RETRY_DELAY_MS = 800L

        val DecoderErrors = setOf(
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED,
        )
    }

    val videoCodecLabel: String?
        get() = now?.file?.let { f -> listOfNotNull(f.videoCodec, f.bitDepth.takeIf { it > 8 }?.let { "$it bits" }).joinToString(" ").ifEmpty { null } }
}

/** Posición inicial al continuar, sin permitir que un retroceso cruce el principio del vídeo. */
internal fun resumeStartPosition(savedPositionMs: Long, rewindSeconds: Int): Long =
    (savedPositionMs - rewindSeconds.coerceAtLeast(0) * 1_000L).coerceAtLeast(0L)
