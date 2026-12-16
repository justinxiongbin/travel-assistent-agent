package com.yq.travel.mcp.service.weather.impl;

import com.yq.travel.mcp.model.Forecast;
import com.yq.travel.mcp.model.Weather;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

/** 校验和风天气 v1 实况与逐日预报，按天气现象编码而非自由文案判断降雨。 */
@Slf4j
final class WeatherBulletin {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss").withZone(ZONE);

    private static final String INVALID_DATA = "未取得可核验的和风天气数据";

    private static final String INVALID_TIME = "未取得近期发布的天气信息";

    private static final Pattern UNSAFE_TEXT = Pattern.compile("[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}<>]");

    private static final Pattern URI_PREFIX = Pattern.compile("^[A-Za-z][A-Za-z0-9+.-]*:(?=\\S)");

    /** 公报解析无状态，不允许构造实例。 */
    private WeatherBulletin() {
    }

    /**
     * 按请求类型校验天气数据及归因信息，命中缓存时也要重新检查日期和时效。
     *
     * @param body 和风天气 v1 原始响应
     * @param city 已唯一定位的目的地
     * @param date 北京时间的目标日期
     * @param forecast 是否查询逐日预报
     * @param fetchedAt 首次获取该份响应的时刻，不能用缓存读取时间代替
     * @return 经过核验的天气；无法核实时不推测晴雨
     */
    static Weather parse(
            JsonNode body,
            String city,
            LocalDate date,
            boolean forecast,
            Instant fetchedAt) {
        if (body == null || !body.isObject()) {
            log.warn("天气不可用：和风天气响应不是有效对象");
            return Weather.unavailable(city, date, INVALID_DATA);
        }
        String source = source(body.path("metadata"), forecast);
        if (source == null) {
            log.warn("天气不可用：和风天气归因信息无法安全完整展示");
            return Weather.unavailable(city, date, INVALID_DATA);
        }
        if (forecast) {
            return forecast(body.path("days"), city, date, source, fetchedAt);
        }

        // 实况必须采用上游的有效时间。刚刚取得的旧实况也不能当成今天的天气。
        Instant observed = time(body.path("validTime"));
        if (!recent(observed, 3)) {
            log.warn("天气不可用：实况有效时间无效、距今已超过3小时或超前5分钟以上");
            return Weather.unavailable(city, date, INVALID_TIME);
        }
        if (!date.equals(observed.atZone(ZONE).toLocalDate())) {
            log.warn("天气不可用：实况日期与目标日期不一致");
            return Weather.unavailable(city, date, "今日实况暂未更新");
        }
        Sky sky = sky(body.path("condition").path("code"));
        if (sky == null) {
            log.warn("天气不可用：实况天气现象编码缺失或无法识别");
            return Weather.unavailable(city, date, INVALID_DATA);
        }
        BigDecimal temperature = celsius(body.path("temperature"));
        String text = sky.name() + (temperature == null ? "" : " " + temperature.toPlainString() + "℃");
        return new Weather(city, date.toString(), sky.rainy() ? Forecast.RAIN : Forecast.NO_RAIN, false,
                source, text, TIME.format(observed), sky.rainy());
    }

    /**
     * 逐日预报按北京时间匹配唯一目标日，分别判断白天、夜间天气。
     *
     * @param days 逐日预报数组
     * @param city 已定位的目的地
     * @param date 北京时间的目标日期
     * @param source 附带归因声明的来源
     * @param fetchedAt 该份预报的首次获取时间
     * @return 目标日预报或不可用原因
     */
    private static Weather forecast(
            JsonNode days,
            String city,
            LocalDate date,
            String source,
            Instant fetchedAt) {
        if (!days.isArray()) {
            log.warn("天气不可用：和风天气逐日预报缺少有效的日期列表");
            return Weather.unavailable(city, date, INVALID_DATA);
        }
        // v1 不提供预报发布时间；用首次获取时间控制公报时效，不能使用预报目标日或当前时刻。
        if (!recent(fetchedAt, 18)) {
            log.warn("天气不可用：预报获取时间无效、距今已超过18小时或超前5分钟以上");
            return Weather.unavailable(city, date, INVALID_TIME);
        }
        JsonNode selected = null;
        for (JsonNode item : days) {
            Instant start = time(item.path("forecastStartTime"));
            if (start == null || !date.equals(start.atZone(ZONE).toLocalDate())) {
                continue;
            }
            if (selected != null) {
                log.warn("天气不可用：公报中存在重复的目标日预报");
                return Weather.unavailable(city, date, INVALID_DATA);
            }
            selected = item;
        }
        if (selected == null) {
            log.info("天气不可用：公报中没有目标日期{}的预报", date);
            return Weather.unavailable(city, date, "暂时没有该日预报");
        }

        JsonNode daytime = selected.path("daytime");
        JsonNode nighttime = selected.path("nighttime");
        Sky day = sky(daytime.path("condition").path("code"));
        Sky night = sky(nighttime.path("condition").path("code"));
        if (day == null || night == null) {
            log.warn("天气不可用：白天或夜间天气现象编码缺失或无法识别");
            return Weather.unavailable(city, date, INVALID_DATA);
        }
        // 降水还可能是雪，概率只供游客参考，不能据此触发按雨改程。
        String text = "白天" + day.name() + probability(daytime) + "，夜间" + night.name() + probability(nighttime);
        BigDecimal min = celsius(selected.path("temperatureMin"));
        BigDecimal max = celsius(selected.path("temperatureMax"));
        if (min != null && max != null && min.compareTo(max) <= 0) {
            text += "，最低" + min.toPlainString() + "℃，最高" + max.toPlainString() + "℃";
        }
        boolean rainy = day.rainy() || night.rainy();
        return new Weather(city, date.toString(), rainy ? Forecast.RAIN : Forecast.NO_RAIN, false,
                source, text, TIME.format(fetchedAt), rainy);
    }

    /**
     * 按原顺序保留全部和风天气归因声明，非法内容不能通过删除或截断来绕过校验。
     *
     * @param metadata 响应中的元数据
     * @param forecast 是否为预报
     * @return 可直接展示的来源，归因结构异常时返回 null
     * @see <a href="https://dev.qweather.com/docs/terms/attribution/">和风天气注明来源要求</a>
     */
    private static String source(JsonNode metadata, boolean forecast) {
        String title = Weather.SOURCE + (forecast ? " · 预报" : " · 实况");
        if (metadata.isMissingNode()) {
            return title;
        }
        if (!metadata.isObject()) {
            return null;
        }
        JsonNode attributions = metadata.path("attributions");
        if (attributions.isMissingNode()) {
            return title;
        }
        if (!attributions.isArray()) {
            return null;
        }
        StringBuilder result = new StringBuilder(title);
        for (JsonNode attribution : attributions) {
            if (!attribution.isString() || !safeAttribution(attribution.asString())) {
                return null;
            }
            result.append('\n').append(attribution.asString());
        }
        return result.toString();
    }

    /**
     * 只允许单行纯文本或不带用户凭据的 HTTP(S) 网址。
     *
     * @param text 上游单条归因声明原文
     * @return 可以按原文展示时为真
     */
    private static boolean safeAttribution(String text) {
        if (text.isBlank() || UNSAFE_TEXT.matcher(text).find()) {
            return false;
        }
        String value = text.strip();
        if (!URI_PREFIX.matcher(value).find()) {
            return true;
        }
        try {
            URI uri = URI.create(value);
            return ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && uri.getUserInfo() == null;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    /**
     * 解析带时区的 ISO 时间，防止按服务器本地时区误选日期。
     *
     * @param field 上游时间字段
     * @return 对应时刻，缺失或格式不符时返回 null
     */
    private static Instant time(JsonNode field) {
        try {
            return OffsetDateTime.parse(field.asString("")).toInstant();
        } catch (DateTimeException ex) {
            // 解析异常可能回显原始数据，交给调用方按固定原因记录。
            return null;
        }
    }

    /**
     * 检查时效，最多允许时钟超前五分钟。
     *
     * @param value 实况有效时间或预报首次获取时间
     * @param hours 允许的最大小时数
     * @return 时间是否有效且在允许范围内
     */
    private static boolean recent(Instant value, int hours) {
        Instant now = Instant.now();
        return value != null && !value.isBefore(now.minus(Duration.ofHours(hours)))
                && !value.isAfter(now.plus(Duration.ofMinutes(5)));
    }

    /**
     * 读取时段的降水概率，缺失或超出区间时不补零。
     *
     * @param period 白天或夜间的预报对象
     * @return 百分数提示，无法确认时为空串
     */
    private static String probability(JsonNode period) {
        JsonNode value = period.path("precipitation").path("probability");
        if (!value.isNumber()) {
            return "";
        }
        double fraction = value.doubleValue();
        if (!Double.isFinite(fraction) || fraction < 0 || fraction > 1) {
            return "";
        }
        BigDecimal percent = BigDecimal.valueOf(fraction).movePointRight(2);
        return "（降水概率" + percent.setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + "%）";
    }

    /**
     * 只读取上游明确标为摄氏度的合理数值。
     *
     * @param field 实况温度或逐日最低、最高温度节点
     * @return 最多一位小数的摄氏温度，无效时省略
     */
    private static BigDecimal celsius(JsonNode field) {
        JsonNode value = field.path("value");
        if (!"°C".equals(field.path("unit").asString("")) || !value.isNumber()) {
            return null;
        }
        double degrees = value.doubleValue();
        if (!Double.isFinite(degrees) || Math.abs(degrees) >= 100) {
            return null;
        }
        return BigDecimal.valueOf(degrees).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros();
    }

    /**
     * 按和风天气 v1 现象码生成中文描述，未知和新增编码不得默认为无雨。
     *
     * @param code 实况或昼夜预报中的 condition.code
     * @return 已识别的天气现象，未知时返回 null
     * @see <a href="https://dev.qweather.com/docs/api/weather/weather-conditions/">和风天气现象码表</a>
     */
    private static Sky sky(JsonNode code) {
        if (!code.isString()) {
            return null;
        }
        return switch (code.asString()) {
            case "100" -> new Sky("晴", false);
            case "101" -> new Sky("多云", false);
            case "102" -> new Sky("少云", false);
            case "103" -> new Sky("晴间多云", false);
            case "104" -> new Sky("阴", false);
            case "300" -> new Sky("阵雨", true);
            case "301" -> new Sky("强阵雨", true);
            case "302" -> new Sky("雷阵雨", true);
            case "303" -> new Sky("强雷阵雨", true);
            case "304" -> new Sky("雷阵雨伴有冰雹", true);
            case "305" -> new Sky("小雨", true);
            case "306" -> new Sky("中雨", true);
            case "307" -> new Sky("大雨", true);
            case "308" -> new Sky("极端降雨", true);
            case "309" -> new Sky("毛毛雨/细雨", true);
            case "310" -> new Sky("暴雨", true);
            case "311" -> new Sky("大暴雨", true);
            case "312" -> new Sky("特大暴雨", true);
            case "313" -> new Sky("冻雨", true);
            case "314" -> new Sky("小到中雨", true);
            case "315" -> new Sky("中到大雨", true);
            case "316" -> new Sky("大到暴雨", true);
            case "317" -> new Sky("暴雨到大暴雨", true);
            case "318" -> new Sky("大暴雨到特大暴雨", true);
            case "399" -> new Sky("雨", true);
            case "400" -> new Sky("小雪", false);
            case "401" -> new Sky("中雪", false);
            case "402" -> new Sky("大雪", false);
            case "403" -> new Sky("暴雪", false);
            case "404" -> new Sky("雨夹雪", true);
            case "405" -> new Sky("雨雪天气", true);
            case "406" -> new Sky("阵雨夹雪", true);
            case "407" -> new Sky("阵雪", false);
            case "408" -> new Sky("小到中雪", false);
            case "409" -> new Sky("中到大雪", false);
            case "410" -> new Sky("大到暴雪", false);
            case "499" -> new Sky("雪", false);
            case "500" -> new Sky("薄雾", false);
            case "501" -> new Sky("雾", false);
            case "502" -> new Sky("霾", false);
            case "503" -> new Sky("扬沙", false);
            case "504" -> new Sky("浮尘", false);
            case "507" -> new Sky("沙尘暴", false);
            case "508" -> new Sky("强沙尘暴", false);
            case "509" -> new Sky("浓雾", false);
            case "510" -> new Sky("强浓雾", false);
            case "511" -> new Sky("中度霾", false);
            case "512" -> new Sky("重度霾", false);
            case "513" -> new Sky("严重霾", false);
            case "514" -> new Sky("大雾", false);
            case "515" -> new Sky("特强浓雾", false);
            case "900" -> new Sky("热", false);
            case "901" -> new Sky("冷", false);
            default -> null;
        };
    }

    /**
     * 已确认的天气现象。
     *
     * @param name 规范中文名称
     * @param rainy 是否提示降雨
     */
    private record Sky(String name, boolean rainy) {

    }

}
