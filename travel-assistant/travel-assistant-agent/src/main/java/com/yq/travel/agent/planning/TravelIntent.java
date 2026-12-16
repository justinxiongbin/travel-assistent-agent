package com.yq.travel.agent.planning;

import java.util.List;

/** 行程工具的输入约束，不再承担 Agent 意图分类或工具路由。 */
public record TravelIntent(
        boolean change,
        String city,
        Integer travelers,
        Integer days,
        Integer budget,
        Boolean perPerson,
        String date,
        Integer day,
        String period,
        boolean onlyIfRain,
        boolean keepVisits,
        List<String> keywords) {

    /**
     * 在调用地图、预报前验证可能发送给外部服务的参数。
     *
     * @return 已通过范围和格式检查的规划条件
     */
    TravelIntent checked() {
        if ((city != null && !validPlace(city, 20))
                || (period != null && !List.of("DAY", "MORNING", "AFTERNOON", "EVENING").contains(period))
                || (keywords != null && (keywords.size() > 8
                || keywords.stream().anyMatch(keyword -> !validPlace(keyword, 32))))) {
            throw new IllegalArgumentException();
        }
        return this;
    }

    /**
     * 限制位置查询仅外发短地名，拒绝联系方式、网址和控制字符。
     *
     * @param value 待验证的地名或关键词
     * @param limit 最大字符长度
     * @return 是否可用于地理查询
     */
    static boolean validPlace(String value, int limit) {
        return value != null && !value.isBlank() && value.length() <= limit
                && value.chars().noneMatch(Character::isISOControl)
                && !value.matches(".*(?:[0-9]{7,}|[@{}<>]|://).*");
    }

    /**
     * 去掉重复的高德搜索词，保留用户选择的顺序。
     *
     * @return 非空关键词集合；未指定时为空列表
     */
    List<String> terms() {
        return keywords == null ? List.of() : keywords.stream().map(String::strip).distinct().toList();
    }

}
