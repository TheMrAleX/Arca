package com.themralex.arca.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.themralex.arca.ui.LocalContainer
import com.themralex.arca.ui.Nav
import com.themralex.arca.ui.components.AppLogo
import com.themralex.arca.ui.components.AppName
import com.themralex.arca.ui.components.Backdrop
import com.themralex.arca.ui.components.PrimaryPill
import com.themralex.arca.ui.components.label
import com.themralex.arca.ui.components.onClick
import com.themralex.arca.ui.components.rememberAddFolder
import com.themralex.arca.ui.theme.AppIcons
import com.themralex.arca.ui.theme.AppTheme
import com.themralex.arca.ui.theme.DisplayXl
import kotlinx.coroutines.launch

@Composable
fun WelcomeScreen(nav: Nav) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    fun done() = scope.launch { c.prefs.setOnboarded(true); nav.finishWelcome() }
    val add = rememberAddFolder { done() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Backdrop(null, "Tu cine en tus carpetas", height = 560.dp)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                .padding(top = statusTop()).padding(horizontal = 24.dp),
        ) {
            Row(Modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                AppLogo(); Spacer(Modifier.width(10.dp)); AppName()
            }
            Column(Modifier.widthIn(max = 520.dp)) {
                Spacer(Modifier.height(100.dp))
                Text("Tu cine,\nen tus carpetas.", style = DisplayXl, color = AppTheme.colors.textHi)
                Text(
                    "Dile dónde están tus archivos. Yo los ordeno, saco las temporadas y los episodios de cada nombre, y recuerdo por dónde ibas.",
                    style = label(14f, 500).copy(lineHeight = 21.sp), color = Color(0xFFB9BFC8), modifier = Modifier.padding(top = 16.dp),
                )
                Column(Modifier.padding(top = 32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Feature(AppIcons.Lock, "Permiso de lectura", "Solo leo. Nunca muevo, renombro ni borro un archivo tuyo.")
                    Feature(AppIcons.Folder, "Elige tus carpetas", "Marca cada una como películas o series, o deja que lo deduzca.")
                    Feature(AppIcons.Check, "Y ya está", "El escaneo sigue en segundo plano. Puedes ver algo mientras tanto.")
                }
            }
            Spacer(Modifier.weight(1f).heightIn(min = 40.dp))
            PrimaryPill("Dar permiso y elegir carpeta", add, Modifier.fillMaxWidth().widthIn(max = 520.dp), height = 54.dp)
            Text(
                "Ya sé cómo va, sáltatelo", style = label(12.5f, 700), color = AppTheme.colors.textFaint,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp).clip(RoundedCornerShape(8.dp)).onClick { done() }.padding(12.dp),
            )
            Spacer(Modifier.height(navBottom() + 12.dp))
        }
    }
}

@Composable
private fun Feature(icon: ImageVector, title: String, text: String) {
    val c = AppTheme.colors
    Row {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(c.accent.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = c.accent, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.padding(top = 1.dp)) {
            Text(title, style = label(13.5f, 700), color = c.textPrimary)
            Text(text, style = label(12f, 500).copy(lineHeight = 17.sp), color = Color(0xFF9BA2AC), modifier = Modifier.padding(top = 3.dp))
        }
    }
}
