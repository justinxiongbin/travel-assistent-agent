package com.yq.travel.mcp.model;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;

/**
 * 天气工具的公报。不能确定是否下雨时明确返回 rainy: null，不把不可用当成无雨。
 *
 * @param city 查询的城市或区县
 * @param date 北京时间的目标日期
 * @param forecast 降雨、未提示降雨或不可用
 * @param simulated 是否为模拟数据
 * @param source 数据来源与完整归因声明
 * @param description 天气描述或不可用原因
 * @param reportedAt 实况观测时刻或预报首次获取时刻，不可用时为空
 * @param rainy 是否提示降雨，不可用时为空
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record Weather(
        String city,
        String date,
        Forecast forecast,
        boolean simulated,
        String source,
        String description,
        String reportedAt,
        Boolean rainy) {

    public static final String SOURCE = "和风天气";

    /**
     * 构造不可用结果，不伪造天气时间或降雨标记。
     *
     * @param city 已校验的城市或区县
     * @param date 目标日期
     * @param reason 可对外展示的不可用原因
     * @return 保留来源和查询条件的不可用结果
     */
    public static Weather unavailable(String city, LocalDate date, String reason) {
        return new Weather(city, date.toString(), Forecast.UNAVAILABLE, false, SOURCE, reason, null, null);
    }

}
