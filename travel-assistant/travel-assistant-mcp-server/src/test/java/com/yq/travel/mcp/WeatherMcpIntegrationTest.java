package com.yq.travel.mcp;

import com.yq.travel.mcp.model.Forecast;
import com.yq.travel.mcp.model.Weather;
import com.yq.travel.mcp.service.weather.WeatherService;
import com.yq.travel.mcp.tool.weather.WeatherTools;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.ServerCapabilities;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"travel.mcp.qweather.host=", "server.address=127.0.0.1"})
class WeatherMcpIntegrationTest {

    @LocalServerPort
    private int port;

    @MockitoBean
    private WeatherService weatherService;

    @Autowired
    private JsonMapper jsonMapper;

    /**
     * 使用真实 SDK 与回环 HTTP 确认 _meta 可传至路由和天气工具。
     *
     * @param output 当前测试期间捕获的实际控制台输出
     */
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void logsTheSameTraceForTransportAndTool(CapturedOutput output) {
        String traceId = "1234567890abcdef1234567890abcdef";
        String city = "测试目的地";
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        Weather current = new Weather(city, today.toString(), Forecast.NO_RAIN, false,
                "私有来源", "私有天气描述", today + " 08:00:00", false);
        when(weatherService.lookup(city, today, false)).thenReturn(current);
        HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport
                .builder("http://127.0.0.1:" + port)
                .endpoint("/mcp")
                .build();
        try (McpSyncClient client = McpClient.sync(transport).build()) {
            client.initialize();
            CallToolRequest request = CallToolRequest.builder("getWeather")
                    .arguments(Map.of("city", city))
                    .meta(Map.of("traceId", traceId, "other", "private-meta"))
                    .build();
            CallToolResult result = client.callTool(request);
            assertThat(result.isError()).isFalse();
        }
        String logs = output.getAll();
        String traced = logs.lines().filter(line -> line.contains("traceId=" + traceId))
                .collect(Collectors.joining("\n"));
        assertThat(traced).contains("MCP 收到请求：远程调用天气工具 getWeather（tools/call）", "天气工具开始：getWeather",
                        "调用本地天气服务查询实况，目标日期" + today + "，北京时间可查范围" + today + "至" + today,
                        "天气工具完成：getWeather，已返回可用天气",
                        "MCP 请求完成：远程调用天气工具 getWeather（tools/call），HTTP 状态200")
                .containsPattern("耗时[0-9]+ms")
                .doesNotContain("elapsedMs=", "tool=", "method=", "httpStatus=", "available=");
        assertThat(logs).doesNotContain(city, "私有来源", "私有天气描述", "private-meta");
    }

    /** 在独立线程直接调用工具，确认无需路由预先填充 MDC，且结束后恢复原有标识。 */
    @Test
    void bindsMetadataOnTheWorkerThreadAndRestoresPreviousTrace() {
        String traceId = "abcdef0123456789abcdef0123456789";
        LocalDate tomorrow = LocalDate.now(ZoneId.of("Asia/Shanghai")).plusDays(1);
        CallToolRequest request = CallToolRequest.builder("getWeatherForecast")
                .arguments(Map.of("city", "长沙", "date", tomorrow.toString()))
                .meta(Map.of("traceId", traceId))
                .build();
        when(weatherService.lookup("长沙", tomorrow, true)).thenAnswer(invocation -> {
            assertThat(MDC.get("traceId")).isEqualTo(traceId);
            return Weather.unavailable("长沙", tomorrow, "暂时没有该日预报");
        });
        CompletableFuture.runAsync(() -> {
            // 模拟工作线程上已有的外层上下文，不继承 HTTP 请求线程。
            try (MDC.MDCCloseable ignored = MDC.putCloseable("traceId", "outer")) {
                WeatherTools tools = new WeatherTools(weatherService);
                Weather result = tools.getWeatherForecast("长沙", tomorrow, request);
                assertThat(result.forecast()).isEqualTo(Forecast.UNAVAILABLE);
                assertThat(MDC.get("traceId")).isEqualTo("outer");
            }
        }).join();
    }

    /** 核实工具发现和原有实况、单日工具响应格式不变。 */
    @Test
    void discoversAndCallsWeatherToolsOverStreamableHttp() {
        HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport
                .builder("http://127.0.0.1:" + port)
                .endpoint("/mcp")
                .build();
        try (McpSyncClient client = McpClient.sync(transport).build()) {
            assertThat(client.initialize().capabilities())
                    .isEqualTo(ServerCapabilities.builder().tools(false).build());
            assertThat(client.listTools().tools()).extracting(Tool::name)
                    .containsExactlyInAnyOrder("getWeather", "getWeatherForecast", "getWeatherForecastRange");

            LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
            LocalDate tomorrow = today.plusDays(1);
            Weather current = new Weather("长沙", today.toString(), Forecast.NO_RAIN, false,
                    "和风天气 · 实况", "晴", today + " 08:00:00", false);
            Weather forecast = new Weather("长沙", tomorrow.toString(), Forecast.RAIN, false,
                    "和风天气 · 预报", "白天小雨，夜间阴", today + " 08:00:00", true);
            when(weatherService.lookup("长沙", today, false)).thenReturn(current);
            when(weatherService.lookup("长沙", tomorrow, true)).thenReturn(forecast);
            when(weatherService.lookup("大理", tomorrow, true))
                    .thenReturn(Weather.unavailable("大理", tomorrow, "暂时没有该日预报"));

            JsonNode live = callTool(client, "getWeather", Map.of("city", "长沙"));
            assertThat(jsonMapper.treeToValue(live, Weather.class)).isEqualTo(current);
            JsonNode future = callTool(client, "getWeatherForecast",
                    Map.of("city", "长沙", "date", tomorrow.toString()));
            assertThat(jsonMapper.treeToValue(future, Weather.class)).isEqualTo(forecast);
            JsonNode missing = callTool(client, "getWeatherForecast",
                    Map.of("city", "大理", "date", tomorrow.toString()));
            assertThat(missing.path("forecast").asString()).isEqualTo("UNAVAILABLE");
            assertThat(missing.path("source").asString()).isEqualTo("和风天气");
            assertThat(missing.path("rainy").isNull()).isTrue();
        }
    }

    /**
     * 通过 MCP SDK 一次索取七日预报，保留缺报日并复核调用次数和追踪日志。
     *
     * @param output 当前用例的协议与服务调用日志
     */
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void requestsSevenDaysInOneCall(CapturedOutput output) {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        LocalDate start = today.plusDays(3);
        String traceId = "abcdef0123456789abcdef0123456789";
        List<Weather> reports = IntStream.range(0, 7).mapToObj(index -> {
            LocalDate date = start.plusDays(index);
            return index == 2 ? Weather.unavailable("长沙", date, "暂时没有该日预报")
                    : new Weather("长沙", date.toString(), Forecast.NO_RAIN, false,
                    "和风天气 · 预报", "白天小雪，夜间阴", today + " 08:00:00", false);
        }).toList();
        when(weatherService.lookupRange("长沙", start, 7)).thenReturn(reports);
        HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport
                .builder("http://127.0.0.1:" + port).endpoint("/mcp").build();
        try (McpSyncClient client = McpClient.sync(transport).build()) {
            client.initialize();
            CallToolResult result = client.callTool(CallToolRequest.builder("getWeatherForecastRange")
                    .arguments(Map.of("city", "长沙", "date", start.toString(), "days", 7))
                    .meta(Map.of("traceId", traceId)).build());
            assertThat(result.isError()).isFalse();
            assertThat(result.content()).singleElement().isInstanceOf(TextContent.class);
            JsonNode range = jsonMapper.readTree(((TextContent) result.content().get(0)).text());
            assertThat(range.size()).isOne();
            assertThat(jsonMapper.treeToValue(range.path("daily"), Weather[].class)).containsExactlyElementsOf(reports);
        }
        verify(weatherService).lookupRange("长沙", start, 7);
        verifyNoMoreInteractions(weatherService);
        String traced = output.getAll().lines().filter(line -> line.contains("traceId=" + traceId))
                .collect(Collectors.joining("\n"));
        assertThat(traced).contains("远程调用天气工具 getWeatherForecastRange（tools/call）",
                        "天气工具完成：getWeatherForecastRange", "可用6天，不可用1天")
                .containsPattern("耗时[0-9]+ms").doesNotContain("长沙", "白天小雪");
    }

    /** 通过回环 MCP 调用验证十日预报含今天，第 11 天和历史日期均不调用天气服务。 */
    @Test
    void tenDayForecastAcceptsTheFifthDayAheadAndStopsAfterTheNinth() {
        HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport
                .builder("http://127.0.0.1:" + port)
                .endpoint("/mcp")
                .build();
        try (McpSyncClient client = McpClient.sync(transport).build()) {
            client.initialize();
            LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
            // 覆盖原先受限的五天后，以及新窗口的首尾两个日期。
            for (int offset : new int[]{0, 5, 9}) {
                LocalDate date = today.plusDays(offset);
                Weather report = new Weather("大理", date.toString(), Forecast.NO_RAIN, false,
                        "和风天气 · 预报", "多云", today + " 08:00:00", false);
                when(weatherService.lookup("大理", date, true)).thenReturn(report);
                JsonNode result = callTool(client, "getWeatherForecast", Map.of("city", "大理", "date", date.toString()));
                assertThat(jsonMapper.treeToValue(result, Weather.class)).isEqualTo(report);
                verify(weatherService).lookup("大理", date, true);
            }
            for (int offset : new int[]{-1, 10, 30}) {
                LocalDate date = today.plusDays(offset);
                JsonNode result = callTool(client, "getWeatherForecast", Map.of("city", "大理", "date", date.toString()));
                assertThat(result.path("date").asString()).isEqualTo(date.toString());
                assertThat(result.path("forecast").asString()).isEqualTo("UNAVAILABLE");
                assertThat(result.path("rainy").isNull()).isTrue();
                assertThat(result.path("reportedAt").isNull()).isTrue();
            }
            verifyNoMoreInteractions(weatherService);
        }
    }

    private JsonNode callTool(McpSyncClient client, String name, Map<String, Object> arguments) {
        CallToolRequest request = CallToolRequest.builder(name).arguments(arguments).build();
        CallToolResult result = client.callTool(request);
        assertThat(result.isError()).isFalse();
        assertThat(result.content()).singleElement().isInstanceOf(TextContent.class);
        TextContent content = (TextContent) result.content().get(0);
        return jsonMapper.readTree(content.text());
    }

}
