package com.yq.travel.backend.config;

import org.springframework.ai.model.openai.autoconfigure.OpenAiEmbeddingProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.Assert;

/** 启用后必须显式指定向量服务，避免缺少地址时把文本或密钥发到聊天服务。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "spring.ai.model.embedding", havingValue = "openai")
class EmbeddingConfig {

    EmbeddingConfig(OpenAiEmbeddingProperties properties) {
        String url = properties.getBaseUrl();
        Assert.hasText(url, "请填写 TRAVEL_ASSISTANT_AI_EMBEDDING_BASE_URL");
        Assert.isTrue(!url.endsWith("/embeddings") && !url.endsWith("/embeddings/"),
                "TRAVEL_ASSISTANT_AI_EMBEDDING_BASE_URL 请填写基础地址，不带 /embeddings");
        Assert.hasText(properties.getApiKey(), "请填写 TRAVEL_ASSISTANT_AI_EMBEDDING_API_KEY");
        Assert.hasText(properties.getModel(), "请填写 TRAVEL_ASSISTANT_AI_EMBEDDING_MODEL");
        Integer dimensions = properties.getDimensions();
        Assert.isTrue(dimensions == null || dimensions > 0,
                "TRAVEL_ASSISTANT_AI_EMBEDDING_DIMENSIONS 请留空或填写正整数");
    }
}
