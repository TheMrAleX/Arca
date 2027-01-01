package com.themralex.arca.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.themralex.arca.data.AbsoluteMode
import com.themralex.arca.data.meta.BuiltInKey
import com.themralex.arca.data.meta.AbsolutePrompt
import coil3.compose.AsyncImage
import com.themralex.arca.data.db.MetaEntity
import com.themralex.arca.data.meta.ArtOption
import com.themralex.arca.data.meta.MetaDownloader
import com.themralex.arca.data.meta.TmdbException
import com.themralex.arca.data.meta.MetaProgress
import com.themralex.arca.data.meta.SearchHit
import com.themralex.arca.ui.LocalContainer
import com.themralex.arca.ui.theme.AppIcons
import com.themralex.arca.ui.theme.AppTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Lo que una ficha necesita para ofrecer la descarga de metadatos. */
class MetaFlow(
    val progress: MetaProgress?,
    /** Descargar (pide clave e idioma si hace falta). */
    val start: () -> Unit,
    /** Elegir idioma otra vez aunque haya uno preferido. */
    val chooseLanguage: () -> Unit,
    /** Buscar a mano con otro nombre. */
    val searchManually: () -> Unit,
    val dismiss: () -> Unit,
)

fun metaLangName(lang: String?) = when (lang) {
    MetaDownloader.ES -> "Español"
    MetaDownloader.EN -> "English"
    null -> "Preguntar la primera vez"
    else -> lang
}

/**
 * Orquesta la descarga: clave → idioma (la primera vez, con opción de dejarlo como preferido)
 * → búsqueda → elegir ficha si hay dudas. Pinta las hojas que hagan falta.
 */
@Composable
fun rememberMetaFlow(key: String, title: String, download: (lang: String, tmdbId: Long?, query: String?) -> Unit): MetaFlow {
    val c = LocalContainer.current
    val settings by c.prefs.settings.collectAsStateWithLifecycle()
    val all by c.meta.state.collectAsStateWithLifecycle()
    val progress = all[key]
    val scope = rememberCoroutineScope()
    var askKey by remember { mutableStateOf(false) }
    var askLang by remember { mutableStateOf(false) }
    var manual by remember { mutableStateOf(false) }
    var afterLang by remember { mutableStateOf<(String) -> Unit>({}) }
    var lastLang by remember { mutableStateOf<String?>(null) }

    fun withLang(force: Boolean, then: (String) -> Unit) {
        val pref = settings.metaLang
        if (pref != null && !force) then(pref) else { afterLang = then; askLang = true }
    }
    fun go(force: Boolean = false, query: String? = null, id: Long? = null) {
        if (settings.tmdbEffectiveKey.isBlank()) { askKey = true; return }
        withLang(force) { lang -> lastLang = lang; download(lang, id, query) }
    }

    if (askKey) {
        TmdbKeySheet(settings.tmdbKey, onDismiss = { askKey = false }) { k ->
            askKey = false
            scope.launch {
                c.prefs.setTmdbKey(k)
                c.prefs.settings.first { it.tmdbKey == k.trim() }
                withLang(false) { lang -> lastLang = lang; download(lang, null, null) }
            }
        }
    }
    if (askLang) {
        MetaLangSheet(settings.metaLang, onDismiss = { askLang = false }) { lang, preferred ->
            askLang = false
            scope.launch { if (preferred) c.prefs.setMetaLang(lang) }
            afterLang(lang)
        }
    }
    // Serie numerada de corrido: antes de seguir hay que saber cómo tratarla.
    progress?.absolute?.let { prompt ->
        AbsoluteSheet(prompt, onDismiss = { c.meta.dismiss(key) }) { renumber, always ->
            c.meta.dismiss(key)
            scope.launch {
                if (always) c.prefs.setAbsoluteMode(if (renumber) AbsoluteMode.RENUMBER else AbsoluteMode.DATA)
                else c.prefs.setAbsoluteShow(prompt.titleKey, renumber)
                c.prefs.settings.first { it.absoluteFor(prompt.titleKey) == renumber }
                download(prompt.lang, prompt.tmdbId, null)
            }
        }
    }
    val candidates = progress?.candidates
    if (manual || candidates != null) {
        CandidatesSheet(
            title = title, candidates = candidates.orEmpty(), notFound = candidates != null && candidates.isEmpty(),
            onDismiss = { manual = false; c.meta.dismiss(key) },
            onPick = { hit ->
                manual = false
                c.meta.dismiss(key)
                val lang = lastLang ?: settings.metaLang
                if (lang == null) withLang(true) { l -> lastLang = l; download(l, hit.id, null) } else download(lang, hit.id, null)
            },
            onSearch = { q ->
                manual = false
                c.meta.dismiss(key)
                go(query = q)
            },
        )
    }
    return MetaFlow(
        progress = progress,
        start = { go() },
        chooseLanguage = { go(force = true) },
        searchManually = { if (settings.tmdbEffectiveKey.isBlank()) askKey = true else manual = true },
        dismiss = { c.meta.dismiss(key) },
    )
}

/** Tarjeta de estado bajo la cabecera de la ficha: progreso, error o «listo». */
@Composable
fun MetaStatusCard(flow: MetaFlow, modifier: Modifier = Modifier) {
    val p = flow.progress ?: return
    if (p.candidates != null && p.error == null) return
    if (p.absolute != null && p.error == null) return
    val c = AppTheme.colors
    LaunchedEffect(p.done) { if (p.done) { delay(3_000); flow.dismiss() } }
    val shape = RoundedCornerShape(14.dp)
    val tint = when {
        p.error != null -> c.resume
        p.done -> c.success
        else -> c.accent
    }
    Column(
        modifier.fillMaxWidth().clip(shape).background(tint.copy(alpha = 0.08f)).border(1.dp, tint.copy(alpha = 0.25f), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            when {
                p.running -> SpinRing(size = 18.dp)
                p.done -> Icon(AppIcons.Check, null, tint = c.success, modifier = Modifier.size(18.dp))
                else -> Icon(AppIcons.Warning, null, tint = c.resume, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(
                when {
                    p.running -> p.text
                    p.done -> "Metadatos descargados. ${p.text.removePrefix("Listo").removePrefix(". ")}".trim()
                    else -> p.error ?: ""
                },
                style = label(12.5f, 700), color = c.textPrimary, modifier = Modifier.weight(1f),
            )
            if (!p.running) {
                if (p.error != null) Text(
                    "Reintentar", style = label(12f, 800), color = c.accent,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).onClick { flow.dismiss(); flow.start() }.padding(6.dp),
                )
                RoundIcon(AppIcons.Close, "Cerrar", flow.dismiss, size = 30.dp, iconSize = 13.dp, tint = c.textMuted)
            }
        }
        if (p.running) {
            Spacer(Modifier.height(10.dp))
            ProgressLine(p.fraction, height = 4.dp, track = Color.White.copy(alpha = 0.14f), color = c.accent)
        }
    }
}

/**
 * Las carátulas y fondos que TMDB tiene para esta ficha, como el selector de arte de Kodi.
 * Lo que elijas manda sobre la imagen de tu carpeta y sobre la que se cogió sola.
 */
@Composable
fun ArtPickerSheet(metaKey: String, isTv: Boolean, onDismiss: () -> Unit) {
    val c = LocalContainer.current
    val theme = AppTheme.colors
    val settings by c.prefs.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(0) }
    var row by remember { mutableStateOf<MetaEntity?>(null) }
    var options by remember { mutableStateOf<Pair<List<ArtOption>, List<ArtOption>>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    // Primero la lista de TMDB y luego, por pestaña, las miniaturas (aquí se pintan desde disco).
    var ready by remember { mutableStateOf<Map<Int, List<ArtOption>>>(emptyMap()) }
    LaunchedEffect(metaKey) {
        val r = c.meta.row(metaKey)
        row = r
        val id = r?.tmdbId
        if (id == null) {
            error = "Primero baja los datos de esta ficha con el botón de descarga."
            return@LaunchedEffect
        }
        runCatching { c.meta.artOptions(id, isTv, settings.metaLang ?: MetaDownloader.ES) }
            .onSuccess { options = it }
            .onFailure { error = (it as? TmdbException)?.userMessage ?: "No he podido pedirle las imágenes a TMDB." }
    }
    LaunchedEffect(options, tab) {
        val all = options ?: return@LaunchedEffect
        if (ready.containsKey(tab)) return@LaunchedEffect
        val raw = (if (tab == 1) all.second else all.first).take(if (tab == 1) 18 else 24)
        runCatching { c.meta.artThumbs(raw, backdrop = tab == 1) }
            .onSuccess { ready = ready + (tab to it) }
            .onFailure { error = (it as? TmdbException)?.userMessage ?: "No he podido bajar las miniaturas." }
    }

    fun apply(path: String?) {
        if (busy) return
        busy = true
        scope.launch {
            runCatching { c.meta.pickArt(metaKey, isTv, path, backdrop = tab == 1) }
                .onSuccess { onDismiss() }
                .onFailure { error = (it as? TmdbException)?.userMessage ?: "No he podido guardar esa imagen." }
            busy = false
        }
    }

    val backdrop = tab == 1
    val list = ready[tab]
    val pick = if (backdrop) row?.backdropPick else row?.posterPick
    AppSheet(onDismiss) {
        SheetContent("Carátula y fondo") {
            SegmentedTabs(listOf("Carátula", "Fondo"), tab, { tab = it }, enabled = !busy)
            Spacer(Modifier.height(14.dp))
            when {
                error != null -> Text(error!!, style = label(12.5f, 500).copy(lineHeight = 18.sp), color = theme.resume)
                list == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    SpinRing(size = 18.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Pidiendo las imágenes a TMDB…", style = label(12.5f, 600), color = theme.textMuted)
                }
                list.isEmpty() -> Text("TMDB no tiene más imágenes de esta ficha.", style = label(12.5f, 500), color = theme.textMuted)
                else -> {
                    val cols = if (backdrop) 2 else 3
                    Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AutoTile(Modifier.weight(1f), backdrop, pick == null) { apply(null) }
                            repeat(cols - 1) { Spacer(Modifier.weight(1f)) }
                        }
                        list.chunked(cols).forEach { chunk ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                chunk.forEach { opt ->
                                    ArtTile(Modifier.weight(1f), opt, backdrop, isPicked(pick, opt.path)) { apply(opt.path) }
                                }
                                repeat(cols - chunk.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** El archivo guardado lleva dentro el nombre de TMDB: así se sabe cuál está puesta. */
private fun isPicked(pick: String?, path: String): Boolean =
    pick != null && pick.substringAfterLast('/').contains(path.trim('/').substringBeforeLast('.'))

@Composable
private fun ArtTile(modifier: Modifier, opt: ArtOption, backdrop: Boolean, selected: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier.aspectRatio(if (backdrop) 16f / 9f else 2f / 3f).clip(shape)
            .background(Color.White.copy(alpha = 0.05f))
            .border(if (selected) 2.dp else 1.dp, if (selected) c.accent else c.border, shape)
            .onClick(onClick = onClick),
    ) {
        AsyncImage(
            model = artModel(opt.thumb), contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
        )
        Text(
            opt.lang?.uppercase() ?: "SIN TEXTO", style = label(9f, 800), color = Color(0xFFE4E7EC),
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(5.dp))
                .background(Color(0xFF080A0D).copy(alpha = 0.7f)).padding(horizontal = 5.dp, vertical = 2.dp),
        )
        if (selected) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp).clip(CircleShape).background(c.accent),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Check, "Puesta", tint = c.onAccent, modifier = Modifier.size(12.dp)) }
        }
    }
}

/** La opción de siempre: la imagen de tu carpeta o, si no hay, la que TMDB dé por defecto. */
@Composable
private fun AutoTile(modifier: Modifier, backdrop: Boolean, selected: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier.aspectRatio(if (backdrop) 16f / 9f else 2f / 3f).clip(shape)
            .background(Color.White.copy(alpha = 0.05f))
            .border(if (selected) 2.dp else 1.dp, if (selected) c.accent else c.border, shape)
            .onClick(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(AppIcons.Image, null, tint = if (selected) c.accent else c.textMuted, modifier = Modifier.size(22.dp))
            Text(
                "Automática", style = label(11f, 700), color = if (selected) c.textHi else c.textMuted,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/**
 * Tus archivos van numerados de corrido y TMDB reparte la serie en temporadas: se pregunta si
 * solo quieres los datos (la lista se queda como está) o repartir también la biblioteca.
 */
@Composable
fun AbsoluteSheet(prompt: AbsolutePrompt, onDismiss: () -> Unit, onPick: (renumber: Boolean, always: Boolean) -> Unit) {
    var renumber by remember { mutableStateOf(false) }
    var always by remember { mutableStateOf(false) }
    val c = AppTheme.colors
    AppSheet(onDismiss) {
        SheetContent("Esta serie va numerada de corrido") {
            Text(
                "Tienes ${prompt.yours} episodios del ${prompt.firstNumber} al ${prompt.lastNumber}. En TMDB, " +
                    "«${prompt.title}» son ${prompt.seasons} temporadas y ${prompt.total} episodios" +
                    (prompt.example?.let { ": $it" } ?: "."),
                style = label(12.5f, 500).copy(lineHeight = 18.sp), color = c.textMuted,
            )
            Spacer(Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AbsoluteOption(
                    "Solo los datos",
                    "La lista se queda como está (${prompt.firstNumber} … ${prompt.lastNumber}) y bajo el nombre y la foto de cada episodio.",
                    !renumber,
                ) { renumber = false }
                AbsoluteOption(
                    "Renumerar la biblioteca",
                    "Los reparto en sus temporadas (T1 … T${prompt.seasons}), como en TMDB.",
                    renumber,
                ) { renumber = true }
            }
            Row(
                Modifier.padding(top = 14.dp).clip(RoundedCornerShape(8.dp)).onClick { always = !always }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CheckBox(always)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Recordarlo para las demás series", style = label(13f, 700), color = c.textPrimary)
                    Text("No vuelvo a preguntar. Se cambia en Ajustes.", style = label(11f, 500), color = c.textFaint)
                }
            }
            Spacer(Modifier.height(16.dp))
            PrimaryPill("Aplicar", { onPick(renumber, always) }, Modifier.fillMaxWidth(), icon = AppIcons.Check, height = 50.dp)
        }
    }
}

@Composable
private fun AbsoluteOption(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(13.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape)
            .background(if (selected) c.accent.copy(alpha = 0.12f) else c.surface)
            .border(1.dp, if (selected) c.accent else Color.White.copy(alpha = 0.09f), shape)
            .onClick(onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioDot(selected)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = label(14f, 700), color = if (selected) c.textHi else c.textPrimary)
            Text(subtitle, style = label(11.5f, 500).copy(lineHeight = 16.sp), color = c.textMuted, modifier = Modifier.padding(top = 3.dp))
        }
    }
}

@Composable
fun MetaLangSheet(current: String?, onDismiss: () -> Unit, onPick: (lang: String, preferred: Boolean) -> Unit) {
    var lang by remember { mutableStateOf(current ?: MetaDownloader.ES) }
    var preferred by remember { mutableStateOf(true) }
    AppSheet(onDismiss) {
        SheetContent("¿En qué idioma bajo los datos?") {
            Text(
                "Títulos, sinopsis y nombres de episodio. Si algo no está traducido, uso el inglés para ese hueco.",
                style = label(12.5f, 500).copy(lineHeight = 18.sp), color = AppTheme.colors.textMuted,
            )
            Spacer(Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LangOption("Español", "es-ES", lang == MetaDownloader.ES) { lang = MetaDownloader.ES }
                LangOption("English", "en-US", lang == MetaDownloader.EN) { lang = MetaDownloader.EN }
            }
            Row(
                Modifier.padding(top = 14.dp).clip(RoundedCornerShape(8.dp)).onClick { preferred = !preferred }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CheckBox(preferred)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Usarlo siempre (preferido)", style = label(13f, 700), color = AppTheme.colors.textPrimary)
                    Text("No vuelvo a preguntar. Se cambia en Ajustes.", style = label(11f, 500), color = AppTheme.colors.textFaint)
                }
            }
            Spacer(Modifier.height(16.dp))
            PrimaryPill("Descargar", { onPick(lang, preferred) }, Modifier.fillMaxWidth(), icon = AppIcons.Download, height = 50.dp)
        }
    }
}

@Composable
private fun LangOption(title: String, code: String, selected: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(13.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape)
            .background(if (selected) c.accent.copy(alpha = 0.12f) else c.surface)
            .border(1.dp, if (selected) c.accent else Color.White.copy(alpha = 0.09f), shape)
            .onClick(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioDot(selected)
        Spacer(Modifier.width(12.dp))
        Text(title, style = label(14f, 700), color = if (selected) c.textHi else c.textPrimary, modifier = Modifier.weight(1f))
        Text(code, style = label(11f, 600), color = c.textFaint)
    }
}

@Composable
fun TmdbKeySheet(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var key by remember { mutableStateOf(current) }
    val ctx = LocalContext.current
    AppSheet(onDismiss) {
        SheetContent("Clave de TMDB") {
            Text(
                "TMDB aporta la ficha y las imágenes; cuando su orden de episodios no encaja, Arca puede combinar otras guías públicas. " +
                    (if (BuiltInKey.value.isNotBlank()) "Arca ya trae una clave; si prefieres usar la tuya, " else "TMDB es gratis, pero pide una clave personal: ") +
                    "crea una cuenta, ve a Ajustes → API y pega aquí la «Clave de la API» o el «Token de acceso de lectura».",
                style = label(12.5f, 500).copy(lineHeight = 18.sp), color = AppTheme.colors.textMuted,
            )
            Spacer(Modifier.height(14.dp))
            AppTextField(key, { key = it.trim() }, Modifier.fillMaxWidth(), placeholder = "Pega aquí la clave", mono = true)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // Vaciar el campo quita tu clave y vuelve a la incluida.
                PrimaryPill("Guardar y seguir", { onSave(key) }, Modifier.weight(1f), height = 48.dp, enabled = key.length >= 20 || (key.isEmpty() && current.isNotEmpty()))
                GlassPill("Abrir TMDB", {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.themoviedb.org/settings/api"))) }
                }, height = 48.dp, fontSize = 13f)
            }
        }
    }
}

@Composable
private fun CandidatesSheet(
    title: String,
    candidates: List<SearchHit>,
    notFound: Boolean,
    onDismiss: () -> Unit,
    onPick: (SearchHit) -> Unit,
    onSearch: (String) -> Unit,
) {
    var q by remember { mutableStateOf(title) }
    val c = AppTheme.colors
    AppSheet(onDismiss) {
        SheetContent(if (candidates.isNotEmpty()) "¿Cuál de estas es?" else "Buscar en TMDB") {
            if (notFound) {
                Text("No encuentro «$title». Prueba con el título original o con menos palabras.", style = label(12.5f, 500), color = c.textMuted)
                Spacer(Modifier.height(10.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppTextField(q, { q = it }, Modifier.weight(1f), placeholder = "Título", onDone = { if (q.isNotBlank()) onSearch(q.trim()) })
                Spacer(Modifier.width(8.dp))
                RoundIcon(AppIcons.Search, "Buscar", { if (q.isNotBlank()) onSearch(q.trim()) }, glass = true, tint = c.textPrimary)
            }
            if (candidates.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    candidates.forEach { h ->
                        val shape = RoundedCornerShape(12.dp)
                        Column(
                            Modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.border, shape)
                                .onClick { onPick(h) }.padding(horizontal = 14.dp, vertical = 11.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(h.title, style = label(14f, 700), color = c.textPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                h.year?.let { Text("$it", style = label(12f, 600), color = c.textFaint) }
                            }
                            if (h.original != null && h.original != h.title) {
                                Text(h.original, style = label(11.5f, 500), color = c.textFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            h.overview?.let {
                                Text(it, style = label(11.5f, 500), color = c.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Botón redondo de descarga con su anillo mientras trabaja. */
@Composable
fun MetaDownloadButton(flow: MetaFlow, size: androidx.compose.ui.unit.Dp = 40.dp) {
    val running = flow.progress?.running == true
    Box(
        Modifier.size(size).clip(CircleShape).background(AppTheme.colors.surfaceGlass)
            .border(1.dp, AppTheme.colors.borderStrong, CircleShape).onClick(!running, flow.start),
        contentAlignment = Alignment.Center,
    ) {
        if (running) SpinRing(size = size * 0.45f)
        else Icon(AppIcons.Download, "Descargar metadatos", tint = AppTheme.colors.textPrimary, modifier = Modifier.size(size * 0.45f))
    }
}
