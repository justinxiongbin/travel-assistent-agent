package com.yq.travel.android.data

import org.junit.Assert.*
import org.junit.Test

class TripRouteTest {
    private val a = Visit(1, "09:00", "10:10", "甲", longitude = 100.25, latitude = 25.6)
    private val b = a.copy(name = "乙", start = "11:00", end = "12:00", longitude = 100.27,
        mode = "驾车", meters = 2730, seconds = 720, polyline = listOf("100.25,25.6", "100.26,25.58", "100.27,25.6"))
    private val trip = Trip("t", "两日散步", "大理", 3, 2, visits = listOf(a, b, b.copy(day = 2)))

    @Test fun drawsOnlyCompletePathsOnTheSameDay() {
        val all = trip.routePlan(0)
        assertEquals(listOf(1, 2, 3), all.stops.map { it.number })
        assertEquals(3, all.stops[1].path.size)
        assertTrue(all.stops[1].travel!!.contains("12 分钟"))
        assertTrue(all.stops.last().path.isEmpty())
        assertNull(all.stops.last().travel)
        assertEquals(3, trip.routePlan(2).stops.single().number)
        val broken = b.copy(polyline = b.polyline + "no coordinate")
        assertTrue(trip.copy(visits = listOf(a, broken)).routePlan(1).stops.last().path.isEmpty())
    }

    @Test fun noGuessingCoordinatesFromNames() {
        val partial = b.copy(longitude = null, address = "待核实")
        val route = trip.copy(origin = "东站", stay = "湖边", visits = listOf(partial)).routePlan(0)
        assertTrue(route.mapped.isEmpty())
        assertTrue(route.stops.all { it.path.isEmpty() })
        assertEquals("待核实", route.stops[1].note)
        assertNull(MapViewport.fit(route, 680, 430))
        assertNull(Geo.of(0.0, 0.0))
        assertNull(Geo.of(Double.NaN, 100.0))
    }

    @Test fun visitIndexRetainsOriginalOrderEvenWithDuplicatesMissingCoordinatesAndDayTabs() {
        val repeated = a.copy(day = 2, poiId = "B000000002")
        val unsorted = trip.copy(origin = "出发点", stay = "酒店", returnPoint = "返程点",
            visits = listOf(repeated, b.copy(longitude = null), repeated, a.copy(poiId = "B000000001")))
        val all = unsorted.routePlan(0)
        assertEquals(listOf(1, 3, 0, 2), all.stops.mapNotNull { it.visitIndex })
        assertEquals(listOf(0, 2), unsorted.routePlan(2).stops.mapNotNull { it.visitIndex })
        assertFalse(unsorted.canImportMap)
        assertTrue(repeated.hasMapLocation)
        assertFalse(repeated.copy(poiId = null).hasMapLocation)
        assertFalse(repeated.copy(poiId = "bad\nid").hasMapLocation)
        assertFalse(repeated.copy(name = " ").hasMapLocation)
        assertFalse(trip.copy(id = "", visits = listOf(repeated)).canImportMap)
        assertTrue(trip.copy(visits = listOf(repeated)).canImportMap)
    }

    @Test fun mapViewportIncludesTheWholePolyline() {
        val route = trip.routePlan(1)
        val view = MapViewport.fit(route, 680, 430)!!
        assertEquals(100.26, view.longitude, 0.0001)
        assertTrue(view.latitude in 25.58..25.6)
        assertTrue(view.zoom in 3..17)
        for (coordinate in route.stops.last().path) {
            assertTrue(view.horizontal(coordinate) in .09f.. .91f)
            assertTrue(view.vertical(coordinate) in .16f.. .84f)
        }
        val single = MapViewport.fit(trip.routePlan(2), 680, 430)!!
        assertEquals(17, single.zoom)
        assertEquals(.5f, single.horizontal(trip.routePlan(2).stops.single().point!!), .0001f)
    }

    @Test fun zoomKeepsThePinchFocusAndPanMovesPinsAndPathsTogether() {
        val route = trip.routePlan(1)
        val view = MapViewport.fit(route, 680, 430)!!
        val point = route.stops.first().point!!
        val focusX = view.horizontal(point)
        val focusY = view.vertical(point)
        val moved = view.transform(1, focusX, focusY, .1f, -.05f)
        assertEquals(view.zoom + 1, moved.zoom)
        assertEquals(focusX + .1f, moved.horizontal(point), .0001f)
        assertEquals(focusY - .05f, moved.vertical(point), .0001f)
        for (p in route.stops.last().path) {
            assertEquals((view.horizontal(p) - focusX) * 2, moved.horizontal(p) - moved.horizontal(point), .0001f)
            assertEquals((view.vertical(p) - focusY) * 2, moved.vertical(p) - moved.vertical(point), .0001f)
        }
        val far = view.transform(3)
        assertFalse(far.contains(point))
        assertTrue(far.centeredOn(point).contains(point))
        assertEquals(.5f, far.centeredOn(point).horizontal(point), .0001f)
    }

    @Test fun staticMapRequestsStayInsideTheApiBounds() {
        val view = MapViewport.fit(trip.routePlan(1), 680, 430)!!
        val closest = view.transform(20)
        val widest = view.transform(-20)
        assertEquals(17, closest.zoom)
        assertEquals(3, widest.zoom)
        assertSame(closest, closest.transform(1))
        assertSame(widest, widest.transform(-1))
        for (pan in listOf(999f, -999f)) {
            val moved = widest.transform(0, panX = pan, panY = pan)
            assertTrue(moved.latitude in -85.0..85.0)
            assertTrue(moved.longitude in -180.0..180.0)
        }
    }
}
