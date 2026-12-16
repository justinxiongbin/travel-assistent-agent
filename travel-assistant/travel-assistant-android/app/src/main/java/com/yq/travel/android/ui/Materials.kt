package com.yq.travel.android.ui

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.core.graphics.createBitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yq.travel.android.R
import kotlin.random.Random

// A single 96 px tile, stable across frames. No per-frame noise or CPU bitmap filtering.
private val grain by lazy {
    val rng = Random(2137)
    val bitmap = createBitmap(96, 96)
    val pixels = IntArray(96 * 96) { if (rng.nextBoolean()) 0xff000000.toInt() else 0xffffffff.toInt() }
    bitmap.setPixels(pixels, 0, 96, 0, 0, 96, 96)
    ShaderBrush(ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

fun Modifier.smoke(radius: Dp = 22.dp, overPhoto: Boolean = false): Modifier =
    clip(RoundedCornerShape(radius)).drawWithCache {
        val edge = Brush.verticalGradient(0f to Color.White.copy(.85f), .19f to Ink.copy(.07f),
            1f to Ink.copy(.10f))
        val light = Brush.linearGradient(listOf(Color.White.copy(.34f), Color.Transparent),
            end = Offset(size.width * .72f, size.height))
        val curve = CornerRadius((radius.toPx() - .5f).coerceAtLeast(0f))
        onDrawWithContent {
            drawRect(if (overPhoto) Porcelain.copy(.45f) else Porcelain)
            drawRect(light)
            drawRect(grain, alpha = .02f)
            drawContent()
            if (size.minDimension > 1) {
                drawRoundRect(edge, Offset(.5f, .5f), Size(size.width - 1, size.height - 1),
                    curve, style = Stroke(1f))
            }
        }
    }

@Composable
fun Skyline(modifier: Modifier = Modifier, shade: Boolean = true, align: Alignment = Alignment.Center,
            @DrawableRes image: Int = R.drawable.travel_horizon) {
    Box(modifier) {
        Image(painterResource(image), null, Modifier.matchParentSize(),
            contentScale = ContentScale.Crop, alignment = align)
        if (shade) {
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                0f to Paper.copy(.89f), .31f to Paper.copy(.55f), .68f to Color.Transparent
            )).background(Brush.verticalGradient(
                0f to Paper, .26f to Color.Transparent, .74f to Color.Transparent, 1f to Paper
            )))
        }
    }
}

/** 顶部全景在输入框边缘淡入页面底色，快捷提问和底栏保持素色。 */
@Composable
internal fun CoastBackdrop(modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.testTag("coast-backdrop")) {
        val panoramaHeight = minOf(maxHeight * .411f, maxWidth * 1.06f, 414.dp)
        Box(Modifier.fillMaxWidth().height(panoramaHeight)) {
            Skyline(Modifier.matchParentSize(), shade = false, image = R.drawable.travel_coast,
                align = BiasAlignment(.60f, 0f))
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to Porcelain.copy(.34f), .25f to Color.Transparent,
                .8f to Color.Transparent, .90f to Paper.copy(.28f), 1f to Paper
            )))
        }
    }
}

private val coastShape = RoundedCornerShape(24.dp)
private val editorFill = Brush.verticalGradient(listOf(Porcelain.copy(.97f), Porcelain))

internal fun Modifier.homeEditor(focused: Boolean): Modifier =
    background(editorFill, coastShape)
        .border(1.dp, if (focused) Active.copy(.7f) else Pine.copy(.22f), coastShape)

/**
 * The scene is static: paint the same crop behind the glass and blur just that
 * source layer. The edges, icons and all labels stay at native resolution.
 */
@Composable
fun PhotoGlass(
    modifier: Modifier = Modifier,
    sceneHeight: Dp,
    sceneTop: Dp,
    inset: Dp = Gutter,
    align: Alignment = Alignment.Center,
    @DrawableRes image: Int = R.drawable.travel_horizon,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier.clip(RoundedCornerShape(22.dp))) {
        BoxWithConstraints(Modifier.matchParentSize().background(Porcelain)) {
            val width = maxWidth + inset * 2
            val blur = Build.VERSION.SDK_INT >= 31
            if (blur) {
                // Extend the source layer beyond the glass instead of clipping the
                // kernel at the photograph's bottom edge.
                Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                    .offset(x = -inset, y = -sceneTop).requiredSize(width, sceneHeight + maxHeight)
                    .blur(40.dp, BlurredEdgeTreatment.Unbounded).background(Porcelain)) {
                    Skyline(Modifier.fillMaxWidth().height(sceneHeight), align = align, shade = false, image = image)
                }
                Box(Modifier.matchParentSize().background(Paper.copy(.16f)))
            } else {
                Box(Modifier.matchParentSize().background(
                    Brush.linearGradient(listOf(Color(0xFFF1E5D9), Mist))))
            }
        }
        Box(Modifier.fillMaxWidth().smoke(overPhoto = true), content = content)
    }
}
