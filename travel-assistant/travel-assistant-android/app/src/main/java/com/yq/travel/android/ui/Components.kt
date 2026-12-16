package com.yq.travel.android.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.yq.travel.android.R

val Paper = Color(0xFFF5F5F2)
val Porcelain = Color(0xFFFFFEFC)
val Mist = Color(0xFFE4EBE7)
val Ink = Color(0xFF202825)
val Pine = Color(0xFF294A42)
val Zinc = Color(0xFF6A716E)
val Secondary = Color(0xFF57615F)
val Emerald = Color(0xFF10B981)
val Active = Color(0xFF087658)
val Amber = Color(0xFF985500)
val Line = Ink.copy(alpha = .12f)
val SheetScrim = Ink.copy(.28f)
val Ease = CubicBezierEasing(.22f, 1f, .36f, 1f)
val Gutter = 20.dp
val Gap = 16.dp

val Palette = lightColorScheme(
    primary = Pine, onPrimary = Porcelain, primaryContainer = Mist, onPrimaryContainer = Ink,
    secondary = Active, onSecondary = Porcelain, secondaryContainer = Mist, onSecondaryContainer = Ink,
    surface = Porcelain, onSurface = Ink, background = Paper, onBackground = Ink, surfaceTint = Color.Transparent,
    surfaceContainer = Porcelain, surfaceContainerHigh = Porcelain, surfaceVariant = Mist,
    onSurfaceVariant = Secondary, outline = Zinc, outlineVariant = Line, error = Amber,
    inverseSurface = Pine, inverseOnSurface = Porcelain
)

@Composable
fun Glyph(@DrawableRes id: Int, size: Int = 20, color: Color = Ink, description: String? = null) {
    Icon(painterResource(id), description, Modifier.size(size.dp), tint = color)
}

@Composable
fun Dot(color: Color = Emerald, size: Dp = 6.dp) {
    Box(Modifier.size(size).background(color, CircleShape))
}

// 在页面或弹窗所在窗口收起软键盘，保留输入焦点，方便实体键盘继续打字。
@OptIn(ExperimentalLayoutApi::class)
internal fun Modifier.hideKeyboardOnBackgroundTap(): Modifier = composed {
    if (!WindowInsets.isImeVisible) return@composed this
    val keyboard = LocalSoftwareKeyboardController.current ?: return@composed this
    pointerInput(keyboard) {
        awaitEachGesture {
            // 只响应子控件未消费的轻点，不抢输入框、按钮、滚动或长按选词的手势。
            val down = awaitFirstDown()
            val up = waitForUpOrCancellation() ?: return@awaitEachGesture
            if (up.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis &&
                (up.position - down.position).getDistance() <= viewConfiguration.touchSlop) {
                keyboard.hide()
            }
        }
    }
}

// Pointer feedback is a render-layer transform. It never changes a list item's measured size.
fun Modifier.press(enabled: Boolean = true, action: () -> Unit): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) .985f else 1f,
        tween(if (pressed) 90 else 220, easing = Ease), label = "press")
    graphicsLayer { scaleX = scale.value; scaleY = scale.value; alpha = if (enabled) 1f else .45f }
        .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = action)
}

fun Modifier.arrive(index: Int = 0): Modifier = composed {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(420, delayMillis = index.coerceIn(0, 7) * 40, easing = Ease))
    }
    graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 12.dp.toPx()
    }
}

@Composable
fun RoundAction(icon: Int, label: String, enabled: Boolean = true, filled: Boolean = false,
                diameter: Int = 38, action: () -> Unit) {
    Box(Modifier.size(maxOf(44, diameter).dp).press(enabled, action), contentAlignment = Alignment.Center) {
        Box(Modifier.size(diameter.dp).clip(CircleShape).then(
            if (filled) Modifier.background(Pine) else Modifier.smoke(diameter.dp)
        ), contentAlignment = Alignment.Center) {
            Glyph(icon, 19, if (filled) Porcelain else Ink, label)
        }
    }
}

@Composable
fun Action(label: String, modifier: Modifier = Modifier, primary: Boolean = true, icon: Int? = null,
           enabled: Boolean = true, action: () -> Unit) {
    val fg = if (primary) Porcelain else Ink
    Row(modifier.heightIn(min = 48.dp).press(enabled, action).clip(CircleShape)
        .then(if (primary) Modifier.background(Pine) else Modifier.smoke(28.dp))
        .padding(horizontal = 17.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        if (icon != null) Glyph(icon, 17, fg)
        Copy(label, color = fg, weight = FontWeight.Medium)
    }
}

@Composable
fun Link(label: String, modifier: Modifier = Modifier, color: Color = Secondary,
         icon: Int? = null, enabled: Boolean = true, action: () -> Unit) {
    Row(modifier.heightIn(min = 42.dp).press(enabled, action),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (icon != null) Glyph(icon, 16, color)
        Copy(label, size = 14, color = color)
    }
}

@Composable
fun TopLine(title: String, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = Gutter, end = Gutter),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading(title, Modifier.weight(1f), 22)
        actions()
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, padding: Int = 18, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().smoke().padding(padding.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

/** 一个选中底板在等宽槽位之间移动，标签和触控区域位置不变。 */
@Composable
fun SlidingRail(labels: List<String>, selectedIndex: Int, modifier: Modifier = Modifier,
                icons: List<Int> = emptyList(), onSelect: (Int) -> Unit) {
    val active = animateFloatAsState(selectedIndex.toFloat(), tween(340, easing = Ease), label = "rail")
    val navigation = icons.isNotEmpty()
    Box(modifier.fillMaxWidth().smoke(36.dp).padding(5.dp)) {
        Box(Modifier.fillMaxWidth(1f / labels.size).height(if (navigation) 48.dp else 38.dp)
            .graphicsLayer { translationX = active.value * size.width }
            .clip(CircleShape).background(Mist))
        Row {
            labels.forEachIndexed { index, label ->
                val current = selectedIndex == index
                Row(Modifier.weight(1f).height(if (navigation) 48.dp else 38.dp)
                    .semantics { selected = current }.press { onSelect(index) },
                    horizontalArrangement = Arrangement.spacedBy(if (navigation) 6.dp else 0.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (navigation) Glyph(icons[index], 18, if (current) Active else Secondary)
                    Copy(label, size = if (navigation) 13 else 14, color = if (current) Pine else Secondary,
                        weight = if (current) FontWeight.SemiBold else FontWeight.Normal, max = 1)
                }
            }
        }
    }
}

@Composable
fun EditDialog(title: String, initial: String, close: () -> Unit,
               lines: Int = 1, maxLineLength: Int = 40, placeholder: @Composable (() -> Unit)? = null,
               extra: @Composable () -> Unit = {}, save: (String) -> Unit) {
    var value by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initial) }
    val singleLine = lines == 1
    val invalidLine = if (singleLine) -1 else value.lineSequence().indexOfFirst { it.trim().length > maxLineLength }
    val lengthHint: @Composable () -> Unit = {
        Text(when {
            invalidLine >= 0 -> "第 ${invalidLine + 1} 行超过 $maxLineLength 个字"
            singleLine -> "最多 $maxLineLength 个字"
            else -> "每行一条，每条最多 $maxLineLength 个字"
        })
    }
    AlertDialog(onDismissRequest = close, title = { Heading(title) }, containerColor = Porcelain,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(.9f).hideKeyboardOnBackgroundTap(), text = {
            Column(verticalArrangement = Arrangement.spacedBy(Gap)) {
                OutlinedTextField(value, { if (!singleLine || it.length <= maxLineLength) value = it },
                    singleLine = singleLine, minLines = lines, maxLines = lines, isError = invalidLine >= 0,
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                    placeholder = placeholder,
                    label = if (placeholder == null) lengthHint else null,
                    supportingText = if (placeholder != null) lengthHint else null)
                extra()
            }
        }, confirmButton = {
            Action("保存", enabled = value.isNotBlank() && invalidLine < 0) { save(value.trim()); close() }
        }, dismissButton = { Link("取消", Modifier.padding(horizontal = 12.dp), action = close) })
}

@Composable
fun ConfirmDialog(title: String, detail: String, confirm: String, close: () -> Unit, action: () -> Unit) {
    AlertDialog(onDismissRequest = close, title = { Heading(title) }, text = { Copy(detail, color = Secondary) },
        properties = DialogProperties(usePlatformDefaultWidth = false), containerColor = Porcelain,
        modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(.9f),
        confirmButton = { Link(confirm, Modifier.padding(horizontal = 10.dp), Amber) { action(); close() } },
        dismissButton = { Link("取消", Modifier.padding(horizontal = 10.dp), action = close) })
}
