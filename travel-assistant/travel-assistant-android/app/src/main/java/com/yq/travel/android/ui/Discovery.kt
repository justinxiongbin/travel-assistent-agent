package com.yq.travel.android.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yq.travel.android.R

@Composable
fun Brand() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(painterResource(R.drawable.ic_travel), null, Modifier.size(35.dp).clip(CircleShape))
        Heading(stringResource(R.string.app_name), size = 18, max = 1)
    }
}

private data class Prompt(val icon: Int, val text: String)

private val itineraryPrompts = listOf(
    Prompt(R.drawable.ta_route, "两个人去大理玩五天，预算五千"),
    Prompt(R.drawable.ta_map, "带爸妈去泉州，想轻松玩三天"),
    Prompt(R.drawable.ta_sun, "一个人去苏州玩两天，不想早起"),
    Prompt(R.drawable.ta_route, "三个人去青岛，怎么安排海边周末？")
)
private val prompts = itineraryPrompts + listOf(
    Prompt(R.drawable.ta_cloud_rain, "明天厦门适合去海边吗？"),
    Prompt(R.drawable.ta_wallet, "旅行预算要算哪些费用？"),
    Prompt(R.drawable.ta_camera, "西安有哪些适合拍照的室内景点？"),
    Prompt(R.drawable.ta_utensils, "第一次到扬州，有什么必吃的？")
)

// 每组至少有一个可以开始规划的问法，不依赖固定的推荐路线。
private fun randomPrompts(exclude: IntArray = intArrayOf()): IntArray {
    val available = prompts.indices.filterNot { it in exclude }.shuffled()
    val plan = available.first { it in itineraryPrompts.indices }
    return (listOf(plan) + available.filterNot { it == plan }.take(2)).toIntArray()
}

/** 风景在窗口底层，文字与纸飞机仍使用原生控件。 */
@Composable
private fun CoastHeading(width: Dp, height: Dp, compact: Boolean) {
    val fontScale = LocalDensity.current.fontScale
    val titleSize = when {
        compact || width < 320.dp -> 23
        width < 360.dp -> 26
        else -> 28
    }
    Box(Modifier.fillMaxWidth().height(height).testTag("travel-cover")) {
        Row(Modifier.padding(start = Gutter + 4.dp, top = if (compact) 2.dp else 16.dp, end = Gutter),
            verticalAlignment = Alignment.CenterVertically) {
            Heading("这次去哪儿？", Modifier.weight(1f, fill = false),
                size = titleSize, color = Ink, max = 1)
            if (fontScale <= 1.15f && width >= 290.dp) {
                Image(painterResource(R.drawable.ic_paper_plane), null,
                    Modifier.width(if (compact || width < 330.dp) 60.dp else 72.dp))
            }
        }
    }
}

/** 初次输入是主操作；快捷问题只是可编辑的起点。 */
@Composable
internal fun AssistantStart(fill: (String) -> Unit, composer: @Composable (Dp) -> Unit) {
    var choices by rememberSaveable { mutableStateOf(randomPrompts()) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < 540.dp
        val showCover = maxHeight >= 400.dp
        val pageWidth = maxWidth
        val top = 8.dp
        val bottom = if (compact) 10.dp else 18.dp
        val coverGap = if (compact) 10.dp else 16.dp
        val promptGap = if (compact) 12.dp else 24.dp
        val promptHeader = 44.dp
        val promptRow = (maxHeight * .075f).coerceIn(44.dp, 56.dp)
        // 先给三条提问和导航留位置，再让封面与输入框平分余下高度。
        // 小屏或大字号时保留触控区，通过纵向滚动查看剩余提问。
        val available = maxHeight - top - bottom - coverGap - promptGap - promptHeader - promptRow * choices.size
        val maxCoverHeight = ((pageWidth - Gutter * 2) / 1.5f).coerceIn(118.dp, 280.dp)
        val coverHeight = (available / 2).coerceIn(118.dp, maxCoverHeight)
        val composerHeight = if (showCover) (available - coverHeight).coerceIn(148.dp, 268.dp)
            else (maxHeight - top - bottom).coerceIn(112.dp, 148.dp)

        // 先定尺寸，再让键盘缩小可滚动的视口。只有输入框会被遮住时才上移。
        val scroll = rememberScrollState()
        val editorBottom = top + (if (showCover) coverHeight + coverGap else 0.dp) + composerHeight
        val editorBottomPx = with(LocalDensity.current) { editorBottom.roundToPx() }
        LaunchedEffect(scroll, editorBottomPx) {
            snapshotFlow { scroll.viewportSize }.collect { visible ->
                if (visible > 0) scroll.scrollTo((editorBottomPx - visible).coerceAtLeast(0))
            }
        }
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(scroll).padding(top = top, bottom = bottom)) {
            if (showCover) {
                CoastHeading(pageWidth, coverHeight, compact)
                Spacer(Modifier.height(coverGap))
            }
            composer(composerHeight)
            Spacer(Modifier.height(promptGap))
            Column(Modifier.fillMaxWidth().padding(horizontal = Gutter + 4.dp).testTag("prompt-panel")) {
                Row(Modifier.fillMaxWidth().heightIn(min = promptHeader), verticalAlignment = Alignment.CenterVertically) {
                    Copy("可以这样问", Modifier.weight(1f), size = 13, color = Zinc)
                    Link("换一换", icon = R.drawable.ta_rotate_cw, color = Zinc) { choices = randomPrompts(choices) }
                }
                key(choices) {
                    choices.forEachIndexed { index, promptIndex ->
                        val prompt = prompts[promptIndex]
                        Row(Modifier.fillMaxWidth().testTag("quick-prompt").arrive(index + 1).press { fill(prompt.text) }
                            .heightIn(min = promptRow).padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            Glyph(prompt.icon, 17, Pine)
                            Copy(prompt.text, Modifier.weight(1f), size = 15, color = Secondary)
                            Box(Modifier.graphicsLayer { scaleX = -1f }) {
                                Glyph(R.drawable.ta_arrow_up_right, 16, Zinc.copy(.8f))
                            }
                        }
                    }
                }
            }
        }
    }
}
