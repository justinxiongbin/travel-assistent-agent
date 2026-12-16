package com.yq.travel.android.data

import java.time.LocalDate
import java.util.UUID
import kotlinx.serialization.Serializable

internal const val PREFERENCE_MAX_LENGTH = 40

internal fun preferenceLines(values: List<String>) = values.flatMap { it.lines() }
    .map { it.trim() }.filter { it.isNotEmpty() }.distinct()

data class Profile(val id: String, val username: String, val nickname: String, val avatar: String?)

enum class TripStatus(val label: String) {
    UNDATED("待定"), UPCOMING("待出发"), ACTIVE("进行中"), FINISHED("已结束")
}

fun Trip.statusOn(today: LocalDate): TripStatus {
    val departure = start ?: return TripStatus.UNDATED
    return when {
        today < departure -> TripStatus.UPCOMING
        today > checkNotNull(end) -> TripStatus.FINISHED
        else -> TripStatus.ACTIVE
    }
}

@Serializable
data class Turn(val question: String, val reply: Reply)

@Serializable
data class Chat(
    val id: String = UUID.randomUUID().toString(),
    val turns: List<Turn> = emptyList(),
    val tripId: String? = null,
    val draft: Trip? = null,
    val proposalExpiresAt: Long? = null
) {
    val title get() = turns.firstOrNull()?.question ?: "继续安排旅行"
    val last get() = turns.lastOrNull()?.reply
}

@Serializable
data class Workspace(
    val chats: List<Chat> = emptyList(),
    val currentId: String? = null,
    val trips: List<Trip> = emptyList(),
    val memoryEnabled: Boolean = false,
    val preferences: List<String> = emptyList()
) {
    val chat get() = chats.find { it.id == currentId }
    val trip get() = chat?.draft ?: trips.find { it.id == chat?.tripId }

    fun savePreferences(text: String, replacing: String? = null): Workspace {
        val lines = preferenceLines(listOf(text)).filter { it == replacing || it !in preferences }
        // 编辑时若所有行都与其他条目重复，保留原条目。
        if (lines.isEmpty()) return this
        require(lines.all { it.length <= PREFERENCE_MAX_LENGTH }) { "每条偏好最多 $PREFERENCE_MAX_LENGTH 个字" }
        if (replacing == null) return copy(preferences = preferences + lines)
        val index = preferences.indexOf(replacing)
        check(index >= 0) { "偏好不存在" }
        return copy(preferences = preferences.take(index) + lines + preferences.drop(index + 1))
    }
}
