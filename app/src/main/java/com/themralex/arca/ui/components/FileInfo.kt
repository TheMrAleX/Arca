package com.themralex.arca.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.themralex.arca.data.db.FileEntity
import com.themralex.arca.data.db.FileKind
import com.themralex.arca.data.db.FolderEntity
import com.themralex.arca.data.model.Tracks
import com.themralex.arca.data.parse.Languages
import com.themralex.arca.data.scan.Saf
import com.themralex.arca.data.scan.Scanner
import com.themralex.arca.ui.LocalContainer
import com.themralex.arca.ui.theme.AppIcons
import com.themralex.arca.ui.theme.AppTheme
import com.themralex.arca.ui.theme.MonoText
import com.themralex.arca.ui.util.Fmt
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** Ruta real del archivo en el teléfono, o la legible si el proveedor no la da. */
fun fullPath(f: FileEntity, folder: FolderEntity?): String {
    if (folder == null) return f.relPath
    val base = Saf.filePath(Uri.parse(folder.treeUri)) ?: folder.displayPath
    return base.trimEnd('/') + "/" + f.relPath
}

/** De dónde sale lo que la app cree que es este archivo. */
fun identificationSource(f: FileEntity): String = when {
    f.manualKind != null -> "Corregido por ti"
    f.confidence == 100 && f.kind == FileKind.EPISODE -> "Por una regla que enseñaste en esta carpeta"
    f.rawEpisode != null && f.guessEpisode != null && f.rawEpisode != f.guessEpisode ->
        "Numeración seguida: el archivo dice ${f.rawEpisode}, que es el E%02d de la T${f.guessSeason}".format(f.guessEpisode)
    f.nfoTitle != null -> "Por el .nfo que hay junto al archivo"
    else -> "Por el nombre del archivo · ${f.confidence} % de confianza"
}

/** Hoja «Información del archivo»: dónde está y qué lleva dentro. */
@Composable
fun FileInfoSheet(fileId: Long, onDismiss: () -> Unit, onFix: (() -> Unit)? = null) {
    val c = LocalContainer.current
    val file by remember(fileId) { c.repo.db.files().flow(fileId) }.collectAsState(null)
    val subs by remember(fileId) { c.repo.db.files().subtitlesFlow(fileId) }.collectAsState(emptyList())
    val folders by c.repo.folders.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val f = file
    AppSheet(onDismiss) {
        SheetContent("Información del archivo") {
            if (f == null) {
                Text("Cargando…", style = label(13f, 500), color = AppTheme.colors.textMuted)
                return@SheetContent
            }
            val folder = folders.firstOrNull { it.id == f.folderId }
            val path = fullPath(f, folder)
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                val shape = RoundedCornerShape(12.dp)
                Column(
                    Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.05f))
                        .border(1.dp, Color.White.copy(alpha = 0.09f), shape).padding(12.dp),
                ) {
                    InfoKey("Ruta")
                    SelectionContainer {
                        Text(path, style = MonoText.copy(fontSize = 11.5.sp, lineHeight = 16.sp), color = Color(0xFFE4E7EC))
                    }
                }
                Spacer(Modifier.height(12.dp))
                val rows = buildList {
                    add("Carpeta" to (folder?.let { "${it.displayPath} · ${it.kind.displayName()}" } ?: "—"))
                    add("Tamaño" to Fmt.size(f.size))
                    if (f.lastModified > 0) add("Modificado" to date(f.lastModified))
                    add("En la app desde" to date(f.addedAt))
                    if (f.probed) {
                        add(
                            "Vídeo" to listOfNotNull(
                                f.videoCodec?.let { if (f.bitDepth > 8) "$it ${f.bitDepth} bits" else it }, f.hdr,
                                if (f.width > 0) "${f.width}×${f.height}" else null,
                            ).joinToString(" · ").ifEmpty { "—" },
                        )
                        if (f.durationMs > 0) add("Duración" to Fmt.clock(f.durationMs))
                        add("Audio" to Tracks.decode(f.audioTracks).joinToString(" · ") { t -> t.shortAudio + (t.codec?.let { " ($it)" } ?: "") }.ifEmpty { "—" })
                        val inner = Tracks.decode(f.subtitleTracks).map { t -> Languages.short(t.lang) + if (t.forced) " forzados" else "" }
                        val ext = subs.map { s -> Languages.short(s.subtitleLang) + " (${s.name})" }
                        add("Subtítulos" to (inner + ext).joinToString(" · ").ifEmpty { "Ninguno" })
                    } else add("Vídeo" to "Todavía sin analizar")
                    val what = when (Scanner.effectiveKind(f)) {
                        FileKind.EPISODE -> listOfNotNull(
                            Scanner.effectiveTitle(f),
                            Scanner.effectiveSeason(f)?.let { s -> Scanner.effectiveEpisode(f)?.let { e -> "T$s·E%02d".format(e) } },
                        ).joinToString(" · ")
                        FileKind.MOVIE -> listOfNotNull(f.manualTitle ?: f.nfoTitle ?: f.guessTitle, (f.manualYear ?: f.nfoYear ?: f.guessYear)?.toString()).joinToString(" · ")
                        else -> "Sin identificar"
                    }
                    add("Es" to what)
                    add("Cómo lo sé" to identificationSource(f))
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEach { (k, v) ->
                        Row {
                            Text(
                                k.uppercase(), style = label(10f, 800).copy(letterSpacing = 0.08.em), color = Color(0xFF7E8691),
                                modifier = Modifier.width(96.dp).padding(top = 2.dp),
                            )
                            Text(v, style = label(12.5f, 600), color = Color(0xFFD6DAE0), modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassPill("Copiar ruta", { copy(ctx, path) }, icon = AppIcons.Copy, height = 44.dp, fontSize = 13f)
                if (onFix != null) GlassPill("Corregir", onFix, icon = AppIcons.Edit, height = 44.dp, fontSize = 13f)
            }
        }
    }
}

@Composable
private fun InfoKey(k: String) {
    Text(
        k.uppercase(), style = label(10f, 800).copy(letterSpacing = 0.08.em), color = Color(0xFF7E8691),
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

private fun date(ts: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.forLanguageTag("es-ES")).format(Date(ts))

private fun copy(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Ruta", text))
    Toast.makeText(ctx, "Ruta copiada", Toast.LENGTH_SHORT).show()
}
