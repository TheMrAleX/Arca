package com.themralex.arca.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.themralex.arca.BuildConfig
import com.themralex.arca.data.update.UpdateState
import com.themralex.arca.ui.LocalContainer
import com.themralex.arca.ui.theme.AppIcons
import com.themralex.arca.ui.theme.AppTheme

/** Hoja de «hay una versión nueva», con la descarga y la instalación. */
@Composable
fun UpdatePrompt() {
    val updater = LocalContainer.current.updater
    val state by updater.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val s = state
    val release = when (s) {
        is UpdateState.Available -> s.release
        is UpdateState.Downloading -> s.release
        is UpdateState.Ready -> s.release
        is UpdateState.DownloadFailed -> s.release
        else -> return
    }
    AppSheet(updater::dismiss) {
        SheetContent("Arca ${release.version}") {
            Text(
                "Tienes la ${BuildConfig.VERSION_NAME}. Tu biblioteca y tu progreso se conservan.",
                style = label(13f, 600), color = AppTheme.colors.textSecondary,
            )
            if (release.notes.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Column(Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState())) {
                    Text(release.notes, style = label(12.5f, 500).copy(lineHeight = 18.sp), color = AppTheme.colors.textFaint)
                }
            }
            Spacer(Modifier.height(18.dp))
            when (s) {
                is UpdateState.Downloading -> {
                    LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth(), color = AppTheme.colors.accent)
                    Spacer(Modifier.height(8.dp))
                    Text("Descargando… ${(s.progress * 100).toInt()} %", style = label(12.5f, 600), color = AppTheme.colors.textFaint)
                }
                is UpdateState.Ready -> PrimaryPill("Instalar", { updater.install(context, s.file) }, Modifier.fillMaxWidth())
                else -> {
                    if (s is UpdateState.DownloadFailed) {
                        Text("No se pudo descargar. Revisa la conexión.", style = label(12.5f, 600), color = AppTheme.colors.resume)
                        Spacer(Modifier.height(10.dp))
                    }
                    PrimaryPill("Actualizar", { updater.download(release) }, Modifier.fillMaxWidth(), icon = AppIcons.Download)
                }
            }
            if (s !is UpdateState.Downloading) {
                Spacer(Modifier.height(10.dp))
                GlassPill("Más tarde", updater::dismiss, Modifier.fillMaxWidth())
            }
        }
    }
}
