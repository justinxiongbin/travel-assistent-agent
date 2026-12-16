package com.yq.travel.mcp;

import com.yq.travel.mcp.security.McpOriginFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 强制使用空 API Host，验证协议及服务降级，不访问外部天气服务。 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = "travel.mcp.qweather.host=")
class McpProtocolTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private McpOriginFilter originFilter;

    @Autowired
    private JsonMapper json;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(originFilter).build();
    }

    private static MockHttpServletRequestBuilder request(String body) {
        return post("/mcp").contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM).content(body);
    }

    private JsonNode rpc(String body) throws Exception {
        byte[] response = mvc.perform(request(body))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().doesNotExist("Mcp-Session-Id"))
                .andReturn().getResponse().getContentAsByteArray();
        return json.readTree(response);
    }

    private JsonNode call(String tool, String arguments) throws Exception {
        return rpc("""
                {"jsonrpc":"2.0","id":"weather-1","method":"tools/call",
                    "params":{"name":"%s","arguments":%s}}
                """.formatted(tool, arguments));
    }

    /**
     * 核对实况、单日及连续预报工具的参数约束和只读声明。
     *
     * @throws Exception 本地协议请求执行失败
     */
    @Test
    void initializesAndDiscoversWeatherTools() throws Exception {
        JsonNode init = rpc("""
                {"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26",
                    "capabilities":{},"clientInfo":{"name":"travel-assistant-api","version":"1"}}}
                """);
        assertThat(init.get("id").asInt()).isOne();
        assertThat(init.at("/result/protocolVersion").asString()).isEqualTo("2025-03-26");
        assertThat(init.at("/result/capabilities/tools").isObject()).isTrue();
        mvc.perform(request("""
                {"jsonrpc":"2.0","method":"notifications/initialized"}
                """)).andExpect(status().isAccepted()).andExpect(content().string(""));
        JsonNode tools = rpc("""
                {"jsonrpc":"2.0","id":"list","method":"tools/list"}
                """).at("/result/tools");
        assertThat(tools.size()).isEqualTo(3);
        assertThat(tools.at("/0/name").asString()).isEqualTo("getWeather");
        assertThat(tools.at("/1/name").asString()).isEqualTo("getWeatherForecast");
        assertThat(tools.at("/1/inputSchema/required/0").asString()).isEqualTo("city");
        assertThat(tools.at("/1/inputSchema/required/1").asString()).isEqualTo("date");
        assertThat(tools.at("/0/inputSchema/required").size()).isOne();
        assertThat(tools.at("/0/inputSchema/properties/date/format").asString()).isEqualTo("date");
        assertThat(tools.at("/0/annotations/readOnlyHint").asBoolean()).isTrue();
        assertThat(tools.at("/2/name").asString()).isEqualTo("getWeatherForecastRange");
        assertThat(tools.at("/2/annotations/readOnlyHint").asBoolean()).isTrue();
        assertThat(tools.at("/2/inputSchema/required").size()).isEqualTo(3);
        assertThat(tools.at("/2/inputSchema/required/2").asString()).isEqualTo("days");
        assertThat(tools.at("/2/inputSchema/properties/days/type").asString()).isEqualTo("integer");
    }

    /**
     * 无授权配置时完整保留十日日期和不可用标识，不伪造晴雨或时间。
     *
     * @throws Exception 本地协议请求执行失败
     */
    @Test
    void unconfiguredRangeKeepsEveryRequestedDay() throws Exception {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        JsonNode result = call("getWeatherForecastRange", """
                {"city":"长沙","date":"%s","days":10}
                """.formatted(today));
        assertThat(result.at("/result/isError").asBoolean()).isFalse();
        JsonNode daily = json.readTree(result.at("/result/content/0/text").asString()).path("daily");
        assertThat(daily.size()).isEqualTo(10);
        for (int i = 0; i < daily.size(); i++) {
            JsonNode report = daily.get(i);
            assertThat(report.path("date").asString()).isEqualTo(today.plusDays(i).toString());
            assertThat(report.path("forecast").asString()).isEqualTo("UNAVAILABLE");
            assertThat(report.path("simulated").asBoolean()).isFalse();
            assertThat(report.path("rainy").isNull()).isTrue();
            assertThat(report.path("reportedAt").isNull()).isTrue();
        }
    }

    /**
     * 日期、天数和白名单按工具独立校验，错误区间不能截断后继续查询。
     *
     * @param output 本次工具请求的日志
     * @throws Exception 本地协议请求执行失败
     */
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void rejectsInvalidRangesBeforeWeatherLookup(CapturedOutput output) throws Exception {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        String start = "{\"city\":\"长沙\",\"date\":\"" + today + "\"";
        for (String invalid : List.of(start + "}", "{\"city\":\"长沙\",\"days\":7}",
                start + ",\"days\":0}", start + ",\"days\":-1}", start + ",\"days\":11}",
                start + ",\"days\":1.5}", start + ",\"days\":\"7\"}", start + ",\"days\":7,\"extra\":1}",
                "{\"city\":\"长沙\",\"date\":\"" + today.minusDays(1) + "\",\"days\":2}",
                "{\"city\":\"长沙\",\"date\":\"" + today.plusDays(9) + "\",\"days\":2}")) {
            assertToolError(call("getWeatherForecastRange", invalid));
        }
        assertToolError(call("getWeatherForecast", start + ",\"days\":1}"));
        assertThat(output.getAll()).contains("未调用本地天气服务")
                .doesNotContain("调用本地天气服务查询", "天气公报缓存", "长沙");
    }

    @Test
    void missingKeyDoesNotReturnSimulatedWeather() throws Exception {
        JsonNode reply = call("getWeather", """
                {"city":"大理"}
                """);
        assertThat(reply.get("id").asString()).isEqualTo("weather-1");
        assertThat(reply.at("/result/content/0/type").asString()).isEqualTo("text");
        JsonNode weather = json.readTree(reply.at("/result/content/0/text").asString());
        assertThat(weather.size()).isEqualTo(8);
        assertThat(weather.get("city").asString()).isEqualTo("大理");
        assertThat(weather.get("date").asString()).isEqualTo(LocalDate.now(ZoneId.of("Asia/Shanghai")).toString());
        assertThat(weather.get("forecast").asString()).isEqualTo("UNAVAILABLE");
        assertThat(weather.get("simulated").asBoolean()).isFalse();
        assertThat(weather.get("source").asString()).isEqualTo("和风天气");
        assertThat(weather.get("description").asString()).contains("尚未配置");
        assertThat(weather.get("rainy").isNull()).isTrue();
        assertThat(weather.get("reportedAt").isNull()).isTrue();
    }

    /**
     * 预报超范围时直接返回不可用，不请求本地天气服务，也不能改查当前实况。
     *
     * @param output 本次请求的实际控制台日志
     * @throws Exception 本地请求执行失败
     */
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void undatedForecastIsInvalidAndOutOfRangeNeverUsesCurrentWeather(CapturedOutput output) throws Exception {
        assertToolError(call("getWeatherForecast", "{\"city\":\"武汉\"}"));
        LocalDate date = LocalDate.now(ZoneId.of("Asia/Shanghai")).plusDays(10);
        String args = "{\"city\":\"武汉\",\"date\":\"" + date + "\"}";
        assertToolError(call("getWeather", args));
        JsonNode weather = json.readTree(call("getWeatherForecast", args).at("/result/content/0/text").asString());
        assertThat(weather.path("forecast").asString()).isEqualTo("UNAVAILABLE");
        assertThat(weather.path("date").asString()).isEqualTo(date.toString());
        assertThat(weather.path("source").asString()).isEqualTo("和风天气");
        assertThat(weather.path("description").asString()).isEqualTo("不在可查询的近期预报范围内");
        assertThat(weather.path("rainy").isNull()).isTrue();
        assertThat(weather.path("reportedAt").isNull()).isTrue();
        assertThat(output.getAll()).contains("远程调用天气工具 getWeatherForecast（tools/call）",
                        "核对实况日期，实况仅支持北京时间当天", "预报日期超出北京时间", "未调用本地天气服务")
                .doesNotContain("武汉", "本地天气服务完成", "调用本地天气服务查询预报", date.toString());
    }

    @Test
    void rejectsMalformedArgumentsAndUnknownNamesWithoutLeakingInputs() throws Exception {
        for (String invalid : List.of("{}", "{\"city\":1}", "{\"city\":\" \"}",
                "{\"city\":\"长沙\",\"date\":\"2026-02-29\"}", "{\"city\":\"长沙\",\"date\":\"明天\"}",
                "{\"city\":\"长沙\",\"date\":\"0000-01-01\"}",
                "{\"city\":\"" + "城".repeat(41) + "\"}",
                "{\"city\":\"长沙\",\"extra\":\"ignored\"}")) {
            assertToolError(call("getWeather", invalid));
        }
        JsonNode reply = call("unknown-tool", "{}");
        assertThat(reply.at("/error/code").asInt()).isEqualTo(-32602);
        assertThat(reply.at("/error/message").asString()).doesNotContain("unknown-tool");
    }

    private void assertToolError(JsonNode reply) {
        assertThat(reply.at("/result/isError").asBoolean()).as(reply.toString()).isTrue();
        assertThat(reply.at("/result/content/0/text").asString()).isNotBlank();
        assertThat(reply.has("error")).isFalse();
    }

    @Test
    void rejectsMalformedEnvelopesBeforeToolBinding() throws Exception {
        for (String arguments : List.of("[]", "null", "{\"city\":\"长沙\",\"date\":null}")) {
            mvc.perform(request("""
                    {"jsonrpc":"2.0","id":7,"method":"tools/call","params":{"name":"getWeather","arguments":%s}}
                    """.formatted(arguments))).andExpect(status().isBadRequest());
        }
        mvc.perform(request(" ".repeat(16385))).andExpect(status().is(413));
        mvc.perform(request("{}").contentType(MediaType.TEXT_PLAIN)).andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void acceptsSingleMessagesAndRejectsBatchAndMalformedJson() throws Exception {
        JsonNode ping = rpc("""
                {"jsonrpc":"2.0","id":"test","method":"ping"}
                """);
        assertThat(ping.get("id").asString()).isEqualTo("test");
        JsonNode unknown = rpc("""
                {"jsonrpc":"2.0","id":42,"method":"unknown"}
                """);
        assertThat(unknown.at("/error/code").asInt()).isEqualTo(-32601);
        mvc.perform(request("""
                [{"jsonrpc":"2.0","id":"test","method":"ping"},
                    {"jsonrpc":"2.0","method":"notifications/initialized"}]
                """)).andExpect(status().isBadRequest());
        mvc.perform(request("[]")).andExpect(status().isBadRequest());
        mvc.perform(request("{")).andExpect(status().isBadRequest());
    }

    @Test
    void refusesBrowserOriginsAndDoesNotProvideAnEventStream() throws Exception {
        mvc.perform(request("{}").header("Origin", "https://example.com")).andExpect(status().isForbidden());
        mvc.perform(get("/mcp").header("Origin", "null")).andExpect(status().isForbidden());
        mvc.perform(get("/mcp").accept(MediaType.TEXT_EVENT_STREAM)).andExpect(status().isMethodNotAllowed());
    }

    /**
     * 验证拒绝请求和降级均只记录固定标识，来自协议的任意文本不能污染链路。
     *
     * @param output 当前测试期间捕获的实际控制台输出
     * @throws Exception 本地请求执行失败
     */
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void logsRejectedRequestsAndUnavailableWeatherWithoutRequestValues(CapturedOutput output) throws Exception {
        String traceId = "abcdef0123456789abcdef0123456789";
        String previous = MDC.get("traceId");
        mvc.perform(request("{}").header("Origin", "https://private-origin.example"))
                .andExpect(status().isForbidden());
        mvc.perform(request("""
                {"jsonrpc":"2.0","id":1,"method":"tools/call","params":{
                    "_meta":{"traceId":"%s"},"arguments":null}}
                """.formatted(traceId))).andExpect(status().isBadRequest());
        assertThat(MDC.get("traceId")).isEqualTo(previous);
        JsonNode result = rpc("""
                {"jsonrpc":"2.0","id":"private-request-id","method":"tools/call","params":{
                    "name":"getWeather","_meta":{"traceId":"%s"},"arguments":{"city":"私有城市"}}}
                """.formatted(traceId));
        assertThat(result.at("/result/isError").asBoolean()).isFalse();
        assertThat(MDC.get("traceId")).isEqualTo(previous);
        // 同一线程继续处理非法标识及未知方法，不能继承先前标识或输出原始字段。
        rpc("""
                {"jsonrpc":"2.0","id":2,"method":"private-method","params":{
                    "_meta":{"traceId":"private-trace\\nforged-entry"}}}
                """);
        call("private-tool", "{}");
        assertToolError(call("getWeather", "{}"));
        assertToolError(call("getWeather", "{\"city\":\"私有城市\",\"extra\":\"private-argument\"}"));
        String logs = output.getAll();
        assertThat(logs).contains("MCP 拒绝请求：不接受浏览器来源，HTTP 状态403",
                        "工具参数必须是对象且不能含空值，HTTP 状态400", "天气不可用：未配置",
                        "天气工具失败：getWeather，阶段：校验工具参数，异常类型IllegalArgumentException",
                        "工具参数绑定或执行失败", "JSON-RPC 错误码-32601", "远程调用未知工具（tools/call）",
                        "天气工具完成：getWeather，天气不可用")
                .containsPattern("耗时[0-9]+ms")
                .doesNotContain("private-origin", "private-request-id", "私有城市", "private-method",
                        "private-tool", "private-trace", "forged-entry", "private-argument", "validation failed",
                        "elapsedMs=", "reason=", "httpStatus=", "method=", "tool=", "errorType=", "available=");
        assertThat(logs.lines()).anyMatch(line -> line.contains("traceId=" + traceId)
                && line.contains("天气不可用：未配置"));
        assertThat(logs.lines()).anyMatch(line -> line.contains("traceId=-") && line.contains("未知协议方法"));
    }

    /**
     * 在协议层识别握手和发现，非法消息只记录固定拒绝原因，不记录客户端字段。
     *
     * @param output 本次测试的实际控制台输出
     * @throws Exception 本地请求执行失败
     */
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void describesProtocolStagesWithoutEchoingUnknownFields(CapturedOutput output) throws Exception {
        rpc("""
                {"jsonrpc":"2.0","id":3,"method":"initialize","params":{"protocolVersion":"2025-03-26",
                    "capabilities":{},"clientInfo":{"name":"private-client","version":"1"}}}
                """);
        rpc("""
                {"jsonrpc":"2.0","id":4,"method":"tools/list"}
                """);
        mvc.perform(request("{private-body")).andExpect(status().isBadRequest());
        mvc.perform(request("[]")).andExpect(status().isBadRequest());
        mvc.perform(request("""
                {"jsonrpc":"2.0","id":5,"method":"ping","params":"private-params"}
                """)).andExpect(status().isBadRequest());
        assertThat(output.getAll()).contains("MCP 收到请求：初始化连接（initialize）",
                        "MCP 请求完成：查询工具列表（tools/list），HTTP 状态200",
                        "请求体不是有效的 JSON", "消息不是单个 JSON-RPC 2.0 对象", "协议参数必须是对象")
                .doesNotContain("private-client", "private-body", "private-params");
    }

}
