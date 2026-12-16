package com.yq.travel.api.service.visitor.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yq.travel.agent.amap.AmapMcpClient;
import com.yq.travel.api.common.VisitorExceptionHandler;
import com.yq.travel.api.controller.visitor.TripMapController;
import com.yq.travel.api.model.TripMapLink;
import com.yq.travel.api.security.SignInLimiter;
import com.yq.travel.entity.dto.visitor.Chat;
import com.yq.travel.entity.dto.visitor.Principal;
import com.yq.travel.entity.dto.visitor.Trip;
import com.yq.travel.entity.dto.visitor.Visit;
import com.yq.travel.entity.dto.visitor.Workspace;
import com.yq.travel.framework.exception.VisitorException;
import com.yq.travel.service.visitor.VisitorAccountService;
import com.yq.travel.service.visitor.VisitorWorkspaceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 使用实际控制器、业务层和鉴权读取链路，只模拟数据服务及外部 MCP 边界。 */
class TripMapServiceImplTest {

    private static final String PERSONAL = "/api/v1/map/personal";

    private static final String NAVIGATION = "/api/v1/map/navigation";

    private static final String TOKEN = "Bearer test";

    private static final String IMPORT_BODY = "{\"tripId\":\"saved\",\"revision\":3,\"aiConsent\":true}";

    private static final String NAVIGATION_BODY =
            "{\"tripId\":\"saved\",\"revision\":3,\"aiConsent\":true,\"visitIndex\":1}";

    private static final String PERSONAL_URL =
            "amapuri://workInAmap/createWithToken?polymericId=mcp_0123456789abcdef0123456789abcdef&from=MCP";

    private static final String NAVIGATION_URL =
            "amapuri://navi?sourceApplication=amap_mcp&lon=112.9941&lat=28.2172&dev=1&style=2";

    private final VisitorAccountService accounts = mock(VisitorAccountService.class);

    private final VisitorWorkspaceService workspaces = mock(VisitorWorkspaceService.class);

    private final SignInLimiter limiter = mock(SignInLimiter.class);

    private final AmapMcpClient mcp = mock(AmapMcpClient.class);

    private final ObjectMapper json = new ObjectMapper();

    private final Principal principal = Principal.builder().id(41L).version(9L).build();

    private MockMvc mvc;

    /** 为每个测试创建一份独立的已登录账号和两天行程，不初始化真实数据库、地图或模型服务。 */
    @BeforeEach
    void setUp() {
        WorkspaceReader reader = new WorkspaceReader(accounts, workspaces);
        TripMapServiceImpl service = new TripMapServiceImpl(reader, accounts, limiter, mcp);
        mvc = MockMvcBuilders.standaloneSetup(new TripMapController(service))
                .setControllerAdvice(new VisitorExceptionHandler())
                .build();
        when(accounts.identity(TOKEN, false)).thenReturn(principal);
        when(workspaces.read(principal)).thenReturn(workspace(visit("B000000001", 112.96, 28.18)));
    }

    /**
     * 构造第一天的站点，允许替换编号或坐标以模拟不完整的历史数据。
     *
     * @param id 高德 POI 编号
     * @param lon 经度
     * @param lat 纬度
     * @return 第一站的正式活动记录
     */
    private Visit visit(String id, Double lon, Double lat) {
        return new Visit(1, "09:00", "10:00", "公园", "不应外发地址", lon, lat, "私人备注", id,
                null, null, List.of(), null);
    }

    /**
     * 在本人工作区同时放置已保存行程和选中的同名草稿，确保不会读取会话草稿。
     *
     * @param first 已保存行程的首站
     * @return 登录用户的工作区快照
     */
    private Workspace workspace(Visit first) {
        Visit second = new Visit(2, "10:00", "11:00", "展馆", null, 112.9941, 28.2172,
                null, "B000000002", null, null, List.of(), null);
        Trip saved = Trip.builder().id("saved").revision(3).name("私人行程名").destination("长沙")
                .travelers(1).dayCount(2).visits(List.of(first, second)).build();
        Trip draft = saved.toBuilder().id("").visits(List.of(second)).build();
        return new Workspace(List.of(new Chat("chat", List.of(), null, draft)),
                "chat", List.of(saved), false, List.of());
    }

    /**
     * 请求已授权接口并核验结果外壳、数据字段及禁止缓存的响应头。
     *
     * @param path 业务入口
     * @param body 请求 JSON
     * @param expected 预期的高德链接
     * @throws Exception 请求执行或结果解析失败时抛出
     */
    private void success(String path, String body, String expected) throws Exception {
        MockHttpServletResponse response = mvc.perform(post(path).header("Authorization", TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn()
                .getResponse();
        assertEquals("no-store", response.getHeader("Cache-Control"));
        JsonNode result = json.readTree(response.getContentAsByteArray());
        assertEquals("00000", result.path("code").asText());
        assertEquals(1, result.path("data").size());
        assertEquals(expected, result.at("/data/url").asText());
        assertFalse(new TripMapLink(expected).toString().contains(expected));
    }

    /**
     * 验证失败时不返回链接、地点或调用凭据。
     *
     * @param request 待提交的 JSON 请求
     * @param httpStatus 预期状态
     * @param code 预期业务码
     * @throws Exception 请求执行或响应解析失败时抛出
     */
    private void failure(MockHttpServletRequestBuilder request, int httpStatus, String code) throws Exception {
        MockHttpServletResponse response = mvc.perform(request.contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().is(httpStatus))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn()
                .getResponse();
        JsonNode result = json.readTree(response.getContentAsByteArray());
        assertEquals(code, result.path("code").asText());
        assertTrue(result.path("data").isNull());
        assertFalse(result.toString().contains("amapuri:"));
        assertFalse(result.toString().contains("112.9941"));
        assertFalse(result.toString().contains(TOKEN));
    }

    /**
     * 核对分组顺序、数值类型和最小外发字段，禁止发送工作区其他内容。
     *
     * @throws Exception 请求验证失败时抛出
     */
    @Test
    void personalUsesEverySavedPointAndOnlyRequiredFields() throws Exception {
        Map<String, Object> first = Map.of("name", "公园", "lon", 112.96, "lat", 28.18, "poiId", "B000000001");
        Map<String, Object> second = Map.of("name", "展馆", "lon", 112.9941, "lat", 28.2172, "poiId", "B000000002");
        Map<String, Object> arguments = Map.of("orgName", "旅游智能助手", "lineList", List.of(
                Map.of("title", "第1天", "pointInfoList", List.of(first)),
                Map.of("title", "第2天", "pointInfoList", List.of(second))));
        when(mcp.call("maps_schema_personal_map", arguments)).thenReturn(PERSONAL_URL);
        success(PERSONAL, IMPORT_BODY, PERSONAL_URL);
        verify(mcp).call("maps_schema_personal_map", arguments);
        verify(limiter).check("trip-maps:127.0.0.1");
        verify(limiter).check("trip-map:41");
    }

    /**
     * 导入不能跳过损坏的站点；导航只应校验所选站点，并以全程索引定位。
     *
     * @throws Exception 请求验证失败时抛出
     */
    @Test
    void navigationUsesOnlyTheSelectedSavedPoint() throws Exception {
        for (Visit invalid : List.of(visit(null, 112.96, 28.18), visit("invalid/id", 112.96, 28.18),
                visit("B000000001", null, null), visit("B000000001", 0.0, 0.0))) {
            when(workspaces.read(principal)).thenReturn(workspace(invalid));
            failure(post(PERSONAL).header("Authorization", TOKEN).content(IMPORT_BODY), 422, "A0402");
            failure(post(NAVIGATION).header("Authorization", TOKEN)
                    .content(NAVIGATION_BODY.replace("Index\":1", "Index\":0")), 422, "A0402");
        }
        verifyNoInteractions(mcp);
        Map<String, Object> arguments = Map.of("lon", "112.9941", "lat", "28.2172");
        when(mcp.call("maps_schema_navi", arguments)).thenReturn(NAVIGATION_URL);
        success(NAVIGATION, NAVIGATION_BODY, NAVIGATION_URL);
        verify(mcp).call("maps_schema_navi", arguments);
    }

    /**
     * 未登录、未授权、不属于当前账号、版本陈旧和超过限额的请求均不得触达高德。
     *
     * @throws Exception 请求验证失败时抛出
     */
    @Test
    void checksIdentityConsentOwnershipRevisionAndRateLimit() throws Exception {
        when(accounts.identity(null, false)).thenThrow(new VisitorException(401, "登录已失效，请重新登录"));
        failure(post(PERSONAL).content(IMPORT_BODY), 401, "A0230");
        failure(post(NAVIGATION).content(NAVIGATION_BODY), 401, "A0230");
        failure(post(PERSONAL).header("Authorization", TOKEN).content(IMPORT_BODY.replace("true", "false")),
                403, "A0301");
        failure(post(NAVIGATION).header("Authorization", TOKEN)
                .content(NAVIGATION_BODY.replace("\"aiConsent\":true,", "")), 403, "A0301");
        failure(post(PERSONAL).header("Authorization", TOKEN).content(IMPORT_BODY.replace("saved", "other")),
                400, "A0400");
        failure(post(NAVIGATION).header("Authorization", TOKEN).content(NAVIGATION_BODY.replace(":3", ":2")),
                409, "A0500");
        doThrow(new VisitorException(429, "操作频繁，请稍后重试")).when(limiter).check("trip-map:41");
        failure(post(NAVIGATION).header("Authorization", TOKEN).content(NAVIGATION_BODY), 429, "A0502");
        verifyNoInteractions(mcp);
    }

    /**
     * 拒绝任意坐标或链接、隐式类型转换以及不适用于当前入口的索引。
     *
     * @throws Exception 请求验证失败时抛出
     */
    @Test
    void rejectsInjectedFieldsAndWrongIndices() throws Exception {
        for (String body : List.of(IMPORT_BODY, NAVIGATION_BODY.replace("Index\":1", "Index\":2"),
                NAVIGATION_BODY.replace("Index\":1", "Index\":0.5"),
                NAVIGATION_BODY.replace("true", "\"true\""),
                NAVIGATION_BODY.replace("}", ",\"lon\":112.9941}"),
                NAVIGATION_BODY.replace("}", ",\"url\":\"amapuri://navi\"}"))) {
            failure(post(NAVIGATION).header("Authorization", TOKEN).content(body), 400, "A0400");
        }
        failure(post(PERSONAL).header("Authorization", TOKEN).content(NAVIGATION_BODY), 400, "A0400");
        verifyNoInteractions(mcp);
    }

    /**
     * 只有严格匹配官方链接且目标与行程一致时才允许唤端，不透传工具的任意文本。
     *
     * @throws Exception 请求验证失败时抛出
     */
    @Test
    void refusesDifferentTargetsExtraParametersAndRedirects() throws Exception {
        for (String value : List.of("https://example.invalid", PERSONAL_URL + "&extra=1",
                PERSONAL_URL.replace("mcp_", "other_"), NAVIGATION_URL)) {
            when(mcp.call(eq("maps_schema_personal_map"), anyMap())).thenReturn(value);
            failure(post(PERSONAL).header("Authorization", TOKEN).content(IMPORT_BODY), 502, "C0001");
        }
        for (String value : List.of(NAVIGATION_URL.replace("112.9941", "112.9942"), NAVIGATION_URL + "&dev=1",
                NAVIGATION_URL.replace("amap_mcp", "other"), NAVIGATION_URL + "#fragment")) {
            when(mcp.call(eq("maps_schema_navi"), anyMap())).thenReturn(value);
            failure(post(NAVIGATION).header("Authorization", TOKEN).content(NAVIGATION_BODY), 502, "C0001");
        }
    }

    /**
     * 上游超时不重试；即便高德成功，等待期间工作区已更新也不交付旧链接。
     *
     * @throws Exception 请求验证失败时抛出
     */
    @Test
    void propagatesTimeoutAndRechecksTheSessionBeforeDelivery() throws Exception {
        when(mcp.call(eq("maps_schema_personal_map"), anyMap()))
                .thenThrow(new VisitorException(504, "高德地图请求超时"));
        failure(post(PERSONAL).header("Authorization", TOKEN).content(IMPORT_BODY), 504, "B0100");
        verify(mcp).call(eq("maps_schema_personal_map"), anyMap());

        when(accounts.identity(TOKEN, false)).thenReturn(principal, principal.toBuilder().version(10).build());
        when(mcp.call(eq("maps_schema_navi"), anyMap())).thenReturn(NAVIGATION_URL);
        failure(post(NAVIGATION).header("Authorization", TOKEN).content(NAVIGATION_BODY), 409, "A0500");
    }

}
