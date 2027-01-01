package com.themralex.arca.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.themralex.arca.BuildConfig
import com.themralex.arca.data.AbsoluteMode
import com.themralex.arca.data.DecoderMode
import com.themralex.arca.data.Settings
import com.themralex.arca.data.SubtitleSize
import com.themralex.arca.data.db.ProfileEntity
import com.themralex.arca.data.model.Library
import com.themralex.arca.data.parse.Languages
import com.themralex.arca.data.update.UpdateState
import com.themralex.arca.ui.LocalContainer
import com.themralex.arca.ui.Nav
import com.themralex.arca.ui.components.AppSheet
import com.themralex.arca.ui.components.AppSwitch
import com.themralex.arca.ui.components.AppTextField
import com.themralex.arca.ui.components.ArtBox
import com.themralex.arca.ui.components.Avatar
import com.themralex.arca.ui.components.BackBar
import com.themralex.arca.ui.components.CheckBox
import com.themralex.arca.ui.components.GlassPill
import com.themralex.arca.ui.components.IconTile
import com.themralex.arca.ui.components.Overline
import com.themralex.arca.ui.components.PrimaryPill
import com.themralex.arca.ui.components.ProfileColors
import com.themralex.arca.ui.components.RadioDot
import com.themralex.arca.ui.components.SegmentedTabs
import com.themralex.arca.ui.components.SettingsGroup
import com.themralex.arca.ui.components.SettingsRow
import com.themralex.arca.ui.components.SheetContent
import com.themralex.arca.ui.components.TopTitleBar
import com.themralex.arca.ui.components.label
import com.themralex.arca.ui.components.onClick
import com.themralex.arca.ui.theme.AppColors
import com.themralex.arca.ui.theme.AppIcons
import com.themralex.arca.ui.theme.AppTheme
import com.themralex.arca.ui.theme.DisplayM
import com.themralex.arca.ui.theme.DisplayS
import com.themralex.arca.ui.theme.onArt
import com.themralex.arca.ui.util.Fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val LanguageChoices = listOf("es", "en", "fr", "de", "it", "pt", "ca", "ja", "ko")

private enum class SettingsSheet { NONE, DECODER, LANGUAGE, CACHE, TMDB_KEY, META_LANG, META_CLEAR, ABSOLUTE }

private val ResumeRewindChoices = listOf(10, 5, 3, 0)
private val SkipChoices = listOf(5, 10, 15, 30)

/** Subpáginas de Ajustes. La portada solo resume; cada opción vive en un único sitio. */
private enum class Page(val title: String, val icon: ImageVector, val about: String, val tone: (AppColors) -> Color) {
    SCAN("Exploración", AppIcons.Refresh, "Cuándo y cómo busco vídeos nuevos", { it.toneScan }),
    PLAYBACK("Reproducción", AppIcons.Play, "Cómo continúan y se controlan tus vídeos", { it.tonePlayback }),
    AUDIO("Audio y subtítulos", AppIcons.Subtitles, "En qué idioma escuchas y lees", { it.toneAudio }),
    DETAILS("Fichas y spoilers", AppIcons.EyeOff, "Qué se enseña antes de que lo veas", { it.toneDetails }),
    ONLINE("Carátulas y datos", AppIcons.Image, "Imágenes, nombres y sinopsis de internet", { it.toneOnline }),
    STORAGE("Almacenamiento", AppIcons.Database, "Lo que Arca guarda en este teléfono", { it.toneStorage }),
    ABOUT("Acerca de Arca", AppIcons.Info, "Versión y actualizaciones", { it.toneNeutral }),
}

@Composable
fun SettingsScreen(nav: Nav, pageName: String? = null) {
    val c = LocalContainer.current
    val s by c.prefs.settings.collectAsStateWithLifecycle()
    val folders by c.repo.folders.collectAsStateWithLifecycle()
    val review by c.repo.reviewCount.collectAsStateWithLifecycle()
    val profile by c.repo.currentProfile.collectAsStateWithLifecycle()
    val library by c.repo.library.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var sheet by remember { mutableStateOf(SettingsSheet.NONE) }
    val update by c.updater.state.collectAsStateWithLifecycle()
    var autoUpdate by remember { mutableStateOf(c.updater.auto) }
    var cache by remember { mutableLongStateOf(-1L) }
    var metaSize by remember { mutableLongStateOf(-1L) }
    LaunchedEffect(sheet) {
        cache = withContext(Dispatchers.IO) { c.probe.cacheSize() }
        metaSize = withContext(Dispatchers.IO) { c.meta.cacheSize() }
    }

    // Cada subpágina es un destino de navegación: anima y recuerda su desplazamiento como el resto.
    val page = Page.entries.firstOrNull { it.name == pageName }
    val scroll = rememberScrollState()
    val colors = AppTheme.colors
    val lights = page?.tone?.invoke(colors)?.let { listOf(it, it, it) }
        ?: listOf(colors.toneDetails, colors.toneAudio, colors.tonePlayback)
    Column(
        Modifier.fillMaxSize().ambientLight(lights) { scroll.value }.verticalScroll(scroll)
            .padding(top = statusTop()).padding(horizontal = 16.dp),
    ) {
        val current = page
        if (current == null) {
            TopTitleBar("Ajustes") {
                Avatar(profile?.name ?: "", profile?.color ?: 0xFF3A3F6BL, onClick = nav::profiles)
            }
        } else {
            BackBar(null, nav::back)
            PageHeader(current)
        }
        Column(Modifier.widthIn(max = 640.dp)) {
            val tint = current?.tone?.invoke(AppTheme.colors)
            when (current) {
                null -> {
                    LibraryHeader(library, s.spoilerFree, folders.size, review, nav)
                    Section("Preferencias") {
                        PageRow(Page.PLAYBACK, playbackSummary(s), divider = false) { nav.settingsPage(it.name) }
                        PageRow(Page.AUDIO, "${languagesLabel(s.languages)} · subtítulos ${s.subtitleSize.label}") { nav.settingsPage(it.name) }
                        PageRow(Page.DETAILS, if (s.spoilerFree) "Ocultando lo que no has visto" else "Se muestra todo") { nav.settingsPage(it.name) }
                    }
                    Section("Contenido y datos") {
                        PageRow(Page.SCAN, if (s.scanOnOpen) "Al abrir la app" else "Sin exploración al abrir", divider = false) { nav.settingsPage(it.name) }
                        PageRow(Page.ONLINE, if (s.tmdbEffectiveKey.isBlank()) "Falta la clave de TMDB" else "TMDB conectado") { nav.settingsPage(it.name) }
                        PageRow(Page.STORAGE, if (cache >= 0 && metaSize >= 0) "${Fmt.size(cache + metaSize)} en uso" else "Calculando…") { nav.settingsPage(it.name) }
                    }
                    Section(null) {
                        PageRow(Page.ABOUT, "Versión ${BuildConfig.VERSION_NAME}", divider = false) { nav.settingsPage(it.name) }
                    }
                }
                Page.SCAN -> Section(null) {
                    SwitchRow(
                        "Explorar al abrir la app", "Busca archivos nuevos en tus carpetas", s.scanOnOpen, divider = false,
                        icon = AppIcons.Refresh, iconTint = tint,
                    ) { v ->
                        scope.launch { c.prefs.setScanOnOpen(v) }
                    }
                    SwitchRow(
                        "Ignorar muestras y extras", "Deja fuera tráilers, «sample» y similares", s.ignoreSamples,
                        icon = AppIcons.Filter, iconTint = tint,
                    ) { v ->
                        scope.launch { c.prefs.setIgnoreSamples(v); c.scanner.start() }
                    }
                }
                Page.PLAYBACK -> {
                    Section("Continuidad") {
                        SwitchRow(
                            "Reanudar donde lo dejé", null, s.resume, divider = false,
                            icon = AppIcons.History, iconTint = tint,
                        ) { v -> scope.launch { c.prefs.setResume(v) } }
                        SegmentedRow(
                            "Retroceder al reanudar", ResumeRewindChoices.map { if (it == 0) "Nada" else "$it s" },
                            ResumeRewindChoices.indexOf(s.resumeRewindSeconds).coerceAtLeast(0), enabled = s.resume,
                            icon = AppIcons.Replay10, iconTint = tint,
                        ) { i -> scope.launch { c.prefs.setResumeRewindSeconds(ResumeRewindChoices[i]) } }
                        SwitchRow(
                            "Siguiente episodio automático", null, s.autoNext,
                            icon = AppIcons.SkipNext, iconTint = tint,
                        ) { v -> scope.launch { c.prefs.setAutoNext(v) } }
                    }
                    Section("Controles") {
                        SegmentedRow(
                            "Salto con doble toque", SkipChoices.map { "$it s" }, SkipChoices.indexOf(s.skipSeconds), divider = false,
                            icon = AppIcons.Forward10, iconTint = tint,
                        ) { i ->
                            scope.launch { c.prefs.setSkipSeconds(SkipChoices[i]) }
                        }
                        SwitchRow(
                            "Barra de progreso fina", "Visible abajo cuando se ocultan los controles", s.playerProgressBar,
                            icon = AppIcons.Minus, iconTint = tint,
                        ) { v ->
                            scope.launch { c.prefs.setPlayerProgressBar(v) }
                        }
                    }
                    Section("Avanzado") {
                        SettingsRow(
                            "Decodificación", divider = false,
                            subtitle = if (s.decoder == DecoderMode.HARDWARE) "Hardware, con recurso a software" else "Siempre por software",
                            onClick = { sheet = SettingsSheet.DECODER },
                            icon = AppIcons.Monitor, iconTint = tint,
                        )
                    }
                }
                Page.AUDIO -> {
                    Section("Idioma") {
                        SettingsRow(
                            "Idioma preferido", subtitle = languagesLabel(s.languages), divider = false,
                            onClick = { sheet = SettingsSheet.LANGUAGE },
                            icon = AppIcons.Audio, iconTint = tint,
                        )
                    }
                    Section("Subtítulos") {
                        SegmentedRow(
                            "Tamaño", SubtitleSize.entries.map { it.label }, s.subtitleSize.ordinal, divider = false,
                            icon = AppIcons.Subtitles, iconTint = tint,
                        ) { i ->
                            scope.launch { c.prefs.setSubtitleSize(SubtitleSize.entries[i]) }
                        }
                    }
                }
                Page.DETAILS -> Section(null) {
                    SwitchRow(
                        "Sin spoilers", "Oculta foto, título y sinopsis de lo no visto. Ajustable por serie en «⋮»", s.spoilerFree, divider = false,
                        icon = AppIcons.EyeOff, iconTint = tint,
                    ) { v ->
                        scope.launch { c.prefs.setSpoilerFree(v) }
                    }
                    SwitchRow(
                        "Fondo por temporada", "La ficha usa la carátula de la temporada que miras", s.seasonArt,
                        icon = AppIcons.Image, iconTint = tint,
                    ) { v ->
                        scope.launch { c.prefs.setSeasonArt(v) }
                    }
                }
                Page.ONLINE -> {
                    Section("TMDB") {
                        SettingsRow(
                            "Clave de API", divider = false, onClick = { sheet = SettingsSheet.TMDB_KEY },
                            subtitle = when {
                                s.tmdbKey.isNotBlank() -> "Usando tu clave"
                                s.tmdbEffectiveKey.isNotBlank() -> "Incluida en Arca"
                                else -> "Falta: necesaria para bajar carátulas y nombres"
                            },
                            icon = AppIcons.Lock, iconTint = tint,
                        )
                        SettingsRow(
                            "Idioma de los datos", subtitle = com.themralex.arca.ui.components.metaLangName(s.metaLang),
                            onClick = { sheet = SettingsSheet.META_LANG },
                            icon = AppIcons.Lines, iconTint = tint,
                        )
                    }
                    Section("Series") {
                        SettingsRow(
                            "Numeración de corrido", subtitle = absoluteModeLabel(s.absoluteMode), divider = false,
                            onClick = { sheet = SettingsSheet.ABSOLUTE },
                            icon = AppIcons.Sort, iconTint = tint,
                        )
                    }
                    Footnote("La numeración de corrido es típica del anime: archivos del 1 al 138 que TMDB reparte en temporadas.")
                }
                Page.STORAGE -> {
                    Section("Liberar espacio") {
                        SettingsRow(
                            "Miniaturas", value = if (cache >= 0) Fmt.size(cache) else "…", divider = false,
                            subtitle = "Se vuelven a generar al explorar", onClick = { sheet = SettingsSheet.CACHE },
                            icon = AppIcons.Image, iconTint = tint,
                        )
                        SettingsRow(
                            "Datos descargados", value = if (metaSize >= 0) Fmt.size(metaSize) else "…",
                            subtitle = "Carátulas y textos de TMDB", onClick = { sheet = SettingsSheet.META_CLEAR },
                            icon = AppIcons.Download, iconTint = tint,
                        )
                    }
                    Footnote("Borrar estos datos no toca tus archivos ni tu progreso.")
                }
                Page.ABOUT -> {
                    Section("Actualizaciones") {
                        SettingsRow(
                            "Buscar ahora", subtitle = updateLabel(update), divider = false,
                            onClick = { c.updater.check(manual = true) },
                            icon = AppIcons.Refresh, iconTint = tint,
                        )
                        SwitchRow(
                            "Buscar al abrir la app", null, autoUpdate,
                            icon = AppIcons.Clock, iconTint = tint,
                        ) { v -> autoUpdate = v; c.updater.auto = v }
                    }
                    Footnote("Arca solo lee tus archivos: nunca los mueve, renombra ni borra. Todo vive en este teléfono.")
                    Footnote("Versión ${BuildConfig.VERSION_NAME}. Este producto usa la API de TMDB pero no está respaldado ni certificado por TMDB.")
                }
            }
        }
        Spacer(Modifier.height(bottomBarSpace()))
    }

    when (sheet) {
        SettingsSheet.NONE -> Unit
        SettingsSheet.DECODER -> ChoiceSheet(
            "Decodificación",
            listOf(
                "Hardware, con recurso a software" to "Lo más fluido y lo que menos batería gasta. Si el teléfono no puede, lo intento por software.",
                "Siempre por software" to "Para vídeos que se ven mal por hardware. Gasta más batería y en 4K puede entrecortarse.",
            ),
            s.decoder.ordinal, { sheet = SettingsSheet.NONE },
        ) { i -> scope.launch { c.prefs.setDecoder(DecoderMode.entries[i]) }; sheet = SettingsSheet.NONE }
        SettingsSheet.ABSOLUTE -> ChoiceSheet(
            "Series numeradas de corrido",
            listOf(
                "Preguntar cada vez" to "Cuando encuentre una, te enseño lo que dice TMDB y eliges.",
                "Solo los datos" to "La lista se queda como está y bajo el nombre y la foto de cada episodio de su temporada real.",
                "Renumerar la biblioteca" to "Reparto los episodios en sus temporadas, como en TMDB.",
            ),
            s.absoluteMode.ordinal, { sheet = SettingsSheet.NONE },
        ) { i ->
            // Lo de aquí manda: se olvidan las respuestas dadas serie a serie y se rehace el catálogo.
            scope.launch { c.prefs.setAbsoluteMode(AbsoluteMode.entries[i]); c.scanner.rebuildLibrary() }
            sheet = SettingsSheet.NONE
        }
        SettingsSheet.LANGUAGE -> LanguageSheet(s.languages, { sheet = SettingsSheet.NONE }) { langs ->
            scope.launch { c.prefs.setLanguages(langs) }; sheet = SettingsSheet.NONE
        }
        SettingsSheet.TMDB_KEY -> com.themralex.arca.ui.components.TmdbKeySheet(s.tmdbKey, { sheet = SettingsSheet.NONE }) { k ->
            scope.launch { c.prefs.setTmdbKey(k) }; sheet = SettingsSheet.NONE
        }
        SettingsSheet.META_LANG -> {
            val opts = listOf(null, com.themralex.arca.data.meta.MetaDownloader.ES, com.themralex.arca.data.meta.MetaDownloader.EN)
            ChoiceSheet(
                "Idioma de los datos",
                listOf(
                    "Preguntar la primera vez" to "Al descargar te pregunto y puedes dejarlo como preferido",
                    "Español" to "Si algo no está traducido, uso el inglés para ese hueco",
                    "English" to null,
                ),
                opts.indexOf(s.metaLang), { sheet = SettingsSheet.NONE },
            ) { i -> scope.launch { c.prefs.setMetaLang(opts[i]) }; sheet = SettingsSheet.NONE }
        }
        SettingsSheet.META_CLEAR -> AppSheet({ sheet = SettingsSheet.NONE }) {
            SheetContent("¿Borrar los datos descargados?") {
                Text(
                    "Carátulas, fondos, fotogramas de episodio y textos de TMDB (${if (metaSize >= 0) Fmt.size(metaSize) else "…"}). " +
                        "Tus archivos y tu progreso no se tocan; puedes volver a descargarlos desde cada ficha.",
                    style = label(13f, 500).copy(lineHeight = 19.sp), color = AppTheme.colors.textSecondary,
                )
                Spacer(Modifier.height(18.dp))
                PrimaryPill("Borrar", {
                    scope.launch { c.meta.deleteAll(); metaSize = 0 }
                    sheet = SettingsSheet.NONE
                }, Modifier.fillMaxWidth(), color = AppTheme.colors.resume)
            }
        }
        SettingsSheet.CACHE -> AppSheet({ sheet = SettingsSheet.NONE }) {
            SheetContent("Caché de miniaturas") {
                Text(
                    "Son los fotogramas que saco de tus vídeos cuando no tienen carátula. Ocupan ${if (cache >= 0) Fmt.size(cache) else "…"}. " +
                        "Si los borras, vuelvo a sacarlos en la siguiente exploración.",
                    style = label(13f, 500).copy(lineHeight = 19.sp), color = AppTheme.colors.textSecondary,
                )
                Spacer(Modifier.height(18.dp))
                PrimaryPill("Borrar miniaturas", {
                    scope.launch { c.repo.clearThumbCache(); cache = 0; c.scanner.start() }
                    sheet = SettingsSheet.NONE
                }, Modifier.fillMaxWidth())
            }
        }
    }
}

private fun updateLabel(s: UpdateState): String? = when (s) {
    UpdateState.Checking -> "Buscando…"
    UpdateState.UpToDate -> "Al día"
    UpdateState.CheckFailed -> "Sin conexión o error"
    else -> null
}

fun absoluteModeLabel(mode: AbsoluteMode): String = when (mode) {
    AbsoluteMode.ASK -> "Preguntar"
    AbsoluteMode.DATA -> "Solo los datos"
    AbsoluteMode.RENUMBER -> "Renumerar"
}

fun resumeRewindLabel(seconds: Int): String = when (seconds) {
    0 -> "Justo donde lo dejé"
    else -> "$seconds s antes"
}

fun languagesLabel(langs: List<String>): String {
    val names = langs.map { Languages.spanishName(it) }
    return when (names.size) {
        0 -> "Automático"
        1 -> names[0]
        else -> names[0] + " · luego " + names[1].lowercase()
    }
}

private fun playbackSummary(s: Settings): String {
    val resume = when {
        !s.resume -> "sin reanudar"
        s.resumeRewindSeconds == 0 -> "reanuda donde lo dejaste"
        else -> "reanuda ${s.resumeRewindSeconds} s antes"
    }
    return "Saltos de ${s.skipSeconds} s · $resume"
}

@Composable
private fun PageHeader(page: Page) {
    Column(Modifier.padding(start = 4.dp, top = 4.dp)) {
        IconTile(page.icon, page.tone(AppTheme.colors), size = 52.dp)
        Text(page.title, style = DisplayM, color = AppTheme.colors.textHi, modifier = Modifier.padding(top = 14.dp))
        Text(page.about, style = label(13f, 500), color = AppTheme.colors.textMuted, modifier = Modifier.padding(top = 4.dp))
    }
}

/**
 * La luz de Ajustes: tres focos difusos detrás del contenido. Suben a media velocidad y se atenúan
 * al desplazarse, lo que da profundidad. El desplazamiento se lee al dibujar, así no recompone nada.
 */
private fun Modifier.ambientLight(tones: List<Color>, scroll: () -> Int): Modifier = drawBehind {
    val y = scroll()
    val fade = 1f - (y / 600.dp.toPx()).coerceIn(0f, 0.65f)
    fun light(tone: Color, x: Float, top: Float, radius: Float, alpha: Float) {
        val center = Offset(size.width * x, top.dp.toPx() - y * 0.5f)
        val r = radius.dp.toPx()
        val a = alpha * fade
        // Varias paradas imitan una caída suave; con solo dos se ve el borde del círculo.
        drawCircle(
            Brush.radialGradient(
                0f to tone.copy(alpha = a), 0.35f to tone.copy(alpha = a * 0.6f),
                0.7f to tone.copy(alpha = a * 0.16f), 1f to Color.Transparent,
                center = center, radius = r,
            ),
            radius = r, center = center,
        )
    }
    light(tones[0], x = 0.05f, top = 110f, radius = 270f, alpha = 0.38f)
    light(tones[1], x = 1f, top = 220f, radius = 290f, alpha = 0.34f)
    light(tones[2], x = 0.45f, top = 470f, radius = 330f, alpha = 0.24f)
}

private data class WallArt(val title: String, val poster: String?, val frame: String?)

/** La portada de Ajustes abre con tus carátulas: el color sale de lo que tienes guardado. */
@Composable
private fun LibraryHeader(library: Library, spoilerFree: Boolean, folders: Int, review: Int, nav: Nav) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(22.dp)
    val wall = remember(library, spoilerFree) {
        // Con «Sin spoilers» no se usan fotogramas, solo carátulas.
        val art = (library.movies.map { it.addedAt to WallArt(it.title, it.posterUri, it.thumbPath.takeUnless { spoilerFree }) } +
            library.shows.map { it.addedAt to WallArt(it.title, it.posterUri, null) })
            .sortedWith(compareByDescending<Pair<Long, WallArt>> { it.second.poster != null }.thenByDescending { it.first })
            .take(10).map { it.second }
            .ifEmpty { listOf("Arca", "Cine", "Series", "Noche", "Viaje").map { WallArt(it, null, null) } }
        List(10) { art[it % art.size] }
    }
    Box(
        Modifier.fillMaxWidth().padding(top = 14.dp).height(184.dp).clip(shape)
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.04f))), shape),
    ) {
        Row(
            Modifier.wrapContentSize(unbounded = true, align = Alignment.TopCenter)
                .graphicsLayer { rotationZ = -8f; translationY = -34.dp.toPx() },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            wall.forEach { a ->
                ArtBox(a.title, a.poster, a.frame, Modifier.size(82.dp, 250.dp), showTitle = false)
            }
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.2f to Color.Transparent, 1f to c.bg.copy(alpha = 0.95f))))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Text("Tu biblioteca", style = DisplayM.onArt(), color = c.textHi)
            Text(
                if (library.loaded) {
                    "${Fmt.plural(library.movies.size, "película", "películas")} · ${Fmt.plural(library.shows.size, "serie", "series")}"
                } else "Cargando…",
                style = label(12.5f, 600).onArt(), color = c.textPrimary,
            )
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val chip = Modifier.weight(1f)
        LibraryChip("Carpetas", folders, chip, onClick = nav::folders)
        LibraryChip("Revisar", review, chip, if (review > 0) c.resume else c.textPrimary) { nav.review() }
        LibraryChip("Copia", null, chip, onClick = nav::backup)
    }
}

@Composable
private fun LibraryChip(
    text: String,
    count: Int?,
    modifier: Modifier,
    color: Color = AppTheme.colors.textPrimary,
    onClick: () -> Unit,
) {
    Box(
        modifier.height(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (count != null && count > 0) "$text $count" else text, style = label(12.5f, 700), color = color, maxLines = 1)
    }
}

/** Grupo de filas con rótulo opcional. */
@Composable
private fun Section(title: String?, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    if (title != null) {
        Text(
            title, style = DisplayS.copy(fontSize = 16.sp), color = AppTheme.colors.textSecondary,
            modifier = Modifier.padding(start = 4.dp, top = 24.dp, bottom = 10.dp),
        )
    }
    else Spacer(Modifier.height(16.dp))
    SettingsGroup(glass = true, content = content)
}

@Composable
private fun PageRow(page: Page, summary: String, divider: Boolean = true, open: (Page) -> Unit) {
    SettingsRow(page.title, subtitle = summary, icon = page.icon, iconTint = page.tone(AppTheme.colors), divider = divider, onClick = { open(page) })
}

/** Toda la fila conmuta, no solo el interruptor. */
@Composable
private fun SwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    divider: Boolean = true,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    onChange: (Boolean) -> Unit,
) {
    SettingsRow(
        title, subtitle = subtitle, divider = divider, icon = icon, iconTint = iconTint,
        onClick = { onChange(!checked) }, trailing = { AppSwitch(checked, onChange) },
    )
}

/** Pocas opciones cortas: se eligen ahí mismo, sin abrir una hoja. */
@Composable
private fun SegmentedRow(
    title: String,
    options: List<String>,
    selected: Int,
    divider: Boolean = true,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    onSelect: (Int) -> Unit,
) {
    if (divider) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.06f)))
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null && iconTint != null) {
                IconTile(icon, if (enabled) iconTint else AppTheme.colors.textDisabled)
                Spacer(Modifier.width(14.dp))
            }
            Text(title, style = label(14f, 700), color = if (enabled) AppTheme.colors.textPrimary else AppTheme.colors.textDisabled)
        }
        Spacer(Modifier.height(10.dp))
        SegmentedTabs(options, selected, onSelect, enabled = enabled)
    }
}

@Composable
private fun Footnote(text: String) {
    Text(
        text, style = label(11.5f, 500).copy(lineHeight = 17.sp), color = AppTheme.colors.textFaint,
        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp),
    )
}

@Composable
fun ChoiceSheet(title: String, options: List<Pair<String, String?>>, selected: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AppSheet(onDismiss) {
        SheetContent(title) {
            SettingsGroup {
                options.forEachIndexed { i, (t, sub) ->
                    SettingsRow(t, subtitle = sub, divider = i > 0, onClick = { onPick(i) }, trailing = { RadioDot(i == selected) })
                }
            }
        }
    }
}

@Composable
private fun LanguageSheet(current: List<String>, onDismiss: () -> Unit, onSave: (List<String>) -> Unit) {
    var first by remember { mutableStateOf(current.getOrNull(0) ?: "es") }
    var second by remember { mutableStateOf(current.getOrNull(1)) }
    AppSheet(onDismiss) {
        SheetContent("Idioma preferido") {
            Text(
                "Elijo el audio en este idioma si el archivo lo tiene. Si el audio ya está en tu idioma, solo pongo subtítulos forzados; si no, subtítulos en tu idioma.",
                style = label(12.5f, 500).copy(lineHeight = 18.sp), color = AppTheme.colors.textMuted,
            )
            Overline("Primero", Modifier.padding(top = 16.dp, bottom = 8.dp))
            LangChips(first) { v -> if (v != null) { first = v; if (second == v) second = null } }
            Overline("Luego", Modifier.padding(top = 16.dp, bottom = 8.dp))
            LangChips(second, allowNone = true, exclude = first) { second = it }
            Spacer(Modifier.height(18.dp))
            PrimaryPill("Guardar", { onSave(listOfNotNull(first, second)) }, Modifier.fillMaxWidth())
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LangChips(selected: String?, allowNone: Boolean = false, exclude: String? = null, onPick: (String?) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (allowNone) com.themralex.arca.ui.components.FilterChip("Ninguno", selected == null, { onPick(null) })
        LanguageChoices.filter { it != exclude }.forEach { l ->
            com.themralex.arca.ui.components.FilterChip(Languages.spanishName(l), selected == l, { onPick(l) })
        }
    }
}

// ------------------------------------------------------------------ perfiles

@Composable
fun ProfilesScreen(nav: Nav) {
    val c = LocalContainer.current
    val profiles by c.repo.profiles.collectAsStateWithLifecycle()
    val current by c.repo.currentProfile.collectAsStateWithLifecycle()
    val folders by c.repo.folders.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<ProfileEntity?>(null) }
    var adding by remember { mutableStateOf(false) }
    val pid = current?.id ?: 0
    val watched by remember(pid) { c.repo.watchedCount(pid) }.collectAsStateWithLifecycle(0)
    val inProgress by remember(pid) { c.repo.inProgressCount(pid) }.collectAsStateWithLifecycle(0)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = statusTop()).padding(horizontal = 16.dp),
    ) {
        BackBar("Perfiles", nav::back)
        val cur = current
        if (cur != null) {
            val shape = RoundedCornerShape(18.dp)
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(shape)
                    .background(Brush.linearGradient(listOf(Color(cur.color).copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f))))
                    .border(1.dp, Color.White.copy(alpha = 0.1f), shape).onClick { editing = cur }.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(cur.name, cur.color, size = 58.dp, fontSize = 20f)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(cur.name, style = DisplayS.copy(fontSize = 20.sp), color = AppTheme.colors.textHi)
                    Text("Perfil en uso", style = label(12f, 700), color = AppTheme.colors.accent, modifier = Modifier.padding(top = 3.dp))
                    Text(
                        "${Fmt.plural(inProgress, "título en curso", "títulos en curso")} · ${Fmt.plural(watched, "visto", "vistos")}",
                        style = label(11.5f, 500), color = AppTheme.colors.textMuted, modifier = Modifier.padding(top = 3.dp),
                    )
                }
                Icon(AppIcons.Edit, "Editar", tint = AppTheme.colors.textMuted, modifier = Modifier.size(17.dp))
            }
        }
        val others = profiles.filter { it.id != pid }
        Overline(if (others.isEmpty()) "Otros perfiles" else "Cambiar de perfil", Modifier.padding(top = 18.dp, bottom = 10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            others.forEach { p ->
                val shape = RoundedCornerShape(14.dp)
                Row(
                    Modifier.fillMaxWidth().clip(shape).background(AppTheme.colors.surface).border(1.dp, AppTheme.colors.border, shape)
                        .onClick { scope.launch { c.repo.switchProfile(p.id) } }.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(p.name, p.color, size = 38.dp, fontSize = 13f)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = label(14f, 700), color = AppTheme.colors.textPrimary)
                        Text(profileDescription(p, folders), style = label(11.5f, 500), color = AppTheme.colors.textMuted, modifier = Modifier.padding(top = 2.dp))
                    }
                    Text(
                        "Editar", style = label(11.5f, 700), color = AppTheme.colors.textMuted,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).onClick { editing = p }.padding(8.dp),
                    )
                }
            }
            val dashed = AppTheme.colors.border
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .drawBehind {
                        drawRoundRect(
                            Color.White.copy(alpha = 0.16f), cornerRadius = CornerRadius(14.dp.toPx()),
                            style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
                        )
                    }
                    .onClick { adding = true }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(38.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color.White.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) {
                    Icon(AppIcons.Plus, null, tint = AppTheme.colors.textSecondary, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(14.dp))
                Text("Añadir un perfil", style = label(14f, 700), color = AppTheme.colors.textSecondary)
            }
        }
        Overline("Copia de seguridad", Modifier.padding(top = 20.dp, bottom = 8.dp))
        SettingsGroup {
            SettingsRow(
                "Exportar e importar", divider = false, icon = AppIcons.Download,
                subtitle = "El progreso de este perfil, las carpetas y lo que corregiste a mano",
                onClick = nav::backup,
            )
        }
        val shape = RoundedCornerShape(14.dp)
        Row(
            Modifier.fillMaxWidth().padding(top = 16.dp).clip(shape).background(Color.White.copy(alpha = 0.035f))
                .border(1.dp, Color.White.copy(alpha = 0.07f), shape).padding(14.dp),
        ) {
            Icon(AppIcons.Info, null, tint = AppTheme.colors.textFaint, modifier = Modifier.size(16.dp).padding(top = 1.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                "Todo el progreso vive en este teléfono, sin cuenta ni nube. Exporta antes de cambiar de móvil o de formatear.",
                style = label(12f, 500).copy(lineHeight = 17.sp), color = Color(0xFF9BA2AC),
            )
        }
        Spacer(Modifier.height(navBottom() + 24.dp))
    }

    if (adding) {
        ProfileEditSheet(null, folders, onDismiss = { adding = false }, onDelete = null) { name, color, visible ->
            adding = false
            scope.launch {
                val id = c.repo.addProfile(name, color)
                c.repo.db.profiles().get(id)?.let { c.repo.updateProfile(it.copy(visibleFolders = visible)) }
            }
        }
    }
    editing?.let { p ->
        ProfileEditSheet(
            p, folders, onDismiss = { editing = null },
            onDelete = if (profiles.size > 1) ({ editing = null; scope.launch { c.repo.deleteProfile(p.id) } }) else null,
        ) { name, color, visible ->
            editing = null
            scope.launch { c.repo.updateProfile(p.copy(name = name, color = color, visibleFolders = visible)) }
        }
    }
}

private fun profileDescription(p: ProfileEntity, folders: List<com.themralex.arca.data.db.FolderEntity>): String {
    p.description?.let { return it }
    val ids = p.visibleFolders?.split(',')?.mapNotNull { it.toLongOrNull() } ?: return "Progreso aparte · todas las carpetas"
    val names = folders.filter { it.id in ids }.map { it.name }
    return when (names.size) {
        0 -> "Sin carpetas visibles"
        1 -> "Solo la carpeta ${names[0]}"
        else -> "${names.size} carpetas visibles"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileEditSheet(
    profile: ProfileEntity?,
    folders: List<com.themralex.arca.data.db.FolderEntity>,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (String, Long, String?) -> Unit,
) {
    var name by remember { mutableStateOf(profile?.name ?: "") }
    var color by remember { mutableStateOf(profile?.color ?: ProfileColors[1]) }
    val initialVisible = profile?.visibleFolders?.split(',')?.mapNotNull { it.toLongOrNull() }?.toSet()
    var allFolders by remember { mutableStateOf(initialVisible == null) }
    var visible by remember { mutableStateOf(initialVisible ?: folders.map { it.id }.toSet()) }
    AppSheet(onDismiss) {
        SheetContent(if (profile == null) "Nuevo perfil" else "Editar perfil") {
            AppTextField(name, { name = it.take(24) }, Modifier.fillMaxWidth(), placeholder = "Nombre")
            Overline("Color", Modifier.padding(top = 16.dp, bottom = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProfileColors.forEach { col ->
                    Box(
                        Modifier.size(36.dp).clip(androidx.compose.foundation.shape.CircleShape)
                            .background(Color(col))
                            .border(2.dp, if (col == color) AppTheme.colors.accent else Color.Transparent, androidx.compose.foundation.shape.CircleShape)
                            .onClick { color = col },
                    )
                }
            }
            if (folders.isNotEmpty()) {
                Overline("Qué carpetas ve", Modifier.padding(top = 16.dp, bottom = 8.dp))
                SegmentedTabs(listOf("Todas", "Solo algunas"), if (allFolders) 0 else 1, { allFolders = it == 0 })
                if (!allFolders) {
                    Spacer(Modifier.height(8.dp))
                    SettingsGroup {
                        folders.forEachIndexed { i, f ->
                            SettingsRow(
                                f.displayPath, divider = i > 0, trailing = { CheckBox(f.id in visible) },
                                onClick = { visible = if (f.id in visible) visible - f.id else visible + f.id },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryPill(
                    "Guardar", { onSave(name.trim(), color, if (allFolders) null else visible.joinToString(",")) },
                    Modifier.weight(1f), enabled = name.isNotBlank(),
                )
                if (onDelete != null) GlassPill("Borrar", onDelete, textColor = AppTheme.colors.resume)
            }
        }
    }
}
