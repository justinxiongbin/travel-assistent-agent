package com.yq.travel.agent.amap;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yq.travel.agent.amap.AmapMcpPlaces.Detail;
import com.yq.travel.agent.amap.AmapMcpPlaces.Spot;
import com.yq.travel.framework.exception.VisitorException;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AmapMcpPlacesTest {

    private final AmapMcpClient client = mock(AmapMcpClient.class);

    private final AmapMcpPlaces places = new AmapMcpPlaces(client, new ObjectMapper());

    /** 不向天气、打车、未授权主机或无密钥的服务发送请求。 */
    @Test
    void fixedEndpointAndAllowlistAreEnforcedBeforeHandshake() {
        assertThrows(IllegalArgumentException.class,
                () -> new AmapMcpClient("test", URI.create("https://example.com/mcp")));
        try (AmapMcpClient offline = new AmapMcpClient("")) {
            assertThrows(IllegalArgumentException.class, () -> offline.call("maps_weather", Map.of()));
            assertThrows(IllegalArgumentException.class, () -> offline.call("maps_schema_take_taxi", Map.of()));
            assertEquals(502, assertThrows(VisitorException.class,
                    () -> offline.call("maps_text_search", Map.of())).status());
        }
    }

    /** 离线核对官方 MCP 配置、上游错误和解析失败的诊断信息，禁止输出入参及错误原文。 */
    @Test
    void distinguishesMcpErrorsWithoutLoggingArgumentsOrResponse() {
        when(client.call(eq("maps_search_detail"), anyMap())).thenReturn(
                "{\"status\":\"0\",\"infocode\":\"10001\",\"error\":\"private-upstream\"}",
                "{\"status\":\"0\",\"infocode\":\"private-code\"}",
                "private-malformed");
        Logger logger = (Logger) LoggerFactory.getLogger(AmapMcpClient.class.getPackageName());
        ListAppender<ILoggingEvent> events = new ListAppender<>();
        events.start();
        logger.addAppender(events);
        try (AmapMcpClient offline = new AmapMcpClient("")) {
            assertThrows(VisitorException.class,
                    () -> offline.call("maps_text_search", Map.of("keywords", "private-input")));
            for (int i = 0; i < 3; i++) {
                assertThrows(VisitorException.class, () -> places.detail("B01"));
            }
            String messages = events.list.stream().map(ILoggingEvent::getFormattedMessage)
                    .collect(Collectors.joining("\n"));
            assertTrue(messages.contains("开始调用高德官方远程 MCP 工具 maps_text_search"));
            assertTrue(messages.contains("工具 maps_text_search 调用失败，原因：服务未配置，返回状态502，耗时"));
            assertTrue(messages.contains("工具 maps_search_detail 响应无效"));
            assertTrue(messages.contains("高德业务码（infocode）10001"));
            assertTrue(messages.contains("高德业务码（infocode）格式无效"));
            assertTrue(messages.contains("JSON 解析失败，异常类型"));
            assertFalse(messages.contains("="));
            assertFalse(messages.contains("private-"));
            assertTrue(events.list.stream().allMatch(event -> event.getThrowableProxy() == null));
        } finally {
            logger.detachAppender(events);
            events.stop();
        }
    }

    /** 关键词限制城市，周边半径使用协议要求的字符串，剔除不可信字段、重复条目和链接。 */
    @Test
    void filtersSearchAndNearbyResults() {
        String payload = """
                {"pois":[{"id":"B01","name":"美术馆","address":"文化街","photo":"https://example.com"},
                         {"id":"B01","name":"别名"},{"id":"B02","name":"https://example.com"},
                         {"id":"","name":"无编号"}]}
                """;
        when(client.call("maps_text_search", Map.of("city", "长沙", "keywords", "展览", "citylimit", true)))
                .thenReturn(payload);
        when(client.call("maps_around_search", Map.of("location", "112.990000,28.210000",
                "radius", "800", "keywords", "展览"))).thenReturn(payload);
        List<Spot> expected = List.of(new Spot("B01", "美术馆", "文化街"));
        assertEquals(expected, places.search("长沙", "展览"));
        assertEquals(expected, places.around(112.99, 28.21, "展览", 800));
    }

    /** 非法半径、经纬度和编号不能触发外部请求。 */
    @Test
    void rejectsInvalidArguments() {
        assertThrows(VisitorException.class, () -> places.around(112, 28, "展览", 5001));
        assertThrows(VisitorException.class, () -> places.around(Double.NaN, 28, "展览", 100));
        assertThrows(VisitorException.class, () -> places.detail("invalid?id"));
        verifyNoInteractions(client);
    }

    /** 丢弃缺失信息和非预期标识，第三方错误或任意文本不应原样返回。 */
    @Test
    void validatesDetailsAndHidesProviderErrors() {
        when(client.call("maps_search_detail", Map.of("id", "B01"))).thenReturn(
                """
                {"id":"B01","name":"美术馆","city":"长沙市","location":"112.99,28.21",
                 "opentime2":"","open_time":"周二至周日","rating":"4.8"}
                """,
                "{}", "{\"id\":\"B02\",\"name\":\"美术馆\",\"location\":\"112,28\"}",
                "{\"id\":\"B01\",\"name\":\"美术馆\",\"location\":\"200,28\"}",
                "private-upstream-error");
        Detail detail = places.detail("B01");
        assertEquals("周二至周日", detail.hours());
        assertEquals("4.8", detail.rating());
        assertEquals(112.99, detail.longitude());
        assertNull(places.detail("B01"));
        for (int i = 0; i < 3; i++) {
            VisitorException ex = assertThrows(VisitorException.class, () -> places.detail("B01"));
            assertEquals(502, ex.status());
            assertFalse(ex.getMessage().contains("private-upstream-error"));
        }
    }

    /** 实际返回的市内换乘段包含空铁路占位和接驳步行，不能把整条路径误丢弃或只展示半程。 */
    @Test
    void validatesTransitEndpointsAndSummarizesCompleteRoutesOnly() {
        String route = """
                {"origin":"112.99,28.21","destination":"112.97,28.19",
                 "transits":[{"duration":"1220","walking_distance":"300","segments":[
                 {"railway":{"name":"","trip":""},"bus":{"buslines":[
                 {"name":"3路","departure_stop":{"name":"博物馆"},"arrival_stop":{"name":"广场"}}]}},
                 {"railway":{"name":"","trip":""},"bus":{"buslines":[]}}]}]}
                """;
        when(client.call(eq("maps_direction_transit_integrated"), anyMap())).thenReturn(route,
                route.replace("112.97", "111.97"), route.replace("\"trip\":\"\"", "\"trip\":\"G123\""),
                route.replace("广场", ""));
        assertEquals("约21分钟，步行约300米：3路（博物馆上车，广场下车）",
                places.transit("长沙", 112.99, 28.21, 112.97, 28.19));
        assertThrows(VisitorException.class, () -> places.transit("长沙", 112.99, 28.21, 112.97, 28.19));
        assertNull(places.transit("长沙", 112.99, 28.21, 112.97, 28.19));
        assertNull(places.transit("长沙", 112.99, 28.21, 112.97, 28.19));
    }

}
