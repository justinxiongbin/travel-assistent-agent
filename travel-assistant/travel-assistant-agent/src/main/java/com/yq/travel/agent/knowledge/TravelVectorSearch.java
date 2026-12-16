package com.yq.travel.agent.knowledge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yq.travel.framework.storage.StorageHttp;
import lombok.extern.slf4j.Slf4j;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** 只读特定集合。候选只携带 ID 和批次，不采信外部 payload 给出的任何文字。 */
@Slf4j
@Component
public class TravelVectorSearch {

    record Candidate(long id, long revision, long relatedId) {

    }

    private final Environment env;

    private final ObjectProvider<EmbeddingModel> embedding;

    private final ObjectMapper json = new ObjectMapper();

    private final OkHttpClient http = StorageHttp.builder().callTimeout(Duration.ofSeconds(9)).build();

    /**
     * 建立只读向量客户端，沿用存储服务的可选分段写策略。
     *
     * @param env 服务配置
     * @param embedding 游客专用的向量模型提供者
     */
    public TravelVectorSearch(
            Environment env,
            @Qualifier("visitorEmbeddingModel") ObjectProvider<EmbeddingModel> embedding) {
        this.env = env;
        this.embedding = embedding;
        // 当前 StorageHttp 仅在启用分段写时安装网络拦截器，不输出地址或密钥。
        log.info("Qdrant 向量检索客户端就绪，单次请求超时{}ms，分段写入{}",
                http.callTimeoutMillis(), http.networkInterceptors().isEmpty() ? "未开启" : "已开启");
    }

    /**
     * 仅在启用检索时调用向量模型，并校验维度和每项数值。
     *
     * @param topic 已获授权的本轮问题
     * @return 经过校验的向量，禁用检索或缺少模型时返回 null
     */
    float[] embed(String topic) {
        long started = System.nanoTime();
        if (!Boolean.parseBoolean(config("QDRANT_ENABLED", "false"))) {
            log.info("向量检索未开启，跳过 Embedding 问题向量化");
            return null;
        }
        log.info("开始使用 Embedding 模型将问题转换为检索向量");
        EmbeddingModel model = embedding.getIfAvailable();
        if (model == null) {
            log.warn("未配置 Embedding 模型，跳过向量检索，耗时{}ms",
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            return null;
        }
        float[] vector = model.embed(topic);
        if (vector.length == 0 || vector.length != Integer.parseInt(config("QDRANT_VECTOR_SIZE", "1024"))) {
            throw new IllegalStateException("向量维度与集合不一致");
        }
        for (float value : vector) {
            if (!Float.isFinite(value)) {
                throw new IllegalStateException("向量返回值无效");
            }
        }
        log.info("Embedding 问题向量化成功，耗时{}ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        return vector;
    }

    /**
     * 独立请求 FAQ 或文档集合，只返回达到配置阈值的候选。
     *
     * @param vector 校验通过的向量
     * @param faq 是否检索 FAQ
     * @return 需要回库核验的候选记录
     * @throws IOException 请求失败或响应无效时抛出，由检索服务统一降级
     */
    List<Candidate> query(float[] vector, boolean faq) throws IOException {
        long started = System.nanoTime();
        String kind = faq ? "FAQ" : "文档";
        log.info("开始使用 Qdrant 检索{}向量，单次请求超时{}ms", kind, http.callTimeoutMillis());
        String name = faq ? config("QDRANT_FAQ_COLLECTION", "travel_faq")
                : config("QDRANT_DOCUMENT_COLLECTION", "travel_document_chunk");
        if (!name.matches("[A-Za-z0-9_-][A-Za-z0-9_.-]{0,254}")) {
            throw new IllegalStateException("向量集合名称错误");
        }
        String base = config("QDRANT_URL", "").replaceFirst("/+$", "");
        Request.Builder request = new Request.Builder().url(base + "/collections/" + name + "/points/query");
        String apiKey = config("QDRANT_API_KEY", "");
        if (!apiKey.isBlank()) {
            request.header("api-key", apiKey);
        }
        byte[] body = json.writeValueAsBytes(Map.of("query", vector, "with_payload", true, "limit", 12));
        request.post(RequestBody.create(body, MediaType.get("application/json")));
        JsonNode root;
        int status;
        try (Response response = http.newCall(request.build()).execute()) {
            status = response.code();
            ResponseBody responseBody = response.body();
            if (!response.isSuccessful() || responseBody == null) {
                log.warn("Qdrant {}向量检索响应异常，HTTP 状态{}，{}，耗时{}ms", kind, status,
                        responseBody == null ? "缺少响应体" : "服务未返回成功状态",
                        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
                throw new IOException("向量检索失败");
            }
            root = json.readTree(responseBody.byteStream());
        }
        JsonNode points = root.path("result").path("points");
        if (!"ok".equals(root.path("status").asText()) || !points.isArray()) {
            throw new IOException("向量服务未返回有效结果");
        }
        List<Candidate> result = candidates(points, faq);
        log.info("Qdrant {}向量检索成功，HTTP 状态{}，筛选出{}条候选，耗时{}ms",
                kind, status, result.size(), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        return result;
    }

    /**
     * 按距离度量方向过滤结果，避免接收无效分数和不可核验的主键。
     *
     * @param points 服务返回的候选集合
     * @param faq 是否按 FAQ 的字段和阈值过滤
     * @return 最多十二条可核验的候选
     */
    private List<Candidate> candidates(JsonNode points, boolean faq) {
        double threshold = Double.parseDouble(faq ? config("FAQ_THRESHOLD", "0.80") : config("DOCUMENT_THRESHOLD", "0.55"));
        if (!Double.isFinite(threshold)) {
            throw new IllegalArgumentException("阈值无效");
        }
        boolean distance = switch (config("QDRANT_DISTANCE", "Cosine").toUpperCase(Locale.ROOT)) {
            case "EUCLID", "MANHATTAN" -> true;
            case "COSINE", "DOT" -> false;
            default -> throw new IllegalArgumentException("不支持的向量距离");
        };
        List<Candidate> result = new ArrayList<>();
        for (JsonNode point : points) {
            JsonNode score = point.path("score");
            if (!score.isNumber() || !Double.isFinite(score.doubleValue())) {
                continue;
            }
            if (distance ? score.doubleValue() > threshold : score.doubleValue() < threshold) {
                continue;
            }
            JsonNode payload = point.path("payload");
            long id = number(payload, faq ? "faq_id" : "chunk_id");
            long revision = number(payload, "index_revision");
            long related = number(payload, faq ? "variant_id" : "document_id");
            if (id > 0 && revision > 0 && (faq ? related >= 0 : related > 0)) {
                result.add(new Candidate(id, revision, related));
                if (result.size() >= 12) {
                    break;
                }
            }
        }
        return result;
    }

    /**
     * 校验上游的整数字段，不将小数截断成有效主键。
     *
     * @param node 候选的附加数据
     * @param field 字段名称
     * @return 整数值，无效时返回 -1
     */
    private static long number(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isIntegralNumber() && value.canConvertToLong() ? value.longValue() : -1;
    }

    /**
     * 读取项目专用配置，空白值采用默认值。
     *
     * @param suffix 配置后缀
     * @param fallback 默认值
     * @return 去除首尾空白的有效配置
     */
    private String config(String suffix, String fallback) {
        String value = env.getProperty("TRAVEL_ASSISTANT_" + suffix);
        return value == null || value.isBlank() ? fallback : value.strip();
    }

}
