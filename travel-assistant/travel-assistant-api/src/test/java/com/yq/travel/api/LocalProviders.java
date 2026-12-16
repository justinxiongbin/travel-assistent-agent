package com.yq.travel.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.yq.travel.agent.amap.AmapMcpClient;
import com.yq.travel.agent.amap.AmapService;
import com.yq.travel.agent.config.AgentModelConfiguration;
import com.yq.travel.agent.config.WeatherMcpConfiguration;
import io.agentscope.core.tool.mcp.McpClientWrapper;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.mock.env.MockEnvironment;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/** 仅在 test-classes：使用回环 HTTP 验证真实 AgentScope 模型客户端、高德 HTTP 解析、SSE 和提交事务。 */
@Profile("fixture")
@TestConfiguration(proxyBeanMethods = false)
public class LocalProviders implements AutoCloseable {

    static final String LOOP_QUESTION = "测试：持续检索攻略，不要结束。";

    private final ObjectMapper json = new ObjectMapper();

    private final HttpServer server;

    private final String host;

    private volatile Consumer<JsonNode> modelObserver;

    private volatile Function<JsonNode, String> weatherResponse;

    /** 创建回环服务。无入参，返回仅监听本机临时端口的测试实例。 */
    public LocalProviders() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
        host = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    /** 使用测试模型凭据创建客户端。无入参，返回生产配置构建的 AgentScope 客户端。 */
    @Bean
    OpenAIChatModel visitorChatClient() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("TRAVEL_ASSISTANT_AI_BASE_URL", host + "/v1")
                .withProperty("TRAVEL_ASSISTANT_AI_CHAT_MODEL", "fixture")
                .withProperty("TRAVEL_ASSISTANT_AI_API_KEY", "test-only");
        return new AgentModelConfiguration().visitorChatClient(environment);
    }

    /** 为测试替换高德上游。无入参，返回指向同一回环服务的地图客户端。 */
    @Bean
    @Primary
    AmapService localMaps() {
        return new AmapService("test-only", URI.create(host));
    }

    /**
     * 将官方 MCP 也隔离在本机，真实执行 AgentScope 的握手、工具发现和调用。
     *
     * @return 只访问回环端口的高德 MCP 客户端
     */
    @Bean
    @Primary
    AmapMcpClient localAmapMcp() {
        return new AmapMcpClient("test-only", URI.create(host + "/amap/mcp"));
    }

    @Bean(destroyMethod = "close")
    @Primary
    @Qualifier("weatherClient")
    McpClientWrapper localWeatherClient() {
        return new WeatherMcpConfiguration().weatherClient(host + "/weather/mcp");
    }

    /** 只替换回环天气服务的公报，客户端仍执行真实的发现、调用和结果校验。 */
    AutoCloseable respondWeather(Consumer<JsonNode> observer, String report) {
        weatherResponse = params -> {
            observer.accept(params);
            return report;
        };
        return () -> weatherResponse = null;
    }

    /**
     * 仅在用例作用域内观察实际发送的模型请求，日常运行测试服务时不保留对话。
     *
     * @param observer 接收请求 JSON 的测试回调
     * @return 注销观察的句柄
     */
    AutoCloseable observeModel(Consumer<JsonNode> observer) {
        modelObserver = observer;
        return () -> modelObserver = null;
    }

    /** 根据入参 HTTP 请求分派回环服务；无返回值，响应直接写到对应连接。 */
    private void handle(HttpExchange request) throws IOException {
        String path = request.getRequestURI().getPath();
        Object reply;
        switch (path) {
            case "/amap/mcp", "/weather/mcp" -> {
                respondToMcp(request, "/weather/mcp".equals(path));
                return;
            }
            case "/v3/config/district" -> {
                String city = param(request, "keywords");
                Map<String, String> district = Map.of(
                        "level", "city", "name", city, "adcode", "123400", "center", "100.25,25.63");
                reply = Map.of("status", "1", "districts", List.of(district));
            }
            case "/v5/place/text" -> {
                String keyword = param(request, "keywords");
                List<Map<String, String>> places = new ArrayList<>();
                for (int i = 0; i < 20; i++) {
                    places.add(Map.of(
                            "adcode", "123401",
                            "id", "B" + Integer.toUnsignedString(keyword.hashCode()) + "_" + i,
                            "name", keyword + i,
                            "type", "文化",
                            "address", "文化街",
                            "location", (100.2 + i / 1000.0) + ",25.63"));
                }
                reply = Map.of("status", "1", "pois", places);
            }
            case "/v5/direction/walking", "/v5/direction/driving" -> {
                String polyline = param(request, "origin") + ";" + param(request, "destination");
                Map<String, Object> routePath = Map.of(
                        "distance", "680",
                        "cost", Map.of("duration", "600"),
                        "steps", List.of(Map.of("polyline", polyline)));
                reply = Map.of("status", "1", "route", Map.of("paths", List.of(routePath)));
            }
            case "/v1/chat/completions" -> {
                respondToModel(request, json.readTree(request.getRequestBody()));
                return;
            }
            default -> {
                request.sendResponseHeaders(404, -1);
                request.close();
                return;
            }
        }
        sendJson(request, reply);
    }

    /**
     * 在测试类路径提供 MCP 协议，断言 SDK 不向第三方携带游客上下文。
     *
     * @param exchange 回环 MCP 请求，响应直接写入连接
     * @param weather 是否为自建天气服务
     * @throws IOException 请求解析或响应写入失败
     */
    private void respondToMcp(HttpExchange exchange, boolean weather) throws IOException {
        if (!"POST".equals(exchange.getRequestMethod()) || (!weather && !"test-only".equals(param(exchange, "key")))) {
            exchange.sendResponseHeaders(405, -1);
            exchange.close();
            return;
        }
        JsonNode request = json.readTree(exchange.getRequestBody());
        String method = request.path("method").asText();
        if ("notifications/initialized".equals(method)) {
            exchange.sendResponseHeaders(202, -1);
            exchange.close();
            return;
        }
        Object result = switch (method) {
            case "initialize" -> Map.of("protocolVersion", "2025-03-26",
                    "serverInfo", Map.of("name", weather ? "weather-fixture" : "amap-fixture", "version", "1"),
                    "capabilities", Map.of("tools", Map.of("listChanged", false)));
            case "tools/list" -> Map.of("tools", weather ? weatherTools() : List.of("maps_text_search", "maps_search_detail",
                    "maps_around_search", "maps_direction_transit_integrated", "maps_schema_navi",
                    "maps_schema_personal_map").stream().map(name -> Map.of(
                    "name", name, "inputSchema", Map.of("type", "object"))).toList());
            case "tools/call" -> {
                JsonNode params = request.path("params");
                if (weather) {
                    Function<JsonNode, String> response = weatherResponse;
                    String report = response == null ? "" : response.apply(params);
                    yield Map.of("isError", report.isEmpty(),
                            "content", List.of(Map.of("type", "text", "text", report)));
                }
                String content = params.path("_meta").has("traceId") ? "" :
                        amapContent(params.path("name").asText(), params.path("arguments"));
                yield Map.of("isError", content.isEmpty(),
                        "content", List.of(Map.of("type", "text", "text", content)));
            }
            default -> Map.of();
        };
        sendJson(exchange, Map.of("jsonrpc", "2.0", "id", request.path("id"), "result", result));
    }

    /** 额外发布一个工具，验证游客模型不会拿到白名单以外的能力。 */
    private List<Map<String, Object>> weatherTools() {
        List<Map<String, Object>> tools = new ArrayList<>();
        for (String name : List.of("getWeather", "getWeatherForecast", "getWeatherForecastRange", "internalOnly")) {
            Map<String, Object> properties = new LinkedHashMap<>();
            properties.put("city", Map.of("type", "string"));
            if (name.startsWith("getWeather")) {
                properties.put("date", Map.of("type", "string", "format", "date"));
            }
            if ("getWeatherForecastRange".equals(name)) {
                properties.put("days", Map.of("type", "integer"));
            }
            tools.add(Map.of("name", name, "description", "回环天气：" + name,
                    "annotations", Map.of("readOnlyHint", true, "destructiveHint", false),
                    "inputSchema", Map.of("type", "object", "properties", properties,
                            "required", "getWeather".equals(name) ? List.of("city") : properties.keySet())));
        }
        return tools;
    }

    /**
     * 按官方工具分别返回地点 JSON、公交 JSON 或裸唤端链接，不复用 Web 服务的响应格式。
     *
     * @param tool 工具名
     * @param arguments 经 SDK 发送的工具参数
     * @return 固定响应文本，未知调用返回空串触发失败
     * @throws IOException 无法序列化测试数据
     */
    private String amapContent(String tool, JsonNode arguments) throws IOException {
        return switch (tool) {
            case "maps_text_search", "maps_around_search" -> {
                String keyword = arguments.path("keywords").asText();
                List<Map<String, String>> choices = new ArrayList<>();
                for (int i = 0; i < 8; i++) {
                    String name = switch (keyword) {
                        case "省博物馆", "市中心广场" -> keyword;
                        default -> keyword + i;
                    };
                    choices.add(Map.of("id", "B" + Integer.toUnsignedString(name.hashCode()),
                            "name", name, "address", "文化街"));
                }
                yield json.writeValueAsString(Map.of("pois", choices));
            }
            case "maps_search_detail" -> {
                String id = arguments.path("id").asText();
                boolean museum = id.equals("B" + Integer.toUnsignedString("省博物馆".hashCode()));
                yield json.writeValueAsString(Map.of("id", id, "city", "长沙市",
                        "name", museum ? "省博物馆" : "市中心广场", "address", "文化街",
                        "location", museum ? "112.99,28.21" : "112.97,28.19", "rating", "4.8"));
            }
            case "maps_direction_transit_integrated" -> {
                var bus = Map.of("name", "3路", "departure_stop", Map.of("name", "省博物馆"),
                        "arrival_stop", Map.of("name", "市中心广场"));
                var segment = Map.of("bus", Map.of("buslines", List.of(bus)), "railway", Map.of("name", "", "trip", ""));
                yield json.writeValueAsString(Map.of("origin", arguments.path("origin"),
                        "destination", arguments.path("destination"),
                        "transits", List.of(Map.of("duration", "1200", "segments", List.of(segment)))));
            }
            case "maps_schema_personal_map" ->
                    "amapuri://workInAmap/createWithToken?polymericId=mcp_0123456789abcdef0123456789abcdef&from=MCP";
            case "maps_schema_navi" -> "amapuri://navi?sourceApplication=amap_mcp&lon="
                    + arguments.path("lon").asText() + "&lat=" + arguments.path("lat").asText() + "&dev=1&style=2";
            default -> "";
        };
    }

    /** 将入参响应对象编码为 JSON，写入给定的请求连接；无返回值。 */
    private void sendJson(HttpExchange request, Object reply) throws IOException {
        byte[] bytes = json.writeValueAsBytes(reply);
        request.getResponseHeaders().set("Content-Type", "application/json");
        request.sendResponseHeaders(200, bytes.length);
        request.getResponseBody().write(bytes);
        request.close();
    }

    /**
     * 模拟模型的工具决策与结果续答，不在替身内代替 Agent 执行任何工具。无返回值，响应直接写入连接。
     *
     * @param request 本次模型请求的连接
     * @param body AgentScope 发出的完整请求，含消息、工具定义和流式开关
     */
    private void respondToModel(HttpExchange request, JsonNode body) throws IOException {
        Consumer<JsonNode> observer = modelObserver;
        if (observer != null) {
            observer.accept(body);
        }
        boolean stream = body.path("stream").asBoolean();
        JsonNode messages = body.path("messages");
        JsonNode last = messages.path(messages.size() - 1);
        // 专用异常场景：每次收到工具结果都继续查询，替身不主动停止，必须由真实 Harness 限制步数。
        // 空工作区且不指定城市，不会触发地图请求；变化的关键词避免被当成相同的工具调用提前合并。
        for (JsonNode message : messages) {
            if ("user".equals(message.path("role").asText())
                    && message.path("content").asText().contains(LOOP_QUESTION)) {
                sendTool(request, stream, "searchGuide", Map.of("keyword", "资料" + messages.size()));
                return;
            }
        }
        if ("tool".equals(last.path("role").asText())) {
            // 只有收到真实的候选地点后才给出推荐，避免直接回答也能通过工具闭环测试。
            String toolResult = last.path("content").asText();
            if (toolResult.contains("古建0")) {
                // 让模型替身读完第一轮的候选，再决定使用另一种工具，不由测试直接调用 Service。
                sendTool(request, stream, "planTrip", Map.of(
                        "city", "长沙", "travelers", 2, "days", 1, "keywords", List.of("古建")));
            } else if (toolResult.contains("展馆0")) {
                sendText(request, stream, "可以去", "展馆0。");
            } else {
                sendText(request, stream, "暂时没有", "可核实的资料。");
            }
            return;
        }

        JsonNode data = json.readTree(last.path("content").asText());
        // 排序是行程工具内部的独立结构化调用，不应再次发出 planTrip。
        if (data.has("requiredDays") && data.has("candidates")) {
            String content = json.writeValueAsString(arrange(data));
            sendCompletion(request, Map.of("role", "assistant", "content", content), "stop");
            return;
        }
        String question = data.path("question").asText();
        if (question.contains("闲聊")) {
            sendText(request, stream, "途中", "注意休息。");
        } else if (question.contains("记住")) {
            sendTool(request, stream, "rememberPreference", Map.of("preference", "不喜欢早起"));
        } else if (question.contains("展馆攻略")) {
            sendTool(request, stream, "searchGuide", Map.of("city", "长沙", "keyword", "展馆"));
        } else if (question.contains("省博物馆评分")) {
            sendTool(request, stream, "placeDetail", Map.of("city", "长沙", "place", "省博物馆"));
        } else if (question.contains("省博物馆附近")) {
            sendTool(request, stream, "searchNearby", Map.of("city", "长沙", "place", "省博物馆", "keyword", "湘菜"));
        } else if (question.contains("省博物馆到市中心广场")) {
            sendTool(request, stream, "queryTransit", Map.of("city", "长沙", "from", "省博物馆", "to", "市中心广场"));
        } else if (question.contains("古建攻略")) {
            sendTool(request, stream, "searchGuide", Map.of("city", "长沙", "keyword", "古建"));
        } else if (question.contains("核算预算")) {
            sendTool(request, stream, "quoteBudget", Map.of("budget", 2000, "perPerson", false));
        } else if (question.contains("大理五天后的天气") || question.contains("大理十天后的天气")) {
            LocalDate today = LocalDate.parse(data.path("today").asText());
            int daysAhead = question.contains("十天后") ? 10 : 5;
            sendTool(request, stream, "getWeatherForecast", Map.of("city", "大理", "date", today.plusDays(daysAhead).toString()));
        } else if (question.contains("最近7天的天气")) {
            // 只指定天数，城市和首日交给真实工具从行程与北京时间确定。
            sendTool(request, stream, "getWeatherForecastRange", Map.of("days", 7));
        } else if (question.contains("天气")) {
            sendTool(request, stream, "getWeather", Map.of("city", "长沙"));
        } else {
            sendTool(request, stream, "planTrip", planArguments(question));
        }
    }

    /**
     * 按 OpenAI 格式发出一次工具请求，参数始终以 JSON 字符串传输。无返回值，响应直接写入连接。
     *
     * @param request 回环连接
     * @param stream 是否分片响应
     * @param name 目标工具名
     * @param arguments 工具的平铺业务参数
     */
    private void sendTool(
            HttpExchange request,
            boolean stream,
            String name,
            Map<String, Object> arguments) throws IOException {
        String id = "call_" + UUID.randomUUID();
        String encoded = json.writeValueAsString(arguments);
        if (stream) {
            // 首片只有工具名、ID 和参数前缀；续片只有相同下标和参数余量，必须合并后才能执行。
            int split = encoded.length() / 2;
            Map<String, Object> first = Map.of(
                    "index", 0, "id", id, "type", "function",
                    "function", Map.of("name", name, "arguments", encoded.substring(0, split)));
            Map<String, Object> rest = Map.of("index", 0, "function", Map.of("arguments", encoded.substring(split)));
            sendStream(request, List.of(
                    Map.of("role", "assistant", "tool_calls", List.of(first)),
                    Map.of("tool_calls", List.of(rest))), "tool_calls");
            return;
        }
        Map<String, Object> tool = Map.of(
                "id", id, "type", "function",
                "function", Map.of("name", name, "arguments", encoded));
        sendCompletion(request, Map.of("role", "assistant", "tool_calls", List.of(tool)), "tool_calls");
    }

    /** 将入参两段正文写回连接；流式时额外模拟不能展示给用户的推理片段，无返回值。 */
    private void sendText(
            HttpExchange request,
            boolean stream,
            String first,
            String second) throws IOException {
        if (stream) {
            sendStream(request, List.of(
                    Map.of("reasoning_content", "不应展示的内部推理"),
                    Map.of("content", first),
                    Map.of("content", second)), "stop");
        } else {
            sendCompletion(request, Map.of("role", "assistant", "content", first + second), "stop");
        }
    }

    /** 把入参助手消息和结束原因写入请求连接的完整响应；无返回值。 */
    private void sendCompletion(
            HttpExchange request,
            Map<String, Object> message,
            String finishReason) throws IOException {
        sendJson(request, Map.of(
                "id", "r",
                "created", 1,
                "model", "fixture",
                "object", "chat.completion",
                "choices", List.of(Map.of("index", 0, "finish_reason", finishReason, "message", message))));
    }

    /** 将入参消息增量和结束原因逐帧写入 SSE 连接，最后发送完成标记；无返回值。 */
    private void sendStream(
            HttpExchange request,
            List<Map<String, Object>> deltas,
            String finishReason) throws IOException {
        request.getResponseHeaders().set("Content-Type", "text/event-stream;charset=UTF-8");
        request.sendResponseHeaders(200, 0);
        for (int index = 0; index <= deltas.size(); index++) {
            Map<String, Object> choice = index < deltas.size()
                    ? Map.of("index", 0, "delta", deltas.get(index))
                    : Map.of("index", 0, "delta", Map.of(), "finish_reason", finishReason);
            String item = json.writeValueAsString(Map.of(
                    "id", "chunk",
                    "created", 1,
                    "model", "fixture",
                    "object", "chat.completion.chunk",
                    "choices", List.of(choice)));
            request.getResponseBody().write(("data: " + item + "\n\n").getBytes(StandardCharsets.UTF_8));
            request.getResponseBody().flush();
        }
        request.getResponseBody().write("data: [DONE]\n\n".getBytes(StandardCharsets.UTF_8));
        request.close();
    }

    /** 按入参测试问题构造 planTrip 参数；返回单层对象，未提供的规划条件保持缺省。 */
    private Map<String, Object> planArguments(String question) {
        if (question.contains("室内")) {
            return Map.of("change", true, "day", 2, "period", "AFTERNOON",
                    "onlyIfRain", question.contains("下雨"), "keywords", List.of("室内展馆"));
        }
        if (question.contains("大理")) {
            return Map.of("city", "大理", "travelers", 2, "days", 5,
                    "budget", 5000, "keywords", List.of("公园"));
        }
        if (question.contains("北京")) {
            return Map.of("city", "北京", "travelers", 2, "days", 3);
        }
        if (question.contains("长沙")) {
            return Map.of("city", "长沙", "days", 3);
        }
        return Map.of("travelers", 2, "budget", 2000, "keywords", List.of("历史街区"));
    }

    /** 根据入参候选和指定日期返回排序及单价，不在测试模型内计算总价。 */
    private Object arrange(JsonNode data) {
        List<Object> stops = new ArrayList<>();
        boolean change = "AFTERNOON".equals(data.path("period").asText());
        int index = 0;
        for (JsonNode requiredDay : data.path("requiredDays")) {
            int day = requiredDay.asInt();
            if (!change) {
                stops.add(Map.of("day", day, "start", "09:00", "end", "10:00", "index", index++,
                        "ticket", day == 1 ? 60 : 0, "reason", "参观街区"));
            }
            stops.add(Map.of("day", day, "start", "14:00", "end", "16:00", "index", index++,
                    "ticket", change ? 60 : day == 2 ? 40 : 0, "reason", "午后散步"));
        }
        return Map.of("stops", stops, "room", 300, "meal", 90, "traffic", 10);
    }

    /** 从请求及参数名读取查询参数，返回 UTF-8 解码后的值。 */
    private String param(HttpExchange request, String key) {
        return Arrays.stream(request.getRequestURI().getRawQuery().split("&"))
                .filter(parameter -> parameter.startsWith(key + "="))
                .map(parameter -> URLDecoder.decode(parameter.substring(key.length() + 1), StandardCharsets.UTF_8))
                .findFirst()
                .orElseThrow();
    }

    /** 关闭本地模拟服务。无入参，无返回值。 */
    @Override
    public void close() {
        server.stop(0);
    }

}
