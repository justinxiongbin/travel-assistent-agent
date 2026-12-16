package com.yq.travel.android.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 命令只向服务端提交用户修改的字段。空日期及未选地点明确发送 null。 */
@Serializable
internal sealed class Edit {

    @Serializable @SerialName("start")
    class Start(val tripId: String?) : Edit()

    @Serializable @SerialName("selectChat")
    class SelectChat(val id: String) : Edit()

    @Serializable @SerialName("deleteChat")
    class DeleteChat(val id: String) : Edit()

    @Serializable @SerialName("saveDraft")
    class SaveDraft(val name: String, val startDate: String?) : Edit()

    @Serializable @SerialName("rename")
    class Rename(val id: String, val name: String) : Edit()

    @Serializable @SerialName("reschedule")
    class Reschedule(val id: String, val startDate: String?) : Edit()

    @Serializable @SerialName("updateRoute")
    class Route(val id: String, val origin: String?, val returnPoint: String?, val stay: String?) : Edit()

    @Serializable @SerialName("deleteTrip")
    class DeleteTrip(val id: String) : Edit()

    @Serializable @SerialName("decide")
    class Decide(val accept: Boolean) : Edit()

    @Serializable @SerialName("preferences")
    class Preferences(val preferences: List<String>) : Edit()

    @Serializable @SerialName("memory")
    class Memory(val enabled: Boolean) : Edit()

    @Serializable @SerialName("commit")
    class Commit(val previewId: String) : Edit()
}
