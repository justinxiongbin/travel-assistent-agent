package com.yq.travel.agent.amap;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yq.travel.agent.amap.AmapService.Point;
import com.yq.travel.framework.exception.VisitorException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** 将高德官方 MCP 结果裁剪为行程咨询所需的可信字段，不把上游原文或链接透传给模型。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AmapMcpPlaces {

    private static final Pattern POI_ID = Pattern.compile("[A-Za-z0-9_-]{1,128}");

    private final AmapMcpClient client;

    private final ObjectMapper objectMapper;

    /** 搜索工具只有候选信息，不把候选误当成已有坐标的路线站点。 */
    public record Spot(String id, String name, String address) {
    }

    /** 详情工具返回的地理位置与可选营业信息。 */
    public record Detail(String id, String name, String address, String city, double longitude, double latitude,
                         String hours, String rating) {
    }

    /**
     * 在指定城市搜索地点，限制结果范围；规划所需的批量坐标仍由 Web 服务一次提供。
     *
     * @param city 用户指定的城市
     * @param keyword 短地点名或类别
     * @return 按上游排序去重的候选地点
     */
    public List<Spot> search(String city, String keyword) {
        return spots(query("maps_text_search", Map.of(
                "city", AmapService.checked(city, 40), "keywords", AmapService.checked(keyword, 80), "citylimit", true)));
    }

    /**
     * 以已核实的行程站点或地点详情为中心查询周边。
     *
     * @param longitude 中心经度
     * @param latitude 中心纬度
     * @param keyword 搜索类别
     * @param radius 半径，单位米
     * @return 周边候选地点
     */
    public List<Spot> around(double longitude, double latitude, String keyword, int radius) {
        if (radius < 1 || radius > 5000) {
            throw new VisitorException(400, "周边搜索范围应在 1 到 5000 米之间");
        }
        // 官方工具把 radius 定义为字符串，而非数值。
        return spots(query("maps_around_search", Map.of(
                "location", location(longitude, latitude), "keywords", AmapService.checked(keyword, 32),
                "radius", Integer.toString(radius))));
    }

    /**
     * 按已获得的 POI 标识查询详情，不接受错配的标识或无效坐标。
     *
     * @param poiId 搜索结果或行程中已有的高德地点编号
     * @return 地点详情；未查到时返回 null
     */
    public Detail detail(String poiId) {
        if (poiId == null || !POI_ID.matcher(poiId).matches()) {
            throw new VisitorException(400, "地点编号无效");
        }
        JsonNode data = query("maps_search_detail", Map.of("id", poiId));
        if (data.isEmpty()) {
            return null;
        }
        Point point = AmapService.point(data.path("location").asText());
        String name = text(data, "name", 200);
        if (!poiId.equals(data.path("id").asText()) || name.isEmpty() || point == null) {
            log.warn("高德官方远程 MCP 工具 maps_search_detail 地点核验失败，原因：编号不匹配或地点信息不完整，返回状态502");
            throw invalid();
        }
        // 只采纳实际存在的营业信息；缺失评分不等于零分。
        String hours = text(data, "opentime2", 360);
        String rating = data.path("rating").asText("");
        return new Detail(poiId, name, text(data, "address", 220), text(data, "city", 40), point.lng(), point.lat(),
                hours.isEmpty() ? text(data, "open_time", 360) : hours,
                rating.matches("(?:[0-4](?:[.]\\d)?|5(?:[.]0)?)") ? rating : "");
    }

    /**
     * 查询市内公共交通，不将咨询结果改写为行程中已确认的路段。
     *
     * @param city 起终点所在城市
     * @param fromLon 起点经度
     * @param fromLat 起点纬度
     * @param toLon 终点经度
     * @param toLat 终点纬度
     * @return 第一条具有完整公交或地铁换乘信息的方案，无可靠方案时返回 null
     */
    public String transit(String city, double fromLon, double fromLat, double toLon, double toLat) {
        String area = AmapService.checked(city, 40);
        String start = location(fromLon, fromLat);
        String end = location(toLon, toLat);
        JsonNode data = query("maps_direction_transit_integrated", Map.of(
                "origin", start, "destination", end, "city", area, "cityd", area));
        if (!data.path("transits").isArray()
                || !AmapService.point(start).equals(AmapService.point(data.path("origin").asText()))
                || !AmapService.point(end).equals(AmapService.point(data.path("destination").asText()))) {
            log.warn("高德官方远程 MCP 工具 maps_direction_transit_integrated 核验失败，原因：缺少公交方案列表或起终点不匹配，返回状态502");
            throw invalid();
        }
        for (JsonNode route : data.path("transits")) {
            String summary = summarize(route);
            if (summary != null) {
                return summary;
            }
        }
        return null;
    }

    /**
     * 只保留耗时、步行总量及各段上下车站，避免整份步行指令和途经站占用模型上下文。
     *
     * @param route 一条高德公共交通候选
     * @return 可核对的路线摘要；缺段或包含未支持的铁路段时返回 null
     */
    private static String summarize(JsonNode route) {
        int seconds = route.path("duration").asInt(-1);
        JsonNode segments = route.path("segments");
        if (seconds <= 0 || seconds > 86400 || !segments.isArray() || segments.size() > 12) {
            return null;
        }
        List<String> lines = new ArrayList<>();
        for (JsonNode segment : segments) {
            JsonNode buses = segment.path("bus").path("buslines");
            // 高德的市内公交也包含空的 railway 对象，只有非空车次或线路名才代表实际铁路段。
            JsonNode rail = segment.path("railway");
            if (!rail.path("name").asText("").isBlank() || !rail.path("trip").asText("").isBlank()
                    || !buses.isArray()) {
                return null;
            }
            if (buses.isEmpty()) {
                // 纯步行的接驳段已包含在总时长中。
                continue;
            }
            JsonNode line = buses.get(0);
            String name = text(line, "name", 96);
            String start = text(line.path("departure_stop"), "name", 48);
            String end = text(line.path("arrival_stop"), "name", 48);
            if (name.isEmpty() || start.isEmpty() || end.isEmpty()) {
                return null;
            }
            lines.add(name + "（" + start + "上车，" + end + "下车）");
        }
        if (lines.isEmpty()) {
            return null;
        }
        int walking = route.path("walking_distance").asInt(-1);
        return "约" + (seconds + 59) / 60 + "分钟" + (walking < 0 ? "" : "，步行约" + walking + "米")
                + "：" + String.join(" → ", lines);
    }

    /**
     * 提取搜索结果的最少字段，忽略相片、广告及无效地点。
     *
     * @param data 关键词或周边搜索响应
     * @return 最多八个不同地点
     */
    private static List<Spot> spots(JsonNode data) {
        JsonNode pois = data.path("pois");
        if (!pois.isArray()) {
            log.warn("高德官方远程 MCP 地点搜索核验失败，原因：缺少候选地点列表，返回状态502");
            throw invalid();
        }
        Map<String, Spot> result = new LinkedHashMap<>();
        for (JsonNode poi : pois) {
            String id = text(poi, "id", 128);
            String name = text(poi, "name", 200);
            if (POI_ID.matcher(id).matches() && !name.isBlank()) {
                result.putIfAbsent(id, new Spot(id, name, text(poi, "address", 220)));
                if (result.size() == 8) {
                    break;
                }
            }
        }
        return List.copyOf(result.values());
    }

    /**
     * 解析工具返回的 JSON 对象，解析失败不把异常原文或上游错误带入模型。
     *
     * @param tool 固定工具名
     * @param arguments 经校验的查询条件
     * @return 高德查询响应
     */
    private JsonNode query(String tool, Map<String, Object> arguments) {
        String content = client.call(tool, arguments);
        long started = System.nanoTime();
        log.debug("开始解析高德官方远程 MCP 工具 {} 的响应", tool);
        try {
            JsonNode data = objectMapper.readTree(content);
            if (data != null && data.isObject() && !data.has("error") && !"0".equals(data.path("status").asText())) {
                log.debug("高德官方远程 MCP 工具 {} 的 JSON 解析成功，耗时{}ms",
                        tool, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
                return data;
            }
            // 只提取规范化的高德业务码，工具返回的 error 字段可能包含完整请求地址。
            log.warn("高德官方远程 MCP 工具 {} 响应无效，原因：{}，高德业务码（infocode）{}，返回状态502，耗时{}ms",
                    tool, data == null || !data.isObject() ? "缺少结果对象" : "上游返回错误",
                    data == null ? "未提供" : AmapService.infoCode(data),
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        } catch (JsonProcessingException ex) {
            log.warn("高德官方远程 MCP 工具 {} 的 JSON 解析失败，异常类型{}，返回状态502，耗时{}ms",
                    tool, ex.getClass().getSimpleName(), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        }
        throw invalid();
    }

    /**
     * 只允许有限长度的纯文本，防止第三方链接和控制字符进入工具结果。
     *
     * @param node 高德返回的对象
     * @param field 允许向模型提供的字段
     * @param limit 文本长度上限
     * @return 校验后的文本，不合格时为空
     */
    private static String text(JsonNode node, String field, int limit) {
        JsonNode value = node.path(field);
        String text = value.isTextual() ? value.asText().strip() : "";
        return text.length() > limit || text.contains("://") || text.chars().anyMatch(Character::isISOControl)
                ? "" : text;
    }

    /**
     * 统一输出高德要求的经度在前、纬度在后的 GCJ-02 坐标。
     *
     * @param longitude 经度
     * @param latitude 纬度
     * @return 六位小数坐标对
     */
    private static String location(double longitude, double latitude) {
        String value = String.format(Locale.ROOT, "%.6f,%.6f", longitude, latitude);
        if (AmapService.point(value) == null) {
            throw new VisitorException(400, "地点坐标无效");
        }
        return value;
    }

    /**
     * 统一高德响应不完整时的外部依赖错误。
     *
     * @return 不带第三方内容的异常
     */
    private static VisitorException invalid() {
        return new VisitorException(502, "高德返回的信息不完整，请稍后再试");
    }

}
