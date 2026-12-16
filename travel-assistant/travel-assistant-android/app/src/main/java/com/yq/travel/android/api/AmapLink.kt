package com.yq.travel.android.api

import com.yq.travel.android.data.Geo
import com.yq.travel.android.data.Visit

private val personalLink = Regex("amapuri://workInAmap/createWithToken\\?polymericId=mcp_[0-9a-f]{32}&from=MCP")
private const val NAVIGATION_PREFIX = "amapuri://navi?"
private val decimal = Regex("-?[0-9]+(?:\\.[0-9]+)?")
private val navigationKeys = setOf("sourceApplication", "lon", "lat", "dev", "style")

/** 严格校验原始链接。拒绝转义内容、重复参数、额外跳转和与用户选定站点不一致的坐标。 */
internal fun validAmapLink(url: String, destination: Visit?): Boolean {
    if (url.length > 512) return false
    if (destination == null) return personalLink.matches(url)
    if (!url.startsWith(NAVIGATION_PREFIX)) return false
    val point = Geo.of(destination.longitude, destination.latitude) ?: return false
    val fields = url.removePrefix(NAVIGATION_PREFIX).split('&')
    if (fields.size != navigationKeys.size) return false
    val args = fields.associate { it.substringBefore('=') to it.substringAfter('=', "") }
    if (args.keys != navigationKeys || args["sourceApplication"] != "amap_mcp" ||
        args["dev"] != "1" || args["style"] != "2") return false
    fun matches(key: String, expected: Double): Boolean {
        val raw = args.getValue(key)
        return decimal.matches(raw) && raw.toBigDecimal().compareTo(expected.toBigDecimal()) == 0
    }
    return matches("lon", point.longitude) && matches("lat", point.latitude)
}
