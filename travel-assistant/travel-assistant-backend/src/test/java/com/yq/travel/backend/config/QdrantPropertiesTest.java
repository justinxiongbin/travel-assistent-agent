package com.yq.travel.backend.config;

import com.yq.travel.backend.config.property.QdrantProperties;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;

class QdrantPropertiesTest {
    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(QdrantProperties.class)
    static class TestConfig {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(TestConfig.class);

    @ParameterizedTest
    @ValueSource(strings = {"dev", "prod"})
    void disabledByDefault(String profile) {
        runner.withPropertyValues("spring.profiles.active=" + profile).run(context -> {
            assertThat(context).hasNotFailed();
            var config = context.getBean(QdrantProperties.class);
            assertThat(config.isEnabled()).isFalse();
            assertThat(config.getVectorSize()).isEqualTo(1024);
            assertThat(config.getDistance()).isEqualTo(QdrantProperties.Distance.COSINE);
            assertThat(config.getFaqCollection()).isEqualTo("travel_faq");
            assertThat(config.getDocumentCollection()).isEqualTo("travel_document_chunk");
        });
    }

    @ParameterizedTest
    @CsvSource({"dev,http://127.0.0.1:6333,''", "prod,https://cluster.example.invalid:6333,offline-test-key"})
    void bindsLocalOrRemoteSettingsWithoutConnecting(String profile, String url, String key) {
        runner.withPropertyValues("spring.profiles.active=" + profile,
                "TRAVEL_ASSISTANT_QDRANT_ENABLED=true",
                "TRAVEL_ASSISTANT_QDRANT_URL=" + url,
                "TRAVEL_ASSISTANT_QDRANT_API_KEY=" + key,
                "TRAVEL_ASSISTANT_QDRANT_FAQ_COLLECTION=qa_test",
                "TRAVEL_ASSISTANT_QDRANT_DOCUMENT_COLLECTION=docs_test",
                "TRAVEL_ASSISTANT_QDRANT_VECTOR_SIZE=768",
                "TRAVEL_ASSISTANT_QDRANT_DISTANCE=Dot").run(context -> {
            assertThat(context).hasNotFailed();
            var config = context.getBean(QdrantProperties.class);
            assertThat(config.isEnabled()).isTrue();
            assertThat(config.getUrl()).isEqualTo(URI.create(url));
            assertThat(config.getApiKey()).isEqualTo(key);
            assertThat(config.getFaqCollection()).isEqualTo("qa_test");
            assertThat(config.getDocumentCollection()).isEqualTo("docs_test");
            assertThat(config.getVectorSize()).isEqualTo(768);
            assertThat(config.getDistance()).isEqualTo(QdrantProperties.Distance.DOT);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"URL=", "URL=http://localhost:6333/dashboard", "URL=https://host/collections/test",
            "DOCUMENT_COLLECTION=travel_faq", "FAQ_COLLECTION=", "VECTOR_SIZE=0", "DISTANCE=invalid"})
    void rejectsInvalidSettingsWhenEnabled(String override) {
        runner.withPropertyValues("TRAVEL_ASSISTANT_QDRANT_ENABLED=true",
                        "TRAVEL_ASSISTANT_QDRANT_URL=http://127.0.0.1:6333",
                        "TRAVEL_ASSISTANT_QDRANT_" + override)
                .run(context -> assertThat(context).hasFailed());
    }
}
