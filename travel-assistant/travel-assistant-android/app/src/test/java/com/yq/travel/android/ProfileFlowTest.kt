package com.yq.travel.android

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import com.yq.travel.android.data.Workspace
import com.yq.travel.android.data.Trip
import com.yq.travel.android.ui.Gutter
import java.util.UUID
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OfflineTestApp::class, qualifiers = "zh-rCN-w393dp-h852dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProfileFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val model get() = ViewModelProvider(compose.activity)[TravelViewModel::class.java]

    @org.junit.Before fun openServer() {
        model.getApplication<OfflineTestApp>().startServer()
    }

    @After
    fun closeServer() {
        model.getApplication<OfflineTestApp>().shutdown()
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(8_000) {
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun tap(label: String) {
        waitFor(hasText(label))
        val control = compose.onNodeWithText(label)
        if (label in listOf("注册并登录", "没有账号，去注册")) {
            control.performScrollTo().assertIsDisplayed().assertIsEnabled()
            control.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        } else control.performClick()
        compose.waitForIdle()
    }

    private fun captureProfile(name: String) = compose.runOnIdle {
        val view = compose.activity.window.decorView
        val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        val file = java.io.File("build/reports/screenshots/$name.png")
        file.parentFile?.mkdirs()
        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun openNewProfile(name: String = "profile-" + UUID.randomUUID().toString().take(8)) {
        compose.waitUntil(8_000) {
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            !model.loading && !model.busy
        }
        compose.runOnIdle { if (model.user != null) model.logout() }
        tap("没有账号，去注册")
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextInput("profile-account")
        fields[1].performTextInput("example-password")
        fields[2].performTextInput(name)
        tap("注册并登录")
        waitFor(hasText("可以这样问"))

        tap("我的")
        waitFor(hasText(name))
        waitFor(hasContentDescription("账号头像"))
        compose.onNodeWithText("用户名：profile-account").assertIsDisplayed()
    }

    @Test
    fun savedTripsStayInTripsTabAndSignOutStaysAboveNavigation() {
        model.getApplication<OfflineTestApp>().data = Workspace(
            trips = listOf(Trip("profile-trip", "长沙周末漫游", "长沙", 2, 2)), memoryEnabled = true,
            preferences = listOf("我不喜欢爬山", "我不喜欢太紧凑的行程", "我喜欢安静一点的地方", "我的预算比较少"))
        openNewProfile("林小满")
        waitFor(hasText("4 条偏好"))
        compose.onNodeWithText("最近保存").assertDoesNotExist()
        compose.onNodeWithText("长沙周末漫游").assertDoesNotExist()
        compose.onNodeWithText("我不喜欢爬山").assertDoesNotExist()
        val page = compose.onRoot().getUnclippedBoundsInRoot()
        val signOut = compose.onNodeWithText("退出登录").assertIsDisplayed().assertHasClickAction()
        val button = signOut.getUnclippedBoundsInRoot()
        val navigation = compose.onNode(hasText("我的") and isSelectable()).getUnclippedBoundsInRoot()
        check(button.left == page.left + Gutter && button.right == page.right - Gutter)
        check(navigation.top - button.bottom in 8.dp..28.dp)
        captureProfile("profile-overview")
        tap("4 条偏好")
        check(signOut.getUnclippedBoundsInRoot() == button)
        check(button.top >= compose.onNodeWithText("我的预算比较少").getUnclippedBoundsInRoot().bottom)
        captureProfile("profile-preferences")
        tap("退出登录")
        tap("取消")
        compose.onNodeWithText("林小满").assertIsDisplayed()
        tap("我的行程")
        waitFor(hasText("长沙周末漫游"))
        compose.onNodeWithText("长沙周末漫游").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w320dp-h640dp-xhdpi")
    fun longPreferenceWrapsInsideOneTagOnSmallScreens() {
        openNewProfile()
        val long = "我喜欢安静一点的地方，希望每天只去一两个景点，留出时间在附近慢慢散步"
        tap("添加")
        compose.onNode(hasSetTextAction()).performTextInput(long)
        tap("保存")
        waitFor(hasText("1 条偏好"))
        tap("添加")
        compose.onNode(hasSetTextAction()).performTextInput("喜欢参观博物馆\n尽量安排公共交通\n住宿离地铁站近一点\n不喜欢爬山")
        tap("保存")
        val signOut = compose.onNodeWithText("退出登录").assertIsDisplayed()
        val button = signOut.getUnclippedBoundsInRoot()
        tap("5 条偏好")
        val last = compose.onNodeWithText("不喜欢爬山").performScrollTo().assertIsDisplayed()
        check(last.getUnclippedBoundsInRoot().bottom <= button.top)
        check(signOut.assertIsDisplayed().getUnclippedBoundsInRoot() == button)
        compose.onNodeWithText(long).performScrollTo()
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(long, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        check(layout.lineCount > 1 && !layout.hasVisualOverflow && layout.getLineEnd(layout.lineCount - 1) == long.length)
        tap(long)
        compose.onNode(hasSetTextAction()).assertTextContains(long)
        tap("取消")
    }

    @Test
    fun profilePreferencesAndEmptyHistoryAndTrips() {
        openNewProfile()
        val memory = hasContentDescription("个性化记忆") and isEnabled()
        compose.onNode(memory).assertIsOff()
        compose.onNodeWithText("暂无偏好").assertIsDisplayed()
        compose.onNodeWithText("偏好").assertDoesNotExist()
        compose.onNodeWithContentDescription("添加偏好").performClick()
        val hint = compose.onNodeWithText("我不喜欢爬山", substring = true, useUnmergedTree = true)
        hint.assertIsDisplayed()
        compose.onNodeWithText("保存").assertIsNotEnabled()
        val input = compose.onNode(hasSetTextAction())
        input.performTextInput("不喜欢早起\n" + "长".repeat(41))
        hint.assertDoesNotExist()
        compose.onNodeWithText("第 2 行超过 40 个字").assertIsDisplayed()
        compose.onNodeWithText("保存").assertIsNotEnabled()
        val preferences = listOf("我不喜欢爬山", "我不喜欢太紧凑的行程", "我喜欢安静一点的地方", "我的预算比较少")
        input.performTextReplacement(preferences.joinToString("\n") + "\n\n 我不喜欢爬山 ")
        tap("保存")
        fun assertCollapsed() {
            waitFor(hasText("4 条偏好"))
            compose.onNodeWithText("4 条偏好").assertIsDisplayed().assertHasClickAction()
            compose.onNodeWithText("添加").assertIsDisplayed()
            compose.onNodeWithText("管理").assertDoesNotExist()
            compose.onNodeWithText("清空全部偏好").assertDoesNotExist()
            preferences.forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        }
        assertCollapsed()
        compose.onNodeWithText("偏好").assertDoesNotExist()
        tap("4 条偏好")
        val header = compose.onNodeWithText("4 条偏好").getUnclippedBoundsInRoot()
        preferences.forEach {
            val tag = compose.onNodeWithText(it).assertIsDisplayed().assertHasClickAction()
            check(tag.getUnclippedBoundsInRoot().top >= header.bottom)
        }
        tap("首页")
        tap("我的")
        assertCollapsed()
        tap("4 条偏好")
        tap("管理")
        tap("4 条偏好")
        assertCollapsed()
        tap("4 条偏好")
        compose.onNodeWithText("管理").assertIsDisplayed()
        compose.onNodeWithText("清空全部偏好").assertDoesNotExist()
        compose.onAllNodesWithContentDescription("删除偏好", substring = true).assertCountEquals(0)

        // 开关只决定是否使用偏好，关闭后仍应能管理手动添加的记录。
        compose.onNode(memory).performClick()
        waitFor(memory and isOn())
        compose.onNode(memory).performClick()
        waitFor(memory and isOff())
        tap(preferences[1])
        input.assertTextContains(preferences[1]).performTextReplacement("每天只去两个景点")
        tap("保存")
        waitFor(hasText("每天只去两个景点"))
        compose.onNodeWithText(preferences[1]).assertDoesNotExist()
        tap("管理")
        compose.onAllNodesWithContentDescription("删除偏好", substring = true).assertCountEquals(4)
        tap("完成")
        compose.onNodeWithText("清空全部偏好").assertDoesNotExist()
        tap("管理")
        compose.onNodeWithContentDescription("删除偏好：${preferences[0]}").performScrollTo().performClick()
        tap("删除")
        waitFor(hasText("3 条偏好"))
        compose.onNodeWithText(preferences[0]).assertDoesNotExist()
        compose.onNodeWithText("清空全部偏好").performScrollTo().performClick()
        tap("取消")
        compose.onNodeWithText("确认清空").assertDoesNotExist()
        compose.onNodeWithText("每天只去两个景点").assertExists()
        tap("清空全部偏好")
        tap("确认清空")
        waitFor(hasText("暂无偏好"))
        compose.onNodeWithText("管理").assertDoesNotExist()
        compose.onNodeWithText("清空全部偏好").assertDoesNotExist()

        compose.onNodeWithText("对话").assertDoesNotExist()
        compose.onNodeWithText("行程").assertDoesNotExist()
        tap("首页")
        compose.onNodeWithContentDescription("历史会话").performClick()
        waitFor(hasText("还没有历史会话"))
        compose.onNodeWithContentDescription("关闭历史").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("最近对话").assertDoesNotExist()
        compose.onNode(hasText("首页") and isSelectable()).assertIsSelected()
        tap("我的行程")
        waitFor(hasText("还没有保存的行程"))
        compose.onNode(hasText("我的行程") and isSelectable()).assertIsSelected()
    }
}
