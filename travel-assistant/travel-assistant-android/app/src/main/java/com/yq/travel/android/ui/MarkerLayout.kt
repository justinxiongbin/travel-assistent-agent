package com.yq.travel.android.ui

import kotlin.math.abs

internal data class MarkerAnchor(val x: Float, val y: Float, val labelWidth: Float)
internal data class MarkerPlacement(val x: Float, val y: Float, val labelX: Float?, val labelY: Float?)

private const val TouchHalf = 20f
private const val LabelHalf = 11f
private const val MarkerLabelGap = 3f

private data class Footprint(val x: Float, val y: Float, val halfWidth: Float, val halfHeight: Float) {
    fun overlaps(other: Footprint) =
        abs(x - other.x) < halfWidth + other.halfWidth && abs(y - other.y) < halfHeight + other.halfHeight

    fun inside(width: Float, height: Float) =
        x in halfWidth..(width - halfWidth) && y in halfHeight..(height - halfHeight)
}

/** 坐标均为地图内的中心点，单位 dp。标记优先于地名，选中只改变地名优先级，不移动触控区。 */
internal fun placeMarkers(
    width: Float, height: Float, anchors: List<MarkerAnchor>, selected: Int = -1
): List<MarkerPlacement> {
    val markers = mutableListOf<Footprint>()
    for (anchor in anchors) {
        fun clamp(value: Float, extent: Float) =
            if (extent < TouchHalf * 2) extent / 2 else value.coerceIn(TouchHalf, extent - TouchHalf)
        val target = Footprint(clamp(anchor.x, width), clamp(anchor.y, height), TouchHalf, TouchHalf)
        if (markers.none(target::overlaps)) {
            markers += target
            continue
        }
        // 最近空位在原横/纵坐标或已放置触控框的边缘，起点与返程同址也能分别点选。
        val step = TouchHalf * 2 + 1f
        val xs = listOf(target.x) + markers.flatMap { listOf(it.x + step, it.x - step) }
        val ys = listOf(target.y) + markers.flatMap { listOf(it.y + step, it.y - step) }
        markers += ys.flatMap { y -> xs.map { x -> target.copy(x = x, y = y) } }
            .filter { it.inside(width, height) && markers.none(it::overlaps) }
            .minByOrNull { (it.x - target.x) * (it.x - target.x) + (it.y - target.y) * (it.y - target.y) }
            ?: target
    }
    val occupied = markers.toMutableList()
    val labels = arrayOfNulls<Footprint>(anchors.size)
    for (i in anchors.indices.sortedBy { it != selected }) {
        val half = anchors[i].labelWidth / 2
        if (half <= 0 || half * 2 > width) continue
        val (x, y) = markers[i]
        val dx = TouchHalf + half + MarkerLabelGap
        val dy = TouchHalf + LabelHalf + MarkerLabelGap
        val centered = x.coerceIn(half, width - half)
        // 先往远离地图中心的一侧放，避免用文字盖住站点间的路径。
        val side = if (x < width / 2) -dx else dx
        val offset = if (y < height / 2) -dy else dy
        val label = listOf(
            Footprint(x + side, y, half, LabelHalf), Footprint(centered, y + offset, half, LabelHalf),
            Footprint(centered, y - offset, half, LabelHalf), Footprint(x - side, y, half, LabelHalf),
            Footprint(x + side, y + offset, half, LabelHalf), Footprint(x - side, y + offset, half, LabelHalf),
            Footprint(x + side, y - offset, half, LabelHalf), Footprint(x - side, y - offset, half, LabelHalf)
        ).firstOrNull { it.inside(width, height) && occupied.none(it::overlaps) } ?: continue
        labels[i] = label
        occupied += label.copy(halfWidth = half + MarkerLabelGap, halfHeight = LabelHalf + MarkerLabelGap)
    }
    return markers.mapIndexed { i, m -> MarkerPlacement(m.x, m.y, labels[i]?.x, labels[i]?.y) }
}
