package com.yq.travel.android.ui

import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import java.util.Locale

// 使用手机的系统字族。中文界面在非中文系统上也按简体中文字形回退。
private val systemText = TextStyle(
    fontFamily = FontFamily.SansSerif, localeList = LocaleList("zh-CN"), letterSpacing = 0.sp
)

val TravelTypography = Typography(
    bodyLarge = systemText.copy(fontSize = 16.sp, lineHeight = 25.sp),
    bodyMedium = systemText.copy(fontSize = 15.sp, lineHeight = 23.sp),
    bodySmall = systemText.copy(fontSize = 13.sp, lineHeight = 19.sp),
    titleLarge = systemText.copy(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    labelLarge = systemText.copy(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun Copy(value: String, modifier: Modifier = Modifier, size: Int = 15, color: Color = Ink,
         weight: FontWeight = FontWeight.Normal, max: Int = Int.MAX_VALUE) {
    val style = when (size) {
        16 -> TravelTypography.bodyLarge
        15 -> TravelTypography.bodyMedium
        13 -> TravelTypography.bodySmall
        else -> systemText.copy(fontSize = size.sp, lineHeight = (size * 1.5f).sp)
    }
    Text(value, modifier, color = color, style = style, fontWeight = weight,
        maxLines = max, overflow = TextOverflow.Ellipsis)
}

@Composable
fun Heading(value: String, modifier: Modifier = Modifier, size: Int = 20, max: Int = 2, color: Color = Ink) {
    Text(value, modifier, color = color, style = TravelTypography.titleLarge,
        fontSize = size.sp, lineHeight = (size + 8).sp, maxLines = max, overflow = TextOverflow.Ellipsis)
}

// 只在独立的金额、时刻和计数上对齐数字，不替换正文中的数字或标点。
private val figures = systemText.copy(fontFeatureSettings = "tnum")

@Composable
fun Metric(value: String, modifier: Modifier = Modifier, size: Int = 13, color: Color = Secondary,
           weight: FontWeight = FontWeight.Normal, max: Int = 1) {
    Text(value, modifier, color = color, style = figures, fontSize = size.sp, fontWeight = weight,
        lineHeight = (size + 6).sp, maxLines = max, overflow = TextOverflow.Ellipsis)
}

fun yuan(amount: Int): String = String.format(Locale.US, "¥%,d", amount)

@Composable
fun Price(amount: Int, size: Int = 24) {
    val price = buildAnnotatedString {
        withStyle(SpanStyle(fontSize = (size * .7f).sp)) { append("¥") }
        append(yuan(amount).drop(1))
    }
    Text(price, color = Ink, style = figures, fontWeight = FontWeight.SemiBold,
        fontSize = size.sp, lineHeight = (size + 6).sp, maxLines = 1)
}
