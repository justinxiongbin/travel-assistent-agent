package com.yq.travel.agent.planning;

import io.agentscope.core.message.AssistantMessage;
import io.agentscope.core.message.ThinkingBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.message.UserMessage;
import io.agentscope.core.middleware.ModelCallInput;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ModelLogDataTest {

    /** 使用与真实模型相同的消息类型，覆盖历史工具参数、JSON 上下文和流式回复合并后的敏感数据。 */
    @Test
    void keepsBusinessValuesButDropsThinkingCredentialsAndCoordinates() {
        Model model = mock(Model.class);
        when(model.getModelName()).thenReturn("test-model");
        GenerateOptions options = GenerateOptions.builder().apiKey("不应出现的鉴权信息")
                .additionalHeaders(Map.of("Authorization", "不应出现的请求头")).build();
        UserMessage user = new UserMessage("""
                {"question":"长沙天气？\\n下一行","today":"2026-12-16","preferences":["不应出现的偏好"],
                 "candidates":[{"lng":112.333,"lat":28.111,"address":"不应出现的地址"}]}
                """);
        ToolUseBlock tool = new ToolUseBlock("call", "getWeatherForecast", Map.of(
                "city", "长沙", "date", "2026-12-17", "apiKey", "不应出现的密钥", "other", "13800138000"));
        AssistantMessage previous = new AssistantMessage(
                ThinkingBlock.builder().thinking("不应出现的内部推理").build(), tool);
        ModelCallInput input = new ModelCallInput(List.of(user, previous), List.of(), options, model);
        String request = ModelLogData.request(input, true);
        String response = ModelLogData.reply(List.of("Bearer ", "不应出现的认证头"), List.of(tool), null, true);
        assertTrue(request.contains("长沙天气？ 下一行"));
        assertTrue(request.contains("2026-12-16"));
        for (String record : List.of(request, response)) {
            assertTrue(record.contains("getWeatherForecast"));
            assertTrue(record.contains("2026-12-17"));
            assertTrue(record.contains("长沙"));
            assertFalse(record.contains("\n"));
            assertFalse(record.contains("不应出现"));
            assertFalse(record.contains("13800138000"));
            assertFalse(record.contains("112.333"));
            assertFalse(record.contains("28.111"));
        }
    }

    /** 模型返回不完整的结构化数据时，不打印损坏的 JSON、异常正文或未脱敏的碎片。 */
    @Test
    void malformedJsonAndSplitSensitiveDataDoNotLeak() {
        String broken = ModelLogData.reply(List.of("{\"accountId\":\"不应出现"), List.of(), null, true);
        assertTrue(broken.contains("已隐藏"));
        assertFalse(broken.contains("不应出现"));
        assertFalse(ModelLogData.reply(List.of("13800", "138000"), List.of(), null, true).contains("13800"));
    }
}
