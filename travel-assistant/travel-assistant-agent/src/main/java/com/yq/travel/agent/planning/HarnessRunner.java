package com.yq.travel.agent.planning;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.yq.travel.agent.common.AgentFailure;
import com.yq.travel.agent.common.AgentLogPolicy;
import com.yq.travel.agent.config.AgentModelConfiguration;
import com.yq.travel.framework.exception.VisitorException;
import io.agentscope.core.agent.Agent;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.event.AgentEvent;
import io.agentscope.core.event.ModelCallEndEvent;
import io.agentscope.core.event.RequestStopEvent;
import io.agentscope.core.event.TextBlockDeltaEvent;
import io.agentscope.core.message.GenerateReason;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.UserMessage;
import io.agentscope.core.middleware.ActingInput;
import io.agentscope.core.middleware.MiddlewareBase;
import io.agentscope.core.middleware.ModelCallInput;
import io.agentscope.core.model.ChatUsage;
import io.agentscope.core.model.ExecutionConfig;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.state.InMemoryAgentStateStore;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.tool.ToolkitConfig;
import io.agentscope.core.util.JsonSchemaUtils;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.filesystem.remote.RemoteFilesystem;
import io.agentscope.harness.agent.filesystem.remote.store.InMemoryStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;

/** 负责调用模型、执行模型选中的工具，并把结果交回 TravelAgent。不同请求只共用模型客户端。 */
@Slf4j
@Component
public class HarnessRunner {

    private static final int MAX_ITERS = 6;

    private static final int MAX_REPLY_LENGTH = 8_000;

    private static final Duration RUN_TIMEOUT = Duration.ofSeconds(120);

    private static final Duration TOOL_TIMEOUT = Duration.ofSeconds(105);

    private final ObjectProvider<Model> visitorChatClient;

    private boolean modelLogDetails;

    private final ObjectMapper objectMapper = JsonMapper.builder()
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .build();

    /**
     * 延迟获取对话模型，未配置模型时仍允许本地问答。
     *
     * @param visitorChatClient 游客专用的模型提供者
     */
    public HarnessRunner(@Qualifier("visitorChatClient") ObjectProvider<Model> visitorChatClient) {
        this.visitorChatClient = visitorChatClient;
    }

    /** 明细只用于本地排查；关闭问题日志时不能从模型消息中再次输出问题。 */
    @Autowired
    void configureModelLogging(Environment environment) {
        modelLogDetails = AgentLogPolicy.detailsEnabled(environment);
    }

    /**
     * 让模型根据用户问题直接回答或选择工具。需要补充资料时，框架会带上工具结果再次调用模型。
     *
     * @param instructions 业务系统提示词
     * @param input 本次获准使用的对话上下文
     * @param tools 服务端提供的工具对象白名单
     * @param delta 接收回答的文字片段，普通请求传 null
     * @return 模型的最后一次回答，或工具直接返回的正文
     */
    public String run(
            String instructions,
            Object input,
            List<Object> tools,
            Consumer<String> delta) {
        return run(instructions, input, tools, delta, new TravelTurn());
    }

    /**
     * TravelAgent 从这里调用模型。先用 execute 跑完模型和工具，再用 finish 取出正文交给 TravelAgent 核对。
     *
     * @param instructions 本轮系统提示
     * @param input 已获授权的模型上下文
     * @param tools 仅本轮可用的工具
     * @param delta 暂存回答片段的回调，不直接发送给客户端；普通请求传 null
     * @param turn 记录本次提问的工具调用次数和模型日志序号
     * @return 模型或工具返回的正文
     */
    String run(String instructions, Object input, List<Object> tools, Consumer<String> delta, TravelTurn turn) {
        // 为本轮问答新建缓冲区。每次调用模型前清空上一次的草稿，只保留最后一次的回答。
        ReplyBuffer replyBuffer = new ReplyBuffer(turn, modelLogDetails, 0);
        Msg result = execute(instructions, encode(input), tools, delta != null, replyBuffer, null);
        String reply = replyBuffer.finish(result, delta);
        if (result.getGenerateReason() == GenerateReason.TOOL_RETURN_DIRECT) {
            log.info("工具直接返回（未再次调用模型）：{}", AgentLogPolicy.text(reply, modelLogDetails));
        }
        return reply;
    }

    /**
     * 给本次调用配置模型和工具，执行普通问答或行程编排。无论成功还是失败，最后都关闭本次创建的 Agent。
     *
     * @param instructions 本轮系统提示
     * @param input 已筛选的用户数据
     * @param tools 允许模型使用的业务工具集合
     * @param streaming 是否让模型分段返回文字
     * @param buffer 记录模型调用情况并暂存回答片段
     * @param schema 要求模型返回的 JSON 格式，普通问答传 null
     * @return 框架生成的最终消息
     */
    private Msg execute(
            String instructions,
            String input,
            List<Object> tools,
            boolean streaming,
            ReplyBuffer buffer,
            JsonNode schema) {
        long started = System.nanoTime();
        String task = buffer.task();
        log.info("开始执行 HarnessAgent，任务={}，总时限{}秒", task, RUN_TIMEOUT.toSeconds());
        // 1. 为这次请求创建 Agent，设置模型、系统提示词和接收模型回复的回调。
        try (HarnessAgent agent = createAgent(instructions, streaming, buffer)) {
            // 2. 删除框架自带的工具（如 wait_async_results）。删除失败就停止，防止调用未授权的工具。
            Toolkit toolkit = agent.getToolkit();
            toolkit.getToolNames().forEach(toolkit::removeTool);
            if (!toolkit.getToolNames().isEmpty()) {
                log.error("无法清空 HarnessAgent 默认工具，停止执行，避免调用白名单外的工具");
                throw unavailable();
            }

            // 3. 注册本地 @Tool 方法和天气 MCP 工具。行程编排时不注册工具，避免再次调用 planTrip。
            for (Object tool : tools) {
                if (tool instanceof WeatherMcpSession session) {
                    buffer.weather = session;
                    toolkit.registerMcpClient(session).block(Duration.ofSeconds(8));
                } else {
                    toolkit.registerTool(tool);
                }
            }
            log.info("{}已就绪，注册{}个工具", task, toolkit.getToolNames().size());

            // 4. 调用模型。每次请求经过 onModelCall；如果模型选择了工具，框架再通过 onActing 执行。
            //    例如，searchGuide 查到攻略后会交给模型总结；天气工具查完就直接返回，不再问模型。
            RuntimeContext context = RuntimeContext.empty();
            List<Msg> messages = List.of(new UserMessage(input));
            // 沿用当前请求的 traceId。所有模型和工具调用共用本次任务的总时限。
            Msg result = (schema == null ? agent.call(messages, context) : agent.call(messages, schema, context))
                    .contextCapture()
                    .block(RUN_TIMEOUT);

            // 5. 记录最后一次模型回复并返回结果。若 onActing 已记录模型选了哪个工具，这里不会重复打印。
            buffer.modelLog.reply(buffer.chunks, List.of(), buffer.usage);
            log.info("HarnessAgent 执行结束，任务={}，本任务调用模型{}轮，结束原因={}，耗时{}ms",
                    task, buffer.calls, finishReason(result),
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            return result;
        } catch (RuntimeException ex) {
            // 记录失败原因并返回对应的错误，不把可能包含用户问题或工具参数的原始异常写入日志。
            AgentFailure error = AgentFailure.from(ex);
            buffer.modelLog.failed(error);
            log.warn("HarnessAgent 执行失败，任务={}，原因：{}，异常类型={}，耗时{}ms", task,
                    error.reason(), error.type(), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            if (ex instanceof VisitorException visitor) {
                throw visitor;
            }
            if (buffer.timedOut || error.timeout()) {
                throw new VisitorException(504, "旅行助手响应超时，请稍后重试。");
            }
            throw unavailable();
        }
    }

    /**
     * 将框架停止原因转换为中文，便于区分正常结束、工具直返与意外终止。
     *
     * @param result 框架产生的最终消息
     * @return 不含正文的结束原因
     */
    private static String finishReason(Msg result) {
        if (result == null || result.getGenerateReason() == null) {
            return "未返回有效结束标识";
        }
        if (result.getGenerateReason() == GenerateReason.MODEL_STOP) {
            return "模型正常结束";
        }
        return result.getGenerateReason() == GenerateReason.TOOL_RETURN_DIRECT
                ? "工具直接返回" : "非正常结束：" + result.getGenerateReason();
    }

    /**
     * 把问题和上下文转成 JSON，作为一条用户消息发给模型。
     *
     * @param input 经过业务筛选的数据
     * @return 模型的用户消息
     */
    private String encode(Object input) {
        try {
            return objectMapper.writeValueAsString(input);
        } catch (JsonProcessingException ex) {
            throw new VisitorException(500, "无法读取当前行程，请刷新后重试。");
        }
    }

    /**
     * 为这次请求选择模型、设置系统提示词和调用次数上限，关闭不需要的内置功能。
     *
     * @param instructions 本次系统提示词
     * @param streaming 是否要求模型返回增量
     * @param replyBuffer 当前请求专用的模型调用中间件
     * @return 由调用者负责关闭的 HarnessAgent
     */
    private HarnessAgent createAgent(String instructions, boolean streaming, ReplyBuffer replyBuffer) {
        Model model = visitorChatClient.getIfAvailable();
        if (model == null) {
            log.warn("创建 HarnessAgent 失败：尚未配置旅行对话模型");
            throw new VisitorException(503, "尚未配置旅行对话模型，请联系服务管理员。");
        }
        // 给框架一个不实际创建的临时路径，防止它读取项目里的 skills。会话数据只放在内存中。
        String sessionId = UUID.randomUUID().toString();
        Path workspace = Path.of(System.getProperty("java.io.tmpdir"), "travel-harness-" + sessionId);
        return HarnessAgent.builder()
                .name("TravelAgent")
                .model(model)
                .sysPrompt(instructions)
                .generateOptions(GenerateOptions.builder().stream(streaming).parallelToolCalls(false).build())
                .maxIters(MAX_ITERS)
                .maxRetries(1)
                .toolExecutionConfig(ExecutionConfig.builder().timeout(TOOL_TIMEOUT).maxAttempts(1).build())
                .toolkit(new Toolkit(ToolkitConfig.builder().parallel(false).build()))
                .middleware(replyBuffer)
                .defaultSessionId(sessionId)
                .stateStore(new InMemoryAgentStateStore())
                .workspace(workspace)
                .abstractFilesystem(new RemoteFilesystem(new InMemoryStore()))
                .disableWorkspaceContext()
                .disableAtPathExpansion()
                .disableTranscript()
                .disableMemoryHooks()
                .disableMemoryTools()
                .disableCompaction()
                .disableToolResultEviction()
                .disableFilesystemTools()
                .disableShellTool()
                .disableWebTools()
                .disableToolsConfig()
                .disableSubagents()
                .disableDefaultWorkspaceSkills()
                .disableDynamicSkills()
                .skillsEnabled(false)
                .enableAgentTracingLog(false)
                .build();
    }

    /**
     * 单独调用模型安排这几天的行程，要求按指定的 JSON 格式返回。这次调用不能再使用工具。
     *
     * @param instructions 当前行程分段的约束
     * @param payload 已核实的候选地点与业务条件
     * @param type 由框架生成 JSON Schema 的类型
     * @param validate 服务端的候选编号、时段和金额校验
     * @param <T> 模型输出类型
     * @param <R> 业务校验结果类型
     * @return 校验通过的行程分段
     */
    public <T, R> R structured(String instructions, Object payload, Class<T> type, Function<T, R> validate) {
        return structured(instructions, payload, type, validate, new TravelTurn());
    }

    <T, R> R structured(String instructions, Object payload, Class<T> type, Function<T, R> validate, TravelTurn turn) {
        String input = encode(payload);
        ObjectNode schema = objectMapper.valueToTree(JsonSchemaUtils.generateSchemaFromClass(type));
        // 1. 根据 Java 类型定义模型必须返回的 JSON 字段，明确哪些费用可以暂时没有报价。
        requireFields(schema);
        if (type == ItineraryPlanner.Arrangement.class) {
            ItineraryPlanner.configureSchema(schema);
        }
        // 2. 让模型编排行程。格式或业务校验不通过时，给模型一次纠正机会；连接失败或超时不重试。
        for (int attempt = 0; attempt < 2; attempt++) {
            Msg result = execute(instructions, input, List.of(), false,
                    new ReplyBuffer(turn, modelLogDetails, attempt + 1), schema);
            String stage = "模型未返回结构化对象";
            String error = "缺少结果";
            try {
                if (result != null && result.hasStructuredData()) {
                    // 3. 将 JSON 转成 Java 对象，检查地点、时间和费用。金额和地点编号必须是整数。
                    stage = "字段类型或必填项不符合约束";
                    T value = objectMapper.convertValue(result.getStructuredData(false), type);
                    if (value != null) {
                        stage = "候选地点、时间或金额未通过业务校验";
                        R checked = validate.apply(value);
                        log.info("行程结构化输出校验通过，结果类型={}，第{}次尝试", type.getSimpleName(), attempt + 1);
                        return checked;
                    }
                }
            } catch (IllegalArgumentException ex) {
                // 只记录哪一类检查没通过，不把原始回复或异常详情发回模型。
                error = AgentFailure.from(ex).type();
            }
            log.warn("行程结构化输出校验失败，第{}次尝试，原因：{}，错误类型={}，{}",
                    attempt + 1, stage, error, attempt == 0 ? "将纠正一次" : "停止生成");
            instructions += "\n刚才的数据格式或行程约束不符合要求。所有字段必须出现，严格遵守字段类型，"
                    + "单价只能是整数，未知填 -1，不能是对象、字符串或数组；逐项复核地点编号、日期和时间。";
        }
        throw new VisitorException(502, "这次没有得到可核对的完整结果，请换一种说法再试。");
    }

    /**
     * 固定各层输出对象的字段集合，不允许擅自省略必填字段。
     *
     * @param schema 框架为当前类型生成的独立 Schema 节点
     */
    private void requireFields(JsonNode schema) {
        if (schema instanceof ObjectNode object && object.has("properties")) {
            object.put("additionalProperties", false);
            var required = object.putArray("required");
            object.path("properties").fieldNames().forEachRemaining(required::add);
            object.path("properties").forEach(this::requireFields);
        } else if (schema.has("items")) {
            requireFields(schema.path("items"));
        }
    }

    /**
     * 统一返回不含模型内部信息的服务错误。
     *
     * @return 可直接向游客展示的异常
     */
    private static VisitorException unavailable() {
        return new VisitorException(503, "旅行助手暂时繁忙，未能完成本次请求，请稍后重试。");
    }

    /** 暂存每次模型回复，等判断出哪段是最终答案后再交给调用方，避免把工具执行前的草稿发给用户。 */
    private static final class ReplyBuffer implements MiddlewareBase {

        private final List<String> chunks = new ArrayList<>();

        private final boolean structured;

        private final ModelCallLog modelLog;

        private ChatUsage usage;

        private WeatherMcpSession weather;

        private int calls;

        private int length;

        private volatile boolean timedOut;

        /**
         * 根据任务类型选择输出限制。
         *
         * @param turn 本次提问共享的日志序号和检索来源
         * @param details 是否允许记录脱敏明细
         * @param attempt 0 表示普通对话，正数是当前行程分段的尝试次数
         */
        private ReplyBuffer(TravelTurn turn, boolean details, int attempt) {
            this.structured = attempt > 0;
            this.modelLog = new ModelCallLog(turn, details, attempt);
        }

        /**
         * 在日志里区分普通对话和行程编排，两类任务分别统计模型调用次数。
         *
         * @return 运行任务的中文名称
         */
        private String task() {
            return structured ? "行程结构化编排" : "对话推理";
        }

        /**
         * 每次调用模型时，先清空上一轮草稿，再记录请求、收集本轮回答和用量。不保存模型内部推理。
         *
         * @param agent 当前智能体
         * @param context 请求级运行上下文
         * @param input 框架准备的模型请求
         * @param next 后续中间件或模型调用
         * @return 交还框架处理的原始事件流
         */
        @Override
        public Flux<AgentEvent> onModelCall(
                Agent agent,
                RuntimeContext context,
                ModelCallInput input,
                Function<ModelCallInput, Flux<AgentEvent>> next) {
            // 检查调用次数。达到上限就停止，避免框架在工具不可用时再向模型要一次总结。
            int limit = structured ? 1 : MAX_ITERS;
            if (calls >= limit) {
                log.warn("{}已达到模型调用上限{}轮，已阻止第{}轮请求", task(), limit, calls + 1);
                return Flux.error(unavailable());
            }
            chunks.clear();
            usage = null;
            length = 0;
            // 实际发起调用时再记录请求。接收回复时逐段检查长度，超时或失败也记在同一次调用下。
            return Flux.defer(() -> {
                modelLog.start(input, ++calls);
                return next.apply(input);
            }).timeout(AgentModelConfiguration.CHAT_TIMEOUT).doOnNext(event -> {
                if (event instanceof TextBlockDeltaEvent text) {
                    length += text.getDelta().length();
                    if (length > (structured ? 64_000 : MAX_REPLY_LENGTH)) {
                        log.warn("{}：第{}轮模型输出过长，已停止接收", task(), calls);
                        throw unavailable();
                    }
                    chunks.add(text.getDelta());
                } else if (event instanceof ModelCallEndEvent end) {
                    usage = end.getUsage();
                }
            }).doOnError(error -> {
                AgentFailure failure = AgentFailure.from(error);
                timedOut = failure.timeout();
                modelLog.failed(failure);
            }).doOnCancel(modelLog::cancelled);
        }

        /**
         * 模型要求调用工具时，先记录它选了哪个工具、传了哪些参数，再交给框架执行。
         *
         * @param agent 当前智能体
         * @param context 请求级运行上下文
         * @param input 已合并参数的工具调用
         * @param next 框架的工具执行流程
         * @return 工具的执行结果；天气工具已有答复时，额外通知框架结束本轮问答
         */
        @Override
        public Flux<AgentEvent> onActing(
                Agent agent, RuntimeContext context, ActingInput input, Function<ActingInput, Flux<AgentEvent>> next) {
            // 等框架拼好完整参数再写日志。先记这次模型回复，再执行工具，避免行程编排的日志排到它前面。
            modelLog.reply(chunks, input.toolCalls(), usage);
            // 天气 MCP 工具没有本地工具的 returnDirect 标记。拿到天气答复后，主动通知框架不用再调用模型。
            return next.apply(input).concatWith(Flux.defer(() -> weather != null && weather.answer() != null
                    ? Flux.just(new RequestStopEvent("天气工具直接返回", GenerateReason.TOOL_RETURN_DIRECT))
                    : Flux.empty()));
        }

        /**
         * 检查模型或工具是否正常返回。只有分段文字拼起来和最终正文一致时才逐段交付，否则交付整段正文。
         *
         * @param result 框架确认的最终消息
         * @param delta 正文分段接收器，非流式请求传 null
         * @return 与分段内容一致的完整答复
         */
        private String finish(Msg result, Consumer<String> delta) {
            if (result == null || (result.getGenerateReason() != GenerateReason.MODEL_STOP
                    && result.getGenerateReason() != GenerateReason.TOOL_RETURN_DIRECT)) {
                log.warn("对话答复校验失败，原因：{}", finishReason(result));
                throw unavailable();
            }
            String reply = weather != null && weather.answer() != null ? weather.answer() : result.getTextContent();
            if (reply.isBlank() || reply.length() > MAX_REPLY_LENGTH) {
                log.warn("对话答复校验失败，原因：{}，正文长度={}", reply.isBlank() ? "正文为空" : "正文超长", reply.length());
                throw unavailable();
            }
            if (delta != null) {
                if (result.getGenerateReason() == GenerateReason.MODEL_STOP && reply.equals(String.join("", chunks))) {
                    chunks.forEach(delta);
                } else {
                    delta.accept(reply);
                }
            }
            return reply;
        }

    }

}
