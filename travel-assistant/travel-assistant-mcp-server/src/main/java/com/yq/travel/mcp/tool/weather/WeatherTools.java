package com.yq.travel.mcp.tool.weather;

import com.yq.travel.mcp.common.McpTrace;
import com.yq.travel.mcp.model.Forecast;
import com.yq.travel.mcp.model.ForecastRange;
import com.yq.travel.mcp.model.Weather;
import com.yq.travel.mcp.service.weather.WeatherService;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Spring AI 负责工具发现和参数绑定；仅接受目的地、北京时间日期和连续预报天数。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WeatherTools {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private static final Set<String> ALLOWED_ARGUMENTS = Set.of("city", "date");

    private static final Set<String> RANGE_ARGUMENTS = Set.of("city", "date", "days");

    private final WeatherService weatherService;

    /**
     * 查询当前实况。
     *
     * @param city 目的地城市或区县
     * @param date 当天日期，可省略
     * @param request 框架绑定的工具请求
     * @return 实况或明确的不可用结果
     */
    @McpTool(name = "getWeather", description = "查询目的地当前实况；仅限今天。",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false))
    public Weather getWeather(
            @McpToolParam(description = "目的地城市或区县，1 至 40 字") String city,
            @McpToolParam(description = "北京时间 YYYY-MM-DD，省略表示今天", required = false) LocalDate date,
            CallToolRequest request) {
        return queryWeather(city, date, false, request);
    }

    /**
     * 查询含今天在内的十日预报，实际可查日期以公报为准。
     *
     * @param city 目的地城市或区县
     * @param date 目标日期
     * @param request 框架绑定的工具请求
     * @return 对应日期的预报或明确的不可用结果
     */
    @McpTool(name = "getWeatherForecast", description = "查询指定出游日的天气预报。没有该日预报时返回不可用。",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false))
    public Weather getWeatherForecast(
            @McpToolParam(description = "目的地城市或区县，1 至 40 字") String city,
            @McpToolParam(description = "北京时间 YYYY-MM-DD") LocalDate date,
            CallToolRequest request) {
        return queryWeather(city, date, true, request);
    }

    /**
     * 在十日窗口内一次查询连续预报，缺报日不会回退为实况或触发逐日重试。
     *
     * @param city 目的地城市或区县
     * @param date 北京时间首日
     * @param days 连续天数，包含首日
     * @param request 框架绑定的工具请求
     * @return 逐日排列的预报及各日不可用状态
     * @throws IllegalArgumentException 参数非法或区间超出预报窗口
     */
    @McpTool(name = "getWeatherForecastRange", description = "从指定日期起一次查询连续多日预报，日期须在含今天的十天内。",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false))
    public ForecastRange getWeatherForecastRange(
            @McpToolParam(description = "目的地城市或区县，1 至 40 字") String city,
            @McpToolParam(description = "北京时间首日 YYYY-MM-DD") LocalDate date,
            @McpToolParam(description = "含首日在内的连续天数，整数 1 至 10") int days,
            CallToolRequest request) {
        long started = System.nanoTime();
        String stage = "校验工具参数";
        // 在实际执行线程继承本次调用的追踪号，拒绝参数时也能关联入口日志。
        try (McpTrace ignored = new McpTrace(request.meta() == null ? null : request.meta().get("traceId"))) {
            log.info("天气工具开始：getWeatherForecastRange，正在校验城市、首日和天数");
            try {
                String destination = validate(city, date, true, request, RANGE_ARGUMENTS);
                // 对照原始参数，拒绝字符串或小数被绑定器隐式转换为整数。
                Object rawDays = request.arguments().get("days");
                if (!(rawDays instanceof Integer || rawDays instanceof Long) || ((Number) rawDays).longValue() != days
                        || days < 1 || days > ForecastRange.MAX_DAYS) {
                    log.warn("天气工具拒绝参数：连续预报天数必须为 1 至 10 的整数");
                    throw new IllegalArgumentException("days 必须为 1 至 10 的整数");
                }
                LocalDate today = LocalDate.now(ZONE);
                LocalDate end = date.plusDays(days - 1L);
                LocalDate lastDay = today.plusDays(ForecastRange.MAX_DAYS - 1L);
                if (date.isBefore(today) || end.isAfter(lastDay)) {
                    log.warn("天气工具拒绝参数：连续预报日期超出北京时间{}至{}，未调用本地天气服务", today, lastDay);
                    throw new IllegalArgumentException("预报区间必须在含今天的十天内");
                }

                stage = "查询连续预报";
                log.info("天气工具 getWeatherForecastRange 调用本地天气服务查询连续预报，目标日期{}至{}，共{}天",
                        date, end, days);
                List<Weather> daily = weatherService.lookupRange(destination, date, days);
                long missing = daily.stream().filter(report -> report.forecast() == Forecast.UNAVAILABLE).count();
                log.info("天气工具完成：getWeatherForecastRange，可用{}天，不可用{}天，耗时{}ms",
                        daily.size() - missing, missing, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
                return new ForecastRange(daily);
            } catch (RuntimeException ex) {
                log.warn("天气工具失败：getWeatherForecastRange，阶段：{}，异常类型{}，耗时{}ms", stage,
                        ex.getClass().getSimpleName(), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
                throw ex;
            }
        }
    }

    /**
     * 在工具实际执行线程恢复调用链路，记录结果状态与总耗时。
     *
     * @param city 目的地城市或区县
     * @param date 查询日期
     * @param forecast 是否查询预报
     * @param request 框架绑定的工具请求
     * @return 经校验后查询到的天气或不可用结果
     */
    private Weather queryWeather(
            String city,
            LocalDate date,
            boolean forecast,
            CallToolRequest request) {
        long started = System.nanoTime();
        String tool = forecast ? "getWeatherForecast" : "getWeather";
        String stage = "校验工具参数";
        // Spring AI 可能切换到工作线程，不能依赖 Servlet 线程的 MDC。
        try (McpTrace ignored = new McpTrace(request.meta() == null ? null : request.meta().get("traceId"))) {
            log.info("天气工具开始：{}，正在校验城市和日期", tool);
            try {
                LocalDate today = LocalDate.now(ZONE);
                LocalDate queryDate = date == null ? today : date;
                String destination = validate(city, date, forecast, request, ALLOWED_ARGUMENTS);
                LocalDate lastDay = forecast ? today.plusDays(ForecastRange.MAX_DAYS - 1L) : today;
                if (!forecast && !queryDate.equals(today)) {
                    stage = "核对实况日期，实况仅支持北京时间当天";
                    throw new IllegalArgumentException("实况仅供当天查询");
                }
                // 只记录已校验的日期或服务端计算的范围，不记录原始日期文本和目的地。
                if (queryDate.isBefore(today) || queryDate.isAfter(lastDay)) {
                    log.info("天气工具完成：{}，预报日期超出北京时间{}至{}，未调用本地天气服务，耗时{}ms",
                            tool, today, lastDay, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
                    return Weather.unavailable(destination, queryDate, "不在可查询的近期预报范围内");
                }
                stage = "调用本地天气服务";
                log.info("天气工具 {} 调用本地天气服务查询{}，目标日期{}，北京时间可查范围{}至{}",
                        tool, forecast ? "预报" : "实况", queryDate, today, lastDay);
                Weather result = weatherService.lookup(destination, queryDate, forecast);
                log.info("天气工具完成：{}，{}，耗时{}ms", tool,
                        result.forecast() == Forecast.UNAVAILABLE ? "天气不可用" : "已返回可用天气",
                        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
                return result;
            } catch (RuntimeException ex) {
                // 由框架按原协议转换错误；日志不回显参数和异常消息。
                log.warn("天气工具失败：{}，阶段：{}，异常类型{}，耗时{}ms", tool, stage, ex.getClass().getSimpleName(),
                        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
                throw ex;
            }
        }
    }

    /**
     * 检查参数白名单、地名和日期格式，不将原始输入写入日志。
     *
     * @param city 目的地城市或区县
     * @param date 查询日期
     * @param forecast 是否查询预报
     * @param request 框架绑定的工具请求
     * @param allowed 当前工具允许的参数名集合
     * @return 已校验的城市或区县
     * @throws IllegalArgumentException 参数范围或格式不符合工具约定
     */
    private String validate(
            String city,
            LocalDate date,
            boolean forecast,
            CallToolRequest request,
            Set<String> allowed) {
        if (!allowed.containsAll(request.arguments().keySet())) {
            log.warn("天气工具拒绝参数：包含工具未声明的字段");
            throw new IllegalArgumentException("arguments 包含未声明的字段");
        }
        if (!(request.arguments().get("city") instanceof String)) {
            log.warn("天气工具拒绝参数：目的地不是文本");
            throw new IllegalArgumentException("city 必须为文本");
        }
        String destination = city.strip();
        if (destination.isEmpty() || destination.codePointCount(0, destination.length()) > 40
                || destination.codePoints().anyMatch(Character::isISOControl)) {
            log.warn("天气工具拒绝参数：城市名长度不在 1 至 40 字之间或含控制字符");
            throw new IllegalArgumentException("city 请填写 1 至 40 字的城市名");
        }
        if (date == null && (forecast || request.arguments().containsKey("date"))) {
            log.warn("天气工具拒绝参数：缺少有效查询日期");
            throw new IllegalArgumentException("请指定有效日期");
        }
        if (date != null && (date.getYear() < 1 || date.getYear() > 9999
                || !date.toString().equals(request.arguments().get("date")))) {
            log.warn("天气工具拒绝参数：日期格式或年份无效");
            throw new IllegalArgumentException("date 必须使用 YYYY-MM-DD 格式");
        }
        return destination;
    }

}
