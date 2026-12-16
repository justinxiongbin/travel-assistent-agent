package com.yq.travel.backend.config.property;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

import java.net.URI;

/** 只绑定 Qdrant REST 配置，不在启动时访问服务或创建集合。 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "qdrant")
public class QdrantProperties {
    private boolean enabled;
    private URI url;
    private String apiKey;
    private String faqCollection;
    private String documentCollection;
    private int vectorSize;
    private Distance distance;

    public enum Distance { COSINE, DOT, EUCLID, MANHATTAN }

    @PostConstruct
    void validate() {
        if (!enabled) {
            return;
        }
        Assert.isTrue(url != null && url.getHost() != null
                        && ("https".equalsIgnoreCase(url.getScheme()) || "http".equalsIgnoreCase(url.getScheme()))
                        && url.getPort() != 0 && url.getPort() <= 65535
                        && url.getUserInfo() == null && url.getQuery() == null && url.getFragment() == null
                        && !url.getPath().matches(".*/(dashboard|collections)(/.*)?"),
                "TRAVEL_ASSISTANT_QDRANT_URL 请填写 HTTP(S) REST 基础地址，不带凭据、控制台或集合路径");
        Assert.hasText(faqCollection, "请填写 TRAVEL_ASSISTANT_QDRANT_FAQ_COLLECTION");
        Assert.hasText(documentCollection, "请填写 TRAVEL_ASSISTANT_QDRANT_DOCUMENT_COLLECTION");
        Assert.isTrue(!faqCollection.trim().equals(documentCollection.trim()), "FAQ 和攻略片段必须使用不同的 Qdrant 集合");
        Assert.isTrue(vectorSize > 0, "TRAVEL_ASSISTANT_QDRANT_VECTOR_SIZE 必须为正整数");
        Assert.notNull(distance, "请填写 TRAVEL_ASSISTANT_QDRANT_DISTANCE");
    }
}
