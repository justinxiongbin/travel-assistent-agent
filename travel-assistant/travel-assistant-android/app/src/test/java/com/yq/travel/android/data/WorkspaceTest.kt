package com.yq.travel.android.data

import java.time.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class WorkspaceTest {
    private val trip = Trip("", "山水之间", "桂林", 2, 3)

    @Test fun legacySnapshotsDoNotProvideArtificialCostsOrStops() {
        val json = Json { ignoreUnknownKeys = true }
        val old = json.decodeFromString<Trip>(
            """{"id":"legacy","name":"看山水","destination":"桂林","travelers":2,"dayCount":3,"indoor":false}"""
        )
        assertNull(old.total)
        assertNull(old.perPerson)
        assertTrue(old.hasUnknown)
        assertTrue(old.visits.isEmpty())
        assertTrue(old.routePlan(0).mapped.isEmpty())
    }

    @Test fun estimateIncludesOnlyKnownItemsAndBudgetUsesPartySize() {
        val draft = trip.copy(perPersonBudget = true, budgetAmount = 800, expenses = listOf(
            Expense(2, "住宿", 480, 1, 2, true),
            Expense(4, "景区预约", null, 2, 1, true),
            Expense(1, "接驳", 45, 2, 1, false)
        ))
        assertTrue(draft.hasUnknown)
        assertEquals(1050, draft.total)
        assertEquals(525, draft.perPerson)
        assertEquals(550, draft.remaining)
        assertNull(draft.copy(expenses = listOf(draft.expenses[1])).total)
        assertEquals(0, draft.copy(expenses = listOf(draft.expenses[1].copy(unitPrice = 0))).total)
    }

    @Test fun datesAndStatusesComeFromTheSavedTrip() {
        val today = LocalDate.of(2026, 12, 31)
        assertEquals(TripStatus.UNDATED, trip.statusOn(today))
        val scheduled = trip.copy(startDate = today.toString())
        assertEquals(TripStatus.UPCOMING, scheduled.statusOn(today.minusDays(1)))
        assertEquals(TripStatus.ACTIVE, scheduled.statusOn(today))
        assertEquals(TripStatus.ACTIVE, scheduled.statusOn(today.plusDays(2)))
        assertEquals(TripStatus.FINISHED, scheduled.statusOn(today.plusDays(3)))
        assertEquals(LocalDate.of(2027, 1, 2), scheduled.end)
    }

    @Test fun preferencesDoNotApplyWithoutPermission() {
        val workspace = Workspace().savePreferences(" 每天两站 \n每天两站\n\n步行优先")
        assertFalse(workspace.memoryEnabled)
        assertEquals(listOf("每天两站", "步行优先"), workspace.preferences)
        assertEquals(workspace, workspace.savePreferences("步行优先", "每天两站"))
        assertThrows(IllegalArgumentException::class.java) { workspace.savePreferences("字".repeat(41)) }
    }
}
