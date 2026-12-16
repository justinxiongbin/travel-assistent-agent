package com.yq.travel.agent.weather;

import java.time.LocalDate;

/**
 * 统一天气问答、改程与天气客户端的可查预报范围，避免各入口分别猜测预报天数。
 *
 * @param today 北京时间当日
 */
public record ForecastWindow(LocalDate today) {

    // 和风天气逐日预报包含北京时间今天，最远可查询九天后。
    public static final int DAYS = 10;

    /**
     * 取得目前可查询的最后一天。
     *
     * @return 含当天在内的十天预报截止日
     */
    public LocalDate lastDay() {
        return today.plusDays(DAYS - 1L);
    }

    /**
     * 判断目标日期是否在预报范围内。
     *
     * @param date 实际出游日期
     * @return 日期在当日至截止日之间时为真，两端均包含
     */
    public boolean covers(LocalDate date) {
        return !date.isBefore(today) && !date.isAfter(lastDay());
    }

    /**
     * 为范围外的日期生成可操作的说明，不把日期限制误报为网络故障。
     *
     * @param city 目的地
     * @param date 不在范围内的查询日期
     * @return 对过去日期说明不支持历史天气，对将来日期给出最早查询日
     */
    public String explain(String city, LocalDate date) {
        String range = "当前可查的预报日期为" + today + "至" + lastDay() + "（北京时间）。";
        if (date.isBefore(today)) {
            return date + "已过去，暂不支持查询" + city + "的历史天气。" + range;
        }
        return city + date + "的天气还不在预报范围内。" + range + "最早可在" + date.minusDays(DAYS - 1L) + "再查。";
    }

}
