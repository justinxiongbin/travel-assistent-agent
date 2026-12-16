package com.yq.travel.api.common;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.HandlerMapping;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yq.travel.agent.planning.TravelEvents;
import com.yq.travel.api.controller.visitor.AssistantController;
import com.yq.travel.api.controller.visitor.MapController;
import com.yq.travel.api.controller.visitor.VisitorAuthController;
import com.yq.travel.api.controller.visitor.WorkspaceController;
import com.yq.travel.api.model.PreviewRequest;
import com.yq.travel.api.model.PreviewResult;
import com.yq.travel.api.model.StaticMapResult;
import com.yq.travel.api.model.WorkspaceSnapshot;
import com.yq.travel.api.security.SignInLimiter;
import com.yq.travel.api.service.visitor.StaticMapService;
import com.yq.travel.api.service.visitor.VisitorApplicationService;
import com.yq.travel.entity.dto.visitor.Reply;
import com.yq.travel.framework.exception.VisitorException;
import com.yq.travel.service.visitor.VisitorAccountService;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.servlet.http.HttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 独立验证过滤器和流式错误，不依赖数据库、设备或远程模型。 */
class ApiTraceFilterTest {

    private final ApiTraceFilter filter = new ApiTraceFilter();

    private final ObjectMapper json = new ObjectMapper();

    private final Logger logger = (Logger) LoggerFactory.getLogger("com.yq.travel.api");

    private final ListAppender<ILoggingEvent> logs = new ListAppender<>() {

        /**
         * 在线程上下文被恢复前冻结日志，确保断言读取的是实际写入时的标识。
         *
         * @param event 本次 API 调用产生的日志事件
         */
        @Override
        protected void append(ILoggingEvent event) {
            event.prepareForDeferredProcessing();
            super.append(event);
        }

    };

    private Map<String, String> originalContext;

    /** 保存测试线程原有上下文，仅收集 API 包产生的日志。 */
    @BeforeEach
    void capture() {
        originalContext = MDC.getCopyOfContextMap();
        MDC.clear();
        logs.start();
        logger.addAppender(logs);
    }

    /** 移除本次日志收集器并还原测试前的上下文。 */
    @AfterEach
    void restore() {
        logger.detachAppender(logs);
        logs.stop();
        MDC.clear();
        if (originalContext != null) {
            MDC.setContextMap(originalContext);
        }
    }

    /**
     * 使用真实过滤器、控制器切面及 MVC 参数绑定，只替换业务服务。
     *
     * @param controller 本轮验证的控制器
     * @param questionEnabled 是否记录脱敏问题摘要
     * @return 不启动网络监听的 MVC 测试入口
     */
    private MockMvc mvc(Object controller, boolean questionEnabled) {
        AspectJProxyFactory factory = new AspectJProxyFactory(controller);
        factory.setProxyTargetClass(true);
        factory.addAspect(new ApiRequestLogAspect(questionEnabled));
        Object proxy = factory.getProxy();
        return MockMvcBuilders.standaloneSetup(proxy)
                .setControllerAdvice(new VisitorExceptionHandler())
                .addFilters(filter)
                .build();
    }

    /**
     * 汇总测试收集到的 API 日志，拒绝用换行构造伪造日志行。
     *
     * @return 未添加额外换行的日志正文
     */
    private String messages() {
        String text = logs.list.stream().map(ILoggingEvent::getFormattedMessage).collect(Collectors.joining(" "));
        assertFalse(text.contains("\r"));
        assertFalse(text.contains("\n"));
        assertTrue(logs.list.stream().noneMatch(event -> event.getThrowableProxy() != null));
        return text;
    }

    /**
     * 检查格式化后的业务日志，不依赖运行机器速度或日志框架附加的时间戳。
     *
     * @param prefix 需要验证的固定中文阶段前缀
     */
    private void assertTimedLog(String prefix) {
        List<String> entries = logs.list.stream()
                .map(ILoggingEvent::getFormattedMessage)
                .filter(message -> message.startsWith(prefix))
                .toList();
        assertFalse(entries.isEmpty());
        assertTrue(entries.stream().allMatch(message -> message.matches(".*，耗时[0-9]+ms")));
    }

    /**
     * 真实反序列化流式请求，确认参数日志在业务执行前已出现，且不会拦截首帧刷新。
     *
     * @throws Exception 请求执行或事件编码失败时向测试框架报告
     */
    @Test
    void logsBoundSseArgumentsBeforeGenerationWithoutBufferingOutput() throws Exception {
        VisitorApplicationService service = mock(VisitorApplicationService.class);
        MockMvc mvc = mvc(new AssistantController(service, json, new SignInLimiter()), true);
        String authorization = "Bearer private-token";
        PreviewRequest body = new PreviewRequest(7L, "长沙玩两天", false, true);
        when(service.preview(eq(authorization), eq(body), any(TravelEvents.class))).thenAnswer(invocation -> {
            String text = messages();
            assertTrue(text.contains("方法=POST"));
            assertTrue(text.contains("路径=/api/v1/chat/stream"));
            assertTrue(text.contains("version=7"));
            assertTrue(text.contains("question=长沙玩两天"));
            assertTrue(text.contains("regenerate=false"));
            assertTrue(text.contains("aiConsent=true"));
            // 模拟身份校验通过后发出首帧，生成动作尚未结束时，已刷新到响应。
            ServletRequestAttributes attributes =
                    (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
            assertFalse(attributes.getResponse().isCommitted());
            invocation.getArgument(2, TravelEvents.class).status("正在查找旅行资料");
            assertTrue(attributes.getResponse().isCommitted());
            return new PreviewResult("private-preview", new Reply("收到"));
        });
        MockHttpServletResponse response = mvc.perform(post("/api/v1/chat/stream?key=private-key")
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .content(json.writeValueAsBytes(body)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse();
        assertTrue(response.getContentAsString().contains("event: reply"));
        assertEquals(1, logs.list.stream().filter(event -> event.getFormattedMessage().contains("游客请求开始")).count());
        assertTrue(messages().contains("游客请求开始，方法=POST，路径=/api/v1/chat/stream，入参={version=7, "
                + "questionLength=5, question=长沙玩两天, regenerate=false, aiConsent=true}"));
        assertTimedLog("问答 SSE 预览发送完成");
        assertTimedLog("游客请求结束");
        assertFalse(messages().contains("private-"));
    }

    /**
     * 测试问题日志的开关、敏感内容清理、换行防注入及 Unicode 长度限制。
     *
     * @throws Exception 请求执行失败时向测试框架报告
     */
    @Test
    void masksAndBoundsQuestionsOrRecordsOnlyLength() throws Exception {
        AssistantController controller = new AssistantController(
                mock(VisitorApplicationService.class), json, new SignInLimiter());
        String path = "/api/v1/chat/preview";
        mvc(controller, false).perform(post(path).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(new PreviewRequest(0L, "不记正文", false, true))))
                .andExpect(status().isOk());
        assertTrue(messages().contains("questionLength=4"));
        assertFalse(messages().contains("不记正文"));

        MockMvc enabled = mvc(controller, true);
        // 分别验证每种敏感特征，避免单个命中掩盖其他规则失效。
        List<String> sensitive = List.of("电话13800138000", "11010519491231002X", "密码=private-pass",
                "Bearer private-value", "https://example.invalid/path", "坐标 112.9941,28.2172");
        for (String question : sensitive) {
            enabled.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsBytes(new PreviewRequest(1L, question, false, true))))
                    .andExpect(status().isOk());
        }
        assertEquals(sensitive.size(), logs.list.stream()
                .filter(event -> event.getFormattedMessage().contains("question=[已隐藏]"))
                .count());
        enabled.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(new PreviewRequest(1L, "游玩建议\r\n长沙", false, true))))
                .andExpect(status().isOk());
        String prefix = "游".repeat(118) + "🌳景";
        enabled.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(new PreviewRequest(2L, prefix + "private-tail", false, true))))
                .andExpect(status().isOk());
        String text = messages();
        assertTrue(text.contains("question=游玩建议 长沙"));
        assertTrue(text.contains(prefix));
        assertFalse(text.contains("13800138000"));
        assertFalse(text.contains("11010519491231002X"));
        assertFalse(text.contains("example.invalid"));
        assertFalse(text.contains("private-"));
    }

    /**
     * 校验地图查询、账号表单和工作区命令各自的日志白名单；畸形 JSON 不应回显。
     *
     * @throws Exception 请求执行失败时向测试框架报告
     */
    @Test
    void allowsOnlyExpectedMapAndCommandFieldsAndHidesCredentials() throws Exception {
        StaticMapService maps = mock(StaticMapService.class);
        when(maps.queryStaticMap(any(), any(), any()))
                .thenReturn(new StaticMapResult(new byte[12], MediaType.IMAGE_PNG));
        mvc(new MapController(maps), true).perform(get("/api/v1/map/static?key=private-key")
                        .param("longitude", "112.9941").param("latitude", "28.2172")
                        .param("zoom", "12").param("width", "500").param("height", "300")
                        .param("token", "private-token"))
                .andExpect(status().isOk());
        String mapLog = messages();
        assertTrue(mapLog.contains("方法=GET"));
        assertTrue(mapLog.contains("路径=/api/v1/map/static"));
        assertTrue(mapLog.contains("zoom=12"));
        assertTrue(mapLog.contains("width=500"));
        assertTrue(mapLog.contains("height=300"));
        assertFalse(mapLog.contains("112.9941"));
        assertFalse(mapLog.contains("28.2172"));

        VisitorAuthController auth = new VisitorAuthController(mock(VisitorAccountService.class), new SignInLimiter());
        mvc(auth, true).perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("username", "private-user",
                                "password", "private-pass", "nickname", "private-nick"))))
                .andExpect(status().isOk());
        VisitorApplicationService service = mock(VisitorApplicationService.class);
        when(service.command(any(), any())).thenReturn(new WorkspaceSnapshot(null, 4L, null));
        MockMvc workspace = mvc(new WorkspaceController(service), true);
        workspace.perform(post("/api/v1/workspace/command").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("version", 3, "action", "commit",
                                "previewId", "private-preview", "name", "private-name"))))
                .andExpect(status().isOk());
        assertTrue(messages().contains("action=commit"));
        assertTimedLog("工作区事务提交完成，版本=4");
        workspace.perform(post("/api/v1/workspace/command").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"private-incomplete\""))
                .andExpect(status().isBadRequest());
        assertTrue(messages().contains("入参=未解析"));
        assertTrue(messages().contains("阶段=解析和校验参数，原因=请求参数缺失或格式不正确"));
        assertFalse(messages().contains("private-"));
    }

    /**
     * 登录失败保留对外约定的错误响应，日志只使用错误码对应的固定原因。
     *
     * @throws Exception 请求构造或 MVC 调用失败时向测试框架报告
     */
    @Test
    void loginFailureExplainsTheStageWithoutLoggingTheExceptionMessage() throws Exception {
        VisitorAccountService accounts = mock(VisitorAccountService.class);
        when(accounts.login(any(), any())).thenThrow(new VisitorException(401, "private-business-message"));
        VisitorAuthController auth = new VisitorAuthController(accounts, new SignInLimiter());
        MockHttpServletResponse response = mvc(auth, false).perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("username", "private-user", "password", "private-pass"))))
                .andExpect(status().isUnauthorized())
                .andReturn()
                .getResponse();
        assertEquals("private-business-message", json.readTree(response.getContentAsByteArray()).path("msg").asText());
        String text = messages();
        assertTrue(text.contains("阶段=账号登录，原因=账号或密码不正确，错误类型=VisitorException"));
        assertTrue(text.contains("HTTP 状态=401，业务码=A0210"));
        assertFalse(text.contains("private-"));
        assertTimedLog("游客请求结束");
    }

    /**
     * 触发实际响应写入异常，验证被回调包装的失败仍能定位到首帧阶段且不泄露异常原文。
     *
     * @throws Exception 控制器意外抛出异常时向测试框架报告
     */
    @Test
    void interruptedFirstEventLogsOnlyTheWriteFailureCategory() throws Exception {
        VisitorApplicationService service = mock(VisitorApplicationService.class);
        AssistantController controller = new AssistantController(service, json, new SignInLimiter());
        HttpServletResponse response = mock(HttpServletResponse.class);
        when(response.getWriter()).thenThrow(new IOException("private-address"));
        when(service.preview(any(), any(), any(TravelEvents.class))).thenAnswer(invocation -> {
            invocation.getArgument(2, TravelEvents.class).status("正在查找旅行资料");
            throw new AssertionError("首帧写入失败后应停止生成");
        });
        controller.stream("private-token", new PreviewRequest(1L, "private-question", false, true),
                new MockHttpServletRequest(), response);
        assertTimedLog("问答 SSE 中断");
        assertTrue(messages().contains("阶段=发送首次进度，原因=响应写入失败或客户端已断开，错误类型=IOException"));
        assertFalse(messages().contains("private-"));
    }

    /**
     * 比较普通 HTTP 与已建流 SSE 的超时业务码，同时验证日志关联、路径脱敏和上下文恢复。
     *
     * @throws Exception 测试请求或事件编码失败时向测试框架报告
     */
    @Test
    void timeoutUsesOneTraceAndOneBusinessCodeAcrossResponseTypes() throws Exception {
        VisitorException timeout = new VisitorException(504, "旅行助手响应超时，请稍后重试。");
        VisitorApplicationService service = mock(VisitorApplicationService.class);
        AssistantController controller = new AssistantController(service, new ObjectMapper(), new SignInLimiter());
        PreviewRequest body = new PreviewRequest(0L, "private-question", false, true);
        String authorization = "Bearer private-token";
        when(service.preview(eq(authorization), eq(body), any(TravelEvents.class))).thenAnswer(invocation -> {
            invocation.getArgument(2, TravelEvents.class).status("正在查找旅行资料");
            throw timeout;
        });

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/private-path");
        request.setQueryString("key=private-key");
        request.addHeader("Authorization", authorization);
        request.addHeader("X-Trace-Id", "private-forged-trace");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MDC.put("traceId", "outer");
        filter.doFilter(request, response, (input, output) -> {
            request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/api/v1/chat/stream");
            assertEquals(response.getHeader("X-Trace-Id"), MDC.get("traceId"));
            controller.stream(authorization, body, request, response);
        });
        String traceId = response.getHeader("X-Trace-Id");
        assertTrue(traceId.matches("[0-9a-f]{32}"));
        assertEquals("outer", MDC.get("traceId"));
        assertEquals(200, response.getStatus());
        String events = response.getContentAsString();
        assertTrue(events.contains("event: error"));
        assertTrue(events.contains("\"code\":\"B0100\""));
        assertFalse(events.contains("event: reply"));
        assertTrue(logs.list.stream().allMatch(event -> traceId.equals(event.getMDCPropertyMap().get("traceId"))));
        assertTrue(logs.list.stream().anyMatch(event -> event.getFormattedMessage().contains("路由=/api/v1/chat/stream")));
        assertTrue(logs.list.stream().anyMatch(event -> event.getFormattedMessage().contains("业务码=B0100")));
        assertTimedLog("问答 SSE 业务失败");
        assertTrue(messages().contains("阶段=生成问答预览，原因=服务响应超时，错误类型=VisitorException，业务状态=504"));
        assertTrue(messages().contains("HTTP 状态=200"));
        assertFalse(logs.list.stream().anyMatch(event -> event.getFormattedMessage().contains("private-")));

        // 流建立之前保留 HTTP 504，错误码与流中的 error 事件一致。
        assertEquals(504, new VisitorExceptionHandler().handleVisitor(timeout, request).getStatusCode().value());
        assertEquals("B0100", VisitorErrorResults.from(timeout).getCode());
    }

    /**
     * 请求抛出异常时仍清理追踪字段，不污染线程复用后的下一个请求。
     *
     * @throws Exception 第二次请求未能正常通过过滤器时向测试框架报告
     */
    @Test
    void failedRequestsCannotLeakTraceOrPrivateInput() throws Exception {
        MDC.put("other", "preserved");
        IOException failure = new IOException("private-message");
        MockHttpServletResponse first = new MockHttpServletResponse();
        assertSame(failure, assertThrows(IOException.class, () -> filter.doFilter(
                new MockHttpServletRequest("GET", "/private-path"), first, (input, output) -> {
                    throw failure;
                })));
        assertNull(MDC.get("traceId"));
        assertEquals("preserved", MDC.get("other"));
        assertTrue(logs.list.stream().anyMatch(event -> event.getFormattedMessage().contains("状态=500")));
        assertTrue(messages().contains("阶段=请求分派，原因=请求或响应读写中断，错误类型=IOException"));
        assertFalse(logs.list.stream().anyMatch(event -> event.getFormattedMessage().contains("private-")));

        MockHttpServletResponse second = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", "/"), second, (input, output) -> second.setStatus(404));
        assertNotEquals(first.getHeader("X-Trace-Id"), second.getHeader("X-Trace-Id"));
        assertNull(MDC.get("traceId"));
    }

}
