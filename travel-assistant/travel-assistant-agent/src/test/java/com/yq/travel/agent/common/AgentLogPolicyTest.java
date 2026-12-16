package com.yq.travel.agent.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 知识库允许保留安全的相邻句子，但不降低其他模型收发日志的保护。 */
class AgentLogPolicyTest {

    @Test
    void displaysUsefulEvidenceWithoutPrivateValuesOrExtraLogLines() {
        String raw = "2026-12-16 起开放。\r\n手机号：138-0013-8000。南门入场。"
                + "定位 112.3456,28.1098，详情：https://example.invalid/?token=private。周一闭馆。";
        String safe = AgentLogPolicy.evidence(raw);
        assertTrue(safe.contains("2026-12-16 起开放。"));
        assertTrue(safe.contains("南门入场。"));
        assertTrue(safe.contains("周一闭馆。"));
        assertFalse(safe.contains("0013"));
        assertFalse(safe.contains("112.3456"));
        assertFalse(safe.contains("private"));
        assertFalse(safe.contains("\n"));
        assertEquals("[已隐藏]", AgentLogPolicy.text(raw, true));
    }

    @Test
    void protectsCredentialsAcrossSentencesAndBoundsLongFields() {
        assertEquals("[已隐藏]", AgentLogPolicy.evidence("邮箱 a@b.invalid，密钥：\n敏感值。其他信息。"));
        assertEquals("电话：[已隐藏]", AgentLogPolicy.evidence("电话：" + "1 ".repeat(5000) + "1"));
        assertTrue(AgentLogPolicy.evidence("游".repeat(8200)).endsWith("…[已截断]"));
    }
}
