package com.themralex.arca.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.themralex.arca.container
import com.themralex.arca.data.parse.FolderKind
import com.themralex.arca.data.scan.Saf
import com.themralex.arca.data.scan.ScanState
import com.themralex.arca.ui.theme.AppIcons
import com.themralex.arca.ui.theme.AppTheme
import com.themralex.arca.ui.theme.DisplayM
import com.themralex.arca.ui.theme.MonoText
import com.themralex.arca.ui.util.Fmt
import kotlinx.coroutines.launch

fun FolderKind.displayName() = when (this) {
    FolderKind.MOVIES -> "Películas"
    FolderKind.SERIES -> "Series"
    FolderKind.MIXED -> "Mixta"
    FolderKind.AUTO -> "Detectar sola"
}

/** Lo que probablemente contiene una carpeta por su nombre; solo para preseleccionar. */
fun guessKind(path: String): FolderKind {
    val p = path.lowercase()
    return when {
        Regex("serie|tv ?show|temporada|season").containsMatchIn(p) -> FolderKind.SERIES
        Regex("pel[ií]cula|movie|film|cine").containsMatchIn(p) -> FolderKind.MOVIES
        else -> FolderKind.AUTO
    }
}

/**
 * Añadir carpeta: selector de SAF y, al volver, la hoja «¿Qué contiene esta carpeta?».
 * Devuelve la función que lanza el selector.
 */
@Composable
fun rememberAddFolder(onAdded: (Long) -> Unit = {}): () -> Unit {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) pending = uri.toString()
    }
    pending?.let { u ->
        val uri = Uri.parse(u)
        val path = remember(u) { Saf.displayPath(uri) }
        FolderKindSheet(
            path = path, initial = guessKind(path), confirm = "Explorar esta carpeta",
            onDismiss = { pending = null },
            onConfirm = { kind ->
                pending = null
                scope.launch {
                    val id = ctx.container.repo.addFolder(uri, kind)
                    onAdded(id)
                }
            },
        )
    }
    return { runCatching { launcher.launch(null) } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderKindSheet(
    path: String,
    initial: FolderKind,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: (FolderKind) -> Unit,
) {
    var kind by remember { mutableStateOf(if (initial == FolderKind.MIXED) FolderKind.AUTO else initial) }
    AppSheet(onDismiss) {
        SheetContent("¿Qué contiene esta carpeta?") {
            Row(
                Modifier.clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Folder, null, tint = AppTheme.colors.textMuted, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(7.dp))
                Text(path, style = MonoText.copy(fontSize = 11.sp), color = AppTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                KindOption("Series", "Busca temporada y episodio en cada nombre", kind == FolderKind.SERIES) { kind = FolderKind.SERIES }
                KindOption("Películas", "Un archivo, un título, con su año", kind == FolderKind.MOVIES) { kind = FolderKind.MOVIES }
                KindOption("Detectar sola", "Decide por los nombres y pregunta si duda", kind == FolderKind.AUTO) { kind = FolderKind.AUTO }
            }
            Spacer(Modifier.height(16.dp))
            PrimaryPill(confirm, { onConfirm(kind) }, Modifier.fillMaxWidth(), height = 50.dp)
        }
    }
}

@Composable
private fun KindOption(title: String, desc: String, selected: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(13.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape)
            .background(if (selected) c.accent.copy(alpha = 0.12f) else c.surface)
            .border(1.dp, if (selected) c.accent else Color.White.copy(alpha = 0.09f), shape)
            .onClick(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioDot(selected)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = label(13.5f, 700), color = if (selected) c.textHi else c.textPrimary)
            Text(desc, style = label(11f, 500), color = c.textMuted, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = AppTheme.colors.surfaceSheet,
        contentColor = AppTheme.colors.textPrimary,
        scrimColor = Color(0xFF06080A).copy(alpha = 0.66f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 16.dp).size(40.dp, 4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)))
        },
    ) {
        Column(Modifier.navigationBarsPadding()) { content() }
    }
}

/** Anillo que gira: el indicador de escaneo del diseño. */
@Composable
fun SpinRing(modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 20.dp) {
    val accent = AppTheme.colors.accent
    val t = rememberInfiniteTransition(label = "ring")
    val angle by t.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "a")
    Canvas(modifier.size(size).rotate(angle)) {
        val w = 2.dp.toPx()
        drawArc(accent.copy(alpha = 0.3f), 0f, 360f, false, style = Stroke(w), topLeft = Offset(w / 2, w / 2), size = Size(this.size.width - w, this.size.height - w))
        drawArc(accent, -90f, 90f, false, style = Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round), topLeft = Offset(w / 2, w / 2), size = Size(this.size.width - w, this.size.height - w))
    }
}

/** Banner de escaneo en vivo: anillo, ruta actual, pausar/seguir, barra y recuento. */
@Composable
fun ScanBanner(state: ScanState, onPause: () -> Unit, onResume: () -> Unit, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(c.accent.copy(alpha = 0.08f))
            .border(1.dp, c.accent.copy(alpha = 0.22f), shape).padding(horizontal = 14.dp, vertical = 13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (state.running) SpinRing() else Icon(AppIcons.Pause, null, tint = c.accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            val what = when {
                state.paused -> "Exploración en pausa"
                state.phase == ScanState.Phase.PROBING -> "Leyendo pistas y miniaturas…"
                else -> "Explorando ${state.currentPath ?: state.folderName ?: ""}…"
            }
            Text(what, style = label(12.5f, 700), color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            GlassPill(if (state.paused) "Seguir" else "Pausar", if (state.paused) onResume else onPause, height = 28.dp, fontSize = 11.5f)
        }
        Spacer(Modifier.height(11.dp))
        ProgressLine(state.fraction, height = 4.dp, track = Color.White.copy(alpha = 0.16f), color = c.accent)
        Spacer(Modifier.height(8.dp))
        val parts = buildList {
            if (state.total > 0) add("${Fmt.count(state.done)} de ${Fmt.count(state.total)} archivos") else add("Buscando archivos…")
            if (state.newTitles > 0) add(Fmt.plural(state.newTitles, "título nuevo", "títulos nuevos"))
            if (state.unidentified > 0) add("${state.unidentified} sin identificar")
        }
        Text(parts.joinToString(" · "), style = label(11f, 600), color = c.textMuted)
    }
}

/** Estado vacío con las tres carátulas discontinuas del diseño. */
@Composable
fun EmptyState(
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    link: String? = null,
    onLink: (() -> Unit)? = null,
) {
    val c = AppTheme.colors
    Column(modifier.fillMaxWidth().padding(horizontal = 34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(132.dp)) {
            Canvas(Modifier.size(132.dp)) {
                drawCircle(
                    androidx.compose.ui.graphics.Brush.radialGradient(
                        listOf(c.accent.copy(alpha = 0.16f), Color.Transparent), Offset(size.width / 2, size.height * 0.42f), size.width * 0.5f,
                    ),
                )
            }
            DashedCard(Modifier.offset(18.dp, 26.dp).rotate(-9f).size(42.dp, 62.dp))
            DashedCard(Modifier.offset(68.dp, 22.dp).rotate(7f).size(42.dp, 62.dp))
            Box(
                Modifier.offset(43.dp, 46.dp).size(46.dp, 68.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.05f))
                    .border(1.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Folder, null, tint = c.textFaint, modifier = Modifier.size(18.dp)) }
        }
        Spacer(Modifier.height(26.dp))
        Text(title, style = DisplayM.copy(fontSize = 24.sp), color = c.textHi, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(text, style = label(13.5f, 500).copy(lineHeight = 20.sp), color = Color(0xFF9BA2AC), textAlign = TextAlign.Center)
        if (action != null && onAction != null) {
            Spacer(Modifier.height(26.dp))
            PrimaryPill(action, onAction, icon = AppIcons.Plus, height = 50.dp)
        }
        if (link != null && onLink != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                link, style = label(12.5f, 700), color = c.textFaint,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).onClick(onClick = onLink).padding(12.dp),
            )
        }
    }
}

@Composable
private fun DashedCard(modifier: Modifier) {
    Canvas(modifier) {
        drawRoundRect(
            Color.White.copy(alpha = 0.2f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(7.dp.toPx()),
            style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
        )
    }
}

/** Tarjeta de nota con icono a la izquierda y enlace a la derecha. */
@Composable
fun NoteCard(text: String, modifier: Modifier = Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector = AppIcons.Clock, link: String? = null, onLink: (() -> Unit)? = null) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.035f)).border(1.dp, Color.White.copy(alpha = 0.07f), shape)
            .padding(horizontal = 15.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = c.textFaint, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(text, style = label(12f, 500).copy(lineHeight = 17.sp), color = Color(0xFF9BA2AC), modifier = Modifier.weight(1f))
        if (link != null && onLink != null) {
            Text(link, style = label(12f, 800), color = c.accent, modifier = Modifier.clip(RoundedCornerShape(6.dp)).onClick(onClick = onLink).padding(8.dp))
        }
    }
}
