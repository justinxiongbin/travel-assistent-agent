package com.yq.travel.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.unit.dp
import com.yq.travel.android.ui.*
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val model: TravelViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bar = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
        setContent { TravelApp(model) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TravelApp(model: TravelViewModel) {
    MaterialTheme(colorScheme = Palette, typography = TravelTypography) {
        val snack = remember { SnackbarHostState() }
        val user = model.user
        val accessibility = LocalAccessibilityManager.current
        val message = model.notice
        LaunchedEffect(message, user == null) {
            if (message != null) {
                if (user == null) {
                    // 登录和注册共用表单内的提示行，避免底部消息遮住切换入口。
                    delay(accessibility?.calculateRecommendedTimeoutMillis(2_000L, containsText = true) ?: 2_000L)
                } else {
                    snack.showSnackbar(message, duration = SnackbarDuration.Short)
                }
                if (model.notice == message) model.notice = null
            }
        }
        val page = model.page
        val inChat = model.inChat
        // 空对话按完整窗口排版，键盘只覆盖快捷提问和底栏。其他页面照常避让键盘。
        val homeStart = user != null && model.showingAssistantStart
        val insets = if (homeStart) WindowInsets.systemBars.union(WindowInsets.displayCutout)
            else WindowInsets.safeDrawing
        BackHandler(enabled = user != null && (inChat || page != Page.HOME), onBack = model::goBack)
        Box(Modifier.fillMaxSize().background(Paper).hideKeyboardOnBackgroundTap(),
            contentAlignment = Alignment.TopCenter) {
            // 风景延伸到系统栏下方；安全边距只作用于可交互的前景。
            if (homeStart) CoastBackdrop(Modifier.matchParentSize())
            Scaffold(
                modifier = Modifier.windowInsetsPadding(insets).widthIn(max = 620.dp).fillMaxSize(),
                containerColor = Color.Transparent, contentWindowInsets = WindowInsets(0),
                snackbarHost = { SnackbarHost(snack, Modifier.imePadding()) },
                bottomBar = {
                    if (user != null && !inChat && (homeStart || !WindowInsets.isImeVisible)) {
                        SlidingRail(Page.entries.map { it.label }, page.ordinal,
                            Modifier.padding(horizontal = Gutter).padding(top = 6.dp, bottom = 10.dp),
                            icons = listOf(R.drawable.ta_compass, R.drawable.ta_map, R.drawable.ta_user_round)
                        ) { model.page = Page.entries[it] }
                    }
                }
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                    when {
                        model.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center).size(22.dp), strokeWidth = 2.dp)
                        user == null -> LoginScreen(model)
                        else -> key(user.id, model.screenEpoch) {
                            val screens = rememberSaveableStateHolder()
                            screens.SaveableStateProvider(if (model.showingAssistant) "assistant" else page.name) {
                                when {
                                    model.showingAssistant -> key(model.chatScreenKey) { ChatScreen(model) }
                                    page == Page.TRIPS -> TripsScreen(model)
                                    else -> ProfileScreen(model, user)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
