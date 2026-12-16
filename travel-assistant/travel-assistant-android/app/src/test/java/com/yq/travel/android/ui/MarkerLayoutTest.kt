package com.yq.travel.android.ui

import kotlin.math.abs
import org.junit.Assert.*
import org.junit.Test

class MarkerLayoutTest {
    @Test fun isolatedStopsKeepTheirCoordinatesAndInputOrder() {
        val anchors = listOf(MarkerAnchor(270f, 43f, 60f), MarkerAnchor(50f, 180f, 74f))
        val result = placeMarkers(320f, 210f, anchors)
        assertEquals(anchors.map { it.x to it.y }, result.map { it.x to it.y })
        assertTrue(result.all { it.labelX != null && it.labelY != null })
    }

    @Test fun denseAndRepeatedStopsRemainTappableAtMapEdges() {
        val anchors = List(6) { MarkerAnchor(0f, 0f, 76f) } +
            List(4) { MarkerAnchor(320f, 210f, 58f) }
        val result = placeMarkers(320f, 210f, anchors)
        assertEquals(anchors.size, result.size)
        result.forEachIndexed { index, marker ->
            assertTrue(marker.x in 20f..300f && marker.y in 20f..190f)
            result.take(index).forEach {
                assertTrue(abs(it.x - marker.x) >= 40f || abs(it.y - marker.y) >= 40f)
            }
            val x = marker.labelX ?: return@forEachIndexed
            val y = requireNotNull(marker.labelY)
            val half = anchors[index].labelWidth / 2
            assertTrue(x in half..(320f - half) && y in 11f..199f)
            result.forEach {
                assertTrue(abs(it.x - x) >= half + 20 || abs(it.y - y) >= 31)
            }
            result.take(index).forEachIndexed { j, other ->
                if (other.labelX != null && other.labelY != null) {
                    assertTrue(abs(other.labelX - x) >= half + anchors[j].labelWidth / 2 ||
                        abs(other.labelY - y) >= 22)
                }
            }
        }
    }

    @Test fun selectedLabelWinsWithoutMovingMarkers() {
        val anchors = listOf(MarkerAnchor(35f, 24f, 100f), MarkerAnchor(85f, 24f, 100f))
        val initial = placeMarkers(120f, 92f, anchors)
        val selected = placeMarkers(120f, 92f, anchors, selected = 1)
        assertEquals(listOf(true, false), initial.map { it.labelX != null })
        assertEquals(listOf(false, true), selected.map { it.labelX != null })
        assertEquals(initial.map { it.x to it.y }, selected.map { it.x to it.y })
    }

    @Test fun emptyAndOversizedLabelsAreOmitted() {
        assertTrue(placeMarkers(320f, 210f, emptyList()).isEmpty())
        val anchors = listOf(MarkerAnchor(70f, 110f, 0f), MarkerAnchor(250f, 110f, 340f))
        assertTrue(placeMarkers(320f, 210f, anchors, 9).all { it.labelX == null && it.labelY == null })
    }
}
