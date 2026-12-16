package com.yq.travel.agent.amap;

import com.yq.travel.agent.common.AgentFailure;
import com.yq.travel.framework.exception.VisitorException;
import io.agentscope.core.tool.mcp.McpClientBuilder;
import io.agentscope.core.tool.mcp.McpClientWrapper;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** 仅调用高德官方 MCP 白名单工具，客户端及工具发现缓存由 AgentScope 管理。 */
@Slf4j
@Component
public class AmapMcpClient implements AutoCloseable {

    private static final URI ENDPOINT = URI.create("https://mcp.amap.com/mcp");

    private static final Set<String> ALLOWED = Set.of(
            "maps_text_search", "maps_around_search", "maps_search_detail",
            "maps_direction_transit_integrated", "maps_schema_personal_map", "maps_schema_navi");

    private final McpClientWrapper client;

    private final Mono<Void> initialization;

    /**
     * 使用服务端的高德 Web 服务密钥配置独立客户端，不复用天气服务地址。
     *
     * @param key 高德 Web 服务 Key
     */
    @Autowired
    public AmapMcpClient(@Value("${TRAVEL_ASSISTANT_AMAP_WEB_KEY:}") String key) {
        this(key, ENDPOINT);
    }

    /**
     * 构造延迟握手的 Streamable HTTP 客户端，测试仅允许替换为本机回环服务。
     *
     * @param key 服务端密钥，隔离测试使用虚构值
     * @param endpoint 官方服务或回环测试端点
     */
    public AmapMcpClient(String key, URI endpoint) {
        if (!ENDPOINT.equals(endpoint) && !("http".equals(endpoint.getScheme())
                && "127.0.0.1".equals(endpoint.getHost()) && endpoint.getUserInfo() == null)) {
            throw new IllegalArgumentException("不支持的高德 MCP 地址");
        }
        if (key == null || key.isBlank()) {
            client = null;
            initialization = Mono.empty();
            return;
        }
        // 密钥只进入客户端传输配置，不拼入日志或工具参数。禁止把游客请求上下文透传到第三方。
        client = McpClientBuilder.create("amap")
                .streamableHttpTransport(endpoint.toString())
                .queryParam("key", key.strip())
                .customizeStreamableHttpClient(builder -> builder.connectTimeout(Duration.ofSeconds(3)))
                .initializationTimeout(Duration.ofSeconds(5))
                .timeout(Duration.ofSeconds(8))
                .propagateMeta(false)
                .buildSync();
        // 共享并发首请求的握手；失败后短暂退避，后续调用允许重新发现。
        initialization = Mono.defer(client::initialize).timeout(Duration.ofSeconds(7)).cache(Duration.ofSeconds(3));
    }

    /**
     * 调用已发现且允许访问的官方工具，返回值必须由对应业务层进一步校验。
     *
     * @param toolName 由业务代码指定的固定工具名
     * @param arguments 已按用途裁剪的工具参数
     * @return 高德工具的单条文本结果（JSON 或唤端链接）
     */
    public String call(String toolName, Map<String, Object> arguments) {
        if (!ALLOWED.contains(toolName)) {
            // 白名单以外的名称可能来自不可信输入，不能直接输出。
            log.warn("拒绝调用高德官方远程 MCP：工具不在允许范围内");
            throw new IllegalArgumentException("未开放该高德工具");
        }
        long started = System.nanoTime();
        log.info("开始调用高德官方远程 MCP 工具 {}", toolName);
        if (client == null) {
            log.warn("高德官方远程 MCP 工具 {} 调用失败，原因：服务未配置，返回状态502，耗时{}ms",
                    toolName, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            throw new VisitorException(502, "高德地图服务尚未配置");
        }
        String stage = "建立连接并发现工具";
        try {
            if (!client.isInitialized()) {
                log.info("开始与高德官方远程 MCP 握手并发现工具");
                initialization.block();
                log.info("高德官方远程 MCP 握手和工具发现成功，耗时{}ms",
                        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            }
            stage = "在已发现的工具中查找目标工具";
            if (client.getCachedTool(toolName) == null) {
                throw new IllegalStateException("Tool unavailable");
            }

            // 不自动重放调用，尤其不能在超时后重复生成包含用户行程的专属地图。
            stage = "请求远程工具";
            CallToolResult result = client.callTool(toolName, arguments, Map.of()).block(Duration.ofSeconds(9));
            stage = result != null && Boolean.TRUE.equals(result.isError()) ? "远程工具返回错误" : "响应内容校验";
            if (result == null || Boolean.TRUE.equals(result.isError()) || result.content() == null
                    || result.content().size() != 1 || !(result.content().get(0) instanceof TextContent content)
                    || content.text() == null || content.text().isBlank() || content.text().length() > 1_048_576) {
                throw new IllegalStateException("Invalid tool response");
            }
            log.info("高德官方远程 MCP 工具 {} 成功返回文本，耗时{}ms", toolName,
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            return content.text().strip();
        } catch (RuntimeException ex) {
            // 异常消息、堆栈以及工具返回值可能含 key、位置和一次性链接，不能记录或回传。
            AgentFailure failure = AgentFailure.from(ex);
            log.warn("高德官方远程 MCP 工具 {} 调用失败，环节：{}，原因：{}，异常类型{}，返回状态{}，耗时{}ms",
                    toolName, stage, failure.reason(), failure.type(), failure.timeout() ? 504 : 502,
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            throw failure.timeout() ? new VisitorException(504, "高德地图查询超时，请稍后重试")
                    : new VisitorException(502, "高德地图服务暂不可用，请稍后重试");
        }
    }

    /** 服务停止时释放 AgentScope MCP 客户端及其传输资源。 */
    @Override
    public void close() {
        if (client != null) {
            client.close();
        }
    }

}
