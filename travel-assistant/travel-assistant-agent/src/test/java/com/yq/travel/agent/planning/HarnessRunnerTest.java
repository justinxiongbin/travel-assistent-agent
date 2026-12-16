package com.yq.travel.agent.planning;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yq.travel.agent.AgentLogCapture;
import com.yq.travel.agent.knowledge.KnowledgeService;
import com.yq.travel.agent.weather.WeatherTools;
import com.yq.travel.entity.dto.visitor.Evidence;
import com.yq.travel.entity.dto.visitor.Workspace;
import com.yq.travel.framework.exception.VisitorException;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.tool.mcp.McpClientWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mock.env.MockEnvironment;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.net.http.HttpTimeoutException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HarnessRunnerTest {

    private final Model model = mock(Model.class);

    /**
     * 让真实 Harness 执行回环模型，保留结构化提取和中间件逻辑。
     *
     * @return 测试用运行入口
     */
    private HarnessRunner runner() {
        when(model.getModelName()).thenReturn("test-model");
        when(model.supportsNativeStructuredOutput()).thenReturn(true);
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        factory.registerSingleton("model", model);
        return new HarnessRunner(factory.getBeanProvider(Model.class));
    }

    /** 发现失败时仍能使用本地工具或正常对话，本轮结束不释放全局天气连接。 */
    @Test
    void unavailableWeatherDoesNotBlockOtherToolsOrCloseSharedClient() {
        McpClientWrapper client = mock(McpClientWrapper.class);
        when(client.initialize()).thenReturn(Mono.error(new IllegalStateException("offline")));
        WeatherTools weather = new WeatherTools(client, new ObjectMapper());
        TravelLookupTools lookup = new TravelLookupTools(weather, mock(KnowledgeService.class), null,
                new Workspace(), "你好", TravelEvents.NONE, new TravelTurn());
        when(model.stream(any(), any(), any())).thenAnswer(call -> {
            String tools = new ObjectMapper().writeValueAsString(call.getArgument(1, List.class));
            assertTrue(tools.contains("searchGuide"));
            assertFalse(tools.contains("getWeather"));
            return Flux.just(ChatResponse.builder().id("test").finishReason("stop")
                    .content(List.of(TextBlock.builder().text("你好！").build())).build());
        });
        assertEquals("你好！", runner().run("对话", Map.of(), List.of(lookup, new WeatherMcpSession(weather, lookup)), null));
        verify(client, never()).close();
    }

    /** 首次返回对象而非单价，第二次给出合法结果；验证下发的 Schema 与服务端校验一致。 */
    @Test
    void correctsObjectPriceOnceAndUsesSingleTypePrices() {
        AtomicInteger attempts = new AtomicInteger();
        AtomicReference<JsonNode> schema = new AtomicReference<>();
        when(model.stream(any(), any(), any())).thenAnswer(call -> {
            GenerateOptions options = call.getArgument(2);
            schema.set(new ObjectMapper().valueToTree(options.getResponseFormat().getJsonSchema().getSchema()));
            String room = attempts.incrementAndGet() == 1 ? "{\"amount\":300}" : "300";
            return reply(room);
        });
        ItineraryPlanner.Arrangement result;
        try (AgentLogCapture logs = new AgentLogCapture()) {
            result = runner().structured("规划", Map.of(), ItineraryPlanner.Arrangement.class, Function.identity());
            assertTrue(logs.messages().contains("第1次模型回复【行程结构化编排】"));
            assertTrue(logs.messages().contains("第2次调用模型【纠正行程结构化结果】"));
            assertTrue(logs.messages().contains("第2次模型回复【纠正行程结构化结果】"));
        }
        assertEquals(2, attempts.get());
        assertEquals(300, result.room());
        assertFalse(schema.get().path("additionalProperties").asBoolean(true));
        assertEquals(4, schema.get().path("required").size());
        assertEquals(6, schema.get().at("/properties/stops/items/required").size());
        assertEquals("integer", schema.get().at("/properties/room/type").asText());
        assertEquals(-1, schema.get().at("/properties/stops/items/properties/ticket/minimum").asInt());
        assertNull(result.stops().get(0).ticket());
        assertNull(result.traffic());
    }

    /** 即使金额为看似合法的数字字符串，也不应当作已经校验的整数。 */
    @Test
    void rejectsStringPricesWithoutImplicitCoercion() {
        when(model.stream(any(), any(), any())).thenReturn(reply("\"300\""));
        VisitorException error = assertThrows(VisitorException.class, () -> runner().structured(
                "规划", Map.of(), ItineraryPlanner.Arrangement.class, Function.identity()));
        assertEquals(502, error.status());
    }

    /** 模型传输超时不触发第二次计费请求，错误不得包含上游细节。 */
    @Test
    void distinguishesModelTimeoutFromProviderFailure() {
        AtomicInteger attempts = new AtomicInteger();
        when(model.stream(any(), any(), any())).thenAnswer(call -> {
            attempts.incrementAndGet();
            return Flux.error(new HttpTimeoutException("secret"));
        });
        try (AgentLogCapture logs = new AgentLogCapture()) {
            VisitorException error = assertThrows(VisitorException.class,
                    () -> runner().run("规划", Map.of(), List.of(), null));
            assertEquals(1, attempts.get());
            assertEquals(504, error.status());
            assertTrue(error.getMessage().contains("超时"));
            assertFalse(error.getMessage().contains("secret"));
            String messages = logs.messages();
            assertTrue(messages.contains("第1次调用模型【识别用户意图】"));
            assertTrue(messages.contains("第1次模型回复【识别用户意图】：调用失败"));
            assertTrue(messages.contains("超时"));
            assertTrue(messages.contains("HttpTimeoutException"));
            assertTrue(messages.matches("(?s).*耗时[0-9]+ms.*"));
            assertFalse(messages.contains("secret"));
            assertFalse(messages.contains("round="));
        }
    }

    /** 模型持续选择非终结工具时，框架的额外总结请求被拦截，日志仅统计实际发给模型的请求。 */
    @Test
    void rejectedSummaryIsNotCountedAsASeventhModelCall() {
        AtomicInteger attempts = new AtomicInteger();
        when(model.stream(any(), any(), any())).thenAnswer(call -> {
            String id = "guide-" + attempts.incrementAndGet();
            return Flux.just(ChatResponse.builder().id(id).finishReason("tool_calls")
                    .content(List.of(new ToolUseBlock(id, "searchGuide", Map.of("city", "长沙")))).build());
        });
        TravelTurn turn = new TravelTurn();
        TravelLookupTools tools = new TravelLookupTools(null, mock(KnowledgeService.class), null,
                new Workspace(), "长沙攻略", TravelEvents.NONE, turn);
        try (AgentLogCapture logs = new AgentLogCapture()) {
            assertThrows(VisitorException.class, () -> runner().run("查攻略", Map.of(), List.of(tools), null, turn));
            assertEquals(6, attempts.get());
            assertTrue(logs.messages().contains("已阻止第7轮请求"));
            assertTrue(logs.messages().contains("调用模型6轮"));
            assertTrue(logs.messages().contains("第6次模型回复【攻略检索未命中】"));
            assertFalse(logs.messages().contains("第7次调用模型"));
            assertFalse(logs.messages().contains("带RAG知识"));
        }
    }

    /** 第二轮必须收到完整证据，日志只遮蔽敏感片段，保留正文、标题、定位和实际检索类型。 */
    @Test
    void distinguishesVerifiedGuideFromIndexedFaq() {
        KnowledgeService knowledge = mock(KnowledgeService.class);
        HarnessRunner harness = runner();
        MockEnvironment dev = new MockEnvironment().withProperty("travel.agent.model-log.details", "true");
        dev.setActiveProfiles("dev");
        harness.configureModelLogging(dev);
        for (boolean faq : List.of(false, true)) {
            TravelTurn turn = new TravelTurn();
            TravelLookupTools lookup = new TravelLookupTools(null, knowledge, null,
                    new Workspace(), "长沙攻略", TravelEvents.NONE, turn);
            String content = "参观请提前预约。\n咨询电话：13800138000";
            String title = faq ? "常见问答 · 馆方公告" : "馆方公告.md · 第2段";
            String source = title + " · https://guide.example.invalid/article?api_key=fixture-private";
            when(knowledge.retrieve("长沙攻略", "长沙")).thenReturn(new Evidence(content, source, faq));
            AtomicInteger round = new AtomicInteger();
            doAnswer(call -> {
                if (round.incrementAndGet() == 1) {
                    return Flux.just(ChatResponse.builder().id("first").finishReason("tool_calls")
                            .content(List.of(new ToolUseBlock("guide", "searchGuide", Map.of("city", "长沙")))).build());
                }
                List<Msg> messages = call.getArgument(0);
                ToolResultBlock result = messages.get(messages.size() - 1).getFirstContentBlock(ToolResultBlock.class);
                String raw = ((TextBlock) result.getOutput().get(0)).getText();
                assertTrue(raw.contains("参观请提前预约。") && raw.contains("13800138000"));
                assertTrue(raw.contains(source));
                return Flux.just(ChatResponse.builder().id("second").finishReason("stop")
                        .content(List.of(TextBlock.builder().text("建议提前预约。").build())).build());
            }).when(model).stream(any(), any(), any());
            try (AgentLogCapture logs = new AgentLogCapture()) {
                harness.run("查攻略", Map.of("question", "长沙攻略"), List.of(lookup), null, turn);
                String purpose = faq ? "带FAQ知识" : "带RAG知识";
                String output = logs.messages();
                assertTrue(output.contains("第1次模型回复【识别用户意图】"));
                assertTrue(output.lines().anyMatch(line -> line.contains("第2次调用模型【" + purpose + "】")
                        && line.contains("参观请提前预约。") && line.contains("\"source\":\"" + title)
                        && line.contains("\"contentLength\":" + content.codePointCount(0, content.length()))));
                assertFalse(output.contains("13800138000"));
                assertFalse(output.contains("guide.example.invalid"));
                assertFalse(output.contains("fixture-private"));
                assertTrue(output.contains("第2次模型回复【" + purpose + "】"));
                assertEquals(2, round.get());
            }
        }
    }

    /** dev 与 prod 同时激活、关闭问题日志或关闭明细时，模型收发两端都不能还原对话。 */
    @Test
    void protectsModelContentOutsideDebugMode() {
        HarnessRunner harness = runner();
        when(model.stream(any(), any(), any())).thenAnswer(call -> Flux.just(ChatResponse.builder()
                .id("test").finishReason("stop").content(List.of(TextBlock.builder().text("答复样本").build())).build()));
        for (String reason : List.of("prod", "question", "details")) {
            MockEnvironment env = new MockEnvironment()
                    .withProperty("travel.agent.model-log.details", String.valueOf(!reason.equals("details")))
                    .withProperty("travel.api.log-question", String.valueOf(!reason.equals("question")));
            env.setActiveProfiles("dev", reason);
            harness.configureModelLogging(env);
            try (AgentLogCapture logs = new AgentLogCapture()) {
                assertEquals("答复样本", harness.run("系统样本", Map.of("question", "提问样本"), List.of(), null));
                assertTrue(logs.messages().contains("第1次模型回复【识别用户意图】"));
                assertFalse(logs.messages().contains("样本"));
            }
        }
    }

    /**
     * 生成仅改变住宿单价类型的模型响应。
     *
     * @param room 测试用 JSON 字面量
     * @return AgentScope 响应事件
     */
    private Flux<ChatResponse> reply(String room) {
        String json = """
                {"stops":[{"day":1,"index":0,"start":"09:00","end":"10:00","reason":"参观","ticket":-1}],
                 "room":%s,"meal":80,"traffic":-1}
                """.formatted(room);
        return Flux.just(ChatResponse.builder().id("test").finishReason("stop")
                .content(List.of(TextBlock.builder().text(json).build())).build());
    }

}
