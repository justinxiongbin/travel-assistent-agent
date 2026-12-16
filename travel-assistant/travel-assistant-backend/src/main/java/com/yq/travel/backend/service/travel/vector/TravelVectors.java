package com.yq.travel.backend.service.travel.vector;

import com.fasterxml.jackson.databind.JsonNode;
import com.yq.travel.backend.config.property.QdrantProperties;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 问法与片段分别写入两个专用集合。正文只交给 Embedding，不保存在向量 payload。 */
@Service
public class TravelVectors {
    public enum Kind { FAQ, DOCUMENT }
    public record Entry(String key, String text, Map<String,Object> payload) {}
    public record CollectionState(String name, boolean ready, String message) {}
    public record Status(boolean enabled, boolean embeddingReady, boolean ready, String message,
                         List<CollectionState> collections) {}

    private final QdrantProperties config;
    private final QdrantClient client;
    private final ObjectProvider<EmbeddingModel> embeddings;
    private volatile long nextCheck;
    private volatile boolean available;

    public TravelVectors(QdrantProperties config, QdrantClient client, ObjectProvider<EmbeddingModel> embeddings) {
        this.config = config;
        this.client = client;
        this.embeddings = embeddings;
    }

    public boolean enabled() {
        return config.isEnabled() && embeddings.getIfUnique() != null;
    }

    public boolean ready() {
        if (!enabled()) return false;
        if (System.currentTimeMillis() >= nextCheck) inspect(false);
        return available;
    }

    public synchronized Status inspect(boolean initialize) {
        boolean model = embeddings.getIfUnique() != null;
        if (!config.isEnabled()) return new Status(false, model, false, "Qdrant 未启用", List.of());
        List<CollectionState> states = new ArrayList<>();
        for (Kind kind : Kind.values()) {
            try {
                states.add(new CollectionState(client.name(kind), true, client.inspect(kind, initialize)));
            } catch (IllegalStateException e) {
                states.add(new CollectionState(client.name(kind), false, e.getMessage()));
            }
        }
        available = states.stream().allMatch(CollectionState::ready);
        nextCheck = System.currentTimeMillis() + 30_000;
        return new Status(true, model, available, available
                ? (model ? "集合与索引就绪，已装配向量模型" : "集合就绪，请启用 Embedding")
                : "请检查集合配置及访问权限", states);
    }

    private List<float[]> encode(List<String> texts) {
        if (!enabled()) throw new IllegalStateException("请启用 Qdrant 和 Embedding");
        List<float[]> vectors;
        try {
            vectors = embeddings.getObject().embed(texts);
        } catch (RuntimeException ex) {
            throw new IllegalStateException("Embedding 调用失败，请检查模型、密钥、输入长度或服务配额");
        }
        if (vectors == null || vectors.size() != texts.size()) throw new IllegalStateException("模型返回向量数量不符");
        for (float[] vector : vectors) {
            if (vector == null || vector.length != config.getVectorSize()) {
                throw new IllegalStateException("模型输出维度与 Qdrant 配置不符");
            }
            boolean nonzero = false;
            for (float number : vector) {
                if (!Float.isFinite(number)) throw new IllegalStateException("模型返回无效向量");
                nonzero |= number != 0;
            }
            if (!nonzero) throw new IllegalStateException("模型返回零向量");
        }
        return vectors;
    }

    public void upsert(Kind kind, List<Entry> entries) {
        for (int start = 0; start < entries.size(); start += 8) {
            var batch = entries.subList(start, Math.min(entries.size(), start + 8));
            var vectors = encode(batch.stream().map(Entry::text).toList());
            List<Map<String,Object>> points = new ArrayList<>();
            for (int i = 0; i < batch.size(); i++) {
                Entry entry = batch.get(i);
                var id = UUID.nameUUIDFromBytes(entry.key().getBytes(StandardCharsets.UTF_8));
                points.add(Map.of("id", id, "vector", vectors.get(i), "payload", entry.payload()));
            }
            client.upsert(kind, points);
        }
    }

    JsonNode query(Kind kind, String question, int limit, List<Map<String,Object>> filters) {
        if (!ready()) throw new IllegalStateException("向量服务未就绪，请先检查配置和集合状态");
        return client.query(kind, encode(List.of(question)).get(0), limit, filters);
    }

    static Map<String,Object> match(String key, long value) {
        return Map.of("key", key, "match", Map.of("value", value));
    }

    private static Map<String,Object> owner(Kind kind, long id) {
        if (id <= 0) throw new IllegalArgumentException("业务编号必须为正整数");
        return match(kind == Kind.FAQ ? "faq_id" : "document_id", id);
    }

    public long count(Kind kind, long ownerId, long revision) {
        return client.count(kind, Map.of("must", List.of(owner(kind, ownerId), match("index_revision", revision))));
    }

    public void delete(Kind kind, long ownerId, long beforeRevision) {
        var conditions = new ArrayList<Map<String,Object>>();
        conditions.add(owner(kind, ownerId));
        if (beforeRevision != Long.MAX_VALUE) {
            conditions.add(Map.of("key", "index_revision", "range", Map.of("lt", beforeRevision)));
        }
        client.delete(kind, Map.of("must", conditions));
    }
}
