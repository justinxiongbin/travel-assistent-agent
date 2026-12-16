package com.yq.travel.mcp.model;

import java.util.List;

/**
 * 连续预报的 MCP 工具结果，缺少预报的日期也保留不可用条目。
 *
 * @param daily 按北京时间日期升序排列的每日预报
 */
public record ForecastRange(List<Weather> daily) {

    /** 和风天气十日预报将北京时间今天计为第 1 天。 */
    public static final int MAX_DAYS = 10;

}
