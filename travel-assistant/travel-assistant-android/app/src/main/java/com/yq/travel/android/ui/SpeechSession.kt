package com.yq.travel.android.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.MainThread

internal enum class SpeechPhase { STARTING, LISTENING, PROCESSING, RESULT, ERROR }

internal data class SpeechState(val phase: SpeechPhase, val text: String = "", val level: Float = 0f)

internal interface Dictation {
    @MainThread fun start(onState: (SpeechState) -> Unit)
    @MainThread fun finish()
    @MainThread fun cancel()
}

/** 每次听写只绑定一次系统识别服务，不启动外部识别页面，也不保存音频。 */
internal class SpeechSession(context: Context) : Dictation {
    private val app = context.applicationContext
    private var active: Capture? = null

    override fun start(onState: (SpeechState) -> Unit) {
        cancel()
        val capture = Capture(onState)
        active = capture
        capture.start()
    }

    override fun finish() { active?.finish() }
    override fun cancel() { active?.release(cancel = true) }

    private inner class Capture(private val onState: (SpeechState) -> Unit) : RecognitionListener {
        private var recognizer: SpeechRecognizer? = null
        private var state = SpeechState(SpeechPhase.STARTING)

        fun start() {
            onState(state)
            if (active !== this) return
            try {
                if (!SpeechRecognizer.isRecognitionAvailable(app)) {
                    complete(SpeechPhase.ERROR, "这台设备没有可用的语音识别服务，请用键盘输入")
                    return
                }
                val service = SpeechRecognizer.createSpeechRecognizer(app)
                recognizer = service
                service.setRecognitionListener(this)
                service.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                })
            } catch (_: SecurityException) {
                onError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
            } catch (_: RuntimeException) {
                onError(SpeechRecognizer.ERROR_CLIENT)
            }
        }

        fun finish() {
            if (state.phase == SpeechPhase.PROCESSING) return
            onEndOfSpeech()
            try {
                recognizer?.stopListening()
            } catch (_: RuntimeException) {
                onError(SpeechRecognizer.ERROR_CLIENT)
            }
        }

        fun release(cancel: Boolean) {
            // 先解除会话关联，避免取消或销毁时迟到的回调污染下一次听写。
            active = null
            val service = recognizer ?: return
            recognizer = null
            if (cancel) runCatching { service.cancel() }
            runCatching { service.destroy() }
        }

        private fun complete(phase: SpeechPhase, text: String) {
            if (active !== this) return
            release(cancel = false)
            onState(SpeechState(phase, text))
        }

        private fun update(next: SpeechState) {
            if (active !== this || next == state || state.phase == SpeechPhase.PROCESSING) return
            state = next
            onState(next)
        }

        override fun onReadyForSpeech(params: Bundle?) = update(state.copy(phase = SpeechPhase.LISTENING))
        override fun onBeginningOfSpeech() = update(state.copy(phase = SpeechPhase.LISTENING))
        override fun onEndOfSpeech() = update(state.copy(phase = SpeechPhase.PROCESSING, level = 0f))

        override fun onRmsChanged(rmsdB: Float) {
            if (state.phase == SpeechPhase.LISTENING && rmsdB.isFinite()) {
                update(state.copy(level = (rmsdB / 10f).coerceIn(0f, 1f)))
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults.candidate() ?: return
            update(state.copy(phase = SpeechPhase.LISTENING, text = text))
        }

        override fun onResults(results: Bundle?) {
            val text = results.candidate() ?: return onError(SpeechRecognizer.ERROR_NO_MATCH)
            complete(SpeechPhase.RESULT, text)
        }

        override fun onError(error: Int) = complete(SpeechPhase.ERROR, when (error) {
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "没听清，请再说一次"
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "网络连接不稳定，请稍后再试"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "请允许使用麦克风后再试"
            SpeechRecognizer.ERROR_AUDIO -> "麦克风暂时不可用，请稍后再试"
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                "这台设备暂不支持中文识别，请用键盘输入"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "语音服务正忙，请稍后再试"
            else -> "语音识别暂不可用，请重试或用键盘输入"
        })

        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}

private fun Bundle?.candidate(): String? = this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
    ?.firstOrNull { !it.isNullOrBlank() }?.trim()
