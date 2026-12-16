package com.yq.travel.mcp.service.weather.impl;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.yq.travel.mcp.model.Forecast;
import com.yq.travel.mcp.model.ForecastRange;
import com.yq.travel.mcp.model.Weather;
import com.yq.travel.mcp.service.weather.WeatherService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** 在独立天气 MCP 内按国内城市查询和风天气，核验后按目的地和公报种类复用。 */
@Slf4j
@Service
public class WeatherServiceImpl implements WeatherService {

    private static final Pattern PARENT = Pattern.compile("^.{2,}?(?:特别行政区|自治区|自治州|地区|省|市|盟)(?=.{2,}$)");

    private static final Pattern SUFFIX = Pattern.compile("特别行政区|(?:\\p{IsHan}{1,2}族){0,4}自治[州县旗]|地区|市|区|县|旗|盟");

    private final QWeatherClient client;

    private final Cache<BulletinKey, QWeatherClient.Bulletin> cache = Caffeine.newBuilder()
            .maximumSize(128)
            .expireAfterWrite(Duration.ofMinutes(3))
            .build();

    /**
     * 将服务端配置与实际访问客户端绑定，工具不能指定凭据或请求地址。
     *
     * @param properties 和风天气独立域名和 JWT 配置
     * @param jsonMapper Spring 管理的 JSON 解析器
     */
    @Autowired
    WeatherServiceImpl(QWeatherProperties properties, JsonMapper jsonMapper) {
        this(createClient(properties, jsonMapper));
    }

    /**
     * 创建天气服务，回环测试在同包注入本机客户端。
     *
     * @param client 和风天气客户端，未配置时为空
     */
    WeatherServiceImpl(QWeatherClient client) {
        this.client = client;
    }

    /**
     * 绑定本机私钥。未配置时保留工具发现能力，不访问任何天气接口。
     *
     * @param properties 和风天气配置
     * @param jsonMapper Spring 管理的 JSON 解析器
     * @return 已配置的和风客户端，配置无效时为空
     */
    private static QWeatherClient createClient(QWeatherProperties properties, JsonMapper jsonMapper) {
        if (!properties.configured()) {
            log.warn("和风天气配置不完整，请核对独立 API Host、开发者 ID、项目 ID、凭据 ID 和私钥路径");
            return null;
        }
        try {
            return new QWeatherClient(properties.endpoint(), new QWeatherToken(properties, Clock.systemUTC()), jsonMapper);
        } catch (GeneralSecurityException | IOException | IllegalArgumentException ex) {
            // 不输出私钥文件路径、域名或配置值。
            log.warn("和风天气 JWT 初始化失败，请核对独立域名和本机 Ed25519 私钥，异常类型{}", ex.getClass().getSimpleName());
            return null;
        }
    }

    /**
     * 查询指定日期并检查归因、数据时效与降雨标记，不将错误结果当作无雨。
     *
     * @param city 已校验的城市或区县
     * @param date 北京时间的目标日期
     * @param forecast 是否查询逐日预报
     * @return 真实天气或明确的不可用结果
     */
    @Override
    public Weather lookup(String city, LocalDate date, boolean forecast) {
        long started = System.nanoTime();
        Weather result = lookupDays(city, List.of(date), forecast).get(0);
        String outcome = switch (result.forecast()) {
            case RAIN -> "有降雨";
            case NO_RAIN -> "未提示降雨";
            case UNAVAILABLE -> "天气不可用";
        };
        log.info("本地天气服务完成：查询{}，目标日期{}，结果：{}，耗时{}ms", forecast ? "预报" : "实况",
                date, outcome, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        return result;
    }

    /**
     * 一次处理完整预报区间。先固定所有目标日，确保缺报不导致其他日期错位。
     *
     * @param city 已校验的目的地城市或区县
     * @param date 北京时间首日
     * @param days 查询天数，包含首日
     * @return 与请求天数相同的有序天气结果
     */
    @Override
    public List<Weather> lookupRange(String city, LocalDate date, int days) {
        if (days < 1 || days > ForecastRange.MAX_DAYS) {
            throw new IllegalArgumentException("预报天数必须为 1 至 10 的整数");
        }
        return lookupDays(city, date.datesUntil(date.plusDays(days)).toList(), true);
    }

    /**
     * 统一处理单日与多日天气查询中的上游失败，不按日期重试。
     *
     * @param city 已校验的目的地
     * @param dates 待返回的日期，实况仅有当天
     * @param forecast 是否查询逐日预报
     * @return 有序的天气结果；请求失败时每个日期均返回可安全展示的原因
     */
    private List<Weather> lookupDays(String city, List<LocalDate> dates, boolean forecast) {
        try {
            return query(city, dates, forecast);
        } catch (QWeatherClient.UpstreamFailure failure) {
            return unavailable(city, dates, failure.getMessage());
        } catch (RuntimeException ex) {
            // 请求异常可能含查询参数和上游原文，不将异常消息透传给模型。
            log.warn("天气不可用：获取或解析和风天气数据失败，异常类型{}", ex.getClass().getSimpleName());
            return unavailable(city, dates, "天气服务暂不可用");
        }
    }

    /**
     * 生成统一的不可用结果，保留每个目标日期。
     *
     * @param city 目的地
     * @param dates 本次查询的所有日期
     * @param reason 不含上游原始数据的失败原因
     * @return 各日的不可用结果
     */
    private List<Weather> unavailable(String city, List<LocalDate> dates, String reason) {
        return dates.stream().map(date -> Weather.unavailable(city, date, reason)).toList();
    }

    /**
     * 为所有目标日期只获取一份公报，每次读取仍需按目标日校验。
     *
     * @param city 查询的原始城市名称
     * @param dates 实际需要返回的目标日期
     * @param forecast 是否使用十日公报
     * @return 按请求顺序逐日核验的天气或未命中的原因
     */
    private List<Weather> query(String city, List<LocalDate> dates, boolean forecast) {
        if (client == null) {
            log.warn("天气不可用：未配置有效的和风天气 JWT 或独立域名，已跳过请求");
            return unavailable(city, dates, "天气服务尚未配置");
        }
        String target = city.replaceAll("(?U)\\s+", "");
        // 不将高德行政区划代码、坐标、联系方式或任意文本拼入定位请求。
        if (!target.matches("[\\p{IsHan}·-]{2,40}")) {
            log.info("未提供有效的国内城市或区县名，已跳过天气定位");
            return unavailable(city, dates, "未能唯一确定查询地区");
        }
        BulletinKey key = new BulletinKey(target, forecast);
        String operation = forecast ? "十日预报" : "当前实况";
        QWeatherClient.Bulletin cached = cache.getIfPresent(key);
        boolean hit = cached != null && cached.expires().isAfter(Instant.now());
        QWeatherClient.Bulletin response;
        if (hit) {
            log.info("天气公报缓存命中：{}，重新核对目标日期与公报时效", operation);
            response = cached;
        } else {
            log.info("天气公报缓存{}：{}，开始查询城市定位", cached == null ? "未命中" : "已过期", operation);
            // 城市搜索得到的 ID 与经纬度仅供本次调用使用，不缓存、不写日志。
            Coordinates coordinates = resolve(target);
            if (coordinates == null) {
                return unavailable(city, dates, "未能唯一确定查询地区");
            }
            response = client.weather(coordinates.latitude(), coordinates.longitude(), forecast);
        }

        // 即使上游不允许缓存，本次查询也只使用这一份公报和同一个首次获取时刻。
        List<Weather> result = dates.stream()
                .map(date -> WeatherBulletin.parse(response.body(), city, date, forecast, response.fetchedAt()))
                .toList();
        if (!hit && response.expires().isAfter(Instant.now())
                && result.stream().anyMatch(day -> day.forecast() != Forecast.UNAVAILABLE)) {
            cache.put(key, response);
        }
        return result;
    }

    /**
     * 核对国家、城市与上级行政区，拒绝同名或非城市结果。优先使用全称匹配。
     *
     * @param target 去除空格后的完整查询名
     * @return 唯一匹配城市的经纬度，不确定时返回 null
     */
    private Coordinates resolve(String target) {
        String keyword = PARENT.matcher(target).replaceFirst("");
        keyword = PARENT.matcher(keyword).replaceFirst("");
        String prefix = target.substring(0, target.length() - keyword.length());
        JsonNode candidates = client.locations(keyword);
        Map<String, Coordinates> exact = new HashMap<>();
        Map<String, Coordinates> shortNames = new HashMap<>();
        if (candidates.isArray()) {
            for (JsonNode item : candidates) {
                if (!"中国".equals(item.path("country").asString(""))
                        || !"city".equals(item.path("type").asString("")) || !matchesParent(item, prefix)) {
                    continue;
                }
                String name = item.path("name").asString("").strip();
                String id = item.path("id").asString("");
                if (name.isBlank() || id.isBlank()) {
                    continue;
                }
                if (keyword.equals(name)) {
                    exact.put(id, coordinates(item));
                } else if (isShortName(keyword, name) || isShortName(name, keyword)) {
                    shortNames.put(id, coordinates(item));
                }
            }
        }
        Map<String, Coordinates> matches = exact.isEmpty() ? shortNames : exact;
        if (matches.size() != 1) {
            log.warn("天气城市定位失败：{}，未继续调用天气接口", matches.isEmpty() ? "没有匹配的国内行政区" : "存在多个同名地区");
            return null;
        }
        Coordinates result = matches.values().iterator().next();
        if (result == null) {
            log.warn("天气城市定位失败：经纬度数据无效，未继续调用天气接口");
        } else {
            log.info("天气城市定位成功，已核实唯一的国内地区");
        }
        return result;
    }

    /**
     * 允许和风地名和用户输入之间省略行政后缀，不把同前缀的景点作为城市。
     *
     * @param shortName 地名简称
     * @param fullName 含行政区后缀的完整地名
     * @return 是否仅相差行政区后缀
     */
    private static boolean isShortName(String shortName, String fullName) {
        return fullName.startsWith(shortName) && SUFFIX.matcher(fullName.substring(shortName.length())).matches();
    }

    /**
     * 保留用户指定的上级区划约束，不能把不同城市的同名区县混用。
     *
     * @param item 位置候选
     * @param prefix 查询中的省、市等上级区划
     * @return 上级名称与候选一致，或查询未限定上级地区
     */
    private static boolean matchesParent(JsonNode item, String prefix) {
        if (prefix.isEmpty()) {
            return true;
        }
        String province = item.path("adm1").asString("");
        String parent = item.path("adm2").asString("");
        // “徐州”“杭州”末字虽然是州，仍属省略市后缀的城市，不能按自治州判断。
        if (!parent.isEmpty() && !parent.endsWith("市") && !parent.endsWith("自治州") && !parent.endsWith("地区")) {
            parent += "市";
        }
        return prefix.equals(province) || prefix.equals(parent) || prefix.equals(province + parent);
    }

    /**
     * 先校验坐标范围，再按 v1 路径参数要求保留两位小数，不使用上游原文拼接 URL。
     *
     * @param item GeoAPI 城市候选
     * @return 纬度和经度，格式或范围不合法时返回 null
     */
    private static Coordinates coordinates(JsonNode item) {
        String lat = item.path("lat").asString("");
        String lon = item.path("lon").asString("");
        if (!lat.matches("-?[0-9]{1,2}(?:\\.[0-9]{1,12})?") || !lon.matches("-?[0-9]{1,3}(?:\\.[0-9]{1,12})?")) {
            return null;
        }
        BigDecimal latitude = new BigDecimal(lat);
        BigDecimal longitude = new BigDecimal(lon);
        if (latitude.abs().compareTo(BigDecimal.valueOf(90)) > 0 || longitude.abs().compareTo(BigDecimal.valueOf(180)) > 0) {
            return null;
        }
        return new Coordinates(latitude.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                longitude.setScale(2, RoundingMode.HALF_UP).toPlainString());
    }

    /** 当次请求使用的经纬度，不放入天气缓存。 */
    private record Coordinates(String latitude, String longitude) {
    }

    /** 只按目的地和天气种类复用已校验的公报。 */
    private record BulletinKey(String city, boolean forecast) {
    }

}
