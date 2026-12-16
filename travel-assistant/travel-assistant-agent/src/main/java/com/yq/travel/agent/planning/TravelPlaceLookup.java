package com.yq.travel.agent.planning;

import com.yq.travel.agent.amap.AmapMcpPlaces;
import com.yq.travel.agent.amap.AmapMcpPlaces.Detail;
import com.yq.travel.agent.amap.AmapMcpPlaces.Spot;
import com.yq.travel.entity.dto.visitor.Card;
import com.yq.travel.entity.dto.visitor.Evidence;
import com.yq.travel.entity.dto.visitor.Reply;
import com.yq.travel.entity.dto.visitor.Trip;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 仅在当前授权轮次内解析地点；模型只看公开信息，地点编号和坐标不进入工具答复。 */
final class TravelPlaceLookup {

    private static final Pattern COORDINATES = Pattern.compile(
            "[+-]?[0-9]{1,3}(?:[.][0-9]+)?(?:\\s*[,，]\\s*|\\s+)[+-]?[0-9]{1,3}(?:[.][0-9]+)?");

    private static final Pattern POI_ID = Pattern.compile("(?i)B(?=[A-Z0-9]*[0-9])[A-Z0-9]{9,15}");

    private final AmapMcpPlaces maps;

    private final Trip trip;

    private final Map<SearchKey, List<Spot>> searches = new HashMap<>();

    private final Map<SearchKey, Map<String, Spot>> candidates = new HashMap<>();

    private final Map<String, Detail> details = new HashMap<>();

    /**
     * 将地点查询限制在当前行程和本轮高德返回的候选内。
     *
     * @param maps 受限的高德 MCP 客户端
     * @param trip 当前会话的行程，可为空
     */
    TravelPlaceLookup(AmapMcpPlaces maps, Trip trip) {
        this.maps = maps;
        this.trip = trip;
    }

    /**
     * 拒绝通过地点文本传入联系方式、坐标对或高德地点编号。
     *
     * @param value 地名或关键词
     * @param limit 最大长度
     * @return 是否可作为普通地名转给高德
     */
    static boolean validName(String value, int limit) {
        return TravelIntent.validPlace(value, limit) && !COORDINATES.matcher(value).find()
                && !POI_ID.matcher(value.strip()).matches();
    }

    /**
     * 在知识库无匹配时按关键词检索，不为普通列表逐条查询详情。
     *
     * @param city 授权查询的目标城市
     * @param keyword 地点名称或类别
     * @return 附来源的地点列表，没有候选时为 null
     */
    Evidence search(String city, String keyword) {
        List<Spot> spots = searchSpots(city, keyword);
        return spots.isEmpty() ? null : new Evidence(list(spots), "高德地图 · " + city, false);
    }

    /**
     * 查询地点的公开详情，仅展示确实返回的字段。
     *
     * @param city 目标城市
     * @param place 地点全名
     * @return 地点信息或需要用户澄清的提示
     */
    Reply detail(String city, String place) {
        Point point = resolve(city, place, true);
        if (point == null) {
            return clarify(city, place);
        }
        Detail info = point.detail();
        String text = label(info.name(), info.address());
        if (info.hours() != null && !info.hours().isBlank()) {
            text += "\n营业时间：" + clip(info.hours(), 240);
        }
        if (info.rating() != null && !info.rating().isBlank()) {
            text += "\n评分：" + clip(info.rating(), 24);
        }
        return sourced(city, "地点详情", text);
    }

    /**
     * 以已核实的行程点或高德坐标为圆心搜索，不能用城市中心替代未知地点。
     *
     * @param city 目标城市
     * @param place 参照地点
     * @param keyword 周边搜索词
     * @param radius 半径，单位米
     * @return 周边候选或无法定位、没有结果的提示
     */
    Reply nearby(String city, String place, String keyword, int radius) {
        Point point = resolve(city, place, false);
        if (point == null) {
            return clarify(city, place);
        }
        List<Spot> spots = maps.around(point.longitude(), point.latitude(), keyword, radius);
        if (spots.isEmpty()) {
            return new Reply("这个范围内暂时没查到匹配的地点，可以扩大范围或更换关键词。");
        }
        remember(city, spots);
        return sourced(city, "周边搜索", place + "周边 " + radius + " 米内的" + keyword + "：\n" + list(spots));
    }

    /**
     * 仅在同城起终点都已明确且位置不同的情况下查询公交地铁方案。
     *
     * @param city 起终点所在城市
     * @param from 出发地点
     * @param to 到达地点
     * @return 实际路线或无法查询的提示
     */
    Reply transit(String city, String from, String to) {
        if (from.equals(to)) {
            return new Reply("请提供两个不同的出发和到达地点。");
        }
        Point start = resolve(city, from, false);
        if (start == null) {
            return clarify(city, from);
        }
        Point end = resolve(city, to, false);
        if (end == null) {
            return clarify(city, to);
        }
        if (start.longitude() == end.longitude() && start.latitude() == end.latitude()) {
            return new Reply("起点和终点的位置相同，请核对地点。");
        }
        String route = maps.transit(city, start.longitude(), start.latitude(), end.longitude(), end.latitude());
        if (route == null || route.isBlank()) {
            return new Reply("暂时查不到这两个地点之间的公交或地铁方案。");
        }
        return sourced(city, "公共交通", from + " → " + to + "\n" + clip(route, 1200));
    }

    /**
     * 同城行程中的唯一同名站优先。需要跨服务定位时，必须再次核对编号、城市和名称。
     *
     * @param city 目标城市
     * @param place 地点全名
     * @param requireDetail 是否需要读取营业时间等公开详情
     * @return 已确认的坐标及可选详情，定位不唯一或信息不符时为 null
     */
    private Point resolve(String city, String place, boolean requireDetail) {
        String id = null;
        if (trip != null && cityName(city).equals(cityName(trip.destination()))) {
            // 同一地点可以在多天复用，但同名的两家分店不能按出现顺序猜测。
            List<Station> matches = trip.visits().stream()
                    .filter(visit -> place.equals(visit.name()))
                    .map(visit -> new Station(visit.poiId(), visit.longitude(), visit.latitude()))
                    .distinct().limit(2).toList();
            if (matches.size() > 1) {
                return null;
            }
            if (!matches.isEmpty()) {
                Station station = matches.get(0);
                if (!requireDetail && station.longitude() != null && station.latitude() != null) {
                    return new Point(station.longitude(), station.latitude(), null);
                }
                id = station.id();
            }
        }
        if (id == null || id.isBlank()) {
            // 复用攻略或周边搜索返回的同名候选。只有唯一的全名命中才可以调用详情。
            SearchKey key = new SearchKey(cityName(city), place);
            // 长站名仍可复用行程或已有候选，但不能截断后改查一个不同地点。
            if (!candidates.containsKey(key) && place.length() <= 32) {
                searchSpots(city, place);
            }
            Map<String, Spot> matches = candidates.get(key);
            if (matches == null || matches.size() != 1) {
                return null;
            }
            id = matches.keySet().iterator().next();
        }
        // 详情缺失也要缓存，防止组合查询重复访问同一地点。
        if (!details.containsKey(id)) {
            details.put(id, maps.detail(id));
        }
        Detail info = details.get(id);
        if (info == null || !id.equals(info.id()) || !place.equals(info.name())
                || info.city() == null || info.city().isBlank() || !cityName(city).equals(cityName(info.city()))) {
            return null;
        }
        return new Point(info.longitude(), info.latitude(), info);
    }

    /**
     * 以城市和关键词复用本轮高德搜索，保留空命中，避免攻略和详情重复搜索。
     *
     * @param city 目标城市
     * @param keyword 规范化的搜索词
     * @return 高德实际返回的候选
     */
    private List<Spot> searchSpots(String city, String keyword) {
        SearchKey key = new SearchKey(cityName(city), keyword);
        return searches.computeIfAbsent(key, ignored -> {
            List<Spot> spots = maps.search(city, keyword);
            remember(city, spots);
            return spots;
        });
    }

    /**
     * 按城市和全名记录候选，保留同名不同编号，以便发现分店歧义。
     *
     * @param city 目标城市
     * @param spots 高德实际返回的候选
     */
    private void remember(String city, List<Spot> spots) {
        for (Spot spot : spots) {
            SearchKey key = new SearchKey(cityName(city), spot.name());
            candidates.computeIfAbsent(key, ignored -> new LinkedHashMap<>()).put(spot.id(), spot);
        }
    }

    /**
     * 无法确认唯一地点时只提供可供核对的名称和地址，不从候选排序推断目标。
     *
     * @param city 目标城市
     * @param place 需要澄清的地点
     * @return 暂停本次查询并请用户确认的答复
     */
    private Reply clarify(String city, String place) {
        SearchKey key = new SearchKey(cityName(city), place);
        String text = "未能确认唯一的“" + place + "”，请核对所在城市和地点全名（含分店名）。";
        Map<String, Spot> matches = candidates.getOrDefault(key, Map.of());
        if (matches.size() > 1) {
            return sourced(city, "地点搜索", text + "\n查到同名地点：\n" + list(List.copyOf(matches.values())));
        }
        List<Spot> spots = searches.getOrDefault(key, List.of());
        if (!spots.isEmpty() && matches.isEmpty()) {
            return sourced(city, "地点搜索", text + "\n可能相关的地点：\n" + list(spots));
        }
        return new Reply(text);
    }

    /**
     * 兼容“长沙”和“长沙市”，不采用包含匹配，避免跨城市错误定位。
     *
     * @param city 已确认的城市名称
     * @return 仅用于匹配和缓存的城市名
     */
    static String cityName(String city) {
        return city.strip().replaceFirst("市$", "");
    }

    /**
     * 只将少量名称和地址返回模型，不暴露坐标或地点编号。
     *
     * @param spots 高德候选
     * @return 最多八个地点的展示文本
     */
    private static String list(List<Spot> spots) {
        return spots.stream().limit(8).map(spot -> label(spot.name(), spot.address()))
                .collect(Collectors.joining("\n"));
    }

    /**
     * 组合有限长度的地点名称和可选地址。
     *
     * @param name 地点名称
     * @param address 地点地址
     * @return 不含空地址占位符的单条说明
     */
    private static String label(String name, String address) {
        String title = clip(name, 80);
        return address == null || address.isBlank() ? title : title + " · " + clip(address, 100);
    }

    /**
     * 按 Unicode 码点截取公开文本，避免截断表情或让外部资料占满模型上下文。
     *
     * @param value 非空文本
     * @param limit 最大码点数
     * @return 超限时带省略号的文本
     */
    private static String clip(String value, int limit) {
        if (value.codePointCount(0, value.length()) <= limit) {
            return value;
        }
        return value.substring(0, value.offsetByCodePoints(0, limit - 1)) + "…";
    }

    /**
     * 将真实查询内容和固定来源一起交给调用方，最终正文不接受模型改写。
     *
     * @param city 目标城市
     * @param type 高德查询类型
     * @param text 经过裁剪的公开信息
     * @return 可展示的来源卡片
     */
    private static Reply sourced(String city, String type, String text) {
        return Reply.builder().text(text).card(Card.SOURCE).source("高德地图 · " + city + " · " + type).build();
    }

    private record SearchKey(String city, String keyword) {

    }

    private record Station(String id, Double longitude, Double latitude) {

    }

    private record Point(double longitude, double latitude, Detail detail) {

    }

}
