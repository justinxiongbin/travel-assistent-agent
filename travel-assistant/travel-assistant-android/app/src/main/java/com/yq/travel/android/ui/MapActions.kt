package com.yq.travel.android.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import com.yq.travel.android.TravelViewModel
import com.yq.travel.android.data.Geo
import com.yq.travel.android.data.Trip
import kotlinx.coroutines.launch

internal const val AMAP_PACKAGE = "com.autonavi.minimap"

internal sealed interface MapAction {
    data object Import : MapAction
    data class Navigate(val visitIndex: Int) : MapAction
    data class Marker(val name: String, val point: Geo) : MapAction
}

/** 只检查目标应用，缺失时不向地图服务提交行程，也不把带令牌的链接交给第三方。 */
private fun Context.hasAmap(): Boolean = try {
    packageManager.getApplicationInfo(AMAP_PACKAGE, 0).enabled
} catch (_: PackageManager.NameNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

private fun Context.tryOpen(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

/** 网页地点只使用固定的 HTTPS 地址和用户当前选中的位置，不接收服务端跳转地址。 */
private fun markerIntent(marker: MapAction.Marker): Intent {
    val uri = "https://uri.amap.com/marker".toUri().buildUpon()
        .appendQueryParameter("position", "${marker.point.longitude},${marker.point.latitude}")
        .appendQueryParameter("name", marker.name).build()
    return Intent(Intent.ACTION_VIEW, uri)
}

/** 每次操作都单独说明共享范围；关闭详情后，即使服务稍后返回也不会拉起应用。 */
@Composable
internal fun MapActionDialogs(trip: Trip, model: TravelViewModel, action: MapAction?, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var consumed by remember(action) { mutableStateOf(false) }
    error?.let { message ->
        AlertDialog(onDismissRequest = { error = null }, containerColor = Porcelain,
            title = { Heading("暂时无法打开地图") }, text = { Copy(message, color = Secondary) },
            confirmButton = { Link("知道了", color = Active) { error = null } })
    }
    if (action == null) return
    val (title, detail, confirm) = when (action) {
        MapAction.Import -> Triple("导入高德地图？",
            "将把这份行程每天的地点名称、POI 编号和坐标发送给高德，创建个人地图。仅本次授权。", "确认导入")
        is MapAction.Navigate -> Triple("使用高德导航？",
            "仅将目的地「${trip.visits[action.visitIndex].name}」的坐标发送给高德，不发送其他站点。仅本次授权。", "开始导航")
        is MapAction.Marker -> Triple("打开地点？",
            "将通过高德地图网页打开「${action.name}」，仅发送该地点的名称和坐标，不导入行程。", "打开网页版")
    }
    ConfirmDialog(title, detail, confirm, close) {
        if (consumed || model.busy || model.pending != null) return@ConfirmDialog
        consumed = true
        if (action is MapAction.Marker) {
            if (!context.tryOpen(markerIntent(action))) error = "未找到可用的浏览器或地图应用。"
        } else if (!context.hasAmap()) {
            error = "未安装或未启用高德地图。可以点击「打开地点」使用网页版。"
        } else {
            val index = (action as? MapAction.Navigate)?.visitIndex
            model.requestMapLink(trip, index) { url ->
                scope.launch {
                    if (url == null) {
                        error = "获取高德地图链接失败，请稍后重试。"
                    } else if (!context.tryOpen(Intent(Intent.ACTION_VIEW, url.toUri()).setPackage(AMAP_PACKAGE))) {
                        error = "请检查高德地图是否可用，或点击「打开地点」使用网页版。"
                    }
                }
            }
        }
    }
}
