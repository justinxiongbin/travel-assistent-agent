package com.yq.travel.android.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yq.travel.android.R
import com.yq.travel.android.TravelViewModel
import com.yq.travel.android.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val routeColors = listOf(Active, Color(0xFF3866B2), Color(0xFF8357A4))
internal fun dayColor(day: Int) = routeColors[(day - 1) % routeColors.size]

@Composable
internal fun StopBadge(stop: RouteStop, selected: Boolean = false, onMap: Boolean = false) {
    val shape = if (stop.kind in listOf(StopKind.START, StopKind.RETURN, StopKind.STAY))
        RoundedCornerShape(8.dp) else CircleShape
    val color = when (stop.kind) {
        StopKind.START -> Pine
        StopKind.RETURN -> Color(0xFFB44832)
        StopKind.STAY -> Color(0xFF71533E)
        StopKind.FLEXIBLE -> Secondary
        StopKind.SIGHT -> if (stop.number == null) Zinc else dayColor(stop.day)
    }
    Box(Modifier.size(38.dp).background(if (selected) color.copy(.2f) else Color.Transparent, CircleShape),
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(if (onMap) 29.dp else 25.dp).background(color, shape)
            .then(if (onMap) Modifier.border(2.dp, Porcelain, shape) else Modifier),
            contentAlignment = Alignment.Center) {
            when (stop.kind) {
                StopKind.STAY -> Glyph(R.drawable.ta_bed, 15, Porcelain)
                StopKind.FLEXIBLE -> Glyph(R.drawable.ta_compass, 15, Porcelain)
                StopKind.SIGHT -> if (stop.number == null) Glyph(R.drawable.ta_ticket, 15, Porcelain)
                    else Copy(stop.number.toString(), size = 12, color = Porcelain, weight = FontWeight.SemiBold)
                StopKind.START, StopKind.RETURN -> Copy(if (stop.kind == StopKind.START) "起" else "返",
                    size = 12, color = Porcelain, weight = FontWeight.SemiBold)
            }
        }
    }
}

private data class MapFrame(val viewport: MapViewport, val image: ImageBitmap)

@Composable
internal fun RouteMap(model: TravelViewModel, plan: RoutePlan, selection: Int?, pick: (Int) -> Unit, modifier: Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().clipToBounds().background(Mist.copy(.42f)),
        contentAlignment = Alignment.Center) {
        val width = maxWidth.value
        val height = maxHeight.value
        val fitted = remember(plan, width, height) {
            MapViewport.fit(plan, (width * 2).toInt().coerceIn(128, 900), (height * 2).toInt().coerceIn(128, 900))
        }
        if (fitted == null) {
            Copy("路线跨度较大，请分天查看地点", color = Secondary)
            return@BoxWithConstraints
        }
        var target by remember(fitted) { mutableStateOf(fitted) }
        var frame by remember(fitted) { mutableStateOf<MapFrame?>(null) }
        val selected = selection?.let { plan.stops[it].point }
        // 从时间轴选中视野外的地点才移动地图；手动拖动时不强制拉回选中点。
        LaunchedEffect(selected) {
            if (selected != null && !target.contains(selected)) target = target.centeredOn(selected)
        }
        val request = target
        var retry by remember(request) { mutableIntStateOf(0) }
        var failed by remember(request, retry) { mutableStateOf(false) }
        LaunchedEffect(request, retry) {
            if (frame?.viewport == request) return@LaunchedEffect
            // 连点只取最后一个视野。新图到达前，旧图、路径和站点始终共用同一个投影。
            if (frame != null && retry == 0) delay(240)
            try {
                val bitmap = withContext(Dispatchers.IO) {
                    checkNotNull(model.session).staticMap(request.longitude, request.latitude,
                        request.zoom, request.width, request.height).use {
                        checkNotNull(BitmapFactory.decodeStream(it.byteStream())).asImageBitmap()
                    }
                }
                frame = MapFrame(request, bitmap)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            }
        }
        val shown = frame
        if (shown == null && failed) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Copy("高德地图暂不可用，可继续查看下方安排", size = 13, color = Secondary)
                Link("重新加载", color = Active) { retry++ }
            }
        } else if (shown == null) {
            CircularProgressIndicator(Modifier.size(24.dp), color = Pine)
        } else {
            val viewport = shown.viewport
            val controls = if (failed) viewport else request
            val moveTo: (MapViewport) -> Unit = { next ->
                if (failed && next == request) retry++ else target = next
            }
            MapSurface(viewport, controls, canPan = viewport.zoom > fitted.zoom, onChange = moveTo) {
                MapLayers(shown, plan, selection, pick, width, height)
            }
            if (failed) {
                Link("加载失败，重试", Modifier.align(Alignment.TopStart).padding(8.dp)
                    .background(Porcelain, CircleShape).padding(horizontal = 12.dp), color = Active) { retry++ }
            } else if (viewport != request) {
                CircularProgressIndicator(Modifier.align(Alignment.TopStart).padding(12.dp).size(20.dp),
                    color = Pine, strokeWidth = 2.dp)
            }
            MapZoomControls(controls, fitted, Modifier.align(AbsoluteAlignment.TopRight)) { steps ->
                val anchor = selected?.takeIf { controls.contains(it) }
                moveTo(when {
                    steps == 0 -> fitted
                    anchor != null -> controls.transform(steps, controls.horizontal(anchor), controls.vertical(anchor))
                    else -> controls.transform(steps)
                })
            }
        }
    }
}

@Composable
private fun BoxScope.MapLayers(frame: MapFrame, plan: RoutePlan, selection: Int?, pick: (Int) -> Unit,
                               width: Float, height: Float) {
    val viewport = frame.viewport
    Image(frame.image, "高德地图", Modifier.fillMaxSize().semantics {
        stateDescription = "缩放级别 ${viewport.zoom}"
    }, contentScale = ContentScale.FillBounds)
    // 先剔除视野外的图钉，避免避让算法把远处的地点堆到屏幕边缘。
    val visible = remember(plan, viewport) {
        plan.mapped.filter { viewport.contains(checkNotNull(plan.stops[it].point)) }
    }
    val dense = visible.size > 16
    val pins = if (dense) visible.filter { it == selection } else visible
    val active = pins.indexOfFirst { it == selection }
    val anchors = remember(viewport, plan, pins, width, height) {
        pins.map { index ->
            val stop = plan.stops[index]
            val point = checkNotNull(stop.point)
            MarkerAnchor(viewport.horizontal(point) * width, viewport.vertical(point) * height,
                (stop.title.length * 13f + 10f).coerceAtMost(128f))
        }
    }
    val layout = remember(anchors, active, width, height) {
        placeMarkers(width - MapControlInset.value, height - 20, anchors, active)
    }
    // 路径和标记都按底图完整尺寸投影。下方保留底图原始署名。
    val paths = remember(plan, viewport, width, height) {
        plan.stops.filter { it.path.isNotEmpty() }.map { stop ->
            dayColor(stop.day) to Path().apply {
                stop.path.forEachIndexed { index, point ->
                    val x = viewport.horizontal(point) * width
                    val y = viewport.vertical(point) * height
                    if (index == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val scale = density
        drawContext.canvas.save()
        drawContext.canvas.scale(scale, scale)
        for ((color, path) in paths) {
            drawPath(path, Porcelain, style = Stroke(5f, join = StrokeJoin.Round))
            drawPath(path, color, style = Stroke(3f, join = StrokeJoin.Round))
        }
        drawContext.canvas.restore()
        if (dense) for (index in visible) {
            val stop = plan.stops[index]
            val point = checkNotNull(stop.point)
            val center = Offset(viewport.horizontal(point) * size.width, viewport.vertical(point) * size.height)
            drawCircle(Porcelain, 5.dp.toPx(), center)
            drawCircle(dayColor(stop.day), 3.5.dp.toPx(), center)
        }
        // 密集图钉错开后，用引线指回真实坐标。
        layout.forEachIndexed { i, m ->
            val a = Offset(anchors[i].x, anchors[i].y) * density
            val b = Offset(m.x, m.y) * density
            if ((a - b).getDistance() > 14.dp.toPx()) {
                drawLine(Pine.copy(.65f), a, b, 1.dp.toPx())
                drawCircle(Pine, 2.5.dp.toPx(), a)
            }
            if (m.labelX != null && m.labelY != null &&
                kotlin.math.abs(m.labelX - m.x) >= 22 && kotlin.math.abs(m.labelY - m.y) >= 30) {
                drawLine(Pine.copy(.5f), b, Offset(m.labelX, m.labelY) * density, 1.dp.toPx())
            }
        }
    }
    // 标记坐标与画布都以底图左上角为原点，不能从容器中心再次偏移。
    val mapOrigin = Modifier.align(AbsoluteAlignment.TopLeft)
    layout.forEachIndexed { i, marker ->
        val index = pins[i]
        val stop = plan.stops[index]
        val name = stop.title
        if (marker.labelX != null && marker.labelY != null) {
            Box(mapOrigin.absoluteOffset((marker.labelX - anchors[i].labelWidth / 2).dp, (marker.labelY - 11).dp)
                .size(anchors[i].labelWidth.dp, 22.dp)
                .background(if (i == active) Pine else Porcelain.copy(.95f), RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center) {
                Copy(name, size = 12, weight = FontWeight.Medium, color = if (i == active) Porcelain else Ink, max = 1)
            }
        }
        Box(mapOrigin.absoluteOffset((marker.x - 20).dp, (marker.y - 20).dp).size(40.dp)
            .semantics { contentDescription = "地图：$name" }
            .press { pick(index) }, contentAlignment = Alignment.Center) {
            StopBadge(stop, selected = i == active, onMap = true)
        }
    }
}
