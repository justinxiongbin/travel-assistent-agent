package com.yq.travel.android.ui

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yq.travel.android.R
import com.yq.travel.android.TravelViewModel
import com.yq.travel.android.api.Edit
import com.yq.travel.android.data.*
import kotlinx.coroutines.launch

/** 分享的是服务端的行程快照，只有已保存的行程能编辑起终点。 */
@Composable
fun TripSheet(trip: Trip, model: TravelViewModel, close: () -> Unit, actionText: String? = null,
              canEdit: Boolean = false, action: () -> Unit = {}) {
    var tab by rememberSaveable(trip.id, trip.dayCount) { mutableIntStateOf(0) }
    var editing by rememberSaveable(trip.id) { mutableStateOf(false) }
    var mapAction by remember(trip) { mutableStateOf<MapAction?>(null) }
    val plan = remember(trip, tab) { trip.routePlan(tab) }
    val ready = !model.busy && model.pending == null
    // 草稿、历史快照或尚待确认的改程方案均不能用于导入或导航。
    val saved = trip.id.isNotBlank() && trip in model.workspace.trips
    Dialog(onDismissRequest = close,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Porcelain).safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 620.dp).fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(start = 5.dp, end = Gutter, top = 10.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    RoundAction(R.drawable.ta_arrow_left, "关闭行程", diameter = 34, action = close)
                    Heading("行程安排", Modifier.weight(1f), size = 19, max = 1)
                    if (saved && trip.canImportMap) {
                        Link("导入高德地图", color = Active, icon = R.drawable.ta_map, enabled = ready) {
                            mapAction = MapAction.Import
                        }
                    }
                }
                DayTabs(trip.dayCount, tab) { tab = it }
                key(tab, trip.id, trip.revision) {
                    RouteContent(trip, plan, model, tab, Modifier.weight(1f),
                        canEdit = canEdit, ready = ready, edit = { editing = true },
                        saved = saved, onMap = { mapAction = it })
                }
                if (actionText != null) {
                    HorizontalDivider(color = Line)
                    Action(actionText, Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 9.dp),
                        enabled = ready) { close(); action() }
                }
            }
        }
        if (editing && canEdit) {
            RouteEditor(trip, ready, close = { editing = false }) { start, end, stay ->
                model.change(Edit.Route(trip.id, start, end, stay), afterSave = { editing = false })
            }
        }
        key(trip) {
            MapActionDialogs(trip, model, mapAction) { mapAction = null }
        }
    }
}

@Composable
private fun DayTabs(dayCount: Int, tab: Int, onSelect: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(bottom = 12.dp)
        .background(Mist.copy(.62f), CircleShape).padding(4.dp)) {
        val density = LocalDensity.current
        val slot = maxOf(maxWidth / (dayCount + 1), with(density) { 47.sp.toDp() } + 29.dp)
        val viewport = maxWidth
        val scroll = rememberScrollState()
        LaunchedEffect(tab, slot, viewport) {
            val center = with(density) { (slot * (tab + .5f) - viewport / 2).roundToPx() }
            scroll.animateScrollTo(center.coerceAtLeast(0), tween(280, easing = Ease))
        }
        Row(Modifier.horizontalScroll(scroll)) {
            for (day in 0..dayCount) {
                val chosen = day == tab
                Row(Modifier.width(slot).heightIn(min = 40.dp).semantics { selected = chosen }
                    .background(if (chosen) Pine else Color.Transparent, CircleShape).press { onSelect(day) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                    if (day > 0) Dot(if (chosen) Porcelain else dayColor(day), 7.dp)
                    Copy(if (day == 0) "全程" else "第${day}天", size = 14,
                        weight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (chosen) Porcelain else Pine, max = 1)
                }
            }
        }
    }
}

@Composable
private fun RouteContent(trip: Trip, plan: RoutePlan, model: TravelViewModel, tab: Int,
                         modifier: Modifier, canEdit: Boolean, ready: Boolean, edit: () -> Unit,
                         saved: Boolean, onMap: (MapAction) -> Unit) {
    var selection by rememberSaveable { mutableStateOf<Int?>(null) }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val scrollOffset = with(LocalDensity.current) { 6.dp.roundToPx() }
    val selected = selection?.let { plan.stops.getOrNull(it) }
    val hint = when {
        plan.mapped.isEmpty() -> "暂无已定位地点，按时间查看安排"
        selected?.point != null -> listOfNotNull(selected.title, selected.travel).joinToString(" · ")
        plan.mapped.size > 16 -> "点下方地点查看位置，按天查看详细路线"
        else -> "仅标注已定位地点和已查询路线"
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // 小屏横向空间不足时地图随列表滚动，避免压没下方时间轴。
        val compact = maxHeight < 380.dp
        val offset = if (compact) 1 else 0
        val mapHeight = if (compact) 212.dp else (maxHeight * .42f).coerceIn(175.dp, 315.dp)
        val overview: @Composable () -> Unit = {
            if (plan.mapped.isNotEmpty()) {
                RouteMap(model, plan, selection, pick = { index ->
                    selection = if (selection == index) null else index
                    if (selection != null) scope.launch {
                        list.animateScrollToItem(index + offset, -scrollOffset)
                    }
                }, modifier = Modifier.height(mapHeight))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = Gutter).heightIn(min = 43.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Glyph(if (plan.mapped.isNotEmpty()) R.drawable.ta_route else R.drawable.ta_calendar, 15, Secondary)
                Copy(hint, Modifier.weight(1f), size = 12, color = Secondary)
                if (canEdit) Link("设置起终点", color = Active, enabled = ready, action = edit)
            }
        }
        Column(Modifier.fillMaxSize()) {
            if (!compact) overview()
            LazyColumn(Modifier.weight(1f), state = list, contentPadding = PaddingValues(bottom = Gap)) {
                if (compact) item { overview() }
                itemsIndexed(plan.stops) { index, stop ->
                    val first = index == 0 || plan.stops[index - 1].day != stop.day
                    val last = index == plan.stops.lastIndex || plan.stops[index + 1].day != stop.day
                    if (first) {
                        val date = trip.start?.plusDays(stop.day - 1L)?.dayLabel()
                        Row(Modifier.padding(horizontal = Gutter).padding(top = if (index == 0) 0.dp else 12.dp,
                            bottom = 5.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            Heading("第${stop.day}天", size = 16, color = dayColor(stop.day))
                            if (date != null) Copy(date, size = 13, color = Secondary)
                        }
                    }
                    val mapped = index in plan.mapped
                    val navigable = saved && stop.visitIndex != null && trip.visits[stop.visitIndex].hasMapLocation
                    StopRow(stop, selection == index, mapped, last, tab != 0, ready, navigable, onMap) {
                        selection = if (selection == index) null else index
                        if (compact && mapped && selection != null) scope.launch { list.animateScrollToItem(0) }
                    }
                }
                if (tab == 0 && trip.expenses.isNotEmpty()) item {
                    Box(Modifier.padding(Gutter)) { Panel { Bill(trip) } }
                }
            }
        }
    }
}

@Composable
private fun StopRow(stop: RouteStop, focused: Boolean, mapped: Boolean, last: Boolean,
                    daily: Boolean, ready: Boolean, navigable: Boolean, onMap: (MapAction) -> Unit,
                    onSelect: () -> Unit) {
    Row(Modifier.padding(horizontal = 9.dp).fillMaxWidth().height(IntrinsicSize.Min)
        .background(if (focused) Mist.copy(.7f) else Color.Transparent, RoundedCornerShape(14.dp))
        .semantics { selected = focused }.press(action = onSelect).padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxHeight().width(38.dp), contentAlignment = Alignment.TopCenter) {
            if (!last) Box(Modifier.fillMaxHeight().padding(top = 36.dp).width(2.dp).background(Mist))
            Box(Modifier.padding(top = 4.dp)) { StopBadge(stop, focused) }
        }
        Column(Modifier.weight(1f).padding(top = 11.dp, bottom = 12.dp, end = 7.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Copy(stop.title, Modifier.weight(1f), size = 15, weight = FontWeight.SemiBold)
                Metric(stop.time, size = 12)
            }
            if (stop.kind == StopKind.SIGHT && !mapped) Copy("位置待核实", size = 12, color = Secondary)
            stop.travel?.let { Copy("从上一站 · $it", size = 12, color = Pine) }
            if (stop.note.isNotBlank() && (focused || daily)) Copy(stop.note, color = Secondary, size = 13)
            if ((focused || navigable) && stop.point != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    if (navigable && stop.visitIndex != null) {
                        Link("导航", icon = R.drawable.ta_navigation, color = Active, enabled = ready) {
                            onMap(MapAction.Navigate(stop.visitIndex))
                        }
                    }
                    Link("打开地点", icon = R.drawable.ta_map_pin, color = Secondary, enabled = ready) {
                        onMap(MapAction.Marker(stop.title, stop.point))
                    }
                }
            }
        }
    }
}

@Composable
private fun RouteEditor(trip: Trip, ready: Boolean, close: () -> Unit,
                        save: (String?, String?, String?) -> Unit) {
    var origin by rememberSaveable { mutableStateOf(trip.origin) }
    var end by rememberSaveable { mutableStateOf(trip.returnPoint) }
    var stay by rememberSaveable { mutableStateOf(trip.stay) }
    @Composable
    fun Place(label: String, value: String?, set: (String?) -> Unit) {
        OutlinedTextField(value.orEmpty(), { if (it.length <= 80) set(it.ifBlank { null }) },
            singleLine = true, label = { Copy(label, size = 13) })
    }
    AlertDialog(onDismissRequest = close, containerColor = Porcelain,
        modifier = Modifier.hideKeyboardOnBackgroundTap(),
        title = { Heading(if (trip.nights > 0) "出发、返程与住宿" else "出发与返程") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Copy("选填，仅作行程备注。要调整路线，请在对话中告诉我。", size = 13, color = Secondary)
                Place("出发点", origin) { origin = it }
                Place("返程点", end) { end = it }
                if (trip.nights > 0) Place("住宿区域（地标附近）", stay) { stay = it }
            }
        },
        confirmButton = { Action("保存路线", enabled = ready) { save(origin?.trim(), end?.trim(), stay?.trim()) } },
        dismissButton = { Link("取消", action = close) })
}
