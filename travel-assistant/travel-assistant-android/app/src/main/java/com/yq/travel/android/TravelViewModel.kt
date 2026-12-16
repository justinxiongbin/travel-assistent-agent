package com.yq.travel.android

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yq.travel.android.api.*
import com.yq.travel.android.data.Profile
import com.yq.travel.android.data.Trip
import com.yq.travel.android.data.Turn
import com.yq.travel.android.data.Workspace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

enum class Page(val label: String) { HOME("首页"), TRIPS("我的行程"), ME("我的") }

data class Pending(val question: String, val status: String, val text: String = "",
                   val regenerate: Boolean = false)

class TravelViewModel(app: Application) : AndroidViewModel(app) {
    private val client = app as TravelApplication
    internal var session: Session? = null
        private set
    private var snapshot: Snapshot? = null
    val online get() = session != null
    var screenEpoch by mutableIntStateOf(0)
        private set
    var canRestore by mutableStateOf(false)
        private set
    var user by mutableStateOf<Profile?>(null)
        private set
    var workspace by mutableStateOf(Workspace())
        private set
    // 空对话没有持久化 ID。用临时标识隔离输入和抽屉状态，切换 Tab 时保持不变。
    private var emptyChatKey by mutableStateOf(UUID.randomUUID().toString())
    val chatScreenKey get() = workspace.currentId ?: emptyChatKey
    var loading by mutableStateOf(true)
        private set
    var busy by mutableStateOf(false)
        private set
    var notice by mutableStateOf<String?>(null)
    var page by mutableStateOf(Page.HOME)
    // 首页就是对话；仅从行程或个人中心进入时需要二级页返回栈。
    var inChat by mutableStateOf(false)
        private set
    val showingAssistant get() = user != null && (page == Page.HOME || inChat)
    var pending by mutableStateOf<Pending?>(null)
        private set
    var retry by mutableStateOf<Pending?>(null)
        private set
    val awaitingFirstQuestion get() = workspace.chat?.turns.isNullOrEmpty() && pending == null && retry == null
    val showingAssistantStart get() = showingAssistant && awaitingFirstQuestion && workspace.trip == null
    private var stream: Job? = null

    init { restore() }

    fun restore() = open {
        val token = withContext(Dispatchers.IO) { client.tokens.read() }
        if (token != null) {
            canRestore = true
            signIn(token)
        } else showUser(null)
    }

    fun login(name: String, password: String) = open {
        acceptGrant(callApi { client.api.login(Credentials(name.trim(), password)) })
    }

    fun register(name: String, password: String, nickname: String) = open {
        acceptGrant(client.api.registerAccount(Credentials(name.trim(), password), nickname))
    }

    private suspend fun acceptGrant(grant: Grant) {
        grant.user.requireRegisteredAccount()
        // 登录或注册已成功，下一步加载工作区时即使断网也可以重试，不必重新注册。
        withContext(Dispatchers.IO) { client.tokens.write(grant.token) }
        canRestore = true
        signIn(grant.token, grant.user.id)
    }

    fun logout() = open {
        val active = session
        withContext(Dispatchers.IO) { client.tokens.clear() }
        showUser(null)
        try {
            active?.logout()
        } catch (e: ApiFailure) {
            if (e.status != 401) notice = "此设备已退出，暂时无法通知服务器"
        }
    }

    private suspend fun signIn(token: String, expectedId: String? = null) {
        val remote = Session(client.api, token)
        // 在服务端确认身份并返回工作区之前，不开放规划入口。
        val latest = remote.open(expectedId)
        showUser(latest.user.profile(), latest.workspace, remote, latest)
    }

    private fun showUser(account: Profile?, data: Workspace = Workspace(), remote: Session? = null,
                         latest: Snapshot? = null) {
        session = remote
        snapshot = latest
        user = account
        workspace = data
        canRestore = false
        page = Page.HOME
        inChat = false
        retry = null
    }

    private fun openAssistant() { inChat = page != Page.HOME }

    fun goBack() {
        if (inChat) inChat = false else page = Page.HOME
    }

    private fun open(action: suspend () -> Unit) {
        if (busy) return
        notice = null
        stop()
        exclusive {
            try {
                action()
            } finally {
                loading = false
            }
        }
    }

    private fun applySnapshot(latest: Snapshot) {
        check(latest.user.id == snapshot?.user?.id) { "登录信息已更改，请重新登录" }
        snapshot = latest
        workspace = latest.workspace
    }

    private suspend fun handleFailure(error: ApiFailure) {
        val remote = session
        when {
            error.status == 401 && (remote != null || canRestore) -> {
                showUser(null)
                withContext(Dispatchers.IO) { runCatching { client.tokens.clear() } }
                notice = "登录已失效，请重新登录"
            }
            error.status == 409 && remote != null -> {
                retry = null
                try {
                    applySnapshot(remote.refresh())
                    screenEpoch++ // 丢弃旧表单，防止把旧版本的操作再次提交到新版本。
                    notice = "记录已更新，请核对最新内容后重试"
                } catch (refresh: ApiFailure) {
                    if (refresh.status == 401) handleFailure(refresh) else notice = refresh.message
                }
            }
            else -> notice = error.message
        }
    }

    private fun exclusive(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiFailure) {
                handleFailure(e)
            } catch (_: IOException) {
                notice = "操作失败，请检查存储空间后重试"
            } catch (e: IllegalArgumentException) {
                notice = e.message?.takeIf { it.length < 70 } ?: "操作未完成，原有记录已保留"
            } catch (e: IllegalStateException) {
                notice = e.message ?: "操作未完成，请重试"
            } finally {
                busy = false
            }
        }
    }

    /** 仅在服务端确认后更新当前工作区。 */
    internal fun change(edit: Edit, message: String? = null, switchToChat: Boolean = false,
                        afterSave: () -> Unit = {}) {
        if (user == null) return
        if (pending != null) {
            notice = "请先停止或等待本轮回答"
            return
        }
        exclusive {
            val previous = workspace.currentId
            applySnapshot(checkNotNull(session).execute(checkNotNull(snapshot), edit))
            if (previous != workspace.currentId || switchToChat) retry = null
            if (switchToChat) openAssistant()
            afterSave()
            if (message != null) notice = message
        }
    }

    /** 仅在用户确认本次地图操作后调用，串行处理以防重复创建。 */
    internal fun requestMapLink(trip: Trip, visitIndex: Int?, receive: (String?) -> Unit) {
        val remote = session ?: return
        if (busy || pending != null || trip.id.isBlank() || trip !in workspace.trips) return
        exclusive {
            val url = try {
                remote.confirmedMapLink(trip, visitIndex)
            } catch (error: ApiFailure) {
                if (error.status == 401 || error.status == 409) throw error
                // 链接可能带有一次性标识，不向界面暴露上游内容或异常原文。
                null
            }
            receive(url)
        }
    }

    fun newChat(tripId: String? = null) = change(Edit.Start(tripId), switchToChat = true, afterSave = {
        if (tripId == null) emptyChatKey = UUID.randomUUID().toString()
    })

    fun regenerate(turn: Turn) = send(turn.question, regenerate = true)

    /** 仅由用户主动发送、重试或重新生成触发本轮请求，不记录跨会话的授权状态。 */
    fun send(value: String, regenerate: Boolean = false) {
        val question = value.trim()
        if (user == null || question.isEmpty() || busy || pending != null) return
        val remote = session ?: return
        val base = snapshot ?: return
        val active = Pending(question, "正在整理回答", regenerate = regenerate)
        retry = null
        pending = active
        stream = viewModelScope.launch {
            try {
                val preview = remote.preview(base, active.question, active.regenerate, aiConsent = true) { status, delta ->
                    val current = pending
                    if (current != null) pending = current.copy(
                        status = status ?: current.status, text = if (delta == null) current.text else current.text + delta
                    )
                }
                ensureActive()
                pending = active.copy(text = preview.reply.text)
                exclusive {
                    try {
                        applySnapshot(remote.execute(base, Edit.Commit(preview.previewId)))
                    } catch (e: ApiFailure) {
                        retry = active.copy(status = "回答未确认，重试前请检查记录")
                        throw e
                    } finally {
                        pending = null
                    }
                }
            } catch (e: ApiFailure) {
                ensureActive()
                pending = null
                // 保留经 API 层脱敏的失败原因，提示消失后仍可区分超时、中断和业务拒绝。
                retry = active.copy(status = e.message)
                exclusive { handleFailure(e) }
            }
        }
    }

    fun stop() {
        if (busy) return
        val active = pending ?: return
        stream?.cancel()
        pending = null
        retry = active.copy(status = "已停止，本轮未保存", text = "")
    }
}
