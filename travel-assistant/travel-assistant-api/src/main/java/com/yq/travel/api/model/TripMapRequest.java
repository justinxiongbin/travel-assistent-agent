package com.yq.travel.api.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.Map;
import java.util.Set;

/**
 * 只接受已保存行程的引用，不允许客户端自带地点、坐标、工具名称或跳转地址。
 *
 * @param tripId 本人已保存行程的公开标识
 * @param revision 客户端最近一次取得的行程修订号，从零开始
 * @param aiConsent 是否明确同意本次向高德发送行程地点
 * @param visitIndex 导航目标在整趟行程中的零基位置，导入个人地图时省略
 */
public record TripMapRequest(
        @NotBlank @Size(max = 36) String tripId,
        @PositiveOrZero int revision,
        boolean aiConsent,
        @PositiveOrZero Integer visitIndex) {

    private static final Set<String> FIELDS = Set.of("tripId", "revision", "aiConsent", "visitIndex");

    /**
     * 严格检查 JSON 字段和原始类型，避免小数索引被截断或字符串被当作授权。
     *
     * @param fields 原始 JSON 对象
     * @return 已按白名单解析的请求，缺少同意标记时按未授权处理
     * @throws IllegalArgumentException 包含额外字段、缺少行程引用或字段类型错误时抛出
     */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static TripMapRequest parse(Map<String, Object> fields) {
        if (!FIELDS.containsAll(fields.keySet())
                || !(fields.get("tripId") instanceof String tripId)
                || !(fields.get("revision") instanceof Integer revision)
                || fields.get("aiConsent") != null && !(fields.get("aiConsent") instanceof Boolean)
                || fields.get("visitIndex") != null && !(fields.get("visitIndex") instanceof Integer)) {
            throw new IllegalArgumentException("请核对行程地图参数");
        }
        return new TripMapRequest(tripId, revision, Boolean.TRUE.equals(fields.get("aiConsent")),
                (Integer) fields.get("visitIndex"));
    }

    /**
     * 避免请求摘要泄露行程标识或访问位置。
     *
     * @return 不含行程信息的固定摘要
     */
    @Override
    public String toString() {
        return "TripMapRequest[redacted]";
    }

}
