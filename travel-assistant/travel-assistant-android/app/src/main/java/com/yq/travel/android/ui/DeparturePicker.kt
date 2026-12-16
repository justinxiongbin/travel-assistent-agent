package com.yq.travel.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yq.travel.android.R
import com.yq.travel.android.data.rangeToDay
import java.time.LocalDate
import java.time.YearMonth

/** 只选择出发日，返程日由路线天数决定。关闭弹窗不改动原日期。 */
@Composable
internal fun DeparturePicker(initial: LocalDate?, days: Int, close: () -> Unit, choose: (LocalDate?) -> Unit) {
    val today = LocalDate.now()
    var selection by rememberSaveable { mutableStateOf(initial?.takeUnless { it < today }) }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(selection ?: today)) }
    val first = month.atDay(1)
    val offset = first.dayOfWeek.ordinal
    val end = selection?.plusDays(days - 1L)
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.widthIn(max = 420.dp).fillMaxWidth(.94f),
            color = Porcelain, shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(Gap),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Heading("选择出发日期", Modifier.weight(1f))
                    RoundAction(R.drawable.ta_x, "关闭日历", action = close)
                }
                Copy(selection?.rangeToDay(checkNotNull(end)) ?: if (days == 1) "当天往返，选择出发日"
                    else "共${days}天，选好出发日后自动计算返程日",
                    size = 14, color = Pine)
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    RoundAction(R.drawable.ta_arrow_left, "上个月", first > today, diameter = 32) {
                        month = month.minusMonths(1)
                    }
                    Heading("${month.year}年${month.monthValue}月", size = 17)
                    RoundAction(R.drawable.ta_arrow_right, "下个月", diameter = 32) { month = month.plusMonths(1) }
                }
                Row {
                    "一二三四五六日".forEach {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Copy(it.toString(), size = 13, color = Zinc)
                        }
                    }
                }
                Column {
                    repeat((offset + month.lengthOfMonth() + 6) / 7) { row ->
                        Row {
                            repeat(7) { column ->
                                val day = 1 + row * 7 + column - offset
                                if (day !in 1..month.lengthOfMonth()) {
                                    Spacer(Modifier.weight(1f))
                                } else {
                                    val date = month.atDay(day)
                                    val start = date == selection
                                    val during = selection?.let { date > it && date <= end } == true
                                    val background = when {
                                        start -> Pine
                                        during -> Mist
                                        else -> Porcelain
                                    }
                                    Box(Modifier.weight(1f).height(42.dp).semantics {
                                        contentDescription = "${date.year}年${date.monthValue}月${day}日"
                                        selected = start
                                    }.press(date >= today) { selection = date },
                                        contentAlignment = Alignment.Center) {
                                        Box(Modifier.size(36.dp).background(background, CircleShape),
                                            contentAlignment = Alignment.Center) {
                                            Metric(day.toString(), size = 15, color = when {
                                                start -> Porcelain
                                                date == today -> Active
                                                else -> Ink
                                            })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Link("暂不定日期", Modifier.weight(1f)) { choose(null); close() }
                    Action("确定", Modifier.weight(1f), enabled = selection != null) { choose(selection); close() }
                }
            }
        }
    }
}
