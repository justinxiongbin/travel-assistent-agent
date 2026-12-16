package com.yq.travel.backend.service.travel.vector;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yq.travel.backend.config.property.QdrantProperties;
import com.yq.travel.framework.storage.StorageHttp;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 只访问配置的两个集合。不跟随重定向，不回显密钥、请求正文或服务商响应正文。 */
@Component
class QdrantClient {
    private final QdrantProperties config;
    private final ObjectMapper json = new ObjectMapper();
    private final OkHttpClient http = StorageHttp.builder().callTimeout(Duration.ofSeconds(30)).build();

    QdrantClient(QdrantProperties config) {
        this.config = config;
    }

    String name(TravelVectors.Kind kind) {
        return kind == TravelVectors.Kind.FAQ ? config.getFaqCollection() : config.getDocumentCollection();
    }

    private String path(TravelVectors.Kind kind) {
        String collection = name(kind);
        if (collection == null || !collection.matches("[A-Za-z0-9_-][A-Za-z0-9_.-]{0,254}")) {
            throw new IllegalStateException("集合名应为不含路径的字母、数字、点、短横线或下划线组合");
        }
        return "/collections/" + collection;
    }

    private JsonNode request(String method, String path, Object data, boolean allowMissing) {
        if (!config.isEnabled()) throw new IllegalStateException("未开启 Qdrant");
        try {
            String base = config.getUrl().toString().replaceFirst("/+$", "");
            var req = new Request.Builder().url(base + path)
                    .header("Content-Type", "application/json");
            if (config.getApiKey() != null && !config.getApiKey().isBlank()) {
                req.header("api-key", config.getApiKey());
            }
            req.method(method, data == null ? null
                    : RequestBody.create(json.writeValueAsBytes(data), MediaType.get("application/json")));
            try (var response = http.newCall(req.build()).execute()) {
                if (allowMissing && response.code() == 404) return null;
                if (!response.isSuccessful()) {
                    throw new IllegalStateException("Qdrant 请求失败（HTTP " + response.code() + "）");
                }
                var body = json.readTree(response.body().byteStream());
                if (body == null || !body.hasNonNull("result") || !"ok".equals(body.path("status").asText())) {
                    throw new IllegalStateException("Qdrant 返回结果无效");
                }
                return body.get("result");
            }
        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException("无法访问 Qdrant，请检查网络和服务配置");
        }
    }

    /** 调用者显式初始化时才补缺项。发现维度、度量或字段类型不兼容时绝不删库重建。 */
    String inspect(TravelVectors.Kind kind, boolean initialize) {
        String url = path(kind);
        JsonNode info = request("GET", url, null, true);
        if (info == null) {
            if (!initialize) throw new IllegalStateException("集合不存在，请初始化");
            String metric = switch (config.getDistance()) {
                case COSINE -> "Cosine";
                case DOT -> "Dot";
                case EUCLID -> "Euclid";
                case MANHATTAN -> "Manhattan";
            };
            request("PUT", url, Map.of("vectors", Map.of("size", config.getVectorSize(), "distance", metric)), false);
            info = request("GET", url, null, false);
        }
        var vector = info.path("config").path("params").path("vectors");
        if (vector.path("size").asInt() != config.getVectorSize() ||
                !config.getDistance().name().equalsIgnoreCase(vector.path("distance").asText())) {
            throw new IllegalStateException("集合维度或距离度量不兼容，已保留原集合");
        }
        var indexes = kind == TravelVectors.Kind.FAQ
                ? Map.of("faq_id", "integer", "category", "keyword", "index_revision", "integer")
                : Map.of("document_id", "integer", "index_revision", "integer",
                        "knowledge_base_id", "integer", "district_id", "integer");
        for (var index : indexes.entrySet()) {
            var field = info.path("payload_schema").path(index.getKey());
            if (field.isMissingNode()) {
                if (!initialize) throw new IllegalStateException("缺少过滤索引：" + index.getKey());
                request("PUT", url + "/index?wait=true",
                        Map.of("field_name", index.getKey(), "field_schema", index.getValue()), false);
            } else if (!index.getValue().equalsIgnoreCase(field.path("data_type").asText())) {
                throw new IllegalStateException("已有索引类型冲突：" + index.getKey());
            }
        }
        if (initialize) return inspect(kind, false);
        return config.getVectorSize() + " 维 / " + config.getDistance().name().toLowerCase(Locale.ROOT) + "，过滤索引齐全";
    }

    void upsert(TravelVectors.Kind kind, List<Map<String, Object>> points) {
        request("PUT", path(kind) + "/points?wait=true", Map.of("points", points), false);
    }

    JsonNode query(TravelVectors.Kind kind, float[] vector, int limit, List<Map<String, Object>> filters) {
        var result = request("POST", path(kind) + "/points/query", Map.of("query", vector, "limit", limit,
                "filter", Map.of("must", filters), "with_payload", true, "with_vector", false), false);
        if (!result.path("points").isArray()) throw new IllegalStateException("检索响应缺少候选列表");
        return result.get("points");
    }

    long count(TravelVectors.Kind kind, Map<String, Object> filter) {
        var result = request("POST", path(kind) + "/points/count", Map.of("filter", filter, "exact", true), false);
        if (!result.path("count").isIntegralNumber()) throw new IllegalStateException("向量数量返回无效");
        return result.get("count").asLong();
    }

    void delete(TravelVectors.Kind kind, Map<String, Object> filter) {
        request("POST", path(kind) + "/points/delete?wait=true", Map.of("filter", filter), false);
    }

    /** 只改指定文档片段的归属标签，不覆盖其余 payload 或模型向量。 */
    void setDocumentLibrary(Map<String, Object> filter, long library) {
        request("POST", path(TravelVectors.Kind.DOCUMENT) + "/points/payload?wait=true",
                Map.of("filter", filter, "payload", Map.of("knowledge_base_id", library)), false);
    }
}
