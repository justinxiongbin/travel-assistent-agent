package com.yq.travel.agent.planning;

import com.yq.travel.agent.weather.WeatherTools;
import io.agentscope.core.tool.mcp.McpClientWrapper;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.JsonSchema;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 本轮只读视图：AgentScope 按服务端发现的名称和描述注册 McpTool。
 * 不持有底层连接的所有权，也不把本轮行程和答复存进共享客户端。
 */
final class WeatherMcpSession extends McpClientWrapper {

    private final WeatherTools weather;
    private final TravelLookupTools lookup;
    private volatile String answer;

    WeatherMcpSession(WeatherTools weather, TravelLookupTools lookup) {
        super("weather");
        this.weather = weather;
        this.lookup = lookup;
        setPropagateMeta(false);
    }

    @Override
    public Mono<Void> initialize() {
        return weather.discover().doOnNext(tools -> {
            for (Tool tool : tools) {
                if (tool.annotations() != null && Boolean.TRUE.equals(tool.annotations().readOnlyHint())
                        && tool.inputSchema() != null && tool.inputSchema().properties() != null) {
                    cachedTools.put(tool.name(), withTripContext(tool));
                }
            }
            initialized = true;
        }).then();
    }

    /** 城市可从行程继承，预报日期允许用行程天次代替；只修改本轮副本。 */
    private static Tool withTripContext(Tool tool) {
        JsonSchema schema = tool.inputSchema();
        Map<String, Object> properties = new LinkedHashMap<>(schema.properties());
        if (!WeatherTools.CURRENT.equals(tool.name()) && properties.containsKey("date")) {
            properties.put("day", Map.of("type", "integer", "minimum", 1,
                    "description", "行程第几天，可代替 date，不是连续天数"));
        }
        List<String> required = schema.required() == null ? List.of() : schema.required().stream()
                .filter(key -> !"city".equals(key) && !"date".equals(key)).toList();
        JsonSchema input = new JsonSchema("object", properties, required, false, schema.defs(), schema.definitions());
        return new Tool(tool.name(), tool.title(), tool.description(), input,
                tool.outputSchema(), tool.annotations(), tool.meta());
    }

    @Override
    public Mono<List<Tool>> listTools() {
        return Mono.just(List.copyOf(cachedTools.values()));
    }

    @Override
    public Mono<CallToolResult> callTool(String name, Map<String, Object> args) {
        return callTool(name, args, Map.of());
    }

    @Override
    public Mono<CallToolResult> callTool(String name, Map<String, Object> args, Map<String, Object> meta) {
        // 同步天气客户端可能阻塞，不占用推理事件线程。出站元数据由 WeatherTools 单独构造。
        return Mono.fromCallable(() -> {
            Tool tool = cachedTools.get(name);
            if (tool == null || args == null || !tool.inputSchema().properties().keySet().containsAll(args.keySet())
                    || !optional(args, "city", String.class) || !optional(args, "date", String.class)
                    || !optional(args, "day", Integer.class) || !optional(args, "days", Integer.class)) {
                answer = "请核对天气查询的城市、日期和天数。";
            } else {
                answer = lookup.weatherCall(name, (String) args.get("city"), (String) args.get("date"),
                        (Integer) args.get("day"), (Integer) args.get("days"));
            }
            return CallToolResult.builder().addTextContent(answer).isError(false).build();
        }).subscribeOn(Schedulers.boundedElastic());
    }

    private static boolean optional(Map<String, Object> args, String key, Class<?> type) {
        return args.get(key) == null || type.isInstance(args.get(key));
    }

    String answer() {
        return answer;
    }

    @Override
    public void close() {
        cachedTools.clear();
        initialized = false;
    }
}
