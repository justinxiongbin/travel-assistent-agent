package com.yq.travel.backend.config;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.model.openai.autoconfigure.OpenAiEmbeddingAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class EmbeddingConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withConfiguration(AutoConfigurations.of(OpenAiEmbeddingAutoConfiguration.class))
            .withUserConfiguration(EmbeddingConfig.class)
            .withPropertyValues("TRAVEL_ASSISTANT_AI_MODEL=none",
                    "TRAVEL_ASSISTANT_AI_BASE_URL=http://127.0.0.1:1/v1",
                    "TRAVEL_ASSISTANT_AI_API_KEY=chat-test-key");

    @ParameterizedTest
    @ValueSource(strings = {"dev", "prod"})
    void disabledByDefault(String profile) {
        runner.withPropertyValues("spring.profiles.active=" + profile)
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(EmbeddingModel.class));
    }

    @ParameterizedTest
    @CsvSource({"dev,2", "prod,''"})
    void embeddingUsesItsOwnEndpointAndCredentials(String profile, String dimensions) throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var authorization = new AtomicReference<String>();
        var request = new AtomicReference<String>();
        server.createContext("/compatible/v1/embeddings", exchange -> {
            try (exchange) {
                authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                request.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                byte[] response = """
                        {"object":"list","model":"test-vector","usage":{"prompt_tokens":1,"total_tokens":1},
                         "data":[{"object":"embedding","index":0,"embedding":[0.25,0.5]}]}
                        """.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            }
        });
        server.start();
        try {
            runner.withPropertyValues("spring.profiles.active=" + profile,
                    "TRAVEL_ASSISTANT_AI_EMBEDDING_PROVIDER=openai",
                    "TRAVEL_ASSISTANT_AI_EMBEDDING_BASE_URL=http://127.0.0.1:" + server.getAddress().getPort() + "/compatible/v1",
                    "TRAVEL_ASSISTANT_AI_EMBEDDING_API_KEY=embedding-test-key",
                    "TRAVEL_ASSISTANT_AI_EMBEDDING_MODEL=test-vector",
                    "TRAVEL_ASSISTANT_AI_EMBEDDING_DIMENSIONS=" + dimensions)
                    .run(context -> {
                        assertThat(context).hasNotFailed().hasSingleBean(EmbeddingModel.class);
                        assertThat(context.getBean(EmbeddingModel.class).embed("长沙")).containsExactly(0.25f, 0.5f);
                        assertThat(authorization.get()).isEqualTo("Bearer embedding-test-key");
                        assertThat(request.get()).contains("\"model\":\"test-vector\"");
                        if (dimensions.isEmpty()) {
                            assertThat(request.get()).doesNotContain("dimensions");
                        } else {
                            assertThat(request.get()).contains("\"dimensions\":" + dimensions);
                        }
                    });
        } finally {
            server.stop(0);
        }
    }

    @ParameterizedTest
    @CsvSource({"BASE_URL,''", "API_KEY,''", "MODEL,''", "BASE_URL,http://127.0.0.1:1/v1/embeddings", "DIMENSIONS,0"})
    void invalidSettingsFailBeforeUse(String key, String value) {
        runner.withPropertyValues("TRAVEL_ASSISTANT_AI_EMBEDDING_PROVIDER=openai",
                "TRAVEL_ASSISTANT_AI_EMBEDDING_BASE_URL=http://127.0.0.1:1/v1",
                "TRAVEL_ASSISTANT_AI_EMBEDDING_API_KEY=embedding-test-key",
                "TRAVEL_ASSISTANT_AI_EMBEDDING_MODEL=test-vector",
                "TRAVEL_ASSISTANT_AI_EMBEDDING_" + key + "=" + value)
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasStackTraceContaining("TRAVEL_ASSISTANT_AI_EMBEDDING_" + key);
                });
    }
}
