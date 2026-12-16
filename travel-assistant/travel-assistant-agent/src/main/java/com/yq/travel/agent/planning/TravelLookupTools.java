package com.yq.travel.agent.planning;

import com.yq.travel.agent.amap.AmapMcpPlaces;
import com.yq.travel.agent.knowledge.KnowledgeService;
import com.yq.travel.agent.weather.ForecastWindow;
import com.yq.travel.agent.weather.WeatherTools;
import com.yq.travel.agent.weather.WeatherTools.Report;
import com.yq.travel.entity.dto.visitor.Card;
import com.yq.travel.entity.dto.visitor.Evidence;
import com.yq.travel.entity.dto.visitor.Reply;
import com.yq.travel.entity.dto.visitor.Trip;
import com.yq.travel.entity.dto.visitor.Workspace;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.framework.exception.VisitorException;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** 为本轮问答查询攻略、天气和地点。只允许调用指定工具，不接受模型随意传入的坐标或地点编号。 */
@Slf4j
public final class TravelLookupTools {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    static final String NO_EVIDENCE = "未查到可核对的资料，请补充城市或具体地点。";

    private static final Pattern RECENT_DAYS = Pattern.compile(
            "(?:(?:最近|未来|接下来|近)\\s*这?|(?<!过去)这)\\s*(?:(\\d{1,3}|[一二两三四五六七八九十几])\\s*天|一周)(?![前后])");

    private final WeatherTools weatherTools;

    private final KnowledgeService knowledgeService;

    private final TravelPlaceLookup places;

    private final Trip trip;

    private final String question;

    private final TravelEvents events;

    private final TravelTurn turn;

    private final Map<WeatherKey, Response<Report>> reports = new HashMap<>();

    private final Map<String, Evidence> evidenceByCity = new HashMap<>();

    private final Map<GuideKey, Evidence> placesByKeyword = new HashMap<>();

    private final Map<PlaceQuery, Reply> placeReplies = new HashMap<>();

    private final Map<WeatherQuery, Reply> weatherReplies = new HashMap<>();

    private Reply weatherAnswer;

    private Reply placeAnswer;

    private Evidence guide;

    private Boolean faqHit;

    /**
     * 绑定本轮已获授权的查询条件。模型不能替换原问题、工作区或工具所用的服务。
     *
     * @param weather 天气 MCP 客户端
     * @param knowledge 已发布资料检索服务
     * @param maps 高德 MCP 地点服务
     * @param workspace 当前游客工作区快照
     * @param question 本轮原始问题
     * @param events 进度通知，非流式调用传入 TravelEvents.NONE
     * @param turn 当前轮次的工具调用保护
     */
    public TravelLookupTools(
            WeatherTools weather,
            KnowledgeService knowledge,
            AmapMcpPlaces maps,
            Workspace workspace,
            String question,
            TravelEvents events,
            TravelTurn turn) {
        this.weatherTools = weather;
        this.knowledgeService = knowledge;
        this.trip = workspace.trip();
        this.places = new TravelPlaceLookup(maps, trip);
        this.question = question;
        this.events = events;
        this.turn = turn;
    }

    /** 模型选中天气 MCP 工具后，从这里核对查询条件并查天气。这个方法本身不注册成另一个工具。 */
    String weatherCall(String toolName, String city, String date, Integer day, Integer days) {
        WeatherQuery query = weatherQuery(toolName, city, date, day, days);
        return turn.guard(toolName, () -> weatherReplies.containsKey(query), () -> {
            weatherAnswer = weatherReplies.computeIfAbsent(query, this::lookupWeather);
            // 这里只返回天气正文。来源和网址留在天气卡片里给用户看，不再发给模型。
            return weatherAnswer.text();
        });
    }

    /**
     * 从用户原话核对要查几天，避免把“最近几天”误当成行程第几天，或只查了其中一天。
     *
     * @param toolName 模型选择的远程工具名
     * @param city 工具指定的目的地
     * @param date 模型提取的首日
     * @param day 模型提取的行程天次
     * @param days 模型提取的连续天数
     * @return 用于本轮缓存和查询的参数，不将“七天后”误作“七天”
     */
    private WeatherQuery weatherQuery(String toolName, String city, String date, Integer day, Integer days) {
        Matcher recent = RECENT_DAYS.matcher(question);
        if (!recent.find()) {
            return new WeatherQuery(toolName, city, date, day, days);
        }
        String count = recent.group(1);
        int length;
        if (count == null) {
            length = 7;
        } else if (count.equals("几")) {
            length = 3;
        } else if (Character.isDigit(count.charAt(0))) {
            length = Integer.parseInt(count);
        } else {
            length = "一二三四五六七八九十".indexOf(count.replace('两', '二')) + 1;
        }
        // 近期预报从今天算起，不能继承上一轮答复中的某个日期，也不受行程天数限制。
        return new WeatherQuery(toolName, city, null, null, length);
    }

    /**
     * 把行程天次转为实际日期，再按城市和日期查询。冲突或不明确时不发起外部请求。
     *
     * @param query 目的地、预报首日或行程天次、连续预报天数
     * @return 可直接展示给游客的天气卡片或提示
     */
    private Reply lookupWeather(WeatherQuery query) {
        String city = destination(query.city());
        if (city == null) {
            log.info("天气查询缺少目的地，需补充城市，未调用远程天气 MCP");
            return new Reply("想查哪个城市的天气？");
        }
        String date = query.date();
        Integer day = query.day();
        int days = query.days() == null ? 1 : query.days();
        if (days < 1 || days > ForecastWindow.DAYS) {
            log.info("天气查询天数={}，超出预报天数限制，未调用远程天气 MCP", days);
            return new Reply("可查询从今天起最多" + ForecastWindow.DAYS + "天的预报，请调整查询范围。");
        }
        LocalDate when = null;
        if (date != null) {
            try {
                when = LocalDate.parse(date);
            } catch (DateTimeParseException ex) {
                log.warn("天气查询日期解析失败，原因：日期无效，异常类型={}，未调用远程天气 MCP", ex.getClass().getSimpleName());
                throw new VisitorException(422, "请核对出行日期。");
            }
        }
        if (day != null) {
            if (trip == null || trip.start() == null) {
                log.info("无法换算行程第{}天：未确定出发日，未调用远程天气 MCP", day);
                return new Reply("日期还没定，告诉我出发日或要查询的具体日期吧。");
            }
            if (day < 1 || day > trip.dayCount()) {
                log.info("天气查询超出行程范围：请求第{}天，行程共{}天，未调用远程天气 MCP", day, trip.dayCount());
                return new Reply("要查的天次不在这趟行程里。");
            }
            LocalDate tripDate = trip.start().plusDays(day - 1L);
            if (when != null && !when.equals(tripDate)) {
                log.info("天气查询日期冲突：请求日期={}，行程第{}天为{}，未调用远程天气 MCP", when, day, tripDate);
                return new Reply("指定日期与行程天次不一致，请核对要查询的日期。");
            }
            when = tripDate;
            log.info("天气查询已将行程第{}天换算为北京时间{}", day, when);
        }
        // 日期超出可查范围就直接提示用户，不调用天气服务，也不显示“正在查询”提示。
        ForecastWindow window = new ForecastWindow(LocalDate.now(ZONE));
        boolean current = WeatherTools.CURRENT.equals(query.toolName());
        boolean range = WeatherTools.RANGE.equals(query.toolName());
        if (current && (day != null || query.days() != null || when != null && !when.equals(window.today()))) {
            return new Reply("实况仅限当前天气，请指定要查询的预报日期。");
        }
        if ((range && query.days() == null) || (!range && days > 1)) {
            return new Reply("请一次指定要查询的连续预报天数。");
        }
        if (current) {
            when = null;
        }
        if (when == null && range) {
            when = window.today();
        }
        if (!current && when == null) {
            return new Reply("请指定预报日期或行程第几天。");
        }
        if (when != null && (!window.covers(when) || !window.covers(when.plusDays(days - 1L)))) {
            LocalDate outside = window.covers(when) ? when.plusDays(days - 1L) : when;
            log.info("本地天气校验：目标日期={}，超出预报范围（北京时间{}至{}），未调用远程天气 MCP",
                    outside, window.today(), window.lastDay());
            return new Reply(window.explain(city, outside));
        }
        events.status("正在查询" + city + "天气");
        List<Response<Report>> results = weatherResults(query.toolName(), city, when, days);
        if (days > 1) {
            return rangeReply(city, when, results);
        }
        Response<Report> result = results.get(0);
        if (!result.getIsSuccess()) {
            String period = when == null ? "当前天气" : when + "的预报";
            return new Reply("暂时查不到" + city + period + "。" + result.getMessage());
        }
        return weatherReply(result.getData(), "");
    }

    /**
     * 规划行程和单独查天气可以复用同一次查询。今天的预报和此刻的实况分开保存。
     *
     * @param city 城市或区县
     * @param start 预报首日
     * @param days 已在预报窗口内的连续天数
     * @return 按日期排列的有效预报；不可用的日期不参与规划或改程
     */
    List<Report> forecasts(String city, LocalDate start, int days) {
        String target = destination(city);
        if (target == null) {
            return List.of();
        }
        // 行程日期已经确定，直接查预报，不再调用模型来选择天气工具。
        return weatherResults(days == 1 ? WeatherTools.FORECAST : WeatherTools.RANGE, target, start, days).stream()
                .filter(Response::getIsSuccess)
                .map(Response::getData)
                .toList();
    }

    /**
     * 按目的地和日期复用本轮结果。问答展示失败原因，行程规划只使用查到的公报。
     *
     * @param toolName 已选择的天气工具
     * @param target 已校验的目的地
     * @param start 预报首日，仅单次查询实况时为空
     * @param days 含首日的天数
     * @return 按日期排列的结果，保留每个缺报日的安全提示
     */
    private synchronized List<Response<Report>> weatherResults(String toolName, String target, LocalDate start, int days) {
        List<WeatherKey> keys = new ArrayList<>(days);
        for (int i = 0; i < days; i++) {
            keys.add(new WeatherKey(target, start == null ? null : start.plusDays(i)));
        }
        if (reports.keySet().containsAll(keys)) {
            log.info("天气查询复用本轮缓存，天数={}，不重复调用远程天气 MCP", days);
        } else {
            // 按原工具名执行，区间即使只有一天也不改为单日预报。查询结果逐日复用。
            Integer count = WeatherTools.RANGE.equals(toolName) ? days : null;
            Response<List<Response<Report>>> batch = weatherTools.query(toolName, target, start, count);
            for (int i = 0; i < days; i++) {
                reports.putIfAbsent(keys.get(i), batch.getIsSuccess()
                        ? batch.getData().get(i) : Response.writeError(batch.getMessage()));
            }
        }
        return keys.stream().map(reports::get).toList();
    }

    /**
     * 模型选择 searchGuide 后，先查 FAQ 和攻略文档，资料不足时再按条件查高德地点。
     *
     * @param city 城市或区县，省略时使用当前行程目的地
     * @param keyword 知识库没找到资料时用来查高德的地点名称或类别
     * @return 查到的资料和来源，或未找到资料的提示，交给模型继续回答
     */
    @Tool(name = "searchGuide", readOnly = true, concurrencySafe = false,
            description = "仅用于单独咨询攻略、预约或具体地点，不用于逐站规划。同一问题和城市只检索一次，地点列表不证明票价或预约规则。")
    public String searchGuide(
            @ToolParam(name = "city", required = false, description = "目的地城市或区县") String city,
            @ToolParam(name = "keyword", required = false, description = "景点名或地点类别，不含个人信息") String keyword) {
        String requestedCity = city == null && trip != null ? trip.destination() : city;
        GuideKey query = new GuideKey(requestedCity == null ? null : requestedCity.strip(),
                keyword == null ? null : keyword.strip());
        return turn.guard("searchGuide", () -> hasGuideResult(query), () -> {
            String target = destination(city);
            if (keyword != null && !TravelPlaceLookup.validName(keyword, 32)) {
                throw new IllegalArgumentException("请检查地点关键词");
            }
            // 1. 检查本轮是否已有可用的查询结果，有就直接复用，不再请求知识库或高德。
            if (!hasGuideResult(query)) {
                events.status("正在核对攻略和地点");
                // 2. 用用户原话查相似 FAQ，没找到再查同城 RAG 文档。同一城市即使查空或超时也不重复查。
                if (!evidenceByCity.containsKey(target)) {
                    evidenceByCity.put(target, knowledgeService.retrieve(question, target));
                }
                // 3. 知识库没有可用资料时，只有城市和关键词都明确才去高德查地点。
                if (evidenceByCity.get(target) == null && target != null && keyword != null) {
                    placesByKeyword.put(query, places.search(target, query.keyword()));
                }
            }
            // 4. 记下用了哪种资料，供下一次模型调用的日志标注。把正文和来源交给模型，没查到就返回提示。
            guide = evidenceByCity.get(target);
            if (guide == null) {
                guide = placesByKeyword.get(query);
                turn.guideReturned(guide == null ? "攻略检索未命中" : "带高德地点结果");
            } else {
                turn.guideReturned(guide.faq() ? "带FAQ知识" : "带RAG知识");
            }
            faqHit = guide != null && guide.faq();
            return guide == null ? NO_EVIDENCE : guide.text() + "\n来源：" + guide.source();
        });
    }

    /**
     * 资料检索只依赖原问题和目的地；仅在资料缺失时才区分地点关键词。
     *
     * @param query 规范化的目的地和可选关键词
     * @return 无需重新访问向量库或高德时返回 true
     */
    private boolean hasGuideResult(GuideKey query) {
        return evidenceByCity.containsKey(query.city()) && (evidenceByCity.get(query.city()) != null
                || query.city() == null || query.keyword() == null || placesByKeyword.containsKey(query));
    }

    /**
     * 核实指定地点的公开信息，地点编号只能从本轮已授权行程或高德结果中取得。
     *
     * @param city 所在城市，默认行程目的地
     * @param place 具体地点全名
     * @return 有来源的详情或需要补充的信息
     */
    @Tool(name = "placeDetail", readOnly = true, concurrencySafe = false, returnDirect = true,
            description = "核实某个地点的地址、营业时间或评分。直接传地点全名，不要先搜索或猜测缺失信息。")
    public String placeDetail(
            @ToolParam(name = "city", required = false, description = "所在城市，默认当前行程目的地") String city,
            @ToolParam(name = "place", description = "具体地点全名，优先使用行程中的原名") String place) {
        PlaceQuery query = new PlaceQuery("placeDetail", city, place, null, 0);
        return lookupPlace(query, "正在核对地点详情", key -> places.detail(key.city(), key.place()));
    }

    /**
     * 查询已定位地点周边的候选，不使用设备定位或模型提供的坐标。
     *
     * @param city 所在城市，默认行程目的地
     * @param place 参照地点全名
     * @param keyword 周边搜索词
     * @param radius 查询半径，单位米，默认 1000
     * @return 周边候选及来源，或无法核实的提示
     */
    @Tool(name = "searchNearby", readOnly = true, concurrencySafe = false, returnDirect = true,
            description = "查询某个地点附近的餐饮、景点等。不知道参照点时先追问，不能假设用户的当前位置。")
    public String searchNearby(
            @ToolParam(name = "city", required = false, description = "所在城市，默认当前行程目的地") String city,
            @ToolParam(name = "place", description = "参照地点全名，优先使用行程中的原名") String place,
            @ToolParam(name = "keyword", description = "周边地点类别或关键词，例如咖啡馆") String keyword,
            @ToolParam(name = "radius", required = false, description = "半径 1 至 5000 米，默认 1000 米") Integer radius) {
        PlaceQuery query = new PlaceQuery("searchNearby", city, place, keyword, radius == null ? 1000 : radius);
        return lookupPlace(query, "正在查询周边地点",
                key -> places.nearby(key.city(), key.place(), key.target(), key.radius()));
    }

    /**
     * 仅查询同城两处已确认地点间的公交地铁路线，不更改行程。
     *
     * @param city 起终点所在城市，默认行程目的地
     * @param from 出发地点全名
     * @param to 到达地点全名
     * @return 实际公交方案及来源，或无法核实的提示
     */
    @Tool(name = "queryTransit", readOnly = true, concurrencySafe = false, returnDirect = true,
            description = "单独查询同城两地之间的公交或地铁方案。直接提供起终点全名，不能替代行程规划。")
    public String queryTransit(
            @ToolParam(name = "city", required = false, description = "同一城市，默认当前行程目的地") String city,
            @ToolParam(name = "from", description = "出发地点全名") String from,
            @ToolParam(name = "to", description = "到达地点全名") String to) {
        PlaceQuery query = new PlaceQuery("queryTransit", city, from, to, 0);
        return lookupPlace(query, "正在查询公共交通", key -> places.transit(key.city(), key.place(), key.target()));
    }

    /**
     * 先检查查询条件，再调用地点工具。同一轮已查过的条件不重复请求，没查到也一样。
     *
     * @param query 当前查询及原始参数
     * @param status 推送给用户的进度
     * @param lookup 针对已校验参数的只读查询
     * @return 由 Harness 直接交付的实查结果及来源，不再请求模型改写
     */
    private String lookupPlace(PlaceQuery query, String status, Function<PlaceQuery, Reply> lookup) {
        // 缓存忽略“市”后缀，但实际查询保留用户提供的城市。即使命中也要在 guard 中校验原始入参。
        String city = query.city() == null && trip != null ? trip.destination() : query.city();
        PlaceQuery key = new PlaceQuery(query.tool(), city == null ? null : TravelPlaceLookup.cityName(city),
                query.place() == null ? null : query.place().strip(),
                query.target() == null ? null : query.target().strip(), query.radius());
        return turn.guard(query.tool(), () -> placeReplies.containsKey(key), () -> {
            checkPlace(query);
            String requestedCity = destination(query.city());
            placeAnswer = placeReplies.computeIfAbsent(key, ignored -> {
                if (requestedCity == null) {
                    return new Reply("请告诉我地点所在的城市。");
                }
                events.status(status);
                return lookup.apply(new PlaceQuery(key.tool(), requestedCity, key.place(), key.target(), key.radius()));
            });
            return placeAnswer.source() == null ? placeAnswer.text()
                    : placeAnswer.text() + "\n来源：" + placeAnswer.source();
        });
    }

    /**
     * 校验终点和半径后才能发起第一笔请求，不合法时中止本轮查询。
     *
     * @param query 模型提交的查询
     */
    private void checkPlace(PlaceQuery query) {
        boolean around = "searchNearby".equals(query.tool());
        boolean single = "placeDetail".equals(query.tool());
        if (!TravelPlaceLookup.validName(query.place(), 80)
                || !single && !TravelPlaceLookup.validName(query.target(), around ? 32 : 80)) {
            throw new IllegalArgumentException("请检查地点名称或搜索词");
        }
        if (around && (query.radius() < 1 || query.radius() > 5000)) {
            throw new VisitorException(422, "请将周边搜索半径设为 1 至 5000 米。");
        }
    }

    /**
     * 校验模型传入的查询地点，避免把联系方式、网址或整段指令转发给外部服务。
     *
     * @param city 模型提供的城市或区县
     * @return 本次查询目的地，无法确定时为 null
     */
    private String destination(String city) {
        String target = city == null && trip != null ? trip.destination() : city;
        if (target == null) {
            return null;
        }
        if (!TravelPlaceLookup.validName(target, 40)) {
            throw new IllegalArgumentException("请检查目的地");
        }
        return target.strip();
    }

    /**
     * 把查到的天气卡片交给 TravelAgent，作为最终答复。
     *
     * @return 没有独立查询天气时为 null
     */
    Reply weatherAnswer() {
        return weatherAnswer;
    }

    /**
     * 返回工具查到的地点详情、周边地点或公交路线，不让模型改写。
     *
     * @return 没有调用对应工具时为 null
     */
    Reply placeAnswer() {
        return placeAnswer;
    }

    /**
     * 取出最后一次 searchGuide 查到的资料，供 TravelAgent 选择正文和展示来源。
     *
     * @return 已核验的 FAQ、文档或高德地点资料，无资料时为 null
     */
    Evidence guide() {
        return guide;
    }

    /**
     * 告诉 TravelAgent 这轮是否查过攻略，以及查到的是否为 FAQ。
     *
     * @return 查到 FAQ 为 true，查过但没找到 FAQ 为 false，没调用 searchGuide 为 null
     */
    Boolean faqHit() {
        return faqHit;
    }

    /**
     * 直接从同一段已校验的逐日公报生成答复，缺报不补猜，来源与归因按原顺序去重。
     *
     * @param city 目的地
     * @param start 预报首日
     * @param results 从首日起逐日排列的天气结果
     * @return 一张覆盖完整区间的天气卡片；整段不可用时仅提示原因
     */
    private Reply rangeReply(String city, LocalDate start, List<Response<Report>> results) {
        String range = start + " 至 " + start.plusDays(results.size() - 1L);
        List<Report> valid = results.stream().filter(Response::getIsSuccess).map(Response::getData).toList();
        log.info("多日天气核验完成，范围={}，有效{}天，缺报{}天，直接返回，不再调用模型",
                range, valid.size(), results.size() - valid.size());
        if (valid.isEmpty()) {
            return new Reply("暂时查不到" + city + " " + range + "的预报。" + results.get(0).getMessage());
        }
        StringBuilder text = new StringBuilder(city).append(" · ").append(results.size()).append("天预报");
        if (question.contains("雪")) {
            // 和风现象码已由 MCP 转为标准天气名称，不能将降水概率或降雨标志当成降雪。
            String snow = valid.stream().filter(report -> report.description().contains("雪"))
                    .map(Report::date).collect(Collectors.joining("、"));
            text.append(snow.isEmpty() ? "：已查到的预报中未提示降雪。" : "：" + snow + "有雪或雨夹雪。");
        }
        for (int i = 0; i < results.size(); i++) {
            Response<Report> result = results.get(i);
            text.append('\n').append(start.plusDays(i)).append("：")
                    .append(result.getIsSuccess() ? result.getData().description() : result.getMessage());
        }
        String source = Stream.concat(valid.stream().map(Report::timedSource), valid.stream().flatMap(Report::attributions))
                .distinct().collect(Collectors.joining("\n"));
        return Reply.builder().text(text.toString()).card(Card.WEATHER).weatherDay(range).source(source).build();
    }

    /**
     * 生成可核对的天气卡片，保留同一条天气记录的时间与全部归因。
     *
     * @param report 已校验的天气记录
     * @param suffix 本次行程调整的补充说明
     * @return 天气卡片
     */
    static Reply weatherReply(Report report, String suffix) {
        return Reply.builder()
                .text(report.city() + " " + report.date() + "：" + report.description() + "。" + suffix)
                .card(Card.WEATHER)
                .weatherDay(report.date())
                .source(Stream.concat(Stream.of(report.timedSource()), report.attributions())
                        .collect(Collectors.joining("\n")))
                .build();
    }

    /**
     * 为行程附上按日预报依据。
     *
     * @param report 已校验的天气记录
     * @return 含日期、天气描述、来源和实际获取时间的说明；归因由行程卡片统一展示
     */
    static String reportSource(Report report) {
        return report.date() + " " + report.description() + " · " + report.timedSource();
    }

    private record WeatherKey(String city, LocalDate day) {

    }

    private record WeatherQuery(String toolName, String city, String date, Integer day, Integer days) {

    }

    private record GuideKey(String city, String keyword) {

    }

    private record PlaceQuery(String tool, String city, String place, String target, int radius) {

    }

}
