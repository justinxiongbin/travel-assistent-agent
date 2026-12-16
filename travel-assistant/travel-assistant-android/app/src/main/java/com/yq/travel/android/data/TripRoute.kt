package com.yq.travel.android.data

import kotlin.math.*

enum class StopKind { START, SIGHT, STAY, RETURN, FLEXIBLE }

data class RouteStop(
    val day: Int, val kind: StopKind, val title: String, val time: String = "",
    val note: String = "", val number: Int? = null, val point: Geo? = null,
    val path: List<Geo> = emptyList(), val travel: String? = null, val visitIndex: Int? = null
)

private val amapPoiId = Regex("[A-Za-z0-9_-]{1,128}")

internal val Visit.hasMapLocation: Boolean
    get() = poiId?.matches(amapPoiId) == true && name.isNotBlank() && name.none(Char::isISOControl) &&
        Geo.of(longitude, latitude) != null

/** 个人地图要包含全部已保存地点，不能在缺少定位信息时悄悄丢站。 */
internal val Trip.canImportMap: Boolean
    get() = id.isNotBlank() && visits.isNotEmpty() && visits.all { it.hasMapLocation }

data class RoutePlan(val stops: List<RouteStop>) {
    val mapped = stops.indices.filter { stops[it].point != null }
}

/** 全程和按天共用相同编号。只信任同日相邻站之间的完整路线，不用两点连线代替道路。 */
fun Trip.routePlan(tab: Int): RoutePlan {
    // 先保留原始零基下标，再分天、插入住宿等时间轴项目；显示编号并非服务端站点序号。
    val days = visits.withIndex().groupBy { it.value.day }
    val stops = mutableListOf<RouteStop>()
    var number = 0
    for (day in 1..dayCount) {
        if (day == 1) origin?.let { stops += RouteStop(day, StopKind.START, it, "出发") }
        val visits = days[day].orEmpty()
        if (visits.isEmpty()) stops += RouteStop(day, StopKind.FLEXIBLE, "暂无游览明细")
        var previous: Geo? = null
        for ((visitIndex, visit) in visits) {
            val point = Geo.of(visit.longitude, visit.latitude)
            val hasLeg = previous != null && point != null
            val path = if (hasLeg) visit.polyline.mapNotNull(Geo::parse)
                .takeIf { it.size == visit.polyline.size && it.size > 1 }.orEmpty() else emptyList()
            val travel = if (hasLeg) listOfNotNull(
                visit.mode?.takeIf { it.isNotBlank() },
                visit.meters?.let { if (it < 1000) "$it 米" else "%.1f 公里".format(it / 1000.0) },
                visit.seconds?.let { "约 ${ceil(it / 60.0).toInt()} 分钟" }
            ).joinToString(" · ").ifEmpty { null } else null
            val note = listOfNotNull(visit.address, visit.reason).filter { it.isNotBlank() }.joinToString("\n")
            stops += RouteStop(day, StopKind.SIGHT, visit.name, "${visit.start}–${visit.end}", note,
                if (point == null) null else ++number, point, path, travel, visitIndex)
            previous = point
        }
        if (day < dayCount) stay?.let { stops += RouteStop(day, StopKind.STAY, it, "住宿") }
        if (day == dayCount) returnPoint?.let { stops += RouteStop(day, StopKind.RETURN, it, "返程") }
    }
    return RoutePlan(if (tab == 0) stops else stops.filter { it.day == tab })
}

/** 高德返回的坐标已经是 GCJ-02；静态底图使用同一坐标系，不再做偏移。 */
class Geo private constructor(val longitude: Double, val latitude: Double) {
    internal val x = (longitude + 180) / 360
    internal val y = (1 - asinh(tan(Math.toRadians(latitude))) / PI) / 2

    companion object {
        fun of(lng: Double?, lat: Double?): Geo? {
            if (lng == null || lat == null || lng !in -180.0..180.0 || lat !in -85.0..85.0) return null
            return if (lng == 0.0 && lat == 0.0) null else Geo(lng, lat)
        }

        internal fun parse(pair: String): Geo? {
            val parts = pair.split(',')
            if (parts.size != 2) return null
            return of(parts[0].toDoubleOrNull(), parts[1].toDoubleOrNull())
        }
    }
}

@ConsistentCopyVisibility
data class MapViewport private constructor(
    private val x: Double, private val y: Double, val zoom: Int, val width: Int, val height: Int
) {
    val longitude = x * 360 - 180
    val latitude = Math.toDegrees(atan(sinh(PI * (1 - 2 * y))))
    private val pixels = 256 * (1 shl zoom)
    fun horizontal(point: Geo) = (.5 + (point.x - x) * pixels / width).toFloat()
    fun vertical(point: Geo) = (.5 + (point.y - y) * pixels / height).toFloat()

    fun contains(point: Geo) = horizontal(point) in 0f..1f && vertical(point) in 0f..1f

    fun centeredOn(point: Geo) = copy(x = point.x, y = point.y)

    /** 焦点和拖动量为视口宽高的比例。缩放前后，指下的地理坐标跟随手指移动。 */
    fun transform(steps: Int, focusX: Float = .5f, focusY: Float = .5f,
                  panX: Float = 0f, panY: Float = 0f): MapViewport {
        val level = (zoom + steps).coerceIn(MIN_ZOOM, MAX_ZOOM)
        if (level == zoom && panX == 0f && panY == 0f) return this
        val nextPixels = 256 * (1 shl level)
        fun move(center: Double, size: Int, focus: Float, pan: Float): Double =
            center + size * ((focus - .5) / pixels - (focus - .5 + pan) / nextPixels)
        return copy(x = move(x, width, focusX, panX).coerceIn(0.0, 1.0),
            y = move(y, height, focusY, panY).coerceIn(NORTH, 1 - NORTH), zoom = level)
    }

    companion object {
        const val MIN_ZOOM = 3
        const val MAX_ZOOM = 17
        private val NORTH = checkNotNull(Geo.of(0.0, 85.0)).y

        fun fit(plan: RoutePlan, width: Int, height: Int): MapViewport? {
            val points = plan.stops.flatMap { listOfNotNull(it.point) + it.path }
            if (points.isEmpty()) return null
            val west = points.minOf { it.x }
            val east = points.maxOf { it.x }
            val north = points.minOf { it.y }
            val south = points.maxOf { it.y }
            val zoom = (MAX_ZOOM downTo MIN_ZOOM).firstOrNull {
                val pixels = 256 * (1 shl it)
                (east - west) * pixels <= width * .8 && (south - north) * pixels <= height * .66
            } ?: return null
            return MapViewport((west + east) / 2, (north + south) / 2, zoom, width, height)
        }
    }
}
