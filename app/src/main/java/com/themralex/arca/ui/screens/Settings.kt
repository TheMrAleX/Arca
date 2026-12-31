package com.themralex.arca.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.themralex.arca.BuildConfig
import com.themralex.arca.data.AbsoluteMode
import com.themralex.arca.data.DecoderMode
import com.themralex.arca.data.SubtitleSize
import com.themralex.arca.data.db.ProfileEntity
import com.themralex.arca.data.parse.Languages
import com.themralex.arca.data.update.UpdateState
import com.themralex.arca.ui.LocalContainer
import com.themralex.arca.ui.Nav
import com.themralex.arca.ui.components.AppSheet
import com.themralex.arca.ui.components.AppSwitch
import com.themralex.arca.ui.components.AppTextField
import com.themralex.arca.ui.components.Avatar
import com.themralex.arca.ui.components.BackBar
import com.themralex.arca.ui.components.CheckBox
import com.themralex.arca.ui.components.GlassPill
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
import com.themralex.arca.ui.theme.AppIcons
import com.themralex.arca.ui.theme.AppTheme
import com.themralex.arca.ui.theme.DisplayS
import com.themralex.arca.ui.util.Fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val LanguageChoices = listOf("es", "en", "fr", "de", "it", "pt", "ca", "ja", "ko")

private enum class SettingsSheet { NONE, DECODER, LANGUAGE, CACHE, SUBSIZE, SKIP, RESUME_REWIND, TMDB_KEY, META_LANG, META_CLEAR, ABSOLUTE }

private val ResumeRewindChoices = listOf(10, 5, 3, 0)

@Composable
fun SettingsScreen(nav: Nav) {
    val c = LocalContainer.current
    val s by c.prefs.settings.collectAsStateWithLifecycle()
    val folders by c.repo.folders.collectAsStateWithLifecycle()
    val review by c.repo.reviewCount.collectAsStateWithLifecycle()
    val profile by c.repo.currentProfile.collectAsStateWithLifecycle()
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

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = statusTop()).padding(horizontal = 16.dp),
    ) {
        TopTitleBar("Ajustes") {
            Avatar(profile?.name ?: "", profile?.color ?: 0xFF3A3F6BL, onClick = nav::profiles)
        }
        Column(Modifier.widthIn(max = 640.dp)) {
            SettingsCard(AppIcons.Library, "Biblioteca") {
                SettingsRow("Carpetas vigiladas", value = "${folders.size}", divider = false, icon = AppIcons.Folder, onClick = nav::folders)
                SettingsRow("Revisar coincidencias", badge = review, icon = AppIcons.Question, onClick = { nav.review() })
                SettingsRow(
                    "Copia de seguridad", icon = AppIcons.Download,
                    subtitle = "Llévate el progreso, las carpetas y lo que corregiste a mano",
                    onClick = nav::backup,
                )
                SettingsRow(
                    "Explorar al abrir la app", icon = AppIcons.Refresh,
                    trailing = { AppSwitch(s.scanOnOpen, { v -> scope.launch { c.prefs.setScanOnOpen(v) } }) },
                )
                SettingsRow(
                    "Ignorar muestras y extras", icon = AppIcons.Filter,
                    subtitle = "Trailers, «sample» y demás se quedan fuera de la biblioteca",
                    trailing = { AppSwitch(s.ignoreSamples, { v -> scope.launch { c.prefs.setIgnoreSamples(v); c.scanner.start() } }) },
                )
            }
            SettingsCard(AppIcons.Play, "Reproducción") {
                SettingsRow(
                    "Reanudar donde lo dejé", divider = false, icon = AppIcons.History,
                    trailing = { AppSwitch(s.resume, { v -> scope.launch { c.prefs.setResume(v) } }) },
                )
                SettingsRow(
                    "Al reanudar", value = resumeRewindLabel(s.resumeRewindSeconds), icon = AppIcons.Replay10,
                    subtitle = "Empieza un poco antes para volver a situarte",
                    onClick = { sheet = SettingsSheet.RESUME_REWIND },
                )
                SettingsRow(
                    "Siguiente episodio automático", icon = AppIcons.SkipNext,
                    trailing = { AppSwitch(s.autoNext, { v -> scope.launch { c.prefs.setAutoNext(v) } }) },
                )
                SettingsRow("Doble toque para saltar", value = "${s.skipSeconds} s", icon = AppIcons.Forward10, onClick = { sheet = SettingsSheet.SKIP })
                SettingsRow(
                    "Barra de progreso", icon = AppIcons.Lines,
                    subtitle = "La rayita de abajo del todo que sale cuando se esconden los controles",
                    trailing = { AppSwitch(s.playerProgressBar, { v -> scope.launch { c.prefs.setPlayerProgressBar(v) } }) },
                )
                SettingsRow(
                    "Decodificación", icon = AppIcons.Monitor,
                    value = if (s.decoder == DecoderMode.HARDWARE) "Hardware, con recurso a software" else "Siempre por software",
                    onClick = { sheet = SettingsSheet.DECODER },
                )
            }
            SettingsCard(AppIcons.Subtitles, "Subtítulos y audio") {
                SettingsRow("Idioma preferido", value = languagesLabel(s.languages), divider = false, icon = AppIcons.Audio, onClick = { sheet = SettingsSheet.LANGUAGE })
                SettingsRow("Tamaño de los subtítulos", value = s.subtitleSize.label, icon = AppIcons.Subtitles, onClick = { sheet = SettingsSheet.SUBSIZE })
            }
            SettingsCard(AppIcons.Image, "Fichas y spoilers") {
                SettingsRow(
                    "Fondo de la temporada", divider = false, icon = AppIcons.Image,
                    subtitle = "En la ficha de una serie, el fondo cambia a la carátula de la temporada que miras",
                    trailing = { AppSwitch(s.seasonArt, { v -> scope.launch { c.prefs.setSeasonArt(v) } }) },
                )
                SettingsRow(
                    "Sin spoilers", icon = AppIcons.EyeOff,
                    subtitle = "Esconde foto, título y sinopsis de lo que no has visto. Serie a serie, en su menú «⋮»",
                    trailing = { AppSwitch(s.spoilerFree, { v -> scope.launch { c.prefs.setSpoilerFree(v) } }) },
                )
            }
            SettingsCard(AppIcons.Download, "Datos de internet") {
                SettingsRow(
                    "Clave de TMDB", value = if (s.tmdbKey.isBlank()) "Falta" else "Puesta", divider = false, icon = AppIcons.Lock,
                    subtitle = "Para bajar carátulas, fondos y nombres de episodio", onClick = { sheet = SettingsSheet.TMDB_KEY },
                )
                SettingsRow(
                    "Idioma de los datos", value = com.themralex.arca.ui.components.metaLangName(s.metaLang),
                    icon = AppIcons.Lines, onClick = { sheet = SettingsSheet.META_LANG },
                )
                SettingsRow(
                    "Series numeradas de corrido", value = absoluteModeLabel(s.absoluteMode), icon = AppIcons.Sort,
                    subtitle = "Anime y demás: tus archivos van 1 … 138 y TMDB los reparte en temporadas",
                    onClick = { sheet = SettingsSheet.ABSOLUTE },
                )
                SettingsRow(
                    "Borrar datos descargados", value = if (metaSize >= 0) Fmt.size(metaSize) else "…",
                    icon = AppIcons.Trash, onClick = { sheet = SettingsSheet.META_CLEAR },
                )
                SettingsRow(
                    "Caché de carátulas y miniaturas", value = if (cache >= 0) Fmt.size(cache) else "…",
                    icon = AppIcons.Database, onClick = { sheet = SettingsSheet.CACHE },
                )
            }
            SettingsCard(AppIcons.Info, "Sobre la app") {
                SettingsRow(
                    "Solo leo tus archivos", divider = false, chevron = false, icon = AppIcons.Lock,
                    subtitle = "Nunca muevo, renombro ni borro nada. Todo vive en este teléfono.",
                )
                SettingsRow(
                    "Datos e imágenes de TMDB", chevron = false, icon = AppIcons.Info,
                    subtitle = "Este producto usa la API de TMDB pero no está respaldado ni certificado por TMDB.",
                )
                SettingsRow("Versión", value = BuildConfig.VERSION_NAME, chevron = false, icon = AppIcons.Monitor)
                SettingsRow(
                    "Buscar actualizaciones al abrir", icon = AppIcons.Refresh,
                    trailing = { AppSwitch(autoUpdate, { v -> autoUpdate = v; c.updater.auto = v }) },
                )
                SettingsRow(
                    "Buscar actualización ahora", value = updateLabel(update), icon = AppIcons.Download,
                    onClick = { c.updater.check(manual = true) },
                )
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
        SettingsSheet.SUBSIZE -> ChoiceSheet(
            "Tamaño de los subtítulos", SubtitleSize.entries.map { it.label to null }, s.subtitleSize.ordinal, { sheet = SettingsSheet.NONE },
        ) { i -> scope.launch { c.prefs.setSubtitleSize(SubtitleSize.entries[i]) }; sheet = SettingsSheet.NONE }
        SettingsSheet.SKIP -> ChoiceSheet(
            "Doble toque para saltar", listOf(5, 10, 15, 30).map { "$it segundos" to null }, listOf(5, 10, 15, 30).indexOf(s.skipSeconds), { sheet = SettingsSheet.NONE },
        ) { i -> scope.launch { c.prefs.setSkipSeconds(listOf(5, 10, 15, 30)[i]) }; sheet = SettingsSheet.NONE }
        SettingsSheet.RESUME_REWIND -> ChoiceSheet(
            "Al reanudar",
            listOf(
                "10 segundos antes" to null,
                "5 segundos antes" to null,
                "3 segundos antes" to "Recomendado para retomar el hilo",
                "Justo donde lo dejé" to null,
            ),
            ResumeRewindChoices.indexOf(s.resumeRewindSeconds).coerceAtLeast(0), { sheet = SettingsSheet.NONE },
        ) { i -> scope.launch { c.prefs.setResumeRewindSeconds(ResumeRewindChoices[i]) }; sheet = SettingsSheet.NONE }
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

/** Un tema de Ajustes: un rótulo chico con su icono y, debajo, la tarjeta con sus filas. */
@Composable
private fun SettingsCard(
    icon: ImageVector,
    title: String,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = AppTheme.colors.accent, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(7.dp))
        Overline(title)
    }
    SettingsGroup(content = content)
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
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(cur.color).copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f))))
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
