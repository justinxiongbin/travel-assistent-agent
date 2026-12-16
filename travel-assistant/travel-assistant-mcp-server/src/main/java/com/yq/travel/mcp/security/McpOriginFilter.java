package com.yq.travel.mcp.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

/** 仅供服务间调用；不信任任何网页来源，也不允许浏览器预检。 */
@Slf4j
@Component
public class McpOriginFilter extends OncePerRequestFilter {

    /**
     * 在读取请求体前拦截浏览器请求，不记录原始来源。
     *
     * @param request 当前请求
     * @param response 拒绝时直接写入 HTTP 状态
     * @param chain 后续过滤链
     * @throws ServletException 下游处理失败
     * @throws IOException 下游读写失败
     */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        long started = System.nanoTime();
        if (request.getHeader(HttpHeaders.ORIGIN) != null) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            log.warn("MCP 拒绝请求：不接受浏览器来源，HTTP 状态403，耗时{}ms",
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            return;
        }
        chain.doFilter(request, response);
    }

}
