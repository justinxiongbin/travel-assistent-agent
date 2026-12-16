package com.yq.travel.mcp.service.weather.impl;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

import com.yq.travel.mcp.model.ForecastRange;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 使用同一个 Spring RestClient 调用和风 GeoAPI 和 v1 天气接口，不记录 URL 或请求头。 */
@Slf4j
final class QWeatherClient {

    private static final int MAX_BYTES = 1_048_576;

    private static final Pattern MAX_AGE = Pattern.compile("(?:^|,)\\s*max-age\\s*=\\s*\"?(\\d+)");

    private final RestClient client;

    private final JsonMapper jsonMapper;

    private final URI endpoint;

    private final Supplier<String> token;

    /**
     * 复用连接池，禁止跨站重定向，以免将认证头带到其他主机。
     *
     * @param endpoint 已校验的独立 HTTPS 地址，测试使用本机回环地址
     * @param token 为每个请求提供当前有效的短期 JWT
     * @param jsonMapper Spring 管理的 JSON 解析器
     */
    QWeatherClient(URI endpoint, Supplier<String> token, JsonMapper jsonMapper) {
        this.endpoint = endpoint;
        this.token = token;
        this.jsonMapper = jsonMapper;
        HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(2)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(4));
        client = RestClient.builder().requestFactory(factory)
                .defaultHeader(HttpHeaders.ACCEPT_ENCODING, "gzip")
                .build();
    }

    /**
     * 获取中文城市候选列表，仅供本次定位，不缓存。
     *
     * @param name 已校验的国内城市或区县名
     * @return 当次定位的临时候选列表
     */
    JsonNode locations(String name) {
        String query = URLEncoder.encode(name, StandardCharsets.UTF_8);
        JsonNode result = get("/geo/v2/city/lookup?location=" + query + "&range=cn&number=20&lang=zh", "城市定位").body();
        // GeoAPI 即使传输成功，也必须检查业务状态，不采信错误结果中的坐标。
        String code = result.path("code").asString("");
        if (!"200".equals(code)) {
            if ("204".equals(code)) {
                return jsonMapper.createArrayNode();
            }
            int status = code.matches("[0-9]{3}") ? Integer.parseInt(code) : 0;
            log.warn("和风天气城市定位失败，业务状态{}，原因：{}", status, reason(status));
            throw new UpstreamFailure(status);
        }
        return result.path("location");
    }

    /**
     * 仅用服务端定位的坐标查询天气，使用新版 v1 接口，纬度在前。
     *
     * @param latitude 四舍五入到两位小数的纬度
     * @param longitude 四舍五入到两位小数的经度
     * @param forecast 是否需要包含今天在内的十日预报
     * @return 原始公报、首次获取时刻与最晚复用时刻
     */
    Bulletin weather(String latitude, String longitude, boolean forecast) {
        String type = forecast ? "daily" : "current";
        String query = forecast ? "?days=" + ForecastRange.MAX_DAYS + "&localTime=true&lang=zh"
                : "?localTime=true&lang=zh";
        return get("/weather/v1/" + type + "/" + latitude + "/" + longitude + query,
                forecast ? "十日预报" : "当前实况");
    }

    /**
     * 按请求设置最新的 JWT，并限制解压后响应大小。失败仅记录固定阶段与受控错误分类。
     *
     * @param path 服务端构造的接口路径
     * @param operation 日志中的中文操作名
     * @return 首次读取的公报，定位响应只取正文
     */
    private Bulletin get(String path, String operation) {
        long started = System.nanoTime();
        log.info("开始调用和风天气远程 API：{}", operation);
        try {
            return client.get().uri(endpoint.resolve(path))
                    .headers(headers -> headers.setBearerAuth(token.get()))
                    .exchange((request, response) -> {
                        int status = response.getStatusCode().value();
                        if (status != 200) {
                            // 不信任错误正文，不跟随跳转，不用错误响应覆盖缓存。
                            log.warn("和风天气{}请求失败，HTTP 状态{}，原因：{}，耗时{}ms", operation, status, reason(status),
                                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
                            throw new UpstreamFailure(status);
                        }
                        HttpHeaders headers = response.getHeaders();
                        JsonNode body;
                        try (InputStream stream = decode(response.getBody(), headers.getFirst(HttpHeaders.CONTENT_ENCODING))) {
                            byte[] bytes = stream.readNBytes(MAX_BYTES + 1);
                            if (bytes.length == 0 || bytes.length > MAX_BYTES) {
                                throw new IOException("天气响应长度无效");
                            }
                            body = jsonMapper.readTree(bytes);
                        }
                        Instant fetchedAt = Instant.now();
                        log.info("和风天气{}请求完成，HTTP 状态{}，耗时{}ms", operation, status,
                                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
                        return new Bulletin(body, fetchedAt, expires(headers, fetchedAt));
                    });
        } catch (UpstreamFailure failure) {
            throw failure;
        } catch (RuntimeException ex) {
            // Spring 的网络异常消息可能包含完整 URL，日志只保留根因类型。
            Throwable cause = ex.getCause() == null ? ex : ex.getCause();
            log.warn("和风天气{}调用未完成，异常类型{}，耗时{}ms", operation, cause.getClass().getSimpleName(),
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            throw ex;
        }
    }

    /**
     * 区分身份、权限及接口错误，避免将上游错误原文泄露给游客。
     *
     * @param status HTTP 或 GeoAPI 状态码
     * @return 可安全写入服务日志的诊断说明
     */
    private static String reason(int status) {
        return switch (status) {
            case 400 -> "参数格式不符合接口约定";
            case 401 -> "请核对和风天气 JWT、独立域名和系统时钟";
            case 402 -> "请核查和风天气账户计费状态";
            case 403 -> "请检查凭据的 GeoAPI、天气预报权限或应用限制";
            case 404 -> "未找到请求的数据或接口";
            case 429 -> "调用频率或配额超限";
            default -> "上游未返回成功状态";
        };
    }

    /**
     * 使用平台要求的压缩传输；解压后的大小由调用方限制。
     *
     * @param stream 原始响应流
     * @param encoding 上游返回的编码方式
     * @return 待解析的明文流
     * @throws IOException 响应压缩格式不受支持或无效
     */
    private static InputStream decode(InputStream stream, String encoding) throws IOException {
        return switch (encoding == null ? "identity" : encoding.strip().toLowerCase(Locale.ROOT)) {
            case "gzip" -> new GZIPInputStream(stream);
            case "identity" -> stream;
            default -> throw new IOException("不支持的天气响应编码");
        };
    }

    /**
     * 天气公报复用不超过三分钟，同时尊重服务端更短的有效期及禁止缓存指令。
     *
     * @param headers 上游响应头
     * @param fetchedAt 实际收到公报的时刻
     * @return 最晚可复用时间；禁止复用时返回纪元起点
     */
    private static Instant expires(HttpHeaders headers, Instant fetchedAt) {
        String policy = String.join(",", headers.getOrEmpty(HttpHeaders.CACHE_CONTROL)).toLowerCase(Locale.ROOT);
        if (policy.contains("no-store") || policy.contains("no-cache") || policy.contains("private")) {
            return Instant.EPOCH;
        }
        long seconds = 180;
        Matcher maxAge = MAX_AGE.matcher(policy);
        if (maxAge.find()) {
            seconds = Math.min(seconds, Long.parseLong(maxAge.group(1)));
        }
        Instant limit = fetchedAt.plusSeconds(seconds);
        long expires = headers.getExpires();
        return expires < 0 || expires > limit.toEpochMilli() ? limit : Instant.ofEpochMilli(expires);
    }

    /** 只缓存校验通过的气象公报，命中缓存时保留原来的首次获取时间。 */
    record Bulletin(JsonNode body, Instant fetchedAt, Instant expires) {
    }

    /** 只携带本地控制的安全失败提示，不保留上游异常正文。 */
    static final class UpstreamFailure extends RuntimeException {

        /**
         * 将认证错误与一般上游故障分开。
         *
         * @param status HTTP 或 GeoAPI 状态码
         */
        UpstreamFailure(int status) {
            super(status == 401 || status == 403 ? "天气服务认证失败" : "天气服务暂不可用");
        }

    }

}
