package com.themralex.arca.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.themralex.arca.ui.theme.AppIcons
import com.themralex.arca.ui.theme.AppTheme
import com.themralex.arca.ui.theme.BodyFamily
import com.themralex.arca.ui.theme.DisplayM
import com.themralex.arca.ui.theme.DisplayS
import com.themralex.arca.ui.theme.OverlineText

val IconTint = Color(0xFFE4E7EC)

fun Modifier.onClick(enabled: Boolean = true, onClick: () -> Unit): Modifier =
    if (enabled) clickable(onClick = onClick) else this

fun label(size: Float, weight: Int, color: Color = Color.Unspecified) = TextStyle(
    fontFamily = BodyFamily, fontWeight = FontWeight(weight), fontSize = size.sp, lineHeight = (size * 1.35f).sp, color = color,
)

@Composable
fun Overline(text: String, modifier: Modifier = Modifier, color: Color = AppTheme.colors.textFaint) {
    Text(text.uppercase(), style = OverlineText, color = color, modifier = modifier, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = DisplayM, color = AppTheme.colors.textHi, modifier = modifier, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Cabecera de pantalla de nivel superior: título a 25 + acciones a la derecha, 48 de alto. */
@Composable
fun TopTitleBar(title: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        ScreenTitle(title, Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

/** Barra de pantalla de detalle: volver + título pequeño + acciones. */
@Composable
fun BackBar(title: String?, onBack: () -> Unit, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIcon(AppIcons.Back, "Volver", onBack, Modifier.offset(x = (-10).dp))
        if (title != null) {
            Text(
                title, style = DisplayS.copy(fontSize = 19.sp), color = AppTheme.colors.textHi,
                modifier = Modifier.weight(1f).offset(x = (-6).dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        } else Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: String? = "Ver todo", onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = DisplayS, color = AppTheme.colors.textHi, modifier = Modifier.weight(1f))
        if (onAction != null && action != null) {
            Row(
                Modifier.clip(RoundedCornerShape(8.dp)).onClick(onClick = onAction).padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(action, style = label(12f, 700), color = AppTheme.colors.textMuted)
                Spacer(Modifier.width(4.dp))
                Icon(AppIcons.ChevronRight, null, tint = AppTheme.colors.textMuted, modifier = Modifier.size(13.dp))
            }
        }
    }
}

@Composable
fun ProgressLine(
    fraction: Float,
    modifier: Modifier = Modifier,
    height: Dp = 4.dp,
    track: Color = Color.White.copy(alpha = 0.18f),
    color: Color = AppTheme.colors.resume,
    rounded: Boolean = true,
) {
    val shape = if (rounded) RoundedCornerShape(height) else RoundedCornerShape(0.dp)
    Box(modifier.fillMaxWidth().height(height).clip(shape).background(track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).clip(shape).background(color))
    }
}

@Composable
fun PrimaryPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    height: Dp = 48.dp,
    enabled: Boolean = true,
    color: Color = AppTheme.colors.accent,
) {
    Row(
        modifier.height(height).clip(CircleShape).background(color).onClick(enabled, onClick)
            .alpha(if (enabled) 1f else 0.45f).padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = AppTheme.colors.onAccent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(9.dp))
        }
        Text(text, style = label(14.5f, 800), color = AppTheme.colors.onAccent, maxLines = 1)
    }
}

@Composable
fun GlassPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    height: Dp = 48.dp,
    textColor: Color = AppTheme.colors.textPrimary,
    enabled: Boolean = true,
    fontSize: Float = 14f,
) {
    Row(
        modifier.height(height).clip(CircleShape).background(AppTheme.colors.surfaceGlass)
            .border(1.dp, AppTheme.colors.borderStrong, CircleShape).onClick(enabled, onClick)
            .alpha(if (enabled) 1f else 0.45f).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = textColor, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = label(fontSize, 700), color = textColor, maxLines = 1)
    }
}

@Composable
fun RoundIcon(
    icon: ImageVector,
    description: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 21.dp,
    glass: Boolean = false,
    tint: Color = IconTint,
    enabled: Boolean = true,
) {
    Box(
        modifier.size(size).clip(CircleShape)
            .then(if (glass) Modifier.background(AppTheme.colors.surfaceGlass).border(1.dp, AppTheme.colors.borderStrong, CircleShape) else Modifier)
            .onClick(enabled, onClick).alpha(if (enabled) 1f else 0.4f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = tint, modifier = Modifier.size(iconSize))
    }
}

@Composable
fun FilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dropdown: Boolean = false,
    height: Dp = 32.dp,
) {
    val c = AppTheme.colors
    val shape = CircleShape
    Row(
        modifier.height(height).clip(shape)
            .background(if (selected) c.accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f))
            .border(1.dp, if (selected) c.accent else Color.White.copy(alpha = 0.10f), shape)
            .onClick(onClick = onClick).padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = label(12f, 700), color = if (selected) c.accent else c.textMuted, maxLines = 1)
        if (dropdown) {
            Spacer(Modifier.width(5.dp))
            Icon(AppIcons.ChevronDown, null, tint = if (selected) c.accent else c.textMuted, modifier = Modifier.size(11.dp))
        }
    }
}

@Composable
fun SegmentedTabs(
    items: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 34.dp,
    enabled: Boolean = true,
) {
    val c = AppTheme.colors
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, c.border, RoundedCornerShape(12.dp)).padding(4.dp).alpha(if (enabled) 1f else 0.45f),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEachIndexed { i, s ->
            val active = i == selected
            val bg by animateColorAsState(if (active) c.accent else Color.Transparent, label = "seg")
            Box(
                Modifier.weight(1f).height(height).clip(RoundedCornerShape(9.dp)).background(bg).onClick(enabled) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(s, style = label(12.5f, if (active) 800 else 700), color = if (active) c.onAccent else c.textMuted, maxLines = 1)
            }
        }
    }
}

/**
 * Secciones que se pasan como páginas: deslizar de lado se va a la de al lado y la que entra
 * lo hace por su lado. El arrastre se coge en el contenedor y solo cuando es claramente
 * horizontal, así las listas de dentro siguen desplazándose a lo suyo.
 */
@Composable
fun SwipeSections(
    selected: Int,
    onSelect: (Int) -> Unit,
    count: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable (Int) -> Unit,
) {
    val threshold = with(LocalDensity.current) { 56.dp.toPx() }
    val drag = remember { mutableFloatStateOf(0f) }
    val swipe = if (!enabled) Modifier else Modifier.pointerInput(selected, count) {
        detectHorizontalDragGestures(
            onDragStart = { drag.floatValue = 0f },
            onDragCancel = { drag.floatValue = 0f },
            onDragEnd = {
                val step = if (drag.floatValue <= -threshold) 1 else if (drag.floatValue >= threshold) -1 else 0
                val next = selected + step
                if (step != 0 && next in 0 until count) onSelect(next)
                drag.floatValue = 0f
            },
        ) { _, amount -> drag.floatValue += amount }
    }
    AnimatedContent(
        targetState = selected,
        modifier = modifier.then(swipe),
        transitionSpec = {
            val forward = targetState > initialState
            (slideInHorizontally(tween(230)) { w -> if (forward) w / 5 else -w / 5 } + fadeIn(tween(160)))
                .togetherWith(slideOutHorizontally(tween(230)) { w -> if (forward) -w / 5 else w / 5 } + fadeOut(tween(140)))
                .using(SizeTransform(clip = false))
        },
        label = "secciones",
    ) { i -> content(i) }
}

@Composable
fun AppSwitch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    val bg by animateColorAsState(if (checked) c.accent else Color.White.copy(alpha = 0.16f), label = "sw")
    val knob by animateColorAsState(if (checked) c.bg else c.textSecondary, label = "knob")
    val x by animateDpAsState(if (checked) 18.dp else 0.dp, label = "x")
    Box(
        modifier.size(46.dp, 28.dp).clip(CircleShape).background(bg).onClick { onChange(!checked) }.padding(3.dp),
    ) {
        Box(Modifier.offset(x = x).size(22.dp).clip(CircleShape).background(knob))
    }
}

@Composable
fun CountBadge(n: Int, modifier: Modifier = Modifier, color: Color = AppTheme.colors.resume) {
    Box(
        modifier.heightIn(min = 22.dp).widthIn(min = 22.dp).clip(CircleShape).background(color).padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text("$n", style = label(11.5f, 800), color = Color(0xFF14100E))
    }
}

/**
 * Grupo de ajustes: tarjeta con filas separadas por una línea al 6 %. Con [glass], para pantallas con
 * luz ambiental: el color se trasluce y el borde brilla arriba, que es de donde viene la luz.
 */
@Composable
fun SettingsGroup(modifier: Modifier = Modifier, glass: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(if (glass) 18.dp else 14.dp)
    val fill = if (glass) Color.White.copy(alpha = 0.055f) else AppTheme.colors.surface
    val edge = if (glass) Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.05f)))
    else SolidColor(AppTheme.colors.border)
    Column(modifier.fillMaxWidth().clip(shape).background(fill).border(1.dp, edge, shape), content = content)
}

@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    subtitle: String? = null,
    divider: Boolean = true,
    chevron: Boolean = true,
    badge: Int? = null,
    icon: ImageVector? = null,
    titleColor: Color = AppTheme.colors.textPrimary,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    iconTint: Color? = null,
) {
    val c = AppTheme.colors
    val tiled = icon != null && iconTint != null
    Column(modifier.fillMaxWidth()) {
        if (divider) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.06f)))
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 14.dp, vertical = if (tiled) 12.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (tiled) 14.dp else 12.dp),
        ) {
            if (icon != null) {
                if (iconTint != null) IconTile(icon, iconTint)
                else Icon(icon, null, tint = c.textSecondary, modifier = Modifier.size(19.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = label(13.5f, 600), color = titleColor)
                if (subtitle != null) Text(subtitle, style = label(11.5f, 500), color = c.textFaint, modifier = Modifier.padding(top = 2.dp))
            }
            if (value != null) {
                Text(
                    value, style = label(12.5f, 600), color = c.textFaint, textAlign = TextAlign.End,
                    modifier = Modifier.widthIn(max = 200.dp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            if (badge != null && badge > 0) CountBadge(badge)
            if (trailing != null) trailing()
            else if (chevron && onClick != null) Icon(AppIcons.ChevronRight, null, tint = c.textDisabled, modifier = Modifier.size(15.dp))
        }
    }
}

/** Icono sobre una ficha de color: lo que permite encontrar un apartado sin leer. */
@Composable
fun IconTile(icon: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Dp = 38.dp) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.3f))
            // Brillo arriba: la misma luz de la pantalla cayendo sobre la ficha.
            .background(Brush.verticalGradient(listOf(lerp(tint, Color.White, 0.16f), tint))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.54f))
    }
}

@Composable
fun Avatar(name: String, color: Long, modifier: Modifier = Modifier, size: Dp = 32.dp, fontSize: Float = 12.5f, onClick: (() -> Unit)? = null) {
    Box(
        modifier.size(size).clip(CircleShape)
            .cssGradient(150f, Color(color), AvatarBase)
            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(name.trim().take(1).uppercase().ifEmpty { "?" }, style = label(fontSize, 700), color = Color(0xFFE4E7EC))
    }
}

/** Fondo común del avatar y del logo: el pie oscuro de su degradado. */
val AvatarBase = Color(0xFF1A2233)

/** Colores de avatar para perfiles nuevos (primer color del par de la paleta, subido un punto). */
val ProfileColors = listOf(0xFF4C3A70, 0xFF1F5C55, 0xFF6B3A2A, 0xFF22486B, 0xFF5A2A4C, 0xFF4A5A2A)

@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    mono: Boolean = false,
    numeric: Boolean = false,
    leading: ImageVector? = null,
    height: Dp = 44.dp,
    onDone: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(12.dp)
    val style = if (mono) com.themralex.arca.ui.theme.MonoText.copy(fontSize = 13.sp, color = c.textPrimary) else label(14f, 600, c.textPrimary)
    BasicTextField(
        value = value, onValueChange = onValueChange, singleLine = true, textStyle = style,
        cursorBrush = SolidColor(c.accent),
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }, onSearch = { onDone?.invoke() }),
        modifier = modifier.height(height),
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().height(height).clip(shape).background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), shape).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leading != null) {
                    Icon(leading, null, tint = c.textMuted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(9.dp))
                }
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, style = style.copy(color = c.textFaint), maxLines = 1)
                    inner()
                }
                trailing?.invoke()
            }
        },
    )
}

/** Hoja inferior opaca con asa: el contenido de los diálogos del diseño. */
@Composable
fun SheetContent(title: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
        if (title != null) {
            Text(title, style = DisplayS.copy(fontSize = 20.sp, fontWeight = FontWeight.ExtraBold), color = AppTheme.colors.textHi)
            Spacer(Modifier.height(12.dp))
        }
        content()
    }
}

/** Radio del diseño: anillo de 20 dp, relleno accent con punto oscuro cuando está marcado. */
@Composable
fun RadioDot(selected: Boolean, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    Box(
        modifier.size(20.dp).clip(CircleShape)
            .background(if (selected) c.accent else Color.Transparent)
            .border(2.dp, if (selected) c.accent else Color.White.copy(alpha = 0.25f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(7.dp).clip(CircleShape).background(c.onAccent))
    }
}

@Composable
fun CheckBox(checked: Boolean, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier.size(20.dp).clip(shape).background(if (checked) c.accent else Color.Transparent)
            .border(2.dp, if (checked) c.accent else Color.White.copy(alpha = 0.25f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(AppIcons.Check, null, tint = c.onAccent, modifier = Modifier.size(14.dp))
    }
}

val ScreenPadding = PaddingValues(horizontal = 16.dp)
