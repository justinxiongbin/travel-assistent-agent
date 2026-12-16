package com.yq.travel.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yq.travel.api.common.ApiTraceFilter;
import com.yq.travel.api.model.PreviewRequest;
import com.yq.travel.api.model.PreviewResult;
import com.yq.travel.api.model.WorkspaceCommand;
import com.yq.travel.api.service.visitor.VisitorApplicationService;
import com.yq.travel.entity.dto.visitor.AuthSession;
import com.yq.travel.entity.dto.visitor.Card;
import com.yq.travel.entity.dto.visitor.Principal;
import com.yq.travel.entity.dto.visitor.Trip;
import com.yq.travel.entity.dto.visitor.Workspace;
import com.yq.travel.framework.exception.VisitorException;
import com.yq.travel.service.visitor.VisitorAccountService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles({"test", "fixture"})
@SpringBootTest(classes = {ApiApplication.class, LocalProviders.class}, properties = {
        "TRAVEL_ASSISTANT_AMAP_WEB_KEY=",
        "TRAVEL_ASSISTANT_VISITOR_AI_ENABLED=true",
        "travel.agent.model-log.details=true",
        "spring.datasource.url=jdbc:h2:mem:flows;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "TRAVEL_ASSISTANT_QDRANT_ENABLED=false",
        "TRAVEL_ASSISTANT_AI_MODEL=none",
        "TRAVEL_ASSISTANT_AI_EMBEDDING_PROVIDER=none",
        "TRAVEL_ASSISTANT_MCP_URL=http://127.0.0.1:1/mcp"
})
class ApiFlowTest {

    private static final String STATIC_MAP = "/api/v1/map/static?longitude=121&latitude=31&zoom=12&width=500&height=300";

    private static final String REGISTER = "/api/v1/auth/register";

    private static final String NICKNAME = "小满爱远行";

    @Autowired
    private VisitorApplicationService visitorApplicationService;

    @Autowired
    private VisitorAccountService visitorAccountService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private LocalProviders localProviders;

    @Autowired
    private WebApplicationContext context;

    private final String username = UUID.randomUUID().toString();

    private final String password = UUID.randomUUID().toString();

    private String authorization;

    private MockMvc mockMvc;

    /**
     * 每项测试经 JSON 注册接口创建独立的 H2 测试账号。
     *
     * @throws Exception 注册或解析登录资料失败时抛出
     */
    @BeforeEach
    void register() throws Exception {
        // 手工搭建 MockMvc 时显式加入生产过滤器，确保成功、异常和 SSE 都带有追踪标识。
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean(ApiTraceFilter.class))
                .alwaysExpect(header().exists("X-Trace-Id"))
                .build();
        AuthSession session = authenticate(registration(username, password, NICKNAME), username);
        authorization = "Bearer " + session.token();
    }

    /**
     * 构造注册 JSON，null 表示不发送该字段。
     *
     * @param account 登录名
     * @param secret 口令
     * @param nickname 用户昵称
     * @return 可由 MockMvc 提交的单次注册请求
     * @throws IOException JSON 编码失败时抛出
     */
    private MockHttpServletRequestBuilder registration(
            String account,
            String secret,
            String nickname) throws IOException {
        Map<String, String> body = new HashMap<>();
        if (account != null) {
            body.put("username", account);
        }
        if (secret != null) {
            body.put("password", secret);
        }
        if (nickname != null) {
            body.put("nickname", nickname);
        }
        return post(REGISTER).contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(body));
    }

    /**
     * 共用注册与登录的会话契约，验证昵称及新账号的空头像。
     *
     * @param request 注册或登录请求
     * @param account 预期登录名
     * @return 接口签发的会话
     * @throws Exception 接口调用或响应解析失败时抛出
     */
    private AuthSession authenticate(RequestBuilder request, String account) throws Exception {
        MockHttpServletResponse response = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse();
        JsonNode data = successData(response);
        assertNoCredentials(data);
        assertEquals(2, data.size());
        assertEquals(4, data.path("user").size());
        AuthSession authSession = objectMapper.treeToValue(data, AuthSession.class);
        assertEquals(account, authSession.user().username());
        assertEquals(NICKNAME, authSession.user().nickname());
        assertFalse(authSession.token().isBlank());
        assertTrue(data.at("/user/avatar").isNull());
        return authSession;
    }

    /**
     * 检查成功与失败响应都不包含明文口令、密码字段或持久化哈希。
     *
     * @param result 已解析的响应数据
     */
    private void assertNoCredentials(JsonNode result) {
        String serialized = result.toString();
        assertFalse(serialized.contains(password));
        assertFalse(serialized.contains("\"password"));
        assertFalse(serialized.contains("pbkdf2-sha256"));
    }

    /**
     * 校验注册输入错误不签发任何会话，也不会回显口令。
     *
     * @param request 非法注册请求
     * @param expectedStatus 预期 HTTP 状态码
     * @throws Exception 请求执行或响应解析失败时抛出
     */
    private void assertRegistrationRejected(RequestBuilder request, int expectedStatus) throws Exception {
        MockHttpServletResponse response = mockMvc.perform(request)
                .andExpect(status().is(expectedStatus))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn()
                .getResponse();
        JsonNode body = objectMapper.readTree(response.getContentAsByteArray());
        assertEquals("A0400", body.path("code").textValue());
        assertFalse(body.path("msg").asText("").isBlank());
        assertTrue(body.path("data").isNull());
        assertNoCredentials(body);
    }

    private JsonNode resultData(JsonNode result, String code, String message) {
        assertTrue(result.isObject());
        assertEquals(3, result.size());
        assertEquals(code, result.path("code").textValue());
        assertEquals(message, result.path("msg").textValue());
        assertTrue(result.has("data"));
        return result.get("data");
    }

    private JsonNode successData(MockHttpServletResponse response) throws IOException {
        assertTrue(MediaType.APPLICATION_JSON.isCompatibleWith(MediaType.parseMediaType(response.getContentType())));
        return resultData(objectMapper.readTree(response.getContentAsByteArray()), "00000", "成功");
    }

    private ResultMatcher failedResult(String code, String message) {
        return mvcResult -> {
            content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON).match(mvcResult);
            JsonNode result = objectMapper.readTree(mvcResult.getResponse().getContentAsByteArray());
            assertTrue(resultData(result, code, message).isNull());
        };
    }

    private JsonNode eventResult(String event, String type) throws IOException {
        String[] lines = event.split("\n");
        assertEquals(2, lines.length);
        assertEquals("event: " + type, lines[0]);
        assertTrue(lines[1].startsWith("data: "));
        return objectMapper.readTree(lines[1].substring("data: ".length()));
    }

    private JsonNode eventData(String event, String type) throws IOException {
        return resultData(eventResult(event, type), "00000", "成功");
    }

    private long version() {
        return visitorApplicationService.load(authorization).version();
    }

    private Workspace data() {
        return visitorApplicationService.load(authorization).workspace();
    }

    private WorkspaceCommand command(
            String action,
            long version,
            Map<String, ?> fields) {
        Map<String, Object> body = new HashMap<>(fields);
        body.put("action", action);
        body.put("version", version);
        return objectMapper.convertValue(body, WorkspaceCommand.class);
    }

    private void apply(String action, Map<String, ?> fields) {
        visitorApplicationService.command(authorization, command(action, version(), fields));
    }

    private void ask(String question) {
        PreviewResult previewResult = visitorApplicationService.preview(
                authorization, new PreviewRequest(version(), question, false, true));
        apply("commit", Map.of("previewId", previewResult.previewId()));
    }

    /** 通过两轮对话生成尚未设置出发日期的长沙行程草稿。无入参、无返回值。 */
    private void planDraft() {
        ask("长沙玩三天，怎么安排行程？");
        assertTrue(data().chat().last().awaitingDetails());
        ask("两个人，总预算 2000 元。");
        assertEquals(1400, data().trip().total());
    }

    /**
     * 生成行程并通过工作区命令保存。
     *
     * @return 当前账号保存的行程标识
     */
    private String plan() {
        planDraft();
        apply("saveDraft", Map.of("name", "长沙三日游"));
        return data().trip().id();
    }

    /**
     * 在隔离的内存库中注册另一位用户，验证账号间的数据和模型上下文隔离。
     *
     * @return 独立账号的请求授权头
     */
    private String registerOtherAccount() {
        AuthSession session = RegistrationFixtures.register(visitorAccountService);
        return "Bearer " + session.token();
    }

    /**
     * 使用合法业务参数检查受保护入口，保证精确 FAQ、图片和 SSE 也必须先鉴权。
     *
     * @param bearer 待拒绝的历史令牌或已注销令牌，null 表示不发送授权头
     * @throws Exception 构造请求或执行接口断言失败时抛出
     */
    private void assertLoginRequired(String bearer) throws Exception {
        byte[] question = objectMapper.writeValueAsBytes(new PreviewRequest(0L, "要不要预约？", false, false));
        byte[] update = objectMapper.writeValueAsBytes(Map.of("action", "memory", "enabled", true, "version", 0));
        List<MockHttpServletRequestBuilder> requests = List.of(
                get("/api/v1/workspace"),
                post("/api/v1/workspace/command").contentType(MediaType.APPLICATION_JSON).content(update),
                post("/api/v1/chat/preview").contentType(MediaType.APPLICATION_JSON).content(question),
                post("/api/v1/chat/stream").accept(MediaType.TEXT_EVENT_STREAM)
                        .contentType(MediaType.APPLICATION_JSON).content(question),
                get(STATIC_MAP).accept(MediaType.IMAGE_PNG));
        for (MockHttpServletRequestBuilder request : requests) {
            if (bearer != null) {
                request.header("Authorization", bearer);
            }
            // 未授权时不能先打开 SSE、输出地图图片或执行工作区变更。
            mockMvc.perform(request)
                    .andExpect(status().isUnauthorized())
                    .andExpect(failedResult("A0230", "登录已失效，请重新登录"));
        }
    }

    /**
     * 退役的游客入口不能注册账号或签发新会话；缺少令牌时全部业务入口拒绝访问。
     *
     * @throws Exception 接口检查失败时抛出
     */
    @Test
    void removedGuestEndpointCannotGrantAccess() throws Exception {
        Long accounts = jdbcTemplate.queryForObject("select count(*) from travel_user", Long.class);
        Long sessions = jdbcTemplate.queryForObject("select count(*) from travel_user_session", Long.class);
        mockMvc.perform(post("/api/v1/auth/guest")).andExpect(status().isNotFound());
        assertEquals(accounts, jdbcTemplate.queryForObject("select count(*) from travel_user", Long.class));
        assertEquals(sessions, jdbcTemplate.queryForObject("select count(*) from travel_user_session", Long.class));
        assertLoginRequired(null);
    }

    /**
     * 还原仍有未到期会话的历史游客记录，确认旧令牌不能继续使用业务功能。
     *
     * @throws Exception 接口检查失败时抛出
     */
    @Test
    void rejectsUnexpiredLegacyGuestSessions() throws Exception {
        Principal principal = visitorAccountService.identity(authorization, false);
        // 仅变更账号标记，保留原有令牌、会话版本和启用状态，以排除令牌本身失效的干扰。
        assertEquals(1, jdbcTemplate.update("update travel_user set username=? where id=?",
                "guest_" + UUID.randomUUID(), principal.id()));
        assertLoginRequired(authorization);
    }

    /**
     * 注册资料必须一次提交完整，非法请求不能留下半成品账号或会话。
     *
     * @throws Exception 提交表单或验证错误响应失败时抛出
     */
    @Test
    void registrationRequiresOnlyUsernamePasswordAndNicknameAsJson() throws Exception {
        String account = UUID.randomUUID().toString();
        Long sessions = jdbcTemplate.queryForObject("select count(*) from travel_user_session", Long.class);
        assertRegistrationRejected(post(REGISTER).contentType(MediaType.MULTIPART_FORM_DATA), 415);
        List<MockHttpServletRequestBuilder> invalid = List.of(
                registration(null, password, NICKNAME),
                registration(account, null, NICKNAME),
                registration(account, password, null),
                registration("  ", password, NICKNAME),
                registration("旅".repeat(65), password, NICKNAME),
                registration(account, password, "  "),
                registration(account, password, "旅".repeat(65)),
                registration(account, password, "旅行\n者"),
                registration(account, "1234567", NICKNAME),
                registration(account, " ".repeat(8), NICKNAME),
                registration(account, "p".repeat(129), NICKNAME));
        for (MockHttpServletRequestBuilder request : invalid) {
            // 无效表单共用一个独立测试来源，避免其他用例的正常注册占用本组限额。
            request.with(input -> {
                input.setRemoteAddr("127.0.0.2");
                return input;
            });
            assertRegistrationRejected(request, 400);
        }
        assertEquals(0, jdbcTemplate.queryForObject(
                "select count(*) from travel_user where username=?", Integer.class, account));
        assertEquals(sessions, jdbcTemplate.queryForObject("select count(*) from travel_user_session", Long.class));

        // 同一用户名补齐昵称即可使用 JSON 注册，无需选择或上传头像。
        authenticate(registration(account, password, NICKNAME), account);
    }

    /**
     * 登录不等同于同意联网，地图鉴权通过后仍需校验参数和服务配置。
     *
     * @throws Exception 接口检查失败时抛出
     */
    @Test
    void registeredAccountStillNeedsConsentAndValidMapParameters() throws Exception {
        assertTrue(visitorApplicationService.load(authorization).workspace().trips().isEmpty());
        assertEquals(403, assertThrows(VisitorException.class, () -> visitorApplicationService.preview(
                authorization, new PreviewRequest(0L, "给我规划路线", false, false))).status());
        mockMvc.perform(get(STATIC_MAP).header("Authorization", authorization).accept(MediaType.IMAGE_PNG))
                .andExpect(status().isServiceUnavailable())
                .andExpect(failedResult("B0001", "高德地图服务尚未配置"));
        mockMvc.perform(get("/api/v1/map/static").header("Authorization", authorization))
                .andExpect(status().isBadRequest())
                .andExpect(failedResult("A0400", "请核对填写内容或重新选择记录"));
        mockMvc.perform(get(STATIC_MAP.replace("zoom=12", "zoom=abc")).header("Authorization", authorization))
                .andExpect(status().isBadRequest())
                .andExpect(failedResult("A0400", "请核对填写内容或重新选择记录"));
        mockMvc.perform(get(STATIC_MAP.replace("zoom=12", "zoom=99")).header("Authorization", authorization))
                .andExpect(status().isBadRequest())
                .andExpect(failedResult("A0400", "地图范围无效"));
    }

    @Test
    void saveTripWithoutAnyCityOrGuideCatalog() {
        ask("两个人去大理玩五天，预算5000元");
        assertEquals("大理", data().trip().destination());
        apply("saveDraft", Map.of("name", "大理五日游"));
        Trip saved = data().trips().get(0);
        assertEquals("大理", jdbcTemplate.queryForObject("select destination_name from travel_trip where public_id=?",
                String.class, saved.id()));
        assertEquals(5, saved.dayCount());
        assertEquals(5000, saved.budget());
    }

    @Test
    void authenticatedIsolationAndRevocation() throws Exception {
        Principal principal = visitorAccountService.identity(authorization, false);
        assertEquals(409, assertThrows(VisitorException.class,
                () -> visitorAccountService.register(username.toUpperCase(), password, NICKNAME)).status());
        byte[] invalidLogin = objectMapper.writeValueAsBytes(Map.of("username", username, "password", password + "x"));
        byte[] credentials = objectMapper.writeValueAsBytes(Map.of("username", username, "password", password));
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidLogin))
                .andExpect(status().isUnauthorized())
                .andExpect(failedResult("A0210", "账号或密码不正确"));
        mockMvc.perform(registration(username, password, NICKNAME))
                .andExpect(status().isConflict())
                .andExpect(failedResult("A0100", "该账号已注册，请直接登录"));
        String other = registerOtherAccount();
        assertEquals(0, visitorApplicationService.load(other).version());
        String id = plan();
        assertEquals(400, assertThrows(VisitorException.class, () ->
                visitorApplicationService.command(other, command("deleteTrip", 0, Map.of("id", id)))).status());
        jdbcTemplate.update("update travel_user set session_epoch=session_epoch+1, status=1 where id=?",
                principal.id());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credentials))
                .andExpect(status().isForbidden())
                .andExpect(failedResult("A0202", "账号已停用"));
        jdbcTemplate.update("update travel_user set status=0 where id=?", principal.id());
        assertEquals(401, assertThrows(VisitorException.class, this::data).status());
        // 登录时昵称必须取自原注册记录，不能由登录请求替换。
        AuthSession loggedIn = authenticate(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON).content(credentials), username);
        String again = "Bearer " + loggedIn.token();
        assertTrue(visitorApplicationService.load(again).version() > 0);
        MockHttpServletResponse logout = mockMvc.perform(post("/api/v1/auth/logout").header("Authorization", again))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse();
        assertTrue(successData(logout).isNull());
        assertEquals(401, assertThrows(VisitorException.class, () -> visitorApplicationService.load(again)).status());
        assertLoginRequired(again);
    }

    @Test
    void workspaceAndPreviewUseTheSameResultContract() throws Exception {
        MockHttpServletResponse workspace = mockMvc.perform(get("/api/v1/workspace")
                        .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse();
        JsonNode snapshot = successData(workspace);
        assertNoCredentials(snapshot);
        assertEquals(username, snapshot.at("/user/username").textValue());
        assertEquals(NICKNAME, snapshot.at("/user/nickname").textValue());
        assertTrue(snapshot.at("/user/avatar").isNull());
        assertEquals(0, snapshot.path("version").asLong(-1));
        assertTrue(snapshot.at("/workspace/chats").isArray());

        PreviewRequest previewRequest = new PreviewRequest(0L, "要不要预约？", false, false);
        MockHttpServletResponse response = mockMvc.perform(post("/api/v1/chat/preview")
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(previewRequest)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse();
        PreviewResult previewResult = objectMapper.treeToValue(successData(response), PreviewResult.class);
        assertFalse(previewResult.previewId().isBlank());
        assertEquals("建议先看官方预约公告。", previewResult.reply().text());
        assertEquals(0, version());

        byte[] commit = objectMapper.writeValueAsBytes(Map.of(
                "action", "commit", "version", 0, "previewId", previewResult.previewId()));
        MockHttpServletResponse command = mockMvc.perform(post("/api/v1/workspace/command")
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commit))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse();
        JsonNode updated = successData(command);
        assertEquals(1, updated.path("version").asLong(-1));
        assertEquals(1, updated.at("/workspace/chats").size());
        // 提交后旧版请求已失效。即使能精确命中 FAQ，两个入口也必须在首帧前返回相同的 JSON 错误。
        for (MockHttpServletRequestBuilder request : List.of(
                post("/api/v1/chat/preview"),
                post("/api/v1/chat/stream").accept(MediaType.TEXT_EVENT_STREAM))) {
            mockMvc.perform(request.header("Authorization", authorization)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsBytes(previewRequest)))
                    .andExpect(status().isConflict())
                    .andExpect(failedResult("A0500", "记录已更新，请刷新后再试"));
        }
        mockMvc.perform(post("/api/v1/workspace/command")
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commit))
                .andExpect(status().isConflict())
                .andExpect(failedResult("A0500", "记录已更新，请刷新后再试"));
    }

    /** 预览只能提交一次；关闭记忆后，下一轮也不能通过历史指令重新带入已停用的偏好。 */
    @Test
    void previewDoesNotWriteAndCannotBeReplayed() throws Exception {
        PreviewResult pending = visitorApplicationService.preview(
                authorization, new PreviewRequest(version(), "要不要预约？", false, false));
        assertTrue(data().chats().isEmpty());
        assertEquals("建议先看官方预约公告。", pending.reply().text());
        Map<String, String> params = Map.of("previewId", pending.previewId());
        apply("commit", params);
        assertEquals(409, assertThrows(VisitorException.class, () -> apply("commit", params)).status());
        assertEquals(1, data().chat().turns().size());
        apply("preferences", Map.of("preferences", List.of("清淡", "清淡")));
        apply("memory", Map.of("enabled", true));
        PreviewResult preference = visitorApplicationService.preview(
                authorization, new PreviewRequest(version(), "请记住我不喜欢早起", false, true));
        assertEquals(List.of("清淡"), data().preferences());
        assertFalse(preference.reply().text().contains("已记住"));
        apply("commit", Map.of("previewId", preference.previewId()));
        assertEquals(List.of("清淡", "不喜欢早起"), data().preferences());
        apply("memory", Map.of("enabled", false));
        assertEquals(2, data().preferences().size());
        List<JsonNode> requests = new CopyOnWriteArrayList<>();
        try (AutoCloseable ignored = localProviders.observeModel(requests::add)) {
            visitorApplicationService.preview(authorization,
                    new PreviewRequest(version(), "闲聊：如何放松？", false, true));
        }
        assertEquals(1, requests.size());
        String messages = requests.get(0).path("messages").toString();
        assertFalse(messages.contains("不喜欢早起"));
        assertFalse(messages.contains("清淡"));
    }

    private int total(long key) {
        return jdbcTemplate.queryForObject("""
                select sum(unit_price*quantity*coalesce(period_count,1))
                from travel_trip_cost where trip_id=? and cost_basis in(1,2)
                """, Integer.class, key);
    }

    @Test
    void datesFeesRouteAndConfirmationAreAtomic() throws Exception {
        String id = plan();
        long key = jdbcTemplate.queryForObject("select id from travel_trip where public_id=?", Long.class, id);
        assertEquals(1400, total(key));
        assertNull(data().trip().start());
        apply("reschedule", Map.of("id", id, "startDate", "2099-12-31"));
        assertEquals("2100-01-02", data().trip().end().toString());
        String route = """
                {"version":%d,"action":"updateRoute","id":"%s","stay":"五一广场","origin":"长沙站","returnPoint":null}
                """.formatted(version(), id);
        mockMvc.perform(post("/api/v1/workspace/command")
                        .header("Authorization", authorization)
                        .contentType("application/json")
                        .content(route))
                .andExpect(status().isOk());
        assertEquals("长沙站", data().trip().origin());
        assertNull(data().trip().returnPoint());
        assertEquals(1400, total(key));
        ask("如果下雨就换成室内");
        assertTrue(data().trip().visits().get(3).name().startsWith("历史街区"));
        ask("第二天下午换成室内");
        apply("decide", Map.of("accept", false));
        assertEquals(1400, total(key));
        ask("第二天下午换成室内");
        WorkspaceCommand accept = command("decide", version(), Map.of("accept", true));
        visitorApplicationService.command(authorization, accept);
        assertEquals(409, assertThrows(VisitorException.class,
                () -> visitorApplicationService.command(authorization, accept)).status());
        assertEquals(1440, total(key));
        assertTrue(data().trip().visits().get(3).name().startsWith("室内展馆"));
        assertEquals(680, data().trip().visits().get(3).meters());
        assertEquals(560, data().trip().remaining());
        apply("deleteTrip", Map.of("id", id));
        assertNull(data().trip());
        assertFalse(data().chats().isEmpty());
    }

    @Test
    void eventStreamIsPreviewOnly() throws Exception {
        String body = objectMapper.writeValueAsString(new PreviewRequest(0L, "闲聊：旅途中如何休息？", false, true));
        String events = mockMvc.perform(post("/api/v1/chat/stream")
                        .header("Authorization", authorization)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        assertTrue(events.contains("event: status"));
        assertEquals(2, events.split("event: delta", -1).length - 1, events);
        assertTrue(events.contains("途中注意休息。"));
        assertFalse(events.contains("不应展示的内部推理"));
        assertTrue(events.contains("event: reply"));
        assertTrue(events.contains("previewId"));
        String[] frames = events.split("\n\n");
        assertEquals(5, frames.length);
        assertEquals("正在查找旅行资料", eventData(frames[0], "status").path("message").textValue());
        assertEquals("正在理解出行要求", eventData(frames[1], "status").path("message").textValue());
        assertEquals("途中", eventData(frames[2], "delta").path("text").textValue());
        assertEquals("注意休息。", eventData(frames[3], "delta").path("text").textValue());
        PreviewResult previewResult = objectMapper.treeToValue(eventData(frames[4], "reply"), PreviewResult.class);
        assertFalse(previewResult.previewId().isBlank());
        assertEquals("途中注意休息。", previewResult.reply().text());
        assertTrue(data().chats().isEmpty());
    }

    /**
     * 验证回环模型调用攻略工具、读取结果并流式总结，核对实际请求、日志和 SSE 预览。
     *
     * @param output 本次测试的控制台输出
     */
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void guideToolRoundTripReturnsVerifiedSourceWithoutSharingState(CapturedOutput output) throws Exception {
        // 模拟已有头像的历史账号，仍须保证旧头像不会随请求发给模型。
        byte[] legacyImage = UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8);
        String avatar = Base64.getEncoder().encodeToString(legacyImage);
        assertEquals(1, jdbcTemplate.update("update travel_user set avatar=? where username=?", legacyImage, username));
        assertEquals(avatar, visitorAccountService.identity(authorization, false).profile().avatar());
        String question = "长沙的展馆攻略有哪些？";
        byte[] body = objectMapper.writeValueAsBytes(new PreviewRequest(0L, question, false, true));
        List<JsonNode> requests = new CopyOnWriteArrayList<>();
        String events;
        try (AutoCloseable ignored = localProviders.observeModel(requests::add)) {
            events = mockMvc.perform(post("/api/v1/chat/stream")
                            .header("Authorization", authorization)
                            .accept(MediaType.TEXT_EVENT_STREAM)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                    .andReturn()
                    .getResponse()
                    .getContentAsString(StandardCharsets.UTF_8);
        }

        // 检查模型真正收到的请求，而不是只检查 Java 方法上的注解或工具注册表。
        assertEquals(2, requests.size(), events);
        for (JsonNode request : requests) {
            assertVisitorTools(request);
            assertTrue(request.path("stream").asBoolean());
            assertFalse(request.toString().contains(username));
            assertFalse(request.toString().contains(password));
            assertFalse(request.toString().contains(NICKNAME));
            assertFalse(request.toString().contains(avatar));
            assertFalse(request.toString().contains(authorization));
        }
        JsonNode first = requests.get(0).path("messages");
        assertEquals("user", first.path(first.size() - 1).path("role").asText());
        JsonNode input = objectMapper.readTree(first.path(first.size() - 1).path("content").asText());
        assertEquals(question, input.path("question").asText());
        assertFalse(first.toString().contains("展馆0"));

        // 第二次请求必须复述合并后的参数，并将工具的实际结果绑定在同一个调用 ID 上。
        JsonNode messages = requests.get(1).path("messages");
        JsonNode assistant = messages.path(messages.size() - 2);
        JsonNode tool = messages.path(messages.size() - 1);
        assertEquals("assistant", assistant.path("role").asText());
        assertEquals(1, assistant.path("tool_calls").size());
        JsonNode call = assistant.at("/tool_calls/0");
        assertEquals("function", call.path("type").asText());
        assertEquals("searchGuide", call.at("/function/name").asText());
        assertEquals(objectMapper.valueToTree(Map.of("city", "长沙", "keyword", "展馆")),
                objectMapper.readTree(call.at("/function/arguments").asText()));
        String callId = call.path("id").asText();
        assertTrue(callId.startsWith("call_"));
        assertEquals("tool", tool.path("role").asText());
        assertEquals(callId, tool.path("tool_call_id").asText());
        assertTrue(tool.path("content").asText().contains("展馆0 · 文化街"));
        assertTrue(tool.path("content").asText().contains("高德地图 · 长沙"));

        // 这里走高德地点兜底，不是知识库命中。流式参数和正文都应在合并后各记录一次。
        String logs = output.getAll();
        List<String> rounds = assertModelRounds(logs, "识别用户意图", "带高德地点结果");
        String trace = rounds.get(0).split("traceId=", 2)[1].split("]", 2)[0];
        assertTrue(trace.matches("[0-9a-f]{32}"));
        assertTrue(rounds.stream().allMatch(line -> line.contains("traceId=" + trace)));
        assertTrue(rounds.get(0).contains(question));
        assertTrue(rounds.get(1).contains("searchGuide"));
        assertTrue(rounds.get(1).contains("长沙") && rounds.get(1).contains("展馆"));
        assertTrue(rounds.get(2).contains("展馆0 · 文化街"));
        assertTrue(rounds.get(3).contains("可以去展馆0。"));
        assertFalse(logs.contains("不应展示的内部推理"));
        assertFalse(logs.contains("test-only"));
        assertFalse(logs.contains(password));
        assertFalse(logs.contains(authorization.substring("Bearer ".length())));
        assertFalse(logs.contains(avatar));

        // 推理片段、工具参数、调用标识都不是用户正文；来源由服务端提供，预览不自动写入。
        assertFalse(events.contains("不应展示的内部推理"));
        assertFalse(events.contains("searchGuide"));
        assertFalse(events.contains("tool_calls"));
        assertFalse(events.contains(callId));
        String[] frames = events.split("\n\n");
        StringBuilder visibleText = new StringBuilder();
        for (String frame : frames) {
            if (frame.startsWith("event: delta\n")) {
                visibleText.append(eventData(frame, "delta").path("text").textValue());
            }
        }
        PreviewResult result = objectMapper.treeToValue(
                eventData(frames[frames.length - 1], "reply"), PreviewResult.class);
        assertFalse(result.previewId().isBlank());
        assertEquals(Card.SOURCE, result.reply().card());
        assertEquals("可以去展馆0。", result.reply().text());
        assertEquals(result.reply().text(), visibleText.toString());
        assertTrue(result.reply().source().contains("高德地图 · 长沙"));
        assertTrue(result.reply().source().contains("展馆0 · 文化街"));
        assertEquals(0, version());
        assertTrue(data().chats().isEmpty());

        // 切换到另一注册账号，确认相同模型客户端不会带出前一位用户的消息或工具结果。
        String other = registerOtherAccount();
        requests.clear();
        try (AutoCloseable ignored = localProviders.observeModel(requests::add)) {
            PreviewResult next = visitorApplicationService.preview(
                    other, new PreviewRequest(0L, "闲聊：旅途中如何休息？", false, true));
            assertEquals("途中注意休息。", next.reply().text());
            assertNull(next.reply().source());
        }
        assertEquals(1, requests.size());
        assertVisitorTools(requests.get(0));
        String nextMessages = requests.get(0).path("messages").toString();
        assertFalse(nextMessages.contains(question));
        assertFalse(nextMessages.contains("展馆0"));
        assertFalse(nextMessages.contains(callId));
        List<String> nextRounds = assertModelRounds(output.getAll().substring(logs.length()), "识别用户意图");
        assertTrue(nextRounds.get(1).contains("途中注意休息。"));
        assertFalse(nextRounds.get(0).contains("展馆0"));
    }

    /**
     * 每次实际调用仅有一对同编号、同用途的日志。
     *
     * @param logs 当前请求的日志输出
     * @param purposes 各次调用的预期用途
     * @return 按时间顺序排列的请求、回复日志行
     */
    private List<String> assertModelRounds(String logs, String... purposes) {
        List<String> lines = logs.lines()
                .filter(line -> line.contains("次调用模型【") || line.contains("次模型回复【"))
                .toList();
        assertEquals(purposes.length * 2, lines.size());
        for (int i = 0; i < purposes.length; i++) {
            String request = "第" + (i + 1) + "次调用模型【" + purposes[i] + "】";
            String response = "第" + (i + 1) + "次模型回复【" + purposes[i] + "】";
            assertTrue(lines.get(i * 2).contains(request), request);
            assertTrue(lines.get(i * 2 + 1).contains(response), response);
        }
        return lines;
    }

    /**
     * 验证仅暴露本地业务工具和已发现的三项天气工具，不授权导航、导入和原始高德工具。
     *
     * @param request Harness 发出的模型请求
     */
    private void assertVisitorTools(JsonNode request) {
        JsonNode tools = request.path("tools");
        assertTrue(tools.isArray());
        assertEquals(10, tools.size());
        Set<String> names = new HashSet<>();
        for (JsonNode tool : tools) {
            assertEquals("function", tool.path("type").asText());
            String name = tool.at("/function/name").asText();
            names.add(name);
            if (name.startsWith("getWeather")) {
                assertTrue(tool.at("/function/description").asText().contains("回环天气：" + name));
            }
            if ("getWeatherForecastRange".equals(name)) {
                assertTrue(tool.at("/function/parameters/properties").has("days"));
                assertTrue(tool.at("/function/parameters/properties").has("day"));
            }
        }
        assertEquals(Set.of("planTrip", "quoteBudget", "rememberPreference", "searchGuide",
                "getWeather", "getWeatherForecast", "getWeatherForecastRange",
                "placeDetail", "searchNearby", "queryTransit"), names);
    }

    /**
     * 验证模型持续请求工具时 Harness 会停止迭代。无入参、无返回值；
     * 通过回环模型请求、受控错误与原工作区快照断言第七次模型请求和预览提交都未发生。
     */
    @Test
    void repeatedGuideCallsStopAtSixModelRequestsWithoutCommitting() throws Exception {
        Workspace before = data();
        PreviewRequest preview = new PreviewRequest(0L, LocalProviders.LOOP_QUESTION, false, true);
        List<JsonNode> requests = new CopyOnWriteArrayList<>();
        try (AutoCloseable ignored = localProviders.observeModel(requests::add)) {
            mockMvc.perform(post("/api/v1/chat/preview")
                            .header("Authorization", authorization)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsBytes(preview)))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(failedResult("B0001", "旅行助手暂时繁忙，未能完成本次请求，请稍后重试。"));
        }

        // 跟踪实际 HTTP 轮次及不同的调用 ID，排除网络错误重试或单次失败造成的假阳性。
        assertEquals(6, requests.size());
        Set<String> callIds = new HashSet<>();
        for (int index = 1; index < requests.size(); index++) {
            JsonNode messages = requests.get(index).path("messages");
            JsonNode call = messages.path(messages.size() - 2).at("/tool_calls/0");
            JsonNode result = messages.path(messages.size() - 1);
            assertEquals("searchGuide", call.at("/function/name").asText());
            assertTrue(callIds.add(call.path("id").asText()));
            assertEquals("tool", result.path("role").asText());
            assertEquals(call.path("id").asText(), result.path("tool_call_id").asText());
            assertTrue(result.path("content").asText().contains("未查到可核对的资料"));
        }
        assertEquals(0, version());
        assertEquals(before, data());
    }

    /**
     * 从检索到行程预览跨两个工具；第三次请求仅执行结构化排序，不允许递归规划。
     *
     * @param output 本次测试的控制台输出
     */
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void harnessComposesGuideAndPlanWithoutGivingTheSorterAnyTools(CapturedOutput output) throws Exception {
        List<JsonNode> requests = new CopyOnWriteArrayList<>();
        PreviewResult result;
        try (AutoCloseable ignored = localProviders.observeModel(requests::add)) {
            result = visitorApplicationService.preview(authorization,
                    new PreviewRequest(0L, "查长沙古建攻略，再安排两个人的一日游", false, true));
        }

        assertEquals(3, requests.size());
        assertVisitorTools(requests.get(0));
        assertVisitorTools(requests.get(1));
        JsonNode history = requests.get(1).path("messages");
        assertEquals("searchGuide", history.path(history.size() - 2).at("/tool_calls/0/function/name").asText());
        assertEquals("tool", history.path(history.size() - 1).path("role").asText());
        assertTrue(history.path(history.size() - 1).path("content").asText().contains("古建0"));

        // 排序器只拥有已过滤的候选，没有修改偏好或继续调用外部工具的能力。
        JsonNode sort = requests.get(2);
        assertFalse(sort.hasNonNull("tools"));
        assertEquals("json_schema", sort.at("/response_format/type").asText());
        assertTrue(sort.at("/response_format/json_schema/schema/properties").has("stops"));
        // 子任务有独立的推理上限，但属于同一轮用户问答，日志序号不能从 1 重新开始。
        List<String> rounds = assertModelRounds(output.getAll(), "识别用户意图", "带高德地点结果", "行程结构化编排");
        assertTrue(rounds.get(3).contains("planTrip"));
        assertTrue(rounds.get(4).contains("requiredDays"));
        assertTrue(rounds.get(5).contains("stops"));
        assertEquals(Card.PLAN, result.reply().card());
        assertEquals("古建0", result.reply().trip().visits().get(0).name());
        assertEquals(0, version());
        assertTrue(data().chats().isEmpty());
    }

    /**
     * 验证模型选取只读工具，经回环官方 MCP 协议获得可信结果，不把本轮查询提交为行程。
     *
     * @throws Exception 回环模型调用观察器关闭失败
     */
    @Test
    void officialMapQueriesDeliverVerifiedContentWithoutChangingTheWorkspace() throws Exception {
        Map<String, String> questions = Map.of(
                "长沙省博物馆评分多少？", "4.8",
                "长沙省博物馆附近的湘菜馆", "湘菜0",
                "长沙省博物馆到市中心广场怎么坐公交？", "3路");
        for (var entry : questions.entrySet()) {
            List<JsonNode> requests = new CopyOnWriteArrayList<>();
            PreviewResult result;
            try (AutoCloseable ignored = localProviders.observeModel(requests::add)) {
                result = visitorApplicationService.preview(authorization,
                        new PreviewRequest(0L, entry.getKey(), false, true));
            }
            // 固定事实由服务端校验后直返，模型无需第二轮再读位置和路线。
            assertEquals(1, requests.size());
            assertEquals(Card.SOURCE, result.reply().card());
            assertTrue(result.reply().text().contains(entry.getValue()));
            assertTrue(result.reply().source().contains("高德"));
            assertFalse(result.reply().text().contains("112.99"));
        }
        assertEquals(0, version());
        assertTrue(data().trips().isEmpty());
    }

    /**
     * 以已登录会话发起流式天气询问，不提交预览。
     *
     * @param question 本轮天气问题
     * @return 服务端发出的全部 SSE 事件
     * @throws Exception 流式请求或测试数据序列化失败时抛出
     */
    private String weatherStream(String question) throws Exception {
        byte[] body = objectMapper.writeValueAsBytes(new PreviewRequest(version(), question, false, true));
        return mockMvc.perform(post("/api/v1/chat/stream")
                        .header("Authorization", authorization)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }

    /**
     * 五天后已在预报范围内，天气 MCP 返回工具错误时不能误报超范围或采用模型猜测。
     *
     * @throws Exception 流式请求或测试数据序列化失败时抛出
     */
    @Test
    void forecastFiveDaysAheadAttemptsWeatherLookupInStream() throws Exception {
        LocalDate target = LocalDate.now(ZoneId.of("Asia/Shanghai")).plusDays(5);
        List<JsonNode> calls = new CopyOnWriteArrayList<>();
        String events;
        try (AutoCloseable ignored = localProviders.respondWeather(calls::add, "")) {
            events = weatherStream("大理五天后的天气如何？");
        }
        assertEquals(1, calls.size(), events);
        assertEquals("getWeatherForecast", calls.get(0).path("name").asText());
        assertEquals(objectMapper.valueToTree(Map.of("city", "大理", "date", target.toString())),
                calls.get(0).path("arguments"));
        assertTrue(events.contains("正在查询大理天气"));
        assertTrue(events.contains("event: reply"));
        assertTrue(events.contains("暂时查不到大理" + target + "的预报"));
        assertFalse(events.contains("最早可在"));
        assertFalse(events.contains("晴天"));
        assertEquals(0, version());
    }

    /**
     * 验证超过预报范围的询问在本地完成，SSE 不能提示已联网或建议用户立即重试。
     *
     * @throws Exception 流式请求或测试数据序列化失败时抛出
     */
    @Test
    void outOfWindowWeatherExplainsWhenToCheckInStream() throws Exception {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        String events = weatherStream("大理十天后的天气如何？");
        assertTrue(events.contains("event: reply"));
        assertTrue(events.contains("大理" + today.plusDays(10)));
        assertTrue(events.contains("最早可在" + today.plusDays(1)));
        assertFalse(events.contains("正在查询大理天气"));
        assertFalse(events.contains("稍后再试"));
        assertEquals(0, version());
    }

    /**
     * MCP 不可用时，直接交付工具给出的安全提示，不让模型二次猜测天气。
     *
     * @param output 本次测试的控制台输出
     * @throws Exception 流式请求或模型观察器关闭失败时抛出
     */
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void unavailableWeatherReturnsDirectlyInStream(CapturedOutput output) throws Exception {
        List<JsonNode> requests = new CopyOnWriteArrayList<>();
        List<JsonNode> calls = new CopyOnWriteArrayList<>();
        String events;
        try (AutoCloseable ignored = localProviders.observeModel(requests::add);
             AutoCloseable observed = localProviders.respondWeather(calls::add, "")) {
            events = weatherStream("长沙天气如何？");
        }
        assertEquals(1, requests.size());
        assertEquals(1, calls.size(), events);
        assertEquals("getWeather", calls.get(0).path("name").asText());
        List<String> rounds = assertModelRounds(output.getAll(), "识别用户意图");
        assertTrue(rounds.get(1).contains("getWeather") && rounds.get(1).contains("长沙"));
        assertFalse(rounds.get(1).contains("暂时查不到"));
        assertTrue(output.getAll().contains("工具直接返回（未再次调用模型）"));
        assertEquals(objectMapper.valueToTree(Map.of("city", "长沙")), calls.get(0).path("arguments"));
        assertTrue(events.contains("暂时查不到长沙当前天气"));
        assertTrue(events.contains("event: reply"));
        assertEquals(0, version());
    }

    /**
     * 日期待定的行程追问最近七天天气，真实 Harness 只需一轮模型决策和一次批量查询。
     *
     * @throws Exception 流式请求、观察器关闭或预览解析失败时抛出
     */
    @Test
    void sevenDayWeatherReturnsAllDatesInOneModelCall() throws Exception {
        planDraft();
        Workspace before = data();
        assertNull(before.trip().startDate());
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
        LocalDate today = now.toLocalDate();
        String fetchedAt = now.format(DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss"));

        // 只在 HTTP 服务端提供公报，客户端及工具注册全部走生产链路。
        List<String> skies = List.of("晴", "多云", "阴", "小雨", "阵雨", "小雪", "雨夹雪");
        List<Map<String, Object>> daily = new ArrayList<>();
        for (int index = 0; index < skies.size(); index++) {
            String sky = skies.get(index);
            boolean rainy = sky.contains("雨");
            daily.add(Map.of("city", "长沙", "date", today.plusDays(index).toString(), "description", sky,
                    "reportedAt", fetchedAt, "source", "和风天气 · 预报", "simulated", false,
                    "forecast", rainy ? "RAIN" : "NO_RAIN", "rainy", rainy));
        }
        String report = objectMapper.writeValueAsString(Map.of("daily", daily));
        List<JsonNode> calls = new CopyOnWriteArrayList<>();
        List<JsonNode> requests = new CopyOnWriteArrayList<>();
        String events;
        try (AutoCloseable ignored = localProviders.observeModel(requests::add);
             AutoCloseable observed = localProviders.respondWeather(calls::add, report)) {
            events = weatherStream("查一下最近7天的天气情况看看");
        }

        // 既不能按天向模型追问，也不能退化为七次远程单日查询。
        assertEquals(1, requests.size(), events);
        assertVisitorTools(requests.get(0));
        assertEquals(1, calls.size(), events);
        assertEquals("getWeatherForecastRange", calls.get(0).path("name").asText());
        assertEquals(1, calls.get(0).path("_meta").size());
        assertFalse(calls.get(0).at("/_meta/traceId").asText().isBlank());
        assertEquals(objectMapper.valueToTree(Map.of("city", "长沙", "date", today.toString(), "days", 7)),
                calls.get(0).path("arguments"));
        assertFalse(events.contains("event: error"));
        String[] frames = events.split("\n\n");
        PreviewResult result = objectMapper.treeToValue(
                eventData(frames[frames.length - 1], "reply"), PreviewResult.class);
        assertFalse(result.previewId().isBlank());
        assertEquals(Card.WEATHER, result.reply().card());
        assertTrue(result.reply().source().contains("和风天气 · 预报"));
        assertTrue(result.reply().source().contains(fetchedAt));
        String text = result.reply().text();
        int previous = -1;
        for (int index = 0; index < skies.size(); index++) {
            int position = text.indexOf(today.plusDays(index).toString(), previous + 1);
            assertTrue(position > previous, text);
            assertTrue(text.contains(skies.get(index)), text);
            previous = position;
        }
        assertEquals(before, data());
    }

    /** 验证费用工具直接返回服务端核算结果。无入参、无返回值，通过断言排除模型二次改写金额。 */
    @Test
    void budgetToolReturnsVerifiedTotalWithoutSecondModelCall() throws Exception {
        plan();
        long previousVersion = version();
        List<JsonNode> requests = new CopyOnWriteArrayList<>();
        PreviewResult result;
        try (AutoCloseable ignored = localProviders.observeModel(requests::add)) {
            result = visitorApplicationService.preview(
                    authorization, new PreviewRequest(previousVersion, "核算预算 2000 元", false, true));
        }
        assertEquals(1, requests.size());
        assertVisitorTools(requests.get(0));
        assertEquals(Card.BILL, result.reply().card());
        assertEquals(1400, result.reply().trip().total());
        assertTrue(result.reply().text().contains("1400"));
        assertTrue(result.reply().text().contains("600"));
        assertEquals(previousVersion, version());
    }

    @Test
    void streamFailuresUseJsonBeforeOpeningAndErrorEventsAfterOpening() throws Exception {
        byte[] body = objectMapper.writeValueAsBytes(new PreviewRequest(0L, "给我规划路线", false, false));
        mockMvc.perform(post("/api/v1/chat/stream")
                        .header("Authorization", authorization)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(failedResult("A0400", "请核对填写内容或重新选择记录"));

        String message = "请先确认联网规划和资料使用说明。";
        mockMvc.perform(post("/api/v1/chat/preview")
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(failedResult("A0301", message));
        String events = mockMvc.perform(post("/api/v1/chat/stream")
                        .header("Authorization", authorization)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        String[] frames = events.split("\n\n");
        assertEquals(2, frames.length);
        assertEquals("正在查找旅行资料", eventData(frames[0], "status").path("message").textValue());
        assertTrue(resultData(eventResult(frames[1], "error"), "A0301", message).isNull());
        assertTrue(data().chats().isEmpty());
        assertEquals(0, version());
    }

    @Test
    void oldOffersAndMissingInputsAreRejected() throws Exception {
        String id = plan();
        ask("第二天下午改成室内");
        apply("rename", Map.of("id", id, "name", "带家人去长沙"));
        assertEquals(409, assertThrows(VisitorException.class, () -> apply("decide", Map.of("accept", true))).status());
        assertEquals(400, assertThrows(VisitorException.class, () -> apply("reschedule", Map.of("id", id))).status());
        apply("reschedule", Map.of("id", id, "startDate", "2099-12-31"));
        String body = """
                {"version":%d,"action":"reschedule","id":"%s","startDate":null}
                """.formatted(version(), id);
        mockMvc.perform(post("/api/v1/workspace/command")
                        .header("Authorization", authorization)
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isOk());
        assertNull(data().trip().start());
        assertEquals(1400, data().trip().total());
    }

    @Test
    void storageFailureRollsBack() {
        String id = plan();
        long version = version();
        WorkspaceCommand rename = command("rename", version, Map.of("id", id, "name", "不应写入"));
        IllegalStateException failure = new IllegalStateException("rollback");
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> transactionTemplate.executeWithoutResult(tx -> {
                    visitorApplicationService.command(authorization, rename);
                    throw failure;
                })));
        assertEquals(version, version());
        assertEquals("长沙三日游", data().trip().name());
    }

    @Test
    void concurrentDevicesCannotOverwrite() throws Exception {
        long version = version();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> request = () -> {
                start.await();
                try {
                    visitorApplicationService.command(
                            authorization, command("memory", version, Map.of("enabled", true)));
                    return 200;
                } catch (VisitorException e) {
                    return e.status();
                }
            };
            Future<Integer> first = pool.submit(request);
            Future<Integer> second = pool.submit(request);
            start.countDown();
            assertEquals(List.of(200, 409), List.of(first.get(15, TimeUnit.SECONDS),
                    second.get(15, TimeUnit.SECONDS)).stream().sorted().toList());
        } finally {
            pool.shutdownNow();
        }
    }

}
