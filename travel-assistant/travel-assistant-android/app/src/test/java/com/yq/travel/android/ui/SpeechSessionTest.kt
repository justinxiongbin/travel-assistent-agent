package com.yq.travel.android.ui

import android.content.ComponentName
import android.content.IntentFilter
import android.os.Bundle
import android.os.Looper
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSpeechRecognizer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SpeechSessionTest {
    private val app = RuntimeEnvironment.getApplication()
    private val session = SpeechSession(app)
    private val states = mutableListOf<SpeechState>()

    @After fun close() = session.cancel()

    private fun installService() {
        val component = ComponentName(app, "SpeechTestService")
        shadowOf(app.packageManager).apply {
            addServiceIfNotPresent(component)
            addIntentFilterForService(component, IntentFilter(RecognitionService.SERVICE_INTERFACE))
        }
    }

    private fun start(): ShadowSpeechRecognizer {
        session.start { states += it }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(SpeechPhase.STARTING, states.last().phase)
        return shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
    }

    private fun results(vararg words: String) = Bundle().apply {
        putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(*words))
    }

    @Test fun recognizesInChineseWithoutOpeningAnotherActivity() {
        installService()
        val voice = start()
        val request = voice.lastRecognizerIntent
        assertNull(shadowOf(app).nextStartedActivity)
        assertEquals("zh-CN", request.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertTrue(request.getBooleanExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false))
        voice.triggerOnReadyForSpeech(Bundle())
        voice.triggerOnPartialResults(results("想去杭州"))
        voice.triggerOnRmsChanged(6f)
        assertEquals(SpeechState(SpeechPhase.LISTENING, "想去杭州", .6f), states.last())
        voice.triggerOnRmsChanged(18f)
        assertEquals(1f, states.last().level, 0f)
        voice.triggerOnRmsChanged(-2f)
        assertEquals(0f, states.last().level, 0f)
        voice.triggerOnEndOfSpeech()
        assertEquals(SpeechState(SpeechPhase.PROCESSING, "想去杭州"), states.last())
        voice.triggerOnResults(results("", " 想去杭州玩四天 ", "杭州"))
        assertEquals(SpeechState(SpeechPhase.RESULT, "想去杭州玩四天"), states.last())
        assertTrue(voice.isDestroyed)
    }

    @Test fun manualFinishWaitsForFinalWordsAndNeverFallsBackToPartialText() {
        installService()
        val voice = start()
        voice.triggerOnPartialResults(results("成都"))
        session.finish()
        session.finish()
        voice.triggerOnPartialResults(results("成都两天"))
        assertEquals(SpeechPhase.PROCESSING, states.last().phase)
        assertFalse(voice.isDestroyed)
        voice.triggerOnResults(results(" "))
        assertEquals(SpeechPhase.ERROR, states.last().phase)
        assertTrue(states.none { it.phase == SpeechPhase.RESULT })
        assertTrue(voice.isDestroyed)
    }

    @Test fun cancellationIgnoresLateCallbacksAndRetryUsesANewListener() {
        installService()
        val first = start()
        session.cancel()
        assertTrue(first.isDestroyed)
        val second = start()
        first.triggerOnResults(results("上一次的内容"))
        first.triggerOnError(SpeechRecognizer.ERROR_CLIENT)
        assertEquals(SpeechPhase.STARTING, states.last().phase)
        assertFalse(second.isDestroyed)
        second.triggerOnResults(results("北京三天"))
        assertEquals(listOf("北京三天"), states.filter { it.phase == SpeechPhase.RESULT }.map { it.text })
    }

    @Test fun missingRecognitionServiceAndNetworkErrorsNeverOpenExternalUi() {
        session.start { states += it }
        assertEquals(SpeechPhase.ERROR, states.last().phase)
        assertTrue(states.last().text.contains("键盘"))
        installService()
        val voice = start()
        voice.triggerOnError(SpeechRecognizer.ERROR_NETWORK)
        assertTrue(voice.isDestroyed)
        assertEquals(SpeechPhase.ERROR, states.last().phase)
        assertTrue(states.last().text.contains("网络"))
        assertNull(shadowOf(app).nextStartedActivity)
    }
}
