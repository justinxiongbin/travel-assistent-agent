package com.yq.travel.android.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yq.travel.android.R
import com.yq.travel.android.TravelViewModel
import com.yq.travel.android.api.Edit
import com.yq.travel.android.data.TripStatus
import com.yq.travel.android.data.statusOn
import com.yq.travel.android.data.Trip
import java.time.LocalDate

internal val Trip.travelSummary: String get() = "$destination · ${travelers}人 · $duration"

private val Trip.budgetLabel: String
    get() = budget?.let { if (perPersonBudget) "总预算 ${yuan(it)}" else "预算 ${yuan(it)}" } ?: "未设预算"

private val Trip.balanceLabel: String?
    get() = remaining?.let { if (it < 0) "超支 ${yuan(-it)}" else if (hasUnknown) null else "剩余 ${yuan(it)}" }

private val Trip.pendingCosts: String
    get() = if (expenses.isEmpty()) "暂无费用明细" else "有 ${expenses.count { it.unitPrice == null }} 项待核价，暂未计入"

@Composable
private fun TripAmount(trip: Trip, size: Int) {
    trip.total?.let { Price(it, size = size) } ?: Copy("费用待核", size = 15, color = Secondary)
}

@Composable
fun TripsScreen(model: TravelViewModel) {
    val trips = model.workspace.trips
    val today = LocalDate.now()
    val ready = model.pending == null && !model.busy
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var filter by rememberSaveable { mutableStateOf<TripStatus?>(null) }
    var rename by remember { mutableStateOf<Trip?>(null) }
    var delete by remember { mutableStateOf<Trip?>(null) }
    var editingDates by rememberSaveable { mutableStateOf<String?>(null) }
    val display = trips.filter { filter == null || it.statusOn(today) == filter }
    Column(Modifier.fillMaxSize()) {
        TopLine("我的行程") {
            if (trips.isNotEmpty()) Link("新对话", color = Pine, icon = R.drawable.ta_plus) { model.newChat() }
        }
        if (trips.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(top = 90.dp).arrive(),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Gap)) {
                Glyph(R.drawable.ta_map, 42, Pine)
                Heading("还没有保存的行程", size = 19)
                Copy("与助手聊聊想去的地方，选好路线后就能保存在这里。", size = 14, color = Secondary)
                Action("去问助手", enabled = ready) { model.page = com.yq.travel.android.Page.HOME }
            }
            return
        }
        SlidingRail(listOf("全部") + TripStatus.entries.map { it.label }, filter?.let { it.ordinal + 1 } ?: 0,
            Modifier.padding(horizontal = Gutter)) { filter = TripStatus.entries.getOrNull(it - 1) }
        if (display.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(top = 60.dp).arrive(),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Gap)) {
                Glyph(R.drawable.ta_map, 40, Pine)
                Heading("暂无「${filter?.label}」行程", size = 18)
                Action("查看全部行程", primary = false) { filter = null }
            }
        }
        key(filter) {
            LazyColumn(contentPadding = PaddingValues(horizontal = Gutter, vertical = Gap),
                verticalArrangement = Arrangement.spacedBy(Gap)) {
                itemsIndexed(display, key = { _, trip -> trip.id }) { index, trip ->
                    TripCard(trip, trip.statusOn(today), Modifier.arrive(index), ready,
                        open = { selected = trip.id },
                        dates = { editingDates = trip.id }, rename = { rename = trip }, delete = { delete = trip },
                        chat = { model.newChat(trip.id) })
                }
            }
        }
    }
    trips.find { it.id == selected }?.let { trip ->
        TripSheet(trip, model, { selected = null }, "继续对话", canEdit = true) { model.newChat(trip.id) }
    }
    trips.find { it.id == editingDates }?.let { trip ->
        DeparturePicker(trip.start, trip.dayCount, { editingDates = null }) { date ->
            if (date != trip.start) {
                model.change(Edit.Reschedule(trip.id, date?.toString()),
                    if (date == null) "已改为日期待定" else "已更新出行日期",
                    afterSave = { filter = null })
            }
        }
    }
    rename?.let { trip ->
        EditDialog("修改行程名", trip.name, { rename = null }) { name -> model.change(Edit.Rename(trip.id, name)) }
    }
    delete?.let { trip ->
        ConfirmDialog("删除「${trip.name}」？", "删除后不能继续改这份行程，历史对话仍保留。",
            "删除", { delete = null }) { model.change(Edit.DeleteTrip(trip.id), "行程已删除") }
    }
}

@Composable
private fun TripCard(trip: Trip, status: TripStatus, modifier: Modifier, ready: Boolean,
                     open: () -> Unit, dates: () -> Unit, rename: () -> Unit, delete: () -> Unit, chat: () -> Unit) {
    Column(modifier.fillMaxWidth().smoke()) {
        Box(Modifier.fillMaxWidth().press(action = open)) {
            Skyline(Modifier.matchParentSize(),
                image = R.drawable.travel_horizon)
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                0f to Paper.copy(.82f), .58f to Paper.copy(.5f), 1f to Color.Transparent)))
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Dot(when (status) {
                        TripStatus.ACTIVE -> Emerald
                        TripStatus.UPCOMING -> Pine
                        else -> Zinc
                    })
                    Copy(status.label, size = 13, color = Pine)
                    Copy("·  ${trip.travelSummary}", Modifier.weight(1f), size = 13, color = Secondary)
                    Glyph(R.drawable.ta_arrow_up_right, 18, Ink, "查看详情")
                }
                Spacer(Modifier.height(9.dp))
                Heading(trip.name, max = 1)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Copy(trip.dateRange, Modifier.weight(1f, fill = false), size = 14)
                    Link(if (trip.start == null) "定日期" else "改日期", color = Pine,
                        icon = R.drawable.ta_calendar, action = dates)
                }
            }
        }
        Column(Modifier.padding(horizontal = 18.dp).padding(top = 8.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp)) {
            DayList(trip, Modifier.press(action = open))
            HorizontalDivider(color = Line)
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).press(action = open),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Copy(if (trip.hasUnknown) "已计费用" else "全程预估", size = 13, color = Secondary)
                TripAmount(trip, size = 21)
                Spacer(Modifier.weight(1f))
                Glyph(R.drawable.ta_route, 17, Active)
                Copy("查看路线", color = Pine, size = 14, weight = FontWeight.Medium)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundAction(R.drawable.ta_pencil, "改名", ready, diameter = 34, action = rename)
                RoundAction(R.drawable.ta_trash, "删除行程", ready, diameter = 34, action = delete)
                Spacer(Modifier.weight(1f))
                Action("继续对话", icon = R.drawable.ta_message_circle, enabled = ready, action = chat)
            }
        }
    }
}

@Composable
fun TripSummary(trip: Trip, details: () -> Unit) {
    Column(Modifier.fillMaxWidth().press(action = details),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Heading(trip.name, Modifier.weight(1f), size = 18)
            Glyph(R.drawable.ta_arrow_up_right, 18, Secondary, "查看完整行程")
        }
        val budget = trip.budgetAmount?.takeIf { trip.perPersonBudget }?.let { "人均预算 ${yuan(it)}" } ?: trip.budgetLabel
        Copy("${trip.travelSummary} · ${trip.dateRange} · $budget", size = 13, color = Secondary)
        if ((trip.remaining ?: 0) < 0) Copy("预计${trip.balanceLabel}", size = 13, color = Amber)
        DayList(trip, showMore = false)
        HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (trip.total != null) Copy(if (trip.hasUnknown) "已计 " else "约 ", size = 13, color = Secondary)
            TripAmount(trip, size = 22)
            Spacer(Modifier.weight(1f))
            Copy(if (trip.visits.any { it.day > 3 }) "查看全部${trip.dayCount}天安排" else "查看每日安排",
                size = 13, color = Secondary)
            Glyph(R.drawable.ta_chevron_right, 15, Secondary)
        }
        if (trip.hasUnknown) Copy(trip.pendingCosts, size = 13, color = Secondary)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayList(trip: Trip, modifier: Modifier = Modifier, showMore: Boolean = true) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        val preview = remember(trip) { trip.visits.groupBy { it.day }.toSortedMap().entries.take(3) }
        if (preview.isEmpty()) Copy("此行程暂无详细安排", size = 14, color = Secondary)
        preview.forEach { (day, visits) ->
            // 当字号放大后，把整组地点移到日期下方，避免在地名中间断行。
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Copy("第${day}天", size = 14, color = Secondary)
                Copy(visits.joinToString(" · ") { it.name }, size = 14)
            }
        }
        if (showMore && trip.visits.any { it.day > 3 }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Copy("查看全部${trip.dayCount}天行程", size = 14, color = Pine)
                Glyph(R.drawable.ta_chevron_right, 15, Pine)
            }
        }
    }
}

@Composable
fun Bill(trip: Trip) {
    val total = trip.total
    val overBudget = (trip.remaining ?: 0) < 0
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Heading("${trip.travelers}人 · " + if (trip.hasUnknown) "已计费用" else "全程预估", size = 17)
        TripAmount(trip, size = 30)
        if (total != null) {
            trip.budget?.takeIf { it > 0 }?.let { BudgetTicks((total.toFloat() / it).coerceIn(0f, 1f)) }
            Copy(listOfNotNull(trip.perPerson?.let { "人均 ${yuan(it)}" }, trip.budgetLabel, trip.balanceLabel)
                .joinToString(" · "), size = 14, color = if (overBudget) Amber else Secondary)
        }
        if (trip.hasUnknown) Copy(trip.pendingCosts, size = 13, color = Amber)
        if (trip.expenses.isNotEmpty()) HorizontalDivider()
        trip.expenses.forEach { cost ->
            @DrawableRes val icon = when (cost.category) {
                1 -> R.drawable.ta_train
                2 -> R.drawable.ta_bed
                3 -> R.drawable.ta_utensils
                4 -> R.drawable.ta_ticket
                else -> R.drawable.ta_more_horizontal
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Glyph(icon, 15, Secondary)
                Column(Modifier.weight(1f)) {
                    Copy(cost.name, size = 14)
                    cost.unitPrice?.let { price ->
                        Metric("${yuan(price)} × ${cost.quantity}" + if (cost.periods > 1) " × ${cost.periods}" else "", size = 12)
                    }
                }
                Metric(cost.amount?.let { (if (cost.estimated) "约 " else "") + yuan(it) } ?: "待核价",
                    size = 14, color = if (cost.unitPrice == null) Amber else Ink)
            }
        }
    }
}
