package com.yq.travel.mcp.service.weather.impl;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.yq.travel.mcp.model.Forecast;
import com.yq.travel.mcp.model.Weather;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.GZIPOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

/** 用本机回环 HTTP 校验和风天气定位、实况和每日预报的真实请求格式，不读取开发凭据。 */
@ExtendWith(OutputCaptureExtension.class)
class QWeatherTest {

    private static final String SEARCH = "/geo/v2/city/lookup";

    private static final String TOKEN = "test-fake-jwt";

    private static final String DALI = """
            {"code":"200","location":[
              {"name":"大理","id":"101290201","lat":"25.58011","lon":"100.20789",
               "country":"中国","adm1":"云南省","adm2":"大理","type":"city","tz":"Asia/Shanghai"}]}
            """;

    private final OffsetDateTime now = OffsetDateTime.now(ZoneId.of("Asia/Shanghai")).withNano(0);

    private final LocalDate today = now.toLocalDate();

    private final List<String> requests = new CopyOnWriteArrayList<>();

    private HttpServer server;

    private WeatherServiceImpl service;

    private volatile String locations = DALI;

    private volatile String live = """
            {"validTime":"%s","condition":{"code":"101","text":"多云"},"temperature":{"value":18,"unit":"°C"}}
            """.formatted(now);

    private volatile String policy = "public, max-age=120";

    private volatile String expires;

    private volatile int status = 200;

    /**
     * 启动仅绑定本机回环地址的上游服务，JWT 由测试中的固定令牌替代。
     *
     * @throws IOException 本机端口不可用
     */
    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::reply);
        server.start();
        URI endpoint = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
        service = new WeatherServiceImpl(new QWeatherClient(endpoint, () -> TOKEN, JsonMapper.builder().build()));
    }

    /** 关闭本例使用的 HTTP 服务。 */
    @AfterEach
    void stop() {
        server.stop(0);
    }

    /**
     * 检查每个请求的认证头和压缩协商，按接口返回压缩的定位结果或天气公报。
     *
     * @param exchange 当前请求与响应通道
     * @throws IOException 本地传输失败
     */
    private void reply(HttpExchange exchange) throws IOException {
        try (exchange) {
            URI uri = exchange.getRequestURI();
            requests.add(URLDecoder.decode(uri.toString(), StandardCharsets.UTF_8));
            if (!("Bearer " + TOKEN).equals(exchange.getRequestHeaders().getFirst("Authorization"))
                    || !"gzip".equals(exchange.getRequestHeaders().getFirst("Accept-Encoding"))
                    || !"GET".equals(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(400, -1);
                return;
            }
            boolean search = SEARCH.equals(uri.getPath());
            int code = search ? 200 : status;
            String body = search ? locations : uri.getPath().contains("/daily/") ? forecast() : live;
            if (code != 200) {
                // 失败正文刻意夹带测试令牌，验证服务不泄露正文也不跟随重定向。
                body = "upstream-sensitive-error " + TOKEN;
                exchange.getResponseHeaders().set("Location", "/redirect");
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
                gzip.write(body.getBytes(StandardCharsets.UTF_8));
            }
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.getResponseHeaders().set("Content-Encoding", "gzip");
            exchange.getResponseHeaders().set("Cache-Control", policy);
            if (expires != null) {
                exchange.getResponseHeaders().set("Expires", expires);
            }
            exchange.sendResponseHeaders(code, bytes.size());
            bytes.writeTo(exchange.getResponseBody());
        }
    }

    /**
     * 构造日期不连续、顺序与请求无关的昼夜预报。
     *
     * @return 和风天气 v1 逐日预报响应
     */
    private String forecast() {
        return """
                {"metadata":{"attributions":["https://developer.qweather.com/attribution.html"]},"days":[
                  {"forecastStartTime":"%sT00:00+08:00","daytime":{"condition":{"code":"100"}},
                   "nighttime":{"condition":{"code":"305"}}},
                  {"forecastStartTime":"%sT00:00+08:00","daytime":{"condition":{"code":"100"}},
                   "nighttime":{"condition":{"code":"101"}}}]}
                """.formatted(today.plusDays(5), today);
    }

    /**
     * 查询五天后的大理，验证请求顺序、经纬度精度及按日复用；实况不读取预报缓存。
     *
     * @param output 采集到的服务日志
     */
    @Test
    void resolvesForecastAndLiveSeparately(CapturedOutput output) {
        Weather trip = service.lookup("大理市", today.plusDays(5), true);
        assertThat(trip.rainy()).isTrue();
        assertThat(trip.description()).isEqualTo("白天晴，夜间小雨");
        assertThat(trip.source()).isEqualTo("和风天气 · 预报\nhttps://developer.qweather.com/attribution.html");
        Weather other = service.lookup("大理市", today, true);
        assertThat(other.reportedAt()).isEqualTo(trip.reportedAt());
        assertThat(other.rainy()).isFalse();
        assertThat(service.lookup("大理市", today.plusDays(1), true).rainy()).isNull();
        Weather observation = service.lookup("大理市", today, false);
        assertThat(observation.description()).isEqualTo("多云 18℃");
        assertThat(observation.source()).isEqualTo("和风天气 · 实况");
        assertThat(requests).containsExactly(
                SEARCH + "?location=大理市&range=cn&number=20&lang=zh",
                "/weather/v1/daily/25.58/100.21?days=10&localTime=true&lang=zh",
                SEARCH + "?location=大理市&range=cn&number=20&lang=zh",
                "/weather/v1/current/25.58/100.21?localTime=true&lang=zh");
        assertThat(output.getAll()).contains("天气公报缓存命中：十日预报", "和风天气城市定位请求完成",
                        "公报中没有目标日期", "耗时", "结果：有降雨", "结果：未提示降雨")
                .doesNotContain(TOKEN, "101290201", "25.58/100.21", "25.58011", "100.20789", "大理", "小雨");
    }

    /** 即使禁止缓存，七天请求也只定位一次、拉取一份预报；缺报不影响其余日期。 */
    @Test
    void readsOneBulletinForTheEntireRangeEvenWhenCachingIsForbidden() {
        policy = "no-store";
        List<Weather> reports = service.lookupRange("大理", today, 7);
        assertThat(reports).hasSize(7);
        assertThat(reports).extracting(Weather::date)
                .containsExactlyElementsOf(today.datesUntil(today.plusDays(7)).map(LocalDate::toString).toList());
        assertThat(reports.get(0).forecast()).isEqualTo(Forecast.NO_RAIN);
        assertThat(reports.get(5).forecast()).isEqualTo(Forecast.RAIN);
        assertThat(reports.get(5).reportedAt()).isEqualTo(reports.get(0).reportedAt());
        for (int i : new int[]{1, 2, 3, 4, 6}) {
            assertThat(reports.get(i)).isEqualTo(Weather.unavailable("大理", today.plusDays(i), "暂时没有该日预报"));
        }
        assertThat(requests).containsExactly(
                SEARCH + "?location=大理&range=cn&number=20&lang=zh",
                "/weather/v1/daily/25.58/100.21?days=10&localTime=true&lang=zh");
        service.lookupRange("大理", today.plusDays(5), 1);
        assertThat(requests).hasSize(4);
    }

    /** 仅在策略允许且公报可用时，按目的地在连续预报与单日预报间共享缓存。 */
    @Test
    void reusesOneValidatedBulletinForRangeAndDailyLookups() {
        List<Weather> reports = service.lookupRange("大理", today.plusDays(1), 5);
        assertThat(reports.get(0).forecast()).isEqualTo(Forecast.UNAVAILABLE);
        assertThat(reports.get(4).forecast()).isEqualTo(Forecast.RAIN);
        assertThat(service.lookup("大理", today.plusDays(5), true)).isEqualTo(reports.get(4));
        assertThat(service.lookupRange("大理", today, 6).get(5)).isEqualTo(reports.get(4));
        assertThat(requests).hasSize(2);
    }

    /** 批量认证失败时不逐日重试或伪造天气，并允许后续恢复。 */
    @Test
    void returnsUnavailableForEveryDayWithoutRepeatingFailedUpstreamCalls() {
        status = 401;
        List<Weather> reports = service.lookupRange("大理", today, 7);
        assertThat(reports).hasSize(7);
        for (int i = 0; i < reports.size(); i++) {
            assertThat(reports.get(i)).isEqualTo(Weather.unavailable("大理", today.plusDays(i), "天气服务认证失败"));
        }
        assertThat(requests).hasSize(2);
        status = 200;
        assertThat(service.lookupRange("大理", today, 1).get(0).forecast()).isEqualTo(Forecast.NO_RAIN);
        assertThat(requests).hasSize(4);
    }

    /** 上级行政区不能忽略；同名区县需按省市匹配，不能直接取首条或把输入当作位置编码。 */
    @Test
    void requiresUnambiguousDomesticCity() {
        locations = """
                {"code":"200","location":[
                  {"country":"中国","type":"city","name":"鼓楼","id":"101190106","adm1":"江苏省","adm2":"南京",
                   "lat":"32.07","lon":"118.77","tz":"Asia/Shanghai"},
                  {"country":"中国","type":"city","name":"鼓楼","id":"101190801","adm1":"江苏省","adm2":"徐州",
                   "lat":"34.28","lon":"117.18","tz":"Asia/Shanghai"}]}
                """;
        assertThat(service.lookup("320302", today, false).rainy()).isNull();
        assertThat(requests).isEmpty();
        assertThat(service.lookup("鼓楼区", today, false).rainy()).isNull();
        assertThat(service.lookup("江苏省福州市鼓楼区", today, false).rainy()).isNull();
        assertThat(requests).allMatch(value -> value.startsWith(SEARCH));
        assertThat(service.lookup("江苏省徐州市鼓楼区", today, false).rainy()).isFalse();
        assertThat(requests.get(2)).contains("?location=鼓楼区&");
        assertThat(requests.get(3)).startsWith("/weather/v1/current/34.28/117.18?");
    }

    /** 每个无效候选均独立核对，防止多个错误候选仅因重名而恰好被拒绝。 */
    @Test
    void rejectsUntrustedLocations() {
        List<String> invalid = List.of(DALI.replace("中国", "美国"), DALI.replace("city", "poi"),
                DALI.replace("25.58011", "91.00"), DALI.replace("100.20789", "181.00"),
                DALI.replace("25.58011", "../15"), DALI.replace("大理", "大理古城"));
        for (String entry : invalid) {
            locations = entry;
            assertThat(service.lookup("大理", today, true).forecast()).isEqualTo(Forecast.UNAVAILABLE);
        }
        assertThat(requests).hasSize(invalid.size()).allMatch(value -> value.startsWith(SEARCH));
    }

    /**
     * 即使 HTTP 为 200、候选字段完整，城市定位业务失败也不能继续请求天气或污染缓存。
     *
     * @param output 采集到的定位失败日志
     */
    @Test
    void rejectsGeoBusinessErrorsEvenWhenHttpSucceeded(CapturedOutput output) {
        locations = DALI.replace("\"200\"", "\"403\",\"message\":\"private-error\"");
        Weather failed = service.lookup("大理", today, false);
        assertThat(failed.forecast()).isEqualTo(Forecast.UNAVAILABLE);
        assertThat(failed.description()).doesNotContain("private-error");
        assertThat(requests).hasSize(1).allMatch(value -> value.startsWith(SEARCH));
        assertThat(output.getAll()).contains("403").doesNotContain("private-error", TOKEN, "大理");
        locations = DALI;
        assertThat(service.lookup("大理", today, false).rainy()).isFalse();
        assertThat(requests).hasSize(3);
    }

    /** 未知天气现象、禁止缓存指令、零有效期或已过期的公报都必须重新查询，不回退到旧值。 */
    @Test
    void respectsCachePolicyAndRejectsInvalidBulletins() {
        String valid = live;
        live = live.replace("\"101\"", "\"999\"");
        assertThat(service.lookup("大理", today, false).rainy()).isNull();
        live = valid;
        for (String directive : List.of("no-store", "max-age=0", "no-cache", "private")) {
            policy = directive;
            assertThat(service.lookup("大理", today, false).rainy()).isFalse();
        }
        policy = "public";
        expires = "Wed, 21 Oct 2015 07:28:00 GMT";
        assertThat(service.lookup("大理", today, false).rainy()).isFalse();
        live = "{}";
        assertThat(service.lookup("大理", today, false).rainy()).isNull();
        assertThat(requests).hasSize(14);
    }

    /**
     * 认证、配额、重定向及错误正文不改变晴雨判断，不自动重试或跟随重定向。
     *
     * @param output 采集到的服务日志
     */
    @Test
    void handlesProviderErrorsWithoutRedirectsOrLeaks(CapturedOutput output) {
        for (int code : List.of(401, 403, 429, 302)) {
            status = code;
            Weather result = service.lookup("大理", today, true);
            assertThat(result.rainy()).isNull();
            assertThat(result.description()).doesNotContain(TOKEN, "upstream-sensitive-error");
        }
        assertThat(requests).hasSize(8).noneMatch(value -> value.contains(TOKEN) || value.contains("redirect"));
        assertThat(output.getAll()).contains("HTTP 状态401", "HTTP 状态403", "HTTP 状态429", "HTTP 状态302", "调用频率或配额超限")
                .doesNotContain(TOKEN, "upstream-sensitive-error", "大理", "25.58/100.21", "25.58011", "100.20789");
    }

}
