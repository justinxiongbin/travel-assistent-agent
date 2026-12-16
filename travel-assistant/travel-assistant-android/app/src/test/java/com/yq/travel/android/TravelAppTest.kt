package com.yq.travel.android

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import android.view.ViewGroup
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import com.yq.travel.android.api.Preview
import com.yq.travel.android.api.PreviewRequest
import com.yq.travel.android.api.TEST_NAVIGATION_LINK
import com.yq.travel.android.api.TEST_PERSONAL_LINK
import com.yq.travel.android.api.TravelApi
import com.yq.travel.android.data.*
import com.yq.travel.android.ui.AMAP_PACKAGE
import java.io.File
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Pipe
import okio.buffer
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowSpeechRecognizer
import retrofit2.Call
import retrofit2.Response
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OfflineTestApp::class, qualifiers = "zh-rCN-w393dp-h852dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TravelAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val model get() = ViewModelProvider(compose.activity)[TravelViewModel::class.java]

    @Before
    fun startSignedOut() {
        model.getApplication<OfflineTestApp>().startServer()
        compose.waitUntil(8_000) {
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            !model.loading && !model.busy
        }
        compose.runOnIdle { if (model.user != null) model.logout() }
        waitFor("登录")
    }

    @After fun closeServer() {
        model.getApplication<OfflineTestApp>().shutdown()
    }

    private fun waitFor(label: String) {
        try {
            compose.waitUntil(8_000) {
                ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
                compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (timeout: ComposeTimeoutException) {
            throw AssertionError("未出现：$label，提示=${model.notice}，页面=${model.page}", timeout)
        }
    }

    private fun tap(label: String) {
        waitFor(label)
        val control = compose.onNodeWithText(label)
        if (label in listOf("登录", "注册并登录", "没有账号，去注册", "已有账号，去登录")) {
            control.performScrollTo().assertIsDisplayed().assertIsEnabled()
            control.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        } else control.performClick()
        compose.waitForIdle()
    }

    private fun snapshot(name: String, includeSheet: Boolean = false) {
        listOf("本机", "体验", "演示", "模拟", "示例", "超时", "管理端").forEach {
            compose.onAllNodesWithText(it, substring = true).assertCountEquals(0)
        }
        val image = compose.runOnIdle {
            val view = compose.activity.window.decorView
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                val canvas = Canvas(it)
                view.draw(canvas)
                if (includeSheet) checkNotNull(ShadowDialog.getLatestDialog().window).decorView.draw(canvas)
            }
        }
        val file = File("build/reports/screenshots/$name.png")
        file.parentFile?.mkdirs()
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun fillCredentials(name: String) {
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextInput(name)
        fields[1].performTextInput("example-password")
    }

    private fun register(name: String) {
        tap("没有账号，去注册")
        fillCredentials(name)
        compose.onNodeWithText("注册并登录").assertIsNotEnabled()
        compose.onAllNodes(hasSetTextAction())[2].performTextInput("旅行者")
        tap("注册并登录")
        waitFor("可以这样问")
    }

    private fun button(name: String) {
        compose.onNodeWithContentDescription(name).performClick()
        compose.waitForIdle()
    }

    private fun send(text: String) {
        compose.onNodeWithContentDescription("输入旅行问题").performTextReplacement(text)
        compose.onNodeWithContentDescription("发送").assertIsEnabled().performClick()
    }

    // 已有草稿时「保存行程」一直可见，不能用它判断新的回复是否已经完成。
    private fun waitForTurns(count: Int) {
        compose.waitUntil(8_000) {
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            !model.busy && model.pending == null && model.workspace.chat?.turns?.size == count
        }
        compose.waitForIdle()
    }

    private fun signOutFromHome() {
        tap("我的")
        waitFor("退出登录")
        compose.onAllNodes(hasText("联网", substring = true) or hasText("授权", substring = true)).assertCountEquals(0)
        checkNoHomeLayers()
        // 保存、改期后的提示可能暂时盖住底部固定按钮。
        compose.mainClock.advanceTimeUntil(8_000) { model.notice == null }
        compose.waitForIdle()
        compose.onNodeWithText("退出登录").assertIsDisplayed().performClick()
        tap("退出")
        waitFor("登录")
    }

    private fun checkHomeLayers() {
        val screen = compose.onRoot().getUnclippedBoundsInRoot()
        assertEquals(screen, compose.onNodeWithTag("coast-backdrop").assertIsDisplayed().getUnclippedBoundsInRoot())
        compose.onNodeWithTag("prompt-panel").assertIsDisplayed()
    }

    private fun checkNoHomeLayers() {
        compose.onNodeWithTag("coast-backdrop").assertDoesNotExist()
        compose.onNodeWithTag("prompt-panel").assertDoesNotExist()
    }

    private fun checkHomeSpacing() {
        checkHomeLayers()
        val prompts = compose.onAllNodes(hasTestTag("quick-prompt") and hasAnyAncestor(hasTestTag("prompt-panel")))
            .assertCountEquals(3)
        val last = prompts[2].assertIsDisplayed().getUnclippedBoundsInRoot()
        val nav = compose.onNode(hasText("首页") and isSelectable()).getUnclippedBoundsInRoot()
        val gap = nav.top - last.bottom
        check(gap in 8.dp..40.dp) { "最后一条提问与导航的距离：$gap" }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w393dp-h495dp-xhdpi")
    fun failedLoginLeavesBothActionsAvailableWhileNoticeIsVisible() {
        model.getApplication<OfflineTestApp>().rejectLogin = true
        fillCredentials("new-traveler")
        tap("登录")
        val error = "账号或密码不正确"
        waitFor(error)
        val login = compose.onNodeWithText("登录").assertIsDisplayed().assertIsEnabled()
        val register = compose.onNodeWithText("没有账号，去注册").assertIsDisplayed().assertIsEnabled()
        val notice = compose.onNodeWithText(error).assertIsDisplayed()
        snapshot("account-login-error")
        check(notice.getUnclippedBoundsInRoot().bottom <= login.getUnclippedBoundsInRoot().top) {
            "错误提示不应遮住登录或注册入口"
        }
        register.performTouchInput { click() }
        compose.onNodeWithText("创建账号").assertExists()
        compose.onNodeWithText(error).assertDoesNotExist()
    }

    @Test
    fun failedLoginCanBeRetriedWithoutWaitingForTheNotice() {
        val server = model.getApplication<OfflineTestApp>()
        server.rejectLogin = true
        fillCredentials("returning-traveler")
        tap("登录")
        waitFor("账号或密码不正确")
        server.rejectLogin = false
        compose.onNodeWithText("登录").assertIsEnabled().performTouchInput { click() }
        waitFor("可以这样问")
        compose.onNodeWithText("账号或密码不正确").assertDoesNotExist()
    }

    @Test
    fun failedLoginNoticeExpiresWithoutChangingCredentials() {
        model.getApplication<OfflineTestApp>().rejectLogin = true
        fillCredentials("new-traveler")
        tap("登录")
        waitFor("账号或密码不正确")
        compose.mainClock.advanceTimeBy(2_200)
        compose.onNodeWithText("账号或密码不正确").assertDoesNotExist()
        compose.onNodeWithText("登录").assertIsEnabled()
        compose.onAllNodes(hasSetTextAction())[0].assertTextContains("new-traveler")
    }

    @Test
    fun registrationOnlyNeedsUsernamePasswordAndNickname() {
        compose.onNodeWithText("没有账号，去注册").performTouchInput { click() }
        val fields = compose.onAllNodes(hasSetTextAction()).assertCountEquals(3)
        fields[0].performTextInput("new-traveler")
        fields[1].performTextInput("1234567")
        fields[2].performTextInput("小满")
        val submit = compose.onNodeWithText("注册并登录")
        submit.assertIsNotEnabled()
        compose.onNodeWithText("请输入 8–128 位密码").assertIsDisplayed()
        fields[1].performTextReplacement("example-password")
        submit.assertIsEnabled().performTouchInput { click() }
        waitFor("可以这样问")
        assertEquals("小满", model.user?.nickname)
        compose.onNodeWithText("欢迎回来").assertDoesNotExist()
    }

    @Test
    fun registrationFailureKeepsTheFormAndAllowsCorrection() {
        val server = model.getApplication<OfflineTestApp>()
        server.rejectRegistration = true
        tap("没有账号，去注册")
        fillCredentials("existing-traveler")
        compose.onNodeWithText("请填写昵称").assertIsDisplayed()
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[2].performTextInput("小满")
        val submit = compose.onNodeWithText("注册并登录")
        submit.performTouchInput { click() }
        val error = "该账号已注册，请直接登录"
        waitFor(error)
        compose.onNodeWithText("创建账号").assertIsDisplayed()
        fields[2].assertTextContains("小满")
        submit.assertIsEnabled()
        server.rejectRegistration = false
        fields[0].performTextReplacement("another-traveler")
        compose.onNodeWithText(error).assertDoesNotExist()
        submit.performTouchInput { click() }
        waitFor("可以这样问")
        assertEquals("another-traveler", model.user?.username)
    }

    @Test
    fun planningRequiresLoginAndLogoutReturnsToTheForm() {
        compose.onNodeWithText("登录").assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithText("没有账号，去注册").assertIsDisplayed()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(2)
        compose.onNodeWithContentDescription("输入旅行问题").assertDoesNotExist()
        compose.onNodeWithText("首页").assertDoesNotExist()
        compose.onNodeWithText("我的行程").assertDoesNotExist()
        checkNoHomeLayers()
        snapshot("account-login")
        tap("没有账号，去注册")
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(3)
        compose.onNodeWithText("选择头像").assertDoesNotExist()
        snapshot("account-register")
        compose.onNodeWithText("注册并登录").assertIsNotEnabled()
        tap("已有账号，去登录")
        fillCredentials("account-login")
        tap("登录")
        waitFor("可以这样问")
        checkHomeLayers()
        signOutFromHome()
        checkNoHomeLayers()
        compose.onNodeWithContentDescription("输入旅行问题").assertDoesNotExist()
        compose.onNodeWithText("登录").assertIsNotEnabled()
    }

    @Test
    fun tallHomeSharesSpaceBetweenCoverAndEditableArea() {
        register("home-writing")
        compose.onNodeWithTag("travel-cover").assertHeightIsAtLeast(210.dp)
        val field = compose.onNodeWithContentDescription("输入旅行问题")
        field.assertHeightIsAtLeast(140.dp)
        checkHomeSpacing()
        val before = field.getUnclippedBoundsInRoot()
        val trip = "两个人去杭州玩三天，住在龙翔桥附近。想沿西湖散步，坐船去三潭印月，再找家地道的杭帮菜馆。每天别安排太满，总预算三千元。"
        field.performTextReplacement(trip)
        snapshot("home-writing")
        field.performTextReplacement(trip.repeat(4))
        field.assertTextContains(trip.repeat(4))
        assertEquals(before, field.getUnclippedBoundsInRoot())
        compose.onNodeWithContentDescription("发送").assertIsDisplayed().assertIsEnabled()
        checkHomeSpacing()
    }

    // 在同一扇窗口内模拟键盘伸缩，区别于小屏或切换分屏时真正改变窗口高度。
    private fun keyboard(height: Dp) {
        val pixels = with(compose.density) { height.roundToPx() }
        val bar = with(compose.density) { 24.dp.roundToPx() }
        compose.runOnIdle {
            val content = compose.activity.findViewById<ViewGroup>(android.R.id.content)
            val host = content.getChildAt(0) as ViewGroup
            val type = WindowInsetsCompat.Type.ime()
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, bar, 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bar))
                .setInsets(type, Insets.of(0, 0, 0, pixels))
                .setVisible(type, pixels > 0).build()
            ViewCompat.dispatchApplyWindowInsets(host.getChildAt(0), insets)
        }
        compose.waitForIdle()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w412dp-h915dp-xhdpi")
    fun keyboardOverlaysPromptsWithoutResizingTheHomePage() {
        register("home-keyboard")
        keyboard(0.dp)
        val cover = compose.onNodeWithTag("travel-cover")
        val input = compose.onNodeWithContentDescription("输入旅行问题")
        val send = compose.onNodeWithContentDescription("发送")
        val initialCover = cover.getUnclippedBoundsInRoot()
        val initialInput = input.getUnclippedBoundsInRoot()
        val initialSend = send.getUnclippedBoundsInRoot()
        val screen = compose.onRoot().getUnclippedBoundsInRoot()
        val backdrop = compose.onNodeWithTag("coast-backdrop")
        assertEquals(screen, backdrop.getUnclippedBoundsInRoot())
        snapshot("home-phone")
        val draft = "杭州两天怎么安排？"
        input.performTextReplacement(draft)
        keyboard(338.dp)
        assertEquals(screen, backdrop.getUnclippedBoundsInRoot())
        assertEquals(initialCover, cover.getUnclippedBoundsInRoot())
        assertEquals(initialInput, input.getUnclippedBoundsInRoot())
        assertEquals(initialSend, send.getUnclippedBoundsInRoot())

        keyboard(400.dp)
        assertEquals(screen, backdrop.getUnclippedBoundsInRoot())
        val moved = input.getUnclippedBoundsInRoot()
        val movedCover = cover.getUnclippedBoundsInRoot()
        val movedSend = send.getUnclippedBoundsInRoot()
        assertEquals(initialInput.bottom - initialInput.top, moved.bottom - moved.top)
        assertEquals(initialCover.bottom - initialCover.top, movedCover.bottom - movedCover.top)
        assertEquals(initialCover.top - movedCover.top, initialInput.top - moved.top)
        check(movedSend.bottom in (screen.bottom - 430.dp)..(screen.bottom - 400.dp))

        keyboard(0.dp)
        assertEquals(initialCover, cover.getUnclippedBoundsInRoot())
        assertEquals(initialInput, input.getUnclippedBoundsInRoot())
        input.assertTextContains(draft)
        checkHomeSpacing()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun backgroundTapHidesOnlyTheKeyboardAndKeepsTypingAvailable() {
        val controller = object : SoftwareKeyboardController {
            var hides = 0
            var shows = 0
            override fun hide() { hides++ }
            override fun show() { shows++ }
        }
        compose.runOnIdle {
            val vm = model
            compose.activity.setContent {
                CompositionLocalProvider(LocalSoftwareKeyboardController provides controller) { TravelApp(vm) }
            }
        }
        register("tap-away")
        val input = compose.onNodeWithContentDescription("输入旅行问题")
        input.performTextInput("杭州")
        keyboard(300.dp)
        val before = controller.hides
        input.performTouchInput { click() }
        compose.onNodeWithTag("travel-cover").performTouchInput { swipeUp() }
        compose.onNodeWithTag("travel-cover").performTouchInput { longClick() }
        compose.waitForIdle()
        assertEquals(before, controller.hides)
        compose.onNodeWithTag("travel-cover").performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(before + 1, controller.hides)
        keyboard(0.dp)
        input.assertIsFocused().assertTextContains("杭州")
        input.performKeyInput { pressKey(Key.A) }
        input.assertTextContains("杭州a")
        val shows = controller.shows
        input.performTouchInput { click() }
        compose.waitForIdle()
        check(controller.shows > shows)

        send("想去杭州玩四天")
        waitForTurns(1)
        input.performTextInput("两个人")
        keyboard(300.dp)
        val inChat = controller.hides
        compose.onNodeWithText("查看提示").performTouchInput { click() }
        compose.onNodeWithText("收起提示").assertExists()
        assertEquals(inChat, controller.hides)
        compose.onNodeWithText("想去杭州玩四天").performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(inChat + 1, controller.hides)
        compose.onNodeWithText("还可以顺路尝一尝当地的小吃。").performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(inChat + 2, controller.hides)
        input.assertIsFocused().assertTextContains("两个人")
    }

    @Test
    fun followUpComposerStillSitsAboveTheKeyboard() {
        register("follow-up")
        send("想去杭州玩四天")
        waitForTurns(1)
        val input = compose.onNodeWithContentDescription("输入旅行问题")
        input.performTextReplacement("两个人，预算三千")
        keyboard(320.dp)
        val keyboardTop = compose.onRoot().getUnclippedBoundsInRoot().bottom - 320.dp
        val send = compose.onNodeWithContentDescription("发送").getUnclippedBoundsInRoot()
        check(send.bottom in (keyboardTop - 30.dp)..keyboardTop)
        input.assertTextContains("两个人，预算三千")
        keyboard(0.dp)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w393dp-h495dp-xhdpi")
    fun shortViewportPrioritizesTypingAndSend() {
        register("short-screen")
        compose.onNodeWithTag("travel-cover").assertDoesNotExist()
        compose.onNodeWithContentDescription("输入旅行问题").performTextReplacement("周末去长沙玩两天")
        compose.onNodeWithContentDescription("语音输入").assertIsDisplayed()
        compose.onNodeWithContentDescription("发送").assertIsDisplayed().assertIsEnabled()
    }

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun homeDictationShowsChineseSheetAndReturnsEditableText() {
        register("coast-voice")
        snapshot("voice-home")
        val app = compose.activity.application
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val service = ComponentName(app, "SpeechTestService")
        shadowOf(app.packageManager).apply {
            addServiceIfNotPresent(service)
            addIntentFilterForService(service, IntentFilter(RecognitionService.SERVICE_INTERFACE))
        }
        button("语音输入")
        val recognizer = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
        val text = "两个人去杭州玩三天"
        val spoken = Bundle().apply {
            putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text))
        }
        compose.runOnIdle {
            recognizer.triggerOnReadyForSpeech(Bundle())
            recognizer.triggerOnPartialResults(spoken)
        }
        waitFor("正在听…")
        // 通过系统回调注入音量，截图使用实际的听写面板而非外部识别页面。
        for (value in listOf(3, 4, 1, 5, 4, 9, 6, 5, 3, 6, 8, 2, 1, 5, 4, 8, 10, 6, 4, 7, 5, 3)) {
            compose.runOnUiThread { recognizer.triggerOnRmsChanged(value.toFloat()) }
            compose.mainClock.advanceTimeBy(95)
        }
        compose.onNodeWithText(text).assertIsDisplayed()
        compose.onNodeWithContentDescription("输入旅行问题").assertTextContains("", substring = false)
        snapshot("voice", includeSheet = true)
        tap("说完了")
        compose.runOnIdle { recognizer.triggerOnResults(spoken) }
        val field = compose.onNodeWithContentDescription("输入旅行问题")
        field.assertTextContains(text)
        compose.runOnIdle { assertEquals(0, model.workspace.chats.size) }
        snapshot("dictated")
        field.performTextInputSelection(TextRange(4, 6))
        button("语音输入")
        val correction = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
        compose.runOnIdle {
            correction.triggerOnReadyForSpeech(Bundle())
            correction.triggerOnResults(Bundle().apply {
                putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf("成都"))
            })
        }
        field.assertTextContains("两个人去成都玩三天")
        field.performTextReplacement("两个人去大理玩四天")
        val trip = Trip("", "大理四天", "大理", 2, 4, visits = listOf(Visit(1, "09:00", "10:00", "喜洲古镇")))
        model.getApplication<OfflineTestApp>().answer = Reply("已安排四天。", Card.PLAN, trip)
        button("发送")
        waitForTurns(1)
        waitFor("保存行程")
        compose.runOnIdle { assertEquals(trip, model.workspace.trip) }
    }

    private fun waitForMap() {
        compose.waitUntil(8_000) {
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            compose.onAllNodesWithContentDescription("高德地图").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("高德地图").assertIsDisplayed()
    }

    private fun waitForZoom(fixture: OfflineTestApp, zoom: Int) {
        compose.mainClock.advanceTimeBy(300)
        compose.waitUntil(8_000) {
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            compose.onAllNodes(hasStateDescription("缩放级别 $zoom")).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(zoom, fixture.lastMapZoom)
    }

    @Test
    fun draftLoadsMapOnOpenAndSkipsDaysWithoutCoordinates() {
        val fixture = model.getApplication<OfflineTestApp>()
        val trip = Trip("", "长沙两日游", "长沙", 2, 2, visits = listOf(
            Visit(1, "09:00", "10:00", "湖南省博物馆", longitude = 112.99, latitude = 28.22),
            Visit(2, "09:00", "10:00", "古开福寺")
        ))
        fixture.answer = Reply("行程已安排。", Card.PLAN, trip)
        register("draft-map")
        send("长沙两日游")
        waitForTurns(1)
        assertEquals(0, fixture.mapRequests)
        tap("查看每日安排")
        waitForMap()
        val map = compose.onNodeWithContentDescription("高德地图").fetchSemanticsNode().boundsInRoot
        val pin = compose.onNodeWithContentDescription("地图：湖南省博物馆").fetchSemanticsNode().boundsInRoot
        // 只有一个有效地点时，它应位于底图中心。
        assertEquals(map.center.x, pin.center.x, 1f)
        assertEquals(map.center.y, pin.center.y, 1f)
        compose.onNodeWithContentDescription("放大地图").assertIsNotEnabled()
        compose.onNode(hasText("第2天") and isSelectable()).performClick()
        waitFor("暂无已定位地点，按时间查看安排")
        compose.onNodeWithContentDescription("高德地图").assertDoesNotExist()
        compose.onNodeWithContentDescription("缩小地图").assertDoesNotExist()
        assertEquals(1, fixture.mapRequests)
    }

    @Test
    fun savedRouteLoadsMapAutomaticallyAndAllowsRetryAfterOutage() {
        val fixture = model.getApplication<OfflineTestApp>()
        fixture.rejectMap = true
        fixture.data = Workspace(trips = listOf(Trip("trip", "大理慢游", "大理", 1, 1,
            visits = listOf(Visit(1, "09:30", "10:30", "古城", longitude = 100.16, latitude = 25.69)),
            expenses = listOf(Expense(4, "入园预约", null, 1, 1, true)))))
        register("check-map")
        tap("我的行程")
        assertEquals(0, fixture.mapRequests)
        tap("查看路线")
        waitFor("高德地图暂不可用，可继续查看下方安排")
        assertEquals(1, fixture.mapRequests)
        val stop = compose.onNode(hasText("古城") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNodeWithText("09:30–10:30").assertIsDisplayed()
        stop.performClick()
        waitFor("打开地点")
        compose.onNodeWithText("导航").assertDoesNotExist()
        compose.onNodeWithText("导入高德地图").assertDoesNotExist()
        assertEquals(1, fixture.mapRequests)
        fixture.rejectMap = false
        tap("重新加载")
        waitForMap()
        assertEquals(2, fixture.mapRequests)
    }

    private fun openMapTrip(): OfflineTestApp {
        val fixture = model.getApplication<OfflineTestApp>()
        val stop = Visit(1, "09:30", "10:30", "古城", longitude = 100.16, latitude = 25.69, poiId = "B000000001")
        val trip = Trip("saved", "大理慢游", "大理", 1, 2, revision = 7, stay = "酒店",
            visits = listOf(stop.copy(name = "第一站", latitude = 25.70), stop.copy(day = 2)))
        fixture.data = Workspace(trips = listOf(trip))
        register("map-actions")
        tap("我的行程")
        tap("查看路线")
        waitFor("导入高德地图")
        waitForMap()
        assertEquals(1, fixture.mapRequests)
        return fixture
    }

    @Test
    fun zoomButtonsReprojectMarkersAndKeepThePreviousMapOnFailure() {
        val fixture = openMapTrip()
        val fitted = checkNotNull(fixture.lastMapZoom)
        fun pinY(name: String) = compose.onNodeWithContentDescription("地图：$name")
            .fetchSemanticsNode().boundsInRoot.center.y
        fun distance() = pinY("古城") - pinY("第一站")
        val initial = distance()
        button("缩小地图")
        waitForZoom(fixture, fitted - 1)
        assertEquals(initial / 2, distance(), 2f)
        compose.onNodeWithContentDescription("还原路线视野").assertIsDisplayed()
        snapshot("route-zoom", includeSheet = true)
        fixture.rejectMap = true
        button("放大地图")
        compose.mainClock.advanceTimeBy(300)
        waitFor("加载失败，重试")
        assertEquals(initial / 2, distance(), 2f)
        fixture.rejectMap = false
        tap("加载失败，重试")
        waitForZoom(fixture, fitted)
        assertEquals(initial, distance(), 2f)
        assertEquals(4, fixture.mapRequests)
    }

    @Test
    fun zoomBurstSkipsIntermediateFetchAndTimelineCanRecoverAnOffscreenStop() {
        val fixture = openMapTrip()
        val plus = compose.onNodeWithContentDescription("放大地图")
        repeat(2) { plus.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick) }
        waitForZoom(fixture, 17)
        assertEquals(2, fixture.mapRequests)
        plus.assertIsNotEnabled()
        compose.onNodeWithContentDescription("地图：第一站").assertDoesNotExist()
        compose.onNode(hasText("第一站") and isSelectable())
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(300)
        compose.waitUntil(8_000) {
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            compose.onAllNodesWithContentDescription("地图：第一站").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(3, fixture.mapRequests)
        val map = compose.onNodeWithContentDescription("高德地图").fetchSemanticsNode().boundsInRoot
        val pin = compose.onNodeWithContentDescription("地图：第一站").fetchSemanticsNode().boundsInRoot
        assertEquals(map.center.y, pin.center.y, 1f)
        compose.onNode(hasText("第2天") and isSelectable()).performClick()
        waitForMap()
        compose.onNodeWithContentDescription("地图：古城").assertIsDisplayed()
        compose.onNodeWithContentDescription("还原路线视野").assertDoesNotExist()
    }

    @Test
    fun pinchPanAndResetUpdateTheInlineRouteWithoutOpeningAnotherPage() {
        val fixture = openMapTrip()
        val fitted = checkNotNull(fixture.lastMapZoom)
        val longitude = checkNotNull(fixture.lastMapLongitude)
        val map = compose.onNodeWithContentDescription("高德地图")
        map.performTouchInput {
            down(0, center - Offset(60f, 0f))
            down(1, center + Offset(60f, 0f))
            for (delta in 70..120 step 10) {
                updatePointerTo(0, center - Offset(delta.toFloat(), 0f))
                updatePointerTo(1, center + Offset(delta.toFloat(), 0f))
                move()
            }
            up(1)
            up(0)
        }
        waitForZoom(fixture, fitted + 1)
        assertEquals(2, fixture.mapRequests)
        map.performTouchInput { swipe(center, center + Offset(95f, 0f)) }
        compose.mainClock.advanceTimeBy(300)
        compose.waitUntil(8_000) {
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            fixture.mapRequests == 3
        }
        assertTrue(checkNotNull(fixture.lastMapLongitude) < longitude)
        button("还原路线视野")
        waitForZoom(fixture, fitted)
        assertEquals(longitude, checkNotNull(fixture.lastMapLongitude), .000001)
        compose.onNodeWithContentDescription("还原路线视野").assertDoesNotExist()
        compose.onNode(hasText("全程") and isSelectable()).assertIsSelected()
        compose.onNodeWithContentDescription("地图：第一站").assertIsDisplayed()
    }

    @Test
    fun personalMapAndNavigationRequireSeparateApprovalsAndOnlyOpenAmap() {
        val fixture = openMapTrip()
        val activity = compose.activity
        shadowOf(activity.packageManager).installPackage(PackageInfo().apply {
            packageName = AMAP_PACKAGE
            applicationInfo = ApplicationInfo().apply { packageName = AMAP_PACKAGE; enabled = true }
        })
        assertEquals(0, fixture.personalRequests)
        snapshot("map-actions", includeSheet = true)
        tap("导入高德地图")
        compose.onNodeWithText("地点名称、POI 编号和坐标", substring = true).assertIsDisplayed()
        tap("取消")
        assertEquals(0, fixture.personalRequests)
        tap("导入高德地图")
        tap("确认导入")
        compose.waitUntil(8_000) {
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            !model.busy && fixture.personalRequests == 1
        }
        val personal = shadowOf(activity).nextStartedActivity
        assertEquals(AMAP_PACKAGE, personal.`package`)
        assertEquals(TEST_PERSONAL_LINK, personal.dataString)
        compose.onNode(hasText("第2天") and isSelectable()).performClick()
        waitForMap()
        waitFor("导航")
        tap("导航")
        compose.onNodeWithText("仅将目的地「古城」的坐标", substring = true).assertIsDisplayed()
        tap("取消")
        assertEquals(0, fixture.navigationRequests)
        tap("导航")
        tap("开始导航")
        compose.waitUntil(8_000) {
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            !model.busy && fixture.navigationRequests == 1
        }
        val navigation = shadowOf(activity).nextStartedActivity
        assertEquals(AMAP_PACKAGE, navigation.`package`)
        assertEquals(TEST_NAVIGATION_LINK, navigation.dataString)
        assertEquals(1, fixture.lastVisitIndex)
        assertEquals(2, fixture.mapRequests)
    }

    @Test
    fun missingAmapRequiresExplicitWebMarkerAndNeverSendsTheTrip() {
        val fixture = openMapTrip()
        val activity = compose.activity
        tap("导入高德地图")
        tap("确认导入")
        waitFor("暂时无法打开地图")
        tap("知道了")
        assertEquals(0, fixture.personalRequests)
        assertEquals(null, shadowOf(activity).nextStartedActivity)
        compose.onAllNodesWithText("打开地点")[0].performClick()
        tap("取消")
        assertEquals(null, shadowOf(activity).nextStartedActivity)
        compose.onAllNodesWithText("打开地点")[0].performClick()
        tap("打开网页版")
        val marker = shadowOf(activity).nextStartedActivity.data
        assertEquals("https", marker?.scheme)
        assertEquals("uri.amap.com", marker?.host)
        assertEquals("/marker", marker?.path)
        assertEquals("100.16,25.7", marker?.getQueryParameter("position"))
        assertEquals("第一站", marker?.getQueryParameter("name"))
        assertEquals(0, fixture.navigationRequests)
        assertEquals(1, fixture.mapRequests)
    }

    @Test
    fun randomQuestionsOnlyPrefillAndTabsPreserveInput() {
        register("draft-trip")
        fun prompts() = compose.onAllNodes(hasTestTag("quick-prompt") and hasClickAction())
            .fetchSemanticsNodes().map { it.config[androidx.compose.ui.semantics.SemanticsProperties.Text].single().text }
        val initial = prompts()
        assertEquals(3, initial.distinct().size)
        tap("换一换")
        val next = prompts()
        assertEquals(3, next.distinct().size)
        assertEquals(emptySet<String>(), initial.intersect(next.toSet()))
        tap(next.first())
        val input = compose.onNodeWithContentDescription("输入旅行问题")
        input.assertTextContains(next.first())
        input.performTextReplacement("长沙哪里能拍夜景？")
        compose.runOnIdle { assertEquals(0, model.workspace.chats.size) }
        tap("我的行程")
        waitFor("还没有保存的行程")
        checkNoHomeLayers()
        tap("首页")
        checkHomeLayers()
        input.assertTextContains("长沙哪里能拍夜景？")
        button("历史会话")
        tap("新对话")
        waitFor("比如：两个人去大理玩五天")
        compose.onNodeWithContentDescription("发送").assertIsNotEnabled()
        input.performTextReplacement("想去杭州玩四天")
        tap("我的行程")
        tap("去问助手")
        compose.onNode(hasText("首页") and isSelectable()).assertIsSelected()
        input.assertTextContains("想去杭州玩四天")
        compose.runOnIdle { assertEquals(0, model.workspace.chats.size) }
        signOutFromHome()
    }

    /** 首次点击直接发送，天气来源仍随回答完整展示。 */
    @Test
    fun firstSendSkipsDialogAndShowsWeatherAttributionInline() {
        val server = model.getApplication<OfflineTestApp>()
        register("weather-share")
        val source = "和风天气 · 预报 · 获取于2026-12-15 08:30:00\nhttps://developer.qweather.com/attribution.html"
        server.answer = Reply("大理 2026-12-20：多云。", Card.WEATHER, source = source, weatherDay = "2026-12-20")
        compose.onNodeWithContentDescription("输入旅行问题").performTextReplacement("大理五天后天气")
        compose.onNodeWithContentDescription("发送").performClick()
        compose.onAllNodes(isDialog()).assertCountEquals(0)
        waitForTurns(1)
        compose.onNodeWithText(source).assertIsDisplayed()
        compose.onNodeWithText("查看提示").assertDoesNotExist()
    }

    /** 输入本身不发请求，键盘发送与点击按钮使用同一条发送路径。 */
    @Test
    fun firstKeyboardSendDoesNotRequireAnotherTap() {
        register("keyboard-send")
        val field = compose.onNodeWithContentDescription("输入旅行问题")
        field.performClick().performTextReplacement("长沙两日游")
        compose.runOnIdle {
            assertEquals(null, model.pending)
            assertEquals(0, model.workspace.chats.size)
        }
        field.performImeAction()
        compose.onAllNodes(isDialog()).assertCountEquals(0)
        waitForTurns(1)
        compose.runOnIdle { assertEquals("长沙两日游", model.workspace.chat?.turns?.single()?.question) }
    }

    @Test
    fun markdownRendersWhileStreamingAndAfterReopeningHistory() {
        val question = "推荐一下长沙有什么好玩的？"
        val parts = listOf(
            "长沙可以这样玩：\n\n- **岳麓", "山*",
            "*：登高看城景，山下还可以逛逛岳麓书院和湖南大学。\n" +
                "- **橘子洲**：沿江散步，傍晚看日落。\n" +
                "- **湖南博物院**：看马王堆汉墓文物，记得提前预约。\n" +
                "- **太平老街**：晚上逛老街，尝尝长沙小吃。\n\n" +
                "你计划在长沙玩几天？我可以帮你把景点串成一条路线。"
        )
        val raw = parts.joinToString("")
        val app = model.getApplication<OfflineTestApp>()
        app.answer = Reply(raw, source = "长沙攻略")
        // 保留离线服务对提问、提交及历史的处理，仅控制 SSE 何时交付最终 reply，避免依赖网络延时。
        val pipe = Pipe(4096)
        val api = app.api
        app.api = object : TravelApi by api {
            override fun stream(auth: String, body: PreviewRequest): Call<ResponseBody> {
                val call = api.stream(auth, body)
                return object : Call<ResponseBody> by call {
                    override fun execute(): Response<ResponseBody> {
                        call.execute().body()?.close()
                        return Response.success(pipe.source.buffer().asResponseBody())
                    }
                }
            }
        }
        fun checkConversation() {
            compose.onNodeWithText(question).assertIsDisplayed()
            compose.onAllNodesWithText("•").assertCountEquals(4)
            for (name in listOf("岳麓山", "橘子洲")) {
                val node = compose.onNodeWithText(name, substring = true).assertIsDisplayed().fetchSemanticsNode()
                val line = node.config[SemanticsProperties.Text].single { name in it.text }
                assertTrue("回答不应显示 Markdown 源码：${line.text}", "**" !in line.text && "- " !in line.text)
                assertTrue("景点名称应加粗：$name", line.spanStyles.any {
                    it.item.fontWeight == FontWeight.Bold && line.text.substring(it.start, it.end) == name
                })
            }
        }

        register("markdown-chat")
        pipe.sink.buffer().use { output ->
            send(question)
            var received = ""
            parts.forEachIndexed { index, part ->
                received += part
                output.writeUtf8("event: delta\ndata: ${success(mapOf("text" to part))}\n\n").flush()
                compose.waitUntil(8_000) {
                    ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
                    model.pending?.text == received
                }
                if (index == 0) compose.onNodeWithText("岳麓").assertIsDisplayed()
                if (index == 1) compose.onNodeWithText("岳麓山").assertIsDisplayed()
            }
            compose.onNodeWithContentDescription("停止回答").assertIsEnabled()
            checkConversation()
            output.writeUtf8("event: reply\ndata: ${success(Preview("p", app.answer))}\n\n")
        }
        waitForTurns(1)
        checkConversation()
        button("新对话")
        waitFor("可以这样问")
        button("历史会话")
        waitFor("最近对话")
        compose.onNode(hasText(question) and hasAnyAncestor(isDialog())).performClick()
        waitFor("查看提示")
        compose.runOnIdle { assertEquals(raw, model.workspace.chat?.last?.text) }
        checkConversation()
        snapshot("chat-markdown")
    }

    @Test
    fun markdownFormatsTravelDetailsAndOnlyLinksToWebPages() {
        register("markdown-table")
        model.getApplication<OfflineTestApp>().answer = Reply("""
            ## 长沙两日游

            1. 先去*岳麓书院*
            2. 再逛太平老街

            > 出发前请看[预约说明](https://example.org/info)，[其他方式](file:///tmp/info)。

            | 日期 | 景点 | 交通 |
            | :--- | :--- | :--- |
            | 周六 | **岳麓山** | 地铁 |
            | 周日 | 橘子洲 | 步行 |

            保留原文：`**路线**`
        """.trimIndent())
        val question = "周末去**长沙**，怎么安排？"
        send(question)
        waitForTurns(1)
        compose.onNodeWithText(question).assertIsDisplayed()
        for (text in listOf("长沙两日游", "1.", "2.", "日期", "岳麓山", "步行", "保留原文：**路线**")) {
            compose.onNodeWithText(text).assertIsDisplayed()
        }
        val first = compose.onNodeWithText("先去岳麓书院").fetchSemanticsNode().config[SemanticsProperties.Text].single()
        assertTrue(first.spanStyles.any { it.item.fontStyle == FontStyle.Italic })
        val quote = compose.onNodeWithText("出发前请看预约说明，其他方式。")
            .fetchSemanticsNode().config[SemanticsProperties.Text].single()
        val link = quote.getLinkAnnotations(0, quote.length).single()
        assertEquals("https://example.org/info", (link.item as LinkAnnotation.Url).url)
        assertEquals("预约说明", quote.text.substring(link.start, link.end))
        snapshot("chat-markdown-details")
    }

    @Test
    fun historyDrawerRestoresAndSearchesPreviousConversation() {
        register("start-fresh")
        val question = "长沙有哪些必吃的美食？"
        send(question)
        waitFor("查看提示")
        checkNoHomeLayers()
        button("新对话")
        waitFor("可以这样问")
        checkHomeLayers()
        compose.runOnIdle {
            assertEquals(null, model.workspace.chat)
            assertEquals(1, model.workspace.chats.single().turns.size)
        }
        button("历史会话")
        waitFor("最近对话")
        compose.onNodeWithText("搜索提问内容").performTextInput("必吃")
        compose.onNode(hasText(question) and hasAnyAncestor(isDialog())).performClick()
        waitFor("查看提示")
        checkNoHomeLayers()
        compose.runOnIdle { assertEquals(1, model.workspace.chat?.turns?.size) }
        signOutFromHome()
    }

}
