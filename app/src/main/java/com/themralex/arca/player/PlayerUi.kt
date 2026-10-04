package com.themralex.arca.player

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.provider.OpenableColumns
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.themralex.arca.R
import com.themralex.arca.data.SubtitleSize
import com.themralex.arca.ui.components.AppSheet
import com.themralex.arca.ui.components.EpisodeRow
import com.themralex.arca.ui.components.GlassPill
import com.themralex.arca.ui.components.Overline
import com.themralex.arca.ui.components.PrimaryPill
import com.themralex.arca.ui.components.RoundIcon
import com.themralex.arca.ui.components.SegmentedTabs
import com.themralex.arca.ui.components.SpinRing
import com.themralex.arca.ui.components.label
import com.themralex.arca.ui.components.onClick
import com.themralex.arca.ui.isLandscape
import com.themralex.arca.ui.screens.TechSheet
import com.themralex.arca.ui.theme.AppIcons
import com.themralex.arca.ui.theme.AppTheme
import com.themralex.arca.ui.theme.DisplayFamily
import com.themralex.arca.ui.theme.DisplayM
import com.themralex.arca.ui.theme.MonoText
import com.themralex.arca.ui.theme.TimeText
import com.themralex.arca.ui.util.Fmt
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

private enum class Panel { NONE, SUBS, AUDIO, SPEED }

private enum class DragMode { NONE, SEEK, BRIGHTNESS, VOLUME }

private val Speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

@Composable
fun PlayerScreen(model: PlayerModel, inPip: Boolean, onBack: () -> Unit, onRotate: () -> Unit, forcedLandscape: Boolean) {
    val surface = remember { movableContentOf { m: Modifier, fit: Boolean -> VideoSurface(model, m, fit) } }
    val video: @Composable (Modifier) -> Unit = { m -> surface(m, false) }
    if (inPip) {
        Box(Modifier.fillMaxSize().background(Color.Black)) { surface(Modifier.fillMaxSize(), true) }
        return
    }
    val landscape = isLandscape()
    var controls by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf(Panel.NONE) }
    var interaction by remember { mutableLongStateOf(0L) }
    var flash by remember { mutableStateOf<String?>(null) }
    val settings by model.prefs.collectAsState()
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current

    DisposableEffect(model) {
        onDispose { model.stopSpeedBoost() }
    }

    fun touch() { interaction = System.currentTimeMillis() }

    // Se esconden solos a los 3,5 s si está reproduciendo y no hay panel abierto.
    LaunchedEffect(controls, model.isPlaying, interaction, panel) {
        if (controls && model.isPlaying && panel == Panel.NONE) {
            delay(3_500)
            controls = false
        }
    }
    LaunchedEffect(flash) { if (flash != null) { delay(900); flash = null } }
    BackHandler(panel != Panel.NONE) { panel = Panel.NONE }

    val subPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.addExternalSubtitle(uri, displayName(ctx, uri) ?: "subtitulos.srt")
    }
    val openPicker = { runCatching { subPicker.launch(arrayOf("application/x-subrip", "text/*", "application/octet-stream")) }; Unit }

    val gestures = PlayerGestures(
        model, enabled = !locked && model.error == null,
        onTap = { controls = !controls; touch() },
        onFlash = { flash = it },
        onSpeedBoostStart = {
            if (model.isPlaying) {
                controls = false
                model.startSpeedBoost()
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        },
        onSpeedBoostEnd = model::stopSpeedBoost,
    )

    if (landscape) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            video(Modifier.fillMaxSize())
            GestureLayer(gestures, Modifier.fillMaxSize())
            AnimatedVisibility(controls && !locked && model.error == null, enter = fadeIn(), exit = fadeOut()) {
                LandscapeControls(
                    model, onBack = onBack, onPanel = { panel = it; touch() }, onLock = { locked = true; controls = false },
                    onRotate = if (forcedLandscape) onRotate else null, onInteract = ::touch,
                )
            }
            if (settings.playerProgressBar && !controls && !locked && model.nextCountdown == null) {
                // Una línea de progreso mínima cuando no hay controles.
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(2.dp)) {
                    val f = if (model.durationMs > 0) model.positionMs.toFloat() / model.durationMs else 0f
                    Box(Modifier.fillMaxHeight().fillMaxWidth(f).background(AppTheme.colors.accent.copy(alpha = 0.7f)))
                }
            }
            CommonOverlays(model, locked, controls, flash, onUnlock = { locked = false; controls = true; touch() }, onBack = onBack, landscape = true)
            AnimatedVisibility(
                panel != Panel.NONE, modifier = Modifier.fillMaxSize(),
                enter = fadeIn() + slideInHorizontally { it / 3 }, exit = fadeOut() + slideOutHorizontally { it / 3 },
            ) {
                SidePanel(model, panel, onClose = { panel = Panel.NONE }, onPanel = { panel = it }, onOpenFile = openPicker)
            }
        }
    } else {
        PortraitLayout(
            model, video, gestures, controls, locked, flash,
            onBack = onBack, onRotate = onRotate, onPanel = { panel = it; touch() },
            onLock = { locked = !locked; controls = !locked; touch() },
            onUnlock = { locked = false; controls = true; touch() },
        )
        if (panel != Panel.NONE) {
            AppSheet({ panel = Panel.NONE }) {
                Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
                    PanelContent(model, panel, onPanel = { panel = it }, onOpenFile = openPicker)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ vídeo

/**
 * El vídeo a su tamaño según el modo (ajustar / recortar / estirar), calculado aquí con la
 * proporción real del vídeo, y los subtítulos en una capa aparte a pantalla completa: así
 * «Recortar» no se come los subtítulos por abajo.
 */
@OptIn(UnstableApi::class)
@Composable
private fun VideoSurface(model: PlayerModel, modifier: Modifier, forceFit: Boolean = false) {
    val ctx = LocalContext.current
    val playerView = remember {
        PlayerView(ctx).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            useController = false
            setShutterBackgroundColor(android.graphics.Color.BLACK)
            setKeepContentOnPlayerReset(true)
            keepScreenOn = true
            // El tamaño lo decide Compose; la vista solo rellena lo que le dan.
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
            subtitleView?.visibility = android.view.View.GONE
        }
    }
    val subtitleView = remember {
        val typeface = runCatching { ResourcesCompat.getFont(ctx, R.font.manrope) }.getOrNull()
        SubtitleView(ctx).apply {
            setApplyEmbeddedStyles(false)
            setApplyEmbeddedFontSizes(false)
            setBottomPaddingFraction(0.07f)
            setStyle(
                CaptionStyleCompat(
                    android.graphics.Color.WHITE, android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT,
                    CaptionStyleCompat.EDGE_TYPE_OUTLINE, android.graphics.Color.argb(230, 0, 0, 0), typeface,
                ),
            )
        }
    }
    BoxWithConstraints(modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        val a = model.videoAspect.takeIf { it > 0f } ?: (16f / 9f)
        val cw = maxWidth
        val ch = maxHeight
        val box = if (ch.value > 0f) cw.value / ch.value else a
        val mode = if (forceFit) Resize.FIT else model.resize
        val (w, h) = when (mode) {
            Resize.FIT -> if (a > box) cw to cw / a else ch * a to ch
            Resize.ZOOM -> if (a > box) ch * a to ch else cw to cw / a
            Resize.FILL -> cw to ch
        }
        AndroidView(
            modifier = Modifier.requiredSize(w, h),
            factory = { playerView },
            onRelease = { v -> v.player = null },
        )
        AndroidView(modifier = Modifier.fillMaxSize(), factory = { subtitleView })
    }
    // Nada de `update` en los AndroidView: al girar, movableContentOf mueve este bloque y
    // AndroidView deja de volver a llamarlo, así que los subtítulos se quedaban congelados en
    // la frase del momento del giro. Los efectos sí se mueven con el contenido.
    LaunchedEffect(playerView) { snapshotFlow { model.player }.collect { playerView.player = it } }
    LaunchedEffect(subtitleView) {
        snapshotFlow { model.cues to model.subtitleScale }.collect { (cues, scale) ->
            subtitleView.setCues(cues)
            subtitleView.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * scale)
        }
    }
}

// ------------------------------------------------------------------ gestos

private class PlayerGestures(
    val model: PlayerModel,
    val enabled: Boolean,
    val onTap: () -> Unit,
    val onFlash: (String) -> Unit,
    val onSpeedBoostStart: () -> Unit,
    val onSpeedBoostEnd: () -> Unit,
)

private data class DragState(val mode: DragMode, val value: Float, val seekTarget: Long = 0)

@Composable
private fun GestureLayer(g: PlayerGestures, modifier: Modifier) {
    val ctx = LocalContext.current
    val activity = ctx as? Activity
    val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVol = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var drag by remember { mutableStateOf<DragState?>(null) }
    var boostedGesture by remember { mutableStateOf(false) }
    val gs by rememberUpdatedState(g)
    val skip = remember { (ctx.applicationContext as com.themralex.arca.ArcaApp).container.prefs.settings.value.skipSeconds }
    var sideFlash by remember { mutableStateOf<Pair<Boolean, Int>?>(null) }
    LaunchedEffect(sideFlash) { if (sideFlash != null) { delay(650); sideFlash = null } }

    Box(
        modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    boostedGesture = false
                    val heldForSpeedBoost = withTimeoutOrNull(700L) {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                            if (!change.pressed || change.isConsumed || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                return@withTimeoutOrNull false
                            }
                        }
                    } == null
                    if (heldForSpeedBoost && gs.enabled && gs.model.isPlaying) {
                        boostedGesture = true
                        drag = null
                        gs.onSpeedBoostStart()
                        try {
                            while (true) {
                                // Antes del detector de toques: soltar no debe mostrar los controles.
                                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                                change.consume()
                                if (!change.pressed) break
                            }
                        } finally {
                            // También al cancelarse este detector (giro, PiP o cambio de vista).
                            gs.onSpeedBoostEnd()
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { gs.onTap() },
                    onDoubleTap = { o ->
                        if (!gs.enabled) { gs.onTap(); return@detectTapGestures }
                        when {
                            o.x < size.width / 3f -> {
                                gs.model.seekBy(-skip * 1000L)
                                sideFlash = false to ((sideFlash?.takeIf { !it.first }?.second ?: 0) + skip)
                            }
                            o.x > size.width * 2 / 3f -> {
                                gs.model.seekBy(skip * 1000L)
                                sideFlash = true to ((sideFlash?.takeIf { it.first }?.second ?: 0) + skip)
                            }
                            else -> gs.model.togglePlay()
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                var startPos = 0L
                var startValue = 0f
                var side = DragMode.BRIGHTNESS
                var acc = Offset.Zero
                detectDragGestures(
                    onDragStart = { o ->
                        if (boostedGesture) {
                            drag = null
                            return@detectDragGestures
                        }
                        acc = Offset.Zero
                        startPos = gs.model.positionMs
                        val left = o.x < size.width / 2f
                        side = if (left) DragMode.BRIGHTNESS else DragMode.VOLUME
                        startValue = if (left) currentBrightness(activity) else audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol
                        drag = null
                    },
                    onDragEnd = {
                        val d = drag
                        if (!boostedGesture && d?.mode == DragMode.SEEK) gs.model.seekTo(d.seekTarget)
                        drag = null
                    },
                    onDragCancel = { drag = null },
                    onDrag = { change, amount ->
                        if (boostedGesture) {
                            drag = null
                            change.consume()
                            return@detectDragGestures
                        }
                        if (!gs.enabled) return@detectDragGestures
                        change.consume()
                        acc += amount
                        val current = drag
                        val decided = current?.mode ?: when {
                            kotlin.math.abs(acc.x) > kotlin.math.abs(acc.y) * 1.3f && kotlin.math.abs(acc.x) > 12f -> DragMode.SEEK
                            kotlin.math.abs(acc.y) > 12f -> side
                            else -> return@detectDragGestures
                        }
                        drag = when (decided) {
                            DragMode.SEEK -> {
                                val dur = gs.model.durationMs.coerceAtLeast(1)
                                // Todo el ancho = 3 minutos, o la duración si es más corta.
                                val span = minOf(dur, 180_000L)
                                val target = (startPos + (acc.x / size.width) * span).toLong().coerceIn(0, dur)
                                DragState(DragMode.SEEK, 0f, target)
                            }
                            DragMode.BRIGHTNESS -> {
                                val v = (startValue - acc.y / (size.height * 0.8f)).coerceIn(0.01f, 1f)
                                setBrightness(activity, v)
                                DragState(DragMode.BRIGHTNESS, v)
                            }
                            DragMode.VOLUME -> {
                                val v = (startValue - acc.y / (size.height * 0.8f)).coerceIn(0f, 1f)
                                audio.setStreamVolume(AudioManager.STREAM_MUSIC, (v * maxVol).toInt(), 0)
                                DragState(DragMode.VOLUME, v)
                            }
                            DragMode.NONE -> null
                        }
                    },
                )
            },
    ) {
        drag?.let { d -> DragIndicator(d, gs.model, Modifier.align(Alignment.Center)) }
        sideFlash?.let { (forward, secs) ->
            Box(
                Modifier.align(if (forward) Alignment.CenterEnd else Alignment.CenterStart).padding(horizontal = 48.dp)
                    .size(92.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(if (forward) AppIcons.Forward10 else AppIcons.Replay10, null, tint = Color.White, modifier = Modifier.size(26.dp))
                    Text(if (forward) "+$secs s" else "−$secs s", style = label(12.5f, 800), color = Color.White)
                }
            }
        }
    }
}

private fun currentBrightness(a: Activity?): Float {
    val w = a?.window ?: return 0.5f
    val v = w.attributes.screenBrightness
    if (v >= 0) return v
    return runCatching {
        android.provider.Settings.System.getInt(a.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS) / 255f
    }.getOrDefault(0.5f)
}

private fun setBrightness(a: Activity?, v: Float) {
    val w = a?.window ?: return
    w.attributes = w.attributes.apply { screenBrightness = v }
}

@Composable
private fun DragIndicator(d: DragState, model: PlayerModel, modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(shape).background(Color(0xFF080A0D).copy(alpha = 0.72f)).border(1.dp, Color.White.copy(alpha = 0.12f), shape)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (d.mode) {
            DragMode.SEEK -> {
                val delta = d.seekTarget - model.positionMs
                Text(Fmt.clock(d.seekTarget), style = TimeText.copy(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold), color = Color.White)
                Text(
                    (if (delta >= 0) "+" else "−") + Fmt.clockShort(kotlin.math.abs(delta)),
                    style = TimeText.copy(fontSize = 12.sp), color = AppTheme.colors.textMuted, modifier = Modifier.padding(top = 2.dp),
                )
            }
            DragMode.BRIGHTNESS, DragMode.VOLUME -> {
                val icon = when {
                    d.mode == DragMode.BRIGHTNESS -> AppIcons.Brightness
                    d.value <= 0.01f -> AppIcons.Mute
                    d.value < 0.5f -> AppIcons.AudioLow
                    else -> AppIcons.Audio
                }
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(10.dp))
                Box(Modifier.width(120.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(d.value).background(AppTheme.colors.accent))
                }
                Text("${(d.value * 100).toInt()} %", style = label(11.5f, 700), color = AppTheme.colors.textMuted, modifier = Modifier.padding(top = 8.dp))
            }
            DragMode.NONE -> Unit
        }
    }
}

// ------------------------------------------------------------------ piezas comunes

@Composable
private fun Glass(size: Dp, modifier: Modifier = Modifier, strong: Boolean = false, onClick: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier.size(size).clip(CircleShape)
            .background(Color.White.copy(alpha = if (strong) 0.16f else 0.10f))
            .border(1.dp, Color.White.copy(alpha = if (strong) 0.26f else 0.15f), CircleShape)
            .onClick(onClick = onClick),
        contentAlignment = Alignment.Center, content = content,
    )
}

@Composable
private fun GlassIcon(icon: ImageVector, desc: String, size: Dp = 44.dp, iconSize: Dp = 19.dp, onClick: () -> Unit) {
    Glass(size, onClick = onClick) { Icon(icon, desc, tint = AppTheme.colors.textPrimary, modifier = Modifier.size(iconSize)) }
}

@Composable
private fun SkipButton(forward: Boolean, size: Dp, onClick: () -> Unit) {
    val skip = (LocalContext.current.applicationContext as com.themralex.arca.ArcaApp).container.prefs.settings.value.skipSeconds
    Glass(size, onClick = onClick) {
        Icon(if (forward) AppIcons.Forward10 else AppIcons.Replay10, if (forward) "Avanzar $skip segundos" else "Retroceder $skip segundos", tint = AppTheme.colors.textPrimary, modifier = Modifier.size(size * 0.52f))
        Text("$skip", style = label(size.value * 0.175f, 800).copy(letterSpacing = (-0.02).em), color = AppTheme.colors.textPrimary, modifier = Modifier.offset(y = 1.dp))
    }
}

@Composable
private fun PlayPause(model: PlayerModel, size: Dp) {
    Glass(size, Modifier.shadow(18.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black), strong = true, onClick = model::togglePlay) {
        if (model.buffering && !model.isPlaying && model.player?.playWhenReady == true) SpinRing(size = size * 0.4f)
        else Icon(
            when {
                model.ended -> AppIcons.Replay10
                model.isPlaying -> AppIcons.Pause
                else -> AppIcons.Play
            },
            if (model.isPlaying) "Pausar" else "Reproducir", tint = Color.White, modifier = Modifier.size(size * 0.33f),
        )
    }
}

/** Barra de búsqueda: fondo, buffer, reproducido en accent y pomo blanco de 15 dp. */
@Composable
private fun SeekBar(model: PlayerModel, modifier: Modifier = Modifier, onInteract: () -> Unit = {}) {
    var scrub by remember { mutableStateOf<Float?>(null) }
    val accent = AppTheme.colors.accent
    val dur = model.durationMs.coerceAtLeast(1)
    val played = scrub ?: (model.positionMs.toFloat() / dur)
    val buffered = model.bufferedMs.toFloat() / dur
    val m by rememberUpdatedState(model)
    val dens = LocalDensity.current
    Box(
        modifier.height(28.dp)
            .pointerInput(Unit) {
                detectTapGestures { o -> m.seekTo((o.x / size.width * m.durationMs).toLong()); onInteract() }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> scrub = (o.x / size.width).coerceIn(0f, 1f); onInteract() },
                    onDragEnd = { scrub?.let { m.seekTo((it * m.durationMs).toLong()) }; scrub = null },
                    onDragCancel = { scrub = null },
                    onHorizontalDrag = { ch, dx ->
                        ch.consume()
                        scrub = ((scrub ?: 0f) + dx / size.width).coerceIn(0f, 1f)
                        onInteract()
                    },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(Modifier.fillMaxWidth().height(16.dp)) {
            val h = with(dens) { 5.dp.toPx() }
            val y = (size.height - h) / 2
            val r = CornerRadius(h / 2)
            drawRoundRect(Color.White.copy(alpha = 0.2f), Offset(0f, y), Size(size.width, h), r)
            drawRoundRect(Color.White.copy(alpha = 0.32f), Offset(0f, y), Size(size.width * buffered.coerceIn(0f, 1f), h), r)
            drawRoundRect(accent, Offset(0f, y), Size(size.width * played.coerceIn(0f, 1f), h), r)
            val knob = with(dens) { (if (scrub != null) 9.5.dp else 7.5.dp).toPx() }
            drawCircle(Color.Black.copy(alpha = 0.35f), knob + 2f, Offset(size.width * played.coerceIn(0f, 1f), size.height / 2 + 2f))
            drawCircle(Color.White, knob, Offset(size.width * played.coerceIn(0f, 1f), size.height / 2))
        }
    }
    scrub?.let { s ->
        // Vista previa del tiempo al arrastrar.
        Box(Modifier.fillMaxWidth()) {
            Text(
                Fmt.clock((s * model.durationMs).toLong()), style = TimeText.copy(fontSize = 13.sp, fontWeight = FontWeight.ExtraBold), color = Color.White,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun TimeRow(model: PlayerModel, modifier: Modifier = Modifier, compact: Boolean = false, onInteract: () -> Unit = {}) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (compact) Fmt.clockShort(model.positionMs) else Fmt.clock(model.positionMs),
            style = TimeText.copy(fontSize = if (compact) 11.sp else 12.sp), color = Color(0xFFE4E7EC),
        )
        Spacer(Modifier.width(if (compact) 10.dp else 14.dp))
        Box(Modifier.weight(1f)) { SeekBar(model, Modifier.fillMaxWidth(), onInteract) }
        Spacer(Modifier.width(if (compact) 10.dp else 14.dp))
        val left = (model.durationMs - model.positionMs).coerceAtLeast(0)
        Text(
            "-" + if (compact) Fmt.clockShort(left) else Fmt.clock(left),
            style = TimeText.copy(fontSize = if (compact) 11.sp else 12.sp), color = AppTheme.colors.textMuted,
        )
    }
}

/** "ES 5.1 | SUB ES". */
@Composable
private fun TrackPill(model: PlayerModel, onClick: () -> Unit) {
    val audio = model.audioTracks.firstOrNull { it.selected }?.shortLabel
    val sub = model.textTracks.firstOrNull { it.selected }?.shortLabel
    Row(
        Modifier.height(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f)).border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape)
            .onClick(onClick = onClick).padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(audio ?: "Sin audio", style = label(12.5f, 800), color = AppTheme.colors.textPrimary)
        Box(Modifier.padding(horizontal = 8.dp).width(1.dp).height(16.dp).background(Color.White.copy(alpha = 0.22f)))
        Text(sub ?: "SIN SUBS", style = label(12.5f, 800), color = if (sub != null) AppTheme.colors.accent else AppTheme.colors.textMuted)
    }
}

// ------------------------------------------------------------------ horizontal

@Composable
private fun LandscapeControls(
    model: PlayerModel,
    onBack: () -> Unit,
    onPanel: (Panel) -> Unit,
    onLock: () -> Unit,
    onRotate: (() -> Unit)?,
    onInteract: () -> Unit,
) {
    val n = model.now
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(120.dp).background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.72f), 0.55f to Color.Black.copy(alpha = 0.3f), 1f to Color.Transparent)))
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(170.dp)
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.48f to Color.Black.copy(alpha = 0.44f), 1f to Color.Black.copy(alpha = 0.82f))),
        )
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 24.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                GlassIcon(AppIcons.Back, "Volver", onClick = onBack)
                Column(Modifier.weight(1f)) {
                    if (!n?.overline.isNullOrEmpty()) {
                        Text(n!!.overline, style = label(11f, 700).copy(letterSpacing = 0.06.em), color = AppTheme.colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        n?.title ?: "", style = TextStyle(fontFamily = DisplayFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = (-0.02).em),
                        color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassIcon(AppIcons.Subtitles, "Subtítulos") { onPanel(Panel.SUBS) }
                    GlassIcon(AppIcons.Audio, "Pista de audio") { onPanel(Panel.AUDIO) }
                    if (onRotate != null) GlassIcon(AppIcons.Rotate, "Volver a vertical", onClick = onRotate)
                    GlassIcon(AppIcons.Lock, "Bloquear controles", onClick = onLock)
                }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(34.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                SkipButton(false, 54.dp) { model.seekBy(-model.skipMs()); onInteract() }
                PlayPause(model, 78.dp)
                SkipButton(true, 54.dp) { model.seekBy(model.skipMs()); onInteract() }
            }
            Spacer(Modifier.weight(1f))
            TimeRow(model, Modifier.fillMaxWidth(), onInteract = onInteract)
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                n?.next?.let { next ->
                    GlassPill("Siguiente · ${next.code} ${next.title ?: ""}".trim(), model::playNext, icon = AppIcons.SkipNext, height = 44.dp, fontSize = 12.5f)
                }
                Spacer(Modifier.weight(1f))
                GlassPill(Fmt.speed(model.speed), { onPanel(Panel.SPEED) }, height = 44.dp, fontSize = 12.5f)
                TrackPill(model) { onPanel(Panel.SUBS) }
                GlassIcon(AppIcons.Fit, "Ajustar a la pantalla: ${model.resize.label}", onClick = { model.cycleResize(); onInteract() })
            }
        }
    }
}

// ------------------------------------------------------------------ vertical

@Composable
private fun PortraitLayout(
    model: PlayerModel,
    video: @Composable (Modifier) -> Unit,
    gestures: PlayerGestures,
    controls: Boolean,
    locked: Boolean,
    flash: String?,
    onBack: () -> Unit,
    onRotate: () -> Unit,
    onPanel: (Panel) -> Unit,
    onLock: () -> Unit,
    onUnlock: () -> Unit,
) {
    val n = model.now
    val c = AppTheme.colors
    Column(Modifier.fillMaxSize().background(c.bgPlayer).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(AppIcons.Back, "Volver", onBack, tint = c.textPrimary)
            Text(
                n?.overline ?: "", style = label(11f, 700).copy(letterSpacing = 0.06.em), color = c.textMuted,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            )
            RoundIcon(AppIcons.Fit, "Pantalla completa", onRotate, tint = c.textPrimary, iconSize = 20.dp)
        }
        val shape = RoundedCornerShape(16.dp)
        Box(
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth()
                .aspectRatio(model.videoAspect.coerceIn(1.2f, 2.4f))
                .clip(shape).background(Color.Black).border(1.dp, Color.White.copy(alpha = 0.08f), shape),
        ) {
            video(Modifier.fillMaxSize())
            GestureLayer(gestures, Modifier.fillMaxSize())
            androidx.compose.animation.AnimatedVisibility(controls && !locked && model.error == null, enter = fadeIn(), exit = fadeOut()) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f))) {
                    Row(
                        Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SkipButton(false, 46.dp) { model.seekBy(-model.skipMs()) }
                        PlayPause(model, 66.dp)
                        SkipButton(true, 46.dp) { model.seekBy(model.skipMs()) }
                    }
                    TimeRow(model, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), compact = true)
                }
            }
            CommonOverlays(model, locked, controls, flash, onUnlock, onBack, landscape = false)
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding()) {
            Text(n?.title ?: "", style = DisplayM, color = c.textHi, modifier = Modifier.padding(top = 18.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            n?.subtitle?.let { Text(it, style = label(12.5f, 500), color = c.textMuted, modifier = Modifier.padding(top = 6.dp)) }
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val sub = model.textTracks.firstOrNull { it.selected }?.shortLabel ?: "SIN SUBS"
                val aud = model.audioTracks.firstOrNull { it.selected }?.shortLabel ?: "Audio"
                GlassPill(sub, { onPanel(Panel.SUBS) }, icon = AppIcons.Subtitles, height = 42.dp, fontSize = 12.5f)
                GlassPill(aud, { onPanel(Panel.AUDIO) }, icon = AppIcons.Audio, height = 42.dp, fontSize = 12.5f)
                GlassPill(Fmt.speed(model.speed), { onPanel(Panel.SPEED) }, height = 42.dp, fontSize = 12.5f)
                RoundIcon(
                    if (locked) AppIcons.Unlock else AppIcons.Lock, if (locked) "Desbloquear" else "Bloquear", onLock, size = 42.dp, iconSize = 17.dp,
                    glass = true, tint = if (locked) c.accent else c.textPrimary,
                )
            }
            model.nextCountdown?.let { secs -> NextUpCard(model, secs, Modifier.padding(top = 16.dp)) }
            model.audioWarning?.let { w -> WarningLine(w, Modifier.padding(top = 14.dp)) }
            val show = n?.show
            if (show != null) {
                Overline("A continuación", Modifier.padding(top = 22.dp, bottom = 10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    n.upcoming.forEach { e -> EpisodeRow(show.title, e, onClick = { model.load(e.id, fromStart = true) }) }
                    AllEpisodesRow(n.episode?.season ?: 1, show.episodes.count { it.season == (n.episode?.season ?: 1) }, onBack)
                }
            } else if (n?.file != null) {
                n.movie?.plot?.let { Text(it, style = label(13f, 500).copy(lineHeight = 19.sp), color = Color(0xFFB9BFC8), modifier = Modifier.padding(top = 18.dp)) }
                Spacer(Modifier.height(16.dp))
                TechSheet(n.file, model.audioTracks.map { com.themralex.arca.data.model.TrackInfo(lang = it.lang, codec = it.source) }, emptyList(), emptyList())
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AllEpisodesRow(season: Int, count: Int, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.035f)).border(1.dp, Color.White.copy(alpha = 0.06f), shape)
            .onClick(onClick = onClick).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(108.dp, 61.dp).clip(RoundedCornerShape(9.dp)).background(Color.White.copy(alpha = 0.03f)),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawRoundRect(
                    Color.White.copy(alpha = 0.16f), cornerRadius = CornerRadius(9.dp.toPx()),
                    style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
                )
            }
            Icon(AppIcons.Lines, null, tint = AppTheme.colors.textMuted, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text("Ver todos los episodios", style = label(13f, 700), color = AppTheme.colors.textPrimary)
            Text("Temporada $season · ${Fmt.plural(count, "episodio", "episodios")}", style = label(11f, 500), color = AppTheme.colors.textFaint, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

// ------------------------------------------------------------------ capas comunes

@Composable
private fun BoxScope.CommonOverlays(
    model: PlayerModel, locked: Boolean, controls: Boolean, flash: String?,
    onUnlock: () -> Unit, onBack: () -> Unit, landscape: Boolean,
) {
    AnimatedVisibility(
        model.speedBoosting, Modifier.align(Alignment.TopCenter).padding(top = if (landscape) 36.dp else 18.dp),
        enter = fadeIn(), exit = fadeOut(),
    ) {
        SpeedBoostIndicator()
    }
    if (model.buffering && model.isPlaying.not() && model.player?.playWhenReady == true && !controls && model.error == null) {
        SpinRing(Modifier.align(Alignment.Center), size = 44.dp)
    }
    if (locked) {
        var showUnlock by remember { mutableStateOf(true) }
        LaunchedEffect(controls) { showUnlock = true; delay(2_500); showUnlock = false }
        AnimatedVisibility(showUnlock || controls, Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp), enter = fadeIn(), exit = fadeOut()) {
            GlassPill("Desbloquear", onUnlock, icon = AppIcons.Unlock, height = 44.dp, fontSize = 13f)
        }
    }
    if (landscape) {
        model.nextCountdown?.let { secs ->
            NextUpCard(model, secs, Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.displayCutout).padding(end = 24.dp, bottom = if (controls) 84.dp else 24.dp).widthIn(max = 360.dp))
        }
        model.audioWarning?.let { w -> if (controls) WarningLine(w, Modifier.align(Alignment.TopCenter).padding(top = 76.dp)) }
    }
    model.error?.let { e -> ErrorOverlay(model, e, onBack, landscape) }
    flash?.let {
        Text(
            it, style = label(13f, 700), color = Color.White,
            modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
    // El modo de ajuste se anuncia al cambiarlo.
    var lastResize by remember { mutableStateOf(model.resize) }
    var resizeFlash by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(model.resize) {
        if (model.resize != lastResize) { lastResize = model.resize; resizeFlash = model.resize.label; delay(900); resizeFlash = null }
    }
    resizeFlash?.let {
        Text(
            it, style = label(13f, 700), color = Color.White,
            modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun SpeedBoostIndicator() {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.clip(shape).background(Color.Black.copy(alpha = 0.72f)).border(1.dp, Color.White.copy(alpha = 0.16f), shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(AppIcons.Speed, null, tint = Color.White, modifier = Modifier.size(17.dp))
        Text("2×  »", style = label(14f, 800), color = Color.White)
    }
}

@Composable
private fun WarningLine(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.6f)).border(1.dp, AppTheme.colors.resume.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Warning, null, tint = AppTheme.colors.resume, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = label(12f, 600), color = AppTheme.colors.textPrimary)
    }
}

/** Aviso de siguiente episodio en los últimos 20 segundos. */
@Composable
private fun NextUpCard(model: PlayerModel, secs: Int, modifier: Modifier = Modifier) {
    val next = model.now?.next ?: return
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(shape).background(Color(0xFF0C0E12).copy(alpha = 0.9f)).border(1.dp, Color.White.copy(alpha = 0.12f), shape).padding(14.dp),
    ) {
        Text("Siguiente episodio en $secs s", style = label(11f, 700).copy(letterSpacing = 0.04.em), color = AppTheme.colors.textMuted)
        Text(
            "${next.code} · ${next.displayTitle}", style = label(14f, 800), color = AppTheme.colors.textPrimary,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
        )
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryPill("Ver ahora", model::playNext, icon = AppIcons.Play, height = 40.dp)
            GlassPill("Cancelar", model::cancelNext, height = 40.dp, fontSize = 13f)
        }
    }
}

@Composable
private fun BoxScope.ErrorOverlay(model: PlayerModel, e: PlayError, onBack: () -> Unit, landscape: Boolean) {
    val c = AppTheme.colors
    var details by remember(e) { mutableStateOf(false) }
    Box(
        Modifier.matchParentSize().background(
            Brush.verticalGradient(listOf(Color(0xFF0E1519), c.bgPlayer)),
        ).pointerInput(Unit) { detectTapGestures { } },
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .then(if (landscape) Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 24.dp, vertical = 18.dp) else Modifier.padding(14.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (landscape) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    GlassIcon(AppIcons.Back, "Volver", onClick = onBack)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(model.now?.overline ?: "", style = label(11f, 700).copy(letterSpacing = 0.06.em), color = c.textMuted, maxLines = 1)
                        Text(
                            model.now?.title ?: "", style = TextStyle(fontFamily = DisplayFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp),
                            color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
            val shape = RoundedCornerShape(20.dp)
            Column(
                Modifier.widthIn(max = 500.dp).fillMaxWidth().clip(shape)
                    .background(Brush.verticalGradient(listOf(Color(0xFF181B21), Color(0xFF111317))))
                    .border(1.dp, c.resume.copy(alpha = 0.35f), shape).padding(if (landscape) 28.dp else 18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(if (landscape) 44.dp else 38.dp).clip(RoundedCornerShape(12.dp)).background(c.resume.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                        Icon(AppIcons.Warning, null, tint = c.resume, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(e.title, style = DisplayM.copy(fontSize = if (landscape) 25.sp else 21.sp), color = c.textHi)
                }
                val msg = buildAnnotatedString {
                    val parts = e.message.split('§')
                    parts.forEachIndexed { i, s ->
                        append(s)
                        if (i < parts.lastIndex && e.bold != null) withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.ExtraBold)) { append(e.bold) }
                    }
                }
                Text(msg, style = label(13.5f, 500).copy(lineHeight = 20.sp), color = c.textSecondary, modifier = Modifier.padding(top = 14.dp))
                model.now?.file?.name?.let { name ->
                    Row(
                        Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.05f))
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(AppIcons.File, null, tint = c.textMuted, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(name, style = MonoText.copy(fontSize = 11.5.sp), color = Color(0xFFD6DAE0), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (details) {
                    Text(
                        e.details, style = MonoText.copy(fontSize = 10.5.sp, lineHeight = 15.sp), color = c.textMuted,
                        modifier = Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.35f)).padding(12.dp),
                    )
                }
                Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    when {
                        e.canTrySoftware -> PrimaryPill("Probar por software", model::retrySoftware, height = 46.dp)
                        e.canSkipAudio -> PrimaryPill("Seguir sin audio", model::continueWithoutAudio, height = 46.dp)
                        else -> PrimaryPill("Reintentar", model::retry, height = 46.dp)
                    }
                    GlassPill(if (details) "Ocultar detalles" else "Detalles técnicos", { details = !details }, height = 46.dp, fontSize = 13f)
                    Text(
                        "Volver", style = label(13f, 700), color = c.textMuted,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).onClick(onClick = onBack).padding(horizontal = 12.dp, vertical = 12.dp),
                    )
                }
                if (e.works != null) {
                    Box(Modifier.padding(top = 18.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                    Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(c.success))
                        Spacer(Modifier.width(9.dp))
                        Text(e.works, style = label(12f, 500), color = c.textMuted)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ panel de pistas

@Composable
private fun SidePanel(model: PlayerModel, panel: Panel, onClose: () -> Unit, onPanel: (Panel) -> Unit, onOpenFile: () -> Unit) {
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxHeight().background(Color.Black.copy(alpha = 0.45f)).pointerInput(Unit) { detectTapGestures { onClose() } }) {
            Row(
                Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(start = 24.dp, top = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIcon(AppIcons.Close, "Cerrar", onClick = onClose)
                Spacer(Modifier.width(14.dp))
                val n = model.now
                Text(
                    listOfNotNull(n?.title, n?.episode?.let { "T${it.season} · ${it.code}" }).joinToString(" · "),
                    style = label(12.5f, 700), color = AppTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(
            Modifier.width(372.dp).fillMaxHeight().background(Color(0xFF111317).copy(alpha = 0.97f))
                .border(1.dp, Color.White.copy(alpha = 0.06f))
                .windowInsetsPadding(WindowInsets.displayCutout)
                .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp),
        ) {
            PanelContent(model, panel, onPanel, onOpenFile)
        }
    }
}

@Composable
private fun ColumnScope.PanelContent(model: PlayerModel, panel: Panel, onPanel: (Panel) -> Unit, onOpenFile: () -> Unit) {
    val c = AppTheme.colors
    if (panel == Panel.SPEED) {
        Text("Velocidad", style = DisplayM.copy(fontSize = 20.sp), color = c.textHi, modifier = Modifier.padding(bottom = 12.dp))
        Speeds.forEach { s ->
            TrackRow(Fmt.speed(s) + if (s == 1f) " · normal" else "", null, model.speed == s, true) { model.changeSpeed(s) }
        }
        return
    }
    SegmentedTabs(listOf("Subtítulos", "Audio"), if (panel == Panel.AUDIO) 1 else 0, { onPanel(if (it == 0) Panel.SUBS else Panel.AUDIO) }, height = 38.dp)
    Spacer(Modifier.height(10.dp))
    if (panel == Panel.SUBS) {
        TrackRow("Ninguno", null, model.textTracks.none { it.selected }, true) { model.selectText(null) }
        model.textTracks.forEach { t -> TrackRow(t.label, t.source, t.selected, t.supported) { model.selectText(t) } }
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp))
                .dashedBorder()
                .onClick(onClick = onOpenFile).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.Plus, null, tint = c.textMuted, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(10.dp))
            Text("Abrir un .srt o .ass del teléfono", style = label(13f, 600), color = c.textSecondary)
        }
        Box(Modifier.padding(vertical = 16.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Retardo", style = label(13.5f, 700), color = c.textPrimary)
                Text("Si van adelantados, réstale", style = label(11f, 500), color = c.textFaint, modifier = Modifier.padding(top = 2.dp))
            }
            GlassIcon(AppIcons.Minus, "Restar 0,1 s", size = 40.dp, iconSize = 16.dp) { model.changeDelay(-100) }
            Text(
                Fmt.delay(model.subtitleDelayMs), style = TimeText.copy(fontSize = 14.sp, fontWeight = FontWeight.ExtraBold), color = c.textPrimary,
                modifier = Modifier.width(78.dp).clip(RoundedCornerShape(8.dp)).onClick { model.changeDelay(-model.subtitleDelayMs) }.padding(vertical = 8.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            GlassIcon(AppIcons.Plus, "Sumar 0,1 s", size = 40.dp, iconSize = 16.dp) { model.changeDelay(100) }
        }
        Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Tamaño", style = label(13.5f, 700), color = c.textPrimary, modifier = Modifier.weight(1f))
            Box(Modifier.width(150.dp)) {
                SegmentedTabs(
                    SubtitleSize.entries.map { it.label },
                    SubtitleSize.entries.indexOfFirst { kotlin.math.abs(it.scale - model.subtitleScale) < 0.01f }.coerceAtLeast(0),
                    { model.setSubtitleSize(SubtitleSize.entries[it].scale) }, height = 30.dp,
                )
            }
        }
    } else {
        if (model.audioTracks.isEmpty()) Text("Este archivo no tiene pistas de audio.", style = label(13f, 500), color = c.textMuted, modifier = Modifier.padding(vertical = 12.dp))
        model.audioTracks.forEach { t ->
            TrackRow(t.label, if (t.supported) t.source else "no compatible", t.selected, t.supported) { model.selectAudio(t) }
        }
    }
}

@Composable
private fun TrackRow(text: String, source: String?, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 1.dp).clip(shape)
            .background(if (selected) c.accent.copy(alpha = 0.10f) else Color.Transparent)
            .border(1.dp, if (selected) c.accent.copy(alpha = 0.8f) else Color.Transparent, shape)
            .onClick(enabled, onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(24.dp)) { if (selected) Icon(AppIcons.Check, null, tint = c.accent, modifier = Modifier.size(15.dp)) }
        Text(
            text, style = label(13.5f, if (selected) 800 else 600),
            color = when {
                !enabled -> c.textDisabled
                selected -> Color.White
                else -> c.textSecondary
            },
            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (source != null) Text(source, style = label(11f, 600), color = c.textFaint)
    }
}

private fun Modifier.dashedBorder(): Modifier = drawBehind {
    drawRoundRect(
        Color.White.copy(alpha = 0.16f), cornerRadius = CornerRadius(12.dp.toPx()),
        style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
    )
}

private fun displayName(ctx: Context, uri: Uri): String? = runCatching {
    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}.getOrNull()
