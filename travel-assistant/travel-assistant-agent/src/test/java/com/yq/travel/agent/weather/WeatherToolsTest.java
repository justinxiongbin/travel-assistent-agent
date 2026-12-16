package com.yq.travel.agent.weather;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.yq.travel.agent.AgentLogCapture;
import com.yq.travel.agent.config.WeatherMcpConfiguration;
import io.agentscope.core.tool.mcp.McpClientWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WeatherToolsTest {

    private static final String OBSERVATION_SOURCE = "和风天气 · 实况";

    private static final String FORECAST_SOURCE = "和风天气 · 预报";

    private final ObjectMapper json = new ObjectMapper();

    private final List<String> methods = Collections.synchronizedList(new ArrayList<>());

    private HttpServer server;

    private McpClientWrapper client;

    private WeatherTools weather;

    private volatile JsonNode params;

    private final LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Shanghai"));

    private volatile String responseCity = "大理";

    private volatile String responseDate = now.toLocalDate().toString();

    private volatile boolean simulated;

    private volatile boolean toolError;

    private volatile String forecastCode = "RAIN";

    private volatile String description = "小雨 18℃";

    private volatile String sourceOverride;

    private volatile String rangeBody;

    private volatile String updated = now.format(DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss"));

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/travel/mcp", this::reply);
        server.start();
        String endpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/travel/mcp";
        client = new WeatherMcpConfiguration().weatherClient(endpoint);
        weather = new WeatherTools(client, json);
    }

    private void reply(HttpExchange exchange) throws IOException {
        if (!"POST".equals(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(405, -1);
            exchange.close();
            return;
        }
        JsonNode request = json.readTree(exchange.getRequestBody());
        String method = request.get("method").asText();
        methods.add(method);
        if ("notifications/initialized".equals(method)) {
            exchange.sendResponseHeaders(202, -1);
            exchange.close();
            return;
        }
        Object result = switch (method) {
            case "initialize" -> Map.of("protocolVersion", "2025-03-26",
                    "capabilities", Map.of("tools", Map.of("listChanged", false)),
                    "serverInfo", Map.of("name", "weather-test", "version", "1"));
            case "tools/list" -> Map.of("tools", List.of(
                    Map.of("name", "getWeather", "inputSchema", Map.of("type", "object")),
                    Map.of("name", "getWeatherForecast", "inputSchema", Map.of("type", "object")),
                    Map.of("name", "getWeatherForecastRange", "inputSchema", Map.of("type", "object"))));
            case "tools/call" -> {
                params = request.get("params");
                if ("getWeatherForecastRange".equals(params.path("name").asText())) {
                    yield Map.of("isError", toolError, "content", List.of(Map.of("type", "text", "text", rangeBody)));
                }
                String source = "getWeatherForecast".equals(params.path("name").asText())
                        ? FORECAST_SOURCE : OBSERVATION_SOURCE;
                ObjectNode report = json.createObjectNode().put("city", responseCity).put("simulated", simulated)
                        .put("date", responseDate).put("forecast", forecastCode).put("rainy", true)
                        .put("description", description).put("reportedAt", updated)
                        .put("source", sourceOverride == null ? source : sourceOverride);
                yield Map.of("isError", toolError, "content", List.of(Map.of("type", "text", "text", report.toString())));
            }
            default -> Map.of();
        };
        byte[] body = json.writeValueAsBytes(Map.of("jsonrpc", "2.0", "id", request.get("id"), "result", result));
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    @AfterEach
    void stop() {
        client.close();
        server.stop(0);
    }

    /** 回环客户端只握手一次，实况与指定日期的十日预报分别走各自的工具。 */
    @Test
    void discoversToolsAndOnlySendsTheRequestedCityAndDate() {
        assertFalse(client.isInitialized());
        assertFalse(client.isPropagateMeta());
        assertEquals(3, weather.discover().block().size());
        assertEquals(3, weather.discover().block().size());
        assertEquals(List.of("initialize", "notifications/initialized", "tools/list"), methods);
        WeatherTools.Report current = weather.forecast("大理", null).getData();
        assertEquals("小雨 18℃", current.description());
        assertEquals(OBSERVATION_SOURCE, current.source());
        assertEquals(OBSERVATION_SOURCE + " · 观测于" + updated, current.timedSource());
        assertEquals(List.of("initialize", "notifications/initialized", "tools/list", "tools/call"), methods);
        assertEquals("getWeather", params.path("name").asText());
        assertEquals(1, params.get("arguments").size());
        LocalDate target = now.toLocalDate().plusDays(5);
        responseDate = target.toString();
        WeatherTools.Report forecast = weather.forecast("大理", target).getData();
        assertEquals(1, Collections.frequency(methods, "initialize"));
        assertEquals(1, Collections.frequency(methods, "tools/list"));
        assertTrue(forecast.rainy());
        assertEquals(updated, forecast.reportedAt());
        assertEquals(FORECAST_SOURCE, forecast.source());
        assertEquals(FORECAST_SOURCE + " · 获取于" + updated, forecast.timedSource());
        assertEquals("getWeatherForecast", params.path("name").asText());
        assertEquals(2, params.get("arguments").size());
        assertEquals("大理", params.at("/arguments/city").asText());
        assertEquals(responseDate, params.at("/arguments/date").asText());
    }

    /**
     * 为回环 MCP 构造指定区间的逐日公报，由用例按需修改单项。
     *
     * @param first 预报首日
     * @param days 连续天数
     * @return 与远端协议相同的多日预报对象
     */
    private ObjectNode range(LocalDate first, int days) {
        ObjectNode root = json.createObjectNode();
        var daily = root.putArray("daily");
        for (int i = 0; i < days; i++) {
            daily.addObject().put("city", "长沙").put("date", first.plusDays(i).toString())
                    .put("simulated", false).put("forecast", "RAIN").put("rainy", true)
                    .put("description", "阵雨").put("reportedAt", updated).put("source", FORECAST_SOURCE);
        }
        return root;
    }

    /** 工具名决定远程方法：区间为一天也不自动切换；参数不匹配不发起调用。 */
    @Test
    void doesNotInferOrReplaceTheSelectedTool() {
        LocalDate today = now.toLocalDate();
        assertFalse(weather.query("internalOnly", "长沙", null, null).getIsSuccess());
        assertFalse(weather.query(WeatherTools.FORECAST, "长沙", today, 2).getIsSuccess());
        assertFalse(weather.query(WeatherTools.CURRENT, "长沙", today, null).getIsSuccess());
        assertTrue(methods.isEmpty());
        rangeBody = range(today, 1).toString();
        assertTrue(weather.query(WeatherTools.RANGE, "长沙", today, 1).getIsSuccess());
        assertEquals("getWeatherForecastRange", params.path("name").asText());
        assertEquals(1, params.at("/arguments/days").asInt());
        assertEquals(1, Collections.frequency(methods, "tools/call"));
    }

    /** 用户问最近七天时只发一次区间调用，保留每天的日期、获取时刻和来源。 */
    @Test
    void queriesSevenDaysInOneCallAndOnlyForwardsTraceId() {
        LocalDate today = now.toLocalDate();
        rangeBody = range(today, 7).toString();
        String traceId = "0123456789abcdef0123456789abcdef";
        try (AgentLogCapture logs = new AgentLogCapture();
             var trace = MDC.putCloseable("traceId", traceId);
             var ignored = MDC.putCloseable("private", "do-not-send")) {
            var result = weather.forecastRange(" 长沙 ", today, 7);
            assertTrue(result.getIsSuccess());
            assertEquals(7, result.getData().size());
            for (int i = 0; i < 7; i++) {
                WeatherTools.Report report = result.getData().get(i).getData();
                assertEquals(today.plusDays(i).toString(), report.date());
                assertEquals(FORECAST_SOURCE + " · 获取于" + updated, report.timedSource());
            }
            assertEquals(1, Collections.frequency(methods, "tools/call"));
            assertEquals("getWeatherForecastRange", params.path("name").asText());
            assertEquals(3, params.path("arguments").size());
            assertEquals("长沙", params.at("/arguments/city").asText());
            assertEquals(today.toString(), params.at("/arguments/date").asText());
            assertEquals(7, params.at("/arguments/days").intValue());
            assertEquals(1, params.path("_meta").size());
            assertEquals(traceId, params.at("/_meta/traceId").asText());
            assertTrue(logs.messages().contains("getWeatherForecastRange（连续7天预报）"));
            assertTrue(logs.messages().contains("公报校验通过7天"));
            assertFalse(logs.messages().contains("长沙"));
        }
    }

    /** 窗口外的首日或末日都不允许外呼，也不把缺失的首日当成实况。 */
    @Test
    void validatesEntireRangeBeforeConnecting() {
        LocalDate today = now.toLocalDate();
        LocalDate last = today.plusDays(9);
        assertFalse(weather.forecastRange(" ", today, 7).getIsSuccess());
        assertFalse(weather.forecastRange("长沙", null, 7).getIsSuccess());
        assertFalse(weather.forecastRange("长沙", today.minusDays(1), 7).getIsSuccess());
        assertFalse(weather.forecastRange("长沙", last, 2).getIsSuccess());
        for (int days : List.of(-1, 0, 11, Integer.MAX_VALUE)) {
            assertFalse(weather.forecastRange("长沙", today, days).getIsSuccess());
        }
        assertTrue(methods.isEmpty());
        rangeBody = range(today, 10).toString();
        assertEquals(10, weather.forecastRange("长沙", today, 10).getData().size());
        rangeBody = range(last, 1).toString();
        assertEquals(last.toString(), weather.forecastRange("长沙", last, 1).getData().get(0).getData().date());
    }

    /** 只有明确缺报才可保留该日错误，其后日期不能前移，未知原因不得泄露。 */
    @Test
    void keepsUnavailableDaysInPlaceAndDoesNotExposeProviderErrors() {
        LocalDate first = now.toLocalDate().plusDays(1);
        ObjectNode body = range(first, 4);
        for (int index : List.of(1, 2)) {
            ((ObjectNode) body.path("daily").get(index)).put("forecast", "UNAVAILABLE")
                    .putNull("rainy").putNull("reportedAt").put("source", "和风天气")
                    .put("description", index == 1 ? "暂时没有该日预报" : "private-upstream-error");
        }
        ((ObjectNode) body.at("/daily/3")).put("forecast", "NO_RAIN").put("rainy", false).put("description", "多云");
        rangeBody = body.toString();
        try (AgentLogCapture logs = new AgentLogCapture()) {
            var result = weather.forecastRange("长沙", first, 4);
            assertTrue(result.getIsSuccess());
            var daily = result.getData();
            assertEquals(4, daily.size());
            assertTrue(daily.get(0).getData().rainy());
            assertFalse(daily.get(1).getIsSuccess());
            assertNull(daily.get(1).getData());
            assertEquals("目前的公报中没有该日预报。", daily.get(1).getMessage());
            assertEquals("请稍后再试。", daily.get(2).getMessage());
            assertEquals(first.plusDays(3).toString(), daily.get(3).getData().date());
            assertFalse(daily.get(3).getData().rainy());
            assertFalse(logs.messages().contains("private-upstream-error"));
            assertEquals(1, Collections.frequency(methods, "tools/call"));
        }
    }

    /** 结构残缺、重复日期、不可信或过期的任意单项都必须使整批失败，禁止逐日重试。 */
    @Test
    void rejectsMalformedOrUntrustedRangesWithoutExtraCalls() {
        LocalDate first = now.toLocalDate();
        ObjectNode valid = range(first, 2);
        ObjectNode second = (ObjectNode) valid.at("/daily/1");
        String stale = now.minusDays(2).format(DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss"));
        List<String> invalid = new ArrayList<>(List.of("{}", "{\"daily\":{}}", range(first, 1).toString(),
                range(first, 3).toString(), valid + " {}"));
        for (ObjectNode changed : List.of(
                second.deepCopy().put("date", first.toString()),
                second.deepCopy().put("date", first.plusDays(2).toString()).put("forecast", "UNAVAILABLE"),
                second.deepCopy().put("city", "其他城市"),
                second.deepCopy().put("simulated", true),
                second.deepCopy().put("reportedAt", stale),
                second.deepCopy().put("source", OBSERVATION_SOURCE),
                second.deepCopy().put("rainy", false))) {
            ObjectNode batch = range(first, 1);
            batch.withArray("daily").add(changed);
            invalid.add(batch.toString());
        }
        for (String malformed : invalid) {
            rangeBody = malformed;
            var failed = weather.forecastRange("长沙", first, 2);
            assertFalse(failed.getIsSuccess());
            assertNull(failed.getData());
        }
        toolError = true;
        rangeBody = valid.toString();
        assertNull(weather.forecastRange("长沙", first, 2).getData());
        assertEquals(invalid.size() + 1, Collections.frequency(methods, "tools/call"));
    }

    /** 以 12 月 14 日为基准，验证大理 19 日可查，24 日须次日再查。 */
    @Test
    void dalisDecemberForecastCoversTenDaysIncludingToday() {
        ForecastWindow window = new ForecastWindow(LocalDate.of(2026, 12, 14));
        assertFalse(window.covers(LocalDate.of(2026, 12, 13)));
        assertTrue(window.covers(window.today()));
        assertTrue(window.covers(LocalDate.of(2026, 12, 19)));
        assertEquals(LocalDate.of(2026, 12, 23), window.lastDay());
        assertTrue(window.covers(window.lastDay()));
        LocalDate date = LocalDate.of(2026, 12, 24);
        assertFalse(window.covers(date));
        assertTrue(window.explain("大理", date).contains("最早可在2026-12-15再查"));
        assertTrue(new ForecastWindow(LocalDate.of(2026, 12, 15)).covers(date));
    }

    /** 允许多条归因，保留原始格式，不把附加信息拼进日志。 */
    @Test
    void preservesNonEmptyAttributionsWithoutLogging() {
        String url = "https://developer.qweather.com/attribution.html";
        String notice = "  数据归因原文  ";
        sourceOverride = FORECAST_SOURCE + "\n" + url + "\n" + notice;
        try (AgentLogCapture logs = new AgentLogCapture()) {
            WeatherTools.Report report = weather.forecast("大理", now.toLocalDate()).getData();
            assertEquals(sourceOverride, report.source());
            assertEquals(List.of(url, notice), report.attributions().toList());
            assertFalse(logs.messages().contains(url));
            assertFalse(logs.messages().contains(notice));
        }
    }

    /** 回环 MCP 返回未知来源、危险归因或混用实况与预报时，拒绝公报且不向日志输出原文。 */
    @Test
    void rejectsUntrustedOrMismatchedWeatherSources() {
        try (AgentLogCapture logs = new AgentLogCapture()) {
            sourceOverride = "untrusted-private-source";
            assertNull(weather.forecast("大理", now.toLocalDate()).getData());
            sourceOverride = OBSERVATION_SOURCE;
            assertNull(weather.forecast("大理", now.toLocalDate()).getData());
            sourceOverride = FORECAST_SOURCE;
            assertNull(weather.forecast("大理", null).getData());
            for (String invalid : List.of("x", "\n", "\n  ", "\n网址\t正文", "\n网址\r正文",
                    "\n\u202E", "\n<iframe>", "\njavascript:void(0)", "\nhttps://token@example.org/")) {
                sourceOverride = FORECAST_SOURCE + invalid;
                assertNull(weather.forecast("大理", now.toLocalDate()).getData());
            }
            String text = logs.messages();
            assertTrue(text.contains("公报来源与和风天气数据类型不符"));
            assertTrue(text.contains("和风天气归因信息无效"));
            assertFalse(text.contains("untrusted-private-source"));
            assertFalse(text.contains("token@example.org"));
        }
    }

    @Test
    void rejectsUnsupportedDatesAndIncorrectStaleOrSimulatedReports() {
        LocalDate today = now.toLocalDate();
        assertNull(weather.forecast("大理", today.minusDays(1)).getData());
        assertNull(weather.forecast("大理", today.plusDays(10)).getData());
        assertTrue(methods.isEmpty());
        assertNull(weather.forecast("大理", today.plusDays(1)).getData());
        assertNull(weather.forecast("武汉", today).getData());
        simulated = true;
        assertNull(weather.forecast("大理", today).getData());
        simulated = false;
        forecastCode = "UNAVAILABLE";
        assertNull(weather.forecast("大理", today).getData());
        forecastCode = "RAIN";
        updated = now.minusDays(3).format(DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss"));
        assertNull(weather.forecast("大理", today).getData());
    }

    /** 只允许本次请求的追踪号进入 MCP 元数据，不允许透传其他上下文或污染下一轮。 */
    @Test
    void sendsOnlyTraceIdAsMetadata() {
        String traceId = "0123456789abcdef0123456789abcdef";
        try (var trace = MDC.putCloseable("traceId", traceId);
             var ignored = MDC.putCloseable("private", "do-not-send")) {
            assertTrue(weather.forecast("大理", null).getData().rainy());
            assertEquals(traceId, params.at("/_meta/traceId").asText());
            assertEquals(1, params.path("_meta").size());
            assertEquals(1, params.path("arguments").size());
        }
        assertTrue(weather.forecast("大理", null).getData().rainy());
        assertFalse(params.path("_meta").has("traceId"));
    }

    /** 远程调用的协议错误、业务不可用与公报异常分开记录，不泄露服务端回传的内容。 */
    @Test
    void recordsWeatherFailureStageAndSafeReason() {
        try (AgentLogCapture logs = new AgentLogCapture()) {
            LocalDate today = now.toLocalDate();
            forecastCode = "UNAVAILABLE";
            description = "暂时没有该日预报";
            assertNull(weather.forecast("大理", today).getData());
            description = "天气服务尚未配置";
            var unconfigured = weather.forecast("大理", today);
            assertNull(unconfigured.getData());
            assertEquals("天气服务尚未配置。", unconfigured.getMessage());
            for (String reason : List.of("未取得可核验的和风天气数据", "天气服务认证失败", "天气服务暂不可用")) {
                description = reason;
                var rejected = weather.forecast("大理", today);
                assertNull(rejected.getData());
                assertEquals(reason + "。", rejected.getMessage());
            }
            description = "未能唯一确定查询地区";
            assertNull(weather.forecast("大理", today).getData());
            description = "secret-key-should-never-appear";
            var unavailable = weather.forecast("大理", today);
            assertNull(unavailable.getData());
            assertEquals("请稍后再试。", unavailable.getMessage());
            responseDate = today.plusDays(1).toString();
            assertNull(weather.forecast("大理", today).getData());
            toolError = true;
            assertNull(weather.forecast("大理", today).getData());
            String text = logs.messages();
            assertTrue(text.contains("开始执行远程天气 MCP 工具 getWeatherForecast"));
            assertTrue(text.contains("上游未提供目标日期的预报"));
            assertTrue(text.contains("天气服务尚未配置"));
            assertTrue(text.contains("未取得可核验的和风天气数据"));
            assertTrue(text.contains("天气服务认证失败"));
            assertTrue(text.contains("天气服务暂不可用"));
            assertTrue(text.contains("未能唯一确定查询地区"));
            assertTrue(text.contains("天气服务返回不可用"));
            assertTrue(text.contains("公报日期与目标日期不一致"));
            assertTrue(text.contains("服务端返回工具错误"));
            assertTrue(text.matches("(?s).*耗时[0-9]+ms.*"));
            assertFalse(text.contains("secret-key"));
            assertFalse(text.contains("大理"));
        }
    }

    @Test
    void ignoresToolErrorsAndDegradesWhenWeatherServerIsOffline() {
        toolError = true;
        assertNull(weather.forecast("大理", null).getData());
        toolError = false;
        assertTrue(weather.forecast("大理", null).getData().rainy());
        server.stop(0);
        assertNull(weather.forecast("大理", null).getData());
    }

}
