package com.yq.travel.android.data

import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

enum class Card { NONE, PLAN, BILL, CHANGE, WEATHER, SOURCE }

/** 只消费服务端已确认的明细。旧记录不因缺少坐标或报价而被补成另一座城市的行程。 */
@Serializable
data class Visit(
    val day: Int,
    val start: String,
    val end: String,
    val name: String,
    val address: String? = null,
    val longitude: Double? = null,
    val latitude: Double? = null,
    val reason: String? = null,
    val poiId: String? = null,
    val meters: Int? = null,
    val seconds: Int? = null,
    val polyline: List<String> = emptyList(),
    val mode: String? = null
)

@Serializable
data class Expense(
    val category: Int,
    val name: String,
    val unitPrice: Int? = null,
    val quantity: Int,
    val periods: Int,
    val estimated: Boolean
) {
    val amount: Int? get() = unitPrice?.let { Math.multiplyExact(Math.multiplyExact(it, quantity), periods) }
}

@Serializable
data class Trip(
    val id: String,
    val name: String,
    val destination: String,
    val travelers: Int,
    val dayCount: Int,
    val revision: Int = 0,
    val startDate: String? = null,
    val budgetAmount: Int? = null,
    val perPersonBudget: Boolean = false,
    val origin: String? = null,
    val returnPoint: String? = null,
    val stay: String? = null,
    val visits: List<Visit> = emptyList(),
    val expenses: List<Expense> = emptyList()
) {
    val start: LocalDate? get() = startDate?.let(LocalDate::parse)
    val end: LocalDate? get() = start?.plusDays(nights.toLong())
    val dateRange: String get() = start?.let { it.rangeToDay(it.plusDays(nights.toLong())) } ?: "日期待定"
    val nights: Int get() = dayCount - 1
    val duration: String get() = if (nights == 0) "1天" else "${dayCount}天${nights}晚"
    val budget: Int? get() = budgetAmount?.let { if (perPersonBudget) it * travelers else it }
    val hasUnknown: Boolean get() = expenses.isEmpty() || expenses.any { it.unitPrice == null }
    val total: Int? get() = expenses.mapNotNull { it.amount }.takeIf { it.isNotEmpty() }?.sum()
    val perPerson: Int? get() = total?.let { (it.toDouble() / travelers).roundToInt() }
    val remaining: Int? get() = total?.let { budget?.minus(it) }
}

@Serializable
data class PlanDetails(val destination: String? = null, val travelers: Int? = null, val dayCount: Int? = null)

@Serializable
data class Reply(
    val text: String,
    val card: Card = Card.NONE,
    val trip: Trip? = null,
    val source: String? = null,
    val awaitingDetails: Boolean = false,
    val weatherDay: String? = null,
    val planDetails: PlanDetails? = null
)
