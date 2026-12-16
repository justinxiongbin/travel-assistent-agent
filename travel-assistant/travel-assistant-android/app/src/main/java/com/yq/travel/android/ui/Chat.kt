package com.yq.travel.android.ui

import android.content.ClipData
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yq.travel.android.R
import com.yq.travel.android.TravelViewModel
import com.yq.travel.android.api.Edit
import com.yq.travel.android.data.Turn
import com.yq.travel.android.data.Card
import com.yq.travel.android.data.PlanDetails
import com.yq.travel.android.data.Trip
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val CHANGE = "如果下雨，能把户外活动改成室内吗？"
private const val WEATHER = "出行期间的天气怎么样？"
private const val PRICE = "这趟预计花多少钱？哪些还没算？"
@Composable
fun ChatScreen(model: TravelViewModel) {
    val data = model.workspace
    val chat = data.chat
    val pending = model.pending
    val retry = model.retry
    val trip = data.trip
    val focus = LocalFocusManager.current
    var history by rememberSaveable { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<Trip?>(null) }
    var saving by rememberSaveable { mutableStateOf(false) }
    var input by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val requester = remember { FocusRequester() }
    val fill: (String) -> Unit = { text ->
        model.notice = null
        input = TextFieldValue(text, TextRange(text.length))
        requester.requestFocus()
    }
    val show: (Trip) -> Unit = { viewing = it }
    val turns = chat?.turns.orEmpty()
    val welcome = model.awaitingFirstQuestion
    val start = model.showingAssistantStart
    val ready = pending == null && !model.busy
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = Gutter),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (model.inChat) {
                RoundAction(R.drawable.ta_arrow_left, "返回") { focus.clearFocus(); model.goBack() }
            }
            RoundAction(R.drawable.ta_sidebar, "历史会话", ready) { focus.clearFocus(); history = true }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Heading(stringResource(R.string.app_name), size = 18, max = 1)
            }
            RoundAction(R.drawable.ta_plus, "新对话", ready) {
                focus.clearFocus()
                model.newChat()
            }
        }
        if (trip != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Gutter).press { show(trip) }
                .smoke(16.dp).padding(horizontal = 14.dp).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Glyph(R.drawable.ta_map_pin, 17, Emerald)
                Column(Modifier.weight(1f).padding(vertical = 7.dp)) {
                    Copy(trip.name, size = 14, max = 1)
                    Copy(trip.dateRange, size = 12, color = Secondary)
                }
                if (trip.id.isEmpty()) {
                    Link("保存行程", color = Ink, icon = R.drawable.ta_bookmark) {
                        if (ready) saving = true
                    }
                } else {
                    Metric(trip.total?.let { (if (trip.hasUnknown) "已计 " else "约 ") + yuan(it) } ?: "待核价", size = 15, color = Ink)
                    Glyph(R.drawable.ta_chevron_right, 16, Secondary, "查看行程")
                }
            }
        }
        key(chat?.id) {
            val list = rememberLazyListState()
            val lastIndex = turns.size + if (pending != null || retry != null) 1 else 0
            LaunchedEffect(lastIndex, pending?.text, chat?.last) {
                if (!welcome) list.scrollToItem(lastIndex)
            }
            if (start) {
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    AssistantStart(fill) { height ->
                        Composer(model, input, { input = it }, requester, homeHeight = height)
                    }
                }
            } else LazyColumn(state = list, modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = Gutter, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(Gap)) {
                if (welcome && trip != null) {
                    item {
                        Panel(Modifier.arrive()) { TripSummary(trip) { show(trip) } }
                        Spacer(Modifier.height(22.dp))
                        Heading(if (trip.id.isEmpty()) "想调整哪一段？" else "接着聊这份行程", size = 17)
                        Spacer(Modifier.height(Gap))
                        Panel(Modifier.arrive(1), padding = 12) {
                            val questions = listOf("第一天怎么安排的？", PRICE, WEATHER, CHANGE)
                            questions.forEachIndexed { i, question ->
                                if (i > 0) HorizontalDivider()
                                Row(Modifier.fillMaxWidth().press { fill(question) }.padding(6.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Copy(question, Modifier.weight(1f))
                                    Glyph(R.drawable.ta_arrow_up_right, 16, Secondary)
                                }
                            }
                        }
                    }
                } else {
                    itemsIndexed(turns) { index, turn ->
                        TurnView(turn, model, index == turns.lastIndex && pending == null && retry == null, show, fill)
                    }
                    if (pending != null) item {
                        Question(pending.question)
                        if (pending.text.isEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 1.5.dp, color = Emerald)
                                ReplyProgress(pending.status)
                            }
                        } else MarkdownAnswer(pending.text, streaming = true)
                    }
                    if (retry != null) item {
                        Question(retry.question)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Copy(retry.status, Modifier.weight(1f), 13, Secondary)
                            Link("重试", color = Ink, icon = R.drawable.ta_rotate_cw) {
                                model.send(retry.question, retry.regenerate)
                            }
                        }
                    }
                    item { Spacer(Modifier.height(1.dp)) }
                }
            }
            if (!welcome && ready && retry == null && trip != null && chat?.last?.card != Card.CHANGE) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Gutter),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Suggestion("算一下预算") { fill(PRICE) }
                    Suggestion("查天气") { fill(WEATHER) }
                    Suggestion("雨天备选") { fill(CHANGE) }
                }
            }
            if (!start) Composer(model, input, { input = it }, requester)
        }
    }
    if (history) HistorySheet(data.chats.filter { it.turns.isNotEmpty() }, model) { history = false }
    viewing?.let { snapshot ->
        val savable = snapshot == trip && snapshot.id.isEmpty() && ready
        TripSheet(snapshot, model, { viewing = null }, if (savable) "保存行程" else null) { saving = true }
    }
    if (saving && trip?.id == "") {
        var date by rememberSaveable { mutableStateOf(trip.start) }
        var calendar by rememberSaveable { mutableStateOf(false) }
        EditDialog("保存行程", trip.name, { saving = false }, extra = {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).press { calendar = true },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Glyph(R.drawable.ta_calendar, 18, Pine)
                Column(Modifier.weight(1f)) {
                    Copy(if (date == null) "选择出发日期" else trip.copy(startDate = date?.toString()).dateRange, size = 15)
                    Copy(if (date == null) "也可先保存，之后再定" else "${trip.duration} · 点击修改", size = 13, color = Zinc)
                }
                Glyph(R.drawable.ta_chevron_right, 16, Zinc)
            }
        }) { name ->
            model.change(Edit.SaveDraft(name, date?.toString()), "已保存到「我的行程」")
        }
        if (calendar) DeparturePicker(date, trip.dayCount, { calendar = false }) { date = it }
    }
}

@Composable
private fun Suggestion(label: String, onClick: () -> Unit) {
    Box(Modifier.press(action = onClick).smoke(22.dp).padding(horizontal = 13.dp, vertical = 10.dp)) {
        Copy(label, size = 14)
    }
}

@Composable
private fun Composer(model: TravelViewModel, input: TextFieldValue, update: (TextFieldValue) -> Unit,
                     requester: FocusRequester, homeHeight: Dp? = null) {
    val initial = homeHeight != null
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    val active = model.pending != null
    val enabled = !active && !model.busy
    val ready = enabled && input.text.isNotBlank()
    val submit = {
        if (ready) {
            focus.clearFocus()
            model.send(input.text)
            update(TextFieldValue())
        }
    }
    val base = Modifier.fillMaxWidth().padding(horizontal = Gutter)
    val surface = if (initial) base.homeEditor(focused) else {
        val shape = RoundedCornerShape(26.dp)
        base.padding(vertical = 8.dp).background(Porcelain, shape)
            .border(1.dp, if (focused) Active.copy(.7f) else Pine.copy(.13f), shape)
    }
    val field: @Composable (Modifier) -> Unit = { modifier ->
        BasicTextField(value = input, onValueChange = {
            if (it.text.length <= 500) update(it)
        }, modifier = modifier.focusRequester(requester).onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = "输入旅行问题" },
            maxLines = if (initial) Int.MAX_VALUE else 4, textStyle = TravelTypography.bodyLarge.copy(color = Ink),
            cursorBrush = SolidColor(Active),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { submit() }),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().heightIn(min = if (initial) 0.dp else 44.dp)
                    .padding(vertical = 5.dp),
                    contentAlignment = if (initial) Alignment.TopStart else Alignment.CenterStart) {
                    if (input.text.isEmpty()) {
                        Copy(if (initial) "比如：两个人去大理玩五天" else "继续提问或调整行程…",
                            color = Zinc, size = 16, max = 1)
                    }
                    inner()
                }
            })
    }
    val actions: @Composable RowScope.() -> Unit = {
        VoiceInput(enabled, onText = { words ->
            val next = input.text.replaceRange(input.selection.min, input.selection.max, words)
            if (next.length > 500) model.notice = "合并后超过 500 字，已保留原文"
            else update(TextFieldValue(next, TextRange(input.selection.min + words.length)))
        }, notice = { model.notice = it }, showLabel = initial, onKeyboard = { requester.requestFocus() })
        if (initial) Spacer(Modifier.weight(1f))
        RoundAction(if (active) R.drawable.ta_square else R.drawable.ta_arrow_up,
            if (active) "停止回答" else "发送", enabled = !model.busy && (active || ready), filled = true,
            diameter = if (initial) 44 else 38) {
            if (active) model.stop() else submit()
        }
    }
    if (homeHeight != null) {
        Column(surface.height(homeHeight).padding(start = 18.dp, top = 14.dp, end = 14.dp, bottom = 14.dp)) {
            field(Modifier.fillMaxWidth().weight(1f))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    } else {
        Row(surface.padding(start = 16.dp, top = 5.dp, end = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically) {
            field(Modifier.weight(1f))
            actions()
        }
    }
}

@Composable
private fun ReplyProgress(status: String) {
    // 同一阶段超过 15 秒才显示等待时长，进入下一阶段或开始显示正文时自动取消计时。
    var seconds by remember(status) { mutableIntStateOf(0) }
    LaunchedEffect(status) {
        val start = SystemClock.elapsedRealtime()
        delay(15_000)
        while (true) {
            seconds = ((SystemClock.elapsedRealtime() - start) / 1_000).toInt()
            delay(1_000)
        }
    }
    Copy(if (seconds < 15) status else "$status · 已等待 ${seconds} 秒", size = 14, color = Secondary)
}

@Composable
private fun Question(question: String) {
    Row(Modifier.fillMaxWidth().padding(start = 34.dp, bottom = Gap), horizontalArrangement = Arrangement.End) {
        Box(Modifier.background(Mist, RoundedCornerShape(19.dp, 19.dp, 4.dp, 19.dp))
            .padding(horizontal = Gap, vertical = 12.dp)) { Copy(question, size = 16) }
    }
}

@Composable
private fun TurnView(turn: Turn, model: TravelViewModel, last: Boolean, show: (Trip) -> Unit, fill: (String) -> Unit) {
    val answer = turn.reply
    val snapshot = answer.trip
    val clipboard = LocalClipboard.current
    val appName = stringResource(R.string.app_name)
    val scope = rememberCoroutineScope()
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column {
        Question(turn.question)
        Column(Modifier.arrive(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SelectionContainer { MarkdownAnswer(answer.text) }
            when (answer.card) {
                Card.PLAN -> if (snapshot != null) Panel { TripSummary(snapshot) { show(snapshot) } }
                Card.BILL -> if (snapshot != null) Panel { Bill(snapshot) }
                Card.WEATHER -> answer.weatherDay?.let { day ->
                    Row(Modifier.fillMaxWidth().smoke().padding(Gap), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Glyph(R.drawable.ta_cloud, 18, Pine)
                        Copy(day, color = Pine)
                    }
                }
                Card.CHANGE -> if (last && snapshot != null) Panel {
                    val deadline = model.workspace.chat?.proposalExpiresAt
                    var expired by remember(deadline) {
                        mutableStateOf(deadline == null || deadline <= System.currentTimeMillis())
                    }
                    LaunchedEffect(deadline) {
                        if (deadline != null) {
                            kotlinx.coroutines.delay((deadline - System.currentTimeMillis()).coerceAtLeast(0L))
                            expired = true
                        }
                    }
                    val old = model.workspace.trip
                    val before = old?.total
                    val after = snapshot.total
                    if (before != null && after != null) {
                        val diff = after - before
                        val change = if (diff > 0) "+${yuan(diff)}" else if (diff < 0) "−${yuan(-diff)}" else "无变化"
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Copy("已计费用差额", Modifier.weight(1f), size = 14)
                            Metric(change, size = 16, color = if (diff > 0) Amber else Pine)
                        }
                    }
                    if (old != null) {
                        val prior = old.visits.groupBy { it.day }
                        val revised = snapshot.visits.groupBy { it.day }
                        val changed = (prior.keys + revised.keys).filter { prior[it] != revised[it] }.sorted()
                        if (changed.isNotEmpty()) Copy("调整天次：" + changed.joinToString("、") { "第${it}天" }, size = 13, color = Secondary)
                    }
                    TripSummary(snapshot) { show(snapshot) }
                    if (expired) Copy("调整方案已过期，请重新提问。", size = 13, color = Zinc)
                    else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Action("取消", Modifier.weight(.4f), primary = false, enabled = !model.busy) {
                            model.change(Edit.Decide(false))
                        }
                        Action(if (snapshot.id == "") "确认改草稿" else "确认保存", Modifier.weight(.6f),
                            enabled = !model.busy) { model.change(Edit.Decide(true)) }
                    }
                } else Copy("历史调整方案", size = 13, color = Zinc)
                Card.NONE -> if (last && answer.awaitingDetails && answer.planDetails != null) {
                    DetailSuggestions(answer.planDetails, fill)
                }
                Card.SOURCE -> Unit
            }
            // 实况和预报直接展示来源；行程提示内的逐日天气与其归因同时展开，不折行截断。
            val inlineSource = answer.card == Card.WEATHER
            if (inlineSource || expanded) answer.source?.let { source ->
                Panel(padding = 14) {
                    SelectionContainer { Copy(source, size = 14, color = Secondary) }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (!inlineSource && answer.source != null) {
                    Link(if (expanded) "收起提示" else "查看提示", icon = R.drawable.ta_book_open) { expanded = !expanded }
                }
                if (answer.source != null) Spacer(Modifier.weight(1f))
                IconButton(onClick = {
                    scope.launch {
                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(appName, answer.text)))
                        model.notice = "已复制回答"
                    }
                }) { Glyph(R.drawable.ta_copy, 17, Zinc, "复制") }
                val savedPlan = answer.card == Card.PLAN && snapshot?.id == "" && model.workspace.trip?.id != ""
                if (last && !savedPlan) {
                    IconButton(onClick = { model.regenerate(turn) }, enabled = !model.busy) {
                        Glyph(R.drawable.ta_rotate_cw, 17, Zinc, "重新生成")
                    }
                }
            }
        }
    }
}

// 一次只补一项。和首页提问一样，点击只填入，用户可再补预算、日期等信息。
@Composable
private fun DetailSuggestions(details: PlanDetails, fill: (String) -> Unit) {
    val options = when {
        details.destination != null && details.dayCount != null && details.travelers == null ->
            listOf("1人", "2人", "3人", "4人")
        details.destination != null && details.travelers != null && details.dayCount == null ->
            listOf("1天", "2天", "3天", "4天", "5天")
        else -> return
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { value -> Suggestion(value) { fill(value) } }
    }
}
