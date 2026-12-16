package com.yq.travel.mcp.config;

import com.yq.travel.mcp.common.McpTrace;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStatelessServerTransport;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.function.EntityResponse;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

@Slf4j
@Configuration(proxyBeanMethods = false)
public class McpTransportConfiguration {

    private static final int MAX_REQUEST_BYTES = 16 * 1024;

    /**
     * 保留 Starter 的路由和协议处理，只在传输入口限制请求体。
     * SDK 绑定 arguments 时会把数组当成内部异常，并可能丢弃显式 null，须在转换前拒绝。
     *
     * @param transport Spring AI 的无状态传输服务
     * @param jsonMapper 用于读取协议字段的解析器
     * @return 带请求校验和脱敏日志的 MCP 路由
     */
    @Bean
    public RouterFunction<ServerResponse> webMvcStatelessServerRouterFunction(
            WebMvcStatelessServerTransport transport,
            JsonMapper jsonMapper) {
        return transport.getRouterFunction().filter((request, next) -> {
            long started = System.nanoTime();
            if (!HttpMethod.POST.equals(request.method())) {
                ServerResponse response = next.handle(request);
                logResponse(response, "非 POST 请求", started, jsonMapper);
                return response;
            }
            if (request.headers().contentType().filter(MediaType.APPLICATION_JSON::isCompatibleWith).isEmpty()) {
                return reject(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "请求类型不是 JSON", started);
            }
            byte[] body;
            try {
                body = request.servletRequest().getInputStream().readNBytes(MAX_REQUEST_BYTES + 1);
            } catch (IOException ex) {
                log.warn("MCP 读取请求体失败，异常类型{}，耗时{}ms", ex.getClass().getSimpleName(),
                        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
                throw ex;
            }
            if (body.length > MAX_REQUEST_BYTES) {
                return reject(HttpStatus.CONTENT_TOO_LARGE, "请求体超过 16 KB 限制", started);
            }
            JsonNode message;
            try {
                message = jsonMapper.readTree(body);
            } catch (JacksonException ex) {
                return reject(HttpStatus.BAD_REQUEST, "请求体不是有效的 JSON", started);
            }
            JsonNode params = message.path("params");
            // 仅从协议元数据取链路标识，方法名也只记录受信任的固定值。
            try (McpTrace ignored = new McpTrace(params.path("_meta").path("traceId").stringValue(""))) {
                String method = message.path("method").asString("");
                String operation = describeOperation(method, params);
                log.info("MCP 收到请求：{}", operation);
                if (!message.isObject() || !"2.0".equals(message.path("jsonrpc").asString(""))) {
                    return reject(HttpStatus.BAD_REQUEST, "消息不是单个 JSON-RPC 2.0 对象", started);
                }
                if (!params.isMissingNode() && !params.isObject()) {
                    return reject(HttpStatus.BAD_REQUEST, "协议参数必须是对象", started);
                }
                if ("tools/call".equals(method)) {
                    JsonNode arguments = params.path("arguments");
                    if (!arguments.isObject() || arguments.values().stream().anyMatch(JsonNode::isNull)) {
                        return reject(HttpStatus.BAD_REQUEST, "工具参数必须是对象且不能含空值", started);
                    }
                }
                try {
                    ServerResponse response = next.handle(ServerRequest.from(request).body(body).build());
                    logResponse(response, operation, started, jsonMapper);
                    return response;
                } catch (Exception ex) {
                    log.warn("MCP 协议处理异常：{}，异常类型{}，耗时{}ms", operation,
                            ex.getClass().getSimpleName(), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
                    throw ex;
                }
            }
        });
    }

    /**
     * 将协议操作映射为固定文案。只保留已注册的工具名，未知方法和工具名均不回显。
     *
     * @param method 未经信任的协议方法名
     * @param params 协议参数，仅用于匹配工具白名单
     * @return 可安全记录的操作说明
     */
    private static String describeOperation(String method, JsonNode params) {
        return switch (method) {
            case "initialize" -> "初始化连接（initialize）";
            case "notifications/initialized" -> "通知初始化完成（notifications/initialized）";
            case "ping" -> "检查连接（ping）";
            case "tools/list" -> "查询工具列表（tools/list）";
            case "tools/call" -> switch (params.path("name").asString("")) {
                case "getWeather" -> "远程调用天气工具 getWeather（tools/call）";
                case "getWeatherForecast" -> "远程调用天气工具 getWeatherForecast（tools/call）";
                case "getWeatherForecastRange" -> "远程调用天气工具 getWeatherForecastRange（tools/call）";
                default -> "远程调用未知工具（tools/call）";
            };
            default -> "未知协议方法";
        };
    }

    /**
     * 保持传输入口原有的空响应，不记录请求内容或异常原文。
     *
     * @param status HTTP 拒绝状态
     * @param reason 服务端固定的拒绝原因
     * @param started 接收请求的单调时钟起点
     * @return 拒绝请求的响应
     */
    private ServerResponse reject(HttpStatus status, String reason, long started) {
        log.warn("MCP 拒绝请求：{}，HTTP 状态{}，耗时{}ms", reason, status.value(),
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        return ServerResponse.status(status).build();
    }

    /**
     * 区分 HTTP、JSON-RPC 和工具级错误，避免把 HTTP 200 下的绑定失败误记为调用成功。
     *
     * @param response 框架生成的原始响应，不改写响应体
     * @param operation 白名单内的请求类型或固定占位符
     * @param started 接收请求的单调时钟起点
     * @param jsonMapper 仅用于检查响应信封的解析器
     */
    private void logResponse(
            ServerResponse response,
            String operation,
            long started,
            JsonMapper jsonMapper) {
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
        int status = response.statusCode().value();
        if (response.statusCode().isError()) {
            log.warn("MCP 传输层拒绝请求：{}，HTTP 状态{}，耗时{}ms", operation, status, elapsedMs);
            return;
        }
        if (response instanceof EntityResponse<?> entity && entity.entity() instanceof String body) {
            try {
                JsonNode envelope = jsonMapper.readTree(body);
                if (envelope.hasNonNull("error")) {
                    log.warn("MCP 请求失败：{}，HTTP 状态{}，JSON-RPC 错误码{}，耗时{}ms", operation, status,
                            envelope.at("/error/code").asInt(0), elapsedMs);
                    return;
                }
                if (envelope.at("/result/isError").asBoolean(false)) {
                    log.warn("MCP 请求失败：{}，工具参数绑定或执行失败，HTTP 状态{}，耗时{}ms",
                            operation, status, elapsedMs);
                    return;
                }
            } catch (JacksonException ignored) {
                // 日志解析不能影响框架正常返回。
                log.warn("MCP 无法解析响应状态：{}，HTTP 状态{}，耗时{}ms", operation, status, elapsedMs);
                return;
            }
        }
        log.info("MCP 请求完成：{}，HTTP 状态{}，耗时{}ms", operation, status, elapsedMs);
    }

}
