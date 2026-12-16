package com.yq.travel.android.data

import java.time.LocalDate

private const val weekdays = "一二三四五六日"

internal fun LocalDate.dayLabel(): String =
    "${monthValue}月${dayOfMonth}日 周${weekdays[dayOfWeek.ordinal]}"

internal fun LocalDate.rangeToDay(last: LocalDate): String {
    if (this == last) return "${year}年${monthValue}月${dayOfMonth}日"
    val ending = when {
        year != last.year -> "${last.year}年${last.monthValue}月${last.dayOfMonth}日"
        month != last.month -> "${last.monthValue}月${last.dayOfMonth}日"
        else -> "${last.dayOfMonth}日"
    }
    return "${year}年${monthValue}月${dayOfMonth}日–$ending"
}
