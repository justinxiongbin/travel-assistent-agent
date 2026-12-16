package com.yq.travel.api.common;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;

/** 在游客请求、同步 SSE 和行程助手之间共享服务端生成的追踪标识。 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ApiTraceFilter extends OncePerRequestFilter {

    private static final String TRACE_KEY = "traceId";

    private static final String START_LOGGED = ApiTraceFilter.class.getName() + ".started";

    /**
     * 为本次请求建立独立的日志上下文，响应完成后恢复线程原有的追踪标识。
     *
     * @param request 当前游客请求
     * @param response 写入追踪响应头的 HTTP 响应
     * @param filterChain 后续过滤器和请求处理器
     * @throws ServletException 请求处理失败时原样传递
     * @throws IOException 读写连接失败时原样传递
     */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        long started = System.nanoTime();
        String previous = MDC.get(TRACE_KEY);
        // 不信任客户端传来的追踪头，避免伪造关联关系或注入日志。
        String traceId = UUID.randomUUID().toString().replace("-", "");
        MDC.put(TRACE_KEY, traceId);
        try {
            response.setHeader("X-Trace-Id", traceId);
            // 请求体只由 MVC 读取一次，解析成功后由 ApiRequestLogAspect 在控制器执行前记录入参。
            boolean completed = false;
            try {
                filterChain.doFilter(request, response);
                completed = true;
            } catch (IOException | ServletException | RuntimeException ex) {
                // 仅记录绕过 MVC 异常处理器的失败，不能把原始地址或容器异常内容写入日志。
                String phase = request.getAttribute(START_LOGGED) == null ? "请求分派" : "控制器执行或响应写出";
                String reason = ex instanceof IOException ? "请求或响应读写中断" : "请求处理链异常退出";
                log.error("游客请求中断，阶段={}，原因={}，错误类型={}，响应已提交={}",
                        phase, reason, ex.getClass().getSimpleName(), response.isCommitted());
                throw ex;
            } finally {
                // 参数绑定失败或路径未匹配时不会进入控制器，不尝试读取残留请求体。
                if (request.getAttribute(START_LOGGED) == null) {
                    log.info("游客请求未进入控制器，方法={}，路径={}，入参=未解析", method(request), route(request));
                }
                int status = !completed && !response.isCommitted() && response.getStatus() < 400
                        ? HttpServletResponse.SC_INTERNAL_SERVER_ERROR : response.getStatus();
                // 已建流的 HTTP 状态不能代表问答成功，业务结果以同一追踪号下的 SSE 事件为准。
                log.info("游客请求结束，方法={}，路由={}，HTTP 状态={}，耗时{}ms", method(request), route(request), status,
                        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            }
        } finally {
            // 请求线程会被复用；保留其他组件已有的 MDC 字段。
            if (previous == null) {
                MDC.remove(TRACE_KEY);
            } else {
                MDC.put(TRACE_KEY, previous);
            }
        }
    }

    /**
     * 使用已匹配的接口路径和经过白名单筛选的参数记录本次调用。
     *
     * @param request 正在处理的请求
     * @param parameters 脱敏后的业务参数，不包含请求头、原始请求体或查询串
     */
    static void logStart(HttpServletRequest request, Map<String, Object> parameters) {
        request.setAttribute(START_LOGGED, Boolean.TRUE);
        log.info("游客请求开始，方法={}，路径={}，入参={}", method(request), route(request), parameters);
    }

    /**
     * 限定可写入日志的 HTTP 方法，避免回显自定义方法名。
     *
     * @param request 当前请求
     * @return 标准方法名或固定占位文本
     */
    private static String method(HttpServletRequest request) {
        return switch (request.getMethod()) {
            case "GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "HEAD" -> request.getMethod();
            default -> "其他";
        };
    }

    /**
     * 只使用 Spring MVC 匹配的 API 路径，避免原始地址携带凭据和查询参数。
     *
     * @param request 已完成路径匹配或被框架拒绝的请求
     * @return 接口路径模板或未匹配提示
     */
    private static String route(HttpServletRequest request) {
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        return pattern instanceof String path && path.startsWith("/api/v1/") ? path : "未匹配游客接口";
    }

}
