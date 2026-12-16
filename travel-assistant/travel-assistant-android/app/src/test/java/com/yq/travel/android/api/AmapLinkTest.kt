package com.yq.travel.android.api

import com.yq.travel.android.data.Visit
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

internal const val TEST_PERSONAL_LINK =
    "amapuri://workInAmap/createWithToken?polymericId=mcp_0123456789abcdef0123456789abcdef&from=MCP"
internal const val TEST_NAVIGATION_LINK =
    "amapuri://navi?sourceApplication=amap_mcp&lon=100.1600&lat=25.69&dev=1&style=2"

class AmapLinkTest {
    private val visit = Visit(2, "10:00", "12:00", "古城", longitude = 100.16, latitude = 25.69, poiId = "B000000001")

    @Test fun personalMapRequiresTheOfficialSchemeActionTokenAndSource() {
        val link = TEST_PERSONAL_LINK
        assertTrue(validAmapLink(link, null))
        assertFalse(validAmapLink(link, visit))
        for (invalid in listOf(link.replace("amapuri:", "https:"), link.replace("workInAmap", "workInAmap.example"),
            link.replace("mcp_", ""), link.replace("mcp_", "mcp_0"), link.replace("from=MCP", "from=other"),
            "$link#extra", "$link&url=https://example.invalid", " $link", "$link\n", TEST_NAVIGATION_LINK)) {
            assertFalse(validAmapLink(invalid, null))
        }
    }

    @Test fun navigationAcceptsOnlyTheSelectedPointAndKnownParameters() {
        val link = TEST_NAVIGATION_LINK
        assertTrue(validAmapLink(link, visit))
        assertTrue(validAmapLink(link.replace("dev=1&style=2", "style=2&dev=1"), visit))
        for (invalid in listOf(link.replace("navi?", "navi@evil?"), link.replace("amap_mcp", "other"),
            link.replace("100.1600", "100.16000000000000001"), link.replace("100.1600", "100.16e0"),
            link.replace("25.69", "25.68"), link.replace("dev=1", "dev=0"), link.replace("style=2", "dev=1"),
            link.replace("25.69", "25.69%26lat%3D25.50"), "$link#fragment", "$link&lat=25.69",
            "$link&target=evil", "intent://navi", TEST_PERSONAL_LINK)) {
            assertFalse(validAmapLink(invalid, visit))
        }
    }
}
