package com.yq.travel.agent.planning;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yq.travel.agent.AgentLogCapture;
import com.yq.travel.agent.amap.AmapMcpPlaces;
import com.yq.travel.agent.amap.AmapMcpPlaces.Detail;
import com.yq.travel.agent.amap.AmapMcpPlaces.Spot;
import com.yq.travel.agent.knowledge.KnowledgeService;
import com.yq.travel.agent.weather.WeatherTools;
import com.yq.travel.agent.weather.WeatherTools.Report;
import com.yq.travel.entity.dto.visitor.Card;
import com.yq.travel.entity.dto.visitor.Chat;
import com.yq.travel.entity.dto.visitor.Evidence;
import com.yq.travel.entity.dto.visitor.Reply;
import com.yq.travel.entity.dto.visitor.Trip;
import com.yq.travel.entity.dto.visitor.Visit;
import com.yq.travel.entity.dto.visitor.Workspace;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.framework.exception.VisitorException;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.tool.ToolCallParam;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.tool.mcp.McpTool;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class TravelLookupToolsTest {

    private static final String QUESTION = "长沙展馆怎么预约？";

    private final WeatherTools weather = mock(WeatherTools.class);

    private final KnowledgeService knowledge = mock(KnowledgeService.class);

    private final AmapMcpPlaces maps = mock(AmapMcpPlaces.class);

    private final TravelTurn turn = new TravelTurn();

    private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));

    private final TravelLookupTools tools = new TravelLookupTools(
            weather, knowledge, maps, new Workspace(), QUESTION, TravelEvents.NONE, turn);

    /** 通过真实 Toolkit 检验白名单、可选参数以及天次换算，天气正文只能取自天气服务。 */
    @Test
    void toolkitCallsOnlyReadOnlyLookupsAndResolvesTripDay() {
        Trip trip = Trip.builder().destination("长沙").travelers(2).dayCount(2).startDate(today.toString()).build();
        Chat chat = new Chat("chat", List.of(), null, trip);
        Workspace workspace = new Workspace(List.of(chat), chat.id(), List.of(), false, List.of());
        TravelLookupTools lookups = new TravelLookupTools(
                weather, knowledge, maps, workspace, "第二天会下雨吗？", TravelEvents.NONE, turn);
        LocalDate tomorrow = today.plusDays(1);
        String attribution = "https://developer.qweather.com/attribution.html\n原始声明";
        Report report = new Report("长沙", tomorrow.toString(), "小雨", "09:30", "和风天气 · 预报\n" + attribution, true);
        when(weather.query(WeatherTools.FORECAST, "长沙", tomorrow, null)).thenReturn(Response.writeSuccess(List.of(Response.writeSuccess(report))));

        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(lookups);
        assertEquals(Set.of("searchGuide", "placeDetail", "searchNearby", "queryTransit"),
                toolkit.getToolNames());
        for (String name : toolkit.getToolNames()) {
            assertTrue(toolkit.getTool(name).isReadOnly());
            assertEquals(Set.of("placeDetail", "searchNearby", "queryTransit").contains(name),
                    toolkit.getTool(name).isReturnDirect());
        }
        McpSchema.JsonSchema schema = new McpSchema.JsonSchema("object",
                Map.of("city", Map.of("type", "string"), "date", Map.of("type", "string")),
                List.of("city", "date"), false, null, null);
        McpSchema.Tool forecast = new McpSchema.Tool(WeatherTools.FORECAST, null, "查询单日天气",
                schema, null, new McpSchema.ToolAnnotations(null, true, false, null, null, null), null);
        when(weather.discover()).thenReturn(Mono.just(List.of(forecast)));
        toolkit.registerMcpClient(new WeatherMcpSession(weather, lookups)).block(Duration.ofSeconds(5));
        assertTrue(toolkit.getTool(WeatherTools.FORECAST) instanceof McpTool);
        assertFalse(toolkit.getToolNames().contains(WeatherTools.RANGE));
        assertFalse(schema.properties().containsKey("day"));
        Map<String, Object> arguments = Map.of("day", 2);
        ToolCallParam call = ToolCallParam.builder()
                .toolUseBlock(new ToolUseBlock("weather-1", WeatherTools.FORECAST, arguments))
                .input(arguments)
                .build();
        ToolResultBlock result = toolkit.callTool(call).block(Duration.ofSeconds(5));
        assertNotNull(result);
        String modelResult = ((TextBlock) result.getOutput().get(0)).getText();
        assertTrue(modelResult.contains("小雨"));
        assertFalse(modelResult.contains("qweather.com"));
        assertFalse(modelResult.contains("原始声明"));
        Reply reply = TravelAgent.resolveQueryReply(lookups, "晴天");
        assertEquals(Card.WEATHER, reply.card());
        assertEquals(tomorrow.toString(), reply.weatherDay());
        assertEquals("和风天气 · 预报 · 获取于09:30\n" + attribution, reply.source());
        assertTrue(reply.text().contains("小雨"));
        assertEquals(List.of(report), lookups.forecasts("长沙", tomorrow, 1));
        verify(weather).query(WeatherTools.FORECAST, "长沙", tomorrow, null);
        assertNull(lookups.faqHit());
    }

    /** 日期待定或没有目的地时，不发出天气请求。 */
    @Test
    void incompleteOrUnsupportedDatesNeverUseLiveConditions() {
        assertTrue(tools.weatherCall(WeatherTools.CURRENT, null, null, null, null).contains("哪个城市"));
        assertTrue(tools.weatherCall(WeatherTools.FORECAST, "长沙", null, 2, null).contains("日期还没定"));
        verifyNoInteractions(weather);
    }

    /** 即使模型尝试拆分近期七天，整轮只批量查询一次，复用至规划，保留缺报位置和去重后的归因。 */
    @Test
    void recentWeekReturnsOrderedDaysAndReusesTheBatch() {
        TravelLookupTools lookup = new TravelLookupTools(weather, knowledge, maps, new Workspace(),
                "查一下最近7天的天气情况看看", TravelEvents.NONE, turn);
        List<Response<Report>> daily = IntStream.range(0, 7).mapToObj(index -> index == 2
                ? Response.<Report>writeError("目前的公报中没有该日预报。")
                : Response.writeSuccess(new Report("长沙", today.plusDays(index).toString(), "多云", "10:00",
                        "和风天气 · 预报\n归因声明", false))).toList();
        when(weather.query(WeatherTools.RANGE, "长沙", today, 7)).thenReturn(Response.writeSuccess(daily));
        String text = lookup.weatherCall(WeatherTools.RANGE, "长沙", today.toString(), null, null);
        assertEquals(text, lookup.weatherCall(WeatherTools.RANGE, "长沙", today.plusDays(1).toString(), null, null));
        assertEquals(text, lookup.weatherCall(WeatherTools.RANGE, "长沙", today.plusDays(3).toString(), null, 7));
        List<String> lines = text.lines().toList();
        assertEquals(8, lines.size());
        for (int i = 0; i < 7; i++) {
            assertTrue(lines.get(i + 1).startsWith(today.plusDays(i) + "："));
        }
        assertTrue(text.contains(today.plusDays(2) + "：目前的公报中没有该日预报。"));
        assertEquals(6, lookup.forecasts("长沙", today, 7).size());
        assertTrue(lookup.forecasts("长沙", today.plusDays(2), 1).isEmpty());
        Reply reply = TravelAgent.resolveQueryReply(lookup, "晴天");
        assertEquals(text, reply.text());
        assertEquals(today + " 至 " + today.plusDays(6), reply.weatherDay());
        assertEquals("和风天气 · 预报 · 获取于10:00\n归因声明", reply.source());
        verify(weather).query(WeatherTools.RANGE, "长沙", today, 7);
        verifyNoMoreInteractions(weather);
    }

    /** 明确首日的连续预报沿用工具参数，阵雨和高降水概率不判为降雪。 */
    @Test
    void explicitRangeStartsOnTheRequestedDayAndDistinguishesRainFromSnow() {
        TravelLookupTools lookup = new TravelLookupTools(weather, knowledge, maps, new Workspace(),
                "从后天开始连续两天会下雪吗", TravelEvents.NONE, turn);
        LocalDate start = today.plusDays(2);
        List<Response<Report>> daily = IntStream.range(0, 2).mapToObj(index -> Response.writeSuccess(
                new Report("长沙", start.plusDays(index).toString(), "阵雨（降水概率100%）", "10:00",
                        "和风天气 · 预报", true))).toList();
        when(weather.query(WeatherTools.RANGE, "长沙", start, 2)).thenReturn(Response.writeSuccess(daily));
        String answer = lookup.weatherCall(WeatherTools.RANGE, "长沙", start.toString(), null, 2);
        assertTrue(answer.contains("未提示降雪"));
        assertEquals(start + " 至 " + start.plusDays(1), TravelAgent.resolveQueryReply(lookup, "小雪").weatherDay());
        verify(weather).query(WeatherTools.RANGE, "长沙", start, 2);
        verifyNoMoreInteractions(weather);
    }

    /** 未定出发日不影响近期降雪询问，降水概率不代表降雪，也不能只交付最后一天。 */
    @Test
    void snowFollowUpIsNotLimitedToTheTripOrTheLastDate() {
        Trip trip = Trip.builder().destination("长沙").travelers(2).dayCount(2).build();
        Workspace workspace = new Workspace(List.of(new Chat("chat", List.of(), null, trip)), "chat",
                List.of(), false, List.of());
        TravelLookupTools lookup = new TravelLookupTools(weather, knowledge, maps, workspace,
                "不是说今天出发，我问最近这几天会下雪吗", TravelEvents.NONE, turn);
        List<Response<Report>> daily = IntStream.range(0, 3).mapToObj(index -> Response.writeSuccess(
                new Report("长沙", today.plusDays(index).toString(), index == 1 ? "夜间小雪" : "阵雨（降水概率100%）",
                        "10:00", "和风天气 · 预报", index != 1))).toList();
        when(weather.query(WeatherTools.RANGE, "长沙", today, 3)).thenReturn(Response.writeSuccess(daily));
        String answer = lookup.weatherCall(WeatherTools.RANGE, null, today.plusDays(3).toString(), null, null);
        assertTrue(answer.startsWith("长沙 · 3天预报：" + today.plusDays(1) + "有雪或雨夹雪"));
        assertFalse(answer.contains(today.plusDays(3).toString()));
        assertEquals(Card.WEATHER, TravelAgent.resolveQueryReply(lookup, "改程").card());
        verify(weather).query(WeatherTools.RANGE, "长沙", today, 3);
        verifyNoMoreInteractions(weather);
    }

    /** 日期和天数必须同时满足完整窗口；不可将查询悄悄改成较短的范围或当天实况。 */
    @Test
    void rangeOutsideTheWindowNeverCallsTheProvider() {
        assertTrue(tools.weatherCall(WeatherTools.RANGE, "长沙", null, null, 0).contains("调整查询范围"));
        assertTrue(tools.weatherCall(WeatherTools.RANGE, "长沙", null, null, Integer.MAX_VALUE).contains("调整查询范围"));
        assertTrue(tools.weatherCall(WeatherTools.RANGE, "长沙", today.plusDays(8).toString(), null, 3).contains("预报范围"));
        verifyNoInteractions(weather);
    }

    /** 整批查询失败时只给出一次明确提示，不回退为逐日查询或伪造天气卡片。 */
    @Test
    void rangeFailureStopsWithoutPerDayRetries() {
        when(weather.query(WeatherTools.RANGE, "长沙", today, 7)).thenReturn(Response.writeError("天气工具暂不可用。"));
        String text = tools.weatherCall(WeatherTools.RANGE, "长沙", null, null, 7);
        assertTrue(text.contains("天气工具暂不可用"));
        assertEquals(Card.NONE, TravelAgent.resolveQueryReply(tools, "晴天").card());
        assertNull(TravelAgent.resolveQueryReply(tools, "晴天").source());
        verify(weather).query(WeatherTools.RANGE, "长沙", today, 7);
        verifyNoMoreInteractions(weather);
    }

    /** 大理五天后的天气按日查询，展示经服务端核验的预报和来源，不采信模型自行生成的天气。 */
    @Test
    void queriesDaliForecastFiveDaysAhead() {
        LocalDate target = today.plusDays(5);
        Report report = new Report("大理", target.toString(), "小雨", "09:30", "和风天气 · 预报", true);
        when(weather.query(WeatherTools.FORECAST, "大理", target, null)).thenReturn(Response.writeSuccess(List.of(Response.writeSuccess(report))));
        tools.weatherCall(WeatherTools.FORECAST, "大理", target.toString(), null, null);
        Reply reply = TravelAgent.resolveQueryReply(tools, "一定晴天");
        assertEquals(Card.WEATHER, reply.card());
        assertEquals(target.toString(), reply.weatherDay());
        assertEquals("和风天气 · 预报 · 获取于09:30", reply.source());
        assertTrue(reply.text().contains("小雨"));
        assertFalse(reply.text().contains("晴天"));
        verify(weather).query(WeatherTools.FORECAST, "大理", target, null);
        verifyNoMoreInteractions(weather);
    }

    /** 超过预报范围时给出最早可查日期；再次查询应复用结果，不访问远程天气服务。 */
    @Test
    void explainsForecastWindowAndLogsSkippedRemoteCall() {
        LocalDate target = today.plusDays(10);
        try (AgentLogCapture logs = new AgentLogCapture()) {
            String reply = tools.weatherCall(WeatherTools.FORECAST, "大理", target.toString(), null, null);
            assertEquals(reply, tools.weatherCall(WeatherTools.FORECAST, "大理", target.toString(), null, null));
            assertEquals(reply, TravelAgent.resolveQueryReply(tools, "一定晴天").text());
            assertTrue(reply.contains("大理"));
            assertTrue(reply.contains(target.toString()));
            assertTrue(reply.contains(today.plusDays(9).toString()));
            assertTrue(reply.contains("最早可在" + today.plusDays(1)));
            assertFalse(reply.contains("稍后再试"));
            String messages = logs.messages();
            assertTrue(messages.contains("开始执行天气 MCP 工具 getWeatherForecast"));
            assertTrue(messages.contains("超出预报范围"));
            assertTrue(messages.contains("未调用远程天气 MCP"));
            assertTrue(messages.contains("复用本轮缓存"));
            assertTrue(messages.matches("(?s).*耗时[0-9]+ms.*"));
            assertFalse(messages.contains("elapsedMs="));
        }
        verifyNoInteractions(weather);
    }

    /** 预报最后一天仍走真实查询；过去日期不提示等待未来发布，也不能改查实况。 */
    @Test
    void distinguishesHistoryFromLastSupportedForecast() {
        LocalDate last = today.plusDays(9);
        when(weather.query(WeatherTools.FORECAST, "大理", last, null)).thenReturn(Response.writeError("天气服务尚未配置。"));
        assertTrue(tools.weatherCall(WeatherTools.FORECAST, "大理", today.minusDays(1).toString(), null, null).contains("历史天气"));
        assertTrue(tools.weatherCall(WeatherTools.FORECAST, "大理", last.toString(), null, null).contains("天气服务尚未配置"));
        assertFalse(TravelAgent.resolveQueryReply(tools, "大理晴天").text().contains("稍后再试"));
        verify(weather).query(WeatherTools.FORECAST, "大理", last, null);
        verifyNoMoreInteractions(weather);
    }

    /** 当天预报不可用时，不能用实况补齐；同轮也不重复调用失败的查询。 */
    @Test
    void unavailableForecastDoesNotUseLiveWeather() {
        Report live = new Report("长沙", today.toString(), "多云", "08:15", "和风天气 · 实况", false);
        when(weather.query(WeatherTools.CURRENT, "长沙", null, null)).thenReturn(Response.writeSuccess(List.of(Response.writeSuccess(live))));
        when(weather.query(WeatherTools.FORECAST, "长沙", today, null)).thenReturn(Response.writeError("请稍后再试。"));
        assertTrue(tools.weatherCall(WeatherTools.CURRENT, "长沙", null, null, null).contains("多云"));
        tools.weatherCall(WeatherTools.FORECAST, "长沙", today.toString(), null, null);
        assertTrue(tools.forecasts("长沙", today, 1).isEmpty());
        verify(weather).query(WeatherTools.FORECAST, "长沙", today, null);
        assertNull(TravelAgent.resolveQueryReply(tools, "多云").source());
    }

    /** 位置参数不能携带联系方式，失败只留给服务器处理。 */
    @Test
    void rejectsContactDataBeforeExternalCalls() {
        String response = tools.searchGuide("长沙", "联系13800000000");
        assertFalse(response.contains("13800000000"));
        assertThrows(IllegalArgumentException.class, turn::result);
        verifyNoInteractions(weather, knowledge, maps);
    }

    /** 错误日期不应静默当作实况。 */
    @Test
    void invalidDateFailsWithoutCallingMcp() {
        tools.weatherCall(WeatherTools.FORECAST, "长沙", "2026-02-30", null, null);
        assertEquals(422, assertThrows(VisitorException.class, turn::result).status());
        verifyNoInteractions(weather);
    }

    /** FAQ 原文和证据优先于模型生成的内容。 */
    @Test
    void faqUsesOriginalAnswerWithoutAnotherMapSearch() {
        when(knowledge.retrieve(QUESTION, "长沙")).thenReturn(new Evidence("请提前预约。", "官方公告", true));
        tools.searchGuide("长沙", "展馆");
        Reply reply = TravelAgent.resolveQueryReply(tools, "无需预约。");
        assertEquals("请提前预约。", reply.text());
        assertEquals(Card.SOURCE, reply.card());
        assertEquals("官方公告", reply.source());
        assertTrue(tools.faqHit());
        verifyNoInteractions(maps);
    }

    /** 攻略卡片保留检索到的原文和出处，不能把模型生成的摘要当作出处。 */
    @Test
    void guideRetainsOriginalEvidence() {
        when(knowledge.retrieve(QUESTION, "长沙")).thenReturn(new Evidence("提前三天预约", "长沙攻略 · 第三节", false));
        assertTrue(tools.searchGuide("长沙", null).contains("提前三天预约"));
        Reply reply = TravelAgent.resolveQueryReply(tools, "可以提前预约。");
        assertEquals("可以提前预约。", reply.text());
        assertEquals("长沙攻略 · 第三节\n提前三天预约", reply.source());
        assertFalse(tools.faqHit());
        verifyNoInteractions(maps);
    }

    /** 同城问题已有可用攻略时，变换地点关键词不应再次耗费检索或工具额度。 */
    @Test
    void guideHitIsSharedAcrossPlaceKeywords() {
        when(knowledge.retrieve(QUESTION, "长沙")).thenReturn(new Evidence("提前预约", "指南", false));
        for (int i = 0; i < 10; i++) {
            assertTrue(tools.searchGuide("长沙", "展馆" + i).contains("提前预约"));
        }
        verify(knowledge).retrieve(QUESTION, "长沙");
        verifyNoInteractions(maps);
        assertNull(turn.result());
    }

    /** 地点搜索只使用真实候选，知识库和地图均没有证据时不能采纳模型猜测。 */
    @Test
    void mapFallbackReturnsOnlyResolvedPlaces() {
        Spot place = new Spot("B012345678", "展馆0", "文化街");
        when(maps.search("长沙市", "展馆")).thenReturn(List.of(place));
        assertTrue(tools.searchGuide("长沙市", "展馆").contains("展馆0 · 文化街"));
        assertTrue(TravelAgent.resolveQueryReply(tools, "请查看地址").source().contains("高德地图 · 长沙市"));
        tools.searchGuide("长沙", "不存在的场馆");
        Reply reply = TravelAgent.resolveQueryReply(tools, "已确认免费开放");
        assertTrue(reply.text().contains("未查到可核对的资料"));
        assertNull(reply.source());
    }

    /** 相同问题只检索一次，同一地点的空结果也要复用；切换关键词仍可查询新地点。 */
    @Test
    void repeatedSearchesDoNotExhaustBudgetOrRepeatRemoteCalls() {
        for (int i = 0; i < 10; i++) {
            assertTrue(tools.searchGuide("长沙", "公园").contains("未查到"));
        }
        tools.searchGuide("长沙", "展馆");
        verify(knowledge).retrieve(QUESTION, "长沙");
        verify(maps).search("长沙", "公园");
        verify(maps).search("长沙", "展馆");
        assertNull(turn.result());
    }

    /** 通过真实工具注册和参数绑定验证周边搜索只取本轮行程坐标，重复请求不消耗预算。 */
    @Test
    void nearbyUsesOnlyTheCurrentVisitAndCachesDefaultRadius() throws Exception {
        TravelLookupTools lookups = onTrip(station("展馆", "B012345678", 112.9, 28.2));
        Spot coffee = new Spot("B012345679", "江边咖啡", "滨江路");
        when(maps.around(112.9, 28.2, "咖啡", 1000)).thenReturn(List.of(coffee));
        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(lookups);
        Map<String, Object> arguments = Map.of("place", "展馆", "keyword", "咖啡");
        ToolCallParam call = ToolCallParam.builder()
                .toolUseBlock(new ToolUseBlock("nearby-1", "searchNearby", arguments))
                .input(arguments)
                .build();
        ToolResultBlock result = toolkit.callTool(call).block(Duration.ofSeconds(5));
        assertNotNull(result);
        // Toolkit 对字符串工具结果做 JSON 编码，先还原再与直接调用的缓存结果比较。
        String json = ((TextBlock) result.getOutput().get(0)).getText();
        String output = new ObjectMapper().readValue(json, String.class);
        assertTrue(output.contains("江边咖啡 · 滨江路"));
        assertFalse(output.contains("B012345679"));
        assertFalse(output.contains("112.9"));
        for (int i = 0; i < 10; i++) {
            assertEquals(output, lookups.searchNearby("长沙", "展馆", "咖啡", 1000));
        }
        Reply reply = TravelAgent.resolveQueryReply(lookups, "另有一家虚构咖啡馆");
        assertEquals(Card.SOURCE, reply.card());
        assertTrue(reply.source().contains("高德地图"));
        assertFalse(reply.text().contains("虚构"));
        assertNull(lookups.faqHit());
        assertNull(turn.result());
        verify(maps).around(112.9, 28.2, "咖啡", 1000);
        verifyNoMoreInteractions(maps);
    }

    /** 同城已排站点查详情只用行程编号，公交只用站点坐标，不能覆盖未返回的营业时间。 */
    @Test
    void itineraryNamesPreferTrustedIdsAndCoordinates() {
        Visit first = station("展馆", "B012345678", 112.9, 28.2);
        Visit second = new Visit(1, "10:00", "11:00", "公园", null, 113.0, 28.3,
                null, "B012345679", null, null, List.of(), null);
        TravelLookupTools lookups = onTrip(first, second);
        when(maps.detail(first.poiId())).thenReturn(new Detail(
                first.poiId(), "展馆", "文化街", "长沙市", 112.9, 28.2, null, "4.7"));
        assertTrue(lookups.placeDetail("长沙市", "展馆").contains("评分：4.7"));
        assertFalse(TravelAgent.resolveQueryReply(lookups, "全天开放").text().contains("开放"));
        when(maps.transit("长沙", 112.9, 28.2, 113.0, 28.3)).thenReturn("地铁 2 号线");
        String route = lookups.queryTransit(null, "展馆", "公园");
        assertTrue(route.contains("地铁 2 号线"));
        assertFalse(route.contains("B012345678"));
        assertEquals(route, lookups.queryTransit("长沙市", "展馆", "公园"));
        assertFalse(TravelAgent.resolveQueryReply(lookups, "乘坐 1 号线").text().contains("1 号线"));
        verify(maps).detail(first.poiId());
        verify(maps).transit("长沙", 112.9, 28.2, 113.0, 28.3);
        verifyNoMoreInteractions(maps);
    }

    /** 同一轮的搜索、详情、周边和公交复用查询，每个官方地点至多读取一次详情。 */
    @Test
    void standaloneQueriesShareOnlyVerifiedPlacesWithinOneTurn() {
        Spot hall = new Spot("B012345678", "展馆0", "文化街");
        Spot park = new Spot("B012345679", "公园", "滨江路");
        when(maps.search("长沙", "展馆")).thenReturn(List.of(hall));
        when(maps.detail(hall.id())).thenReturn(new Detail(
                hall.id(), hall.name(), hall.address(), "长沙市", 112.9, 28.2, "09:00-17:00", null));
        when(maps.around(112.9, 28.2, "公园", 500)).thenReturn(List.of(park));
        when(maps.detail(park.id())).thenReturn(new Detail(
                park.id(), park.name(), park.address(), "长沙", 113.0, 28.3, null, null));
        tools.searchGuide("长沙", "展馆");
        assertTrue(tools.placeDetail("长沙", "展馆0").contains("09:00-17:00"));
        assertTrue(tools.searchNearby("长沙", "展馆0", "公园", 500).contains("滨江路"));
        assertTrue(tools.queryTransit("长沙", "展馆0", "公园").contains("暂时查不到"));
        assertNull(TravelAgent.resolveQueryReply(tools, "坐 2 路公交").source());
        assertFalse(TravelAgent.resolveQueryReply(tools, "坐 2 路公交").text().contains("2 路"));
        verify(maps).search("长沙", "展馆");
        verify(maps).detail(hall.id());
        verify(maps).around(112.9, 28.2, "公园", 500);
        verify(maps).detail(park.id());
        verify(maps).transit("长沙", 112.9, 28.2, 113.0, 28.3);
        verifyNoMoreInteractions(maps);
    }

    /** 搜索别名时只列候选供确认，不能默认采用第一项或将其坐标发给公交服务。 */
    @Test
    void aliasesRequireSelectionAndSameNameBranchesAreNotInterchangeable() {
        Spot museum = new Spot("B012345678", "湖南省博物馆", "东风路");
        when(maps.search("长沙", "湖南博物院")).thenReturn(List.of(museum));
        String prompt = tools.queryTransit("长沙", "湖南博物院", "火车站");
        assertTrue(prompt.contains("请核对"));
        assertTrue(prompt.contains("湖南省博物馆 · 东风路"));
        assertFalse(prompt.contains(museum.id()));
        assertFalse(TravelAgent.resolveQueryReply(tools, "已找到公交线路").text().contains("已找到"));
        when(maps.search("长沙", "同名茶馆")).thenReturn(List.of(
                new Spot("B012345679", "同名茶馆", "甲街"),
                new Spot("B012345680", "同名茶馆", "乙街")));
        String branches = tools.searchNearby("长沙", "同名茶馆", "餐厅", null);
        assertTrue(branches.contains("请核对"));
        assertTrue(branches.contains("甲街"));
        assertTrue(branches.contains("乙街"));
        verify(maps).search("长沙", "湖南博物院");
        verify(maps).search("长沙", "同名茶馆");
        verifyNoMoreInteractions(maps);
    }

    /** 另一城市不能借用同名行程站，跨城、编号不符或缺失的详情都不能用于定位。 */
    @Test
    void wrongCityOrDetailNeverProvidesCoordinatesForTransit() {
        TravelLookupTools lookups = onTrip(station("展馆", "B012345678", 112.9, 28.2));
        Spot other = new Spot("B012345679", "展馆", null);
        when(maps.search("岳阳", "展馆")).thenReturn(List.of(other));
        when(maps.detail(other.id())).thenReturn(new Detail(
                other.id(), other.name(), null, "长沙市", 112.9, 28.2, null, null));
        assertTrue(lookups.queryTransit("岳阳", "展馆", "火车站").contains("请核对"));
        when(maps.detail("B012345678")).thenReturn(new Detail(
                "B012345680", "展馆", null, "长沙市", 112.9, 28.2, null, null));
        assertTrue(lookups.placeDetail(null, "展馆").contains("请核对"));
        verify(maps).search("岳阳", "展馆");
        verify(maps).detail(other.id());
        verify(maps).detail("B012345678");
        verifyNoMoreInteractions(maps);
    }

    /** 在调用高德前拒绝非法半径；未知城市或缺失起终点也不能尝试设备定位。 */
    @Test
    void invalidRadiusOrUnspecifiedCityNeverStartsSearch() {
        assertTrue(tools.placeDetail(null, "展馆").contains("城市"));
        assertTrue(tools.queryTransit("长沙", "展馆", "展馆").contains("不同"));
        tools.searchNearby("长沙", "展馆", "咖啡", 5001);
        assertEquals(422, assertThrows(VisitorException.class, turn::result).status());
        verifyNoInteractions(maps);
    }

    /** 对起点和终点进行整体校验，不能先查起点再发现终点包含敏感信息。 */
    @Test
    void rejectsModelCoordinatesAndPoiIdsBeforeLookingUpEitherEndpoint() {
        for (String invalid : List.of("112.9,28.2", "B0A12B34CD", "联系13800000000")) {
            TravelTurn request = new TravelTurn();
            TravelLookupTools lookups = new TravelLookupTools(
                    weather, knowledge, maps, new Workspace(), QUESTION, TravelEvents.NONE, request);
            assertFalse(lookups.queryTransit("长沙", "展馆", invalid).contains(invalid));
            assertThrows(IllegalArgumentException.class, request::result);
        }
        verifyNoInteractions(maps);
    }

    /** 无结果和超长响应都要有界，真实失败仍由外层按原有状态码处理。 */
    @Test
    void limitsResultsAndKeepsMcpErrorsOutOfModelContext() {
        Spot spot = new Spot("B012345678", "展馆", "街道".repeat(500));
        when(maps.search("长沙", "景点")).thenReturn(Collections.nCopies(20, spot));
        String results = tools.searchGuide("长沙", "景点");
        assertEquals(8, results.lines().filter(line -> line.startsWith("展馆")).count());
        assertTrue(results.length() < 1500);
        assertTrue(results.contains("…"));
        when(maps.detail(spot.id())).thenThrow(new VisitorException(504, "高德查询超时"));
        String message = tools.placeDetail("长沙", "展馆");
        assertEquals("工具未能完成，请停止本次操作。", message);
        assertEquals(504, assertThrows(VisitorException.class, turn::result).status());
    }

    /**
     * 将给定站点绑定为当前会话已授权的行程。
     *
     * @param visits 按时间排列的行程站点
     * @return 本轮工具集合
     */
    private TravelLookupTools onTrip(Visit... visits) {
        Trip trip = Trip.builder().destination("长沙").travelers(1).dayCount(1).visits(List.of(visits)).build();
        Chat chat = new Chat("chat", List.of(), null, trip);
        Workspace workspace = new Workspace(List.of(chat), chat.id(), List.of(), false, List.of());
        return new TravelLookupTools(weather, knowledge, maps, workspace, QUESTION, TravelEvents.NONE, turn);
    }

    /**
     * 创建当前行程的已知站点。
     *
     * @param name 站名
     * @param id 高德编号
     * @param longitude 经度
     * @param latitude 纬度
     * @return 已确认的站点
     */
    private Visit station(String name, String id, double longitude, double latitude) {
        return new Visit(1, "09:00", "10:00", name, null, longitude, latitude, null, id, null, null, List.of(), null);
    }

}
