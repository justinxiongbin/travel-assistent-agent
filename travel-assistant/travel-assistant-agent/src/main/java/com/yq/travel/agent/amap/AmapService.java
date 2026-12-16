package com.yq.travel.agent.amap;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yq.travel.framework.exception.VisitorException;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.event.Level;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskDecorator;
import org.springframework.core.task.support.ContextPropagatingTaskDecorator;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 服务端高德 Web 服务客户端。地点和折线均使用 GCJ-02，经度在前。 */
@Slf4j
@Service
public class AmapService implements AutoCloseable {

    public record City(String name, String adcode, double longitude, double latitude) {

    }

    public record Place(String id, String name, String address, double longitude, double latitude, String type) {

    }

    public record Leg(Integer meters, Integer seconds, List<String> polyline, String mode) {

    }

    record Point(double lng, double lat) {

    }

    private static final URI AMAP = URI.create("https://restapi.amap.com");

    private static final Pattern PAIR = Pattern.compile("-?\\d{1,3}(?:\\.\\d{1,12})?,-?\\d{1,2}(?:\\.\\d{1,12})?");

    private static final Leg UNKNOWN = new Leg(null, null, List.of(), "待查询");

    // 组合名称查最上级区划及下两级。只沿高德返回的父子关系匹配，不剥掉上级后做全国模糊搜索。
    private static final Pattern PARENT = Pattern.compile("^.{2,}?(?:特别行政区|自治区|自治州|地区|省|市|盟)(?=.{2,}$)");

    private static final Pattern SUFFIX = Pattern.compile("特别行政区|(?:\\p{IsHan}{1,2}族){0,4}自治[州县旗]|地区|区|县|旗|盟");

    private static final String PLACE_SEARCH = "/v5/place/text";

    private static final long SEARCH_INTERVAL_MS = 300;

    private static final long SEARCH_BACKOFF_MS = 1050;

    private long nextSearchNanos = System.nanoTime();

    private final String key;

    private final URI endpoint;

    private final ObjectMapper json = new ObjectMapper();

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();

    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(3, 3, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(48), new ThreadPoolExecutor.AbortPolicy());

    private final TaskDecorator taskDecorator = new ContextPropagatingTaskDecorator();

    // 在提交路段任务时捕获调用上下文，复用工作线程后自动恢复原 MDC。
    private final Executor routeExecutor = task -> workers.execute(taskDecorator.decorate(task));

    /**
     * 使用高德 Web 服务地址创建客户端。
     *
     * @param key 仅服务端持有的访问密钥
     */
    @Autowired
    public AmapService(@Value("${TRAVEL_ASSISTANT_AMAP_WEB_KEY:}") String key) {
        this(key, AMAP);
    }

    /**
     * 创建真实服务或本地回环测试客户端，禁止使用其他外部地址。
     *
     * @param key 服务密钥
     * @param endpoint 高德服务或测试端点
     */
    public AmapService(String key, URI endpoint) {
        if (!AMAP.equals(endpoint) && !"127.0.0.1".equals(endpoint.getHost())) {
            throw new IllegalArgumentException("高德服务地址无效");
        }
        this.key = key.strip();
        this.endpoint = endpoint;
        workers.allowCoreThreadTimeOut(true);
    }

    /**
     * 仅在上级行政区范围内递归收集匹配项，保留同名候选供歧义校验。
     *
     * @param rows 当前行政区列表
     * @param target 尚未匹配的名称
     * @param parentPrefix 行政区编码前缀
     * @param exact 精确匹配结果
     * @param shortNames 简称匹配结果
     */
    private static void matchAreas(
            JsonNode rows,
            String target,
            String parentPrefix,
            Map<String, JsonNode> exact,
            Map<String, JsonNode> shortNames) {
        if (!rows.isArray()) {
            return;
        }
        for (JsonNode area : rows) {
            String name = area.path("name").asText("");
            String level = area.path("level").asText("");
            String code = area.path("adcode").asText("");
            if (name.isBlank() || !code.matches("[0-9]{6}") || !code.startsWith(parentPrefix)) {
                continue;
            }
            boolean province = "province".equals(level);
            boolean city = "city".equals(level);
            if (!province && !city && !"district".equals(level)) {
                continue;
            }
            if ((province || city) && parentPrefix.length() < 4) {
                boolean qualified = target.startsWith(name) && target.length() > name.length();
                // 输入省名和区县时，允许略写中间的市名，但必须在该省全部下级中唯一。
                if (qualified || city && parentPrefix.length() == 2) {
                    String rest = qualified ? target.substring(name.length()) : target;
                    matchAreas(area.path("districts"), rest, code.substring(0, province ? 2 : 4), exact, shortNames);
                }
            }
            if (province && !name.endsWith("市") && !name.endsWith("特别行政区")) {
                continue;
            }
            // 城市省略“市”时仍优先于同字根区县（如长沙市与长沙县），同名区县绝不取首条。
            if (target.equals(code) || target.equals(name) || name.equals(target + "市")) {
                exact.put(code, area);
            } else if (target.length() >= 2 && name.startsWith(target)
                    && SUFFIX.matcher(name.substring(target.length())).matches()) {
                shortNames.put(code, area);
            }
        }
    }

    /**
     * 解析唯一目的地，歧义时要求用户补充上级区域。
     *
     * @param city 城市或区县名称、行政区划代码
     * @return 唯一匹配的目的地
     */
    public City resolve(String city) {
        long started = System.nanoTime();
        String target = checked(city, 40).replaceAll("(?U)\\s+", "");
        Matcher parent = PARENT.matcher(target);
        boolean qualified = parent.find();
        String keyword = qualified ? parent.group() : target;
        JsonNode districts = get("/v3/config/district", Map.of("keywords", keyword, "subdistrict", qualified ? "2" : "0"))
                .path("districts");
        if (!districts.isArray()) {
            log.warn("高德远程 Web API 行政区核验失败，原因：缺少地区列表，返回状态503，耗时{}ms", elapsedMs(started));
            throw unavailable();
        }
        Map<String, JsonNode> exact = new LinkedHashMap<>();
        Map<String, JsonNode> shortNames = new LinkedHashMap<>();
        matchAreas(districts, target, "", exact, shortNames);
        Map<String, JsonNode> matches = exact.isEmpty() ? shortNames : exact;
        if (matches.size() != 1) {
            log.info("高德远程 Web API 行政区核验未通过，{}，返回状态400，耗时{}ms",
                    matches.isEmpty() ? "未匹配到地区" : "匹配到多个同名地区", elapsedMs(started));
            throw new VisitorException(400, "请填写带上级市或省名的目的地，或提供六位行政区划代码。");
        }
        JsonNode area = matches.values().iterator().next();
        Point center = point(area.path("center").asText());
        if (center == null) {
            log.warn("高德远程 Web API 行政区核验失败，原因：缺少有效中心点，返回状态503，耗时{}ms", elapsedMs(started));
            throw unavailable();
        }
        return new City(area.path("name").asText(), area.path("adcode").asText(), center.lng, center.lat);
    }

    /**
     * 查询目的地内的首批地点。
     *
     * @param city 目标行政区
     * @param keyword 搜索词
     * @param limit 需要的地点数量
     * @return 去重后的地点
     */
    public List<Place> search(City city, String keyword, int limit) {
        return search(city, keyword, limit, 1);
    }

    /**
     * 分页查询地点，过滤行政区或坐标不合规的结果。
     *
     * @param city 目标行政区
     * @param keyword 搜索词
     * @param limit 当前页的最大地点数
     * @param page 页码，从 1 开始
     * @return 去重后的有效地点
     */
    public List<Place> search(City city, String keyword, int limit, int page) {
        long started = System.nanoTime();
        if (page < 1 || page > 3) {
            throw new VisitorException(400, "仅可查询地点的前 3 页。");
        }
        if (city == null || city.adcode() == null || !city.adcode().matches("[0-9]{6}")) {
            throw new VisitorException(400, "请先选择有效的城市。");
        }
        if (limit <= 0) {
            return List.of();
        }
        int size = Math.min(limit, 25);
        JsonNode pois = get(PLACE_SEARCH, Map.of("keywords", checked(keyword, 80), "region", city.adcode(),
                "city_limit", "true", "page_size", String.valueOf(size), "page_num", String.valueOf(page))).path("pois");
        if (!pois.isArray()) {
            log.warn("高德远程 Web API 地点核验失败，原因：缺少地点列表，返回状态503，耗时{}ms", elapsedMs(started));
            throw unavailable();
        }
        Map<String, Place> results = new LinkedHashMap<>();
        String code = city.adcode();
        // 直辖市和地级市允许下属区县；区县查询不可混入相邻城市。
        int digits = code.endsWith("0000") ? 2 : code.endsWith("00") ? 4 : 6;
        for (JsonNode poi : pois) {
            String district = poi.path("adcode").asText();
            if (!district.matches("[0-9]{6}") || !district.startsWith(code.substring(0, digits))) {
                continue;
            }
            Point loc = point(poi.path("location").asText());
            String id = poi.path("id").asText("").strip();
            String name = poi.path("name").asText("").strip();
            if (loc == null || id.isBlank() || name.isBlank()) {
                continue;
            }
            results.putIfAbsent(id, new Place(id, name, poi.path("address").asText(""),
                    loc.lng, loc.lat, poi.path("type").asText("")));
            if (results.size() == size) {
                break;
            }
        }
        log.debug("高德远程 Web API 地点筛选完成，保留{}个候选地点，耗时{}ms", results.size(), elapsedMs(started));
        return List.copyOf(results.values());
    }

    /**
     * 直线距离仅用于选择服务，不作为路程展示。路径规划失败时整段留空。
     *
     * @param from 路段起点
     * @param to 路段终点
     * @return 经高德验证的路段，失败时返回待查询状态
     */
    public Leg route(Place from, Place to) {
        long started = System.nanoTime();
        double dy = Math.toRadians(to.latitude - from.latitude);
        double dx = Math.toRadians(to.longitude - from.longitude)
                * Math.cos(Math.toRadians((to.latitude + from.latitude) / 2));
        boolean walking = 6_371_000 * Math.hypot(dx, dy) <= 1500;
        try {
            JsonNode path = get("/v5/direction/" + (walking ? "walking" : "driving"),
                    Map.of("origin", coordinates(from), "destination", coordinates(to), "show_fields", "cost,polyline"))
                    .path("route").path("paths").path(0);
            int distance = path.path("distance").asInt(-1);
            int duration = path.path("cost").path("duration").asInt(-1);
            if (distance < 0 || duration < 0) {
                log.debug("高德远程 Web API 未返回完整里程或时长，本段标为待查询，耗时{}ms", elapsedMs(started));
                return UNKNOWN;
            }
            return new Leg(distance, duration, shape(path.path("steps")), walking ? "步行" : "驾车");
        } catch (VisitorException ex) {
            return UNKNOWN;
        }
    }

    /**
     * 并发查询当天相邻地点间的路段；过载或超时不阻塞整份行程。
     *
     * @param ordered 已按游览顺序排列的地点
     * @return 按原始顺序排列的路段，缺失项保留占位
     */
    public List<Leg> routes(List<Place> ordered) {
        long started = System.nanoTime();
        log.info("开始通过高德远程 Web API 规划{}个相邻路段", Math.max(0, ordered.size() - 1));
        List<CompletableFuture<Leg>> jobs = new ArrayList<>();
        int rejected = 0;
        for (int i = 1; i < ordered.size(); i++) {
            Place from = ordered.get(i - 1);
            Place to = ordered.get(i);
            try {
                // null 仅在任务超时时出现，便于区分队列等待过长和服务未返回路线。
                jobs.add(CompletableFuture.supplyAsync(() -> route(from, to), routeExecutor)
                        .completeOnTimeout(null, 8, TimeUnit.SECONDS));
            } catch (RejectedExecutionException ex) {
                rejected++;
                jobs.add(CompletableFuture.completedFuture(UNKNOWN));
            }
        }
        List<Leg> legs = new ArrayList<>(jobs.size());
        int timeouts = 0;
        for (CompletableFuture<Leg> job : jobs) {
            Leg leg = job.join();
            if (leg == null) {
                timeouts++;
                leg = UNKNOWN;
            }
            legs.add(leg);
        }
        long missing = legs.stream().filter(leg -> leg == UNKNOWN).count();
        if (missing > 0) {
            log.warn("高德远程 Web API 路线规划部分降级，共{}段，待查询{}段（队列已满{}段、超时{}段、结果不可用{}段），耗时{}ms",
                    legs.size(), missing, rejected, timeouts, missing - rejected - timeouts, elapsedMs(started));
        } else {
            log.info("高德远程 Web API 路线规划成功，共{}段，耗时{}ms", legs.size(), elapsedMs(started));
        }
        return List.copyOf(legs);
    }

    /**
     * 序列化高德所需的经纬度顺序，坐标不进入日志。
     *
     * @param p 地点
     * @return 接口参数值
     */
    private static String coordinates(Place p) {
        return String.format(Locale.ROOT, "%.6f,%.6f", p.longitude, p.latitude);
    }

    /**
     * 校验并解析一对经纬度。
     *
     * @param pair 高德返回的坐标文本
     * @return 有效坐标，非法时返回 null
     */
    static Point point(String pair) {
        if (pair == null || !PAIR.matcher(pair).matches()) {
            return null;
        }
        int split = pair.indexOf(',');
        double lng = Double.parseDouble(pair.substring(0, split));
        double lat = Double.parseDouble(pair.substring(split + 1));
        if (Math.abs(lng) > 180 || Math.abs(lat) > 90 || (lng == 0 && lat == 0)) {
            return null;
        }
        return new Point(lng, lat);
    }

    /**
     * 合并相邻步骤并抽稀路线，任意节点损坏时不展示不完整路线。
     *
     * @param steps 高德返回的路线步骤
     * @return 可用于预览的折线
     */
    private static List<String> shape(JsonNode steps) {
        List<String> points = new ArrayList<>();
        if (!steps.isArray()) {
            return List.of();
        }
        for (JsonNode step : steps) {
            String line = step.path("polyline").asText("");
            if (line.isBlank()) {
                return List.of();
            }
            // 驾车常见 lng,lat;lng,lat；步行接口也可能把整段展平为 lng,lat,lng,lat。
            String[] pairs = line.split(";");
            if (pairs.length == 1 && line.indexOf(',') != line.lastIndexOf(',')) {
                String[] values = pairs[0].split(",", -1);
                if (values.length % 2 != 0) {
                    return List.of();
                }
                pairs = new String[values.length / 2];
                for (int i = 0; i < pairs.length; i++) {
                    pairs[i] = values[2 * i] + "," + values[2 * i + 1];
                }
            }
            for (String pair : pairs) {
                if (point(pair) == null) {
                    return List.of();
                }
                if (points.isEmpty() || !points.get(points.size() - 1).equals(pair)) {
                    points.add(pair);
                }
            }
        }
        // 预览按原顺序抽稀并保留首尾，导航仍以高德地图为准。
        if (points.size() < 2) {
            return List.of();
        }
        int limit = 96;
        if (points.size() <= limit) {
            return List.copyOf(points);
        }
        List<String> selected = new ArrayList<>(limit);
        for (int i = 0; i < limit; i++) {
            selected.add(points.get(i * (points.size() - 1) / (limit - 1)));
        }
        return List.copyOf(selected);
    }

    /**
     * 校验外发关键词长度及控制字符。
     *
     * @param text 待校验的文本
     * @param limit 允许的最大长度
     * @return 去除首尾空白的关键词
     */
    static String checked(String text, int limit) {
        if (text == null || text.isBlank() || text.length() > limit || text.codePoints().anyMatch(Character::isISOControl)) {
            throw new VisitorException(400, "请检查城市或地点名称。");
        }
        return text.strip();
    }

    /**
     * 发送固定接口的高德请求，仅对地点搜索的明确秒级限频退避一次。
     *
     * @param path 代码内固定的服务路径
     * @param query 查询参数，不得写入日志
     * @return 校验通过的高德响应
     * @throws VisitorException 服务未配置、请求失败或上游拒绝时抛出
     */
    private JsonNode get(String path, Map<String, String> query) {
        // 从固定的接口路径选择业务名称，不输出请求路径、查询串或上游原文。
        String operation = switch (path) {
            case "/v3/config/district" -> "行政区查询";
            case PLACE_SEARCH -> "地点搜索";
            case "/v5/direction/walking" -> "步行路线规划";
            case "/v5/direction/driving" -> "驾车路线规划";
            default -> "地图查询";
        };
        if (key.isEmpty()) {
            log.warn("跳过高德远程 Web API {}，原因：服务未配置，返回状态503", operation);
            throw new VisitorException(503, "地图服务尚未配置，暂时无法查询地点。");
        }
        if (Thread.currentThread().isInterrupted()) {
            log.warn("跳过高德远程 Web API {}，原因：线程中断，返回状态503", operation);
            throw unavailable();
        }
        String params = query.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + encode(entry.getValue()))
                .collect(Collectors.joining("&"));
        boolean search = PLACE_SEARCH.equals(path);
        // 每个路段的正常请求放在调试级别，业务日志按批次汇总。
        Level level = path.startsWith("/v5/direction/") ? Level.DEBUG : Level.INFO;
        for (int attempt = 1; attempt <= 2; attempt++) {
            long started = System.nanoTime();
            int status = 0;
            log.atLevel(level).log("开始调用高德远程 Web API 进行{}，第{}次请求", operation, attempt);
            try {
                if (search) {
                    awaitSearchSlot(attempt == 2);
                }
                HttpRequest request = HttpRequest.newBuilder(endpoint.resolve(path + "?key=" + encode(key) + "&" + params))
                        .timeout(Duration.ofSeconds(4))
                        .GET()
                        .build();
                HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
                status = response.statusCode();
                if (status != 200) {
                    log.warn("高德远程 Web API {}失败，HTTP 状态{}，第{}次请求，耗时{}ms",
                            operation, status, attempt, elapsedMs(started));
                    throw unavailable();
                }
                JsonNode result = json.readTree(response.body());
                if (result == null) {
                    throw new IOException("高德未返回内容");
                }
                String code = infoCode(result);
                if ("1".equals(result.path("status").asText())
                        && "10000".equals(result.path("infocode").asText("10000"))) {
                    log.atLevel(level).log("高德远程 Web API {}请求成功，HTTP 状态{}，高德业务码（infocode）{}，"
                                    + "第{}次请求，耗时{}ms", operation, status, code, attempt, elapsedMs(started));
                    return result;
                }
                // 未知错误、鉴权、日配额、分钟级封停均不重发；上游原始 info 可能含用户数据。
                if (search && attempt == 1 && isQpsLimit(code)) {
                    log.warn("高德远程 Web API 地点搜索触发秒级限流，HTTP 状态{}，高德业务码（infocode）{}，"
                                    + "耗时{}ms，将等待{}ms后重试一次", status, code, elapsedMs(started), SEARCH_BACKOFF_MS);
                    continue;
                }
                log.warn("高德远程 Web API {}失败，原因：上游拒绝请求，HTTP 状态{}，高德业务码（infocode）{}，"
                                + "第{}次请求，耗时{}ms", operation, status, code, attempt, elapsedMs(started));
                throw unavailable();
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                log.warn("高德远程 Web API {}中断，异常类型{}，耗时{}ms",
                        operation, ex.getClass().getSimpleName(), elapsedMs(started));
                throw unavailable();
            } catch (IOException | IllegalArgumentException ex) {
                String reason = ex instanceof HttpTimeoutException
                        ? "请求超时" : status == 0 ? "请求未完成" : "响应解析异常";
                log.warn("高德远程 Web API {}失败，原因：{}，HTTP 状态{}，异常类型{}，耗时{}ms",
                        operation, reason, status == 0 ? "未收到" : status,
                        ex.getClass().getSimpleName(), elapsedMs(started));
                throw unavailable();
            }
        }
        throw unavailable();
    }

    /**
     * 为同一客户端的地点请求错开起始时间，限频时共享冷却窗口，等待期间释放锁。
     *
     * @param retry 是否为上次明确限频后的唯一重试
     * @throws InterruptedException 等待时被取消则立即结束，不再发起请求
     */
    private synchronized void awaitSearchSlot(boolean retry) throws InterruptedException {
        if (retry) {
            nextSearchNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(SEARCH_BACKOFF_MS);
        }
        long remaining = nextSearchNanos - System.nanoTime();
        while (remaining > 0) {
            TimeUnit.NANOSECONDS.timedWait(this, remaining);
            remaining = nextSearchNanos - System.nanoTime();
        }
        nextSearchNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(SEARCH_INTERVAL_MS);
    }

    /**
     * 仅提取固定格式的错误码。网关缺少 infocode 时只识别已知的秒级限频标识。
     *
     * @param result 高德响应
     * @return 可安全记录的数字码或固定占位文字
     */
    static String infoCode(JsonNode result) {
        String code = result.path("infocode").asText(result.path("errcode").asText(""));
        if (!code.isBlank()) {
            return code.matches("[0-9]{5}") ? code : "格式无效";
        }
        return switch (result.path("info").asText(result.path("errmsg").asText("")).strip()) {
            case "CQPS_HAS_EXCEEDED_THE_LIMIT" -> "10019";
            case "CKQPS_HAS_EXCEEDED_THE_LIMIT" -> "10020";
            case "CUQPS_HAS_EXCEEDED_THE_LIMIT" -> "10021";
            default -> "未提供";
        };
    }

    /**
     * 只认可明确的单机、服务、密钥或账号秒级限频码。
     *
     * @param code 规范化的错误码
     * @return 是否允许执行一次短退避
     */
    private static boolean isQpsLimit(String code) {
        return switch (code) {
            case "10015", "10019", "10020", "10021" -> true;
            default -> false;
        };
    }

    /**
     * 计算单次请求或一批路段的耗时。
     *
     * @param started 开始时的单调时钟读数
     * @return 已用毫秒数
     */
    private static long elapsedMs(long started) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }

    /**
     * 将单个参数按 UTF-8 编码。
     *
     * @param value 参数原文
     * @return 可用于查询串的参数
     */
    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /**
     * 生成不含上游响应或密钥的业务异常。
     *
     * @return 统一的地图服务不可用异常
     */
    private static VisitorException unavailable() {
        return new VisitorException(503, "暂时无法查询高德地图，请稍后重试。");
    }

    /** 关闭服务时停止路段工作线程。 */
    @Override
    public void close() {
        workers.shutdownNow();
    }

}
