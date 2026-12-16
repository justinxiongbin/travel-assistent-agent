package com.yq.travel.agent.planning;

import com.yq.travel.agent.amap.AmapMcpPlaces;
import com.yq.travel.agent.amap.AmapService;
import com.yq.travel.agent.amap.AmapService.City;
import com.yq.travel.agent.amap.AmapService.Leg;
import com.yq.travel.agent.amap.AmapService.Place;
import com.yq.travel.agent.knowledge.KnowledgeService;
import com.yq.travel.agent.weather.WeatherTools;
import com.yq.travel.entity.dto.visitor.Answer;
import com.yq.travel.entity.dto.visitor.Card;
import com.yq.travel.entity.dto.visitor.Chat;
import com.yq.travel.entity.dto.visitor.Dining;
import com.yq.travel.entity.dto.visitor.Evidence;
import com.yq.travel.entity.dto.visitor.PlanDetails;
import com.yq.travel.entity.dto.visitor.Reply;
import com.yq.travel.entity.dto.visitor.Trip;
import com.yq.travel.entity.dto.visitor.Turn;
import com.yq.travel.entity.dto.visitor.Visit;
import com.yq.travel.entity.dto.visitor.Workspace;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.framework.exception.VisitorException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** 用固定的模型决策和地图响应验证答复核验、行程预览、改程约束及记忆授权。 */
class TravelAgentTest {

    final AmapService maps = mock(AmapService.class);

    final AmapMcpPlaces lookups = mock(AmapMcpPlaces.class);

    final KnowledgeService kb = mock(KnowledgeService.class);

    final WeatherTools weather = mock(WeatherTools.class);

    final Stub model = new Stub();

    final HarnessRunner harness = new HarnessRunner(null) {

        /**
         * 用本例指定的工具选择替代远程模型，实际执行本轮注册的业务工具。
         *
         * @param instructions 业务系统提示词
         * @param input 本轮允许发送给模型的上下文
         * @param tools 当前请求的工具白名单
         * @param delta 正文分片接收器，非流式请求为 null
         * @param turn 本次提问上下文
         * @return 模型生成的正文或预览工具的处理结果
         */
        @Override
        public String run(
                String instructions,
                Object input,
                List<Object> tools,
                Consumer<String> delta,
                TravelTurn turn) {
            model.context = (Map<?, ?>) input;
            if (!model.replyChunks.isEmpty()) {
                // 实际执行本轮检索，再模拟模型分片输出；是否允许展示由 ask 决定。
                if (model.searchGuide) {
                    tools.stream().filter(TravelLookupTools.class::isInstance).map(TravelLookupTools.class::cast)
                            .findFirst().orElseThrow().searchGuide("泉州", null);
                }
                if (delta != null) {
                    model.replyChunks.forEach(delta);
                }
                return String.join("", model.replyChunks);
            }
            TravelPreviewTools preview = tools.stream()
                    .filter(TravelPreviewTools.class::isInstance)
                    .map(TravelPreviewTools.class::cast)
                    .findFirst()
                    .orElseThrow();
            if (model.preference != null) {
                return preview.rememberPreference(model.preference);
            }
            TravelIntent intent = model.intent;
            return preview.planTrip(intent.change(), intent.city(), intent.travelers(), intent.days(),
                    intent.budget(), intent.perPerson(), intent.date(), intent.day(), intent.period(),
                    intent.onlyIfRain(), intent.keepVisits(), intent.keywords());
        }

    };

    final TravelAgent agent = new TravelAgent(harness, new ItineraryPlanner(maps, model), lookups, weather, kb, true);

    final City city = new City("泉州市", "350500", 118.6, 24.9);

    final List<Place> places = List.of(
            new Place("P1", "甲", "一街", 118.61, 24.9, "建筑"),
            new Place("P2", "乙", "二街", 118.62, 24.91, "展馆"));

    final Workspace empty = new Workspace();

    final List<String> deltas = new ArrayList<>();

    final TravelEvents stream = new TravelEvents() {
        @Override
        public void delta(String text) {
            deltas.add(text);
        }
    };

    /** 替代结构化编排模型，保留实际行程校验器。 */
    static final class Stub extends HarnessRunner {

        TravelIntent intent;

        String preference;

        List<String> replyChunks = List.of();

        boolean searchGuide;

        Map<?, ?> context;

        boolean useAvailable;

        List<ItineraryPlanner.Stop> selections = List.of(
                new ItineraryPlanner.Stop(1, 0, "09:00", "10:00", "古城散步", null),
                new ItineraryPlanner.Stop(1, 1, "10:01", "11:01", "参观", 30));

        /** 测试不创建远程模型客户端。 */
        Stub() {
            super(null);
        }

        /**
         * 构造当前批次的模型返回值，交给生产代码提供的校验器处理。
         *
         * @param prompt 行程编排提示词
         * @param payload 包含候选地点和所需天次的上下文
         * @param type 模型返回值的目标类型
         * @param validate 生产环境的编排校验函数
         * @param turn 本次提问上下文
         * @param <T> 待校验的结构化类型
         * @param <R> 校验后的业务类型
         * @return 通过校验的编排结果
         */
        @Override
        public <T, R> R structured(
                String prompt,
                Object payload,
                Class<T> type,
                Function<T, R> validate,
                TravelTurn turn) {
            context = (Map<?, ?>) payload;
            if (type == ItineraryPlanner.Arrangement.class && useAvailable) {
                // 长途行程分批编排，每天只从当前批次尚可使用的地点中取一站。
                List<?> places = (List<?>) context.get("candidates");
                List<ItineraryPlanner.Stop> chosen = new ArrayList<>();
                for (Object day : (List<?>) context.get("requiredDays")) {
                    ItineraryPlanner.Option point = (ItineraryPlanner.Option) places.get(chosen.size());
                    chosen.add(new ItineraryPlanner.Stop((int) day, point.index(), "09:00", "12:00", "参观", null));
                }
                selections = chosen;
            }
            Object value = new ItineraryPlanner.Arrangement(selections, 400, 90, 20);
            return validate.apply(type.cast(value));
        }

    }

    /** 初始化泉州一日游用例，默认两站之间的实际路程需要二十分钟。 */
    @BeforeEach
    void prepare() {
        when(maps.resolve("泉州")).thenReturn(city);
        when(maps.search(eq(city), anyString(), anyInt())).thenReturn(places);
        when(maps.routes(anyList())).thenReturn(List.of(
                new Leg(3000, 1200, List.of("118.61,24.9", "118.62,24.91"), "驾车")));
        model.intent = new TravelIntent(false, "泉州", 2, 1, 500, false, null, null, null,
                false, false, List.of("古城"));
    }

    /**
     * 模拟已授权联网的非流式问答。
     *
     * @param workspace 游客当前工作区
     * @param question 本轮问题
     * @return 回答预览中的回复
     */
    private Reply ask(Workspace workspace, String question) {
        return agent.ask(workspace, question, false, true, null).turn().reply();
    }

    /**
     * 将给定行程作为当前会话的草稿，并关闭记忆开关。
     *
     * @param trip 本轮待调整的行程
     * @return 带有未授权偏好的测试工作区
     */
    private Workspace onTrip(Trip trip) {
        return new Workspace(List.of(new Chat("id", List.of(), null, trip)), "id", List.of(), false, List.of("不应发送"));
    }

    /** 未授权联网时仅允许本地精确问答，不能向外部服务发送会话信息。 */
    @Test
    void noConsentNoThirdPartyOrAccountDisclosure() {
        assertEquals(403, assertThrows(VisitorException.class, () ->
                agent.ask(empty, "安排路线", false, false, null)).status());
        assertNull(model.context);
        verifyNoInteractions(weather, maps, lookups);
        when(kb.exact("怎么预约")).thenReturn(new Evidence("查看公告", "场馆公告", true));
        Answer answer = agent.ask(empty, "怎么预约", false, false, stream);
        assertTrue(answer.faqHit());
        assertEquals(Reply.builder().text("查看公告").card(Card.SOURCE).source("场馆公告").build(), answer.turn().reply());
        assertEquals(List.of("查看公告"), deltas);
        assertNull(model.context);
        verifyNoInteractions(lookups);
    }

    /** 相似 FAQ 命中后，预览和分片都只能使用标准答案，不能先发模型草稿。 */
    @Test
    void streamsOnlyVerifiedFaqInsteadOfModelDraft() {
        model.searchGuide = true;
        model.replyChunks = List.of("无需", "预约");
        when(kb.retrieve("展馆预约", "泉州")).thenReturn(new Evidence("提前预约", "常见问答", true));
        Answer answer = agent.ask(empty, "展馆预约", false, true, stream);
        assertTrue(answer.faqHit());
        assertEquals(Reply.builder().text("提前预约").card(Card.SOURCE).source("常见问答").build(), answer.turn().reply());
        assertEquals(List.of("提前预约"), deltas);
    }

    /** RAG 保留模型分片，来源卡附上检索原文而非生成的摘要。 */
    @Test
    void streamsModelChunksAndAttachesOriginalGuide() {
        model.searchGuide = true;
        model.replyChunks = List.of("建议", "提前预约");
        when(kb.retrieve("展馆预约", "泉州")).thenReturn(new Evidence("参观需预约", "参观指南", false));
        Answer answer = agent.ask(empty, "展馆预约", false, true, stream);
        assertFalse(answer.faqHit());
        assertEquals(Reply.builder().text("建议提前预约").card(Card.SOURCE).source("参观指南\n参观需预约").build(),
                answer.turn().reply());
        assertEquals(model.replyChunks, deltas);
    }

    /** 未检索时可直接展示模型回答，已检索却无证据时不能展示同一段模型文字。 */
    @Test
    void distinguishesNoSearchFromNoEvidence() {
        model.replyChunks = List.of("免费", "开放");
        Answer plain = agent.ask(empty, "票价", false, true, stream);
        assertNull(plain.faqHit());
        assertEquals(new Reply("免费开放"), plain.turn().reply());
        assertEquals(model.replyChunks, deltas);

        deltas.clear();
        model.searchGuide = true;
        Answer missing = agent.ask(empty, "票价", false, true, stream);
        assertFalse(missing.faqHit());
        assertEquals(new Reply("未查到可核对的资料，请补充城市或具体地点。"), missing.turn().reply());
        assertEquals(List.of(missing.turn().reply().text()), deltas);
    }

    /** 即使游客同意联网，也不能绕过服务端开关。 */
    @Test
    void serverSwitchIsMandatoryEvenWithConsent() {
        TravelAgent closed = new TravelAgent(harness, null, lookups, weather, kb, false);
        assertEquals(503, assertThrows(VisitorException.class, () ->
                closed.ask(empty, "去哪里", false, true, null)).status());
        assertNull(model.context);
        verifyNoInteractions(lookups);
    }

    /** 旧追问仍可补齐人数和天数，但旧版偏好不得随对话条件或排序参数传给模型。 */
    @Test
    void legacyPreferencesStayOutOfModelInputs() {
        PlanDetails details = new PlanDetails("泉州", null, 1, 500, false, null, true,
                new Dining(true, "旧快照中的用餐要求"));
        Reply previous = Reply.builder().text("几个人同行？").awaitingDetails(true).planDetails(details).build();
        Chat chat = new Chat("chat", List.of(new Turn("泉州一日游", previous)), null, null);
        Workspace workspace = new Workspace(List.of(chat), chat.id(), List.of(), false, List.of());
        model.intent = new TravelIntent(false, null, 2, null, null, null, null, null, null,
                false, false, List.of("古城"));

        Reply reply = ask(workspace, "两个人");
        assertEquals(Card.PLAN, reply.card());
        Set<String> allowed = Set.of("destination", "travelers", "dayCount",
                "budgetAmount", "perPersonBudget", "startDate");
        Map<?, ?> conditions = (Map<?, ?>) model.context.get("conditions");
        Map<?, ?> requirements = (Map<?, ?>) model.context.get("requirements");
        assertEquals(allowed, conditions.keySet());
        assertEquals(allowed, requirements.keySet());
        assertNull(conditions.get("travelers"));
        assertEquals(2, requirements.get("travelers"));
        assertEquals("泉州", requirements.get("destination"));
        assertFalse(model.context.containsKey("preferences"));
        assertEquals(details, chat.last().planDetails());
    }

    /** 按路段耗时顺延下一站，并只合计已知价格。 */
    @Test
    void validatesRealLegsAndComputesCostsWithoutInventingTickets() {
        Reply reply = ask(empty, "出游");
        assertEquals(Card.PLAN, reply.card());
        assertEquals("10:20", reply.trip().visits().get(1).start());
        assertEquals(3000, reply.trip().visits().get(1).meters());
        assertEquals(280, reply.trip().total());
        assertTrue(reply.trip().pending());
        assertEquals(0, reply.trip().lodging());
        assertTrue(reply.text().contains("待核价"));
        verifyNoInteractions(weather, lookups);
    }

    /** 拒绝模型指定的越界候选编号。 */
    @Test
    void preventsModelUsingNonexistentPoint() {
        model.selections = List.of(new ItineraryPlanner.Stop(1, 9, "10:00", "11:00", "不存在", 10));
        assertThrows(IllegalArgumentException.class, () -> ask(empty, "出游"));
    }

    /** 缺少候选编号时不能自动选择第一个地点。 */
    @Test
    void missingIndexIsNotPermissionToUseTheFirstPlace() {
        model.selections = List.of(new ItineraryPlanner.Stop(1, null, "09:00", "10:00", "随便逛逛", null));
        assertThrows(IllegalArgumentException.class, () -> ask(empty, "出游"));
    }

    /** 仅调整上午时，不得因交通耗时挪动保留的下午活动。 */
    @Test
    void localChangeCannotRescheduleAnUnrelatedVisit() {
        Trip trip = ask(empty, "出游").trip();
        Visit afternoon = new Visit(1, "12:00", "14:00", "旧站", "一街", 118.63, 24.91, "午后", "P3",
                null, null, null, null);
        trip = trip.toBuilder().visits(List.of(trip.visits().get(0), afternoon)).build();
        model.intent = new TravelIntent(true, null, null, null, null, null, null, 1, "MORNING", false, false, null);
        model.selections = List.of(new ItineraryPlanner.Stop(1, 1, "10:00", "11:55", "改上午", null));
        Workspace workspace = onTrip(trip);
        assertEquals(422, assertThrows(VisitorException.class, () -> ask(workspace, "只改上午")).status());
        assertEquals(afternoon, workspace.trip().visits().get(1));
    }

    /** 长行程按需翻页，覆盖所有天次且不复用候选地点。 */
    @Test
    void longTripPagesSearchAndNeverReusesACandidate() {
        List<Place> all = IntStream.range(0, 40)
                .mapToObj(i -> new Place("p" + i, "地点" + i, "", 118.6 + i * 0.001, 24.91, "公园"))
                .toList();
        when(maps.search(city, "公园", 20)).thenReturn(all.subList(0, 20));
        when(maps.search(city, "公园", 20, 2)).thenReturn(all.subList(20, 40));
        model.intent = new TravelIntent(false, "泉州", 1, 30, null, false, null, null, null,
                false, false, List.of("公园"));
        model.useAvailable = true;
        Trip trip = ask(empty, "一个月的公园慢游").trip();
        assertEquals(30, trip.visits().stream().map(Visit::day).distinct().count());
        assertEquals(30, trip.visits().stream().map(Visit::poiId).distinct().count());
        verify(maps, never()).search(city, "公园", 20, 3);
    }

    /** 含联系方式的搜索词必须在请求地图之前被拒绝。 */
    @Test
    void contactDetailsInSearchInputAreRejectedBeforeCallingMaps() {
        model.intent = new TravelIntent(false, "泉州", 1, 1, null, false, null, null, null,
                false, false, List.of("联系13800000000"));
        assertThrows(IllegalArgumentException.class, () -> ask(empty, "一日游"));
        verifyNoInteractions(maps);
    }

    /** 地图无候选时返回明确错误，不能用模板行程代替查询。 */
    @Test
    void noMapResultsDoNotFallbackToTemplates() {
        when(maps.search(eq(city), anyString(), anyInt())).thenReturn(List.of());
        assertEquals(422, assertThrows(VisitorException.class, () -> ask(empty, "出游")).status());
    }

    /** 已保存行程不能被其他城市的安排直接替换。 */
    @Test
    void noCrossCityReplacementOfSavedTrip() {
        Trip saved = ask(empty, "出游").trip().toBuilder().id("saved").build();
        model.intent = new TravelIntent(true, "镇江", null, null, null, null, null, null, null, false, false, null);
        assertNull(ask(onTrip(saved), "换个城市").trip());
    }

    /** 多天规划只将天气事实发给模型，各日的获取时间与完整归因由最终卡片展示。 */
    @Test
    void planShowsAttributionsWithoutIncludingThemInModelInputs() {
        LocalDate start = LocalDate.now(ZoneId.of("Asia/Shanghai")).plusDays(5);
        String url = "https://developer.qweather.com/attribution.html";
        model.intent = new TravelIntent(false, "泉州", 2, 2, 500, false, start.toString(), null, null,
                false, false, List.of("古城"));
        model.useAvailable = true;
        List<Response<WeatherTools.Report>> daily = IntStream.range(0, 2).mapToObj(day -> Response.writeSuccess(
                new WeatherTools.Report("泉州", start.plusDays(day).toString(), "多云", "10:00",
                        "和风天气 · 预报\n" + url + "\n声明" + day, false))).toList();
        when(weather.query(WeatherTools.RANGE, "泉州", start, 2)).thenReturn(Response.writeSuccess(daily));
        Reply reply = ask(empty, "泉州两日游");
        verify(weather).query(WeatherTools.RANGE, "泉州", start, 2);
        assertEquals(Card.PLAN, reply.card());
        assertTrue(reply.source().contains(start + " 多云 · 和风天气 · 预报 · 获取于10:00"));
        assertTrue(reply.source().contains(start.plusDays(1) + " 多云 · 和风天气 · 预报 · 获取于10:00"));
        assertTrue(reply.source().endsWith(url + "\n声明0\n声明1"));
        assertEquals(reply.source().indexOf(url), reply.source().lastIndexOf(url));
        assertFalse(model.context.toString().contains("声明"));
        assertFalse(model.context.toString().contains(url));
        assertTrue(model.context.get("weather").toString().contains("多云"));
    }

    /** 未定日期、预报不可用或未提示降雨时，均不生成因雨改程建议。 */
    @Test
    void dateOrForecastMissingNeverSuggestsWeatherChange() {
        Trip trip = ask(empty, "出游").trip();
        model.intent = new TravelIntent(true, null, null, null, null, null, null, 1, "MORNING", true, false, null);
        assertNull(ask(onTrip(trip), "下雨就改").trip());
        verifyNoInteractions(weather);

        // 日期确定后才允许查预报，未查询到结果和明确无雨是两种不同状态。
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        LocalDate first = today.plusDays(5);
        Workspace workspace = onTrip(trip.toBuilder().startDate(first.toString()).build());
        when(weather.query(WeatherTools.FORECAST, "泉州", first, null)).thenReturn(Response.writeError("天气服务尚未配置。"));
        assertNull(ask(workspace, "下雨就改").trip());
        verify(weather).query(WeatherTools.FORECAST, "泉州", first, null);
        when(weather.query(WeatherTools.FORECAST, "泉州", first, null))
                .thenReturn(Response.writeSuccess(List.of(Response.writeSuccess(new WeatherTools.Report("泉州", first.toString(), "多云", "10:00",
                        "和风天气 · 预报", false)))));
        assertEquals(Card.WEATHER, ask(workspace, "下雨就改").card());
    }

    /** 出游日尚未纳入十天预报时，按雨改程不请求天气服务，直接说明最早可查日期。 */
    @Test
    void skipsWeatherChangeBeforeForecastIsPublished() {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        Trip trip = ask(empty, "出游").trip().toBuilder().startDate(today.plusDays(10).toString()).build();
        model.intent = new TravelIntent(true, null, null, null, null, null, null, 1, "MORNING", true, false, null);
        Reply reply = ask(onTrip(trip), "下雨就改");
        assertNull(reply.trip());
        assertTrue(reply.text().contains("最早可在" + today.plusDays(1)));
        assertTrue(reply.text().contains("原行程不变"));
        verifyNoInteractions(weather);
    }

    /** 增加人数仅重算费用，关闭记忆时不向模型发送已有偏好。 */
    @Test
    void recalculatePeopleDoesNotMovePointsAndMemoryOffIsPrivate() {
        Trip trip = ask(empty, "出游").trip();
        model.intent = new TravelIntent(true, null, 3, null, null, null, null, null, null, false, true, null);
        Reply reply = ask(onTrip(trip), "再加一人");
        assertEquals(Card.CHANGE, reply.card());
        assertEquals(420, reply.trip().total());
        assertEquals(trip.visits(), reply.trip().visits());
        assertFalse(model.context.containsKey("preferences"));
        verify(maps, times(1)).resolve(anyString());
    }

    /** 只有记忆开关开启且游客明确要求时，才允许生成记忆预览。 */
    @Test
    void memoryRequiresExplicitRequestAndSwitch() {
        model.preference = "偏爱非遗";
        assertNull(ask(empty, "请记住我偏爱非遗").remember());
        Workspace active = empty.toBuilder().memoryEnabled(true).preferences(List.of("不逛商场")).build();
        assertNull(ask(active, "这次想逛非遗街区").remember());
        assertNull(ask(active, "不要记住这个").remember());
        assertEquals("偏爱非遗", ask(active, "请记住我偏爱非遗").remember());
        assertEquals(List.of("不逛商场"), model.context.get("preferences"));
    }

}
