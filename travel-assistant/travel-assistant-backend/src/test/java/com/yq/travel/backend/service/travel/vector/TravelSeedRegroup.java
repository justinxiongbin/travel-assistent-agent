package com.yq.travel.backend.service.travel.vector;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yq.travel.backend.config.property.QdrantProperties;
import com.yq.travel.backend.service.travel.TravelDemandType;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.*;
import java.util.function.Function;

import static com.yq.travel.backend.service.travel.vector.TravelVectors.Kind.DOCUMENT;
import static com.yq.travel.backend.service.travel.vector.TravelVectors.match;

/** 旧版独立开发库的一次性归类，仅从 TravelSeedCommand 显式调用，不进入应用包。 */
public final class TravelSeedRegroup {
    private static final int CITY = 430100;
    private static final String LEGACY = "legacyKnowledgeBase";
    private static final String PREVIOUS = "previousKnowledgeBase";
    private static final String TARGET = "knowledgeBase";
    // 旧三库各保留一个 ID；更早的一篇一库按旧三库当时的首篇归并，保留相同的三个 ID。
    private static final Map<String, String> REUSED = Map.of(
            "博物馆与展览", "景点攻略", "历史街区与人文", "行程攻略", "山水与公园", "交通攻略");

    private static byte[] resource(String name) {
        try {
            return new ClassPathResource("travel-data/" + name).getContentAsByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static JsonNode guides() {
        try {
            return new ObjectMapper().readTree(resource("changsha.json")).required("documents");
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static void require(boolean ok) {
        if (!ok) throw new IllegalStateException("旧版开发样例与预期不一致，已停止重新归类");
    }

    // 只豁免旧三库迁移留下的 9 个特定空目录；不能把新增九篇或新类目当成历史目录。
    public static void checkRetiredLibraries(JdbcTemplate db) {
        var deleted = db.queryForList("select name from travel_knowledge_base where is_delete<>0", String.class);
        if (deleted.isEmpty()) return;
        Set<String> topics = new HashSet<>(), retired = new HashSet<>();
        for (var guide : guides()) {
            if (guide.has(LEGACY) && !topics.add(guide.required(PREVIOUS).asText())) {
                retired.add(guide.required(LEGACY).asText());
            }
        }
        require(deleted.size() == 9 && retired.equals(new HashSet<>(deleted)));
        require(db.queryForObject("""
                select count(*) from travel_knowledge_base k where k.is_delete=1 and k.district_id=?
                and not exists(select 1 from travel_document d where d.knowledge_base_id=k.id)
                """, Integer.class, CITY) == 9);
    }

    private record Move(long document, int revision, int chunks, long from, long to) {
        Map<String, Object> filter(long library) {
            return Map.of("must", List.of(match("document_id", document), match("index_revision", revision),
                    match("district_id", CITY), match("knowledge_base_id", library)));
        }
    }

    public static void run(JdbcTemplate db, TransactionTemplate tx, QdrantProperties config,
                           long actor, Function<String, byte[]> read) {
        var client = new QdrantClient(config);
        int count = tx.execute(status -> regroup(db, client, actor, read));
        System.out.printf("Verified Changsha libraries=6 documents=%d; no uploads or embeddings%n", count);
    }

    private static int regroup(JdbcTemplate db, QdrantClient client, long actor, Function<String, byte[]> read) {
        var libraries = new HashMap<String, Long>();
        db.query("select * from travel_knowledge_base for update", rs -> {
            require(rs.getLong("create_by") == actor && rs.getLong("update_by") == actor
                    && rs.getLong("district_id") == CITY && rs.getInt("status") == 0 && rs.getLong("id") > 0);
            if (rs.getInt("is_delete") == 0) require(libraries.put(rs.getString("name"), rs.getLong("id")) == null);
        });
        var documents = db.queryForList("select id from travel_document for update", Long.class);
        checkRetiredLibraries(db);
        var guides = guides();
        var legacyNames = new HashSet<String>();
        var first = new HashMap<String, String>();
        for (var guide : guides) {
            require(TravelDemandType.supports(guide.required(TARGET).asText()));
            require(guide.has(LEGACY) == guide.has(PREVIOUS));
            if (!guide.has(LEGACY)) continue;
            String old = guide.required(LEGACY).asText();
            require(legacyNames.add(old));
            first.putIfAbsent(guide.required(PREVIOUS).asText(), old);
        }
        require(guides.size() == 21 && legacyNames.size() == 12 && first.keySet().equals(REUSED.keySet()));
        String version;
        if (libraries.keySet().equals(legacyNames)) version = LEGACY;
        else if (libraries.keySet().equals(REUSED.keySet())) version = PREVIOUS;
        else {
            require(libraries.keySet().equals(Set.copyOf(TravelDemandType.NAMES)));
            version = TARGET;
        }
        require(documents.size() == 12 || (TARGET.equals(version) && documents.size() == 21));
        var targets = new HashMap<String, Long>();
        if (TARGET.equals(version)) {
            targets.putAll(libraries);
        } else {
            REUSED.forEach((old, name) -> targets.put(name, libraries.get(LEGACY.equals(version) ? first.get(old) : old)));
            // 事务回滚不会回退 MySQL 自增游标。锁定整张小型样例表后按现存最大 ID 分配，
            // 保证断线重试的三个目标 ID 与 Qdrant 已经写入的归属一致，绝不复活退役库。
            long max = db.queryForObject("select max(id) from travel_knowledge_base", Long.class);
            for (String name : TravelDemandType.NAMES) {
                if (targets.containsKey(name)) continue;
                max = Math.incrementExact(max);
                targets.put(name, max);
            }
        }
        require(new HashSet<>(targets.values()).size() == 6);
        var seen = new HashSet<Long>();
        var moves = new ArrayList<Move>();
        for (var guide : guides) {
            if (!guide.has(LEGACY) && documents.size() == 12) continue;
            String path = guide.required("file").asText();
            long source = libraries.get(guide.required(version).asText());
            long target = targets.get(guide.required(TARGET).asText());
            var row = db.queryForMap("""
                    select id, index_revision, object_key, file_name, source from travel_document
                    where knowledge_base_id=? and file_name=? and source=? and file_type='md'
                    and create_by=? and update_by=? and is_delete=0 and status=0 and index_state=4
                    """, source, path.substring("guides/".length()), guide.required("source").asText(), actor, actor);
            long id = ((Number) row.get("id")).longValue();
            int revision = ((Number) row.get("index_revision")).intValue();
            require(revision > 0 && seen.add(id) && documents.contains(id)
                    && path.equals("guides/" + row.get("file_name")) && guide.required("source").asText().equals(row.get("source"))
                    && Arrays.equals(resource(path), read.apply((String) row.get("object_key"))));
            int chunks = db.queryForObject("""
                    select count(*) from travel_document_chunk where document_id=? and index_revision=?
                    and create_by=? and update_by=?
                    """, Integer.class, id, revision, actor, actor);
            var move = new Move(id, revision, chunks, source, target);
            // 中断后，标签可能已经迁往目标库。只接受这两个库、该文档、该城市和当前批次。
            long moved = client.count(DOCUMENT, move.filter(target));
            long remaining = target == source ? 0 : client.count(DOCUMENT, move.filter(source));
            require(chunks > 0 && moved + remaining == chunks);
            if (source != target) moves.add(move);
        }
        require(seen.size() == documents.size());
        if (TARGET.equals(version)) return seen.size();
        for (var topic : targets.entrySet()) {
            if (libraries.containsValue(topic.getValue())) {
                require(db.update("update travel_knowledge_base set name=? where id=?", topic.getKey(), topic.getValue()) == 1);
            } else {
                require(db.update("""
                        insert into travel_knowledge_base(id, district_id, name, status, is_delete, create_by, update_by)
                        values(?,?,?,0,0,?,?)
                        """, topic.getValue(), CITY, topic.getKey(), actor, actor) == 1);
            }
        }
        for (var m : moves) {
            require(db.update("update travel_document set knowledge_base_id=? where id=? and knowledge_base_id=?",
                    m.to, m.document, m.from) == 1);
        }
        for (long old : libraries.values()) {
            if (targets.containsValue(old)) continue;
            require(db.update("""
                    update travel_knowledge_base set is_delete=1 where id=?
                    and not exists(select 1 from travel_document where knowledge_base_id=?)
                    """, old, old) == 1);
        }
        checkRetiredLibraries(db);
        // 写标签后再提交 MySQL；请求异常则尽力恢复标签。断电或补偿失败时可在停机状态原样重试。
        var attempted = new ArrayList<Move>();
        try {
            for (var m : moves) {
                attempted.add(m);
                client.setDocumentLibrary(m.filter(m.from), m.to);
                require(client.count(DOCUMENT, m.filter(m.to)) == m.chunks);
            }
        } catch (RuntimeException failure) {
            for (var m : attempted) {
                try {
                    client.setDocumentLibrary(m.filter(m.to), m.from);
                    require(client.count(DOCUMENT, m.filter(m.from)) == m.chunks);
                } catch (RuntimeException compensation) {
                    failure.addSuppressed(compensation);
                }
            }
            throw failure;
        }
        return seen.size();
    }
}
