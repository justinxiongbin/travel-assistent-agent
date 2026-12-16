package com.yq.travel.mcp.service.weather.impl;

import com.yq.travel.mcp.model.Forecast;
import com.yq.travel.mcp.model.Weather;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 以和风天气 v1 本地样例核对日期、时效、归因展示与降雨判定，不访问外网。 */
class WeatherBulletinTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss");

    private static final String INVALID_DATA = "未取得可核验的和风天气数据";

    private static final String INVALID_TIME = "未取得近期发布的天气信息";

    private final OffsetDateTime now = OffsetDateTime.now(ZoneId.of("Asia/Shanghai")).withNano(0);

    private final LocalDate today = now.toLocalDate();

    private final LocalDate target = today.plusDays(5);

    private final Instant fetchedAt = now.toInstant();

    /** 用实况有效时间和编码，不用缓存时间、降水类型或未核验的天气文案替代。 */
    @Test
    void usesConditionCodeAndValidTimeForCurrentWeather() {
        JsonNode body = JSON.readTree("""
                {"metadata":{"attributions":["https://developer.qweather.com/attribution.html"]},
                 "validTime":"%s","condition":{"code":"102","text":"暴雨"},
                 "precipitation":{"type":"rain"},"temperature":{"value":31.71,"unit":"°C"}}
                """.formatted(now.withOffsetSameInstant(ZoneOffset.UTC)));
        Weather weather = WeatherBulletin.parse(body, "大理", today, false, now.plusSeconds(5).toInstant());
        assertThat(weather).isEqualTo(new Weather("大理", today.toString(), Forecast.NO_RAIN, false,
                "和风天气 · 实况\nhttps://developer.qweather.com/attribution.html", "少云 31.7℃",
                TIME.format(now), false));
        assertUnavailable(WeatherBulletin.parse(body, "大理", target, false, fetchedAt), "今日实况暂未更新");
    }

    /** 逐一验证现象码，包括冻雨、雨夹雪和纯雪；未知码不能默认为无雨。 */
    @Test
    void separatesRainCodesFromSnowHazeAndOtherPhenomena() {
        for (String code : List.of("300", "301", "302", "303", "304", "305", "306", "307", "308", "309",
                "310", "311", "312", "313", "314", "315", "316", "317", "318", "399", "404", "405", "406")) {
            Weather weather = observation(code, now.toString());
            assertThat(weather.forecast()).as(code).isEqualTo(Forecast.RAIN);
            assertThat(weather.rainy()).as(code).isTrue();
        }
        for (String code : List.of("100", "101", "102", "103", "104", "400", "401", "402", "403", "407", "408",
                "409", "410", "499", "500", "501", "502", "503", "504", "507", "508", "509", "510", "511",
                "512", "513", "514", "515", "900", "901")) {
            Weather weather = observation(code, now.toString());
            assertThat(weather.forecast()).as(code).isEqualTo(Forecast.NO_RAIN);
            assertThat(weather.rainy()).as(code).isFalse();
        }
        for (String code : List.of("999", "319", "07", "未知", "")) {
            assertUnavailable(observation(code, now.toString()), INVALID_DATA);
        }
    }

    /** 实况超过三小时、超前五分钟、时间缺失或没有时区均不能用刚取得的时刻兜底。 */
    @Test
    void requiresRecentObservationWithTimeZone() {
        assertUnavailable(observation("305", now.minusHours(3).minusMinutes(1).toString()), INVALID_TIME);
        assertUnavailable(observation("305", now.plusMinutes(6).toString()), INVALID_TIME);
        assertUnavailable(observation("305", now.toLocalDateTime().toString()), INVALID_TIME);
        assertUnavailable(observation("305", "not-a-time"), INVALID_TIME);
        JsonNode missing = JSON.readTree("""
                {"condition":{"code":"305"}}
                """);
        assertUnavailable(WeatherBulletin.parse(missing, "大理", today, false, fetchedAt), INVALID_TIME);
    }

    /** 以北京时间匹配非第一条目标日；预报时间使用首次获取时间，不能改用目标日或刷新时间。 */
    @Test
    void selectsExactLocalDayAndPreservesOriginalFetchTime() {
        JsonNode body = daily("100", "305");
        Instant original = now.minusHours(2).toInstant();
        Weather result = WeatherBulletin.parse(body, "大理", target, true, original);
        assertThat(result).isEqualTo(new Weather("大理", target.toString(), Forecast.RAIN, false,
                "和风天气 · 预报", "白天晴，夜间小雨，最低-2.5℃，最高13℃", TIME.format(now.minusHours(2)), true));
        assertThat(WeatherBulletin.parse(body, "大理", target, true, original)).isEqualTo(result);
        assertThat(WeatherBulletin.parse(daily("313", "100"), "大理", target, true, original).rainy()).isTrue();
        assertUnavailable(WeatherBulletin.parse(body, "大理", target.plusDays(1), true, original), "暂时没有该日预报");
        assertUnavailable(WeatherBulletin.parse(body, "大理", target.minusDays(1), true, original), "暂时没有该日预报");
    }

    /** 不接受旧格式；重复目标日期、昼夜编码缺失或未知时均不凭单一时段返回天气。 */
    @Test
    void rejectsObsoleteInvalidAndAmbiguousBulletins() {
        assertUnavailable(WeatherBulletin.parse(JSON.readTree("[{}]"), "大理", today, false, fetchedAt), INVALID_DATA);
        assertUnavailable(WeatherBulletin.parse(JSON.readTree("{\"daily\":[]}"), "大理", target, true, fetchedAt),
                INVALID_DATA);
        String day = daily("100", "305").path("days").path(1).toString();
        List<String> invalid = List.of(day + "," + day, day.replace("daytime", "missing"),
                day.replace("nighttime", "missing"), day.replace("\"305\"", "\"999\""),
                day.replace("\"100\"", "\"unrecognized\""), day.replace("\"100\"", "100"));
        for (String value : invalid) {
            JsonNode body = JSON.readTree("{\"days\":[" + value + "]}");
            assertUnavailable(WeatherBulletin.parse(body, "大理", target, true, fetchedAt), INVALID_DATA);
        }
    }

    /** 首次获取时间缺失、超过十八小时或明显超前时，即使日期匹配也不能复用缓存。 */
    @Test
    void expiresForecastFromFetchTime() {
        JsonNode body = daily("100", "101");
        Instant past = now.minusHours(18).minusMinutes(1).toInstant();
        Instant future = now.plusMinutes(6).toInstant();
        assertUnavailable(WeatherBulletin.parse(body, "大理", target, true, null), INVALID_TIME);
        assertUnavailable(WeatherBulletin.parse(body, "大理", target, true, past), INVALID_TIME);
        assertUnavailable(WeatherBulletin.parse(body, "大理", target, true, future), INVALID_TIME);
        assertThat(WeatherBulletin.parse(body, "大理", target, true, now.minusHours(17).toInstant()).rainy()).isFalse();
    }

    /** 概率为小数，按百分数展示；即使降水概率很高，也不能单独作为下雨的依据。 */
    @Test
    void displaysProbabilityWithoutAssumingRain() {
        JsonNode body = JSON.readTree("""
                {"days":[{"forecastStartTime":"%sT00:00+08:00",
                 "daytime":{"condition":{"code":"101"},"precipitation":{"probability":0.64}},
                 "nighttime":{"condition":{"code":"401"},"precipitation":{"probability":1}}}]}
                """.formatted(target));
        Weather result = WeatherBulletin.parse(body, "大理", target, true, fetchedAt);
        assertThat(result.description()).isEqualTo("白天多云（降水概率64%），夜间中雪（降水概率100%）");
        assertThat(result.rainy()).isFalse();
        String invalid = body.toString().replace("0.64", "-1").replace("\"probability\":1", "\"probability\":64");
        Weather partial = WeatherBulletin.parse(JSON.readTree(invalid), "大理", target, true, fetchedAt);
        assertThat(partial.description()).isEqualTo("白天多云，夜间中雪");
    }

    /** 华氏温度、非常规数值或不合理区间都不应直接显示为摄氏度。 */
    @Test
    void onlyDisplaysVerifiedCelsiusValues() {
        String report = daily("100", "101").toString();
        for (String invalid : List.of(report.replace("\"°C\"", "\"°F\""), report.replace("-2.5", "200"),
                report.replace("-2.5", "\"private-temperature\""), report.replace("-2.5", "30"))) {
            Weather result = WeatherBulletin.parse(JSON.readTree(invalid), "大理", target, true, fetchedAt);
            assertThat(result.description()).isEqualTo("白天晴，夜间多云");
        }
    }

    /** 归因必须完整保留原文、顺序和重复项；缺少可选声明时仍展示和风天气。 */
    @Test
    void carriesAllAttributionsVerbatim() {
        String credits = """
                [" 来源声明 ","https://developer.qweather.com/attribution.html"," 来源声明 "]
                """;
        Weather weather = attributedForecast(credits);
        assertThat(weather.source()).isEqualTo(
                "和风天气 · 预报\n 来源声明 \nhttps://developer.qweather.com/attribution.html\n 来源声明 ");
        assertThat(attributedForecast("[]").source()).isEqualTo("和风天气 · 预报");
    }

    /**
     * 不能完整展示的归因必须拒绝，避免把非法原文回传给模型或写入日志。
     *
     * @param output 捕获的控制台日志
     */
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void rejectsMalformedAttributionsWithoutLoggingPayloads(CapturedOutput output) {
        for (String raw : List.of("null", "{}", "[123]", "[\"\"]", "[\"   \"]", "[\"ok\",null]")) {
            assertUnavailable(attributedForecast(raw), INVALID_DATA);
        }
        for (String raw : List.of("private-body\n换行", "private-body\t制表符", "\u202eprivate-body",
                "private-body\u2028换行", "<b>private-body</b>", "javascript:private-body",
                "https://private-body@example.org", "https://bad host/private-body")) {
            assertUnavailable(attributedForecast(JSON.writeValueAsString(List.of(raw))), INVALID_DATA);
        }
        assertThat(output.getAll()).contains("归因信息无法安全完整展示").doesNotContain("private-body", "大理");
    }

    /**
     * 构造带有实况时间及现象编码的响应并校验。
     *
     * @param code 实况现象编码
     * @param validTime 上游实况对应时间
     * @return 解析出的天气结果
     */
    private Weather observation(String code, String validTime) {
        JsonNode body = JSON.readTree("""
                {"validTime":"%s","condition":{"code":"%s"}}
                """.formatted(validTime, code));
        return WeatherBulletin.parse(body, "大理", today, false, fetchedAt);
    }

    /**
     * 使用目标日北京时间零点的 UTC 时间和非连续日期，验证不按数组顺序选择天气。
     *
     * @param day 白天现象编码
     * @param night 夜间现象编码
     * @return 逐日预报样例
     */
    private JsonNode daily(String day, String night) {
        return JSON.readTree("""
                {"days":[{"forecastStartTime":"%sT00:00:00+08:00"},
                  {"forecastStartTime":"%s","temperatureMin":{"value":-2.5,"unit":"°C"},
                   "temperatureMax":{"value":13,"unit":"°C"},
                   "daytime":{"condition":{"text":"私有文字","code":"%s"}},
                   "nighttime":{"condition":{"code":"%s"}}}]}
                """.formatted(today, target.atStartOfDay().toInstant(now.getOffset()), day, night));
    }

    /**
     * 给正常逐日预报附加指定的归因声明并解析。
     *
     * @param credits 归因字段的 JSON 原文
     * @return 解析出的天气结果
     */
    private Weather attributedForecast(String credits) {
        JsonNode body = JSON.readTree("""
                {"metadata":{"attributions":%s},"days":%s}
                """.formatted(credits, daily("100", "101").path("days")));
        return WeatherBulletin.parse(body, "大理", target, true, fetchedAt);
    }

    /**
     * 核对不可用契约，失败时不伪造可供规划使用的时间或晴雨标记。
     *
     * @param result 天气解析结果
     * @param reason 预期的中文失败原因
     */
    private static void assertUnavailable(Weather result, String reason) {
        assertThat(result.forecast()).isEqualTo(Forecast.UNAVAILABLE);
        assertThat(result.description()).isEqualTo(reason);
        assertThat(result.rainy()).isNull();
        assertThat(result.reportedAt()).isNull();
        assertThat(result.simulated()).isFalse();
    }

}
