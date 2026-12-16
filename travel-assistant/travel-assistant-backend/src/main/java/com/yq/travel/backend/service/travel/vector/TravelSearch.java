package com.yq.travel.backend.service.travel.vector;

import com.fasterxml.jackson.databind.JsonNode;
import com.yq.travel.backend.config.property.QdrantProperties;
import com.yq.travel.backend.service.travel.vector.TravelVectors.Kind;
import com.yq.travel.framework.exception.BusinessException;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.*;

/** 后台测试与后续游客检索共用的只读查询；命中后必须回查 MySQL 当前版本，不采信 payload 正文。 */
@Service
public class TravelSearch {
    private final JdbcTemplate db;
    private final NamedParameterJdbcTemplate named;
    private final TravelVectors vectors;
    private final double threshold;
    private final QdrantProperties config;

    public TravelSearch(JdbcTemplate db, TravelVectors vectors, QdrantProperties config,
                        @Value("${TRAVEL_ASSISTANT_FAQ_THRESHOLD:0.80}") double threshold) {
        this.db = db;
        this.named = new NamedParameterJdbcTemplate(db);
        this.vectors = vectors;
        this.config = config;
        this.threshold = threshold;
    }

    public record Query(@NotBlank @Pattern(regexp="FAQ|DOCUMENT") String mode,
                        @NotBlank @Size(max=500) String question, @Min(1) @Max(20) Integer topK,
                        @Positive Long provinceId, @Positive Long districtId, @Positive Long knowledgeBaseId,
                        @Size(max=50) String category) {}

    public record Hit(String id, String title, String text, Double score, String matchedQuestion, String source,
                      String locator, String category) {}
    public record SearchResult(List<Hit> hits, Double threshold, boolean matched, long elapsedMs) {}
    public record IndexInfo(int revision, int expected, Long actual, String message) {}

    public SearchResult query(Query query) {
        long start = System.nanoTime();
        int topK = query.topK() == null ? 5 : query.topK();
        boolean faq = "FAQ".equals(query.mode());
        if (!StringUtils.hasText(query.question())) throw new BusinessException("请输入测试问题");
        List<Map<String,Object>> filters = new ArrayList<>();
        if (!faq && query.provinceId() != null) {
            // 省份由市级区划反查，避免在知识库和向量中重复保存。
            var cities = db.queryForList("select id from sys_district where parent_id=? and level=2",
                    Long.class, query.provinceId());
            if (cities.isEmpty() || (query.districtId() != null && !cities.contains(query.districtId()))) {
                return new SearchResult(List.of(), null, false, (System.nanoTime() - start) / 1_000_000);
            }
            if (query.districtId() == null) {
                filters.add(Map.of("key", "district_id", "match", Map.of("any", cities)));
            }
        }
        if (!faq && query.districtId() != null) filters.add(TravelVectors.match("district_id", query.districtId()));
        if (!faq && query.knowledgeBaseId() != null) filters.add(TravelVectors.match("knowledge_base_id", query.knowledgeBaseId()));
        if (faq && StringUtils.hasText(query.category())) {
            filters.add(Map.of("key","category","match",Map.of("value", query.category().strip())));
        }
        // 留出重复问法、已撤回内容的过滤空间。候选项只是诊断结果，是否直答由 matched 决定。
        JsonNode points = vectors.query(faq ? Kind.FAQ : Kind.DOCUMENT, query.question().strip(),
                Math.max(32, topK * 5), filters);
        List<Hit> hits = resolve(points, query, topK);
        boolean matched = !hits.isEmpty() && (!faq || passes(hits.get(0).score()));
        return new SearchResult(hits, faq ? threshold : null, matched, (System.nanoTime() - start) / 1_000_000);
    }

    private boolean passes(double score) {
        return switch (config.getDistance()) {
            case MANHATTAN, EUCLID -> score <= threshold;
            default -> score >= threshold;
        };
    }

    private record Key(long id, long revision, long variantId) {}
    private record Candidate(Key key, double score) {}

    private List<Hit> resolve(JsonNode points, Query query, int topK) {
        boolean faq = "FAQ".equals(query.mode());
        List<Candidate> candidates = new ArrayList<>();
        Map<Key,Hit> resolved = new HashMap<>();
        Set<Long> ids = new HashSet<>();
        for (JsonNode point : points) {
            var p = point.path("payload");
            long id = p.path(faq ? "faq_id" : "chunk_id").asLong();
            long revision = p.path("index_revision").asLong();
            if (id <= 0 || revision <= 0 || !point.path("score").isNumber()) continue;
            var key = new Key(id, revision, faq ? p.path("variant_id").asLong() : p.path("document_id").asLong());
            ids.add(id);
            candidates.add(new Candidate(key, point.path("score").asDouble()));
        }
        if (ids.isEmpty()) return List.of();
        if (faq) {
            named.query("""
                    select f.id, f.index_revision, f.category, f.question, f.answer, v.id variant_id, v.question variant
                    from travel_faq f left join travel_faq_variant v on f.id=v.faq_id
                    where f.is_delete=0 and f.status=0 and f.index_state=2 and f.id in (:ids)
                    """, Map.of("ids",ids), rs -> {
                long id = rs.getLong("id"), rev = rs.getLong("index_revision");
                String title = rs.getString("question"), answer = rs.getString("answer"), category = rs.getString("category");
                if (StringUtils.hasText(query.category()) && !query.category().strip().equals(category)) return;
                resolved.put(new Key(id,rev,0), new Hit(Long.toString(id),title,answer,null,title,null,null,category));
                long variant = rs.getLong("variant_id");
                if (variant > 0) resolved.put(new Key(id,rev,variant), new Hit(Long.toString(id),title,answer,null,
                        rs.getString("variant"),null,null,category));
            });
        } else {
            named.query("""
                    select c.id, c.document_id, c.index_revision, c.content, c.source_locator,
                           d.file_name, d.source, d.knowledge_base_id, k.district_id, t.parent_id as province_id
                    from travel_document_chunk c join travel_document d on c.document_id=d.id and c.index_revision=d.index_revision
                    join travel_knowledge_base k on d.knowledge_base_id=k.id join sys_district t on k.district_id=t.id and t.level=2
                    where d.is_delete=0 and d.status=0 and d.index_state=4 and k.status=0 and k.is_delete=0
                      and c.id in (:ids)
                    """, Map.of("ids",ids), rs -> {
                if (query.provinceId()!=null && rs.getLong("province_id")!=query.provinceId()) return;
                if (query.districtId()!=null && rs.getLong("district_id")!=query.districtId()) return;
                if (query.knowledgeBaseId()!=null && rs.getLong("knowledge_base_id")!=query.knowledgeBaseId()) return;
                long id = rs.getLong("id");
                resolved.put(new Key(id,rs.getLong("index_revision"),rs.getLong("document_id")),
                        new Hit(Long.toString(id),rs.getString("file_name"),rs.getString("content"),null,null,
                                rs.getString("source"),rs.getString("source_locator"),null));
            });
        }
        List<Hit> hits = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (var point : candidates) {
            Hit h = resolved.get(point.key());
            if (h == null || !seen.add(h.id())) continue;
            hits.add(new Hit(h.id(),h.title(),h.text(),point.score(),h.matchedQuestion(),h.source(),h.locator(),h.category()));
            if (hits.size() == topK) break;
        }
        return hits;
    }

    public IndexInfo index(Kind kind, long id) {
        String sql = kind == Kind.FAQ ? """
                select f.index_revision, (select count(*) from travel_faq_variant v where v.faq_id=f.id)+1
                from travel_faq f where f.id=? and f.is_delete=0
                """ : """
                select d.index_revision,(select count(*) from travel_document_chunk c where c.document_id=d.id
                  and c.index_revision=d.index_revision) from travel_document d where d.id=? and d.is_delete=0
                """;
        var row = db.query(sql, (rs,n) -> new int[]{rs.getInt(1), rs.getInt(2)}, id);
        if (row.isEmpty()) throw new BusinessException("资料不存在或已删除");
        int rev = row.get(0)[0], expected = row.get(0)[1];
        try {
            long actual = vectors.count(kind, id, rev);
            return new IndexInfo(rev,expected,actual,expected==0 ? "当前批次尚无片段" :
                    (actual==expected ? "当前批次数量一致，请同时核对索引阶段" : "数量不一致，请检查进度或重建"));
        } catch (IllegalStateException e) {
            return new IndexInfo(rev,expected,null,e.getMessage());
        }
    }
}
