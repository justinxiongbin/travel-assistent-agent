package com.yq.travel.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.yq.travel.android.R
import com.yq.travel.android.TravelViewModel
import com.yq.travel.android.api.Edit
import com.yq.travel.android.data.Profile
import com.yq.travel.android.data.PREFERENCE_MAX_LENGTH
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun LoginScreen(model: TravelViewModel) {
    var register by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var nickname by rememberSaveable { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val enabled = !model.busy
    val missing = when {
        name.isBlank() -> "请填写用户名"
        register && (password.isBlank() || password.length < 8) -> "请输入 8–128 位密码"
        password.isBlank() -> "请输入密码"
        register && nickname.isBlank() -> "请填写昵称"
        else -> null
    }
    val ready = enabled && missing == null
    val submit = {
        focus.clearFocus()
        if (ready) {
            if (register) model.register(name, password, nickname)
            else model.login(name, password)
        }
    }
    val switchMode = {
        focus.clearFocus()
        model.notice = null
        register = !register
        password = ""
        nickname = ""
        visible = false
    }
    BackHandler(enabled = register) { if (enabled) switchMode() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sceneHeight = (maxHeight * (if (register) .24f else .35f)).coerceIn(158.dp, 310.dp)
        val plateTop = sceneHeight - 64.dp
        val align = BiasAlignment(.58f, .1f)
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Skyline(Modifier.fillMaxWidth().height(sceneHeight), align = align)
            Column(Modifier.fillMaxWidth().padding(horizontal = Gutter)) {
                Box(Modifier.height(plateTop).padding(top = 18.dp)) { Brand() }
                PhotoGlass(Modifier.arrive(), sceneHeight, plateTop, align = align) {
                    Column(Modifier.padding(Gutter), verticalArrangement = Arrangement.spacedBy(Gap)) {
                        Heading(if (register) "创建账号" else "欢迎回来", size = 24)
                        val notice = model.notice
                        val hint = if (register) missing ?: "注册成功后将自动登录。" else "登录后，继续规划你的下一站。"
                        Copy(notice ?: hint, Modifier.semantics { if (notice != null) liveRegion = LiveRegionMode.Polite },
                            size = 14, color = if (notice != null) Amber else Secondary)
                        OutlinedTextField(name, {
                            if (it.length <= 64) { name = it; model.notice = null }
                        }, Modifier.fillMaxWidth(),
                            singleLine = true, label = { Text("用户名") }, shape = RoundedCornerShape(18.dp),
                            leadingIcon = { Glyph(R.drawable.ta_user_round, 19, Secondary) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
                        OutlinedTextField(password, {
                            if (it.length <= 128) { password = it; model.notice = null }
                        }, Modifier.fillMaxWidth(),
                            singleLine = true, label = { Text("密码（8–128 位）") }, shape = RoundedCornerShape(18.dp),
                            leadingIcon = { Glyph(R.drawable.ta_lock, 19, Secondary) },
                            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password,
                                imeAction = if (register) ImeAction.Next else ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            trailingIcon = {
                                RoundAction(if (visible) R.drawable.ta_eye_off else R.drawable.ta_eye,
                                    if (visible) "隐藏密码" else "显示密码") { visible = !visible }
                            })
                        if (register) {
                            OutlinedTextField(nickname, {
                                if (it.length <= 64) { nickname = it; model.notice = null }
                            }, Modifier.fillMaxWidth(),
                                singleLine = true, label = { Text("昵称") }, shape = RoundedCornerShape(18.dp),
                                leadingIcon = { Glyph(R.drawable.ta_pencil, 19, Secondary) },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { submit() }))
                        }
                        Action(if (model.busy) "请稍候…" else if (register) "注册并登录" else "登录", Modifier.fillMaxWidth(),
                            enabled = ready, action = submit)
                        if (model.canRestore && enabled) {
                            Link("重试上次登录", Modifier.align(Alignment.CenterHorizontally),
                                color = Pine, action = model::restore)
                        }
                        Link(if (register) "已有账号，去登录" else "没有账号，去注册", Modifier.align(Alignment.CenterHorizontally),
                            enabled = enabled, action = switchMode)
                    }
                }
                Spacer(Modifier.height(Gutter))
            }
        }
    }
}

@Composable
fun ProfileScreen(model: TravelViewModel, user: Profile) {
    val data = model.workspace
    val preferences = data.preferences
    val canEdit = model.pending == null && !model.busy
    var editing by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<String?>(null) }
    var clearAll by remember { mutableStateOf(false) }
    var signOut by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopLine("我的")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Gutter),
            verticalArrangement = Arrangement.spacedBy(Gap)) {
            ProfileHeader(user)
            Panel(Modifier.arrive(1)) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Glyph(R.drawable.ta_fingerprint)
                    Heading("个性化记忆", Modifier.weight(1f), 16)
                    Switch(checked = data.memoryEnabled, enabled = canEdit,
                        modifier = Modifier.semantics { contentDescription = "个性化记忆" },
                        onCheckedChange = { on -> model.change(Edit.Memory(on)) },
                        colors = SwitchDefaults.colors(checkedTrackColor = Active, checkedThumbColor = Porcelain,
                            uncheckedTrackColor = Mist, uncheckedBorderColor = Line, uncheckedThumbColor = Zinc))
                }
                Copy(if (data.memoryEnabled) "规划时参考偏好，以本次要求为准。"
                    else "关闭时不自动记录或使用偏好。", color = Secondary, size = 14)
                HorizontalDivider(color = Line)
                PreferenceTags(preferences, canEdit, edit = { editing = it },
                    remove = { deleting = it }, clear = { clearAll = true })
            }
        }
        Action("退出登录",
            Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 10.dp).arrive(2),
            primary = false, icon = R.drawable.ta_log_out) { signOut = true }
    }
    editing?.let { old ->
        EditDialog(if (old.isEmpty()) "添加偏好" else "编辑偏好", old, { editing = null },
            lines = 5, maxLineLength = PREFERENCE_MAX_LENGTH, placeholder = {
                Copy("例如：\n我不喜欢爬山\n我不喜欢太紧凑的行程\n我喜欢安静一点的地方\n我的预算比较少", color = Zinc)
            }) { value ->
            if (value != old) {
                val next = data.savePreferences(value, replacing = old.ifEmpty { null })
                if (next.preferences == preferences) model.notice = "已有相同偏好，未做更改"
                else model.change(Edit.Preferences(next.preferences))
            }
        }
    }
    deleting?.let { old ->
        ConfirmDialog("删除偏好？", old, "删除", { deleting = null }) {
            val remaining = preferences - old
            model.change(Edit.Preferences(remaining))
        }
    }
    if (clearAll) {
        ConfirmDialog("清空全部偏好？", "将删除全部 ${preferences.size} 条偏好，无法恢复。已保存的行程和对话不受影响。",
            "确认清空", { clearAll = false }) {
            model.change(Edit.Preferences(emptyList()))
        }
    }
    if (signOut) ConfirmDialog("退出登录？", "重新登录后，可以继续查看已保存的行程和对话。",
        "退出", { signOut = false }, model::logout)
}

@Composable
private fun ProfileHeader(user: Profile) {
    val image by produceState<ImageBitmap?>(null, user.avatar) {
        value = withContext(Dispatchers.Default) { decodeAvatar(user.avatar) }
    }
    Box(Modifier.fillMaxWidth().arrive().smoke()) {
        Contours(Modifier.align(Alignment.CenterEnd).fillMaxWidth(.45f).height(90.dp).alpha(.55f))
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            AccountAvatar(image, "账号头像")
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Heading(user.nickname, max = 1)
                Copy("用户名：${user.username}", size = 13, color = Secondary, max = 1)
            }
        }
    }
}

@Composable
private fun PreferenceTags(preferences: List<String>, enabled: Boolean, edit: (String) -> Unit,
                           remove: (String) -> Unit, clear: () -> Unit) {
    val empty = preferences.isEmpty()
    var expanded by remember(empty) { mutableStateOf(false) }
    var managing by remember(expanded) { mutableStateOf(false) }
    BackHandler(enabled = managing) { managing = false }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (empty) {
                Copy("暂无偏好", Modifier.weight(1f), color = Zinc, size = 14)
            } else {
                Row(Modifier.weight(1f).heightIn(min = 44.dp).press { expanded = !expanded },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Copy("${preferences.size} 条偏好", Modifier.weight(1f, fill = false), color = Pine, size = 14)
                    Box(Modifier.rotate(if (expanded) -90f else 90f)) {
                        Glyph(R.drawable.ta_chevron_right, 16, Pine, if (expanded) "收起偏好" else "展开偏好")
                    }
                }
            }
            if (managing) {
                Link("清空全部偏好", color = Amber, enabled = enabled, action = clear)
            } else {
                Link("添加", Modifier.semantics { contentDescription = "添加偏好" }, color = Pine,
                    icon = R.drawable.ta_plus, enabled = enabled) { edit("") }
            }
            if (expanded) {
                VerticalDivider(Modifier.padding(horizontal = 12.dp).height(14.dp), color = Line)
                Link(if (managing) "完成" else "管理", Modifier.widthIn(min = 42.dp), color = Pine) {
                    managing = !managing
                }
            }
        }
        AnimatedVisibility(visible = expanded, enter = expandVertically(expandFrom = Alignment.Top),
            exit = shrinkVertically(shrinkTowards = Alignment.Top)) {
            val action = if (managing) "删除偏好" else "编辑偏好"
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                preferences.forEach { preference ->
                    Row(Modifier.semantics { contentDescription = "$action：$preference" }
                        .press(enabled) { if (managing) remove(preference) else edit(preference) }
                        .padding(vertical = 4.dp).background(Mist.copy(alpha = .66f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Copy(preference, Modifier.weight(1f, fill = false), size = 14, color = Pine)
                        if (managing) Glyph(R.drawable.ta_x, 15, Secondary)
                    }
                }
            }
        }
    }
}

