package com.yq.travel.mcp.service.weather;

import com.yq.travel.mcp.model.Weather;

import java.time.LocalDate;
import java.util.List;

/** 从和风天气获取并校验国内城市的实况与预报。 */
public interface WeatherService {

    /**
     * 获取指定地区的当前实况或某日预报。
     *
     * @param city 已校验的目的地城市或区县名
     * @param date 北京时间目标日期
     * @param forecast 是否查询逐日预报
     * @return 核验后的天气；无法核实时返回明确不可用的结果
     */
    Weather lookup(String city, LocalDate date, boolean forecast);

    /**
     * 在同一份逐日公报中查询连续多天，不对缺失日期单独发起请求。
     *
     * @param city 已校验的目的地城市或区县名
     * @param date 北京时间首日
     * @param days 含首日在内的天数
     * @return 按请求日期升序排列的每日结果，未取得的日期明确不可用
     */
    List<Weather> lookupRange(String city, LocalDate date, int days);

}
