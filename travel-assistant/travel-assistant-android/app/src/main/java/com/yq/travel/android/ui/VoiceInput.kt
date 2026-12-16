package com.yq.travel.android.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yq.travel.android.R
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs

@Composable
private fun rememberSpeechSession(): Dictation {
    val app = LocalContext.current.applicationContext
    return remember(app) { SpeechSession(app) }
}

/** 用户主动点击才请求权限；文字只在最终识别成功后交给当前输入框。 */
@Composable
internal fun VoiceInput(enabled: Boolean, onText: (String) -> Unit, notice: (String) -> Unit,
                        showLabel: Boolean = false, onKeyboard: () -> Unit = {},
                        session: Dictation = rememberSpeechSession()) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val focus = LocalFocusManager.current
    var insert by remember(session) { mutableStateOf(onText) }
    var state by remember(session) { mutableStateOf<SpeechState?>(null) }
    var requesting by remember { mutableStateOf(false) }
    var round by remember(session) { mutableIntStateOf(0) }

    fun close() {
        round++
        requesting = false
        if (state != null) session.cancel()
        state = null
    }

    fun begin() {
        if (!enabled || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        val id = ++round
        state = SpeechState(SpeechPhase.STARTING)
        session.start { update ->
            if (round != id) return@start
            when (update.phase) {
                SpeechPhase.RESULT -> {
                    close()
                    insert(update.text)
                }
                SpeechPhase.ERROR -> {
                    round++
                    state = update
                }
                else -> state = update
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (requesting) {
            requesting = false
            if (granted) begin() else notice("未开启麦克风权限，可在应用设置中开启，或用键盘输入")
        }
    }
    fun requestSpeech() {
        // 失焦会折叠选区。首轮点击时保留回填位置，授权返回和重试仍替换同一段文字。
        if (state == null) insert = onText
        focus.clearFocus()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED) {
            begin()
        } else {
            requesting = true
            permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    DisposableEffect(session, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) close()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            close()
        }
    }

    Row(Modifier.heightIn(min = 44.dp).widthIn(min = 44.dp)
        .press(enabled && state == null && !requesting, ::requestSpeech),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
        Glyph(R.drawable.ta_mic, 20, Pine, "语音输入")
        if (showLabel) Copy("语音输入", Modifier.clearAndSetSemantics {}, size = 14, color = Pine)
    }

    val current = state ?: return
    fun finish() {
        if (state?.phase != SpeechPhase.LISTENING) return
        state = current.copy(phase = SpeechPhase.PROCESSING)
        session.finish()
    }
    // 防止系统服务失去响应后一直占用麦克风，或在关闭后把上轮结果写入。
    LaunchedEffect(round, current.phase) {
        when (current.phase) {
            SpeechPhase.LISTENING -> { delay(60_000); finish() }
            SpeechPhase.STARTING, SpeechPhase.PROCESSING -> {
                delay(12_000)
                close()
                state = SpeechState(SpeechPhase.ERROR, "语音识别超时，请再试一次")
            }
            else -> Unit
        }
    }
    DictationSheet(current, cancel = ::close, finish = ::finish, retry = ::requestSpeech,
        keyboard = { close(); onKeyboard() })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DictationSheet(state: SpeechState, cancel: () -> Unit, finish: () -> Unit,
                           retry: () -> Unit, keyboard: () -> Unit) {
    val listening = state.phase == SpeechPhase.LISTENING
    val failed = state.phase == SpeechPhase.ERROR
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(listening) {
        if (listening) {
            seconds = 0
            while (seconds < 60) {
                delay(1000)
                seconds++
            }
        }
    }
    ModalBottomSheet(onDismissRequest = cancel,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Porcelain, scrimColor = Ink.copy(alpha = .36f),
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Glyph(R.drawable.ta_mic, 21, if (failed) Zinc else Active)
                Heading(when (state.phase) {
                    SpeechPhase.STARTING -> "正在准备…"
                    SpeechPhase.LISTENING -> "正在听…"
                    SpeechPhase.ERROR -> "语音输入未完成"
                    else -> "正在转成文字…"
                }, Modifier.weight(1f), size = 19)
                if (!failed) {
                    Metric(String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60), size = 15)
                }
            }
            Box(Modifier.fillMaxWidth().heightIn(min = 94.dp).padding(vertical = 18.dp),
                contentAlignment = Alignment.CenterStart) {
                val hint = state.text.isBlank()
                Copy(if (hint) "说说想去哪里，打算玩几天" else state.text,
                    color = if (hint || failed) Secondary else Ink, size = if (hint || failed) 16 else 20, max = 4)
            }
            if (!failed) {
                VoiceWaveform(if (listening) state.level else 0f)
                Spacer(Modifier.height(14.dp))
                Copy("识别后填入输入框，不会自动发送", Modifier.align(Alignment.CenterHorizontally),
                    size = 13, color = Zinc)
            }
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Action(if (failed) "键盘输入" else "取消", Modifier.weight(.4f).heightIn(min = 52.dp),
                    primary = false, action = if (failed) keyboard else cancel)
                Action(if (failed) "再试一次" else if (listening) "说完了" else "请稍候",
                    Modifier.weight(.6f).heightIn(min = 52.dp), enabled = failed || listening,
                    icon = if (failed) R.drawable.ta_rotate_cw else if (listening) R.drawable.ta_square else null,
                    action = if (failed) retry else finish)
            }
        }
    }
}

/** 只显示最近的实际音量采样，无输入时为一排静止的圆点。 */
@Composable
private fun VoiceWaveform(level: Float) {
    val latest by rememberUpdatedState(level)
    val samples = remember { FloatArray(22) }
    var head by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            val next = (head + 1) % samples.size
            samples[next] = latest
            head = next
            delay(75)
        }
    }
    Canvas(Modifier.fillMaxWidth().height(62.dp)) {
        val center = samples.lastIndex
        val gap = size.width / (center * 2 + 1)
        val width = minOf(4.dp.toPx(), gap * .55f)
        val y = size.height / 2
        for (index in -center..center) {
            val distance = abs(index)
            val weight = 1f - distance.toFloat() / (center + 1)
            val x = size.width / 2 + index * gap
            val sample = samples[(head - distance + samples.size) % samples.size]
            val radius = (y - width) * sample * weight + .5f
            drawLine(Active.copy(.25f + .75f * weight), Offset(x, y - radius), Offset(x, y + radius),
                strokeWidth = width, cap = StrokeCap.Round)
        }
    }
}
