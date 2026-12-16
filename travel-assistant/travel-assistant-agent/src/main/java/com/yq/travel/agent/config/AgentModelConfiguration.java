package com.yq.travel.agent.config;

import io.agentscope.core.model.ExecutionConfig;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.transport.HttpTransportConfig;
import io.agentscope.core.model.transport.JdkHttpTransport;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.micrometer.context.ContextRegistry;
import jakarta.annotation.PostConstruct;
import org.slf4j.MDC;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.env.Environment;
import reactor.core.publisher.Hooks;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * 仅为游客服务创建模型，不注册后台管理工具；两个供应商的地址与密钥不可互相兜底。
 * 模型按需加载，未配置时只保留不需要生成模型的精确问答。
 */
@Configuration(proxyBeanMethods = false)
public class AgentModelConfiguration {

    private static final Duration TIMEOUT = Duration.ofSeconds(9);

    public static final Duration CHAT_TIMEOUT = Duration.ofSeconds(48);

    /**
     * 注册 Reactor 和 Spring 异步任务共用的追踪号传播规则，无入参、无返回值。
     */
    @PostConstruct
    void configureTracePropagation() {
        // 只传播服务端生成的追踪号，框架会在任务退出时恢复线程池原有上下文。
        ContextRegistry.getInstance().registerThreadLocalAccessor("travel.traceId",
                () -> MDC.get("traceId"), value -> MDC.put("traceId", value), () -> MDC.remove("traceId"));
        Hooks.enableAutomaticContextPropagation();
    }

    /**
     * 构建供 Harness 共用的 OpenAI 兼容客户端；工具和会话在每次预览时独立绑定。
     *
     * @param env 服务端模型配置
     * @return 禁止自动重定向、限制重试次数的游客对话模型
     */
    @Bean
    @Lazy
    @ConditionalOnProperty(name = "TRAVEL_ASSISTANT_AI_MODEL", havingValue = "openai")
    public OpenAIChatModel visitorChatClient(Environment env) {
        String baseUrl = required(env, "BASE_URL").replaceFirst("/+$", "");
        if (baseUrl.isEmpty()) {
            // 禁止仅配置斜杠时由 SDK 回退至默认供应商。
            throw new IllegalStateException("模型配置缺失：BASE_URL");
        }
        String apiKey = required(env, "API_KEY");
        String modelName = required(env, "CHAT_MODEL");
        // 不自动重发模型请求；只有业务层校验结构化结果失败才允许纠正一次。
        ExecutionConfig executionConfig = ExecutionConfig.builder()
                .timeout(CHAT_TIMEOUT)
                .maxAttempts(1)
                .build();
        HttpTransportConfig transportConfig = HttpTransportConfig.builder()
                .readTimeout(CHAT_TIMEOUT)
                .build();
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(transportConfig.getConnectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        GenerateOptions.Builder options = GenerateOptions.builder().executionConfig(executionConfig);
        // 此模型必须开启推理，使用供应商支持的低推理强度缩短移动端等待，不影响其他兼容模型。
        if ("MiniMax-M3.1-Flash".equalsIgnoreCase(modelName)) {
            options.reasoningEffort("low");
        }
        return OpenAIChatModel.builder()
                .baseUrl(baseUrl)
                .endpointPath("/chat/completions")
                .apiKey(apiKey)
                .modelName(modelName)
                .stream(false)
                .generateOptions(options.build())
                .httpTransport(new JdkHttpTransport(httpClient, transportConfig))
                .build();
    }

    /**
     * 按后台建索引时的向量配置构建查询模型，不与对话模型共享凭据。
     *
     * @param env 向量服务端点、模型与可选维度
     * @return 只用于检索的向量模型
     */
    @Bean
    @Lazy
    @ConditionalOnProperty(name = "TRAVEL_ASSISTANT_AI_EMBEDDING_PROVIDER", havingValue = "openai")
    public EmbeddingModel visitorEmbeddingModel(Environment env) {
        String baseUrl = required(env, "EMBEDDING_BASE_URL").replaceFirst("/+$", "");
        if (baseUrl.endsWith("/embeddings")) {
            throw new IllegalStateException("向量服务仅需配置基础地址，不带 /embeddings");
        }
        OpenAiEmbeddingOptions.Builder options = OpenAiEmbeddingOptions.builder()
                .baseUrl(baseUrl)
                .apiKey(required(env, "EMBEDDING_API_KEY"))
                .model(required(env, "EMBEDDING_MODEL"))
                .encodingFormat(OpenAiEmbeddingOptions.EncodingFormat.FLOAT)
                .timeout(TIMEOUT)
                .maxRetries(0);
        String dimensions = env.getProperty("TRAVEL_ASSISTANT_AI_EMBEDDING_DIMENSIONS", "").strip();
        if (!dimensions.isBlank()) {
            int size = Integer.parseInt(dimensions);
            if (size <= 0) {
                throw new IllegalArgumentException("向量维度必须为正整数");
            }
            options.dimensions(size);
        }
        return OpenAiEmbeddingModel.builder().options(options.build()).build();
    }

    /**
     * 读取必需的 AI 配置，异常只说明配置名，不输出密钥。
     *
     * @param env 当前应用环境
     * @param key 配置名中位于前缀之后的部分
     * @return 去除首尾空白后的非空配置值
     */
    private String required(Environment env, String key) {
        String value = env.getRequiredProperty("TRAVEL_ASSISTANT_AI_" + key).strip();
        if (value.isBlank()) {
            throw new IllegalStateException("模型配置缺失：" + key);
        }
        return value;
    }

}
