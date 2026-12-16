package com.yq.travel.agent.amap;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.yq.travel.agent.amap.AmapService.City;
import com.yq.travel.agent.amap.AmapService.Leg;
import com.yq.travel.agent.amap.AmapService.Place;
import com.yq.travel.framework.exception.VisitorException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AmapServiceTest {

    private HttpServer server;

    private AmapService service;

    private final List<String> requests = new CopyOnWriteArrayList<>();

    private final Queue<String> searchResponses = new ConcurrentLinkedQueue<>();

    private final Place station = new Place("S1", "明珠广场", "", 100.25, 25.63, "广场");

    private final Place beach = new Place("S2", "湖岸", "", 100.26, 25.63, "公园");

    private final Place museum = new Place("S3", "博物院", "", 100.30, 25.68, "展馆");

    private volatile String districts = """
            {"status":"1","infocode":"10000","districts":[
              {"adcode":"532900","name":"大理白族自治州","level":"city","center":"100.25,25.63"},
              {"adcode":"532901","name":"大理市","level":"district","center":"100.26,25.65"}]}
            """;

    private volatile String walking = """
            {"status":"1","route":{"paths":[{"distance":"1350","cost":{"duration":"1170"},
              "steps":[{"polyline":"100.25,25.63;100.255,25.629"},{"polyline":"100.255,25.629;100.26,25.63"}]}]}}
            """;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v3/config/district", ex -> reply(ex, districts));
        server.createContext("/v5/place/text", ex -> {
            String response = searchResponses.poll();
            reply(ex, response != null ? response : """
                {"status":"1","pois":[
                  {"id":"X","name":"不同城市","adcode":"530102","location":"102.7,25.0"},
                  {"id":"Y","name":"坐标出错","adcode":"532901","location":"0,0"},
                  {"id":"A","name":"洱海公园","location":"100.26,25.63","adcode":"532901","address":"滨海大道","type":"公园"},
                  {"id":"A","name":"重复","location":"100.26,25.63","adcode":"532901"}]}
                """);
        });
        server.createContext("/v5/direction/walking", ex -> reply(ex, walking));
        server.createContext("/v5/direction/driving", ex -> reply(ex, """
                {"status":"1","route":{"paths":[{"distance":"12500","cost":{"duration":"1550"},
                  "steps":[{"polyline":"100.26,25.63;100.30,25.68"}]}]}}
                """));
        server.start();
        service = new AmapService("local-secret", URI.create("http://127.0.0.1:" + server.getAddress().getPort()));
    }

    private void reply(HttpExchange ex, String body) throws IOException {
        requests.add(URLDecoder.decode(ex.getRequestURI().toString(), StandardCharsets.UTF_8));
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(200, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }

    @AfterEach
    void stop() {
        service.close();
        server.stop(0);
    }

    @Test
    void limitsResultsToDistrictAndDropsDuplicateOrInvalidPois() {
        City city = service.resolve("大理");
        assertEquals("大理市", city.name());
        assertEquals("532901", city.adcode());
        assertEquals(100.26, city.longitude());
        assertTrue(requests.get(0).contains("subdistrict=0"));
        List<Place> results = service.search(city, "公园", 100);
        assertEquals(List.of(new Place("A", "洱海公园", "滨海大道", 100.26, 25.63, "公园")), results);
        assertTrue(requests.get(1).contains("city_limit=true"));
        assertTrue(requests.get(1).contains("region=532901"));
        assertTrue(requests.get(1).contains("page_size=25"));
        assertTrue(requests.get(1).contains("page_num=1"));
        service.search(city, "公园", 10, 2);
        assertTrue(requests.get(2).contains("page_num=2"));
        assertTrue(requests.get(2).contains("page_size=10"));
        service.search(city, "公园", 10, 3);
        assertEquals(400, assertThrows(VisitorException.class, () -> service.search(city, "公园", 10, 0)).status());
        assertEquals(400, assertThrows(VisitorException.class, () -> service.search(city, "公园", 10, 4)).status());
        assertEquals(4, requests.size());
    }

    @Test
    void verifiesParentsAndCodesBeforeResolvingQualifiedNames() {
        districts = """
                {"status":"1","districts":[
                  {"name":"北京市","level":"province","adcode":"110000","center":"116.40,39.90","districts":[
                    {"name":"朝阳区","level":"district","adcode":"110105","center":"116.42,39.92"},
                    {"name":"朝阳区","level":"district","adcode":"220104","center":"125.28,43.83"}]},
                  {"name":"吉林省","level":"province","adcode":"220000","districts":[
                    {"name":"长春市","level":"city","adcode":"220100","center":"125.32,43.88","districts":[
                      {"name":"朝阳区","level":"district","adcode":"220104","center":"125.28,43.83"}]}]}]}
                """;
        assertEquals("110105", service.resolve("北京市朝阳区").adcode());
        assertTrue(requests.get(0).contains("keywords=北京市&") || requests.get(0).endsWith("keywords=北京市"));
        assertTrue(requests.get(0).contains("subdistrict=2"));
        assertEquals("220100", service.resolve("吉林省长春市").adcode());
        assertEquals("220104", service.resolve("吉林省 长春市 朝阳区").adcode());
        assertEquals("220104", service.resolve("吉林省朝阳区").adcode());
        assertEquals(400, assertThrows(VisitorException.class, () -> service.resolve("吉林省北京市朝阳区")).status());
        assertEquals(400, assertThrows(VisitorException.class, () -> service.resolve("沈阳市朝阳区")).status());
    }

    @Test
    void acceptsCityShorthandOrAutonomousPrefectureNotArbitraryPrefixes() {
        districts = """
                {"status":"1","districts":[
                  {"name":"长沙县","level":"district","center":"113.08,28.25","adcode":"430121"},
                  {"name":"长沙市","level":"city","center":"112.94,28.23","adcode":"430100"},
                  {"name":"西双版纳傣族自治州","level":"city","center":"100.79,22.00","adcode":"532800"}]}
                """;
        assertEquals("430100", service.resolve("长沙").adcode());
        assertEquals("430121", service.resolve("长沙县").adcode());
        assertEquals("430121", service.resolve("430121").adcode());
        assertEquals("532800", service.resolve("西双版纳").adcode());
        assertEquals(400, assertThrows(VisitorException.class, () -> service.resolve("西双")).status());
    }

    @Test
    void sameNameDistrictsInOneProvinceRequireTheCityOrAdcode() {
        districts = """
                {"status":"1","districts":[
                  {"name":"江苏省","level":"province","adcode":"320000","districts":[
                    {"name":"南京市","level":"city","adcode":"320100","districts":[
                      {"name":"鼓楼区","level":"district","adcode":"320106","center":"118.77,32.06"}]},
                    {"name":"徐州市","level":"city","adcode":"320300","districts":[
                      {"name":"鼓楼区","level":"district","adcode":"320302","center":"117.18,34.28"}]}]}]}
                """;
        assertEquals(400, assertThrows(VisitorException.class, () -> service.resolve("江苏省鼓楼区")).status());
        assertEquals("320106", service.resolve("江苏省南京市鼓楼区").adcode());
        assertEquals("320302", service.resolve("江苏省徐州市鼓楼区").adcode());
    }

    @Test
    void keepsRouteOrderAndUsesOnlyReportedDistancesAndDurations() {
        List<Leg> legs = service.routes(List.of(station, beach, museum));
        assertEquals(2, legs.size());
        assertEquals("步行", legs.get(0).mode());
        assertEquals(1350, legs.get(0).meters());
        assertEquals(1170, legs.get(0).seconds());
        assertEquals(List.of("100.25,25.63", "100.255,25.629", "100.26,25.63"), legs.get(0).polyline());
        assertEquals("驾车", legs.get(1).mode());
        assertEquals(12500, legs.get(1).meters());
        assertTrue(requests.stream().allMatch(path -> path.contains("show_fields=cost,polyline")));
        walking = "{\"status\":\"1\",\"route\":{\"paths\":[]}}";
        Leg unknown = service.route(station, beach);
        assertNull(unknown.meters());
        assertNull(unknown.seconds());
        assertTrue(unknown.polyline().isEmpty());
    }

    @Test
    void acceptsFlatWalkingCoordinatesButNeverDrawsAnIncompletePair() {
        walking = walking.replace(';', ',');
        assertEquals(List.of("100.25,25.63", "100.255,25.629", "100.26,25.63"),
                service.route(station, beach).polyline());
        walking = walking.replace("100.26,25.63", "100.26");
        Leg incomplete = service.route(station, beach);
        assertTrue(incomplete.polyline().isEmpty());
        assertEquals(1350, incomplete.meters());
    }

    @Test
    void boundsRouteGeometryAndRetainsBothEndpoints() {
        String line = IntStream.range(1000, 1200).mapToObj(x -> "100." + x + ",25.63").collect(Collectors.joining(";"));
        walking = """
                {"status":"1","route":{"paths":[{"distance":"1350","cost":{"duration":"1170"},
                  "steps":[{"polyline":"%s"}]}]}}
                """.formatted(line);
        List<String> shape = service.route(station, beach).polyline();
        assertEquals(96, shape.size());
        assertEquals("100.1000,25.63", shape.get(0));
        assertEquals("100.1199,25.63", shape.get(95));
    }

    @Test
    void ambiguousCityQuotaOrMissingKeyNeverInventLocationsOrExposeSecrets() {
        districts = """
                {"status":"1","districts":[
                  {"name":"朝阳区","level":"district","center":"116.42,39.92","adcode":"110105"},
                  {"name":"朝阳区","level":"district","center":"125.28,43.83","adcode":"220104"}]}
                """;
        assertEquals(400, assertThrows(VisitorException.class, () -> service.resolve("朝阳区")).status());
        districts = "{\"status\":\"0\",\"infocode\":\"10001\",\"info\":\"local-secret\"}";
        VisitorException error = assertThrows(VisitorException.class, () -> service.resolve("宁波"));
        assertEquals(503, error.status());
        assertFalse(error.toString().contains("local-secret"));
        try (AmapService unconfigured = new AmapService("")) {
            assertEquals(503, assertThrows(VisitorException.class, () -> unconfigured.resolve("宁波")).status());
        }
    }

    /** 模拟一次秒级限频，核对退避、单次补发和敏感信息脱敏。 */
    @Test
    void retriesOnlyExplicitSearchQpsAndKeepsRequestsPrivate() {
        City city = service.resolve("大理");
        searchResponses.add("{\"status\":\"0\",\"errcode\":10020,\"errmsg\":\"敏感响应\"}");
        Logger logger = (Logger) LoggerFactory.getLogger(AmapService.class);
        ListAppender<ILoggingEvent> events = new ListAppender<>();
        events.start();
        logger.addAppender(events);
        try {
            long started = System.nanoTime();
            assertEquals(1, service.search(city, "不应记录的地点", 5).size());
            assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) >= 1000);
            assertEquals(3, requests.size());
            assertEquals(requests.get(1), requests.get(2));
            String messages = events.list.stream().map(ILoggingEvent::getFormattedMessage)
                    .collect(Collectors.joining("\n"));
            assertTrue(messages.contains("开始调用高德远程 Web API 进行地点搜索，第1次请求"));
            assertTrue(messages.contains("地点搜索触发秒级限流，HTTP 状态200，高德业务码（infocode）10020"));
            assertTrue(messages.contains("高德远程 Web API 地点搜索请求成功"));
            assertTrue(messages.contains("第2次请求，耗时"));
            assertFalse(messages.contains("="));
            assertFalse(messages.contains("/v5/place/text"));
            assertFalse(messages.contains("local-secret"));
            assertFalse(messages.contains("敏感响应"));
            assertFalse(messages.contains("不应记录的地点"));
            assertFalse(messages.contains("100.26"));
            assertTrue(events.list.stream().allMatch(event -> event.getThrowableProxy() == null));
        } finally {
            logger.detachAppender(events);
            events.stop();
        }
    }

    /** 连续限频最多补发一次；鉴权、日配额和未知响应均不能消耗额外调用次数。 */
    @Test
    void boundsSearchRetryAndRejectsNonTransientFailures() {
        City city = service.resolve("大理");
        searchResponses.add("{\"status\":\"0\",\"info\":\"CUQPS_HAS_EXCEEDED_THE_LIMIT\"}");
        searchResponses.add("{\"status\":\"0\",\"infocode\":\"10021\"}");
        assertThrows(VisitorException.class, () -> service.search(city, "公园", 5));
        assertEquals(3, requests.size());
        for (String code : List.of("10001", "10003", "10004", "unknown")) {
            searchResponses.add("{\"status\":\"0\",\"infocode\":\"" + code + "\"}");
            int previous = requests.size();
            assertThrows(VisitorException.class, () -> service.search(city, "公园", 5));
            assertEquals(previous + 1, requests.size());
        }
    }

    /** 相邻关键词请求必须错开；本地参数校验失败不触发上游请求。 */
    @Test
    void spacesSequentialSearchesWithoutRetryingInvalidInput() {
        City city = service.resolve("大理");
        long started = System.nanoTime();
        service.search(city, "公园", 5);
        service.search(city, "展馆", 5);
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) >= 250);
        assertThrows(VisitorException.class, () -> service.search(city, " ", 5));
        assertEquals(3, requests.size());
    }

}
