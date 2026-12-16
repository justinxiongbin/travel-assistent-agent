package com.yq.travel.android.api

import com.yq.travel.android.data.Card
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/**
 * 手动启动 Java 测试入口 FixtureTestServer 后，设置 TRAVEL_ASSISTANT_H2_CONTRACT=1。
 * 运行 :app:testDebugUnitTest --tests '*LocalH2ApiContractTest' --rerun。
 * 只连接回环测试端口，不读取应用配置的服务器地址。默认单元测试不发网络请求。
 */
class LocalH2ApiContractTest {
    @Test fun androidSessionUsesJavaApiAndPersistsConfirmedTrip() = runBlocking<Unit> {
        assumeTrue(System.getenv("TRAVEL_ASSISTANT_H2_CONTRACT") == "1")
        val api = travelApi("http://127.0.0.1:18001/api/v1/")
        val credentials = Credentials("android-${UUID.randomUUID()}", UUID.randomUUID().toString())
        val registered = api.registerAccount(credentials, "安卓行者")
        assertEquals(credentials.username, registered.user.username)
        assertEquals("安卓行者", registered.user.nickname)
        assertNull(registered.user.avatar)
        val session = Session(api, registered.token)
        var snapshot = session.open(registered.user.id)
        assertEquals(registered.user, snapshot.user)
        assertTrue(snapshot.workspace.chats.isEmpty())
        assertTrue(snapshot.workspace.trips.isEmpty())

        suspend fun submit(edit: Edit) {
            val previous = snapshot.version
            snapshot = session.execute(snapshot, edit)
            assertTrue(snapshot.version > previous)
        }

        suspend fun ask(question: String) {
            val candidate = session.preview(snapshot, question, regenerate = false, aiConsent = true)
            assertTrue(candidate.previewId.isNotBlank())
            assertEquals("预览不应提前改写工作区", snapshot, session.refresh())
            submit(Edit.Commit(candidate.previewId))
            assertEquals(candidate.reply, snapshot.workspace.chat?.last)
        }

        submit(Edit.Memory(true))
        submit(Edit.Preferences(listOf("不喜欢早起")))
        ask("长沙玩三天，怎么安排行程？")
        assertTrue(snapshot.workspace.chat?.last?.awaitingDetails == true)
        assertNull(snapshot.workspace.trip)
        ask("两个人，总预算 2000 元")
        val chatId = checkNotNull(snapshot.workspace.currentId)
        assertEquals(Card.PLAN, snapshot.workspace.chat?.last?.card)
        val draft = checkNotNull(snapshot.workspace.chat?.draft)
        assertEquals(6, draft.visits.size)
        assertTrue(draft.expenses.isNotEmpty())
        assertEquals(1400, draft.total)
        assertEquals(2000, draft.budget)
        assertTrue(snapshot.workspace.trips.isEmpty())
        submit(Edit.SaveDraft("长沙三日游", null))
        val tripId = snapshot.workspace.trips.single().id
        assertNull(snapshot.workspace.chat?.draft)
        assertNull(snapshot.workspace.trip?.startDate)

        val saved = snapshot
        // 测试入口的地图 MCP 指向本地模拟；两种链接只读已保存行程，不修改工作区。
        val mapTrip = saved.workspace.trips.single()
        val personal = session.confirmedMapLink(mapTrip, null)
        assertTrue(validAmapLink(personal, null))
        val navigation = session.confirmedMapLink(mapTrip, 2)
        assertTrue(validAmapLink(navigation, mapTrip.visits[2]))
        assertEquals(saved, session.refresh())
        val departure = LocalDate.now(ZoneId.of("Asia/Shanghai")).plusDays(3).toString()
        submit(Edit.Reschedule(tripId, departure))
        try {
            session.execute(saved, Edit.DeleteTrip(tripId))
            fail("旧版本命令不得删除已改期行程")
        } catch (failure: ApiFailure) {
            assertEquals(409, failure.status)
        }
        submit(Edit.Route(tripId, "长沙站", null, "五一广场"))
        ask("把第二天下午换成室内摄影展")
        assertEquals(Card.CHANGE, snapshot.workspace.chat?.last?.card)
        assertEquals(draft.visits, snapshot.workspace.trips.single().visits)
        assertTrue(snapshot.workspace.chat!!.proposalExpiresAt!! > System.currentTimeMillis())
        submit(Edit.Decide(true))
        val confirmed = snapshot.workspace.trips.single()
        assertEquals(draft.visits.take(2), confirmed.visits.take(2))
        assertFalse(draft.visits[3].name == confirmed.visits[3].name)
        assertEquals(1440, confirmed.total)
        assertEquals(departure, confirmed.startDate)
        assertEquals("五一广场", confirmed.stay)
        session.logout()
        try {
            session.refresh()
            fail("已注销令牌不应再能访问工作区")
        } catch (failure: ApiFailure) {
            assertEquals(401, failure.status)
        }

        val login = callApi { api.login(credentials) }
        assertEquals(registered.user, login.user)
        val restored = Session(api, login.token)
        val home = restored.open(login.user.id)
        assertNull(home.workspace.currentId)
        assertEquals(confirmed, home.workspace.trips.single())
        val history = restored.execute(home, Edit.SelectChat(chatId))
        assertEquals(confirmed, history.workspace.trip)
        assertEquals(snapshot.workspace.chat?.turns, history.workspace.chat?.turns)
        restored.logout()

        // 用另一个独立注册的账号检查隔离，不复用上一个账号的工作区或授权。
        val otherCredentials = Credentials("android-${UUID.randomUUID()}", UUID.randomUUID().toString())
        val otherGrant = api.registerAccount(otherCredentials, "另一位行者")
        assertEquals(otherCredentials.username, otherGrant.user.username)
        assertFalse(registered.user.id == otherGrant.user.id)
        val other = Session(api, otherGrant.token)
        val empty = other.open(otherGrant.user.id)
        assertTrue(empty.workspace.chats.isEmpty())
        assertTrue(empty.workspace.trips.isEmpty())
        assertTrue(empty.workspace.preferences.isEmpty())
        val next = other.preview(empty, "两个人去大理玩五天，预算5000元", false, true)
        val trip = checkNotNull(next.reply.trip)
        assertEquals(5, trip.dayCount)
        assertEquals(10, trip.visits.size)
        assertTrue(trip.visits.all { it.longitude != null && it.latitude != null })
        assertTrue(trip.visits.any { it.polyline.size >= 2 })
        other.logout()
    }
}
