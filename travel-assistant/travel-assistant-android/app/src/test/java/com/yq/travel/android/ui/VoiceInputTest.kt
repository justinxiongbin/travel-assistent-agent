package com.yq.travel.android.ui

import android.Manifest
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w393dp-h852dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VoiceInputTest {
    @get:Rule val compose = createComposeRule()
    private val permissions = PermissionRegistry()
    private val session = FakeDictation()
    private val mounted = mutableStateOf(true)
    private val texts = mutableListOf<String>()
    private val notices = mutableListOf<String>()
    private val mic get() = compose.onNodeWithContentDescription("语音输入")
    private val app get() = shadowOf(RuntimeEnvironment.getApplication())

    private fun show(enabled: Boolean = true, granted: Boolean = true) {
        if (granted) app.grantPermissions(Manifest.permission.RECORD_AUDIO)
        else app.denyPermissions(Manifest.permission.RECORD_AUDIO)
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides permissions) {
                if (mounted.value) {
                    VoiceInput(enabled, onText = { texts += it }, notice = { notices += it }, session = session)
                }
            }
        }
    }

    private fun assertChinesePanel() {
        val labels = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text),
            useUnmergedTree = true).fetchSemanticsNodes().flatMap { it.config[SemanticsProperties.Text] }
        assertTrue(labels.isNotEmpty())
        labels.forEach { assertFalse(it.text, Regex("[a-zA-Z]").containsMatchIn(it.text)) }
    }

    @Test
    fun partialTranscriptIsVisibleAndOnlyTheFinalResultIsInserted() {
        show()
        assertTrue(session.rounds.isEmpty())
        mic.assertIsEnabled().performClick()
        assertNull(permissions.request)
        compose.onNodeWithText("正在听…").assertIsDisplayed()
        compose.runOnIdle { session.emit(SpeechState(SpeechPhase.LISTENING, "两个人", .65f)) }
        compose.onNodeWithText("两个人", substring = true).assertIsDisplayed()
        assertChinesePanel()
        assertTrue(texts.isEmpty())
        compose.onNodeWithText("说完了").performClick()
        compose.onAllNodes(hasText("说完了") and isEnabled()).assertCountEquals(0)
        assertEquals(1, session.finishes)
        assertTrue(texts.isEmpty())
        compose.runOnIdle { session.emit(SpeechState(SpeechPhase.RESULT, "两个人去杭州玩三天")) }
        compose.onNodeWithText("取消").assertDoesNotExist()
        mic.assertIsEnabled()
        assertEquals(listOf("两个人去杭州玩三天"), texts)
        assertTrue(notices.isEmpty())
    }

    @Test
    fun onlyRequestsMicrophoneOnTapAndDoesNotListenAfterDenial() {
        show(granted = false)
        assertNull(permissions.request)
        mic.performClick()
        assertEquals(Manifest.permission.RECORD_AUDIO, permissions.request)
        assertTrue(session.rounds.isEmpty())
        compose.runOnIdle { permissions.respond(false) }
        mic.assertIsEnabled()
        assertTrue(session.rounds.isEmpty())
        assertTrue(notices.single().contains("麦克风"))
        assertTrue(texts.isEmpty())
    }

    @Test
    fun grantingPermissionStartsListeningAndSilenceCanFinishTheUtterance() {
        show(granted = false)
        mic.performClick()
        compose.runOnIdle {
            app.grantPermissions(Manifest.permission.RECORD_AUDIO)
            permissions.respond(true)
        }
        compose.onNodeWithText("正在听…").assertIsDisplayed()
        compose.runOnIdle { session.emit(SpeechState(SpeechPhase.RESULT, "长沙下雨怎么玩？")) }
        assertEquals(0, session.finishes)
        assertEquals(listOf("长沙下雨怎么玩？"), texts)
    }

    @Test
    fun cancelledRoundCannotFillTheNextRound() {
        show()
        mic.performClick()
        compose.onNodeWithText("取消").performClick()
        mic.assertIsEnabled().performClick()
        assertEquals(2, session.rounds.size)
        assertTrue(session.cancellations > 0)
        compose.runOnIdle { session.rounds.first()(SpeechState(SpeechPhase.RESULT, "之前的提问")) }
        compose.onNodeWithText("正在听…").assertIsDisplayed()
        assertTrue(texts.isEmpty())
        compose.runOnIdle { session.emit(SpeechState(SpeechPhase.RESULT, "想去成都")) }
        assertEquals(listOf("想去成都"), texts)
        assertTrue(notices.isEmpty())
    }

    @Test
    fun failedRecognitionAllowsRetryOrReturningToKeyboardWithoutInsertingAnError() {
        show()
        mic.performClick()
        val failure = SpeechState(SpeechPhase.ERROR, "没听清，请再说一次")
        compose.runOnIdle { session.emit(failure) }
        compose.onNodeWithText(failure.text, substring = true).assertIsDisplayed()
        assertChinesePanel()
        compose.onNodeWithText("再试一次").performClick()
        compose.onNodeWithText("正在听…").assertIsDisplayed()
        assertEquals(2, session.rounds.size)
        compose.runOnIdle { session.emit(failure) }
        compose.onNodeWithText("键盘输入").performClick()
        compose.onNodeWithText("再试一次").assertDoesNotExist()
        mic.assertIsEnabled()
        assertTrue(texts.isEmpty())
    }

    @Test
    fun leavingTheScreenCancelsListeningAndIgnoresLateResults() {
        show()
        mic.performClick()
        compose.onNodeWithText("正在听…").assertIsDisplayed()
        compose.runOnIdle { mounted.value = false }
        compose.runOnIdle {
            assertTrue(session.cancellations > 0)
            session.emit(SpeechState(SpeechPhase.RESULT, "退出页面后的结果"))
        }
        assertTrue(texts.isEmpty())
    }

    @Test
    fun timeoutReleasesSessionAndDiscardsLateResult() {
        show()
        mic.performClick()
        compose.onNodeWithText("说完了").performClick()
        compose.mainClock.advanceTimeBy(13_000)
        compose.onNodeWithText("语音识别超时", substring = true).assertIsDisplayed()
        compose.runOnIdle {
            assertTrue(session.cancellations > 0)
            session.emit(SpeechState(SpeechPhase.RESULT, "已超时的识别结果"))
        }
        assertTrue(texts.isEmpty())
    }

    @Test
    fun disabledButtonDoesNotRequestPermissionOrListen() {
        show(enabled = false, granted = false)
        mic.assertIsNotEnabled()
        assertNull(permissions.request)
        assertTrue(session.rounds.isEmpty())
    }

    // 仅允许请求权限；发起任何外部识别页面都应导致测试失败。
    private class PermissionRegistry : ActivityResultRegistry(), ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry get() = this
        var request: String? = null
        private var code = 0

        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>,
                                     input: I, options: ActivityOptionsCompat?) {
            assertEquals(ActivityResultContracts.RequestPermission::class.java, contract.javaClass)
            request = input as String
            code = requestCode
        }

        fun respond(granted: Boolean) {
            check(dispatchResult(code, granted))
        }
    }

    // 故意保留旧回调以模拟取消与识别结果到达之间的竞态，不接触真实麦克风。
    private class FakeDictation : Dictation {
        val rounds = mutableListOf<(SpeechState) -> Unit>()
        var finishes = 0
        var cancellations = 0

        override fun start(onState: (SpeechState) -> Unit) {
            rounds += onState
            emit(SpeechState(SpeechPhase.LISTENING))
        }

        override fun finish() {
            finishes++
            emit(SpeechState(SpeechPhase.PROCESSING))
        }

        override fun cancel() {
            cancellations++
        }

        fun emit(state: SpeechState) = rounds.last()(state)
    }
}
