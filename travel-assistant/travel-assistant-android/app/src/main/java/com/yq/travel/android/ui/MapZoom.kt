package com.yq.travel.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yq.travel.android.R
import com.yq.travel.android.data.MapViewport
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

private val ControlSize = 44.dp
private val ControlMargin = 8.dp
internal val MapControlInset = ControlSize + ControlMargin + 4.dp

@Composable
internal fun MapZoomControls(view: MapViewport, fitted: MapViewport, modifier: Modifier, change: (Int) -> Unit) {
    Column(modifier.padding(ControlMargin).width(ControlSize).shadow(3.dp, RoundedCornerShape(13.dp))
        .background(Porcelain)) {
        ZoomButton(true, view.zoom < MapViewport.MAX_ZOOM) { change(1) }
        HorizontalDivider(Modifier.padding(horizontal = 9.dp), color = Line)
        ZoomButton(false, view.zoom > MapViewport.MIN_ZOOM) { change(-1) }
        if (view != fitted) {
            HorizontalDivider(Modifier.padding(horizontal = 9.dp), color = Line)
            Box(Modifier.size(ControlSize).press { change(0) }, contentAlignment = Alignment.Center) {
                Glyph(R.drawable.ta_rotate_cw, 19, Pine, "还原路线视野")
            }
        }
    }
}

@Composable
private fun ZoomButton(plus: Boolean, enabled: Boolean, action: () -> Unit) {
    val label = if (plus) "放大地图" else "缩小地图"
    Canvas(Modifier.size(ControlSize).semantics { contentDescription = label }.press(enabled, action)) {
        val x = Offset(7.dp.toPx(), 0f)
        val y = Offset(0f, x.x)
        drawLine(Pine, center - x, center + x, 2.dp.toPx(), StrokeCap.Round)
        if (plus) drawLine(Pine, center - y, center + y, 2.dp.toPx(), StrokeCap.Round)
    }
}

private data class Preview(val scale: Float, val shift: Offset, val pending: MapViewport? = null)

/** 手势中只变换本地画面，松手才提交一次整数级别的静态图请求。 */
@Composable
internal fun MapSurface(view: MapViewport, target: MapViewport, canPan: Boolean, onChange: (MapViewport) -> Unit,
                        content: @Composable BoxScope.() -> Unit) {
    var preview by remember(view) { mutableStateOf<Preview?>(null) }
    val commit by rememberUpdatedState(onChange)
    Box(Modifier.fillMaxSize().pointerInput(view, canPan) {
        val minFactor = 2f.pow(MapViewport.MIN_ZOOM - view.zoom)
        val maxFactor = 2f.pow(MapViewport.MAX_ZOOM - view.zoom)
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            val center = Offset(size.width / 2f, size.height / 2f)
            var focus = center
            var pan = Offset.Zero
            var factor = 1f
            var pinching = false
            var moving = false
            var cancelled = false
            do {
                val event = awaitPointerEvent()
                if (event.changes.any { it.isConsumed && it.position != it.previousPosition }) {
                    cancelled = true
                    break
                }
                val fingers = event.changes.count { it.previousPressed && it.pressed }
                // 初始视野的单指滑动交给时间轴；捏合结束后先抬起的一指不引起额外平移。
                if (fingers == 0 || (fingers == 1 && (!canPan || pinching))) continue
                if (fingers >= 2 && !pinching) {
                    pinching = true
                    focus = event.calculateCentroid(useCurrent = false) - pan
                }
                pan += event.calculatePan()
                factor = (factor * event.calculateZoom()).coerceIn(minFactor, maxFactor)
                if (!moving && pan.getDistance() < viewConfiguration.touchSlop && abs(factor - 1f) < .12f) continue
                moving = true
                preview = Preview(factor, pan + (focus - center) * (1f - factor))
                event.changes.forEach { if (it.positionChanged()) it.consume() }
            } while (event.changes.any { it.pressed })
            if (moving && !cancelled) {
                val steps = when {
                    factor >= 1.12f -> log2(factor).roundToInt().coerceAtLeast(1)
                    factor <= .88f -> log2(factor).roundToInt().coerceAtMost(-1)
                    else -> 0
                }
                val next = view.transform(steps, focus.x / size.width, focus.y / size.height,
                    pan.x / size.width, pan.y / size.height)
                // 换图前保留指下预览，避免松手回弹；失败或改选视野时恢复原图。
                preview = if (next == view) null else preview?.copy(pending = next)
                commit(next)
            } else if (cancelled) preview = null
        }
    }) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            val active = preview?.takeIf { it.pending == null || it.pending == target }
            scaleX = active?.scale ?: 1f
            scaleY = scaleX
            translationX = active?.shift?.x ?: 0f
            translationY = active?.shift?.y ?: 0f
        }, content = content)
    }
}
