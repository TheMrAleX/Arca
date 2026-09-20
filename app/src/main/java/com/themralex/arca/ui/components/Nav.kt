package com.themralex.arca.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.themralex.arca.R
import com.themralex.arca.ui.theme.AppIcons
import com.themralex.arca.ui.theme.AppTheme
import com.themralex.arca.ui.theme.DisplayFamily
import com.themralex.arca.ui.theme.OnArtShadow
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

enum class TopDest(val label: String, val icon: ImageVector) {
    HOME("Inicio", AppIcons.Home),
    SEARCH("Buscar", AppIcons.Search),
    LIBRARY("Biblioteca", AppIcons.Library),
    SETTINGS("Ajustes", AppIcons.Settings),
}

@Composable
fun glassStyle(tint: Color, blur: Dp = 22.dp) = HazeStyle(
    backgroundColor = AppTheme.colors.bg,
    tint = HazeTint(tint),
    blurRadius = blur,
    noiseFactor = 0f,
)

/** Barra inferior: 74 dp + inset de navegación, cristal `navBar`, línea superior al 8 %. */
@Composable
fun BottomNav(current: TopDest?, onSelect: (TopDest) -> Unit, haze: HazeState, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    Column(
        modifier.fillMaxWidth()
            .hazeEffect(haze, glassStyle(c.navBar))
            .drawBehind { drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)),
    ) {
        Row(Modifier.fillMaxWidth().height(74.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.Top) {
            TopDest.entries.forEach { d ->
                val active = d == current
                Column(
                    Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(14.dp)).onClick { onSelect(d) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Icon(d.icon, null, tint = if (active) c.accent else c.textFaint, modifier = Modifier.size(21.dp))
                    Spacer(Modifier.height(5.dp))
                    Text(d.label, style = label(10.5f, if (active) 700 else 600), color = if (active) c.accent else c.textFaint)
                }
            }
        }
    }
}

/** Riel lateral de 76 dp para horizontal: logo arriba, destinos, avatar abajo. */
@Composable
fun SideRail(
    current: TopDest?,
    onSelect: (TopDest) -> Unit,
    haze: HazeState,
    avatarName: String,
    avatarColor: Long,
    onAvatar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = AppTheme.colors
    Box(
        modifier.fillMaxHeight()
            .hazeEffect(haze, glassStyle(c.bg.copy(alpha = 0.6f), 24.dp))
            .drawBehind { drawLine(Color.White.copy(alpha = 0.07f), Offset(size.width, 0f), Offset(size.width, size.height), 1.dp.toPx()) }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical)),
    ) {
        Column(Modifier.width(76.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(18.dp))
            AppLogo(32.dp, 10.dp)
            Spacer(Modifier.weight(1f))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                TopDest.entries.forEach { d ->
                    val active = d == current
                    Column(
                        Modifier.size(56.dp, 52.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (active) c.accent.copy(alpha = 0.13f) else Color.Transparent)
                            .onClick { onSelect(d) },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(d.icon, null, tint = if (active) c.accent else c.textFaint, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.height(4.dp))
                        Text(d.label, style = label(9f, if (active) 700 else 600), color = if (active) c.accent else c.textFaint, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Avatar(avatarName, avatarColor, size = 32.dp, fontSize = 12f, onClick = onAvatar)
            Spacer(Modifier.height(20.dp))
        }
    }
}

/**
 * La marca dentro de su cuadrado: sola, las tres barras se leen como el botón de menú de
 * cualquier app, así que el contenedor no es decoración. Degradado y borde de acento son los
 * mismos que los del avatar, porque el hueco se perdía en cuanto el fondo era claro.
 */
@Composable
fun AppLogo(size: Dp = 28.dp, radius: Dp = 9.dp) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(radius)
    Box(
        Modifier.size(size)
            .shadow(6.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .cssGradient(150f, lerp(c.accent, AvatarBase, 0.62f), AvatarBase)
            .border(1.5.dp, c.accent, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(AppIcons.Mark, null, tint = c.textHi, modifier = Modifier.size(size * 0.62f))
    }
}

@Composable
fun AppName(size: Float = 16f) {
    Text(
        androidx.compose.ui.res.stringResource(R.string.app_name),
        style = TextStyle(
            fontFamily = DisplayFamily, fontWeight = FontWeight.ExtraBold, fontSize = size.sp,
            letterSpacing = (-0.015).em, shadow = OnArtShadow,
        ),
        color = AppTheme.colors.textPrimary,
    )
}
