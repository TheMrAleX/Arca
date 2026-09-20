package com.themralex.arca.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.themralex.arca.data.Backup
import com.themralex.arca.data.BackupPart
import com.themralex.arca.ui.LocalContainer
import com.themralex.arca.ui.Nav
import com.themralex.arca.ui.components.AppSheet
import com.themralex.arca.ui.components.AppSwitch
import com.themralex.arca.ui.components.BackBar
import com.themralex.arca.ui.components.Overline
import com.themralex.arca.ui.components.PrimaryPill
import com.themralex.arca.ui.components.SettingsGroup
import com.themralex.arca.ui.components.SettingsRow
import com.themralex.arca.ui.components.SheetContent
import com.themralex.arca.ui.components.label
import com.themralex.arca.ui.components.onClick
import com.themralex.arca.ui.theme.AppIcons
import com.themralex.arca.ui.theme.AppTheme
import com.themralex.arca.ui.util.Fmt
import kotlinx.coroutines.launch

private val PartTitle = mapOf(
    BackupPart.FOLDERS to "Carpetas vigiladas",
    BackupPart.DECISIONS to "Lo que corregí a mano",
    BackupPart.SETTINGS to "Ajustes",
)

private val PartHint = mapOf(
    BackupPart.FOLDERS to "A dónde apunta cada una y qué guarda. El permiso hay que volver a darlo.",
    BackupPart.DECISIONS to "«Revisar coincidencias»: títulos, temporadas, lo escondido y las reglas aprendidas.",
    BackupPart.SETTINGS to "Idiomas, subtítulos, clave de TMDB, spoilers…",
)

/**
 * Llevarse la biblioteca a otro móvil —o a otra app, si el paquete cambia de nombre— sin volver
 * a colocarlo todo. Lo único que no cabe en el archivo es el permiso de las carpetas: eso se lo
 * da el sistema a una app concreta y no se puede ceder, así que se vuelve a pedir aquí, con el
 * selector abierto ya dentro de cada carpeta.
 */
@Composable
fun BackupScreen(nav: Nav) {
    val c = LocalContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var parts by remember { mutableStateOf(BackupPart.entries.toSet()) }
    var loaded by remember { mutableStateOf<Backup?>(null) }
    var missing by remember { mutableStateOf<List<Backup.Folder>>(emptyList()) }
    var granting by remember { mutableStateOf<Backup.Folder?>(null) }
    var waiting by remember { mutableStateOf(0) }
    var refresh by remember { mutableStateOf(0) }

    LaunchedEffect(refresh) {
        val p = c.repo.backup.pending()
        waiting = p.items.size + p.decisions.size + p.rules.size
    }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val b = c.repo.exportBackup(uri, parts)
            Toast.makeText(ctx, if (b != null) exported(b) else "No he podido escribir el archivo", Toast.LENGTH_LONG).show()
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            loaded = c.repo.readBackup(uri)
            if (loaded == null) Toast.makeText(ctx, "Ese archivo no parece una copia", Toast.LENGTH_LONG).show()
        }
    }
    val granter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val from = granting
        granting = null
        if (uri != null && from != null) scope.launch {
            c.repo.restoreFolder(uri, from)
            missing = missing.filterNot { it.treeUri == from.treeUri }
            refresh++
            Toast.makeText(ctx, "«${from.name}» recuperada. La estoy explorando.", Toast.LENGTH_LONG).show()
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = statusTop()).padding(horizontal = 16.dp),
    ) {
        BackBar("Copia de seguridad", nav::back)
        Column(Modifier.widthIn(max = 640.dp)) {
            Note(
                "Todo vive en este teléfono, sin cuenta ni nube. Exporta antes de cambiar de móvil, " +
                    "de formatear o de instalar una versión con otro nombre de paquete.",
            )

            Overline("Qué llevarse", Modifier.padding(top = 20.dp, bottom = 8.dp))
            SettingsGroup {
                SettingsRow(
                    "Progreso", subtitle = "Por dónde ibas y qué diste por visto. Va siempre.",
                    icon = AppIcons.History, divider = false, chevron = false,
                )
                BackupPart.entries.forEach { part ->
                    SettingsRow(
                        PartTitle.getValue(part), subtitle = PartHint.getValue(part), icon = iconOf(part),
                        trailing = {
                            AppSwitch(part in parts, { on -> parts = if (on) parts + part else parts - part })
                        },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            PrimaryPill("Exportar a un archivo", { runCatching { exporter.launch(c.repo.exportFileName()) } }, Modifier.fillMaxWidth())

            Overline("Traer una copia", Modifier.padding(top = 24.dp, bottom = 8.dp))
            SettingsGroup {
                SettingsRow(
                    "Importar desde un archivo", subtitle = "Se une con lo que ya hay; gana lo más reciente",
                    icon = AppIcons.Upload, divider = false,
                    onClick = { runCatching { picker.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) } },
                )
            }

            if (missing.isNotEmpty()) {
                Overline("Carpetas por conceder", Modifier.padding(top = 24.dp, bottom = 8.dp))
                Text(
                    "El permiso de lectura se lo da el sistema a cada app por separado, así que no viaja " +
                        "en la copia. Toca una y te abro el selector ya dentro: solo hay que confirmar.",
                    style = label(12f, 500).copy(lineHeight = 17.sp), color = Color(0xFF9BA2AC),
                    modifier = Modifier.padding(bottom = 10.dp),
                )
                SettingsGroup {
                    missing.forEachIndexed { i, f ->
                        SettingsRow(
                            f.name, subtitle = f.displayPath, icon = AppIcons.Folder, divider = i > 0,
                            value = "Dar permiso",
                            onClick = {
                                granting = f
                                runCatching { granter.launch(c.repo.backup.initialUriFor(f)) }
                                    .onFailure { granting = null }
                            },
                        )
                    }
                }
            }

            if (waiting > 0) {
                Overline("A la espera", Modifier.padding(top = 24.dp, bottom = 8.dp))
                SettingsGroup {
                    SettingsRow(
                        Fmt.plural(waiting, "cosa importada esperando", "cosas importadas esperando"),
                        subtitle = "Se colocan solas en cuanto explore la carpeta a la que pertenecen",
                        icon = AppIcons.Clock, divider = false, chevron = false,
                    )
                    SettingsRow(
                        "Olvidarlo", subtitle = "Tira lo que quedó esperando y deja de intentarlo",
                        icon = AppIcons.Trash, titleColor = AppTheme.colors.textSecondary,
                        onClick = { scope.launch { c.repo.backup.clearPending(); refresh++ } },
                    )
                }
            }
        }
        Spacer(Modifier.height(navBottom() + 24.dp))
    }

    loaded?.let { b ->
        ImportSheet(
            backup = b,
            onDismiss = { loaded = null },
            onImport = { chosen ->
                loaded = null
                scope.launch {
                    val r = c.repo.applyBackup(b, chosen)
                    missing = r.missingFolders
                    refresh++
                    Toast.makeText(ctx, if (r.failed) "No he podido leer esa copia entera" else imported(r.progress, r.decisions), Toast.LENGTH_LONG).show()
                }
            },
        )
    }
}

@Composable
private fun ImportSheet(backup: Backup, onDismiss: () -> Unit, onImport: (Set<BackupPart>) -> Unit) {
    val s = backup.summary
    var chosen by remember {
        mutableStateOf(
            buildSet {
                if (s.folders > 0) add(BackupPart.FOLDERS)
                if (s.decisions > 0 || s.rules > 0) add(BackupPart.DECISIONS)
                if (s.settings) add(BackupPart.SETTINGS)
            }
        )
    }
    AppSheet(onDismiss) {
        SheetContent("¿Qué traigo de la copia?") {
            Text(
                listOfNotNull(
                    backup.app.takeIf { it.isNotBlank() },
                    Fmt.ago(backup.exportedAt).takeIf { backup.exportedAt > 0 },
                    backup.profile.takeIf { it.isNotBlank() },
                ).joinToString(" · "),
                style = label(12f, 600), color = AppTheme.colors.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(14.dp))
            SettingsGroup {
                SettingsRow(
                    "Progreso", value = "${s.progress}", icon = AppIcons.History, divider = false, chevron = false,
                    subtitle = if (s.progress == 0) "Esta copia no lleva progreso" else "Va siempre",
                )
                BackupPart.entries.forEach { part ->
                    val n = when (part) {
                        BackupPart.FOLDERS -> s.folders
                        BackupPart.DECISIONS -> s.decisions + s.rules
                        BackupPart.SETTINGS -> if (s.settings) 1 else 0
                    }
                    SettingsRow(
                        PartTitle.getValue(part), icon = iconOf(part),
                        subtitle = if (n == 0) "No viene en esta copia" else PartHint.getValue(part),
                        trailing = {
                            if (n > 0) AppSwitch(part in chosen, { on -> chosen = if (on) chosen + part else chosen - part })
                            else Text("—", style = label(13f, 700), color = AppTheme.colors.textFaint)
                        },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            PrimaryPill("Importar", { onImport(chosen) }, Modifier.fillMaxWidth(), height = 50.dp)
        }
    }
}

@Composable
private fun Note(text: String) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(shape).background(Color.White.copy(alpha = 0.035f))
            .border(1.dp, Color.White.copy(alpha = 0.07f), shape).padding(14.dp),
    ) {
        Icon(AppIcons.Info, null, tint = AppTheme.colors.textFaint, modifier = Modifier.size(16.dp).padding(top = 1.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = label(12f, 500).copy(lineHeight = 17.sp), color = Color(0xFF9BA2AC))
    }
}

private fun iconOf(part: BackupPart) = when (part) {
    BackupPart.FOLDERS -> AppIcons.Folder
    BackupPart.DECISIONS -> AppIcons.Question
    BackupPart.SETTINGS -> AppIcons.Settings
}

private fun exported(b: Backup): String {
    val s = b.summary
    val parts = listOfNotNull(
        Fmt.plural(s.progress, "título", "títulos").takeIf { s.progress > 0 },
        Fmt.plural(s.folders, "carpeta", "carpetas").takeIf { s.folders > 0 },
        Fmt.plural(s.decisions + s.rules, "decisión", "decisiones").takeIf { s.decisions + s.rules > 0 },
    )
    return if (parts.isEmpty()) "Copia vacía: no había nada que guardar" else "Exportado: ${parts.joinToString(", ")}"
}

private fun imported(progress: Int, decisions: Int): String {
    val parts = listOfNotNull(
        Fmt.plural(progress, "título", "títulos").takeIf { progress > 0 },
        Fmt.plural(decisions, "decisión", "decisiones").takeIf { decisions > 0 },
    )
    return if (parts.isEmpty()) "Nada que colocar todavía: falta conceder las carpetas"
    else "Importado: ${parts.joinToString(" y ")}"
}
