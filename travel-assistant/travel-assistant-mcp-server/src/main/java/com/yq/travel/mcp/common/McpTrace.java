package com.yq.travel.mcp.common;

import org.slf4j.MDC;

import java.util.regex.Pattern;

/** 在传输线程和工具线程分别绑定同一条链路，不依赖线程池继承 MDC。 */
public final class McpTrace implements AutoCloseable {

    private static final String KEY = "traceId";

    private static final Pattern TRACE_ID = Pattern.compile("[0-9a-f]{32}");

    private final String previous = MDC.get(KEY);

    /**
     * 只接受 API 生成的标识格式，忽略缺失或非法的元数据，不影响协议处理。
     *
     * @param traceId 来自请求 _meta 的候选标识
     */
    public McpTrace(Object traceId) {
        if (traceId instanceof String value && TRACE_ID.matcher(value).matches()) {
            MDC.put(KEY, value);
        } else {
            // 握手、发现等独立请求不应沿用线程上其他调用的标识。
            MDC.remove(KEY);
        }
    }

    /** 恢复进入作用域前的链路标识，防止嵌套调用或线程复用时串号。 */
    @Override
    public void close() {
        if (previous == null) {
            MDC.remove(KEY);
        } else {
            MDC.put(KEY, previous);
        }
    }

}
