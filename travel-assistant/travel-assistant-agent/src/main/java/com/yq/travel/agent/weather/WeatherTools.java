package com.yq.travel.agent.weather;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yq.travel.agent.common.AgentFailure;
import com.yq.travel.framework.arch.contract.Response;
import io.agentscope.core.tool.mcp.McpClientWrapper;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** 协议由 MCP 客户端处理。业务侧只发送目的地、日期和天数，逐日验证天气能否用于问答和改程。 */
@Slf4j
@Component
public class WeatherTools {

    public static final String CURRENT = "getWeather";
    public static final String FORECAST = "getWeatherForecast";
    public static final String RANGE = "getWeatherForecastRange";

    private static final List<String> ALLOWED = List.of(CURRENT, FORECAST, RANGE);

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
            .withResolverStyle(ResolverStyle.STRICT);

    private static final String FORECAST_SOURCE = "和风天气 · 预报";

    private static final String CURRENT_SOURCE = "和风天气 · 实况";

    private static final Pattern INVALID_TEXT = Pattern.compile("[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}<>]");

    private static final Pattern URI_PREFIX = Pattern.compile("^[A-Za-z][A-Za-z0-9+.-]*:(?=\\S)");

    private final McpClientWrapper weatherClient;

    private final ObjectMapper objectMapper;

    private final Mono<Void> initialization;

    /**
     * 配置首次握手共享策略，不在创建 Bean 时访问 MCP。
     *
     * @param weatherClient AgentScope 的天气协议客户端
     * @param objectMapper 天气公报反序列化器
     */
    public WeatherTools(
            @Qualifier("weatherClient") McpClientWrapper weatherClient,
            ObjectMapper objectMapper) {
        this.weatherClient = weatherClient;
        this.objectMapper = objectMapper;
        // 共享首次握手及发现结果，失败后短暂退避，避免并发请求排队逐个等待超时。
        this.initialization = Mono.defer(weatherClient::initialize)
                .doOnSubscribe(ignored -> log.info("准备远程天气 MCP 客户端，开始握手与发现工具"))
                .timeout(Duration.ofSeconds(6))
                .cache(Duration.ofSeconds(3));
    }

    /** 复用 SDK 握手时的工具快照。只授权已经发现的天气工具，不因新工具上线而扩大游客权限。 */
    public Mono<List<McpSchema.Tool>> discover() {
        Mono<Void> ready = weatherClient.isInitialized() ? Mono.empty() : initialization;
        return ready.then(Mono.fromSupplier(() -> ALLOWED.stream()
                        .map(weatherClient::getCachedTool)
                        .filter(Objects::nonNull)
                        .toList()))
                .onErrorResume(error -> {
                    log.warn("天气 MCP 发现失败，保留其他业务工具，原因={}", AgentFailure.from(error).reason());
                    return Mono.just(List.of());
                });
    }

    /**
     * 程序化查询单日天气，供非模型调用方使用。
     *
     * @param city 目的地
     * @param date 预报日期，null 表示当前实况
     * @return 通过来源和时效校验的天气报告，失败时仅返回本地生成的安全提示
     */
    public Response<Report> forecast(String city, LocalDate date) {
        Response<List<Response<Report>>> result = query(date == null ? CURRENT : FORECAST, city, date, null);
        return result.getIsSuccess() ? result.getData().get(0) : Response.writeError(result.getMessage());
    }

    /**
     * 一次请求连续多日的预报，不让模型逐日调用工具。
     *
     * @param city 目的地
     * @param date 北京时间的预报首日
     * @param days 从首日起连续查询的天数，含首日
     * @return 与请求日期一一对应的结果；缺报保留当天的错误，区间或公报不可信时整批拒绝
     */
    public Response<List<Response<Report>>> forecastRange(String city, LocalDate date, int days) {
        return query(RANGE, city, date, days);
    }

    /**
     * 在完整区间校验通过后只调用一次对应的 MCP 工具，共用握手、超时和错误处理。
     *
     * @param toolName 由模型选择的远程工具名，或由行程服务明确指定的预报工具名
     * @param city 目的地
     * @param date 预报首日，查询实况时为空
     * @param days 多日预报天数；实况和单日工具调用时为空
     * @return 经过逐日验证的结果列表或本地生成的安全提示
     */
    public Response<List<Response<Report>>> query(String toolName, String city, LocalDate date, Integer days) {
        // 校验工具与参数的契约，不能根据参数悄悄换成另一项工具。
        if (toolName == null || !ALLOWED.contains(toolName) || CURRENT.equals(toolName) != (date == null)
                || RANGE.equals(toolName) != (days != null)) {
            return Response.writeError("请核对天气查询类型和日期。");
        }
        if (city == null || city.isBlank()) {
            log.info("天气查询缺少目的地，未调用远程天气 MCP");
            return Response.writeError("请补充目的地。");
        }
        LocalDate today = LocalDate.now(ZONE);
        ForecastWindow window = new ForecastWindow(today);
        if (days != null && (date == null || days < 1)) {
            log.info("多日预报缺少首日或天数无效，未调用远程天气 MCP");
            return Response.writeError("请指定预报首日和有效天数。");
        }
        if (date != null && !window.covers(date)) {
            log.info("目标日期={}，超出预报范围（北京时间{}至{}），未调用远程天气 MCP", date, today, window.lastDay());
            return Response.writeError(window.explain(city, date));
        }
        // 先判断剩余天数，再计算结束日期。不能悄悄截短用户指定的范围。
        if (days != null && days > ChronoUnit.DAYS.between(date, window.lastDay()) + 1) {
            log.info("多日预报从{}起连续{}天，超出可查范围（北京时间{}至{}），未调用远程天气 MCP",
                    date, days, today, window.lastDay());
            return Response.writeError("当前可查的预报日期为" + today + "至" + window.lastDay() + "（北京时间）。");
        }
        String destination = city.strip();
        LocalDate target = date == null ? today : date;
        String purpose;
        Map<String, Object> arguments;
        if (RANGE.equals(toolName)) {
            purpose = "连续" + days + "天预报";
            arguments = Map.of("city", destination, "date", target.toString(), "days", days);
        } else if (FORECAST.equals(toolName)) {
            purpose = "按日预报";
            arguments = Map.of("city", destination, "date", target.toString());
        } else {
            purpose = "当前实况";
            arguments = Map.of("city", destination);
        }
        String period = days == null ? target.toString() : target + "至" + target.plusDays(days - 1L);
        long started = System.nanoTime();
        String stage = "握手与发现工具";
        try {
            if (!weatherClient.isInitialized()) {
                initialization.block();
            }
            if (weatherClient.getCachedTool(toolName) == null) {
                log.warn("远程天气 MCP 调用失败，原因：服务未提供工具 {}，耗时{}ms", toolName,
                        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
                return Response.writeError("天气工具暂不可用。");
            }
            // 仅显式传递追踪号，不向 MCP 转发游客凭据、会话内容或整个 MDC。
            String traceId = MDC.get("traceId");
            Map<String, Object> meta = traceId == null ? Map.of() : Map.of("traceId", traceId);
            stage = "请求天气公报";
            log.info("开始执行远程天气 MCP 工具 {}（{}），目标日期={}", toolName, purpose, period);
            CallToolResult result = weatherClient.callTool(toolName, arguments, meta).block(Duration.ofSeconds(10));
            if (result == null || Boolean.TRUE.equals(result.isError()) || result.content() == null
                    || result.content().size() != 1 || !(result.content().get(0) instanceof TextContent content)) {
                String reason = result != null && Boolean.TRUE.equals(result.isError())
                        ? "服务端返回工具错误，请按追踪号核对天气 MCP 日志" : "未收到有效的文本公报";
                log.warn("远程天气 MCP 工具 {} 调用失败，原因：{}，耗时{}ms", toolName, reason,
                        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
                return Response.writeError("请稍后再试。");
            }
            stage = "解析与核验天气公报";
            JsonNode root = objectMapper.reader()
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS, DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
                    .readTree(content.text());
            Response<List<Response<Report>>> checked = verifyReports(root, destination, target, date != null, days);
            long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
            if (checked.getIsSuccess()) {
                long available = checked.getData().stream().filter(Response::getIsSuccess).count();
                log.info("远程天气 MCP 工具 {} 执行完成，目标日期={}，公报校验通过{}天，不可用{}天，耗时{}ms",
                        toolName, period, available, checked.getData().size() - available, elapsed);
            } else {
                log.warn("远程天气 MCP 工具 {} 公报校验失败，目标日期={}，已拒绝本次结果，耗时{}ms", toolName, period, elapsed);
            }
            return checked;
        } catch (RuntimeException | IOException ex) {
            AgentFailure failure = AgentFailure.from(ex);
            log.warn("远程天气 MCP 工具 {} 执行失败，阶段={}，目标日期={}，原因：{}，异常类型={}，耗时{}ms",
                    toolName, stage, period, failure.reason(), failure.type(),
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            return Response.writeError("请稍后再试。");
        }
    }

    /**
     * 先核对公报条数，再按首日和下标核验每一项，不能跳过、重排或用相邻天气填补缺报。
     *
     * @param root MCP 返回的天气对象
     * @param city 期望的目的地
     * @param first 首日或实况当日
     * @param forecast 是否查询预报
     * @param days 区间预报天数；单日公报时为空
     * @return 有序的单日结果；条数、日期或可信性不符时不返回任何公报
     */
    private Response<List<Response<Report>>> verifyReports(
            JsonNode root,
            String city,
            LocalDate first,
            boolean forecast,
            Integer days) {
        JsonNode daily = days == null ? objectMapper.createArrayNode().add(root) : root.path("daily");
        int count = days == null ? 1 : days;
        if (!daily.isArray() || daily.size() != count) {
            log.warn("远程天气 MCP 多日预报结构无效，预期{}天，实际条数={}，未采用本次公报", count, daily.size());
            return Response.writeError("请稍后再试。");
        }
        List<Response<Report>> reports = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            JsonNode report = daily.get(index);
            LocalDate date = first.plusDays(index);
            String reason = rejectionReason(report, city, date, forecast);
            if (reason != null) {
                log.warn("远程天气 MCP 公报校验失败，目标日期={}，原因：{}", date, reason);
                return Response.writeError("请稍后再试。");
            }
            // 只有城市和日期均匹配的明确缺报才允许保留位置，不能解释成无雨。
            if ("UNAVAILABLE".equals(report.path("forecast").asText())) {
                reports.add(unavailable(report, date));
            } else {
                reports.add(Response.writeSuccess(new Report(city, date.toString(), report.path("description").asText(),
                        report.path("reportedAt").asText(), report.path("source").asText(), report.path("rainy").booleanValue())));
            }
        }
        return Response.writeSuccess(List.copyOf(reports));
    }

    /**
     * 将远端不可用原因映射为本地白名单文案，不向日志、游客或模型透传外部错误。
     *
     * @param report 已经核实城市和日期的缺报
     * @param date 当前核验的日期
     * @return 仅带安全提示的当日失败结果
     */
    private Response<Report> unavailable(JsonNode report, LocalDate date) {
        String description = report.path("description").asText("");
        String reason = switch (description) {
            case "天气服务尚未配置", "天气服务认证失败", "天气服务暂不可用", "未取得可核验的和风天气数据",
                    "未能唯一确定查询地区", "今日实况暂未更新" -> description;
            case "未取得近期发布的天气信息" -> "天气数据时间无效或已过期";
            case "暂时没有该日预报" -> "上游未提供目标日期的预报";
            case "不在可查询的近期预报范围内" -> "目标日期超出天气服务可查范围";
            default -> "天气服务返回不可用，请按追踪号核对天气 MCP 日志";
        };
        log.warn("远程天气 MCP 未取得有效公报，目标日期={}，原因：{}", date, reason);
        String hint = switch (reason) {
            case "天气服务尚未配置", "天气服务认证失败", "天气服务暂不可用", "未取得可核验的和风天气数据" -> reason + "。";
            case "未能唯一确定查询地区" -> "请补充省、市或区县全名。";
            case "上游未提供目标日期的预报" -> "目前的公报中没有该日预报。";
            default -> "请稍后再试。";
        };
        return Response.writeError(hint);
    }

    /**
     * 校验公报城市、日期、降雨标识、时效与来源；不接收模拟公报。
     *
     * @param report MCP 返回的公报
     * @param city 查询的目的地
     * @param date 期望的公报日期
     * @param forecast 是否按预报时效检查
     * @return 固定的拒绝原因，通过校验时返回 null；不回显外部公报或错误原文
     */
    private String rejectionReason(JsonNode report, String city, LocalDate date, boolean forecast) {
        if (report == null || !report.isObject()) {
            return "天气公报不是有效对象";
        }
        if (!city.equals(report.path("city").asText())) {
            return "公报城市与查询城市不一致";
        }
        if (!date.toString().equals(report.path("date").asText())) {
            return "公报日期与目标日期不一致";
        }
        if (!report.path("simulated").isBoolean() || report.path("simulated").booleanValue()) {
            return "公报为模拟数据或缺少真实数据标识";
        }
        // 缺报没有降雨标识或观测时间，后续仅生成错误提示，不会生成天气报告。
        if ("UNAVAILABLE".equals(report.path("forecast").asText())) {
            return null;
        }
        if (!report.path("rainy").isBoolean()) {
            return "公报缺少有效降雨标识";
        }
        boolean rainy = report.path("rainy").booleanValue();
        if (!(rainy ? "RAIN" : "NO_RAIN").equals(report.path("forecast").asText())) {
            return "公报预报类型与降雨标识不一致";
        }
        String description = report.path("description").asText("");
        String reportedAt = report.path("reportedAt").asText("");
        String source = report.path("source").asText("");
        if (!report.path("description").isTextual() || description.isBlank() || INVALID_TEXT.matcher(description).find()
                || source.isBlank() || reportedAt.isBlank()) {
            return "天气描述、来源或时间缺失或无效";
        }
        // 首行是工具约定的来源与类型，后续行是须原样展示的归因，不接受任意前缀匹配。
        String[] lines = source.split("\n", -1);
        if (!(forecast ? FORECAST_SOURCE : CURRENT_SOURCE).equals(lines[0])) {
            return "公报来源与和风天气数据类型不符";
        }
        for (int i = 1; i < lines.length; i++) {
            if (!validAttribution(lines[i])) {
                return "和风天气归因信息无效";
            }
        }
        // 实况以观测时刻为准；逐日预报只核对首次获取时间，不能用目标日代替。
        LocalDateTime updated = LocalDateTime.parse(reportedAt, TIME);
        LocalDateTime now = LocalDateTime.now(ZONE);
        if (!forecast && !updated.toLocalDate().equals(date)) {
            return "实况观测日期不符";
        }
        if (updated.isAfter(now.plusMinutes(5))) {
            return "天气观测或获取时间晚于当前时间超过5分钟";
        }
        int maxHours = forecast ? 18 : 3;
        return updated.isBefore(now.minusHours(maxHours)) ? "公报已过期，超过" + maxHours + "小时" : null;
    }

    /**
     * 校验一条归因，仅允许可见文本和无身份信息的 HTTP(S) 链接，不改写原文。
     *
     * @param text 和风天气归因中的单行说明
     * @return 可以原样展示时为真
     */
    private static boolean validAttribution(String text) {
        if (text.isBlank() || INVALID_TEXT.matcher(text).find()) {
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
            // URI 异常可能携带原始归因，不记录异常正文。
            return false;
        }
    }

    /**
     * 已通过远程天气工具与 Agent 双重核验的天气信息。
     *
     * @param city 目的地
     * @param date 目标日
     * @param description 经工具解析的天气现象等信息
     * @param reportedAt 实况的观测时刻或预报的首次获取时刻（北京时间）
     * @param source 供应方、类型和逐行归因
     * @param rainy 是否有明确降雨现象
     */
    public record Report(
            String city,
            String date,
            String description,
            String reportedAt,
            String source,
            boolean rainy) {

        /**
         * 判断首行中约定的天气类型，不将附加归因当作来源标识。
         *
         * @return 和风天气逐日预报为真
         */
        public boolean isForecast() {
            return FORECAST_SOURCE.equals(source.lines().findFirst().orElse(""));
        }

        /**
         * 将时间与首行来源组合，明确区分获取时刻和观测时刻。
         *
         * @return 供游客核对的来源及时间
         */
        public String timedSource() {
            return (isForecast() ? FORECAST_SOURCE + " · 获取于" : CURRENT_SOURCE + " · 观测于") + reportedAt;
        }

        /**
         * 按原顺序提供归因，避免混入模型上下文。
         *
         * @return 仅用于用户界面展示的各条归因
         */
        public Stream<String> attributions() {
            return source.lines().skip(1);
        }

    }

}
