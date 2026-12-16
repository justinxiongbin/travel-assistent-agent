package com.yq.travel.android

import com.yq.travel.android.api.*
import com.yq.travel.android.data.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

internal class TestTokens : TokenStore {
    private var token: String? = null
    override fun read() = token
    override fun write(token: String) { this.token = token }
    override fun clear() { token = null }
}

open class ApiTestApp : TravelApplication() {
    internal override lateinit var api: TravelApi
    internal override val tokens: TokenStore = TestTokens()
}

internal inline fun <reified T> success(data: T): String =
    """{"code":"00000","msg":"成功","data":${Json.encodeToString(data)}}"""

internal fun stream(preview: Preview): String =
    "event: status\ndata: ${success(mapOf("message" to "正在查询"))}\n\n" +
    "event: delta\ndata: ${success(mapOf("text" to "建议"))}\n\n" +
    "event: reply\ndata: ${success(preview)}\n\n"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ApiTestApp::class)
class ApiFlowTest {
    private val server = MockWebServer()
    private val app get() = RuntimeEnvironment.getApplication() as ApiTestApp
    private val profile = ApiUser("22", "茶茶", "茶茶")
    private lateinit var model: TravelViewModel

    @Before fun init() {
        server.start()
        app.api = travelApi(server.url("/api/v1/").toString())
        app.tokens.clear()
        model = TravelViewModel(app)
        waitIdle()
    }

    @After fun finish() { server.shutdown() }

    private fun enqueue(body: String, code: Int = 200) {
        val contentType = if (body.startsWith("event:")) "text/event-stream" else "application/json"
        server.enqueue(MockResponse().setResponseCode(code).addHeader("Content-Type", contentType).setBody(body))
    }

    private fun request(path: String, authorized: Boolean = true) =
        checkNotNull(server.takeRequest(3, TimeUnit.SECONDS)).let {
            assertEquals("/api/v1$path", it.path)
            assertEquals(if (authorized) "Bearer session-token" else null, it.getHeader("Authorization"))
            val body = it.body.readUtf8()
            if (body.isEmpty()) null else Json.parseToJsonElement(body).jsonObject
        }

    private fun registrationRequest() {
        val request = checkNotNull(server.takeRequest(3, TimeUnit.SECONDS))
        assertEquals("/api/v1/auth/register", request.path)
        assertNull(request.getHeader("Authorization"))
        assertEquals("application/json", request.getHeader("Content-Type")?.substringBefore(';'))
        val form = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
        assertEquals(setOf("username", "password", "nickname"), form.keys)
        assertEquals("茶茶", form.getValue("username").jsonPrimitive.content)
        assertEquals(" 123456 ", form.getValue("password").jsonPrimitive.content)
        assertEquals("山间旅人", form.getValue("nickname").jsonPrimitive.content)
    }

    private fun waitFor(check: () -> Boolean) {
        val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(6)
        while (!check() && System.nanoTime() < until) {
            ShadowLooper.idleMainLooper(80, TimeUnit.MILLISECONDS)
            Thread.sleep(5)
        }
        assertTrue("等待登录或保存超时", check())
    }

    private fun waitIdle() = waitFor { !model.loading && !model.busy && model.pending == null }

    private fun login(register: Boolean = false, workspace: Workspace = Workspace()) {
        val user = if (register) profile.copy(nickname = "山间旅人") else profile
        enqueue(success(Grant("session-token", user)))
        enqueue(success(Snapshot(user, 3, workspace)))
        if (register) model.register(" 茶茶 ", " 123456 ", " 山间旅人 ")
        else model.login(" 茶茶 ", " 123456 ")
        waitIdle()
        assertTrue(model.notice, model.online)
        assertEquals("茶茶", model.user?.username)
        assertEquals(user.nickname, model.user?.nickname)
        assertEquals(user.avatar, model.user?.avatar)
        if (register) registrationRequest() else {
            val data = request("/auth/login", false)!!
            assertEquals(setOf("username", "password"), data.keys)
            assertEquals("茶茶", data["username"]!!.jsonPrimitive.content)
            assertEquals(" 123456 ", data["password"]!!.jsonPrimitive.content)
        }
        request("/workspace")
    }

    @Test fun invalidNicknameOrShortPasswordDoesNotSendRegistration() {
        for (nickname in listOf("   ", "名".repeat(65))) {
            model.register("茶茶", "example-password", nickname)
            waitIdle()
            assertEquals("请填写 1–64 个字符的昵称", model.notice)
        }
        model.register("茶茶", "1234567", "山间旅人")
        waitIdle()
        assertEquals("密码应为 8–128 位", model.notice)
        assertEquals(0, server.requestCount)
        assertNull(model.user)
        assertNull(app.tokens.read())
    }

    @Test fun registerCommitRestoreAndLogout() {
        login(register = true)
        val answer = Reply("建议去长沙博物馆。")
        val chat = Chat(turns = listOf(Turn("去哪儿？", answer)))
        val workspace = Workspace(chats = listOf(chat), currentId = chat.id)
        enqueue(stream(Preview("p-1", answer)))
        enqueue(success(Snapshot(profile, 4, workspace)))
        assertEquals(2, server.requestCount)
        model.send("去哪儿？")
        // 首次点击就提交本轮，流式请求未结束时再次点击不能重复发送。
        model.send("去哪儿？")
        waitIdle()
        val preview = request("/chat/stream")!!
        assertEquals("去哪儿？", preview["question"]!!.jsonPrimitive.content)
        assertEquals("true", preview["aiConsent"].toString())
        assertEquals("3", preview["version"].toString())
        val commit = request("/workspace/command")!!
        assertEquals("commit", commit["action"]!!.jsonPrimitive.content)
        assertEquals("p-1", commit["previewId"]!!.jsonPrimitive.content)
        assertEquals(workspace, model.workspace)
        assertEquals(4, server.requestCount)

        enqueue(success(Snapshot(profile, 4, workspace)))
        enqueue(success(Snapshot(profile, 5, workspace.copy(currentId = null))))
        model = TravelViewModel(app)
        waitIdle()
        request("/workspace")
        assertEquals("start", request("/workspace/command")!!["action"]!!.jsonPrimitive.content)
        assertNull(model.workspace.currentId)
        assertEquals(1, model.workspace.chats.size)
        enqueue("""{"code":"00000","msg":"成功","data":null}""")
        model.logout()
        waitIdle()
        request("/auth/logout")
        assertNull(app.tokens.read())
        assertNull(model.user)
        assertTrue(model.workspace.chats.isEmpty())
    }

    @Test fun signedOutCannotPlanAndBlankInputSendsNothingAfterLogin() {
        model.send("两个人去长沙玩三天")
        model.newChat()
        model.change(Edit.Memory(true))
        waitIdle()
        assertNull(model.user)
        assertNull(model.session)
        assertNull(model.pending)
        assertFalse(model.showingAssistant)
        assertEquals(0, server.requestCount)
        login()
        assertEquals("session-token", app.tokens.read())
        model.send("   ")
        assertNull(model.pending)
        assertEquals(2, server.requestCount)
        enqueue("""{"code":"00000","msg":"成功"}""")
        model.logout()
        waitIdle()
        request("/auth/logout")
        assertNull(app.tokens.read())
        model.send("退出之后")
        assertNull(model.pending)
        assertEquals(3, server.requestCount)
    }

    @Test fun expiredSavedSessionClearsOnceAndAllowsFreshLogin() {
        app.tokens.write("session-token")
        enqueue("""{"code":"A0230","msg":"登录已失效，请重新登录"}""", 401)
        model = TravelViewModel(app)
        waitIdle()
        request("/workspace")
        assertEquals("登录已失效，请重新登录", model.notice)
        assertNull(model.user)
        assertNull(model.session)
        assertNull(app.tokens.read())
        assertFalse(model.canRestore)
        assertFalse(model.loading)
        model.restore()
        waitIdle()
        model.send("失效后不能生成行程")
        assertNull(model.pending)
        assertEquals(1, server.requestCount)
        login()
        assertTrue(model.showingAssistant)
        assertEquals(3, server.requestCount)
    }

    @Test fun sessionExpiryDuringStreamClearsAccountWithoutCommitting() {
        login()
        enqueue("event: error\ndata: " + """{"code":"A0230","msg":"请重新登录"}""" + "\n\n")
        model.send("安排周末行程")
        waitIdle()
        request("/chat/stream")
        assertEquals("登录已失效，请重新登录", model.notice)
        assertNull(model.user)
        assertNull(model.retry)
        assertNull(app.tokens.read())
        assertEquals(3, server.requestCount)
    }

    @Test fun obsoleteIdentityIsRejectedBeforeOpeningOrResettingItsWorkspace() {
        app.tokens.write("session-token")
        val obsolete = ApiUser("17", "GuEsT_legacy", "旧身份")
        val chat = Chat(turns = listOf(Turn("旧问题", Reply("旧回答"))))
        enqueue(success(Snapshot(obsolete, 5, Workspace(chats = listOf(chat), currentId = chat.id))))
        model = TravelViewModel(app)
        waitIdle()
        request("/workspace")
        assertEquals("登录已失效，请重新登录", model.notice)
        assertNull(app.tokens.read())
        assertNull(model.user)
        assertNull(model.session)
        assertFalse(model.canRestore)
        assertTrue(model.workspace.chats.isEmpty())
        model.send("不可继续规划")
        assertNull(model.pending)
        assertEquals(1, server.requestCount)

        // 即便旧版认证端点签发了新令牌，也不应写盘或继续获取工作区。
        enqueue(success(Grant("obsolete-token", obsolete)))
        model.login("GuEsT_legacy", "example-password")
        waitIdle()
        request("/auth/login", false)
        assertNull(model.user)
        assertNull(app.tokens.read())
        assertEquals(2, server.requestCount)
        login()
        assertTrue(model.showingAssistant)
    }

    @Test fun incompleteStreamDoesNotCommitAnAnswer() {
        login()
        enqueue("""event: error
data: {"code":"C0001","msg":"天气查询失败","data":null}

""")
        model.send("后天天气")
        waitIdle()
        request("/chat/stream")
        assertEquals("后天天气", model.retry?.question)
        assertEquals("天气查询失败", model.notice)
        assertTrue(model.workspace.chats.isEmpty())
        assertEquals(3, server.requestCount)
    }

    @Test fun failedBusinessResultCannotIssueTokensEvenWhenHttpSucceeded() {
        val grant = Json.encodeToString(Grant("ignored-token", profile))
        enqueue("""{"code":"A0210","msg":"用户名或密码错误","data":$grant}""")
        model.login("茶茶", "错误密码")
        waitIdle()
        request("/auth/login", false)
        assertEquals("用户名或密码错误", model.notice)
        assertNull(app.tokens.read())
        assertNull(model.user)
        assertEquals(1, server.requestCount)
    }

    @Test fun successfulCodeWithoutRequiredDataIsNotAnAuthenticatedSession() {
        enqueue("""{"code":"00000","msg":"成功","data":null}""")
        model.login("茶茶", "example-password")
        waitIdle()
        request("/auth/login", false)
        assertEquals("服务返回的数据无法识别，请稍后再试", model.notice)
        assertNull(app.tokens.read())
        assertNull(model.user)
        assertEquals(1, server.requestCount)
    }

    @Test fun failedReplyCannotBeCommittedEvenWithValidPreviewData() {
        login()
        val preview = Json.encodeToString(Preview("ignored", Reply("不应提交")))
        val failure = """{"code":"B0001","msg":"本轮生成失败","data":$preview}"""
        enqueue("event: reply\ndata: $failure\n\n")
        model.send("请帮我规划")
        waitIdle()
        request("/chat/stream")
        assertEquals("本轮生成失败", model.notice)
        assertEquals("请帮我规划", model.retry?.question)
        assertTrue(model.workspace.chats.isEmpty())
        assertEquals(3, server.requestCount)
    }

    @Test fun httpFailureKeepsStatusAndHidesUnsafeMessages() {
        val session = Session(app.api, "session-token")
        enqueue("""{"code":"A0502","msg":"请稍后重试","data":null}""", 429)
        val limited = assertThrows(ApiFailure::class.java) { runBlocking { session.refresh() } }
        assertEquals(429, limited.status)
        assertEquals("请稍后重试", limited.message)
        enqueue("""{"code":"A0301","msg":"服务异常\n内部堆栈"}""", 403)
        val rejected = assertThrows(ApiFailure::class.java) { runBlocking { session.refresh() } }
        assertEquals(403, rejected.status)
        assertEquals("请求失败，请稍后再试", rejected.message)
        enqueue("""{"code":"B0001","msg":"Authorization: Bearer not-for-ui"}""", 500)
        val unsafe = assertThrows(ApiFailure::class.java) { runBlocking { session.refresh() } }
        assertEquals("请求失败，请稍后再试", unsafe.message)
    }

    @Test fun streamTimeoutKeepsQuestionWithoutCommitOrFallback() {
        login()
        enqueue("event: status\ndata: ${success(mapOf("message" to "正在规划"))}\n\n" +
            "event: error\ndata: " + """{"code":"B0100","msg":"不展示内部错误","data":null}""" + "\n\n")
        model.send("请帮我规划")
        waitIdle()
        request("/chat/stream")
        assertEquals("旅行助手响应超时，请稍后重试。", model.notice)
        assertEquals(model.notice, model.retry?.status)
        assertEquals("请帮我规划", model.retry?.question)
        assertTrue(model.workspace.chats.isEmpty())
        assertEquals(3, server.requestCount)
    }

    @Test fun timeoutsAreDistinctFromConnectionErrorsAndHideInternalDetails() {
        val session = Session(app.api, "session-token")
        enqueue("<html>private upstream address</html>", 504)
        val gateway = assertThrows(ApiFailure::class.java) { runBlocking { session.refresh() } }
        assertEquals(504, gateway.status)
        assertEquals("旅行助手响应超时，请稍后重试。", gateway.message)

        for (cause in listOf(SocketTimeoutException("private host"), InterruptedIOException("private token"))) {
            val local = assertThrows(ApiFailure::class.java) {
                runBlocking { callApi<Snapshot> { throw cause } }
            }
            assertEquals("请求超时，请检查网络后重试", local.message)
        }
        val offline = assertThrows(ApiFailure::class.java) {
            runBlocking { callApi<Snapshot> { throw java.io.IOException("private network") } }
        }
        assertEquals("连接失败，请检查网络后重试", offline.message)
    }

    @Test fun logoutChecksBusinessCodeButDoesNotRequireData() {
        val session = Session(app.api, "session-token")
        enqueue("""{"code":"00000","msg":"成功","data":null}""")
        enqueue("""{"code":"00000","msg":"成功"}""")
        enqueue("""{"code":"B0001","msg":"注销失败","data":null}""")
        runBlocking {
            session.logout()
            session.logout()
        }
        val failure = assertThrows(ApiFailure::class.java) { runBlocking { session.logout() } }
        assertEquals("注销失败", failure.message)
    }

    @Test fun staticMapUsesTheCurrentSessionWithoutAnEmbeddedMapKey() {
        login()
        server.enqueue(MockResponse().addHeader("Content-Type", "image/png").setBody("image"))
        val body = runBlocking { model.session!!.staticMap(100.21, 25.67, 14, 760, 420) }
        assertEquals("image", body.use { it.string() })
        request("/map/static?longitude=100.21&latitude=25.67&zoom=14&width=760&height=420")
    }

    @Test fun approvedMapActionsSendOnlyReferencesAndAreNotReplayed() {
        val stop = Visit(1, "09:00", "10:00", "古城", longitude = 100.16, latitude = 25.69, poiId = "B000000001")
        val trip = Trip("saved", "散步", "大理", 1, 2, revision = 7, visits = listOf(stop, stop.copy(day = 2)))
        val workspace = Workspace(trips = listOf(trip))
        login(workspace = workspace)
        val results = mutableListOf<String?>()
        model.requestMapLink(trip.copy(id = ""), null) { fail("草稿不得发起导入") }
        model.requestMapLink(trip.copy(revision = 4), 1) { fail("旧快照不得请求导航") }
        assertEquals(2, server.requestCount)
        enqueue(success(MapLink(TEST_PERSONAL_LINK)))
        model.requestMapLink(trip, null) { results += it }
        model.requestMapLink(trip, null) { fail("双击不得重复创建个人地图") }
        waitIdle()
        assertEquals(listOf(TEST_PERSONAL_LINK), results)
        val body = """{"tripId":"saved","revision":7,"aiConsent":true}"""
        assertEquals(Json.parseToJsonElement(body), request("/map/personal"))
        enqueue(success(MapLink(TEST_NAVIGATION_LINK)))
        model.requestMapLink(trip, 1) { results += it }
        waitIdle()
        val nav = """{"tripId":"saved","revision":7,"aiConsent":true,"visitIndex":1}"""
        assertEquals(Json.parseToJsonElement(nav), request("/map/navigation"))
        assertEquals(listOf(TEST_PERSONAL_LINK, TEST_NAVIGATION_LINK), results)
        assertEquals(workspace, model.workspace)
        assertEquals(4, server.requestCount)
    }

    @Test fun mapErrorsRejectForeignLinksAndExpiredSessionsWithoutRetrying() {
        val stop = Visit(1, "09:00", "10:00", "古城", longitude = 100.16, latitude = 25.69, poiId = "B000000001")
        val trip = Trip("saved", "散步", "大理", 1, 1, visits = listOf(stop))
        login(workspace = Workspace(trips = listOf(trip)))
        val results = mutableListOf<String?>()
        enqueue(success(MapLink("https://example.invalid")))
        enqueue("""{"code":"C0001","msg":"失败","data":{"url":"$TEST_PERSONAL_LINK"}}""")
        repeat(2) {
            model.requestMapLink(trip, null) { results += it }
            waitIdle()
            request("/map/personal")
        }
        assertEquals(listOf(null, null), results)
        enqueue("""{"code":"A0230","msg":"请登录"}""", 401)
        model.requestMapLink(trip, 0) { fail("失效后不得跳转地图") }
        waitIdle()
        assertEquals("0", request("/map/navigation")!!["visitIndex"].toString())
        assertNull(model.user)
        assertNull(app.tokens.read())
        assertEquals("登录已失效，请重新登录", model.notice)
        assertEquals(5, server.requestCount)
    }

    @Test fun explicitMissingStreamFallsBackToAuthorizedPreviewOnly() {
        login()
        val answer = Reply("周末先去古城散步")
        val chat = Chat(turns = listOf(Turn("周末怎么玩？", answer)))
        val data = Workspace(chats = listOf(chat), currentId = chat.id)
        enqueue("""{"code":"C0113","msg":"接口不存在"}""", 404)
        enqueue(success(Preview("p-3", answer)))
        enqueue(success(Snapshot(profile, 4, data)))
        model.send("周末怎么玩？")
        waitIdle()
        assertEquals(request("/chat/stream"), request("/chat/preview"))
        assertEquals("p-3", request("/workspace/command")!!["previewId"]!!.jsonPrimitive.content)
        assertEquals(data, model.workspace)
    }

    @Test fun fallbackMustAlsoReturnASuccessfulResultWithPreviewId() {
        login()
        enqueue("""{"code":"C0113","msg":"不支持流式请求"}""", 405)
        enqueue(success(Preview(" ", Reply("不得提交"))))
        model.send("周末怎么玩？")
        waitIdle()
        assertEquals(request("/chat/stream"), request("/chat/preview"))
        assertEquals("周末怎么玩？", model.retry?.question)
        assertTrue(model.workspace.chats.isEmpty())
        assertEquals(4, server.requestCount)
    }

    @Test fun interruptPreviewNeverCommits() {
        login()
        val body = stream(Preview("p-2", Reply("不应提交")))
        val prefix = body.substringBefore("event: reply")
        server.enqueue(MockResponse().setBody(body).throttleBody(prefix.toByteArray().size.toLong(), 2, TimeUnit.SECONDS))
        model.send("中途停止")
        waitFor { !model.pending?.text.isNullOrEmpty() }
        assertEquals("正在查询", model.pending?.status)
        model.stop()
        waitIdle()
        request("/chat/stream")
        assertEquals("中途停止", model.retry?.question)
        assertTrue(model.workspace.chats.isEmpty())
        assertEquals(3, server.requestCount)
    }

    @Test fun interruptedFirstLoadRetriesWithoutDuplicatingRegistration() {
        enqueue(success(Grant("session-token", profile)))
        enqueue("""{"code":"B0001","msg":"暂时无法读取记录"}""", 503)
        model.register("茶茶", " 123456 ", "山间旅人")
        waitIdle()
        registrationRequest()
        request("/workspace")
        assertNull(model.user)
        assertTrue(model.canRestore)
        enqueue(success(Snapshot(profile, 0, Workspace())))
        model.restore()
        waitIdle()
        request("/workspace")
        assertTrue(model.online)
        assertFalse(model.canRestore)
        assertEquals(3, server.requestCount)
    }

    @Test fun networkFailureDoesNotFallBackAndVersionConflictRequiresReview() {
        enqueue("""{"code":"B0001","msg":"暂时无法登录"}""", 503)
        model.register("茶茶", " 123456 ", "山间旅人")
        waitIdle()
        registrationRequest()
        assertNull(model.user)
        assertNull(app.tokens.read())
        login()
        enqueue("""{"code":"A0506","msg":"版本冲突"}""", 409)
        val latest = Workspace(preferences = listOf("不吃辣"))
        enqueue(success(Snapshot(profile, 8, latest)))
        model.change(Edit.Memory(true))
        waitIdle()
        val body = request("/workspace/command")!!
        assertEquals("memory", body["action"]!!.jsonPrimitive.content)
        assertEquals("true", body["enabled"].toString())
        request("/workspace")
        assertEquals(latest, model.workspace)
        assertTrue(model.notice.orEmpty().contains("核对"))

        enqueue("""{"code":"A0230","msg":"请重新登录"}""", 401)
        model.change(Edit.Preferences(emptyList()))
        waitIdle()
        assertEquals("8", request("/workspace/command")!!["version"].toString())
        assertNull(model.user)
        assertNull(app.tokens.read())
        assertTrue(model.workspace.preferences.isEmpty())
    }
}
