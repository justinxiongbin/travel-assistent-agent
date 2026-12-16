package com.yq.travel.android.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yq.travel.android.R
import com.yq.travel.android.TravelViewModel
import com.yq.travel.android.api.Edit
import com.yq.travel.android.data.Chat

@Composable
internal fun HistorySheet(chats: List<Chat>, model: TravelViewModel, close: () -> Unit) {
    var remove by remember { mutableStateOf<Chat?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(chats, query) {
        val term = query.trim()
        chats.mapNotNull { chat ->
            chat.turns.firstOrNull { it.question.contains(term, ignoreCase = true) }?.let { chat to it.question }
        }
    }
    val tripNames = remember(model.workspace.trips) { model.workspace.trips.associate { it.id to it.name } }
    val reveal = remember { Animatable(0f) }
    var onClosed by remember { mutableStateOf<(() -> Unit)?>(null) }
    val ready = model.pending == null && !model.busy
    fun dismiss(next: () -> Unit = {}) {
        if (onClosed == null) onClosed = next
    }
    // 先收起历史，再切换页面，避免返回时恢复出一个打开的抽屉。
    LaunchedEffect(onClosed) {
        val next = onClosed
        if (next == null) reveal.animateTo(1f, tween(300, easing = Ease))
        else {
            reveal.animateTo(0f, tween(200, easing = Ease))
            close()
            next()
        }
    }

    Dialog(onDismissRequest = { dismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Row(Modifier.fillMaxSize().hideKeyboardOnBackgroundTap()) {
            Column(Modifier.widthIn(max = 440.dp).fillMaxWidth(.87f).fillMaxHeight()
                .graphicsLayer { translationX = (reveal.value - 1f) * size.width }
                .background(Porcelain, RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp))
                .safeDrawingPadding()) {
                TopLine("最近对话") { RoundAction(R.drawable.ta_x, "关闭历史") { dismiss() } }
                Action("新对话", Modifier.padding(horizontal = Gutter).fillMaxWidth(),
                    icon = R.drawable.ta_plus, enabled = ready) { dismiss { model.newChat() } }
                if (chats.isNotEmpty()) {
                    OutlinedTextField(query, { query = it },
                        Modifier.padding(horizontal = Gutter).padding(top = 12.dp).fillMaxWidth(),
                        label = { Text("搜索提问内容") }, singleLine = true, shape = RoundedCornerShape(16.dp))
                }
                LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(Gap),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (matches.isEmpty()) item {
                        Copy(if (chats.isEmpty()) "还没有历史会话" else "没有找到相关问题",
                            Modifier.padding(horizontal = 4.dp), color = Secondary)
                    }
                    items(matches, key = { it.first.id }) { (chat, question) ->
                        val current = chat.id == model.workspace.currentId
                        val trip = chat.draft?.let { "草稿 · ${it.name}" }
                            ?: chat.tripId?.let(tripNames::get)?.let { "行程 · $it" }
                        Row(Modifier.fillMaxWidth().heightIn(min = 68.dp)
                            .background(if (current) Mist else Porcelain, RoundedCornerShape(16.dp))
                            .semantics { selected = current }
                            .press(ready) { dismiss { model.change(Edit.SelectChat(chat.id), switchToChat = true) } }
                            .padding(start = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Glyph(if (trip == null) R.drawable.ta_history else R.drawable.ta_route,
                                17, if (current) Active else Secondary)
                            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                                Copy(question, max = 2)
                                Copy(listOfNotNull(trip, "${chat.turns.size} 个问题").joinToString(" · "),
                                    size = 13, color = Secondary, max = 1)
                            }
                            RoundAction(R.drawable.ta_trash, "删除会话", ready, diameter = 32) { remove = chat }
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f).fillMaxHeight().clickable(onClickLabel = "收起对话列表") { dismiss() })
        }
    }
    remove?.let { chat ->
        ConfirmDialog("删除这段对话？", "未保存的草稿也会删除，已保存的行程不受影响。",
            "删除", { remove = null }) { model.change(Edit.DeleteChat(chat.id)) }
    }
}
